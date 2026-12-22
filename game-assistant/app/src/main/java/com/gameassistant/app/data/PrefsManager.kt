package com.gameassistant.app.data

import android.content.Context
import android.content.SharedPreferences

enum class PerformanceMode(val title: String, val subtitle: String) {
    ECO("Eco Mode", "Max battery & cool thermals"),
    BALANCED("Balanced", "Smooth FPS & smart thermals"),
    BEAST("Beast Mode", "Max CPU/GPU & aggressive RAM")
}

enum class CrosshairStyle(val label: String) {
    DOT("Dot"),
    CROSS("Cross"),
    CIRCLE_DOT("Circle + Dot"),
    SCOPE("Tactical Scope"),
    CHEVRON("Chevron")
}

class PrefsManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("game_assistant_prefs", Context.MODE_PRIVATE)

    var currentMode: PerformanceMode
        get() = runCatching {
            PerformanceMode.valueOf(prefs.getString(KEY_MODE, PerformanceMode.BALANCED.name)!!)
        }.getOrDefault(PerformanceMode.BALANCED)
        set(value) = prefs.edit().putString(KEY_MODE, value.name).apply()

    var autoDetectEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_DETECT, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_DETECT, value).apply()

    var rootEnabled: Boolean
        get() = prefs.getBoolean(KEY_ROOT_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_ROOT_ENABLED, value).apply()

    var dndInGame: Boolean
        get() = prefs.getBoolean(KEY_DND_IN_GAME, false)
        set(value) = prefs.edit().putBoolean(KEY_DND_IN_GAME, value).apply()

    var amoledBlack: Boolean
        get() = prefs.getBoolean(KEY_AMOLED_BLACK, false)
        set(value) = prefs.edit().putBoolean(KEY_AMOLED_BLACK, value).apply()

    var gamePackages: Set<String>
        get() = prefs.getStringSet(KEY_GAMES, emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet(KEY_GAMES, value.toSet()).apply()

    fun addGamePackage(pkg: String) {
        val updated = gamePackages.toMutableSet()
        updated.add(pkg.trim())
        gamePackages = updated
    }

    fun removeGamePackage(pkg: String) {
        val updated = gamePackages.toMutableSet()
        updated.remove(pkg.trim())
        gamePackages = updated
    }

    var whitelistPackages: Set<String>
        get() = prefs.getStringSet(KEY_WHITELIST, emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet(KEY_WHITELIST, value.toSet()).apply()

    fun toggleWhitelist(pkg: String): Boolean {
        val updated = whitelistPackages.toMutableSet()
        val added = if (updated.contains(pkg)) {
            updated.remove(pkg)
            false
        } else {
            updated.add(pkg)
            true
        }
        whitelistPackages = updated
        return added
    }

    // Aim Assist / Crosshair Settings
    var aimAssistEnabled: Boolean
        get() = prefs.getBoolean(KEY_AIM_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_AIM_ENABLED, value).apply()

    var crosshairStyle: CrosshairStyle
        get() = runCatching {
            CrosshairStyle.valueOf(prefs.getString(KEY_CROSSHAIR_STYLE, CrosshairStyle.CROSS.name)!!)
        }.getOrDefault(CrosshairStyle.CROSS)
        set(value) = prefs.edit().putString(KEY_CROSSHAIR_STYLE, value.name).apply()

    var crosshairColor: Int
        get() = prefs.getInt(KEY_CROSSHAIR_COLOR, 0xFF00E5FF.toInt())
        set(value) = prefs.edit().putInt(KEY_CROSSHAIR_COLOR, value).apply()

    var crosshairSizeDp: Int
        get() = prefs.getInt(KEY_CROSSHAIR_SIZE, 22)
        set(value) = prefs.edit().putInt(KEY_CROSSHAIR_SIZE, value).apply()

    var crosshairThicknessDp: Int
        get() = prefs.getInt(KEY_CROSSHAIR_THICKNESS, 2)
        set(value) = prefs.edit().putInt(KEY_CROSSHAIR_THICKNESS, value).apply()

    var crosshairAlpha: Int
        get() = prefs.getInt(KEY_CROSSHAIR_ALPHA, 220)
        set(value) = prefs.edit().putInt(KEY_CROSSHAIR_ALPHA, value).apply()

    var crosshairOffsetX: Int
        get() = prefs.getInt(KEY_CROSSHAIR_OFFSET_X, 0)
        set(value) = prefs.edit().putInt(KEY_CROSSHAIR_OFFSET_X, value).apply()

    var crosshairOffsetY: Int
        get() = prefs.getInt(KEY_CROSSHAIR_OFFSET_Y, 0)
        set(value) = prefs.edit().putInt(KEY_CROSSHAIR_OFFSET_Y, value).apply()

    var touchBoostEnabled: Boolean
        get() = prefs.getBoolean(KEY_TOUCH_BOOST, false)
        set(value) = prefs.edit().putBoolean(KEY_TOUCH_BOOST, value).apply()

    companion object {
        private const val KEY_MODE = "perf_mode"
        private const val KEY_AUTO_DETECT = "auto_detect"
        private const val KEY_ROOT_ENABLED = "root_enabled"
        private const val KEY_DND_IN_GAME = "dnd_in_game"
        private const val KEY_AMOLED_BLACK = "amoled_black"
        private const val KEY_GAMES = "game_packages"
        private const val KEY_WHITELIST = "whitelist_packages"

        private const val KEY_AIM_ENABLED = "aim_enabled"
        private const val KEY_CROSSHAIR_STYLE = "crosshair_style"
        private const val KEY_CROSSHAIR_COLOR = "crosshair_color"
        private const val KEY_CROSSHAIR_SIZE = "crosshair_size"
        private const val KEY_CROSSHAIR_THICKNESS = "crosshair_thickness"
        private const val KEY_CROSSHAIR_ALPHA = "crosshair_alpha"
        private const val KEY_CROSSHAIR_OFFSET_X = "crosshair_offset_x"
        private const val KEY_CROSSHAIR_OFFSET_Y = "crosshair_offset_y"
        private const val KEY_TOUCH_BOOST = "touch_boost"
    }
}
