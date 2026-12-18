package com.example.agent

import com.example.data.ai.AiRequest
import com.example.data.ai.AiStreamEvent
import com.example.data.ai.HybridAiRouter
import com.example.data.ai.SystemPromptBuilder
import com.example.data.local.AgentInsightDao
import com.example.data.local.AgentInsightEntity
import com.example.data.local.AgentProjectDao
import com.example.data.local.AgentProjectEntity
import com.example.data.local.DocumentDao
import com.example.data.local.MemoryDao
import com.example.data.local.MemoryItemEntity
import com.example.data.local.RobotTaskEntity
import com.example.data.local.SystemLogDao
import com.example.data.local.SystemLogEntity
import com.example.data.local.TaskDao
import com.example.domain.model.AgentActionType
import com.example.domain.model.AgentAutonomyLevel
import com.example.domain.model.AgentInsightType
import com.example.domain.model.ContextSourceStatus
import com.example.domain.model.DeviceTelemetry
import com.example.domain.model.MemoryCategory
import com.example.domain.model.ProjectStatus
import com.example.domain.model.RobotConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class ProactiveCycleSummary(
    val newInsightsCount: Int,
    val highPriorityHeadline: String? = null
)

class LacLacAgentCore(
    private val projectDao: AgentProjectDao,
    private val insightDao: AgentInsightDao,
    private val memoryDao: MemoryDao,
    private val taskDao: TaskDao,
    private val documentDao: DocumentDao,
    private val logDao: SystemLogDao
) {

    fun buildContextSources(
        config: RobotConfig,
        telemetry: DeviceTelemetry,
        projectCount: Int,
        memoryCount: Int,
        docCount: Int,
        openTaskCount: Int
    ): List<ContextSourceStatus> {
        return listOf(
            ContextSourceStatus("chat", "Hội thoại", if (config.agent.autoExtractContextFromChat) "Tự trích xuất ngữ cảnh" else "Thủ công", config.agent.autoExtractContextFromChat),
            ContextSourceStatus("projects", "Dự án", "$projectCount dự án đang theo dõi", projectCount > 0),
            ContextSourceStatus("memory", "Ký ức dài hạn", "$memoryCount mục cục bộ", memoryCount > 0),
            ContextSourceStatus("docs", "Kho tài liệu RAG", "$docCount tài liệu đã nạp", docCount > 0),
            ContextSourceStatus("tasks", "Việc làm & Nhắc nhở", "$openTaskCount việc chưa xong", openTaskCount > 0),
            ContextSourceStatus(
                "device",
                "Z Flip 5 Telemetry",
                "Pin ${telemetry.batteryPercent}% • ${if (telemetry.isFoldedOrCompactCover) "Cover" else "Màn chính"}",
                config.agent.contextFusionEnabled
            )
        )
    }

    suspend fun buildUnifiedContextSnapshot(
        config: RobotConfig,
        telemetry: DeviceTelemetry
    ): String = withContext(Dispatchers.IO) {
        if (!config.agent.autonomousEnabled || !config.agent.contextFusionEnabled) return@withContext ""

        val projects = projectDao.getActiveOnce().take(5)
        val tasks = taskDao.getAllOnce().filter { !it.isCompleted }.take(6)
        val docs = documentDao.getAllDocumentsOnce().take(4)
        val memories = memoryDao.getAllOnce().take(4)

        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val partOfDay = when (hour) {
            in 5..10 -> "Buổi sáng"
            in 11..13 -> "Buổi trưa"
            in 14..17 -> "Buổi chiều"
            in 18..22 -> "Buổi tối"
            else -> "Đêm khuya"
        }
        val dateStr = SimpleDateFormat("HH:mm, EEEE dd/MM/yyyy", Locale("vi", "VN")).format(Date())

        buildString {
            appendLine("Thời điểm hiện tại: $dateStr ($partOfDay)")
            appendLine("Chế độ tự chủ Agent: ${config.agent.autonomyLevel.labelVi}")
            appendLine("Thiết bị: Samsung Galaxy Z Flip 5 • Pin ${telemetry.batteryPercent}% (${if (telemetry.isCharging) "đang sạc" else "dùng pin"}) • Mạng: ${telemetry.networkTypeVi} • Gập Cover: ${telemetry.isFoldedOrCompactCover}")
            if (projects.isNotEmpty()) {
                appendLine("Dự án đang thực hiện (${projects.size}):")
                projects.forEach { p ->
                    val milestone = if (p.nextMilestone.isNotBlank()) " • Bước tiếp theo: ${p.nextMilestone}" else ""
                    appendLine("  - [${p.progressPercent}%] ${p.name}: ${p.summary.ifBlank { "Đang theo dõi" }}$milestone")
                }
            }
            if (tasks.isNotEmpty()) {
                appendLine("Việc cần làm còn tồn (${tasks.size}):")
                tasks.forEach { t ->
                    appendLine("  - ${t.title}${if (t.isReminderScheduled) " (đã hẹn nhắc)" else ""}")
                }
            }
            if (docs.isNotEmpty()) {
                appendLine("Tài liệu RAG hiện có: ${docs.joinToString(", ") { it.title }}")
            }
            if (memories.isNotEmpty()) {
                appendLine("Ghi nhớ gần đây: ${memories.joinToString(" | ") { "${it.title}: ${it.content}" }}")
            }
        }.trim()
    }

    suspend fun observeAndExtractFromTurn(
        userText: String,
        config: RobotConfig
    ): String? = withContext(Dispatchers.IO) {
        if (!config.agent.autonomousEnabled || !config.agent.autoExtractContextFromChat) return@withContext null
        val clean = userText.trim()
        if (clean.length < 10) return@withContext null

        val lower = clean.lowercase(Locale("vi", "VN"))
        var capturedLabel: String? = null

        // 1. Detect project context
        val projectRegex = Regex("(?:dự án|project|kế hoạch|đang làm)\\s+([^.,;!?\\n]{3,55})", RegexOption.IGNORE_CASE)
        val projectMatch = projectRegex.find(clean)
        if (projectMatch != null) {
            val rawName = projectMatch.groupValues[1].trim()
                .replace(Regex("^(là|của anh|của mình|về)\\s+", RegexOption.IGNORE_CASE), "")
                .trim()
            if (rawName.length >= 3) {
                val existing = projectDao.getAllOnce().firstOrNull {
                    it.name.equals(rawName, ignoreCase = true) || rawName.contains(it.name, ignoreCase = true)
                }
                if (existing == null) {
                    projectDao.insert(
                        AgentProjectEntity(
                            name = rawName.replaceFirstChar { it.uppercase() },
                            summary = clean.take(180),
                            status = ProjectStatus.ACTIVE.name,
                            priority = 1,
                            progressPercent = 15,
                            nextMilestone = "Xác định đầu việc ưu tiên đầu tiên"
                        )
                    )
                    insightDao.insert(
                        AgentInsightEntity(
                            type = AgentInsightType.CONTEXT_CAPTURE.name,
                            priority = 2,
                            title = "Đã nhận diện dự án mới: ${rawName.replaceFirstChar { it.uppercase() }}",
                            summary = "Lạc Lạc tự động thêm dự án từ hội thoại của anh để theo dõi tiến độ và ngữ cảnh xuyên suốt.",
                            rationale = "Phát hiện từ khóa dự án trong câu: \"${clean.take(90)}\"",
                            suggestedActionLabel = "Lập kế hoạch bước tiếp theo",
                            suggestedActionType = AgentActionType.ASK_AGENT.name,
                            suggestedActionPayload = "Hãy giúp ${config.personality.userAddress} chia nhỏ 3 bước tiếp theo cho dự án $rawName.",
                            sourceTagsCsv = "Hội thoại,Dự án"
                        )
                    )
                    capturedLabel = "Đã tự nhận diện dự án \"$rawName\""
                } else {
                    projectDao.update(existing.copy(lastActivityAt = System.currentTimeMillis()))
                }
            }
        }

        // 2. Detect preferences or habits automatically
        val prefTrigger = lower.contains("anh thích ") || lower.contains("mình thích ") ||
            lower.contains("anh hay ") || lower.contains("thói quen của anh") ||
            lower.contains("ưu tiên ")
        if (prefTrigger && !lower.contains("ghi nhớ")) {
            val allMem = memoryDao.getAllOnce()
            val alreadyStored = allMem.any { it.content.equals(clean, ignoreCase = true) }
            if (!alreadyStored) {
                val category = if (lower.contains("hay ") || lower.contains("thói quen")) {
                    MemoryCategory.HABIT.name
                } else {
                    MemoryCategory.PREFERENCE.name
                }
                memoryDao.insert(
                    MemoryItemEntity(
                        category = category,
                        title = "Ngữ cảnh tự động từ hội thoại",
                        content = clean.take(220)
                    )
                )
                capturedLabel = capturedLabel ?: "Đã lưu thói quen/sở thích vào Bộ nhớ"
            }
        }

        // 3. Detect actionable commitment not explicitly sent as create_task
        val actionTrigger = (lower.contains("cần phải ") || lower.contains("chiều nay ") ||
            lower.contains("sáng mai ") || lower.contains("hẹn ") || lower.contains("deadline ")) &&
            !lower.contains("thêm việc") && !lower.contains("báo thức")
        if (actionTrigger) {
            val titleCandidate = clean.take(72)
            if (config.agent.autonomyLevel != AgentAutonomyLevel.ADVISOR) {
                val existingTasks = taskDao.getAllOnce()
                if (existingTasks.none { it.title.equals(titleCandidate, ignoreCase = true) }) {
                    insightDao.insert(
                        AgentInsightEntity(
                            type = AgentInsightType.SUGGESTED_ACTION.name,
                            priority = 1,
                            title = "Đề xuất tạo việc cần làm từ hội thoại",
                            summary = titleCandidate,
                            rationale = "Phát hiện cam kết hành động/mốc thời gian trong lời nói của anh.",
                            suggestedActionLabel = "Thêm vào Việc làm",
                            suggestedActionType = AgentActionType.CREATE_TASK.name,
                            suggestedActionPayload = titleCandidate,
                            sourceTagsCsv = "Hội thoại,Việc làm"
                        )
                    )
                    capturedLabel = capturedLabel ?: "Đã tạo đề xuất việc làm chủ động"
                }
            }
        }

        if (capturedLabel != null) {
            logDao.insert(
                SystemLogEntity(
                    level = "INFO",
                    category = "AgentCore",
                    message = capturedLabel
                )
            )
        }
        capturedLabel
    }

    suspend fun ingestSharedContext(
        title: String,
        content: String,
        config: RobotConfig
    ): String = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim().ifBlank { "Ngữ cảnh nạp thủ công" }
        val cleanContent = content.trim()
        if (cleanContent.isBlank()) return@withContext "Chưa có nội dung ngữ cảnh để nạp."

        memoryDao.insert(
            MemoryItemEntity(
                category = MemoryCategory.KNOWLEDGE.name,
                title = cleanTitle,
                content = cleanContent
            )
        )
        val extracted = observeAndExtractFromTurn("$cleanTitle: $cleanContent", config)
        insightDao.insert(
            AgentInsightEntity(
                type = AgentInsightType.CONTEXT_CAPTURE.name,
                priority = 2,
                title = "Đã tiếp nhận ngữ cảnh: $cleanTitle",
                summary = cleanContent.take(180),
                rationale = extracted ?: "Đã lưu vào Bộ nhớ dài hạn để Lac Lac Agent Core sử dụng xuyên suốt.",
                suggestedActionLabel = "Hỏi Agent phân tích",
                suggestedActionType = AgentActionType.ASK_AGENT.name,
                suggestedActionPayload = "Dựa vào ngữ cảnh \"$cleanTitle\", hãy tóm tắt điểm quan trọng và gợi ý việc cần làm.",
                sourceTagsCsv = "Nguồn nạp,Ký ức"
            )
        )
        "Đã nạp ngữ cảnh \"$cleanTitle\" vào Lac Lac Agent Core."
    }

    suspend fun runProactiveCycle(
        config: RobotConfig,
        telemetry: DeviceTelemetry,
        forceRefresh: Boolean = false
    ): ProactiveCycleSummary = withContext(Dispatchers.IO) {
        if (!config.agent.autonomousEnabled) return@withContext ProactiveCycleSummary(0)

        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val dayStart = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val projects = projectDao.getActiveOnce()
        val tasks = taskDao.getAllOnce()
        val openTasks = tasks.filter { !it.isCompleted }
        val memories = memoryDao.getAllOnce()
        val docs = documentDao.getAllDocumentsOnce()
        val existingInsights = insightDao.getActiveOnce()

        var createdCount = 0
        var headline: String? = null

        // 1. Morning Briefing or Evening Review
        val isEvening = hour >= 18
        val briefType = if (isEvening) AgentInsightType.EVENING_REVIEW else AgentInsightType.MORNING_BRIEFING
        val hasTodayBrief = existingInsights.any {
            it.type == briefType.name && it.createdAt >= dayStart
        }
        if (forceRefresh || !hasTodayBrief) {
            val userDisplay = "${config.personality.userAddress} ${config.personality.userName}"
            val briefTitle = if (isEvening) {
                "Tổng kết cuối ngày cho $userDisplay"
            } else {
                "Bản tin chủ động hôm nay cho $userDisplay"
            }
            val doneCount = tasks.count { it.isCompleted }
            val topProj = projects.firstOrNull()
            val briefSummary = buildString {
                if (isEvening) {
                    append("Hôm nay đã hoàn thành $doneCount công việc, còn ${openTasks.size} việc đang chờ.")
                } else {
                    append("Hiện có ${projects.size} dự án đang chạy và ${openTasks.size} đầu việc ưu tiên.")
                }
                if (topProj != null) {
                    append(" Trọng tâm: \"${topProj.name}\" (${topProj.progressPercent}%)")
                    if (topProj.nextMilestone.isNotBlank()) {
                        append(" — bước tiếp theo: ${topProj.nextMilestone}.")
                    } else {
                        append(".")
                    }
                }
                if (docs.isNotEmpty() || memories.isNotEmpty()) {
                    append(" Đã đồng bộ ${memories.size} ký ức và ${docs.size} tài liệu RAG.")
                }
            }
            insightDao.insert(
                AgentInsightEntity(
                    type = briefType.name,
                    priority = 1,
                    title = briefTitle,
                    summary = briefSummary,
                    rationale = "Tổng hợp đa nguồn từ Dự án (${projects.size}), Công việc (${openTasks.size}), Ký ức (${memories.size}) & Tài liệu (${docs.size}).",
                    suggestedActionLabel = if (openTasks.isNotEmpty() || projects.isNotEmpty()) "Lập kế hoạch hành động" else "Tạo dự án đầu tiên",
                    suggestedActionType = if (openTasks.isNotEmpty() || projects.isNotEmpty()) AgentActionType.ASK_AGENT.name else AgentActionType.OPEN_ROUTE.name,
                    suggestedActionPayload = if (openTasks.isNotEmpty() || projects.isNotEmpty()) {
                        "Dựa vào các dự án và công việc hiện tại, hãy sắp xếp 3 việc quan trọng nhất để ${config.personality.userAddress} tập trung ngay bây giờ."
                    } else "tasks",
                    sourceTagsCsv = "Dự án,Việc làm,Ký ức,RAG"
                )
            )
            createdCount++
            headline = briefTitle
        }

        // 2. Stalled or Active Project Nudge
        val staleThresholdMs = 36L * 3600_000L
        val nudgeCandidate = projects.firstOrNull { p ->
            (now - p.lastActivityAt > staleThresholdMs || p.progressPercent in 10..85) &&
                existingInsights.none { ins ->
                    ins.type == AgentInsightType.PROJECT_NUDGE.name &&
                        ins.createdAt >= dayStart &&
                        ins.title.contains(p.name, ignoreCase = true)
                }
        }
        if (nudgeCandidate != null) {
            val milestoneText = nudgeCandidate.nextMilestone.ifBlank { "Cập nhật mốc tiến độ kế tiếp" }
            insightDao.insert(
                AgentInsightEntity(
                    type = AgentInsightType.PROJECT_NUDGE.name,
                    priority = nudgeCandidate.priority,
                    title = "Đẩy tiến độ dự án: ${nudgeCandidate.name} (${nudgeCandidate.progressPercent}%)",
                    summary = "Bước tiếp theo đang chờ: $milestoneText.",
                    rationale = "Theo dõi liên tục các dự án đang hoạt động để không bị trễ nhịp.",
                    suggestedActionLabel = "Tạo việc làm cho bước này",
                    suggestedActionType = AgentActionType.CREATE_TASK.name,
                    suggestedActionPayload = "[${nudgeCandidate.name}] $milestoneText",
                    sourceTagsCsv = "Dự án,Agent Core"
                )
            )
            createdCount++
            if (headline == null) headline = "Dự án ${nudgeCandidate.name} đang chờ bước tiếp theo"
        }

        // 3. Deadline Alert for Tasks due within 6 hours or overdue
        val dueSoonTask = openTasks.firstOrNull { t ->
            val due = t.dueAtMillis ?: return@firstOrNull false
            (due - now) <= 6L * 3600_000L &&
                existingInsights.none { ins ->
                    ins.type == AgentInsightType.DEADLINE_ALERT.name &&
                        ins.createdAt >= dayStart &&
                        ins.summary.contains(t.title, ignoreCase = true)
                }
        }
        if (dueSoonTask != null) {
            val isOverdue = (dueSoonTask.dueAtMillis ?: now) < now
            insightDao.insert(
                AgentInsightEntity(
                    type = AgentInsightType.DEADLINE_ALERT.name,
                    priority = 1,
                    title = if (isOverdue) "Công việc đã quá hạn" else "Công việc sắp đến hạn",
                    summary = dueSoonTask.title,
                    rationale = "Phát hiện từ danh sách Việc làm & Nhắc nhở cục bộ.",
                    suggestedActionLabel = "Xem danh sách việc",
                    suggestedActionType = AgentActionType.OPEN_ROUTE.name,
                    suggestedActionPayload = "tasks",
                    sourceTagsCsv = "Việc làm"
                )
            )
            createdCount++
            headline = headline ?: "${if (isOverdue) "Quá hạn" else "Sắp đến hạn"}: ${dueSoonTask.title}"
        }

        // 4. Device Care on Galaxy Z Flip 5
        val lowBatt = telemetry.batteryPercent <= 18 && !telemetry.isCharging
        val hasDeviceAlertToday = existingInsights.any {
            it.type == AgentInsightType.DEVICE_CARE.name && it.createdAt >= dayStart
        }
        if (lowBatt && !hasDeviceAlertToday) {
            insightDao.insert(
                AgentInsightEntity(
                    type = AgentInsightType.DEVICE_CARE.name,
                    priority = 2,
                    title = "Pin Z Flip 5 còn ${telemetry.batteryPercent}%",
                    summary = "Lạc Lạc đề xuất chuyển hiệu năng sang Tiết kiệm pin hoặc cắm sạc để duy trì tương tác giọng nói ổn định.",
                    rationale = "Cảm biến pin & năng lượng Samsung Galaxy Z Flip 5.",
                    suggestedActionLabel = "Mở Hiệu năng & Pin",
                    suggestedActionType = AgentActionType.OPEN_ROUTE.name,
                    suggestedActionPayload = "performance_battery",
                    sourceTagsCsv = "Z Flip 5"
                )
            )
            createdCount++
        }

        if (createdCount > 0) {
            logDao.insert(
                SystemLogEntity(
                    level = "INFO",
                    category = "AgentCore",
                    message = "Chu kỳ chủ động tạo $createdCount gợi ý mới."
                )
            )
        }
        ProactiveCycleSummary(createdCount, headline)
    }

    suspend fun generateSmartBriefWithAi(
        config: RobotConfig,
        telemetry: DeviceTelemetry,
        router: HybridAiRouter
    ): String {
        val snapshot = buildUnifiedContextSnapshot(config, telemetry)
        val prompt = """
            Dựa trên toàn bộ bối cảnh đa nguồn dưới đây của chủ nhân ${config.personality.userName}, hãy đóng vai Lac Lac Agent Core (lấy cảm hứng từ Personal AI Agent / Dot) viết một bản tóm tắt điều hành súc tích (tối đa 5 dòng) gồm:
            1) Trạng thái tổng quan hôm nay
            2) Top 2 ưu tiên hành động ngay lúc này
            3) Một lời nhắn đồng hành tinh tế.
            Không dùng thẻ [MOOD] hay [[TOOL]].
            Bối cảnh:
            $snapshot
        """.trimIndent()

        val routing = router.resolveProvider(config, telemetry, prompt)
        var finalSummary = ""
        if (routing.provider.isOnline) {
            val req = AiRequest(
                userText = prompt,
                recentHistory = emptyList(),
                systemPrompt = SystemPromptBuilder.build(config, "", "", "", snapshot)
            )
            router.resolveProvider(config, telemetry, prompt).provider.generateStreaming(req).collect { ev ->
                if (ev is AiStreamEvent.Completed) {
                    finalSummary = ev.fullText.trim()
                }
            }
        }

        if (finalSummary.isBlank()) {
            // Clean deterministic on-device synthesis fallback
            val projects = withContext(Dispatchers.IO) { projectDao.getActiveOnce() }
            val openTasks = withContext(Dispatchers.IO) { taskDao.getAllOnce().filter { !it.isCompleted } }
            finalSummary = buildString {
                appendLine("• Tổng quan: ${projects.size} dự án đang chạy, ${openTasks.size} công việc còn mở (Z Flip 5 pin ${telemetry.batteryPercent}%).")
                val topProj = projects.firstOrNull()
                if (topProj != null) {
                    appendLine("• Ưu tiên 1: Tiếp tục \"${topProj.name}\" (${topProj.progressPercent}%) — ${topProj.nextMilestone.ifBlank { "cập nhật cột mốc" }}.")
                }
                val topTask = openTasks.firstOrNull()
                if (topTask != null) {
                    appendLine("• Ưu tiên 2: Xử lý việc \"${topTask.title}\".")
                }
                append("• Lời nhắn: ${config.personality.robotPronoun.replaceFirstChar { it.uppercase() }} luôn theo sát tiến độ cùng ${config.personality.userAddress} ${config.personality.userName}!")
            }
        }

        withContext(Dispatchers.IO) {
            insightDao.insert(
                AgentInsightEntity(
                    type = AgentInsightType.SUGGESTED_ACTION.name,
                    priority = 1,
                    title = if (routing.provider.isOnline) "AI Smart Brief (${routing.provider.displayName})" else "Smart Brief Cục Bộ",
                    summary = finalSummary,
                    rationale = "Phân tích tổng hợp đa nguồn từ Lac Lac Agent Core.",
                    suggestedActionLabel = "Thảo luận sâu với Lạc Lạc",
                    suggestedActionType = AgentActionType.ASK_AGENT.name,
                    suggestedActionPayload = "Dựa trên bản Smart Brief vừa tạo, hãy giúp ${config.personality.userAddress} bắt đầu bước ưu tiên 1 ngay nhé.",
                    sourceTagsCsv = if (routing.provider.isOnline) "AI Cloud,Dự án,Việc làm" else "Agent Cục Bộ,Dự án,Việc làm"
                )
            )
        }
        return finalSummary
    }
}
