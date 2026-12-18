package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Lac Lac Design System — Core Personal Tokens
val AmoledBlack = Color(0xFF000000)
val MidnightBase = Color(0xFF080A10)
val ObsidianBase = Color(0xFF0A0B0E)
val ObsidianSurface = Color(0xFF101114)
val ObsidianSurfaceHigh = Color(0xFF191B20)
val ObsidianBorder = Color(0xFF272A30)

// Light Mode Tokens
val LightBackground = Color(0xFFF6F8FB)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceElevated = Color(0xFFEEF2F7)
val LightDivider = Color(0xFFD9E0EA)
val LightTextPrimary = Color(0xFF0E141B)
val LightTextSecondary = Color(0xFF566070)
val LightTextMuted = Color(0xFF7D8796)

// Brand & Semantic Accents (Cyan used purposefully as brand signature)
val ElectricCyan = Color(0xFF00D9F5)
val ElectricCyanDim = Color(0xFF0099B5)
val NeonMint = Color(0xFF2EE6A6)
val PlasmaViolet = Color(0xFF8B7CFF)
val AmberPulse = Color(0xFFFFB020)
val CoralAlert = Color(0xFFFF453A)
val EmeraldSuccess = Color(0xFF34C759)

// High-Contrast Text Tokens
val TextPrimary = Color(0xFFF5F7FA)
val TextSecondary = Color(0xFF9298A3)
val TextMuted = Color(0xFF636973)

enum class AppThemeMode(val id: String, val labelVi: String, val descVi: String) {
    AMOLED_DARK("amoled_dark", "AMOLED Dark", "Đen tuyệt đối #000000 tiết kiệm pin tối đa"),
    MIDNIGHT_DARK("midnight_dark", "Midnight Dark", "Nền tối sâu dịu mắt cho ban đêm"),
    LIGHT("light", "Light Mode", "Giao diện sáng thanh lịch ban ngày"),
    SYSTEM("system", "Theo hệ thống", "Tự động chuyển Sáng/Tối theo Android")
}

object LacLacAccentCatalog {
    val options: List<Pair<Long, String>> = listOf(
        0xFF00D9F5L to "Cyan Lạc Lạc",
        0xFF2EE6A6L to "Ngọc Bích",
        0xFF38BDF8L to "Xanh Băng",
        0xFFFF5C8DL to "Hồng San Hô",
        0xFFFFB020L to "Hổ Phách",
        0xFFF5F7FAL to "Trắng Tinh Tế"
    )
}
