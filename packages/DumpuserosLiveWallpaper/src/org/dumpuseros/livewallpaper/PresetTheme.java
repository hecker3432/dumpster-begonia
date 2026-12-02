package org.dumpuseros.livewallpaper;

import android.content.Context;
import android.content.SharedPreferences;

/** Color and wave presets for Dumpuseros Live Wallpaper. */
enum PresetTheme {
    FLUX(
            "flux",
            "Reforge Flux (Ember & Cyan)",
            "Dual-orb aurora glow with subtle cyan pulse wave and parallax.",
            0xFF07090E,
            0xFFFF7A3D,
            0xFF38BDF8,
            0xFFF1F5F9
    ),
    MATRIX(
            "matrix",
            "Nothing Dot Matrix",
            "Monochrome obsidian grid with crimson traveling dot pulses.",
            0xFF0A0A0C,
            0xFFD71920,
            0xFFFFFFFF,
            0xFFE4E4E7
    ),
    DUMPUSEROS(
            "dumpuseros",
            "Neon Dumpuseros",
            "Signature Dumpuseros emerald pulse over dark charcoal glass.",
            0xFF06110B,
            0xFF22C55E,
            0xFF38BDF8,
            0xFFD1FAE5
    );

    static final String PREFS_NAME = "dumpuseros_wallpaper_prefs";
    static final String KEY_PRESET = "preset_id";

    final String id;
    final String title;
    final String subtitle;
    final int bgColor;
    final int primaryAccent;
    final int secondaryAccent;
    final int dotHighlight;

    PresetTheme(
            String id,
            String title,
            String subtitle,
            int bgColor,
            int primaryAccent,
            int secondaryAccent,
            int dotHighlight) {
        this.id = id;
        this.title = title;
        this.subtitle = subtitle;
        this.bgColor = bgColor;
        this.primaryAccent = primaryAccent;
        this.secondaryAccent = secondaryAccent;
        this.dotHighlight = dotHighlight;
    }

    static PresetTheme fromId(String id) {
        for (PresetTheme theme : values()) {
            if (theme.id.equals(id)) return theme;
        }
        return FLUX;
    }

    static PresetTheme getSelected(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return fromId(prefs.getString(KEY_PRESET, FLUX.id));
    }

    static void setSelected(Context context, PresetTheme theme) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PRESET, theme.id)
                .apply();
    }
}
