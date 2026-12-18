package com.example.data.ai.localengine

import android.os.Debug
import com.example.data.ai.AiRequest
import com.example.data.ai.AiStreamEvent
import com.example.domain.model.BenchmarkRunResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ModelBenchmarkEngine(
    private val lifecycleManager: ModelLifecycleManager
) {
    private val suite = listOf(
        "Giao tiếp Tiếng Việt (tối đa 64 tokens)" to "Xin chào, hãy giới thiệu bản thân bằng tiếng Việt trong hai câu.",
        "Lập kế hoạch ngắn (tối đa 64 tokens)" to "Liệt kê 3 bước ngắn hoàn thành công việc chiều nay bằng tiếng Việt.",
        "Tóm tắt 1 câu (tối đa 64 tokens)" to "Tóm tắt trong 1 câu: Anh Hiếu đang kiểm tra mô hình AI offline trên Z Flip 5."
    )

    suspend fun runVietnameseSuite(
        modelId: String,
        maxOutputTokens: Int = 32
    ): List<BenchmarkRunResult> = withContext(Dispatchers.Default) {
        val active = lifecycleManager.activeLocalProvider()
        if (active == null || active.modelId != modelId || !active.isLoaded()) {
            val statusReason = when (modelId) {
                ModelRegistry.QWEN_3_5_4B_ID ->
                    "Mô hình Qwen3.5-4B (GGUF) chưa được nạp vào RAM. Vui lòng chọn \"Chọn & Nạp\" trước khi chạy kiểm thử tối thiểu."
                else ->
                    "Mô hình Gemma 4 E2B (.litertlm) chưa được nạp vào RAM. Vui lòng bấm \"Chọn & Nạp\" trước khi chạy kiểm thử tối thiểu."
            }
            return@withContext listOf(
                BenchmarkRunResult(
                    engineId = modelId,
                    engineName = ModelRegistry.resolveSpec(modelId).displayName,
                    promptLabelVi = "Kiểm tra sẵn sàng Runtime",
                    ttftMs = 0L,
                    totalLatencyMs = 0L,
                    tokensPerSec = 0f,
                    ramDeltaMb = 0L,
                    executedOnDevice = false,
                    noteVi = statusReason
                )
            )
        }

        val results = mutableListOf<BenchmarkRunResult>()
        val backendUsed = active.getCapabilities().runtimeEngineLabel
        val safeMax = maxOutputTokens.coerceIn(16, 64)
        for ((label, prompt) in suite.take(1)) {
            val ramBefore = Debug.getNativeHeapAllocatedSize() / (1024L * 1024L)
            val startMs = System.currentTimeMillis()
            var firstTokenMs = 0L
            var finalTps = 0f
            var errMsg: String? = null
            var replyText = ""

            val req = AiRequest(
                userText = prompt,
                recentHistory = emptyList(),
                systemPrompt = "Bạn là Lạc Lạc, trợ lý AI tiếng Việt ngắn gọn, tự nhiên.",
                maxOutputTokens = safeMax
            )
            active.generateStream(req).collect { ev ->
                when (ev) {
                    is AiStreamEvent.Token -> {
                        if (firstTokenMs == 0L) {
                            firstTokenMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                        }
                    }
                    is AiStreamEvent.Completed -> {
                        finalTps = ev.tokensPerSec
                        replyText = ev.fullText.trim()
                    }
                    is AiStreamEvent.Error -> {
                        errMsg = ev.messageVi
                    }
                    else -> Unit
                }
            }
            val totalMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val ramAfter = Debug.getNativeHeapAllocatedSize() / (1024L * 1024L)
            val snippet = replyText.replace('\n', ' ').take(90)

            results.add(
                BenchmarkRunResult(
                    engineId = active.modelId,
                    engineName = active.displayName,
                    promptLabelVi = label,
                    ttftMs = if (firstTokenMs > 0L) firstTokenMs else totalMs,
                    totalLatencyMs = totalMs,
                    tokensPerSec = finalTps,
                    ramDeltaMb = (ramAfter - ramBefore).coerceAtLeast(0L),
                    executedOnDevice = errMsg == null && replyText.isNotBlank(),
                    noteVi = errMsg ?: "Backend: $backendUsed • Phản hồi: \"$snippet\""
                )
            )
        }
        results
    }
}
