package com.example.data.ai.localengine

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import com.example.data.ai.AiRequest
import com.example.data.ai.AiStreamEvent
import com.example.domain.model.ActiveLocalModelState
import com.example.domain.model.LocalComputeBackend
import com.example.domain.model.LocalRuntimeSlotState
import com.example.inference.ILocalInferenceCallback
import com.example.inference.ILocalInferenceService
import com.example.inference.LocalInferenceService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class InferenceProbeOutcome(
    val success: Boolean,
    val ttftMs: Long,
    val totalLatencyMs: Long,
    val tokensPerSec: Float,
    val ramDeltaMb: Long,
    val backendUsed: String,
    val outputSnippet: String,
    val errorDetail: String
)

interface InferenceServiceClient {
    fun listBundledNativeLibraries(): List<String>
    suspend fun verifyRuntime(runtimeType: LocalRuntimeType): Result<String>
    suspend fun loadModel(
        modelId: String,
        modelPath: String,
        backend: LocalComputeBackend,
        contextSize: Int,
        thinkingMode: Boolean
    ): Result<String>
    suspend fun unloadModel(): Result<String>
    suspend fun cancelOperation()
    fun generateStream(modelId: String, displayName: String, request: AiRequest): Flow<AiStreamEvent>
    suspend fun runMinimalProbe(
        modelId: String,
        modelPath: String,
        backend: LocalComputeBackend,
        contextSize: Int = 1024,
        maxOutputTokens: Int = 32
    ): Result<InferenceProbeOutcome>
    fun isModelLoaded(modelId: String): Boolean
    fun getActiveModelId(): String
    fun getNativeHeapAllocatedMb(): Long
}

/**
 * Main-process (:app) client for LocalInferenceService (:inference).
 * Enforces lazy on-demand binding, Safe Mode blocking, DeathRecipient crash isolation,
 * and automatic unbinding on process death so Android never auto-restarts into a crash loop.
 */
class RemoteInferenceServiceClient(
    private val context: Context,
    private val diagnostics: RuntimeDiagnosticsRecorder,
    private val crashGuard: CrashRecoveryGuard,
    private val onRemoteSlotUpdate: ((ActiveLocalModelState) -> Unit)? = null,
    private val onRemoteProcessDied: ((modelId: String, reason: String) -> Unit)? = null
) : InferenceServiceClient {

    private val clientScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bindLock = Any()

    @Volatile
    private var serviceInterface: ILocalInferenceService? = null

    @Volatile
    private var rawBinder: IBinder? = null

    @Volatile
    private var isBoundFlag: Boolean = false

    @Volatile
    private var connectDeferred: CompletableDeferred<ILocalInferenceService>? = null

    @Volatile
    private var currentOperationModelId: String = ""

    @Volatile
    private var lastReportedLoadedModelId: String = ""

    private val activeStreams = ConcurrentHashMap<String, Channel<AiStreamEvent>>()
    private val activeProbes = ConcurrentHashMap<String, CompletableDeferred<InferenceProbeOutcome>>()

    private val deathRecipient = IBinder.DeathRecipient {
        handleProcessDeath("Binder DeathRecipient: tiến trình :inference đã dừng đột ngột (native crash hoặc LMK OOM).")
    }

    private val aidlCallback = object : ILocalInferenceCallback.Stub() {
        override fun onSlotStateUpdated(
            stateOrdinal: Int,
            modelId: String?,
            modelName: String?,
            expectedRuntime: String?,
            backendLabel: String?,
            contextSize: Int,
            estRamMb: Long,
            statusDetail: String?,
            errorDetail: String?
        ) {
            val slotEnum = LocalRuntimeSlotState.entries.getOrElse(stateOrdinal) { LocalRuntimeSlotState.ERROR }
            val ready = slotEnum.isReadyInRam
            if (ready) {
                lastReportedLoadedModelId = modelId.orEmpty()
            } else if (slotEnum == LocalRuntimeSlotState.UNLOADED || slotEnum == LocalRuntimeSlotState.ERROR) {
                lastReportedLoadedModelId = ""
            }
            val updated = ActiveLocalModelState(
                selectedModelId = modelId.orEmpty(),
                selectedModelName = modelName.orEmpty(),
                activeModelId = if (ready) modelId.orEmpty() else "",
                activeModelName = if (ready) modelName.orEmpty() else "Chưa có mô hình trong RAM",
                expectedRuntimeLabel = expectedRuntime.orEmpty(),
                slotState = slotEnum,
                effectiveBackendLabel = backendLabel.orEmpty(),
                contextSize = contextSize,
                estimatedModelRamMb = estRamMb,
                lastErrorDetail = errorDetail?.takeIf { it.isNotBlank() },
                statusDetailVi = statusDetail.orEmpty()
            )
            onRemoteSlotUpdate?.invoke(updated)
        }

        override fun onDiagnosticStep(
            timestampMs: Long,
            elapsedMs: Long,
            stepName: String?,
            status: String?,
            detail: String?,
            durationMs: Long
        ) {
            diagnostics.record(
                stepName = stepName.orEmpty(),
                status = status ?: "INFO",
                detail = detail.orEmpty(),
                durationMs = durationMs
            )
        }

        override fun onToken(requestId: String?, token: String?) {
            val ch = activeStreams[requestId.orEmpty()] ?: return
            val t = token.orEmpty()
            if (t.isNotEmpty()) {
                ch.trySend(AiStreamEvent.Token(t))
            }
        }

        override fun onCompleted(
            requestId: String?,
            fullText: String?,
            latencyMs: Long,
            tokensPerSec: Float,
            engineLabel: String?
        ) {
            val ch = activeStreams.remove(requestId.orEmpty()) ?: return
            ch.trySend(
                AiStreamEvent.Completed(
                    fullText = fullText.orEmpty(),
                    latencyMs = latencyMs,
                    tokensPerSec = tokensPerSec,
                    engineLabel = engineLabel.orEmpty()
                )
            )
            ch.close()
        }

        override fun onError(requestId: String?, messageVi: String?) {
            val ch = activeStreams.remove(requestId.orEmpty()) ?: return
            ch.trySend(AiStreamEvent.Error(messageVi ?: "Lỗi suy luận cục bộ."))
            ch.close()
        }

        override fun onProbeFinished(
            requestId: String?,
            success: Boolean,
            ttftMs: Long,
            totalLatencyMs: Long,
            tokensPerSec: Float,
            ramDeltaMb: Long,
            backendUsed: String?,
            outputSnippet: String?,
            errorDetail: String?
        ) {
            val def = activeProbes.remove(requestId.orEmpty()) ?: return
            def.complete(
                InferenceProbeOutcome(
                    success = success,
                    ttftMs = ttftMs,
                    totalLatencyMs = totalLatencyMs,
                    tokensPerSec = tokensPerSec,
                    ramDeltaMb = ramDeltaMb,
                    backendUsed = backendUsed.orEmpty(),
                    outputSnippet = outputSnippet.orEmpty(),
                    errorDetail = errorDetail.orEmpty()
                )
            )
        }
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service == null) {
                connectDeferred?.completeExceptionally(IllegalStateException("LocalInferenceService trả về null Binder."))
                return
            }
            val iface = ILocalInferenceService.Stub.asInterface(service)
            synchronized(bindLock) {
                rawBinder = service
                serviceInterface = iface
                isBoundFlag = true
            }
            runCatching { service.linkToDeath(deathRecipient, 0) }
            runCatching { iface.registerCallback(aidlCallback) }
            connectDeferred?.complete(iface)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            handleProcessDeath("Tiến trình :inference bị ngắt kết nối đột ngột (onServiceDisconnected).")
        }

        override fun onBindingDied(name: ComponentName?) {
            handleProcessDeath("Kết nối AIDL tới :inference đã ngừng (onBindingDied).")
        }

        override fun onNullBinding(name: ComponentName?) {
            synchronized(bindLock) {
                isBoundFlag = false
                serviceInterface = null
                rawBinder = null
            }
            connectDeferred?.completeExceptionally(IllegalStateException("onNullBinding từ LocalInferenceService."))
        }
    }

    override fun listBundledNativeLibraries(): List<String> {
        val nativeDirPath = context.applicationInfo?.nativeLibraryDir ?: return emptyList()
        val dir = File(nativeDirPath)
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles()
            ?.filter { it.name.endsWith(".so") }
            ?.map { it.name }
            ?.sorted()
            ?: emptyList()
    }

    private suspend fun bindServiceOrThrow(): ILocalInferenceService {
        if (crashGuard.isSafeModeActive()) {
            throw IllegalStateException("Safe Mode đang bật: không khởi tạo tiến trình AI cục bộ (:inference). Bấm \"Thoát Safe Mode\" khi bạn sẵn sàng thử lại.")
        }
        synchronized(bindLock) {
            val existing = serviceInterface
            val binder = rawBinder
            if (existing != null && binder != null && binder.isBinderAlive) {
                return existing
            }
            val pending = connectDeferred
            if (pending != null && !pending.isCompleted) {
                // Wait on the in-flight bind attempt
            } else {
                val created = CompletableDeferred<ILocalInferenceService>()
                connectDeferred = created
                val intent = Intent(context, LocalInferenceService::class.java)
                val bound = runCatching {
                    context.bindService(intent, connection, Context.BIND_AUTO_CREATE)
                }.getOrDefault(false)
                if (!bound) {
                    connectDeferred = null
                    throw IllegalStateException("Không thể bind LocalInferenceService (:inference).")
                }
            }
        }
        val deferred = synchronized(bindLock) { connectDeferred }
            ?: throw IllegalStateException("Thiếu kết nối :inference.")
        return withTimeout(10_000L) {
            deferred.await()
        }
    }

    override suspend fun verifyRuntime(runtimeType: LocalRuntimeType): Result<String> = withContext(Dispatchers.IO) {
        if (crashGuard.isSafeModeActive()) {
            return@withContext Result.failure(
                IllegalStateException("Safe Mode đang bật — bỏ qua kiểm tra JNI trong tiến trình :inference.")
            )
        }
        val nativeCheck = runCatching {
            val svc = bindServiceOrThrow()
            svc.verifyRuntime(runtimeType.name)
        }
        if (nativeCheck.isFailure) {
            return@withContext Result.failure(
                nativeCheck.exceptionOrNull() ?: IllegalStateException("Không kết nối được tiến trình :inference.")
            )
        }
        val raw = nativeCheck.getOrThrow()
        if (raw.startsWith("OK|")) {
            Result.success(raw.removePrefix("OK|"))
        } else {
            Result.failure(IllegalStateException(raw.removePrefix("ERR|")))
        }
    }

    override suspend fun loadModel(
        modelId: String,
        modelPath: String,
        backend: LocalComputeBackend,
        contextSize: Int,
        thinkingMode: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        if (crashGuard.isSafeModeActive()) {
            return@withContext Result.failure(
                IllegalStateException("Đang ở Safe Mode. Bấm \"Thoát Safe Mode\" trước khi nạp $modelId.")
            )
        }
        currentOperationModelId = modelId
        crashGuard.markLocalOperationStarted(modelId)
        try {
            val svc = bindServiceOrThrow()
            val raw = svc.loadModel(modelId, modelPath, backend.name, contextSize, thinkingMode)
            if (raw.startsWith("OK|")) {
                lastReportedLoadedModelId = modelId
                Result.success(raw.removePrefix("OK|"))
            } else {
                lastReportedLoadedModelId = ""
                Result.failure(IllegalStateException(raw.removePrefix("ERR|")))
            }
        } catch (t: Throwable) {
            lastReportedLoadedModelId = ""
            Result.failure(t)
        } finally {
            crashGuard.markLocalOperationFinished()
        }
    }

    override suspend fun unloadModel(): Result<String> = withContext(Dispatchers.IO) {
        val svc = synchronized(bindLock) { serviceInterface }
        if (svc == null) {
            lastReportedLoadedModelId = ""
            return@withContext Result.success("Tiến trình :inference đang nghỉ (RAM trống).")
        }
        val res = runCatching { svc.unloadModel() }
        lastReportedLoadedModelId = ""
        unbindSafely()
        res.fold(
            onSuccess = { raw -> Result.success(raw.removePrefix("OK|").removePrefix("ERR|")) },
            onFailure = { Result.success("Đã ngắt tiến trình :inference.") }
        )
    }

    override suspend fun cancelOperation() {
        runCatching { serviceInterface?.cancelOperation() }
    }

    override fun generateStream(modelId: String, displayName: String, request: AiRequest): Flow<AiStreamEvent> = flow {
        if (crashGuard.isSafeModeActive()) {
            emit(AiStreamEvent.Error("Safe Mode đang bật — tiến trình AI cục bộ bị vô hiệu hóa cho tới khi bạn thoát Safe Mode."))
            return@flow
        }
        val svc = synchronized(bindLock) { serviceInterface }
        if (svc == null || rawBinder?.isBinderAlive != true) {
            emit(AiStreamEvent.Error("Tiến trình :inference chưa được kết nối hoặc vừa khởi động lại."))
            return@flow
        }

        val reqId = UUID.randomUUID().toString()
        val channel = Channel<AiStreamEvent>(Channel.UNLIMITED)
        activeStreams[reqId] = channel
        currentOperationModelId = modelId
        crashGuard.markLocalOperationStarted(modelId)

        try {
            val historyArr = JSONArray().apply {
                request.recentHistory.takeLast(6).forEach { msg ->
                    put(
                        JSONObject().apply {
                            put("sender", msg.sender.name)
                            put("text", msg.text.take(500))
                        }
                    )
                }
            }
            svc.startGenerate(
                reqId,
                request.userText,
                request.systemPrompt,
                request.memoryContext,
                request.documentContext,
                historyArr.toString(),
                request.maxOutputTokens
            )
            for (ev in channel) {
                emit(ev)
            }
        } catch (t: Throwable) {
            emit(AiStreamEvent.Error("Lỗi giao tiếp Binder với :inference: ${t.message ?: "Mất kết nối"}"))
        } finally {
            activeStreams.remove(reqId)
            channel.close()
            crashGuard.markLocalOperationFinished()
        }
    }

    override suspend fun runMinimalProbe(
        modelId: String,
        modelPath: String,
        backend: LocalComputeBackend,
        contextSize: Int,
        maxOutputTokens: Int
    ): Result<InferenceProbeOutcome> = withContext(Dispatchers.IO) {
        if (crashGuard.isSafeModeActive()) {
            return@withContext Result.failure(
                IllegalStateException("Safe Mode đang bật. Hãy thoát Safe Mode để chạy kiểm thử 32 tokens.")
            )
        }
        val reqId = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<InferenceProbeOutcome>()
        activeProbes[reqId] = deferred
        currentOperationModelId = modelId
        crashGuard.markLocalOperationStarted(modelId)

        try {
            val svc = bindServiceOrThrow()
            svc.runMinimalProbe(reqId, modelId, modelPath, backend.name, contextSize, maxOutputTokens)
            val outcome = withTimeout(75_000L) {
                deferred.await()
            }
            if (outcome.success) {
                lastReportedLoadedModelId = modelId
            }
            Result.success(outcome)
        } catch (t: Throwable) {
            activeProbes.remove(reqId)
            Result.failure(t)
        } finally {
            crashGuard.markLocalOperationFinished()
        }
    }

    override fun isModelLoaded(modelId: String): Boolean {
        val svc = synchronized(bindLock) { serviceInterface } ?: return false
        if (rawBinder?.isBinderAlive != true) return false
        return runCatching { svc.isModelLoaded && svc.activeModelId == modelId }.getOrDefault(false)
    }

    override fun getActiveModelId(): String {
        val svc = synchronized(bindLock) { serviceInterface } ?: return ""
        if (rawBinder?.isBinderAlive != true) return ""
        return runCatching { svc.activeModelId.orEmpty() }.getOrDefault("")
    }

    override fun getNativeHeapAllocatedMb(): Long {
        val svc = synchronized(bindLock) { serviceInterface } ?: return 0L
        if (rawBinder?.isBinderAlive != true) return 0L
        return runCatching { svc.nativeHeapAllocatedMb }.getOrDefault(0L)
    }

    private fun handleProcessDeath(reason: String) {
        val failedModelId = currentOperationModelId.ifBlank { lastReportedLoadedModelId }
        val wasUnexpected = synchronized(bindLock) {
            val hadBinder = rawBinder != null || serviceInterface != null
            if (hadBinder) {
                runCatching { rawBinder?.unlinkToDeath(deathRecipient, 0) }
            }
            rawBinder = null
            serviceInterface = null
            isBoundFlag = false
            lastReportedLoadedModelId = ""
            hadBinder
        }

        connectDeferred?.completeExceptionally(IllegalStateException(reason))
        connectDeferred = null

        activeStreams.values.forEach { ch ->
            ch.trySend(AiStreamEvent.Error(reason))
            ch.close()
        }
        activeStreams.clear()

        activeProbes.values.forEach { def ->
            def.complete(
                InferenceProbeOutcome(
                    success = false,
                    ttftMs = 0L,
                    totalLatencyMs = 0L,
                    tokensPerSec = 0f,
                    ramDeltaMb = 0L,
                    backendUsed = "Tiến trình :inference dừng đột ngột",
                    outputSnippet = "",
                    errorDetail = reason
                )
            )
        }
        activeProbes.clear()

        // CRITICAL: unbind so Android does NOT respawn :inference automatically in a crash loop
        unbindSafely()

        if (wasUnexpected) {
            crashGuard.recordNativeInferenceProcessDeath(failedModelId, reason)
            diagnostics.record("Native Process Death", "ERROR", reason)
            onRemoteProcessDied?.invoke(failedModelId, reason)
        }
    }

    private fun unbindSafely() {
        val shouldUnbind = synchronized(bindLock) {
            val b = isBoundFlag
            isBoundFlag = false
            serviceInterface = null
            rawBinder = null
            b
        }
        if (shouldUnbind) {
            runCatching { context.unbindService(connection) }
        }
    }
}
