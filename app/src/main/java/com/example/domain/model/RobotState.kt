package com.example.domain.model

enum class RobotMood(
    val displayNameVi: String,
    val statusHintVi: String
) {
    IDLE("Thư giãn", "Đang chờ bạn"),
    SLEEPING("Đang ngủ", "Chạm hoặc gọi để đánh thức"),
    WAKING("Đang thức dậy", "Xin chào!"),
    LISTENING("Đang nghe", "Mình đang lắng nghe..."),
    THINKING("Đang suy nghĩ", "Để mình nghĩ một chút..."),
    PLANNING("Đang lập kế hoạch", "Đang chia nhỏ các bước..."),
    READING("Đang đọc ngữ cảnh", "Đang đọc tài liệu & ghi nhớ..."),
    SEARCHING("Đang tìm kiếm", "Đang tra cứu thông tin..."),
    EXECUTING("Đang thực thi tác vụ", "Mika TaskCenter đang chạy..."),
    WAITING_APPROVAL("Chờ anh xác nhận", "Cần anh duyệt thao tác an toàn"),
    LOADING_MODEL("Đang nạp AI cục bộ", "Đang chuyển đổi mô hình vào RAM..."),
    SPEAKING("Đang nói", "Đang trò chuyện"),
    HAPPY("Vui vẻ", "Thật tuyệt vời!"),
    SUCCESS("Hoàn thành", "Tác vụ đã xong gọn gàng!"),
    SAD("Buồn", "Mình hơi buồn một chút"),
    ANGRY("Giận dỗi", "Hừm!"),
    SURPRISED("Ngạc nhiên", "Ồ! Bất ngờ quá!"),
    CURIOUS("Tò mò", "Thú vị đấy!"),
    CONFUSED("Bối rối", "Mình chưa rõ lắm..."),
    LOW_BATTERY("Pin yếu", "Pin sắp hết rồi, sạc giúp mình nhé"),
    OFFLINE("Ngoại tuyến", "Đang chạy chế độ cục bộ"),
    ERROR("Gặp lỗi", "Có trục trặc nhỏ, chạm để thử lại")
}

data class RobotFacePose(
    val gazeX: Float = 0f,          // -1f..1f
    val gazeY: Float = 0f,          // -1f..1f
    val blinkProgress: Float = 0f,  // 0f open .. 1f closed
    val mouthOpenness: Float = 0f,  // 0f..1f driven by voice amplitude
    val breathPhase: Float = 0f,    // 0f..1f continuous gentle breathing
    val squintAmount: Float = 0f,   // 0f..1f
    val headTiltDeg: Float = 0f     // -12f..12f
)
