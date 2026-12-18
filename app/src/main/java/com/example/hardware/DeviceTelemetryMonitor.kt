package com.example.hardware

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import com.example.domain.model.DeviceTelemetry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class DeviceTelemetryMonitor(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val _telemetry = MutableStateFlow(
        DeviceTelemetry(
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}"
        )
    )
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private var pollJob: Job? = null
    private var foldJob: Job? = null

    fun startPolling() {
        if (pollJob?.isActive == true) return
        pollJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                refreshSnapshot()
                delay(4000L)
            }
        }
    }

    fun observeWindowPosture(activity: Activity) {
        foldJob?.cancel()
        foldJob = scope.launch {
            runCatching {
                WindowInfoTracker.getOrCreate(activity)
                    .windowLayoutInfo(activity)
                    .collect { layoutInfo ->
                        val fold = layoutInfo.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull()
                        val isTabletop = fold != null &&
                            fold.state == FoldingFeature.State.HALF_OPENED &&
                            fold.orientation == FoldingFeature.Orientation.HORIZONTAL

                        val metrics = activity.resources.displayMetrics
                        val density = metrics.density.coerceAtLeast(1f)
                        val wDp = (metrics.widthPixels / density).toInt()
                        val hDp = (metrics.heightPixels / density).toInt()
                        // Galaxy Z Flip 5 Flex Window is ~720x748 (~1:1 aspect ratio, small height <= 420dp)
                        val looksLikeCoverWindow = (wDp in 200..440 && hDp in 200..450)

                        _telemetry.update {
                            it.copy(
                                isTabletopHalfOpen = isTabletop,
                                isFoldedOrCompactCover = looksLikeCoverWindow,
                                screenWidthDp = wDp,
                                screenHeightDp = hDp
                            )
                        }
                    }
            }
        }
    }

    fun refreshSnapshot() {
        runCatching {
            val batteryIntent = runCatching {
                context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            }.getOrNull()
            val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 100
            val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL

            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            val availMb = memInfo.availMem / (1024L * 1024L)
            val totalMb = memInfo.totalMem / (1024L * 1024L)

            val freeGb = runCatching {
                val stat = StatFs(Environment.getDataDirectory().path)
                (stat.availableBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)).toFloat()
            }.getOrDefault(0f)

            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val thermalCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null) {
                runCatching { pm.currentThermalStatus }.getOrDefault(0)
            } else 0
            val thermalLabel = when (thermalCode) {
                PowerManager.THERMAL_STATUS_NONE -> "Mát mẻ"
                PowerManager.THERMAL_STATUS_LIGHT -> "Hơi ấm"
                PowerManager.THERMAL_STATUS_MODERATE -> "Ấm"
                PowerManager.THERMAL_STATUS_SEVERE -> "Nóng (nên giảm tải)"
                PowerManager.THERMAL_STATUS_CRITICAL,
                PowerManager.THERMAL_STATUS_EMERGENCY,
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "Quá nhiệt!"
                else -> "Bình thường"
            }

            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val net = runCatching { cm?.activeNetwork }.getOrNull()
            val caps = net?.let { runCatching { cm?.getNetworkCapabilities(it) }.getOrNull() }
            val connected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            val netLabel = when {
                !connected -> "Không có mạng"
                caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi"
                caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "Dữ liệu di động"
                else -> "Đã kết nối"
            }

            _telemetry.update {
                it.copy(
                    batteryPercent = pct,
                    isCharging = isCharging,
                    thermalStatusCode = thermalCode,
                    thermalLabelVi = thermalLabel,
                    availableRamMb = availMb,
                    totalRamMb = totalMb,
                    freeStorageGb = freeGb,
                    isNetworkConnected = connected,
                    networkTypeVi = netLabel
                )
            }
        }
    }
}
