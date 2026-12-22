package com.gameassistant.app.ui

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.gameassistant.app.R
import com.gameassistant.app.data.PrefsManager
import com.gameassistant.app.databinding.FragmentGamesBinding
import com.google.android.material.switchmaterial.SwitchMaterial
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class InstalledAppItem(
    val packageName: String,
    val appName: String,
    val icon: Drawable?,
    val isSystem: Boolean,
    var isGameSelected: Boolean
)

class GamesFragment : Fragment() {

    private var _binding: FragmentGamesBinding? = null
    private val binding get() = _binding!!
    private lateinit var prefs: PrefsManager
    private val allApps = mutableListOf<InstalledAppItem>()
    private val filteredApps = mutableListOf<InstalledAppItem>()
    private lateinit var adapter: GamesAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentGamesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        prefs = PrefsManager(requireContext())

        adapter = GamesAdapter(filteredApps) { item, checked ->
            if (checked) prefs.addGamePackage(item.packageName)
            else prefs.removeGamePackage(item.packageName)
            item.isGameSelected = checked
            updateCountText()
        }

        binding.rvGamesList.layoutManager = LinearLayoutManager(requireContext())
        binding.rvGamesList.adapter = adapter

        binding.btnAddManualGame.setOnClickListener {
            val pkg = binding.etManualGamePkg.text?.toString()?.trim().orEmpty()
            if (pkg.isBlank() || !pkg.contains(".")) {
                Toast.makeText(requireContext(), "Enter a valid package name", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            prefs.addGamePackage(pkg)
            binding.etManualGamePkg.text?.clear()
            loadApps()
            Toast.makeText(requireContext(), "Added $pkg as game", Toast.LENGTH_SHORT).show()
        }

        binding.btnAutoScanGames.setOnClickListener {
            autoScanInstalledGames()
        }

        binding.etSearchGames.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filterList(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        loadApps()
    }

    private fun loadApps() {
        viewLifecycleOwner.lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val pm = requireContext().packageManager
                val saved = prefs.gamePackages
                val installed = pm.getInstalledApplications(PackageManager.GET_META_DATA)
                val map = linkedMapOf<String, InstalledAppItem>()

                for (app in installed) {
                    val isSys = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    if (isSys && !saved.contains(app.packageName)) continue
                    if (app.packageName == requireContext().packageName) continue

                    map[app.packageName] = InstalledAppItem(
                        packageName = app.packageName,
                        appName = pm.getApplicationLabel(app).toString(),
                        icon = runCatching { pm.getApplicationIcon(app) }.getOrNull(),
                        isSystem = isSys,
                        isGameSelected = saved.contains(app.packageName)
                    )
                }

                // Include manually entered packages even if not installed yet
                for (pkg in saved) {
                    if (!map.containsKey(pkg)) {
                        map[pkg] = InstalledAppItem(
                            packageName = pkg,
                            appName = pkg,
                            icon = null,
                            isSystem = false,
                            isGameSelected = true
                        )
                    }
                }

                map.values.sortedWith(
                    compareByDescending<InstalledAppItem> { it.isGameSelected }
                        .thenBy { it.appName.lowercase() }
                )
            }

            if (_binding == null) return@launch
            allApps.clear()
            allApps.addAll(loaded)
            filterList(binding.etSearchGames.text?.toString().orEmpty())
            updateCountText()
        }
    }

    private fun autoScanInstalledGames() {
        viewLifecycleOwner.lifecycleScope.launch {
            val addedCount = withContext(Dispatchers.IO) {
                val pm = requireContext().packageManager
                val installed = pm.getInstalledApplications(PackageManager.GET_META_DATA)
                var count = 0
                for (app in installed) {
                    val isGameCat = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        app.category == ApplicationInfo.CATEGORY_GAME
                    } else {
                        false
                    }
                    if (isGameCat && !prefs.gamePackages.contains(app.packageName)) {
                        prefs.addGamePackage(app.packageName)
                        count++
                    }
                }
                count
            }
            if (_binding != null) {
                Toast.makeText(
                    requireContext(),
                    if (addedCount > 0) "Auto-added $addedCount games" else "No new games auto-detected",
                    Toast.LENGTH_SHORT
                ).show()
                loadApps()
            }
        }
    }

    private fun filterList(query: String) {
        val q = query.trim().lowercase()
        filteredApps.clear()
        if (q.isEmpty()) {
            filteredApps.addAll(allApps)
        } else {
            filteredApps.addAll(
                allApps.filter {
                    it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
                }
            )
        }
        adapter.notifyDataSetChanged()
    }

    private fun updateCountText() {
        val count = prefs.gamePackages.size
        binding.tvSelectedGamesCount.text = "$count apps marked as games"
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    private class GamesAdapter(
        private val items: List<InstalledAppItem>,
        private val onToggle: (InstalledAppItem, Boolean) -> Unit
    ) : RecyclerView.Adapter<GamesAdapter.VH>() {

        class VH(view: View) : RecyclerView.ViewHolder(view) {
            val icon: ImageView = view.findViewById(R.id.ivAppIcon)
            val name: TextView = view.findViewById(R.id.tvAppName)
            val pkg: TextView = view.findViewById(R.id.tvAppPackage)
            val toggle: SwitchMaterial = view.findViewById(R.id.switchIsGame)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_game_app, parent, false)
            return VH(v)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.name.text = item.appName
            holder.pkg.text = item.packageName
            if (item.icon != null) holder.icon.setImageDrawable(item.icon)
            else holder.icon.setImageResource(R.drawable.ic_gamepad)

            holder.toggle.setOnCheckedChangeListener(null)
            holder.toggle.isChecked = item.isGameSelected
            holder.toggle.setOnCheckedChangeListener { _, isChecked ->
                onToggle(item, isChecked)
            }
        }

        override fun getItemCount(): Int = items.size
    }
}
