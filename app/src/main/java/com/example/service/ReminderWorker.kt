package com.example.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.R

class ReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val title = inputData.getString(KEY_TITLE) ?: "Lời nhắc từ Lạc Lạc"
        ensureReminderChannel(applicationContext)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return Result.success()
        }

        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_REMINDERS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Nhắc nhở từ Lạc Lạc AI")
            .setContentText(title)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(applicationContext)
            .notify((System.currentTimeMillis() % 100000).toInt(), notif)
        return Result.success()
    }

    companion object {
        const val KEY_TITLE = "reminder_title"
        const val CHANNEL_REMINDERS = "vmc_reminders"

        fun ensureReminderChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching {
                    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                    val existing = nm.getNotificationChannel(CHANNEL_REMINDERS)
                    if (existing == null) {
                        val ch = NotificationChannel(
                            CHANNEL_REMINDERS,
                            context.getString(R.string.notif_channel_reminder_name),
                            NotificationManager.IMPORTANCE_HIGH
                        ).apply {
                            description = context.getString(R.string.notif_channel_reminder_desc)
                        }
                        nm.createNotificationChannel(ch)
                    }
                }
            }
        }
    }
}
