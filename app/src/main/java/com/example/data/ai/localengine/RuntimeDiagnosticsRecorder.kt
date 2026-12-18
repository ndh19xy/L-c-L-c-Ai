package com.example.data.ai.localengine

import android.util.Log
import com.example.data.local.SystemLogDao
import com.example.data.local.SystemLogEntity
import com.example.domain.model.DiagnosticStepEvent
import com.example.security.KeystoreVault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RuntimeDiagnosticsRecorder(
    private val logDao: SystemLogDao? = null
) {
    private val _timeline = MutableStateFlow<List<DiagnosticStepEvent>>(emptyList())
    val timeline: StateFlow<List<DiagnosticStepEvent>> = _timeline.asStateFlow()

    @Volatile
    private var flowStartMs: Long = System.currentTimeMillis()

    fun startNewSession(sessionLabel: String) {
        flowStartMs = System.currentTimeMillis()
        _timeline.value = emptyList()
        record("Session started", "INFO", sessionLabel, 0L)
    }

    fun record(
        stepName: String,
        status: String = "INFO",
        detail: String,
        durationMs: Long = 0L
    ) {
        val now = System.currentTimeMillis()
        val elapsed = (now - flowStartMs).coerceAtLeast(0L)
        val safeDetail = KeystoreVault.redactSecrets(detail).take(360)
        val event = DiagnosticStepEvent(
            timestampMs = now,
            elapsedFromStartMs = elapsed,
            stepName = stepName,
            status = status,
            detail = safeDetail,
            durationMs = durationMs.coerceAtLeast(0L)
        )
        _timeline.value = (_timeline.value + event).takeLast(80)

        val logMsg = "[+${elapsed}ms] $stepName ($status, ${durationMs}ms): $safeDetail"
        runCatching {
            when (status) {
                "ERROR" -> Log.e(TAG, logMsg)
                "WARN" -> Log.w(TAG, logMsg)
                else -> Log.i(TAG, logMsg)
            }
        }
    }

    suspend fun persistStep(
        stepName: String,
        status: String,
        detail: String,
        durationMs: Long = 0L
    ) {
        record(stepName, status, detail, durationMs)
        val dao = logDao ?: return
        val level = when (status) {
            "ERROR" -> "ERROR"
            "WARN" -> "WARN"
            else -> "INFO"
        }
        val safeDetail = KeystoreVault.redactSecrets(detail).take(360)
        runCatching {
            dao.insert(
                SystemLogEntity(
                    level = level,
                    category = "LocalRuntime",
                    message = "$stepName (${durationMs}ms): $safeDetail"
                )
            )
        }
    }

    fun formatTimelineReport(): String {
        val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        val list = _timeline.value
        if (list.isEmpty()) return "(Chưa có sự kiện runtime)"
        return list.joinToString("\n") { ev ->
            val timeStr = fmt.format(Date(ev.timestampMs))
            "[$timeStr][+${ev.elapsedFromStartMs}ms][${ev.status}] ${ev.stepName} (${ev.durationMs}ms): ${ev.detail}"
        }
    }

    companion object {
        const val TAG = "LacLacRuntime"
    }
}
