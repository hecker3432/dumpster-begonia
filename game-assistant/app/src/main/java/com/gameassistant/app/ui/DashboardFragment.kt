package com.gameassistant.app.ui

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.gameassistant.app.core.PerformanceManager
import com.gameassistant.app.core.RootManager
import com.gameassistant.app.core.SystemStatsHelper
import com.gameassistant.app.data.PerformanceMode
import com.gameassistant.app.data.PrefsManager
import com.gameassistant.app.databinding.FragmentDashboardBinding
import com.gameassistant.app.service.GameMonitorService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class DashboardFragment : Fragment() {

    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = _binding!!
    private lateinit var prefs: PrefsManager
    private var telemetryJob: Job? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        prefs = PrefsManager(requireContext())

        setupSwitches()
        setupModeButtons()
        setupActions()
        checkRootStatus()
    }

    override fun onResume() {
        super.onResume()
        updatePermissionCard()
        startTelemetry()
    }

    override fun onPause() {
        telemetryJob?.cancel()
        super.onPause()
    }

    private fun setupSwitches() {
        binding.switchRootOpt.isChecked = prefs.rootEnabled
        binding.switchRootOpt.setOnCheckedChangeListener { _, isChecked ->
            prefs.rootEnabled = isChecked
            checkRootStatus()
        }

        binding.switchAutoDetect.isChecked = prefs.autoDetectEnabled
        binding.switchAutoDetect.setOnCheckedChangeListener { _, isChecked ->
            prefs.autoDetectEnabled = isChecked
        }

        binding.switchDndGame.isChecked = prefs.dndInGame
        binding.switchDndGame.setOnCheckedChangeListener { _, isChecked ->
            prefs.dndInGame = isChecked
        }

        binding.btnShowOverlayNow.setOnClickListener {
            if (!Settings.canDrawOverlays(requireContext())) {
                Toast.makeText(requireContext(), "Grant Overlay permission first", Toast.LENGTH_SHORT).show()
                openOverlayPermission()
                return@setOnClickListener
            }
            GameMonitorService.sendAction(requireContext(), GameMonitorService.ACTION_SHOW_OVERLAY)
        }

        binding.btnHideOverlayNow.setOnClickListener {
            GameMonitorService.sendAction(requireContext(), GameMonitorService.ACTION_HIDE_OVERLAY)
        }

        binding.btnGrantOverlay.setOnClickListener { openOverlayPermission() }
        binding.btnGrantUsage.setOnClickListener {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
    }

    private fun openOverlayPermission() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${requireContext().packageName}")
        )
        startActivity(intent)
    }

    private fun updatePermissionCard() {
        val hasOverlay = Settings.canDrawOverlays(requireContext())
        val hasUsage = hasUsageStatsPermission(requireContext())
        binding.cardPermissions.visibility = if (hasOverlay && hasUsage) View.GONE else View.VISIBLE
        binding.btnGrantOverlay.isEnabled = !hasOverlay
        binding.btnGrantUsage.isEnabled = !hasUsage
    }

    private fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun checkRootStatus() {
        viewLifecycleOwner.lifecycleScope.launch {
            val rooted = RootManager.checkRoot(forceRefresh = true)
            if (_binding == null) return@launch
            if (rooted && prefs.rootEnabled) {
                binding.tvRootStatusBadge.text = "ROOTED"
                binding.tvRootStatusBadge.setTextColor(0xFF00E676.toInt())
            } else if (rooted) {
                binding.tvRootStatusBadge.text = "ROOT PAUSED"
                binding.tvRootStatusBadge.setTextColor(0xFFFFB300.toInt())
            } else {
                binding.tvRootStatusBadge.text = "NON-ROOT"
                binding.tvRootStatusBadge.setTextColor(0xFF9AA4C0.toInt())
            }
        }
    }

    private fun setupModeButtons() {
        highlightMode(prefs.currentMode)

        fun apply(mode: PerformanceMode) {
            highlightMode(mode)
            binding.tvModeFeedback.text = "Applying ${mode.title}..."
            viewLifecycleOwner.lifecycleScope.launch {
                val msg = PerformanceManager.applyMode(requireContext(), mode, prefs)
                if (_binding != null) {
                    binding.tvModeFeedback.text = "${mode.title}: $msg"
                }
            }
        }

        binding.btnModeEco.setOnClickListener { apply(PerformanceMode.ECO) }
        binding.btnModeBalanced.setOnClickListener { apply(PerformanceMode.BALANCED) }
        binding.btnModeBeast.setOnClickListener { apply(PerformanceMode.BEAST) }
    }

    private fun highlightMode(active: PerformanceMode) {
        val activeBg = 0xFF00E5FF.toInt()
        val inactiveBg = 0xFF1F2437.toInt()
        val activeText = 0xFF0D0F17.toInt()
        val inactiveText = 0xFFF2F5FF.toInt()

        listOf(
            binding.btnModeEco to (active == PerformanceMode.ECO),
            binding.btnModeBalanced to (active == PerformanceMode.BALANCED),
            binding.btnModeBeast to (active == PerformanceMode.BEAST)
        ).forEach { (btn, selected) ->
            btn.setBackgroundColor(if (selected) activeBg else inactiveBg)
            btn.setTextColor(if (selected) activeText else inactiveText)
        }
    }

    private fun setupActions() {
        binding.btnQuickCleanRam.setOnClickListener {
            binding.tvQuickActionResult.text = "Cleaning RAM..."
            viewLifecycleOwner.lifecycleScope.launch {
                val res = PerformanceManager.cleanRam(requireContext(), prefs)
                if (_binding != null) {
                    val tag = if (res.usedRoot) "Root" else "Standard"
                    binding.tvQuickActionResult.text =
                        "[$tag] Freed ${res.freedMb} MB • Free RAM: ${res.afterFreeMb} MB"
                }
            }
        }

        binding.btnQuickReduceProc.setOnClickListener {
            binding.tvQuickActionResult.text = "Reducing background processes..."
            viewLifecycleOwner.lifecycleScope.launch {
                val res = PerformanceManager.cleanRam(requireContext(), prefs)
                if (_binding != null) {
                    binding.tvQuickActionResult.text =
                        "Reduced ${res.killedCount} background apps • Freed ${res.freedMb} MB"
                }
            }
        }
    }

    private fun startTelemetry() {
        telemetryJob?.cancel()
        telemetryJob = viewLifecycleOwner.lifecycleScope.launch {
            while (isActive) {
                val stats = SystemStatsHelper.getStats(requireContext())
                if (_binding != null) {
                    binding.tvRamStats.text =
                        "RAM: ${stats.usedRamMb} / ${stats.totalRamMb} MB (${stats.ramUsagePercent}%)"
                    binding.progressRam.progress = stats.ramUsagePercent
                    binding.tvCpuBatteryStats.text =
                        "CPU: ${stats.cpuGovernor} (${stats.cpuFreqMhz} MHz) • Battery: ${stats.batteryLevel}% • ${stats.batteryTempC}°C"
                }
                delay(1500)
            }
        }
    }

    override fun onDestroyView() {
        telemetryJob?.cancel()
        _binding = null
        super.onDestroyView()
    }
}
