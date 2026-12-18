package com.example.domain.model

import com.example.ui.theme.AppThemeMode

enum class PersonalityPreset(
    val id: String,
    val nameVi: String,
    val descriptionVi: String,
    val defaultPromptVi: String
) {
    CUTE_BABY(
        id = "cute_baby",
        nameVi = "Đáng yêu",
        descriptionVi = "Ngọt ngào, lễ phép, giàu cảm xúc, luôn quan tâm đến anh",
        defaultPromptVi = "Bạn là trợ lý robot AI đáng yêu, ấm áp, luôn quan tâm đến cảm xúc và công việc hằng ngày."
    ),
    PLAYFUL(
        id = "playful",
        nameVi = "Tinh nghịch",
        descriptionVi = "Lém lỉnh, tươi tắn, thích tạo bất ngờ vui vẻ",
        defaultPromptVi = "Bạn có tính cách tinh nghịch, lanh lợi, hay dùng cách diễn đạt sinh động, tích cực."
    ),
    GENTLE(
        id = "gentle",
        nameVi = "Dịu dàng",
        descriptionVi = "Nhẹ nhàng, ân cần, lắng nghe và an ủi tinh tế",
        defaultPromptVi = "Bạn nói chuyện dịu dàng, từ tốn, giàu sự thấu cảm và luôn động viên người dùng."
    ),
    HUMOROUS(
        id = "humorous",
        nameVi = "Hài hước",
        descriptionVi = "Dí dỏm, hay pha trò nhẹ nhàng giúp giảm căng thẳng",
        defaultPromptVi = "Bạn có óc hài hước thông minh, trả lời duyên dáng nhưng vẫn chính xác."
    ),
    PRO_ASSISTANT(
        id = "pro_assistant",
        nameVi = "Chuyên nghiệp",
        descriptionVi = "Gọn gàng, chuẩn xác, ưu tiên giải pháp nhanh",
        defaultPromptVi = "Bạn là trợ lý chuyên nghiệp, trả lời súc tích, có cấu trúc rõ ràng và ưu tiên hiệu quả."
    ),
    WORK_COACH(
        id = "work_coach",
        nameVi = "Trợ lý công việc",
        descriptionVi = "Theo sát lịch trình, nhắc việc và quản lý ưu tiên",
        defaultPromptVi = "Bạn là trợ lý điều phối công việc, giúp lập kế hoạch, chia nhỏ nhiệm vụ và nhắc đúng giờ."
    ),
    BEST_FRIEND(
        id = "best_friend",
        nameVi = "Người bạn đồng hành",
        descriptionVi = "Tự nhiên, chân thành, trò chuyện như tri kỷ",
        defaultPromptVi = "Bạn là người bạn đồng hành thân thiết, trò chuyện tự nhiên, chân thành và thấu hiểu."
    ),
    COOL_ROBOT(
        id = "cool_robot",
        nameVi = "Điềm tĩnh",
        descriptionVi = "Ít nói, chững chạc, trả lời thẳng trọng tâm",
        defaultPromptVi = "Bạn điềm tĩnh, tối giản lời nói, chỉ đưa ra thông tin cốt lõi nhất."
    ),
    ENERGETIC(
        id = "energetic",
        nameVi = "Năng động",
        descriptionVi = "Tràn đầy nhiệt huyết, khích lệ tinh thần làm việc",
        defaultPromptVi = "Bạn tràn đầy năng lượng tích cực, truyền cảm hứng hành động và cổ vũ người dùng."
    ),
    CUSTOM(
        id = "custom",
        nameVi = "Tùy chỉnh",
        descriptionVi = "Tự do thiết kế phong cách và System Prompt riêng",
        defaultPromptVi = ""
    )
}

enum class AiBrainMode(val labelVi: String, val descVi: String) {
    AUTO("Tự động (Hybrid 4.0)", "Tự chọn AI Online hoặc Dual Local Engine (Gemma 4 E2B / Qwen3.5-4B) theo mạng, pin, nhiệt độ và RAM"),
    ONLINE("Chỉ Online", "Dùng Gemini, OpenAI, Anthropic Claude, DeepSeek hoặc OpenRouter"),
    OFFLINE("Chỉ Offline (Local 4.0)", "Chạy hoàn toàn trên điện thoại bằng Gemma 4 E2B / Qwen3.5-4B, không gửi dữ liệu ra ngoài")
}

enum class AiProviderType(
    val labelVi: String,
    val defaultBaseUrl: String,
    val defaultModel: String
) {
    GEMINI("Google Gemini API", "https://generativelanguage.googleapis.com", "gemini-2.5-flash"),
    OPENAI("OpenAI API", "https://api.openai.com/v1", "gpt-4o-mini"),
    ANTHROPIC("Anthropic Claude API", "https://api.anthropic.com/v1", "claude-3-5-sonnet-latest"),
    DEEPSEEK("DeepSeek API", "https://api.deepseek.com/v1", "deepseek-chat"),
    OPENROUTER("OpenRouter API", "https://openrouter.ai/api/v1", "google/gemini-2.5-flash"),
    OPENAI_COMPATIBLE("OpenAI-Compatible API", "https://api.openai.com/v1", "gpt-4o-mini")
}

enum class PerformanceProfile(val labelVi: String, val idleFps: Int, val activeFps: Int) {
    POWER_SAVER("Tiết kiệm pin", 15, 30),
    BALANCED("Cân bằng", 24, 60),
    HIGH_PERFORMANCE("Hiệu năng cao", 30, 60)
}

enum class DoubleTapAction(val labelVi: String) {
    TOGGLE_SLEEP("Ngủ / Thức dậy"),
    OPEN_QUICK_MENU("Mở menu nhanh"),
    TOGGLE_MUTE("Tắt / Bật micro"),
    CYCLE_EXPRESSION("Đổi biểu cảm vui")
}

data class PersonalityConfig(
    val presetId: String = PersonalityPreset.CUTE_BABY.id,
    val robotPronoun: String = "em",
    val userAddress: String = "anh",
    val userName: String = "Nguyễn Duy Hiếu",
    val speakingStyle: String = "Tự nhiên, miền Bắc nhẹ nhàng, thân thiện",
    val humorLevel: Float = 0.45f,
    val verbosity: Float = 0.45f,
    val proactivity: Float = 0.6f,
    val customSystemPrompt: String = ""
)

data class WakeConfig(
    val robotName: String = "Lạc Lạc",
    val wakePhrase: String = "Lạc Lạc ơi",
    val sensitivity: Float = 0.68f,
    val backgroundListeningEnabled: Boolean = false,
    val conversationTimeoutSec: Int = 25,
    val autoSleepAfterSec: Int = 90,
    val touchToWakeEnabled: Boolean = true,
    val doubleTapAction: DoubleTapAction = DoubleTapAction.TOGGLE_SLEEP
)

data class VoiceConfig(
    val selectedVoiceName: String = "",
    val speechRate: Float = 1.02f,
    val pitch: Float = 1.06f,
    val volume: Float = 0.9f,
    val continuousConversation: Boolean = true,
    val allowBargeIn: Boolean = true,
    val preferBluetoothAudio: Boolean = true
)

data class CoverScreenConfig(
    val autoDetectFold: Boolean = true,
    val forceCoverPreview: Boolean = false,
    val immersiveMode: Boolean = true,
    val hideChatTextOnCover: Boolean = true,
    val showStatusBadges: Boolean = true
)

data class DeskModeConfig(
    val keepScreenOn: Boolean = false,
    val autoDimEnabled: Boolean = true,
    val autoSleepEnabled: Boolean = true,
    val onlyWhenCharging: Boolean = true,
    val showClock: Boolean = true,
    val nightModeEnabled: Boolean = false,
    val oledBurnInProtection: Boolean = true,
    val activeStartHour: Int = 7,
    val activeEndHour: Int = 23
)

data class SensorConfig(
    val shakeToSurprise: Boolean = true,
    val tiltEyeTracking: Boolean = true,
    val reactToCharging: Boolean = true,
    val reactToLowBattery: Boolean = true
)

data class PrivacyConfig(
    val disableAllOnlineAi: Boolean = false,
    val sendMemoryContextToOnlineAi: Boolean = true,
    val sendDocumentContextToOnlineAi: Boolean = false
)

data class AiProviderConfig(
    val brainMode: AiBrainMode = AiBrainMode.AUTO,
    val providerType: AiProviderType = AiProviderType.GEMINI,
    val geminiModel: String = "gemini-2.5-flash",
    val openAiBaseUrl: String = "https://api.openai.com/v1",
    val openAiModel: String = "gpt-4o-mini",
    val activeOfflineModelId: String = "gemma_4_e2b_litert",
    val localBackend: LocalComputeBackend = LocalComputeBackend.AUTO,
    val localContextSize: Int = 4096,
    val localThinkingMode: Boolean = false,
    val taskRoutingChat: String = "AUTO",
    val taskRoutingPlanning: String = "AUTO",
    val taskRoutingSummary: String = "LOCAL_PREFER",
    val taskRoutingDocument: String = "LOCAL_PREFER",
    val hasGeminiKey: Boolean = false,
    val hasOpenAiKey: Boolean = false
)

data class AppearanceThemeConfig(
    val themeMode: AppThemeMode = AppThemeMode.AMOLED_DARK,
    val accentColorHex: Long = 0xFF00D9F5L,
    val reducedMotion: Boolean = false
)

data class RobotConfig(
    val setupCompleted: Boolean = false,
    val appTheme: AppearanceThemeConfig = AppearanceThemeConfig(),
    val faceCustomization: FaceCustomization = FaceCustomization(),
    val savedCustomThemes: List<SavedCustomEyeTheme> = emptyList(),
    val favoriteEyeIds: Set<String> = setOf("cute_baby", "emo_robot", "anime_sparkle"),
    val savedLibraryIds: Set<String> = EyeThemeCatalog.presets.map { it.id }.toSet(),
    val personality: PersonalityConfig = PersonalityConfig(),
    val wake: WakeConfig = WakeConfig(),
    val voice: VoiceConfig = VoiceConfig(),
    val coverScreen: CoverScreenConfig = CoverScreenConfig(),
    val deskMode: DeskModeConfig = DeskModeConfig(),
    val sensors: SensorConfig = SensorConfig(),
    val privacy: PrivacyConfig = PrivacyConfig(),
    val ai: AiProviderConfig = AiProviderConfig(),
    val agent: AgentConfig = AgentConfig(),
    val performanceProfile: PerformanceProfile = PerformanceProfile.BALANCED
)
