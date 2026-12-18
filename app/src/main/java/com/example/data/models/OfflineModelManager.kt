package com.example.data.models

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.OfflineModelDao
import com.example.data.local.OfflineModelEntity
import com.example.domain.model.ModelDownloadState
import com.example.domain.model.OfflineModelCatalogEntry
import com.example.domain.model.OfflineModelStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class OfflineModelManager(
    private val context: Context,
    private val dao: OfflineModelDao,
    private val scope: CoroutineScope
) {
    private val modelsDir = File(context.filesDir, "models").apply { mkdirs() }
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val reconcileMutex = Mutex()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    // Dual Local Intelligence Engine 4.0 Catalog (Gemma 4 E2B + Qwen3.5-4B)
    val catalog: List<OfflineModelCatalogEntry> = listOf(
        OfflineModelCatalogEntry(
            id = "gemma_4_e2b_litert",
            name = "Gemma 4 E2B Instruct (LiteRT-LM)",
            runtimeEngine = "LiteRT-LM 0.21.0 (CPU-first / GPU fallback)",
            parameterSize = "E2B (~2.3B eff.)",
            quantization = "INT4 LiteRT-LM",
            fileSizeMb = 2580,
            minRamGb = 6,
            vietnameseScoreVi = "Đóng gói thư viện LiteRT-LM JNI ARM64 (ưu tiên CPU ổn định trong 8GB RAM; chế độ GPU Adreno tự lùi CPU nếu lỗi/quá giờ).",
            licenseName = "Gemma Terms of Use",
            downloadUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
            expectedSha256Prefix = "",
            fileName = "gemma-4-E2B-it.litertlm"
        ),
        OfflineModelCatalogEntry(
            id = "qwen3_5_4b_gguf",
            name = "Qwen3.5-4B Instruct (GGUF Q4_K_M)",
            runtimeEngine = "llama.cpp 6.0 (ARM64 JNI + OpenCL)",
            parameterSize = "4B",
            quantization = "Q4_K_M",
            fileSizeMb = 2740,
            minRamGb = 6,
            vietnameseScoreVi = "Tiếng Việt & lập luận sâu xuất sắc; chạy tệp GGUF Q4_K_M qua thư viện native libjllama/libllama ARM64 (16KB page aligned).",
            licenseName = "Apache 2.0",
            downloadUrl = "https://huggingface.co/ggml-org/Qwen3.5-4B-GGUF/resolve/main/Qwen3.5-4B-Q4_K_M.gguf",
            expectedSha256Prefix = "",
            fileName = "Qwen3.5-4B-Q4_K_M.gguf"
        )
    )

    private val legacyFileNames = listOf(
        "qwen2.5-0.5b-instruct-q4_k_m.gguf",
        "qwen2.5-1.5b-instruct-q4_k_m.gguf",
        "Llama-3.2-1B-Instruct-Q4_K_M.gguf",
        "gemma-2-2b-it-Q4_K_M.gguf",
        "qwen2.5-3b-instruct-q4_k_m.gguf"
    )

    fun observeModels(): Flow<List<OfflineModelStatus>> {
        return dao.observeAll().map { entities ->
            val mapById = entities.associateBy { it.id }
            val catalogStatuses = catalog.map { entry ->
                val e = mapById[entry.id]
                OfflineModelStatus(
                    entry = entry,
                    state = e?.state?.let { safeState(it) } ?: ModelDownloadState.NOT_INSTALLED,
                    downloadedBytes = e?.downloadedBytes ?: 0L,
                    totalBytes = e?.totalBytes ?: (entry.fileSizeMb * 1024L * 1024L),
                    localPath = e?.localPath,
                    verifiedChecksum = e?.verifiedChecksum,
                    lastBenchmarkTokensPerSec = e?.lastBenchmarkTokensPerSec,
                    errorMessage = e?.errorMessage
                )
            }
            val legacyIds = setOf("qwen2_5_0_5b_q4", "qwen2_5_1_5b_q4", "llama_3_2_1b_q4", "gemma_2_2b_q4", "qwen2_5_3b_q4")
            val customEntities = entities.filter { ent -> catalog.none { it.id == ent.id } && ent.id !in legacyIds }
            val customStatuses = customEntities.map { e ->
                val fName = e.localPath?.let { File(it).name } ?: e.id
                val customEntry = OfflineModelCatalogEntry(
                    id = e.id,
                    name = fName,
                    runtimeEngine = if (fName.endsWith(".litertlm", true)) "LiteRT-LM (.litertlm)" else "Imported Local GGUF",
                    parameterSize = "Tùy chỉnh",
                    quantization = "Local",
                    fileSizeMb = (e.totalBytes / (1024L * 1024L)).toInt().coerceAtLeast(1),
                    minRamGb = 4,
                    vietnameseScoreVi = "Mô hình nhập trực tiếp từ bộ nhớ Z Flip 5",
                    licenseName = "Người dùng cung cấp",
                    downloadUrl = "",
                    expectedSha256Prefix = "",
                    fileName = fName
                )
                OfflineModelStatus(
                    entry = customEntry,
                    state = safeState(e.state),
                    downloadedBytes = e.downloadedBytes,
                    totalBytes = e.totalBytes,
                    localPath = e.localPath,
                    verifiedChecksum = e.verifiedChecksum,
                    lastBenchmarkTokensPerSec = e.lastBenchmarkTokensPerSec,
                    errorMessage = e.errorMessage
                )
            }
            (catalogStatuses + customStatuses).distinctBy { it.entry.id }
        }
    }

    suspend fun cleanupLegacyModels(): String = withContext(Dispatchers.IO) {
        var deletedCount = 0
        val legacyIds = listOf("qwen2_5_0_5b_q4", "qwen2_5_1_5b_q4", "llama_3_2_1b_q4", "gemma_2_2b_q4", "qwen2_5_3b_q4")
        legacyIds.forEach { dao.deleteById(it) }
        legacyFileNames.forEach { name ->
            val f = File(modelsDir, name)
            if (f.exists() && f.delete()) deletedCount++
        }
        reconcileExistingModels()
        if (deletedCount > 0) "Đã dọn dẹp $deletedCount tệp model đời cũ để nhường chỗ cho Gemma 4 E2B & Qwen3.5-4B."
        else "Danh mục mô hình đã được nâng cấp lên Dual Engine 4.0 (Gemma 4 E2B & Qwen3.5-4B)."
    }

    /**
     * Quét lại filesDir/models/ & DB để tự động tái sử dụng các tệp model đã tải hợp lệ
     * mà không bắt người dùng tải lại khi nâng cấp APK hoặc DB bị lệch trạng thái.
     */
    suspend fun reconcileExistingModels(): List<String> = withContext(Dispatchers.IO) {
        reconcileMutex.withLock {
            val actions = mutableListOf<String>()
            val existingMap = runCatching { dao.getAllOnce().associateBy { it.id } }.getOrDefault(emptyMap())

            catalog.forEach { entry ->
                if (activeJobs[entry.id]?.isActive == true) return@forEach
                runCatching {
                    val dbRow = existingMap[entry.id]
                    val candidateFile = listOfNotNull(
                        dbRow?.localPath?.takeIf { it.isNotBlank() }?.let { File(it) },
                        File(modelsDir, entry.fileName)
                    ).firstOrNull { it.exists() && it.isFile }

                    if (candidateFile != null) {
                        val res = ModelFileValidator.validateModelFile(
                            context = context,
                            modelId = entry.id,
                            modelPath = candidateFile.absolutePath,
                            cachedSha256 = dbRow?.verifiedChecksum,
                            computeShaIfMissing = false
                        )
                        if (res.isValid) {
                            if (dbRow?.state != ModelDownloadState.READY.name || dbRow.localPath != res.resolvedPath) {
                                dao.upsert(
                                    OfflineModelEntity(
                                        id = entry.id,
                                        state = ModelDownloadState.READY.name,
                                        downloadedBytes = res.fileSizeBytes,
                                        totalBytes = res.fileSizeBytes,
                                        localPath = res.resolvedPath,
                                        verifiedChecksum = res.sha256Hex ?: dbRow?.verifiedChecksum,
                                        lastBenchmarkTokensPerSec = dbRow?.lastBenchmarkTokensPerSec,
                                        errorMessage = null
                                    )
                                )
                                actions.add("Tái xác thực ${entry.name}: ${res.formatLabel} (${res.fileSizeBytes / (1024 * 1024)}MB)")
                            }
                        } else {
                            val fileSize = candidateFile.length()
                            if (dbRow?.state == ModelDownloadState.READY.name || dbRow == null) {
                                val nextState = if (fileSize in 1 until res.fileSizeBytes.coerceAtLeast(1L) &&
                                    res.errorDetailVi?.contains("HTML", ignoreCase = true) != true
                                ) ModelDownloadState.PAUSED else ModelDownloadState.FAILED
                                dao.upsert(
                                    OfflineModelEntity(
                                        id = entry.id,
                                        state = nextState.name,
                                        downloadedBytes = fileSize,
                                        totalBytes = entry.fileSizeMb * 1024L * 1024L,
                                        localPath = candidateFile.absolutePath,
                                        verifiedChecksum = dbRow?.verifiedChecksum,
                                        lastBenchmarkTokensPerSec = dbRow?.lastBenchmarkTokensPerSec,
                                        errorMessage = res.errorDetailVi
                                    )
                                )
                                actions.add("Phát hiện tệp ${entry.fileName} chưa hợp lệ: ${res.errorDetailVi}")
                            }
                        }
                    } else if (dbRow != null && dbRow.state == ModelDownloadState.READY.name) {
                        dao.upsert(
                            dbRow.copy(
                                state = ModelDownloadState.NOT_INSTALLED.name,
                                downloadedBytes = 0L,
                                localPath = null,
                                errorMessage = "Tệp mô hình trên bộ nhớ đã bị xóa hoặc di chuyển."
                            )
                        )
                    }
                }.onFailure { err ->
                    actions.add("Không thể kiểm tra ${entry.name}: ${err.message ?: "Lỗi I/O"}")
                }
            }
            actions
        }
    }

    fun startOrResumeDownload(entry: OfflineModelCatalogEntry, freeStorageMb: Long, totalRamMb: Long) {
        if (activeJobs[entry.id]?.isActive == true) return

        val requiredRamMb = entry.minRamGb * 1024L
        if (totalRamMb in 1 until requiredRamMb) {
            scope.launch {
                dao.upsert(
                    OfflineModelEntity(
                        id = entry.id,
                        state = ModelDownloadState.FAILED.name,
                        errorMessage = "RAM thiết bị không đủ (${totalRamMb / 1024}GB < ${entry.minRamGb}GB khuyến nghị)."
                    )
                )
            }
            return
        }
        val actualFreeMb = ModelFileValidator.getFreeInternalStorageMb(context).takeIf { it > 0L } ?: freeStorageMb
        if (actualFreeMb in 1 until (entry.fileSizeMb + 350L)) {
            scope.launch {
                dao.upsert(
                    OfflineModelEntity(
                        id = entry.id,
                        state = ModelDownloadState.FAILED.name,
                        errorMessage = "Không đủ dung lượng trống (cần tối thiểu ${entry.fileSizeMb + 350} MB, hiện có ${actualFreeMb} MB)."
                    )
                )
            }
            return
        }

        val job = scope.launch(Dispatchers.IO) {
            val targetFile = File(modelsDir, entry.fileName)
            val existingBytes = if (targetFile.exists()) targetFile.length() else 0L
            dao.upsert(
                OfflineModelEntity(
                    id = entry.id,
                    state = ModelDownloadState.DOWNLOADING.name,
                    downloadedBytes = existingBytes,
                    totalBytes = entry.fileSizeMb * 1024L * 1024L,
                    localPath = targetFile.absolutePath
                )
            )

            try {
                val reqBuilder = Request.Builder().url(entry.downloadUrl)
                if (existingBytes > 0L) {
                    reqBuilder.addHeader("Range", "bytes=$existingBytes-")
                }
                httpClient.newCall(reqBuilder.build()).execute().use { res ->
                    if (!res.isSuccessful && res.code != 206) {
                        dao.upsert(
                            OfflineModelEntity(
                                id = entry.id,
                                state = ModelDownloadState.FAILED.name,
                                downloadedBytes = existingBytes,
                                errorMessage = "Tải thất bại (HTTP ${res.code}). Có thể cần nhập tệp thủ công nếu HuggingFace yêu cầu đăng nhập/chấp nhận license."
                            )
                        )
                        return@launch
                    }
                    val append = res.code == 206 && existingBytes > 0L
                    val contentLen = res.body?.contentLength() ?: -1L
                    val totalBytes = if (contentLen > 0) {
                        if (append) existingBytes + contentLen else contentLen
                    } else {
                        entry.fileSizeMb * 1024L * 1024L
                    }

                    val body = res.body ?: error("Luồng tải trống")
                    var downloaded = if (append) existingBytes else 0L
                    val buf = ByteArray(64 * 1024)
                    var lastReport = 0L

                    FileOutputStream(targetFile, append).use { fos ->
                        body.byteStream().use { input ->
                            while (isActive) {
                                val read = input.read(buf)
                                if (read == -1) break
                                fos.write(buf, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastReport > 350L) {
                                    lastReport = now
                                    dao.upsert(
                                        OfflineModelEntity(
                                            id = entry.id,
                                            state = ModelDownloadState.DOWNLOADING.name,
                                            downloadedBytes = downloaded,
                                            totalBytes = totalBytes,
                                            localPath = targetFile.absolutePath
                                        )
                                    )
                                }
                            }
                        }
                    }

                    if (!isActive) {
                        dao.upsert(
                            OfflineModelEntity(
                                id = entry.id,
                                state = ModelDownloadState.PAUSED.name,
                                downloadedBytes = targetFile.length(),
                                totalBytes = totalBytes,
                                localPath = targetFile.absolutePath
                            )
                        )
                        return@launch
                    }

                    dao.upsert(
                        OfflineModelEntity(
                            id = entry.id,
                            state = ModelDownloadState.VERIFYING.name,
                            downloadedBytes = targetFile.length(),
                            totalBytes = targetFile.length(),
                            localPath = targetFile.absolutePath
                        )
                    )
                    val validation = ModelFileValidator.validateModelFile(
                        context = context,
                        modelId = entry.id,
                        modelPath = targetFile.absolutePath,
                        computeShaIfMissing = true
                    )
                    if (!validation.isValid) {
                        dao.upsert(
                            OfflineModelEntity(
                                id = entry.id,
                                state = ModelDownloadState.FAILED.name,
                                downloadedBytes = targetFile.length(),
                                totalBytes = targetFile.length(),
                                localPath = targetFile.absolutePath,
                                errorMessage = validation.errorDetailVi ?: "Tệp tải về không hợp lệ."
                            )
                        )
                        return@launch
                    }
                    dao.upsert(
                        OfflineModelEntity(
                            id = entry.id,
                            state = ModelDownloadState.READY.name,
                            downloadedBytes = validation.fileSizeBytes,
                            totalBytes = validation.fileSizeBytes,
                            localPath = validation.resolvedPath,
                            verifiedChecksum = validation.sha256Hex
                        )
                    )
                }
            } catch (e: Exception) {
                if (targetFile.exists() && targetFile.length() > 0L) {
                    dao.upsert(
                        OfflineModelEntity(
                            id = entry.id,
                            state = ModelDownloadState.PAUSED.name,
                            downloadedBytes = targetFile.length(),
                            totalBytes = entry.fileSizeMb * 1024L * 1024L,
                            localPath = targetFile.absolutePath,
                            errorMessage = "Tạm dừng do mạng: ${e.message?.take(60)}"
                        )
                    )
                } else {
                    dao.upsert(
                        OfflineModelEntity(
                            id = entry.id,
                            state = ModelDownloadState.FAILED.name,
                            errorMessage = e.message ?: "Lỗi tải mô hình."
                        )
                    )
                }
            } finally {
                activeJobs.remove(entry.id)
            }
        }
        activeJobs[entry.id] = job
    }

    fun pauseDownload(modelId: String) {
        activeJobs[modelId]?.cancel()
        activeJobs.remove(modelId)
        scope.launch(Dispatchers.IO) {
            val cur = dao.getById(modelId) ?: return@launch
            dao.upsert(cur.copy(state = ModelDownloadState.PAUSED.name))
        }
    }

    suspend fun deleteModel(modelId: String) = withContext(Dispatchers.IO) {
        activeJobs[modelId]?.cancel()
        activeJobs.remove(modelId)
        val cur = dao.getById(modelId)
        cur?.localPath?.let { path ->
            runCatching { File(path).delete() }
        }
        dao.deleteById(modelId)
    }

    suspend fun importLocalModel(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        var tempFile: File? = null
        runCatching {
            var fileName = "custom_model_${System.currentTimeMillis()}.litertlm"
            var sourceSizeBytes = -1L
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) fileName = c.getString(nameIdx) ?: fileName
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) sourceSizeBytes = c.getLong(sizeIdx)
                }
            }
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "imported_model.bin" }
            val freeMb = ModelFileValidator.getFreeInternalStorageMb(context)
            val neededMb = if (sourceSizeBytes > 0L) (sourceSizeBytes / (1024L * 1024L)) + 250L else 512L
            if (freeMb in 1 until neededMb) {
                error("Không đủ bộ nhớ trong để sao chép tệp SAF (cần tối thiểu ${neededMb}MB, còn trống ${freeMb}MB).")
            }

            val id = when {
                safeName.contains("gemma", ignoreCase = true) || safeName.endsWith(".litertlm", true) ->
                    if (safeName.contains("gemma", true)) "gemma_4_e2b_litert"
                    else "custom_${safeName.lowercase().replace(Regex("[^a-z0-9]"), "_")}"
                safeName.contains("qwen3.5", ignoreCase = true) || safeName.contains("qwen3_5", ignoreCase = true) ->
                    "qwen3_5_4b_gguf"
                else -> "custom_${safeName.lowercase().replace(Regex("[^a-z0-9]"), "_")}"
            }

            tempFile = File(modelsDir, "$safeName.part")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile!!).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: error("Không thể mở luồng đọc tệp mô hình đã chọn từ SAF.")

            val validation = ModelFileValidator.validateModelFile(
                context = context,
                modelId = id,
                modelPath = tempFile!!.absolutePath,
                computeShaIfMissing = true
            )
            if (!validation.isValid) {
                tempFile?.delete()
                error(validation.errorDetailVi ?: "Tệp được chọn không đúng định dạng mô hình hoặc bị hỏng.")
            }

            val dest = File(modelsDir, safeName)
            if (dest.exists()) dest.delete()
            check(tempFile!!.renameTo(dest)) { "Không thể lưu tệp đã xác thực vào ${dest.absolutePath}." }
            tempFile = null

            val sha = validation.sha256Hex ?: ModelFileValidator.computeSha256(dest)
            dao.upsert(
                OfflineModelEntity(
                    id = id,
                    state = ModelDownloadState.READY.name,
                    downloadedBytes = dest.length(),
                    totalBytes = dest.length(),
                    localPath = dest.absolutePath,
                    verifiedChecksum = sha,
                    errorMessage = null
                )
            )
            "Đã nhập & xác thực $safeName (${validation.formatLabel}) vào slot $id (SHA-256: ${sha.take(12)}...)"
        }.onFailure {
            runCatching { tempFile?.delete() }
        }
    }

    suspend fun saveBenchmarkResult(modelId: String, tokensPerSec: Float) = withContext(Dispatchers.IO) {
        val existing = dao.getById(modelId)
        if (existing != null) {
            dao.upsert(existing.copy(lastBenchmarkTokensPerSec = tokensPerSec))
        }
    }

    private fun safeState(name: String): ModelDownloadState {
        return try {
            ModelDownloadState.valueOf(name)
        } catch (_: Exception) {
            ModelDownloadState.NOT_INSTALLED
        }
    }
}
