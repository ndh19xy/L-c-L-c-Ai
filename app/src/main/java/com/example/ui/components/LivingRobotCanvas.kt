package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.example.domain.model.EyeThemeCatalog
import com.example.domain.model.FaceCustomization
import com.example.domain.model.MouthStyle
import com.example.domain.model.ParticleStyle
import com.example.domain.model.RobotFacePose
import com.example.domain.model.RobotMood
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
fun LivingRobotCanvas(
    mood: RobotMood,
    pose: RobotFacePose,
    customization: FaceCustomization,
    robotName: String,
    modifier: Modifier = Modifier,
    burnInShiftEnabled: Boolean = false,
    nightDimAlpha: Float = 1f,
    interactive: Boolean = true,
    onTapFace: () -> Unit = {},
    onDoubleTapFace: () -> Unit = {},
    onLongPressFace: () -> Unit = {}
) {
    val preset = remember(customization.themeId) {
        EyeThemeCatalog.findById(customization.themeId)
    }

    val reducedMotion = com.example.ui.theme.LocalReducedMotion.current
    val leftEyePrimary = remember(customization.customEyeColorHex, preset) {
        customization.customEyeColorHex?.let { Color(it) } ?: preset.primaryColor
    }
    val rightEyePrimary = remember(customization.rightEyeColorHex, customization.customEyeColorHex, preset) {
        customization.rightEyeColorHex?.let { Color(it) } ?: leftEyePrimary
    }
    val eyeSecondary = preset.secondaryColor
    val bgColor = remember(customization.customBackgroundHex, preset) {
        customization.customBackgroundHex?.let { Color(it) } ?: preset.backgroundColor
    }

    // Smooth spring-damped transitions between moods & blinks
    val smoothGazeX by animateFloatAsState(
        targetValue = (pose.gazeX + customization.gazeOffsetX).coerceIn(-1f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.82f),
        label = "gazeX"
    )
    val smoothGazeY by animateFloatAsState(
        targetValue = (pose.gazeY + customization.gazeOffsetY).coerceIn(-1f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.82f),
        label = "gazeY"
    )
    val smoothBlink by animateFloatAsState(
        targetValue = pose.blinkProgress,
        animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = 0.9f),
        label = "blink"
    )
    val smoothMouth by animateFloatAsState(
        targetValue = if (mood == RobotMood.SPEAKING) pose.mouthOpenness else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.72f),
        label = "mouth"
    )

    var animTimeSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(customization.animationSpeed, preset.animationCadence, mood, reducedMotion) {
        val stepMs = when {
            reducedMotion -> 120L
            mood == RobotMood.SLEEPING -> 100L
            else -> 32L
        }
        val speedScale = if (reducedMotion) 0.35f else customization.animationSpeed
        while (isActive) {
            animTimeSec += (stepMs / 1000f) * speedScale * preset.animationCadence
            delay(stepMs)
        }
    }

    val gestureMod = if (interactive) {
        Modifier.pointerInput(Unit) {
            detectTapGestures(
                onTap = { onTapFace() },
                onDoubleTap = { onDoubleTapFace() },
                onLongPress = { onLongPressFace() }
            )
        }
    } else {
        Modifier
    }

    BoxWithConstraints(
        modifier = modifier
            .semantics {
                contentDescription = "Khuôn mặt robot $robotName, trạng thái ${mood.displayNameVi}"
                role = Role.Button
            }
            .then(gestureMod)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Pure AMOLED or custom tinted background
            drawRect(color = bgColor)

            val minDim = min(size.width, size.height)
            val brightness = (customization.brightness * nightDimAlpha).coerceIn(0.15f, 1f)

            // Subtle OLED burn-in pixel shift (slow Lissajous drift +/- 10px)
            val burnShift = if (burnInShiftEnabled) {
                Offset(
                    x = sin(animTimeSec * 0.15f) * (minDim * 0.015f),
                    y = cos(animTimeSec * 0.11f) * (minDim * 0.015f)
                )
            } else {
                Offset.Zero
            }

            // Breathing scale
            val breathScale = 1f + (pose.breathPhase - 0.5f) * 0.035f
            val baseEyeRadius = minDim * 0.145f * customization.eyeScale * breathScale
            val halfSpacing = minDim * 0.21f * customization.eyeSpacing

            val faceCenter = Offset(size.width * 0.5f, size.height * 0.46f) + burnShift
            val leftEyeCenter = Offset(faceCenter.x - halfSpacing, faceCenter.y)
            val rightEyeCenter = Offset(faceCenter.x + halfSpacing, faceCenter.y)

            // Ambient particles (disabled in SLEEPING, NONE, or reducedMotion)
            if (customization.particleStyle != ParticleStyle.NONE && mood != RobotMood.SLEEPING && !reducedMotion) {
                drawAmbientParticles(
                    style = customization.particleStyle,
                    center = faceCenter,
                    radius = minDim * 0.45f,
                    primary = leftEyePrimary.copy(alpha = leftEyePrimary.alpha * brightness),
                    secondary = eyeSecondary.copy(alpha = eyeSecondary.alpha * brightness),
                    timeSec = animTimeSec
                )
            }

            // Listening / Thinking / Agent Execution / Model Loading halo ring around face
            if (mood == RobotMood.LISTENING ||
                mood == RobotMood.THINKING ||
                mood == RobotMood.PLANNING ||
                mood == RobotMood.READING ||
                mood == RobotMood.SEARCHING ||
                mood == RobotMood.EXECUTING ||
                mood == RobotMood.WAITING_APPROVAL ||
                mood == RobotMood.LOADING_MODEL
            ) {
                val pulseR = minDim * (0.40f + 0.03f * sin(animTimeSec * 4.5f))
                val ringAccent = when (mood) {
                    RobotMood.WAITING_APPROVAL -> Color(0xFFFFB020)
                    RobotMood.LOADING_MODEL -> Color(0xFF9D6BFF)
                    RobotMood.EXECUTING -> Color(0xFF00E5A3)
                    else -> rightEyePrimary
                }
                drawCircle(
                    brush = Brush.sweepGradient(
                        listOf(
                            Color.Transparent,
                            leftEyePrimary.copy(alpha = 0.45f * brightness),
                            ringAccent.copy(alpha = 0.60f * brightness),
                            Color.Transparent
                        )
                    ),
                    radius = pulseR,
                    center = faceCenter,
                    style = Stroke(width = minDim * 0.008f)
                )
            }

            val openFactor = (1f - smoothBlink - pose.squintAmount * 0.25f).coerceIn(0f, 1f)
            val gazeOffset = Offset(smoothGazeX, smoothGazeY)
            val litLeftPrimary = leftEyePrimary.copy(alpha = brightness)
            val litRightPrimary = rightEyePrimary.copy(alpha = brightness)
            val litSecondary = eyeSecondary.copy(alpha = brightness)
            val glow = customization.glowIntensity * preset.glowStrength * brightness
            val pupilEyeRadius = baseEyeRadius * (0.78f + 0.22f * customization.pupilScale)

            drawDistinctEye(
                style = preset.shapeStyle,
                center = leftEyeCenter,
                baseRadius = pupilEyeRadius,
                isLeftEye = true,
                mood = mood,
                primary = litLeftPrimary,
                secondary = litSecondary,
                gazeOffset = gazeOffset,
                openFactor = openFactor,
                glowStrength = glow,
                timeSec = animTimeSec,
                expressionIntensity = customization.expressionIntensity
            )

            drawDistinctEye(
                style = preset.shapeStyle,
                center = rightEyeCenter,
                baseRadius = pupilEyeRadius,
                isLeftEye = false,
                mood = mood,
                primary = litRightPrimary,
                secondary = litSecondary,
                gazeOffset = gazeOffset,
                openFactor = openFactor,
                glowStrength = glow,
                timeSec = animTimeSec,
                expressionIntensity = customization.expressionIntensity
            )

            // Cheek Blush (when enabled and awake)
            if (customization.showBlush && mood != RobotMood.SLEEPING && mood != RobotMood.ANGRY) {
                val blushColor = Color(0xFFFF6B9D).copy(alpha = (0.18f + (if (mood == RobotMood.HAPPY) 0.14f else 0f)) * brightness)
                drawOval(
                    color = blushColor,
                    topLeft = Offset(leftEyeCenter.x - baseEyeRadius * 0.75f, leftEyeCenter.y + baseEyeRadius * 0.85f),
                    size = Size(baseEyeRadius * 0.9f, baseEyeRadius * 0.36f)
                )
                drawOval(
                    color = blushColor,
                    topLeft = Offset(rightEyeCenter.x - baseEyeRadius * 0.15f, rightEyeCenter.y + baseEyeRadius * 0.85f),
                    size = Size(baseEyeRadius * 0.9f, baseEyeRadius * 0.36f)
                )
            }

            // Mouth rendering
            if (customization.showMouth) {
                val mouthCenter = Offset(faceCenter.x, faceCenter.y + baseEyeRadius * 1.48f)
                drawRobotMouth(
                    style = customization.mouthStyle,
                    center = mouthCenter,
                    width = minDim * 0.22f * customization.eyeScale,
                    mood = mood,
                    openness = smoothMouth,
                    primary = litLeftPrimary,
                    secondary = litSecondary,
                    timeSec = animTimeSec
                )
            }

            // Optional Sound Wave equalizer bar when speaking/listening
            if (customization.showSoundWave && (mood == RobotMood.SPEAKING || mood == RobotMood.LISTENING)) {
                val waveCenterY = faceCenter.y + baseEyeRadius * 2.15f
                val bars = 11
                val barSpan = minDim * 0.34f
                val step = barSpan / bars
                for (i in 0 until bars) {
                    val x = faceCenter.x - barSpan * 0.5f + i * step + step * 0.5f
                    val amp = if (mood == RobotMood.SPEAKING) {
                        0.25f + smoothMouth * 0.75f * ((sin(animTimeSec * 15f + i * 0.9f) + 1f) * 0.5f)
                    } else {
                        0.20f + 0.35f * ((sin(animTimeSec * 8f + i * 0.7f) + 1f) * 0.5f)
                    }
                    val bh = (minDim * 0.055f) * amp
                    drawLine(
                        color = (if (i % 2 == 0) litLeftPrimary else litRightPrimary).copy(alpha = 0.65f),
                        start = Offset(x, waveCenterY - bh * 0.5f),
                        end = Offset(x, waveCenterY + bh * 0.5f),
                        strokeWidth = (step * 0.38f).coerceAtLeast(3f),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Sleep "Zzz" indicator
            if (mood == RobotMood.SLEEPING) {
                val drift = (animTimeSec * 0.5f) % 1f
                for (i in 0..2) {
                    val alpha = (1f - ((drift + i * 0.33f) % 1f)) * 0.6f * brightness
                    val pos = rightEyeCenter + Offset(
                        x = baseEyeRadius * (0.9f + i * 0.45f),
                        y = -baseEyeRadius * (0.8f + ((drift + i * 0.33f) % 1f) * 1.2f)
                    )
                    drawCircle(
                        color = litSecondary.copy(alpha = alpha),
                        radius = minDim * (0.012f + i * 0.004f),
                        center = pos
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawAmbientParticles(
    style: ParticleStyle,
    center: Offset,
    radius: Float,
    primary: Color,
    secondary: Color,
    timeSec: Float
) {
    val count = 12
    for (i in 0 until count) {
        val angle = (i * (2f * PI.toFloat() / count)) + timeSec * (0.18f + (i % 3) * 0.07f)
        val dist = radius * (0.62f + 0.32f * sin(timeSec * 0.9f + i))
        val pt = center + Offset(cos(angle) * dist, sin(angle) * dist * 0.78f)
        val col = if (i % 2 == 0) primary else secondary
        val alpha = 0.25f + 0.35f * ((sin(timeSec * 2.2f + i) + 1f) * 0.5f)

        when (style) {
            ParticleStyle.STAR_DUST, ParticleStyle.MAGIC_ORBS -> {
                drawCircle(color = col.copy(alpha = alpha), radius = 3.5f + (i % 3) * 1.5f, center = pt)
            }
            ParticleStyle.CYBER_SPARKS -> {
                drawRect(
                    color = col.copy(alpha = alpha),
                    topLeft = pt,
                    size = Size(8f, 3f)
                )
            }
            ParticleStyle.EMBER_GLOW -> {
                val rise = ((timeSec * 40f + i * 27f) % radius)
                val emberPt = Offset(center.x + cos(i * 1.7f) * radius * 0.8f, center.y + radius * 0.5f - rise)
                drawCircle(color = col.copy(alpha = alpha), radius = 4.5f, center = emberPt)
            }
            ParticleStyle.FROST_FLAKES -> {
                val fall = ((timeSec * 25f + i * 31f) % radius)
                val flakePt = Offset(center.x + sin(i * 2.1f) * radius * 0.85f, center.y - radius * 0.55f + fall)
                drawCircle(color = Color.White.copy(alpha = alpha * 0.85f), radius = 3.5f, center = flakePt)
            }
            ParticleStyle.NONE -> Unit
        }
    }
}

private fun DrawScope.drawRobotMouth(
    style: MouthStyle,
    center: Offset,
    width: Float,
    mood: RobotMood,
    openness: Float,
    primary: Color,
    secondary: Color,
    timeSec: Float
) {
    if (mood == RobotMood.SLEEPING) {
        drawLine(
            color = primary.copy(alpha = 0.45f),
            start = Offset(center.x - width * 0.22f, center.y),
            end = Offset(center.x + width * 0.22f, center.y),
            strokeWidth = 5f,
            cap = StrokeCap.Round
        )
        return
    }

    when (style) {
        MouthStyle.ROUNDED_SMILE -> {
            val curveDir = when (mood) {
                RobotMood.SAD, RobotMood.LOW_BATTERY, RobotMood.ERROR -> -1f
                RobotMood.ANGRY -> -0.6f
                else -> 1f
            }
            if (mood == RobotMood.SPEAKING && openness > 0.08f) {
                val h = width * (0.14f + openness * 0.36f)
                drawOval(
                    brush = Brush.verticalGradient(listOf(primary, secondary)),
                    topLeft = Offset(center.x - width * 0.36f, center.y - h * 0.5f),
                    size = Size(width * 0.72f, h)
                )
            } else if (mood == RobotMood.SURPRISED) {
                drawCircle(
                    color = primary,
                    radius = width * 0.16f,
                    center = center,
                    style = Stroke(width = 6f)
                )
            } else {
                val path = Path().apply {
                    moveTo(center.x - width * 0.4f, center.y)
                    quadraticTo(
                        center.x,
                        center.y + width * 0.28f * curveDir,
                        center.x + width * 0.4f,
                        center.y
                    )
                }
                drawPath(path, color = primary, style = Stroke(width = 7f, cap = StrokeCap.Round))
            }
        }

        MouthStyle.WAVE_EQUALIZER -> {
            val bars = 7
            val spacing = width / bars
            for (i in 0 until bars) {
                val x = center.x - width * 0.42f + i * spacing
                val wave = if (mood == RobotMood.SPEAKING) {
                    0.22f + openness * (0.4f + 0.55f * ((sin(timeSec * 14f + i * 1.1f) + 1f) * 0.5f))
                } else if (mood == RobotMood.LISTENING || mood == RobotMood.THINKING) {
                    0.18f + 0.22f * ((sin(timeSec * 6f + i * 0.9f) + 1f) * 0.5f)
                } else {
                    0.12f
                }
                val barH = width * 0.42f * wave
                drawLine(
                    color = if (i % 2 == 0) primary else secondary,
                    start = Offset(x, center.y - barH * 0.5f),
                    end = Offset(x, center.y + barH * 0.5f),
                    strokeWidth = (spacing * 0.52f).coerceAtLeast(4f),
                    cap = StrokeCap.Round
                )
            }
        }

        MouthStyle.CAT_W -> {
            val path = Path().apply {
                moveTo(center.x - width * 0.42f, center.y - width * 0.04f)
                quadraticTo(center.x - width * 0.21f, center.y + width * 0.18f, center.x, center.y)
                quadraticTo(center.x + width * 0.21f, center.y + width * 0.18f, center.x + width * 0.42f, center.y - width * 0.04f)
            }
            drawPath(path, color = primary, style = Stroke(width = 6f, cap = StrokeCap.Round))
            if (mood == RobotMood.SPEAKING && openness > 0.15f) {
                drawCircle(
                    color = secondary.copy(alpha = 0.85f),
                    radius = width * 0.12f * openness,
                    center = Offset(center.x, center.y + width * 0.16f)
                )
            }
        }

        MouthStyle.PIXEL_BAR -> {
            val blocks = 6
            val step = width / blocks
            for (i in 0 until blocks) {
                val active = if (mood == RobotMood.SPEAKING) {
                    ((sin(timeSec * 12f + i) + 1f) * 0.5f) < (0.25f + openness)
                } else true
                if (active) {
                    drawRect(
                        color = primary,
                        topLeft = Offset(center.x - width * 0.48f + i * step, center.y - 4f),
                        size = Size(step * 0.72f, 8f)
                    )
                }
            }
        }

        MouthStyle.MINIMAL_LINE -> {
            val lineW = width * (0.5f + openness * 0.35f)
            drawLine(
                color = primary.copy(alpha = 0.85f),
                start = Offset(center.x - lineW * 0.5f, center.y),
                end = Offset(center.x + lineW * 0.5f, center.y),
                strokeWidth = 5f + openness * 5f,
                cap = StrokeCap.Round
            )
        }
    }
}
