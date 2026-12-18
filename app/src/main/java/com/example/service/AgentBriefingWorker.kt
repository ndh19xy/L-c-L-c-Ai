package com.example.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Configuration
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.R
import com.example.VmcRobotApp
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class AgentBriefingWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? VmcRobotApp ?: return Result.success()
        val container = app.container
        val config = container.prefs.configFlow.first()
        if (!config.agent.autonomousEnabled) return Result.success()

        val summary = container.agentCore.runProactiveCycle(
            config = config,
            telemetry = container.telemetryMonitor.telemetry.value,
            forceRefresh = false
        )

        if (summary.newInsightsCount > 0 && config.agent.proactiveNotificationsEnabled) {
            val headline = summary.highPriorityHeadline
                ?: "Lạc Lạc có ${summary.newInsightsCount} gợi ý chủ động mới cho ${config.personality.userAddress}."
            postProactiveNotification(headline)
        }
        return Result.success()
    }

    private fun postProactiveNotification(body: String) {
        ReminderWorker.ensureReminderChannel(applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val notif = NotificationCompat.Builder(applicationContext, ReminderWorker.CHANNEL_REMINDERS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Lac Lac Agent Core")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(applicationContext).notify(202612, notif)
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "lac_lac_agent_proactive_cycle"

        fun schedulePeriodic(context: Context) {
            runCatching {
                if (!WorkManager.isInitialized()) {
                    WorkManager.initialize(
                        context.applicationContext,
                        Configuration.Builder().build()
                    )
                }
                val req = PeriodicWorkRequestBuilder<AgentBriefingWorker>(6, TimeUnit.HOURS).build()
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    req
                )
            }
        }
    }
}
