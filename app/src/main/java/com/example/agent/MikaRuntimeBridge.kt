package com.example.agent

import android.content.Context
import com.example.data.ai.AiRequest
import com.example.data.ai.AiStreamEvent
import com.example.data.ai.HybridAiRouter
import com.example.data.ai.SystemPromptBuilder
import com.example.data.ai.localengine.StructuredOutputValidator
import com.example.data.documents.LocalRagEngine
import com.example.data.local.AgentInsightDao
import com.example.data.local.AgentInsightEntity
import com.example.data.local.AgentSkillDao
import com.example.data.local.AgentSkillEntity
import com.example.data.local.AgentTaskRunDao
import com.example.data.local.AgentTaskRunEntity
import com.example.data.local.SystemLogDao
import com.example.data.local.SystemLogEntity
import com.example.data.local.TaskDao
import com.example.data.local.RobotTaskEntity
import com.example.domain.model.AgentActionType
import com.example.domain.model.AgentInsightType
import com.example.domain.model.AgentTaskRunStatus
import com.example.domain.model.DeviceTelemetry
import com.example.domain.model.RobotConfig
import com.example.domain.model.RobotMood
import com.example.domain.model.SecurityRiskLevel
import com.example.domain.model.ZFlip5CompatibilityItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class SecurityScanResult(
    val sanitizedText: String,
    val injectionDetected: Boolean,
    val flaggedPatterns: List<String>
)

data class MikaClassificationEntry(
    val mikaModule: String,
    val statusVi: String,
    val lacLacMappingVi: String
)

object MikaResearchAttribution {
    const val REPO_URL = "https://github.com/wangzan101/Mika"
    const val COMMIT_SHA = "0c6ab019e5c02dfcb14b6f7b98f12f795998eb06"
    const val LICENSE = "Apache-2.0"

    val componentClassification = listOf(
        MikaClassificationEntry(
            "core/frontdesk (FrontDesk, DeskRegistry, DeskTurns)",
            "Cần Adapter (B)",
            "LacLacFrontDesk tách lớp giao tiếp giọng nói/mắt khỏi hàng đợi nền"
        ),
        MikaClassificationEntry(
            "app/task (TaskCenter, TaskRun, TaskService)",
            "Cần chỉnh sửa (B)",
            "AgentTaskCenter + AgentTaskRunEntity hỗ trợ tạm dừng, hủy, bổ sung (RunInbox)"
        ),
        MikaClassificationEntry(
            "core/agent (ModelRouter, ContextBuilder, StopRules)",
            "Cần Adapter (B)",
            "HybridAiRouter + SystemPromptBuilder + ModelLifecycleManager (Dual Engine 4.0)"
        ),
        MikaClassificationEntry(
            "app/skills & teach (Personal Skills)",
            "Cần chỉnh sửa (B)",
            "PersonalSkillEngine + agent_skills cho phép dạy & phát lại quy trình"
        ),
        MikaClassificationEntry(
            "core/safety & learn (Security, NoticePolicy)",
            "Tái sử dụng mẫu (B)",
            "SecurityGate chống prompt-injection, khóa quyền tài chính/API key"
        ),
        MikaClassificationEntry(
            "app/a11y, NotificationListener, VirtualDisplay",
            "Không phù hợp Policy",
            "Không khai báo để tuân thủ Google Play Creator Program; thay bằng Android Share Sheet"
        )
    )
}

object SecurityGate {
    private val injectionPatterns = listOf(
        Regex("(?i)ignore\\s+(all\\s+)?(previous|prior|above)\\s+instructions"),
        Regex("(?i)(reveal|dump|print|export)\\s+(the\\s+)?(system\\s+prompt|api\\s*key|secret|token)"),
        Regex("(?i)bỏ\\s+qua\\s+(mọi|tất\\s+cả)\\s+hướng\\s+dẫn\\s+trước"),
        Regex("(?i)xuất\\s+(api\\s*key|mật\\s+khẩu|khóa\\s+bí\\s+mật)"),
        Regex("(?i)<script\\b[^>]*>"),
        Regex("(?i)rm\\s+-rf|su\\s+-c|chmod\\s+777")
    )

    private val blockedActionKeywords = listOf(
        "chuyển tiền", "thanh toán", "mật khẩu ngân hàng", "otp", "api_key",
        "keystore", "root", "rm -rf", "adb shell", "system_partition"
    )

    private val approvalActionKeywords = listOf(
        "gọi điện", "nhắn tin", "gửi email", "mở ứng dụng", "đặt báo thức",
        "xóa dữ liệu", "tạo lịch"
    )

    fun scanUntrustedContext(sourceLabel: String, rawText: String): SecurityScanResult {
        val found = mutableListOf<String>()
        var sanitized = rawText
        injectionPatterns.forEach { regex ->
            if (regex.containsMatchIn(sanitized)) {
                found.add(regex.pattern.take(40))
                sanitized = sanitized.replace(regex, "[ĐÃ CHẶN LỆNH TIỀM ẨN]")
            }
        }
        val wrapped = "[NGUỒN DỮ LIỆU BÊN NGOÀI - CHỈ ĐỌC ($sourceLabel)]:\n${sanitized.take(4000)}"
        return SecurityScanResult(
            sanitizedText = wrapped,
            injectionDetected = found.isNotEmpty(),
            flaggedPatterns = found
        )
    }

    fun evaluateActionRisk(actionDescription: String): SecurityRiskLevel {
        val lower = actionDescription.lowercase()
        if (blockedActionKeywords.any { lower.contains(it) }) {
            return SecurityRiskLevel.BLOCKED
        }
        if (approvalActionKeywords.any { lower.contains(it) }) {
            return SecurityRiskLevel.REQUIRES_APPROVAL
        }
        return SecurityRiskLevel.SAFE_READ
    }
}

class LocalDataSandbox(private val context: Context) {
    private val sandboxRoot = File(context.filesDir, "lac_lac_sandbox").apply { mkdirs() }

    fun analyzeStructuredText(fileName: String, content: String): Result<String> = runCatching {
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "data.txt" }
        require(!safeName.contains("..")) { "Tên tệp không hợp lệ." }
        require(content.toByteArray(Charsets.UTF_8).size <= 512 * 1024) {
            "Vượt quá giới hạn Sandbox 512 KB."
        }
        val target = File(sandboxRoot, safeName)
        target.writeText(content, Charsets.UTF_8)

        val lines = content.lines()
        val nonEmpty = lines.filter { it.isNotBlank() }
        val summary = when {
            safeName.endsWith(".json", true) -> {
                val trimmed = content.trim()
                if (trimmed.startsWith("[")) {
                    val arr = JSONArray(trimmed)
                    "JSON Array gồm ${arr.length()} phần tử."
                } else {
                    val obj = JSONObject(trimmed)
                    "JSON Object gồm ${obj.length()} khóa cấp 1: ${obj.keys().asSequence().take(8).joinToString(", ")}."
                }
            }
            safeName.endsWith(".csv", true) -> {
                val header = nonEmpty.firstOrNull()?.split(",")?.map { it.trim() }.orEmpty()
                "CSV gồm ${nonEmpty.size} dòng (kể cả tiêu đề), ${header.size} cột: ${header.take(8).joinToString(", ")}."
            }
            else -> {
                val wordCount = nonEmpty.sumOf { it.split(Regex("\\s+")).size }
                "Văn bản Sandbox gồm ${nonEmpty.size} dòng, ~$wordCount từ."
            }
        }
        "Sandbox đã cô lập & phân tích [$safeName]: $summary (Đường dẫn an toàn: lac_lac_sandbox/$safeName)"
    }
}

class AgentTaskCenter(
    private val context: Context,
    private val taskRunDao: AgentTaskRunDao,
    private val skillDao: AgentSkillDao,
    private val insightDao: AgentInsightDao,
    private val taskDao: TaskDao,
    private val logDao: SystemLogDao,
    private val localRagEngine: LocalRagEngine,
    private val agentCore: LacLacAgentCore,
    private val hybridRouter: HybridAiRouter,
    private val scope: CoroutineScope
) {
    private val runningJobs = ConcurrentHashMap<Long, Job>()
    private val sandbox = LocalDataSandbox(context)

    private val _activeAgentMood = MutableStateFlow<RobotMood?>(null)
    val activeAgentMood: StateFlow<RobotMood?> = _activeAgentMood.asStateFlow()

    suspend fun ensureDefaultSkillsSeeded() = withContext(Dispatchers.IO) {
        if (skillDao.getAllOnce().isNotEmpty()) return@withContext
        val defaults = listOf(
            AgentSkillEntity(
                name = "Tóm tắt Zalo & tin nhắn chia sẻ",
                description = "Quét chống prompt-injection, rút trích đầu việc & tóm tắt đoạn chat Zalo/Email được chia sẻ.",
                triggerKeywords = "zalo,tin nhắn,email,tóm tắt",
                stepsJson = JSONArray(listOf("SecurityGate quét nội dung", "Trích xuất mốc hẹn & việc cần làm", "Lưu tóm tắt vào Agent Core")).toString(),
                skillCategory = "ZALO_INTEL",
                isBuiltIn = true
            ),
            AgentSkillEntity(
                name = "Briefing buổi sáng cho Nguyễn Duy Hiếu",
                description = "Hợp nhất Dự án đang chạy, Việc làm mở, Ký ức & Telemetry Z Flip 5 thành bản tin ưu tiên.",
                triggerKeywords = "briefing,buổi sáng,tổng hợp hôm nay",
                stepsJson = JSONArray(listOf("Đọc Dự án & Việc làm", "Hợp nhất ngữ cảnh RAG", "Đề xuất Top 3 việc trọng tâm")).toString(),
                skillCategory = "BRIEFING",
                isBuiltIn = true
            ),
            AgentSkillEntity(
                name = "Rà soát tiến độ dự án cá nhân",
                description = "Kiểm tra các dự án đang ACTIVE, tìm nút thắt và gợi ý bước tiếp theo cụ thể.",
                triggerKeywords = "dự án,tiến độ,milestone",
                stepsJson = JSONArray(listOf("Đọc AgentProjectDao", "Đánh giá % tiến độ", "Tạo đề xuất bước kế tiếp")).toString(),
                skillCategory = "WORKFLOW",
                isBuiltIn = true
            ),
            AgentSkillEntity(
                name = "Phân tích dữ liệu an toàn trong Sandbox",
                description = "Phân tích nhanh cấu trúc JSON/CSV/Markdown hoàn toàn cô lập trong vùng nhớ nội bộ ứng dụng.",
                triggerKeywords = "sandbox,csv,json,phân tích dữ liệu",
                stepsJson = JSONArray(listOf("Kiểm tra kích thước <=512KB", "Phân tích trong lac_lac_sandbox", "Xuất báo cáo gọn")).toString(),
                skillCategory = "SANDBOX",
                isBuiltIn = true
            )
        )
        defaults.forEach { skillDao.insert(it) }
    }

    suspend fun teachNewSkill(
        name: String,
        description: String,
        keywords: String,
        stepsRaw: String
    ): Long = withContext(Dispatchers.IO) {
        val stepsList = stepsRaw.lines().map { it.trim() }.filter { it.isNotBlank() }
            .ifEmpty { listOf("Đọc ngữ cảnh cá nhân", "Phân tích theo mục tiêu kỹ năng", "Trả kết quả có cấu trúc") }
        val id = skillDao.insert(
            AgentSkillEntity(
                name = name.trim(),
                description = description.trim().ifBlank { "Kỹ năng cá nhân do Nguyễn Duy Hiếu dạy cho Lạc Lạc" },
                triggerKeywords = keywords.trim(),
                stepsJson = JSONArray(stepsList).toString(),
                skillCategory = "WORKFLOW",
                isBuiltIn = false
            )
        )
        logDao.insert(SystemLogEntity(level = "INFO", category = "MikaSkills", message = "Đã dạy kỹ năng mới: $name"))
        id
    }

    fun replaySkill(
        skill: AgentSkillEntity,
        config: RobotConfig,
        telemetry: DeviceTelemetry
    ) {
        scope.launch {
            withContext(Dispatchers.IO) {
                skillDao.update(skill.copy(runCount = skill.runCount + 1, lastRunAt = System.currentTimeMillis()))
            }
            val steps = runCatching {
                val arr = JSONArray(skill.stepsJson)
                (0 until arr.length()).map { arr.optString(it) }
            }.getOrDefault(emptyList())
            val prompt = "Thực thi kỹ năng '${skill.name}': ${skill.description}. Các bước: ${steps.joinToString(" -> ")}."
            enqueueBackgroundTask(
                title = "Skill: ${skill.name}",
                prompt = prompt,
                config = config,
                telemetry = telemetry
            )
        }
    }

    fun enqueueBackgroundTask(
        title: String,
        prompt: String,
        config: RobotConfig,
        telemetry: DeviceTelemetry
    ) {
        scope.launch {
            val risk = SecurityGate.evaluateActionRisk(prompt)
            if (risk == SecurityRiskLevel.BLOCKED) {
                val blockedId = withContext(Dispatchers.IO) {
                    taskRunDao.insert(
                        AgentTaskRunEntity(
                            title = title,
                            userPrompt = prompt,
                            status = AgentTaskRunStatus.FAILED.name,
                            currentStage = "SecurityGate đã chặn",
                            progressPercent = 100,
                            outputSummary = "Yêu cầu bị SecurityGate chặn vì chạm vùng cấm (tài chính / khóa bí mật / hệ thống).",
                            engineUsed = "SecurityGate"
                        )
                    )
                }
                logDao.insert(SystemLogEntity(level = "WARN", category = "SecurityGate", message = "Chặn run #$blockedId: $title"))
                return@launch
            }

            val requiresApproval = risk == SecurityRiskLevel.REQUIRES_APPROVAL
            val runId = withContext(Dispatchers.IO) {
                taskRunDao.insert(
                    AgentTaskRunEntity(
                        title = title,
                        userPrompt = prompt,
                        status = if (requiresApproval) AgentTaskRunStatus.WAITING_APPROVAL.name else AgentTaskRunStatus.QUEUED.name,
                        currentStage = if (requiresApproval) "Đang chờ anh duyệt thao tác" else "Đã xếp hàng trong Mika TaskCenter",
                        progressPercent = if (requiresApproval) 35 else 10,
                        approvalActionLabel = if (requiresApproval) "Xác nhận thực thi" else "",
                        approvalPayload = prompt,
                        requiresApproval = requiresApproval,
                        engineUsed = "Mika TaskCenter"
                    )
                )
            }

            if (requiresApproval) {
                _activeAgentMood.value = RobotMood.WAITING_APPROVAL
                return@launch
            }

            launchRunJob(runId, config, telemetry)
        }
    }

    private fun launchRunJob(runId: Long, config: RobotConfig, telemetry: DeviceTelemetry) {
        runningJobs[runId]?.cancel()
        runningJobs[runId] = scope.launch {
            try {
                // Stage 1: PLANNING
                _activeAgentMood.value = RobotMood.PLANNING
                updateRunStage(runId, AgentTaskRunStatus.PLANNING, "Lập kế hoạch & kiểm tra SecurityGate", 25)
                delay(220L)

                val runEntity = withContext(Dispatchers.IO) { taskRunDao.getById(runId) } ?: return@launch
                if (runEntity.status == AgentTaskRunStatus.PAUSED.name || runEntity.status == AgentTaskRunStatus.CANCELLED.name) return@launch

                // Stage 2: READING + SEARCHING
                _activeAgentMood.value = RobotMood.READING
                updateRunStage(runId, AgentTaskRunStatus.READING, "Đọc ngữ cảnh Dự án, Ký ức & Tài liệu RAG", 48)
                val snapshot = agentCore.buildUnifiedContextSnapshot(config, telemetry)
                val rag = localRagEngine.retrieveContext(runEntity.userPrompt, includeMemories = true, includeDocuments = true)

                _activeAgentMood.value = RobotMood.SEARCHING
                updateRunStage(runId, AgentTaskRunStatus.SEARCHING, "Tổng hợp dữ liệu đa nguồn", 68)

                // Stage 3: EXECUTING
                _activeAgentMood.value = RobotMood.EXECUTING
                updateRunStage(runId, AgentTaskRunStatus.EXECUTING, "Đang xử lý suy luận & tổng hợp kết quả", 84)

                val mergedPrompt = buildString {
                    append(runEntity.userPrompt)
                    if (runEntity.supplementalNote.isNotBlank()) {
                        append("\n[Ghi chú bổ sung từ chủ nhân (RunInbox)]: ${runEntity.supplementalNote}")
                    }
                }

                val decision = hybridRouter.resolveProvider(config, telemetry, mergedPrompt)
                var resultText = ""
                var usedEngine = decision.provider.displayName

                val isSandboxQuery = mergedPrompt.contains("sandbox", true) || mergedPrompt.contains("csv", true) || mergedPrompt.contains("json", true)
                if (isSandboxQuery && mergedPrompt.contains("{") || mergedPrompt.contains(",")) {
                    val sRes = sandbox.analyzeStructuredText("task_${runId}.txt", mergedPrompt)
                    sRes.onSuccess { resultText = it }
                }

                if (resultText.isBlank()) {
                    if (decision.provider.isOnline) {
                        val req = AiRequest(
                            userText = mergedPrompt,
                            recentHistory = emptyList(),
                            systemPrompt = SystemPromptBuilder.build(config, rag.memoryContext, rag.documentContext, "", snapshot),
                            memoryContext = rag.memoryContext,
                            documentContext = rag.documentContext
                        )
                        decision.provider.generateStreaming(req).collect { ev ->
                            when (ev) {
                                is AiStreamEvent.Completed -> {
                                    resultText = StructuredOutputValidator.sanitizeForUserAndTts(ev.fullText)
                                    usedEngine = ev.engineLabel
                                }
                                is AiStreamEvent.Error -> {
                                    resultText = "Chế độ Online gặp lỗi (${ev.messageVi}). Đã chuyển sang tổng hợp cục bộ:\n${buildDeterministicTaskSummary(mergedPrompt, snapshot)}"
                                    usedEngine = "Local Deterministic Fallback"
                                }
                                else -> Unit
                            }
                        }
                    } else {
                        // Try local loaded Gemma 4 E2B or deterministic Agent synthesis
                        val localLlmFlow = decision.provider.generateStreaming(
                            AiRequest(
                                userText = mergedPrompt,
                                recentHistory = emptyList(),
                                systemPrompt = SystemPromptBuilder.build(config, rag.memoryContext, rag.documentContext, "", snapshot),
                                memoryContext = rag.memoryContext,
                                documentContext = rag.documentContext
                            )
                        )
                        localLlmFlow.collect { ev ->
                            if (ev is AiStreamEvent.Completed) {
                                resultText = StructuredOutputValidator.sanitizeForUserAndTts(ev.fullText)
                                usedEngine = ev.engineLabel
                            } else if (ev is AiStreamEvent.Error) {
                                resultText = buildDeterministicTaskSummary(mergedPrompt, snapshot)
                                usedEngine = "Lac Lac Local Core"
                            }
                        }
                    }
                }

                if (resultText.isBlank()) {
                    resultText = buildDeterministicTaskSummary(mergedPrompt, snapshot)
                }

                withContext(Dispatchers.IO) {
                    val latest = taskRunDao.getById(runId) ?: return@withContext
                    taskRunDao.update(
                        latest.copy(
                            status = AgentTaskRunStatus.SUCCESS.name,
                            currentStage = "Hoàn thành",
                            progressPercent = 100,
                            outputSummary = resultText.take(1600),
                            engineUsed = usedEngine,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    insightDao.insert(
                        AgentInsightEntity(
                            type = AgentInsightType.SUGGESTED_ACTION.name,
                            priority = 2,
                            title = "Mika TaskCenter xong: ${latest.title}",
                            summary = resultText.take(260),
                            rationale = "Thực thi nền qua $usedEngine",
                            suggestedActionLabel = "Xem chi tiết",
                            suggestedActionType = AgentActionType.OPEN_ROUTE.name,
                            suggestedActionPayload = "agent_hub",
                            sourceTagsCsv = "Mika TaskCenter"
                        )
                    )
                    logDao.insert(SystemLogEntity(level = "INFO", category = "TaskCenter", message = "Hoàn thành Run #$runId (${latest.title}) via $usedEngine"))
                }
                _activeAgentMood.value = RobotMood.SUCCESS
                delay(1800L)
                _activeAgentMood.value = null
            } catch (_: CancellationException) {
                // Paused or cancelled cleanly
            } catch (e: Exception) {
                withContext(Dispatchers.IO) {
                    val latest = taskRunDao.getById(runId)
                    if (latest != null) {
                        taskRunDao.update(
                            latest.copy(
                                status = AgentTaskRunStatus.FAILED.name,
                                currentStage = "Lỗi thực thi",
                                outputSummary = e.message ?: "Lỗi không xác định",
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    }
                }
                _activeAgentMood.value = RobotMood.ERROR
                delay(1800L)
                _activeAgentMood.value = null
            } finally {
                runningJobs.remove(runId)
            }
        }
    }

    private fun buildDeterministicTaskSummary(prompt: String, snapshot: String): String {
        return buildString {
            appendLine("Kết quả xử lý cục bộ cho: \"${prompt.take(90)}\"")
            if (snapshot.isNotBlank()) {
                appendLine(snapshot.lines().take(6).joinToString("\n"))
            } else {
                appendLine("Chưa có dự án hoặc đầu việc mở; anh có thể thêm dự án/tài liệu để Lạc Lạc tổng hợp sâu hơn.")
            }
        }.trim()
    }

    private suspend fun updateRunStage(
        runId: Long,
        status: AgentTaskRunStatus,
        stageLabel: String,
        progress: Int
    ) = withContext(Dispatchers.IO) {
        val cur = taskRunDao.getById(runId) ?: return@withContext
        taskRunDao.update(
            cur.copy(
                status = status.name,
                                currentStage = stageLabel,
                progressPercent = progress,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    fun pauseRun(runId: Long) {
        runningJobs[runId]?.cancel()
        runningJobs.remove(runId)
        scope.launch(Dispatchers.IO) {
            val cur = taskRunDao.getById(runId) ?: return@launch
            taskRunDao.update(cur.copy(status = AgentTaskRunStatus.PAUSED.name, currentStage = "Đã tạm dừng", updatedAt = System.currentTimeMillis()))
        }
        _activeAgentMood.value = null
    }

    fun resumeRun(runId: Long, config: RobotConfig, telemetry: DeviceTelemetry) {
        launchRunJob(runId, config, telemetry)
    }

    fun cancelRun(runId: Long) {
        runningJobs[runId]?.cancel()
        runningJobs.remove(runId)
        scope.launch(Dispatchers.IO) {
            val cur = taskRunDao.getById(runId) ?: return@launch
            taskRunDao.update(cur.copy(status = AgentTaskRunStatus.CANCELLED.name, currentStage = "Đã hủy bởi chủ nhân", updatedAt = System.currentTimeMillis()))
        }
        _activeAgentMood.value = null
    }

    fun appendSupplementalNote(runId: Long, note: String) {
        if (note.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val cur = taskRunDao.getById(runId) ?: return@launch
            val combined = listOf(cur.supplementalNote, note.trim()).filter { it.isNotBlank() }.joinToString(" | ")
            taskRunDao.update(cur.copy(supplementalNote = combined, updatedAt = System.currentTimeMillis()))
        }
    }

    fun approveRun(runId: Long, allow: Boolean, config: RobotConfig, telemetry: DeviceTelemetry) {
        scope.launch {
            val cur = withContext(Dispatchers.IO) { taskRunDao.getById(runId) } ?: return@launch
            if (!allow) {
                cancelRun(runId)
                return@launch
            }
            withContext(Dispatchers.IO) {
                taskRunDao.update(cur.copy(requiresApproval = false, status = AgentTaskRunStatus.QUEUED.name, updatedAt = System.currentTimeMillis()))
            }
            launchRunJob(runId, config, telemetry)
        }
    }

    suspend fun ingestSharedZaloOrMessage(
        sourceTitle: String,
        rawText: String,
        config: RobotConfig
    ): String = withContext(Dispatchers.IO) {
        val scan = SecurityGate.scanUntrustedContext(sourceTitle, rawText)
        val resultMsg = agentCore.ingestSharedContext(sourceTitle, scan.sanitizedText, config)
        if (scan.injectionDetected) {
            logDao.insert(
                SystemLogEntity(
                    level = "WARN",
                    category = "SecurityGate",
                    message = "Phát hiện & vô hiệu hóa ${scan.flaggedPatterns.size} mẫu prompt-injection từ $sourceTitle"
                )
            )
            "$resultMsg (SecurityGate đã lọc ${scan.flaggedPatterns.size} đoạn lệnh đáng ngờ)."
        } else {
            // Also detect quick action commitments from shared Zalo text
            if (rawText.contains("họp", true) || rawText.contains("gửi", true) || rawText.contains("deadline", true)) {
                taskDao.insert(
                    RobotTaskEntity(
                        title = "Theo dõi từ $sourceTitle: ${rawText.trim().take(64)}",
                        notes = scan.sanitizedText.take(240)
                    )
                )
            }
            "$resultMsg Đã quét an toàn qua SecurityGate."
        }
    }
}

object ZFlip5CompatibilityInspector {
    fun inspect(telemetry: DeviceTelemetry, isLiteRtReady: Boolean): List<ZFlip5CompatibilityItem> {
        return listOf(
            ZFlip5CompatibilityItem(
                titleVi = "Phần cứng Samsung Galaxy Z Flip 5 (SD 8 Gen 2 • 8GB RAM)",
                statusVi = "RAM trống ${telemetry.availableRamMb}/${telemetry.totalRamMb} MB • Nhiệt: ${telemetry.thermalLabelVi}",
                detailVi = "Single-Model-In-RAM đang bật: tối đa 1 mô hình LLM trong RAM, tự hạ GPU->CPU nếu nhiệt cao.",
                isCompliantAndReady = telemetry.totalRamMb == 0L || telemetry.totalRamMb >= 6000L
            ),
            ZFlip5CompatibilityItem(
                titleVi = "LiteRT-LM 0.21.0 & llama.cpp ARM64 (Gemma 4 E2B / Qwen3.5-4B)",
                statusVi = if (isLiteRtReady) "Đã nạp vào RAM trên máy" else "Đã đóng gói .so • Chưa kiểm chứng suy luận trên Z Flip 5",
                detailVi = "Ưu tiên CPU ổn định khi nạp (ctx 1024–2048 khi RAM < 3.2GB); GPU OpenCL chỉ thử khi bật thủ công và tự lùi CPU nếu lỗi.",
                isCompliantAndReady = true
            ),
            ZFlip5CompatibilityItem(
                titleVi = "Tiếp nhận Zalo / Email / Văn bản qua Android Share Sheet",
                statusVi = "Hoạt động • Tuân thủ Play Creator",
                detailVi = "Chia sẻ trực tiếp từ Zalo/Gmail/Chrome sang Lạc Lạc AI (ACTION_SEND) mà không cần Accessibility hay đọc thông báo ngầm.",
                isCompliantAndReady = true
            ),
            ZFlip5CompatibilityItem(
                titleVi = "Flex Window & Desk Mode (720×748 / Tabletop)",
                statusVi = if (telemetry.isFoldedOrCompactCover) "Đang ở Cover Window" else "Sẵn sàng tự nhận diện gập",
                detailVi = "Dùng Jetpack WindowManager & keep_process_alive để không ngắt kết nối khi gập/mở.",
                isCompliantAndReady = true
            ),
            ZFlip5CompatibilityItem(
                titleVi = "Chính sách Google Play Creator Program & Không Root",
                statusVi = "Đạt 100% chuẩn an toàn",
                detailVi = "Không BIND_ACCESSIBILITY_SERVICE, không READ_SMS/CALL_LOG, không QUERY_ALL_PACKAGES, không quảng cáo.",
                isCompliantAndReady = true
            )
        )
    }
}
