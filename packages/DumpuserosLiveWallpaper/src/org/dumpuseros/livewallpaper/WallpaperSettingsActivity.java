package org.dumpuseros.livewallpaper;

import android.app.Activity;
import android.app.WallpaperManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Preset selector & one-tap live wallpaper applier for Dumpuseros. */
public class WallpaperSettingsActivity extends Activity {

    private LinearLayout presetList;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_wallpaper_settings);

        presetList = findViewById(R.id.preset_list);
        Button applyBtn = findViewById(R.id.btn_apply_wallpaper);
        applyBtn.setOnClickListener(v -> launchLiveWallpaperPicker());

        renderPresets();
    }

    private void renderPresets() {
        presetList.removeAllViews();
        PresetTheme current = PresetTheme.getSelected(this);
        float density = getResources().getDisplayMetrics().density;
        int pad = Math.round(16 * density);
        int gap = Math.round(12 * density);

        for (PresetTheme theme : PresetTheme.values()) {
            boolean selected = theme == current;

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(selected ? R.drawable.btn_bg : R.drawable.card_bg);
            card.setPadding(pad, pad, pad, pad);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = gap;
            card.setLayoutParams(lp);

            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);

            View swatch = new View(this);
            int swatchPx = Math.round(12 * density);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(swatchPx, swatchPx);
            slp.rightMargin = Math.round(10 * density);
            swatch.setBackgroundColor(theme.primaryAccent);
            head.addView(swatch, slp);

            TextView title = new TextView(this);
            title.setText(theme.title);
            title.setTextColor(0xFFF1F5F9);
            title.setTextSize(16f);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            head.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            if (selected) {
                TextView activeTag = new TextView(this);
                activeTag.setText("ACTIVE");
                activeTag.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                activeTag.setTextColor(theme.secondaryAccent);
                activeTag.setTextSize(11f);
                head.addView(activeTag);
            }

            TextView sub = new TextView(this);
            sub.setText(theme.subtitle);
            sub.setTextColor(0xFF94A3B8);
            sub.setTextSize(13f);
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            subLp.topMargin = Math.round(6 * density);

            card.addView(head);
            card.addView(sub, subLp);
            card.setOnClickListener(v -> {
                PresetTheme.setSelected(this, theme);
                renderPresets();
            });
            presetList.addView(card);
        }
    }

    private void launchLiveWallpaperPicker() {
        Intent intent = new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER);
        intent.putExtra(
                WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                new ComponentName(this, DumpuserosWallpaperService.class));
        try {
            startActivity(intent);
        } catch (Exception e) {
            try {
                startActivity(new Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER));
            } catch (Exception ignored) {
                Toast.makeText(this, "Open Wallpapers -> Live Wallpapers to apply.", Toast.LENGTH_LONG).show();
            }
        }
    }
}
