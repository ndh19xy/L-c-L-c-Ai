package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.AiRequest
import com.example.data.ai.AiStreamEvent
import com.example.data.ai.localengine.LocalModelCapabilities
import com.example.data.ai.localengine.LocalModelProvider
import com.example.data.ai.localengine.LocalRuntimeType
import com.example.data.ai.localengine.ModelLifecycleManager
import com.example.data.ai.localengine.ModelRegistry
import com.example.data.ai.localengine.RuntimeDiagnosticsRecorder
import com.example.data.local.OfflineModelDao
import com.example.data.local.OfflineModelEntity
import com.example.data.local.SystemLogDao
import com.example.data.local.SystemLogEntity
import com.example.data.models.ModelFileValidator
import com.example.data.models.OfflineModelManager
import com.example.domain.model.DeviceTelemetry
import com.example.domain.model.LocalComputeBackend
import com.example.domain.model.LocalRuntimeSlotState
import com.example.domain.model.ModelDownloadState
import com.example.domain.model.RobotConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class DualLocalEngineRobolectricTest {

    private lateinit var context: Context
    private lateinit var offlineModelDao: FakeOfflineModelDao
    private lateinit var logDao: FakeSystemLogDao

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        File(context.filesDir, "models").deleteRecursively()
        File(context.filesDir, "models").mkdirs()
        offlineModelDao = FakeOfflineModelDao()
        logDao = FakeSystemLogDao()
    }

    @Test
    fun modelRegistry_neverRoutesLiteRtModelToGgufAdapter() {
        val gemma = ModelRegistry.resolveSpec(ModelRegistry.GEMMA_4_E2B_ID)
        val qwen = ModelRegistry.resolveSpec(ModelRegistry.QWEN_3_5_4B_ID)

        assertEquals(LocalRuntimeType.LITERT_LM, gemma.runtimeType)
        assertEquals(LocalRuntimeType.LLAMA_CPP, qwen.runtimeType)
        assertEquals(LocalRuntimeType.LITERT_LM, ModelRegistry.resolveRuntimeType("custom_1", "/tmp/my-model.litertlm"))
        assertEquals(LocalRuntimeType.LLAMA_CPP, ModelRegistry.resolveRuntimeType("custom_2", "/tmp/my-model.gguf"))
    }

    @Test
    fun modelFileValidator_validatesHeadersAndRejectsCrossFormatOrHtml() {
        val modelsDir = File(context.filesDir, "models").apply { mkdirs() }

        // 1. Valid sparse GGUF v3 (> 500MB)
        val validGguf = File(modelsDir, "Qwen3.5-4B-Q4_K_M.gguf")
        createSparseGgufFile(validGguf, sizeBytes = 520L * 1024L * 1024L)
        val ggufRes = ModelFileValidator.validateModelFile(context, ModelRegistry.QWEN_3_5_4B_ID, validGguf.absolutePath)
        assertTrue("Expected valid GGUF: ${ggufRes.errorDetailVi}", ggufRes.isValid)
        assertTrue(ggufRes.isMmapReadable)
        assertTrue(ggufRes.formatLabel.contains("GGUF v3"))

        // 2. Cross-format rejection: GGUF file fed into Gemma LiteRT-LM ID
        val crossRes = ModelFileValidator.validateModelFile(context, ModelRegistry.GEMMA_4_E2B_ID, validGguf.absolutePath)
        assertFalse(crossRes.isValid)
        assertTrue(crossRes.errorDetailVi.orEmpty().contains("GGUF"))

        // 3. Valid sparse LiteRT-LM (> 500MB)
        val validLiteRt = File(modelsDir, "gemma-4-E2B-it.litertlm")
        createSparseLiteRtFile(validLiteRt, sizeBytes = 520L * 1024L * 1024L)
        val liteRtRes = ModelFileValidator.validateModelFile(context, ModelRegistry.GEMMA_4_E2B_ID, validLiteRt.absolutePath)
        assertTrue("Expected valid LiteRT-LM: ${liteRtRes.errorDetailVi}", liteRtRes.isValid)
        assertTrue(liteRtRes.isMmapReadable)

        // 4. HTML error page disguised as custom .litertlm fails
        val htmlFake = File(modelsDir, "broken.litertlm")
        htmlFake.writeBytes("<!DOCTYPE html><html>401 Unauthorized</html>".toByteArray() + ByteArray(2 * 1024 * 1024))
        val htmlRes = ModelFileValidator.validateModelFile(context, "custom_broken", htmlFake.absolutePath)
        assertFalse(htmlRes.isValid)
        assertTrue(htmlRes.errorDetailVi.orEmpty().contains("HTML"))
    }

    @Test
    fun lifecycleManager_emptySlotSkipsUnloading_andGemmaFailureNeverShowsGgufAdapter() = runBlocking {
        val modelsDir = File(context.filesDir, "models").apply { mkdirs() }
        val gemmaFile = File(modelsDir, "gemma-4-E2B-it.litertlm")
        createSparseLiteRtFile(gemmaFile, sizeBytes = 520L * 1024L * 1024L)
        offlineModelDao.upsert(
            OfflineModelEntity(
                id = ModelRegistry.GEMMA_4_E2B_ID,
                state = ModelDownloadState.READY.name,
                downloadedBytes = gemmaFile.length(),
                totalBytes = gemmaFile.length(),
                localPath = gemmaFile.absolutePath
            )
        )

        val gemmaFake = FakeLocalProvider(ModelRegistry.GEMMA_4_E2B_ID, "Gemma 4 E2B (LiteRT-LM)", LocalRuntimeType.LITERT_LM).apply {
            failNextLoadWith = IllegalStateException("OpenCL shader init failed")
        }
        val qwenFake = FakeLocalProvider(ModelRegistry.QWEN_3_5_4B_ID, "Qwen3.5-4B (GGUF)", LocalRuntimeType.LLAMA_CPP)

        val mgr = ModelLifecycleManager(
            context = context,
            offlineModelDao = offlineModelDao,
            logDao = logDao,
            customGemmaProvider = gemmaFake,
            customQwenProvider = qwenFake,
            customRuntimeChecker = { Result.success("Native OK") }
        )

        val failRes = mgr.ensureModelActive(
            targetModelId = ModelRegistry.GEMMA_4_E2B_ID,
            config = RobotConfig(),
            telemetry = DeviceTelemetry(availableRamMb = 2544L, totalRamMb = 7173L)
        )
        assertTrue(failRes.isFailure)
        val failState = mgr.slotState.value
        assertEquals(LocalRuntimeSlotState.ERROR, failState.slotState)
        assertEquals("", failState.activeModelId)
        assertFalse(failState.effectiveBackendLabel.contains("GGUF", ignoreCase = true))
        assertTrue(failState.lastErrorDetail.orEmpty().contains("OpenCL shader"))

        // Empty RAM slot must record skipped UNLOADING
        val unloadStep = mgr.runtimeTimeline.value.firstOrNull { it.stepName == "Previous model unloaded" }
        assertTrue(unloadStep?.detail?.contains("bỏ qua UNLOADING") == true)

        // Recovery: clearing failure and retrying succeeds cleanly
        gemmaFake.failNextLoadWith = null
        val okRes = mgr.ensureModelActive(
            targetModelId = ModelRegistry.GEMMA_4_E2B_ID,
            config = RobotConfig(),
            telemetry = DeviceTelemetry(availableRamMb = 2544L, totalRamMb = 7173L)
        )
        assertTrue(okRes.isSuccess)
        assertEquals(LocalRuntimeSlotState.READY_LITERT_LM, mgr.slotState.value.slotState)
        assertEquals(ModelRegistry.GEMMA_4_E2B_ID, mgr.slotState.value.activeModelId)
        assertEquals(2048, mgr.slotState.value.contextSize) // clamped below 3200 MB free RAM!
    }

    @Test
    fun lifecycleManager_switchBetweenModelsAndUnloadSafely() = runBlocking {
        val modelsDir = File(context.filesDir, "models").apply { mkdirs() }
        val gemmaFile = File(modelsDir, "gemma-4-E2B-it.litertlm")
        val qwenFile = File(modelsDir, "Qwen3.5-4B-Q4_K_M.gguf")
        createSparseLiteRtFile(gemmaFile, 520L * 1024L * 1024L)
        createSparseGgufFile(qwenFile, 520L * 1024L * 1024L)

        val gemmaFake = FakeLocalProvider(ModelRegistry.GEMMA_4_E2B_ID, "Gemma 4 E2B (LiteRT-LM)", LocalRuntimeType.LITERT_LM)
        val qwenFake = FakeLocalProvider(ModelRegistry.QWEN_3_5_4B_ID, "Qwen3.5-4B (GGUF)", LocalRuntimeType.LLAMA_CPP)

        val mgr = ModelLifecycleManager(
            context = context,
            offlineModelDao = offlineModelDao,
            logDao = logDao,
            customGemmaProvider = gemmaFake,
            customQwenProvider = qwenFake,
            customRuntimeChecker = { Result.success("Native OK") }
        )

        val tel = DeviceTelemetry(availableRamMb = 4200L, totalRamMb = 8192L)
        assertTrue(mgr.ensureModelActive(ModelRegistry.GEMMA_4_E2B_ID, RobotConfig(), tel).isSuccess)
        assertTrue(gemmaFake.isLoaded())
        assertFalse(qwenFake.isLoaded())

        // Switch Gemma -> Qwen
        assertTrue(mgr.ensureModelActive(ModelRegistry.QWEN_3_5_4B_ID, RobotConfig(), tel).isSuccess)
        assertFalse(gemmaFake.isLoaded())
        assertTrue(qwenFake.isLoaded())
        assertEquals(LocalRuntimeSlotState.READY_LLAMA_CPP, mgr.slotState.value.slotState)

        // Switch Qwen -> Gemma
        assertTrue(mgr.ensureModelActive(ModelRegistry.GEMMA_4_E2B_ID, RobotConfig(), tel).isSuccess)
        assertTrue(gemmaFake.isLoaded())
        assertFalse(qwenFake.isLoaded())

        // Unload active model
        val msg = mgr.unloadActiveModel()
        assertTrue(msg.contains("giải phóng"))
        assertFalse(gemmaFake.isLoaded())
        assertEquals(LocalRuntimeSlotState.UNLOADED, mgr.slotState.value.slotState)
        assertNull(mgr.activeLocalProvider())
    }

    @Test
    fun lifecycleManager_cancelActiveLoadRecoversCleanly() = runBlocking {
        val modelsDir = File(context.filesDir, "models").apply { mkdirs() }
        val gemmaFile = File(modelsDir, "gemma-4-E2B-it.litertlm")
        createSparseLiteRtFile(gemmaFile, 520L * 1024L * 1024L)

        val slowGemma = FakeLocalProvider(ModelRegistry.GEMMA_4_E2B_ID, "Gemma 4 E2B (LiteRT-LM)", LocalRuntimeType.LITERT_LM).apply {
            artificialLoadDelayMs = 2_000L
        }
        val qwenFake = FakeLocalProvider(ModelRegistry.QWEN_3_5_4B_ID, "Qwen3.5-4B (GGUF)", LocalRuntimeType.LLAMA_CPP)

        val mgr = ModelLifecycleManager(
            context = context,
            offlineModelDao = offlineModelDao,
            logDao = logDao,
            customGemmaProvider = slowGemma,
            customQwenProvider = qwenFake,
            customRuntimeChecker = { Result.success("Native OK") }
        )

        val job = launch {
            mgr.ensureModelActive(
                ModelRegistry.GEMMA_4_E2B_ID,
                RobotConfig(),
                DeviceTelemetry(availableRamMb = 4000L, totalRamMb = 8000L)
            )
        }
        delay(120L)
        mgr.cancelActiveOperation()
        job.join()

        assertEquals(LocalRuntimeSlotState.UNLOADED, mgr.slotState.value.slotState)
        assertFalse(slowGemma.isLoaded())
    }

    @Test
    fun offlineModelManager_reconcilesExistingFilesWithoutRedownload() = runBlocking {
        val modelsDir = File(context.filesDir, "models").apply { mkdirs() }
        val qwenFile = File(modelsDir, "Qwen3.5-4B-Q4_K_M.gguf")
        createSparseGgufFile(qwenFile, 520L * 1024L * 1024L)

        // Simulate stale FAILED DB row even though valid GGUF is already on disk
        offlineModelDao.upsert(
            OfflineModelEntity(
                id = ModelRegistry.QWEN_3_5_4B_ID,
                state = ModelDownloadState.FAILED.name,
                errorMessage = "Old build error"
            )
        )

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val offlineMgr = OfflineModelManager(context, offlineModelDao, scope)
        val actions = offlineMgr.reconcileExistingModels()

        assertTrue(actions.any { it.contains("Tái xác thực") })
        val reconciled = offlineModelDao.getById(ModelRegistry.QWEN_3_5_4B_ID)
        assertEquals(ModelDownloadState.READY.name, reconciled?.state)
        assertEquals(qwenFile.absolutePath, reconciled?.localPath)
        assertNull(reconciled?.errorMessage)
    }

    @Test
    fun diagnosticsRecorder_redactsSecretsAndFormatsTimeline() {
        val rec = RuntimeDiagnosticsRecorder(null)
        rec.startNewSession("Test session")
        rec.record("Error", "ERROR", "Failed key AIzaSyD1234567890ABCDEFGHIJK and Bearer sk-1234567890abcdef12345", 42L)
        val report = rec.formatTimelineReport()
        assertFalse(report.contains("AIzaSyD1234567890"))
        assertFalse(report.contains("sk-1234567890"))
        assertTrue(report.contains("42ms"))
    }

    private fun createSparseGgufFile(file: File, sizeBytes: Long) {
        RandomAccessFile(file, "rw").use { raf ->
            raf.setLength(sizeBytes)
            val header = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            header.put('G'.code.toByte())
            header.put('G'.code.toByte())
            header.put('U'.code.toByte())
            header.put('F'.code.toByte())
            header.putInt(3)
            raf.seek(0L)
            raf.write(header.array())
            raf.seek(sizeBytes - 16L)
            raf.write(ByteArray(16) { 0x5A })
        }
    }

    private fun createSparseLiteRtFile(file: File, sizeBytes: Long) {
        RandomAccessFile(file, "rw").use { raf ->
            raf.setLength(sizeBytes)
            raf.seek(0L)
            raf.write("LITERTLM_CONTAINER".toByteArray())
            raf.seek(sizeBytes - 16L)
            raf.write(ByteArray(16) { 0x33 })
        }
    }

    private class FakeLocalProvider(
        override val modelId: String,
        override val displayName: String,
        override val runtimeType: LocalRuntimeType
    ) : LocalModelProvider {
        var loaded = false
        var failNextLoadWith: Throwable? = null
        var artificialLoadDelayMs: Long = 0L
        var lastCtx = 2048

        override suspend fun loadModel(
            modelPath: String,
            backend: LocalComputeBackend,
            contextSize: Int,
            thinkingMode: Boolean
        ): Result<String> {
            if (artificialLoadDelayMs > 0L) {
                delay(artificialLoadDelayMs)
            }
            failNextLoadWith?.let { return Result.failure(it) }
            loaded = true
            lastCtx = contextSize
            return Result.success("Loaded $displayName")
        }

        override suspend fun unloadModel() {
            loaded = false
        }

        override fun generateStream(request: AiRequest): Flow<AiStreamEvent> = flow {
            if (!loaded) {
                emit(AiStreamEvent.Error("Not loaded"))
                return@flow
            }
            emit(AiStreamEvent.Token("Xin "))
            emit(AiStreamEvent.Completed("Xin chào", 10L, 12f, displayName))
        }

        override suspend fun cancel() {}
        override fun isLoaded(): Boolean = loaded
        override fun getRuntimeSlotState(): LocalRuntimeSlotState =
            if (!loaded) LocalRuntimeSlotState.UNLOADED
            else if (runtimeType == LocalRuntimeType.LITERT_LM) LocalRuntimeSlotState.READY_LITERT_LM
            else LocalRuntimeSlotState.READY_LLAMA_CPP

        override fun getCapabilities(): LocalModelCapabilities = LocalModelCapabilities(
            modelId = modelId,
            supportsGpu = true,
            supportsStreaming = true,
            supportsThinkingToggle = false,
            defaultContextTokens = lastCtx,
            runtimeEngineLabel = runtimeType.labelVi
        )

        override fun getMemoryUsageMb(): Long = if (loaded) 2100L else 0L
        override suspend fun healthCheck(): Result<String> =
            if (loaded) Result.success("OK") else Result.failure(IllegalStateException("Unloaded"))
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
