package com.gameassistant.app.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import com.gameassistant.app.R
import com.gameassistant.app.core.PerformanceManager
import com.gameassistant.app.core.RootManager
import com.gameassistant.app.core.SystemStatsHelper
import com.gameassistant.app.data.CrosshairStyle
import com.gameassistant.app.data.PerformanceMode
import com.gameassistant.app.data.PrefsManager
import com.google.android.material.button.MaterialButton
import com.google.android.material.switchmaterial.SwitchMaterial
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

class OverlayController(
    private val context: Context,
    private val prefs: PrefsManager,
    private val scope: CoroutineScope
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var bubbleView: View? = null
    private var panelView: View? = null
    private var crosshairView: CrosshairView? = null
    private var statsJob: Job? = null

    var isOverlayVisible: Boolean = false
        private set

    var activeGameLabel: String = "Game Mode"

    private fun overlayType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    fun canDraw(): Boolean = Settings.canDrawOverlays(context)

    @SuppressLint("ClickableViewAccessibility", "InflateParams")
    fun showBubble(gameLabel: String = "Game Mode") {
        activeGameLabel = gameLabel
        if (!canDraw()) return
        if (bubbleView != null) {
            isOverlayVisible = true
            return
        }

        val inflater = LayoutInflater.from(context)
        val view = inflater.inflate(R.layout.overlay_bubble, null)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 260
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) moved = true
                    params.x = initialX + dx
                    params.y = initialY + dy
                    runCatching { windowManager.updateViewLayout(view, params) }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        togglePanel()
                    }
                    true
                }

                else -> false
            }
        }

        runCatching {
            windowManager.addView(view, params)
            bubbleView = view
            isOverlayVisible = true
        }
    }

    fun hideOverlay() {
        hidePanel()
        bubbleView?.let {
            runCatching { windowManager.removeView(it) }
            bubbleView = null
        }
        isOverlayVisible = false
    }

    private fun togglePanel() {
        if (panelView == null) showPanel() else hidePanel()
    }

    @SuppressLint("InflateParams")
    private fun showPanel() {
        if (!canDraw() || panelView != null) return
        val view = LayoutInflater.from(context).inflate(R.layout.overlay_panel, null)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        bindPanel(view)

        runCatching {
            windowManager.addView(view, params)
            panelView = view
            startStatsLoop(view)
        }
    }

    private fun hidePanel() {
        statsJob?.cancel()
        statsJob = null
        panelView?.let {
            runCatching { windowManager.removeView(it) }
            panelView = null
        }
    }

    private fun bindPanel(view: View) {
        val tvTitle = view.findViewById<TextView>(R.id.tvOverlayGameTitle)
        val tvStatus = view.findViewById<TextView>(R.id.tvOverlayActionStatus)
        val btnEco = view.findViewById<MaterialButton>(R.id.btnOverlayEco)
        val btnBalanced = view.findViewById<MaterialButton>(R.id.btnOverlayBalanced)
        val btnBeast = view.findViewById<MaterialButton>(R.id.btnOverlayBeast)
        val switchAim = view.findViewById<SwitchMaterial>(R.id.switchOverlayAim)
        val btnCycleCrosshair = view.findViewById<Button>(R.id.btnOverlayCycleCrosshair)
        val btnCleanRam = view.findViewById<MaterialButton>(R.id.btnOverlayCleanRam)
        val btnReduceProc = view.findViewById<MaterialButton>(R.id.btnOverlayReduceProc)
        val btnMinimize = view.findViewById<MaterialButton>(R.id.btnOverlayMinimize)
        val btnCloseAll = view.findViewById<MaterialButton>(R.id.btnOverlayClose)

        tvTitle.text = activeGameLabel
        updateModeButtons(btnEco, btnBalanced, btnBeast, prefs.currentMode)

        fun selectMode(mode: PerformanceMode) {
            updateModeButtons(btnEco, btnBalanced, btnBeast, mode)
            tvStatus.text = "Applying ${mode.title}..."
            scope.launch {
                val msg = PerformanceManager.applyMode(context, mode, prefs)
                withContext(Dispatchers.Main) {
                    tvStatus.text = msg
                }
            }
        }

        btnEco.setOnClickListener { selectMode(PerformanceMode.ECO) }
        btnBalanced.setOnClickListener { selectMode(PerformanceMode.BALANCED) }
        btnBeast.setOnClickListener { selectMode(PerformanceMode.BEAST) }

        switchAim.isChecked = prefs.aimAssistEnabled
        switchAim.setOnCheckedChangeListener { _, isChecked ->
            prefs.aimAssistEnabled = isChecked
            refreshCrosshair()
            tvStatus.text = if (isChecked) "Aim Assist ON (${prefs.crosshairStyle.label})" else "Aim Assist OFF"
        }

        btnCycleCrosshair.text = "Style: ${prefs.crosshairStyle.label}"
        btnCycleCrosshair.setOnClickListener {
            val styles = CrosshairStyle.entries
            val next = styles[(styles.indexOf(prefs.crosshairStyle) + 1) % styles.size]
            prefs.crosshairStyle = next
            btnCycleCrosshair.text = "Style: ${next.label}"
            if (prefs.aimAssistEnabled) refreshCrosshair()
        }

        btnCleanRam.setOnClickListener {
            tvStatus.text = "Cleaning RAM..."
            scope.launch {
                val res = PerformanceManager.cleanRam(context, prefs)
                withContext(Dispatchers.Main) {
                    val modeTag = if (res.usedRoot) "Root" else "Std"
                    tvStatus.text = "[$modeTag] Freed ${res.freedMb} MB • ${res.killedCount} apps"
                }
            }
        }

        btnReduceProc.setOnClickListener {
            tvStatus.text = "Reducing background processes..."
            scope.launch {
                val res = PerformanceManager.cleanRam(context, prefs)
                withContext(Dispatchers.Main) {
                    tvStatus.text = "Reduced ${res.killedCount} background processes"
                }
            }
        }

        btnMinimize.setOnClickListener { hidePanel() }
        btnCloseAll.setOnClickListener { hideOverlay() }
    }

    private fun updateModeButtons(
        eco: MaterialButton,
        balanced: MaterialButton,
        beast: MaterialButton,
        active: PerformanceMode
    ) {
        val activeColor = 0xFF00E5FF.toInt()
        val inactiveColor = 0xFF232738.toInt()
        val activeText = 0xFF0B0D14.toInt()
        val inactiveText = 0xFFE2E6F3.toInt()

        listOf(
            eco to (active == PerformanceMode.ECO),
            balanced to (active == PerformanceMode.BALANCED),
            beast to (active == PerformanceMode.BEAST)
        ).forEach { (btn, isSelected) ->
            btn.setBackgroundColor(if (isSelected) activeColor else inactiveColor)
            btn.setTextColor(if (isSelected) activeText else inactiveText)
        }
    }

    private fun startStatsLoop(view: View) {
        statsJob?.cancel()
        val tvStats = view.findViewById<TextView>(R.id.tvOverlayStats)
        val tvRoot = view.findViewById<TextView>(R.id.tvOverlayRootBadge)

        statsJob = scope.launch {
            val isRoot = prefs.rootEnabled && RootManager.checkRoot()
            withContext(Dispatchers.Main) {
                tvRoot.text = if (isRoot) "ROOT" else "STD"
            }
            while (isActive) {
                val stats = SystemStatsHelper.getStats(context)
                withContext(Dispatchers.Main) {
                    tvStats.text = "RAM ${stats.ramUsagePercent}% (${stats.freeRamMb}MB free) • ${stats.batteryTempC}°C • ${stats.batteryLevel}%"
                }
                delay(1500)
            }
        }
    }

    fun refreshCrosshair() {
        if (!canDraw() || !prefs.aimAssistEnabled) {
            hideCrosshair()
            return
        }

        val density = context.resources.displayMetrics.density
        val boxPx = ((prefs.crosshairSizeDp + 16) * density).toInt().coerceAtLeast(48)

        val cv = crosshairView ?: CrosshairView(context).also { created ->
            val params = WindowManager.LayoutParams(
                boxPx,
                boxPx,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
                x = prefs.crosshairOffsetX
                y = prefs.crosshairOffsetY
            }
            runCatching {
                windowManager.addView(created, params)
                crosshairView = created
            }
        }

        cv.style = prefs.crosshairStyle
        cv.reticleColor = prefs.crosshairColor
        cv.sizeDp = prefs.crosshairSizeDp
        cv.thicknessDp = prefs.crosshairThicknessDp
        cv.reticleAlpha = prefs.crosshairAlpha

        runCatching {
            val lp = cv.layoutParams as WindowManager.LayoutParams
            lp.width = boxPx
            lp.height = boxPx
            lp.x = prefs.crosshairOffsetX
            lp.y = prefs.crosshairOffsetY
            windowManager.updateViewLayout(cv, lp)
        }
    }

    fun hideCrosshair() {
        crosshairView?.let {
            runCatching { windowManager.removeView(it) }
            crosshairView = null
        }
    }

    fun destroyAll() {
        hideOverlay()
        hideCrosshair()
    }
}
