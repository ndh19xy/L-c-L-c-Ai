package com.example.domain.model

enum class AgentAutonomyLevel(val labelVi: String, val descVi: String) {
    ADVISOR(
        labelVi = "Cố vấn (Chờ duyệt)",
        descVi = "Tổng hợp ngữ cảnh & đề xuất hành động, chỉ thực thi khi anh xác nhận"
    ),
    ASSISTED(
        labelVi = "Hỗ trợ bán tự động",
        descVi = "Tự ghi nhận dự án, ký ức từ hội thoại và nhắc lịch an toàn; hỏi khi cần thao tác hệ thống"
    ),
    PROACTIVE(
        labelVi = "Chủ động thông minh",
        descVi = "Tự tạo Morning/Evening Briefing, theo dõi tiến độ dự án và đề xuất bước tiếp theo"
    )
}

enum class ProjectStatus(val labelVi: String) {
    ACTIVE("Đang thực hiện"),
    PAUSED("Tạm dừng"),
    COMPLETED("Hoàn thành")
}

enum class AgentInsightType(val labelVi: String) {
    MORNING_BRIEFING("Bản tin buổi sáng"),
    EVENING_REVIEW("Tổng kết buổi tối"),
    PROJECT_NUDGE("Nhắc tiến độ dự án"),
    DEADLINE_ALERT("Sắp đến hạn"),
    CONTEXT_CAPTURE("Tự động ghi nhận"),
    DEVICE_CARE("Chăm sóc Z Flip 5"),
    SUGGESTED_ACTION("Đề xuất hành động")
}

enum class AgentActionType {
    NONE,
    ASK_AGENT,
    CREATE_TASK,
    OPEN_ROUTE,
    RUN_TOOL
}

enum class AgentTaskRunStatus(val labelVi: String) {
    QUEUED("Đang chờ"),
    PLANNING("Đang lập kế hoạch"),
    READING("Đang đọc ngữ cảnh"),
    SEARCHING("Đang tìm kiếm"),
    EXECUTING("Đang thực thi"),
    WAITING_APPROVAL("Chờ xác nhận"),
    PAUSED("Đã tạm dừng"),
    SUCCESS("Hoàn thành"),
    FAILED("Thất bại"),
    CANCELLED("Đã hủy")
}

enum class SecurityRiskLevel(val labelVi: String) {
    SAFE_READ("Đọc an toàn"),
    REQUIRES_APPROVAL("Cần duyệt trước"),
    BLOCKED("Bị chặn bởi SecurityGate")
}

enum class LocalComputeBackend(val labelVi: String, val descVi: String) {
    AUTO("Tự động (GPU -> CPU)", "Ưu tiên tăng tốc GPU OpenCL/Adreno 740 trên Snapdragon 8 Gen 2, tự lùi về CPU nếu thiết bị không hỗ trợ"),
    GPU("GPU (Adreno 740)", "Tối đa tốc độ phản hồi bằng GPU khi pin đủ và máy mát"),
    CPU("CPU (ARM64)", "Ổn định, ít tỏa nhiệt hơn khi chạy dài hoặc pin trung bình")
}

enum class LocalContextPreset(val tokens: Int, val labelVi: String) {
    SAFE_1024(1024, "1024 tokens (An toàn tối thiểu)"),
    COMPACT_2048(2048, "2048 tokens (Tiết kiệm RAM)"),
    BALANCED_4096(4096, "4096 tokens (Cân bằng Z Flip 5)"),
    EXTENDED_8192(8192, "8192 tokens (Ngữ cảnh dài)")
}

enum class LocalRuntimeSlotState(val labelVi: String) {
    NOT_INSTALLED("Chưa tải tệp mô hình"),
    DOWNLOADED("Đã tải tệp cục bộ"),
    VERIFIED("Đã xác thực tệp & SHA-256"),
    RUNTIME_CHECK("Đang kiểm tra thư viện runtime..."),
    UNLOADED("Chưa nạp vào RAM"),
    UNLOADING("Đang giải phóng RAM mô hình cũ..."),
    LOADING("Đang nạp trọng số vào RAM..."),
    INITIALIZING("Đang khởi tạo context & phiên suy luận..."),
    READY_LITERT_LM("LiteRT-LM sẵn sàng trong RAM"),
    READY_LLAMA_CPP("llama.cpp GGUF sẵn sàng trong RAM"),
    GENERATING("Đang sinh token cục bộ..."),
    CANCELLING("Đang hủy tác vụ..."),
    FILE_ONLY_NO_NATIVE_LLAMA("Đã lưu GGUF • Thiếu JNI llama.cpp"),
    ERROR("Lỗi runtime / nạp mô hình");

    val isReadyInRam: Boolean
        get() = this == READY_LITERT_LM || this == READY_LLAMA_CPP || this == GENERATING

    val isBusyTransition: Boolean
        get() = this == RUNTIME_CHECK || this == UNLOADING || this == LOADING || this == INITIALIZING || this == CANCELLING
}

data class ActiveLocalModelState(
    val selectedModelId: String = "gemma_4_e2b_litert",
    val selectedModelName: String = "Gemma 4 E2B Instruct (LiteRT-LM)",
    val activeModelId: String = "",
    val activeModelName: String = "Chưa có mô hình trong RAM",
    val expectedRuntimeLabel: String = "LiteRT-LM SDK 0.21.0",
    val slotState: LocalRuntimeSlotState = LocalRuntimeSlotState.UNLOADED,
    val loadedFilePath: String? = null,
    val activeBackend: LocalComputeBackend = LocalComputeBackend.AUTO,
    val effectiveBackendLabel: String = "Chưa kích hoạt",
    val contextSize: Int = 2048,
    val estimatedModelRamMb: Long = 0L,
    val lastErrorDetail: String? = null,
    val statusDetailVi: String = "Slot RAM đang trống. Chọn mô hình phù hợp và bấm Nạp vào RAM (chỉ giữ tối đa 1 LLM trong RAM)."
)

data class DiagnosticStepEvent(
    val timestampMs: Long,
    val elapsedFromStartMs: Long,
    val stepName: String,
    val status: String,
    val detail: String,
    val durationMs: Long = 0L
)

data class BenchmarkRunResult(
    val engineId: String,
    val engineName: String,
    val promptLabelVi: String,
    val ttftMs: Long,
    val totalLatencyMs: Long,
    val tokensPerSec: Float,
    val ramDeltaMb: Long,
    val executedOnDevice: Boolean,
    val noteVi: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class AgentConfig(
    val autonomousEnabled: Boolean = true,
    val autonomyLevel: AgentAutonomyLevel = AgentAutonomyLevel.PROACTIVE,
    val autoExtractContextFromChat: Boolean = true,
    val contextFusionEnabled: Boolean = true,
    val proactiveNotificationsEnabled: Boolean = true,
    val morningBriefingHour: Int = 7,
    val morningBriefingMinute: Int = 30,
    val eveningReviewHour: Int = 21,
    val eveningReviewMinute: Int = 30
)

data class ContextSourceStatus(
    val id: String,
    val labelVi: String,
    val detailVi: String,
    val enabled: Boolean
)

data class ZFlip5CompatibilityItem(
    val titleVi: String,
    val statusVi: String,
    val detailVi: String,
    val isCompliantAndReady: Boolean
)
