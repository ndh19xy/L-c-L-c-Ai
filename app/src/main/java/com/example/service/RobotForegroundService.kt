package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class RobotForegroundService : Service() {

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                _isServiceRunning.value = false
                _isMicMuted.value = true
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_MIC -> {
                _isMicMuted.value = !_isMicMuted.value
            }
            else -> {
                val robotName = intent?.getStringExtra(EXTRA_ROBOT_NAME) ?: "Lạc Lạc"
                _robotName = robotName
                _isMicMuted.value = intent?.getBooleanExtra(EXTRA_START_MUTED, false) ?: false
            }
        }

        val hasMicPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasMicPerm) {
            _isServiceRunning.value = false
            stopSelf()
            return START_NOT_STICKY
        }

        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notif)
        }
        _isServiceRunning.value = true
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        _isServiceRunning.value = false
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val toggleMicIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, RobotForegroundService::class.java).apply { action = ACTION_TOGGLE_MIC },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, RobotForegroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val muted = _isMicMuted.value
        val body = if (muted) {
            getString(R.string.fgs_standby_body)
        } else {
            getString(R.string.fgs_listening_body)
        }
        val micActionTitle = if (muted) {
            getString(R.string.action_unmute_mic)
        } else {
            getString(R.string.action_mute_mic)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.fgs_listening_title, _robotName))
            .setContentText(body)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .addAction(0, micActionTitle, toggleMicIntent)
            .addAction(0, "Dừng", stopIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "vmc_robot_fgs"
        private const val NOTIFICATION_ID = 7001
        const val ACTION_TOGGLE_MIC = "com.example.action.TOGGLE_MIC"
        const val ACTION_STOP = "com.example.action.STOP_FGS"
        const val EXTRA_ROBOT_NAME = "extra_robot_name"
        const val EXTRA_START_MUTED = "extra_start_muted"

        private var _robotName = "Lạc Lạc"
        private val _isServiceRunning = MutableStateFlow(false)
        val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

        private val _isMicMuted = MutableStateFlow(false)
        val isMicMuted: StateFlow<Boolean> = _isMicMuted.asStateFlow()

        fun start(context: Context, robotName: String, startMuted: Boolean = false) {
            val intent = Intent(context, RobotForegroundService::class.java).apply {
                putExtra(EXTRA_ROBOT_NAME, robotName)
                putExtra(EXTRA_START_MUTED, startMuted)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, RobotForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching {
                    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                    if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                        val ch = NotificationChannel(
                            CHANNEL_ID,
                            context.getString(R.string.notif_channel_robot_name),
                            NotificationManager.IMPORTANCE_LOW
                        ).apply {
                            description = context.getString(R.string.notif_channel_robot_desc)
                        }
                        nm.createNotificationChannel(ch)
                    }
                }
            }
        }
    }
}
