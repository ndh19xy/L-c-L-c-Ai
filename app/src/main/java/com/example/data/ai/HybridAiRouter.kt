package com.example.data.ai

import android.os.Build
import android.os.PowerManager
import com.example.data.ai.localengine.ModelLifecycleManager
import com.example.domain.model.AiBrainMode
import com.example.domain.model.AiProviderType
import com.example.domain.model.DeviceTelemetry
import com.example.domain.model.RobotConfig

data class RoutingDecision(
    val provider: AIProvider,
    val reasonVi: String
)

class HybridAiRouter(
    private val geminiProvider: GeminiApiProvider,
    private val openAiProvider: OpenAiCompatibleProvider,
    private val localOfflineProvider: LocalOfflineBrainProvider,
    private val localLifecycleManager: ModelLifecycleManager
) {
    fun resolveProvider(config: RobotConfig, telemetry: DeviceTelemetry, userText: String): RoutingDecision {
        if (config.privacy.disableAllOnlineAi) {
            return RoutingDecision(localOfflineProvider, "Quyền riêng tư: đã tắt toàn bộ kết nối AI online")
        }

        val hasOnlineKey = when (config.ai.providerType) {
            AiProviderType.GEMINI -> config.ai.hasGeminiKey
            AiProviderType.OPENAI,
            AiProviderType.ANTHROPIC,
            AiProviderType.DEEPSEEK,
            AiProviderType.OPENROUTER,
            AiProviderType.OPENAI_COMPATIBLE -> config.ai.hasOpenAiKey
        }
        val selectedOnline: AIProvider = when (config.ai.providerType) {
            AiProviderType.GEMINI -> geminiProvider
            AiProviderType.OPENAI,
            AiProviderType.ANTHROPIC,
            AiProviderType.DEEPSEEK,
            AiProviderType.OPENROUTER,
            AiProviderType.OPENAI_COMPATIBLE -> openAiProvider
        }

        val isLocalReady = localLifecycleManager.activeLocalProvider()?.isLoaded() == true

        return when (config.ai.brainMode) {
            AiBrainMode.OFFLINE -> RoutingDecision(
                localOfflineProvider,
                if (isLocalReady) "Đang bật Offline • Dual Local Engine 4.0 (${config.ai.activeOfflineModelId})" else "Đang bật Offline (RAG + Công cụ)"
            )
            AiBrainMode.ONLINE -> {
                if (!telemetry.isNetworkConnected) {
                    RoutingDecision(localOfflineProvider, "Mất kết nối mạng — tự chuyển về Offline")
                } else if (!hasOnlineKey) {
                    RoutingDecision(localOfflineProvider, "Chưa có API key — tạm dùng bộ não Offline")
                } else {
                    RoutingDecision(selectedOnline, "Đang dùng ${selectedOnline.displayName}")
                }
            }
            AiBrainMode.AUTO -> {
                val isOverheating = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    telemetry.thermalStatusCode >= PowerManager.THERMAL_STATUS_SEVERE
                val isCriticalBattery = telemetry.batteryPercent <= 10 && !telemetry.isCharging
                val isSimpleLocalCmd = isSimpleOfflineCommand(userText)
                val preferLocalDoc = config.ai.taskRoutingDocument == "LOCAL_PREFER" &&
                    isLocalReady &&
                    (userText.contains("tài liệu", true) || userText.contains("tóm tắt", true))

                when {
                    !telemetry.isNetworkConnected ->
                        RoutingDecision(localOfflineProvider, "AUTO: Không có Internet -> Local Engine 4.0")
                    !hasOnlineKey ->
                        RoutingDecision(localOfflineProvider, "AUTO: Chưa nhập API key -> Local Engine 4.0")
                    isOverheating ->
                        RoutingDecision(localOfflineProvider, "AUTO: Máy đang nóng -> hạ tải sang cục bộ")
                    isCriticalBattery ->
                        RoutingDecision(localOfflineProvider, "AUTO: Pin yếu (≤10%) -> tiết kiệm bằng cục bộ")
                    isSimpleLocalCmd ->
                        RoutingDecision(localOfflineProvider, "AUTO: Lệnh thiết bị nhanh -> xử lý cục bộ")
                    preferLocalDoc ->
                        RoutingDecision(localOfflineProvider, "AUTO: Ưu tiên Gemma 4 E2B cục bộ cho tóm tắt/tài liệu")
                    else ->
                        RoutingDecision(selectedOnline, "AUTO: Mạng ổn định -> ${selectedOnline.displayName}")
                }
            }
        }
    }

    private fun isSimpleOfflineCommand(text: String): Boolean {
        val l = text.lowercase()
        return l.contains("bật đèn pin") || l.contains("tắt đèn pin") ||
            l.contains("kiểm tra pin") || l.contains("mấy giờ") ||
            l.contains("tăng âm lượng") || l.contains("giảm âm lượng")
    }
}
