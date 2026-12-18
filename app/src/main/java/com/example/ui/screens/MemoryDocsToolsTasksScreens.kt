package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.local.DocumentEntity
import com.example.data.local.RobotTaskEntity
import com.example.domain.model.MemoryCategory
import com.example.domain.model.MemoryItem
import com.example.tools.ToolDescriptor
import com.example.ui.components.LacLacEmptyState
import com.example.ui.components.ObsidianCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.VmcTopBar
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LacLacRadius
import com.example.ui.theme.LocalLacLacColors
import com.example.ui.theme.NeonMint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Tab 4: Memory Center
@Composable
fun MemoryScreen(
    memories: List<MemoryItem>,
    onAddMemory: (MemoryCategory, String, String) -> Unit,
    onUpdateMemory: (MemoryItem) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onOpenDocuments: () -> Unit = {},
    onOpenBackup: () -> Unit = {},
    onOpenConversationHistory: () -> Unit = {},
    onBack: (() -> Unit)? = null
) {
    val palette = LocalLacLacColors.current
    var query by remember { mutableStateOf("") }
    var selectedCat by remember { mutableStateOf<MemoryCategory?>(null) }
    var editingItem by remember { mutableStateOf<MemoryItem?>(null) }
    var pendingDeleteItem by remember { mutableStateOf<MemoryItem?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val dateFormatter = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }

    val filtered = remember(memories, query, selectedCat) {
        memories.filter { m ->
            val catOk = selectedCat == null || m.category == selectedCat
            val qOk = query.isBlank() || m.title.contains(query, true) || m.content.contains(query, true)
            catOk && qOk
        }
    }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            VmcTopBar(
                title = "Bộ nhớ Lạc Lạc",
                subtitle = "${memories.size} ký ức cục bộ • Đồng bộ thông minh với AI",
                onBack = onBack,
                actions = {
                    IconButton(onClick = onOpenBackup) {
                        Icon(Icons.Default.Backup, contentDescription = "Sao lưu bộ nhớ", tint = palette.accent)
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = palette.accent,
                contentColor = palette.onAccent,
                modifier = Modifier.testTag("add_memory_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Thêm ghi nhớ")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Quick links bar: RAG Documents & Conversation History
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenDocuments,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Description, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Tài liệu RAG")
                }
                OutlinedButton(
                    onClick = onOpenConversationHistory,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Forum, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Lịch sử chat")
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text("Tìm kiếm ký ức, sở thích, dự án, thói quen...") },
                singleLine = true,
                shape = RoundedCornerShape(LacLacRadius.md),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("memory_search_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MemoryFilterPill("Tất cả (${memories.size})", selectedCat == null) { selectedCat = null }
                MemoryCategory.entries.forEach { c ->
                    MemoryFilterPill(c.labelVi, selectedCat == c) { selectedCat = c }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (filtered.isEmpty()) {
                    item {
                        LacLacEmptyState(
                            icon = Icons.Default.Psychology,
                            title = if (memories.isEmpty()) "Memory Center đang trống" else "Không tìm thấy mục phù hợp",
                            description = "Nhấn nút + để thêm thông tin cá nhân, sở thích hoặc thói quen, hoặc nói với Lạc Lạc \"Hãy ghi nhớ...\".",
                            actionLabel = "Thêm ghi nhớ mới",
                            onAction = { showAddDialog = true }
                        )
                    }
                }
                items(filtered, key = { it.id }) { mem ->
                    val sourceLabel = if (mem.category == MemoryCategory.SUMMARY) "Nguồn: Hội thoại AI" else "Nguồn: Lưu cục bộ"
                    val timeLabel = dateFormatter.format(Date(mem.updatedAt))
                    ObsidianCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(mem.category.labelVi, NeonMint)
                            Row {
                                IconButton(onClick = { editingItem = mem }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Sửa ghi nhớ", tint = palette.accent)
                                }
                                IconButton(onClick = { pendingDeleteItem = mem }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Xóa ghi nhớ", tint = palette.textSecondary)
                                }
                            }
                        }
                        Text(mem.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                        Text(mem.content, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                        Text(
                            text = "$sourceLabel • Cập nhật $timeLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        MemoryEditDialog(
            initial = null,
            onDismiss = { showAddDialog = false },
            onSave = { cat, title, content ->
                onAddMemory(cat, title, content)
                showAddDialog = false
            }
        )
    }

    editingItem?.let { item ->
        MemoryEditDialog(
            initial = item,
            onDismiss = { editingItem = null },
            onSave = { cat, title, content ->
                onUpdateMemory(item.copy(category = cat, title = title, content = content))
                editingItem = null
            }
        )
    }

    pendingDeleteItem?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteItem = null },
            containerColor = palette.surfaceElevated,
            title = { Text("Xác nhận xóa ghi nhớ?", color = palette.textPrimary) },
            text = {
                Text(
                    "Bạn có chắc muốn xóa \"${target.title}\" khỏi bộ nhớ dài hạn của Lạc Lạc?",
                    color = palette.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteMemory(target.id)
                        pendingDeleteItem = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralAlert, contentColor = Color.White)
                ) {
                    Text("Xóa")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingDeleteItem = null }) {
                    Text("Hủy")
                }
            }
        )
    }
}

@Composable
private fun MemoryFilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalLacLacColors.current
    Surface(
        shape = RoundedCornerShape(LacLacRadius.pill),
        color = if (selected) palette.accent.copy(alpha = 0.16f) else palette.surface,
        border = BorderStroke(1.dp, if (selected) palette.accent else palette.divider),
        modifier = Modifier
            .height(48.dp)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = if (selected) palette.accent else palette.textSecondary)
        }
    }
}

@Composable
private fun MemoryEditDialog(
    initial: MemoryItem?,
    onDismiss: () -> Unit,
    onSave: (MemoryCategory, String, String) -> Unit
) {
    val palette = LocalLacLacColors.current
    var cat by remember { mutableStateOf(initial?.category ?: MemoryCategory.EXPLICIT) }
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var content by remember { mutableStateOf(initial?.content ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        title = { Text(if (initial == null) "Thêm ghi nhớ mới" else "Sửa ghi nhớ", color = palette.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MemoryCategory.entries.forEach { c ->
                        MemoryFilterPill(c.labelVi, cat == c) { cat = c }
                    }
                }
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Tiêu đề") })
                OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Nội dung") }, minLines = 3)
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(cat, title, content) },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
            ) {
                Text("Lưu")
            }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Hủy") } }
    )
}

// Screen 11: Document Vault (Local RAG)
@Composable
fun DocumentsScreen(
    documents: List<DocumentEntity>,
    onImportDocument: (Uri) -> Unit,
    onDeleteDocument: (Long) -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalLacLacColors.current
    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportDocument(uri)
    }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            VmcTopBar(
                title = "Kho tài liệu (Local RAG)",
                subtitle = "Hỗ trợ TXT, Markdown, PDF, DOCX, JSON",
                onBack = onBack,
                actions = {
                    OutlinedButton(
                        onClick = {
                            docPicker.launch(
                                arrayOf(
                                    "text/plain",
                                    "text/markdown",
                                    "application/json",
                                    "application/pdf",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                )
                            )
                        },
                        modifier = Modifier.testTag("import_document_button")
                    ) {
                        Text("Nhập tệp")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ObsidianCard(highlightColor = palette.accent) {
                    SectionHeader("Tìm kiếm ngữ nghĩa cục bộ", Icons.Default.Description)
                    Text(
                        text = "Tài liệu được cắt đoạn và đánh chỉ mục ngay trên điện thoại bằng Room SQLite. Lạc Lạc chỉ trích xuất đoạn liên quan để trả lời câu hỏi, không tự ý tải toàn bộ tài liệu lên Internet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }

            if (documents.isEmpty()) {
                item {
                    LacLacEmptyState(
                        icon = Icons.Default.Description,
                        title = "Kho tài liệu đang trống",
                        description = "Nhấn \"Nhập tệp\" để thêm tài liệu TXT, Markdown, PDF, DOCX hoặc JSON làm tri thức cục bộ."
                    )
                }
            }

            items(documents, key = { it.id }) { doc ->
                ObsidianCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(doc.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                            Text(
                                "${doc.chunkCount} đoạn RAG • ${(doc.fileSizeBytes / 1024).coerceAtLeast(1)} KB",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                        IconButton(onClick = { onDeleteDocument(doc.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Xóa tài liệu", tint = palette.textSecondary)
                        }
                    }
                }
            }
        }
    }
}

// Screen 12: Android Tools Registry
@Composable
fun ToolsScreen(
    tools: List<ToolDescriptor>,
    onExecuteTool: (String, String) -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalLacLacColors.current
    Scaffold(
        containerColor = palette.background,
        topBar = {
            VmcTopBar(
                title = "Công cụ Android",
                subtitle = "${tools.size} công cụ kiểm tra quyền & xác nhận an toàn",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                ObsidianCard(highlightColor = AmberPulse) {
                    Text(
                        text = "An toàn hệ thống: AI không được phép chạy lệnh shell hay sửa phân vùng hệ thống. Các thao tác nhạy cảm (gọi điện, nhắn tin, mở app/web) luôn yêu cầu bạn bấm xác nhận.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberPulse
                    )
                }
            }

            items(tools, key = { it.id }) { tool ->
                ObsidianCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tool.nameVi, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                            Text(tool.descriptionVi, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        }
                        StatusPill(
                            label = if (tool.requiresUserConfirmation) "Cần xác nhận" else "An toàn",
                            color = if (tool.requiresUserConfirmation) AmberPulse else EmeraldSuccess
                        )
                    }
                    Text("Schema: ${tool.inputSchemaDesc} • ${tool.permissionNoteVi}", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    OutlinedButton(
                        onClick = { onExecuteTool(tool.id, "{}") },
                        modifier = Modifier.testTag("test_tool_${tool.id}")
                    ) {
                        Icon(Icons.Default.Build, contentDescription = null)
                        Spacer(Modifier.padding(4.dp))
                        Text("Chạy thử")
                    }
                }
            }
        }
    }
}

// Screen 13: Task & Reminder Manager
@Composable
fun TasksScreen(
    tasks: List<RobotTaskEntity>,
    onAddTask: (String, String) -> Unit,
    onToggleDone: (RobotTaskEntity) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onScheduleTestReminder: (String) -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalLacLacColors.current
    var titleInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            VmcTopBar(
                title = "Quản lý công việc & Lời nhắc",
                subtitle = "${tasks.count { !it.isCompleted }} việc chưa hoàn thành",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ObsidianCard {
                    SectionHeader("Thêm công việc mới", Icons.Default.Bookmark)
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("Tên công việc") },
                        modifier = Modifier.fillMaxWidth().testTag("task_title_input")
                    )
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        label = { Text("Ghi chú (tùy chọn)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (titleInput.isNotBlank()) {
                                    onAddTask(titleInput, noteInput)
                                    titleInput = ""
                                    noteInput = ""
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("add_task_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                        ) {
                            Text("Thêm việc")
                        }
                        OutlinedButton(
                            onClick = {
                                val t = titleInput.ifBlank { "Nhắc nhở từ Lạc Lạc" }
                                onScheduleTestReminder(t)
                                titleInput = ""
                                noteInput = ""
                            }
                        ) {
                            Text("Nhắc sau 1 phút")
                        }
                    }
                }
            }

            if (tasks.isEmpty()) {
                item {
                    LacLacEmptyState(
                        icon = Icons.Default.Bookmark,
                        title = "Chưa có công việc nào",
                        description = "Thêm công việc hoặc yêu cầu Lạc Lạc AI nhắc việc giúp bạn."
                    )
                }
            }

            items(tasks, key = { it.id }) { task ->
                ObsidianCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = task.isCompleted,
                            onCheckedChange = { onToggleDone(task) }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.textPrimary,
                                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                            )
                            if (task.notes.isNotBlank()) {
                                Text(task.notes, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            }
                            if (task.isReminderScheduled) {
                                Text("Đã lên lịch thông báo WorkManager", style = MaterialTheme.typography.labelSmall, color = NeonMint)
                            }
                        }
                        IconButton(onClick = { onDeleteTask(task.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Xóa", tint = palette.textSecondary)
                        }
                    }
                }
            }
        }
    }
}
