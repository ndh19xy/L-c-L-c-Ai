package com.example.tools

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.MediaStore
import android.view.KeyEvent
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.local.AgentProjectDao
import com.example.data.local.AgentProjectEntity
import com.example.data.local.MemoryDao
import com.example.data.local.MemoryItemEntity
import com.example.data.local.RobotTaskEntity
import com.example.data.local.SystemLogDao
import com.example.data.local.SystemLogEntity
import com.example.data.local.TaskDao
import com.example.domain.model.DeviceTelemetry
import com.example.domain.model.MemoryCategory
import com.example.domain.model.ProjectStatus
import com.example.service.ReminderWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class ToolDescriptor(
    val id: String,
    val nameVi: String,
    val descriptionVi: String,
    val inputSchemaDesc: String,
    val requiresUserConfirmation: Boolean,
    val permissionNoteVi: String
)

data class PendingToolConfirmation(
    val toolId: String,
    val titleVi: String,
    val detailVi: String,
    val argsJson: String
)

data class ToolExecutionResult(
    val success: Boolean,
    val messageVi: String,
    val pendingConfirmation: PendingToolConfirmation? = null
)

class ToolRegistry(
    private val context: Context,
    private val memoryDao: MemoryDao,
    private val taskDao: TaskDao,
    private val projectDao: AgentProjectDao,
    private val logDao: SystemLogDao,
    private val telemetryProvider: () -> DeviceTelemetry,
    private val briefingTrigger: suspend () -> String
) {
    private var torchEnabled = false

    val tools: List<ToolDescriptor> = listOf(
        ToolDescriptor("get_datetime", "Đọc ngày giờ", "Xem giờ và ngày hiện tại", "{}", false, "Không cần quyền"),
        ToolDescriptor("check_battery", "Kiểm tra pin", "Xem phần trăm pin và trạng thái sạc", "{}", false, "Không cần quyền"),
        ToolDescriptor("check_network", "Kiểm tra mạng", "Xem trạng thái Wi-Fi / Dữ liệu di động", "{}", false, "ACCESS_NETWORK_STATE"),
        ToolDescriptor("toggle_flashlight", "Đèn pin", "Bật hoặc tắt đèn flash", "{\"enable\": true/false}", false, "CameraManager Torch API"),
        ToolDescriptor("adjust_volume", "Điều chỉnh âm lượng", "Tăng hoặc giảm âm lượng media", "{\"direction\": \"up\"|\"down\"}", false, "AudioManager"),
        ToolDescriptor("media_control", "Điều khiển phát nhạc", "Phát / tạm dừng / bài tiếp theo", "{\"action\": \"play_pause\"|\"next\"|\"prev\"}", false, "Media KeyEvent"),
        ToolDescriptor("create_alarm", "Tạo báo thức", "Đặt báo thức hệ thống", "{\"hour\": 7, \"minute\": 0, \"label\": \"...\"}", false, "SET_ALARM"),
        ToolDescriptor("create_task", "Quản lý công việc", "Thêm việc cần làm vào danh sách", "{\"title\": \"...\"}", false, "Room cục bộ"),
        ToolDescriptor("create_reminder", "Tạo lời nhắc", "Lên lịch thông báo nhắc sau N phút", "{\"title\": \"...\", \"delayMinutes\": 15}", false, "POST_NOTIFICATIONS"),
        ToolDescriptor("save_memory", "Tạo ghi chú / Ghi nhớ", "Lưu vào bộ nhớ dài hạn của robot", "{\"title\": \"...\", \"content\": \"...\"}", false, "Room cục bộ"),
        ToolDescriptor("open_camera", "Mở camera", "Khởi chạy ứng dụng máy ảnh", "{}", true, "Intent Camera"),
        ToolDescriptor("open_maps", "Mở bản đồ", "Tìm địa điểm trên bản đồ", "{\"query\": \"...\"}", true, "Intent geo:"),
        ToolDescriptor("open_website", "Mở website", "Mở đường dẫn trên trình duyệt", "{\"url\": \"https://...\"}", true, "Intent ACTION_VIEW"),
        ToolDescriptor("web_search", "Tìm kiếm thông tin", "Mở trình duyệt tìm kiếm", "{\"query\": \"...\"}", true, "Intent ACTION_VIEW"),
        ToolDescriptor("open_app", "Mở ứng dụng", "Mở ứng dụng theo tên", "{\"appName\": \"...\"}", true, "Targeted <queries>"),
        ToolDescriptor("open_dialer", "Mở trình gọi điện", "Điền số vào trình gọi điện để bạn bấm gọi", "{\"phone\": \"...\"}", true, "ACTION_DIAL (không tự gọi)"),
        ToolDescriptor("compose_sms", "Soạn tin nhắn", "Mở ứng dụng nhắn tin với nội dung soạn sẵn", "{\"phone\": \"...\", \"body\": \"...\"}", true, "ACTION_SENDTO (không tự gửi)"),
        ToolDescriptor("create_project", "Tạo dự án theo dõi", "Thêm dự án mới vào Lac Lac Agent Core", "{\"name\": \"...\", \"summary\": \"...\", \"nextMilestone\": \"...\"}", false, "Room cục bộ"),
        ToolDescriptor("update_project_progress", "Cập nhật tiến độ dự án", "Cập nhật phần trăm và mốc tiếp theo của dự án", "{\"projectName\": \"...\", \"progress\": 50, \"nextMilestone\": \"...\"}", false, "Room cục bộ"),
        ToolDescriptor("list_active_projects", "Xem dự án đang chạy", "Liệt kê các dự án và tiến độ hiện tại", "{}", false, "Room cục bộ"),
        ToolDescriptor("generate_daily_brief", "Tổng hợp Briefing chủ động", "Chạy chu kỳ Agent Core tạo bản tin ưu tiên hôm nay", "{}", false, "Agent Core cục bộ")
    )

    fun buildPromptSchemaSummary(): String {
        return tools.joinToString("\n") { "- ${it.id}: ${it.descriptionVi} | args: ${it.inputSchemaDesc}" }
    }

    suspend fun execute(
        toolId: String,
        argsJson: String,
        confirmedByUser: Boolean = false
    ): ToolExecutionResult = withContext(Dispatchers.Main) {
        val desc = tools.firstOrNull { it.id == toolId }
            ?: return@withContext ToolExecutionResult(false, "Công cụ '$toolId' không tồn tại trong hệ thống.")

        val args = runCatching { JSONObject(argsJson.ifBlank { "{}" }) }.getOrDefault(JSONObject())

        if (desc.requiresUserConfirmation && !confirmedByUser) {
            val detail = when (toolId) {
                "open_dialer" -> "Mở trình gọi điện tới số: ${args.optString("phone", "(chưa rõ)")}"
                "compose_sms" -> "Soạn tin nhắn tới ${args.optString("phone", "")}: ${args.optString("body", "")}"
                "open_website" -> "Mở trang web: ${args.optString("url", "")}"
                "web_search" -> "Tìm kiếm trên web: ${args.optString("query", "")}"
                "open_app" -> "Mở ứng dụng: ${args.optString("appName", "")}"
                "open_maps" -> "Mở bản đồ tìm: ${args.optString("query", "")}"
                "open_camera" -> "Mở ứng dụng Camera của máy"
                else -> desc.descriptionVi
            }
            return@withContext ToolExecutionResult(
                success = false,
                messageVi = "Cần xác nhận của bạn trước khi thực hiện: $detail",
                pendingConfirmation = PendingToolConfirmation(toolId, desc.nameVi, detail, argsJson)
            )
        }

        val result = when (toolId) {
            "get_datetime" -> {
                val fmt = SimpleDateFormat("HH:mm:ss, EEEE dd/MM/yyyy", Locale("vi", "VN"))
                ToolExecutionResult(true, "Hiện tại là ${fmt.format(Date())}.")
            }
            "check_battery" -> {
                val t = telemetryProvider()
                val chargeStr = if (t.isCharging) "đang sạc" else "đang dùng pin"
                ToolExecutionResult(true, "Pin hiện tại: ${t.batteryPercent}% ($chargeStr), nhiệt độ: ${t.thermalLabelVi}.")
            }
            "check_network" -> {
                val t = telemetryProvider()
                ToolExecutionResult(true, "Trạng thái mạng: ${t.networkTypeVi}.")
            }
            "toggle_flashlight" -> toggleFlashlight(args.optBoolean("enable", !torchEnabled))
            "adjust_volume" -> adjustVolume(args.optString("direction", "up"))
            "media_control" -> dispatchMediaKey(args.optString("action", "play_pause"))
            "create_alarm" -> createAlarm(
                hour = args.optInt("hour", 7).coerceIn(0, 23),
                minute = args.optInt("minute", 0).coerceIn(0, 59),
                label = args.optString("label", "Báo thức VMC")
            )
            "create_task" -> {
                val title = args.optString("title", "").ifBlank { "Công việc mới" }
                withContext(Dispatchers.IO) {
                    taskDao.insert(RobotTaskEntity(title = title))
                }
                ToolExecutionResult(true, "Đã thêm công việc: \"$title\".")
            }
            "create_reminder" -> {
                val title = args.optString("title", "Lời nhắc từ Em Bé").ifBlank { "Lời nhắc" }
                val delayMin = args.optInt("delayMinutes", 10).coerceIn(1, 1440)
                scheduleReminder(title, delayMin)
                withContext(Dispatchers.IO) {
                    taskDao.insert(
                        RobotTaskEntity(
                            title = title,
                            dueAtMillis = System.currentTimeMillis() + delayMin * 60_000L,
                            isReminderScheduled = true
                        )
                    )
                }
                ToolExecutionResult(true, "Đã đặt lời nhắc \"$title\" sau $delayMin phút.")
            }
            "save_memory" -> {
                val title = args.optString("title", "Ghi chú").ifBlank { "Ghi chú" }
                val content = args.optString("content", title)
                withContext(Dispatchers.IO) {
                    memoryDao.insert(
                        MemoryItemEntity(
                            category = MemoryCategory.EXPLICIT.name,
                            title = title,
                            content = content
                        )
                    )
                }
                ToolExecutionResult(true, "Đã lưu vào bộ nhớ: \"$content\".")
            }
            "open_camera" -> launchIntent(
                Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
                "Đã mở ứng dụng máy ảnh."
            )
            "open_maps" -> {
                val q = Uri.encode(args.optString("query", "Hồ Hoàn Kiếm, Hà Nội"))
                launchIntent(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$q")), "Đã mở bản đồ.")
            }
            "open_website" -> {
                var url = args.optString("url", "https://www.google.com").trim()
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    url = "https://$url"
                }
                launchIntent(Intent(Intent.ACTION_VIEW, Uri.parse(url)), "Đã mở trình duyệt tới $url.")
            }
            "web_search" -> {
                val q = Uri.encode(args.optString("query", ""))
                launchIntent(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$q")),
                    "Đã mở tìm kiếm web."
                )
            }
            "open_app" -> openTargetApp(args.optString("appName", ""))
            "open_dialer" -> {
                val phone = args.optString("phone", "").filter { it.isDigit() || it == '+' }
                launchIntent(
                    Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")),
                    "Đã mở trình gọi điện với số $phone."
                )
            }
            "compose_sms" -> {
                val phone = args.optString("phone", "").filter { it.isDigit() || it == '+' }
                val body = args.optString("body", "")
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")).apply {
                    putExtra("sms_body", body)
                }
                launchIntent(intent, "Đã mở ứng dụng tin nhắn để bạn xem lại trước khi gửi.")
            }
            "create_project" -> {
                val name = args.optString("name", "").trim().ifBlank { "Dự án mới" }
                val summary = args.optString("summary", "").trim()
                val milestone = args.optString("nextMilestone", "Xác định mục tiêu đầu tiên").trim()
                withContext(Dispatchers.IO) {
                    projectDao.insert(
                        AgentProjectEntity(
                            name = name,
                            summary = summary,
                            status = ProjectStatus.ACTIVE.name,
                            priority = 1,
                            progressPercent = 10,
                            nextMilestone = milestone
                        )
                    )
                }
                ToolExecutionResult(true, "Đã thêm dự án \"$name\" vào Lac Lac Agent Core.")
            }
            "update_project_progress" -> {
                val nameQuery = args.optString("projectName", "").trim()
                val progress = args.optInt("progress", -1)
                val milestone = args.optString("nextMilestone", "").trim()
                val updatedMsg = withContext(Dispatchers.IO) {
                    val all = projectDao.getAllOnce()
                    val target = all.firstOrNull {
                        nameQuery.isNotBlank() && it.name.contains(nameQuery, ignoreCase = true)
                    } ?: all.firstOrNull { it.status == ProjectStatus.ACTIVE.name }
                    if (target == null) {
                        null
                    } else {
                        val nextPct = if (progress in 0..100) progress else (target.progressPercent + 15).coerceAtMost(100)
                        val nextStatus = if (nextPct >= 100) ProjectStatus.COMPLETED.name else target.status
                        projectDao.update(
                            target.copy(
                                progressPercent = nextPct,
                                status = nextStatus,
                                nextMilestone = milestone.ifBlank { target.nextMilestone },
                                lastActivityAt = System.currentTimeMillis()
                            )
                        )
                        "Đã cập nhật dự án \"${target.name}\" lên $nextPct%."
                    }
                }
                if (updatedMsg != null) ToolExecutionResult(true, updatedMsg)
                else ToolExecutionResult(false, "Chưa có dự án nào phù hợp để cập nhật.")
            }
            "list_active_projects" -> {
                val active = withContext(Dispatchers.IO) { projectDao.getActiveOnce() }
                if (active.isEmpty()) {
                    ToolExecutionResult(true, "Hiện chưa có dự án nào đang theo dõi.")
                } else {
                    val text = active.joinToString("\n") { p ->
                        "• ${p.name} (${p.progressPercent}%) — ${p.nextMilestone.ifBlank { p.summary.ifBlank { "Đang thực hiện" } }}"
                    }
                    ToolExecutionResult(true, text)
                }
            }
            "generate_daily_brief" -> {
                val msg = briefingTrigger()
                ToolExecutionResult(true, msg)
            }
            else -> ToolExecutionResult(false, "Công cụ chưa được triển khai.")
        }

        withContext(Dispatchers.IO) {
            logDao.insert(
                SystemLogEntity(
                    level = if (result.success) "TOOL" else "WARN",
                    category = "ToolRegistry",
                    message = "[$toolId] ${result.messageVi}"
                )
            )
        }
        result
    }

    private fun toggleFlashlight(enable: Boolean): ToolExecutionResult {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return ToolExecutionResult(false, "Thiết bị không có đèn flash khả dụng.")
            cm.setTorchMode(cameraId, enable)
            torchEnabled = enable
            ToolExecutionResult(true, if (enable) "Đã bật đèn pin." else "Đã tắt đèn pin.")
        } catch (e: Exception) {
            ToolExecutionResult(false, "Không điều khiển được đèn pin: ${e.message}")
        }
    }

    private fun adjustVolume(direction: String): ToolExecutionResult {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val flag = AudioManager.FLAG_SHOW_UI
        return if (direction == "down") {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, flag)
            ToolExecutionResult(true, "Đã giảm âm lượng media.")
        } else {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, flag)
            ToolExecutionResult(true, "Đã tăng âm lượng media.")
        }
    }

    private fun dispatchMediaKey(action: String): ToolExecutionResult {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val keyCode = when (action) {
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "prev" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        return ToolExecutionResult(true, "Đã gửi lệnh điều khiển phát nhạc ($action).")
    }

    private fun createAlarm(hour: Int, minute: Int, label: String): ToolExecutionResult {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        }
        return launchIntent(intent, "Đã mở Đồng hồ để xác nhận báo thức %02d:%02d.".format(hour, minute))
    }

    private fun scheduleReminder(title: String, delayMinutes: Int) {
        val data = Data.Builder()
            .putString(ReminderWorker.KEY_TITLE, title)
            .build()
        val req = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delayMinutes.toLong(), TimeUnit.MINUTES)
            .setInputData(data)
            .build()
        WorkManager.getInstance(context).enqueue(req)
    }

    private fun openTargetApp(appName: String): ToolExecutionResult {
        if (appName.isBlank()) return ToolExecutionResult(false, "Chưa rõ tên ứng dụng cần mở.")
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        val target = apps.firstOrNull {
            it.loadLabel(pm).toString().contains(appName, ignoreCase = true)
        } ?: return ToolExecutionResult(false, "Không tìm thấy ứng dụng '$appName' trong danh sách cho phép.")

        val launch = pm.getLaunchIntentForPackage(target.activityInfo.packageName)
            ?: return ToolExecutionResult(false, "Không thể mở ứng dụng này.")
        return launchIntent(launch, "Đã mở ${target.loadLabel(pm)}.")
    }

    private fun launchIntent(intent: Intent, okMessage: String): ToolExecutionResult {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            ToolExecutionResult(true, okMessage)
        } catch (e: Exception) {
            ToolExecutionResult(false, "Không có ứng dụng phù hợp để thực hiện thao tác này.")
        }
    }
}
