package com.example.data.models

import android.content.Context
import android.os.StatFs
import com.example.data.ai.localengine.LocalRuntimeType
import com.example.data.ai.localengine.ModelRegistry
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.security.MessageDigest

data class ModelFileValidationResult(
    val isValid: Boolean,
    val resolvedPath: String,
    val fileSizeBytes: Long,
    val runtimeType: LocalRuntimeType,
    val formatLabel: String,
    val isMmapReadable: Boolean,
    val freeStorageMb: Long,
    val sha256Hex: String?,
    val errorDetailVi: String? = null
)

object ModelFileValidator {

    fun getFreeInternalStorageMb(context: Context): Long {
        return runCatching {
            val path = context.filesDir.absolutePath
            val stat = StatFs(path)
            (stat.availableBlocksLong * stat.blockSizeLong) / (1024L * 1024L)
        }.getOrDefault(0L)
    }

    fun validateModelFile(
        context: Context,
        modelId: String,
        modelPath: String,
        cachedSha256: String? = null,
        computeShaIfMissing: Boolean = false
    ): ModelFileValidationResult {
        val resolvedType = ModelRegistry.resolveRuntimeType(modelId, modelPath)
        val freeMb = getFreeInternalStorageMb(context)
        val file = File(modelPath)

        if (modelPath.isBlank() || !file.exists() || !file.isFile) {
            return ModelFileValidationResult(
                isValid = false,
                resolvedPath = modelPath,
                fileSizeBytes = 0L,
                runtimeType = resolvedType,
                formatLabel = "Thiếu tệp",
                isMmapReadable = false,
                freeStorageMb = freeMb,
                sha256Hex = null,
                errorDetailVi = "Tệp mô hình không tồn tại tại: $modelPath"
            )
        }

        if (!file.canRead()) {
            return ModelFileValidationResult(
                isValid = false,
                resolvedPath = file.absolutePath,
                fileSizeBytes = file.length(),
                runtimeType = resolvedType,
                formatLabel = "Không có quyền đọc",
                isMmapReadable = false,
                freeStorageMb = freeMb,
                sha256Hex = null,
                errorDetailVi = "Ứng dụng không có quyền đọc tệp: ${file.absolutePath}"
            )
        }

        val len = file.length()
        val minBytes = ModelRegistry.minRequiredFileBytes(modelId)
        if (len < minBytes) {
            val minMb = minBytes / (1024L * 1024L)
            return ModelFileValidationResult(
                isValid = false,
                resolvedPath = file.absolutePath,
                fileSizeBytes = len,
                runtimeType = resolvedType,
                formatLabel = "Tệp chưa hoàn chỉnh",
                isMmapReadable = false,
                freeStorageMb = freeMb,
                sha256Hex = null,
                errorDetailVi = "Kích thước tệp (${len / (1024L * 1024L)}MB) nhỏ hơn mức tối thiểu (${minMb}MB). Có thể quá trình tải chưa hoàn tất hoặc bị lỗi HTTP."
            )
        }

        // Format header & mmap / RandomAccessFile verification
        val formatCheck = verifyFormatAndMmap(file, resolvedType)
        if (formatCheck.isFailure) {
            return ModelFileValidationResult(
                isValid = false,
                resolvedPath = file.absolutePath,
                fileSizeBytes = len,
                runtimeType = resolvedType,
                formatLabel = "Sai định dạng",
                isMmapReadable = false,
                freeStorageMb = freeMb,
                sha256Hex = cachedSha256,
                errorDetailVi = formatCheck.exceptionOrNull()?.message ?: "Định dạng tệp không hợp lệ."
            )
        }

        val finalSha = if (!cachedSha256.isNullOrBlank() && cachedSha256.length >= 16) {
            cachedSha256
        } else if (computeShaIfMissing) {
            runCatching { computeSha256(file) }.getOrNull()
        } else {
            null
        }

        return ModelFileValidationResult(
            isValid = true,
            resolvedPath = file.absolutePath,
            fileSizeBytes = len,
            runtimeType = resolvedType,
            formatLabel = formatCheck.getOrDefault(resolvedType.labelVi),
            isMmapReadable = true,
            freeStorageMb = freeMb,
            sha256Hex = finalSha,
            errorDetailVi = null
        )
    }

    private fun verifyFormatAndMmap(file: File, expectedType: LocalRuntimeType): Result<String> = runCatching {
        RandomAccessFile(file, "r").use { raf ->
            val header = ByteArray(16)
            val n = raf.read(header)
            require(n >= 8) { "Không thể đọc phần đầu tệp (${file.name})." }

            when (expectedType) {
                LocalRuntimeType.LLAMA_CPP -> {
                    val isGguf = header[0] == 'G'.code.toByte() &&
                        header[1] == 'G'.code.toByte() &&
                        header[2] == 'U'.code.toByte() &&
                        header[3] == 'F'.code.toByte()
                    require(isGguf) {
                        "Tệp ${file.name} không có header GGUF hợp lệ (không phải tệp GGUF cho llama.cpp)."
                    }
                    val ver = ByteBuffer.wrap(header, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    require(ver in 1..4) { "Phiên bản GGUF không hợp lệ: v$ver." }
                }
                LocalRuntimeType.LITERT_LM -> {
                    // LiteRT-LM containers must be readable via FileChannel/mmap and must NOT be GGUF or HTML
                    val isHtml = String(header.copyOf(8), Charsets.UTF_8).lowercase().let {
                        it.startsWith("<!doctyp") || it.startsWith("<html")
                    }
                    require(!isHtml) { "Tệp ${file.name} là trang lỗi HTML thay vì tệp nhị phân .litertlm." }
                    val isGguf = header[0] == 'G'.code.toByte() &&
                        header[1] == 'G'.code.toByte() &&
                        header[2] == 'U'.code.toByte() &&
                        header[3] == 'F'.code.toByte()
                    require(!isGguf) {
                        "Tệp ${file.name} là định dạng GGUF, không thể nạp bằng LiteRT-LM SDK."
                    }
                }
            }

            // Verify random seek to end of file (truncated/unreadable check)
            if (file.length() > 4096L) {
                raf.seek(file.length() - 4096L)
                val tail = ByteArray(16)
                require(raf.read(tail) > 0) { "Không thể đọc phần cuối tệp ${file.name}." }
            }

            // Verify OS mmap / FileChannel access works on app storage
            raf.channel.use { ch ->
                val mapSize = file.length().coerceAtMost(4096L)
                val mapped = ch.map(FileChannel.MapMode.READ_ONLY, 0L, mapSize)
                mapped.get(0)
            }

            when (expectedType) {
                LocalRuntimeType.LLAMA_CPP -> {
                    val ver = ByteBuffer.wrap(header, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    "GGUF v$ver (mmap OK)"
                }
                LocalRuntimeType.LITERT_LM -> "LiteRT-LM Container (mmap OK)"
            }
        }
    }

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(128 * 1024)
        file.inputStream().use { fis ->
            while (true) {
                val r = fis.read(buf)
                if (r <= 0) break
                digest.update(buf, 0, r)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
