package com.example.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.example.domain.model.EyeShapeStyle
import com.example.domain.model.RobotMood
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

internal fun DrawScope.drawDistinctEye(
    style: EyeShapeStyle,
    center: Offset,
    baseRadius: Float,
    isLeftEye: Boolean,
    mood: RobotMood,
    primary: Color,
    secondary: Color,
    gazeOffset: Offset,
    openFactor: Float,
    glowStrength: Float,
    timeSec: Float,
    expressionIntensity: Float
) {
    val effRadius = baseRadius
    val pupilCenter = center + gazeOffset * (effRadius * 0.28f)

    // Soft ambient radial glow behind eye when awake
    if (openFactor > 0.08f && glowStrength > 0.05f) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primary.copy(alpha = 0.28f * glowStrength * openFactor),
                    secondary.copy(alpha = 0.10f * glowStrength * openFactor),
                    Color.Transparent
                ),
                center = center,
                radius = effRadius * 2.0f
            ),
            radius = effRadius * 2.0f,
            center = center
        )
    }

    // Sleeping closed-lid curve
    if (openFactor <= 0.10f) {
        val sleepArc = Path().apply {
            moveTo(center.x - effRadius * 0.8f, center.y)
            quadraticTo(
                center.x,
                center.y + effRadius * 0.28f,
                center.x + effRadius * 0.8f,
                center.y
            )
        }
        drawPath(
            path = sleepArc,
            color = primary.copy(alpha = 0.65f),
            style = Stroke(width = effRadius * 0.12f, cap = StrokeCap.Round)
        )
        return
    }

    val hScale = openFactor * when (mood) {
        RobotMood.SURPRISED -> 1.16f
        RobotMood.HAPPY, RobotMood.SUCCESS -> 0.76f
        RobotMood.ANGRY -> 0.78f
        RobotMood.LOW_BATTERY, RobotMood.SAD -> 0.74f
        else -> 1.0f
    }

    when (style) {
        EyeShapeStyle.ROBOT_CLASSIC -> {
            // 01. Stepped pixel happy arch ^^
            val block = effRadius * 0.24f
            val offsets = listOf(-2, -1, 0, 1, 2)
            offsets.forEach { col ->
                val yLift = (2 - abs(col)) * block * 0.68f * hScale
                drawRect(
                    color = primary,
                    topLeft = Offset(center.x + col * block - block * 0.45f, center.y - yLift),
                    size = Size(block * 0.9f, block * 0.9f)
                )
            }
        }

        EyeShapeStyle.EMO_ROBOT -> {
            // 02. Slanted sharp cyan EMO eyes
            val w = effRadius * 1.75f
            val h = effRadius * 1.45f * hScale
            val slant = if (isLeftEye) 1f else -1f
            val path = Path().apply {
                moveTo(center.x - w * 0.5f, center.y - h * 0.35f * slant)
                quadraticTo(center.x, center.y - h * 0.48f, center.x + w * 0.5f, center.y + h * 0.28f * slant)
                quadraticTo(center.x + w * 0.4f, center.y + h * 0.55f, center.x, center.y + h * 0.52f)
                quadraticTo(center.x - w * 0.4f, center.y + h * 0.55f, center.x - w * 0.5f, center.y - h * 0.35f * slant)
                close()
            }
            drawPath(path, brush = Brush.verticalGradient(listOf(primary, secondary)))
        }

        EyeShapeStyle.CUTE_BABY -> {
            // 03. Glossy round eyes + pink blush cheeks ///
            val r = effRadius * 1.05f
            drawOval(
                brush = Brush.verticalGradient(listOf(Color(0xFF0A1633), primary)),
                topLeft = Offset(center.x - r, center.y - r * hScale),
                size = Size(r * 2f, r * 2f * hScale)
            )
            drawCircle(color = Color(0xFF040814), radius = r * 0.48f * hScale.coerceAtMost(1f), center = pupilCenter)
            drawCircle(color = Color.White, radius = r * 0.28f, center = pupilCenter + Offset(-r * 0.26f, -r * 0.26f * hScale))
            drawCircle(color = Color.White.copy(alpha = 0.85f), radius = r * 0.12f, center = pupilCenter + Offset(r * 0.26f, r * 0.22f * hScale))
            drawBlushMarks(center + Offset(if (isLeftEye) -r * 0.65f else r * 0.65f, r * 1.05f), effRadius * 0.28f, secondary)
        }

        EyeShapeStyle.ANIME_SPARKLE -> {
            // 04. Expressive anime iris with eyelashes
            val w = effRadius * 1.75f
            val h = effRadius * 1.85f * hScale
            drawOval(color = Color(0xFF140B1C), topLeft = Offset(center.x - w / 2f, center.y - h / 2f), size = Size(w, h))
            drawOval(brush = Brush.verticalGradient(listOf(primary, secondary)), topLeft = Offset(center.x - w * 0.43f, center.y - h * 0.41f), size = Size(w * 0.86f, h * 0.82f))
            drawCircle(color = Color(0xFF180824), radius = effRadius * 0.34f * hScale.coerceAtMost(1f), center = pupilCenter)
            drawCircle(color = Color.White, radius = effRadius * 0.23f, center = pupilCenter + Offset(-effRadius * 0.24f, -effRadius * 0.28f * hScale))
            drawCircle(color = Color.White.copy(alpha = 0.85f), radius = effRadius * 0.11f, center = pupilCenter + Offset(effRadius * 0.22f, effRadius * 0.22f * hScale))
            // Upper eyelash sweep
            val lashDir = if (isLeftEye) -1f else 1f
            val lash = Path().apply {
                moveTo(center.x - w * 0.45f, center.y - h * 0.28f)
                quadraticTo(center.x, center.y - h * 0.58f, center.x + w * 0.48f, center.y - h * 0.28f)
                lineTo(center.x + w * 0.56f * (if (lashDir > 0) 1f else 0.9f), center.y - h * 0.46f)
            }
            drawPath(lash, color = primary, style = Stroke(width = effRadius * 0.12f, cap = StrokeCap.Round))
        }

        EyeShapeStyle.CAT_SLIT -> {
            // 05. Amber cat eyes + whiskers
            val w = effRadius * 1.75f
            val h = effRadius * 1.38f * hScale
            val almond = Path().apply {
                moveTo(center.x - w / 2f, center.y)
                quadraticTo(center.x, center.y - h, center.x + w / 2f, center.y)
                quadraticTo(center.x, center.y + h, center.x - w / 2f, center.y)
                close()
            }
            drawPath(almond, brush = Brush.radialGradient(listOf(secondary, primary), center = center, radius = effRadius))
            val slitW = effRadius * if (mood == RobotMood.HAPPY || mood == RobotMood.SURPRISED) 0.46f else 0.22f
            drawOval(color = Color(0xFF040805), topLeft = Offset(pupilCenter.x - slitW / 2f, pupilCenter.y - h * 0.4f), size = Size(slitW, h * 0.8f))
            // Whiskers
            val wDir = if (isLeftEye) -1f else 1f
            for (k in -1..1) {
                val wy = center.y + effRadius * (0.45f + k * 0.22f)
                drawLine(
                    color = primary.copy(alpha = 0.6f),
                    start = Offset(center.x + wDir * effRadius * 0.65f, wy),
                    end = Offset(center.x + wDir * effRadius * 1.25f, wy + k * effRadius * 0.12f),
                    strokeWidth = 3f,
                    cap = StrokeCap.Round
                )
            }
        }

        EyeShapeStyle.WITCH_RUNE -> {
            // 06. Purple arcane circle with orbiting stars
            val r = effRadius * 1.06f
            rotate(degrees = timeSec * 28f * (if (isLeftEye) 1f else -1f), pivot = center) {
                drawCircle(color = primary, radius = r, center = center, style = Stroke(width = effRadius * 0.10f))
                drawCircle(color = secondary.copy(alpha = 0.7f), radius = r * 0.68f, center = center, style = Stroke(width = effRadius * 0.06f))
                for (i in 0..5) {
                    val a = i * 60f * PI.toFloat() / 180f
                    drawCircle(color = Color.White, radius = effRadius * 0.07f, center = center + Offset(cos(a) * r * 0.85f, sin(a) * r * 0.85f * hScale))
                }
            }
            drawCircle(color = secondary, radius = effRadius * 0.26f * hScale.coerceAtMost(1f), center = pupilCenter)
        }

        EyeShapeStyle.DRAGON_EMBER -> {
            // 07. Fiery dragon slit eyes
            val slant = if (isLeftEye) 0.24f else -0.24f
            val h = effRadius * 1.4f * hScale
            val w = effRadius * 1.85f
            val path = Path().apply {
                moveTo(center.x - w * 0.5f, center.y - h * slant)
                lineTo(center.x, center.y - h * 0.62f)
                lineTo(center.x + w * 0.5f, center.y + h * slant)
                lineTo(center.x + w * 0.25f, center.y + h * 0.55f)
                lineTo(center.x - w * 0.25f, center.y + h * 0.55f)
                close()
            }
            drawPath(path, brush = Brush.linearGradient(listOf(primary, secondary)))
            drawOval(color = Color(0xFF140200), topLeft = Offset(pupilCenter.x - effRadius * 0.14f, pupilCenter.y - h * 0.38f), size = Size(effRadius * 0.28f, h * 0.76f))
        }

        EyeShapeStyle.CYBERPUNK_HUD -> {
            // 08. Dual cyan + magenta reticle
            val r = effRadius * 1.06f
            drawCircle(color = primary, radius = r, center = center, style = Stroke(width = effRadius * 0.10f))
            val spin = timeSec * 45f * if (isLeftEye) 1f else -1f
            for (k in 0..2) {
                drawArc(
                    color = secondary,
                    startAngle = spin + k * 120f,
                    sweepAngle = 72f,
                    useCenter = false,
                    topLeft = Offset(center.x - r * 0.72f, center.y - r * 0.72f * hScale),
                    size = Size(r * 1.44f, r * 1.44f * hScale),
                    style = Stroke(width = effRadius * 0.12f)
                )
            }
            drawLine(color = primary, start = Offset(center.x - r * 1.2f, center.y), end = Offset(center.x + r * 1.2f, center.y), strokeWidth = 2.5f)
            drawLine(color = secondary, start = Offset(center.x, center.y - r * 1.2f), end = Offset(center.x, center.y + r * 1.2f), strokeWidth = 2.5f)
            drawRect(color = primary, topLeft = pupilCenter - Offset(effRadius * 0.18f, effRadius * 0.18f * hScale), size = Size(effRadius * 0.36f, effRadius * 0.36f * hScale))
        }

        EyeShapeStyle.ALIEN_GLOW -> {
            // 09. Almond glowing green-cyan alien eyes
            val tilt = if (isLeftEye) -20f else 20f
            rotate(degrees = tilt, pivot = center) {
                val w = effRadius * 1.85f
                val h = effRadius * 1.02f * hScale
                drawOval(
                    brush = Brush.radialGradient(listOf(Color.White, secondary, primary), center = pupilCenter, radius = effRadius),
                    topLeft = Offset(center.x - w / 2f, center.y - h / 2f),
                    size = Size(w, h)
                )
            }
        }

        EyeShapeStyle.OLED_MINIMAL -> {
            // 10. Clean curved minimal cyan lines
            val w = effRadius * 1.55f
            val h = effRadius * 0.55f * hScale
            val arc = Path().apply {
                moveTo(center.x - w / 2f, center.y + h * 0.35f)
                quadraticTo(center.x, center.y - h, center.x + w / 2f, center.y + h * 0.35f)
            }
            drawPath(arc, color = primary, style = Stroke(width = effRadius * 0.17f, cap = StrokeCap.Round))
        }

        EyeShapeStyle.PIXEL_RETRO -> {
            // 11. Pixel square frame + pixel heart center
            val s = effRadius * 1.75f
            val h = s * hScale
            drawRect(color = primary, topLeft = Offset(center.x - s / 2f, center.y - h / 2f), size = Size(s, h), style = Stroke(width = effRadius * 0.14f))
            drawHeart(pupilCenter, effRadius * 0.55f * hScale.coerceAtMost(1f), secondary)
        }

        EyeShapeStyle.HUMAN_REAL -> {
            // 12. Realistic sapphire iris & sclera
            val w = effRadius * 1.8f
            val h = effRadius * 1.35f * hScale
            drawOval(color = Color(0xFFE2E8F0), topLeft = Offset(center.x - w / 2f, center.y - h / 2f), size = Size(w, h))
            drawCircle(brush = Brush.radialGradient(listOf(secondary, primary, Color(0xFF0F172A)), center = pupilCenter, radius = effRadius * 0.56f), radius = effRadius * 0.56f * hScale.coerceAtMost(1f), center = pupilCenter)
            drawCircle(color = Color.Black, radius = effRadius * 0.25f * hScale.coerceAtMost(1f), center = pupilCenter)
            drawCircle(color = Color.White, radius = effRadius * 0.13f, center = pupilCenter + Offset(-effRadius * 0.18f, -effRadius * 0.18f))
        }

        EyeShapeStyle.HOLOGRAM_3D -> {
            // 13. Perspective 3D hologram ellipses
            val r = effRadius * 1.05f
            for (ring in 0..2) {
                val shift = (ring - 1) * effRadius * 0.16f
                drawOval(
                    color = if (ring == 1) primary else secondary.copy(alpha = 0.65f),
                    topLeft = Offset(center.x - r + shift, center.y - r * 0.85f * hScale),
                    size = Size(r * 2f - abs(shift) * 0.5f, r * 1.7f * hScale),
                    style = Stroke(width = effRadius * 0.08f)
                )
            }
            drawCircle(color = primary, radius = effRadius * 0.28f * hScale.coerceAtMost(1f), center = pupilCenter)
        }

        EyeShapeStyle.GALAXY_COSMOS -> {
            // 14. Cosmic nebula + stars
            val r = effRadius * 1.12f
            drawOval(
                brush = Brush.radialGradient(listOf(Color.White, secondary, primary, Color(0xFF09021C)), center = pupilCenter, radius = r * 1.15f),
                topLeft = Offset(center.x - r, center.y - r * hScale),
                size = Size(r * 2f, r * 2f * hScale)
            )
            for (i in 0..4) {
                val a = timeSec * (0.7f + i * 0.2f) + i * 1.3f
                val dist = effRadius * (0.3f + (i % 3) * 0.22f)
                drawCircle(color = Color.White.copy(alpha = 0.9f), radius = effRadius * 0.07f, center = pupilCenter + Offset(cos(a) * dist, sin(a) * dist * hScale))
            }
        }

        EyeShapeStyle.CUTE_MONSTER -> {
            // 15. Big round purple monster eye
            val r = effRadius * 1.05f
            drawOval(color = primary, topLeft = Offset(center.x - r, center.y - r * hScale), size = Size(r * 2f, r * 2f * hScale))
            drawCircle(color = Color(0xFF140524), radius = r * 0.55f * hScale.coerceAtMost(1f), center = pupilCenter)
            drawCircle(color = Color.White, radius = r * 0.22f, center = pupilCenter + Offset(-r * 0.2f, -r * 0.22f))
        }

        EyeShapeStyle.MAGIC_FANTASY -> {
            // 16. Hexagram arcane rune
            val r = effRadius * 1.08f
            rotate(degrees = timeSec * 24f * (if (isLeftEye) 1f else -1f), pivot = center) {
                drawCircle(color = primary, radius = r, center = center, style = Stroke(width = effRadius * 0.09f))
                for (rot in listOf(0f, 180f)) {
                    val tri = Path()
                    for (i in 0..2) {
                        val angle = ((i * 120f + rot) * PI / 180.0).toFloat()
                        val pt = Offset(center.x + cos(angle) * r * 0.82f, center.y + sin(angle) * r * 0.82f * hScale)
                        if (i == 0) tri.moveTo(pt.x, pt.y) else tri.lineTo(pt.x, pt.y)
                    }
                    tri.close()
                    drawPath(tri, color = secondary, style = Stroke(width = effRadius * 0.07f))
                }
            }
        }

        EyeShapeStyle.ANGEL_HALO -> {
            // 17. Feathered wing eyes + golden halo
            drawOval(
                color = secondary.copy(alpha = 0.9f),
                topLeft = Offset(center.x - effRadius * 0.7f, center.y - effRadius * 1.38f),
                size = Size(effRadius * 1.4f, effRadius * 0.34f),
                style = Stroke(width = effRadius * 0.09f)
            )
            val w = effRadius * 1.75f
            val h = effRadius * 1.35f * hScale
            val wingDir = if (isLeftEye) -1f else 1f
            val wing = Path().apply {
                moveTo(center.x - wingDir * w * 0.55f, center.y - h * 0.45f)
                quadraticTo(center.x, center.y - h * 0.5f, center.x + wingDir * w * 0.45f, center.y + h * 0.2f)
                quadraticTo(center.x, center.y + h * 0.55f, center.x - wingDir * w * 0.42f, center.y + h * 0.2f)
                close()
            }
            drawPath(wing, brush = Brush.linearGradient(listOf(primary, Color.White)))
        }

        EyeShapeStyle.SACRED_FLAME -> {
            // 18. Blazing flame eyes
            val w = effRadius * 1.0f
            val h = effRadius * 1.38f * hScale
            val flicker = sin(timeSec * 8f + if (isLeftEye) 0f else 1.5f) * effRadius * 0.14f
            val flame = Path().apply {
                moveTo(center.x, center.y - h + flicker)
                quadraticTo(center.x + w * 1.25f, center.y - h * 0.1f, center.x + w * 0.85f, center.y + h * 0.65f)
                quadraticTo(center.x, center.y + h * 0.95f, center.x - w * 0.85f, center.y + h * 0.65f)
                quadraticTo(center.x - w * 1.25f, center.y - h * 0.1f, center.x, center.y - h + flicker)
                close()
            }
            drawPath(flame, brush = Brush.verticalGradient(listOf(secondary, primary)))
            drawCircle(color = Color(0xFFFFF8E1), radius = effRadius * 0.30f * hScale.coerceAtMost(1f), center = pupilCenter + Offset(0f, effRadius * 0.14f))
        }

        EyeShapeStyle.FROST_ICE -> {
            // 19. Faceted ice crystal + snowflake
            val r = effRadius * 1.06f
            val hex = Path()
            for (i in 0..5) {
                val a = (i * 60f - 30f) * PI.toFloat() / 180f
                val pt = Offset(center.x + cos(a) * r, center.y + sin(a) * r * hScale)
                if (i == 0) hex.moveTo(pt.x, pt.y) else hex.lineTo(pt.x, pt.y)
            }
            hex.close()
            drawPath(hex, brush = Brush.radialGradient(listOf(secondary, primary), center = center, radius = r))
            drawPath(hex, color = Color.White.copy(alpha = 0.75f), style = Stroke(width = effRadius * 0.08f))
            for (i in 0..2) {
                val a = i * 60f * PI.toFloat() / 180f
                drawLine(
                    color = Color.White.copy(alpha = 0.75f),
                    start = pupilCenter + Offset(cos(a) * r * 0.55f, sin(a) * r * 0.55f * hScale),
                    end = pupilCenter - Offset(cos(a) * r * 0.55f, sin(a) * r * 0.55f * hScale),
                    strokeWidth = effRadius * 0.07f
                )
            }
        }

        EyeShapeStyle.URBAN_NEON -> {
            // 20. Glitch neon pink X inside cyan bracket frame
            val s = effRadius * 1.55f
            val h = s * 0.9f * hScale
            drawRoundRect(
                color = secondary,
                topLeft = Offset(center.x - s / 2f, center.y - h / 2f),
                size = Size(s, h),
                cornerRadius = CornerRadius(effRadius * 0.25f, effRadius * 0.25f),
                style = Stroke(width = effRadius * 0.12f)
            )
            val d = effRadius * 0.42f
            drawLine(color = primary, start = pupilCenter + Offset(-d, -d * hScale), end = pupilCenter + Offset(d, d * hScale), strokeWidth = effRadius * 0.20f, cap = StrokeCap.Round)
            drawLine(color = primary, start = pupilCenter + Offset(d, -d * hScale), end = pupilCenter + Offset(-d, d * hScale), strokeWidth = effRadius * 0.20f, cap = StrokeCap.Round)
        }

        EyeShapeStyle.KAWAII_BLUSH -> {
            // 21. Happy kawaii smile arcs + blush ///
            val w = effRadius * 1.55f
            val h = effRadius * 0.72f * hScale
            val arc = Path().apply {
                moveTo(center.x - w / 2f, center.y + h * 0.35f)
                quadraticTo(center.x, center.y - h, center.x + w / 2f, center.y + h * 0.35f)
            }
            drawPath(arc, brush = Brush.horizontalGradient(listOf(primary, secondary)), style = Stroke(width = effRadius * 0.22f, cap = StrokeCap.Round))
            drawBlushMarks(center + Offset(if (isLeftEye) -effRadius * 0.45f else effRadius * 0.45f, effRadius * 0.85f), effRadius * 0.30f, primary)
        }

        EyeShapeStyle.SLEEPY_ZZZ -> {
            // 22. Half-lidded drowsy blue eyes
            val w = effRadius * 1.75f
            val h = effRadius * 0.85f * hScale
            drawArc(
                brush = Brush.verticalGradient(listOf(primary, secondary)),
                startAngle = 0f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(center.x - w / 2f, center.y - h * 0.45f),
                size = Size(w, h)
            )
            drawLine(color = primary, start = Offset(center.x - w * 0.55f, center.y), end = Offset(center.x + w * 0.55f, center.y), strokeWidth = effRadius * 0.10f, cap = StrokeCap.Round)
        }

        EyeShapeStyle.CARTOON_3D -> {
            // 23. Classic big 3D cartoon eyes
            val r = effRadius * 1.08f
            drawOval(brush = Brush.radialGradient(listOf(Color.White, Color(0xFFCBD5E1)), center = center - Offset(r * 0.2f, r * 0.2f), radius = r * 1.3f), topLeft = Offset(center.x - r, center.y - r * hScale), size = Size(r * 2f, r * 2f * hScale))
            drawCircle(color = primary, radius = r * 0.54f * hScale.coerceAtMost(1f), center = pupilCenter)
            drawCircle(color = Color(0xFF0F172A), radius = r * 0.27f * hScale.coerceAtMost(1f), center = pupilCenter)
            drawCircle(color = Color.White, radius = r * 0.14f, center = pupilCenter + Offset(-r * 0.18f, -r * 0.18f))
        }

        EyeShapeStyle.FUTURE_AI -> {
            // 24. Concentric future AI scanner optic
            val r = effRadius * 1.06f
            drawCircle(color = primary, radius = r, center = center, style = Stroke(width = effRadius * 0.10f))
            drawCircle(color = secondary, radius = r * 0.66f * hScale.coerceAtMost(1f), center = pupilCenter, style = Stroke(width = effRadius * 0.08f))
            drawCircle(color = primary, radius = r * 0.30f * hScale.coerceAtMost(1f), center = pupilCenter)
        }

        EyeShapeStyle.ENERGY_WAVE -> {
            // 25. Almond eye outline with oscillating audio/energy wave inside
            val w = effRadius * 1.9f
            val h = effRadius * 1.15f * hScale
            val almond = Path().apply {
                moveTo(center.x - w / 2f, center.y)
                quadraticTo(center.x, center.y - h, center.x + w / 2f, center.y)
                quadraticTo(center.x, center.y + h, center.x - w / 2f, center.y)
                close()
            }
            drawPath(almond, color = secondary, style = Stroke(width = effRadius * 0.09f))
            val wave = Path()
            val pts = 16
            for (i in 0..pts) {
                val frac = i / pts.toFloat()
                val x = center.x - w * 0.44f + frac * w * 0.88f
                val env = sin(frac * PI.toFloat())
                val y = center.y + sin(timeSec * 12f + i * 1.4f) * h * 0.42f * env
                if (i == 0) wave.moveTo(x, y) else wave.lineTo(x, y)
            }
            drawPath(wave, color = primary, style = Stroke(width = effRadius * 0.09f, cap = StrokeCap.Round))
        }

        EyeShapeStyle.STAR_ORBIT -> {
            // 26. Glowing 5-point star inside ring
            val r = effRadius * 1.04f
            drawCircle(color = secondary.copy(alpha = 0.7f), radius = r, center = center, style = Stroke(width = effRadius * 0.08f))
            drawFivePointStar(pupilCenter, effRadius * 0.68f * hScale.coerceAtMost(1f), primary)
        }

        EyeShapeStyle.LIGHTNING_STORM -> {
            // 27. Jagged electric lightning inside almond frame
            val w = effRadius * 1.8f
            val h = effRadius * 1.15f * hScale
            val almond = Path().apply {
                moveTo(center.x - w / 2f, center.y)
                quadraticTo(center.x, center.y - h, center.x + w / 2f, center.y)
                quadraticTo(center.x, center.y + h, center.x - w / 2f, center.y)
                close()
            }
            drawPath(almond, color = primary, style = Stroke(width = effRadius * 0.09f))
            val bolt = Path().apply {
                moveTo(pupilCenter.x + effRadius * 0.15f, center.y - h * 0.65f)
                lineTo(pupilCenter.x - effRadius * 0.25f, center.y)
                lineTo(pupilCenter.x + effRadius * 0.15f, center.y + h * 0.05f)
                lineTo(pupilCenter.x - effRadius * 0.15f, center.y + h * 0.65f)
            }
            drawPath(bolt, color = secondary, style = Stroke(width = effRadius * 0.14f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        EyeShapeStyle.COOL_VISOR -> {
            // 28. Sharp angular geometric cyan visor wedges
            val w = effRadius * 1.9f
            val h = effRadius * 0.95f * hScale
            val tilt = if (isLeftEye) 1f else -1f
            val visor = Path().apply {
                moveTo(center.x - w * 0.5f, center.y - h * 0.45f * tilt)
                lineTo(center.x + w * 0.5f, center.y + h * 0.25f * tilt)
                lineTo(center.x + w * 0.4f, center.y + h * 0.65f)
                lineTo(center.x - w * 0.42f, center.y + h * 0.45f)
                close()
            }
            drawPath(visor, brush = Brush.horizontalGradient(listOf(primary, secondary)))
        }

        EyeShapeStyle.HEART_CUTE -> {
            // 29. Pink heart eyes + blush ///
            drawHeart(pupilCenter, effRadius * 1.15f * hScale.coerceAtMost(1.1f), primary)
            drawCircle(color = Color.White.copy(alpha = 0.7f), radius = effRadius * 0.15f, center = pupilCenter + Offset(-effRadius * 0.25f, -effRadius * 0.22f))
            drawBlushMarks(center + Offset(if (isLeftEye) -effRadius * 0.55f else effRadius * 0.55f, effRadius * 0.98f), effRadius * 0.28f, secondary)
        }

        EyeShapeStyle.CUSTOM_GEAR -> {
            // 30. Mechanical gear cog inside segmented HUD
            val r = effRadius * 1.05f
            drawCircle(color = primary.copy(alpha = 0.65f), radius = r, center = center, style = Stroke(width = effRadius * 0.09f))
            rotate(degrees = timeSec * 36f * (if (isLeftEye) 1f else -1f), pivot = pupilCenter) {
                val teeth = 8
                val gearR = effRadius * 0.58f * hScale.coerceAtMost(1f)
                drawCircle(color = primary, radius = gearR * 0.72f, center = pupilCenter, style = Stroke(width = effRadius * 0.18f))
                for (i in 0 until teeth) {
                    val a = i * (360f / teeth) * PI.toFloat() / 180f
                    drawLine(
                        color = secondary,
                        start = pupilCenter + Offset(cos(a) * gearR * 0.6f, sin(a) * gearR * 0.6f),
                        end = pupilCenter + Offset(cos(a) * gearR * 1.05f, sin(a) * gearR * 1.05f),
                        strokeWidth = effRadius * 0.16f,
                        cap = StrokeCap.Butt
                    )
                }
            }
        }
    }

    // Expressive eyebrow overlay
    if (mood == RobotMood.ANGRY || mood == RobotMood.SAD || mood == RobotMood.CONFUSED || mood == RobotMood.CURIOUS) {
        val browY = center.y - effRadius * 1.18f * expressionIntensity
        val innerLift = when (mood) {
            RobotMood.ANGRY -> effRadius * 0.35f
            RobotMood.SAD -> -effRadius * 0.32f
            RobotMood.CURIOUS -> if (isLeftEye) -effRadius * 0.25f else effRadius * 0.05f
            RobotMood.CONFUSED -> if (isLeftEye) -effRadius * 0.28f else effRadius * 0.22f
            else -> 0f
        }
        val startX = center.x - effRadius * 0.78f
        val endX = center.x + effRadius * 0.78f
        val startY = if (isLeftEye) browY - innerLift * 0.5f else browY + innerLift
        val endY = if (isLeftEye) browY + innerLift else browY - innerLift * 0.5f
        drawLine(
            color = primary.copy(alpha = 0.85f),
            start = Offset(startX, startY),
            end = Offset(endX, endY),
            strokeWidth = effRadius * 0.13f,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawBlushMarks(center: Offset, size: Float, color: Color) {
    for (i in -1..1) {
        val x = center.x + i * size * 0.45f
        drawLine(
            color = color.copy(alpha = 0.8f),
            start = Offset(x - size * 0.15f, center.y + size * 0.25f),
            end = Offset(x + size * 0.15f, center.y - size * 0.25f),
            strokeWidth = size * 0.18f,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawHeart(center: Offset, size: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y + size * 0.65f)
        cubicTo(
            center.x - size * 1.15f, center.y - size * 0.05f,
            center.x - size * 0.65f, center.y - size * 0.95f,
            center.x, center.y - size * 0.35f
        )
        cubicTo(
            center.x + size * 0.65f, center.y - size * 0.95f,
            center.x + size * 1.15f, center.y - size * 0.05f,
            center.x, center.y + size * 0.65f
        )
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawFivePointStar(center: Offset, radius: Float, color: Color) {
    val path = Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) radius else radius * 0.44f
        val angle = (-90f + i * 36f) * PI.toFloat() / 180f
        val pt = Offset(center.x + cos(angle) * r, center.y + sin(angle) * r)
        if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
    }
    path.close()
    drawPath(path, color = color)
}
