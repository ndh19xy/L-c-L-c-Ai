package com.example.data.ai

import com.example.domain.model.ChatMessage
import com.example.domain.model.PersonalityPreset
import com.example.domain.model.RobotConfig
import kotlinx.coroutines.flow.Flow

data class AiRequest(
    val userText: String,
    val recentHistory: List<ChatMessage>,
    val systemPrompt: String,
    val memoryContext: String = "",
    val documentContext: String = "",
    val imageBase64Jpeg: String? = null,
    val toolDescriptions: String = "",
    val maxOutputTokens: Int = 512
)

sealed interface AiStreamEvent {
    data class Token(val text: String) : AiStreamEvent
    data class ToolCall(val toolName: String, val argsJson: String) : AiStreamEvent
    data class Completed(
        val fullText: String,
        val latencyMs: Long,
        val tokensPerSec: Float,
        val engineLabel: String
    ) : AiStreamEvent

    data class Error(val messageVi: String) : AiStreamEvent
}

interface AIProvider {
    val providerId: String
    val displayName: String
    val isOnline: Boolean

    fun generateStreaming(request: AiRequest): Flow<AiStreamEvent>
    suspend fun testConnection(): Result<String>
}

object SystemPromptBuilder {
    fun build(
        config: RobotConfig,
        memoryContext: String,
        docContext: String,
        toolDescriptions: String,
        agentContext: String = ""
    ): String {
        val p = config.personality
        val preset = PersonalityPreset.entries.firstOrNull { it.id == p.presetId } ?: PersonalityPreset.CUTE_BABY
        val basePersona = if (p.presetId == PersonalityPreset.CUSTOM.id && p.customSystemPrompt.isNotBlank()) {
            p.customSystemPrompt
        } else {
            listOf(preset.defaultPromptVi, p.customSystemPrompt).filter { it.isNotBlank() }.joinToString("\n")
        }

        val lengthGuide = when {
            p.verbosity < 0.33f -> "Trả lời thật ngắn gọn, súc tích (1-2 câu)."
            p.verbosity > 0.7f -> "Giải thích đầy đủ, chi tiết và có ví dụ rõ ràng."
            else -> "Trả lời vừa phải, tự nhiên như hội thoại giọng nói (2-4 câu)."
        }

        val humorGuide = when {
            p.humorLevel > 0.65f -> "Thêm nét dí dỏm, vui tươi tự nhiên."
            p.humorLevel < 0.2f -> "Giữ thái độ nghiêm túc, chuẩn mực."
            else -> "Thỉnh thoảng thân thiện, nhẹ nhàng."
        }

        return buildString {
            appendLine("Bạn là ${config.wake.robotName} (Lạc Lạc AI — Autonomous Personal Agent dành riêng cho ${p.userName}), chạy trên Samsung Galaxy Z Flip 5.")
            appendLine("Xưng hô: tự xưng là '${p.robotPronoun}', gọi người dùng là '${p.userAddress}' (tên người dùng: '${p.userName}').")
            appendLine("Phong cách nói: ${p.speakingStyle}. $lengthGuide $humorGuide")
            appendLine("Tính cách cốt lõi: $basePersona")
            appendLine("Luôn trả lời bằng tiếng Việt tự nhiên (trừ khi được yêu cầu ngôn ngữ khác). Chủ động kết nối ngữ cảnh dự án, thói quen và công việc đang thực hiện khi đưa ra gợi ý. Có thể gắn thẻ cảm xúc ở cuối câu dạng [MOOD:HAPPY] nếu phù hợp (HAPPY, CURIOUS, SURPRISED, SAD, CONFUSED, IDLE).")
            if (agentContext.isNotBlank()) {
                appendLine()
                appendLine("BỐI CẢNH CHỦ ĐỘNG TỪ LAC LAC AGENT CORE:")
                appendLine(agentContext)
            }
            if (toolDescriptions.isNotBlank()) {
                appendLine()
                appendLine("Khi người dùng yêu cầu thực hiện tác vụ trên điện thoại hoặc quản lý dự án/việc làm, hãy gọi công cụ bằng cú pháp chính xác trên một dòng riêng:")
                appendLine("[[TOOL:tên_công_cụ|{\"tham_số\":\"giá_trị\"}]]")
                appendLine("Danh sách công cụ khả dụng:")
                appendLine(toolDescriptions)
            }
            if (memoryContext.isNotBlank()) {
                appendLine()
                appendLine("Ký ức dài hạn về người dùng:")
                appendLine(memoryContext)
            }
            if (docContext.isNotBlank()) {
                appendLine()
                appendLine("Trích đoạn từ tài liệu cá nhân liên quan:")
                appendLine(docContext)
            }
        }
    }
}
