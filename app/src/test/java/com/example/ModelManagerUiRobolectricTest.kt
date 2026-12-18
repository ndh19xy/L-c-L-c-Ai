package com.example

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OfflineModelEntity
import com.example.domain.model.ActiveLocalModelState
import com.example.domain.model.DeviceTelemetry
import com.example.domain.model.DiagnosticStepEvent
import com.example.domain.model.LocalRuntimeSlotState
import com.example.domain.model.ModelDownloadState
import com.example.domain.model.OfflineModelCatalogEntry
import com.example.domain.model.OfflineModelStatus
import com.example.ui.screens.ModelManagerScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.VmcRobotTheme
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ModelManagerUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun modelManagerScreen_rendersAllStatesAndDuplicateIdsWithoutCrashing() {
        val gemmaStatus = OfflineModelStatus(
            entry = OfflineModelCatalogEntry(
                id = "gemma_4_e2b_litert",
                name = "Gemma 4 E2B Instruct (LiteRT-LM)",
                runtimeEngine = "LiteRT-LM 0.21.0",
                parameterSize = "E2B",
                quantization = "INT4",
                fileSizeMb = 2580,
                minRamGb = 6,
                vietnameseScoreVi = "Test",
                licenseName = "Gemma Terms",
                downloadUrl = "https://example.com/a.litertlm",
                expectedSha256Prefix = "",
                fileName = "gemma-4-E2B-it.litertlm"
            ),
            state = ModelDownloadState.READY,
            downloadedBytes = 2580L * 1024L * 1024L,
            totalBytes = 2580L * 1024L * 1024L,
            verifiedChecksum = "3bbd6af6e175fec302cf"
        )
        val models = listOf(
            gemmaStatus,
            // Duplicate ID edge case must be deduplicated cleanly instead of crashing LazyColumn
            gemmaStatus,
            OfflineModelStatus(
                entry = OfflineModelCatalogEntry(
                    id = "qwen3_5_4b_gguf",
                    name = "Qwen3.5-4B Instruct (GGUF Q4_K_M)",
                    runtimeEngine = "llama.cpp 6.0",
                    parameterSize = "4B",
                    quantization = "Q4_K_M",
                    fileSizeMb = 2740,
                    minRamGb = 6,
                    vietnameseScoreVi = "Test",
                    licenseName = "Apache 2.0",
                    downloadUrl = "https://example.com/b.gguf",
                    expectedSha256Prefix = "",
                    fileName = "Qwen3.5-4B-Q4_K_M.gguf"
                ),
                state = ModelDownloadState.DOWNLOADING,
                downloadedBytes = 1200L * 1024L * 1024L,
                totalBytes = 2891L * 1024L * 1024L
            )
        )

        var loadClicks = 0
        var unloadClicks = 0

        composeRule.setContent {
            VmcRobotTheme(themeMode = AppThemeMode.AMOLED_DARK, accentHex = 0xFF00E5FF, reducedMotion = false) {
                ModelManagerScreen(
                    models = models,
                    activeModelId = "qwen3_5_4b_gguf",
                    telemetry = DeviceTelemetry(availableRamMb = 2544L, totalRamMb = 7173L, freeStorageGb = Float.NaN),
                    activeLocalState = ActiveLocalModelState(
                        selectedModelId = "qwen3_5_4b_gguf",
                        selectedModelName = "Qwen3.5-4B Instruct (GGUF Q4_K_M)",
                        slotState = LocalRuntimeSlotState.ERROR,
                        lastErrorDetail = "Test err"
                    ),
                    runtimeTimeline = listOf(
                        DiagnosticStepEvent(1000L, 10L, "Session started", "INFO", "OK", 0L)
                    ),
                    onDownload = {},
                    onPause = {},
                    onSelect = {},
                    onLoadIntoRam = { loadClicks++ },
                    onUnloadFromRam = { unloadClicks++ },
                    onDelete = {},
                    onBenchmark = {},
                    onImportLocalModel = {},
                    onBack = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Dual Local Engine 4.0").assertExists()
        composeRule.onNodeWithTag("model_mgr_load_ram_button").performClick()
        composeRule.onNodeWithTag("model_mgr_unload_ram_button").performClick()
        composeRule.waitForIdle()
        org.junit.Assert.assertEquals(1, loadClicks)
        org.junit.Assert.assertEquals(1, unloadClicks)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainActivityDualLocalNavigationRobolectricTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun mainActivity_navigatesToDualLocalEngineWithModelsOnDiskWithoutCrashing() {
        val app = ApplicationProvider.getApplicationContext<VmcRobotApp>()
        val modelsDir = File(app.filesDir, "models").apply { mkdirs() }
        val gemmaFile = File(modelsDir, "gemma-4-E2B-it.litertlm")
        val qwenFile = File(modelsDir, "Qwen3.5-4B-Q4_K_M.gguf")

        RandomAccessFile(gemmaFile, "rw").use { raf ->
            raf.setLength(520L * 1024L * 1024L)
            raf.seek(0L)
            raf.write("LITERTLM_TEST".toByteArray())
            raf.seek(520L * 1024L * 1024L - 16L)
            raf.write(ByteArray(16) { 0x11 })
        }
        RandomAccessFile(qwenFile, "rw").use { raf ->
            raf.setLength(520L * 1024L * 1024L)
            val hdr = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            hdr.put('G'.code.toByte()); hdr.put('G'.code.toByte()); hdr.put('U'.code.toByte()); hdr.put('F'.code.toByte())
            hdr.putInt(3)
            raf.seek(0L)
            raf.write(hdr.array())
            raf.seek(520L * 1024L * 1024L - 16L)
            raf.write(ByteArray(16) { 0x22 })
        }

        runBlocking {
            app.container.prefs.setSetupCompleted(true)
            app.container.prefs.updateAiProviderConfig(
                app.container.configState.value.ai.copy(activeOfflineModelId = "qwen3_5_4b_gguf")
            )
            app.container.database.offlineModelDao().upsert(
                OfflineModelEntity(
                    id = "gemma_4_e2b_litert",
                    state = ModelDownloadState.READY.name,
                    downloadedBytes = gemmaFile.length(),
                    totalBytes = gemmaFile.length(),
                    localPath = gemmaFile.absolutePath
                )
            )
            app.container.database.offlineModelDao().upsert(
                OfflineModelEntity(
                    id = "qwen3_5_4b_gguf",
                    state = ModelDownloadState.READY.name,
                    downloadedBytes = qwenFile.length(),
                    totalBytes = qwenFile.length(),
                    localPath = qwenFile.absolutePath
                )
            )
        }

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("bottom_nav_settings_center").performClick()
            composeRule.waitForIdle()
            composeRule.onNode(
                androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(
                    androidx.compose.ui.semantics.SemanticsActions.ScrollToIndex
                )
            ).performScrollToKey("model_manager")
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("settings_item_model_manager").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Dual Local Engine 4.0").assertExists()
            composeRule.onNodeWithTag("model_mgr_unload_ram_button").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("nav_back_button").performClick()
            composeRule.waitForIdle()
        }
    }
}
