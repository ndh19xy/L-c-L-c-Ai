package com.example.domain.model

enum class MessageSender {
    USER,
    ROBOT,
    SYSTEM
}

data class ChatMessage(
    val id: Long = 0,
    val sender: MessageSender,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val engineLabel: String = "",
    val latencyMs: Long = 0L,
    val toolUsed: String? = null
)

enum class MemoryCategory(val labelVi: String) {
    PERSONAL("Thông tin cá nhân"),
    PREFERENCE("Sở thích"),
    WORK("Công việc"),
    PROJECT("Dự án"),
    HABIT("Thói quen"),
    EXPLICIT("Ghi nhớ theo yêu cầu"),
    SUMMARY("Tóm tắt hội thoại"),
    KNOWLEDGE("Kiến thức cá nhân")
}

data class MemoryItem(
    val id: Long = 0,
    val category: MemoryCategory,
    val title: String,
    val content: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class OfflineModelCatalogEntry(
    val id: String,
    val name: String,
    val runtimeEngine: String,
    val parameterSize: String,
    val quantization: String,
    val fileSizeMb: Int,
    val minRamGb: Int,
    val vietnameseScoreVi: String,
    val licenseName: String,
    val downloadUrl: String,
    val expectedSha256Prefix: String,
    val fileName: String
)

enum class ModelDownloadState {
    NOT_INSTALLED,
    DOWNLOADING,
    PAUSED,
    VERIFYING,
    READY,
    FAILED
}

data class OfflineModelStatus(
    val entry: OfflineModelCatalogEntry,
    val state: ModelDownloadState = ModelDownloadState.NOT_INSTALLED,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val localPath: String? = null,
    val verifiedChecksum: String? = null,
    val lastBenchmarkTokensPerSec: Float? = null,
    val errorMessage: String? = null
)

data class DeviceTelemetry(
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val thermalStatusCode: Int = 0,
    val thermalLabelVi: String = "Bình thường",
    val availableRamMb: Long = 0L,
    val totalRamMb: Long = 0L,
    val freeStorageGb: Float = 0f,
    val isNetworkConnected: Boolean = false,
    val networkTypeVi: String = "Không có mạng",
    val isFoldedOrCompactCover: Boolean = false,
    val isTabletopHalfOpen: Boolean = false,
    val screenWidthDp: Int = 0,
    val screenHeightDp: Int = 0,
    val androidVersion: String = "",
    val deviceModel: String = ""
)

data class LatencyStats(
    val sttLatencyMs: Long = 0L,
    val aiLatencyMs: Long = 0L,
    val ttsLatencyMs: Long = 0L,
    val lastTokensPerSec: Float = 0f,
    val activeEngineName: String = "Chưa kích hoạt"
)
