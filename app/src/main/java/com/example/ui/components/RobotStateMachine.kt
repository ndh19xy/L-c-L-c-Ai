package com.example.ui.components

import com.example.domain.model.RobotFacePose
import com.example.domain.model.RobotMood
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class RobotStateMachine(private val scope: CoroutineScope) {

    private val _mood = MutableStateFlow(RobotMood.IDLE)
    val mood: StateFlow<RobotMood> = _mood.asStateFlow()

    private val _pose = MutableStateFlow(RobotFacePose())
    val pose: StateFlow<RobotFacePose> = _pose.asStateFlow()

    private val _isRenderingActive = MutableStateFlow(true)
    val isRenderingActive: StateFlow<Boolean> = _isRenderingActive.asStateFlow()

    private var loopJob: Job? = null
    private var moodRevertJob: Job? = null
    private var lastInteractionMs = System.currentTimeMillis()
    private var autoSleepAfterSec = 90
    private var targetIdleFps = 24
    private var targetActiveFps = 60
    private var sensorTiltX = 0f
    private var sensorTiltY = 0f
    private var useTiltGaze = true
    private var blinkSpeedMultiplier = 1.0f

    private var targetGazeX = 0f
    private var targetGazeY = 0f
    private var nextSaccadeAtMs = 0L
    private var nextBlinkAtMs = System.currentTimeMillis() + 2600L
    private var blinkEndMs = 0L

    fun start() {
        if (loopJob?.isActive == true) return
        loopJob = scope.launch {
            var phase = 0f
            while (isActive) {
                if (!_isRenderingActive.value) {
                    delay(200)
                    continue
                }
                val currentMood = _mood.value
                val fps = when (currentMood) {
                    RobotMood.SLEEPING -> 10
                    RobotMood.IDLE, RobotMood.LOW_BATTERY, RobotMood.OFFLINE -> targetIdleFps
                    else -> targetActiveFps
                }.coerceIn(8, 60)
                val frameDelayMs = (1000L / fps).coerceAtLeast(16L)

                val now = System.currentTimeMillis()
                phase = (phase + (frameDelayMs / 3200f)) % 1f
                val breath = ((sin(phase * 2f * PI.toFloat()) + 1f) * 0.5f)

                // Auto-sleep check
                if (currentMood == RobotMood.IDLE && autoSleepAfterSec > 0 &&
                    now - lastInteractionMs > autoSleepAfterSec * 1000L
                ) {
                    _mood.value = RobotMood.SLEEPING
                }

                // Autonomous saccades when idle/curious/listening/agent stages
                if (now >= nextSaccadeAtMs) {
                    when (currentMood) {
                        RobotMood.IDLE, RobotMood.CURIOUS -> {
                            val roll = Random.nextFloat()
                            if (roll < 0.35f) {
                                targetGazeX = 0f
                                targetGazeY = 0f
                            } else {
                                targetGazeX = (Random.nextFloat() * 1.4f) - 0.7f
                                targetGazeY = (Random.nextFloat() * 0.8f) - 0.4f
                            }
                            nextSaccadeAtMs = now + Random.nextLong(1400L, 4200L)
                        }
                        RobotMood.THINKING, RobotMood.PLANNING -> {
                            targetGazeX = if (Random.nextBoolean()) 0.55f else -0.55f
                            targetGazeY = -0.45f
                            nextSaccadeAtMs = now + 950L
                        }
                        RobotMood.READING -> {
                            // Left-to-right reading scan motion
                            targetGazeX = if (targetGazeX >= 0.45f) -0.55f else (targetGazeX + 0.35f)
                            targetGazeY = 0.2f
                            nextSaccadeAtMs = now + 520L
                        }
                        RobotMood.SEARCHING, RobotMood.EXECUTING -> {
                            targetGazeX = (Random.nextFloat() * 1.2f) - 0.6f
                            targetGazeY = (Random.nextFloat() * 0.6f) - 0.3f
                            nextSaccadeAtMs = now + 700L
                        }
                        else -> {
                            targetGazeX = 0f
                            targetGazeY = 0f
                            nextSaccadeAtMs = now + 1500L
                        }
                    }
                }

                // Autonomous random blink (controlled by blinkSpeedMultiplier)
                var blink = 0f
                val speedFactor = blinkSpeedMultiplier.coerceIn(0.4f, 2.2f)
                if (currentMood == RobotMood.SLEEPING) {
                    blink = 1f
                } else if (now >= nextBlinkAtMs) {
                    blinkEndMs = now + (170L / speedFactor).toLong().coerceAtLeast(80L)
                    val doubleBlink = Random.nextFloat() < 0.22f
                    val baseWait = Random.nextLong(2400L, 5800L)
                    nextBlinkAtMs = now + if (doubleBlink) 280L else (baseWait / speedFactor).toLong()
                }
                if (currentMood != RobotMood.SLEEPING && now < blinkEndMs) {
                    val dur = (170f / speedFactor).coerceAtLeast(80f)
                    val remaining = (blinkEndMs - now).toFloat() / dur
                    blink = sin((1f - remaining) * PI.toFloat()).coerceIn(0f, 1f)
                }

                val combinedGazeX = ((if (useTiltGaze && currentMood == RobotMood.IDLE)
                    targetGazeX * 0.55f + sensorTiltX * 0.65f else targetGazeX)).coerceIn(-1f, 1f)
                val combinedGazeY = ((if (useTiltGaze && currentMood == RobotMood.IDLE)
                    targetGazeY * 0.55f + sensorTiltY * 0.65f else targetGazeY)).coerceIn(-1f, 1f)

                val squint = when (currentMood) {
                    RobotMood.HAPPY, RobotMood.SUCCESS -> 0.55f
                    RobotMood.ANGRY -> 0.45f
                    RobotMood.LOW_BATTERY, RobotMood.SAD -> 0.35f
                    RobotMood.LISTENING, RobotMood.WAITING_APPROVAL -> 0.1f
                    else -> 0f
                }

                _pose.update { old ->
                    old.copy(
                        gazeX = old.gazeX + (combinedGazeX - old.gazeX) * 0.22f,
                        gazeY = old.gazeY + (combinedGazeY - old.gazeY) * 0.22f,
                        blinkProgress = blink,
                        breathPhase = breath,
                        squintAmount = squint
                    )
                }
                delay(frameDelayMs)
            }
        }
    }

    fun setRenderingActive(active: Boolean) {
        _isRenderingActive.value = active
    }

    fun configurePerformance(
        idleFps: Int,
        activeFps: Int,
        sleepAfterSec: Int,
        tiltEnabled: Boolean,
        blinkSpeed: Float = 1.0f
    ) {
        targetIdleFps = idleFps
        targetActiveFps = activeFps
        autoSleepAfterSec = sleepAfterSec
        useTiltGaze = tiltEnabled
        blinkSpeedMultiplier = blinkSpeed
    }

    fun updateSensorTilt(x: Float, y: Float) {
        sensorTiltX = x.coerceIn(-1f, 1f)
        sensorTiltY = y.coerceIn(-1f, 1f)
    }

    fun updateVoiceAmplitude(amplitude: Float) {
        _pose.update { it.copy(mouthOpenness = amplitude.coerceIn(0f, 1f)) }
    }

    fun transitionTo(newMood: RobotMood, autoRevertAfterMs: Long? = null) {
        lastInteractionMs = System.currentTimeMillis()
        moodRevertJob?.cancel()
        _mood.value = newMood
        if (newMood != RobotMood.SPEAKING) {
            _pose.update { it.copy(mouthOpenness = 0f) }
        }
        if (autoRevertAfterMs != null) {
            moodRevertJob = scope.launch {
                delay(autoRevertAfterMs)
                if (_mood.value == newMood) {
                    _mood.value = RobotMood.IDLE
                }
            }
        }
    }

    fun wakeUp() {
        lastInteractionMs = System.currentTimeMillis()
        if (_mood.value == RobotMood.SLEEPING) {
            transitionTo(RobotMood.WAKING, autoRevertAfterMs = 900L)
        }
    }

    fun markInteraction() {
        lastInteractionMs = System.currentTimeMillis()
        if (_mood.value == RobotMood.SLEEPING) {
            wakeUp()
        }
    }
}
