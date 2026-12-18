package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.domain.model.ChatMessage
import com.example.domain.model.MessageSender
import com.example.domain.model.RobotConfig
import com.example.domain.model.RobotFacePose
import com.example.domain.model.RobotMood
import com.example.ui.components.LacLacEmptyState
import com.example.ui.components.LivingRobotCanvas
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.LacLacRadius
import com.example.ui.theme.LocalLacLacColors
import com.example.ui.theme.NeonMint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationScreen(
    config: RobotConfig,
    mood: RobotMood,
    pose: RobotFacePose,
    messages: List<ChatMessage>,
    streamingReply: String,
    isAiBusy: Boolean,
    isListening: Boolean,
    isSpeaking: Boolean,
    partialTranscript: String,
    micLevel: Float,
    onSendMessage: (text: String, imageUri: Uri?, speak: Boolean) -> Unit,
    onToggleListening: () -> Unit,
    onSpeakText: (String) -> Unit,
    onCancelAi: () -> Unit,
    onClearChat: () -> Unit,
    onSwitchToRobotFace: () -> Unit,
    isHandsFreeActive: Boolean = false
) {
    val palette = LocalLacLacColors.current
    val clipboard = LocalClipboardManager.current
    var inputText by remember { mutableStateOf("") }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var autoSpeakReplies by remember { mutableStateOf(true) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var copiedMessageId by remember { mutableStateOf<Long?>(null) }

    val listState = rememberLazyListState()
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) selectedImageUri = uri
    }

    val filteredMessages = remember(messages, searchQuery) {
        if (searchQuery.isBlank()) messages
        else messages.filter { it.text.contains(searchQuery, ignoreCase = true) }
    }

    LaunchedEffect(filteredMessages.size, streamingReply) {
        if (filteredMessages.isNotEmpty() && searchQuery.isBlank()) {
            listState.animateScrollToItem(filteredMessages.lastIndex)
        }
    }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = palette.background,
                    titleContentColor = palette.textPrimary
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF000000),
                            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.55f)),
                            modifier = Modifier.size(40.dp)
                        ) {
                            LivingRobotCanvas(
                                mood = mood,
                                pose = pose,
                                customization = config.faceCustomization.copy(showSoundWave = false),
                                robotName = config.wake.robotName,
                                interactive = false,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = config.wake.robotName,
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val statusText = when {
                                isListening -> if (isHandsFreeActive) "Đang nghe tự động (rảnh tay)..." else "Đang lắng nghe..."
                                isAiBusy -> "Đang suy nghĩ..."
                                isSpeaking -> "Đang trả lời bằng giọng nói"
                                isHandsFreeActive -> "Rảnh tay đang bật • Tự nghe sau khi trả lời"
                                else -> "${config.ai.brainMode.labelVi} • Sẵn sàng"
                            }
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isListening || isSpeaking || isHandsFreeActive) palette.accent else palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    if (isAiBusy || isSpeaking) {
                        IconButton(
                            onClick = onCancelAi,
                            modifier = Modifier.testTag("cancel_ai_button")
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = "Dừng AI", tint = AmberPulse)
                        }
                    }
                    IconButton(onClick = { autoSpeakReplies = !autoSpeakReplies }) {
                        Icon(
                            imageVector = if (autoSpeakReplies) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = if (autoSpeakReplies) "Tắt đọc tự động" else "Bật đọc tự động",
                            tint = if (autoSpeakReplies) palette.accent else palette.textSecondary
                        )
                    }
                    IconButton(onClick = {
                        searchOpen = !searchOpen
                        if (!searchOpen) searchQuery = ""
                    }) {
                        Icon(Icons.Default.Search, contentDescription = "Tìm lịch sử hội thoại", tint = palette.textPrimary)
                    }
                    IconButton(
                        onClick = onSwitchToRobotFace,
                        modifier = Modifier.testTag("switch_to_robot_face_button")
                    ) {
                        Icon(Icons.Default.Face, contentDescription = "Về mặt Lạc Lạc", tint = palette.accent)
                    }
                    IconButton(
                        onClick = { showClearConfirm = true },
                        modifier = Modifier.testTag("clear_chat_button")
                    ) {
                        Icon(Icons.Default.AddComment, contentDescription = "Hội thoại mới", tint = palette.textSecondary)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            if (searchOpen) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Xóa tìm kiếm")
                            }
                        }
                    },
                    placeholder = { Text("Tìm kiếm trong lịch sử trò chuyện...") },
                    singleLine = true,
                    shape = RoundedCornerShape(LacLacRadius.md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            if (isListening) {
                LinearProgressIndicator(
                    progress = { micLevel.coerceIn(0.06f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = palette.accent
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (filteredMessages.isEmpty() && streamingReply.isBlank()) {
                    item {
                        LacLacEmptyState(
                            icon = Icons.Default.Face,
                            title = if (searchQuery.isNotBlank()) "Không thấy tin nhắn khớp từ khóa" else "Xin chào ${config.personality.userAddress} ${config.personality.userName}!",
                            description = if (searchQuery.isNotBlank()) {
                                "Thử từ khóa khác hoặc đóng thanh tìm kiếm để xem toàn bộ hội thoại."
                            } else {
                                "${config.wake.robotName} đã sẵn sàng trò chuyện, ghi nhớ sở thích, đọc tài liệu RAG hoặc điều khiển điện thoại an toàn. Chạm micro để nói hoặc nhắn tin bên dưới."
                            }
                        )
                    }
                }

                items(filteredMessages, key = { it.id }) { msg ->
                    ChatBubble(
                        message = msg,
                        timeText = timeFormatter.format(Date(msg.timestamp)),
                        isCopied = copiedMessageId == msg.id,
                        onCopy = {
                            clipboard.setText(AnnotatedString(msg.text))
                            copiedMessageId = msg.id
                        },
                        onPlayTts = { onSpeakText(msg.text) }
                    )
                }

                if (streamingReply.isNotBlank()) {
                    item {
                        ChatBubble(
                            message = ChatMessage(
                                sender = MessageSender.ROBOT,
                                text = streamingReply,
                                engineLabel = "Đang trả lời..."
                            ),
                            timeText = timeFormatter.format(Date()),
                            isCopied = false,
                            onCopy = { clipboard.setText(AnnotatedString(streamingReply)) },
                            onPlayTts = {}
                        )
                    }
                }
            }

            // Quick prompts
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val quickPrompts = listOf(
                    "Bây giờ là mấy giờ?",
                    "Kiểm tra pin giúp ${config.personality.userAddress}",
                    "Ghi nhớ ${config.personality.userAddress} thích cà phê sữa đá",
                    "Thêm việc họp nhóm 9h sáng mai",
                    "Tóm tắt việc cần làm hôm nay"
                )
                quickPrompts.forEach { prompt ->
                    AssistChip(
                        onClick = { onSendMessage(prompt, null, autoSpeakReplies) },
                        label = { Text(prompt, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            if (selectedImageUri != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StatusPill(label = "Đã đính kèm 1 ảnh để AI phân tích", color = NeonMint)
                    IconButton(onClick = { selectedImageUri = null }) {
                        Icon(Icons.Default.Close, contentDescription = "Bỏ ảnh", tint = palette.textSecondary)
                    }
                }
            }

            if (partialTranscript.isNotBlank()) {
                Text(
                    text = "Đang nghe: $partialTranscript",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.accent,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                )
            }

            // Composer Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.testTag("pick_image_button")
                ) {
                    Icon(Icons.Default.Image, contentDescription = "Chọn ảnh", tint = palette.textSecondary)
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_input_field"),
                    placeholder = { Text("Nhắn cho ${config.wake.robotName}...") },
                    maxLines = 4,
                    shape = RoundedCornerShape(LacLacRadius.lg),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.divider,
                        focusedContainerColor = palette.surface,
                        unfocusedContainerColor = palette.surface
                    )
                )

                IconButton(
                    onClick = onToggleListening,
                    modifier = Modifier.testTag("chat_mic_button")
                ) {
                    Icon(
                        imageVector = if (isListening || isHandsFreeActive) Icons.Default.GraphicEq else Icons.Default.Mic,
                        contentDescription = if (isHandsFreeActive) "Dừng trò chuyện rảnh tay" else "Nói chuyện rảnh tay bằng giọng nói",
                        tint = if (isListening || isHandsFreeActive) NeonMint else palette.accent
                    )
                }

                IconButton(
                    onClick = {
                        val txt = inputText
                        val img = selectedImageUri
                        inputText = ""
                        selectedImageUri = null
                        onSendMessage(txt, img, autoSpeakReplies)
                    },
                    enabled = inputText.isNotBlank() || selectedImageUri != null,
                    modifier = Modifier.testTag("send_message_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Gửi tin nhắn",
                        tint = if (inputText.isNotBlank() || selectedImageUri != null) palette.accent else palette.textSecondary
                    )
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = palette.surfaceElevated,
            title = { Text("Bắt đầu hội thoại mới?", color = palette.textPrimary) },
            text = {
                Text(
                    "Toàn bộ tin nhắn trong cuộc trò chuyện hiện tại sẽ được dọn sạch (Bộ nhớ dài hạn & Tài liệu RAG vẫn giữ nguyên).",
                    color = palette.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirm = false
                        onClearChat()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralAlert, contentColor = Color.White)
                ) {
                    Text("Tạo mới")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showClearConfirm = false }) {
                    Text("Giữ lại")
                }
            }
        )
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessage,
    timeText: String,
    isCopied: Boolean,
    onCopy: () -> Unit,
    onPlayTts: () -> Unit
) {
    val palette = LocalLacLacColors.current
    val isUser = message.sender == MessageSender.USER
    val isSystem = message.sender == MessageSender.SYSTEM
    val align = if (isUser) Alignment.CenterEnd else Alignment.CenterStart

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = align) {
        Surface(
            modifier = Modifier.widthIn(max = 336.dp),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            color = when {
                isUser -> palette.accent.copy(alpha = 0.15f)
                isSystem -> palette.surfaceElevated
                else -> palette.surface
            },
            border = BorderStroke(
                1.dp,
                when {
                    isUser -> palette.accent.copy(alpha = 0.45f)
                    isSystem -> AmberPulse.copy(alpha = 0.45f)
                    else -> palette.divider
                }
            )
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FormattedMarkdownContent(message.text, palette.textPrimary, palette.surfaceElevated)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val meta = buildString {
                        append(timeText)
                        if (message.engineLabel.isNotBlank()) append(" • ${message.engineLabel}")
                        if (message.latencyMs > 0) append(" • ${message.latencyMs}ms")
                        if (!message.toolUsed.isNullOrBlank()) append(" • Tool: ${message.toolUsed}")
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!isUser && !isSystem) {
                            IconButton(onClick = onPlayTts) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "Đọc lại tin nhắn",
                                    tint = palette.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        IconButton(onClick = onCopy) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Sao chép",
                                tint = if (isCopied) NeonMint else palette.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FormattedMarkdownContent(
    rawText: String,
    textColor: Color,
    codeBg: Color
) {
    // Lightweight native Markdown parser supporting fenced code blocks (```), pipe tables, bullets, and **bold**.
    val blocks = remember(rawText) { parseMarkdownBlocks(rawText) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Code -> {
                    Surface(
                        shape = RoundedCornerShape(LacLacRadius.sm),
                        color = codeBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = block.code,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = textColor,
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(10.dp)
                        )
                    }
                }
                is MdBlock.Table -> {
                    Surface(
                        shape = RoundedCornerShape(LacLacRadius.sm),
                        color = codeBg.copy(alpha = 0.6f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            block.rows.forEachIndexed { rIdx, row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    row.forEach { cell ->
                                        Text(
                                            text = cell,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = if (rIdx == 0) FontWeight.Bold else FontWeight.Normal,
                                            color = textColor,
                                            modifier = Modifier.widthIn(min = 64.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                is MdBlock.Paragraph -> {
                    Text(
                        text = buildInlineStyledText(block.text),
                        style = MaterialTheme.typography.bodyLarge,
                        color = textColor
                    )
                }
            }
        }
    }
}

private sealed interface MdBlock {
    data class Paragraph(val text: String) : MdBlock
    data class Code(val code: String) : MdBlock
    data class Table(val rows: List<List<String>>) : MdBlock
}

private fun parseMarkdownBlocks(text: String): List<MdBlock> {
    val lines = text.lines()
    val result = mutableListOf<MdBlock>()
    var i = 0
    val paraBuf = StringBuilder()

    fun flushPara() {
        if (paraBuf.isNotBlank()) {
            result.add(MdBlock.Paragraph(paraBuf.toString().trimEnd()))
            paraBuf.clear()
        }
    }

    while (i < lines.size) {
        val line = lines[i]
        if (line.trimStart().startsWith("```")) {
            flushPara()
            i++
            val codeBuf = StringBuilder()
            while (i < lines.size && !lines[i].trimStart().startsWith("```")) {
                codeBuf.appendLine(lines[i])
                i++
            }
            if (i < lines.size) i++
            result.add(MdBlock.Code(codeBuf.toString().trimEnd()))
            continue
        }
        if (line.trim().startsWith("|") && line.trim().endsWith("|")) {
            flushPara()
            val tableRows = mutableListOf<List<String>>()
            while (i < lines.size && lines[i].trim().startsWith("|")) {
                val rawRow = lines[i].trim()
                if (!rawRow.replace("|", "").replace("-", "").replace(":", "").isBlank()) {
                    val cells = rawRow.trim('|').split("|").map { it.trim() }
                    tableRows.add(cells)
                }
                i++
            }
            if (tableRows.isNotEmpty()) result.add(MdBlock.Table(tableRows))
            continue
        }
        val formattedLine = if (line.trimStart().startsWith("- ") || line.trimStart().startsWith("* ")) {
            "• " + line.trimStart().drop(2)
        } else {
            line
        }
        if (paraBuf.isNotEmpty()) paraBuf.append('\n')
        paraBuf.append(formattedLine)
        i++
    }
    flushPara()
    return result
}

private fun buildInlineStyledText(input: String): AnnotatedString {
    return buildAnnotatedString {
        var idx = 0
        while (idx < input.length) {
            val boldStart = input.indexOf("**", idx)
            if (boldStart >= 0) {
                val boldEnd = input.indexOf("**", boldStart + 2)
                if (boldEnd > boldStart) {
                    append(input.substring(idx, boldStart))
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(input.substring(boldStart + 2, boldEnd))
                    }
                    idx = boldEnd + 2
                    continue
                }
            }
            append(input.substring(idx))
            break
        }
    }
}
