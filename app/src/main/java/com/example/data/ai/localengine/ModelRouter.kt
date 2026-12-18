package com.example.data.ai.localengine

import android.content.Context
import net.ladenthin.llama.loader.LlamaLoader
import java.io.File

data class RuntimeRouteResolution(
    val spec: LocalModelSpec,
    val provider: LocalModelProvider
)

class ModelRouter(
    private val context: Context,
    val gemmaLiteRtProvider: Gemma4Provider,
    val qwenLlamaCppProvider: Qwen35Provider
) {
    fun route(modelId: String, filePath: String? = null): RuntimeRouteResolution {
        val spec = ModelRegistry.resolveSpec(modelId, filePath)
        val provider = when (spec.runtimeType) {
            LocalRuntimeType.LITERT_LM -> gemmaLiteRtProvider
            LocalRuntimeType.LLAMA_CPP -> qwenLlamaCppProvider
        }
        return RuntimeRouteResolution(spec = spec, provider = provider)
    }

    fun listBundledNativeLibraries(): List<String> {
        val nativeDirPath = context.applicationInfo?.nativeLibraryDir ?: return emptyList()
        val dir = File(nativeDirPath)
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles()
            ?.filter { it.name.endsWith(".so") }
            ?.map { it.name }
            ?.sorted()
            ?: emptyList()
    }

    fun verifyRuntimeAvailable(runtimeType: LocalRuntimeType): Result<String> {
        val nativeDir = context.applicationInfo?.nativeLibraryDir.orEmpty()
        val bundled = listBundledNativeLibraries()

        return when (runtimeType) {
            LocalRuntimeType.LITERT_LM -> {
                try {
                    System.loadLibrary("litertlm_jni")
                    Result.success("LiteRT-LM native OK (liblitertlm_jni.so • ${bundled.count { it.contains("litert", true) }} libs trong $nativeDir)")
                } catch (e: UnsatisfiedLinkError) {
                    Result.failure(
                        IllegalStateException(
                            "UnsatisfiedLinkError khi nạp LiteRT-LM JNI (liblitertlm_jni.so): ${e.message}. Thư viện hiện có: ${bundled.joinToString()}",
                            e
                        )
                    )
                } catch (t: Throwable) {
                    Result.failure(
                        IllegalStateException("Lỗi kiểm tra LiteRT-LM runtime: ${t.message}", t)
                    )
                }
            }
            LocalRuntimeType.LLAMA_CPP -> {
                try {
                    if (nativeDir.isNotBlank()) {
                        System.setProperty("net.ladenthin.llama.lib.path", nativeDir)
                    }
                    LlamaLoader.initialize()
                    Result.success("llama.cpp native OK (libjllama.so/libllama.so • ${bundled.count { it.contains("llama", true) || it.contains("ggml", true) }} libs trong $nativeDir)")
                } catch (e: UnsatisfiedLinkError) {
                    Result.failure(
                        IllegalStateException(
                            "UnsatisfiedLinkError khi nạp llama.cpp JNI (libjllama.so): ${e.message}. Thư viện hiện có: ${bundled.joinToString()}",
                            e
                        )
                    )
                } catch (t: Throwable) {
                    Result.failure(
                        IllegalStateException("Lỗi kiểm tra llama.cpp runtime: ${t.message}", t)
                    )
                }
            }
        }
    }
}
