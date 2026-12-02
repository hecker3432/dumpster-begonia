package org.dumpuseros.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.lang.reflect.Method;
import java.text.Collator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Axion & Nothing inspired standalone launcher for Dumpuseros. */
public class HomeActivity extends Activity {

    private static final int APPWIDGET_HOST_ID = 1024;
    private static final int REQ_PICK_WIDGET = 2001;
    private static final int REQ_CONFIGURE_WIDGET = 2002;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Map<String, AppEntry> appIndex = new HashMap<>();
    private final List<AppEntry> allApps = new ArrayList<>();

    private LauncherApps launcherApps;
    private AppWidgetManager appWidgetManager;
    private AppWidgetHost appWidgetHost;

    private View workspaceLayer;
    private LinearLayout widgetsContainer;
    private GridLayout pinnedGrid;
    private LinearLayout dockBar;
    private View drawerOverlay;
    private EditText drawerSearch;
    private LinearLayout drawerContent;
    private TextView chipSmart;
    private TextView chipAll;
    private View folderModal;
    private TextView folderModalTitle;
    private GridLayout folderModalGrid;

    private ColorMatrixColorFilter monoFilter;
    private boolean smartMode = true;
    private String searchQuery = "";
    private GestureDetector gestureDetector;

    private final BroadcastReceiver pkgReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            reloadAppsAsync();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setDecorFitsSystemWindows(false);
        setContentView(R.layout.activity_home);

        launcherApps = (LauncherApps) getSystemService(Context.LAUNCHER_APPS_SERVICE);
        appWidgetManager = AppWidgetManager.getInstance(this);
        appWidgetHost = new AppWidgetHost(this, APPWIDGET_HOST_ID);

        ColorMatrix cm = new ColorMatrix();
        cm.setSaturation(0f);
        monoFilter = new ColorMatrixColorFilter(cm);

        bindViews();
        setupGestures();
        registerPackageListener();

        smartMode = LauncherPrefs.isSmartFolders(this);
        updateModeChips();
        reloadAppsAsync();
        renderWidgets();
    }

    @Override
    protected void onStart() {
        super.onStart();
        try {
            appWidgetHost.startListening();
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        smartMode = LauncherPrefs.isSmartFolders(this);
        updateModeChips();
        renderWorkspaceApps();
        renderDrawerContent();
    }

    @Override
    protected void onStop() {
        super.onStop();
        try {
            appWidgetHost.stopListening();
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onDestroy() {
        try {
            unregisterReceiver(pkgReceiver);
        } catch (Exception ignored) {
        }
        executor.shutdownNow();
        super.onDestroy();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        closeFolderModal();
        closeDrawer();
    }

    @Override
    public void onBackPressed() {
        if (folderModal.getVisibility() == View.VISIBLE) {
            closeFolderModal();
        } else if (drawerOverlay.getVisibility() == View.VISIBLE) {
            closeDrawer();
        }
        // Pressing Back on Home screen stays on Home.
    }

    private void bindViews() {
        workspaceLayer = findViewById(R.id.workspace_layer);
        widgetsContainer = findViewById(R.id.widgets_container);
        pinnedGrid = findViewById(R.id.pinned_grid);
        dockBar = findViewById(R.id.dock_bar);
        drawerOverlay = findViewById(R.id.drawer_overlay);
        drawerSearch = findViewById(R.id.drawer_search);
        drawerContent = findViewById(R.id.drawer_content);
        chipSmart = findViewById(R.id.chip_smart);
        chipAll = findViewById(R.id.chip_all);
        folderModal = findViewById(R.id.folder_modal);
        folderModalTitle = findViewById(R.id.folder_modal_title);
        folderModalGrid = findViewById(R.id.folder_modal_grid);

        findViewById(R.id.btn_add_widget).setOnClickListener(v -> launchWidgetPicker());
        findViewById(R.id.btn_home_settings).setOnClickListener(v -> showHomeMenu());
        findViewById(R.id.drawer_trigger_bar).setOnClickListener(v -> openDrawer(true));
        findViewById(R.id.btn_close_drawer).setOnClickListener(v -> closeDrawer());
        findViewById(R.id.folder_modal_close).setOnClickListener(v -> closeFolderModal());
        folderModal.setOnClickListener(v -> closeFolderModal());

        chipSmart.setOnClickListener(v -> {
            smartMode = true;
            updateModeChips();
            renderDrawerContent();
        });
        chipAll.setOnClickListener(v -> {
            smartMode = false;
            updateModeChips();
            renderDrawerContent();
        });

        drawerSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {}

            @Override
            public void onTextChanged(CharSequence s, int st, int b, int c) {
                searchQuery = s == null ? "" : s.toString().trim().toLowerCase(Locale.US);
                renderDrawerContent();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
    }

    private void setupGestures() {
        gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (e1 == null || e2 == null || drawerOverlay.getVisibility() == View.VISIBLE) {
                    return false;
                }
                float dy = e2.getY() - e1.getY();
                float dx = Math.abs(e2.getX() - e1.getX());
                if (Math.abs(dy) > dp(48) && Math.abs(dy) > dx * 1.2f) {
                    if (dy < 0) {
                        openDrawer(false);
                        return true;
                    } else {
                        expandNotifications();
                        return true;
                    }
                }
                return false;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                if (drawerOverlay.getVisibility() != View.VISIBLE) {
                    showHomeMenu();
                }
            }
        });

        View.OnTouchListener swipeForwarder = (v, ev) -> {
            gestureDetector.onTouchEvent(ev);
            return false;
        };
        workspaceLayer.setOnTouchListener(swipeForwarder);
        findViewById(R.id.workspace_scroll).setOnTouchListener(swipeForwarder);
    }

    private void registerPackageListener() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
        filter.addDataScheme("package");
        registerReceiver(pkgReceiver, filter);
    }

    private void reloadAppsAsync() {
        executor.execute(() -> {
            List<LauncherActivityInfo> list = launcherApps.getActivityList(null, Process.myUserHandle());
            List<AppEntry> loaded = new ArrayList<>(list.size());
            Map<String, AppEntry> idx = new HashMap<>(list.size());

            for (LauncherActivityInfo info : list) {
                if (getPackageName().equals(info.getComponentName().getPackageName())) {
                    continue;
                }
                ApplicationInfo appInfo = info.getApplicationInfo();
                String pkg = info.getComponentName().getPackageName();
                boolean isSys = appInfo != null && (appInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                String cat = AppCategorizer.categorize(appInfo, pkg);
                AppEntry entry = new AppEntry(
                        info.getComponentName(),
                        info.getLabel().toString(),
                        cat,
                        info.getIcon(0),
                        isSys);
                loaded.add(entry);
                idx.put(entry.componentKey, entry);
            }

            Collator collator = Collator.getInstance();
            loaded.sort((a, b) -> collator.compare(a.label, b.label));

            mainHandler.post(() -> {
                allApps.clear();
                allApps.addAll(loaded);
                appIndex.clear();
                appIndex.putAll(idx);
                ensureDefaultDock();
                renderWorkspaceApps();
                renderDrawerContent();
            });
        });
    }

    private void ensureDefaultDock() {
        if (LauncherPrefs.isDockInitialized(this) || allApps.isEmpty()) return;
        String[] preferredHints = {"dialer", "phone", "messaging", "messages", "chrome", "browser", "camera", "settings"};
        List<String> defaults = new ArrayList<>();
        for (String hint : preferredHints) {
            if (defaults.size() >= 4) break;
            for (AppEntry app : allApps) {
                String low = app.packageName.toLowerCase(Locale.US);
                if (low.contains(hint) && !defaults.contains(app.componentKey)) {
                    defaults.add(app.componentKey);
                    break;
                }
            }
        }
        for (AppEntry app : allApps) {
            if (defaults.size() >= 4) break;
            if (!defaults.contains(app.componentKey)) defaults.add(app.componentKey);
        }
        LauncherPrefs.setDock(this, defaults);
        LauncherPrefs.setDockInitialized(this);
    }

    private void renderWorkspaceApps() {
        // Render Bottom Dock
        dockBar.removeAllViews();
        List<String> dockKeys = LauncherPrefs.getDock(this);
        for (String key : dockKeys) {
            AppEntry app = appIndex.get(key);
            if (app == null) continue;
            View item = buildAppTile(app, false, 44);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            dockBar.addView(item, lp);
        }
        if (dockBar.getChildCount() == 0) {
            TextView hint = new TextView(this);
            hint.setText("Long-press apps in drawer to pin to dock");
            hint.setTextColor(0xFF94A3B8);
            hint.setTextSize(12f);
            dockBar.addView(hint);
        }

        // Render Pinned Home Apps
        int cols = LauncherPrefs.getGridColumns(this);
        boolean showLabels = LauncherPrefs.isShowLabels(this);
        pinnedGrid.removeAllViews();
        pinnedGrid.setColumnCount(cols);
        for (String key : LauncherPrefs.getPinned(this)) {
            AppEntry app = appIndex.get(key);
            if (app == null) continue;
            View item = buildAppTile(app, showLabels, 48);
            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = 0;
            glp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            glp.bottomMargin = dp(10);
            pinnedGrid.addView(item, glp);
        }
    }

    private void renderDrawerContent() {
        drawerContent.removeAllViews();
        Set<String> hidden = LauncherPrefs.getHidden(this);
        List<AppEntry> visible = new ArrayList<>();
        for (AppEntry app : allApps) {
            if (hidden.contains(app.componentKey)) continue;
            if (!searchQuery.isEmpty() && !app.label.toLowerCase(Locale.US).contains(searchQuery)) {
                continue;
            }
            visible.add(app);
        }

        if (visible.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No matching apps");
            empty.setTextColor(0xFF94A3B8);
            empty.setPadding(0, dp(24), 0, 0);
            drawerContent.addView(empty);
            return;
        }

        if (smartMode && searchQuery.isEmpty()) {
            renderSmartFolders(visible);
        } else {
            GridLayout grid = new GridLayout(this);
            grid.setColumnCount(LauncherPrefs.getGridColumns(this));
            for (AppEntry app : visible) {
                View tile = buildAppTile(app, true, 46);
                GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
                lp.width = 0;
                lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
                lp.bottomMargin = dp(14);
                grid.addView(tile, lp);
            }
            drawerContent.addView(grid);
        }
    }

    private void renderSmartFolders(List<AppEntry> visible) {
        Map<String, List<AppEntry>> grouped = new LinkedHashMap<>();
        for (String folder : AppCategorizer.FOLDER_ORDER) {
            grouped.put(folder, new ArrayList<>());
        }
        for (AppEntry app : visible) {
            List<AppEntry> bucket = grouped.get(app.category);
            if (bucket == null) bucket = grouped.get("System & Tools");
            bucket.add(app);
        }

        GridLayout folderGrid = new GridLayout(this);
        folderGrid.setColumnCount(2);

        for (Map.Entry<String, List<AppEntry>> entry : grouped.entrySet()) {
            List<AppEntry> apps = entry.getValue();
            if (apps.isEmpty()) continue;

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.folder_card_bg);
            int pad = dp(14);
            card.setPadding(pad, pad, pad, pad);

            LinearLayout header = new LinearLayout(this);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);

            TextView title = new TextView(this);
            title.setText(entry.getKey());
            title.setTextColor(0xFFF1F5F9);
            title.setTextSize(13.5f);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            header.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView count = new TextView(this);
            count.setText(String.valueOf(apps.size()));
            count.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            count.setTextColor(0xFF38BDF8);
            count.setTextSize(11f);
            header.addView(count);

            GridLayout preview = new GridLayout(this);
            preview.setColumnCount(3);
            int previewCount = Math.min(6, apps.size());
            for (int i = 0; i < previewCount; i++) {
                ImageView iv = new ImageView(this);
                iv.setImageDrawable(apps.get(i).icon);
                applyIconStyle(iv);
                GridLayout.LayoutParams ilp = new GridLayout.LayoutParams();
                ilp.width = dp(34);
                ilp.height = dp(34);
                ilp.setMargins(dp(4), dp(8), dp(4), dp(2));
                preview.addView(iv, ilp);
            }

            card.addView(header);
            card.addView(preview);
            card.setOnClickListener(v -> openFolderModal(entry.getKey(), apps));

            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = 0;
            glp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            glp.setMargins(dp(4), dp(4), dp(4), dp(8));
            folderGrid.addView(card, glp);
        }

        drawerContent.addView(folderGrid);
    }

    private View buildAppTile(AppEntry app, boolean showLabel, int iconSizeDp) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(4), dp(4), dp(4), dp(4));

        ImageView iconView = new ImageView(this);
        iconView.setImageDrawable(app.icon);
        applyIconStyle(iconView);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(iconSizeDp), dp(iconSizeDp));
        box.addView(iconView, ilp);

        if (showLabel) {
            TextView tv = new TextView(this);
            tv.setText(app.label);
            tv.setTextColor(0xFFF1F5F9);
            tv.setTextSize(11.5f);
            tv.setGravity(Gravity.CENTER);
            tv.setMaxLines(1);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            tv.setShadowLayer(4f, 0f, 1f, 0xCC000000);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            tlp.topMargin = dp(4);
            box.addView(tv, tlp);
        }

        box.setOnClickListener(v -> launchApp(app));
        box.setOnLongClickListener(v -> {
            showAppActionsDialog(app);
            return true;
        });
        return box;
    }

    private void applyIconStyle(ImageView iv) {
        iv.setColorFilter(LauncherPrefs.isMonochromeIcons(this) ? monoFilter : null);
    }

    private void launchApp(AppEntry app) {
        try {
            launcherApps.startMainActivity(app.componentName, Process.myUserHandle(), null, null);
            closeFolderModal();
            closeDrawer();
        } catch (Exception e) {
            Toast.makeText(this, "Unable to open " + app.label, Toast.LENGTH_SHORT).show();
        }
    }

    private void showAppActionsDialog(AppEntry app) {
        List<String> dock = LauncherPrefs.getDock(this);
        List<String> pinned = LauncherPrefs.getPinned(this);
        boolean inDock = dock.contains(app.componentKey);
        boolean inHome = pinned.contains(app.componentKey);

        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();

        labels.add(inHome ? "Remove from Home" : "Pin to Home");
        actions.add(() -> {
            if (inHome) {
                pinned.remove(app.componentKey);
            } else {
                pinned.add(app.componentKey);
            }
            LauncherPrefs.setPinned(this, pinned);
            renderWorkspaceApps();
        });

        labels.add(inDock ? "Remove from Dock" : "Pin to Dock (max 5)");
        actions.add(() -> {
            if (inDock) {
                dock.remove(app.componentKey);
            } else {
                if (dock.size() >= 5) dock.remove(0);
                dock.add(app.componentKey);
            }
            LauncherPrefs.setDock(this, dock);
            renderWorkspaceApps();
        });

        labels.add("Hide App");
        actions.add(() -> {
            Set<String> hidden = LauncherPrefs.getHidden(this);
            hidden.add(app.componentKey);
            LauncherPrefs.setHidden(this, hidden);
            renderDrawerContent();
        });

        labels.add("App Info");
        actions.add(() -> {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            i.setData(Uri.parse("package:" + app.packageName));
            startActivity(i);
        });

        if (!app.isSystemApp) {
            labels.add("Uninstall");
            actions.add(() -> {
                Intent i = new Intent(Intent.ACTION_DELETE);
                i.setData(Uri.parse("package:" + app.packageName));
                startActivity(i);
            });
        }

        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(app.label)
                .setItems(labels.toArray(new String[0]), (d, which) -> actions.get(which).run())
                .show();
    }

    private void showHomeMenu() {
        String[] items = {"Add Widget", "Change Wallpaper", "Home Settings", "Open App Drawer"};
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Dumpuseros Home")
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0:
                            launchWidgetPicker();
                            break;
                        case 1:
                            startActivity(Intent.createChooser(
                                    new Intent(Intent.ACTION_SET_WALLPAPER), "Choose Wallpaper"));
                            break;
                        case 2:
                            startActivity(new Intent(this, LauncherSettingsActivity.class));
                            break;
                        case 3:
                            openDrawer(false);
                            break;
                    }
                })
                .show();
    }

    private void openDrawer(boolean focusSearch) {
        drawerOverlay.setVisibility(View.VISIBLE);
        if (focusSearch) {
            drawerSearch.requestFocus();
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(drawerSearch, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    private void closeDrawer() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(drawerSearch.getWindowToken(), 0);
        if (!searchQuery.isEmpty()) {
            drawerSearch.setText("");
            searchQuery = "";
            renderDrawerContent();
        }
        drawerOverlay.setVisibility(View.GONE);
    }

    private void openFolderModal(String title, List<AppEntry> apps) {
        folderModalTitle.setText(title);
        folderModalGrid.removeAllViews();
        folderModalGrid.setColumnCount(4);
        for (AppEntry app : apps) {
            View tile = buildAppTile(app, true, 44);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = 0;
            lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            lp.bottomMargin = dp(10);
            folderModalGrid.addView(tile, lp);
        }
        folderModal.setVisibility(View.VISIBLE);
    }

    private void closeFolderModal() {
        folderModal.setVisibility(View.GONE);
    }

    private void updateModeChips() {
        chipSmart.setBackgroundResource(smartMode ? R.drawable.chip_active_bg : R.drawable.chip_idle_bg);
        chipSmart.setTextColor(smartMode ? 0xFFF1F5F9 : 0xFF94A3B8);
        chipAll.setBackgroundResource(!smartMode ? R.drawable.chip_active_bg : R.drawable.chip_idle_bg);
        chipAll.setTextColor(!smartMode ? 0xFFF1F5F9 : 0xFF94A3B8);
    }

    private void launchWidgetPicker() {
        int appWidgetId = appWidgetHost.allocateAppWidgetId();
        Intent pickIntent = new Intent(AppWidgetManager.ACTION_APPWIDGET_PICK);
        pickIntent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
        try {
            startActivityForResult(pickIntent, REQ_PICK_WIDGET);
        } catch (Exception e) {
            appWidgetHost.deleteAppWidgetId(appWidgetId);
            Toast.makeText(this, "Widget picker unavailable on this system", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_WIDGET) {
            int id = data != null ? data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1) : -1;
            if (resultCode == RESULT_OK && id != -1) {
                AppWidgetProviderInfo info = appWidgetManager.getAppWidgetInfo(id);
                if (info != null && info.configure != null) {
                    Intent cfg = new Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE);
                    cfg.setComponent(info.configure);
                    cfg.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
                    startActivityForResult(cfg, REQ_CONFIGURE_WIDGET);
                } else {
                    persistAndRenderWidget(id);
                }
            } else if (id != -1) {
                appWidgetHost.deleteAppWidgetId(id);
            }
        } else if (requestCode == REQ_CONFIGURE_WIDGET) {
            int id = data != null ? data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1) : -1;
            if (resultCode == RESULT_OK && id != -1) {
                persistAndRenderWidget(id);
            } else if (id != -1) {
                appWidgetHost.deleteAppWidgetId(id);
            }
        }
    }

    private void persistAndRenderWidget(int id) {
        List<Integer> ids = LauncherPrefs.getWidgetIds(this);
        if (!ids.contains(id)) {
            ids.add(id);
            LauncherPrefs.setWidgetIds(this, ids);
        }
        renderWidgets();
    }

    private void renderWidgets() {
        widgetsContainer.removeAllViews();
        List<Integer> ids = LauncherPrefs.getWidgetIds(this);
        for (int id : ids) {
            AppWidgetProviderInfo info = appWidgetManager.getAppWidgetInfo(id);
            if (info == null) continue;
            AppWidgetHostView hostView = appWidgetHost.createView(this, id, info);
            hostView.setAppWidget(id, info);

            FrameLayout wrapper = new FrameLayout(this);
            int minPx = Math.max(dp(96), Math.min(dp(240), dp(info.minHeight + 24)));
            LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, minPx);
            wlp.bottomMargin = dp(10);
            wrapper.addView(hostView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));

            wrapper.setOnLongClickListener(v -> {
                confirmRemoveWidget(id, info.loadLabel(getPackageManager()));
                return true;
            });
            widgetsContainer.addView(wrapper, wlp);
        }
    }

    private void confirmRemoveWidget(int id, String label) {
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(label)
                .setMessage("Remove this widget from Home?")
                .setPositiveButton("Remove", (d, w) -> {
                    List<Integer> ids = LauncherPrefs.getWidgetIds(this);
                    ids.remove(Integer.valueOf(id));
                    LauncherPrefs.setWidgetIds(this, ids);
                    appWidgetHost.deleteAppWidgetId(id);
                    renderWidgets();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void expandNotifications() {
        try {
            Object sb = getSystemService("statusbar");
            if (sb != null) {
                Method m = sb.getClass().getMethod("expandNotificationsPanel");
                m.invoke(sb);
            }
        } catch (Exception ignored) {
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
