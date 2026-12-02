package org.dumpuseros.launcher;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.util.HashSet;

/** Customization settings for Dumpuseros Home (Axion-style options). */
public class LauncherSettingsActivity extends Activity {

    private LinearLayout container;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_launcher_settings);
        container = findViewById(R.id.settings_container);
        renderOptions();
    }

    private void renderOptions() {
        while (container.getChildCount() > 2) {
            container.removeViewAt(2);
        }

        addToggleCard(
                "Smart Drawer Folders",
                "Auto-group apps into categorized Axion-style folders in the drawer.",
                LauncherPrefs.isSmartFolders(this),
                val -> LauncherPrefs.setSmartFolders(this, val));

        addToggleCard(
                "Monochrome Icons",
                "Apply Nothing/Axion high-contrast monochrome tint to all app icons.",
                LauncherPrefs.isMonochromeIcons(this),
                val -> LauncherPrefs.setMonochromeIcons(this, val));

        addToggleCard(
                "Show Icon Labels",
                "Display app names underneath pinned home icons.",
                LauncherPrefs.isShowLabels(this),
                val -> LauncherPrefs.setShowLabels(this, val));

        int cols = LauncherPrefs.getGridColumns(this);
        addActionCard(
                "Grid Columns: " + cols + " across",
                "Switch between spacious 4-column and compact 5-column grids.",
                "SWITCH TO " + (cols == 5 ? "4" : "5") + " COLUMNS",
                () -> {
                    LauncherPrefs.setGridColumns(this, cols == 5 ? 4 : 5);
                    renderOptions();
                });

        int hiddenCount = LauncherPrefs.getHidden(this).size();
        addActionCard(
                "Hidden Apps (" + hiddenCount + ")",
                "Long-press any app in the drawer to hide it, or reset hidden apps here.",
                "UNHIDE ALL",
                () -> {
                    LauncherPrefs.setHidden(this, new HashSet<>());
                    Toast.makeText(this, "All apps unhidden", Toast.LENGTH_SHORT).show();
                    renderOptions();
                });

        addActionCard(
                "Set as Default Home App",
                "Choose Dumpuseros Home as your system default launcher.",
                "OPEN HOME SETTINGS",
                () -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
                    } catch (Exception e) {
                        Toast.makeText(this, "Open Settings -> Apps -> Default apps -> Home app", Toast.LENGTH_LONG).show();
                    }
                });
    }

    private interface BoolCallback {
        void onChanged(boolean value);
    }

    private void addToggleCard(String title, String sub, boolean checked, BoolCallback cb) {
        LinearLayout card = buildCard();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.addView(makeTitle(title));
        textCol.addView(makeSub(sub));

        Switch sw = new Switch(this);
        sw.setChecked(checked);
        sw.setOnCheckedChangeListener((btn, isChecked) -> cb.onChanged(isChecked));

        row.addView(textCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(sw);
        card.addView(row);
        container.addView(card);
    }

    private void addActionCard(String title, String sub, String btnLabel, Runnable action) {
        LinearLayout card = buildCard();
        card.addView(makeTitle(title));
        card.addView(makeSub(sub));

        float d = getResources().getDisplayMetrics().density;
        Button btn = new Button(this);
        btn.setText(btnLabel);
        btn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        btn.setTextSize(11f);
        btn.setTextColor(0xFFF1F5F9);
        btn.setBackgroundResource(R.drawable.chip_idle_bg);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Math.round(10 * d);
        btn.setOnClickListener(v -> action.run());

        card.addView(btn, blp);
        container.addView(card);
    }

    private LinearLayout buildCard() {
        float d = getResources().getDisplayMetrics().density;
        int pad = Math.round(16 * d);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.folder_card_bg);
        card.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Math.round(12 * d);
        card.setLayoutParams(lp);
        return card;
    }

    private TextView makeTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(0xFFF1F5F9);
        tv.setTextSize(15f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    private TextView makeSub(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(0xFF94A3B8);
        tv.setTextSize(12.5f);
        return tv;
    }
}
