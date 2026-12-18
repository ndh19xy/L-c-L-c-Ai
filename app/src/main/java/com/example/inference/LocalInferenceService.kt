package com.example.inference

import android.app.ActivityManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Debug
import android.os.IBinder
import android.os.RemoteCallbackList
import com.example.data.ai.AiRequest
import com.example.data.ai.AiStreamEvent
import com.example.data.ai.localengine.Gemma4Provider
import com.example.data.ai.localengine.LocalModelProvider
import com.example.data.ai.localengine.LocalRuntimeType
import com.example.data.ai.localengine.ModelRegistry
import com.example.data.ai.localengine.ModelRouter
import com.example.data.ai.localengine.Qwen35Provider
import com.example.data.ai.localengine.RuntimeDiagnosticsRecorder
import com.example.domain.model.ChatMessage
import com.example.domain.model.LocalComputeBackend
import com.example.domain.model.LocalRuntimeSlotState
import com.example.domain.model.MessageSender
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import java.io.File

/**
 * Isolated inference process (:inference).
 * Runs LiteRT-LM & llama.cpp native code completely outside the main (:app) UI process.
 * Does NOT access Room DB, WorkManager, VoiceEngine, or DataStore.
 */
class LocalInferenceService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val serviceMutex = Mutex()
    private val callbacks = RemoteCallbackList<ILocalInferenceCallback>()

    private lateinit var diagnostics: RuntimeDiagnosticsRecorder
    private lateinit var gemmaProvider: Gemma4Provider
    private lateinit var qwenProvider: Qwen35Provider
    private lateinit var router: ModelRouter

    @Volatile
    private var activeProvider: LocalModelProvider? = null

    @Volatile
    private var activeOpJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        diagnostics = RuntimeDiagnosticsRecorder(logDao = null)
        gemmaProvider = Gemma4Provider(applicationContext, diagnostics)
        qwenProvider = Qwen35Provider(applicationContext, diagnostics)
        router = ModelRouter(applicationContext, gemmaProvider, qwenProvider)

        serviceScope.launch {
            var lastSize = 0
            diagnostics.timeline.collect { events ->
                if (events.isEmpty()) {
                    lastSize = 0
                } else if (events.size > lastSize) {
                    events.subList(lastSize, events.size).forEach { ev ->
                        broadcast { cb ->
                            cb.onDiagnosticStep(
                                ev.timestampMs,
                                ev.elapsedFromStartMs,
                                ev.stepName,
                                ev.status,
                                ev.detail,
                                ev.durationMs
                            )
                        }
                    }
                    lastSize = events.size
                }
            }
        }
    }

    private val binder = object : ILocalInferenceService.Stub() {
        override fun registerCallback(callback: ILocalInferenceCallback?) {
            if (callback != null) {
                callbacks.register(callback)
            }
        }

        override fun unregisterCallback(callback: ILocalInferenceCallback?) {
            if (callback != null) {
                callbacks.unregister(callback)
            }
        }

        override fun ping(): String = "OK:${android.os.Process.myPid()}"

        override fun verifyRuntime(runtimeTypeName: String?): String {
            val rt = runCatching { LocalRuntimeType.valueOf(runtimeTypeName.orEmpty()) }
                .getOrElse { LocalRuntimeType.LITERT_LM }
            val res = router.verifyRuntimeAvailable(rt)
            return if (res.isSuccess) {
                "OK|${res.getOrDefault("OK")}"
            } else {
                "ERR|${res.exceptionOrNull()?.message ?: "Runtime không khả dụng"}"
            }
        }

        override fun loadModel(
            modelId: String?,
            modelPath: String?,
            backendName: String?,
            contextSize: Int,
            thinkingMode: Boolean
        ): String {
            val id = modelId.orEmpty()
            val path = modelPath.orEmpty()
            val backend = runCatching { LocalComputeBackend.valueOf(backendName.orEmpty()) }
                .getOrElse { LocalComputeBackend.AUTO }
            return kotlinx.coroutines.runBlocking {
                serviceMutex.withLock {
                    loadModelLocked(id, path, backend, contextSize, thinkingMode)
                }
            }
        }

        override fun unloadModel(): String {
            activeOpJob?.cancel()
            return kotlinx.coroutines.runBlocking {
                serviceMutex.withLock {
                    unloadLocked()
                }
            }
        }

        override fun cancelOperation() {
            activeOpJob?.cancel()
            serviceScope.launch {
                runCatching { activeProvider?.cancel() }
                runCatching { gemmaProvider.cancel() }
                runCatching { qwenProvider.cancel() }
            }
        }

        override fun startGenerate(
            requestId: String?,
            userText: String?,
            systemPrompt: String?,
            memoryContext: String?,
            documentContext: String?,
            recentHistoryJson: String?,
            maxOutputTokens: Int
        ) {
            val reqId = requestId.orEmpty()
            val text = userText.orEmpty()
            activeOpJob?.cancel()
            activeOpJob = serviceScope.launch {
                serviceMutex.withLock {
                    val provider = activeProvider
                    if (provider == null || !provider.isLoaded()) {
                        broadcast { cb -> cb.onError(reqId, "Chưa có mô hình cục bộ nào được nạp trong tiến trình :inference.") }
                        return@withLock
                    }
                    val req = AiRequest(
                        userText = text,
                        recentHistory = parseHistoryJson(recentHistoryJson),
                        systemPrompt = systemPrompt.orEmpty(),
                        memoryContext = memoryContext.orEmpty(),
                        documentContext = documentContext.orEmpty(),
                        maxOutputTokens = maxOutputTokens.coerceIn(16, 1024)
                    )
                    try {
                        provider.generateStream(req).collect { ev ->
                            when (ev) {
                                is AiStreamEvent.Token -> broadcast { it.onToken(reqId, ev.text) }
                                is AiStreamEvent.Completed -> broadcast {
                                    it.onCompleted(reqId, ev.fullText, ev.latencyMs, ev.tokensPerSec, ev.engineLabel)
                                }
                                is AiStreamEvent.Error -> broadcast { it.onError(reqId, ev.messageVi) }
                                else -> Unit
                            }
                        }
                    } catch (ce: CancellationException) {
                        broadcast { it.onError(reqId, "Đã hủy phiên suy luận cục bộ.") }
                        throw ce
                    } catch (t: Throwable) {
                        broadcast { it.onError(reqId, t.message ?: "Lỗi suy luận trong :inference") }
                    }
                }
            }
        }

        override fun runMinimalProbe(
            requestId: String?,
            modelId: String?,
            modelPath: String?,
            backendName: String?,
            contextSize: Int,
            maxOutputTokens: Int
        ) {
            val reqId = requestId.orEmpty()
            val id = modelId.orEmpty()
            val path = modelPath.orEmpty()
            val backend = runCatching { LocalComputeBackend.valueOf(backendName.orEmpty()) }
                .getOrElse { LocalComputeBackend.AUTO }
            val safeCtx = contextSize.coerceIn(1024, 2048)
            val safeTokens = maxOutputTokens.coerceIn(16, 64)

            activeOpJob?.cancel()
            activeOpJob = serviceScope.launch {
                serviceMutex.withLock {
                    diagnostics.startNewSession("Kiểm thử tối thiểu ${id} (ctx=$safeCtx, maxTok=$safeTokens)")
                    val availMb = readAvailableRamMb()
                    diagnostics.record("Probe RAM check", "INFO", ":inference availRAM=${availMb}MB, ctx=$safeCtx, maxTokens=$safeTokens")

                    val loadOutcome = loadModelLocked(
                        modelId = id,
                        modelPath = path,
                        backend = backend,
                        contextSize = safeCtx,
                        thinkingMode = false
                    )
                    if (!loadOutcome.startsWith("OK|")) {
                        val err = loadOutcome.removePrefix("ERR|")
                        broadcast { cb ->
                            cb.onProbeFinished(reqId, false, 0L, 0L, 0f, 0L, backend.labelVi, "", err)
                        }
                        return@withLock
                    }

                    val provider = activeProvider
                    if (provider == null || !provider.isLoaded()) {
                        broadcast { cb ->
                            cb.onProbeFinished(reqId, false, 0L, 0L, 0f, 0L, backend.labelVi, "", "Mô hình chưa sẵn sàng sau khi nạp.")
                        }
                        return@withLock
                    }

                    val ramBefore = Debug.getNativeHeapAllocatedSize() / (1024L * 1024L)
                    val startMs = System.currentTimeMillis()
                    var ttft = 0L
                    var finalTps = 0f
                    var reply = ""
                    var errMsg: String? = null
                    val backendLabel = provider.getCapabilities().runtimeEngineLabel

                    val probeReq = AiRequest(
                        userText = "Xin chào, hãy trả lời 1 câu ngắn bằng tiếng Việt để kiểm tra hoạt động.",
                        recentHistory = emptyList(),
                        systemPrompt = "Trợ lý AI tiếng Việt ngắn gọn, trả lời đúng trọng tâm trong 1 câu.",
                        maxOutputTokens = safeTokens
                    )

                    try {
                        provider.generateStream(probeReq).collect { ev ->
                            when (ev) {
                                is AiStreamEvent.Token -> {
                                    if (ttft == 0L) {
                                        ttft = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                                    }
                                }
                                is AiStreamEvent.Completed -> {
                                    finalTps = ev.tokensPerSec
                                    reply = ev.fullText.trim()
                                }
                                is AiStreamEvent.Error -> {
                                    errMsg = ev.messageVi
                                }
                                else -> Unit
                            }
                        }
                    } catch (ce: CancellationException) {
                        errMsg = "Kiểm thử đã bị hủy."
                        throw ce
                    } catch (t: Throwable) {
                        errMsg = t.message ?: "Lỗi suy luận tối thiểu."
                    }

                    val totalMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                    val ramAfter = Debug.getNativeHeapAllocatedSize() / (1024L * 1024L)
                    val ramDelta = (ramAfter - ramBefore).coerceAtLeast(0L)
                    val ok = errMsg == null && reply.isNotBlank()
                    val snippet = reply.replace('\n', ' ').take(100)

                    broadcast { cb ->
                        cb.onProbeFinished(
                            reqId,
                            ok,
                            if (ttft > 0L) ttft else totalMs,
                            totalMs,
                            finalTps,
                            ramDelta,
                            backendLabel,
                            snippet,
                            errMsg.orEmpty()
                        )
                    }
                }
            }
        }

        override fun getNativeHeapAllocatedMb(): Long =
            Debug.getNativeHeapAllocatedSize() / (1024L * 1024L)

        override fun getActiveModelId(): String =
            activeProvider?.takeIf { it.isLoaded() }?.modelId.orEmpty()

        override fun isModelLoaded(): Boolean =
            activeProvider?.isLoaded() == true
    }

    private suspend fun loadModelLocked(
        modelId: String,
        modelPath: String,
        backend: LocalComputeBackend,
        contextSize: Int,
        thinkingMode: Boolean
    ): String {
        val spec = ModelRegistry.resolveSpec(modelId, modelPath)
        val targetProvider: LocalModelProvider = when (spec.runtimeType) {
            LocalRuntimeType.LITERT_LM -> gemmaProvider
            LocalRuntimeType.LLAMA_CPP -> qwenProvider
        }
        diagnostics.startNewSession("[:inference] Nạp ${spec.displayName}")

        // Enforce single-model RAM slot inside :inference
        val current = activeProvider
        if (current != null && current !== targetProvider) {
            notifySlotState(
                state = LocalRuntimeSlotState.UNLOADING,
                modelId = spec.id,
                modelName = spec.displayName,
                expectedRuntime = spec.runtimeType.labelVi,
                backendLabel = "Đang xả ${current.displayName}...",
                contextSize = contextSize,
                estRamMb = 0L,
                statusDetail = "Đang giải phóng ${current.displayName} khỏi RAM..."
            )
            runCatching { current.cancel() }
            runCatching { current.unloadModel() }
            activeProvider = null
            System.gc()
        }

        notifySlotState(
            state = LocalRuntimeSlotState.LOADING,
            modelId = spec.id,
            modelName = spec.displayName,
            expectedRuntime = spec.runtimeType.labelVi,
            backendLabel = backend.labelVi,
            contextSize = contextSize,
            estRamMb = 0L,
            statusDetail = "Tiến trình :inference đang nạp ${spec.displayName} (ctx=$contextSize, ${backend.labelVi})..."
        )

        val res = targetProvider.loadModel(modelPath, backend, contextSize, thinkingMode)
        return if (res.isSuccess) {
            activeProvider = targetProvider
            val caps = targetProvider.getCapabilities()
            val msg = res.getOrThrow()
            val estRam = targetProvider.getMemoryUsageMb()
            notifySlotState(
                state = targetProvider.getRuntimeSlotState(),
                modelId = spec.id,
                modelName = targetProvider.displayName,
                expectedRuntime = spec.runtimeType.labelVi,
                backendLabel = caps.runtimeEngineLabel,
                contextSize = caps.defaultContextTokens,
                estRamMb = estRam,
                statusDetail = msg
            )
            "OK|$msg"
        } else {
            val err = res.exceptionOrNull()?.message ?: "Không thể nạp ${spec.displayName}."
            val failState = if (spec.runtimeType == LocalRuntimeType.LLAMA_CPP && err.contains("UnsatisfiedLinkError")) {
                LocalRuntimeSlotState.FILE_ONLY_NO_NATIVE_LLAMA
            } else {
                LocalRuntimeSlotState.ERROR
            }
            activeProvider = null
            notifySlotState(
                state = failState,
                modelId = spec.id,
                modelName = spec.displayName,
                expectedRuntime = spec.runtimeType.labelVi,
                backendLabel = "Lỗi ${spec.runtimeType.labelVi}",
                contextSize = contextSize,
                estRamMb = 0L,
                statusDetail = err,
                errorDetail = err
            )
            "ERR|$err"
        }
    }

    private suspend fun unloadLocked(): String {
        val current = activeProvider
        if (current == null) {
            return "OK|Slot RAM :inference đang trống."
        }
        runCatching { current.cancel() }
        runCatching { current.unloadModel() }
        activeProvider = null
        System.gc()
        return "OK|Đã giải phóng ${current.displayName} khỏi RAM :inference."
    }

    private fun readAvailableRamMb(): Long {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 0L
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return info.availMem / (1024L * 1024L)
    }

    private fun notifySlotState(
        state: LocalRuntimeSlotState,
        modelId: String,
        modelName: String,
        expectedRuntime: String,
        backendLabel: String,
        contextSize: Int,
        estRamMb: Long,
        statusDetail: String,
        errorDetail: String? = null
    ) {
        broadcast { cb ->
            cb.onSlotStateUpdated(
                state.ordinal,
                modelId,
                modelName,
                expectedRuntime,
                backendLabel,
                contextSize,
                estRamMb,
                statusDetail,
                errorDetail.orEmpty()
            )
        }
    }

    private fun parseHistoryJson(raw: String?): List<ChatMessage> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val sender = runCatching { MessageSender.valueOf(o.optString("sender", "USER")) }
                        .getOrDefault(MessageSender.USER)
                    val text = o.optString("text", "")
                    if (text.isNotBlank()) {
                        add(ChatMessage(sender = sender, text = text))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private inline fun broadcast(block: (ILocalInferenceCallback) -> Unit) {
        val count = callbacks.beginBroadcast()
        try {
            for (i in 0 until count) {
                runCatching { block(callbacks.getBroadcastItem(i)) }
            }
        } finally {
            callbacks.finishBroadcast()
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        activeOpJob?.cancel()
        runCatching {
            gemmaProvider.shutdown()
            qwenProvider.shutdown()
        }
        callbacks.kill()
        serviceScope.cancel()
        super.onDestroy()
    }
}
