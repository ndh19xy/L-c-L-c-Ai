package com.example.data.ai.localengine

import android.app.ActivityManager
import android.content.Context
import android.os.Debug
import com.example.data.ai.AiRequest
import com.example.data.ai.AiStreamEvent
import com.example.data.ai.emitToolCallsIfAny
import com.example.domain.model.LocalComputeBackend
import com.example.domain.model.LocalRuntimeSlotState
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

typealias GemmaLiteRTProvider = Gemma4Provider

class Gemma4Provider(
    private val context: Context,
    private val diagnostics: RuntimeDiagnosticsRecorder? = null
) : LocalModelProvider {

    override val modelId: String = ModelRegistry.GEMMA_4_E2B_ID
    override val displayName: String = "Gemma 4 E2B (LiteRT-LM)"
    override val runtimeType: LocalRuntimeType = LocalRuntimeType.LITERT_LM

    private val handleLock = Any()

    @Volatile
    private var engineExecutor: ExecutorService = newEngineExecutor()

    @Volatile
    private var engine: Engine? = null

    @Volatile
    private var conversation: Conversation? = null

    @Volatile
    private var loadedPath: String? = null

    @Volatile
    private var loadedBackend: LocalComputeBackend = LocalComputeBackend.AUTO

    @Volatile
    private var effectiveBackendLabel: String = "Chưa nạp"

    @Volatile
    private var activeContextTokens: Int = 2048

    @Volatile
    private var isGenerating: Boolean = false

    @Volatile
    private var currentSystemInstruction: String = ""

    @Volatile
    private var slotState: LocalRuntimeSlotState = LocalRuntimeSlotState.UNLOADED

    private fun newEngineExecutor(): ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "lac-lac-litertlm-${System.currentTimeMillis()}")
    }

    @Synchronized
    private fun ensureExecutor(): ExecutorService {
        val current = engineExecutor
        if (current.isShutdown || current.isTerminated) {
            val fresh = newEngineExecutor()
            engineExecutor = fresh
            return fresh
        }
        return current
    }

    override suspend fun loadModel(
        modelPath: String,
        backend: LocalComputeBackend,
        contextSize: Int,
        thinkingMode: Boolean
    ): Result<String> {
        val file = File(modelPath)
        if (!file.exists() || !file.canRead() || file.length() <= 1024L) {
            slotState = LocalRuntimeSlotState.ERROR
            return Result.failure(IllegalStateException("Tệp mô hình Gemma 4 E2B (.litertlm) không tồn tại hoặc không đọc được tại $modelPath"))
        }

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val availMb = memInfo.availMem / (1024L * 1024L)
        val safeCtxSize = if (availMb in 1 until 3200L) {
            contextSize.coerceIn(1024, 2048)
        } else {
            contextSize.coerceIn(1024, 4096)
        }

        if (loadedPath == file.absolutePath &&
            engine != null &&
            conversation != null &&
            loadedBackend == backend &&
            activeContextTokens == safeCtxSize
        ) {
            slotState = LocalRuntimeSlotState.READY_LITERT_LM
            diagnostics?.record("Model already loaded", "OK", "Tái sử dụng $displayName ($effectiveBackendLabel, ctx=$safeCtxSize)")
            return Result.success("Đã sẵn sàng: $displayName ($effectiveBackendLabel • ctx $safeCtxSize)")
        }

        unloadModel()

        if (availMb in 1 until 1400L) {
            slotState = LocalRuntimeSlotState.ERROR
            val err = "RAM khả dụng quá thấp (${availMb}MB < 1400MB) để nạp Gemma 4 E2B."
            diagnostics?.record("RAM before loading", "ERROR", err)
            return Result.failure(IllegalStateException(err))
        }

        try {
            System.loadLibrary("litertlm_jni")
            diagnostics?.record("Native library loaded", "OK", "liblitertlm_jni.so đã nạp thành công")
        } catch (e: UnsatisfiedLinkError) {
            slotState = LocalRuntimeSlotState.ERROR
            val msg = "UnsatisfiedLinkError liblitertlm_jni.so: ${e.message}"
            diagnostics?.record("Native library loaded", "ERROR", msg)
            return Result.failure(IllegalStateException(msg, e))
        } catch (t: Throwable) {
            slotState = LocalRuntimeSlotState.ERROR
            val msg = "Lỗi khởi tạo LiteRT-LM JNI: ${t.message}"
            diagnostics?.record("Native library loaded", "ERROR", msg)
            return Result.failure(IllegalStateException(msg, t))
        }

        // CPU-first stability: AUTO starts with CPU on Galaxy Z Flip 5 to avoid Adreno OpenCL hang;
        // GPU tests Adreno OpenCL first and falls back cleanly to CPU logging exact error.
        val preferredBackends = when (backend) {
            LocalComputeBackend.CPU -> listOf(
                Backend.CPU() to "CPU (ARM64 • LiteRT-LM)"
            )
            LocalComputeBackend.AUTO -> listOf(
                Backend.CPU() to "CPU (Auto-Verified • LiteRT-LM)"
            )
            LocalComputeBackend.GPU -> listOf(
                Backend.GPU() to "GPU (Adreno OpenCL)",
                Backend.CPU() to "CPU (Fallback sau lỗi GPU)"
            )
        }

        val cacheSubDir = File(context.cacheDir, "litertlm_cache").apply { mkdirs() }
        var lastError: Throwable? = null

        for ((candidateBackend, label) in preferredBackends) {
            val stepStart = System.currentTimeMillis()
            val nativeBeforeMb = Debug.getNativeHeapAllocatedSize() / (1024L * 1024L)
            slotState = LocalRuntimeSlotState.LOADING
            diagnostics?.record(
                "Model loading started",
                "INFO",
                "Nạp Gemma 4 E2B với $label (ctx=$safeCtxSize, freeRAM=${availMb}MB, nativeHeap=${nativeBeforeMb}MB)"
            )

            val attemptRes = runCatching {
                val timeoutMs = if (label.contains("GPU")) 35_000L else 55_000L
                withTimeout(timeoutMs) {
                    withContext(ensureExecutor().asCoroutineDispatcher()) {
                        val cfg = EngineConfig(
                            modelPath = file.absolutePath,
                            backend = candidateBackend,
                            maxNumTokens = safeCtxSize,
                            cacheDir = cacheSubDir.absolutePath
                        )
                        val candidateEngine = Engine(cfg)
                        candidateEngine.initialize()
                        val loadDur = System.currentTimeMillis() - stepStart
                        diagnostics?.record("Model loading completed", "OK", "Engine.initialize() xong ($label)", loadDur)

                        slotState = LocalRuntimeSlotState.INITIALIZING
                        val ctxStart = System.currentTimeMillis()
                        val initPrompt = "Bạn là Lạc Lạc, trợ lý AI cá nhân tiếng Việt thông minh trên Samsung Galaxy Z Flip 5."
                        val conv = try {
                            candidateEngine.createConversation(
                                ConversationConfig(
                                    systemInstruction = Contents.of(initPrompt),
                                    samplerConfig = SamplerConfig(topK = 24, topP = 0.92, temperature = 0.72),
                                    thinkingConfig = ThinkingConfig(enableThinking = false)
                                )
                            )
                        } catch (convErr: Throwable) {
                            runCatching { candidateEngine.close() }
                            throw convErr
                        }
                        val ctxDur = System.currentTimeMillis() - ctxStart
                        val nativeAfterMb = Debug.getNativeHeapAllocatedSize() / (1024L * 1024L)
                        diagnostics?.record("Context initialized", "OK", "maxNumTokens=$safeCtxSize ($label • nativeHeap=${nativeAfterMb}MB)", ctxDur)
                        diagnostics?.record("Session initialized", "OK", "Conversation ready ($label)", ctxDur)

                        Triple(candidateEngine, conv, initPrompt)
                    }
                }
            }

            if (attemptRes.isSuccess) {
                val (readyEngine, readyConv, sysPrompt) = attemptRes.getOrThrow()
                synchronized(handleLock) {
                    engine = readyEngine
                    conversation = readyConv
                    loadedPath = file.absolutePath
                    loadedBackend = backend
                    effectiveBackendLabel = label
                    activeContextTokens = safeCtxSize
                    currentSystemInstruction = sysPrompt
                    slotState = LocalRuntimeSlotState.READY_LITERT_LM
                }
                return Result.success("Đã nạp $displayName ($label • ctx $safeCtxSize)")
            } else {
                val err = attemptRes.exceptionOrNull()
                lastError = err
                if (err is CancellationException) throw err
                val dur = System.currentTimeMillis() - stepStart
                diagnostics?.record(
                    "Backend attempt failed",
                    "WARN",
                    "$label thất bại sau ${dur}ms: ${err?.javaClass?.simpleName}: ${err?.message ?: "Timeout/Unknown"}.",
                    dur
                )
                if (err?.message?.contains("Timed out", ignoreCase = true) == true) {
                    runCatching { engineExecutor.shutdownNow() }
                    engineExecutor = newEngineExecutor()
                }
                if (label.contains("GPU")) {
                    runCatching { cacheSubDir.listFiles()?.forEach { it.deleteRecursively() } }
                }
            }
        }

        slotState = LocalRuntimeSlotState.ERROR
        val errMsg = lastError?.message ?: "Không thể khởi tạo LiteRT-LM Engine cho Gemma 4 E2B."
        diagnostics?.record("Error stack trace", "ERROR", lastError?.stackTraceToString()?.take(360) ?: errMsg)
        return Result.failure(lastError ?: IllegalStateException(errMsg))
    }

    override suspend fun unloadModel() {
        slotState = LocalRuntimeSlotState.UNLOADING
        if (isGenerating) {
            slotState = LocalRuntimeSlotState.CANCELLING
            runCatching { conversation?.cancelProcess() }
            var waited = 0L
            while (isGenerating && waited < 8_000L) {
                delay(80L)
                waited += 80L
            }
        }
        if (isGenerating) {
            slotState = LocalRuntimeSlotState.ERROR
            diagnostics?.record("Previous model unloaded", "WARN", "Bỏ qua đóng handle LiteRT-LM vì luồng native chưa dừng hẳn sau 8s.")
            return
        }
        runCatching {
            withContext(ensureExecutor().asCoroutineDispatcher()) {
                releaseLocked()
            }
        }.onFailure {
            releaseLocked()
        }
        slotState = LocalRuntimeSlotState.UNLOADED
        diagnostics?.record("Previous model unloaded", "OK", "Đã giải phóng Gemma 4 E2B khỏi RAM.")
    }

    override fun generateStream(request: AiRequest): Flow<AiStreamEvent> = flow {
        val activeEngine = synchronized(handleLock) { engine }
        if (activeEngine == null) {
            emit(AiStreamEvent.Error("Gemma 4 E2B chưa được nạp vào RAM."))
            return@flow
        }

        val startMs = System.currentTimeMillis()
        var firstTokenMs = 0L
        val fullBuffer = StringBuilder()
        var tokenCount = 0
        var stoppedAtLimit = false

        try {
            slotState = LocalRuntimeSlotState.GENERATING
            val targetPrompt = request.systemPrompt.trim().ifBlank { currentSystemInstruction }.take(2400)
            if (targetPrompt != currentSystemInstruction || synchronized(handleLock) { conversation } == null) {
                var waitCancel = 0L
                while (isGenerating && waitCancel < 8_000L) {
                    runCatching { conversation?.cancelProcess() }
                    delay(80L)
                    waitCancel += 80L
                }
                if (isGenerating) {
                    slotState = LocalRuntimeSlotState.ERROR
                    emit(AiStreamEvent.Error("Không thể khởi tạo lại phiên LiteRT-LM khi luồng native trước chưa dừng."))
                    return@flow
                }
                synchronized(handleLock) {
                    runCatching { conversation?.close() }
                    conversation = null
                    currentSystemInstruction = targetPrompt
                    conversation = activeEngine.createConversation(
                        ConversationConfig(
                            systemInstruction = Contents.of(currentSystemInstruction),
                            samplerConfig = SamplerConfig(topK = 24, topP = 0.92, temperature = 0.72),
                            thinkingConfig = ThinkingConfig(enableThinking = false)
                        )
                    )
                }
            }

            val conv = synchronized(handleLock) { conversation } ?: run {
                slotState = LocalRuntimeSlotState.ERROR
                emit(AiStreamEvent.Error("Phiên hội thoại LiteRT-LM chưa sẵn sàng."))
                return@flow
            }

            val maxLimit = request.maxOutputTokens.coerceIn(16, 1024)
            isGenerating = true
            try {
                conv.sendMessageAsync(request.userText).collect { msgChunk ->
                    if (stoppedAtLimit) return@collect
                    val rawChunk = msgChunk.toString()
                    if (rawChunk.isNotEmpty()) {
                        if (firstTokenMs == 0L) {
                            firstTokenMs = System.currentTimeMillis()
                            diagnostics?.record(
                                "First token generated",
                                "OK",
                                "Gemma 4 E2B ($effectiveBackendLabel)",
                                firstTokenMs - startMs
                            )
                        }
                        tokenCount++
                        fullBuffer.append(rawChunk)
                        emit(AiStreamEvent.Token(rawChunk))
                        if (tokenCount >= maxLimit) {
                            stoppedAtLimit = true
                            runCatching { conv.cancelProcess() }
                        }
                    }
                }
            } catch (ce: CancellationException) {
                if (!stoppedAtLimit || !currentCoroutineContext().isActive) {
                    throw ce
                }
            } catch (t: Throwable) {
                if (!stoppedAtLimit) throw t
            }

            val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val cleaned = StructuredOutputValidator.sanitizeForUserAndTts(fullBuffer.toString(), stripThinking = true)
            val estTokens = tokenCount.toFloat().coerceAtLeast((cleaned.length / 4f).coerceAtLeast(1f))
            val tps = estTokens / (elapsedMs / 1000f)

            diagnostics?.record(
                "Inference completed",
                "OK",
                "Gemma 4 E2B ($effectiveBackendLabel): $tokenCount chunks, ${"%.1f".format(tps)} tok/s",
                elapsedMs
            )

            emitToolCallsIfAny(cleaned) { name, args ->
                emit(AiStreamEvent.ToolCall(name, args))
            }
            emit(
                AiStreamEvent.Completed(
                    fullText = cleaned,
                    latencyMs = elapsedMs,
                    tokensPerSec = tps,
                    engineLabel = "Local • Gemma 4 E2B ($effectiveBackendLabel)"
                )
            )
        } catch (ce: CancellationException) {
            slotState = LocalRuntimeSlotState.CANCELLING
            runCatching { conversation?.cancelProcess() }
            throw ce
        } catch (e: Throwable) {
            slotState = LocalRuntimeSlotState.ERROR
            diagnostics?.record("Error stack trace", "ERROR", "Gemma 4 inference error: ${e.message}")
            emit(AiStreamEvent.Error("Lỗi suy luận Gemma 4 E2B: ${e.message ?: "Không xác định"}"))
        } finally {
            isGenerating = false
            if (synchronized(handleLock) { engine } != null &&
                (slotState == LocalRuntimeSlotState.GENERATING || slotState == LocalRuntimeSlotState.CANCELLING)
            ) {
                slotState = LocalRuntimeSlotState.READY_LITERT_LM
            }
        }
    }.flowOn(ensureExecutor().asCoroutineDispatcher())

    override suspend fun cancel() {
        if (isGenerating) {
            slotState = LocalRuntimeSlotState.CANCELLING
        }
        runCatching { conversation?.cancelProcess() }
    }

    override fun isLoaded(): Boolean = synchronized(handleLock) { engine != null && conversation != null } && slotState.isReadyInRam

    override fun getRuntimeSlotState(): LocalRuntimeSlotState = slotState

    override fun getCapabilities(): LocalModelCapabilities {
        return LocalModelCapabilities(
            modelId = modelId,
            supportsGpu = true,
            supportsStreaming = true,
            supportsThinkingToggle = false,
            defaultContextTokens = activeContextTokens,
            runtimeEngineLabel = if (isLoaded()) "LiteRT-LM 0.21.0 ($effectiveBackendLabel)" else "LiteRT-LM SDK 0.21.0"
        )
    }

    override fun getMemoryUsageMb(): Long {
        if (!isLoaded()) return 0L
        val len = loadedPath?.let { File(it).length() } ?: 0L
        return if (len > 0L) (len / (1024L * 1024L)) + 320L else 2850L
    }

    override suspend fun healthCheck(): Result<String> = withContext(ensureExecutor().asCoroutineDispatcher()) {
        if (synchronized(handleLock) { engine != null && conversation != null }) {
            Result.success("LiteRT-LM Gemma 4 E2B đang hoạt động ($effectiveBackendLabel • ctx $activeContextTokens).")
        } else {
            Result.failure(IllegalStateException("Gemma 4 E2B chưa được nạp vào RAM."))
        }
    }

    private fun releaseLocked() {
        synchronized(handleLock) {
            runCatching { conversation?.close() }
            conversation = null
            runCatching { engine?.close() }
            engine = null
            loadedPath = null
            effectiveBackendLabel = "Chưa nạp"
        }
    }

    fun shutdown() {
        runCatching { engineExecutor.shutdownNow() }
    }
}
