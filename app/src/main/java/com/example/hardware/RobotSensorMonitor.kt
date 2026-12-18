package com.example.hardware

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.sqrt

class RobotSensorMonitor(context: Context) : SensorEventListener {
    private val sensorManager: SensorManager? = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    var onShakeDetected: (() -> Unit)? = null
    var onTiltChanged: ((x: Float, y: Float) -> Unit)? = null

    private var shakeEnabled = true
    private var tiltEnabled = true
    private var lastShakeAtMs = 0L

    fun start() {
        runCatching {
            val sm = sensorManager ?: return
            accelerometer?.let {
                sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
            }
        }
    }

    fun stop() {
        runCatching {
            sensorManager?.unregisterListener(this)
        }
    }

    fun updateConfig(shake: Boolean, tilt: Boolean) {
        shakeEnabled = shake
        tiltEnabled = tilt
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val values = event.values
        if (values.size < 3) return
        val ax = values[0]
        val ay = values[1]
        val az = values[2]

        if (tiltEnabled) {
            val normX = (-ax / 9.8f).coerceIn(-1f, 1f)
            val normY = ((ay - 5f) / 9.8f).coerceIn(-1f, 1f)
            onTiltChanged?.invoke(normX, normY)
        }

        if (shakeEnabled) {
            val gForce = sqrt((ax * ax + ay * ay + az * az).toDouble()) / SensorManager.GRAVITY_EARTH
            val now = System.currentTimeMillis()
            if (gForce > 2.35 && now - lastShakeAtMs > 1800L) {
                lastShakeAtMs = now
                onShakeDetected?.invoke()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
