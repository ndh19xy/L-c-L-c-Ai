package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalLacLacColors

enum class LacLacBrandVariant {
    PRIMARY_DARK,
    LIGHT_SURFACE,
    MONOCHROME
}

/**
 * Custom geometric brand mark for Lạc Lạc AI:
 * Minimalist stylized twin robot eyes inside a subtle precision squircle chassis.
 * Independent identity — zero copied assets.
 */
@Composable
fun LacLacLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    variant: LacLacBrandVariant = LacLacBrandVariant.PRIMARY_DARK
) {
    val palette = LocalLacLacColors.current
    val containerColor = when (variant) {
        LacLacBrandVariant.PRIMARY_DARK -> Color(0xFF090B0F)
        LacLacBrandVariant.LIGHT_SURFACE -> Color(0xFFFFFFFF)
        LacLacBrandVariant.MONOCHROME -> Color.Transparent
    }
    val borderColor = when (variant) {
        LacLacBrandVariant.PRIMARY_DARK -> palette.accent.copy(alpha = 0.45f)
        LacLacBrandVariant.LIGHT_SURFACE -> Color(0xFFD0D8E4)
        LacLacBrandVariant.MONOCHROME -> palette.textPrimary.copy(alpha = 0.7f)
    }
    val eyeColor = when (variant) {
        LacLacBrandVariant.PRIMARY_DARK -> palette.accent
        LacLacBrandVariant.LIGHT_SURFACE -> Color(0xFF0099B8)
        LacLacBrandVariant.MONOCHROME -> palette.textPrimary
    }

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val corner = w * 0.28f

        if (containerColor != Color.Transparent) {
            drawRoundRect(
                color = containerColor,
                cornerRadius = CornerRadius(corner, corner)
            )
        }
        drawRoundRect(
            color = borderColor,
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = (w * 0.055f).coerceAtLeast(1.4f))
        )

        // Subtle inner ambient horizon
        if (variant != LacLacBrandVariant.MONOCHROME) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(eyeColor.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(w * 0.5f, h * 0.52f),
                    radius = w * 0.48f
                ),
                radius = w * 0.48f,
                center = Offset(w * 0.5f, h * 0.52f)
            )
        }

        // Stylized twin capsule robot eyes (slight playful asymmetry for warmth)
        val eyeW = w * 0.20f
        val eyeH = h * 0.34f
        val eyeY = (h - eyeH) * 0.5f
        val leftX = w * 0.23f
        val rightX = w - leftX - eyeW

        drawRoundRect(
            color = eyeColor,
            topLeft = Offset(leftX, eyeY),
            size = Size(eyeW, eyeH),
            cornerRadius = CornerRadius(eyeW * 0.5f, eyeW * 0.5f)
        )
        drawRoundRect(
            color = eyeColor,
            topLeft = Offset(rightX, eyeY),
            size = Size(eyeW, eyeH),
            cornerRadius = CornerRadius(eyeW * 0.5f, eyeW * 0.5f)
        )

        // Tiny glint catchlight inside each eye
        val glintR = (eyeW * 0.19f).coerceAtLeast(1.2f)
        val glintColor = if (variant == LacLacBrandVariant.MONOCHROME) palette.background else Color.White.copy(alpha = 0.88f)
        drawCircle(
            color = glintColor,
            radius = glintR,
            center = Offset(leftX + eyeW * 0.36f, eyeY + eyeH * 0.30f)
        )
        drawCircle(
            color = glintColor,
            radius = glintR,
            center = Offset(rightX + eyeW * 0.36f, eyeY + eyeH * 0.30f)
        )
    }
}

@Composable
fun LacLacHorizontalLogo(
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    logoSize: Dp = 30.dp
) {
    val palette = LocalLacLacColors.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LacLacLogoMark(
            size = logoSize,
            variant = if (palette.isDark) LacLacBrandVariant.PRIMARY_DARK else LacLacBrandVariant.LIGHT_SURFACE
        )
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Lạc Lạc",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Text(
                    text = "AI",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.accent
                )
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary
                )
            }
        }
    }
}
