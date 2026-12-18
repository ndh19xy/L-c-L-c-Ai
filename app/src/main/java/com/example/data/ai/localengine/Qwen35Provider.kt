package com.example.data.ai.localengine

import android.app.ActivityManager
import android.content.Context
import android.os.Debug
import com.example.data.ai.AiRequest
import com.example.data.ai.AiStreamEvent
import com.example.data.ai.emitToolCallsIfAny
import com.example.domain.model.LocalComputeBackend
import com.example.domain.model.LocalRuntimeSlotState
import com.example.domain.model.MessageSender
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
import net.ladenthin.llama.LlamaIterator
import net.ladenthin.llama.LlamaModel
import net.ladenthin.llama.args.CacheType
import net.ladenthin.llama.args.FlashAttn
import net.ladenthin.llama.args.LoadMode
import net.ladenthin.llama.args.ReasoningFormat
import net.ladenthin.llama.loader.LlamaLoader
import net.ladenthin.llama.parameters.InferenceParameters
import net.ladenthin.llama.parameters.ModelParameters
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import net.ladenthin.llama.value.ChatMessage as LlamaChatMessage

class Qwen35Provider(
    private val context: Context,
    private val diagnostics: RuntimeDiagnosticsRecorder? = null
) : LocalModelProvider {

    override val modelId: String = ModelRegistry.QWEN_3_5_4B_ID
    override val displayName: String = "Qwen3.5-4B (GGUF Q4_K_M)"
    override val runtimeType: LocalRuntimeType = LocalRuntimeType.LLAMA_CPP

    private val handleLock = Any()

    @Volatile
    private var engineExecutor: ExecutorService = newEngineExecutor()

    @Volatile
    private var llamaModel: LlamaModel? = null

    @Volatile
    private var activeIterator: LlamaIterator? = null

    @Volatile
    private var loadedModelPath: String? = null

    @Volatile
    private var loadedBackend: LocalComputeBackend = LocalComputeBackend.AUTO

    @Volatile
    private var effectiveBackendLabel: String = "Chưa nạp"

    @Volatile
    private var slotState: LocalRuntimeSlotState = LocalRuntimeSlotState.UNLOADED

    @Volatile
    private var thinkingEnabled: Boolean = false

    @Volatile
    private var activeContextSize: Int = 2048

    @Volatile
    private var isGenerating: Boolean = false

    private fun newEngineExecutor(): ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "lac-lac-llama-qwen35-${System.currentTimeMillis()}")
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

    private fun ensureNativeInitialized() {
        val nativeDir = context.applicationInfo?.nativeLibraryDir
        if (!nativeDir.isNullOrBlank()) {
            System.setProperty("net.ladenthin.llama.lib.path", nativeDir)
        }
        LlamaLoader.initialize()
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
            return Result.failure(IllegalStateException("Tệp Qwen3.5-4B-Q4_K_M.gguf không tồn tại hoặc không đọc được tại $modelPath"))
        }
        if (!isValidGgufHeader(file)) {
            slotState = LocalRuntimeSlotState.ERROR
            return Result.failure(IllegalStateException("Tệp ${file.name} không có header GGUF hợp lệ."))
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

        if (loadedModelPath == file.absolutePath &&
            llamaModel != null &&
            loadedBackend == backend &&
            activeContextSize == safeCtxSize &&
            thinkingEnabled == thinkingMode
        ) {
            slotState = LocalRuntimeSlotState.READY_LLAMA_CPP
            diagnostics?.record("Model already loaded", "OK", "Tái sử dụng $displayName ($effectiveBackendLabel, ctx=$safeCtxSize)")
            return Result.success("Đã sẵn sàng: $displayName ($effectiveBackendLabel • ctx $safeCtxSize)")
        }

        unloadModel()

        if (availMb in 1 until 1400L) {
            slotState = LocalRuntimeSlotState.ERROR
            val err = "RAM khả dụng quá thấp (${availMb}MB < 1400MB) để nạp Qwen3.5-4B trên Z Flip 5."
            diagnostics?.record("RAM before loading", "ERROR", err)
            return Result.failure(IllegalStateException(err))
        }

        try {
            ensureNativeInitialized()
            diagnostics?.record("Native library loaded", "OK", "llama.cpp JNI (${LlamaModel.getLlamaCppBuildInfo().take(80)})")
        } catch (e: UnsatisfiedLinkError) {
            slotState = LocalRuntimeSlotState.ERROR
            val msg = "UnsatisfiedLinkError khi nạp llama.cpp JNI: ${e.message}"
            diagnostics?.record("Native library loaded", "ERROR", msg)
            return Result.failure(IllegalStateException(msg, e))
        } catch (t: Throwable) {
            slotState = LocalRuntimeSlotState.ERROR
            val msg = "Lỗi khởi tạo llama.cpp JNI: ${t.message}"
            diagnostics?.record("Native library loaded", "ERROR", msg)
            return Result.failure(IllegalStateException(msg, t))
        }

        val totalCores = Runtime.getRuntime().availableProcessors()
        val cpuThreads = (totalCores / 2).coerceIn(4, 6)

        val candidates: List<Pair<Int, String>> = when (backend) {
            LocalComputeBackend.CPU -> listOf(
                0 to "CPU ARM64 (${cpuThreads}/${totalCores} luồng)"
            )
            LocalComputeBackend.AUTO -> listOf(
                0 to "CPU ARM64 Auto (${cpuThreads}/${totalCores} luồng)"
            )
            LocalComputeBackend.GPU -> listOf(
                24 to "OpenCL GPU (Adreno)",
                0 to "CPU ARM64 (Fallback sau lỗi GPU)"
            )
        }

        var lastErr: Throwable? = null
        for ((gpuLayers, label) in candidates) {
            val stepStart = System.currentTimeMillis()
            val nativeBeforeMb = Debug.getNativeHeapAllocatedSize() / (1024L * 1024L)
            slotState = LocalRuntimeSlotState.LOADING
            diagnostics?.record(
                "Model loading started",
                "INFO",
                "Nạp Qwen3.5-4B GGUF với $label (ctx=$safeCtxSize, freeRAM=${availMb}MB, nativeHeap=${nativeBeforeMb}MB)"
            )

            val attemptRes = runCatching {
                val timeoutMs = if (gpuLayers > 0) 35_000L else 55_000L
                withTimeout(timeoutMs) {
                    withContext(ensureExecutor().asCoroutineDispatcher()) {
                        val params = ModelParameters()
                            .setModel(file.absolutePath)
                            .setCtxSize(safeCtxSize)
                            .setThreads(cpuThreads)
                            .setThreadsBatch(cpuThreads)
                            .setParallel(1)
                            .setGpuLayers(gpuLayers)
                            .setLoadMode(LoadMode.MMAP)
                            .setCacheTypeK(CacheType.Q8_0)
                            .setCacheTypeV(CacheType.Q8_0)
                            .setFlashAttn(FlashAttn.ON)
                            .enableJinja()
                            .setReasoningFormat(if (thinkingMode) ReasoningFormat.AUTO else ReasoningFormat.NONE)
                            .setReasoningBudget(if (thinkingMode) 256 else 0)
                            .disableLog()

                        val created = LlamaModel(params)
                        val loadDur = System.currentTimeMillis() - stepStart
                        val nativeAfterMb = Debug.getNativeHeapAllocatedSize() / (1024L * 1024L)
                        diagnostics?.record("Model loading completed", "OK", "LlamaModel GGUF nạp xong ($label • nativeHeap=${nativeAfterMb}MB)", loadDur)
                        slotState = LocalRuntimeSlotState.INITIALIZING
                        diagnostics?.record("Context initialized", "OK", "ctx=$safeCtxSize, KV=Q8_0, mmap=ON ($label)", 0L)
                        diagnostics?.record("Session initialized", "OK", "Jinja chat session ready ($label)", 0L)
                        created
                    }
                }
            }

            if (attemptRes.isSuccess) {
                synchronized(handleLock) {
                    llamaModel = attemptRes.getOrThrow()
                    loadedModelPath = file.absolutePath
                    loadedBackend = backend
                    effectiveBackendLabel = label
                    thinkingEnabled = thinkingMode
                    activeContextSize = safeCtxSize
                    slotState = LocalRuntimeSlotState.READY_LLAMA_CPP
                }
                return Result.success("Đã nạp $displayName ($label • ctx $safeCtxSize)")
            } else {
                val err = attemptRes.exceptionOrNull()
                lastErr = err
                if (err is CancellationException) throw err
                val dur = System.currentTimeMillis() - stepStart
                diagnostics?.record(
                    "Backend attempt failed",
                    "WARN",
                    "$label thất bại sau ${dur}ms: ${err?.javaClass?.simpleName}: ${err?.message ?: "Timeout/Unknown"}",
                    dur
                )
                if (err?.message?.contains("Timed out", ignoreCase = true) == true) {
                    runCatching { engineExecutor.shutdownNow() }
                    engineExecutor = newEngineExecutor()
                }
            }
        }

        slotState = LocalRuntimeSlotState.ERROR
        val errMsg = lastErr?.message ?: "Không thể khởi tạo llama.cpp cho Qwen3.5-4B."
        diagnostics?.record("Error stack trace", "ERROR", lastErr?.stackTraceToString()?.take(360) ?: errMsg)
        return Result.failure(lastErr ?: IllegalStateException(errMsg))
    }

    override suspend fun unloadModel() {
        slotState = LocalRuntimeSlotState.UNLOADING
        if (isGenerating) {
            slotState = LocalRuntimeSlotState.CANCELLING
            runCatching { activeIterator?.cancel() }
            var waited = 0L
            while (isGenerating && waited < 8_000L) {
                delay(80L)
                waited += 80L
            }
        }
        if (isGenerating) {
            slotState = LocalRuntimeSlotState.ERROR
            diagnostics?.record("Previous model unloaded", "WARN", "Không giải phóng LlamaModel vì native thread chưa dừng sau 8s.")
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
        diagnostics?.record("Previous model unloaded", "OK", "Đã giải phóng Qwen3.5-4B khỏi RAM.")
    }

    override fun generateStream(request: AiRequest): Flow<AiStreamEvent> = flow {
        val model = synchronized(handleLock) { llamaModel }
        if (model == null || !slotState.isReadyInRam) {
            emit(AiStreamEvent.Error("Qwen3.5-4B (GGUF) chưa được nạp vào RAM."))
            return@flow
        }

        val startMs = System.currentTimeMillis()
        var firstTokenMs = 0L
        val fullBuffer = StringBuilder()
        var generatedTokens = 0
        val maxPredict = request.maxOutputTokens.coerceIn(16, 1024)
        var stoppedAtLimit = false

        try {
            slotState = LocalRuntimeSlotState.GENERATING
            val chatMessages = buildList {
                val sys = request.systemPrompt.trim().take(2000)
                if (sys.isNotBlank()) {
                    add(LlamaChatMessage("system", sys))
                }
                val contextNotice = buildString {
                    if (request.memoryContext.isNotBlank()) {
                        append("Ký ức cá nhân:\n").append(request.memoryContext.take(600)).append('\n')
                    }
                    if (request.documentContext.isNotBlank()) {
                        append("Tài liệu liên quan:\n").append(request.documentContext.take(600))
                    }
                }.trim()
                if (contextNotice.isNotBlank()) {
                    add(LlamaChatMessage("system", contextNotice))
                }
                request.recentHistory
                    .filter { it.sender == MessageSender.USER || it.sender == MessageSender.ROBOT }
                    .takeLast(4)
                    .forEach { msg ->
                        val role = if (msg.sender == MessageSender.USER) "user" else "assistant"
                        val text = msg.text.trim().take(500)
                        if (text.isNotBlank()) {
                            add(LlamaChatMessage(role, text))
                        }
                    }
                add(LlamaChatMessage("user", request.userText.trim()))
            }

            val inferParams = InferenceParameters.empty()
                .withMessages(chatMessages)
                .withNPredict(maxPredict)
                .withTemperature(if (thinkingEnabled) 0.6f else 0.7f)
                .withTopP(0.92f)
                .withTopK(24)
                .withRepeatPenalty(1.08f)
                .withReasoningFormat(if (thinkingEnabled) ReasoningFormat.AUTO else ReasoningFormat.NONE)
                .withReasoningBudgetTokens(if (thinkingEnabled) 256 else 0)

            isGenerating = true
            try {
                model.generateChat(inferParams).use { iterable ->
                    val iterator = iterable.iterator()
                    activeIterator = iterator
                    while (iterator.hasNext()) {
                        if (!currentCoroutineContext().isActive) {
                            runCatching { iterator.cancel() }
                            break
                        }
                        val out = iterator.next()
                        val chunk = out.text ?: ""
                        if (chunk.isNotEmpty()) {
                            if (firstTokenMs == 0L) {
                                firstTokenMs = System.currentTimeMillis()
                                diagnostics?.record(
                                    "First token generated",
                                    "OK",
                                    "Qwen3.5-4B ($effectiveBackendLabel)",
                                    firstTokenMs - startMs
                                )
                            }
                            generatedTokens++
                            fullBuffer.append(chunk)
                            emit(AiStreamEvent.Token(chunk))
                        }
                        if (generatedTokens >= maxPredict) {
                            stoppedAtLimit = true
                            runCatching { iterator.cancel() }
                            break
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
            val cleaned = StructuredOutputValidator.sanitizeForUserAndTts(
                fullBuffer.toString(),
                stripThinking = true
            )
            val estTokens = generatedTokens.toFloat().coerceAtLeast((cleaned.length / 4f).coerceAtLeast(1f))
            val tps = estTokens / (elapsedMs / 1000f)

            diagnostics?.record(
                "Inference completed",
                "OK",
                "Qwen3.5-4B ($effectiveBackendLabel): $generatedTokens tokens, ${"%.1f".format(tps)} tok/s",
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
                    engineLabel = "Local • Qwen3.5-4B ($effectiveBackendLabel)"
                )
            )
        } catch (ce: CancellationException) {
            slotState = LocalRuntimeSlotState.CANCELLING
            runCatching { activeIterator?.cancel() }
            throw ce
        } catch (t: Throwable) {
            slotState = LocalRuntimeSlotState.ERROR
            diagnostics?.record("Error stack trace", "ERROR", "Qwen3.5 inference error: ${t.message}")
            emit(AiStreamEvent.Error("Lỗi suy luận Qwen3.5-4B (llama.cpp): ${t.message ?: "Không xác định"}"))
        } finally {
            activeIterator = null
            isGenerating = false
            if (synchronized(handleLock) { llamaModel } != null &&
                (slotState == LocalRuntimeSlotState.GENERATING || slotState == LocalRuntimeSlotState.CANCELLING)
            ) {
                slotState = LocalRuntimeSlotState.READY_LLAMA_CPP
            }
        }
    }.flowOn(ensureExecutor().asCoroutineDispatcher())

    override suspend fun cancel() {
        if (isGenerating) {
            slotState = LocalRuntimeSlotState.CANCELLING
        }
        runCatching { activeIterator?.cancel() }
    }

    override fun isLoaded(): Boolean = synchronized(handleLock) { llamaModel != null } && slotState.isReadyInRam

    override fun getRuntimeSlotState(): LocalRuntimeSlotState = slotState

    override fun getCapabilities(): LocalModelCapabilities {
        return LocalModelCapabilities(
            modelId = modelId,
            supportsGpu = true,
            supportsStreaming = true,
            supportsThinkingToggle = true,
            defaultContextTokens = activeContextSize,
            runtimeEngineLabel = if (isLoaded()) "llama.cpp 6.0 ($effectiveBackendLabel)" else "llama.cpp JNI (ARM64)"
        )
    }

    override fun getMemoryUsageMb(): Long {
        if (!isLoaded()) return 0L
        val len = loadedModelPath?.let { File(it).length() } ?: 0L
        return if (len > 0L) (len / (1024L * 1024L)) + 360L else 3100L
    }

    override suspend fun healthCheck(): Result<String> = withContext(ensureExecutor().asCoroutineDispatcher()) {
        if (synchronized(handleLock) { llamaModel != null } && slotState.isReadyInRam) {
            Result.success("llama.cpp Qwen3.5-4B đang hoạt động ($effectiveBackendLabel • ctx $activeContextSize).")
        } else {
            Result.failure(IllegalStateException("Qwen3.5-4B chưa được nạp vào RAM."))
        }
    }

    private fun releaseLocked() {
        synchronized(handleLock) {
            runCatching { activeIterator?.close() }
            activeIterator = null
            runCatching { llamaModel?.close() }
            llamaModel = null
            loadedModelPath = null
            effectiveBackendLabel = "Chưa nạp"
        }
    }

    fun shutdown() {
        runCatching { engineExecutor.shutdownNow() }
    }

    private fun isValidGgufHeader(file: File): Boolean {
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val magic = ByteArray(4)
                if (raf.read(magic) < 4) return false
                magic[0] == 'G'.code.toByte() &&
                    magic[1] == 'G'.code.toByte() &&
                    magic[2] == 'U'.code.toByte() &&
                    magic[3] == 'F'.code.toByte()
            }
        }.getOrDefault(false)
    }
}
