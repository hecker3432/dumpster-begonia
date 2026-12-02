package org.dumpuseros.widgets;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.widget.RemoteViews;
import java.util.Locale;

/** Monochrome battery, level bar & thermal widget refreshing on tap or power events. */
public class BatteryPillWidgetProvider extends AppWidgetProvider {

    private static final String ACTION_REFRESH = "org.dumpuseros.widgets.ACTION_REFRESH_BATTERY";

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        String action = intent.getAction();
        if (Intent.ACTION_POWER_CONNECTED.equals(action)
                || Intent.ACTION_POWER_DISCONNECTED.equals(action)
                || ACTION_REFRESH.equals(action)) {
            WidgetUtils.triggerUpdate(context, this);
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        Intent batteryStatus = context.registerReceiver(
                null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));

        int level = -1;
        int tempTenths = -1;
        boolean charging = false;
        if (batteryStatus != null) {
            int rawLevel = batteryStatus.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = batteryStatus.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            if (rawLevel >= 0 && scale > 0) {
                level = Math.max(0, Math.min(100, (rawLevel * 100) / scale));
            }
            tempTenths = batteryStatus.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
            int status = batteryStatus.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                    || status == BatteryManager.BATTERY_STATUS_FULL;
        }

        String pctText = level >= 0 ? (level + "%") : "--%";
        String tempText = tempTenths > 0
                ? String.format(Locale.US, "%.1f°C", tempTenths / 10.0f)
                : "--°C";
        String stateText = charging
                ? context.getString(R.string.state_charging)
                : context.getString(R.string.state_ready);
        int progress = level >= 0 ? level : 0;

        PendingIntent refreshPi = WidgetUtils.broadcastPendingIntent(
                context, BatteryPillWidgetProvider.class, ACTION_REFRESH, 102);

        for (int appWidgetId : appWidgetIds) {
            RemoteViews views = new RemoteViews(
                    context.getPackageName(), R.layout.widget_battery_pill);
            views.setTextViewText(R.id.battery_percent, pctText);
            views.setTextViewText(R.id.battery_temp, tempText);
            views.setTextViewText(R.id.battery_state, stateText);
            views.setProgressBar(R.id.battery_bar, 100, progress, false);
            views.setOnClickPendingIntent(R.id.battery_root, refreshPi);
            manager.updateAppWidget(appWidgetId, views);
        }
    }
}
