package com.example.ui

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.ai.AiRequest
import com.example.data.ai.AiStreamEvent
import com.example.data.ai.SystemPromptBuilder
import com.example.data.ai.localengine.CrashRecoveryState
import com.example.data.ai.localengine.StructuredOutputValidator
import com.example.data.local.AgentInsightEntity
import com.example.data.local.AgentProjectEntity
import com.example.data.local.AgentSkillEntity
import com.example.data.local.AgentTaskRunEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.MemoryItemEntity
import com.example.data.local.RobotTaskEntity
import com.example.data.local.SystemLogEntity
import com.example.domain.model.ActiveLocalModelState
import com.example.domain.model.AgentActionType
import com.example.domain.model.AgentConfig
import com.example.domain.model.AiBrainMode
import com.example.domain.model.AiProviderConfig
import com.example.domain.model.AppearanceThemeConfig
import com.example.domain.model.BenchmarkRunResult
import com.example.domain.model.ChatMessage
import com.example.domain.model.ContextSourceStatus
import com.example.domain.model.CoverScreenConfig
import com.example.domain.model.DeskModeConfig
import com.example.domain.model.DoubleTapAction
import com.example.domain.model.FaceCustomization
import com.example.domain.model.LatencyStats
import com.example.domain.model.MemoryCategory
import com.example.domain.model.MemoryItem
import com.example.domain.model.MessageSender
import com.example.domain.model.OfflineModelCatalogEntry
import com.example.domain.model.PerformanceProfile
import com.example.domain.model.PersonalityConfig
import com.example.domain.model.PrivacyConfig
import com.example.domain.model.ProjectStatus
import com.example.domain.model.RobotConfig
import com.example.domain.model.RobotMood
import com.example.domain.model.SavedCustomEyeTheme
import com.example.domain.model.SensorConfig
import com.example.domain.model.VoiceConfig
import com.example.domain.model.WakeConfig
import com.example.service.RobotForegroundService
import com.example.tools.PendingToolConfirmation
import com.example.ui.components.RobotStateMachine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

class VmcRobotViewModel(private val container: AppContainer) : ViewModel() {

    val config: StateFlow<RobotConfig> = container.configState
    val telemetry = container.telemetryMonitor.telemetry

    val stateMachine = RobotStateMachine(viewModelScope).apply { start() }
    val mood = stateMachine.mood
    val facePose = stateMachine.pose

    val messages: StateFlow<List<ChatMessage>> = container.database.chatDao().observeAll()
        .map { list ->
            list.map {
                ChatMessage(
                    id = it.id,
                    sender = safeSender(it.sender),
                    text = it.text,
                    timestamp = it.timestamp,
                    engineLabel = it.engineLabel,
                    latencyMs = it.latencyMs,
                    toolUsed = it.toolUsed
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories: StateFlow<List<MemoryItem>> = container.database.memoryDao().observeAll()
        .map { list ->
            list.map {
                MemoryItem(
                    id = it.id,
                    category = safeMemoryCat(it.category),
                    title = it.title,
                    content = it.content,
                    createdAt = it.createdAt,
                    updatedAt = it.updatedAt
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val documents = container.database.documentDao().observeDocuments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val tasks = container.database.taskDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val systemLogs = container.database.systemLogDao().observeLatest()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val offlineModels = container.offlineModelManager.observeModels()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val agentProjects: StateFlow<List<AgentProjectEntity>> = container.database.agentProjectDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val agentInsights: StateFlow<List<AgentInsightEntity>> = container.database.agentInsightDao().observeActive()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unreadInsightCount: StateFlow<Int> = agentInsights
        .map { list -> list.count { !it.isRead } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val agentSkills: StateFlow<List<AgentSkillEntity>> = container.database.agentSkillDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val agentTaskRuns: StateFlow<List<AgentTaskRunEntity>> = container.database.agentTaskRunDao().observeLatest()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeLocalModelState: StateFlow<ActiveLocalModelState> = container.modelLifecycleManager.slotState
    val runtimeTimeline = container.modelLifecycleManager.runtimeTimeline
    val crashRecoveryState: StateFlow<CrashRecoveryState> = container.crashRecoveryGuard.state

    private val _benchmarkResults = MutableStateFlow<List<BenchmarkRunResult>>(emptyList())
    val benchmarkResults: StateFlow<List<BenchmarkRunResult>> = _benchmarkResults.asStateFlow()

    private val _isBenchmarkRunning = MutableStateFlow(false)
    val isBenchmarkRunning: StateFlow<Boolean> = _isBenchmarkRunning.asStateFlow()

    val isListening = container.voiceEngine.isListening
    val isSpeaking = container.voiceEngine.isSpeaking
    val partialTranscript = container.voiceEngine.partialTranscript
    val micLevel = container.voiceEngine.micLevel
    val availableVoices = container.voiceEngine.availableVietnameseVoices
    val ttsReady = container.voiceEngine.ttsReady
    val hardwareAudioEffects = container.voiceEngine.hardwareEffectsStatus

    val isFgsRunning = RobotForegroundService.isServiceRunning
    val isFgsMicMuted = RobotForegroundService.isMicMuted

    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply.asStateFlow()

    private val _isAiBusy = MutableStateFlow(false)
    val isAiBusy: StateFlow<Boolean> = _isAiBusy.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingToolConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingToolConfirmation?> = _pendingConfirmation.asStateFlow()

    private val _isDeskModeActive = MutableStateFlow(false)
    val isDeskModeActive: StateFlow<Boolean> = _isDeskModeActive.asStateFlow()

    private val _isCoverQuickMenuOpen = MutableStateFlow(false)
    val isCoverQuickMenuOpen: StateFlow<Boolean> = _isCoverQuickMenuOpen.asStateFlow()

    private val _latencyStats = MutableStateFlow(LatencyStats())
    val latencyStats: StateFlow<LatencyStats> = _latencyStats.asStateFlow()

    private val _isCameraModeActive = MutableStateFlow(false)
    val isCameraModeActive: StateFlow<Boolean> = _isCameraModeActive.asStateFlow()

    private val _isHandsFreeActive = MutableStateFlow(false)
    val isHandsFreeActive: StateFlow<Boolean> = _isHandsFreeActive.asStateFlow()

    private var activeAiJob: Job? = null
    private var continuousTurnJob: Job? = null
    private var lastChargingState: Boolean? = null
    private var _isCoverOrActiveListeningSession = false
    private var sessionExpiresAtMs = 0L
    private var userCancelledVoice = false
    private var isAppInForeground = true
    private var consecutiveSilenceRetries = 0

    init {
        wireVoiceCallbacks()
        wireSensorCallbacks()
        observeConfigAndTelemetry()
        observeAgentTaskMood()
        viewModelScope.launch {
            runCatching {
                container.agentCore.runProactiveCycle(config.value, telemetry.value, forceRefresh = false)
            }
        }
    }

    private fun observeAgentTaskMood() {
        viewModelScope.launch {
            container.agentTaskCenter.activeAgentMood.collect { agentMood ->
                if (!_isAiBusy.value && !isListening.value && !isSpeaking.value) {
                    if (agentMood != null) {
                        stateMachine.transitionTo(agentMood)
                    } else if (stateMachine.mood.value in setOf(
                            RobotMood.PLANNING, RobotMood.READING, RobotMood.SEARCHING,
                            RobotMood.EXECUTING, RobotMood.WAITING_APPROVAL, RobotMood.SUCCESS
                        )
                    ) {
                        stateMachine.transitionTo(RobotMood.IDLE)
                    }
                }
            }
        }
    }

    private fun wireVoiceCallbacks() {
        val ve = container.voiceEngine
        ve.onSpeakingAmplitude = { amp ->
            stateMachine.updateVoiceAmplitude(amp)
        }
        ve.onSpeakingFinished = {
            if (!_isAiBusy.value) {
                val cfg = config.value
                val shouldRearm = cfg.voice.continuousConversation &&
                    (_isHandsFreeActive.value || _isCoverOrActiveListeningSession) &&
                    !userCancelledVoice &&
                    isAppInForeground &&
                    ve.hasRecordPermission()

                if (shouldRearm) {
                    scheduleHandsFreeRelisten(380L)
                } else {
                    _isCoverOrActiveListeningSession = false
                    _isHandsFreeActive.value = false
                    stateMachine.transitionTo(RobotMood.IDLE)
                }
            }
        }
        ve.onSpeechResult = { transcript ->
            consecutiveSilenceRetries = 0
            val wakePhrase = config.value.wake.wakePhrase
            val isWakeMatch = ve.matchesWakePhrase(transcript, wakePhrase, config.value.wake.sensitivity) ||
                ve.matchesWakePhrase(transcript, "Lạc Lạc ơi", config.value.wake.sensitivity) ||
                ve.matchesWakePhrase(transcript, "Em bé ơi", config.value.wake.sensitivity)

            val clean = if (isWakeMatch) {
                val stripped = ve.stripWakePhrase(transcript, wakePhrase)
                if (stripped.isBlank()) {
                    _isHandsFreeActive.value = config.value.voice.continuousConversation
                    _isCoverOrActiveListeningSession = true
                    sessionExpiresAtMs = System.currentTimeMillis() + config.value.wake.conversationTimeoutSec * 1000L
                    stateMachine.transitionTo(RobotMood.SPEAKING)
                    ve.speak("Dạ ${config.value.personality.robotPronoun} nghe đây ${config.value.personality.userAddress} ơi!")
                    ""
                } else stripped
            } else {
                transcript
            }
            if (clean.isNotBlank()) {
                if (isVoiceStopCommand(clean)) {
                    _isHandsFreeActive.value = false
                    _isCoverOrActiveListeningSession = false
                    userCancelledVoice = true
                    continuousTurnJob?.cancel()
                    stateMachine.transitionTo(RobotMood.SPEAKING)
                    ve.speak("Dạ vâng, khi nào cần ${config.value.personality.userAddress} cứ chạm nhẹ một lần để gọi ${config.value.personality.robotPronoun} nhé!")
                } else {
                    sessionExpiresAtMs = System.currentTimeMillis() + config.value.wake.conversationTimeoutSec * 1000L
                    sendMessage(clean, speakReply = true)
                }
            }
        }
        ve.onSpeechErrorDetail = { errorCode, err, isRecoverableSilence ->
            val cfg = config.value
            val canAutoRetry = isRecoverableSilence &&
                cfg.voice.continuousConversation &&
                _isHandsFreeActive.value &&
                !userCancelledVoice &&
                isAppInForeground &&
                !_isAiBusy.value &&
                !isSpeaking.value &&
                ve.hasRecordPermission()

            if (canAutoRetry) {
                consecutiveSilenceRetries++
                if (consecutiveSilenceRetries >= 25) {
                    _isHandsFreeActive.value = false
                    _isCoverOrActiveListeningSession = false
                    stateMachine.transitionTo(RobotMood.IDLE)
                    _statusBanner.value = "Tạm nghỉ chế độ rảnh tay sau thời gian yên lặng — chạm 1 lần để trò chuyện tiếp."
                } else {
                    val delayMs = if (errorCode == android.speech.SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 900L else 480L
                    scheduleHandsFreeRelisten(delayMs)
                }
            } else {
                _isHandsFreeActive.value = false
                _isCoverOrActiveListeningSession = false
                stateMachine.transitionTo(RobotMood.CONFUSED, 1800L)
                _statusBanner.value = err
            }
        }
        ve.onSpeechError = { err ->
            _isHandsFreeActive.value = false
            _isCoverOrActiveListeningSession = false
            stateMachine.transitionTo(RobotMood.CONFUSED, 1800L)
            _statusBanner.value = err
        }
    }

    private fun scheduleHandsFreeRelisten(delayMs: Long) {
        continuousTurnJob?.cancel()
        continuousTurnJob = viewModelScope.launch {
            delay(delayMs)
            val ve = container.voiceEngine
            if (isAppInForeground &&
                (_isHandsFreeActive.value || _isCoverOrActiveListeningSession) &&
                !userCancelledVoice &&
                !_isAiBusy.value &&
                !ve.isListening.value &&
                !ve.isSpeaking.value &&
                ve.hasRecordPermission()
            ) {
                stateMachine.transitionTo(RobotMood.LISTENING)
                ve.startListening(
                    preferOffline = shouldPreferOfflineStt(),
                    allowOnlineFallback = shouldAllowOnlineSttFallback()
                )
            }
        }
    }

    private fun shouldPreferOfflineStt(): Boolean {
        val mode = config.value.ai.brainMode
        return mode == AiBrainMode.OFFLINE || !telemetry.value.isNetworkConnected
    }

    private fun shouldAllowOnlineSttFallback(): Boolean {
        return config.value.ai.brainMode != AiBrainMode.OFFLINE && telemetry.value.isNetworkConnected
    }

    private fun wireSensorCallbacks() {
        container.sensorMonitor.onTiltChanged = { x, y ->
            stateMachine.updateSensorTilt(x, y)
        }
        container.sensorMonitor.onShakeDetected = {
            if (config.value.sensors.shakeToSurprise) {
                stateMachine.transitionTo(RobotMood.SURPRISED, 2200L)
                _statusBanner.value = "Ối! ${config.value.wake.robotName} vừa bị lắc nhẹ nè!"
            }
        }
    }

    private fun observeConfigAndTelemetry() {
        viewModelScope.launch {
            combine(
                config,
                telemetry,
                container.voiceEngine.sttLatencyMs,
                container.voiceEngine.ttsLatencyMs
            ) { cfg, tel, sttMs, ttsMs ->
                Triple(cfg, tel, Pair(sttMs, ttsMs))
            }.collect { (cfg, tel, lat) ->
                container.voiceEngine.applyConfig(cfg.voice)
                container.sensorMonitor.updateConfig(cfg.sensors.shakeToSurprise, cfg.sensors.tiltEyeTracking)

                val thermalThrottle = tel.thermalStatusCode >= 3
                val idleFps = if (thermalThrottle) 12 else cfg.performanceProfile.idleFps
                val activeFps = if (thermalThrottle) 30 else cfg.performanceProfile.activeFps
                stateMachine.configurePerformance(
                    idleFps = idleFps,
                    activeFps = activeFps,
                    sleepAfterSec = cfg.wake.autoSleepAfterSec,
                    tiltEnabled = cfg.sensors.tiltEyeTracking,
                    blinkSpeed = cfg.faceCustomization.blinkSpeed
                )

                if (cfg.sensors.reactToCharging && lastChargingState != null && lastChargingState != tel.isCharging) {
                    if (tel.isCharging) {
                        stateMachine.transitionTo(RobotMood.HAPPY, 2500L)
                        _statusBanner.value = "Đang sạc pin rồi, ${cfg.wake.robotName} tràn đầy năng lượng!"
                    }
                }
                lastChargingState = tel.isCharging

                if (cfg.sensors.reactToLowBattery && tel.batteryPercent <= 15 && !tel.isCharging &&
                    stateMachine.mood.value == RobotMood.IDLE
                ) {
                    stateMachine.transitionTo(RobotMood.LOW_BATTERY, 4000L)
                }

                _latencyStats.value = _latencyStats.value.copy(
                    sttLatencyMs = lat.first,
                    ttsLatencyMs = lat.second
                )
            }
        }
    }

    fun attachActivityWindow(activity: Activity) {
        container.telemetryMonitor.observeWindowPosture(activity)
    }

    fun onLifecycleState(resumed: Boolean) {
        isAppInForeground = resumed
        stateMachine.setRenderingActive(resumed && !_isBenchmarkRunning.value)
        if (resumed) {
            container.sensorMonitor.start()
            if (_isHandsFreeActive.value &&
                config.value.voice.continuousConversation &&
                !userCancelledVoice &&
                !_isAiBusy.value &&
                !isSpeaking.value &&
                !isListening.value &&
                hasMicPermission()
            ) {
                scheduleHandsFreeRelisten(420L)
            }
        } else {
            container.sensorMonitor.stop()
            continuousTurnJob?.cancel()
            if (isListening.value) {
                container.voiceEngine.stopListening()
            }
        }
    }

    fun hasMicPermission(): Boolean = container.voiceEngine.hasRecordPermission()

    fun onMicPermissionResult(granted: Boolean) {
        if (granted) {
            toggleListening()
        } else {
            _isHandsFreeActive.value = false
            _statusBanner.value = "Cần cấp quyền Micro để trò chuyện bằng giọng nói với ${config.value.wake.robotName}."
        }
    }

    fun toggleListening() {
        stateMachine.markInteraction()
        continuousTurnJob?.cancel()
        if (isSpeaking.value && config.value.voice.allowBargeIn) {
            // Barge-in: interrupt robot speech and immediately continue listening hands-free
            container.voiceEngine.stopSpeaking()
            userCancelledVoice = false
            consecutiveSilenceRetries = 0
            _isHandsFreeActive.value = config.value.voice.continuousConversation
            _isCoverOrActiveListeningSession = true
            sessionExpiresAtMs = System.currentTimeMillis() + config.value.wake.conversationTimeoutSec * 1000L
            stateMachine.transitionTo(RobotMood.LISTENING)
            container.voiceEngine.startListening(
                preferOffline = shouldPreferOfflineStt(),
                allowOnlineFallback = shouldAllowOnlineSttFallback()
            )
            return
        }
        if (_isHandsFreeActive.value || isListening.value) {
            userCancelledVoice = true
            _isHandsFreeActive.value = false
            _isCoverOrActiveListeningSession = false
            consecutiveSilenceRetries = 0
            container.voiceEngine.stopListening()
            stateMachine.transitionTo(RobotMood.IDLE)
        } else {
            if (!hasMicPermission()) {
                _statusBanner.value = "Chưa có quyền Micro (RECORD_AUDIO)."
                return
            }
            userCancelledVoice = false
            consecutiveSilenceRetries = 0
            _isHandsFreeActive.value = config.value.voice.continuousConversation
            _isCoverOrActiveListeningSession = true
            sessionExpiresAtMs = System.currentTimeMillis() + config.value.wake.conversationTimeoutSec * 1000L
            stateMachine.transitionTo(RobotMood.LISTENING)
            container.voiceEngine.startListening(
                preferOffline = shouldPreferOfflineStt(),
                allowOnlineFallback = shouldAllowOnlineSttFallback()
            )
        }
    }

    fun onFaceTap() {
        stateMachine.markInteraction()
        if (!config.value.wake.touchToWakeEnabled) return
        if (stateMachine.mood.value == RobotMood.SLEEPING) {
            stateMachine.wakeUp()
            if (hasMicPermission() && !_isHandsFreeActive.value && !isListening.value) {
                toggleListening()
            }
            return
        }
        toggleListening()
    }

    fun onFaceDoubleTap() {
        stateMachine.markInteraction()
        when (config.value.wake.doubleTapAction) {
            DoubleTapAction.TOGGLE_SLEEP -> {
                if (stateMachine.mood.value == RobotMood.SLEEPING) {
                    stateMachine.wakeUp()
                } else {
                    _isHandsFreeActive.value = false
                    _isCoverOrActiveListeningSession = false
                    continuousTurnJob?.cancel()
                    if (isListening.value) container.voiceEngine.stopListening()
                    stateMachine.transitionTo(RobotMood.SLEEPING)
                }
            }
            DoubleTapAction.OPEN_QUICK_MENU -> _isCoverQuickMenuOpen.value = !_isCoverQuickMenuOpen.value
            DoubleTapAction.TOGGLE_MUTE -> {
                userCancelledVoice = true
                _isHandsFreeActive.value = false
                _isCoverOrActiveListeningSession = false
                continuousTurnJob?.cancel()
                if (isSpeaking.value) container.voiceEngine.stopSpeaking()
                if (isListening.value) container.voiceEngine.stopListening()
                stateMachine.transitionTo(RobotMood.IDLE)
            }
            DoubleTapAction.CYCLE_EXPRESSION -> {
                val funMoods = listOf(RobotMood.HAPPY, RobotMood.CURIOUS, RobotMood.SURPRISED, RobotMood.IDLE)
                val next = funMoods[(funMoods.indexOf(stateMachine.mood.value) + 1) % funMoods.size]
                stateMachine.transitionTo(next, 2500L)
            }
        }
    }

    fun onFaceLongPress() {
        stateMachine.markInteraction()
        _isCoverQuickMenuOpen.value = true
    }

    fun dismissCoverQuickMenu() {
        _isCoverQuickMenuOpen.value = false
    }

    fun cancelActiveAiTask() {
        activeAiJob?.cancel()
        activeAiJob = null
        continuousTurnJob?.cancel()
        userCancelledVoice = true
        _isHandsFreeActive.value = false
        _isCoverOrActiveListeningSession = false
        consecutiveSilenceRetries = 0
        _isAiBusy.value = false
        _streamingReply.value = ""
        container.voiceEngine.stopListening()
        container.voiceEngine.stopSpeaking()
        stateMachine.transitionTo(RobotMood.IDLE)
        _statusBanner.value = "Đã dừng tác vụ AI & âm thanh."
    }

    fun sendMessage(text: String, imageUri: Uri? = null, speakReply: Boolean = false) {
        val clean = text.trim()
        if (clean.isBlank() && imageUri == null) return
        stateMachine.markInteraction()

        activeAiJob?.cancel()
        activeAiJob = viewModelScope.launch {
            _isAiBusy.value = true
            _streamingReply.value = ""
            stateMachine.transitionTo(RobotMood.THINKING)

            val userMsg = ChatMessageEntity(
                sender = MessageSender.USER.name,
                text = if (imageUri != null && clean.isBlank()) "[Đã gửi hình ảnh]" else clean
            )
            withContext(Dispatchers.IO) {
                container.database.chatDao().insert(userMsg)
            }

            val cfg = config.value
            val tel = telemetry.value
            val routing = container.hybridRouter.resolveProvider(cfg, tel, clean)

            val rag = container.localRagEngine.retrieveContext(
                query = clean,
                includeMemories = !routing.provider.isOnline || cfg.privacy.sendMemoryContextToOnlineAi,
                includeDocuments = !routing.provider.isOnline || cfg.privacy.sendDocumentContextToOnlineAi
            )
            val agentContext = if (!routing.provider.isOnline || cfg.privacy.sendMemoryContextToOnlineAi) {
                container.agentCore.buildUnifiedContextSnapshot(cfg, tel)
            } else ""
            val toolDesc = container.toolRegistry.buildPromptSchemaSummary()
            val systemPrompt = SystemPromptBuilder.build(cfg, rag.memoryContext, rag.documentContext, toolDesc, agentContext)
            val imageB64 = imageUri?.let { encodeImageToBase64Jpeg(container.app, it) }

            val recent = messages.value.takeLast(10)
            val req = AiRequest(
                userText = clean.ifBlank { "Hãy mô tả và phân tích hình ảnh này giúp mình." },
                recentHistory = recent,
                systemPrompt = systemPrompt,
                memoryContext = rag.memoryContext,
                documentContext = rag.documentContext,
                imageBase64Jpeg = imageB64,
                toolDescriptions = toolDesc
            )

            // Observe conversation turn asynchronously for autonomous project/preference extraction
            if (clean.isNotBlank()) {
                launch(Dispatchers.IO) {
                    container.agentCore.observeAndExtractFromTurn(clean, cfg)
                }
            }

            _latencyStats.value = _latencyStats.value.copy(activeEngineName = routing.provider.displayName)
            var usedToolLabel: String? = null

            try {
                routing.provider.generateStreaming(req).collect { ev ->
                    when (ev) {
                        is AiStreamEvent.Token -> {
                            _streamingReply.value += ev.text
                        }
                        is AiStreamEvent.ToolCall -> {
                            val toolRes = container.toolRegistry.execute(ev.toolName, ev.argsJson, confirmedByUser = false)
                            usedToolLabel = ev.toolName
                            if (toolRes.pendingConfirmation != null) {
                                _pendingConfirmation.value = toolRes.pendingConfirmation
                            } else {
                                withContext(Dispatchers.IO) {
                                    container.database.chatDao().insert(
                                        ChatMessageEntity(
                                            sender = MessageSender.SYSTEM.name,
                                            text = toolRes.messageVi,
                                            engineLabel = "Tool: ${ev.toolName}"
                                        )
                                    )
                                }
                            }
                        }
                        is AiStreamEvent.Completed -> {
                            val parsedMood = parseMoodTag(ev.fullText)
                            val cleanNoThink = StructuredOutputValidator.sanitizeForUserAndTts(ev.fullText, stripThinking = true)
                            val displayReply = cleanNoThink
                                .replace(Regex("\\[\\[TOOL:.*?\\]\\]"), "")
                                .replace(Regex("\\[MOOD:[A-Z_]+\\]"), "")
                                .trim()
                                .ifBlank { "Dạ xong rồi ạ!" }

                            withContext(Dispatchers.IO) {
                                container.database.chatDao().insert(
                                    ChatMessageEntity(
                                        sender = MessageSender.ROBOT.name,
                                        text = displayReply,
                                        engineLabel = ev.engineLabel,
                                        latencyMs = ev.latencyMs,
                                        toolUsed = usedToolLabel
                                    )
                                )
                                container.database.systemLogDao().insert(
                                    SystemLogEntity(
                                        level = "INFO",
                                        category = "AI",
                                        message = "${ev.engineLabel} • ${ev.latencyMs}ms • ${"%.1f".format(ev.tokensPerSec)} tok/s"
                                    )
                                )
                            }
                            _latencyStats.value = _latencyStats.value.copy(
                                aiLatencyMs = ev.latencyMs,
                                lastTokensPerSec = ev.tokensPerSec,
                                activeEngineName = ev.engineLabel
                            )
                            _streamingReply.value = ""
                            _isAiBusy.value = false

                            if (speakReply) {
                                if (container.voiceEngine.ttsReady.value) {
                                    stateMachine.transitionTo(RobotMood.SPEAKING)
                                    container.voiceEngine.speak(displayReply)
                                } else {
                                    _statusBanner.value = "Thiết bị chưa bật giọng nói Tiếng Việt (TTS), đã hiển thị câu trả lời."
                                    stateMachine.transitionTo(parsedMood ?: RobotMood.HAPPY, 2500L)
                                    if (cfg.voice.continuousConversation && _isHandsFreeActive.value && !userCancelledVoice) {
                                        scheduleHandsFreeRelisten(1200L)
                                    }
                                }
                            } else {
                                stateMachine.transitionTo(parsedMood ?: RobotMood.HAPPY, 2500L)
                                if (cfg.voice.continuousConversation && _isHandsFreeActive.value && !userCancelledVoice) {
                                    scheduleHandsFreeRelisten(1000L)
                                }
                            }
                        }
                        is AiStreamEvent.Error -> {
                            _streamingReply.value = ""
                            _isAiBusy.value = false
                            stateMachine.transitionTo(RobotMood.ERROR, 3000L)
                            _statusBanner.value = ev.messageVi
                            withContext(Dispatchers.IO) {
                                container.database.chatDao().insert(
                                    ChatMessageEntity(
                                        sender = MessageSender.SYSTEM.name,
                                        text = ev.messageVi,
                                        engineLabel = "Hệ thống"
                                    )
                                )
                                container.database.systemLogDao().insert(
                                    SystemLogEntity(level = "ERROR", category = "AI", message = ev.messageVi)
                                )
                            }
                            if (cfg.voice.continuousConversation && _isHandsFreeActive.value && !userCancelledVoice) {
                                scheduleHandsFreeRelisten(1600L)
                            }
                        }
                    }
                }
            } catch (ce: CancellationException) {
                _streamingReply.value = ""
                _isAiBusy.value = false
                throw ce
            } catch (t: Throwable) {
                _streamingReply.value = ""
                _isAiBusy.value = false
                stateMachine.transitionTo(RobotMood.ERROR, 3000L)
                _statusBanner.value = t.message ?: "Có lỗi khi xử lý phản hồi AI."
            }
        }
    }

    fun confirmPendingTool(allow: Boolean) {
        val pending = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        if (!allow) {
            _statusBanner.value = "Đã hủy thao tác ${pending.titleVi}."
            return
        }
        viewModelScope.launch {
            val res = container.toolRegistry.execute(pending.toolId, pending.argsJson, confirmedByUser = true)
            _statusBanner.value = res.messageVi
            withContext(Dispatchers.IO) {
                container.database.chatDao().insert(
                    ChatMessageEntity(
                        sender = MessageSender.SYSTEM.name,
                        text = res.messageVi,
                        engineLabel = "Tool: ${pending.toolId}"
                    )
                )
            }
        }
    }

    fun runDirectTool(toolId: String, argsJson: String = "{}") {
        viewModelScope.launch {
            val res = container.toolRegistry.execute(toolId, argsJson, confirmedByUser = false)
            if (res.pendingConfirmation != null) {
                _pendingConfirmation.value = res.pendingConfirmation
            } else {
                _statusBanner.value = res.messageVi
            }
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    // Settings & Persistence helpers
    fun completeSetup() = viewModelScope.launch { container.prefs.setSetupCompleted(true) }
    fun updateAppTheme(t: AppearanceThemeConfig) = viewModelScope.launch { container.prefs.updateAppTheme(t) }
    fun updateFace(face: FaceCustomization) = viewModelScope.launch { container.prefs.updateFaceCustomization(face) }
    fun toggleFavoriteEye(eyeId: String) = viewModelScope.launch { container.prefs.toggleFavoriteEye(eyeId) }
    fun saveLibraryItem(itemId: String, title: String) = viewModelScope.launch {
        container.prefs.markLibraryItemSaved(itemId)
        _statusBanner.value = "Đã lưu \"$title\" vào bộ sưu tập cá nhân."
    }
    fun saveCustomEyeTheme(label: String) = viewModelScope.launch {
        val clean = label.trim().ifBlank { "Theme riêng" }
        val theme = SavedCustomEyeTheme(
            id = "custom_${System.currentTimeMillis()}",
            label = clean,
            customization = config.value.faceCustomization
        )
        container.prefs.saveCustomEyeTheme(theme)
        _statusBanner.value = "Đã lưu theme riêng \"$clean\"."
    }
    fun deleteCustomEyeTheme(id: String) = viewModelScope.launch {
        container.prefs.deleteCustomEyeTheme(id)
        _statusBanner.value = "Đã xóa theme riêng."
    }
    fun setCameraModeActive(active: Boolean) {
        _isCameraModeActive.value = active
    }
    fun speakText(text: String) {
        if (!container.voiceEngine.ttsReady.value) {
            _statusBanner.value = "Chưa có dữ liệu giọng Tiếng Việt (TTS) trên thiết bị."
            return
        }
        userCancelledVoice = true
        _isCoverOrActiveListeningSession = false
        stateMachine.transitionTo(RobotMood.SPEAKING)
        container.voiceEngine.speak(text)
    }
    fun updatePersonality(p: PersonalityConfig) = viewModelScope.launch { container.prefs.updatePersonality(p) }
    fun updateWake(w: WakeConfig) = viewModelScope.launch { container.prefs.updateWake(w) }
    fun updateVoice(v: VoiceConfig) = viewModelScope.launch { container.prefs.updateVoice(v) }
    fun updateCoverScreen(c: CoverScreenConfig) = viewModelScope.launch { container.prefs.updateCoverScreen(c) }
    fun updateDeskMode(d: DeskModeConfig) = viewModelScope.launch { container.prefs.updateDeskMode(d) }
    fun updateSensors(s: SensorConfig) = viewModelScope.launch { container.prefs.updateSensors(s) }
    fun updatePrivacy(p: PrivacyConfig) = viewModelScope.launch { container.prefs.updatePrivacy(p) }
    fun updateAiConfig(a: AiProviderConfig) = viewModelScope.launch { container.prefs.updateAiProviderConfig(a) }
    fun updatePerformance(p: PerformanceProfile) = viewModelScope.launch { container.prefs.updatePerformanceProfile(p) }

    fun saveGeminiKey(key: String) = viewModelScope.launch {
        container.prefs.saveGeminiApiKey(key)
        _statusBanner.value = if (key.isBlank()) "Đã xóa Gemini API key." else "Đã mã hóa & lưu Gemini API key bằng Android Keystore."
    }

    fun saveOpenAiKey(key: String) = viewModelScope.launch {
        container.prefs.saveOpenAiApiKey(key)
        _statusBanner.value = if (key.isBlank()) "Đã xóa OpenAI API key." else "Đã mã hóa & lưu OpenAI API key bằng Android Keystore."
    }

    fun testOnlineConnection() {
        viewModelScope.launch {
            val provider = when (config.value.ai.providerType) {
                com.example.domain.model.AiProviderType.GEMINI -> container.geminiProvider
                else -> container.openAiProvider
            }
            val res = provider.testConnection()
            _statusBanner.value = res.getOrElse { "Kiểm tra thất bại: ${it.message}" }
        }
    }

    fun setDeskModeActive(active: Boolean) {
        _isDeskModeActive.value = active
    }

    fun toggleForegroundService(enable: Boolean) {
        if (enable) {
            if (!container.voiceEngine.hasRecordPermission()) {
                _statusBanner.value = "Cần cấp quyền Micro trước khi bật dịch vụ nghe nền."
                return
            }
            RobotForegroundService.start(container.app, config.value.wake.robotName)
            _statusBanner.value = "Đã bật dịch vụ nền nghe câu gọi đánh thức."
        } else {
            RobotForegroundService.stop(container.app)
            _statusBanner.value = "Đã tắt dịch vụ nghe nền."
        }
    }

    // Memory CRUD
    fun addMemory(category: MemoryCategory, title: String, content: String) {
        if (title.isBlank() && content.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            container.database.memoryDao().insert(
                MemoryItemEntity(
                    category = category.name,
                    title = title.ifBlank { category.labelVi },
                    content = content
                )
            )
        }
    }

    fun updateMemory(item: MemoryItem) {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.memoryDao().update(
                MemoryItemEntity(
                    id = item.id,
                    category = item.category.name,
                    title = item.title,
                    content = item.content,
                    createdAt = item.createdAt,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.memoryDao().deleteById(id)
        }
    }

    // Document RAG
    fun importDocument(uri: Uri) {
        viewModelScope.launch {
            val res = container.documentImporter.importUri(uri)
            _statusBanner.value = res.fold(
                onSuccess = { "Đã nhập tài liệu \"${it.title}\" (${it.chunkCount} đoạn RAG)." },
                onFailure = { it.message ?: "Không thể nhập tài liệu." }
            )
        }
    }

    fun deleteDocument(docId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.documentDao().deleteChunksByDocument(docId)
            container.database.documentDao().deleteDocumentById(docId)
        }
    }

    // Tasks
    fun addTask(title: String, notes: String = "") {
        if (title.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            container.database.taskDao().insert(RobotTaskEntity(title = title.trim(), notes = notes.trim()))
        }
    }

    fun toggleTaskDone(task: RobotTaskEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.taskDao().update(task.copy(isCompleted = !task.isCompleted))
        }
    }

    fun deleteTask(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.taskDao().deleteById(id)
        }
    }

    // Offline Models
    fun downloadModel(entry: OfflineModelCatalogEntry) {
        val tel = telemetry.value
        container.offlineModelManager.startOrResumeDownload(
            entry = entry,
            freeStorageMb = (tel.freeStorageGb * 1024f).toLong(),
            totalRamMb = tel.totalRamMb
        )
    }

    fun pauseModelDownload(id: String) = container.offlineModelManager.pauseDownload(id)

    fun deleteModel(id: String) {
        viewModelScope.launch {
            try {
                if (activeLocalModelState.value.activeModelId == id && activeLocalModelState.value.slotState.isReadyInRam) {
                    container.modelLifecycleManager.unloadActiveModel()
                }
                container.offlineModelManager.deleteModel(id)
                _statusBanner.value = "Đã xóa mô hình offline."
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _statusBanner.value = t.message ?: "Không thể xóa mô hình offline."
            }
        }
    }

    fun selectOfflineModel(id: String) {
        viewModelScope.launch {
            try {
                container.prefs.updateAiProviderConfig(config.value.ai.copy(activeOfflineModelId = id))
                container.modelLifecycleManager.selectModel(id)
                loadLocalModelIntoRam(id)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _statusBanner.value = t.message ?: "Không thể chuyển mô hình offline."
            }
        }
    }

    fun loadLocalModelIntoRam(modelId: String = config.value.ai.activeOfflineModelId) {
        viewModelScope.launch {
            stateMachine.setRenderingActive(false)
            try {
                stateMachine.transitionTo(RobotMood.LOADING_MODEL)
                val res = container.modelLifecycleManager.ensureModelActive(modelId, config.value, telemetry.value)
                stateMachine.transitionTo(if (res.isSuccess) RobotMood.SUCCESS else RobotMood.CONFUSED, 2000L)
                _statusBanner.value = res.getOrElse { it.message ?: "Không thể nạp mô hình vào RAM." }
            } catch (ce: CancellationException) {
                stateMachine.transitionTo(RobotMood.IDLE)
                throw ce
            } catch (t: Throwable) {
                stateMachine.transitionTo(RobotMood.CONFUSED, 2000L)
                _statusBanner.value = t.message ?: "Không thể nạp mô hình vào RAM."
            } finally {
                stateMachine.setRenderingActive(isAppInForeground && !_isBenchmarkRunning.value)
            }
        }
    }

    fun exitSafeMode() {
        container.crashRecoveryGuard.exitSafeMode()
        container.modelLifecycleManager.selectModel(config.value.ai.activeOfflineModelId)
        _statusBanner.value = "Đã thoát Safe Mode. Bạn có thể nạp thủ công mô hình trong Dual Local Engine 4.0."
    }

    fun enableManualSafeMode() {
        viewModelScope.launch {
            runCatching { container.modelLifecycleManager.unloadActiveModel() }
            container.crashRecoveryGuard.enableManualSafeMode()
            container.modelLifecycleManager.selectModel(config.value.ai.activeOfflineModelId)
            _statusBanner.value = "Đã bật Safe Mode — tạm tắt Local AI Engine để khởi động nhẹ nhàng."
        }
    }

    fun clearCrashHistory() {
        container.crashRecoveryGuard.clearCrashHistory()
        container.modelLifecycleManager.selectModel(config.value.ai.activeOfflineModelId)
        _statusBanner.value = "Đã xóa lịch sử sự cố & đặt lại trạng thái an toàn."
    }

    fun cancelLocalModelOperation() {
        container.modelLifecycleManager.cancelActiveOperation()
        _statusBanner.value = "Đã gửi yêu cầu hủy thao tác nạp/chạy mô hình."
    }

    fun unloadLocalModelFromRam() {
        viewModelScope.launch {
            try {
                val msg = container.modelLifecycleManager.unloadActiveModel()
                _statusBanner.value = msg
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _statusBanner.value = t.message ?: "Không thể giải phóng RAM mô hình."
            }
        }
    }

    fun reconcileOfflineModels() {
        viewModelScope.launch {
            try {
                val actions = container.offlineModelManager.reconcileExistingModels()
                if (actions.isNotEmpty()) {
                    _statusBanner.value = actions.first()
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _statusBanner.value = "Không thể kiểm tra danh sách mô hình cục bộ: ${t.message ?: "Lỗi I/O"}"
            }
        }
    }

    fun importLocalModel(uri: Uri) {
        viewModelScope.launch {
            try {
                val res = container.offlineModelManager.importLocalModel(uri)
                _statusBanner.value = res.getOrElse { it.message ?: "Lỗi nhập mô hình." }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _statusBanner.value = t.message ?: "Lỗi nhập mô hình."
            }
        }
    }

    fun benchmarkModel(id: String) {
        viewModelScope.launch {
            _isBenchmarkRunning.value = true
            // Minimal verification mode: pause Cinematic Eye animation loop to save CPU/RAM during local LLM test
            stateMachine.setRenderingActive(false)
            try {
                val probeResults = container.modelLifecycleManager.runStandaloneMinimalProbe(
                    targetModelId = id,
                    config = config.value,
                    telemetry = telemetry.value
                )
                _benchmarkResults.value = probeResults
                val avgTps = probeResults.filter { it.executedOnDevice && it.tokensPerSec > 0f }
                    .map { it.tokensPerSec }
                    .average()
                    .takeIf { !it.isNaN() }
                    ?.toFloat()
                if (avgTps != null) {
                    container.prefs.updateAiProviderConfig(config.value.ai.copy(activeOfflineModelId = id))
                    container.offlineModelManager.saveBenchmarkResult(id, avgTps)
                    _latencyStats.value = _latencyStats.value.copy(lastTokensPerSec = avgTps)
                    _statusBanner.value = "Kiểm thử tối thiểu (ctx=1024, 32 tok): ~${"%.1f".format(avgTps)} tokens/giây."
                } else {
                    _statusBanner.value = probeResults.firstOrNull()?.noteVi ?: "Chưa thể hoàn thành kiểm thử tối thiểu."
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _statusBanner.value = t.message ?: "Không thể hoàn thành bài kiểm thử mô hình."
            } finally {
                _isBenchmarkRunning.value = false
                stateMachine.setRenderingActive(isAppInForeground)
            }
        }
    }

    // Autonomous Agent Core & Mika TaskCenter Actions
    fun buildContextSourcesSnapshot(): List<ContextSourceStatus> {
        return container.agentCore.buildContextSources(
            config = config.value,
            telemetry = telemetry.value,
            projectCount = agentProjects.value.size,
            memoryCount = memories.value.size,
            docCount = documents.value.size,
            openTaskCount = tasks.value.count { !it.isCompleted }
        )
    }

    fun updateAgentConfig(agentCfg: AgentConfig) = viewModelScope.launch {
        container.prefs.updateAgentConfig(agentCfg)
    }

    fun addAgentProject(name: String, summary: String, nextMilestone: String, priority: Int = 1) {
        if (name.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            container.database.agentProjectDao().insert(
                AgentProjectEntity(
                    name = name.trim(),
                    summary = summary.trim(),
                    status = ProjectStatus.ACTIVE.name,
                    priority = priority.coerceIn(1, 3),
                    progressPercent = 10,
                    nextMilestone = nextMilestone.trim()
                )
            )
            _statusBanner.value = "Đã thêm dự án \"${name.trim()}\"."
        }
    }

    fun updateAgentProject(project: AgentProjectEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.agentProjectDao().update(project.copy(lastActivityAt = System.currentTimeMillis()))
        }
    }

    fun deleteAgentProject(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.agentProjectDao().deleteById(id)
        }
    }

    fun refreshProactiveBriefing() {
        viewModelScope.launch {
            val res = container.agentCore.runProactiveCycle(config.value, telemetry.value, forceRefresh = true)
            _statusBanner.value = res.highPriorityHeadline ?: "Đã tổng hợp ${res.newInsightsCount} gợi ý chủ động mới."
        }
    }

    fun runAiSmartBrief() {
        viewModelScope.launch {
            stateMachine.transitionTo(RobotMood.PLANNING)
            val summary = container.agentCore.generateSmartBriefWithAi(config.value, telemetry.value, container.hybridRouter)
            stateMachine.transitionTo(RobotMood.SUCCESS, 2000L)
            _statusBanner.value = "Đã tạo AI Smart Brief mới (${summary.lines().size} dòng)."
        }
    }

    fun markInsightRead(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.agentInsightDao().markRead(id)
        }
    }

    fun dismissInsight(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.agentInsightDao().dismissById(id)
        }
    }

    fun executeInsightAction(
        insight: AgentInsightEntity,
        onOpenRoute: (String) -> Unit
    ) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                container.database.agentInsightDao().update(insight.copy(isRead = true, isActionExecuted = true))
            }
            when (insight.suggestedActionType) {
                AgentActionType.ASK_AGENT.name -> {
                    sendMessage(insight.suggestedActionPayload, speakReply = false)
                    _statusBanner.value = "Lạc Lạc đang xử lý yêu cầu từ gợi ý chủ động..."
                }
                AgentActionType.CREATE_TASK.name -> {
                    addTask(insight.suggestedActionPayload, "Tạo tự động từ Lac Lac Agent Core")
                    _statusBanner.value = "Đã thêm vào danh sách Việc làm."
                }
                AgentActionType.OPEN_ROUTE.name -> {
                    if (insight.suggestedActionPayload.isNotBlank()) {
                        onOpenRoute(insight.suggestedActionPayload)
                    }
                }
                AgentActionType.RUN_TOOL.name -> {
                    runDirectTool(insight.suggestedActionPayload, "{}")
                }
                else -> Unit
            }
        }
    }

    fun enqueueMikaTaskRun(title: String, prompt: String) {
        if (prompt.isBlank()) return
        container.agentTaskCenter.enqueueBackgroundTask(
            title = title.ifBlank { prompt.take(36) },
            prompt = prompt,
            config = config.value,
            telemetry = telemetry.value
        )
        _statusBanner.value = "Đã gửi tác vụ vào Mika TaskCenter chạy nền."
    }

    fun pauseMikaRun(id: Long) = container.agentTaskCenter.pauseRun(id)
    fun resumeMikaRun(id: Long) = container.agentTaskCenter.resumeRun(id, config.value, telemetry.value)
    fun cancelMikaRun(id: Long) = container.agentTaskCenter.cancelRun(id)
    fun appendMikaRunNote(id: Long, note: String) {
        container.agentTaskCenter.appendSupplementalNote(id, note)
        _statusBanner.value = "Đã bổ sung ghi chú vào RunInbox."
    }
    fun approveMikaRun(id: Long, allow: Boolean) = container.agentTaskCenter.approveRun(id, allow, config.value, telemetry.value)

    fun teachPersonalSkill(name: String, desc: String, keywords: String, stepsRaw: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            container.agentTaskCenter.teachNewSkill(name, desc, keywords, stepsRaw)
            _statusBanner.value = "Đã lưu kỹ năng cá nhân \"$name\"."
        }
    }

    fun replayPersonalSkill(skill: AgentSkillEntity) {
        container.agentTaskCenter.replaySkill(skill, config.value, telemetry.value)
        _statusBanner.value = "Đang chạy kỹ năng \"${skill.name}\"..."
    }

    fun deletePersonalSkill(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.agentSkillDao().deleteById(id)
        }
    }

    fun ingestSharedZaloOrMessage(sourceTitle: String, rawText: String) {
        if (rawText.isBlank()) return
        viewModelScope.launch {
            val msg = container.agentTaskCenter.ingestSharedZaloOrMessage(sourceTitle, rawText, config.value)
            _statusBanner.value = msg
        }
    }

    // Voice Tests
    fun testSpeaker(sampleOverride: String? = null) {
        val cfg = config.value
        userCancelledVoice = true
        _isCoverOrActiveListeningSession = false
        stateMachine.transitionTo(RobotMood.SPEAKING)
        container.voiceEngine.speak(
            sampleOverride ?: "Xin chào ${cfg.personality.userAddress} ${cfg.personality.userName}, ${cfg.personality.robotPronoun} là ${cfg.wake.robotName} từ Lạc Lạc AI!"
        )
    }

    fun testMicrophoneLevel() {
        container.voiceEngine.startMicLevelTest(4500L)
    }

    fun testWakePhraseRecognition() {
        toggleListening()
    }

    // Backup & Wipe
    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            val res = container.backupManager.exportBackupToUri(uri, config.value)
            _statusBanner.value = res.getOrElse { it.message ?: "Sao lưu thất bại." }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            val res = container.backupManager.importBackupFromUri(uri, config.value)
            _statusBanner.value = res.getOrElse { it.message ?: "Khôi phục thất bại." }
        }
    }

    fun clearChatHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.chatDao().clearAll()
            _statusBanner.value = "Đã xóa lịch sử hội thoại."
        }
    }

    fun clearLogs() {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.systemLogDao().clearAll()
        }
    }

    fun wipeAllPersonalData() {
        viewModelScope.launch(Dispatchers.IO) {
            container.modelLifecycleManager.unloadActiveModel()
            container.database.chatDao().clearAll()
            container.database.memoryDao().clearAll()
            container.database.documentDao().clearChunks()
            container.database.documentDao().clearDocuments()
            container.database.taskDao().clearAll()
            container.database.agentProjectDao().clearAll()
            container.database.agentInsightDao().clearAll()
            container.database.agentTaskRunDao().clearAll()
            container.database.agentSkillDao().clearAll()
            container.database.systemLogDao().clearAll()
            container.prefs.clearAllPreferencesAndKeys()
            _statusBanner.value = "Đã xóa toàn bộ dữ liệu cá nhân và API key khỏi thiết bị."
        }
    }

    fun exportRedactedDiagnosticsReport(): String {
        val t = telemetry.value
        val c = config.value
        val lat = _latencyStats.value
        val slot = activeLocalModelState.value
        val crash = crashRecoveryState.value
        val inferenceHeapMb = container.modelLifecycleManager.inferenceClient?.getNativeHeapAllocatedMb() ?: 0L
        val nativeLibs = container.modelLifecycleManager.listBundledNativeLibraries()
        val timelineText = container.modelLifecycleManager.formatDiagnosticsReport()
        val logs = systemLogs.value.take(25).joinToString("\n") {
            "[${it.level}][${it.category}] ${com.example.security.KeystoreVault.redactSecrets(it.message)}"
        }
        return buildString {
            appendLine("=== BÁO CÁO CHẨN ĐOÁN LẠC LẠC AI ===")
            appendLine("Thiết bị: ${t.deviceModel} | ${t.androidVersion}")
            appendLine("RAM trống: ${t.availableRamMb} MB / ${t.totalRamMb} MB")
            appendLine("Bộ nhớ trống: ${"%.2f".format(t.freeStorageGb)} GB")
            appendLine("Pin: ${t.batteryPercent}% (Sạc: ${t.isCharging}) | Nhiệt: ${t.thermalLabelVi}")
            appendLine("Mạng: ${t.networkTypeVi} | Cover Window: ${t.isFoldedOrCompactCover} | Tabletop: ${t.isTabletopHalfOpen}")
            appendLine("Chế độ AI: ${c.ai.brainMode.labelVi} | Active Engine: ${lat.activeEngineName}")
            appendLine("Độ trễ STT: ${lat.sttLatencyMs}ms | AI: ${lat.aiLatencyMs}ms | TTS: ${lat.ttsLatencyMs}ms | Speed: ${"%.1f".format(lat.lastTokensPerSec)} tok/s")
            appendLine("Audio DSP: ${hardwareAudioEffects.value} | Dịch vụ nền: ${isFgsRunning.value}")
            appendLine("--- Safe Mode & Crash Guard ---")
            appendLine("Safe Mode: ${crash.safeModeEnabled} | Số lần crash ghi nhận: ${crash.startupCrashCount}")
            if (crash.safeModeReason.isNotBlank()) {
                appendLine("Lý do Safe Mode: ${crash.safeModeReason}")
            }
            if (crash.lastCrashSource.isNotBlank()) {
                appendLine("Nguồn sự cố cuối: ${crash.lastCrashSource} | Model: ${crash.lastInterruptedModelId.ifBlank { "N/A" }}")
                appendLine("Tóm tắt lỗi (đã ẩn key): ${com.example.security.KeystoreVault.redactSecrets(crash.lastCrashSummary)}")
            }
            appendLine("--- Trạng thái Dual Local Engine 4.0 (:inference isolated) ---")
            appendLine("Model đang chọn: ${slot.selectedModelName} (${slot.selectedModelId})")
            appendLine("Model đang nạp RAM: ${slot.activeModelName} (${slot.activeModelId.ifBlank { "NONE" }})")
            appendLine("Trạng thái slot: ${slot.slotState.name} (${slot.slotState.labelVi}) | :inference Native Heap: ${inferenceHeapMb}MB")
            appendLine("Runtime kỳ vọng: ${slot.expectedRuntimeLabel} | Backend thực tế: ${slot.effectiveBackendLabel} | Context: ${slot.contextSize}")
            if (!slot.lastErrorDetail.isNullOrBlank()) {
                appendLine("Lỗi cuối: ${com.example.security.KeystoreVault.redactSecrets(slot.lastErrorDetail)}")
            }
            appendLine("Native libs (.so): ${if (nativeLibs.isEmpty()) "(Chưa phát hiện)" else nativeLibs.joinToString(", ")}")
            appendLine("--- Timeline Runtime từng bước ---")
            appendLine(timelineText)
            appendLine("Ghi chú bảo mật: Đã loại bỏ toàn bộ API key và nội dung riêng tư.")
            appendLine("--- Nhật ký gần nhất ---")
            appendLine(logs.ifBlank { "(Trống)" })
        }
    }

    private fun parseMoodTag(text: String): RobotMood? {
        val m = Regex("\\[MOOD:([A-Z_]+)\\]").find(text)?.groupValues?.get(1) ?: return null
        return try {
            RobotMood.valueOf(m)
        } catch (_: Exception) {
            null
        }
    }

    private fun safeSender(name: String): MessageSender {
        return try {
            MessageSender.valueOf(name)
        } catch (_: Exception) {
            MessageSender.ROBOT
        }
    }

    private fun safeMemoryCat(name: String): MemoryCategory {
        return try {
            MemoryCategory.valueOf(name)
        } catch (_: Exception) {
            MemoryCategory.EXPLICIT
        }
    }

    private suspend fun encodeImageToBase64Jpeg(context: Context, uri: Uri): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val input = context.contentResolver.openInputStream(uri) ?: return@runCatching null
                val original = input.use { BitmapFactory.decodeStream(it) } ?: return@runCatching null
                val maxDim = 1024
                val scale = minOf(maxDim.toFloat() / original.width, maxDim.toFloat() / original.height, 1f)
                val scaled = if (scale < 1f) {
                    Bitmap.createScaledBitmap(
                        original,
                        (original.width * scale).toInt().coerceAtLeast(1),
                        (original.height * scale).toInt().coerceAtLeast(1),
                        true
                    )
                } else original
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            }.getOrNull()
        }

    override fun onCleared() {
        container.sensorMonitor.stop()
        activeAiJob?.cancel()
        continuousTurnJob?.cancel()
        super.onCleared()
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return VmcRobotViewModel(container) as T
        }
    }

    companion object {
        fun isVoiceStopCommand(text: String): Boolean {
            val lower = text.trim().lowercase()
            return lower == "tạm biệt" ||
                lower == "dừng lại" ||
                lower == "ngừng nghe" ||
                lower == "tắt micro" ||
                lower.contains("ngừng nghe") ||
                lower.contains("dừng hội thoại") ||
                lower.contains("tạm biệt lạc lạc") ||
                lower.contains("im lặng nhé")
        }
    }
}
