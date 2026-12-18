package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.DeviceTelemetry
import com.example.domain.model.RobotConfig
import com.example.domain.model.RobotFacePose
import com.example.domain.model.RobotMood
import com.example.ui.components.LivingRobotCanvas
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.AmoledBlack
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NeonMint
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CoverScreenModeView(
    config: RobotConfig,
    mood: RobotMood,
    pose: RobotFacePose,
    telemetry: DeviceTelemetry,
    isListening: Boolean,
    isSpeaking: Boolean,
    quickMenuOpen: Boolean,
    isPreviewExitVisible: Boolean,
    onTapFace: () -> Unit,
    onDoubleTapFace: () -> Unit,
    onLongPressFace: () -> Unit,
    onDismissQuickMenu: () -> Unit,
    onToggleSleep: () -> Unit,
    onStopVoice: () -> Unit,
    onExitPreview: () -> Unit
) {
    // Samsung Galaxy Z Flip 5 Flex Window (720x748) minimal clutter face-first canvas
    // Leaves bottom-right corner clear for the physical Flex Window dual-camera cutout
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
            .padding(bottom = 18.dp)
    ) {
        LivingRobotCanvas(
            mood = mood,
            pose = pose,
            customization = config.faceCustomization,
            robotName = config.wake.robotName,
            modifier = Modifier
                .fillMaxSize()
                .testTag("cover_living_face"),
            onTapFace = onTapFace,
            onDoubleTapFace = onDoubleTapFace,
            onLongPressFace = onLongPressFace
        )

        // Subtle status badges (icons only / short micro-label, respecting Z Flip 5 camera area)
        if (config.coverScreen.showStatusBadges) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when {
                    isListening -> CoverBadgeIcon(Icons.Default.Mic, ElectricCyan, "Đang nghe")
                    mood == RobotMood.THINKING -> CoverBadgeIcon(Icons.Default.Psychology, NeonMint, "Đang nghĩ")
                    isSpeaking -> CoverBadgeIcon(Icons.Default.GraphicEq, NeonMint, "Đang nói")
                }
                if (!telemetry.isNetworkConnected) {
                    CoverBadgeIcon(Icons.Default.CloudOff, AmberPulse, "Ngoại tuyến")
                }
                if (telemetry.batteryPercent <= 15 && !telemetry.isCharging) {
                    CoverBadgeIcon(Icons.Default.BatteryAlert, CoralAlert, "${telemetry.batteryPercent}%")
                }
            }
        }

        if (isPreviewExitVisible) {
            IconButton(
                onClick = onExitPreview,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(8.dp)
                    .testTag("exit_cover_preview_button")
            ) {
                Icon(Icons.Default.Close, contentDescription = "Thoát xem trước màn hình ngoài", tint = TextSecondary)
            }
        }

        if (quickMenuOpen) {
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(20.dp),
                shape = RoundedCornerShape(22.dp),
                color = ObsidianSurfaceHigh.copy(alpha = 0.94f)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(config.wake.robotName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                onToggleSleep()
                                onDismissQuickMenu()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = AmoledBlack)
                        ) {
                            Text(if (mood == RobotMood.SLEEPING) "Thức dậy" else "Ngủ")
                        }
                        Button(
                            onClick = {
                                onStopVoice()
                                onDismissQuickMenu()
                            }
                        ) {
                            Text("Dừng âm")
                        }
                    }
                    Button(onClick = onDismissQuickMenu) { Text("Đóng") }
                }
            }
        }
    }
}

@Composable
private fun CoverBadgeIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    label: String
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = Color(0xCC0C121E)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(14.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = tint)
        }
    }
}

@Composable
fun DeskRobotScreen(
    config: RobotConfig,
    mood: RobotMood,
    pose: RobotFacePose,
    telemetry: DeviceTelemetry,
    onTapFace: () -> Unit,
    onDoubleTapFace: () -> Unit,
    onToggleNight: () -> Unit,
    onExitDeskMode: () -> Unit
) {
    val view = LocalView.current
    DisposableEffect(config.deskMode.keepScreenOn) {
        view.keepScreenOn = config.deskMode.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    var clockText by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        while (isActive) {
            clockText = fmt.format(Date())
            delay(15_000L)
        }
    }

    val nightDim = when {
        config.deskMode.nightModeEnabled -> 0.45f
        config.deskMode.autoDimEnabled && mood == RobotMood.SLEEPING -> 0.55f
        else -> 1f
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
    ) {
        LivingRobotCanvas(
            mood = mood,
            pose = pose,
            customization = config.faceCustomization,
            robotName = config.wake.robotName,
            burnInShiftEnabled = config.deskMode.oledBurnInProtection,
            nightDimAlpha = nightDim,
            modifier = Modifier
                .fillMaxSize()
                .testTag("desk_living_face"),
            onTapFace = onTapFace,
            onDoubleTapFace = onDoubleTapFace
        )

        if (config.deskMode.showClock) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = clockText,
                    style = MaterialTheme.typography.displayLarge,
                    color = ElectricCyan.copy(alpha = 0.85f * nightDim)
                )
                Text(
                    text = "${config.wake.robotName} • Pin ${telemetry.batteryPercent}%${if (telemetry.isCharging) " ⚡" else ""}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary.copy(alpha = nightDim)
                )
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp, start = 16.dp, end = 16.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onToggleNight,
                modifier = Modifier.testTag("desk_toggle_night_button")
            ) {
                Icon(
                    imageVector = if (config.deskMode.nightModeEnabled) Icons.Default.WbSunny else Icons.Default.Bedtime,
                    contentDescription = "Chế độ ban đêm",
                    tint = TextSecondary
                )
            }
            Text(
                text = "Chạm mặt để nói • Nhấn đúp để ngủ",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary.copy(alpha = 0.7f)
            )
            IconButton(
                onClick = onExitDeskMode,
                modifier = Modifier.testTag("desk_exit_button")
            ) {
                Icon(Icons.Default.Close, contentDescription = "Thoát chế độ để bàn", tint = TextSecondary)
            }
        }
    }
}
