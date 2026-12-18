package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.domain.model.AiBrainMode
import com.example.domain.model.AiProviderConfig
import com.example.domain.model.DeviceTelemetry
import com.example.domain.model.EyeThemeCatalog
import com.example.domain.model.PersonalityConfig
import com.example.domain.model.PersonalityPreset
import com.example.domain.model.RobotConfig
import com.example.domain.model.RobotFacePose
import com.example.domain.model.RobotMood
import com.example.ui.components.LacLacBrandVariant
import com.example.ui.components.LacLacHorizontalLogo
import com.example.ui.components.LivingRobotCanvas
import com.example.ui.components.ObsidianCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LacLacRadius
import com.example.ui.theme.LocalLacLacColors
import com.example.ui.theme.NeonMint

// 10-Step Personal Onboarding Flow (No signup, optional skip, contextual mic permission)
@Composable
fun SetupWizardScreen(
    config: RobotConfig,
    telemetry: DeviceTelemetry,
    ttsReady: Boolean,
    micLevel: Float,
    isListening: Boolean,
    streamingReply: String,
    onUpdateRobotNameAndWake: (String, String) -> Unit,
    onUpdatePersonality: (PersonalityConfig) -> Unit,
    onSelectEyeTheme: (String) -> Unit,
    onUpdateAi: (AiProviderConfig) -> Unit,
    onSaveGeminiKey: (String) -> Unit,
    onTestSpeaker: () -> Unit,
    onToggleVoiceChatTest: () -> Unit,
    onSendFirstTextChat: (String) -> Unit,
    onFinish: () -> Unit
) {
    val palette = LocalLacLacColors.current
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(1) }
    val totalSteps = 10

    var robotName by remember(config.wake.robotName) { mutableStateOf(config.wake.robotName) }
    var wakePhrase by remember(config.wake.wakePhrase) { mutableStateOf(config.wake.wakePhrase) }
    var robotPronoun by remember(config.personality.robotPronoun) { mutableStateOf(config.personality.robotPronoun) }
    var userAddress by remember(config.personality.userAddress) { mutableStateOf(config.personality.userAddress) }
    var userName by remember(config.personality.userName) { mutableStateOf(config.personality.userName) }
    var geminiKey by remember { mutableStateOf("") }
    var testChatInput by remember { mutableStateOf("Chào Lạc Lạc, hôm nay mình bắt đầu nhé!") }

    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { micGranted = it }

    val stepTitle = when (step) {
        1 -> "1. Chào mừng đến Lạc Lạc AI"
        2 -> "2. Tên trợ lý & Câu gọi"
        3 -> "3. Tên & Xưng hô chủ nhân"
        4 -> "4. Chọn kiểu mắt khởi đầu"
        5 -> "5. Kiểm tra giọng nói"
        6 -> "6. Chọn tính cách đồng hành"
        7 -> "7. Chế độ AI (Online / Offline)"
        8 -> "8. Cấp quyền Micro ngữ cảnh"
        9 -> "9. Thử trò chuyện đầu tiên"
        else -> "10. Sẵn sàng đồng hành!"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            LacLacHorizontalLogo()
            TextButton(
                onClick = onFinish,
                modifier = Modifier.testTag("wizard_skip_all_button")
            ) {
                Text("Bỏ qua", color = palette.textSecondary)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Bước $step / $totalSteps", style = MaterialTheme.typography.labelMedium, color = palette.accent)
                Text("${(step * 100) / totalSteps}%", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
            }
            LinearProgressIndicator(
                progress = { step / totalSteps.toFloat() },
                modifier = Modifier.fillMaxWidth().height(5.dp),
                color = palette.accent
            )
        }

        Text(stepTitle, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                when (step) {
                    1 -> {
                        Surface(
                            shape = RoundedCornerShape(LacLacRadius.xl),
                            color = Color(0xFF000000),
                            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth().height(190.dp)
                        ) {
                            LivingRobotCanvas(
                                mood = RobotMood.HAPPY,
                                pose = RobotFacePose(breathPhase = 0.6f),
                                customization = config.faceCustomization,
                                robotName = robotName,
                                interactive = false,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        ObsidianCard {
                            Text("Người bạn AI của riêng anh", style = MaterialTheme.typography.titleMedium, color = palette.accent)
                            Text(
                                text = "Lạc Lạc AI đồng hành cùng anh trên Samsung Galaxy Z Flip 5: khuôn mặt sống động 30 kiểu mắt, trò chuyện giọng nói Tiếng Việt, trí nhớ dài hạn và bảo mật cục bộ. Không bắt buộc đăng ký tài khoản.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary
                            )
                            Text("Phát triển bởi Nguyễn Duy Hiếu", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                        }
                    }

                    2 -> ObsidianCard {
                        OutlinedTextField(
                            value = robotName,
                            onValueChange = { robotName = it },
                            label = { Text("Tên trợ lý") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = wakePhrase,
                            onValueChange = { wakePhrase = it },
                            label = { Text("Câu gọi đánh thức") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("Lạc Lạc ơi", "Em bé ơi", "VMC ơi", "Bé yêu ơi").forEach { p ->
                                Surface(
                                    modifier = Modifier.height(44.dp).clickable { wakePhrase = p },
                                    shape = RoundedCornerShape(LacLacRadius.pill),
                                    color = if (wakePhrase == p) palette.accent.copy(alpha = 0.16f) else palette.background,
                                    border = BorderStroke(1.dp, if (wakePhrase == p) palette.accent else palette.divider)
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                        Text(p, style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
                                    }
                                }
                            }
                        }
                    }

                    3 -> ObsidianCard {
                        OutlinedTextField(
                            value = userName,
                            onValueChange = { userName = it },
                            label = { Text("Tên gọi của chủ nhân") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = robotPronoun,
                                onValueChange = { robotPronoun = it },
                                label = { Text("Lạc Lạc xưng") },
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = userAddress,
                                onValueChange = { userAddress = it },
                                label = { Text("Gọi chủ nhân là") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            text = "Ví dụ câu chào: \"Dạ $robotPronoun chào $userAddress $userName!\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.accent
                        )
                    }

                    4 -> {
                        Surface(
                            shape = RoundedCornerShape(LacLacRadius.xl),
                            color = Color(0xFF000000),
                            modifier = Modifier.fillMaxWidth().height(130.dp)
                        ) {
                            LivingRobotCanvas(
                                mood = RobotMood.HAPPY,
                                pose = RobotFacePose(),
                                customization = config.faceCustomization,
                                robotName = robotName,
                                interactive = false,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        ObsidianCard {
                            EyeThemeCatalog.presets.take(8).forEach { preset ->
                                val sel = config.faceCustomization.themeId == preset.id
                                Surface(
                                    modifier = Modifier.fillMaxWidth().clickable { onSelectEyeTheme(preset.id) },
                                    shape = RoundedCornerShape(LacLacRadius.md),
                                    color = if (sel) preset.primaryColor.copy(alpha = 0.16f) else palette.background,
                                    border = BorderStroke(1.dp, if (sel) preset.primaryColor else palette.divider)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(preset.nameVi, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                                        Text(preset.subtitleVi, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                    }
                                }
                            }
                            Text("Toàn bộ 30 kiểu mắt mở khóa sẵn trong Eye Studio & Thư viện giao diện.", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                        }
                    }

                    5 -> ObsidianCard {
                        StatusPill(
                            label = if (ttsReady) "Android TTS Tiếng Việt sẵn sàng" else "Chưa bật gói giọng Tiếng Việt trên máy",
                            color = if (ttsReady) EmeraldSuccess else AmberPulse
                        )
                        Text(
                            text = "Lạc Lạc ưu tiên giọng Tiếng Việt tự nhiên từ engine cài sẵn trên Galaxy Z Flip 5.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                        Button(
                            onClick = onTestSpeaker,
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.VolumeUp, contentDescription = null)
                            Spacer(Modifier.size(6.dp))
                            Text("Nghe thử giọng nói")
                        }
                    }

                    6 -> ObsidianCard {
                        PersonalityPreset.entries.take(8).forEach { p ->
                            val sel = config.personality.presetId == p.id
                            Surface(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    onUpdatePersonality(config.personality.copy(presetId = p.id))
                                },
                                shape = RoundedCornerShape(LacLacRadius.md),
                                color = if (sel) NeonMint.copy(alpha = 0.16f) else palette.background,
                                border = BorderStroke(1.dp, if (sel) NeonMint else palette.divider)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(p.nameVi, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                                    Text(p.descriptionVi, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                }
                            }
                        }
                    }

                    7 -> ObsidianCard {
                        AiBrainMode.entries.forEach { mode ->
                            val sel = config.ai.brainMode == mode
                            Surface(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    onUpdateAi(config.ai.copy(brainMode = mode))
                                },
                                shape = RoundedCornerShape(LacLacRadius.md),
                                color = if (sel) palette.accent.copy(alpha = 0.16f) else palette.background,
                                border = BorderStroke(1.dp, if (sel) palette.accent else palette.divider)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(mode.labelVi, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                                    Text(mode.descVi, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                }
                            }
                        }
                        OutlinedTextField(
                            value = geminiKey,
                            onValueChange = { geminiKey = it },
                            label = { Text("Gemini API key (tùy chọn — mã hóa Keystore)") },
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    8 -> ObsidianCard {
                        Text(
                            text = "Lạc Lạc chỉ bật micro khi anh chạm nút Micro hoặc chạm khuôn mặt robot, tuyệt đối không ghi âm ngầm khi chưa đồng ý.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Quyền Micro (RECORD_AUDIO)", color = palette.textSecondary)
                            if (micGranted) {
                                StatusPill("Đã cấp", EmeraldSuccess)
                            } else {
                                Button(
                                    onClick = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                                ) {
                                    Text("Cấp quyền Micro")
                                }
                            }
                        }
                    }

                    9 -> ObsidianCard {
                        Text(
                            text = "Thử nói câu đầu tiên hoặc gửi lời chào bằng văn bản để làm quen với ${robotName.ifBlank { "Lạc Lạc" }}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                        Button(
                            onClick = {
                                if (micGranted) onToggleVoiceChatTest()
                                else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isListening) NeonMint else palette.accent,
                                contentColor = palette.onAccent
                            )
                        ) {
                            Icon(if (isListening) Icons.Default.GraphicEq else Icons.Default.Mic, contentDescription = null)
                            Spacer(Modifier.size(6.dp))
                            Text(if (isListening) "Đang nghe... chạm để dừng" else "Thử nói chuyện ngay")
                        }
                        if (micLevel > 0f) {
                            LinearProgressIndicator(progress = { micLevel }, modifier = Modifier.fillMaxWidth().height(6.dp), color = NeonMint)
                        }
                        OutlinedTextField(
                            value = testChatInput,
                            onValueChange = { testChatInput = it },
                            label = { Text("Hoặc thử gửi tin nhắn") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = { onSendFirstTextChat(testChatInput) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Gửi câu chào thử nghiệm")
                        }
                        if (streamingReply.isNotBlank()) {
                            Text(streamingReply, style = MaterialTheme.typography.bodySmall, color = palette.accent)
                        }
                    }

                    else -> ObsidianCard(highlightColor = NeonMint) {
                        val readyOnline = geminiKey.isNotBlank() || config.ai.hasGeminiKey || config.ai.hasOpenAiKey
                        Text("Sẵn sàng chào đón ${robotName.ifBlank { "Lạc Lạc" }}!", style = MaterialTheme.typography.titleMedium, color = NeonMint)
                        Text(
                            text = buildString {
                                appendLine("• Khuôn mặt & 30 kiểu mắt: Sẵn sàng (${telemetry.deviceModel}).")
                                appendLine("• Chủ nhân: $userAddress $userName (xưng $robotPronoun).")
                                appendLine("• AI Online: ${if (readyOnline) "Đã cấu hình Keystore" else "Chưa nhập API key (có thể thêm sau ở Cài đặt)"}.")
                                appendLine("• Micro giọng nói: ${if (micGranted) "Đã cấp quyền" else "Chưa cấp (có thể bật sau khi chạm Micro)"}.")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (step > 1) {
                OutlinedButton(
                    onClick = { step-- },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Quay lại")
                }
            }
            if (step < totalSteps) {
                OutlinedButton(
                    onClick = { step++ },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Bỏ qua bước")
                }
                Button(
                    onClick = {
                        when (step) {
                            2 -> onUpdateRobotNameAndWake(robotName.ifBlank { "Lạc Lạc" }, wakePhrase.ifBlank { "Lạc Lạc ơi" })
                            3 -> onUpdatePersonality(
                                config.personality.copy(
                                    robotPronoun = robotPronoun.ifBlank { "em" },
                                    userAddress = userAddress.ifBlank { "anh" },
                                    userName = userName.ifBlank { "Nguyễn Duy Hiếu" }
                                )
                            )
                            7 -> if (geminiKey.isNotBlank()) onSaveGeminiKey(geminiKey)
                        }
                        step++
                    },
                    modifier = Modifier.weight(1f).testTag("wizard_next_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                ) {
                    Text("Tiếp tục", fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = {
                        onUpdateRobotNameAndWake(robotName.ifBlank { "Lạc Lạc" }, wakePhrase.ifBlank { "Lạc Lạc ơi" })
                        onUpdatePersonality(
                            config.personality.copy(
                                robotPronoun = robotPronoun.ifBlank { "em" },
                                userAddress = userAddress.ifBlank { "anh" },
                                userName = userName.ifBlank { "Nguyễn Duy Hiếu" }
                            )
                        )
                        if (geminiKey.isNotBlank()) onSaveGeminiKey(geminiKey)
                        onFinish()
                    },
                    modifier = Modifier.weight(1f).testTag("wizard_finish_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = NeonMint, contentColor = palette.onAccent)
                ) {
                    Text("Bắt đầu với Lạc Lạc AI", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
