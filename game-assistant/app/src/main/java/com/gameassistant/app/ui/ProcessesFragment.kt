package com.gameassistant.app.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.gameassistant.app.R
import com.gameassistant.app.core.PerformanceManager
import com.gameassistant.app.core.ProcessAppInfo
import com.gameassistant.app.core.SystemStatsHelper
import com.gameassistant.app.data.PrefsManager
import com.gameassistant.app.databinding.FragmentProcessesBinding
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.launch

class ProcessesFragment : Fragment() {

    private var _binding: FragmentProcessesBinding? = null
    private val binding get() = _binding!!
    private lateinit var prefs: PrefsManager
    private val items = mutableListOf<ProcessAppInfo>()
    private lateinit var adapter: ProcessAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProcessesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        prefs = PrefsManager(requireContext())

        adapter = ProcessAdapter(
            items,
            onWhitelist = { app ->
                val protectedNow = prefs.toggleWhitelist(app.packageName)
                binding.tvProcActionResult.text =
                    if (protectedNow) "Protected ${app.appName}" else "Unprotected ${app.appName}"
                loadProcesses()
            },
            onKill = { app ->
                viewLifecycleOwner.lifecycleScope.launch {
                    PerformanceManager.killSinglePackage(requireContext(), app.packageName, prefs)
                    if (_binding != null) {
                        binding.tvProcActionResult.text = "Stopped ${app.appName}"
                        loadProcesses()
                    }
                }
            }
        )

        binding.rvProcessList.layoutManager = LinearLayoutManager(requireContext())
        binding.rvProcessList.adapter = adapter

        binding.btnProcCleanRam.setOnClickListener { runCleanup() }
        binding.btnProcReduceAll.setOnClickListener { runCleanup() }

        loadProcesses()
    }

    private fun runCleanup() {
        binding.tvProcActionResult.text = "Cleaning RAM & reducing processes..."
        viewLifecycleOwner.lifecycleScope.launch {
            val res = PerformanceManager.cleanRam(requireContext(), prefs)
            if (_binding != null) {
                val tag = if (res.usedRoot) "Root" else "Std"
                binding.tvProcActionResult.text =
                    "[$tag] Reduced ${res.killedCount} apps • Freed ${res.freedMb} MB"
                loadProcesses()
            }
        }
    }

    private fun loadProcesses() {
        val (totalMb, freeMb, pct) = SystemStatsHelper.getRamInfo(requireContext())
        binding.tvProcessRamSummary.text = "RAM: $freeMb MB free / $totalMb MB total ($pct% used)"

        viewLifecycleOwner.lifecycleScope.launch {
            val list = PerformanceManager.getReducibleApps(requireContext(), prefs)
            if (_binding == null) return@launch
            items.clear()
            items.addAll(list)
            adapter.notifyDataSetChanged()
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    private class ProcessAdapter(
        private val list: List<ProcessAppInfo>,
        private val onWhitelist: (ProcessAppInfo) -> Unit,
        private val onKill: (ProcessAppInfo) -> Unit
    ) : RecyclerView.Adapter<ProcessAdapter.VH>() {

        class VH(v: View) : RecyclerView.ViewHolder(v) {
            val name: TextView = v.findViewById(R.id.tvProcAppName)
            val pkg: TextView = v.findViewById(R.id.tvProcPackage)
            val state: TextView = v.findViewById(R.id.tvProcState)
            val btnWhitelist: MaterialButton = v.findViewById(R.id.btnWhitelistProc)
            val btnKill: MaterialButton = v.findViewById(R.id.btnKillProc)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_process_app, parent, false)
            return VH(v)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = list[position]
            holder.name.text = item.appName
            holder.pkg.text = item.packageName
            holder.state.text = when {
                item.isWhitelisted -> "PROTECTED"
                item.isRunning -> "RUNNING"
                else -> "CACHED / IDLE"
            }
            holder.state.setTextColor(
                when {
                    item.isWhitelisted -> 0xFF00E5FF.toInt()
                    item.isRunning -> 0xFF00E676.toInt()
                    else -> 0xFF9AA4C0.toInt()
                }
            )
            holder.btnWhitelist.text = if (item.isWhitelisted) "Unprotect" else "Protect"
            holder.btnWhitelist.setOnClickListener { onWhitelist(item) }
            holder.btnKill.isEnabled = !item.isWhitelisted
            holder.btnKill.setOnClickListener { onKill(item) }
        }

        override fun getItemCount(): Int = list.size
    }
}
