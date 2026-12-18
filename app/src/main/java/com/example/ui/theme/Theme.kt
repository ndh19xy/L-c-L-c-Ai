package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class LacLacPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val divider: Color,
    val accent: Color,
    val onAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val success: Color,
    val warning: Color,
    val error: Color
)

object LacLacSpacing {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp
}

object LacLacRadius {
    val sm: Dp = 10.dp
    val md: Dp = 14.dp
    val lg: Dp = 20.dp
    val xl: Dp = 28.dp
    val pill: Dp = 999.dp
}

object LacLacMotion {
    const val fastMs: Int = 160
    const val normalMs: Int = 240
    const val slowMs: Int = 340
}

val LocalLacLacColors = staticCompositionLocalOf {
    LacLacPalette(
        isDark = true,
        background = AmoledBlack,
        surface = ObsidianSurface,
        surfaceElevated = ObsidianSurfaceHigh,
        divider = ObsidianBorder,
        accent = ElectricCyan,
        onAccent = AmoledBlack,
        textPrimary = TextPrimary,
        textSecondary = TextSecondary,
        textMuted = TextMuted,
        success = EmeraldSuccess,
        warning = AmberPulse,
        error = CoralAlert
    )
}

val LocalReducedMotion = staticCompositionLocalOf { false }

val VmcShapes = Shapes(
    small = RoundedCornerShape(LacLacRadius.sm),
    medium = RoundedCornerShape(LacLacRadius.md),
    large = RoundedCornerShape(LacLacRadius.lg),
    extraLarge = RoundedCornerShape(LacLacRadius.xl)
)

@Composable
fun VmcRobotTheme(
    themeMode: AppThemeMode = AppThemeMode.AMOLED_DARK,
    accentHex: Long = 0xFF00D9F5L,
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        AppThemeMode.AMOLED_DARK, AppThemeMode.MIDNIGHT_DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> systemDark
    }

    val accentColor = Color(accentHex)
    val onAccentColor = if (useDark) Color(0xFF030508) else Color(0xFFFFFFFF)

    val palette = if (useDark) {
        val bg = if (themeMode == AppThemeMode.MIDNIGHT_DARK) MidnightBase else AmoledBlack
        val surf = if (themeMode == AppThemeMode.MIDNIGHT_DARK) Color(0xFF111520) else ObsidianSurface
        val elev = if (themeMode == AppThemeMode.MIDNIGHT_DARK) Color(0xFF1A2030) else ObsidianSurfaceHigh
        LacLacPalette(
            isDark = true,
            background = bg,
            surface = surf,
            surfaceElevated = elev,
            divider = ObsidianBorder,
            accent = accentColor,
            onAccent = Color(0xFF04070B),
            textPrimary = TextPrimary,
            textSecondary = TextSecondary,
            textMuted = TextMuted,
            success = EmeraldSuccess,
            warning = AmberPulse,
            error = CoralAlert
        )
    } else {
        val effectiveAccent = if (accentHex == 0xFFF5F7FAL) Color(0xFF0A84FF) else accentColor
        LacLacPalette(
            isDark = false,
            background = LightBackground,
            surface = LightSurface,
            surfaceElevated = LightSurfaceElevated,
            divider = LightDivider,
            accent = effectiveAccent,
            onAccent = onAccentColor,
            textPrimary = LightTextPrimary,
            textSecondary = LightTextSecondary,
            textMuted = LightTextMuted,
            success = Color(0xFF1E9E47),
            warning = Color(0xFFD98200),
            error = Color(0xFFD92D20)
        )
    }

    val m3Scheme = if (useDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accent.copy(alpha = 0.16f),
            onPrimaryContainer = palette.accent,
            secondary = NeonMint,
            onSecondary = AmoledBlack,
            secondaryContainer = NeonMint.copy(alpha = 0.16f),
            onSecondaryContainer = NeonMint,
            tertiary = PlasmaViolet,
            onTertiary = TextPrimary,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            surfaceContainerLowest = palette.background,
            surfaceContainerLow = palette.surface,
            surfaceContainer = palette.surface,
            surfaceContainerHigh = palette.surfaceElevated,
            outline = palette.divider,
            outlineVariant = palette.textMuted,
            error = palette.error,
            onError = AmoledBlack
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accent.copy(alpha = 0.14f),
            onPrimaryContainer = palette.accent,
            secondary = Color(0xFF008F7A),
            onSecondary = Color.White,
            tertiary = Color(0xFF6246EA),
            onTertiary = Color.White,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            surfaceContainerLowest = palette.surface,
            surfaceContainerLow = palette.background,
            surfaceContainer = palette.surface,
            surfaceContainerHigh = palette.surfaceElevated,
            outline = palette.divider,
            outlineVariant = palette.textMuted,
            error = palette.error,
            onError = Color.White
        )
    }

    CompositionLocalProvider(
        LocalLacLacColors provides palette,
        LocalReducedMotion provides reducedMotion
    ) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = VmcTypography,
            shapes = VmcShapes,
            content = content
        )
    }
}
