package com.ssalab.logger;

import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.core.content.ContextCompat;
import androidx.core.os.LocaleListCompat;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.Observer;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.ssalab.logger.ble.BleManager;
import com.ssalab.logger.data.AppState;
import com.ssalab.logger.data.BackgroundChartManager;
import com.ssalab.logger.data.DeviceFeedback;
import com.ssalab.logger.data.MergedCollection;
import com.ssalab.logger.data.SessionSaveManager;
import com.ssalab.logger.databinding.ActivityMainBinding;
import com.ssalab.logger.ui.AppText;
import com.ssalab.logger.ui.WorkspaceFragment;
import com.ssalab.logger.ui.device.ConnectionDialogFragment;
import com.ssalab.logger.ui.device.DeviceFragment;
import com.ssalab.logger.ui.history.HistoryFragment;
import com.ssalab.logger.ui.overview.OverviewFragment;
import com.ssalab.logger.ui.overview.SessionSavedDialogFragment;
import com.ssalab.logger.ui.report.ReportFragment;
import com.ssalab.logger.ui.theme.ThemePreferences;
import java.util.Objects;

/* JADX INFO: loaded from: classes7.dex */
public class MainActivity extends AppCompatActivity {
    private static final long NAV_ANIMATION_DURATION_MS = 180;
    private static final float NORMAL_SCALE = 1.0f;
    private static final float SELECTED_SCALE = 1.0f;
    private ActivityMainBinding binding;
    private boolean choosingWorkspace;
    private boolean pendingLocaleRefresh;
    private boolean resumed;
    private final Runnable connectionNoticeDelivery = new Runnable() { // from class: com.ssalab.logger.MainActivity$$ExternalSyntheticLambda3
        @Override // java.lang.Runnable
        public final void run() {
            MainActivity.this.showConnectionNotice();
        }
    };
    private final Runnable sessionNoticeDelivery = new Runnable() { // from class: com.ssalab.logger.MainActivity$$ExternalSyntheticLambda4
        @Override // java.lang.Runnable
        public final void run() {
            MainActivity.this.showSessionNotice();
        }
    };
    private final Handler themeHandler = new Handler(Looper.getMainLooper());
    private final Runnable applyThemeWhenIdle = new Runnable() { // from class: com.ssalab.logger.MainActivity.1
        @Override // java.lang.Runnable
        public void run() {
            int mode;
            if (MainActivity.this.isFinishing() || MainActivity.this.isDestroyed() || AppCompatDelegate.getDefaultNightMode() == (mode = ThemePreferences.getMode(MainActivity.this))) {
                return;
            }
            if (MainActivity.this.isAppearanceChangeBusy()) {
                MainActivity.this.themeHandler.postDelayed(this, 1000L);
            } else {
                AppCompatDelegate.setDefaultNightMode(mode);
            }
        }
    };
    private final Runnable applyLanguageWhenIdle = new Runnable() { // from class: com.ssalab.logger.MainActivity.2
        @Override // java.lang.Runnable
        public void run() {
            if (MainActivity.this.isFinishing() || MainActivity.this.isDestroyed()) {
                return;
            }
            String string = MainActivity.this.getSharedPreferences("language_ui", 0).getString("language", "vi");
            if (Objects.equals(string, AppCompatDelegate.getApplicationLocales().toLanguageTags())) {
                return;
            }
            if (MainActivity.this.isAppearanceChangeBusy() || MergedCollection.get(MainActivity.this).isBusy()) {
                MainActivity.this.themeHandler.postDelayed(this, 1000L);
            } else {
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(string));
            }
        }
    };
    private int selectedTab = R.id.navOverviewItem;

    private void applyWorkspace() {
        findViewById(R.id.navOverviewItem).setVisibility(isCollectionWorkspace() ? 8 : 0);
        findViewById(R.id.navCollectionItem).setVisibility(isCollectionWorkspace() ? 0 : 8);
        ((TextView) findViewById(R.id.navOverviewText)).setText(modeText("Nhận diện", "Recognition"));
    }

    private float dpToPx(float f) {
        return getResources().getDisplayMetrics().density * f;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public boolean isAppearanceChangeBusy() {
        AppState appState = AppState.get();
        if (Boolean.TRUE.equals(appState.recording().getValue()) || Boolean.TRUE.equals(appState.recognizing().getValue()) || appState.isChartPreparing()) {
            return true;
        }
        for (Fragment fragment : getSupportFragmentManager().getFragments()) {
            if ((fragment instanceof DeviceFragment) && ((DeviceFragment) fragment).isFileOperationActive()) {
                return true;
            }
            if ((fragment instanceof ReportFragment) && ((ReportFragment) fragment).isFileOperationActive()) {
                return true;
            }
        }
        return false;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$1(String str, DialogInterface dialogInterface, int i) {
        BackgroundChartManager.get(this).answerChartChoice(str, true);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$10(Boolean bool) {
        renderGlobalChartProgress();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$11(Integer num) {
        renderGlobalChartProgress();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$12(String str) {
        renderGlobalChartProgress();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$2(String str, DialogInterface dialogInterface, int i) {
        BackgroundChartManager.get(this).answerChartChoice(str, false);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$3(final String str) {
        if (str == null || str.isEmpty() || isFinishing()) {
            return;
        }
        new MaterialAlertDialogBuilder(this).setTitle(R.string.collection_chart_title).setMessage((CharSequence) getString(R.string.collection_chart_message, new Object[]{str})).setPositiveButton(R.string.collection_chart_yes, new DialogInterface.OnClickListener() { // from class: com.ssalab.logger.MainActivity$$ExternalSyntheticLambda6
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                MainActivity.this.lambda$onCreate$1(str, dialogInterface, i);
            }
        }).setNegativeButton(R.string.collection_chart_no, new DialogInterface.OnClickListener() { // from class: com.ssalab.logger.MainActivity$$ExternalSyntheticLambda7
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                MainActivity.this.lambda$onCreate$2(str, dialogInterface, i);
            }
        }).setCancelable(false).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$4() {
        updateNavigationVisuals(this.selectedTab);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$5(Boolean bool) {
        updateOverviewBadge();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$6(Boolean bool) {
        updateOverviewBadge();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$7(AppState.ConnectionNotice connectionNotice) {
        requestConnectionNotice();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$8(SessionSaveManager.Result result) {
        requestSessionNotice();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$9(Boolean bool) {
        if (Objects.equals(bool, Boolean.TRUE)) {
            requestConnectionNotice();
            return;
        }
        Fragment fragmentFindFragmentByTag = getSupportFragmentManager().findFragmentByTag(ConnectionDialogFragment.TAG);
        if (fragmentFindFragmentByTag instanceof DialogFragment) {
            ((DialogFragment) fragmentFindFragmentByTag).dismissAllowingStateLoss();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$setupBottomNavigation$13(View view) {
        openCollectionScreen();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$setupBottomNavigation$14(View view) {
        selectTab(R.id.navOverviewItem, new OverviewFragment());
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$setupBottomNavigation$15(View view) {
        selectTab(R.id.navReportItem, workspaceData());
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$setupBottomNavigation$16(View view) {
        selectTab(R.id.navHistoryItem, workspaceHistory("history"));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$setupBottomNavigation$17(View view) {
        selectTab(R.id.navDeviceItem, new DeviceFragment());
    }

    private String modeText(String str, String str2) {
        return "en".equals(getSharedPreferences("language_ui", 0).getString("language", "vi")) ? str2 : str;
    }

    private void refreshLocalizedScreen() {
        if (!this.pendingLocaleRefresh || this.binding == null || getSupportFragmentManager().isStateSaved()) {
            return;
        }
        this.pendingLocaleRefresh = false;
        int[] iArr = {R.id.navOverviewText, R.id.navCollectionText, R.id.navReportText, R.id.navHistoryText, R.id.navDeviceText};
        int[] iArr2 = {R.string.ui_text_031, R.string.ui_text_032, R.string.ui_text_033, R.string.ui_text_034, R.string.ui_text_035};
        for (int i = 0; i < iArr.length; i++) {
            ((TextView) findViewById(iArr[i])).setText(iArr2[i]);
        }
        Fragment fragmentFindFragmentById = getSupportFragmentManager().findFragmentById(R.id.fragmentContainer);
        if (fragmentFindFragmentById != null) {
            Fragment fragmentInstantiate = getSupportFragmentManager().getFragmentFactory().instantiate(getClassLoader(), fragmentFindFragmentById.getClass().getName());
            if (fragmentFindFragmentById.getArguments() != null) {
                fragmentInstantiate.setArguments(new Bundle(fragmentFindFragmentById.getArguments()));
            }
            fragmentInstantiate.setInitialSavedState(getSupportFragmentManager().saveFragmentInstanceState(fragmentFindFragmentById));
            getSupportFragmentManager().beginTransaction().setReorderingAllowed(true).replace(R.id.fragmentContainer, fragmentInstantiate).commitNow();
        }
        renderGlobalChartProgress();
        applyWorkspace();
    }

    private void renderGlobalChartProgress() {
        if (this.binding == null) {
            return;
        }
        AppState appState = AppState.get();
        boolean zEquals = Boolean.TRUE.equals(appState.chartPreparing().getValue());
        Integer value = appState.chartProgress().getValue();
        int iMax = value == null ? 0 : Math.max(0, Math.min(100, value.intValue()));
        String value2 = appState.chartProgressStatus().getValue();
        boolean z = zEquals && iMax >= 0 && iMax < 100;
        this.binding.globalChartProgressCard.setVisibility(z ? 0 : 8);
        if (z) {
            this.binding.globalChartProgress.setProgressCompat(iMax, true);
            this.binding.tvGlobalChartProgressPercent.setText(iMax + "%");
            this.binding.tvGlobalChartProgressStatus.setText((value2 == null || value2.trim().isEmpty()) ? AppText.t("Đang tạo biểu đồ…") : value2);
        }
    }

    private void requestConnectionNotice() {
        this.themeHandler.removeCallbacks(this.connectionNoticeDelivery);
        this.themeHandler.post(this.connectionNoticeDelivery);
    }

    private void requestSessionNotice() {
        this.themeHandler.removeCallbacks(this.sessionNoticeDelivery);
        this.themeHandler.post(this.sessionNoticeDelivery);
    }

    private void selectTab(int i, Fragment fragment) {
        this.selectedTab = i;
        show(fragment);
        updateNavigationVisuals(i);
        requestConnectionNotice();
    }

    private void setupBottomNavigation() {
        findViewById(R.id.navCollectionItem).setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.MainActivity$$ExternalSyntheticLambda8
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.lambda$setupBottomNavigation$13(view);
            }
        });
        findViewById(R.id.navOverviewItem).setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.MainActivity$$ExternalSyntheticLambda9
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.lambda$setupBottomNavigation$14(view);
            }
        });
        findViewById(R.id.navReportItem).setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.MainActivity$$ExternalSyntheticLambda10
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.lambda$setupBottomNavigation$15(view);
            }
        });
        findViewById(R.id.navHistoryItem).setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.MainActivity$$ExternalSyntheticLambda12
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.lambda$setupBottomNavigation$16(view);
            }
        });
        findViewById(R.id.navDeviceItem).setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.MainActivity$$ExternalSyntheticLambda13
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.lambda$setupBottomNavigation$17(view);
            }
        });
    }

    private void show(Fragment fragment) {
        String str = fragment.getClass().getName() + ":" + this.selectedTab + ":" + isCollectionWorkspace();
        Fragment fragmentFindFragmentByTag = getSupportFragmentManager().findFragmentByTag(str);
        Fragment fragment2 = fragmentFindFragmentByTag != null ? fragmentFindFragmentByTag : java.util.Objects.requireNonNull(fragment, "defaultObj");
        if (fragment2 instanceof DeviceFragment) {
            ((DeviceFragment) fragment2).setCollectionMode(this.selectedTab == R.id.navCollectionItem);
        }
        FragmentTransaction fragmentTransactionBeginTransaction = getSupportFragmentManager().beginTransaction();
        for (Fragment fragment3 : getSupportFragmentManager().getFragments()) {
            if (!(fragment3 instanceof DialogFragment) && fragment3 != fragment2) {
                fragmentTransactionBeginTransaction.hide(fragment3);
                fragmentTransactionBeginTransaction.setMaxLifecycle(fragment3, Lifecycle.State.STARTED);
            }
        }
        if (fragmentFindFragmentByTag == null) {
            fragmentTransactionBeginTransaction.add(R.id.fragmentContainer, fragment2, str);
        } else {
            fragmentTransactionBeginTransaction.show(fragment2);
        }
        fragmentTransactionBeginTransaction.setMaxLifecycle(fragment2, Lifecycle.State.RESUMED);
        fragmentTransactionBeginTransaction.commitNow();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showConnectionNotice() {
        AppState.ConnectionNotice connectionNoticePeekConnectionNotice;
        if (!this.resumed || isFinishing() || isDestroyed() || getSupportFragmentManager().isStateSaved() || (connectionNoticePeekConnectionNotice = AppState.get().peekConnectionNotice()) == null || this.choosingWorkspace) {
            return;
        }
        Fragment fragmentFindFragmentByTag = getSupportFragmentManager().findFragmentByTag(ConnectionDialogFragment.TAG);
        if (fragmentFindFragmentByTag instanceof DialogFragment) {
            ((DialogFragment) fragmentFindFragmentByTag).dismissNow();
        }
        ConnectionDialogFragment.create(connectionNoticePeekConnectionNotice.deviceName).showNow(getSupportFragmentManager(), ConnectionDialogFragment.TAG);
        AppState.get().acknowledgeConnectionNotice(connectionNoticePeekConnectionNotice.id);
        DeviceFeedback.get(this).connected();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showSessionNotice() {
        final SessionSaveManager sessionSaveManager;
        final SessionSaveManager.Result resultPeek;
        if (!this.resumed || isFinishing() || isDestroyed() || getSupportFragmentManager().isStateSaved() || (resultPeek = (sessionSaveManager = SessionSaveManager.get(this)).peek()) == null) {
            return;
        }
        if (resultPeek.success) {
            Fragment fragmentFindFragmentByTag = getSupportFragmentManager().findFragmentByTag(SessionSavedDialogFragment.TAG);
            if (fragmentFindFragmentByTag instanceof DialogFragment) {
                ((DialogFragment) fragmentFindFragmentByTag).dismissNow();
            }
            SessionSavedDialogFragment.create(resultPeek.item).showNow(getSupportFragmentManager(), SessionSavedDialogFragment.TAG);
        } else {
            Snackbar.make(this.binding.getRoot(), AppText.t("Chưa lưu được phiên. Hãy thử lại."), -2).setAction(AppText.t("Thử lại"), new View.OnClickListener() { // from class: com.ssalab.logger.MainActivity$$ExternalSyntheticLambda5
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    sessionSaveManager.save(resultPeek.item);
                }
            }).show();
        }
        sessionSaveManager.acknowledge(resultPeek.eventId);
    }

    private void updateNavItem(int i, int i2, int i3, boolean z) {
        MaterialCardView materialCardView = (MaterialCardView) findViewById(i);
        ImageView imageView = (ImageView) findViewById(i2);
        TextView textView = (TextView) findViewById(i3);
        int color = ContextCompat.getColor(this, R.color.nav_selected);
        int color2 = ContextCompat.getColor(this, R.color.nav_unselected);
        materialCardView.setCardBackgroundColor(z ? ContextCompat.getColor(this, R.color.nav_indicator) : 0);
        materialCardView.setStrokeWidth(z ? Math.round(dpToPx(1.0f)) : 0);
        materialCardView.setStrokeColor(z ? ContextCompat.getColor(this, R.color.glass_stroke) : 0);
        materialCardView.setCardElevation(0.0f);
        materialCardView.setSelected(z);
        imageView.setImageTintList(ColorStateList.valueOf(z ? color : color2));
        textView.setTextColor(z ? color : color2);
        materialCardView.animate().cancel();
        materialCardView.animate().scaleX(1.0f).scaleY(1.0f).translationY(0.0f).setDuration(NAV_ANIMATION_DURATION_MS).start();
    }

    private void updateNavigationVisuals(int i) {
        updateNavItem(R.id.navCollectionItem, R.id.navCollectionIcon, R.id.navCollectionText, i == R.id.navCollectionItem);
        updateNavItem(R.id.navOverviewItem, R.id.navOverviewIcon, R.id.navOverviewText, i == R.id.navOverviewItem);
        updateNavItem(R.id.navReportItem, R.id.navReportIcon, R.id.navReportText, i == R.id.navReportItem);
        updateNavItem(R.id.navHistoryItem, R.id.navHistoryIcon, R.id.navHistoryText, i == R.id.navHistoryItem);
        updateNavItem(R.id.navDeviceItem, R.id.navDeviceIcon, R.id.navDeviceText, i == R.id.navDeviceItem);
    }

    private void updateOverviewBadge() {
        boolean zEquals = Objects.equals(AppState.get().recording().getValue(), Boolean.TRUE);
        boolean zEquals2 = Objects.equals(AppState.get().recognizing().getValue(), Boolean.TRUE);
        View viewFindViewById = findViewById(R.id.overviewStatusDot);
        if (viewFindViewById != null) {
            int i = 0;
            viewFindViewById.setActivated(zEquals || zEquals2);
            if (!zEquals && !zEquals2) {
                i = 8;
            }
            viewFindViewById.setVisibility(i);
        }
    }

    private ReportFragment workspaceData() {
        ReportFragment reportFragment = new ReportFragment();
        Bundle bundle = new Bundle();
        bundle.putBoolean("collectionWorkspace", isCollectionWorkspace());
        reportFragment.setArguments(bundle);
        return reportFragment;
    }

    private HistoryFragment workspaceHistory(String str) {
        HistoryFragment historyFragment = new HistoryFragment();
        Bundle bundle = new Bundle();
        bundle.putBoolean("collectionWorkspace", isCollectionWorkspace());
        bundle.putString("workspaceRole", str);
        historyFragment.setArguments(bundle);
        return historyFragment;
    }

    public void chooseWorkspace() {
        if (isAppearanceChangeBusy() || MergedCollection.get(this).isBusy()) {
            Toast.makeText(this, modeText("Dừng phiên trước khi đổi chế độ", "Stop the session before switching"), 0).show();
            return;
        }
        this.choosingWorkspace = true;
        this.binding.bottomNavCard.setVisibility(8);
        ViewGroup.MarginLayoutParams marginLayoutParams = (ViewGroup.MarginLayoutParams) this.binding.fragmentContainer.getLayoutParams();
        marginLayoutParams.bottomMargin = 0;
        this.binding.fragmentContainer.setLayoutParams(marginLayoutParams);
        show(new WorkspaceFragment());
    }

    public void enterWorkspace(boolean z) {
        getSharedPreferences("workspace", 0).edit().putBoolean("collection", z).apply();
        this.choosingWorkspace = false;
        this.binding.bottomNavCard.setVisibility(0);
        ViewGroup.MarginLayoutParams marginLayoutParams = (ViewGroup.MarginLayoutParams) this.binding.fragmentContainer.getLayoutParams();
        marginLayoutParams.bottomMargin = Math.round(dpToPx(84.0f));
        this.binding.fragmentContainer.setLayoutParams(marginLayoutParams);
        applyWorkspace();
        if (z) {
            openCollectionScreen();
        } else {
            selectTab(R.id.navOverviewItem, new OverviewFragment());
        }
    }

    public boolean isCollectionWorkspace() {
        return getSharedPreferences("workspace", 0).getBoolean("collection", false);
    }

    @Override // androidx.appcompat.app.AppCompatActivity, androidx.activity.ComponentActivity, android.app.Activity, android.content.ComponentCallbacks
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        if (this.binding == null) {
            return;
        }
        this.pendingLocaleRefresh = true;
        refreshLocalizedScreen();
    }

    @Override // androidx.fragment.app.FragmentActivity, androidx.activity.ComponentActivity, androidx.core.app.ComponentActivity, android.app.Activity
    protected void onCreate(Bundle bundle) {
        AppCompatDelegate.setDefaultNightMode(ThemePreferences.getMode(this));
        super.onCreate(bundle);
        String string = getSharedPreferences("language_ui", 0).getString("language", "vi");
        if (!string.equals(AppCompatDelegate.getApplicationLocales().toLanguageTags())) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(string));
        }
        this.binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(this.binding.getRoot());
        BackgroundChartManager.get(this).start();
        BackgroundChartManager.get(this).chartChoice().observe(this, new Observer() { // from class: com.ssalab.logger.MainActivity$$ExternalSyntheticLambda11
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                MainActivity.this.lambda$onCreate$3((String) obj);
            }
        });
        DeviceFeedback.get(this).start();
        CoordinatorLayout root = this.binding.getRoot();
        final BleManager bleManager = BleManager.get(this);
        Objects.requireNonNull(bleManager);
        root.postDelayed(new Runnable() { // from class: com.ssalab.logger.MainActivity$$ExternalSyntheticLambda15
            @Override // java.lang.Runnable
            public final void run() {
                bleManager.autoConnectSavedDevice();
            }
        }, 700L);
        this.selectedTab = bundle == null ? R.id.navOverviewItem : bundle.getInt("selectedTab", R.id.navOverviewItem);
        setupBottomNavigation();
        boolean zContains = getSharedPreferences("workspace", 0).contains("collection");
        if (bundle == null && zContains) {
            if (isCollectionWorkspace()) {
                openCollectionScreen();
            } else {
                selectTab(R.id.navOverviewItem, new OverviewFragment());
            }
        } else if (bundle != null) {
            this.binding.getRoot().post(new Runnable() { // from class: com.ssalab.logger.MainActivity$$ExternalSyntheticLambda16
                @Override // java.lang.Runnable
                public final void run() {
                    MainActivity.this.lambda$onCreate$4();
                }
            });
        }
        applyWorkspace();
        if (!getSharedPreferences("workspace", 0).contains("collection") || (bundle != null && bundle.getBoolean("choosingWorkspace"))) {
            chooseWorkspace();
        }
        AppState.get().recording().observe(this, new Observer() { // from class: com.ssalab.logger.MainActivity$$ExternalSyntheticLambda17
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                MainActivity.this.lambda$onCreate$5((Boolean) obj);
            }
        });
        AppState.get().recognizing().observe(this, new Observer() { // from class: com.ssalab.logger.MainActivity$$ExternalSyntheticLambda18
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                MainActivity.this.lambda$onCreate$6((Boolean) obj);
            }
        });
        AppState.get().connectionNotice().observe(this, new Observer() { // from class: com.ssalab.logger.MainActivity$$ExternalSyntheticLambda19
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                MainActivity.this.lambda$onCreate$7((AppState.ConnectionNotice) obj);
            }
        });
        SessionSaveManager.get(this).notice().observe(this, new Observer() { // from class: com.ssalab.logger.MainActivity$$ExternalSyntheticLambda20
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                MainActivity.this.lambda$onCreate$8((SessionSaveManager.Result) obj);
            }
        });
        AppState.get().connected().observe(this, new Observer() { // from class: com.ssalab.logger.MainActivity$$ExternalSyntheticLambda21
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                MainActivity.this.lambda$onCreate$9((Boolean) obj);
            }
        });
        AppState.get().chartPreparing().observe(this, new Observer() { // from class: com.ssalab.logger.MainActivity$$ExternalSyntheticLambda1
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                MainActivity.this.lambda$onCreate$10((Boolean) obj);
            }
        });
        AppState.get().chartProgress().observe(this, new Observer() { // from class: com.ssalab.logger.MainActivity$$ExternalSyntheticLambda2
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                MainActivity.this.lambda$onCreate$11((Integer) obj);
            }
        });
        AppState.get().chartProgressStatus().observe(this, new Observer() { // from class: com.ssalab.logger.MainActivity$$ExternalSyntheticLambda14
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                MainActivity.this.lambda$onCreate$12((String) obj);
            }
        });
        renderGlobalChartProgress();
    }

    @Override // androidx.appcompat.app.AppCompatActivity, androidx.fragment.app.FragmentActivity, android.app.Activity
    protected void onDestroy() {
        this.themeHandler.removeCallbacksAndMessages(null);
        if (isFinishing()) {
            DeviceFeedback.get(this).stop();
        }
        super.onDestroy();
    }

    @Override // androidx.fragment.app.FragmentActivity, android.app.Activity
    protected void onPause() {
        this.resumed = false;
        this.themeHandler.removeCallbacks(this.applyThemeWhenIdle);
        this.themeHandler.removeCallbacks(this.applyLanguageWhenIdle);
        super.onPause();
    }

    @Override // androidx.appcompat.app.AppCompatActivity, androidx.fragment.app.FragmentActivity, android.app.Activity
    protected void onPostResume() {
        super.onPostResume();
        this.resumed = true;
        refreshLocalizedScreen();
        requestSessionNotice();
        requestConnectionNotice();
        this.themeHandler.removeCallbacks(this.applyLanguageWhenIdle);
        this.themeHandler.post(this.applyLanguageWhenIdle);
        this.themeHandler.removeCallbacks(this.applyThemeWhenIdle);
        this.themeHandler.post(this.applyThemeWhenIdle);
    }

    @Override // androidx.activity.ComponentActivity, androidx.core.app.ComponentActivity, android.app.Activity
    protected void onSaveInstanceState(Bundle bundle) {
        bundle.putInt("selectedTab", this.selectedTab);
        bundle.putBoolean("choosingWorkspace", this.choosingWorkspace);
        super.onSaveInstanceState(bundle);
    }

    public void openCollectionScreen() {
        selectTab(R.id.navCollectionItem, new DeviceFragment());
    }

    public void openDeviceScreen() {
        selectTab(R.id.navDeviceItem, new DeviceFragment());
    }

    public boolean requestAppearance(int i) {
        ThemePreferences.saveMode(this, i);
        boolean z = isAppearanceChangeBusy() && AppCompatDelegate.getDefaultNightMode() != i;
        this.themeHandler.removeCallbacks(this.applyThemeWhenIdle);
        this.themeHandler.post(this.applyThemeWhenIdle);
        return z;
    }

    public void requestLanguage(boolean z) {
        getSharedPreferences("language_ui", 0).edit().putString("language", z ? "en" : "vi").apply();
        this.themeHandler.removeCallbacks(this.applyLanguageWhenIdle);
        this.themeHandler.post(this.applyLanguageWhenIdle);
    }
}
