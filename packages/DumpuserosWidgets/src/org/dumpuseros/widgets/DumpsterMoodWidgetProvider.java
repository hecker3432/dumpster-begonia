package org.dumpuseros.widgets;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.RemoteViews;

/** Signature Dumpuseros mascot widget with tap-to-cycle status lines and live uptime. */
public class DumpsterMoodWidgetProvider extends AppWidgetProvider {

    private static final String ACTION_CYCLE = "org.dumpuseros.widgets.ACTION_CYCLE_MOOD";
    private static final String PREFS_NAME = "dumpuseros_widget_prefs";
    private static final String KEY_MOOD_INDEX = "mood_index";

    private static final String[] QUIPS = {
            "FORGED // MT6785",
            "0% BLOAT // CLEAN",
            "EROFS + SELINUX",
            "HELIO G90T READY",
            "A16 -> REFORGE A17"
    };

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (ACTION_CYCLE.equals(intent.getAction())) {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            int idx = (prefs.getInt(KEY_MOOD_INDEX, 0) + 1) % QUIPS.length;
            prefs.edit().putInt(KEY_MOOD_INDEX, idx).apply();
            WidgetUtils.triggerUpdate(context, this);
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int idx = Math.abs(prefs.getInt(KEY_MOOD_INDEX, 0)) % QUIPS.length;
        String quote = QUIPS[idx];
        String uptime = WidgetUtils.formatUptime();

        PendingIntent cyclePi = WidgetUtils.broadcastPendingIntent(
                context, DumpsterMoodWidgetProvider.class, ACTION_CYCLE, 108);

        for (int appWidgetId : appWidgetIds) {
            RemoteViews views = new RemoteViews(
                    context.getPackageName(), R.layout.widget_dumpster_mood);
            views.setTextViewText(R.id.mood_quote, quote);
            views.setTextViewText(R.id.mood_uptime, uptime);
            views.setOnClickPendingIntent(R.id.mood_root, cyclePi);
            manager.updateAppWidget(appWidgetId, views);
        }
    }
}
