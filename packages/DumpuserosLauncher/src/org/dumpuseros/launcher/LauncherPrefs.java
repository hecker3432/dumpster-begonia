package org.dumpuseros.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Persistence layer for home layout, dock items, widgets, and drawer preferences. */
final class LauncherPrefs {

    private static final String PREFS = "dumpuseros_launcher_prefs";
    private static final String KEY_DOCK = "dock_items";
    private static final String KEY_PINNED = "pinned_items";
    private static final String KEY_HIDDEN = "hidden_items";
    private static final String KEY_WIDGETS = "widget_ids";
    private static final String KEY_DOCK_INIT = "dock_initialized";
    private static final String KEY_MONO = "monochrome_icons";
    private static final String KEY_SMART_FOLDERS = "smart_folders";
    private static final String KEY_SHOW_LABELS = "show_labels";
    private static final String KEY_GRID_COLS = "grid_columns";

    private LauncherPrefs() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean isDockInitialized(Context c) {
        return prefs(c).getBoolean(KEY_DOCK_INIT, false);
    }

    static void setDockInitialized(Context c) {
        prefs(c).edit().putBoolean(KEY_DOCK_INIT, true).apply();
    }

    static List<String> getDock(Context c) {
        return readList(c, KEY_DOCK);
    }

    static void setDock(Context c, List<String> items) {
        writeList(c, KEY_DOCK, items);
    }

    static List<String> getPinned(Context c) {
        return readList(c, KEY_PINNED);
    }

    static void setPinned(Context c, List<String> items) {
        writeList(c, KEY_PINNED, items);
    }

    static Set<String> getHidden(Context c) {
        return new HashSet<>(prefs(c).getStringSet(KEY_HIDDEN, new HashSet<>()));
    }

    static void setHidden(Context c, Set<String> hidden) {
        prefs(c).edit().putStringSet(KEY_HIDDEN, new HashSet<>(hidden)).apply();
    }

    static List<Integer> getWidgetIds(Context c) {
        List<Integer> out = new ArrayList<>();
        for (String s : readList(c, KEY_WIDGETS)) {
            try {
                out.add(Integer.parseInt(s));
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    static void setWidgetIds(Context c, List<Integer> ids) {
        List<String> raw = new ArrayList<>(ids.size());
        for (Integer id : ids) raw.add(String.valueOf(id));
        writeList(c, KEY_WIDGETS, raw);
    }

    static boolean isMonochromeIcons(Context c) {
        return prefs(c).getBoolean(KEY_MONO, false);
    }

    static void setMonochromeIcons(Context c, boolean val) {
        prefs(c).edit().putBoolean(KEY_MONO, val).apply();
    }

    static boolean isSmartFolders(Context c) {
        return prefs(c).getBoolean(KEY_SMART_FOLDERS, true);
    }

    static void setSmartFolders(Context c, boolean val) {
        prefs(c).edit().putBoolean(KEY_SMART_FOLDERS, val).apply();
    }

    static boolean isShowLabels(Context c) {
        return prefs(c).getBoolean(KEY_SHOW_LABELS, true);
    }

    static void setShowLabels(Context c, boolean val) {
        prefs(c).edit().putBoolean(KEY_SHOW_LABELS, val).apply();
    }

    static int getGridColumns(Context c) {
        return prefs(c).getInt(KEY_GRID_COLS, 5);
    }

    static void setGridColumns(Context c, int cols) {
        prefs(c).edit().putInt(KEY_GRID_COLS, Math.max(4, Math.min(5, cols))).apply();
    }

    private static List<String> readList(Context c, String key) {
        String raw = prefs(c).getString(key, "");
        List<String> out = new ArrayList<>();
        if (raw == null || raw.isEmpty()) return out;
        for (String part : raw.split("\n")) {
            if (!part.isEmpty()) out.add(part);
        }
        return out;
    }

    private static void writeList(Context c, String key, List<String> items) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(items.get(i));
        }
        prefs(c).edit().putString(key, sb.toString()).apply();
    }
}
