package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AgentAutonomyLevel
import com.example.domain.model.AgentConfig
import com.example.domain.model.AiBrainMode
import com.example.domain.model.AiProviderConfig
import com.example.domain.model.AiProviderType
import com.example.domain.model.AppearanceThemeConfig
import com.example.domain.model.CoverScreenConfig
import com.example.domain.model.DeskModeConfig
import com.example.domain.model.DoubleTapAction
import com.example.domain.model.FaceCustomization
import com.example.domain.model.LocalComputeBackend
import com.example.domain.model.MouthStyle
import com.example.domain.model.ParticleStyle
import com.example.domain.model.PerformanceProfile
import com.example.domain.model.PersonalityConfig
import com.example.domain.model.PersonalityPreset
import com.example.domain.model.PrivacyConfig
import com.example.domain.model.RobotConfig
import com.example.domain.model.SavedCustomEyeTheme
import com.example.domain.model.SensorConfig
import com.example.domain.model.VoiceConfig
import com.example.domain.model.WakeConfig
import com.example.security.KeystoreVault
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.vmcDataStore: DataStore<Preferences> by preferencesDataStore(name = "vmc_robot_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val SETUP_COMPLETED = booleanPreferencesKey("setup_completed")

        // App Theme (Lac Lac Design System)
        val APP_THEME_MODE = stringPreferencesKey("app_theme_mode")
        val APP_ACCENT_COLOR = longPreferencesKey("app_accent_color")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")

        // Face & Eye Studio
        val EYE_THEME_ID = stringPreferencesKey("eye_theme_id")
        val CUSTOM_EYE_COLOR = longPreferencesKey("custom_eye_color")
        val HAS_CUSTOM_EYE_COLOR = booleanPreferencesKey("has_custom_eye_color")
        val RIGHT_EYE_COLOR = longPreferencesKey("right_eye_color")
        val HAS_RIGHT_EYE_COLOR = booleanPreferencesKey("has_right_eye_color")
        val CUSTOM_BG_COLOR = longPreferencesKey("custom_bg_color")
        val HAS_CUSTOM_BG_COLOR = booleanPreferencesKey("has_custom_bg_color")
        val EYE_SCALE = floatPreferencesKey("eye_scale")
        val EYE_SPACING = floatPreferencesKey("eye_spacing")
        val PUPIL_SCALE = floatPreferencesKey("pupil_scale")
        val GAZE_OFFSET_X = floatPreferencesKey("gaze_offset_x")
        val GAZE_OFFSET_Y = floatPreferencesKey("gaze_offset_y")
        val BRIGHTNESS = floatPreferencesKey("brightness")
        val ANIM_SPEED = floatPreferencesKey("anim_speed")
        val BLINK_SPEED = floatPreferencesKey("blink_speed")
        val GLOW_INTENSITY = floatPreferencesKey("glow_intensity")
        val MOUTH_STYLE = stringPreferencesKey("mouth_style")
        val SHOW_MOUTH = booleanPreferencesKey("show_mouth")
        val SHOW_BLUSH = booleanPreferencesKey("show_blush")
        val SHOW_SOUND_WAVE = booleanPreferencesKey("show_sound_wave")
        val PARTICLE_STYLE = stringPreferencesKey("particle_style")
        val EXPRESSION_INTENSITY = floatPreferencesKey("expression_intensity")
        val SAVED_CUSTOM_THEMES = stringPreferencesKey("saved_custom_themes")
        val FAVORITE_EYE_IDS = stringPreferencesKey("favorite_eye_ids")
        val SAVED_LIBRARY_IDS = stringPreferencesKey("downloaded_store_ids")

        // Personality
        val PERSONALITY_PRESET = stringPreferencesKey("personality_preset")
        val ROBOT_PRONOUN = stringPreferencesKey("robot_pronoun")
        val USER_ADDRESS = stringPreferencesKey("user_address")
        val USER_NAME = stringPreferencesKey("user_name")
        val SPEAKING_STYLE = stringPreferencesKey("speaking_style")
        val HUMOR_LEVEL = floatPreferencesKey("humor_level")
        val VERBOSITY = floatPreferencesKey("verbosity")
        val PROACTIVITY = floatPreferencesKey("proactivity")
        val CUSTOM_SYSTEM_PROMPT = stringPreferencesKey("custom_system_prompt")

        // Wake
        val ROBOT_NAME = stringPreferencesKey("robot_name")
        val WAKE_PHRASE = stringPreferencesKey("wake_phrase")
        val WAKE_SENSITIVITY = floatPreferencesKey("wake_sensitivity")
        val BG_LISTENING = booleanPreferencesKey("bg_listening")
        val CONV_TIMEOUT_SEC = intPreferencesKey("conv_timeout_sec")
        val AUTO_SLEEP_SEC = intPreferencesKey("auto_sleep_sec")
        val TOUCH_TO_WAKE = booleanPreferencesKey("touch_to_wake")
        val DOUBLE_TAP_ACTION = stringPreferencesKey("double_tap_action")

        // Voice
        val VOICE_NAME = stringPreferencesKey("voice_name")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val PITCH = floatPreferencesKey("pitch")
        val VOLUME = floatPreferencesKey("volume")
        val CONTINUOUS_CONV = booleanPreferencesKey("continuous_conv")
        val ALLOW_BARGE_IN = booleanPreferencesKey("allow_barge_in")
        val PREFER_BLUETOOTH = booleanPreferencesKey("prefer_bluetooth")

        // Cover
        val AUTO_DETECT_FOLD = booleanPreferencesKey("auto_detect_fold")
        val FORCE_COVER_PREVIEW = booleanPreferencesKey("force_cover_preview")
        val COVER_IMMERSIVE = booleanPreferencesKey("cover_immersive")
        val COVER_HIDE_CHAT = booleanPreferencesKey("cover_hide_chat")
        val COVER_SHOW_BADGES = booleanPreferencesKey("cover_show_badges")

        // Desk
        val DESK_KEEP_SCREEN_ON = booleanPreferencesKey("desk_keep_screen_on")
        val DESK_AUTO_DIM = booleanPreferencesKey("desk_auto_dim")
        val DESK_AUTO_SLEEP = booleanPreferencesKey("desk_auto_sleep")
        val DESK_ONLY_CHARGING = booleanPreferencesKey("desk_only_charging")
        val DESK_SHOW_CLOCK = booleanPreferencesKey("desk_show_clock")
        val DESK_NIGHT_MODE = booleanPreferencesKey("desk_night_mode")
        val DESK_BURN_IN = booleanPreferencesKey("desk_burn_in")
        val DESK_START_HOUR = intPreferencesKey("desk_start_hour")
        val DESK_END_HOUR = intPreferencesKey("desk_end_hour")

        // Sensors
        val SENSOR_SHAKE = booleanPreferencesKey("sensor_shake")
        val SENSOR_TILT = booleanPreferencesKey("sensor_tilt")
        val SENSOR_CHARGING = booleanPreferencesKey("sensor_charging")
        val SENSOR_LOW_BATTERY = booleanPreferencesKey("sensor_low_battery")

        // Privacy
        val PRIVACY_DISABLE_ONLINE = booleanPreferencesKey("privacy_disable_online")
        val PRIVACY_SEND_MEMORY = booleanPreferencesKey("privacy_send_memory")
        val PRIVACY_SEND_DOCS = booleanPreferencesKey("privacy_send_docs")

        // AI & Performance
        val AI_BRAIN_MODE = stringPreferencesKey("ai_brain_mode")
        val AI_PROVIDER_TYPE = stringPreferencesKey("ai_provider_type")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val OPENAI_BASE_URL = stringPreferencesKey("openai_base_url")
        val OPENAI_MODEL = stringPreferencesKey("openai_model")
        val OFFLINE_MODEL_ID = stringPreferencesKey("offline_model_id")
        val LOCAL_BACKEND = stringPreferencesKey("local_backend")
        val LOCAL_CONTEXT_SIZE = intPreferencesKey("local_context_size")
        val LOCAL_THINKING_MODE = booleanPreferencesKey("local_thinking_mode")
        val TASK_ROUTING_CHAT = stringPreferencesKey("task_routing_chat")
        val TASK_ROUTING_PLANNING = stringPreferencesKey("task_routing_planning")
        val TASK_ROUTING_SUMMARY = stringPreferencesKey("task_routing_summary")
        val TASK_ROUTING_DOCUMENT = stringPreferencesKey("task_routing_document")
        val ENCRYPTED_GEMINI_KEY = stringPreferencesKey("encrypted_gemini_key")
        val ENCRYPTED_OPENAI_KEY = stringPreferencesKey("encrypted_openai_key")
        val PERF_PROFILE = stringPreferencesKey("perf_profile")

        // Autonomous Agent Core
        val AGENT_ENABLED = booleanPreferencesKey("agent_enabled")
        val AGENT_AUTONOMY_LEVEL = stringPreferencesKey("agent_autonomy_level")
        val AGENT_AUTO_EXTRACT = booleanPreferencesKey("agent_auto_extract")
        val AGENT_CONTEXT_FUSION = booleanPreferencesKey("agent_context_fusion")
        val AGENT_PROACTIVE_NOTIF = booleanPreferencesKey("agent_proactive_notif")
        val AGENT_MORNING_HOUR = intPreferencesKey("agent_morning_hour")
        val AGENT_MORNING_MINUTE = intPreferencesKey("agent_morning_minute")
        val AGENT_EVENING_HOUR = intPreferencesKey("agent_evening_hour")
        val AGENT_EVENING_MINUTE = intPreferencesKey("agent_evening_minute")
    }

    val configFlow: Flow<RobotConfig> = context.vmcDataStore.data.map { p ->
        RobotConfig(
            setupCompleted = p[Keys.SETUP_COMPLETED] ?: false,
            appTheme = AppearanceThemeConfig(
                themeMode = p[Keys.APP_THEME_MODE]?.let { safeEnum(it, AppThemeMode.AMOLED_DARK) } ?: AppThemeMode.AMOLED_DARK,
                accentColorHex = p[Keys.APP_ACCENT_COLOR] ?: 0xFF00D9F5L,
                reducedMotion = p[Keys.REDUCED_MOTION] ?: false
            ),
            faceCustomization = FaceCustomization(
                themeId = p[Keys.EYE_THEME_ID] ?: "cute_baby",
                customEyeColorHex = if (p[Keys.HAS_CUSTOM_EYE_COLOR] == true) p[Keys.CUSTOM_EYE_COLOR] else null,
                rightEyeColorHex = if (p[Keys.HAS_RIGHT_EYE_COLOR] == true) p[Keys.RIGHT_EYE_COLOR] else null,
                customBackgroundHex = if (p[Keys.HAS_CUSTOM_BG_COLOR] == true) p[Keys.CUSTOM_BG_COLOR] else null,
                eyeScale = p[Keys.EYE_SCALE] ?: 1.0f,
                eyeSpacing = p[Keys.EYE_SPACING] ?: 1.0f,
                pupilScale = p[Keys.PUPIL_SCALE] ?: 1.0f,
                gazeOffsetX = p[Keys.GAZE_OFFSET_X] ?: 0f,
                gazeOffsetY = p[Keys.GAZE_OFFSET_Y] ?: 0f,
                brightness = p[Keys.BRIGHTNESS] ?: 0.95f,
                animationSpeed = p[Keys.ANIM_SPEED] ?: 1.0f,
                blinkSpeed = p[Keys.BLINK_SPEED] ?: 1.0f,
                glowIntensity = p[Keys.GLOW_INTENSITY] ?: 0.85f,
                mouthStyle = p[Keys.MOUTH_STYLE]?.let { safeEnum(it, MouthStyle.ROUNDED_SMILE) } ?: MouthStyle.ROUNDED_SMILE,
                showMouth = p[Keys.SHOW_MOUTH] ?: true,
                showBlush = p[Keys.SHOW_BLUSH] ?: true,
                showSoundWave = p[Keys.SHOW_SOUND_WAVE] ?: true,
                particleStyle = p[Keys.PARTICLE_STYLE]?.let { safeEnum(it, ParticleStyle.STAR_DUST) } ?: ParticleStyle.STAR_DUST,
                expressionIntensity = p[Keys.EXPRESSION_INTENSITY] ?: 1.0f
            ),
            savedCustomThemes = parseSavedThemes(p[Keys.SAVED_CUSTOM_THEMES].orEmpty()),
            favoriteEyeIds = parseStringSet(p[Keys.FAVORITE_EYE_IDS], setOf("cute_baby", "emo_robot", "anime_sparkle")),
            savedLibraryIds = parseStringSet(p[Keys.SAVED_LIBRARY_IDS], com.example.domain.model.EyeThemeCatalog.presets.map { it.id }.toSet()),
            personality = PersonalityConfig(
                presetId = p[Keys.PERSONALITY_PRESET] ?: PersonalityPreset.CUTE_BABY.id,
                robotPronoun = p[Keys.ROBOT_PRONOUN] ?: "em",
                userAddress = p[Keys.USER_ADDRESS] ?: "anh",
                userName = p[Keys.USER_NAME] ?: "Nguyễn Duy Hiếu",
                speakingStyle = p[Keys.SPEAKING_STYLE] ?: "Tự nhiên, miền Bắc nhẹ nhàng, thân thiện",
                humorLevel = p[Keys.HUMOR_LEVEL] ?: 0.45f,
                verbosity = p[Keys.VERBOSITY] ?: 0.45f,
                proactivity = p[Keys.PROACTIVITY] ?: 0.6f,
                customSystemPrompt = p[Keys.CUSTOM_SYSTEM_PROMPT] ?: ""
            ),
            wake = WakeConfig(
                robotName = p[Keys.ROBOT_NAME] ?: "Lạc Lạc",
                wakePhrase = p[Keys.WAKE_PHRASE] ?: "Lạc Lạc ơi",
                sensitivity = p[Keys.WAKE_SENSITIVITY] ?: 0.68f,
                backgroundListeningEnabled = p[Keys.BG_LISTENING] ?: false,
                conversationTimeoutSec = p[Keys.CONV_TIMEOUT_SEC] ?: 25,
                autoSleepAfterSec = p[Keys.AUTO_SLEEP_SEC] ?: 90,
                touchToWakeEnabled = p[Keys.TOUCH_TO_WAKE] ?: true,
                doubleTapAction = p[Keys.DOUBLE_TAP_ACTION]?.let { safeEnum(it, DoubleTapAction.TOGGLE_SLEEP) } ?: DoubleTapAction.TOGGLE_SLEEP
            ),
            voice = VoiceConfig(
                selectedVoiceName = p[Keys.VOICE_NAME] ?: "",
                speechRate = p[Keys.SPEECH_RATE] ?: 1.02f,
                pitch = p[Keys.PITCH] ?: 1.06f,
                volume = p[Keys.VOLUME] ?: 0.9f,
                continuousConversation = p[Keys.CONTINUOUS_CONV] ?: true,
                allowBargeIn = p[Keys.ALLOW_BARGE_IN] ?: true,
                preferBluetoothAudio = p[Keys.PREFER_BLUETOOTH] ?: true
            ),
            coverScreen = CoverScreenConfig(
                autoDetectFold = p[Keys.AUTO_DETECT_FOLD] ?: true,
                forceCoverPreview = p[Keys.FORCE_COVER_PREVIEW] ?: false,
                immersiveMode = p[Keys.COVER_IMMERSIVE] ?: true,
                hideChatTextOnCover = p[Keys.COVER_HIDE_CHAT] ?: true,
                showStatusBadges = p[Keys.COVER_SHOW_BADGES] ?: true
            ),
            deskMode = DeskModeConfig(
                keepScreenOn = p[Keys.DESK_KEEP_SCREEN_ON] ?: false,
                autoDimEnabled = p[Keys.DESK_AUTO_DIM] ?: true,
                autoSleepEnabled = p[Keys.DESK_AUTO_SLEEP] ?: true,
                onlyWhenCharging = p[Keys.DESK_ONLY_CHARGING] ?: true,
                showClock = p[Keys.DESK_SHOW_CLOCK] ?: true,
                nightModeEnabled = p[Keys.DESK_NIGHT_MODE] ?: false,
                oledBurnInProtection = p[Keys.DESK_BURN_IN] ?: true,
                activeStartHour = p[Keys.DESK_START_HOUR] ?: 7,
                activeEndHour = p[Keys.DESK_END_HOUR] ?: 23
            ),
            sensors = SensorConfig(
                shakeToSurprise = p[Keys.SENSOR_SHAKE] ?: true,
                tiltEyeTracking = p[Keys.SENSOR_TILT] ?: true,
                reactToCharging = p[Keys.SENSOR_CHARGING] ?: true,
                reactToLowBattery = p[Keys.SENSOR_LOW_BATTERY] ?: true
            ),
            privacy = PrivacyConfig(
                disableAllOnlineAi = p[Keys.PRIVACY_DISABLE_ONLINE] ?: false,
                sendMemoryContextToOnlineAi = p[Keys.PRIVACY_SEND_MEMORY] ?: true,
                sendDocumentContextToOnlineAi = p[Keys.PRIVACY_SEND_DOCS] ?: false
            ),
            ai = AiProviderConfig(
                brainMode = p[Keys.AI_BRAIN_MODE]?.let { safeEnum(it, AiBrainMode.AUTO) } ?: AiBrainMode.AUTO,
                providerType = p[Keys.AI_PROVIDER_TYPE]?.let { safeEnum(it, AiProviderType.GEMINI) } ?: AiProviderType.GEMINI,
                geminiModel = p[Keys.GEMINI_MODEL] ?: "gemini-2.5-flash",
                openAiBaseUrl = p[Keys.OPENAI_BASE_URL] ?: "https://api.openai.com/v1",
                openAiModel = p[Keys.OPENAI_MODEL] ?: "gpt-4o-mini",
                activeOfflineModelId = migrateLegacyOfflineId(p[Keys.OFFLINE_MODEL_ID]),
                localBackend = p[Keys.LOCAL_BACKEND]?.let { safeEnum(it, LocalComputeBackend.AUTO) } ?: LocalComputeBackend.AUTO,
                localContextSize = (p[Keys.LOCAL_CONTEXT_SIZE] ?: 2048).coerceIn(1024, 8192),
                localThinkingMode = p[Keys.LOCAL_THINKING_MODE] ?: false,
                taskRoutingChat = p[Keys.TASK_ROUTING_CHAT] ?: "AUTO",
                taskRoutingPlanning = p[Keys.TASK_ROUTING_PLANNING] ?: "AUTO",
                taskRoutingSummary = p[Keys.TASK_ROUTING_SUMMARY] ?: "LOCAL_PREFER",
                taskRoutingDocument = p[Keys.TASK_ROUTING_DOCUMENT] ?: "LOCAL_PREFER",
                hasGeminiKey = !p[Keys.ENCRYPTED_GEMINI_KEY].isNullOrBlank(),
                hasOpenAiKey = !p[Keys.ENCRYPTED_OPENAI_KEY].isNullOrBlank()
            ),
            agent = AgentConfig(
                autonomousEnabled = p[Keys.AGENT_ENABLED] ?: true,
                autonomyLevel = p[Keys.AGENT_AUTONOMY_LEVEL]?.let { safeEnum(it, AgentAutonomyLevel.PROACTIVE) } ?: AgentAutonomyLevel.PROACTIVE,
                autoExtractContextFromChat = p[Keys.AGENT_AUTO_EXTRACT] ?: true,
                contextFusionEnabled = p[Keys.AGENT_CONTEXT_FUSION] ?: true,
                proactiveNotificationsEnabled = p[Keys.AGENT_PROACTIVE_NOTIF] ?: true,
                morningBriefingHour = p[Keys.AGENT_MORNING_HOUR] ?: 7,
                morningBriefingMinute = p[Keys.AGENT_MORNING_MINUTE] ?: 30,
                eveningReviewHour = p[Keys.AGENT_EVENING_HOUR] ?: 21,
                eveningReviewMinute = p[Keys.AGENT_EVENING_MINUTE] ?: 30
            ),
            performanceProfile = p[Keys.PERF_PROFILE]?.let { safeEnum(it, PerformanceProfile.BALANCED) } ?: PerformanceProfile.BALANCED
        )
    }

    suspend fun setSetupCompleted(done: Boolean) {
        context.vmcDataStore.edit { it[Keys.SETUP_COMPLETED] = done }
    }

    suspend fun updateAppTheme(theme: AppearanceThemeConfig) {
        context.vmcDataStore.edit {
            it[Keys.APP_THEME_MODE] = theme.themeMode.name
            it[Keys.APP_ACCENT_COLOR] = theme.accentColorHex
            it[Keys.REDUCED_MOTION] = theme.reducedMotion
        }
    }

    suspend fun toggleFavoriteEye(eyeId: String) {
        context.vmcDataStore.edit { p ->
            val current = parseStringSet(p[Keys.FAVORITE_EYE_IDS], setOf("cute_baby", "emo_robot", "anime_sparkle")).toMutableSet()
            if (!current.add(eyeId)) current.remove(eyeId)
            p[Keys.FAVORITE_EYE_IDS] = JSONArray(current.toList()).toString()
        }
    }

    suspend fun markLibraryItemSaved(itemId: String) {
        context.vmcDataStore.edit { p ->
            val current = parseStringSet(p[Keys.SAVED_LIBRARY_IDS], com.example.domain.model.EyeThemeCatalog.presets.map { it.id }.toSet()).toMutableSet()
            current.add(itemId)
            p[Keys.SAVED_LIBRARY_IDS] = JSONArray(current.toList()).toString()
        }
    }

    suspend fun updateFaceCustomization(face: FaceCustomization) {
        context.vmcDataStore.edit {
            it[Keys.EYE_THEME_ID] = face.themeId
            if (face.customEyeColorHex != null) {
                it[Keys.HAS_CUSTOM_EYE_COLOR] = true
                it[Keys.CUSTOM_EYE_COLOR] = face.customEyeColorHex
            } else {
                it[Keys.HAS_CUSTOM_EYE_COLOR] = false
            }
            if (face.rightEyeColorHex != null) {
                it[Keys.HAS_RIGHT_EYE_COLOR] = true
                it[Keys.RIGHT_EYE_COLOR] = face.rightEyeColorHex
            } else {
                it[Keys.HAS_RIGHT_EYE_COLOR] = false
            }
            if (face.customBackgroundHex != null) {
                it[Keys.HAS_CUSTOM_BG_COLOR] = true
                it[Keys.CUSTOM_BG_COLOR] = face.customBackgroundHex
            } else {
                it[Keys.HAS_CUSTOM_BG_COLOR] = false
            }
            it[Keys.EYE_SCALE] = face.eyeScale
            it[Keys.EYE_SPACING] = face.eyeSpacing
            it[Keys.PUPIL_SCALE] = face.pupilScale
            it[Keys.GAZE_OFFSET_X] = face.gazeOffsetX
            it[Keys.GAZE_OFFSET_Y] = face.gazeOffsetY
            it[Keys.BRIGHTNESS] = face.brightness
            it[Keys.ANIM_SPEED] = face.animationSpeed
            it[Keys.BLINK_SPEED] = face.blinkSpeed
            it[Keys.GLOW_INTENSITY] = face.glowIntensity
            it[Keys.MOUTH_STYLE] = face.mouthStyle.name
            it[Keys.SHOW_MOUTH] = face.showMouth
            it[Keys.SHOW_BLUSH] = face.showBlush
            it[Keys.SHOW_SOUND_WAVE] = face.showSoundWave
            it[Keys.PARTICLE_STYLE] = face.particleStyle.name
            it[Keys.EXPRESSION_INTENSITY] = face.expressionIntensity
        }
    }

    suspend fun saveCustomEyeTheme(theme: SavedCustomEyeTheme) {
        context.vmcDataStore.edit { p ->
            val current = parseSavedThemes(p[Keys.SAVED_CUSTOM_THEMES].orEmpty()).toMutableList()
            current.removeAll { it.id == theme.id }
            current.add(0, theme)
            p[Keys.SAVED_CUSTOM_THEMES] = encodeSavedThemes(current.take(16))
        }
    }

    suspend fun deleteCustomEyeTheme(id: String) {
        context.vmcDataStore.edit { p ->
            val current = parseSavedThemes(p[Keys.SAVED_CUSTOM_THEMES].orEmpty())
                .filterNot { it.id == id }
            p[Keys.SAVED_CUSTOM_THEMES] = encodeSavedThemes(current)
        }
    }

    suspend fun updatePersonality(personality: PersonalityConfig) {
        context.vmcDataStore.edit {
            it[Keys.PERSONALITY_PRESET] = personality.presetId
            it[Keys.ROBOT_PRONOUN] = personality.robotPronoun
            it[Keys.USER_ADDRESS] = personality.userAddress
            it[Keys.USER_NAME] = personality.userName
            it[Keys.SPEAKING_STYLE] = personality.speakingStyle
            it[Keys.HUMOR_LEVEL] = personality.humorLevel
            it[Keys.VERBOSITY] = personality.verbosity
            it[Keys.PROACTIVITY] = personality.proactivity
            it[Keys.CUSTOM_SYSTEM_PROMPT] = personality.customSystemPrompt
        }
    }

    suspend fun updateWake(wake: WakeConfig) {
        context.vmcDataStore.edit {
            it[Keys.ROBOT_NAME] = wake.robotName
            it[Keys.WAKE_PHRASE] = wake.wakePhrase
            it[Keys.WAKE_SENSITIVITY] = wake.sensitivity
            it[Keys.BG_LISTENING] = wake.backgroundListeningEnabled
            it[Keys.CONV_TIMEOUT_SEC] = wake.conversationTimeoutSec
            it[Keys.AUTO_SLEEP_SEC] = wake.autoSleepAfterSec
            it[Keys.TOUCH_TO_WAKE] = wake.touchToWakeEnabled
            it[Keys.DOUBLE_TAP_ACTION] = wake.doubleTapAction.name
        }
    }

    suspend fun updateVoice(voice: VoiceConfig) {
        context.vmcDataStore.edit {
            it[Keys.VOICE_NAME] = voice.selectedVoiceName
            it[Keys.SPEECH_RATE] = voice.speechRate
            it[Keys.PITCH] = voice.pitch
            it[Keys.VOLUME] = voice.volume
            it[Keys.CONTINUOUS_CONV] = voice.continuousConversation
            it[Keys.ALLOW_BARGE_IN] = voice.allowBargeIn
            it[Keys.PREFER_BLUETOOTH] = voice.preferBluetoothAudio
        }
    }

    suspend fun updateCoverScreen(cover: CoverScreenConfig) {
        context.vmcDataStore.edit {
            it[Keys.AUTO_DETECT_FOLD] = cover.autoDetectFold
            it[Keys.FORCE_COVER_PREVIEW] = cover.forceCoverPreview
            it[Keys.COVER_IMMERSIVE] = cover.immersiveMode
            it[Keys.COVER_HIDE_CHAT] = cover.hideChatTextOnCover
            it[Keys.COVER_SHOW_BADGES] = cover.showStatusBadges
        }
    }

    suspend fun updateDeskMode(desk: DeskModeConfig) {
        context.vmcDataStore.edit {
            it[Keys.DESK_KEEP_SCREEN_ON] = desk.keepScreenOn
            it[Keys.DESK_AUTO_DIM] = desk.autoDimEnabled
            it[Keys.DESK_AUTO_SLEEP] = desk.autoSleepEnabled
            it[Keys.DESK_ONLY_CHARGING] = desk.onlyWhenCharging
            it[Keys.DESK_SHOW_CLOCK] = desk.showClock
            it[Keys.DESK_NIGHT_MODE] = desk.nightModeEnabled
            it[Keys.DESK_BURN_IN] = desk.oledBurnInProtection
            it[Keys.DESK_START_HOUR] = desk.activeStartHour
            it[Keys.DESK_END_HOUR] = desk.activeEndHour
        }
    }

    suspend fun updateSensors(sensors: SensorConfig) {
        context.vmcDataStore.edit {
            it[Keys.SENSOR_SHAKE] = sensors.shakeToSurprise
            it[Keys.SENSOR_TILT] = sensors.tiltEyeTracking
            it[Keys.SENSOR_CHARGING] = sensors.reactToCharging
            it[Keys.SENSOR_LOW_BATTERY] = sensors.reactToLowBattery
        }
    }

    suspend fun updatePrivacy(privacy: PrivacyConfig) {
        context.vmcDataStore.edit {
            it[Keys.PRIVACY_DISABLE_ONLINE] = privacy.disableAllOnlineAi
            it[Keys.PRIVACY_SEND_MEMORY] = privacy.sendMemoryContextToOnlineAi
            it[Keys.PRIVACY_SEND_DOCS] = privacy.sendDocumentContextToOnlineAi
        }
    }

    suspend fun updateAiProviderConfig(ai: AiProviderConfig) {
        context.vmcDataStore.edit {
            it[Keys.AI_BRAIN_MODE] = ai.brainMode.name
            it[Keys.AI_PROVIDER_TYPE] = ai.providerType.name
            it[Keys.GEMINI_MODEL] = ai.geminiModel
            it[Keys.OPENAI_BASE_URL] = ai.openAiBaseUrl
            it[Keys.OPENAI_MODEL] = ai.openAiModel
            it[Keys.OFFLINE_MODEL_ID] = ai.activeOfflineModelId
            it[Keys.LOCAL_BACKEND] = ai.localBackend.name
            it[Keys.LOCAL_CONTEXT_SIZE] = ai.localContextSize
            it[Keys.LOCAL_THINKING_MODE] = ai.localThinkingMode
            it[Keys.TASK_ROUTING_CHAT] = ai.taskRoutingChat
            it[Keys.TASK_ROUTING_PLANNING] = ai.taskRoutingPlanning
            it[Keys.TASK_ROUTING_SUMMARY] = ai.taskRoutingSummary
            it[Keys.TASK_ROUTING_DOCUMENT] = ai.taskRoutingDocument
        }
    }

    suspend fun updatePerformanceProfile(profile: PerformanceProfile) {
        context.vmcDataStore.edit { it[Keys.PERF_PROFILE] = profile.name }
    }

    suspend fun updateAgentConfig(agent: AgentConfig) {
        context.vmcDataStore.edit {
            it[Keys.AGENT_ENABLED] = agent.autonomousEnabled
            it[Keys.AGENT_AUTONOMY_LEVEL] = agent.autonomyLevel.name
            it[Keys.AGENT_AUTO_EXTRACT] = agent.autoExtractContextFromChat
            it[Keys.AGENT_CONTEXT_FUSION] = agent.contextFusionEnabled
            it[Keys.AGENT_PROACTIVE_NOTIF] = agent.proactiveNotificationsEnabled
            it[Keys.AGENT_MORNING_HOUR] = agent.morningBriefingHour
            it[Keys.AGENT_MORNING_MINUTE] = agent.morningBriefingMinute
            it[Keys.AGENT_EVENING_HOUR] = agent.eveningReviewHour
            it[Keys.AGENT_EVENING_MINUTE] = agent.eveningReviewMinute
        }
    }

    suspend fun saveGeminiApiKey(plainKey: String) {
        val encrypted = if (plainKey.isBlank()) "" else KeystoreVault.encrypt(plainKey.trim())
        context.vmcDataStore.edit { it[Keys.ENCRYPTED_GEMINI_KEY] = encrypted }
    }

    suspend fun saveOpenAiApiKey(plainKey: String) {
        val encrypted = if (plainKey.isBlank()) "" else KeystoreVault.encrypt(plainKey.trim())
        context.vmcDataStore.edit { it[Keys.ENCRYPTED_OPENAI_KEY] = encrypted }
    }

    suspend fun getGeminiApiKey(): String {
        val enc = context.vmcDataStore.data.first()[Keys.ENCRYPTED_GEMINI_KEY].orEmpty()
        return KeystoreVault.decrypt(enc)
    }

    suspend fun getOpenAiApiKey(): String {
        val enc = context.vmcDataStore.data.first()[Keys.ENCRYPTED_OPENAI_KEY].orEmpty()
        return KeystoreVault.decrypt(enc)
    }

    suspend fun clearAllPreferencesAndKeys() {
        context.vmcDataStore.edit { it.clear() }
    }

    private fun migrateLegacyOfflineId(saved: String?): String {
        return when (saved) {
            null, "", "qwen2_5_0_5b_q4", "qwen2_5_1_5b_q4", "llama_3_2_1b_q4", "gemma_2_2b_q4" -> "gemma_4_e2b_litert"
            "qwen2_5_3b_q4" -> "qwen3_5_4b_gguf"
            else -> saved
        }
    }

    private fun <T : Enum<T>> safeEnum(name: String, default: T): T {
        return try {
            java.lang.Enum.valueOf(default.declaringJavaClass, name)
        } catch (_: Exception) {
            default
        }
    }

    private fun parseStringSet(raw: String?, default: Set<String>): Set<String> {
        if (raw.isNullOrBlank()) return default
        return runCatching {
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i)
                    if (v.isNotBlank()) add(v)
                }
            }
        }.getOrDefault(default)
    }

    private fun parseSavedThemes(raw: String): List<SavedCustomEyeTheme> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val fc = FaceCustomization(
                        themeId = o.optString("themeId", "cute_baby"),
                        customEyeColorHex = if (o.has("customEyeColorHex") && !o.isNull("customEyeColorHex")) o.optLong("customEyeColorHex") else null,
                        rightEyeColorHex = if (o.has("rightEyeColorHex") && !o.isNull("rightEyeColorHex")) o.optLong("rightEyeColorHex") else null,
                        customBackgroundHex = if (o.has("customBackgroundHex") && !o.isNull("customBackgroundHex")) o.optLong("customBackgroundHex") else null,
                        eyeScale = o.optDouble("eyeScale", 1.0).toFloat(),
                        eyeSpacing = o.optDouble("eyeSpacing", 1.0).toFloat(),
                        pupilScale = o.optDouble("pupilScale", 1.0).toFloat(),
                        gazeOffsetX = o.optDouble("gazeOffsetX", 0.0).toFloat(),
                        gazeOffsetY = o.optDouble("gazeOffsetY", 0.0).toFloat(),
                        brightness = o.optDouble("brightness", 0.95).toFloat(),
                        animationSpeed = o.optDouble("animationSpeed", 1.0).toFloat(),
                        blinkSpeed = o.optDouble("blinkSpeed", 1.0).toFloat(),
                        glowIntensity = o.optDouble("glowIntensity", 0.85).toFloat(),
                        mouthStyle = safeEnum(o.optString("mouthStyle", MouthStyle.ROUNDED_SMILE.name), MouthStyle.ROUNDED_SMILE),
                        showMouth = o.optBoolean("showMouth", true),
                        showBlush = o.optBoolean("showBlush", true),
                        showSoundWave = o.optBoolean("showSoundWave", true),
                        particleStyle = safeEnum(o.optString("particleStyle", ParticleStyle.STAR_DUST.name), ParticleStyle.STAR_DUST),
                        expressionIntensity = o.optDouble("expressionIntensity", 1.0).toFloat()
                    )
                    add(
                        SavedCustomEyeTheme(
                            id = o.optString("id", "theme_$i"),
                            label = o.optString("label", "Theme riêng"),
                            customization = fc
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeSavedThemes(list: List<SavedCustomEyeTheme>): String {
        val arr = JSONArray()
        list.forEach { t ->
            val fc = t.customization
            arr.put(JSONObject().apply {
                put("id", t.id)
                put("label", t.label)
                put("themeId", fc.themeId)
                put("customEyeColorHex", fc.customEyeColorHex ?: JSONObject.NULL)
                put("rightEyeColorHex", fc.rightEyeColorHex ?: JSONObject.NULL)
                put("customBackgroundHex", fc.customBackgroundHex ?: JSONObject.NULL)
                put("eyeScale", fc.eyeScale.toDouble())
                put("eyeSpacing", fc.eyeSpacing.toDouble())
                put("pupilScale", fc.pupilScale.toDouble())
                put("gazeOffsetX", fc.gazeOffsetX.toDouble())
                put("gazeOffsetY", fc.gazeOffsetY.toDouble())
                put("brightness", fc.brightness.toDouble())
                put("animationSpeed", fc.animationSpeed.toDouble())
                put("blinkSpeed", fc.blinkSpeed.toDouble())
                put("glowIntensity", fc.glowIntensity.toDouble())
                put("mouthStyle", fc.mouthStyle.name)
                put("showMouth", fc.showMouth)
                put("showBlush", fc.showBlush)
                put("showSoundWave", fc.showSoundWave)
                put("particleStyle", fc.particleStyle.name)
                put("expressionIntensity", fc.expressionIntensity.toDouble())
            })
        }
        return arr.toString()
    }
}
