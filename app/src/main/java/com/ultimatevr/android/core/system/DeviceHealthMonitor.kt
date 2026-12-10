package com.ultimatevr.android.core.system

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager

data class SystemTelemetry(
    val usedRamMb: Long,
    val totalRamMb: Long,
    val batteryPercent: Int,
    val isThermalThrottling: Boolean
)

class DeviceHealthMonitor(private val context: Context) {
    fun getTelemetry(): SystemTelemetry {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalMb = memInfo.totalMem / (1024 * 1024)
        val usedMb = (memInfo.totalMem - memInfo.availMem) / (1024 * 1024)

        val batIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: 100
        val scale = batIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = ((level / scale.toFloat()) * 100).toInt()

        var throttling = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            throttling = pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE
        }
        return SystemTelemetry(usedMb, totalMb, pct, throttling)
    }
}
