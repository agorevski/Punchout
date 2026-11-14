package com.agorevski.haymaker.platform

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Debug
import android.os.PowerManager

data class DeviceStatsSnapshot(
    val thermalStatus: String,
    /** PowerManager thermal headroom forecast for 10 s (1.0 = throttling), NaN if unavailable. */
    val thermalHeadroom: Float,
    val javaHeapUsedMb: Float,
    val javaHeapMaxMb: Float,
    val nativeHeapMb: Float,
    val systemAvailMb: Float,
    val lowMemory: Boolean,
)

/** Thermal + memory sampling for diagnostics/adaptive quality. Call from the main thread ~1 Hz. */
class DeviceStats(context: Context) {
    private val power = context.getSystemService(PowerManager::class.java)
    private val activity = context.getSystemService(ActivityManager::class.java)

    fun sample(): DeviceStatsSnapshot {
        val thermal = if (Build.VERSION.SDK_INT >= 29) when (power?.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE -> "NONE"
            PowerManager.THERMAL_STATUS_LIGHT -> "LIGHT"
            PowerManager.THERMAL_STATUS_MODERATE -> "MODERATE"
            PowerManager.THERMAL_STATUS_SEVERE -> "SEVERE"
            PowerManager.THERMAL_STATUS_CRITICAL -> "CRITICAL"
            PowerManager.THERMAL_STATUS_EMERGENCY -> "EMERGENCY"
            PowerManager.THERMAL_STATUS_SHUTDOWN -> "SHUTDOWN"
            else -> "?"
        } else "N/A"
        val headroom = if (Build.VERSION.SDK_INT >= 30) runCatching { power?.getThermalHeadroom(10) ?: Float.NaN }.getOrDefault(Float.NaN) else Float.NaN
        val rt = Runtime.getRuntime()
        val mi = ActivityManager.MemoryInfo().also { activity?.getMemoryInfo(it) }
        return DeviceStatsSnapshot(
            thermalStatus = thermal,
            thermalHeadroom = headroom,
            javaHeapUsedMb = (rt.totalMemory() - rt.freeMemory()) / MB,
            javaHeapMaxMb = rt.maxMemory() / MB,
            nativeHeapMb = Debug.getNativeHeapAllocatedSize() / MB,
            systemAvailMb = mi.availMem / MB,
            lowMemory = mi.lowMemory,
        )
    }

    private companion object { const val MB = 1024f * 1024f }
}
