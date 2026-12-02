package org.dumpuseros.widgets;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.provider.Settings;
import android.widget.RemoteViews;

/** One-tap Torch toggle plus Wi-Fi, Display, and Settings shortcuts. */
public class QuickControlsWidgetProvider extends AppWidgetProvider {

    private static final String ACTION_TOGGLE_TORCH = "org.dumpuseros.widgets.ACTION_TOGGLE_TORCH";
    private static final String PREFS_NAME = "dumpuseros_widget_prefs";
    private static final String KEY_TORCH_ON = "torch_on";

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (ACTION_TOGGLE_TORCH.equals(intent.getAction())) {
            toggleTorch(context);
            WidgetUtils.triggerUpdate(context, this);
        }
    }

    private static void toggleTorch(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        boolean nextState = !prefs.getBoolean(KEY_TORCH_ON, false);
        CameraManager cm = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
        if (cm == null) return;

        try {
            String targetId = findFlashCameraId(cm);
            if (targetId != null) {
                cm.setTorchMode(targetId, nextState);
                prefs.edit().putBoolean(KEY_TORCH_ON, nextState).apply();
            }
        } catch (Exception ignored) {
            // Reset persisted torch state if camera is held by another app
            prefs.edit().putBoolean(KEY_TORCH_ON, false).apply();
        }
    }

    private static String findFlashCameraId(CameraManager cm) throws Exception {
        for (String id : cm.getCameraIdList()) {
            CameraCharacteristics chars = cm.getCameraCharacteristics(id);
            Boolean hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
            Integer facing = chars.get(CameraCharacteristics.LENS_FACING);
            if (Boolean.TRUE.equals(hasFlash)
                    && facing != null
                    && facing == CameraCharacteristics.LENS_FACING_BACK) {
                return id;
            }
        }
        return null;
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        boolean torchOn = prefs.getBoolean(KEY_TORCH_ON, false);

        PendingIntent torchPi = WidgetUtils.broadcastPendingIntent(
                context, QuickControlsWidgetProvider.class, ACTION_TOGGLE_TORCH, 104);
        PendingIntent wifiPi = WidgetUtils.activityPendingIntent(
                context, new Intent(Settings.ACTION_WIFI_SETTINGS), 105);
        PendingIntent displayPi = WidgetUtils.activityPendingIntent(
                context, new Intent(Settings.ACTION_DISPLAY_SETTINGS), 106);
        PendingIntent settingsPi = WidgetUtils.activityPendingIntent(
                context, new Intent(Settings.ACTION_SETTINGS), 107);

        for (int appWidgetId : appWidgetIds) {
            RemoteViews views = new RemoteViews(
                    context.getPackageName(), R.layout.widget_quick_controls);
            views.setTextViewText(
                    R.id.btn_torch,
                    context.getString(torchOn ? R.string.torch_on : R.string.torch_off));
            views.setInt(
                    R.id.btn_torch,
                    "setBackgroundResource",
                    torchOn ? R.drawable.pill_button_active_bg : R.drawable.pill_button_bg);

            views.setOnClickPendingIntent(R.id.btn_torch, torchPi);
            views.setOnClickPendingIntent(R.id.btn_wifi, wifiPi);
            views.setOnClickPendingIntent(R.id.btn_display, displayPi);
            views.setOnClickPendingIntent(R.id.btn_settings, settingsPi);
            manager.updateAppWidget(appWidgetId, views);
        }
    }
}
