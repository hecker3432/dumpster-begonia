package com.gameassistant.app.core

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import com.gameassistant.app.data.PerformanceMode
import com.gameassistant.app.data.PrefsManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class RamCleanResult(
    val beforeFreeMb: Long,
    val afterFreeMb: Long,
    val freedMb: Long,
    val killedCount: Int,
    val usedRoot: Boolean
)

data class ProcessAppInfo(
    val packageName: String,
    val appName: String,
    val isSystem: Boolean,
    val isWhitelisted: Boolean,
    val isRunning: Boolean
)

object PerformanceManager {

    private val protectedPrefixes = listOf(
        "com.android.systemui",
        "com.android.phone",
        "com.android.settings",
        "com.android.providers",
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.google.android.inputmethod",
        "com.android.inputmethod"
    )

    private fun getDefaultLauncherPackage(context: Context): String? {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolveInfo = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolveInfo?.activityInfo?.packageName
    }

    private fun isProtected(
        context: Context,
        pkg: String,
        prefs: PrefsManager,
        activeGamePkg: String? = null
    ): Boolean {
        if (pkg == context.packageName) return true
        if (pkg == activeGamePkg) return true
        if (pkg == getDefaultLauncherPackage(context)) return true
        if (prefs.whitelistPackages.contains(pkg)) return true
        if (prefs.gamePackages.contains(pkg)) return true
        return protectedPrefixes.any { pkg.startsWith(it) }
    }

    suspend fun applyMode(
        context: Context,
        mode: PerformanceMode,
        prefs: PrefsManager,
        activeGamePkg: String? = null
    ): String = withContext(Dispatchers.IO) {
        prefs.currentMode = mode
        val canUseRoot = prefs.rootEnabled && RootManager.checkRoot()
        val notes = mutableListOf<String>()

        if (canUseRoot) {
            when (mode) {
                PerformanceMode.ECO -> {
                    RootManager.exec(
                        "for cpu in /sys/devices/system/cpu/cpu*/cpufreq/scaling_governor; do [ -e \"\$cpu\" ] && (echo powersave > \"\$cpu\" 2>/dev/null || echo schedutil > \"\$cpu\" 2>/dev/null); done",
                        "cmd power set-fixed-performance-mode-enabled false 2>/dev/null || true",
                        "sysctl -w vm.swappiness=60 2>/dev/null || true"
                    )
                    notes.add("Root: CPU powersave/schedutil, swappiness=60")
                }

                PerformanceMode.BALANCED -> {
                    RootManager.exec(
                        "for cpu in /sys/devices/system/cpu/cpu*/cpufreq/scaling_governor; do [ -e \"\$cpu\" ] && echo schedutil > \"\$cpu\" 2>/dev/null; done",
                        "cmd power set-fixed-performance-mode-enabled false 2>/dev/null || true",
                        "sysctl -w vm.swappiness=40 2>/dev/null || true"
                    )
                    notes.add("Root: CPU schedutil, swappiness=40")
                }

                PerformanceMode.BEAST -> {
                    val gameCmd = if (!activeGamePkg.isNullOrBlank()) {
                        "cmd game mode performance $activeGamePkg 2>/dev/null || true"
                    } else ""
                    RootManager.exec(
                        "for cpu in /sys/devices/system/cpu/cpu*/cpufreq/scaling_governor; do [ -e \"\$cpu\" ] && (echo performance > \"\$cpu\" 2>/dev/null || echo schedutil > \"\$cpu\" 2>/dev/null); done",
                        "cmd power set-fixed-performance-mode-enabled true 2>/dev/null || true",
                        "for gpu in /sys/class/kgsl/kgsl-3d0/devfreq/governor /sys/class/devfreq/*gpu*/governor; do [ -e \"\$gpu\" ] && echo performance > \"\$gpu\" 2>/dev/null; done",
                        "sysctl -w vm.swappiness=10 2>/dev/null || true",
                        "sync && echo 3 > /proc/sys/vm/drop_caches 2>/dev/null || true",
                        gameCmd
                    )
                    val cleanRes = cleanRam(context, prefs, activeGamePkg)
                    notes.add("Root: CPU/GPU performance, caches dropped, ${cleanRes.killedCount} bg apps trimmed")
                }
            }
        } else {
            when (mode) {
                PerformanceMode.ECO -> notes.add("Eco profile active (non-root)")
                PerformanceMode.BALANCED -> notes.add("Balanced profile active (non-root)")
                PerformanceMode.BEAST -> {
                    val cleanRes = cleanRam(context, prefs, activeGamePkg)
                    notes.add("Beast profile: trimmed ${cleanRes.killedCount} bg apps (non-root)")
                }
            }
        }

        // Optional DND in Beast mode
        if (prefs.dndInGame) {
            applyDnd(context, mode == PerformanceMode.BEAST)
        }

        notes.joinToString(" • ")
    }

    fun applyDnd(context: Context, enable: Boolean) {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.isNotificationPolicyAccessGranted) {
                nm.setInterruptionFilter(
                    if (enable) NotificationManager.INTERRUPTION_FILTER_PRIORITY
                    else NotificationManager.INTERRUPTION_FILTER_ALL
                )
            }
        }
    }

    suspend fun cleanRam(
        context: Context,
        prefs: PrefsManager,
        activeGamePkg: String? = null
    ): RamCleanResult = withContext(Dispatchers.IO) {
        val (_, beforeFree, _) = SystemStatsHelper.getRamInfo(context)
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val pm = context.packageManager
        val canUseRoot = prefs.rootEnabled && RootManager.checkRoot()

        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        var killed = 0
        val toForceStop = mutableListOf<String>()

        for (app in apps) {
            val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            if (isSystem) continue
            if (isProtected(context, app.packageName, prefs, activeGamePkg)) continue

            am.killBackgroundProcesses(app.packageName)
            toForceStop.add(app.packageName)
            killed++
        }

        if (canUseRoot) {
            val batchCmds = mutableListOf(
                "am kill-all 2>/dev/null || true",
                "sync && echo 3 > /proc/sys/vm/drop_caches 2>/dev/null || true"
            )
            // Force-stop up to 35 non-protected user apps for fast cleanup
            for (pkg in toForceStop.take(35)) {
                batchCmds.add("am force-stop $pkg 2>/dev/null || true")
            }
            RootManager.exec(*batchCmds.toTypedArray(), timeoutSec = 10)
        }

        System.gc()
        Thread.sleep(250)
        val (_, afterFree, _) = SystemStatsHelper.getRamInfo(context)
        val freed = (afterFree - beforeFree).coerceAtLeast(0L)

        RamCleanResult(
            beforeFreeMb = beforeFree,
            afterFreeMb = afterFree,
            freedMb = freed,
            killedCount = killed,
            usedRoot = canUseRoot
        )
    }

    suspend fun getReducibleApps(
        context: Context,
        prefs: PrefsManager,
        activeGamePkg: String? = null
    ): List<ProcessAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val runningSet = mutableSetOf<String>()

        @Suppress("DEPRECATION")
        am.runningAppProcesses?.forEach { proc ->
            proc.pkgList?.forEach { runningSet.add(it) }
        }

        val canUseRoot = prefs.rootEnabled && RootManager.checkRoot()
        if (canUseRoot) {
            val psRes = RootManager.exec("ps -A -o NAME 2>/dev/null || ps -A")
            if (psRes.isSuccess) {
                psRes.stdout.lineSequence().forEach { line ->
                    val trimmed = line.trim()
                    if (trimmed.contains(".") && !trimmed.contains(" ")) {
                        runningSet.add(trimmed.substringBefore(":"))
                    }
                }
            }
        }

        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        apps.mapNotNull { app ->
            val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            if (isSystem) return@mapNotNull null
            if (app.packageName == context.packageName) return@mapNotNull null
            if (app.packageName == activeGamePkg) return@mapNotNull null
            if (protectedPrefixes.any { app.packageName.startsWith(it) }) return@mapNotNull null

            val label = pm.getApplicationLabel(app).toString()
            ProcessAppInfo(
                packageName = app.packageName,
                appName = label,
                isSystem = false,
                isWhitelisted = prefs.whitelistPackages.contains(app.packageName),
                isRunning = runningSet.contains(app.packageName)
            )
        }.sortedWith(compareByDescending<ProcessAppInfo> { it.isRunning }.thenBy { it.appName.lowercase() })
    }

    suspend fun killSinglePackage(
        context: Context,
        packageName: String,
        prefs: PrefsManager
    ): Boolean = withContext(Dispatchers.IO) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        am.killBackgroundProcesses(packageName)
        if (prefs.rootEnabled && RootManager.checkRoot()) {
            val res = RootManager.exec("am force-stop $packageName")
            return@withContext res.isSuccess
        }
        true
    }

    suspend fun setBackgroundProcessLimitRoot(limit: Int): Boolean {
        if (!RootManager.checkRoot()) return false
        val valStr = if (limit < 0) "-1" else limit.toString()
        val res = RootManager.exec("service call activity 1599295570 i32 $valStr 2>/dev/null || settings put global always_finish_activities 0")
        return res.isSuccess
    }
}
