package com.example.data.ai

import com.example.data.ai.localengine.ModelLifecycleManager
import com.example.data.local.OfflineModelDao
import com.example.domain.model.RobotConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LocalOfflineBrainProvider(
    private val configProvider: () -> RobotConfig,
    private val offlineModelDao: OfflineModelDao,
    private val lifecycleManager: ModelLifecycleManager
) : AIProvider {

    override val providerId: String = "local_offline"
    override val displayName: String = "Dual Local Engine 4.0"
    override val isOnline: Boolean = false

    override fun generateStreaming(request: AiRequest): Flow<AiStreamEvent> = flow {
        val startMs = System.currentTimeMillis()
        val cfg = configProvider()
        val em = cfg.personality.robotPronoun
        val anh = cfg.personality.userAddress
        val q = request.userText.trim()
        val lower = q.lowercase(Locale("vi", "VN"))

        // 1. Instant deterministic Android / Agent Core tool intents
        val toolResponse = matchOfflineToolIntent(lower, q, em, anh)
        if (toolResponse != null) {
            val (reply, toolCall) = toolResponse
            streamTextWords(reply) { emit(AiStreamEvent.Token(it)) }
            if (toolCall != null) {
                emit(AiStreamEvent.ToolCall(toolCall.first, toolCall.second))
            }
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            emit(AiStreamEvent.Completed(reply, elapsed, 42f, "Local • Agent Tool Engine"))
            return@flow
        }

        val safeModeActive = lifecycleManager.crashGuard?.isSafeModeActive() == true

        // 2. If Safe Mode is off and a real on-device LLM is loaded in :inference RAM, run genuine inference!
        val activeLocalLlm = if (safeModeActive) null else lifecycleManager.activeLocalProvider()
        if (activeLocalLlm != null && activeLocalLlm.isLoaded()) {
            activeLocalLlm.generateStream(request).collect { ev ->
                emit(ev)
            }
            return@flow
        }

        // 3. Fallback when Safe Mode is active or model file is unloaded + Local RAG
        val installedModel = offlineModelDao.getById(cfg.ai.activeOfflineModelId)
        val modelBadge = if (safeModeActive) {
            "Safe Mode • RAG + Lệnh cục bộ (tắt LLM native)"
        } else {
            "Offline • ${cfg.ai.activeOfflineModelId} (RAG + Lệnh cục bộ)"
        }

        val reply = when {
            lower.contains("chào") || lower.contains("hello") || lower.contains("hi ") || lower == "hi" -> {
                "Dạ $em chào $anh ${cfg.personality.userName} ạ! $em đang hoạt động ngoại tuyến trên máy, sẵn sàng ghi nhớ, tìm tài liệu và hỗ trợ các lệnh điện thoại cho $anh đây ạ. [MOOD:HAPPY]"
            }
            lower.contains("tên gì") || lower.contains("bạn là ai") || lower.contains("em là ai") -> {
                "Dạ $em là ${cfg.wake.robotName}, trợ lý AI cá nhân của ${cfg.personality.userName}. $em luôn ở đây đồng hành cùng $anh ạ! [MOOD:HAPPY]"
            }
            lower.contains("cảm ơn") -> {
                "Không có chi đâu ạ, giúp được $anh là $em vui nhất rồi! [MOOD:HAPPY]"
            }
            request.documentContext.isNotBlank() || request.memoryContext.isNotBlank() -> {
                buildString {
                    append("Ở chế độ ngoại tuyến, $em đã tìm thấy thông tin liên quan trong bộ nhớ và tài liệu của $anh:\n")
                    if (request.memoryContext.isNotBlank()) {
                        append("• Ký ức cá nhân:\n${request.memoryContext.lines().take(3).joinToString("\n")}\n")
                    }
                    if (request.documentContext.isNotBlank()) {
                        append("• Tài liệu cục bộ:\n${request.documentContext.lines().take(4).joinToString("\n")}")
                    }
                    append("\n[MOOD:CURIOUS]")
                }
            }
            else -> {
                val modelNotice = when {
                    safeModeActive ->
                        "Safe Mode đang bật do sự cố lần chạy trước nên AI cục bộ (:inference) được tạm khóa để giữ giao diện ổn định. Anh vào Dual Local Engine 4.0 → Bấm \"Thoát Safe Mode\" nếu muốn thử nạp lại."
                    installedModel?.state == "READY" ->
                        "Tệp mô hình ${cfg.ai.activeOfflineModelId} đã sẵn sàng trên máy nhưng chưa được nạp vào RAM. Anh vào AI Control Center → Bấm \"Nạp vào RAM\" để bật suy luận cục bộ."
                    else ->
                        "$em chưa kết nối AI Online và cũng chưa tải mô hình Gemma 4 E2B hoặc Qwen3.5-4B vào máy cho câu hỏi mở này."
                }
                "Dạ $anh ơi, $modelNotice Trước mắt $em vẫn xử lý tức thì các lệnh Android, dự án, kỹ năng cá nhân, ký ức và tìm kiếm tài liệu RAG ạ! [MOOD:CONFUSED]"
            }
        }

        streamTextWords(reply) { emit(AiStreamEvent.Token(it)) }
        val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        val tps = ((reply.length / 4f).coerceAtLeast(1f)) / (elapsed / 1000f)
        emit(AiStreamEvent.Completed(reply, elapsed, tps, modelBadge))
    }.flowOn(Dispatchers.Default)

    override suspend fun testConnection(): Result<String> {
        if (lifecycleManager.crashGuard?.isSafeModeActive() == true) {
            return Result.success("Safe Mode đang bật — Local AI Engine tạm nghỉ an toàn (RAG + Công cụ vẫn hoạt động).")
        }
        val active = lifecycleManager.activeLocalProvider()
        return if (active != null && active.isLoaded()) {
            active.healthCheck()
        } else {
            Result.success("Bộ xử lý Offline (RAG + Công cụ Android) sẵn sàng. Chưa nạp LLM cục bộ vào RAM.")
        }
    }

    private suspend fun streamTextWords(text: String, emitToken: suspend (String) -> Unit) {
        val parts = text.split(" ")
        parts.forEachIndexed { idx, w ->
            emitToken(if (idx == parts.lastIndex) w else "$w ")
            delay(18L)
        }
    }

    private fun matchOfflineToolIntent(
        lower: String,
        original: String,
        em: String,
        anh: String
    ): Pair<String, Pair<String, String>?>? {
        return when {
            lower.contains("mấy giờ") || lower.contains("ngày bao nhiêu") || lower.contains("hôm nay") -> {
                val fmt = SimpleDateFormat("HH:mm, EEEE dd/MM/yyyy", Locale("vi", "VN"))
                val nowStr = fmt.format(Date())
                "Dạ bây giờ là $nowStr đó $anh ạ. [MOOD:HAPPY]" to ("get_datetime" to "{}")
            }
            lower.contains("kiểm tra pin") || lower.contains("còn bao nhiêu pin") || lower.contains("phần trăm pin") -> {
                "Dạ để $em kiểm tra tình trạng pin trên Galaxy Z Flip 5 giúp $anh ngay nhé! [MOOD:CURIOUS]" to ("check_battery" to "{}")
            }
            lower.contains("kiểm tra mạng") || lower.contains("có wifi") || lower.contains("internet") -> {
                "Dạ $em kiểm tra kết nối mạng ngay cho $anh đây ạ. [MOOD:CURIOUS]" to ("check_network" to "{}")
            }
            lower.contains("bật đèn pin") || lower.contains("mở đèn pin") -> {
                "Dạ $em bật đèn pin lên giúp $anh ngay! [MOOD:HAPPY]" to ("toggle_flashlight" to "{\"enable\":true}")
            }
            lower.contains("tắt đèn pin") -> {
                "Dạ $em tắt đèn pin rồi ạ! [MOOD:IDLE]" to ("toggle_flashlight" to "{\"enable\":false}")
            }
            lower.contains("mở camera") || lower.contains("chụp ảnh") -> {
                "Dạ $em mở máy ảnh cho $anh đây ạ! [MOOD:HAPPY]" to ("open_camera" to "{}")
            }
            lower.contains("bản đồ") || lower.contains("chỉ đường") -> {
                val query = original.replace(Regex("(?i)mở bản đồ|chỉ đường|tới|đến"), "").trim()
                "Dạ $em mở bản đồ để $anh xem đường nhé! [MOOD:CURIOUS]" to ("open_maps" to "{\"query\":\"$query\"}")
            }
            lower.contains("ghi nhớ") || lower.contains("nhớ giúp") -> {
                val content = original.replace(Regex("(?i)hãy ghi nhớ|ghi nhớ giúp|ghi nhớ|nhớ giúp"), "").trim()
                val safe = content.replace("\"", "'")
                "Dạ $em đã lưu vào bộ nhớ dài hạn cho $anh rồi ạ! [MOOD:HAPPY]" to ("save_memory" to "{\"title\":\"Ghi nhớ nhanh\",\"content\":\"$safe\"}")
            }
            lower.contains("thêm việc") || lower.contains("công việc") || lower.contains("nhắc tôi") || lower.contains("nhắc anh") -> {
                val task = original.replace(Regex("(?i)thêm công việc|thêm việc|nhắc tôi|nhắc anh"), "").trim().ifBlank { "Công việc mới" }
                val safe = task.replace("\"", "'")
                "Dạ $em đã thêm vào danh sách công việc và đặt nhắc nhở cho $anh ạ! [MOOD:HAPPY]" to ("create_task" to "{\"title\":\"$safe\"}")
            }
            lower.contains("báo thức") -> {
                "Dạ $em chuẩn bị đặt báo thức giúp $anh đây ạ! [MOOD:HAPPY]" to ("create_alarm" to "{\"hour\":7,\"minute\":0,\"label\":\"Báo thức Lạc Lạc\"}")
            }
            lower.contains("tăng âm lượng") -> {
                "Dạ $em tăng âm lượng lên cho $anh nhé!" to ("adjust_volume" to "{\"direction\":\"up\"}")
            }
            lower.contains("giảm âm lượng") -> {
                "Dạ $em giảm âm lượng xuống cho $anh nhé!" to ("adjust_volume" to "{\"direction\":\"down\"}")
            }
            lower.contains("tạo dự án") || lower.contains("dự án mới") -> {
                val projName = original.replace(Regex("(?i)tạo dự án|dự án mới|là|:"), "").trim().ifBlank { "Dự án cá nhân mới" }
                val safe = projName.replace("\"", "'")
                "Dạ $em đã tạo dự án \"$safe\" trong Lac Lac Agent Core để theo dõi tiến độ cho $anh! [MOOD:HAPPY]" to ("create_project" to "{\"name\":\"$safe\"}")
            }
            lower.contains("dự án") || lower.contains("tiến độ") -> {
                "Dạ đây là danh sách các dự án mà Lac Lac Agent Core đang theo dõi cho $anh ạ! [MOOD:CURIOUS]" to ("list_active_projects" to "{}")
            }
            lower.contains("tổng hợp hôm nay") || lower.contains("briefing") || lower.contains("bản tin chủ động") -> {
                "Dạ $em chạy chu kỳ tổng hợp ngữ cảnh hôm nay giúp $anh ngay đây ạ! [MOOD:HAPPY]" to ("generate_daily_brief" to "{}")
            }
            else -> null
        }
    }
}
