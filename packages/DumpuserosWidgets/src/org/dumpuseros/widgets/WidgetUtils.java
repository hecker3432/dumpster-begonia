package org.dumpuseros.widgets;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;

/** Shared helpers for Dumpuseros home-screen widgets. */
final class WidgetUtils {

    private WidgetUtils() {}

    static PendingIntent broadcastPendingIntent(
            Context context, Class<?> receiverClass, String action, int requestCode) {
        Intent intent = new Intent(context, receiverClass);
        intent.setAction(action);
        return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static PendingIntent activityPendingIntent(Context context, Intent target, int requestCode) {
        target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(
                context,
                requestCode,
                target,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void triggerUpdate(Context context, AppWidgetProvider provider) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        ComponentName cn = new ComponentName(context, provider.getClass());
        int[] ids = manager.getAppWidgetIds(cn);
        if (ids != null && ids.length > 0) {
            provider.onUpdate(context, manager, ids);
        }
    }

    static String formatUptime() {
        long totalMin = SystemClock.elapsedRealtime() / 60000L;
        long hours = totalMin / 60L;
        long mins = totalMin % 60L;
        return "UP " + hours + "h " + mins + "m";
    }
}
