package com.gameassistant.app.core

import android.app.ActivityManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import java.io.File

data class SystemStats(
    val totalRamMb: Long,
    val freeRamMb: Long,
    val usedRamMb: Long,
    val ramUsagePercent: Int,
    val batteryLevel: Int,
    val batteryTempC: Float,
    val cpuGovernor: String,
    val cpuFreqMhz: Int
)

object SystemStatsHelper {

    fun getRamInfo(context: Context): Triple<Long, Long, Int> {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalMb = memInfo.totalMem / (1024L * 1024L)
        val availMb = memInfo.availMem / (1024L * 1024L)
        val usedMb = (totalMb - availMb).coerceAtLeast(0L)
        val percent = if (totalMb > 0) ((usedMb * 100) / totalMb).toInt() else 0
        return Triple(totalMb, availMb, percent)
    }

    fun getStats(context: Context): SystemStats {
        val (totalMb, freeMb, ramPct) = getRamInfo(context)
        val usedMb = (totalMb - freeMb).coerceAtLeast(0L)

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = tempTenths / 10f

        val gov = readFirstLine("/sys/devices/system/cpu/cpu0/cpufreq/scaling_governor") ?: "unknown"
        val freqKhz = readFirstLine("/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq")?.toIntOrNull() ?: 0

        return SystemStats(
            totalRamMb = totalMb,
            freeRamMb = freeMb,
            usedRamMb = usedMb,
            ramUsagePercent = ramPct,
            batteryLevel = pct,
            batteryTempC = tempC,
            cpuGovernor = gov,
            cpuFreqMhz = freqKhz / 1000
        )
    }

    private fun readFirstLine(path: String): String? {
        return runCatching {
            val file = File(path)
            if (file.canRead()) file.readText().trim().lineSequence().firstOrNull() else null
        }.getOrNull()
    }

    fun getForegroundPackageViaUsageStats(context: Context): String? {
        return runCatching {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val endTime = System.currentTimeMillis()
            val beginTime = endTime - 10_000L
            val events = usm.queryEvents(beginTime, endTime)
            val event = UsageEvents.Event()
            var lastPkg: String? = null
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                    lastPkg = event.packageName
                }
            }
            lastPkg
        }.getOrNull()
    }

    suspend fun getForegroundPackageViaRoot(): String? {
        val res = RootManager.exec(
            "dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | head -n 1"
        )
        if (!res.isSuccess || res.stdout.isBlank()) return null
        val regex = Regex("""([a-zA-Z0-9_]+(\.[a-zA-Z0-9_]+)+)/""")
        return regex.find(res.stdout)?.groupValues?.getOrNull(1)
    }
}
