package com.example

import android.content.Context
import android.hardware.Sensor
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.AiRequest
import com.example.data.ai.AiStreamEvent
import com.example.data.ai.localengine.CrashRecoveryGuard
import com.example.data.ai.localengine.CrashRecoveryState
import com.example.data.ai.localengine.InferenceProbeOutcome
import com.example.data.ai.localengine.InferenceServiceClient
import com.example.data.ai.localengine.LocalRuntimeType
import com.example.data.ai.localengine.ModelLifecycleManager
import com.example.data.ai.localengine.ModelRegistry
import com.example.data.local.OfflineModelDao
import com.example.data.local.OfflineModelEntity
import com.example.data.local.SystemLogDao
import com.example.data.local.SystemLogEntity
import com.example.domain.model.ActiveLocalModelState
import com.example.domain.model.DeviceTelemetry
import com.example.domain.model.LocalComputeBackend
import com.example.domain.model.LocalRuntimeSlotState
import com.example.domain.model.ModelDownloadState
import com.example.domain.model.OfflineModelCatalogEntry
import com.example.domain.model.OfflineModelStatus
import com.example.domain.model.RobotConfig
import com.example.hardware.RobotSensorMonitor
import com.example.ui.screens.ModelManagerScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.VmcRobotTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.RandomAccessFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class P0CrashRecoveryRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var fakeModelDao: FakeOfflineModelDao
    private lateinit var fakeLogDao: FakeSystemLogDao

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(CrashRecoveryGuard.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        File(context.filesDir, "models").deleteRecursively()
        File(context.filesDir, "models").mkdirs()
        fakeModelDao = FakeOfflineModelDao()
        fakeLogDao = FakeSystemLogDao()
    }

    @Test
    fun crashRecoveryGuard_detectsIncompleteStartupAndInterruptedModelLoad() {
        val guard = CrashRecoveryGuard(context)

        // Clean first boot
        val firstBoot = guard.onAppStartupBegin()
        assertFalse(firstBoot.safeModeEnabled)
        assertEquals(0, firstBoot.startupCrashCount)
        guard.markStartupCompleted()

        // Simulate crash mid-load of Gemma 4 E2B
        guard.markLocalOperationStarted(ModelRegistry.GEMMA_4_E2B_ID)
        val afterLoadCrash = CrashRecoveryGuard(context).onAppStartupBegin()
        assertTrue(afterLoadCrash.safeModeEnabled)
        assertEquals(1, afterLoadCrash.startupCrashCount)
        assertEquals(CrashRecoveryGuard.SOURCE_LOCAL_LOAD_INCOMPLETE, afterLoadCrash.lastCrashSource)
        assertEquals(ModelRegistry.GEMMA_4_E2B_ID, afterLoadCrash.lastInterruptedModelId)

        // Exiting Safe Mode restores clean manual control
        val guardReloaded = CrashRecoveryGuard(context)
        guardReloaded.exitSafeMode()
        assertFalse(guardReloaded.isSafeModeActive())
        guardReloaded.markStartupCompleted()

        // Simulate crash mid-startup before markStartupCompleted()
        guardReloaded.onAppStartupBegin() // leaves startup_in_progress = true
        val afterStartupCrash = CrashRecoveryGuard(context).onAppStartupBegin()
        assertTrue(afterStartupCrash.safeModeEnabled)
        assertEquals(CrashRecoveryGuard.SOURCE_PREVIOUS_STARTUP_INCOMPLETE, afterStartupCrash.lastCrashSource)
    }

    @Test
    fun crashRecoveryGuard_redactsSecretsInJvmUncaughtSummary() {
        val guard = CrashRecoveryGuard(context)
        guard.recordUncaughtJvmException(
            IllegalStateException("Call failed with AIzaSyD1234567890SECRETKEYXYZ and sk-1234567890abcdef123456")
        )
        val state = guard.state.value
        assertTrue(state.safeModeEnabled)
        assertEquals(CrashRecoveryGuard.SOURCE_JVM_UNCAUGHT, state.lastCrashSource)
        assertFalse(state.lastCrashSummary.contains("AIzaSyD1234567890"))
        assertFalse(state.lastCrashSummary.contains("sk-1234567890abcdef"))
        guard.clearCrashHistory()
        assertFalse(guard.isSafeModeActive())
        assertEquals("", guard.state.value.lastCrashSource)
    }

    @Test
    fun lifecycleManager_blocksNativeInferenceInSafeModeAndRunsCpu32TokenProbeAfterExit() = runBlocking {
        val modelsDir = File(context.filesDir, "models").apply { mkdirs() }
        val gemmaFile = File(modelsDir, "gemma-4-E2B-it.litertlm")
        RandomAccessFile(gemmaFile, "rw").use { raf ->
            raf.setLength(520L * 1024L * 1024L)
            raf.seek(0L)
            raf.write("LITERTLM_CONTAINER".toByteArray())
            raf.seek(520L * 1024L * 1024L - 16L)
            raf.write(ByteArray(16) { 0x42 })
        }

        val guard = CrashRecoveryGuard(context)
        guard.recordNativeInferenceProcessDeath(ModelRegistry.GEMMA_4_E2B_ID, "SIGSEGV in liblitertlm_jni")
        val fakeClient = FakeRemoteInferenceClient()

        val mgr = ModelLifecycleManager(
            context = context,
            offlineModelDao = fakeModelDao,
            logDao = fakeLogDao,
            crashGuard = guard,
            customInferenceClient = fakeClient
        )

        // 1. Safe Mode blocks both ensureModelActive & runStandaloneMinimalProbe
        val blockedLoad = mgr.ensureModelActive(
            ModelRegistry.GEMMA_4_E2B_ID,
            RobotConfig(),
            DeviceTelemetry(availableRamMb = 2544L, totalRamMb = 7173L)
        )
        assertTrue(blockedLoad.isFailure)
        val blockedProbe = mgr.runStandaloneMinimalProbe(
            ModelRegistry.GEMMA_4_E2B_ID,
            RobotConfig(),
            DeviceTelemetry(availableRamMb = 2544L, totalRamMb = 7173L)
        )
        assertFalse(blockedProbe.first().executedOnDevice)
        assertEquals(0, fakeClient.loadCalls)
        assertEquals(0, fakeClient.probeCalls)

        // 2. Exit Safe Mode -> Minimal Probe runs with ctx=1024, maxOutputTokens=32, CPU-first
        guard.exitSafeMode()
        val okProbe = mgr.runStandaloneMinimalProbe(
            ModelRegistry.GEMMA_4_E2B_ID,
            RobotConfig(),
            DeviceTelemetry(availableRamMb = 2544L, totalRamMb = 7173L)
        )
        assertEquals(1, fakeClient.probeCalls)
        assertEquals(1024, fakeClient.lastProbeContext)
        assertEquals(32, fakeClient.lastProbeMaxTokens)
        assertEquals(LocalComputeBackend.CPU, fakeClient.lastProbeBackend)
        assertTrue(okProbe.first().executedOnDevice)
        assertEquals(LocalRuntimeSlotState.READY_LITERT_LM, mgr.slotState.value.slotState)
    }

    @Test
    fun modelManagerScreen_displaysSafeModeBannerAndTriggersExitAndClearActions() {
        val gemmaStatus = OfflineModelStatus(
            entry = OfflineModelCatalogEntry(
                id = ModelRegistry.GEMMA_4_E2B_ID,
                name = "Gemma 4 E2B Instruct (LiteRT-LM)",
                runtimeEngine = "LiteRT-LM 0.21.0",
                parameterSize = "E2B",
                quantization = "INT4",
                fileSizeMb = 2580,
                minRamGb = 6,
                vietnameseScoreVi = "OK",
                licenseName = "Gemma Terms",
                downloadUrl = "https://example.com/gemma.litertlm",
                expectedSha256Prefix = "",
                fileName = "gemma-4-E2B-it.litertlm"
            ),
            state = ModelDownloadState.READY,
            downloadedBytes = 2580L * 1024L * 1024L,
            totalBytes = 2580L * 1024L * 1024L
        )
        var exitClicks = 0
        var clearClicks = 0

        composeRule.setContent {
            VmcRobotTheme(themeMode = AppThemeMode.AMOLED_DARK, accentHex = 0xFF00E5FF, reducedMotion = false) {
                ModelManagerScreen(
                    models = listOf(gemmaStatus),
                    activeModelId = ModelRegistry.GEMMA_4_E2B_ID,
                    telemetry = DeviceTelemetry(availableRamMb = 2544L, totalRamMb = 7173L),
                    activeLocalState = ActiveLocalModelState(selectedModelId = ModelRegistry.GEMMA_4_E2B_ID),
                    crashState = CrashRecoveryState(
                        safeModeEnabled = true,
                        safeModeReason = "Tiến trình :inference dừng đột ngột khi nạp Gemma 4 E2B.",
                        startupCrashCount = 1,
                        lastCrashSource = CrashRecoveryGuard.SOURCE_NATIVE_BINDER_DEATH,
                        lastCrashSummary = "Binder DeathRecipient SIGABRT",
                        lastInterruptedModelId = ModelRegistry.GEMMA_4_E2B_ID
                    ),
                    onExitSafeMode = { exitClicks++ },
                    onClearCrashHistory = { clearClicks++ },
                    onDownload = {},
                    onPause = {},
                    onSelect = {},
                    onDelete = {},
                    onBenchmark = {},
                    onImportLocalModel = {},
                    onBack = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("safe_mode_card").assertExists()
        composeRule.onNodeWithTag("exit_safe_mode_button").performClick()
        composeRule.onNodeWithTag("clear_crash_history_button").performClick()
        composeRule.onNode(
            androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(
                androidx.compose.ui.semantics.SemanticsActions.ScrollToIndex
            )
        ).performScrollToKey(ModelRegistry.GEMMA_4_E2B_ID)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Kiểm thử (32 tok)").assertExists()

        assertEquals(1, exitClicks)
        assertEquals(1, clearClicks)
    }

    @Test
    fun aiBrainAndDiagnosticsScreens_renderSafeModeStateWithoutCrashing() {
        val crash = CrashRecoveryState(
            safeModeEnabled = true,
            safeModeReason = "Tiến trình :inference dừng đột ngột khi nạp Qwen3.5-4B.",
            startupCrashCount = 2,
            lastCrashSource = CrashRecoveryGuard.SOURCE_NATIVE_BINDER_DEATH,
            lastCrashSummary = "Binder DeathRecipient",
            lastInterruptedModelId = ModelRegistry.QWEN_3_5_4B_ID
        )
        composeRule.setContent {
            VmcRobotTheme(themeMode = AppThemeMode.AMOLED_DARK, accentHex = 0xFF00E5FF, reducedMotion = false) {
                com.example.ui.screens.AiBrainScreen(
                    ai = com.example.domain.model.AiProviderConfig(),
                    privacy = com.example.domain.model.PrivacyConfig(),
                    activeLocalState = ActiveLocalModelState(),
                    crashState = crash,
                    onUpdateAi = {},
                    onUpdatePrivacy = {},
                    onSaveGeminiKey = {},
                    onSaveOpenAiKey = {},
                    onTestConnection = {},
                    onOpenModelManager = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("safe_mode_card").assertExists()
        composeRule.onNodeWithTag("exit_safe_mode_button").assertExists()
    }

    @Test
    fun sensorMonitorAndProcessCheck_handleEdgeCasesSafely() {
        val monitor = RobotSensorMonitor(context)
        monitor.updateConfig(shake = true, tilt = true)
        monitor.start()
        monitor.onAccuracyChanged(null, Sensor.TYPE_ACCELEROMETER)
        monitor.stop()

        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        assertFalse(VmcRobotApp.isInferenceProcess(app))
    }

    private class FakeRemoteInferenceClient : InferenceServiceClient {
        var loadCalls = 0
        var probeCalls = 0
        var lastProbeContext = 0
        var lastProbeMaxTokens = 0
        var lastProbeBackend = LocalComputeBackend.AUTO
        private var loadedId = ""

        override fun listBundledNativeLibraries(): List<String> = listOf("liblitertlm_jni.so", "libjllama.so")
        override suspend fun verifyRuntime(runtimeType: LocalRuntimeType): Result<String> = Result.success("Native OK")
        override suspend fun loadModel(
            modelId: String,
            modelPath: String,
            backend: LocalComputeBackend,
            contextSize: Int,
            thinkingMode: Boolean
        ): Result<String> {
            loadCalls++
            loadedId = modelId
            return Result.success("Loaded $modelId")
        }

        override suspend fun unloadModel(): Result<String> {
            loadedId = ""
            return Result.success("Unloaded")
        }

        override suspend fun cancelOperation() {}

        override fun generateStream(modelId: String, displayName: String, request: AiRequest): Flow<AiStreamEvent> = flow {
            emit(AiStreamEvent.Completed("Xin chào!", 50L, 14f, displayName))
        }

        override suspend fun runMinimalProbe(
            modelId: String,
            modelPath: String,
            backend: LocalComputeBackend,
            contextSize: Int,
            maxOutputTokens: Int
        ): Result<InferenceProbeOutcome> {
            probeCalls++
            lastProbeBackend = backend
            lastProbeContext = contextSize
            lastProbeMaxTokens = maxOutputTokens
            loadedId = modelId
            return Result.success(
                InferenceProbeOutcome(
                    success = true,
                    ttftMs = 120L,
                    totalLatencyMs = 450L,
                    tokensPerSec = 11.4f,
                    ramDeltaMb = 210L,
                    backendUsed = "CPU (XNNPACK)",
                    outputSnippet = "Dạ em chào anh ạ!",
                    errorDetail = ""
                )
            )
        }

        override fun isModelLoaded(modelId: String): Boolean = loadedId == modelId
        override fun getActiveModelId(): String = loadedId
        override fun getNativeHeapAllocatedMb(): Long = if (loadedId.isNotBlank()) 640L else 0L
    }

    private class FakeOfflineModelDao : OfflineModelDao {
        private val store = MutableStateFlow<Map<String, OfflineModelEntity>>(emptyMap())
        override fun observeAll(): Flow<List<OfflineModelEntity>> = store.map { it.values.toList() }
        override suspend fun getAllOnce(): List<OfflineModelEntity> = store.value.values.toList()
        override suspend fun getById(id: String): OfflineModelEntity? = store.value[id]
        override suspend fun upsert(entity: OfflineModelEntity) {
            store.value = store.value + (entity.id to entity)
        }
        override suspend fun deleteById(id: String) {
            store.value = store.value - id
        }
    }

    private class FakeSystemLogDao : SystemLogDao {
        private val list = MutableStateFlow<List<SystemLogEntity>>(emptyList())
        override fun observeLatest(): Flow<List<SystemLogEntity>> = list
        override suspend fun getLatestOnce(): List<SystemLogEntity> = list.value
        override suspend fun insert(entity: SystemLogEntity) {
            list.value = list.value + entity
        }
        override suspend fun clearAll() {
            list.value = emptyList()
        }
    }
}
