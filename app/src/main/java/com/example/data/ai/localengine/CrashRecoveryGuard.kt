package com.example.data.ai.localengine

import android.content.Context
import android.content.SharedPreferences
import com.example.security.KeystoreVault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CrashRecoveryState(
    val safeModeEnabled: Boolean = false,
    val safeModeReason: String = "",
    val startupCrashCount: Int = 0,
    val lastCrashTimestampMs: Long = 0L,
    val lastCrashSource: String = "",
    val lastCrashSummary: String = "",
    val lastInterruptedModelId: String = ""
)

/**
 * Synchronous persistent crash sentinel + Safe Mode guard.
 * Written ONLY from the main (:app) process so SharedPreferences is never corrupted by multi-process races.
 */
class CrashRecoveryGuard(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(readStateFromPrefs())
    val state: StateFlow<CrashRecoveryState> = _state.asStateFlow()

    @Volatile
    private var uncaughtHandlerInstalled = false

    fun isSafeModeActive(): Boolean = _state.value.safeModeEnabled

    @Synchronized
    fun onAppStartupBegin(): CrashRecoveryState {
        val prevStartupInProgress = prefs.getBoolean(KEY_STARTUP_IN_PROGRESS, false)
        val prevLoadInProgress = prefs.getBoolean(KEY_LOCAL_LOAD_IN_PROGRESS, false)
        val prevLoadModelId = prefs.getString(KEY_LOCAL_LOAD_MODEL_ID, "").orEmpty()
        var crashCount = prefs.getInt(KEY_CRASH_COUNT, 0)
        var safeMode = prefs.getBoolean(KEY_SAFE_MODE_ENABLED, false)
        var safeReason = prefs.getString(KEY_SAFE_MODE_REASON, "").orEmpty()
        var lastSource = prefs.getString(KEY_LAST_CRASH_SOURCE, "").orEmpty()
        var lastSummary = prefs.getString(KEY_LAST_CRASH_SUMMARY, "").orEmpty()
        var lastTs = prefs.getLong(KEY_LAST_CRASH_TS, 0L)
        var interruptedModel = prefs.getString(KEY_LAST_INTERRUPTED_MODEL, "").orEmpty()

        val now = System.currentTimeMillis()
        when {
            prevLoadInProgress -> {
                crashCount += 1
                safeMode = true
                interruptedModel = prevLoadModelId
                val modelLabel = if (prevLoadModelId.isNotBlank()) prevLoadModelId else "AI cục bộ"
                safeReason = "Lần chạy trước dừng đột ngột khi đang nạp/suy luận $modelLabel. " +
                    "Đã tự động bật Safe Mode và tắt tự nạp mô hình để bảo vệ ứng dụng."
                lastSource = SOURCE_LOCAL_LOAD_INCOMPLETE
                lastSummary = "Interrupted during local model load/inference (model=$modelLabel)."
                lastTs = now
            }
            prevStartupInProgress -> {
                crashCount += 1
                safeMode = true
                safeReason = "Lần khởi động trước bị gián đoạn trước khi hoàn tất. " +
                    "Đã tự động bật Safe Mode và bỏ qua tự nạp AI cục bộ."
                lastSource = SOURCE_PREVIOUS_STARTUP_INCOMPLETE
                lastSummary = "Incomplete previous application startup detected."
                lastTs = now
            }
        }

        prefs.edit()
            .putBoolean(KEY_STARTUP_IN_PROGRESS, true)
            .putBoolean(KEY_LOCAL_LOAD_IN_PROGRESS, false)
            .putBoolean(KEY_SAFE_MODE_ENABLED, safeMode)
            .putString(KEY_SAFE_MODE_REASON, safeReason)
            .putInt(KEY_CRASH_COUNT, crashCount)
            .putLong(KEY_LAST_CRASH_TS, lastTs)
            .putString(KEY_LAST_CRASH_SOURCE, lastSource)
            .putString(KEY_LAST_CRASH_SUMMARY, lastSummary)
            .putString(KEY_LAST_INTERRUPTED_MODEL, interruptedModel)
            .commit()

        val updated = readStateFromPrefs()
        _state.value = updated
        return updated
    }

    @Synchronized
    fun markStartupCompleted() {
        prefs.edit()
            .putBoolean(KEY_STARTUP_IN_PROGRESS, false)
            .commit()
    }

    @Synchronized
    fun markLocalOperationStarted(modelId: String) {
        prefs.edit()
            .putBoolean(KEY_LOCAL_LOAD_IN_PROGRESS, true)
            .putString(KEY_LOCAL_LOAD_MODEL_ID, modelId)
            .commit()
    }

    @Synchronized
    fun markLocalOperationFinished() {
        prefs.edit()
            .putBoolean(KEY_LOCAL_LOAD_IN_PROGRESS, false)
            .commit()
    }

    @Synchronized
    fun recordNativeInferenceProcessDeath(modelId: String, detail: String) {
        val safeDetail = KeystoreVault.redactSecrets(detail).take(1000)
        val count = prefs.getInt(KEY_CRASH_COUNT, 0) + 1
        val modelLabel = modelId.ifBlank { "Local Engine" }
        val reason = "Tiến trình AI (:inference) gặp sự cố native khi chạy $modelLabel. " +
            "Giao diện chính vẫn an toàn; đã bật Safe Mode để tránh vòng lặp crash."
        prefs.edit()
            .putBoolean(KEY_LOCAL_LOAD_IN_PROGRESS, false)
            .putBoolean(KEY_SAFE_MODE_ENABLED, true)
            .putString(KEY_SAFE_MODE_REASON, reason)
            .putInt(KEY_CRASH_COUNT, count)
            .putLong(KEY_LAST_CRASH_TS, System.currentTimeMillis())
            .putString(KEY_LAST_CRASH_SOURCE, SOURCE_NATIVE_BINDER_DEATH)
            .putString(KEY_LAST_CRASH_SUMMARY, safeDetail)
            .putString(KEY_LAST_INTERRUPTED_MODEL, modelId)
            .commit()
        _state.value = readStateFromPrefs()
    }

    @Synchronized
    fun recordUncaughtJvmException(throwable: Throwable) {
        val redactedTrace = KeystoreVault.redactSecrets(
            "${throwable.javaClass.name}: ${throwable.message}\n${throwable.stackTraceToString()}"
        ).take(1400)
        val count = prefs.getInt(KEY_CRASH_COUNT, 0) + 1
        val reason = "Ứng dụng vừa phục hồi sau lỗi JVM (${throwable.javaClass.simpleName}). " +
            "Đã bật Safe Mode ở lần mở kế tiếp."
        prefs.edit()
            .putBoolean(KEY_STARTUP_IN_PROGRESS, false)
            .putBoolean(KEY_LOCAL_LOAD_IN_PROGRESS, false)
            .putBoolean(KEY_SAFE_MODE_ENABLED, true)
            .putString(KEY_SAFE_MODE_REASON, reason)
            .putInt(KEY_CRASH_COUNT, count)
            .putLong(KEY_LAST_CRASH_TS, System.currentTimeMillis())
            .putString(KEY_LAST_CRASH_SOURCE, SOURCE_JVM_UNCAUGHT)
            .putString(KEY_LAST_CRASH_SUMMARY, redactedTrace)
            .commit()
        _state.value = readStateFromPrefs()
    }

    @Synchronized
    fun exitSafeMode() {
        prefs.edit()
            .putBoolean(KEY_SAFE_MODE_ENABLED, false)
            .putString(KEY_SAFE_MODE_REASON, "")
            .putBoolean(KEY_LOCAL_LOAD_IN_PROGRESS, false)
            .putBoolean(KEY_STARTUP_IN_PROGRESS, false)
            .putInt(KEY_CRASH_COUNT, 0)
            .commit()
        _state.value = readStateFromPrefs()
    }

    @Synchronized
    fun enableManualSafeMode(reason: String = "Người dùng bật Safe Mode thủ công để khởi động tối giản.") {
        prefs.edit()
            .putBoolean(KEY_SAFE_MODE_ENABLED, true)
            .putString(KEY_SAFE_MODE_REASON, reason)
            .commit()
        _state.value = readStateFromPrefs()
    }

    @Synchronized
    fun clearCrashHistory() {
        prefs.edit()
            .putBoolean(KEY_SAFE_MODE_ENABLED, false)
            .putString(KEY_SAFE_MODE_REASON, "")
            .putBoolean(KEY_STARTUP_IN_PROGRESS, false)
            .putBoolean(KEY_LOCAL_LOAD_IN_PROGRESS, false)
            .putString(KEY_LOCAL_LOAD_MODEL_ID, "")
            .putInt(KEY_CRASH_COUNT, 0)
            .putLong(KEY_LAST_CRASH_TS, 0L)
            .putString(KEY_LAST_CRASH_SOURCE, "")
            .putString(KEY_LAST_CRASH_SUMMARY, "")
            .putString(KEY_LAST_INTERRUPTED_MODEL, "")
            .commit()
        _state.value = readStateFromPrefs()
    }

    @Synchronized
    fun installUncaughtExceptionHandlerIfNeeded() {
        if (uncaughtHandlerInstalled) return
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { recordUncaughtJvmException(throwable) }
            previous?.uncaughtException(thread, throwable)
        }
        uncaughtHandlerInstalled = true
    }

    private fun readStateFromPrefs(): CrashRecoveryState {
        return CrashRecoveryState(
            safeModeEnabled = prefs.getBoolean(KEY_SAFE_MODE_ENABLED, false),
            safeModeReason = prefs.getString(KEY_SAFE_MODE_REASON, "").orEmpty(),
            startupCrashCount = prefs.getInt(KEY_CRASH_COUNT, 0),
            lastCrashTimestampMs = prefs.getLong(KEY_LAST_CRASH_TS, 0L),
            lastCrashSource = prefs.getString(KEY_LAST_CRASH_SOURCE, "").orEmpty(),
            lastCrashSummary = prefs.getString(KEY_LAST_CRASH_SUMMARY, "").orEmpty(),
            lastInterruptedModelId = prefs.getString(KEY_LAST_INTERRUPTED_MODEL, "").orEmpty()
        )
    }

    companion object {
        const val PREFS_NAME = "lac_lac_crash_guard_prefs"
        private const val KEY_STARTUP_IN_PROGRESS = "startup_in_progress"
        private const val KEY_LOCAL_LOAD_IN_PROGRESS = "local_load_in_progress"
        private const val KEY_LOCAL_LOAD_MODEL_ID = "local_load_model_id"
        private const val KEY_SAFE_MODE_ENABLED = "safe_mode_enabled"
        private const val KEY_SAFE_MODE_REASON = "safe_mode_reason"
        private const val KEY_CRASH_COUNT = "startup_crash_count"
        private const val KEY_LAST_CRASH_TS = "last_crash_timestamp_ms"
        private const val KEY_LAST_CRASH_SOURCE = "last_crash_source"
        private const val KEY_LAST_CRASH_SUMMARY = "last_crash_summary"
        private const val KEY_LAST_INTERRUPTED_MODEL = "last_interrupted_model_id"

        const val SOURCE_JVM_UNCAUGHT = "JVM_UNCAUGHT"
        const val SOURCE_PREVIOUS_STARTUP_INCOMPLETE = "PREVIOUS_STARTUP_INCOMPLETE"
        const val SOURCE_LOCAL_LOAD_INCOMPLETE = "LOCAL_LOAD_INCOMPLETE"
        const val SOURCE_NATIVE_BINDER_DEATH = "NATIVE_BINDER_DEATH"
    }
}
