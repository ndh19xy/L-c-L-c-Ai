package com.example.data.ai.localengine

import com.example.data.ai.AiRequest
import com.example.data.ai.AiStreamEvent
import com.example.domain.model.LocalComputeBackend
import com.example.domain.model.LocalRuntimeSlotState
import kotlinx.coroutines.flow.Flow

data class LocalModelCapabilities(
    val modelId: String,
    val supportsGpu: Boolean,
    val supportsStreaming: Boolean,
    val supportsThinkingToggle: Boolean,
    val defaultContextTokens: Int,
    val runtimeEngineLabel: String
)

interface LocalModelProvider {
    val modelId: String
    val displayName: String
    val runtimeType: LocalRuntimeType

    suspend fun loadModel(
        modelPath: String,
        backend: LocalComputeBackend,
        contextSize: Int,
        thinkingMode: Boolean
    ): Result<String>

    suspend fun unloadModel()

    fun generateStream(request: AiRequest): Flow<AiStreamEvent>

    suspend fun cancel()

    fun isLoaded(): Boolean

    fun getRuntimeSlotState(): LocalRuntimeSlotState

    fun getCapabilities(): LocalModelCapabilities

    fun getMemoryUsageMb(): Long

    suspend fun healthCheck(): Result<String>
}

object StructuredOutputValidator {
    private val thoughtBlockRegex = Regex("(?is)<think>.*?</think>|<\\|thought\\|>.*?<\\|/thought\\|>")
    private val unclosedThinkRegex = Regex("(?is)<think>.*$")

    fun sanitizeForUserAndTts(raw: String, stripThinking: Boolean = true): String {
        var clean = raw
        if (stripThinking) {
            clean = clean.replace(thoughtBlockRegex, "")
            clean = clean.replace(unclosedThinkRegex, "")
        }
        return clean.trim()
    }

    fun isValidToolPayload(raw: String): Boolean {
        val trimmed = raw.trim()
        return trimmed.startsWith("{") && trimmed.endsWith("}")
    }
}
