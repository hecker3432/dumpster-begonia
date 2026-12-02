package org.dumpuseros.launcher;

import android.content.pm.ApplicationInfo;
import java.util.Locale;

/** Categorizes installed apps into Axion-style Smart Folders cleanly. */
final class AppCategorizer {

    static final String[] FOLDER_ORDER = {
            "Communication",
            "Media & Photos",
            "Games",
            "Productivity",
            "Internet & Travel",
            "System & Tools"
    };

    private static final String[][] PKG_HINTS = {
            {"whatsapp", "Communication"},
            {"telegram", "Communication"},
            {"discord", "Communication"},
            {"instagram", "Communication"},
            {"snapchat", "Communication"},
            {"messaging", "Communication"},
            {"dialer", "Communication"},
            {"contacts", "Communication"},
            {"phone", "Communication"},
            {"youtube", "Media & Photos"},
            {"spotify", "Media & Photos"},
            {"music", "Media & Photos"},
            {"camera", "Media & Photos"},
            {"gallery", "Media & Photos"},
            {"photos", "Media & Photos"},
            {"dolby", "Media & Photos"},
            {"radio", "Media & Photos"},
            {"netflix", "Media & Photos"},
            {"chrome", "Internet & Travel"},
            {"browser", "Internet & Travel"},
            {"maps", "Internet & Travel"},
            {"gmail", "Productivity"},
            {"calendar", "Productivity"},
            {"notes", "Productivity"},
            {"docs", "Productivity"},
            {"files", "Productivity"},
            {"calculator", "Productivity"},
            {"deskclock", "Productivity"},
    };

    private AppCategorizer() {}

    static String categorize(ApplicationInfo info, String pkgName) {
        if (info != null) {
            switch (info.category) {
                case ApplicationInfo.CATEGORY_GAME:
                    return "Games";
                case ApplicationInfo.CATEGORY_AUDIO:
                case ApplicationInfo.CATEGORY_VIDEO:
                case ApplicationInfo.CATEGORY_IMAGE:
                    return "Media & Photos";
                case ApplicationInfo.CATEGORY_SOCIAL:
                case ApplicationInfo.CATEGORY_NEWS:
                    return "Communication";
                case ApplicationInfo.CATEGORY_MAPS:
                    return "Internet & Travel";
                case ApplicationInfo.CATEGORY_PRODUCTIVITY:
                    return "Productivity";
                default:
                    break;
            }
        }

        String lower = pkgName.toLowerCase(Locale.US);
        for (String[] pair : PKG_HINTS) {
            if (lower.contains(pair[0])) {
                return pair[1];
            }
        }
        return "System & Tools";
    }
}
