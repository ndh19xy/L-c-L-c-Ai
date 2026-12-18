package com.example.data.ai.localengine

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import com.example.data.ai.AiRequest
import com.example.data.ai.AiStreamEvent
import com.example.data.local.OfflineModelDao
import com.example.data.local.SystemLogDao
import com.example.data.models.ModelFileValidator
import com.example.domain.model.ActiveLocalModelState
import com.example.domain.model.BenchmarkRunResult
import com.example.domain.model.DeviceTelemetry
import com.example.domain.model.DiagnosticStepEvent
import com.example.domain.model.LocalComputeBackend
import com.example.domain.model.LocalRuntimeSlotState
import com.example.domain.model.ModelDownloadState
import com.example.domain.model.RobotConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

class ModelLifecycleManager(
    private val context: Context,
    private val offlineModelDao: OfflineModelDao,
    private val logDao: SystemLogDao,
    customDiagnostics: RuntimeDiagnosticsRecorder? = null,
    private val customGemmaProvider: LocalModelProvider? = null,
    private val customQwenProvider: LocalModelProvider? = null,
    customRuntimeChecker: ((LocalRuntimeType) -> Result<String>)? = null,
    val crashGuard: CrashRecoveryGuard? = null,
    customInferenceClient: InferenceServiceClient? = null
) {
    val diagnostics: RuntimeDiagnosticsRecorder = customDiagnostics ?: RuntimeDiagnosticsRecorder(logDao)

    private val useInProcessProviders: Boolean = customGemmaProvider != null || customQwenProvider != null

    private val actionMutex = Mutex()
    private val lifecycleScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var activeProvider: LocalModelProvider? = null

    @Volatile
    private var activeLoadJob: Job? = null

    private val _slotState = MutableStateFlow(ActiveLocalModelState())
    val slotState: StateFlow<ActiveLocalModelState> = _slotState.asStateFlow()

    val runtimeTimeline: StateFlow<List<DiagnosticStepEvent>> = diagnostics.timeline

    val inferenceClient: InferenceServiceClient? = when {
        customInferenceClient != null -> customInferenceClient
        useInProcessProviders -> null
        else -> {
            val guard = crashGuard ?: CrashRecoveryGuard(context)
            RemoteInferenceServiceClient(
                context = context,
                diagnostics = diagnostics,
                crashGuard = guard,
                onRemoteSlotUpdate = { remoteState ->
                    _slotState.value = remoteState
                },
                onRemoteProcessDied = { failedModelId, reason ->
                    handleRemoteInferenceDeath(failedModelId, reason)
                }
            )
        }
    }

    private val runtimeChecker: suspend (LocalRuntimeType) -> Result<String> = { rt ->
        when {
            customRuntimeChecker != null -> customRuntimeChecker.invoke(rt)
            inferenceClient != null -> inferenceClient.verifyRuntime(rt)
            else -> Result.success("Runtime check bypassed (custom test provider)")
        }
    }

    fun activeLocalProvider(): LocalModelProvider? = activeProvider

    fun listBundledNativeLibraries(): List<String> {
        inferenceClient?.let { return it.listBundledNativeLibraries() }
        val nativeDirPath = context.applicationInfo?.nativeLibraryDir ?: return emptyList()
        val dir = File(nativeDirPath)
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles()?.filter { it.name.endsWith(".so") }?.map { it.name }?.sorted() ?: emptyList()
    }

    fun formatDiagnosticsReport(): String = diagnostics.formatTimelineReport()

    fun selectModel(modelId: String) {
        val spec = ModelRegistry.resolveSpec(modelId)
        val current = _slotState.value
        val guard = crashGuard
        val safeModeNote = if (guard?.isSafeModeActive() == true) {
            "Safe Mode đang bật (${guard.state.value.safeModeReason}). Không tự nạp mô hình cục bộ."
        } else {
            current.statusDetailVi
        }
        _slotState.value = current.copy(
            selectedModelId = spec.id,
            selectedModelName = spec.displayName,
            expectedRuntimeLabel = spec.runtimeType.labelVi,
            statusDetailVi = safeModeNote
        )
    }

    suspend fun ensureModelActive(
        targetModelId: String,
        config: RobotConfig,
        telemetry: DeviceTelemetry
    ): Result<String> = withContext(Dispatchers.IO) {
        val spec = ModelRegistry.resolveSpec(targetModelId)

        if (crashGuard?.isSafeModeActive() == true) {
            val reason = crashGuard.state.value.safeModeReason.ifBlank {
                "Safe Mode đang bật để bảo vệ ứng dụng sau sự cố trước đó."
            }
            val msg = "Safe Mode đang bật — tạm khóa nạp ${spec.displayName}. Bấm \"Thoát Safe Mode\" nếu bạn muốn thử lại. ($reason)"
            diagnostics.record("Safe Mode blocked load", "WARN", msg)
            _slotState.value = _slotState.value.copy(
                selectedModelId = spec.id,
                selectedModelName = spec.displayName,
                slotState = LocalRuntimeSlotState.ERROR,
                lastErrorDetail = msg,
                statusDetailVi = msg
            )
            return@withContext Result.failure(IllegalStateException(msg))
        }

        actionMutex.withLock {
            val currentJob = currentCoroutineContext()[Job]
            activeLoadJob = currentJob
            try {
                diagnostics.startNewSession("Nạp ${spec.displayName} (${spec.runtimeType.labelVi})")
                diagnostics.record("Model selected", "INFO", "Đã chọn: ${spec.displayName} ($targetModelId)")
                val runtimeTarget = if (inferenceClient != null) "${spec.runtimeType.labelVi} (:inference)" else spec.runtimeType.labelVi
                diagnostics.record("Runtime selected", "INFO", "Định tuyến bắt buộc -> $runtimeTarget")

                val previousLoadedId = if (activeProvider?.isLoaded() == true) activeProvider?.modelId.orEmpty() else ""
                val previousLoadedName = if (activeProvider?.isLoaded() == true) activeProvider?.displayName ?: "Chưa có mô hình trong RAM" else "Chưa có mô hình trong RAM"
                val previousBackendLabel = if (activeProvider?.isLoaded() == true) activeProvider?.getCapabilities()?.runtimeEngineLabel ?: "Chưa kích hoạt" else "Chưa kích hoạt"
                val safeCtx = effectiveSafeContextSize(config.ai.localContextSize, telemetry)

                _slotState.value = _slotState.value.copy(
                    selectedModelId = spec.id,
                    selectedModelName = spec.displayName,
                    activeModelId = previousLoadedId,
                    activeModelName = previousLoadedName,
                    expectedRuntimeLabel = spec.runtimeType.labelVi,
                    effectiveBackendLabel = previousBackendLabel,
                    slotState = LocalRuntimeSlotState.RUNTIME_CHECK,
                    contextSize = safeCtx,
                    lastErrorDetail = null,
                    statusDetailVi = "Đang kiểm tra thư viện native (${runtimeTarget})..."
                )

                // 1. Runtime preflight check (runs in :inference process when isolated!)
                val rtStart = System.currentTimeMillis()
                val rtRes = runtimeChecker(spec.runtimeType)
                val rtDur = System.currentTimeMillis() - rtStart
                if (rtRes.isFailure) {
                    val err = rtRes.exceptionOrNull() ?: IllegalStateException("Runtime không sẵn sàng")
                    val msg = err.message ?: "Thiếu thư viện native ${spec.runtimeType.labelVi}"
                    diagnostics.persistStep("Native library loaded", "ERROR", msg, rtDur)
                    val failState = if (spec.runtimeType == LocalRuntimeType.LLAMA_CPP && msg.contains("UnsatisfiedLinkError")) {
                        LocalRuntimeSlotState.FILE_ONLY_NO_NATIVE_LLAMA
                    } else {
                        LocalRuntimeSlotState.ERROR
                    }
                    _slotState.value = _slotState.value.copy(
                        slotState = failState,
                        lastErrorDetail = msg,
                        statusDetailVi = msg
                    )
                    return@withLock Result.failure(err)
                }
                diagnostics.record("Native library loaded", "OK", rtRes.getOrDefault("OK"), rtDur)

                // 2. Resolve path from Room or filesDir/models/
                val modelsDir = File(context.filesDir, "models")
                val entity = runCatching { offlineModelDao.getById(targetModelId) }.getOrNull()
                val resolvedPath = entity?.localPath?.takeIf { File(it).exists() }
                    ?: File(modelsDir, spec.defaultFileName).takeIf { it.exists() }?.absolutePath
                    ?: entity?.localPath.orEmpty()

                diagnostics.record(
                    "File path resolved",
                    if (resolvedPath.isNotBlank()) "INFO" else "ERROR",
                    resolvedPath.ifBlank { "Không tìm thấy đường dẫn tệp trong Room hoặc filesDir/models/" }
                )

                if (resolvedPath.isBlank()) {
                    val msg = "Mô hình ${spec.displayName} chưa được tải hoặc nhập tệp cục bộ."
                    diagnostics.persistStep("File verified", "ERROR", msg)
                    _slotState.value = _slotState.value.copy(
                        slotState = LocalRuntimeSlotState.NOT_INSTALLED,
                        lastErrorDetail = msg,
                        statusDetailVi = msg
                    )
                    return@withLock Result.failure(IllegalStateException(msg))
                }

                // 3. Validate header, size, tail readability, and OS mmap
                val valStart = System.currentTimeMillis()
                val validation = ModelFileValidator.validateModelFile(
                    context = context,
                    modelId = targetModelId,
                    modelPath = resolvedPath,
                    cachedSha256 = entity?.verifiedChecksum,
                    computeShaIfMissing = false
                )
                val valDur = System.currentTimeMillis() - valStart
                if (!validation.isValid) {
                    val msg = validation.errorDetailVi ?: "Tệp mô hình không hợp lệ hoặc bị hỏng."
                    diagnostics.persistStep("File verified", "ERROR", msg, valDur)
                    _slotState.value = _slotState.value.copy(
                        slotState = LocalRuntimeSlotState.ERROR,
                        loadedFilePath = resolvedPath,
                        lastErrorDetail = msg,
                        statusDetailVi = msg
                    )
                    return@withLock Result.failure(IllegalStateException(msg))
                }
                diagnostics.record(
                    "File verified",
                    "OK",
                    "${validation.formatLabel} • ${validation.fileSizeBytes / (1024 * 1024)}MB • Bộ nhớ trống ${validation.freeStorageMb}MB",
                    valDur
                )

                if (entity == null || entity.state != ModelDownloadState.READY.name || entity.localPath != validation.resolvedPath) {
                    runCatching {
                        offlineModelDao.upsert(
                            com.example.data.local.OfflineModelEntity(
                                id = targetModelId,
                                state = ModelDownloadState.READY.name,
                                downloadedBytes = validation.fileSizeBytes,
                                totalBytes = validation.fileSizeBytes,
                                localPath = validation.resolvedPath,
                                verifiedChecksum = validation.sha256Hex ?: entity?.verifiedChecksum
                            )
                        )
                    }
                }

                val (availRamMb, totalRamMb) = readLiveRamMb(telemetry)
                diagnostics.record("RAM before loading", "INFO", "$availRamMb / $totalRamMb MB khả dụng")

                val thermalAdjustedBackend = if (
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    telemetry.thermalStatusCode >= PowerManager.THERMAL_STATUS_SEVERE &&
                    config.ai.localBackend == LocalComputeBackend.GPU
                ) {
                    LocalComputeBackend.CPU
                } else {
                    config.ai.localBackend
                }

                _slotState.value = _slotState.value.copy(
                    slotState = LocalRuntimeSlotState.LOADING,
                    activeBackend = thermalAdjustedBackend,
                    effectiveBackendLabel = "Đang khởi tạo ${spec.runtimeType.labelVi} (${thermalAdjustedBackend.labelVi})",
                    contextSize = safeCtx,
                    statusDetailVi = "Đang nạp ${spec.displayName} (ctx=$safeCtx, ${thermalAdjustedBackend.labelVi})..."
                )

                // Branch A: Remote :inference process execution
                val client = inferenceClient
                if (client != null) {
                    val loadRes = client.loadModel(
                        modelId = spec.id,
                        modelPath = validation.resolvedPath,
                        backend = thermalAdjustedBackend,
                        contextSize = safeCtx,
                        thinkingMode = config.ai.localThinkingMode
                    )
                    if (loadRes.isSuccess) {
                        val msg = loadRes.getOrThrow()
                        val remoteProvider = RemoteLocalModelProvider(
                            spec = spec,
                            contextTokens = safeCtx,
                            fileBytes = validation.fileSizeBytes,
                            backendUsed = _slotState.value.effectiveBackendLabel.ifBlank { thermalAdjustedBackend.labelVi },
                            client = client
                        )
                        activeProvider = remoteProvider
                        val readyState = if (spec.runtimeType == LocalRuntimeType.LITERT_LM) {
                            LocalRuntimeSlotState.READY_LITERT_LM
                        } else {
                            LocalRuntimeSlotState.READY_LLAMA_CPP
                        }
                        _slotState.value = ActiveLocalModelState(
                            selectedModelId = spec.id,
                            selectedModelName = spec.displayName,
                            activeModelId = spec.id,
                            activeModelName = spec.displayName,
                            expectedRuntimeLabel = spec.runtimeType.labelVi,
                            slotState = readyState,
                            loadedFilePath = validation.resolvedPath,
                            activeBackend = thermalAdjustedBackend,
                            effectiveBackendLabel = remoteProvider.getCapabilities().runtimeEngineLabel,
                            contextSize = safeCtx,
                            estimatedModelRamMb = remoteProvider.getMemoryUsageMb(),
                            lastErrorDetail = null,
                            statusDetailVi = msg
                        )
                        diagnostics.persistStep("Ready in RAM", "OK", msg)
                        return@withLock Result.success(msg)
                    } else {
                        val err = loadRes.exceptionOrNull() ?: IllegalStateException("Không thể nạp ${spec.displayName}")
                        val errMsg = err.message ?: "Không thể nạp ${spec.displayName}"
                        activeProvider = null
                        _slotState.value = ActiveLocalModelState(
                            selectedModelId = spec.id,
                            selectedModelName = spec.displayName,
                            activeModelId = "",
                            activeModelName = "Chưa có mô hình trong RAM",
                            expectedRuntimeLabel = spec.runtimeType.labelVi,
                            slotState = LocalRuntimeSlotState.ERROR,
                            loadedFilePath = validation.resolvedPath,
                            activeBackend = thermalAdjustedBackend,
                            effectiveBackendLabel = "Lỗi ${spec.runtimeType.labelVi}",
                            contextSize = safeCtx,
                            estimatedModelRamMb = 0L,
                            lastErrorDetail = errMsg,
                            statusDetailVi = errMsg
                        )
                        diagnostics.persistStep("Model load failed", "ERROR", errMsg)
                        return@withLock Result.failure(err)
                    }
                }

                // Branch B: Custom injected test providers
                val targetProvider: LocalModelProvider = when (spec.runtimeType) {
                    LocalRuntimeType.LITERT_LM -> customGemmaProvider!!
                    LocalRuntimeType.LLAMA_CPP -> customQwenProvider!!
                }
                val currentActive = activeProvider
                if (currentActive != null && currentActive !== targetProvider) {
                    val unloadStart = System.currentTimeMillis()
                    _slotState.value = _slotState.value.copy(
                        slotState = LocalRuntimeSlotState.UNLOADING,
                        statusDetailVi = "Đang giải phóng ${currentActive.displayName} khỏi RAM..."
                    )
                    runCatching { currentActive.cancel() }
                    runCatching { currentActive.unloadModel() }
                    activeProvider = null
                    System.gc()
                    diagnostics.record(
                        "Previous model unloaded",
                        "OK",
                        "Đã xả ${currentActive.displayName} khỏi RAM",
                        System.currentTimeMillis() - unloadStart
                    )
                } else if (currentActive == null) {
                    diagnostics.record("Previous model unloaded", "INFO", "Slot RAM đang trống (bỏ qua UNLOADING)")
                }

                val loadRes = targetProvider.loadModel(
                    modelPath = validation.resolvedPath,
                    backend = thermalAdjustedBackend,
                    contextSize = safeCtx,
                    thinkingMode = config.ai.localThinkingMode
                )

                if (loadRes.isSuccess) {
                    val msg = loadRes.getOrThrow()
                    activeProvider = targetProvider
                    val engineLabel = targetProvider.getCapabilities().runtimeEngineLabel
                    _slotState.value = ActiveLocalModelState(
                        selectedModelId = spec.id,
                        selectedModelName = spec.displayName,
                        activeModelId = spec.id,
                        activeModelName = targetProvider.displayName,
                        expectedRuntimeLabel = spec.runtimeType.labelVi,
                        slotState = targetProvider.getRuntimeSlotState(),
                        loadedFilePath = validation.resolvedPath,
                        activeBackend = thermalAdjustedBackend,
                        effectiveBackendLabel = engineLabel,
                        contextSize = targetProvider.getCapabilities().defaultContextTokens,
                        estimatedModelRamMb = targetProvider.getMemoryUsageMb(),
                        lastErrorDetail = null,
                        statusDetailVi = msg
                    )
                    diagnostics.persistStep("Ready in RAM", "OK", msg)
                    return@withLock Result.success(msg)
                } else {
                    val err = loadRes.exceptionOrNull() ?: IllegalStateException("Không thể nạp ${spec.displayName}")
                    val errMsg = err.message ?: "Không thể nạp ${spec.displayName}"
                    activeProvider = null
                    _slotState.value = ActiveLocalModelState(
                        selectedModelId = spec.id,
                        selectedModelName = spec.displayName,
                        activeModelId = "",
                        activeModelName = "Chưa có mô hình trong RAM",
                        expectedRuntimeLabel = spec.runtimeType.labelVi,
                        slotState = LocalRuntimeSlotState.ERROR,
                        loadedFilePath = validation.resolvedPath,
                        activeBackend = thermalAdjustedBackend,
                        effectiveBackendLabel = "Lỗi ${spec.runtimeType.labelVi}",
                        contextSize = safeCtx,
                        estimatedModelRamMb = 0L,
                        lastErrorDetail = errMsg,
                        statusDetailVi = errMsg
                    )
                    diagnostics.persistStep("Model load failed", "ERROR", errMsg)
                    return@withLock Result.failure(err)
                }
            } catch (ce: CancellationException) {
                runCatching { inferenceClient?.cancelOperation() }
                activeProvider = null
                _slotState.value = _slotState.value.copy(
                    activeModelId = "",
                    activeModelName = "Chưa có mô hình trong RAM",
                    slotState = LocalRuntimeSlotState.UNLOADED,
                    effectiveBackendLabel = "Đã hủy nạp",
                    estimatedModelRamMb = 0L,
                    lastErrorDetail = null,
                    statusDetailVi = "Đã hủy thao tác nạp ${spec.displayName}."
                )
                diagnostics.record("Operation cancelled", "WARN", "Đã hủy nạp ${spec.displayName}.")
                return@withLock Result.failure(ce)
            } catch (t: Throwable) {
                activeProvider = null
                val msg = t.message ?: "Lỗi bất ngờ khi nạp ${spec.displayName}."
                _slotState.value = _slotState.value.copy(
                    activeModelId = "",
                    activeModelName = "Chưa có mô hình trong RAM",
                    slotState = LocalRuntimeSlotState.ERROR,
                    effectiveBackendLabel = "Lỗi ${spec.runtimeType.labelVi}",
                    estimatedModelRamMb = 0L,
                    lastErrorDetail = msg,
                    statusDetailVi = msg
                )
                diagnostics.persistStep("Model load failed", "ERROR", msg)
                return@withLock Result.failure(t)
            } finally {
                if (activeLoadJob === currentJob) {
                    activeLoadJob = null
                }
            }
        }
    }

    /**
     * Standalone Minimal Probe (context = 1024, maxOutputTokens = 32, CPU-first AUTO).
     * Runs inside isolated :inference process in production, with Eye Engine paused by ViewModel.
     */
    suspend fun runStandaloneMinimalProbe(
        targetModelId: String,
        config: RobotConfig,
        telemetry: DeviceTelemetry
    ): List<BenchmarkRunResult> = withContext(Dispatchers.IO) {
        val spec = ModelRegistry.resolveSpec(targetModelId)
        if (crashGuard?.isSafeModeActive() == true) {
            return@withContext listOf(
                BenchmarkRunResult(
                    engineId = spec.id,
                    engineName = spec.displayName,
                    promptLabelVi = "Kiểm thử CPU tối thiểu (ctx=1024, 32 tokens)",
                    ttftMs = 0L,
                    totalLatencyMs = 0L,
                    tokensPerSec = 0f,
                    ramDeltaMb = 0L,
                    executedOnDevice = false,
                    noteVi = "Safe Mode đang bật — không chạy kiểm thử native cho tới khi bạn bấm \"Thoát Safe Mode\"."
                )
            )
        }

        val modelsDir = File(context.filesDir, "models")
        val entity = runCatching { offlineModelDao.getById(targetModelId) }.getOrNull()
        val resolvedPath = entity?.localPath?.takeIf { File(it).exists() }
            ?: File(modelsDir, spec.defaultFileName).takeIf { it.exists() }?.absolutePath
            ?: entity?.localPath.orEmpty()

        if (resolvedPath.isBlank()) {
            return@withContext listOf(
                BenchmarkRunResult(
                    engineId = spec.id,
                    engineName = spec.displayName,
                    promptLabelVi = "Kiểm tra tệp mô hình",
                    ttftMs = 0L,
                    totalLatencyMs = 0L,
                    tokensPerSec = 0f,
                    ramDeltaMb = 0L,
                    executedOnDevice = false,
                    noteVi = "Chưa có tệp ${spec.defaultFileName} trên máy."
                )
            )
        }

        val validation = ModelFileValidator.validateModelFile(
            context = context,
            modelId = targetModelId,
            modelPath = resolvedPath,
            cachedSha256 = entity?.verifiedChecksum,
            computeShaIfMissing = false
        )
        if (!validation.isValid) {
            return@withContext listOf(
                BenchmarkRunResult(
                    engineId = spec.id,
                    engineName = spec.displayName,
                    promptLabelVi = "Kiểm tra tệp mô hình",
                    ttftMs = 0L,
                    totalLatencyMs = 0L,
                    tokensPerSec = 0f,
                    ramDeltaMb = 0L,
                    executedOnDevice = false,
                    noteVi = validation.errorDetailVi ?: "Tệp mô hình không hợp lệ."
                )
            )
        }

        val client = inferenceClient
        if (client != null) {
            val probeBackend = if (config.ai.localBackend == LocalComputeBackend.GPU) LocalComputeBackend.GPU else LocalComputeBackend.CPU
            val res = client.runMinimalProbe(
                modelId = spec.id,
                modelPath = validation.resolvedPath,
                backend = probeBackend,
                contextSize = 1024,
                maxOutputTokens = 32
            )
            return@withContext res.fold(
                onSuccess = { out ->
                    if (out.success) {
                        val remoteProvider = RemoteLocalModelProvider(
                            spec = spec,
                            contextTokens = 1024,
                            fileBytes = validation.fileSizeBytes,
                            backendUsed = out.backendUsed,
                            client = client
                        )
                        activeProvider = remoteProvider
                        val readyState = if (spec.runtimeType == LocalRuntimeType.LITERT_LM) {
                            LocalRuntimeSlotState.READY_LITERT_LM
                        } else {
                            LocalRuntimeSlotState.READY_LLAMA_CPP
                        }
                        _slotState.value = ActiveLocalModelState(
                            selectedModelId = spec.id,
                            selectedModelName = spec.displayName,
                            activeModelId = spec.id,
                            activeModelName = spec.displayName,
                            expectedRuntimeLabel = spec.runtimeType.labelVi,
                            slotState = readyState,
                            loadedFilePath = validation.resolvedPath,
                            activeBackend = probeBackend,
                            effectiveBackendLabel = out.backendUsed,
                            contextSize = 1024,
                            estimatedModelRamMb = remoteProvider.getMemoryUsageMb(),
                            lastErrorDetail = null,
                            statusDetailVi = "Kiểm thử tối thiểu thành công (${out.backendUsed} • ctx=1024 • 32 tokens)."
                        )
                    } else {
                        _slotState.value = _slotState.value.copy(
                            slotState = LocalRuntimeSlotState.ERROR,
                            lastErrorDetail = out.errorDetail,
                            statusDetailVi = out.errorDetail.ifBlank { "Kiểm thử tối thiểu thất bại." }
                        )
                    }
                    listOf(
                        BenchmarkRunResult(
                            engineId = spec.id,
                            engineName = spec.displayName,
                            promptLabelVi = "Kiểm thử độc lập (${probeBackend.labelVi} • ctx=1024 • 32 tokens)",
                            ttftMs = out.ttftMs,
                            totalLatencyMs = out.totalLatencyMs,
                            tokensPerSec = out.tokensPerSec,
                            ramDeltaMb = out.ramDeltaMb,
                            executedOnDevice = out.success,
                            noteVi = if (out.success) {
                                "Backend: ${out.backendUsed} • Phản hồi: \"${out.outputSnippet}\""
                            } else {
                                out.errorDetail.ifBlank { "Không sinh được token hợp lệ." }
                            }
                        )
                    )
                },
                onFailure = { err ->
                    listOf(
                        BenchmarkRunResult(
                            engineId = spec.id,
                            engineName = spec.displayName,
                            promptLabelVi = "Kiểm thử độc lập (ctx=1024 • 32 tokens)",
                            ttftMs = 0L,
                            totalLatencyMs = 0L,
                            tokensPerSec = 0f,
                            ramDeltaMb = 0L,
                            executedOnDevice = false,
                            noteVi = err.message ?: "Lỗi kết nối tiến trình :inference."
                        )
                    )
                }
            )
        }

        // In-process fallback (for Robolectric unit tests)
        val minimalCfg = config.copy(
            ai = config.ai.copy(
                localBackend = LocalComputeBackend.CPU,
                localContextSize = 1024,
                localThinkingMode = false
            )
        )
        val loadRes = ensureModelActive(spec.id, minimalCfg, telemetry)
        if (loadRes.isFailure) {
            return@withContext listOf(
                BenchmarkRunResult(
                    engineId = spec.id,
                    engineName = spec.displayName,
                    promptLabelVi = "Kiểm thử độc lập (ctx=1024 • 32 tokens)",
                    ttftMs = 0L,
                    totalLatencyMs = 0L,
                    tokensPerSec = 0f,
                    ramDeltaMb = 0L,
                    executedOnDevice = false,
                    noteVi = loadRes.exceptionOrNull()?.message ?: "Không thể nạp mô hình."
                )
            )
        }
        return@withContext ModelBenchmarkEngine(this@ModelLifecycleManager).runVietnameseSuite(spec.id, maxOutputTokens = 32)
    }

    fun cancelActiveOperation() {
        val jobToCancel = activeLoadJob
        _slotState.value = _slotState.value.copy(
            slotState = LocalRuntimeSlotState.CANCELLING,
            statusDetailVi = "Đang hủy thao tác nạp / suy luận..."
        )
        lifecycleScope.launch {
            runCatching { inferenceClient?.cancelOperation() }
            runCatching { activeProvider?.cancel() }
            runCatching { customGemmaProvider?.cancel() }
            runCatching { customQwenProvider?.cancel() }
        }
        jobToCancel?.cancel()
        diagnostics.record("Cancel requested", "WARN", "Người dùng đã yêu cầu hủy thao tác runtime.")
    }

    suspend fun unloadActiveModel(): String = withContext(Dispatchers.IO) {
        activeLoadJob?.cancel()
        actionMutex.withLock {
            val client = inferenceClient
            if (client != null) {
                val prevName = _slotState.value.activeModelName
                val res = client.unloadModel()
                activeProvider = null
                _slotState.value = _slotState.value.copy(
                    activeModelId = "",
                    activeModelName = "Chưa có mô hình trong RAM",
                    slotState = LocalRuntimeSlotState.UNLOADED,
                    effectiveBackendLabel = "Chưa kích hoạt",
                    loadedFilePath = null,
                    estimatedModelRamMb = 0L,
                    lastErrorDetail = null,
                    statusDetailVi = "Slot RAM :inference đã được giải phóng."
                )
                diagnostics.persistStep("RAM Unload", "OK", res.getOrDefault("Đã giải phóng $prevName"))
                return@withLock res.getOrDefault("Đã giải phóng RAM :inference.")
            }

            val current = activeProvider
            if (current == null) {
                _slotState.value = _slotState.value.copy(
                    activeModelId = "",
                    activeModelName = "Chưa có mô hình trong RAM",
                    slotState = LocalRuntimeSlotState.UNLOADED,
                    effectiveBackendLabel = "Chưa kích hoạt",
                    loadedFilePath = null,
                    estimatedModelRamMb = 0L,
                    lastErrorDetail = null,
                    statusDetailVi = "Slot RAM đang trống (không có mô hình nào đang nạp)."
                )
                diagnostics.record("RAM Unload", "INFO", "Slot RAM vốn đang trống.")
                return@withLock "RAM cục bộ đang trống."
            }
            _slotState.value = _slotState.value.copy(
                slotState = LocalRuntimeSlotState.UNLOADING,
                statusDetailVi = "Đang giải phóng ${current.displayName}..."
            )
            runCatching { current.cancel() }
            runCatching { current.unloadModel() }
            activeProvider = null
            System.gc()
            _slotState.value = _slotState.value.copy(
                activeModelId = "",
                activeModelName = "Chưa có mô hình trong RAM",
                slotState = LocalRuntimeSlotState.UNLOADED,
                effectiveBackendLabel = "Chưa kích hoạt",
                loadedFilePath = null,
                estimatedModelRamMb = 0L,
                lastErrorDetail = null,
                statusDetailVi = "Đã giải phóng ${current.displayName} khỏi RAM."
            )
            diagnostics.persistStep("RAM Unload", "OK", "Đã giải phóng ${current.displayName} khỏi RAM.")
            "Đã giải phóng ${current.displayName} khỏi RAM."
        }
    }

    private fun handleRemoteInferenceDeath(failedModelId: String, reason: String) {
        activeLoadJob?.cancel()
        activeLoadJob = null
        activeProvider = null
        val spec = if (failedModelId.isNotBlank()) ModelRegistry.resolveSpec(failedModelId) else null
        _slotState.value = ActiveLocalModelState(
            selectedModelId = spec?.id ?: _slotState.value.selectedModelId,
            selectedModelName = spec?.displayName ?: _slotState.value.selectedModelName,
            activeModelId = "",
            activeModelName = "Chưa có mô hình trong RAM",
            expectedRuntimeLabel = spec?.runtimeType?.labelVi ?: _slotState.value.expectedRuntimeLabel,
            slotState = LocalRuntimeSlotState.ERROR,
            loadedFilePath = null,
            effectiveBackendLabel = "Tiến trình :inference đã dừng (an toàn UI)",
            contextSize = _slotState.value.contextSize,
            estimatedModelRamMb = 0L,
            lastErrorDetail = reason,
            statusDetailVi = "Tiến trình AI cục bộ (:inference) dừng đột ngột nên giao diện chính vẫn an toàn. Đã bật Safe Mode chống lặp crash."
        )
        lifecycleScope.launch {
            diagnostics.persistStep("Native Process Death", "ERROR", reason)
        }
    }

    private fun effectiveSafeContextSize(requestedCtx: Int, telemetry: DeviceTelemetry): Int {
        val (availMb, _) = readLiveRamMb(telemetry)
        return if (availMb in 1 until 3200L) {
            requestedCtx.coerceIn(1024, 2048)
        } else {
            requestedCtx.coerceIn(1024, 4096)
        }
    }

    private fun readLiveRamMb(telemetry: DeviceTelemetry): Pair<Long, Long> {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        if (am != null) {
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            val avail = info.availMem / (1024L * 1024L)
            val total = info.totalMem / (1024L * 1024L)
            if (total > 0L) return avail to total
        }
        return telemetry.availableRamMb to telemetry.totalRamMb
    }

    fun shutdown() {
        activeLoadJob?.cancel()
        runCatching { (customGemmaProvider as? Gemma4Provider)?.shutdown() }
        runCatching { (customQwenProvider as? Qwen35Provider)?.shutdown() }
    }

    private class RemoteLocalModelProvider(
        private val spec: LocalModelSpec,
        private val contextTokens: Int,
        private val fileBytes: Long,
        private val backendUsed: String,
        private val client: InferenceServiceClient
    ) : LocalModelProvider {
        override val modelId: String = spec.id
        override val displayName: String = spec.displayName
        override val runtimeType: LocalRuntimeType = spec.runtimeType

        override suspend fun loadModel(
            modelPath: String,
            backend: LocalComputeBackend,
            contextSize: Int,
            thinkingMode: Boolean
        ): Result<String> = client.loadModel(spec.id, modelPath, backend, contextSize, thinkingMode)

        override suspend fun unloadModel() {
            client.unloadModel()
        }

        override fun generateStream(request: AiRequest): Flow<AiStreamEvent> =
            client.generateStream(spec.id, spec.displayName, request)

        override suspend fun cancel() {
            client.cancelOperation()
        }

        override fun isLoaded(): Boolean = client.isModelLoaded(spec.id)

        override fun getRuntimeSlotState(): LocalRuntimeSlotState =
            if (!isLoaded()) LocalRuntimeSlotState.UNLOADED
            else if (spec.runtimeType == LocalRuntimeType.LITERT_LM) LocalRuntimeSlotState.READY_LITERT_LM
            else LocalRuntimeSlotState.READY_LLAMA_CPP

        override fun getCapabilities(): LocalModelCapabilities = LocalModelCapabilities(
            modelId = spec.id,
            supportsGpu = true,
            supportsStreaming = true,
            supportsThinkingToggle = spec.runtimeType == LocalRuntimeType.LLAMA_CPP,
            defaultContextTokens = contextTokens,
            runtimeEngineLabel = "${spec.runtimeType.labelVi} • $backendUsed (:inference)"
        )

        override fun getMemoryUsageMb(): Long =
            client.getNativeHeapAllocatedMb().takeIf { it > 0L }
                ?: ((fileBytes / (1024L * 1024L)) + 320L)

        override suspend fun healthCheck(): Result<String> {
            return if (isLoaded()) {
                Result.success("$displayName đang chạy cô lập trong :inference ($backendUsed • ctx $contextTokens).")
            } else {
                Result.failure(IllegalStateException("$displayName chưa sẵn sàng trong :inference."))
            }
        }
    }
}
