package org.dumpuseros.widgets;

import android.app.ActivityManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.os.Environment;
import android.os.StatFs;
import android.widget.RemoteViews;
import java.util.Locale;

/** Live RAM, /data storage, and uptime monitor tailored for begonia. */
public class TelemetryWidgetProvider extends AppWidgetProvider {

    private static final String ACTION_REFRESH = "org.dumpuseros.widgets.ACTION_REFRESH_TELEMETRY";

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (ACTION_REFRESH.equals(intent.getAction())) {
            WidgetUtils.triggerUpdate(context, this);
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        String ramText = "-- / -- GB";
        int usedPct = 0;
        if (am != null) {
            am.getMemoryInfo(mi);
            double availGb = mi.availMem / (1024.0 * 1024.0 * 1024.0);
            double totalGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0);
            ramText = String.format(Locale.US, "%.1f / %.1f GB", availGb, totalGb);
            if (mi.totalMem > 0) {
                usedPct = (int) Math.max(0, Math.min(100,
                        ((mi.totalMem - mi.availMem) * 100L) / mi.totalMem));
            }
        }

        StatFs stat = new StatFs(Environment.getDataDirectory().getPath());
        double freeStorageGb = stat.getAvailableBytes() / (1024.0 * 1024.0 * 1024.0);
        String storageText = String.format(Locale.US, "%.1f GB", freeStorageGb);
        String uptimeText = WidgetUtils.formatUptime();

        PendingIntent refreshPi = WidgetUtils.broadcastPendingIntent(
                context, TelemetryWidgetProvider.class, ACTION_REFRESH, 103);

        for (int appWidgetId : appWidgetIds) {
            RemoteViews views = new RemoteViews(
                    context.getPackageName(), R.layout.widget_telemetry);
            views.setTextViewText(R.id.telemetry_ram, ramText);
            views.setTextViewText(R.id.telemetry_storage, storageText);
            views.setTextViewText(R.id.telemetry_uptime, uptimeText);
            views.setProgressBar(R.id.telemetry_ram_bar, 100, usedPct, false);
            views.setOnClickPendingIntent(R.id.telemetry_root, refreshPi);
            manager.updateAppWidget(appWidgetId, views);
        }
    }
}
