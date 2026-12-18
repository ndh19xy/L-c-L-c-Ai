package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.ai.localengine.CrashRecoveryState
import com.example.data.local.SystemLogEntity
import com.example.domain.model.CoverScreenConfig
import com.example.domain.model.DeskModeConfig
import com.example.domain.model.DeviceTelemetry
import com.example.domain.model.LatencyStats
import com.example.domain.model.PerformanceProfile
import com.example.domain.model.RobotConfig
import com.example.domain.model.SensorConfig
import com.example.ui.components.LacLacBrandVariant
import com.example.ui.components.LacLacHorizontalLogo
import com.example.ui.components.ObsidianCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SettingToggleRow
import com.example.ui.components.StatusPill
import com.example.ui.components.VmcTopBar
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LacLacRadius
import com.example.ui.theme.LocalLacLacColors
import com.example.ui.theme.NeonMint

// Screen 14: Cover Screen Mode Settings (Z Flip 5 Flex Window)
@Composable
fun CoverModeSettingsScreen(
    cover: CoverScreenConfig,
    telemetry: DeviceTelemetry,
    onUpdateCover: (CoverScreenConfig) -> Unit,
    onLaunchPreview: () -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalLacLacColors.current
    Scaffold(
        containerColor = palette.background,
        topBar = {
            VmcTopBar(
                title = "Chế độ màn hình ngoài",
                subtitle = "Tối ưu cho Flex Window 3.4\" (720×748)",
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
                ObsidianCard(highlightColor = palette.accent) {
                    SectionHeader("Trạng thái gập & Cửa sổ hiện tại", Icons.Default.Flip)
                    Text(
                        text = "Kích thước cửa sổ: ${telemetry.screenWidthDp}×${telemetry.screenHeightDp} dp • Compact Cover: ${if (telemetry.isFoldedOrCompactCover) "Đang bật" else "Màn hình chính"} • Tabletop Half-Open: ${if (telemetry.isTabletopHalfOpen) "Có" else "Không"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    Button(
                        onClick = onLaunchPreview,
                        modifier = Modifier.fillMaxWidth().testTag("launch_cover_preview_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                    ) {
                        Text("Xem trước Chế độ Màn hình ngoài", fontWeight = FontWeight.Bold)
                    }
                }
            }

            item {
                ObsidianCard {
                    SettingToggleRow(
                        title = "Tự nhận diện màn hình ngoài",
                        description = "Chuyển giao diện khuôn mặt toàn màn hình khi chạy trên Flex Window (~720×748)",
                        checked = cover.autoDetectFold,
                        onCheckedChange = { onUpdateCover(cover.copy(autoDetectFold = it)) }
                    )
                    SettingToggleRow(
                        title = "Chế độ toàn màn hình (Immersive)",
                        description = "Ẩn thanh điều hướng khi gập để tối đa không gian cho đôi mắt",
                        checked = cover.immersiveMode,
                        onCheckedChange = { onUpdateCover(cover.copy(immersiveMode = it)) }
                    )
                    SettingToggleRow(
                        title = "Ẩn hội thoại chữ khi gập",
                        description = "Ưu tiên khuôn mặt sống động và cảm xúc thay vì khung chat",
                        checked = cover.hideChatTextOnCover,
                        onCheckedChange = { onUpdateCover(cover.copy(hideChatTextOnCover = it)) }
                    )
                    SettingToggleRow(
                        title = "Hiện biểu tượng trạng thái nhỏ",
                        description = "Hiển thị icon micro, đang nghĩ, mất mạng hoặc pin yếu ở góc trên",
                        checked = cover.showStatusBadges,
                        onCheckedChange = { onUpdateCover(cover.copy(showStatusBadges = it)) }
                    )
                }
            }

            item {
                ObsidianCard {
                    SectionHeader("Hướng dẫn tương thích Galaxy Z Flip 5")
                    Text(
                        text = "• Trên One UI chính thức: Cài Good Lock → MultiStar → I ♥ Galaxy Foldable → Launcher Widget và thêm Lạc Lạc AI để mở trực tiếp trên Flex Window.\n" +
                            "• Khi mở điện thoại: MainActivity giữ nguyên tiến trình & trạng thái AI (configChanges) để không mất phiên hội thoại.\n" +
                            "• Hoạt động chuẩn qua Jetpack WindowManager & Android Display.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }
        }
    }
}

// Screen 15: Desk Robot Mode Settings
@Composable
fun DeskModeSettingsScreen(
    desk: DeskModeConfig,
    onUpdateDesk: (DeskModeConfig) -> Unit,
    onLaunchDeskMode: () -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalLacLacColors.current
    Scaffold(
        containerColor = palette.background,
        topBar = {
            VmcTopBar(
                title = "Chế độ Robot để bàn",
                subtitle = "Chống lưu ảnh OLED & Tự động giảm sáng",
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
                ObsidianCard(highlightColor = NeonMint) {
                    SectionHeader("Khởi chạy Desk Robot Mode", Icons.Default.DesktopWindows, NeonMint)
                    Text(
                        text = "Phù hợp khi đặt Z Flip 5 dạng chữ L (Tabletop) trên bàn làm việc hoặc đế sạc. Mặc định không giữ màn hình sáng liên tục để bảo vệ pin và tấm nền AMOLED.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    Button(
                        onClick = onLaunchDeskMode,
                        modifier = Modifier.fillMaxWidth().testTag("launch_desk_mode_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = NeonMint, contentColor = palette.onAccent)
                    ) {
                        Text("Bật Chế độ Robot Để Bàn", fontWeight = FontWeight.Bold)
                    }
                }
            }

            item {
                ObsidianCard {
                    SettingToggleRow(
                        title = "Giữ màn hình luôn bật (Keep Screen On)",
                        description = "Chỉ nên bật khi đang cắm sạc hoặc dùng trong khung giờ ngắn",
                        checked = desk.keepScreenOn,
                        onCheckedChange = { onUpdateDesk(desk.copy(keepScreenOn = it)) }
                    )
                    SettingToggleRow(
                        title = "Chống lưu ảnh AMOLED (Pixel Shift)",
                        description = "Dịch chuyển nhẹ vị trí khuôn mặt theo quỹ đạo chậm",
                        checked = desk.oledBurnInProtection,
                        onCheckedChange = { onUpdateDesk(desk.copy(oledBurnInProtection = it)) }
                    )
                    SettingToggleRow(
                        title = "Hiển thị đồng hồ tối giản",
                        description = "Hiện giờ và phần trăm pin phía trên khuôn mặt robot",
                        checked = desk.showClock,
                        onCheckedChange = { onUpdateDesk(desk.copy(showClock = it)) }
                    )
                    SettingToggleRow(
                        title = "Tự giảm sáng khi ngủ",
                        description = "Hạ độ sáng khuôn mặt xuống 55% khi robot chuyển sang SLEEPING",
                        checked = desk.autoDimEnabled,
                        onCheckedChange = { onUpdateDesk(desk.copy(autoDimEnabled = it)) }
                    )
                    SettingToggleRow(
                        title = "Chế độ ban đêm dịu mắt",
                        description = "Giảm độ chói xuống 45% vào buổi tối",
                        checked = desk.nightModeEnabled,
                        onCheckedChange = { onUpdateDesk(desk.copy(nightModeEnabled = it)) }
                    )
                    SettingToggleRow(
                        title = "Chỉ gợi ý khi đang sạc",
                        description = "Ưu tiên chế độ để bàn khi thiết bị kết nối nguồn điện",
                        checked = desk.onlyWhenCharging,
                        onCheckedChange = { onUpdateDesk(desk.copy(onlyWhenCharging = it)) }
                    )
                }
            }
        }
    }
}

// Screen 16: Permissions Manager
@Composable
fun PermissionsScreen(onBack: () -> Unit) {
    val palette = LocalLacLacColors.current
    val context = LocalContext.current
    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var notifGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else true
        )
    }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { micGranted = it }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifGranted = it }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            VmcTopBar(
                title = "Quản lý quyền & Riêng tư",
                subtitle = "Tuân thủ nguyên tắc tối thiểu quyền Android",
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
                    SectionHeader("Quyền Runtime cần thiết", Icons.Default.Security)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Micro (RECORD_AUDIO)", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                            Text("Dùng để nghe lệnh thoại và kiểm tra câu đánh thức", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        }
                        if (micGranted) {
                            StatusPill("Đã cấp", EmeraldSuccess)
                        } else {
                            Button(
                                onClick = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                modifier = Modifier.testTag("grant_mic_button")
                            ) { Text("Cấp quyền") }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Thông báo (POST_NOTIFICATIONS)", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                            Text("Hiển thị lời nhắc WorkManager và trạng thái micro nền", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        }
                        if (notifGranted) {
                            StatusPill("Đã cấp", EmeraldSuccess)
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            Button(
                                onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                modifier = Modifier.testTag("grant_notif_button")
                            ) { Text("Cấp quyền") }
                        }
                    }
                }
            }

            item {
                ObsidianCard(highlightColor = NeonMint) {
                    SectionHeader("Các tác vụ không cần quyền nhạy cảm")
                    Text(
                        text = "• Chọn ảnh: Dùng Android Photo Picker (không cần quyền bộ nhớ).\n" +
                            "• Nhập tài liệu & mô hình: Dùng Storage Access Framework (chỉ đọc tệp bạn chọn).\n" +
                            "• Gọi điện & Nhắn tin: Mở Dialer / SMS để bạn tự bấm gửi.\n" +
                            "• Tuân thủ Google Play Creator Program và bảo vệ quyền riêng tư tuyệt đối.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                            }
                            context.startActivity(intent)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Mở Cài đặt ứng dụng Android")
                    }
                }
            }
        }
    }
}

// Screen 17: Performance, Battery & Physical Sensors
@Composable
fun PerformanceBatteryScreen(
    profile: PerformanceProfile,
    sensors: SensorConfig,
    telemetry: DeviceTelemetry,
    onUpdateProfile: (PerformanceProfile) -> Unit,
    onUpdateSensors: (SensorConfig) -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalLacLacColors.current
    Scaffold(
        containerColor = palette.background,
        topBar = {
            VmcTopBar(
                title = "Hiệu năng, Pin & Cảm biến",
                subtitle = "Tối ưu cho Snapdragon 8 Gen 2 trên Z Flip 5",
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
                    SectionHeader("Thông số phần cứng thực tế", Icons.Default.BatteryChargingFull)
                    Text("Pin: ${telemetry.batteryPercent}% (${if (telemetry.isCharging) "Đang sạc" else "Dùng pin"})", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                    Text("Trạng thái nhiệt Android: ${telemetry.thermalLabelVi}", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                    Text("RAM khả dụng: ${telemetry.availableRamMb} MB / ${telemetry.totalRamMb} MB", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                    Text("Bộ nhớ trống: ${"%.2f".format(telemetry.freeStorageGb)} GB", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                }
            }

            item {
                ObsidianCard {
                    SectionHeader("Cấu hình FPS & Mức tiêu thụ")
                    PerformanceProfile.entries.forEach { p ->
                        val sel = profile == p
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onUpdateProfile(p) },
                            shape = RoundedCornerShape(LacLacRadius.md),
                            color = if (sel) palette.accent.copy(alpha = 0.16f) else palette.background,
                            border = BorderStroke(1.dp, if (sel) palette.accent else palette.divider)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(p.labelVi, style = MaterialTheme.typography.titleSmall, color = if (sel) palette.accent else palette.textPrimary)
                                Text("Idle ${p.idleFps} FPS • Active ${p.activeFps} FPS (tự giảm khi máy nóng)", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            }
                        }
                    }
                }
            }

            item {
                ObsidianCard {
                    SectionHeader("Tương tác cảm biến vật lý")
                    SettingToggleRow(
                        title = "Lắc nhẹ để ngạc nhiên",
                        description = "Cảm biến gia tốc phát hiện lắc điện thoại và đổi biểu cảm",
                        checked = sensors.shakeToSurprise,
                        onCheckedChange = { onUpdateSensors(sensors.copy(shakeToSurprise = it)) }
                    )
                    SettingToggleRow(
                        title = "Mắt liếc theo độ nghiêng",
                        description = "Đồng tử chuyển động nhẹ theo góc nghiêng của Z Flip 5",
                        checked = sensors.tiltEyeTracking,
                        onCheckedChange = { onUpdateSensors(sensors.copy(tiltEyeTracking = it)) }
                    )
                    SettingToggleRow(
                        title = "Phản ứng khi cắm sạc",
                        description = "Robot biểu hiện vui vẻ khi bạn kết nối bộ sạc",
                        checked = sensors.reactToCharging,
                        onCheckedChange = { onUpdateSensors(sensors.copy(reactToCharging = it)) }
                    )
                    SettingToggleRow(
                        title = "Biểu hiện mệt mỏi khi pin yếu",
                        description = "Cảnh báo bằng biểu cảm khi pin xuống dưới 15%",
                        checked = sensors.reactToLowBattery,
                        onCheckedChange = { onUpdateSensors(sensors.copy(reactToLowBattery = it)) }
                    )
                }
            }
        }
    }
}

// Screen 18: Backup & Restore (With Safe 2-Step Confirmation on Wipe)
@Composable
fun BackupRestoreScreen(
    onExportBackup: (Uri) -> Unit,
    onImportBackup: (Uri) -> Unit,
    onWipeAllData: () -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalLacLacColors.current
    var showWipeDialog by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) onExportBackup(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportBackup(uri)
    }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            VmcTopBar(
                title = "Sao lưu & Khôi phục",
                subtitle = "Dữ liệu cục bộ không kèm API key",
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
                    SectionHeader("Sao lưu & Nhập JSON", Icons.Default.Backup)
                    Text(
                        text = "Tệp sao lưu bao gồm toàn bộ ký ức dài hạn, công việc, tính cách và giao diện mắt. Tất cả API key được loại bỏ hoàn toàn để đảm bảo an toàn khi chia sẻ tệp.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    Button(
                        onClick = { exportLauncher.launch("lac_lac_ai_backup.json") },
                        modifier = Modifier.fillMaxWidth().testTag("export_backup_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                    ) {
                        Text("Xuất tệp sao lưu JSON")
                    }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json")) },
                        modifier = Modifier.fillMaxWidth().testTag("import_backup_button")
                    ) {
                        Text("Khôi phục từ tệp sao lưu")
                    }
                }
            }

            item {
                ObsidianCard(highlightColor = CoralAlert) {
                    SectionHeader("Xóa toàn bộ dữ liệu cá nhân", Icons.Default.DeleteForever, CoralAlert)
                    Text(
                        text = "Xóa vĩnh viễn lịch sử trò chuyện, bộ nhớ dài hạn, tài liệu RAG, công việc, nhật ký và mọi API key đã mã hóa trên máy.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    Button(
                        onClick = { showWipeDialog = true },
                        modifier = Modifier.fillMaxWidth().testTag("wipe_all_data_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = CoralAlert, contentColor = Color.White)
                    ) {
                        Text("Xóa toàn bộ dữ liệu cá nhân")
                    }
                }
            }
        }
    }

    if (showWipeDialog) {
        AlertDialog(
            onDismissRequest = { showWipeDialog = false },
            containerColor = palette.surfaceElevated,
            title = { Text("Xác nhận xóa toàn bộ dữ liệu?", color = CoralAlert) },
            text = {
                Text(
                    "Toàn bộ lịch sử, bộ nhớ, tài liệu RAG và API key sẽ bị xóa khỏi thiết bị. Bạn chắc chắn muốn tiếp tục?",
                    color = palette.textPrimary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showWipeDialog = false
                        onWipeAllData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralAlert, contentColor = Color.White)
                ) {
                    Text("Xóa vĩnh viễn")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showWipeDialog = false }) {
                    Text("Hủy")
                }
            }
        )
    }
}

// Screen 19: Diagnostics & System Logs (Developer Diagnostics Mode)
@Composable
fun DiagnosticsLogsScreen(
    config: RobotConfig,
    telemetry: DeviceTelemetry,
    latencyStats: LatencyStats,
    hardwareAudioEffects: String,
    isFgsRunning: Boolean,
    logs: List<SystemLogEntity>,
    crashState: CrashRecoveryState = CrashRecoveryState(),
    onClearCrashHistory: () -> Unit = {},
    onExportReportText: () -> String,
    onClearLogs: () -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalLacLacColors.current
    val context = LocalContext.current

    Scaffold(
        containerColor = palette.background,
        topBar = {
            VmcTopBar(
                title = "Nhật ký & Chẩn đoán",
                subtitle = "Developer Diagnostics Mode",
                onBack = onBack,
                actions = {
                    OutlinedButton(
                        onClick = {
                            val report = onExportReportText()
                            runCatching {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Báo cáo chẩn đoán Lạc Lạc AI")
                                    putExtra(Intent.EXTRA_TEXT, report)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Xuất báo cáo chẩn đoán"))
                            }
                        },
                        modifier = Modifier.testTag("export_diagnostics_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Text(" Xuất")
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (crashState.safeModeEnabled || crashState.lastCrashSource.isNotBlank()) {
                item {
                    ObsidianCard(highlightColor = CoralAlert) {
                        SectionHeader("Safe Mode & Crash Sentinel", Icons.Default.Security, CoralAlert)
                        Text(
                            text = "Safe Mode: ${if (crashState.safeModeEnabled) "Đang bật" else "Tắt"} • Số crash: ${crashState.startupCrashCount} • Nguồn: ${crashState.lastCrashSource.ifBlank { "N/A" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textPrimary
                        )
                        if (crashState.lastCrashSummary.isNotBlank()) {
                            Text(
                                text = crashState.lastCrashSummary.take(260),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary
                            )
                        }
                        OutlinedButton(onClick = onClearCrashHistory, modifier = Modifier.fillMaxWidth()) {
                            Text("Xóa dấu vết crash & tắt Safe Mode")
                        }
                    }
                }
            }

            item {
                ObsidianCard {
                    SectionHeader("Thông số hệ thống & Độ trễ", Icons.Default.Terminal)
                    val rows = listOf(
                        "Thiết bị / OS" to "${telemetry.deviceModel} • ${telemetry.androidVersion}",
                        "RAM trống / Tổng" to "${telemetry.availableRamMb} MB / ${telemetry.totalRamMb} MB",
                        "Bộ nhớ trống" to "${"%.2f".format(telemetry.freeStorageGb)} GB",
                        "Nhiệt độ / Pin" to "${telemetry.thermalLabelVi} • ${telemetry.batteryPercent}%",
                        "Trạng thái AI" to "${config.ai.brainMode.labelVi} (${latencyStats.activeEngineName})",
                        "Tốc độ sinh token" to "${"%.1f".format(latencyStats.lastTokensPerSec)} tok/s",
                        "Độ trễ STT / AI / TTS" to "${latencyStats.sttLatencyMs}ms / ${latencyStats.aiLatencyMs}ms / ${latencyStats.ttsLatencyMs}ms",
                        "Micro DSP & Dịch vụ nền" to "$hardwareAudioEffects • FGS: ${if (isFgsRunning) "Đang chạy" else "Tắt"}",
                        "Màn hình ngoài / Tabletop" to "Cover: ${telemetry.isFoldedOrCompactCover} • Tabletop: ${telemetry.isTabletopHalfOpen}"
                    )
                    rows.forEach { (k, v) ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(k, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            Text(v, style = MaterialTheme.typography.labelSmall, color = palette.accent)
                        }
                    }
                    OutlinedButton(onClick = onClearLogs, modifier = Modifier.fillMaxWidth()) {
                        Text("Xóa nhật ký lỗi & công cụ")
                    }
                }
            }

            items(logs, key = { it.id }) { log ->
                ObsidianCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        StatusPill(log.level, if (log.level == "ERROR") CoralAlert else NeonMint)
                        Text(log.category, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    }
                    Text(log.message, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                }
            }
        }
    }
}

// Screen 20: About App, Privacy Policy, Terms & Open Source Licenses
@Composable
fun AboutAppScreen(
    onOpenPrivacyCenter: () -> Unit = {},
    onReopenSetupWizard: () -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalLacLacColors.current
    Scaffold(
        containerColor = palette.background,
        topBar = {
            VmcTopBar(
                title = "Giới thiệu & Pháp lý",
                subtitle = "Your Personal AI Companion",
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
                ObsidianCard(highlightColor = palette.accent) {
                    LacLacHorizontalLogo()
                    Text("Người bạn AI của riêng anh • Your Personal AI Companion", style = MaterialTheme.typography.titleSmall, color = palette.accent)
                    Text("Phiên bản: 1.0.0 Personal Edition — Thiết kế riêng cho Nguyễn Duy Hiếu", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                    Text("Tối ưu cho Samsung Galaxy Z Flip 5 • Mở khóa sẵn 100% kiểu mắt, giọng nói, tính cách & tùy chỉnh cục bộ", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    Text("© 2026 Nguyễn Duy Hiếu", style = MaterialTheme.typography.bodyMedium, color = NeonMint, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenPrivacyCenter, modifier = Modifier.weight(1f)) {
                            Text("Privacy Center")
                        }
                        OutlinedButton(
                            onClick = onReopenSetupWizard,
                            modifier = Modifier.weight(1f).testTag("reopen_wizard_button")
                        ) {
                            Text("Onboarding")
                        }
                    }
                }
            }

            item {
                ObsidianCard {
                    SectionHeader("Quyền riêng tư & Kiến trúc cá nhân", Icons.Default.Policy)
                    Text(
                        text = "• Mở khóa toàn bộ tài nguyên miễn phí trên máy: 30 kiểu mắt, hiệu ứng chuyển động, 10 tính cách và Voice Studio không giới hạn.\n" +
                            "• Không cần đăng ký tài khoản, không thuê bao, không quảng cáo và không sử dụng máy chủ trung gian riêng.\n" +
                            "• Hỗ trợ linh hoạt Auto, Online (dùng API Key cá nhân tuân thủ hạn mức thực tế của nhà cung cấp AI) và Offline hoàn toàn trên thiết bị.\n" +
                            "• API key được mã hóa bằng Android Keystore AES-256-GCM; dữ liệu hội thoại, ký ức và tài liệu RAG lưu trực tiếp trên điện thoại.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }

            item {
                ObsidianCard {
                    SectionHeader("Điều khoản & Giấy phép mã nguồn mở", Icons.Default.Gavel)
                    Text(
                        text = "• Điều khoản sử dụng: Bạn hoàn toàn chịu trách nhiệm đối với nội dung hỏi AI và khóa API cá nhân đã nhập.\n" +
                            "• Thành phần kiến trúc tham chiếu: Mika (https://github.com/wangzan101/Mika, commit 0c6ab019e5c02dfcb14b6f7b98f12f795998eb06, Apache License 2.0).\n" +
                            "• Động cơ AI Offline 4.0: Google LiteRT-LM Android SDK 0.21.0 (Apache 2.0), Gemma 4 E2B (Gemma Terms of Use), Qwen3.5-4B (Apache 2.0), llama.cpp & net.ladenthin:llama-android / llama-android-opencl 6.0.0 (MIT).\n" +
                            "• Mã nguồn mở nền tảng: Kotlin & Coroutines (Apache 2.0), Jetpack Compose & Material 3 (Apache 2.0), AndroidX Room / WorkManager / WindowManager / Security Crypto (Apache 2.0), OkHttp (Apache 2.0), Google Fonts Be Vietnam Pro / Inter / JetBrains Mono (SIL OFL 1.1).",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }
        }
    }
}
