package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsVoice
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.AiBrainMode
import com.example.domain.model.DeviceTelemetry
import com.example.domain.model.LatencyStats
import com.example.domain.model.RobotConfig
import com.example.domain.model.RobotFacePose
import com.example.domain.model.RobotMood
import com.example.ui.components.LacLacBrandVariant
import com.example.ui.components.LacLacLogoMark
import com.example.ui.components.LivingRobotCanvas
import com.example.ui.components.StatusPill
import com.example.ui.components.VmcTopBar
import com.example.ui.navigation.VmcRoutes
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.AmoledBlack
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LacLacRadius
import com.example.ui.theme.LocalLacLacColors
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.NeonMint
import com.example.ui.theme.PlasmaViolet
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RobotHomeScreen(
    config: RobotConfig,
    mood: RobotMood,
    pose: RobotFacePose,
    telemetry: DeviceTelemetry,
    latencyStats: LatencyStats,
    isListening: Boolean,
    isSpeaking: Boolean,
    isAiBusy: Boolean,
    isCameraActive: Boolean,
    micLevel: Float,
    partialTranscript: String,
    isFullscreenPureFace: Boolean,
    onToggleFullscreenPureFace: (Boolean) -> Unit,
    onTapFace: () -> Unit,
    onDoubleTapFace: () -> Unit,
    onLongPressFace: () -> Unit,
    onToggleMic: () -> Unit,
    onStopVoice: () -> Unit,
    onSendQuickText: (String) -> Unit,
    onSendCameraImage: (Uri) -> Unit,
    onCameraModeChange: (Boolean) -> Unit,
    onPreviewCover: () -> Unit,
    onEnterDeskMode: () -> Unit,
    onNavigate: (String) -> Unit,
    unreadInsightCount: Int = 0,
    isHandsFreeActive: Boolean = false
) {
    val palette = LocalLacLacColors.current
    val reducedMotion = LocalReducedMotion.current

    var controlsVisible by remember { mutableStateOf(true) }
    var lastTouchAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showModeSheet by remember { mutableStateOf(false) }
    var showQuickTextDialog by remember { mutableStateOf(false) }
    var quickInput by remember { mutableStateOf("") }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        onCameraModeChange(false)
        if (uri != null) {
            onSendCameraImage(uri)
        }
    }

    val isActiveOperation = isListening || isSpeaking || isAiBusy || isHandsFreeActive || isCameraActive || showModeSheet || showQuickTextDialog
    LaunchedEffect(lastTouchAt, mood, isActiveOperation, isFullscreenPureFace) {
        if (isFullscreenPureFace) {
            controlsVisible = false
            return@LaunchedEffect
        }
        if (isActiveOperation) {
            controlsVisible = true
            return@LaunchedEffect
        }
        delay(6500L)
        if (!isActiveOperation && mood == RobotMood.IDLE) {
            controlsVisible = false
        }
    }

    val companionStateLabel = when {
        isCameraActive -> "Camera đang hoạt động"
        isListening -> if (isHandsFreeActive) "Đang nghe (tự động)" else "Đang lắng nghe"
        isAiBusy || mood == RobotMood.THINKING -> "Đang suy nghĩ"
        isSpeaking || mood == RobotMood.SPEAKING -> "Đang nói"
        isHandsFreeActive -> "Rảnh tay • Chờ anh nói"
        mood == RobotMood.SLEEPING -> "Đang ngủ"
        mood == RobotMood.WAKING -> "Đang kết nối"
        !telemetry.isNetworkConnected && config.ai.brainMode == AiBrainMode.ONLINE -> "Mất kết nối"
        else -> "Chạm 1 lần để nói liên tục"
    }
    val companionStateColor = when {
        isCameraActive -> AmberPulse
        isListening || isHandsFreeActive -> palette.accent
        isAiBusy -> PlasmaViolet
        isSpeaking -> NeonMint
        !telemetry.isNetworkConnected && config.ai.brainMode == AiBrainMode.ONLINE -> CoralAlert
        mood == RobotMood.SLEEPING -> palette.textSecondary
        else -> palette.success
    }

    val networkLabel = when {
        config.ai.brainMode == AiBrainMode.OFFLINE -> "Offline"
        telemetry.isNetworkConnected -> "Online"
        else -> "Mất kết nối"
    }
    val networkColor = when {
        config.ai.brainMode == AiBrainMode.OFFLINE -> AmberPulse
        telemetry.isNetworkConnected -> palette.success
        else -> CoralAlert
    }

    if (showQuickTextDialog) {
        AlertDialog(
            onDismissRequest = { showQuickTextDialog = false },
            containerColor = palette.surfaceElevated,
            title = { Text("Nhắn nhanh cho ${config.wake.robotName}", color = palette.textPrimary) },
            text = {
                OutlinedTextField(
                    value = quickInput,
                    onValueChange = { quickInput = it },
                    label = { Text("Nhập câu hỏi hoặc lệnh...") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val txt = quickInput.trim()
                        if (txt.isNotBlank()) {
                            onSendQuickText(txt)
                            quickInput = ""
                        }
                        showQuickTextDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                ) { Text("Gửi") }
            },
            dismissButton = {
                TextButton(onClick = { showQuickTextDialog = false }) { Text("Đóng") }
            }
        )
    }

    if (showModeSheet) {
        ModalBottomSheet(
            onDismissRequest = { showModeSheet = false },
            containerColor = palette.surfaceElevated
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Chuyển chế độ hiển thị & Studio", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                ModeActionRow(
                    icon = Icons.Default.Visibility,
                    title = if (isFullscreenPureFace) "Thoát chế độ toàn màn hình" else "Toàn màn hình chỉ có khuôn mặt",
                    subtitle = "Ẩn thanh điều hướng để tận hưởng đôi mắt Lạc Lạc",
                    onClick = {
                        showModeSheet = false
                        onToggleFullscreenPureFace(!isFullscreenPureFace)
                    }
                )
                ModeActionRow(
                    icon = Icons.Default.Flip,
                    title = "Màn hình ngoài Z Flip 5 (Flex Window)",
                    subtitle = "Xem trước giao diện gập 3.4 inch (720×748)",
                    onClick = {
                        showModeSheet = false
                        onPreviewCover()
                    }
                )
                ModeActionRow(
                    icon = Icons.Default.DesktopWindows,
                    title = "Chế độ Robot để bàn (Desk Mode)",
                    subtitle = "Đồng hồ tối giản + bảo vệ màn hình AMOLED",
                    onClick = {
                        showModeSheet = false
                        onEnterDeskMode()
                    }
                )
                ModeActionRow(
                    icon = Icons.Default.AutoAwesome,
                    title = "Eye Studio (30 kiểu mắt & Tùy chỉnh)",
                    subtitle = "Đổi mắt, màu sắc, tốc độ chớp & hiệu ứng",
                    onClick = {
                        showModeSheet = false
                        onNavigate(VmcRoutes.EYE_GALLERY)
                    }
                )
                ModeActionRow(
                    icon = Icons.Default.Psychology,
                    title = "Lac Lac Agent Core & Mika Runtime",
                    subtitle = "Briefing chủ động, Dự án, TaskCenter & Kỹ năng cá nhân",
                    onClick = {
                        showModeSheet = false
                        onNavigate(VmcRoutes.AGENT_HUB)
                    }
                )
                ModeActionRow(
                    icon = Icons.Default.Apps,
                    title = "Tất cả tiện ích & Công cụ",
                    subtitle = "Tài liệu RAG, Công cụ Android, Việc làm, Chẩn đoán",
                    onClick = {
                        showModeSheet = false
                        onNavigate(VmcRoutes.CONTROL_HUB)
                    }
                )
            }
        }
    }

    // Pure AMOLED companion centerpiece — zero clutter over the living eyes
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                lastTouchAt = System.currentTimeMillis()
                if (isFullscreenPureFace) {
                    onToggleFullscreenPureFace(false)
                    controlsVisible = true
                } else {
                    controlsVisible = !controlsVisible
                }
            }
    ) {
        // Fullscreen Living Robot Face
        LivingRobotCanvas(
            mood = mood,
            pose = pose,
            customization = config.faceCustomization,
            robotName = config.wake.robotName,
            modifier = Modifier
                .fillMaxSize()
                .testTag("home_living_robot_canvas"),
            onTapFace = {
                lastTouchAt = System.currentTimeMillis()
                controlsVisible = true
                if (isFullscreenPureFace) onToggleFullscreenPureFace(false)
                onTapFace()
            },
            onDoubleTapFace = {
                lastTouchAt = System.currentTimeMillis()
                onDoubleTapFace()
            },
            onLongPressFace = {
                lastTouchAt = System.currentTimeMillis()
                showModeSheet = true
                onLongPressFace()
            }
        )

        // Minimalist Top HUD (auto-hides smoothly on idle)
        AnimatedVisibility(
            visible = controlsVisible && !isFullscreenPureFace,
            enter = fadeIn(tween(if (reducedMotion) 0 else 220)),
            exit = fadeOut(tween(if (reducedMotion) 0 else 260)),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LacLacLogoMark(size = 30.dp, variant = LacLacBrandVariant.PRIMARY_DARK)
                    Column {
                        Text(
                            text = config.wake.robotName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFF5F7FA)
                        )
                        Text(
                            text = companionStateLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = companionStateColor
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        onClick = {
                            lastTouchAt = System.currentTimeMillis()
                            onNavigate(VmcRoutes.AGENT_HUB)
                        },
                        shape = RoundedCornerShape(LacLacRadius.pill),
                        color = if (unreadInsightCount > 0) palette.accent.copy(alpha = 0.2f) else Color(0xFF13161C),
                        border = BorderStroke(1.dp, if (unreadInsightCount > 0) palette.accent else Color(0xFF272A30)),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("home_agent_hub_badge")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                            Text(
                                text = if (unreadInsightCount > 0) "Agent ($unreadInsightCount)" else "Agent",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (unreadInsightCount > 0) palette.accent else Color(0xFFF5F7FA),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    StatusPill(
                        label = networkLabel,
                        color = networkColor,
                        leadingDot = true
                    )
                    IconButton(
                        onClick = {
                            lastTouchAt = System.currentTimeMillis()
                            onNavigate(VmcRoutes.SETTINGS_CENTER)
                        },
                        modifier = Modifier.testTag("home_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Cài đặt Lạc Lạc AI",
                            tint = Color(0xFFF5F7FA)
                        )
                    }
                }
            }
        }

        // Live Partial Transcript Bubble (only when listening/speaking)
        if (partialTranscript.isNotBlank()) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 112.dp, start = 24.dp, end = 24.dp),
                shape = RoundedCornerShape(LacLacRadius.lg),
                color = Color(0xE6191B20),
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.5f))
            ) {
                Text(
                    text = partialTranscript,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFF5F7FA),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }

        // Minimalist Bottom Interaction Dock (Voice, Text, Camera, Mode)
        AnimatedVisibility(
            visible = (controlsVisible && !isFullscreenPureFace) || isActiveOperation,
            enter = fadeIn(tween(if (reducedMotion) 0 else 200)),
            exit = fadeOut(tween(if (reducedMotion) 0 else 250)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Text Input Button
                    DockActionIconButton(
                        icon = Icons.Default.Keyboard,
                        label = "Nhập chữ",
                        onClick = {
                            lastTouchAt = System.currentTimeMillis()
                            showQuickTextDialog = true
                        },
                        testTag = "home_text_input_button"
                    )

                    // Centerpiece Voice Mic Orb with live audio wave ring
                    VoiceMicOrbButton(
                        isListening = isListening,
                        isSpeaking = isSpeaking,
                        isHandsFreeActive = isHandsFreeActive,
                        micLevel = micLevel,
                        accent = palette.accent,
                        reducedMotion = reducedMotion,
                        onClick = {
                            lastTouchAt = System.currentTimeMillis()
                            if (isSpeaking && !config.voice.allowBargeIn) onStopVoice() else onToggleMic()
                        }
                    )

                    // Camera / Visual Input Button
                    DockActionIconButton(
                        icon = Icons.Default.CameraAlt,
                        label = "Camera",
                        active = isCameraActive,
                        onClick = {
                            lastTouchAt = System.currentTimeMillis()
                            onCameraModeChange(true)
                            imagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        testTag = "home_camera_button"
                    )

                    // Mode Switch Button
                    DockActionIconButton(
                        icon = Icons.Default.Tune,
                        label = "Chế độ",
                        onClick = {
                            lastTouchAt = System.currentTimeMillis()
                            showModeSheet = true
                        },
                        testTag = "home_mode_switch_button"
                    )
                }
                Text(
                    text = if (isHandsFreeActive) {
                        "Rảnh tay đang bật: sau lượt đầu tiên Lạc Lạc tự nghe & trả lời liên tục (chạm micro để dừng)"
                    } else {
                        "Chạm 1 lần vào mặt hoặc micro để trò chuyện rảnh tay liên tục"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isHandsFreeActive) NeonMint else Color(0xFF9298A3)
                )
            }
        }
    }
}

@Composable
private fun VoiceMicOrbButton(
    isListening: Boolean,
    isSpeaking: Boolean,
    isHandsFreeActive: Boolean,
    micLevel: Float,
    accent: Color,
    reducedMotion: Boolean,
    onClick: () -> Unit
) {
    val pulseScale = if ((isListening || isHandsFreeActive) && !reducedMotion) {
        val inf = rememberInfiniteTransition(label = "micPulse")
        val breath by inf.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.14f,
            animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
            label = "micScale"
        )
        breath + (micLevel * 0.12f)
    } else 1.0f

    val orbColor = when {
        isSpeaking -> AmberPulse
        isListening -> NeonMint
        isHandsFreeActive -> NeonMint.copy(alpha = 0.85f)
        else -> accent
    }

    Box(contentAlignment = Alignment.Center) {
        if (isListening || isSpeaking || isHandsFreeActive) {
            Box(
                modifier = Modifier
                    .size(74.dp)
                    .scale(pulseScale)
                    .clip(CircleShape)
                    .background(orbColor.copy(alpha = 0.22f))
            )
        }
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = orbColor,
            shadowElevation = 6.dp,
            modifier = Modifier
                .size(62.dp)
                .testTag("home_voice_action_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = when {
                        isSpeaking -> Icons.Default.Stop
                        isListening || isHandsFreeActive -> Icons.Default.GraphicEq
                        else -> Icons.Default.Mic
                    },
                    contentDescription = when {
                        isSpeaking -> "Ngắt giọng nói"
                        isListening || isHandsFreeActive -> "Đang trò chuyện rảnh tay (chạm để dừng)"
                        else -> "Trò chuyện rảnh tay bằng giọng nói"
                    },
                    tint = AmoledBlack,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

@Composable
private fun DockActionIconButton(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    testTag: String = "",
    onClick: () -> Unit
) {
    val palette = LocalLacLacColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = if (active) palette.accent.copy(alpha = 0.2f) else Color(0xFF13161C),
            border = BorderStroke(1.dp, if (active) palette.accent else Color(0xFF272A30)),
            modifier = Modifier
                .size(48.dp)
                .let { if (testTag.isNotBlank()) it.testTag(testTag) else it }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (active) palette.accent else Color(0xFFF5F7FA),
                    modifier = Modifier.size(21.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF9298A3),
            maxLines = 1
        )
    }
}

@Composable
private fun ModeActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val palette = LocalLacLacColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(LacLacRadius.md),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.divider),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = palette.accent.copy(alpha = 0.14f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            }
        }
    }
}

private data class HubTile(
    val number: Int,
    val title: String,
    val subtitle: String,
    val route: String,
    val icon: ImageVector,
    val accent: Color
)

@Composable
fun ControlHubScreen(
    onBack: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val palette = LocalLacLacColors.current
    val tiles = listOf(
        HubTile(1, "Lạc Lạc", "Khuôn mặt bạn đồng hành", VmcRoutes.ROBOT_HOME, Icons.Default.Face, palette.accent),
        HubTile(2, "Trò chuyện", "Hội thoại văn bản & giọng nói", VmcRoutes.CONVERSATION, Icons.Default.Chat, NeonMint),
        HubTile(3, "Eye Studio", "30 kiểu mắt & tùy chỉnh sâu", VmcRoutes.EYE_GALLERY, Icons.Default.AutoAwesome, PlasmaViolet),
        HubTile(4, "Thư viện giao diện", "30 kiểu mắt & bộ sưu tập", VmcRoutes.THEME_LIBRARY, Icons.Default.Palette, palette.accent),
        HubTile(5, "Personality Studio", "10 phong cách & xem trước", VmcRoutes.PERSONALITY, Icons.Default.Psychology, NeonMint),
        HubTile(6, "Tên & Đánh thức", "Lạc Lạc ơi, chạm & nền", VmcRoutes.WAKE_SETTINGS, Icons.Default.Mic, palette.accent),
        HubTile(7, "Voice Studio", "Giọng TTS thật & kiểm âm", VmcRoutes.VOICE_SETTINGS, Icons.Default.SettingsVoice, NeonMint),
        HubTile(8, "Bộ não AI Hybrid", "Auto, Gemini, OpenAI", VmcRoutes.AI_BRAIN, Icons.Default.Memory, PlasmaViolet),
        HubTile(9, "Dual Local Engine 4.0", "Gemma 4 E2B & Qwen3.5-4B", VmcRoutes.MODEL_MANAGER, Icons.Default.Download, palette.accent),
        HubTile(10, "Memory Center", "Ký ức cá nhân & lịch sử", VmcRoutes.MEMORY, Icons.Default.Bookmark, NeonMint),
        HubTile(11, "Kho tài liệu RAG", "TXT, MD, PDF, DOCX", VmcRoutes.DOCUMENTS, Icons.Default.Description, AmberPulse),
        HubTile(12, "Công cụ Android", "17 công cụ cấp quyền", VmcRoutes.TOOLS, Icons.Default.Build, palette.accent),
        HubTile(13, "Quản lý công việc", "Việc làm & lời nhắc", VmcRoutes.TASKS, Icons.Default.CheckCircle, EmeraldSuccess),
        HubTile(14, "Màn hình ngoài", "Z Flip 5 Flex Window", VmcRoutes.COVER_MODE_SETTINGS, Icons.Default.Flip, palette.accent),
        HubTile(15, "Robot để bàn", "AMOLED & chống lưu ảnh", VmcRoutes.DESK_MODE_SETTINGS, Icons.Default.DesktopWindows, NeonMint),
        HubTile(16, "Privacy Center", "Quyền, dữ liệu & riêng tư", VmcRoutes.PRIVACY_CENTER, Icons.Default.Security, AmberPulse),
        HubTile(17, "Hiệu năng & Pin", "FPS, nhiệt độ, cảm biến", VmcRoutes.PERFORMANCE_BATTERY, Icons.Default.BatteryChargingFull, EmeraldSuccess),
        HubTile(18, "Sao lưu & Khôi phục", "Xuất/nhập JSON an toàn", VmcRoutes.BACKUP_RESTORE, Icons.Default.Backup, palette.accent),
        HubTile(19, "Nhật ký & Chẩn đoán", "Telemetry & xuất báo cáo", VmcRoutes.DIAGNOSTICS_LOGS, Icons.Default.Terminal, PlasmaViolet),
        HubTile(20, "Giới thiệu & Pháp lý", "© 2026 Nguyễn Duy Hiếu", VmcRoutes.ABOUT_APP, Icons.Default.Info, palette.accent),
        HubTile(21, "Lac Lac Agent Core", "Briefing, Dự án & Mika TaskCenter", VmcRoutes.AGENT_HUB, Icons.Default.AutoAwesome, NeonMint)
    )

    Scaffold(
        containerColor = palette.background,
        topBar = {
            VmcTopBar(
                title = "Tất cả tiện ích",
                subtitle = "21 phân hệ chức năng Lạc Lạc AI",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 156.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(tiles, key = { it.route }) { tile ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(tile.route) }
                        .testTag("hub_tile_${tile.route}"),
                    shape = RoundedCornerShape(LacLacRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = palette.surface),
                    border = BorderStroke(1.dp, palette.divider)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = tile.accent.copy(alpha = 0.14f),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(tile.icon, contentDescription = null, tint = tile.accent, modifier = Modifier.size(19.dp))
                                }
                            }
                            Text(
                                text = "%02d".format(tile.number),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary
                            )
                        }
                        Text(
                            tile.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            tile.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
