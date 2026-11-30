package org.dumpuseros.widgets;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.widget.RemoteViews;

/** Monochrome battery & charging pill widget that refreshes on tap or power events. */
public class BatteryPillWidgetProvider extends AppWidgetProvider {

    private static final String ACTION_REFRESH = "org.dumpuseros.widgets.ACTION_REFRESH_BATTERY";

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        String action = intent.getAction();
        if (Intent.ACTION_POWER_CONNECTED.equals(action)
                || Intent.ACTION_POWER_DISCONNECTED.equals(action)
                || ACTION_REFRESH.equals(action)) {
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            ComponentName thisWidget = new ComponentName(context, BatteryPillWidgetProvider.class);
            int[] ids = manager.getAppWidgetIds(thisWidget);
            onUpdate(context, manager, ids);
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        Intent batteryStatus = context.registerReceiver(
                null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));

        int level = -1;
        boolean charging = false;
        if (batteryStatus != null) {
            int rawLevel = batteryStatus.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = batteryStatus.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            if (rawLevel >= 0 && scale > 0) {
                level = (rawLevel * 100) / scale;
            }
            int status = batteryStatus.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                    || status == BatteryManager.BATTERY_STATUS_FULL;
        }

        String pctText = level >= 0 ? (level + "%") : "--%";
        String stateText = charging ? context.getString(R.string.state_charging)
                : context.getString(R.string.state_ready);

        Intent refreshIntent = new Intent(context, BatteryPillWidgetProvider.class);
        refreshIntent.setAction(ACTION_REFRESH);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context, 0, refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        for (int appWidgetId : appWidgetIds) {
            RemoteViews views = new RemoteViews(
                    context.getPackageName(), R.layout.widget_battery_pill);
            views.setTextViewText(R.id.battery_percent, pctText);
            views.setTextViewText(R.id.battery_state, stateText);
            views.setOnClickPendingIntent(R.id.battery_root, pendingIntent);
            manager.updateAppWidget(appWidgetId, views);
        }
    }
}
