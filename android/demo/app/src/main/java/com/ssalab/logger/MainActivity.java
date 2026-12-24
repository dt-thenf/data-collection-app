package com.ssalab.logger;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.DialogFragment;

import com.ssalab.logger.ble.BleManager;
import com.ssalab.logger.data.AppState;
import com.ssalab.logger.data.BackgroundChartManager;
import com.ssalab.logger.data.DeviceFeedback;
import com.ssalab.logger.data.SessionSaveManager;
import com.ssalab.logger.ui.overview.SessionSavedDialogFragment;
import com.ssalab.logger.databinding.ActivityMainBinding;
import com.ssalab.logger.ui.device.DeviceFragment;
import com.ssalab.logger.ui.device.ConnectionDialogFragment;
import com.ssalab.logger.ui.history.HistoryFragment;
import com.ssalab.logger.ui.overview.OverviewFragment;
import com.ssalab.logger.ui.report.ReportFragment;
import com.google.android.material.card.MaterialCardView;

public class MainActivity extends AppCompatActivity {
    private static final long NAV_ANIMATION_DURATION_MS = 180L;
    private static final float SELECTED_SCALE = 1.0f;
    private static final float NORMAL_SCALE = 1.0f;
    private boolean resumed;
    public boolean isCollectionWorkspace() { return getSharedPreferences("workspace", MODE_PRIVATE).getBoolean("collection", false); }
    private String modeText(String vi, String en) { return "en".equals(getSharedPreferences("language_ui", MODE_PRIVATE).getString("language", "vi")) ? en : vi; }
    public void chooseWorkspace() {
        if (isAppearanceChangeBusy() || com.ssalab.logger.data.MergedCollection.get(this).isBusy()) {
            android.widget.Toast.makeText(this, modeText("Dừng phiên trước khi đổi chế độ", "Stop the session before switching"), android.widget.Toast.LENGTH_SHORT).show(); return;
        }
        choosingWorkspace = true;
        binding.bottomNavCard.setVisibility(View.GONE);
        android.view.ViewGroup.MarginLayoutParams lp = (android.view.ViewGroup.MarginLayoutParams) binding.fragmentContainer.getLayoutParams();
        lp.bottomMargin = 0; binding.fragmentContainer.setLayoutParams(lp);
        show(new com.ssalab.logger.ui.WorkspaceFragment());
    }
    public void enterWorkspace(boolean collection) {
        getSharedPreferences("workspace", MODE_PRIVATE).edit().putBoolean("collection", collection).apply();
        choosingWorkspace = false;
        binding.bottomNavCard.setVisibility(View.VISIBLE);
        android.view.ViewGroup.MarginLayoutParams lp = (android.view.ViewGroup.MarginLayoutParams) binding.fragmentContainer.getLayoutParams();
        lp.bottomMargin = Math.round(dpToPx(84)); binding.fragmentContainer.setLayoutParams(lp);
        applyWorkspace();
        if (collection) openCollectionScreen(); else selectTab(R.id.navOverviewItem, new OverviewFragment());
    }
    private boolean choosingWorkspace;
    private ReportFragment workspaceData() {
        ReportFragment fragment = new ReportFragment(); Bundle args = new Bundle();
        args.putBoolean("collectionWorkspace", isCollectionWorkspace()); fragment.setArguments(args); return fragment;
    }
    private void applyWorkspace() {
        findViewById(R.id.navOverviewItem).setVisibility(isCollectionWorkspace() ? View.GONE : View.VISIBLE);
        findViewById(R.id.navCollectionItem).setVisibility(isCollectionWorkspace() ? View.VISIBLE : View.GONE);
        ((TextView)findViewById(R.id.navOverviewText)).setText(modeText("Nhận diện", "Recognition"));
    }
    private HistoryFragment workspaceHistory(String role) {
        HistoryFragment f = new HistoryFragment(); Bundle args = new Bundle();
        args.putBoolean("collectionWorkspace", isCollectionWorkspace()); args.putString("workspaceRole", role); f.setArguments(args); return f;
    }
    private final Runnable connectionNoticeDelivery = this::showConnectionNotice;
    private final Runnable sessionNoticeDelivery = this::showSessionNotice;

    private void requestSessionNotice() {
        themeHandler.removeCallbacks(sessionNoticeDelivery);
        themeHandler.post(sessionNoticeDelivery);
    }

    private void showSessionNotice() {
        if (!resumed || isFinishing() || isDestroyed() || getSupportFragmentManager().isStateSaved()) return;
        SessionSaveManager manager = SessionSaveManager.get(this);
        SessionSaveManager.Result result = manager.peek();
        if (result == null) return;
        if (result.success) {
            Fragment previous = getSupportFragmentManager().findFragmentByTag(SessionSavedDialogFragment.TAG);
            if (previous instanceof DialogFragment) ((DialogFragment) previous).dismissNow();
            SessionSavedDialogFragment.create(result.item).showNow(getSupportFragmentManager(), SessionSavedDialogFragment.TAG);
        } else {
            com.google.android.material.snackbar.Snackbar.make(binding.getRoot(),
                    com.ssalab.logger.ui.AppText.t("Chưa lưu được phiên. Hãy thử lại."), com.google.android.material.snackbar.Snackbar.LENGTH_INDEFINITE)
                    .setAction(com.ssalab.logger.ui.AppText.t("Thử lại"), v -> manager.save(result.item)).show();
        }
        manager.acknowledge(result.eventId);
    }

    private void requestConnectionNotice() {
        themeHandler.removeCallbacks(connectionNoticeDelivery);
        themeHandler.post(connectionNoticeDelivery);
    }

    private final android.os.Handler themeHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable applyThemeWhenIdle = new Runnable() {
        @Override public void run() {
            if (isFinishing() || isDestroyed()) return;
            int mode = com.ssalab.logger.ui.theme.ThemePreferences.getMode(MainActivity.this);
            if (AppCompatDelegate.getDefaultNightMode() == mode) return;
            if (isAppearanceChangeBusy()) {
                themeHandler.postDelayed(this, 1000);
            } else {
                AppCompatDelegate.setDefaultNightMode(mode);
            }
        }
    };

    private final Runnable applyLanguageWhenIdle = new Runnable() {
        @Override public void run() {
            if (isFinishing() || isDestroyed()) return;
            String language = getSharedPreferences("language_ui", MODE_PRIVATE).getString("language", "vi");
            if (language.equals(AppCompatDelegate.getApplicationLocales().toLanguageTags())) return;
            if (isAppearanceChangeBusy() || com.ssalab.logger.data.MergedCollection.get(MainActivity.this).isBusy()) {
                themeHandler.postDelayed(this, 1000);
            } else {
                AppCompatDelegate.setApplicationLocales(androidx.core.os.LocaleListCompat.forLanguageTags(language));
            }
        }
    };

    private boolean pendingLocaleRefresh;

    @Override public void onConfigurationChanged(@NonNull android.content.res.Configuration config) {
        super.onConfigurationChanged(config);
        if (binding == null) return;
        pendingLocaleRefresh = true;
        refreshLocalizedScreen();
    }

    private void refreshLocalizedScreen() {
        if (!pendingLocaleRefresh || binding == null || getSupportFragmentManager().isStateSaved()) return;
        pendingLocaleRefresh = false;
        // Keep the window and navigation visible; replace only the current screen in one frame.
        int[] ids = {R.id.navOverviewText, R.id.navCollectionText, R.id.navReportText,
                R.id.navHistoryText, R.id.navDeviceText};
        int[] labels = {R.string.ui_text_031, R.string.ui_text_032, R.string.ui_text_033,
                R.string.ui_text_034, R.string.ui_text_035};
        for (int i=0; i<ids.length; i++) ((TextView)findViewById(ids[i])).setText(labels[i]);
        Fragment old = getSupportFragmentManager().findFragmentById(R.id.fragmentContainer);
        if (old != null) {
            Fragment replacement = getSupportFragmentManager().getFragmentFactory()
                    .instantiate(getClassLoader(), old.getClass().getName());
            if (old.getArguments() != null) replacement.setArguments(new Bundle(old.getArguments()));
            replacement.setInitialSavedState(getSupportFragmentManager().saveFragmentInstanceState(old));
            getSupportFragmentManager().beginTransaction().setReorderingAllowed(true)
                    .replace(R.id.fragmentContainer, replacement).commitNow();
        }
        renderGlobalChartProgress();
        applyWorkspace();
    }

    public void requestLanguage(boolean english) {
        getSharedPreferences("language_ui", MODE_PRIVATE).edit().putString("language", english ? "en" : "vi").apply();
        themeHandler.removeCallbacks(applyLanguageWhenIdle);
        themeHandler.post(applyLanguageWhenIdle);
    }

    public boolean requestAppearance(int mode) {
        com.ssalab.logger.ui.theme.ThemePreferences.saveMode(this, mode);
        boolean deferred = isAppearanceChangeBusy() && AppCompatDelegate.getDefaultNightMode() != mode;
        themeHandler.removeCallbacks(applyThemeWhenIdle);
        themeHandler.post(applyThemeWhenIdle);
        return deferred;
    }

    private boolean isAppearanceChangeBusy() {
        AppState state = AppState.get();
        if (Boolean.TRUE.equals(state.recording().getValue()) ||
                Boolean.TRUE.equals(state.recognizing().getValue()) || state.isChartPreparing()) return true;
        for (Fragment fragment : getSupportFragmentManager().getFragments()) {
            if (fragment instanceof DeviceFragment && ((DeviceFragment)fragment).isFileOperationActive()) return true;
            if (fragment instanceof ReportFragment && ((ReportFragment)fragment).isFileOperationActive()) return true;
        }
        return false;
    }

    @Override protected void onPostResume() {
        super.onPostResume();
        resumed = true;
        refreshLocalizedScreen();
        requestSessionNotice();
        requestConnectionNotice();
        themeHandler.removeCallbacks(applyLanguageWhenIdle);
        themeHandler.post(applyLanguageWhenIdle);
        themeHandler.removeCallbacks(applyThemeWhenIdle);
        themeHandler.post(applyThemeWhenIdle);
    }

    @Override protected void onPause() {
        resumed = false;
        themeHandler.removeCallbacks(applyThemeWhenIdle);
        themeHandler.removeCallbacks(applyLanguageWhenIdle);
        super.onPause();
    }

    @Override protected void onDestroy() {
        themeHandler.removeCallbacksAndMessages(null);
        if (isFinishing()) DeviceFeedback.get(this).stop();
        super.onDestroy();
    }

    private ActivityMainBinding binding;
    private int selectedTab = R.id.navOverviewItem;
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        AppCompatDelegate.setDefaultNightMode(com.ssalab.logger.ui.theme.ThemePreferences.getMode(this));
        super.onCreate(savedInstanceState);

        String language = getSharedPreferences("language_ui", MODE_PRIVATE).getString("language", "vi");
        if (!language.equals(AppCompatDelegate.getApplicationLocales().toLanguageTags()))
            AppCompatDelegate.setApplicationLocales(androidx.core.os.LocaleListCompat.forLanguageTags(language));
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // Luôn chạy khi Activity còn sống, không phụ thuộc tab hiện tại.
        BackgroundChartManager.get(this).start();
        BackgroundChartManager.get(this).chartChoice().observe(this, file -> {
            if (file == null || file.isEmpty() || isFinishing()) return;
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.collection_chart_title)
                    .setMessage(getString(R.string.collection_chart_message, file))
                    .setPositiveButton(R.string.collection_chart_yes, (dialog, which) ->
                            BackgroundChartManager.get(this).answerChartChoice(file, true))
                    .setNegativeButton(R.string.collection_chart_no, (dialog, which) ->
                            BackgroundChartManager.get(this).answerChartChoice(file, false))
                    .setCancelable(false)
                    .show();
        });
        DeviceFeedback.get(this).start();

        // Tự kết nối lại đúng thiết bị BLE đã kết nối gần nhất.
        binding.getRoot().postDelayed(
                () -> BleManager.get(this)
                        .autoConnectSavedDevice(),
                700
        );

        selectedTab = savedInstanceState == null ? R.id.navOverviewItem : savedInstanceState.getInt("selectedTab", R.id.navOverviewItem);
        setupBottomNavigation();

        boolean hasWorkspace = getSharedPreferences("workspace", MODE_PRIVATE).contains("collection");
        if (savedInstanceState == null && hasWorkspace) {
            if (isCollectionWorkspace()) openCollectionScreen(); else selectTab(R.id.navOverviewItem, new OverviewFragment());
        } else if (savedInstanceState != null) {
            binding.getRoot().post(() -> updateNavigationVisuals(selectedTab));
        }

        applyWorkspace();
        if (!getSharedPreferences("workspace", MODE_PRIVATE).contains("collection") || (savedInstanceState != null && savedInstanceState.getBoolean("choosingWorkspace"))) chooseWorkspace();
        AppState.get().recording().observe(this, value -> updateOverviewBadge());
        AppState.get().recognizing().observe(this, value -> updateOverviewBadge());
        AppState.get().connectionNotice().observe(this, notice -> requestConnectionNotice());
        SessionSaveManager.get(this).notice().observe(this, notice -> requestSessionNotice());
        AppState.get().connected().observe(this, connected -> {
            if (!Boolean.TRUE.equals(connected)) {
                Fragment dialog = getSupportFragmentManager().findFragmentByTag(ConnectionDialogFragment.TAG);
                if (dialog instanceof DialogFragment) ((DialogFragment) dialog).dismissAllowingStateLoss();
            } else requestConnectionNotice();
        });
        AppState.get().chartPreparing().observe(
                this,
                value -> renderGlobalChartProgress()
        );
        AppState.get().chartProgress().observe(
                this,
                value -> renderGlobalChartProgress()
        );
        AppState.get().chartProgressStatus().observe(
                this,
                value -> renderGlobalChartProgress()
        );

        renderGlobalChartProgress();
    }

    private void showConnectionNotice() {
        if (!resumed || isFinishing() || isDestroyed() || getSupportFragmentManager().isStateSaved()) return;
        AppState.ConnectionNotice notice = AppState.get().peekConnectionNotice();
        if (notice == null || choosingWorkspace) return;
        Fragment previous = getSupportFragmentManager().findFragmentByTag(ConnectionDialogFragment.TAG);
        if (previous instanceof DialogFragment) ((DialogFragment) previous).dismissNow();
        ConnectionDialogFragment.create(notice.deviceName).showNow(getSupportFragmentManager(), ConnectionDialogFragment.TAG);
        // Acknowledge only after the global window has been created successfully.
        AppState.get().acknowledgeConnectionNotice(notice.id);
        DeviceFeedback.get(this).connected();
    }

    @Override protected void onSaveInstanceState(@NonNull Bundle outState) {
        outState.putInt("selectedTab", selectedTab);
        outState.putBoolean("choosingWorkspace", choosingWorkspace);
        super.onSaveInstanceState(outState);
    }

    private void setupBottomNavigation() {
        findViewById(R.id.navCollectionItem).setOnClickListener(v -> openCollectionScreen());
        findViewById(R.id.navOverviewItem).setOnClickListener(v ->
                selectTab(R.id.navOverviewItem, new OverviewFragment()));
        findViewById(R.id.navReportItem).setOnClickListener(v ->
                selectTab(R.id.navReportItem, workspaceData()));
        findViewById(R.id.navHistoryItem).setOnClickListener(v ->
                selectTab(R.id.navHistoryItem, workspaceHistory("history")));
        findViewById(R.id.navDeviceItem).setOnClickListener(v ->
                selectTab(R.id.navDeviceItem, new DeviceFragment()));
    }

    private void selectTab(int itemId, @NonNull Fragment fragment) {
        selectedTab = itemId;
        show(fragment);
        updateNavigationVisuals(itemId);
        requestConnectionNotice();
    }

    private void updateNavigationVisuals(int selectedId) {
        updateNavItem(R.id.navCollectionItem, R.id.navCollectionIcon, R.id.navCollectionText,
                selectedId == R.id.navCollectionItem);
        updateNavItem(
                R.id.navOverviewItem,
                R.id.navOverviewIcon,
                R.id.navOverviewText,
                selectedId == R.id.navOverviewItem
        );
        updateNavItem(
                R.id.navReportItem,
                R.id.navReportIcon,
                R.id.navReportText,
                selectedId == R.id.navReportItem
        );
        updateNavItem(
                R.id.navHistoryItem,
                R.id.navHistoryIcon,
                R.id.navHistoryText,
                selectedId == R.id.navHistoryItem
        );
        updateNavItem(
                R.id.navDeviceItem,
                R.id.navDeviceIcon,
                R.id.navDeviceText,
                selectedId == R.id.navDeviceItem
        );
    }

    private void updateNavItem(int cardId, int iconId, int textId, boolean selected) {
        MaterialCardView card = findViewById(cardId);
        ImageView icon = findViewById(iconId);
        TextView text = findViewById(textId);

        int selectedColor = ContextCompat.getColor(this, R.color.nav_selected);
        int unselectedColor = ContextCompat.getColor(this, R.color.nav_unselected);
        int indicatorColor = ContextCompat.getColor(this, R.color.nav_indicator);

        card.setCardBackgroundColor(selected ? indicatorColor : Color.TRANSPARENT);
        card.setStrokeWidth(selected ? Math.round(dpToPx(1f)) : 0);
        card.setStrokeColor(selected ? ContextCompat.getColor(this, R.color.glass_stroke) : Color.TRANSPARENT);
        card.setCardElevation(0f);
        card.setSelected(selected);
        icon.setImageTintList(ColorStateList.valueOf(selected ? selectedColor : unselectedColor));
        text.setTextColor(selected ? selectedColor : unselectedColor);

        card.animate().cancel();
        card.animate()
                .scaleX(selected ? SELECTED_SCALE : NORMAL_SCALE)
                .scaleY(selected ? SELECTED_SCALE : NORMAL_SCALE)
                .translationY(0f)
                .setDuration(NAV_ANIMATION_DURATION_MS)
                .start();
    }

    private float dpToPx(float dp) {
        return dp * getResources().getDisplayMetrics().density;
    }

    private void renderGlobalChartProgress() {
        if (binding == null) return;

        AppState state = AppState.get();

        boolean preparing =
                Boolean.TRUE.equals(
                        state.chartPreparing().getValue()
                );

        Integer progressValue =
                state.chartProgress().getValue();

        int progress =
                progressValue == null
                        ? 0
                        : Math.max(
                                0,
                                Math.min(100, progressValue)
                        );

        String status =
                state.chartProgressStatus().getValue();

        // Hiện trong toàn bộ quá trình tải/xử lý.
        // Khi manager báo xong và chartPreparing=false,
        // card tự ẩn sau thời gian giữ 100% của manager.
        boolean visible =
                preparing &&
                progress >= 0 &&
                progress < 100;

        binding.globalChartProgressCard.setVisibility(
                visible ? View.VISIBLE : View.GONE
        );

        if (!visible) return;

        binding.globalChartProgress.setProgressCompat(
                progress,
                true
        );

        binding.tvGlobalChartProgressPercent.setText(
                progress + "%"
        );

        binding.tvGlobalChartProgressStatus.setText(
                status == null || status.trim().isEmpty()
                        ? com.ssalab.logger.ui.AppText.t("Đang tạo biểu đồ…")
                        : status
        );

    }

    private void updateOverviewBadge() {
        boolean recording = Boolean.TRUE.equals(AppState.get().recording().getValue());
        boolean recognizing = Boolean.TRUE.equals(AppState.get().recognizing().getValue());
        View statusDot = findViewById(R.id.overviewStatusDot);
        if (statusDot != null) {
            statusDot.setActivated(recording || recognizing);
            statusDot.setVisibility(recording || recognizing ? View.VISIBLE : View.GONE);
        }
    }

    public void openDeviceScreen() {
        selectTab(R.id.navDeviceItem, new DeviceFragment());
    }

    public void openCollectionScreen() {
        selectTab(R.id.navCollectionItem, new DeviceFragment());
    }

    public void openHistoryScreen() {
        selectTab(R.id.navHistoryItem, workspaceHistory("history"));
    }

    private void show(@NonNull Fragment fragment) {
        String tag = fragment.getClass().getName() + ":" + selectedTab + ":" + isCollectionWorkspace();
        Fragment existing = getSupportFragmentManager().findFragmentByTag(tag);
        Fragment target = existing == null ? fragment : existing;
        if (target instanceof DeviceFragment) {
            ((DeviceFragment) target).setCollectionMode(selectedTab == R.id.navCollectionItem);
        }
        androidx.fragment.app.FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
        for (Fragment current : getSupportFragmentManager().getFragments()) {
            // Global dialogs have their own window and must never be hidden by tab navigation.
            if (current instanceof DialogFragment) continue;
            if (current != target) {
                transaction.hide(current);
                transaction.setMaxLifecycle(current, androidx.lifecycle.Lifecycle.State.STARTED);
            }
        }
        if (existing == null) transaction.add(R.id.fragmentContainer, target, tag);
        else transaction.show(target);
        transaction.setMaxLifecycle(target, androidx.lifecycle.Lifecycle.State.RESUMED);
        transaction.commitNow();
    }
}
