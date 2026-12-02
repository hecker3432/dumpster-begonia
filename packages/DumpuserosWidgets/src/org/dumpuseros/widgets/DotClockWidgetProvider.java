package org.dumpuseros.widgets;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.AlarmClock;
import android.provider.Settings;
import android.widget.RemoteViews;

/** Monochrome Nothing-style clock & date widget; tap opens alarms/clock. */
public class DotClockWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        Intent clockIntent = new Intent(AlarmClock.ACTION_SHOW_ALARMS);
        if (clockIntent.resolveActivity(context.getPackageManager()) == null) {
            clockIntent = new Intent(Settings.ACTION_DATE_SETTINGS);
        }
        PendingIntent clickPi = WidgetUtils.activityPendingIntent(context, clockIntent, 101);
        String androidTag = "A" + Build.VERSION.RELEASE;

        for (int appWidgetId : appWidgetIds) {
            RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_dot_clock);
            views.setTextViewText(R.id.clock_build_tag, androidTag);
            views.setOnClickPendingIntent(R.id.clock_root, clickPi);
            manager.updateAppWidget(appWidgetId, views);
        }
    }
}
