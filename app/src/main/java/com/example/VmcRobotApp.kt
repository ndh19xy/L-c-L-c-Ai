package com.example

import android.app.Application
import com.example.agent.AgentTaskCenter
import com.example.agent.LacLacAgentCore
import com.example.data.ai.GeminiApiProvider
import com.example.data.ai.HybridAiRouter
import com.example.data.ai.LocalOfflineBrainProvider
import com.example.data.ai.OpenAiCompatibleProvider
import com.example.data.ai.localengine.CrashRecoveryGuard
import com.example.data.ai.localengine.ModelBenchmarkEngine
import com.example.data.ai.localengine.ModelLifecycleManager
import com.example.data.documents.DocumentImporter
import com.example.data.documents.LocalRagEngine
import com.example.data.local.BackupManager
import com.example.data.local.PreferencesRepository
import com.example.data.local.VmcDatabase
import com.example.data.models.OfflineModelManager
import com.example.domain.model.RobotConfig
import com.example.hardware.DeviceTelemetryMonitor
import com.example.hardware.RobotSensorMonitor
import com.example.service.AgentBriefingWorker
import com.example.service.ReminderWorker
import com.example.service.RobotForegroundService
import com.example.tools.ToolRegistry
import com.example.voice.VoiceEngine
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppContainer(
    val app: Application,
    val crashRecoveryGuard: CrashRecoveryGuard = CrashRecoveryGuard(app)
) {
    private val appExceptionHandler = CoroutineExceptionHandler { _, _ -> }
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + appExceptionHandler)

    val database: VmcDatabase = VmcDatabase.getInstance(app)
    val prefs: PreferencesRepository = PreferencesRepository(app)

    val configState = prefs.configFlow.stateIn(
        scope = appScope,
        started = SharingStarted.Eagerly,
        initialValue = RobotConfig()
    )

    val telemetryMonitor = DeviceTelemetryMonitor(app, appScope).apply { startPolling() }
    val sensorMonitor = RobotSensorMonitor(app)
    val voiceEngine = VoiceEngine(app, appScope)
    val offlineModelManager = OfflineModelManager(app, database.offlineModelDao(), appScope)
    val modelLifecycleManager = ModelLifecycleManager(
        context = app,
        offlineModelDao = database.offlineModelDao(),
        logDao = database.systemLogDao(),
        crashGuard = crashRecoveryGuard
    )
    val modelBenchmarkEngine = ModelBenchmarkEngine(modelLifecycleManager)
    val documentImporter = DocumentImporter(app, database.documentDao())
    val localRagEngine = LocalRagEngine(database.memoryDao(), database.documentDao())
    val backupManager = BackupManager(app, database, prefs)

    val agentCore = LacLacAgentCore(
        projectDao = database.agentProjectDao(),
        insightDao = database.agentInsightDao(),
        memoryDao = database.memoryDao(),
        taskDao = database.taskDao(),
        documentDao = database.documentDao(),
        logDao = database.systemLogDao()
    )

    val toolRegistry = ToolRegistry(
        context = app,
        memoryDao = database.memoryDao(),
        taskDao = database.taskDao(),
        projectDao = database.agentProjectDao(),
        logDao = database.systemLogDao(),
        telemetryProvider = { telemetryMonitor.telemetry.value },
        briefingTrigger = {
            val res = agentCore.runProactiveCycle(
                config = configState.value,
                telemetry = telemetryMonitor.telemetry.value,
                forceRefresh = true
            )
            res.highPriorityHeadline ?: "Đã cập nhật bản tin chủ động mới (${res.newInsightsCount} mục)."
        }
    )

    val geminiProvider = GeminiApiProvider(
        apiKeyProvider = { prefs.getGeminiApiKey() },
        modelNameProvider = { configState.value.ai.geminiModel }
    )

    val openAiProvider = OpenAiCompatibleProvider(
        apiKeyProvider = { prefs.getOpenAiApiKey() },
        providerTypeProvider = { configState.value.ai.providerType },
        baseUrlProvider = { configState.value.ai.openAiBaseUrl },
        modelNameProvider = { configState.value.ai.openAiModel }
    )

    val localOfflineProvider = LocalOfflineBrainProvider(
        configProvider = { configState.value },
        offlineModelDao = database.offlineModelDao(),
        lifecycleManager = modelLifecycleManager
    )

    val hybridRouter = HybridAiRouter(
        geminiProvider = geminiProvider,
        openAiProvider = openAiProvider,
        localOfflineProvider = localOfflineProvider,
        localLifecycleManager = modelLifecycleManager
    )

    val agentTaskCenter = AgentTaskCenter(
        context = app,
        taskRunDao = database.agentTaskRunDao(),
        skillDao = database.agentSkillDao(),
        insightDao = database.agentInsightDao(),
        taskDao = database.taskDao(),
        logDao = database.systemLogDao(),
        localRagEngine = localRagEngine,
        agentCore = agentCore,
        hybridRouter = hybridRouter,
        scope = appScope
    )
}

class VmcRobotApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        if (isInferenceProcess(this)) {
            // Isolated :inference process NEVER initializes Room DB, WorkManager, VoiceEngine, or UI AppContainer.
            return
        }

        val guard = CrashRecoveryGuard(this)
        val crashState = guard.onAppStartupBegin()
        guard.installUncaughtExceptionHandlerIfNeeded()

        RobotForegroundService.ensureChannel(this)
        ReminderWorker.ensureReminderChannel(this)
        container = AppContainer(this, guard)

        // Never auto-load any local model on startup. Update UI selection only from DataStore,
        // and defer safe background housekeeping onto IO unless booted in Safe Mode.
        container.appScope.launch(Dispatchers.IO) {
            runCatching {
                val cfg = container.prefs.configFlow.first()
                container.modelLifecycleManager.selectModel(cfg.ai.activeOfflineModelId)
            }
            if (!crashState.safeModeEnabled) {
                runCatching { container.agentTaskCenter.ensureDefaultSkillsSeeded() }
                runCatching { container.offlineModelManager.cleanupLegacyModels() }
                runCatching { AgentBriefingWorker.schedulePeriodic(this@VmcRobotApp) }
            }
        }

        guard.markStartupCompleted()
    }

    companion object {
        fun isInferenceProcess(app: Application): Boolean {
            val procName = runCatching { getProcessName() }.getOrNull().orEmpty()
            return procName.endsWith(":inference")
        }
    }
}
