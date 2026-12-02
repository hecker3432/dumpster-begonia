package org.dumpuseros.widgets;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Minimal monochrome widget catalog letting users pin Dumpuseros widgets in one tap. */
public class MainActivity extends Activity {

    private static final class WidgetSpec {
        final Class<? extends AppWidgetProvider> provider;
        final int titleRes;
        final int descRes;
        final String sizeLabel;

        WidgetSpec(Class<? extends AppWidgetProvider> provider, int titleRes, int descRes, String sizeLabel) {
            this.provider = provider;
            this.titleRes = titleRes;
            this.descRes = descRes;
            this.sizeLabel = sizeLabel;
        }
    }

    private static final WidgetSpec[] WIDGETS = {
            new WidgetSpec(DotClockWidgetProvider.class, R.string.widget_clock_name, R.string.widget_clock_desc, "4x2"),
            new WidgetSpec(BatteryPillWidgetProvider.class, R.string.widget_battery_name, R.string.widget_battery_desc, "2x2"),
            new WidgetSpec(TelemetryWidgetProvider.class, R.string.widget_telemetry_name, R.string.widget_telemetry_desc, "4x2"),
            new WidgetSpec(QuickControlsWidgetProvider.class, R.string.widget_controls_name, R.string.widget_controls_desc, "4x1"),
            new WidgetSpec(DumpsterMoodWidgetProvider.class, R.string.widget_mood_name, R.string.widget_mood_desc, "2x2"),
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        LinearLayout container = findViewById(R.id.catalog_container);
        float density = getResources().getDisplayMetrics().density;
        int pad = Math.round(16 * density);
        int gap = Math.round(12 * density);

        for (WidgetSpec spec : WIDGETS) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.widget_bg);
            card.setPadding(pad, pad, pad, pad);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = gap;
            card.setLayoutParams(lp);

            LinearLayout header = new LinearLayout(this);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);

            TextView title = new TextView(this);
            title.setText(spec.titleRes);
            title.setTextColor(0xFFF5F5F5);
            title.setTextSize(16f);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            header.addView(title, tlp);

            TextView badge = new TextView(this);
            badge.setText(spec.sizeLabel);
            badge.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            badge.setTextColor(0xFFD71920);
            badge.setTextSize(12f);
            header.addView(badge);

            TextView desc = new TextView(this);
            desc.setText(spec.descRes);
            desc.setTextColor(0xFFA1A1AA);
            desc.setTextSize(13f);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            dlp.topMargin = Math.round(6 * density);
            dlp.bottomMargin = Math.round(12 * density);

            Button pinBtn = new Button(this);
            pinBtn.setText("PIN TO HOMESCREEN");
            pinBtn.setAllCaps(true);
            pinBtn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            pinBtn.setTextSize(12f);
            pinBtn.setTextColor(0xFFF5F5F5);
            pinBtn.setBackgroundResource(R.drawable.pill_button_bg);
            pinBtn.setOnClickListener(v -> pinWidget(spec));

            card.addView(header);
            card.addView(desc, dlp);
            card.addView(pinBtn);
            container.addView(card);
        }
    }

    private void pinWidget(WidgetSpec spec) {
        AppWidgetManager awm = AppWidgetManager.getInstance(this);
        if (!awm.isRequestPinAppWidgetSupported()) {
            Toast.makeText(this, "Long-press homescreen -> Widgets to add " + getString(spec.titleRes), Toast.LENGTH_LONG).show();
            return;
        }
        ComponentName provider = new ComponentName(this, spec.provider);
        awm.requestPinAppWidget(provider, null, null);
    }
}
