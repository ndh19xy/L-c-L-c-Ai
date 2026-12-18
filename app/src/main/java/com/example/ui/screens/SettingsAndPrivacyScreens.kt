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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SettingsVoice
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.domain.model.AppearanceThemeConfig
import com.example.domain.model.DeviceTelemetry
import com.example.domain.model.PrivacyConfig
import com.example.domain.model.RobotConfig
import com.example.ui.components.LacLacBrandVariant
import com.example.ui.components.LacLacHorizontalLogo
import com.example.ui.components.ObsidianCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SettingToggleRow
import com.example.ui.components.StatusPill
import com.example.ui.components.VmcTopBar
import com.example.ui.navigation.VmcRoutes
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LacLacAccentCatalog
import com.example.ui.theme.LacLacRadius
import com.example.ui.theme.LocalLacLacColors

private data class SettingsCategoryItem(
    val title: String,
    val subtitle: String,
    val group: String,
    val icon: ImageVector,
    val route: String
)

// Tab 5: Cá nhân & Trung tâm Cài đặt (19 nhóm phân loại tìm kiếm được)
@Composable
fun SettingsCenterScreen(
    config: RobotConfig,
    telemetry: DeviceTelemetry,
    isFgsRunning: Boolean,
    onUpdateAppTheme: (AppearanceThemeConfig) -> Unit,
    onNavigate: (String) -> Unit,
    onReopenSetupWizard: () -> Unit
) {
    val palette = LocalLacLacColors.current
    var searchQuery by remember { mutableStateOf("") }

    val settingItems = remember(config, telemetry, isFgsRunning) {
        listOf(
            SettingsCategoryItem(
                title = "Thư viện giao diện",
                subtitle = "Mở khóa sẵn 30 kiểu mắt, âm thanh & tính cách",
                group = "Cá nhân hóa Robot",
                icon = Icons.Default.Palette,
                route = VmcRoutes.THEME_LIBRARY
            ),
            SettingsCategoryItem(
                title = "Eye Studio (30 kiểu mắt)",
                subtitle = "Đang dùng: ${com.example.domain.model.EyeThemeCatalog.findById(config.faceCustomization.themeId).nameVi}",
                group = "Cá nhân hóa Robot",
                icon = Icons.Default.AutoAwesome,
                route = VmcRoutes.EYE_GALLERY
            ),
            SettingsCategoryItem(
                title = "Tùy chỉnh chi tiết khuôn mặt",
                subtitle = "Màu mắt trái/phải, đồng tử, hướng nhìn, chớp mắt & lưu theme riêng",
                group = "Cá nhân hóa Robot",
                icon = Icons.Default.Palette,
                route = VmcRoutes.APPEARANCE_EDITOR
            ),
            SettingsCategoryItem(
                title = "Voice Studio (TTS & STT)",
                subtitle = "Giọng thật trên thiết bị, tốc độ, cao độ, Barge-in",
                group = "Cá nhân hóa Robot",
                icon = Icons.Default.SettingsVoice,
                route = VmcRoutes.VOICE_SETTINGS
            ),
            SettingsCategoryItem(
                title = "Personality Studio (10 tính cách)",
                subtitle = "Xưng ${config.personality.robotPronoun} / ${config.personality.userAddress} • Xem trước mẫu hội thoại",
                group = "Cá nhân hóa Robot",
                icon = Icons.Default.Psychology,
                route = VmcRoutes.PERSONALITY
            ),
            SettingsCategoryItem(
                title = "Từ khóa đánh thức & Micro nền",
                subtitle = "\"${config.wake.wakePhrase}\" • Dịch vụ nền: ${if (isFgsRunning) "Đang bật" else "Tắt"}",
                group = "Cá nhân hóa Robot",
                icon = Icons.Default.Mic,
                route = VmcRoutes.WAKE_SETTINGS
            ),
            SettingsCategoryItem(
                title = "Lac Lac Agent Core & Mika Runtime",
                subtitle = "Briefing chủ động, Dự án, TaskCenter, Kỹ năng & Z Flip 5 Inspector",
                group = "AI, Tài liệu & Công cụ",
                icon = Icons.Default.AutoAwesome,
                route = VmcRoutes.AGENT_HUB
            ),
            SettingsCategoryItem(
                title = "AI & Kết nối (Auto / Online / Offline)",
                subtitle = "${config.ai.brainMode.labelVi} • API Key cá nhân (AES-256-GCM)",
                group = "AI, Tài liệu & Công cụ",
                icon = Icons.Default.Memory,
                route = VmcRoutes.AI_BRAIN
            ),
            SettingsCategoryItem(
                title = "Dual Local Engine 4.0 (Gemma 4 & Qwen3.5)",
                subtitle = "Gemma 4 E2B (LiteRT-LM) & Qwen3.5-4B (GGUF), SHA-256 & Benchmark",
                group = "AI, Tài liệu & Công cụ",
                icon = Icons.Default.Download,
                route = VmcRoutes.MODEL_MANAGER
            ),
            SettingsCategoryItem(
                title = "Memory Center & Tài liệu RAG",
                subtitle = "Ký ức dài hạn, tệp TXT/MD/PDF/DOCX cục bộ",
                group = "AI, Tài liệu & Công cụ",
                icon = Icons.Default.Description,
                route = VmcRoutes.DOCUMENTS
            ),
            SettingsCategoryItem(
                title = "Công cụ Android & Việc làm",
                subtitle = "17 công cụ xác nhận an toàn & lời nhắc WorkManager",
                group = "AI, Tài liệu & Công cụ",
                icon = Icons.Default.Build,
                route = VmcRoutes.TOOLS
            ),
            SettingsCategoryItem(
                title = "Công việc & Thông báo nhắc",
                subtitle = "Danh sách việc cần làm & lịch thông báo",
                group = "AI, Tài liệu & Công cụ",
                icon = Icons.Default.CheckCircle,
                route = VmcRoutes.TASKS
            ),
            SettingsCategoryItem(
                title = "Màn hình ngoài Z Flip 5",
                subtitle = "Flex Window 720×748, ẩn khung chat & badge trạng thái",
                group = "Phần cứng Z Flip 5 & Pin",
                icon = Icons.Default.Flip,
                route = VmcRoutes.COVER_MODE_SETTINGS
            ),
            SettingsCategoryItem(
                title = "Chế độ Robot để bàn (Desk Mode)",
                subtitle = "Pixel Shift bảo vệ AMOLED & giảm sáng ban đêm",
                group = "Phần cứng Z Flip 5 & Pin",
                icon = Icons.Default.DesktopWindows,
                route = VmcRoutes.DESK_MODE_SETTINGS
            ),
            SettingsCategoryItem(
                title = "Hiệu năng, Pin & Cảm biến",
                subtitle = "${config.performanceProfile.labelVi} • Pin ${telemetry.batteryPercent}% • ${telemetry.thermalLabelVi}",
                group = "Phần cứng Z Flip 5 & Pin",
                icon = Icons.Default.BatteryChargingFull,
                route = VmcRoutes.PERFORMANCE_BATTERY
            ),
            SettingsCategoryItem(
                title = "Privacy Center (Quyền & Riêng tư)",
                subtitle = "Trạng thái Micro/Ảnh trực tiếp, xóa dữ liệu, chính sách bảo mật",
                group = "Bảo mật & Hệ thống",
                icon = Icons.Default.Security,
                route = VmcRoutes.PRIVACY_CENTER
            ),
            SettingsCategoryItem(
                title = "Quản lý quyền hệ thống",
                subtitle = "Micro, Thông báo & mở Cài đặt ứng dụng Android",
                group = "Bảo mật & Hệ thống",
                icon = Icons.Default.CameraAlt,
                route = VmcRoutes.PERMISSIONS
            ),
            SettingsCategoryItem(
                title = "Sao lưu & Khôi phục dữ liệu",
                subtitle = "Xuất/nhập JSON cục bộ không kèm API key",
                group = "Bảo mật & Hệ thống",
                icon = Icons.Default.Backup,
                route = VmcRoutes.BACKUP_RESTORE
            ),
            SettingsCategoryItem(
                title = "Nhật ký & Chẩn đoán kỹ thuật",
                subtitle = "Độ trễ STT/AI/TTS & xuất báo cáo ẩn thông tin nhạy cảm",
                group = "Bảo mật & Hệ thống",
                icon = Icons.Default.Terminal,
                route = VmcRoutes.DIAGNOSTICS_LOGS
            ),
            SettingsCategoryItem(
                title = "Giới thiệu, Trợ giúp & Pháp lý",
                subtitle = "© 2026 Nguyễn Duy Hiếu • Onboarding & Giấy phép mã nguồn mở",
                group = "Bảo mật & Hệ thống",
                icon = Icons.Default.Info,
                route = VmcRoutes.ABOUT_APP
            )
        )
    }

    val filtered = remember(settingItems, searchQuery) {
        if (searchQuery.isBlank()) settingItems
        else settingItems.filter {
            it.title.contains(searchQuery, true) ||
                it.subtitle.contains(searchQuery, true) ||
                it.group.contains(searchQuery, true)
        }
    }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            VmcTopBar(
                title = "Cá nhân & Cài đặt",
                subtitle = "Người bạn AI của riêng anh • ${telemetry.deviceModel}"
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
            // Brand + Profile Summary Card
            item {
                ObsidianCard(highlightColor = palette.accent) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LacLacHorizontalLogo()
                        StatusPill("v1.0.0", palette.accent)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Chủ nhân: ${config.personality.userAddress} ${config.personality.userName}",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary
                            )
                            Text(
                                text = "Trợ lý: ${config.wake.robotName} • Ngôn ngữ mặc định: Tiếng Việt",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                        OutlinedButton(onClick = onReopenSetupWizard) {
                            Text("Thiết lập lại")
                        }
                    }
                }
            }

            // Quick App Theme & Accent Switcher (4 Modes + Reduced Motion)
            item {
                ObsidianCard {
                    SectionHeader("Giao diện ứng dụng & Chuyển động", Icons.Default.Palette)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppThemeMode.entries.forEach { mode ->
                            val sel = config.appTheme.themeMode == mode
                            Surface(
                                shape = RoundedCornerShape(LacLacRadius.pill),
                                color = if (sel) palette.accent.copy(alpha = 0.16f) else palette.background,
                                border = BorderStroke(1.dp, if (sel) palette.accent else palette.divider),
                                modifier = Modifier
                                    .height(48.dp)
                                    .clickable { onUpdateAppTheme(config.appTheme.copy(themeMode = mode)) }
                                    .testTag("theme_mode_${mode.name}")
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                                    Text(mode.labelVi, style = MaterialTheme.typography.labelMedium, color = if (sel) palette.accent else palette.textSecondary)
                                }
                            }
                        }
                    }

                    Text("Màu nhấn giao diện (Accent)", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LacLacAccentCatalog.options.forEach { (hex, labelVi) ->
                            val sel = config.appTheme.accentColorHex == hex
                            Surface(
                                shape = RoundedCornerShape(LacLacRadius.pill),
                                color = if (sel) Color(hex).copy(alpha = 0.18f) else palette.background,
                                border = BorderStroke(if (sel) 2.dp else 1.dp, if (sel) Color(hex) else palette.divider),
                                modifier = Modifier
                                    .height(48.dp)
                                    .clickable { onUpdateAppTheme(config.appTheme.copy(accentColorHex = hex)) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(shape = CircleShape, color = Color(hex), modifier = Modifier.size(12.dp)) {}
                                    Text(labelVi, style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
                                }
                            }
                        }
                    }

                    SettingToggleRow(
                        title = "Giảm chuyển động (Reduced Motion)",
                        description = "Hạn chế hiệu ứng động trên toàn app để dịu mắt và tiết kiệm pin hơn",
                        checked = config.appTheme.reducedMotion,
                        onCheckedChange = { onUpdateAppTheme(config.appTheme.copy(reducedMotion = it)) }
                    )
                }
            }

            // Search Settings
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = { Text("Tìm cài đặt (ví dụ: mắt, giọng nói, riêng tư, Z Flip)...") },
                    singleLine = true,
                    shape = RoundedCornerShape(LacLacRadius.md),
                    modifier = Modifier.fillMaxWidth().testTag("settings_search_input")
                )
            }

            val grouped = filtered.groupBy { it.group }
            grouped.forEach { (groupName, groupItems) ->
                item(key = "hdr_$groupName") {
                    Text(
                        text = groupName,
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.accent,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(groupItems, key = { it.route }) { item ->
                    Surface(
                        onClick = { onNavigate(item.route) },
                        shape = RoundedCornerShape(LacLacRadius.lg),
                        color = palette.surface,
                        border = BorderStroke(1.dp, palette.divider),
                        modifier = Modifier.fillMaxWidth().testTag("settings_item_${item.route}")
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
                                    Icon(item.icon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                                Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = palette.textSecondary)
                        }
                    }
                }
            }
        }
    }
}

// Privacy Center + Live Mic/Camera/Data Controls + Safe Wipe Confirmation
@Composable
fun PrivacyCenterScreen(
    privacy: PrivacyConfig,
    isListening: Boolean,
    isFgsRunning: Boolean,
    isCameraActive: Boolean,
    onUpdatePrivacy: (PrivacyConfig) -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenBackup: () -> Unit,
    onWipeAllData: () -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalLacLacColors.current
    val context = LocalContext.current
    var showWipeConfirm by remember { mutableStateOf(false) }

    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { micGranted = it }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            VmcTopBar(
                title = "Privacy Center",
                subtitle = "Minh bạch quyền truy cập & dữ liệu cục bộ",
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
                    SectionHeader("Trạng thái cảm biến trực tiếp", Icons.Default.Security)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Micro (RECORD_AUDIO)", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                            Text(
                                text = when {
                                    isListening -> "Đang thu âm hội thoại"
                                    isFgsRunning -> "Dịch vụ nền đang sẵn sàng chờ đánh thức"
                                    micGranted -> "Đã cấp quyền • Đang nghỉ (0 thu âm ngầm)"
                                    else -> "Chưa cấp quyền Micro"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                        if (!micGranted) {
                            Button(onClick = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }) {
                                Text("Cấp quyền")
                            }
                        } else {
                            StatusPill(if (isListening) "Đang nghe" else "An toàn", if (isListening) AmberPulse else EmeraldSuccess)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Ảnh & Camera (Photo Picker)", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                            Text(
                                text = "Sử dụng Android Photo Picker — không yêu cầu quyền đọc toàn bộ thư viện ảnh của bạn.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                        StatusPill(if (isCameraActive) "Đang chọn ảnh" else "Zero-Permission", EmeraldSuccess)
                    }
                }
            }

            item {
                ObsidianCard {
                    SectionHeader("Dữ liệu cục bộ vs Gửi AI Online")
                    Text(
                        text = "• Lưu hoàn toàn trên máy (Room SQLite & Android Keystore AES-256-GCM): Ký ức cá nhân, lịch sử hội thoại, tài liệu RAG, công việc và API Key.\n" +
                            "• Chỉ gửi khi anh bật AI Online: Nội dung câu hỏi hiện tại (kèm tối đa 5 ký ức liên quan nếu công tắc bên dưới đang bật).",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    SettingToggleRow(
                        title = "Chặn toàn bộ kết nối AI Online",
                        description = "Chỉ xử lý cục bộ trên máy, không gửi bất kỳ dữ liệu nào ra ngoài",
                        checked = privacy.disableAllOnlineAi,
                        onCheckedChange = { onUpdatePrivacy(privacy.copy(disableAllOnlineAi = it)) }
                    )
                    SettingToggleRow(
                        title = "Đính kèm ký ức khi hỏi AI Online",
                        description = "Cho phép gửi tối đa 5 mục bộ nhớ liên quan để trả lời cá nhân hóa",
                        checked = privacy.sendMemoryContextToOnlineAi,
                        onCheckedChange = { onUpdatePrivacy(privacy.copy(sendMemoryContextToOnlineAi = it)) }
                    )
                    SettingToggleRow(
                        title = "Đính kèm trích đoạn tài liệu RAG",
                        description = "Khuyến nghị tắt nếu tài liệu chứa thông tin nội bộ nhạy cảm",
                        checked = privacy.sendDocumentContextToOnlineAi,
                        onCheckedChange = { onUpdatePrivacy(privacy.copy(sendDocumentContextToOnlineAi = it)) }
                    )
                }
            }

            item {
                ObsidianCard {
                    SectionHeader("Kiểm soát quyền & Sao lưu")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenPermissions, modifier = Modifier.weight(1f)) {
                            Text("Quyền Android")
                        }
                        OutlinedButton(onClick = onOpenBackup, modifier = Modifier.weight(1f)) {
                            Text("Sao lưu JSON")
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                            }
                            context.startActivity(intent)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Mở Cài đặt quyền hệ thống Android")
                    }
                }
            }

            item {
                ObsidianCard(highlightColor = CoralAlert) {
                    SectionHeader("Xóa dữ liệu an toàn", Icons.Default.DeleteForever, CoralAlert)
                    Text(
                        text = "Xóa vĩnh viễn lịch sử hội thoại, bộ nhớ dài hạn, tài liệu RAG, công việc, nhật ký và khóa API khỏi thiết bị. Hệ thống luôn yêu cầu xác nhận hai bước.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    Button(
                        onClick = { showWipeConfirm = true },
                        modifier = Modifier.fillMaxWidth().testTag("privacy_wipe_trigger"),
                        colors = ButtonDefaults.buttonColors(containerColor = CoralAlert, contentColor = Color.White)
                    ) {
                        Text("Xóa toàn bộ dữ liệu cá nhân")
                    }
                }
            }
        }
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            containerColor = palette.surfaceElevated,
            title = { Text("Xác nhận xóa toàn bộ dữ liệu?", color = CoralAlert) },
            text = {
                Text(
                    "Thao tác này không thể hoàn tác nếu bạn chưa xuất bản sao lưu JSON. Toàn bộ ký ức, trò chuyện, tài liệu và API key sẽ bị xóa sạch khỏi thiết bị.",
                    color = palette.textPrimary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showWipeConfirm = false
                        onWipeAllData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralAlert, contentColor = Color.White)
                ) {
                    Text("Xác nhận xóa")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showWipeConfirm = false }) {
                    Text("Giữ lại dữ liệu")
                }
            }
        )
    }
}
