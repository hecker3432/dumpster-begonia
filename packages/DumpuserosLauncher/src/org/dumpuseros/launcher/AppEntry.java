package org.dumpuseros.launcher;

import android.content.ComponentName;
import android.graphics.drawable.Drawable;

/** Immutable representation of a launchable application activity. */
final class AppEntry {
    final String componentKey;
    final ComponentName componentName;
    final String packageName;
    final String label;
    final String category;
    final Drawable icon;
    final boolean isSystemApp;

    AppEntry(
            ComponentName componentName,
            String label,
            String category,
            Drawable icon,
            boolean isSystemApp) {
        this.componentName = componentName;
        this.componentKey = componentName.flattenToShortString();
        this.packageName = componentName.getPackageName();
        this.label = label;
        this.category = category;
        this.icon = icon;
        this.isSystemApp = isSystemApp;
    }
}
