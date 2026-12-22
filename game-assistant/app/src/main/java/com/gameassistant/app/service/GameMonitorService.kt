package com.gameassistant.app.service

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.gameassistant.app.GameAssistantApp
import com.gameassistant.app.R
import com.gameassistant.app.core.PerformanceManager
import com.gameassistant.app.core.RootManager
import com.gameassistant.app.core.SystemStatsHelper
import com.gameassistant.app.data.PrefsManager
import com.gameassistant.app.overlay.OverlayController
import com.gameassistant.app.ui.MainActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class GameMonitorService : LifecycleService() {

    private lateinit var prefs: PrefsManager
    private lateinit var overlay: OverlayController
    private var monitorJob: Job? = null
    private var manualOverlayPinned = false
    private var currentDetectedGamePkg: String? = null

    override fun onCreate() {
        super.onCreate()
        prefs = PrefsManager(this)
        overlay = OverlayController(this, prefs, lifecycleScope)
        startForeground(NOTIFICATION_ID, buildNotification("Monitoring for games..."))
        startMonitoringLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_SHOW_OVERLAY -> {
                manualOverlayPinned = true
                overlay.showBubble("Game Assistant")
                overlay.refreshCrosshair()
            }

            ACTION_HIDE_OVERLAY -> {
                manualOverlayPinned = false
                overlay.hideOverlay()
            }

            ACTION_REFRESH_AIM -> {
                overlay.refreshCrosshair()
            }

            ACTION_STOP -> {
                manualOverlayPinned = false
                overlay.destroyAll()
                stopSelf()
            }
        }
        return START_STICKY
    }

    private fun startMonitoringLoop() {
        monitorJob?.cancel()
        monitorJob = lifecycleScope.launch {
            while (isActive) {
                if (prefs.autoDetectEnabled && prefs.gamePackages.isNotEmpty()) {
                    val fgPkg = detectForegroundPackage()
                    val games = prefs.gamePackages

                    if (fgPkg != null && games.contains(fgPkg)) {
                        if (currentDetectedGamePkg != fgPkg) {
                            currentDetectedGamePkg = fgPkg
                            val appLabel = resolveAppName(fgPkg)
                            overlay.showBubble(appLabel)
                            overlay.refreshCrosshair()
                            PerformanceManager.applyMode(
                                this@GameMonitorService,
                                prefs.currentMode,
                                prefs,
                                fgPkg
                            )
                            updateNotification("Active: $appLabel (${prefs.currentMode.title})")
                        }
                    } else if (fgPkg != null && fgPkg != packageName && currentDetectedGamePkg != null) {
                        currentDetectedGamePkg = null
                        if (!manualOverlayPinned) {
                            overlay.hideOverlay()
                        }
                        if (prefs.dndInGame) {
                            PerformanceManager.applyDnd(this@GameMonitorService, false)
                        }
                        updateNotification("Monitoring for games...")
                    }
                }
                delay(1500)
            }
        }
    }

    private suspend fun detectForegroundPackage(): String? {
        if (prefs.rootEnabled && RootManager.checkRoot()) {
            val rootPkg = SystemStatsHelper.getForegroundPackageViaRoot()
            if (!rootPkg.isNullOrBlank()) return rootPkg
        }
        return SystemStatsHelper.getForegroundPackageViaUsageStats(this)
    }

    private fun resolveAppName(pkg: String): String {
        return runCatching {
            val info = packageManager.getApplicationInfo(pkg, PackageManager.GET_META_DATA)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(pkg)
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, GameAssistantApp.CHANNEL_ID_MONITOR)
            .setSmallIcon(R.drawable.ic_gamepad)
            .setContentTitle("Game Assistant")
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(text))
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        overlay.destroyAll()
        super.onDestroy()
    }

    override fun onBind(intent: Intent): IBinder? {
        return super.onBind(intent)
    }

    companion object {
        private const val NOTIFICATION_ID = 1001
        const val ACTION_START = "com.gameassistant.app.ACTION_START"
        const val ACTION_SHOW_OVERLAY = "com.gameassistant.app.ACTION_SHOW_OVERLAY"
        const val ACTION_HIDE_OVERLAY = "com.gameassistant.app.ACTION_HIDE_OVERLAY"
        const val ACTION_REFRESH_AIM = "com.gameassistant.app.ACTION_REFRESH_AIM"
        const val ACTION_STOP = "com.gameassistant.app.ACTION_STOP"

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, GameMonitorService::class.java).apply {
                this.action = action
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
