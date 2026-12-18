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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SettingsVoice
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import android.content.Intent
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.example.data.ai.localengine.CrashRecoveryState
import com.example.domain.model.ActiveLocalModelState
import com.example.domain.model.AiBrainMode
import com.example.domain.model.AiProviderConfig
import com.example.domain.model.AiProviderType
import com.example.domain.model.BenchmarkRunResult
import com.example.domain.model.DeviceTelemetry
import com.example.domain.model.DiagnosticStepEvent
import com.example.domain.model.LocalComputeBackend
import com.example.domain.model.LocalContextPreset
import com.example.domain.model.LocalRuntimeSlotState
import com.example.domain.model.ModelDownloadState
import com.example.domain.model.OfflineModelCatalogEntry
import com.example.domain.model.OfflineModelStatus
import com.example.domain.model.PrivacyConfig
import com.example.domain.model.VoiceConfig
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
import com.example.voice.InstalledTtsVoiceInfo

// Screen 7: Voice Studio (Honest real device voices + listen test + sliders + barge-in)
@Composable
fun VoiceSettingsScreen(
    voice: VoiceConfig,
    ttsReady: Boolean,
    installedVoices: List<InstalledTtsVoiceInfo>,
    micLevel: Float,
    hardwareAudioEffects: String,
    onUpdateVoice: (VoiceConfig) -> Unit,
    onTestSpeaker: () -> Unit,
    onTestMic: () -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalLacLacColors.current
    Scaffold(
        containerColor = palette.background,
        topBar = {
            VmcTopBar(
                title = "Voice Studio",
                subtitle = "TTS & STT Tiếng Việt • $hardwareAudioEffects",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                ObsidianCard {
                    SectionHeader("Thông số giọng nói", Icons.Default.SettingsVoice)
                    StatusPill(
                        label = if (ttsReady) "Android TextToSpeech Tiếng Việt sẵn sàng" else "Thiết bị chưa cài dữ liệu giọng Tiếng Việt",
                        color = if (ttsReady) EmeraldSuccess else AmberPulse
                    )
                    SliderRow("Tốc độ nói", voice.speechRate, 0.6f..1.6f) {
                        onUpdateVoice(voice.copy(speechRate = it))
                    }
                    SliderRow("Cao độ (Pitch)", voice.pitch, 0.7f..1.5f) {
                        onUpdateVoice(voice.copy(pitch = it))
                    }
                    SliderRow("Âm lượng", voice.volume, 0.2f..1.0f) {
                        onUpdateVoice(voice.copy(volume = it))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onTestSpeaker,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                        ) {
                            Text("Thử loa")
                        }
                        OutlinedButton(
                            onClick = onTestMic,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Thử micro")
                        }
                    }
                    if (micLevel > 0f) {
                        LinearProgressIndicator(
                            progress = { micLevel },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            color = NeonMint
                        )
                    }
                }
            }

            item {
                ObsidianCard {
                    SectionHeader("Giọng Tiếng Việt thật cài trên máy", Icons.Default.Mic)
                    if (installedVoices.isEmpty()) {
                        Text(
                            text = "Engine TextToSpeech hiện tại chưa công bố danh sách giọng vùng miền riêng. Lạc Lạc AI chỉ hiển thị giọng thật từ hệ thống và dùng giọng Tiếng Việt mặc định.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberPulse
                        )
                    } else {
                        installedVoices.forEach { v ->
                            val sel = voice.selectedVoiceName == v.name
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onUpdateVoice(voice.copy(selectedVoiceName = v.name)) },
                                shape = RoundedCornerShape(LacLacRadius.md),
                                color = if (sel) palette.accent.copy(alpha = 0.14f) else palette.background,
                                border = BorderStroke(1.dp, if (sel) palette.accent else palette.divider)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(v.displayLabelVi, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = palette.textPrimary)
                                        Text(
                                            "Locale: ${v.localeTag} • ${if (v.requiresNetwork) "Cần mạng" else "Offline"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.textSecondary
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onUpdateVoice(voice.copy(selectedVoiceName = v.name))
                                            onTestSpeaker()
                                        }
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Nghe thử")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                ObsidianCard {
                    SettingToggleRow(
                        title = "Hội thoại liên tục",
                        description = "Tự động mở lại micro sau khi Lạc Lạc nói xong trong phiên thoại",
                        checked = voice.continuousConversation,
                        onCheckedChange = { onUpdateVoice(voice.copy(continuousConversation = it)) }
                    )
                    SettingToggleRow(
                        title = "Ngắt lời robot (Barge-in)",
                        description = "Chạm mặt hoặc mở micro khi Lạc Lạc đang nói sẽ dừng giọng ngay",
                        checked = voice.allowBargeIn,
                        onCheckedChange = { onUpdateVoice(voice.copy(allowBargeIn = it)) }
                    )
                    SettingToggleRow(
                        title = "Ưu tiên tai nghe Bluetooth",
                        description = "Định tuyến âm thanh qua tai nghe Bluetooth khi đang kết nối",
                        checked = voice.preferBluetoothAudio,
                        onCheckedChange = { onUpdateVoice(voice.copy(preferBluetoothAudio = it)) }
                    )
                }
            }
        }
    }
}

// Screen 8: AI Control Center 4.0 (Hybrid Online + Dual Local Engine 4.0)
@Composable
fun AiBrainScreen(
    ai: AiProviderConfig,
    privacy: PrivacyConfig,
    activeLocalState: ActiveLocalModelState = ActiveLocalModelState(),
    crashState: CrashRecoveryState = CrashRecoveryState(),
    onExitSafeMode: () -> Unit = {},
    onClearCrashHistory: () -> Unit = {},
    onUpdateAi: (AiProviderConfig) -> Unit,
    onUpdatePrivacy: (PrivacyConfig) -> Unit,
    onSaveGeminiKey: (String) -> Unit,
    onSaveOpenAiKey: (String) -> Unit,
    onTestConnection: () -> Unit,
    onLoadLocalModel: () -> Unit = {},
    onCancelLocalModel: () -> Unit = {},
    onUnloadLocalModel: () -> Unit = {},
    onOpenModelManager: () -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalLacLacColors.current
    var geminiKeyInput by remember { mutableStateOf("") }
    var geminiModelInput by remember(ai.geminiModel) { mutableStateOf(ai.geminiModel) }
    var openAiKeyInput by remember { mutableStateOf("") }
    var openAiBaseUrlInput by remember(ai.openAiBaseUrl) { mutableStateOf(ai.openAiBaseUrl) }
    var openAiModelInput by remember(ai.openAiModel) { mutableStateOf(ai.openAiModel) }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            VmcTopBar(
                title = "AI Control Center 4.0",
                subtitle = "Cloud Đa Mô Hình + Gemma 4 E2B / Qwen3.5-4B",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (crashState.safeModeEnabled || crashState.lastCrashSource.isNotBlank()) {
                item {
                    SafeModeRecoveryCard(
                        crashState = crashState,
                        onExitSafeMode = onExitSafeMode,
                        onClearCrashHistory = onClearCrashHistory
                    )
                }
            }
            item {
                ObsidianCard {
                    SectionHeader("Chế độ hoạt động", Icons.Default.Memory)
                    AiBrainMode.entries.forEach { mode ->
                        val sel = ai.brainMode == mode
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onUpdateAi(ai.copy(brainMode = mode)) },
                            shape = RoundedCornerShape(LacLacRadius.md),
                            color = if (sel) palette.accent.copy(alpha = 0.14f) else palette.background,
                            border = BorderStroke(1.dp, if (sel) palette.accent else palette.divider)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(mode.labelVi, style = MaterialTheme.typography.titleSmall, color = if (sel) palette.accent else palette.textPrimary)
                                Text(mode.descVi, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            }
                        }
                    }
                }
            }

            item {
                ObsidianCard(highlightColor = NeonMint) {
                    SectionHeader("Dual Local Engine 4.0 (Single-Model-In-RAM)", Icons.Default.Bolt, NeonMint)
                    StatusPill(
                        label = "${activeLocalState.selectedModelName}: ${activeLocalState.slotState.labelVi}",
                        color = when {
                            activeLocalState.slotState.isReadyInRam -> EmeraldSuccess
                            activeLocalState.slotState.isBusyTransition -> AmberPulse
                            activeLocalState.slotState == LocalRuntimeSlotState.ERROR ||
                                activeLocalState.slotState == LocalRuntimeSlotState.FILE_ONLY_NO_NATIVE_LLAMA -> CoralAlert
                            else -> palette.accent
                        }
                    )
                    Text(
                        text = "Đã chọn: ${activeLocalState.selectedModelName} • Trong RAM: ${activeLocalState.activeModelName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "Runtime kỳ vọng: ${activeLocalState.expectedRuntimeLabel} • Backend thực tế: ${activeLocalState.effectiveBackendLabel} • Context: ${activeLocalState.contextSize}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accent
                    )
                    Text(
                        text = activeLocalState.statusDetailVi,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (activeLocalState.lastErrorDetail != null) CoralAlert else palette.textSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (activeLocalState.slotState.isBusyTransition) {
                            OutlinedButton(
                                onClick = onCancelLocalModel,
                                modifier = Modifier.weight(1f).testTag("ai_cancel_local_ram_button")
                            ) { Text("Hủy nạp", maxLines = 1, softWrap = false) }
                        } else {
                            Button(
                                onClick = onLoadLocalModel,
                                modifier = Modifier.weight(1f).testTag("ai_load_local_ram_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = NeonMint, contentColor = palette.onAccent)
                            ) { Text("Nạp vào RAM", maxLines = 1, softWrap = false) }
                        }
                        OutlinedButton(
                            onClick = onUnloadLocalModel,
                            modifier = Modifier.weight(1f).testTag("ai_unload_local_ram_button")
                        ) { Text("Xả RAM", maxLines = 1, softWrap = false) }
                    }

                    Text("Compute Backend (Snapdragon 8 Gen 2)", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LocalComputeBackend.entries.forEach { b ->
                            val sel = ai.localBackend == b
                            Surface(
                                shape = RoundedCornerShape(LacLacRadius.pill),
                                color = if (sel) palette.accent.copy(alpha = 0.16f) else palette.background,
                                border = BorderStroke(1.dp, if (sel) palette.accent else palette.divider),
                                modifier = Modifier
                                    .height(48.dp)
                                    .clickable { onUpdateAi(ai.copy(localBackend = b)) }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                                    Text(b.labelVi, style = MaterialTheme.typography.labelSmall, color = if (sel) palette.accent else palette.textSecondary)
                                }
                            }
                        }
                    }

                    Text("Độ dài ngữ cảnh (Context Window)", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LocalContextPreset.entries.forEach { ctx ->
                            val sel = ai.localContextSize == ctx.tokens
                            Surface(
                                shape = RoundedCornerShape(LacLacRadius.pill),
                                color = if (sel) NeonMint.copy(alpha = 0.16f) else palette.background,
                                border = BorderStroke(1.dp, if (sel) NeonMint else palette.divider),
                                modifier = Modifier
                                    .height(48.dp)
                                    .clickable { onUpdateAi(ai.copy(localContextSize = ctx.tokens)) }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                                    Text("${ctx.tokens} tokens", style = MaterialTheme.typography.labelSmall, color = if (sel) NeonMint else palette.textSecondary)
                                }
                            }
                        }
                    }

                    SettingToggleRow(
                        title = "Chế độ Thinking (Qwen3.5-4B)",
                        description = "Cho phép suy luận nội bộ chi tiết (<think>) khi giải bài toán phức tạp; giọng TTS tự động lọc bỏ phần nháp",
                        checked = ai.localThinkingMode,
                        onCheckedChange = { onUpdateAi(ai.copy(localThinkingMode = it)) }
                    )
                }
            }

            item {
                ObsidianCard {
                    SectionHeader("Định tuyến thông minh theo loại tác vụ", Icons.Default.Tune)
                    TaskRoutingRow(
                        label = "Hội thoại nhanh (Chat)",
                        current = ai.taskRoutingChat,
                        onSelect = { onUpdateAi(ai.copy(taskRoutingChat = it)) }
                    )
                    TaskRoutingRow(
                        label = "Lập kế hoạch & Agent Core",
                        current = ai.taskRoutingPlanning,
                        onSelect = { onUpdateAi(ai.copy(taskRoutingPlanning = it)) }
                    )
                    TaskRoutingRow(
                        label = "Tóm tắt Zalo / Tin nhắn",
                        current = ai.taskRoutingSummary,
                        onSelect = { onUpdateAi(ai.copy(taskRoutingSummary = it)) }
                    )
                    TaskRoutingRow(
                        label = "Phân tích tài liệu RAG",
                        current = ai.taskRoutingDocument,
                        onSelect = { onUpdateAi(ai.copy(taskRoutingDocument = it)) }
                    )
                }
            }

            item {
                ObsidianCard {
                    SectionHeader("Nhà cung cấp Online (AIProvider)", Icons.Default.Key)
                    AiProviderType.entries.forEach { type ->
                        val sel = ai.providerType == type
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateAi(
                                        ai.copy(
                                            providerType = type,
                                            openAiBaseUrl = if (type != AiProviderType.GEMINI) type.defaultBaseUrl else ai.openAiBaseUrl,
                                            openAiModel = if (type != AiProviderType.GEMINI) type.defaultModel else ai.openAiModel
                                        )
                                    )
                                },
                            shape = RoundedCornerShape(LacLacRadius.md),
                            color = if (sel) NeonMint.copy(alpha = 0.14f) else palette.background,
                            border = BorderStroke(1.dp, if (sel) NeonMint else palette.divider)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(type.labelVi, color = if (sel) NeonMint else palette.textPrimary)
                                Text(type.defaultModel, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                            }
                        }
                    }

                    if (ai.providerType == AiProviderType.GEMINI) {
                        StatusPill(
                            label = if (ai.hasGeminiKey) "Gemini API key: Đã lưu & mã hóa AES-GCM" else "Chưa nhập Gemini API key",
                            color = if (ai.hasGeminiKey) EmeraldSuccess else AmberPulse
                        )
                        OutlinedTextField(
                            value = geminiModelInput,
                            onValueChange = { geminiModelInput = it },
                            label = { Text("Model Gemini (vd: gemini-2.5-flash)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = geminiKeyInput,
                            onValueChange = { geminiKeyInput = it },
                            label = { Text("Nhập Gemini API key mới") },
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth().testTag("gemini_key_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    onUpdateAi(ai.copy(geminiModel = geminiModelInput.ifBlank { "gemini-2.5-flash" }))
                                    if (geminiKeyInput.isNotBlank()) {
                                        onSaveGeminiKey(geminiKeyInput)
                                        geminiKeyInput = ""
                                    }
                                },
                                modifier = Modifier.weight(1f).testTag("save_gemini_key_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                            ) {
                                Text("Lưu mã hóa Keystore")
                            }
                            OutlinedButton(onClick = onTestConnection) { Text("Kiểm tra") }
                        }
                    } else {
                        StatusPill(
                            label = if (ai.hasOpenAiKey) "API key (${ai.providerType.labelVi}): Đã mã hóa Keystore" else "Chưa nhập API key",
                            color = if (ai.hasOpenAiKey) EmeraldSuccess else AmberPulse
                        )
                        OutlinedTextField(
                            value = openAiBaseUrlInput,
                            onValueChange = { openAiBaseUrlInput = it },
                            label = { Text("Base URL (${ai.providerType.labelVi})") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = openAiModelInput,
                            onValueChange = { openAiModelInput = it },
                            label = { Text("Model ID") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = openAiKeyInput,
                            onValueChange = { openAiKeyInput = it },
                            label = { Text("Nhập API key mới") },
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    onUpdateAi(
                                        ai.copy(
                                            openAiBaseUrl = openAiBaseUrlInput.ifBlank { ai.providerType.defaultBaseUrl },
                                            openAiModel = openAiModelInput.ifBlank { ai.providerType.defaultModel }
                                        )
                                    )
                                    if (openAiKeyInput.isNotBlank()) {
                                        onSaveOpenAiKey(openAiKeyInput)
                                        openAiKeyInput = ""
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                            ) {
                                Text("Lưu cấu hình")
                            }
                            OutlinedButton(onClick = onTestConnection) { Text("Kiểm tra") }
                        }
                    }

                    Text(
                        text = "Bảo mật: Khóa API được mã hóa AES-256-GCM qua Android Keystore trên máy, không hardcode và không ghi vào log.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }

            item {
                ObsidianCard {
                    SectionHeader("Riêng tư & AI Offline")
                    SettingToggleRow(
                        title = "Tắt toàn bộ kết nối AI Online",
                        description = "Chặn mọi cuộc gọi mạng ra Cloud API, chỉ chạy hoàn toàn cục bộ",
                        checked = privacy.disableAllOnlineAi,
                        onCheckedChange = { onUpdatePrivacy(privacy.copy(disableAllOnlineAi = it)) }
                    )
                    SettingToggleRow(
                        title = "Gửi ngữ cảnh ký ức cho AI Online",
                        description = "Chỉ gửi tối đa 5 mục bộ nhớ liên quan khi trò chuyện Online",
                        checked = privacy.sendMemoryContextToOnlineAi,
                        onCheckedChange = { onUpdatePrivacy(privacy.copy(sendMemoryContextToOnlineAi = it)) }
                    )
                    SettingToggleRow(
                        title = "Gửi trích đoạn tài liệu cho AI Online",
                        description = "Mặc định tắt để giữ tài liệu cá nhân hoàn toàn trên điện thoại",
                        checked = privacy.sendDocumentContextToOnlineAi,
                        onCheckedChange = { onUpdatePrivacy(privacy.copy(sendDocumentContextToOnlineAi = it)) }
                    )
                    OutlinedButton(
                        onClick = onOpenModelManager,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Mở Trình quản lý Gemma 4 E2B & Qwen3.5-4B")
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskRoutingRow(
    label: String,
    current: String,
    onSelect: (String) -> Unit
) {
    val palette = LocalLacLacColors.current
    val modes = listOf("AUTO" to "Tự động", "LOCAL_PREFER" to "Ưu tiên Local", "CLOUD_PREFER" to "Ưu tiên Cloud")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            modes.forEach { (code, text) ->
                val sel = current == code
                Surface(
                    shape = RoundedCornerShape(LacLacRadius.pill),
                    color = if (sel) palette.accent.copy(alpha = 0.16f) else palette.background,
                    border = BorderStroke(1.dp, if (sel) palette.accent else palette.divider),
                    modifier = Modifier
                        .height(48.dp)
                        .clickable { onSelect(code) }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                        Text(text, style = MaterialTheme.typography.labelSmall, color = if (sel) palette.accent else palette.textSecondary)
                    }
                }
            }
        }
    }
}

// Screen 9: Dual Local Intelligence Engine 4.0 Model Manager
@Composable
fun ModelManagerScreen(
    models: List<OfflineModelStatus>,
    activeModelId: String,
    telemetry: DeviceTelemetry,
    activeLocalState: ActiveLocalModelState = ActiveLocalModelState(),
    crashState: CrashRecoveryState = CrashRecoveryState(),
    runtimeTimeline: List<DiagnosticStepEvent> = emptyList(),
    benchmarkResults: List<BenchmarkRunResult> = emptyList(),
    isBenchmarkRunning: Boolean = false,
    onExitSafeMode: () -> Unit = {},
    onClearCrashHistory: () -> Unit = {},
    onReconcileModels: () -> Unit = {},
    onDownload: (OfflineModelCatalogEntry) -> Unit,
    onPause: (String) -> Unit,
    onSelect: (String) -> Unit,
    onLoadIntoRam: (String) -> Unit = {},
    onCancelLoad: () -> Unit = {},
    onUnloadFromRam: () -> Unit = {},
    onDelete: (String) -> Unit,
    onBenchmark: (String) -> Unit,
    onImportLocalModel: (Uri) -> Unit,
    onExportDiagnosticsReport: () -> String = { "" },
    onBack: () -> Unit
) {
    val palette = LocalLacLacColors.current
    val context = LocalContext.current
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) onImportLocalModel(uri)
    }

    val uniqueModels = remember(models) { models.distinctBy { it.entry.id } }
    val safeFreeStorageGb = telemetry.freeStorageGb.takeIf { it.isFinite() } ?: 0f

    LaunchedEffect(Unit) {
        onReconcileModels()
    }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            VmcTopBar(
                title = "Dual Local Engine 4.0",
                subtitle = "RAM ${telemetry.availableRamMb}/${telemetry.totalRamMb}MB • Trống ${"%.1f".format(safeFreeStorageGb)}GB • ${telemetry.thermalLabelVi}",
                onBack = onBack,
                actions = {
                    OutlinedButton(
                        onClick = { runCatching { filePicker.launch(arrayOf("*/*")) } },
                        modifier = Modifier.testTag("model_mgr_import_button")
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
            if (crashState.safeModeEnabled || crashState.lastCrashSource.isNotBlank()) {
                item {
                    SafeModeRecoveryCard(
                        crashState = crashState,
                        onExitSafeMode = onExitSafeMode,
                        onClearCrashHistory = onClearCrashHistory
                    )
                }
            }
            item {
                ObsidianCard(highlightColor = palette.accent) {
                    SectionHeader("Slot RAM duy nhất (Z Flip 5 • 8GB RAM)", Icons.Default.Memory)
                    StatusPill(
                        label = activeLocalState.slotState.labelVi,
                        color = when {
                            activeLocalState.slotState.isReadyInRam -> EmeraldSuccess
                            activeLocalState.slotState.isBusyTransition -> AmberPulse
                            activeLocalState.slotState == LocalRuntimeSlotState.ERROR ||
                                activeLocalState.slotState == LocalRuntimeSlotState.FILE_ONLY_NO_NATIVE_LLAMA -> CoralAlert
                            else -> palette.accent
                        }
                    )
                    Text(
                        text = "Đã chọn: ${activeLocalState.selectedModelName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "Đang trong RAM: ${activeLocalState.activeModelName} • Runtime kỳ vọng: ${activeLocalState.expectedRuntimeLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "Backend hiệu lực: ${activeLocalState.effectiveBackendLabel} • Context: ${activeLocalState.contextSize} • RAM ước tính: ${activeLocalState.estimatedModelRamMb}MB",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accent
                    )
                    Text(
                        text = activeLocalState.statusDetailVi,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (activeLocalState.lastErrorDetail != null) CoralAlert else palette.textSecondary
                    )
                    if (!activeLocalState.lastErrorDetail.isNullOrBlank()) {
                        Text(
                            text = "Chi tiết lỗi: ${activeLocalState.lastErrorDetail}",
                            style = MaterialTheme.typography.labelSmall,
                            color = CoralAlert
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (activeLocalState.slotState.isBusyTransition) {
                            OutlinedButton(
                                onClick = onCancelLoad,
                                modifier = Modifier.weight(1f).testTag("model_mgr_cancel_ram_button")
                            ) { Text("Hủy nạp", maxLines = 1, softWrap = false) }
                        } else {
                            Button(
                                onClick = { onLoadIntoRam(activeModelId) },
                                modifier = Modifier.weight(1f).testTag("model_mgr_load_ram_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                            ) { Text("Nạp slot RAM", maxLines = 1, softWrap = false) }
                        }
                        OutlinedButton(
                            onClick = onUnloadFromRam,
                            modifier = Modifier.weight(1f).testTag("model_mgr_unload_ram_button")
                        ) { Text("Xả RAM", maxLines = 1, softWrap = false) }
                    }
                }
            }

            items(uniqueModels, key = { it.entry.id }) { status ->
                val e = status.entry
                val isSelected = activeModelId == e.id
                val isLoadedInRam = activeLocalState.activeModelId == e.id &&
                    activeLocalState.slotState.isReadyInRam
                ObsidianCard(
                    modifier = Modifier.testTag("model_card_${e.id}"),
                    highlightColor = if (isSelected) NeonMint else null
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(e.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                            Text(
                                "${e.runtimeEngine} • ${e.parameterSize} • ${e.quantization} • ${e.fileSizeMb}MB • ${e.licenseName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary
                            )
                        }
                        if (isLoadedInRam) {
                            StatusPill("Trong RAM", EmeraldSuccess)
                        } else if (isSelected) {
                            StatusPill("Đang chọn", NeonMint)
                        }
                    }
                    Text(e.vietnameseScoreVi, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)

                    if (status.state == ModelDownloadState.DOWNLOADING || status.state == ModelDownloadState.PAUSED) {
                        val prog = if (status.totalBytes > 0) {
                            (status.downloadedBytes.toFloat() / status.totalBytes.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        LinearProgressIndicator(progress = { prog }, modifier = Modifier.fillMaxWidth(), color = palette.accent)
                        Text(
                            "${status.downloadedBytes / (1024 * 1024)} MB / ${status.totalBytes / (1024 * 1024)} MB",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary
                        )
                    }

                    if (!status.verifiedChecksum.isNullOrBlank()) {
                        Text(
                            "SHA-256: ${status.verifiedChecksum.take(20)}...",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldSuccess
                        )
                    }
                    if (status.lastBenchmarkTokensPerSec != null) {
                        Text(
                            "Tốc độ đo thực tế: ~${"%.1f".format(status.lastBenchmarkTokensPerSec)} tokens/giây",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent
                        )
                    }
                    if (!status.errorMessage.isNullOrBlank()) {
                        Text(status.errorMessage, style = MaterialTheme.typography.bodySmall, color = CoralAlert)
                    }

                    when (status.state) {
                        ModelDownloadState.NOT_INSTALLED, ModelDownloadState.FAILED -> {
                            Button(
                                onClick = { onDownload(e) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Tải xuống", maxLines = 1, softWrap = false)
                            }
                        }
                        ModelDownloadState.DOWNLOADING -> {
                            OutlinedButton(
                                onClick = { onPause(e.id) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Tạm dừng", maxLines = 1, softWrap = false) }
                        }
                        ModelDownloadState.PAUSED -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onDownload(e) },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Tiếp tục", maxLines = 1, softWrap = false) }
                                OutlinedButton(
                                    onClick = { onDelete(e.id) },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Xóa", maxLines = 1, softWrap = false) }
                            }
                        }
                        ModelDownloadState.VERIFYING -> {
                            StatusPill("Đang kiểm tra SHA-256...", AmberPulse)
                        }
                        ModelDownloadState.READY -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (!isSelected || !isLoadedInRam) {
                                        Button(
                                            onClick = { onSelect(e.id) },
                                            enabled = !activeLocalState.slotState.isBusyTransition,
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.buttonColors(containerColor = NeonMint, contentColor = palette.onAccent)
                                        ) {
                                            Text(if (isSelected) "Nạp RAM" else "Chọn & Nạp", maxLines = 1, softWrap = false)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { onBenchmark(e.id) },
                                        enabled = !isBenchmarkRunning && !activeLocalState.slotState.isBusyTransition,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Speed, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (isBenchmarkRunning) "Đang đo..." else "Kiểm thử (32 tok)", maxLines = 1, softWrap = false)
                                    }
                                }
                                OutlinedButton(
                                    onClick = { onDelete(e.id) },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Xóa tệp mô hình", maxLines = 1, softWrap = false) }
                            }
                        }
                    }
                }
            }

            if (isBenchmarkRunning || benchmarkResults.isNotEmpty()) {
                item {
                    ObsidianCard(highlightColor = NeonMint) {
                        SectionHeader("Kiểm thử tối thiểu (ctx=1024 • 32 output tokens)", Icons.Default.Speed, NeonMint)
                        Text(
                            text = "Cô lập trong tiến trình :inference và tạm dừng hoạt ảnh Eye Engine khi chạy kiểm thử để giảm tải CPU/RAM.",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary
                        )
                        if (isBenchmarkRunning) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = NeonMint)
                                Text("Đang chạy kiểm thử tối thiểu 32 tokens trên thiết bị...", style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                            }
                        }
                        benchmarkResults.forEach { res ->
                            Surface(
                                shape = RoundedCornerShape(LacLacRadius.md),
                                color = palette.background,
                                border = BorderStroke(1.dp, if (res.executedOnDevice) EmeraldSuccess.copy(alpha = 0.5f) else AmberPulse.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(res.promptLabelVi, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                                        StatusPill(
                                            label = if (res.executedOnDevice) "${"%.1f".format(res.tokensPerSec)} tok/s" else "Chưa chạy thực thi",
                                            color = if (res.executedOnDevice) EmeraldSuccess else AmberPulse
                                        )
                                    }
                                    if (res.executedOnDevice) {
                                        Text(
                                            "TTFT: ${res.ttftMs}ms • Tổng: ${res.totalLatencyMs}ms • RAM delta: ${res.ramDeltaMb}MB",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.accent
                                        )
                                    }
                                    Text(res.noteVi, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                }
                            }
                        }
                    }
                }
            }

            item {
                ObsidianCard {
                    SectionHeader("Nhật ký chẩn đoán Runtime (Step Timing)", Icons.Default.Memory)
                    if (runtimeTimeline.isEmpty()) {
                        Text(
                            text = "Chưa có phiên nạp nào được chạy trong lần mở app này.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    } else {
                        runtimeTimeline.takeLast(14).forEach { ev ->
                            val c = when (ev.status) {
                                "OK" -> EmeraldSuccess
                                "ERROR" -> CoralAlert
                                "WARN" -> AmberPulse
                                else -> palette.textSecondary
                            }
                            Text(
                                text = "[+${ev.elapsedFromStartMs}ms][${ev.status}] ${ev.stepName} (${ev.durationMs}ms): ${ev.detail}",
                                style = MaterialTheme.typography.labelSmall,
                                color = c
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val report = onExportDiagnosticsReport()
                            if (report.isNotBlank()) {
                                runCatching {
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Chẩn đoán Local Runtime Lạc Lạc AI")
                                        putExtra(Intent.EXTRA_TEXT, report)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Xuất báo cáo chẩn đoán runtime"))
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("export_runtime_diagnostics_button")
                    ) {
                        Text("Xuất báo cáo chẩn đoán runtime (đã ẩn key)")
                    }
                }
            }
        }
    }
}

@Composable
private fun SafeModeRecoveryCard(
    crashState: CrashRecoveryState,
    onExitSafeMode: () -> Unit,
    onClearCrashHistory: () -> Unit
) {
    val palette = LocalLacLacColors.current
    val highlight = if (crashState.safeModeEnabled) CoralAlert else AmberPulse
    ObsidianCard(
        modifier = Modifier.testTag("safe_mode_card"),
        highlightColor = highlight
    ) {
        SectionHeader(
            if (crashState.safeModeEnabled) "Safe Mode đang bật (Bảo vệ khởi động)" else "Dấu vết sự cố trước đó",
            Icons.Default.Warning,
            highlight
        )
        StatusPill(
            label = if (crashState.safeModeEnabled) {
                "SAFE MODE • Tắt tự nạp Local AI (crash=${crashState.startupCrashCount})"
            } else {
                "Nguồn sự cố cuối: ${crashState.lastCrashSource}"
            },
            color = highlight
        )
        if (crashState.safeModeReason.isNotBlank()) {
            Text(
                text = crashState.safeModeReason,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textPrimary
            )
        }
        if (crashState.lastInterruptedModelId.isNotBlank()) {
            Text(
                text = "Mô hình liên quan: ${crashState.lastInterruptedModelId} • Tiến trình AI (:inference) đã cô lập khỏi UI.",
                style = MaterialTheme.typography.labelSmall,
                color = palette.accent
            )
        }
        if (crashState.lastCrashSummary.isNotBlank()) {
            Text(
                text = crashState.lastCrashSummary.take(220),
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (crashState.safeModeEnabled) {
                Button(
                    onClick = onExitSafeMode,
                    modifier = Modifier.weight(1f).testTag("exit_safe_mode_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = NeonMint, contentColor = palette.onAccent)
                ) {
                    Text("Thoát Safe Mode", maxLines = 1, softWrap = false)
                }
            }
            OutlinedButton(
                onClick = onClearCrashHistory,
                modifier = Modifier.weight(1f).testTag("clear_crash_history_button")
            ) {
                Text("Xóa lịch sử crash", maxLines = 1, softWrap = false)
            }
        }
    }
}

