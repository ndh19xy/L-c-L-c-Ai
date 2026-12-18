package com.example.data.ai.localengine

enum class LocalRuntimeType(val labelVi: String) {
    LITERT_LM("LiteRT-LM SDK 0.21.0"),
    LLAMA_CPP("llama.cpp JNI (ARM64)")
}

data class LocalModelSpec(
    val id: String,
    val displayName: String,
    val runtimeType: LocalRuntimeType,
    val defaultFileName: String,
    val minExpectedBytes: Long
)

object ModelRegistry {
    const val GEMMA_4_E2B_ID = "gemma_4_e2b_litert"
    const val QWEN_3_5_4B_ID = "qwen3_5_4b_gguf"

    val knownSpecs: Map<String, LocalModelSpec> = mapOf(
        GEMMA_4_E2B_ID to LocalModelSpec(
            id = GEMMA_4_E2B_ID,
            displayName = "Gemma 4 E2B Instruct (LiteRT-LM)",
            runtimeType = LocalRuntimeType.LITERT_LM,
            defaultFileName = "gemma-4-E2B-it.litertlm",
            minExpectedBytes = 500L * 1024L * 1024L
        ),
        QWEN_3_5_4B_ID to LocalModelSpec(
            id = QWEN_3_5_4B_ID,
            displayName = "Qwen3.5-4B Instruct (GGUF Q4_K_M)",
            runtimeType = LocalRuntimeType.LLAMA_CPP,
            defaultFileName = "Qwen3.5-4B-Q4_K_M.gguf",
            minExpectedBytes = 500L * 1024L * 1024L
        )
    )

    fun resolveSpec(modelId: String, filePath: String? = null): LocalModelSpec {
        knownSpecs[modelId]?.let { return it }
        val runtime = resolveRuntimeType(modelId, filePath)
        val fileName = filePath?.substringAfterLast('/') ?: modelId
        return LocalModelSpec(
            id = modelId,
            displayName = fileName,
            runtimeType = runtime,
            defaultFileName = fileName,
            minExpectedBytes = 1024L
        )
    }

    fun resolveRuntimeType(modelId: String, filePath: String? = null): LocalRuntimeType {
        knownSpecs[modelId]?.let { return it.runtimeType }
        val pathLower = (filePath ?: "").lowercase()
        val idLower = modelId.lowercase()
        return when {
            pathLower.endsWith(".litertlm") || pathLower.endsWith(".task") || idLower.contains("litert") || idLower.contains("gemma") ->
                LocalRuntimeType.LITERT_LM
            pathLower.endsWith(".gguf") || idLower.contains("gguf") || idLower.contains("qwen") ->
                LocalRuntimeType.LLAMA_CPP
            else -> LocalRuntimeType.LITERT_LM
        }
    }

    fun minRequiredFileBytes(modelId: String): Long {
        return knownSpecs[modelId]?.minExpectedBytes ?: (1024L * 1024L)
    }
}
