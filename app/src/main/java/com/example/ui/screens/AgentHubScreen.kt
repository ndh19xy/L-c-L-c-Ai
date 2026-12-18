package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.agent.MikaResearchAttribution
import com.example.data.local.AgentInsightEntity
import com.example.data.local.AgentProjectEntity
import com.example.data.local.AgentSkillEntity
import com.example.data.local.AgentTaskRunEntity
import com.example.domain.model.AgentAutonomyLevel
import com.example.domain.model.AgentConfig
import com.example.domain.model.AgentInsightType
import com.example.domain.model.AgentTaskRunStatus
import com.example.domain.model.ContextSourceStatus
import com.example.domain.model.DeviceTelemetry
import com.example.domain.model.LocalRuntimeSlotState
import com.example.domain.model.ProjectStatus
import com.example.domain.model.ZFlip5CompatibilityItem
import com.example.ui.components.LacLacEmptyState
import com.example.ui.components.ObsidianCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SettingToggleRow
import com.example.ui.components.StatusPill
import com.example.ui.components.VmcTopBar
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LacLacRadius
import com.example.ui.theme.LocalLacLacColors
import com.example.ui.theme.NeonMint
import com.example.ui.theme.PlasmaViolet

private enum class AgentHubTab(val labelVi: String) {
    BRIEFING("Chủ động & Briefing"),
    PROJECTS("Dự án"),
    MIKA_RUNTIME("Mika TaskCenter"),
    CONTEXT_ZFLIP5("Zalo & Z Flip 5")
}

@Composable
fun AgentHubScreen(
    agentConfig: AgentConfig,
    telemetry: DeviceTelemetry,
    liteRtSlotState: LocalRuntimeSlotState,
    contextSources: List<ContextSourceStatus>,
    insights: List<AgentInsightEntity>,
    projects: List<AgentProjectEntity>,
    skills: List<AgentSkillEntity>,
    taskRuns: List<AgentTaskRunEntity>,
    zFlip5Checks: List<ZFlip5CompatibilityItem>,
    onUpdateAgentConfig: (AgentConfig) -> Unit,
    onRefreshBriefing: () -> Unit,
    onRunSmartBrief: () -> Unit,
    onMarkInsightRead: (Long) -> Unit,
    onDismissInsight: (Long) -> Unit,
    onExecuteInsightAction: (AgentInsightEntity) -> Unit,
    onAddProject: (String, String, String, Int) -> Unit,
    onUpdateProject: (AgentProjectEntity) -> Unit,
    onDeleteProject: (Long) -> Unit,
    onEnqueueTaskRun: (String, String) -> Unit,
    onPauseRun: (Long) -> Unit,
    onResumeRun: (Long) -> Unit,
    onCancelRun: (Long) -> Unit,
    onAppendRunNote: (Long, String) -> Unit,
    onApproveRun: (Long, Boolean) -> Unit,
    onTeachSkill: (String, String, String, String) -> Unit,
    onReplaySkill: (AgentSkillEntity) -> Unit,
    onDeleteSkill: (Long) -> Unit,
    onIngestSharedContext: (String, String) -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalLacLacColors.current
    var selectedTab by remember { mutableStateOf(AgentHubTab.BRIEFING) }

    var showAddProjectDialog by remember { mutableStateOf(false) }
    var showTeachSkillDialog by remember { mutableStateOf(false) }
    var noteTargetRun by remember { mutableStateOf<AgentTaskRunEntity?>(null) }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            VmcTopBar(
                title = "Lac Lac Agent Core",
                subtitle = "Mika Runtime & Personal Agent • ${agentConfig.autonomyLevel.labelVi}",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AgentHubTab.entries.forEach { tab ->
                    val sel = selectedTab == tab
                    val badgeCount = when (tab) {
                        AgentHubTab.BRIEFING -> insights.count { !it.isRead }
                        AgentHubTab.PROJECTS -> projects.count { it.status == ProjectStatus.ACTIVE.name }
                        AgentHubTab.MIKA_RUNTIME -> taskRuns.count {
                            it.status in setOf(
                                AgentTaskRunStatus.QUEUED.name,
                                AgentTaskRunStatus.PLANNING.name,
                                AgentTaskRunStatus.READING.name,
                                AgentTaskRunStatus.SEARCHING.name,
                                AgentTaskRunStatus.EXECUTING.name,
                                AgentTaskRunStatus.WAITING_APPROVAL.name
                            )
                        }
                        AgentHubTab.CONTEXT_ZFLIP5 -> 0
                    }
                    val labelText = if (badgeCount > 0) "${tab.labelVi} ($badgeCount)" else tab.labelVi
                    Surface(
                        shape = RoundedCornerShape(LacLacRadius.pill),
                        color = if (sel) palette.accent.copy(alpha = 0.16f) else palette.surface,
                        border = BorderStroke(1.dp, if (sel) palette.accent else palette.divider),
                        modifier = Modifier
                            .height(48.dp)
                            .clickable { selectedTab = tab }
                            .testTag("agent_tab_${tab.name}")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                            Text(
                                text = labelText,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (sel) palette.accent else palette.textSecondary,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedTab) {
                    AgentHubTab.BRIEFING -> {
                        item {
                            ObsidianCard(highlightColor = palette.accent) {
                                SectionHeader("Trợ lý chủ động & Briefing", Icons.Default.AutoAwesome)
                                SettingToggleRow(
                                    title = "Bật Lac Lac Agent Core",
                                    description = "Hợp nhất ngữ cảnh đa nguồn & tạo Morning/Evening Briefing tự động",
                                    checked = agentConfig.autonomousEnabled,
                                    onCheckedChange = { onUpdateAgentConfig(agentConfig.copy(autonomousEnabled = it)) }
                                )
                                SettingToggleRow(
                                    title = "Tự ghi nhận ngữ cảnh từ hội thoại",
                                    description = "Nhận diện dự án mới, sở thích và đầu việc khi anh trò chuyện",
                                    checked = agentConfig.autoExtractContextFromChat,
                                    onCheckedChange = { onUpdateAgentConfig(agentConfig.copy(autoExtractContextFromChat = it)) }
                                )
                                SettingToggleRow(
                                    title = "Thông báo chủ động (WorkManager)",
                                    description = "Nhắc buổi sáng (${"%02d:%02d".format(agentConfig.morningBriefingHour, agentConfig.morningBriefingMinute)}) & tổng kết tối (${"%02d:%02d".format(agentConfig.eveningReviewHour, agentConfig.eveningReviewMinute)})",
                                    checked = agentConfig.proactiveNotificationsEnabled,
                                    onCheckedChange = { onUpdateAgentConfig(agentConfig.copy(proactiveNotificationsEnabled = it)) }
                                )

                                Text("Mức độ tự chủ:", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                                AgentAutonomyLevel.entries.forEach { lvl ->
                                    val sel = agentConfig.autonomyLevel == lvl
                                    Surface(
                                        shape = RoundedCornerShape(LacLacRadius.md),
                                        color = if (sel) NeonMint.copy(alpha = 0.14f) else palette.background,
                                        border = BorderStroke(1.dp, if (sel) NeonMint else palette.divider),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onUpdateAgentConfig(agentConfig.copy(autonomyLevel = lvl)) }
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(lvl.labelVi, style = MaterialTheme.typography.titleSmall, color = if (sel) NeonMint else palette.textPrimary)
                                            Text(lvl.descVi, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                        }
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = onRefreshBriefing,
                                        modifier = Modifier.weight(1f).testTag("agent_refresh_briefing_button"),
                                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Chu kỳ chủ động")
                                    }
                                    OutlinedButton(
                                        onClick = onRunSmartBrief,
                                        modifier = Modifier.weight(1f).testTag("agent_smart_brief_button")
                                    ) {
                                        Icon(Icons.Default.Psychology, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("AI Smart Brief")
                                    }
                                }
                            }
                        }

                        item {
                            ObsidianCard {
                                SectionHeader("Nguồn ngữ cảnh đang hợp nhất", Icons.Default.FolderOpen)
                                contextSources.forEach { src ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(src.labelVi, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                                            Text(src.detailVi, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                        }
                                        StatusPill(
                                            label = if (src.enabled) "Đang bật" else "Chờ",
                                            color = if (src.enabled) EmeraldSuccess else palette.textSecondary
                                        )
                                    }
                                }
                            }
                        }

                        if (insights.isEmpty()) {
                            item {
                                LacLacEmptyState(
                                    icon = Icons.Default.AutoAwesome,
                                    title = "Chưa có gợi ý chủ động mới",
                                    description = "Nhấn \"Chu kỳ chủ động\" hoặc \"AI Smart Brief\" để Lạc Lạc tổng hợp dự án, việc làm và ngữ cảnh hiện tại.",
                                    actionLabel = "Tạo bản tin ngay",
                                    onAction = onRefreshBriefing
                                )
                            }
                        }

                        items(insights, key = { it.id }) { ins ->
                            val typeEnum = runCatching { AgentInsightType.valueOf(ins.type) }.getOrNull()
                            ObsidianCard(highlightColor = if (!ins.isRead) palette.accent else null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusPill(
                                        label = typeEnum?.labelVi ?: ins.type,
                                        color = if (!ins.isRead) palette.accent else NeonMint
                                    )
                                    IconButton(onClick = { onDismissInsight(ins.id) }) {
                                        Icon(Icons.Default.Close, contentDescription = "Ẩn gợi ý", tint = palette.textSecondary)
                                    }
                                }
                                Text(ins.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                                Text(ins.summary, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                                if (ins.rationale.isNotBlank()) {
                                    Text(ins.rationale, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (ins.suggestedActionLabel.isNotBlank()) {
                                        Button(
                                            onClick = { onExecuteInsightAction(ins) },
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                                        ) {
                                            Text(ins.suggestedActionLabel)
                                        }
                                    }
                                    if (!ins.isRead) {
                                        OutlinedButton(onClick = { onMarkInsightRead(ins.id) }) {
                                            Text("Đã đọc")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AgentHubTab.PROJECTS -> {
                        item {
                            ObsidianCard(highlightColor = NeonMint) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Dự án đang theo dõi (${projects.size})", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                        Text("Agent Core dùng danh sách này để gợi ý ưu tiên & nhắc tiến độ.", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                    }
                                    Button(
                                        onClick = { showAddProjectDialog = true },
                                        modifier = Modifier.testTag("add_agent_project_button"),
                                        colors = ButtonDefaults.buttonColors(containerColor = NeonMint, contentColor = palette.onAccent)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Thêm")
                                    }
                                }
                            }
                        }

                        if (projects.isEmpty()) {
                            item {
                                LacLacEmptyState(
                                    icon = Icons.Default.FolderOpen,
                                    title = "Chưa có dự án nào",
                                    description = "Thêm dự án cá nhân hoặc nói với Lạc Lạc \"Anh đang làm dự án...\" để tự động ghi nhận.",
                                    actionLabel = "Tạo dự án mới",
                                    onAction = { showAddProjectDialog = true }
                                )
                            }
                        }

                        items(projects, key = { it.id }) { proj ->
                            val statusEnum = runCatching { ProjectStatus.valueOf(proj.status) }.getOrDefault(ProjectStatus.ACTIVE)
                            ObsidianCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusPill(
                                        label = "${statusEnum.labelVi} • ${proj.progressPercent}%",
                                        color = when (statusEnum) {
                                            ProjectStatus.ACTIVE -> NeonMint
                                            ProjectStatus.PAUSED -> AmberPulse
                                            ProjectStatus.COMPLETED -> EmeraldSuccess
                                        }
                                    )
                                    IconButton(onClick = { onDeleteProject(proj.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Xóa dự án", tint = palette.textSecondary)
                                    }
                                }
                                Text(proj.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                                if (proj.summary.isNotBlank()) {
                                    Text(proj.summary, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                }
                                if (proj.nextMilestone.isNotBlank()) {
                                    Text("Bước tiếp theo: ${proj.nextMilestone}", style = MaterialTheme.typography.bodySmall, color = palette.accent)
                                }
                                LinearProgressIndicator(
                                    progress = { (proj.progressPercent / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = palette.accent
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val nextP = (proj.progressPercent - 10).coerceAtLeast(0)
                                            onUpdateProject(proj.copy(progressPercent = nextP))
                                        }
                                    ) { Text("-10%") }
                                    OutlinedButton(
                                        onClick = {
                                            val nextP = (proj.progressPercent + 10).coerceAtMost(100)
                                            val nextStatus = if (nextP == 100) ProjectStatus.COMPLETED.name else proj.status
                                            onUpdateProject(proj.copy(progressPercent = nextP, status = nextStatus))
                                        }
                                    ) { Text("+10%") }
                                    OutlinedButton(
                                        onClick = {
                                            val nextS = when (statusEnum) {
                                                ProjectStatus.ACTIVE -> ProjectStatus.PAUSED
                                                ProjectStatus.PAUSED -> ProjectStatus.COMPLETED
                                                ProjectStatus.COMPLETED -> ProjectStatus.ACTIVE
                                            }
                                            onUpdateProject(proj.copy(status = nextS.name))
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Đổi trạng thái") }
                                }
                            }
                        }
                    }

                    AgentHubTab.MIKA_RUNTIME -> {
                        item {
                            TaskEnqueueCard(onEnqueue = onEnqueueTaskRun)
                        }

                        item {
                            ObsidianCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SectionHeader("Kỹ năng cá nhân (Teach & Replay)", Icons.Default.SmartToy)
                                    OutlinedButton(
                                        onClick = { showTeachSkillDialog = true },
                                        modifier = Modifier.testTag("teach_skill_button")
                                    ) {
                                        Text("Dạy mới")
                                    }
                                }
                                skills.forEach { sk ->
                                    Surface(
                                        shape = RoundedCornerShape(LacLacRadius.md),
                                        color = palette.background,
                                        border = BorderStroke(1.dp, palette.divider),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(sk.name, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                                                Text(
                                                    "${sk.description} • Đã chạy ${sk.runCount} lần",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = palette.textSecondary
                                                )
                                            }
                                            OutlinedButton(onClick = { onReplaySkill(sk) }) {
                                                Icon(Icons.Default.PlayArrow, contentDescription = "Chạy kỹ năng", modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Chạy")
                                            }
                                            if (!sk.isBuiltIn) {
                                                IconButton(onClick = { onDeleteSkill(sk.id) }) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Xóa kỹ năng", tint = palette.textSecondary)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (taskRuns.isEmpty()) {
                            item {
                                LacLacEmptyState(
                                    icon = Icons.Default.SmartToy,
                                    title = "Mika TaskCenter đang rảnh",
                                    description = "Giao một tác vụ dài hoặc phát lại Kỹ năng cá nhân; mắt Lạc Lạc sẽ đồng bộ trực tiếp theo trạng thái thực thi."
                                )
                            }
                        }

                        items(taskRuns, key = { it.id }) { run ->
                            val statusEnum = runCatching { AgentTaskRunStatus.valueOf(run.status) }.getOrDefault(AgentTaskRunStatus.QUEUED)
                            val pillColor = when (statusEnum) {
                                AgentTaskRunStatus.SUCCESS -> EmeraldSuccess
                                AgentTaskRunStatus.FAILED, AgentTaskRunStatus.CANCELLED -> CoralAlert
                                AgentTaskRunStatus.WAITING_APPROVAL -> AmberPulse
                                AgentTaskRunStatus.PAUSED -> palette.textSecondary
                                else -> palette.accent
                            }
                            ObsidianCard(highlightColor = if (statusEnum == AgentTaskRunStatus.WAITING_APPROVAL) AmberPulse else null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusPill(statusEnum.labelVi, pillColor)
                                    Text(run.engineUsed.ifBlank { "Mika TaskCenter" }, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                                }
                                Text(run.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                                Text(run.currentStage.ifBlank { run.userPrompt }, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                LinearProgressIndicator(
                                    progress = { (run.progressPercent / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = pillColor
                                )
                                if (run.supplementalNote.isNotBlank()) {
                                    Text("RunInbox: ${run.supplementalNote}", style = MaterialTheme.typography.labelSmall, color = PlasmaViolet)
                                }
                                if (run.outputSummary.isNotBlank()) {
                                    Text(run.outputSummary, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (statusEnum == AgentTaskRunStatus.WAITING_APPROVAL) {
                                        Button(
                                            onClick = { onApproveRun(run.id, true) },
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = Color.Black)
                                        ) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Duyệt chạy")
                                        }
                                        OutlinedButton(
                                            onClick = { onApproveRun(run.id, false) },
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Từ chối") }
                                    } else {
                                        if (statusEnum in setOf(
                                                AgentTaskRunStatus.QUEUED,
                                                AgentTaskRunStatus.PLANNING,
                                                AgentTaskRunStatus.READING,
                                                AgentTaskRunStatus.SEARCHING,
                                                AgentTaskRunStatus.EXECUTING
                                            )
                                        ) {
                                            OutlinedButton(onClick = { onPauseRun(run.id) }) {
                                                Icon(Icons.Default.Pause, contentDescription = "Tạm dừng", modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Tạm dừng")
                                            }
                                        }
                                        if (statusEnum == AgentTaskRunStatus.PAUSED) {
                                            Button(onClick = { onResumeRun(run.id) }) {
                                                Icon(Icons.Default.PlayArrow, contentDescription = "Tiếp tục", modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Tiếp tục")
                                            }
                                        }
                                        if (statusEnum !in setOf(AgentTaskRunStatus.SUCCESS, AgentTaskRunStatus.CANCELLED, AgentTaskRunStatus.FAILED)) {
                                            OutlinedButton(onClick = { noteTargetRun = run }) {
                                                Icon(Icons.Default.EditNote, contentDescription = "RunInbox", modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Bổ sung")
                                            }
                                            OutlinedButton(onClick = { onCancelRun(run.id) }) {
                                                Icon(Icons.Default.Cancel, contentDescription = "Hủy", modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Hủy")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AgentHubTab.CONTEXT_ZFLIP5 -> {
                        item {
                            SharedContextIngestCard(onIngest = onIngestSharedContext)
                        }

                        item {
                            ObsidianCard {
                                SectionHeader("Kiểm tra tương thích Samsung Galaxy Z Flip 5 & Play Policy", Icons.Default.PhoneAndroid)
                                Text(
                                    text = "LiteRT-LM Slot: ${liteRtSlotState.labelVi} • RAM ${telemetry.availableRamMb}/${telemetry.totalRamMb} MB",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.accent
                                )
                                zFlip5Checks.forEach { item ->
                                    Surface(
                                        shape = RoundedCornerShape(LacLacRadius.md),
                                        color = palette.background,
                                        border = BorderStroke(1.dp, if (item.isCompliantAndReady) EmeraldSuccess.copy(alpha = 0.45f) else AmberPulse),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(item.titleVi, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary, modifier = Modifier.weight(1f))
                                                StatusPill(item.statusVi, if (item.isCompliantAndReady) EmeraldSuccess else AmberPulse)
                                            }
                                            Text(item.detailVi, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            ObsidianCard(highlightColor = PlasmaViolet) {
                                SectionHeader("Mika Research Attribution & Chiến lược B", Icons.Default.Verified, PlasmaViolet)
                                Text(
                                    text = "Nguồn tham chiếu: ${MikaResearchAttribution.REPO_URL}\nCommit SHA: ${MikaResearchAttribution.COMMIT_SHA} (${MikaResearchAttribution.LICENSE})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textSecondary
                                )
                                MikaResearchAttribution.componentClassification.forEach { entry ->
                                    Surface(
                                        shape = RoundedCornerShape(LacLacRadius.md),
                                        color = palette.background,
                                        border = BorderStroke(1.dp, palette.divider),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(entry.mikaModule, style = MaterialTheme.typography.labelMedium, color = palette.textPrimary, modifier = Modifier.weight(1f))
                                                Text(entry.statusVi, style = MaterialTheme.typography.labelSmall, color = PlasmaViolet)
                                            }
                                            Text(entry.lacLacMappingVi, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddProjectDialog) {
        AddAgentProjectDialog(
            onDismiss = { showAddProjectDialog = false },
            onSave = { name, summary, milestone, priority ->
                onAddProject(name, summary, milestone, priority)
                showAddProjectDialog = false
            }
        )
    }

    if (showTeachSkillDialog) {
        TeachSkillDialog(
            onDismiss = { showTeachSkillDialog = false },
            onSave = { name, desc, keywords, steps ->
                onTeachSkill(name, desc, keywords, steps)
                showTeachSkillDialog = false
            }
        )
    }

    noteTargetRun?.let { target ->
        var noteInput by remember(target.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { noteTargetRun = null },
            containerColor = palette.surfaceElevated,
            title = { Text("Bổ sung ghi chú (RunInbox)", color = palette.textPrimary) },
            text = {
                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    label = { Text("Hướng dẫn bổ sung cho tác vụ #${target.id}") },
                    minLines = 2
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAppendRunNote(target.id, noteInput)
                        noteTargetRun = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                ) { Text("Gửi bổ sung") }
            },
            dismissButton = { OutlinedButton(onClick = { noteTargetRun = null }) { Text("Đóng") } }
        )
    }
}

@Composable
private fun TaskEnqueueCard(onEnqueue: (String, String) -> Unit) {
    val palette = LocalLacLacColors.current
    var titleInput by remember { mutableStateOf("") }
    var promptInput by remember { mutableStateOf("") }

    ObsidianCard(highlightColor = palette.accent) {
        SectionHeader("Giao việc nền cho Mika TaskCenter", Icons.Default.Send)
        Text(
            text = "Tác vụ chạy bất đồng bộ kèm SecurityGate (tự động chặn vùng cấm & hỏi duyệt trước thao tác nhạy cảm).",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary
        )
        OutlinedTextField(
            value = titleInput,
            onValueChange = { titleInput = it },
            label = { Text("Tiêu đề ngắn (tùy chọn)") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = promptInput,
            onValueChange = { promptInput = it },
            label = { Text("Mô tả công việc hoặc dán JSON/CSV để phân tích Sandbox") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth().testTag("mika_task_prompt_input")
        )
        Button(
            onClick = {
                if (promptInput.isNotBlank()) {
                    onEnqueue(titleInput, promptInput)
                    titleInput = ""
                    promptInput = ""
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("mika_enqueue_task_button"),
            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
        ) {
            Text("Đưa vào hàng đợi Mika TaskCenter")
        }
    }
}

@Composable
private fun SharedContextIngestCard(onIngest: (String, String) -> Unit) {
    val palette = LocalLacLacColors.current
    var sourceInput by remember { mutableStateOf("Zalo / Tin nhắn") }
    var rawTextInput by remember { mutableStateOf("") }

    ObsidianCard(highlightColor = EmeraldSuccess) {
        SectionHeader("Tiếp nhận Zalo / Email an toàn (SecurityGate)", Icons.Default.Security, EmeraldSuccess)
        Text(
            text = "Anh có thể dùng nút Chia sẻ trực tiếp từ Zalo/Gmail sang Lạc Lạc AI (Android Share Sheet) hoặc dán nhanh nội dung vào đây. SecurityGate sẽ lọc prompt-injection trước khi lưu vào trí nhớ.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary
        )
        OutlinedTextField(
            value = sourceInput,
            onValueChange = { sourceInput = it },
            label = { Text("Nguồn ngữ cảnh (vd: Zalo nhóm dự án)") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = rawTextInput,
            onValueChange = { rawTextInput = it },
            label = { Text("Dán nội dung tin nhắn / ghi chú") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth().testTag("zalo_context_paste_input")
        )
        Button(
            onClick = {
                if (rawTextInput.isNotBlank()) {
                    onIngest(sourceInput, rawTextInput)
                    rawTextInput = ""
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("ingest_shared_context_button"),
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = Color.Black)
        ) {
            Text("Quét SecurityGate & Nạp ngữ cảnh")
        }
    }
}

@Composable
private fun AddAgentProjectDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, Int) -> Unit
) {
    val palette = LocalLacLacColors.current
    var name by remember { mutableStateOf("") }
    var summary by remember { mutableStateOf("") }
    var milestone by remember { mutableStateOf("") }
    var priority by remember { mutableIntStateOf(1) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        title = { Text("Thêm dự án mới", color = palette.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Tên dự án") })
                OutlinedTextField(value = summary, onValueChange = { summary = it }, label = { Text("Mô tả ngắn") })
                OutlinedTextField(value = milestone, onValueChange = { milestone = it }, label = { Text("Bước tiếp theo") })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1 to "Cao", 2 to "Vừa", 3 to "Thấp").forEach { (p, lbl) ->
                        Surface(
                            shape = RoundedCornerShape(LacLacRadius.pill),
                            color = if (priority == p) palette.accent.copy(alpha = 0.2f) else palette.background,
                            border = BorderStroke(1.dp, if (priority == p) palette.accent else palette.divider),
                            modifier = Modifier
                                .height(48.dp)
                                .clickable { priority = p }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                Text(lbl, style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, summary, milestone, priority) },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
            ) { Text("Lưu dự án") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Hủy") } }
    )
}

@Composable
private fun TeachSkillDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit
) {
    val palette = LocalLacLacColors.current
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var keywords by remember { mutableStateOf("") }
    var steps by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        title = { Text("Dạy kỹ năng mới cho Lạc Lạc", color = palette.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Tên kỹ năng") })
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Mục tiêu kỹ năng") })
                OutlinedTextField(value = keywords, onValueChange = { keywords = it }, label = { Text("Từ khóa kích hoạt") })
                OutlinedTextField(value = steps, onValueChange = { steps = it }, label = { Text("Các bước (mỗi dòng 1 bước)") }, minLines = 3)
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, desc, keywords, steps) },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
            ) { Text("Lưu kỹ năng") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Hủy") } }
    )
}
