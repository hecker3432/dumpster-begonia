package com.gameassistant.app.ui

import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.gameassistant.app.core.RootManager
import com.gameassistant.app.data.CrosshairStyle
import com.gameassistant.app.data.PrefsManager
import com.gameassistant.app.databinding.FragmentAimAssistBinding
import com.gameassistant.app.service.GameMonitorService
import com.google.android.material.chip.Chip
import kotlinx.coroutines.launch

class AimAssistFragment : Fragment() {

    private var _binding: FragmentAimAssistBinding? = null
    private val binding get() = _binding!!
    private lateinit var prefs: PrefsManager

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAimAssistBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        prefs = PrefsManager(requireContext())

        setupMasterSwitch()
        setupStyleChips()
        setupColors()
        setupSliders()
        setupTouchBoost()
        syncPreview()
    }

    private fun setupMasterSwitch() {
        binding.switchAimAssistMaster.isChecked = prefs.aimAssistEnabled
        binding.switchAimAssistMaster.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked && !Settings.canDrawOverlays(requireContext())) {
                binding.switchAimAssistMaster.isChecked = false
                Toast.makeText(requireContext(), "Grant Overlay permission on Dashboard first", Toast.LENGTH_SHORT).show()
                return@setOnCheckedChangeListener
            }
            prefs.aimAssistEnabled = isChecked
            GameMonitorService.sendAction(requireContext(), GameMonitorService.ACTION_REFRESH_AIM)
        }
    }

    private fun setupStyleChips() {
        binding.chipGroupStyle.removeAllViews()
        for (style in CrosshairStyle.entries) {
            val chip = Chip(requireContext()).apply {
                text = style.label
                isCheckable = true
                isChecked = prefs.crosshairStyle == style
                setOnClickListener {
                    prefs.crosshairStyle = style
                    syncPreview()
                }
            }
            binding.chipGroupStyle.addView(chip)
        }
    }

    private fun setupColors() {
        fun pickColor(color: Int) {
            prefs.crosshairColor = color
            syncPreview()
        }
        binding.btnColorCyan.setOnClickListener { pickColor(0xFF00E5FF.toInt()) }
        binding.btnColorRed.setOnClickListener { pickColor(0xFFFF3D57.toInt()) }
        binding.btnColorGreen.setOnClickListener { pickColor(0xFF00E676.toInt()) }
        binding.btnColorYellow.setOnClickListener { pickColor(0xFFFFD600.toInt()) }
    }

    private fun setupSliders() {
        binding.sliderSize.value = prefs.crosshairSizeDp.toFloat().coerceIn(8f, 48f)
        binding.tvSizeLabel.text = "Size: ${prefs.crosshairSizeDp} dp"
        binding.sliderSize.addOnChangeListener { _, value, _ ->
            prefs.crosshairSizeDp = value.toInt()
            binding.tvSizeLabel.text = "Size: ${value.toInt()} dp"
            syncPreview()
        }

        binding.sliderThickness.value = prefs.crosshairThicknessDp.toFloat().coerceIn(1f, 6f)
        binding.tvThicknessLabel.text = "Thickness: ${prefs.crosshairThicknessDp} dp"
        binding.sliderThickness.addOnChangeListener { _, value, _ ->
            prefs.crosshairThicknessDp = value.toInt()
            binding.tvThicknessLabel.text = "Thickness: ${value.toInt()} dp"
            syncPreview()
        }

        binding.sliderAlpha.value = prefs.crosshairAlpha.toFloat().coerceIn(60f, 255f)
        binding.tvAlphaLabel.text = "Opacity: ${(prefs.crosshairAlpha * 100) / 255}%"
        binding.sliderAlpha.addOnChangeListener { _, value, _ ->
            prefs.crosshairAlpha = value.toInt()
            binding.tvAlphaLabel.text = "Opacity: ${(value.toInt() * 100) / 255}%"
            syncPreview()
        }
    }

    private fun setupTouchBoost() {
        binding.switchTouchBoost.isChecked = prefs.touchBoostEnabled
        binding.switchTouchBoost.setOnCheckedChangeListener { _, isChecked ->
            prefs.touchBoostEnabled = isChecked
            viewLifecycleOwner.lifecycleScope.launch {
                if (prefs.rootEnabled && RootManager.checkRoot()) {
                    val speed = if (isChecked) "7" else "0"
                    RootManager.exec(
                        "settings put system pointer_speed $speed 2>/dev/null || true",
                        "for tb in /sys/module/msm_performance/parameters/touchboost /sys/devices/virtual/touch/*/boost; do [ -e \"\$tb\" ] && echo ${if (isChecked) 1 else 0} > \"\$tb\" 2>/dev/null; done"
                    )
                }
            }
        }
    }

    private fun syncPreview() {
        binding.crosshairPreview.apply {
            style = prefs.crosshairStyle
            reticleColor = prefs.crosshairColor
            sizeDp = prefs.crosshairSizeDp
            thicknessDp = prefs.crosshairThicknessDp
            reticleAlpha = prefs.crosshairAlpha
        }
        if (prefs.aimAssistEnabled) {
            GameMonitorService.sendAction(requireContext(), GameMonitorService.ACTION_REFRESH_AIM)
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
