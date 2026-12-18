package com.example

import android.Manifest
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.agent.ZFlip5CompatibilityInspector
import com.example.domain.model.EyeThemeCatalog
import com.example.domain.model.LocalRuntimeSlotState
import com.example.domain.model.RobotMood
import com.example.ui.VmcRobotViewModel
import com.example.ui.components.ToolConfirmationDialog
import com.example.ui.navigation.VmcRoutes
import com.example.ui.screens.AboutAppScreen
import com.example.ui.screens.AgentHubScreen
import com.example.ui.screens.AiBrainScreen
import com.example.ui.screens.AppearanceEditorScreen
import com.example.ui.screens.BackupRestoreScreen
import com.example.ui.screens.ControlHubScreen
import com.example.ui.screens.ConversationScreen
import com.example.ui.screens.CoverModeSettingsScreen
import com.example.ui.screens.CoverScreenModeView
import com.example.ui.screens.DeskModeSettingsScreen
import com.example.ui.screens.DeskRobotScreen
import com.example.ui.screens.DiagnosticsLogsScreen
import com.example.ui.screens.DocumentsScreen
import com.example.ui.screens.EyeGalleryScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.ModelManagerScreen
import com.example.ui.screens.PerformanceBatteryScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.PersonalityScreen
import com.example.ui.screens.PrivacyCenterScreen
import com.example.ui.screens.RobotHomeScreen
import com.example.ui.screens.SettingsCenterScreen
import com.example.ui.screens.SetupWizardScreen
import com.example.ui.screens.TasksScreen
import com.example.ui.screens.ThemeLibraryScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.screens.VoiceSettingsScreen
import com.example.ui.screens.WakeSettingsScreen
import com.example.ui.theme.LocalLacLacColors
import com.example.ui.theme.VmcRobotTheme

class MainActivity : ComponentActivity() {

    private val viewModel: VmcRobotViewModel by viewModels {
        VmcRobotViewModel.Factory((application as VmcRobotApp).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        viewModel.attachActivityWindow(this)
        handleShareIntent(intent)

        setContent {
            val config by viewModel.config.collectAsStateWithLifecycle()
            VmcRobotTheme(
                themeMode = config.appTheme.themeMode,
                accentHex = config.appTheme.accentColorHex,
                reducedMotion = config.appTheme.reducedMotion
            ) {
                VmcRobotRoot(
                    activity = this,
                    viewModel = viewModel,
                    appContainer = (application as VmcRobotApp).container
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT) ?: "Zalo / Chia sẻ văn bản"
            if (sharedText.isNotBlank()) {
                viewModel.ingestSharedZaloOrMessage(subject, sharedText)
            }
        }
    }
}

@Composable
private fun VmcRobotRoot(
    activity: ComponentActivity,
    viewModel: VmcRobotViewModel,
    appContainer: AppContainer
) {
    val palette = LocalLacLacColors.current
    val config by viewModel.config.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val mood by viewModel.mood.collectAsStateWithLifecycle()
    val pose by viewModel.facePose.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val documents by viewModel.documents.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val logs by viewModel.systemLogs.collectAsStateWithLifecycle()
    val offlineModels by viewModel.offlineModels.collectAsStateWithLifecycle()
    val unreadInsightCount by viewModel.unreadInsightCount.collectAsStateWithLifecycle()
    val activeLocalModelState by viewModel.activeLocalModelState.collectAsStateWithLifecycle()
    val runtimeTimeline by viewModel.runtimeTimeline.collectAsStateWithLifecycle()
    val crashRecoveryState by viewModel.crashRecoveryState.collectAsStateWithLifecycle()
    val benchmarkResults by viewModel.benchmarkResults.collectAsStateWithLifecycle()
    val isBenchmarkRunning by viewModel.isBenchmarkRunning.collectAsStateWithLifecycle()
    val agentProjects by viewModel.agentProjects.collectAsStateWithLifecycle()
    val agentInsights by viewModel.agentInsights.collectAsStateWithLifecycle()
    val agentSkills by viewModel.agentSkills.collectAsStateWithLifecycle()
    val agentTaskRuns by viewModel.agentTaskRuns.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val micLevel by viewModel.micLevel.collectAsStateWithLifecycle()
    val installedVoices by viewModel.availableVoices.collectAsStateWithLifecycle()
    val ttsReady by viewModel.ttsReady.collectAsStateWithLifecycle()
    val hardwareAudioEffects by viewModel.hardwareAudioEffects.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val isAiBusy by viewModel.isAiBusy.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val pendingConfirmation by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    val isDeskModeActive by viewModel.isDeskModeActive.collectAsStateWithLifecycle()
    val isCoverQuickMenuOpen by viewModel.isCoverQuickMenuOpen.collectAsStateWithLifecycle()
    val latencyStats by viewModel.latencyStats.collectAsStateWithLifecycle()
    val isFgsRunning by viewModel.isFgsRunning.collectAsStateWithLifecycle()
    val isCameraActive by viewModel.isCameraModeActive.collectAsStateWithLifecycle()
    val isHandsFreeActive by viewModel.isHandsFreeActive.collectAsStateWithLifecycle()

    var forceShowWizard by remember { mutableStateOf(false) }
    var isFullscreenPureFace by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onMicPermissionResult(granted)
    }

    val handleMicAction: () -> Unit = {
        if (viewModel.hasMicPermission()) {
            viewModel.toggleListening()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val handleFaceTap: () -> Unit = {
        if (mood == RobotMood.SLEEPING) {
            viewModel.onFaceTap()
        } else if (viewModel.hasMicPermission()) {
            viewModel.onFaceTap()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onLifecycleState(true)
                Lifecycle.Event.ON_PAUSE -> viewModel.onLifecycleState(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val isCoverScreenActive = (config.coverScreen.autoDetectFold && telemetry.isFoldedOrCompactCover) ||
        config.coverScreen.forceCoverPreview

    // Apply immersive system bar hiding when Cover Screen, Desk Mode, or Fullscreen Pure Face is active
    LaunchedEffect(isCoverScreenActive, isDeskModeActive, isFullscreenPureFace, config.coverScreen.immersiveMode) {
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        val shouldHide = (isCoverScreenActive && config.coverScreen.immersiveMode) ||
            isDeskModeActive ||
            isFullscreenPureFace
        if (shouldHide) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    ToolConfirmationDialog(
        pending = pendingConfirmation,
        onConfirm = { viewModel.confirmPendingTool(true) },
        onDismiss = { viewModel.confirmPendingTool(false) }
    )

    // Priority 1: Galaxy Z Flip 5 Cover Screen Mode (Flex Window or Preview)
    if (isCoverScreenActive) {
        BackHandler(enabled = config.coverScreen.forceCoverPreview) {
            viewModel.updateCoverScreen(config.coverScreen.copy(forceCoverPreview = false))
        }
        CoverScreenModeView(
            config = config,
            mood = mood,
            pose = pose,
            telemetry = telemetry,
            isListening = isListening,
            isSpeaking = isSpeaking,
            quickMenuOpen = isCoverQuickMenuOpen,
            isPreviewExitVisible = config.coverScreen.forceCoverPreview,
            onTapFace = handleFaceTap,
            onDoubleTapFace = viewModel::onFaceDoubleTap,
            onLongPressFace = viewModel::onFaceLongPress,
            onDismissQuickMenu = viewModel::dismissCoverQuickMenu,
            onToggleSleep = {
                if (mood == RobotMood.SLEEPING) viewModel.stateMachine.wakeUp()
                else viewModel.stateMachine.transitionTo(RobotMood.SLEEPING)
            },
            onStopVoice = viewModel::cancelActiveAiTask,
            onExitPreview = {
                viewModel.updateCoverScreen(config.coverScreen.copy(forceCoverPreview = false))
            }
        )
        return
    }

    // Priority 2: Desk Robot Mode
    if (isDeskModeActive) {
        BackHandler { viewModel.setDeskModeActive(false) }
        DeskRobotScreen(
            config = config,
            mood = mood,
            pose = pose,
            telemetry = telemetry,
            onTapFace = handleFaceTap,
            onDoubleTapFace = viewModel::onFaceDoubleTap,
            onToggleNight = {
                viewModel.updateDeskMode(config.deskMode.copy(nightModeEnabled = !config.deskMode.nightModeEnabled))
            },
            onExitDeskMode = { viewModel.setDeskModeActive(false) }
        )
        return
    }

    // Priority 3: 10-Step Personal Onboarding
    if (!config.setupCompleted || forceShowWizard) {
        SetupWizardScreen(
            config = config,
            telemetry = telemetry,
            ttsReady = ttsReady,
            micLevel = micLevel,
            isListening = isListening,
            streamingReply = streamingReply,
            onUpdateRobotNameAndWake = { name, phrase ->
                viewModel.updateWake(config.wake.copy(robotName = name, wakePhrase = phrase))
            },
            onUpdatePersonality = viewModel::updatePersonality,
            onSelectEyeTheme = { id ->
                val p = EyeThemeCatalog.findById(id)
                viewModel.updateFace(
                    config.faceCustomization.copy(
                        themeId = id,
                        customEyeColorHex = null,
                        rightEyeColorHex = null,
                        mouthStyle = p.defaultMouth,
                        particleStyle = p.defaultParticles
                    )
                )
            },
            onUpdateAi = viewModel::updateAiConfig,
            onSaveGeminiKey = viewModel::saveGeminiKey,
            onTestSpeaker = { viewModel.testSpeaker(null) },
            onToggleVoiceChatTest = handleMicAction,
            onSendFirstTextChat = { msg -> viewModel.sendMessage(msg, null, true) },
            onFinish = {
                forceShowWizard = false
                viewModel.completeSetup()
            }
        )
        return
    }

    // Priority 4: 5-Tab Personal Navigation Architecture
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: VmcRoutes.ROBOT_HOME
    val topLevelRoutes = setOf(
        VmcRoutes.ROBOT_HOME,
        VmcRoutes.CONVERSATION,
        VmcRoutes.THEME_LIBRARY,
        VmcRoutes.MEMORY,
        VmcRoutes.SETTINGS_CENTER
    )

    LaunchedEffect(currentRoute) {
        if (currentRoute != VmcRoutes.ROBOT_HOME && isFullscreenPureFace) {
            isFullscreenPureFace = false
        }
    }

    BackHandler(enabled = currentRoute == VmcRoutes.ROBOT_HOME && isFullscreenPureFace) {
        isFullscreenPureFace = false
    }

    val showChrome = currentRoute in topLevelRoutes && !(currentRoute == VmcRoutes.ROBOT_HOME && isFullscreenPureFace)

    val navItems = listOf(
        Triple(VmcRoutes.ROBOT_HOME, "Lạc Lạc", Icons.Default.Face),
        Triple(VmcRoutes.CONVERSATION, "Trò chuyện", Icons.Default.Chat),
        Triple(VmcRoutes.THEME_LIBRARY, "Thư viện", Icons.Default.Palette),
        Triple(VmcRoutes.MEMORY, "Bộ nhớ", Icons.Default.Bookmark),
        Triple(VmcRoutes.SETTINGS_CENTER, "Cá nhân", Icons.Default.Person)
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = palette.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useNavRail && showChrome) {
                    NavigationBar(containerColor = palette.surface) {
                        navItems.forEach { (route, label, icon) ->
                            NavigationBarItem(
                                selected = currentRoute == route,
                                onClick = {
                                    navController.navigate(route) {
                                        popUpTo(VmcRoutes.ROBOT_HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = palette.accent,
                                    selectedTextColor = palette.accent,
                                    indicatorColor = palette.accent.copy(alpha = 0.14f),
                                    unselectedIconColor = palette.textSecondary,
                                    unselectedTextColor = palette.textSecondary
                                ),
                                modifier = Modifier.testTag("bottom_nav_$route")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail && showChrome) {
                    NavigationRail(
                        containerColor = palette.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        navItems.forEach { (route, label, icon) ->
                            NavigationRailItem(
                                selected = currentRoute == route,
                                onClick = {
                                    navController.navigate(route) {
                                        popUpTo(VmcRoutes.ROBOT_HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label, maxLines = 1) }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = VmcRoutes.ROBOT_HOME,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(VmcRoutes.ROBOT_HOME) {
                        RobotHomeScreen(
                            config = config,
                            mood = mood,
                            pose = pose,
                            telemetry = telemetry,
                            latencyStats = latencyStats,
                            isListening = isListening,
                            isSpeaking = isSpeaking,
                            isAiBusy = isAiBusy,
                            isCameraActive = isCameraActive,
                            micLevel = micLevel,
                            partialTranscript = partialTranscript,
                            isFullscreenPureFace = isFullscreenPureFace,
                            onToggleFullscreenPureFace = { isFullscreenPureFace = it },
                            onTapFace = handleFaceTap,
                            onDoubleTapFace = viewModel::onFaceDoubleTap,
                            onLongPressFace = viewModel::onFaceLongPress,
                            onToggleMic = handleMicAction,
                            onStopVoice = viewModel::cancelActiveAiTask,
                            onSendQuickText = { txt -> viewModel.sendMessage(txt, null, true) },
                            onSendCameraImage = { uri ->
                                viewModel.sendMessage("Hãy xem ảnh này và phản hồi giúp mình.", uri, true)
                            },
                            onCameraModeChange = viewModel::setCameraModeActive,
                            onPreviewCover = {
                                viewModel.updateCoverScreen(config.coverScreen.copy(forceCoverPreview = true))
                            },
                            onEnterDeskMode = { viewModel.setDeskModeActive(true) },
                            onNavigate = { route -> navController.navigate(route) },
                            unreadInsightCount = unreadInsightCount,
                            isHandsFreeActive = isHandsFreeActive
                        )
                    }

                    composable(VmcRoutes.CONVERSATION) {
                        ConversationScreen(
                            config = config,
                            mood = mood,
                            pose = pose,
                            messages = messages,
                            streamingReply = streamingReply,
                            isAiBusy = isAiBusy,
                            isListening = isListening,
                            isSpeaking = isSpeaking,
                            partialTranscript = partialTranscript,
                            micLevel = micLevel,
                            onSendMessage = viewModel::sendMessage,
                            onToggleListening = handleMicAction,
                            onSpeakText = viewModel::speakText,
                            onCancelAi = viewModel::cancelActiveAiTask,
                            onClearChat = viewModel::clearChatHistory,
                            onSwitchToRobotFace = {
                                navController.navigate(VmcRoutes.ROBOT_HOME) {
                                    popUpTo(VmcRoutes.ROBOT_HOME) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            isHandsFreeActive = isHandsFreeActive
                        )
                    }

                    composable(VmcRoutes.THEME_LIBRARY) {
                        ThemeLibraryScreen(
                            faceCustomization = config.faceCustomization,
                            favoriteEyeIds = config.favoriteEyeIds,
                            robotName = config.wake.robotName,
                            pose = pose,
                            onApplyEyeTheme = viewModel::updateFace,
                            onToggleFavorite = viewModel::toggleFavoriteEye,
                            onOpenEyeGallery = { navController.navigate(VmcRoutes.EYE_GALLERY) },
                            onOpenAppearanceEditor = { navController.navigate(VmcRoutes.APPEARANCE_EDITOR) },
                            onNavigateRoute = { r -> navController.navigate(r) }
                        )
                    }

                    composable(VmcRoutes.MEMORY) {
                        MemoryScreen(
                            memories = memories,
                            onAddMemory = viewModel::addMemory,
                            onUpdateMemory = viewModel::updateMemory,
                            onDeleteMemory = viewModel::deleteMemory,
                            onOpenDocuments = { navController.navigate(VmcRoutes.DOCUMENTS) },
                            onOpenBackup = { navController.navigate(VmcRoutes.BACKUP_RESTORE) },
                            onOpenConversationHistory = {
                                navController.navigate(VmcRoutes.CONVERSATION) {
                                    popUpTo(VmcRoutes.ROBOT_HOME) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onBack = null
                        )
                    }

                    composable(VmcRoutes.SETTINGS_CENTER) {
                        SettingsCenterScreen(
                            config = config,
                            telemetry = telemetry,
                            isFgsRunning = isFgsRunning,
                            onUpdateAppTheme = viewModel::updateAppTheme,
                            onNavigate = { route -> navController.navigate(route) },
                            onReopenSetupWizard = { forceShowWizard = true }
                        )
                    }

                    composable(VmcRoutes.CONTROL_HUB) {
                        ControlHubScreen(
                            onBack = { navController.popBackStack() },
                            onNavigate = { route -> navController.navigate(route) }
                        )
                    }

                    composable(VmcRoutes.EYE_GALLERY) {
                        EyeGalleryScreen(
                            faceCustomization = config.faceCustomization,
                            favoriteEyeIds = config.favoriteEyeIds,
                            robotName = config.wake.robotName,
                            pose = pose,
                            onSelectTheme = viewModel::updateFace,
                            onToggleFavorite = viewModel::toggleFavoriteEye,
                            onOpenAppearanceEditor = { navController.navigate(VmcRoutes.APPEARANCE_EDITOR) },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(VmcRoutes.APPEARANCE_EDITOR) {
                        AppearanceEditorScreen(
                            faceCustomization = config.faceCustomization,
                            savedCustomThemes = config.savedCustomThemes,
                            robotName = config.wake.robotName,
                            pose = pose,
                            onUpdateFace = viewModel::updateFace,
                            onSaveCustomTheme = viewModel::saveCustomEyeTheme,
                            onDeleteCustomTheme = viewModel::deleteCustomEyeTheme,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(VmcRoutes.PERSONALITY) {
                        PersonalityScreen(
                            personality = config.personality,
                            robotName = config.wake.robotName,
                            onUpdatePersonality = viewModel::updatePersonality,
                            onUpdateRobotName = { newName ->
                                viewModel.updateWake(config.wake.copy(robotName = newName))
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(VmcRoutes.WAKE_SETTINGS) {
                        WakeSettingsScreen(
                            wake = config.wake,
                            isFgsRunning = isFgsRunning,
                            onUpdateWake = viewModel::updateWake,
                            onToggleFgs = viewModel::toggleForegroundService,
                            onTestWakePhrase = handleMicAction,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(VmcRoutes.VOICE_SETTINGS) {
                        VoiceSettingsScreen(
                            voice = config.voice,
                            ttsReady = ttsReady,
                            installedVoices = installedVoices,
                            micLevel = micLevel,
                            hardwareAudioEffects = hardwareAudioEffects,
                            onUpdateVoice = viewModel::updateVoice,
                            onTestSpeaker = { viewModel.testSpeaker(null) },
                            onTestMic = {
                                if (viewModel.hasMicPermission()) viewModel.testMicrophoneLevel()
                                else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(VmcRoutes.AGENT_HUB) {
                        AgentHubScreen(
                            agentConfig = config.agent,
                            telemetry = telemetry,
                            liteRtSlotState = activeLocalModelState.slotState,
                            contextSources = viewModel.buildContextSourcesSnapshot(),
                            insights = agentInsights,
                            projects = agentProjects,
                            skills = agentSkills,
                            taskRuns = agentTaskRuns,
                            zFlip5Checks = ZFlip5CompatibilityInspector.inspect(
                                telemetry = telemetry,
                                isLiteRtReady = activeLocalModelState.slotState.isReadyInRam
                            ),
                            onUpdateAgentConfig = viewModel::updateAgentConfig,
                            onRefreshBriefing = viewModel::refreshProactiveBriefing,
                            onRunSmartBrief = viewModel::runAiSmartBrief,
                            onMarkInsightRead = viewModel::markInsightRead,
                            onDismissInsight = viewModel::dismissInsight,
                            onExecuteInsightAction = { ins ->
                                viewModel.executeInsightAction(ins) { route -> navController.navigate(route) }
                            },
                            onAddProject = viewModel::addAgentProject,
                            onUpdateProject = viewModel::updateAgentProject,
                            onDeleteProject = viewModel::deleteAgentProject,
                            onEnqueueTaskRun = viewModel::enqueueMikaTaskRun,
                            onPauseRun = viewModel::pauseMikaRun,
                            onResumeRun = viewModel::resumeMikaRun,
                            onCancelRun = viewModel::cancelMikaRun,
                            onAppendRunNote = viewModel::appendMikaRunNote,
                            onApproveRun = viewModel::approveMikaRun,
                            onTeachSkill = viewModel::teachPersonalSkill,
                            onReplaySkill = viewModel::replayPersonalSkill,
                            onDeleteSkill = viewModel::deletePersonalSkill,
                            onIngestSharedContext = viewModel::ingestSharedZaloOrMessage,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(VmcRoutes.AI_BRAIN) {
                        AiBrainScreen(
                            ai = config.ai,
                            privacy = config.privacy,
                            activeLocalState = activeLocalModelState,
                            crashState = crashRecoveryState,
                            onExitSafeMode = viewModel::exitSafeMode,
                            onClearCrashHistory = viewModel::clearCrashHistory,
                            onUpdateAi = viewModel::updateAiConfig,
                            onUpdatePrivacy = viewModel::updatePrivacy,
                            onSaveGeminiKey = viewModel::saveGeminiKey,
                            onSaveOpenAiKey = viewModel::saveOpenAiKey,
                            onTestConnection = viewModel::testOnlineConnection,
                            onLoadLocalModel = { viewModel.loadLocalModelIntoRam() },
                            onCancelLocalModel = viewModel::cancelLocalModelOperation,
                            onUnloadLocalModel = viewModel::unloadLocalModelFromRam,
                            onOpenModelManager = { navController.navigate(VmcRoutes.MODEL_MANAGER) },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(VmcRoutes.MODEL_MANAGER) {
                        ModelManagerScreen(
                            models = offlineModels,
                            activeModelId = config.ai.activeOfflineModelId,
                            telemetry = telemetry,
                            activeLocalState = activeLocalModelState,
                            crashState = crashRecoveryState,
                            runtimeTimeline = runtimeTimeline,
                            benchmarkResults = benchmarkResults,
                            isBenchmarkRunning = isBenchmarkRunning,
                            onExitSafeMode = viewModel::exitSafeMode,
                            onClearCrashHistory = viewModel::clearCrashHistory,
                            onReconcileModels = viewModel::reconcileOfflineModels,
                            onDownload = viewModel::downloadModel,
                            onPause = viewModel::pauseModelDownload,
                            onSelect = viewModel::selectOfflineModel,
                            onLoadIntoRam = viewModel::loadLocalModelIntoRam,
                            onCancelLoad = viewModel::cancelLocalModelOperation,
                            onUnloadFromRam = viewModel::unloadLocalModelFromRam,
                            onDelete = viewModel::deleteModel,
                            onBenchmark = viewModel::benchmarkModel,
                            onImportLocalModel = viewModel::importLocalModel,
                            onExportDiagnosticsReport = viewModel::exportRedactedDiagnosticsReport,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(VmcRoutes.DOCUMENTS) {
                        DocumentsScreen(
                            documents = documents,
                            onImportDocument = viewModel::importDocument,
                            onDeleteDocument = viewModel::deleteDocument,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(VmcRoutes.TOOLS) {
                        ToolsScreen(
                            tools = appContainer.toolRegistry.tools,
                            onExecuteTool = viewModel::runDirectTool,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(VmcRoutes.TASKS) {
                        TasksScreen(
                            tasks = tasks,
                            onAddTask = viewModel::addTask,
                            onToggleDone = viewModel::toggleTaskDone,
                            onDeleteTask = viewModel::deleteTask,
                            onScheduleTestReminder = { title ->
                                viewModel.runDirectTool(
                                    "create_reminder",
                                    "{\"title\":\"${title.replace("\"", "'")}\",\"delayMinutes\":1}"
                                )
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(VmcRoutes.COVER_MODE_SETTINGS) {
                        CoverModeSettingsScreen(
                            cover = config.coverScreen,
                            telemetry = telemetry,
                            onUpdateCover = viewModel::updateCoverScreen,
                            onLaunchPreview = {
                                viewModel.updateCoverScreen(config.coverScreen.copy(forceCoverPreview = true))
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(VmcRoutes.DESK_MODE_SETTINGS) {
                        DeskModeSettingsScreen(
                            desk = config.deskMode,
                            onUpdateDesk = viewModel::updateDeskMode,
                            onLaunchDeskMode = { viewModel.setDeskModeActive(true) },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(VmcRoutes.PERMISSIONS) {
                        PermissionsScreen(onBack = { navController.popBackStack() })
                    }

                    composable(VmcRoutes.PRIVACY_CENTER) {
                        PrivacyCenterScreen(
                            privacy = config.privacy,
                            isListening = isListening,
                            isFgsRunning = isFgsRunning,
                            isCameraActive = isCameraActive,
                            onUpdatePrivacy = viewModel::updatePrivacy,
                            onOpenPermissions = { navController.navigate(VmcRoutes.PERMISSIONS) },
                            onOpenBackup = { navController.navigate(VmcRoutes.BACKUP_RESTORE) },
                            onWipeAllData = viewModel::wipeAllPersonalData,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(VmcRoutes.PERFORMANCE_BATTERY) {
                        PerformanceBatteryScreen(
                            profile = config.performanceProfile,
                            sensors = config.sensors,
                            telemetry = telemetry,
                            onUpdateProfile = viewModel::updatePerformance,
                            onUpdateSensors = viewModel::updateSensors,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(VmcRoutes.BACKUP_RESTORE) {
                        BackupRestoreScreen(
                            onExportBackup = viewModel::exportBackup,
                            onImportBackup = viewModel::importBackup,
                            onWipeAllData = viewModel::wipeAllPersonalData,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(VmcRoutes.DIAGNOSTICS_LOGS) {
                        DiagnosticsLogsScreen(
                            config = config,
                            telemetry = telemetry,
                            latencyStats = latencyStats,
                            hardwareAudioEffects = hardwareAudioEffects,
                            isFgsRunning = isFgsRunning,
                            logs = logs,
                            crashState = crashRecoveryState,
                            onClearCrashHistory = viewModel::clearCrashHistory,
                            onExportReportText = viewModel::exportRedactedDiagnosticsReport,
                            onClearLogs = viewModel::clearLogs,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(VmcRoutes.ABOUT_APP) {
                        AboutAppScreen(
                            onOpenPrivacyCenter = { navController.navigate(VmcRoutes.PRIVACY_CENTER) },
                            onReopenSetupWizard = { forceShowWizard = true },
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
