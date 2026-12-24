package com.ssalab.logger.ui.overview;

import android.bluetooth.le.ScanResult;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Observer;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.snackbar.Snackbar;
import com.ssalab.logger.MainActivity;
import com.ssalab.logger.R;
import com.ssalab.logger.ble.BleManager;
import com.ssalab.logger.data.ActivityStateFilter;
import com.ssalab.logger.data.AppState;
import com.ssalab.logger.data.ImuChartStore;
import com.ssalab.logger.data.ImuSample;
import com.ssalab.logger.data.ImuTimeline;
import com.ssalab.logger.data.LocalSessionStore;
import com.ssalab.logger.data.RecognitionResult;
import com.ssalab.logger.data.SessionSaveManager;
import com.ssalab.logger.databinding.DialogRecognitionBinding;
import com.ssalab.logger.databinding.FragmentOverviewBinding;
import com.ssalab.logger.model.RecognitionItem;
import com.ssalab.logger.model.RecognizedAction;
import com.ssalab.logger.ui.ActivityPresentation;
import com.ssalab.logger.ui.AnimatedActionIcon;
import com.ssalab.logger.ui.AppText;
import com.ssalab.logger.ui.help.UserGuide;
import com.ssalab.logger.ui.history.RecognitionTimeFormatter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/* JADX INFO: loaded from: classes12.dex */
public class OverviewFragment extends Fragment implements BleManager.Listener {
    private FragmentOverviewBinding binding;
    private boolean commandPending;
    private long elapsedMs;
    private long lastConfidenceAt;
    private long lastImuAt;
    private long lastPacketAt;
    private String lastRenderedAction;
    private long liveSession;
    private long pendingLastPacketAt;
    private int predictionCount;
    private long rateSamples;
    private long rateWindowStart;
    private float receivedHz;
    private boolean recognitionChart;
    private boolean resultRenderPending;
    private long sessionStartRealtime;
    private final LiveImuBuffer livePoints = new LiveImuBuffer();
    private final ImuTimeline imuTimeline = new ImuTimeline();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private List<RecognitionItem> savedRecognitions = new ArrayList();
    private String summarySignature = "";
    private final SensorPatternMatcher matcher = new SensorPatternMatcher();
    private int chartMode = R.id.chipBoth;
    private int currentActionIcon = R.drawable.ic_action_recognition;
    private int currentActionBackground = R.drawable.bg_activity_recognition;
    private String lastRecentSignature = "";
    private RecognitionResult currentResult = RecognitionResult.waiting();
    private String displayedAction = "";
    private String pendingAction = "";
    private final Runnable finishActionTransition = new Runnable() { // from class: com.ssalab.logger.ui.overview.OverviewFragment$$ExternalSyntheticLambda9
        @Override // java.lang.Runnable
        public final void run() {
            OverviewFragment.this.lambda$new$0();
        }
    };
    private final Runnable renderResult = new Runnable() { // from class: com.ssalab.logger.ui.overview.OverviewFragment$$ExternalSyntheticLambda10
        @Override // java.lang.Runnable
        public final void run() {
            OverviewFragment.this.lambda$new$1();
        }
    };
    private final ViewTreeObserver.OnGlobalLayoutListener fitDashboard = new ViewTreeObserver.OnGlobalLayoutListener() { // from class: com.ssalab.logger.ui.overview.OverviewFragment$$ExternalSyntheticLambda11
        @Override // android.view.ViewTreeObserver.OnGlobalLayoutListener
        public final void onGlobalLayout() {
            OverviewFragment.this.fitDashboardToViewport();
        }
    };
    private final Runnable refresh = new Runnable() { // from class: com.ssalab.logger.ui.overview.OverviewFragment.1
        @Override // java.lang.Runnable
        public void run() {
            if (OverviewFragment.this.binding == null) {
                return;
            }
            OverviewFragment.this.updateSessionStatus();
            OverviewFragment.this.renderRecognizedActions();
            if (OverviewFragment.this.lastImuAt > 0 && SystemClock.elapsedRealtime() - OverviewFragment.this.lastImuAt > 1500) {
                OverviewFragment.this.binding.matchComment.setText(AppText.t("Tín hiệu cũ · chờ cảm biến"));
                OverviewFragment.this.binding.matchComment.setTextColor(ContextCompat.getColor(OverviewFragment.this.requireContext(), R.color.text_secondary));
            }
            OverviewFragment.this.handler.postDelayed(this, 1000L);
        }
    };

    /* JADX INFO: Access modifiers changed from: private */
    static final class RecentState {
        final RecognizedAction action;
        final int index;
        final RecognizedAction.Occurrence interval;
        final boolean live;
        final RecognitionItem session;
        final long sortTime;

        RecentState(RecognitionItem recognitionItem, RecognizedAction recognizedAction, RecognizedAction.Occurrence occurrence, int i, long j, boolean z) {
            this.session = recognitionItem;
            this.action = recognizedAction;
            this.interval = occurrence;
            this.index = i;
            this.sortTime = j;
            this.live = z;
        }
    }

    private void addRecentState(RecentState recentState, float f, boolean z) {
        String strT;
        ActivityPresentation.Item itemForLabel = ActivityPresentation.forLabel(recentState.action.label);
        LinearLayout linearLayout = new LinearLayout(requireContext());
        linearLayout.setOrientation(1);
        linearLayout.setGravity(49);
        linearLayout.setPadding(0, 0, 0, Math.round(f * 2.0f));
        ViewGroup.LayoutParams layoutParams = new LinearLayout.LayoutParams(Math.round((((Math.max(1.0f, getResources().getConfiguration().fontScale) - 1.0f) * 28.0f) + 72.0f) * f), -2);
        FrameLayout frameLayout = new FrameLayout(requireContext());
        ViewGroup.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, Math.round(f * 36.0f));
        View view = new View(requireContext());
        view.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.glass_stroke));
        FrameLayout.LayoutParams layoutParams3 = new FrameLayout.LayoutParams(-1, Math.max(1, Math.round(f)), 48);
        layoutParams3.topMargin = Math.round(18.0f * f);
        if (z) {
            layoutParams3.leftMargin = Math.round(f * 36.0f);
        }
        frameLayout.addView(view, layoutParams3);
        ImageView imageView = new ImageView(requireContext());
        imageView.setBackgroundResource(itemForLabel.background);
        imageView.setPadding(Math.round(f * 5.0f), Math.round(f * 5.0f), Math.round(f * 5.0f), Math.round(f * 5.0f));
        imageView.setImportantForAccessibility(2);
        AnimatedActionIcon.show(imageView, itemForLabel.icon);
        FrameLayout.LayoutParams layoutParams4 = new FrameLayout.LayoutParams(Math.round(f * 34.0f), Math.round(34.0f * f), 49);
        layoutParams4.topMargin = Math.round(f);
        frameLayout.addView(imageView, layoutParams4);
        linearLayout.addView(frameLayout, layoutParams2);
        TextView textViewRecentLabel = recentLabel(itemForLabel.title(), 11, itemForLabel.color);
        textViewRecentLabel.setTypeface(Typeface.create("sans-serif-medium", 0));
        textViewRecentLabel.setMaxLines(2);
        textViewRecentLabel.setGravity(17);
        linearLayout.addView(textViewRecentLabel, new LinearLayout.LayoutParams(-1, -2));
        if (sessionStart(recentState.session) > 0 && recentState.sortTime > 0) {
            strT = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date(recentState.sortTime));
        } else if (recentState.interval != null) {
            strT = "+" + shortElapsed(recentState.interval.startOffsetMs);
        } else {
            strT = recentState.action.occurrences > 0 ? "+" + shortElapsed(recentState.action.firstOffsetMs) : AppText.t("Chưa lưu thời điểm");
        }
        TextView textViewRecentLabel2 = recentLabel(strT, 10, R.color.text_secondary);
        textViewRecentLabel2.setMaxLines(2);
        textViewRecentLabel2.setGravity(17);
        textViewRecentLabel2.setFontFeatureSettings("tnum");
        LinearLayout.LayoutParams layoutParams5 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams5.topMargin = Math.round(f);
        layoutParams5.leftMargin = Math.round(f * 2.0f);
        layoutParams5.rightMargin = Math.round(f * 2.0f);
        linearLayout.addView(textViewRecentLabel2, layoutParams5);
        linearLayout.setContentDescription(itemForLabel.title() + AppText.t(". Ghi nhận lúc ") + strT);
        this.binding.recognitionHistoryList.addView(linearLayout, layoutParams);
    }

    private static void appendStates(List<RecentState> list, RecognitionItem recognitionItem, boolean z, long j) {
        if (!recognitionItem.detailsCaptured) {
            if (ActivityStateFilter.isCollectable(recognitionItem.action)) {
                RecognizedAction recognizedAction = new RecognizedAction();
                recognizedAction.label = recognitionItem.action;
                list.add(new RecentState(recognitionItem, recognizedAction, null, 0, j + recognitionItem.durationMs, false));
                return;
            }
            return;
        }
        for (RecognizedAction recognizedAction2 : recognitionItem.actions) {
            if (!recognizedAction2.intervals.isEmpty()) {
                for (int i = 0; i < recognizedAction2.intervals.size(); i++) {
                    RecognizedAction.Occurrence occurrence = recognizedAction2.intervals.get(i);
                    list.add(new RecentState(recognitionItem, recognizedAction2, occurrence, i + 1, occurrence.startOffsetMs + j, z));
                }
            } else if (recognizedAction2.occurrences > 0) {
                list.add(new RecentState(recognitionItem, recognizedAction2, null, 0, j + recognizedAction2.firstOffsetMs, z));
            }
        }
    }

    private void dismissRecognitionPopup() {
        Fragment fragmentFindFragmentByTag = getChildFragmentManager().findFragmentByTag("recognition_popup");
        if (fragmentFindFragmentByTag instanceof RecognitionDialogFragment) {
            ((RecognitionDialogFragment) fragmentFindFragmentByTag).dismissAllowingStateLoss();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void fitDashboardToViewport() {
        if (this.binding == null || this.binding.overviewScroll.getHeight() == 0) {
            return;
        }
        float f = getResources().getDisplayMetrics().density;
        fitRecognitionHero(f);
        LinearLayout linearLayout = this.binding.overviewContent;
        int paddingTop = linearLayout.getPaddingTop() + linearLayout.getPaddingBottom();
        for (int i = 0; i < linearLayout.getChildCount(); i++) {
            View childAt = linearLayout.getChildAt(i);
            if (childAt.getVisibility() != 8) {
                ViewGroup.MarginLayoutParams marginLayoutParams = (ViewGroup.MarginLayoutParams) childAt.getLayoutParams();
                paddingTop += marginLayoutParams.topMargin + marginLayoutParams.bottomMargin;
                if (childAt != this.binding.liveChartCard) {
                    paddingTop += childAt.getMeasuredHeight();
                }
            }
        }
        int paddingTop2 = this.binding.liveChartCard.getPaddingTop() + this.binding.liveChartCard.getPaddingBottom() + Math.round(240.0f * f);
        for (int i2 = 0; i2 < this.binding.liveChartCard.getChildCount(); i2++) {
            View childAt2 = this.binding.liveChartCard.getChildAt(i2);
            if (childAt2.getVisibility() != 8) {
                ViewGroup.MarginLayoutParams marginLayoutParams2 = (ViewGroup.MarginLayoutParams) childAt2.getLayoutParams();
                paddingTop2 += marginLayoutParams2.topMargin + marginLayoutParams2.bottomMargin;
                if (childAt2 != this.binding.livePlotArea) {
                    paddingTop2 += childAt2.getMeasuredHeight();
                }
            }
        }
        int iMax = Math.max(paddingTop2, this.binding.overviewScroll.getHeight() - paddingTop);
        ViewGroup.LayoutParams layoutParams = this.binding.liveChartCard.getLayoutParams();
        if (layoutParams.height != iMax) {
            layoutParams.height = iMax;
            this.binding.liveChartCard.setLayoutParams(layoutParams);
        }
    }

    private void fitRecognitionHero(float f) {
        LinearLayout linearLayout = this.binding.activityHero;
        if (linearLayout.getWidth() <= 0) {
            return;
        }
        int iRound = Math.round(Math.min(320.0f, Math.max(220.0f, linearLayout.getWidth() / f)) * f);
        ViewGroup.LayoutParams layoutParams = this.binding.ivCurrentAction.getLayoutParams();
        if (layoutParams.height != iRound) {
            layoutParams.height = iRound;
            this.binding.ivCurrentAction.setLayoutParams(layoutParams);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$0() {
        if (this.binding == null || this.pendingAction.isEmpty()) {
            return;
        }
        if (SystemClock.elapsedRealtime() - this.pendingLastPacketAt > 700) {
            this.pendingAction = "";
            this.displayedAction = ActivityStateFilter.TRANSITION;
        } else {
            this.displayedAction = this.pendingAction;
            this.pendingAction = "";
        }
        scheduleResultRender();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$1() {
        this.resultRenderPending = false;
        if (this.binding == null || !isResumed() || isHidden()) {
            return;
        }
        updateCurrentActionUi(visibleAction());
        updateRecognitionHint();
        refreshRecognitionPopup();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$10(SessionSaveManager.Result result) {
        if (result == null || !result.success) {
            return;
        }
        showRecognitionHistory();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$11(View view) {
        toggleRecognition();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$3(View view) {
        openSettings();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$4(View view) {
        this.recognitionChart = true;
        this.chartMode = R.id.chipBoth;
        updateChartMode();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$5(View view) {
        this.recognitionChart = false;
        this.chartMode = R.id.chipBoth;
        updateChartMode();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$6(Boolean bool) {
        updateRecognitionUi();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$7(Boolean bool) {
        updateRecognitionUi();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$8(Boolean bool) {
        updateRecognitionUi();
        if (Boolean.TRUE.equals(bool)) {
            return;
        }
        this.lastRecentSignature = "";
        showRecognitionHistory();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$9(AppState appState, RecognitionResult recognitionResult) {
        if (recognitionResult == null) {
            return;
        }
        this.currentResult = recognitionResult;
        presentAction(recognitionResult);
        scheduleResultRender();
        refreshLiveHistoryIfChanged(appState);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ boolean lambda$showChartModes$2(MenuItem menuItem) {
        this.chartMode = menuItem.getItemId();
        updateChartMode();
        return true;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$toggleRecognition$13() {
        this.commandPending = false;
        if (this.binding != null) {
            this.binding.btnOverviewStart.setEnabled(true);
            refreshRecognitionPopup();
        }
    }

    private void openSettings() {
        dismissRecognitionPopup();
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).openDeviceScreen();
        }
    }

    private void presentAction(RecognitionResult recognitionResult) {
        String strNormalize = ActivityStateFilter.normalize(recognitionResult.label);
        if (!ActivityStateFilter.isCollectable(strNormalize)) {
            this.handler.removeCallbacks(this.finishActionTransition);
            this.pendingAction = "";
            this.displayedAction = recognitionResult.label;
        } else {
            if (strNormalize.equals(this.displayedAction)) {
                this.handler.removeCallbacks(this.finishActionTransition);
                this.pendingAction = "";
                return;
            }
            this.pendingLastPacketAt = SystemClock.elapsedRealtime();
            if (strNormalize.equals(this.pendingAction)) {
                return;
            }
            this.handler.removeCallbacks(this.finishActionTransition);
            this.pendingAction = strNormalize;
            this.handler.postDelayed(this.finishActionTransition, 500L);
        }
    }

    private TextView recentLabel(String str, int i, int i2) {
        TextView textView = new TextView(requireContext());
        textView.setText(str);
        textView.setTextSize(i);
        textView.setIncludeFontPadding(false);
        textView.setTextColor(ContextCompat.getColor(requireContext(), i2));
        return textView;
    }

    private void refreshLiveHistoryIfChanged(AppState appState) {
        if (this.binding == null || appState.getRecognitionStartEpochMs() <= 0) {
            return;
        }
        StringBuilder sbAppend = new StringBuilder().append(appState.getRecognitionStartEpochMs());
        for (RecognizedAction recognizedAction : appState.recognitionActions()) {
            sbAppend.append('|').append(recognizedAction.label).append(':').append(recognizedAction.occurrences);
        }
        String string = sbAppend.toString();
        if (string.equals(this.lastRecentSignature)) {
            return;
        }
        this.lastRecentSignature = string;
        showRecognitionHistory();
    }

    private void refreshRecognitionPopup() {
        if (this.binding == null) {
            return;
        }
        Fragment fragmentFindFragmentByTag = getChildFragmentManager().findFragmentByTag("recognition_popup");
        if (fragmentFindFragmentByTag instanceof RecognitionDialogFragment) {
            ((RecognitionDialogFragment) fragmentFindFragmentByTag).refresh();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void renderRecognizedActions() {
        if (this.binding == null) {
            return;
        }
        List<RecognizedAction> listRecognitionActions = AppState.get().recognitionActions();
        RecognitionItem recognitionItem = new RecognitionItem();
        long recognitionStartEpochMs = AppState.get().getRecognitionStartEpochMs();
        int i = 0;
        if (recognitionStartEpochMs > 0) {
            recognitionItem.startTime = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(new Date(recognitionStartEpochMs));
        } else {
            List<RecognitionItem> list = this.savedRecognitions;
            if (!list.isEmpty()) {
                recognitionItem = list.get(0);
                listRecognitionActions = recognitionItem.actions;
            }
        }
        StringBuilder sb = new StringBuilder(recognitionItem.startTime);
        for (RecognizedAction recognizedAction : listRecognitionActions) {
            sb.append(recognizedAction.label).append(recognizedAction.occurrences).append(recognizedAction.firstOffsetMs);
            Iterator<RecognizedAction.Occurrence> it = recognizedAction.intervals.iterator();
            while (it.hasNext()) {
                sb.append(':').append(it.next().startOffsetMs);
            }
        }
        float f = 0.0f;
        if (sb.toString().equals(this.summarySignature) && this.binding.recognizedActionsList.getChildCount() > 0) {
            for (int i2 = 0; i2 < listRecognitionActions.size(); i2++) {
                LinearLayout linearLayout = (LinearLayout) this.binding.recognizedActionsList.getChildAt(i2);
                float fAverageConfidence = listRecognitionActions.get(i2).averageConfidence();
                setTextIfChanged((TextView) linearLayout.getChildAt(2), fAverageConfidence < 0.0f ? "—" : String.format(Locale.getDefault(), "%.1f%%", Float.valueOf(fAverageConfidence)));
            }
            return;
        }
        this.summarySignature = sb.toString();
        this.binding.recognizedActionsList.removeAllViews();
        if (listRecognitionActions.isEmpty()) {
            this.binding.recognizedActionsList.addView(recentLabel(AppText.t("Chưa có hành động trong phiên"), 12, R.color.text_secondary));
            return;
        }
        float f2 = getResources().getDisplayMetrics().density;
        for (RecognizedAction recognizedAction2 : listRecognitionActions) {
            ActivityPresentation.Item itemForLabel = ActivityPresentation.forLabel(recognizedAction2.label);
            float f3 = f;
            LinearLayout linearLayout2 = new LinearLayout(requireContext());
            linearLayout2.setGravity(16);
            linearLayout2.setPadding(i, (int) (f2 * 7.0f), i, (int) (f2 * 7.0f));
            ImageView imageView = new ImageView(requireContext());
            imageView.setBackgroundResource(itemForLabel.background);
            imageView.setContentDescription(itemForLabel.title());
            AnimatedActionIcon.show(imageView, itemForLabel.icon);
            List<RecognizedAction> list2 = listRecognitionActions;
            linearLayout2.addView(imageView, new LinearLayout.LayoutParams((int) (f2 * 40.0f), (int) (f2 * 40.0f)));
            LinearLayout linearLayout3 = new LinearLayout(requireContext());
            linearLayout3.setOrientation(1);
            long j = recognitionStartEpochMs;
            linearLayout3.setPadding((int) (10.0f * f2), 0, (int) (6.0f * f2), 0);
            linearLayout3.addView(recentLabel(itemForLabel.title() + " · " + recognizedAction2.occurrences + AppText.t(" lần"), 13, itemForLabel.color));
            linearLayout3.addView(recentLabel(RecognitionTimeFormatter.intervals(recognitionItem, recognizedAction2), 11, R.color.text_secondary));
            RecognitionItem recognitionItem2 = recognitionItem;
            linearLayout2.addView(linearLayout3, new LinearLayout.LayoutParams(0, -2, 1.0f));
            float fAverageConfidence2 = recognizedAction2.averageConfidence();
            linearLayout2.addView(recentLabel(fAverageConfidence2 < f3 ? "—" : String.format(Locale.getDefault(), "%.1f%%", Float.valueOf(fAverageConfidence2)), 12, itemForLabel.color));
            this.binding.recognizedActionsList.addView(linearLayout2);
            f = f3;
            recognitionItem = recognitionItem2;
            listRecognitionActions = list2;
            recognitionStartEpochMs = j;
            i = 0;
        }
    }

    private void resetLiveCharts(long j) {
        this.liveSession = j;
        this.sessionStartRealtime = SystemClock.elapsedRealtime();
        this.imuTimeline.reset(this.sessionStartRealtime, -1.0d);
        this.livePoints.clear();
        this.elapsedMs = 0L;
        this.lastConfidenceAt = 0L;
        this.lastImuAt = 0L;
        this.lastPacketAt = 0L;
        this.predictionCount = 0;
        this.receivedHz = 0.0f;
        this.rateWindowStart = 0L;
        this.rateSamples = 0L;
        this.matcher.reset();
        this.binding.recognitionSensorChart.clear();
        this.binding.matchComment.setText(AppText.t("Chờ dữ liệu để so sánh"));
        this.binding.liveConfidenceChart.clear();
        this.binding.liveImuChart.setPoints(this.livePoints);
    }

    private void scheduleResultRender() {
        if (this.binding == null || this.resultRenderPending || !isResumed() || isHidden()) {
            return;
        }
        this.resultRenderPending = true;
        this.binding.getRoot().postOnAnimation(this.renderResult);
    }

    private static long sessionStart(RecognitionItem recognitionItem) {
        try {
            Date date = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).parse(recognitionItem.startTime);
            if (date == null) {
                return 0L;
            }
            return date.getTime();
        } catch (Exception e) {
            return 0L;
        }
    }

    private static void setTextIfChanged(TextView textView, CharSequence charSequence) {
        if (TextUtils.equals(textView.getText(), charSequence)) {
            return;
        }
        textView.setText(charSequence);
    }

    private static String shortElapsed(long j) {
        long jMax = Math.max(0L, j) / 1000;
        return String.format(Locale.getDefault(), "%02d:%02d", Long.valueOf(jMax / 60), Long.valueOf(jMax % 60));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showChartModes(View view) {
        PopupMenu popupMenu = new PopupMenu(requireContext(), view);
        popupMenu.inflate(R.menu.live_chart_modes);
        popupMenu.getMenu().removeItem(R.id.chipConfidence);
        MenuItem menuItemFindItem = popupMenu.getMenu().findItem(this.chartMode);
        if (menuItemFindItem != null) {
            menuItemFindItem.setChecked(true);
        }
        popupMenu.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() { // from class: com.ssalab.logger.ui.overview.OverviewFragment$$ExternalSyntheticLambda12
            @Override // androidx.appcompat.widget.PopupMenu.OnMenuItemClickListener
            public final boolean onMenuItemClick(MenuItem menuItem) {
                return OverviewFragment.this.lambda$showChartModes$2(menuItem);
            }
        });
        popupMenu.show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showHelpMenu(View view) {
        UserGuide.center(requireContext());
    }

    private void showRecognitionHistory() {
        if (this.binding == null) {
            return;
        }
        ArrayList arrayList = new ArrayList();
        AppState appState = AppState.get();
        long recognitionStartEpochMs = appState.getRecognitionStartEpochMs();
        if (recognitionStartEpochMs > 0) {
            RecognitionItem recognitionItem = new RecognitionItem();
            recognitionItem.detailsCaptured = true;
            recognitionItem.startTime = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(new Date(recognitionStartEpochMs));
            recognitionItem.actions = appState.recognitionActions();
            appendStates(arrayList, recognitionItem, true, recognitionStartEpochMs);
        }
        this.savedRecognitions = new LocalSessionStore(requireContext()).getRecognitions();
        for (RecognitionItem recognitionItem2 : this.savedRecognitions) {
            appendStates(arrayList, recognitionItem2, false, sessionStart(recognitionItem2));
        }
        arrayList.sort(new Comparator() { // from class: com.ssalab.logger.ui.overview.OverviewFragment$$ExternalSyntheticLambda8
            @Override // java.util.Comparator
            public final int compare(Object obj, Object obj2) {
                return Long.compare(((OverviewFragment.RecentState) obj2).sortTime, ((OverviewFragment.RecentState) obj).sortTime);
            }
        });
        this.binding.recognitionHistoryList.removeAllViews();
        this.binding.recognitionHistoryEmpty.setVisibility(arrayList.isEmpty() ? 0 : 8);
        this.binding.recognitionHistoryScroll.setVisibility(arrayList.isEmpty() ? 8 : 0);
        this.binding.recognitionHistoryIndicator.setVisibility(arrayList.isEmpty() ? 8 : 0);
        float f = getResources().getDisplayMetrics().density;
        int i = 0;
        while (i < Math.min(40, arrayList.size())) {
            addRecentState((RecentState) arrayList.get(i), f, i == 0);
            i++;
        }
        this.binding.recognitionHistoryIndicator.invalidate();
        renderRecognizedActions();
    }

    private void showRecognitionPopup() {
        if (isAdded() && !getChildFragmentManager().isStateSaved() && getChildFragmentManager().findFragmentByTag("recognition_popup") == null) {
            new RecognitionDialogFragment().showNow(getChildFragmentManager(), "recognition_popup");
        }
    }

    private void updateChartMode() {
        String str;
        if (this.binding == null) {
            return;
        }
        int i = this.chartMode;
        if (i != R.id.chipAccel && i != R.id.chipGyro && i != R.id.chipConfidence) {
            int i2 = R.id.chipBoth;
            this.chartMode = i2;
            i = i2;
        }
        int i3 = 1;
        boolean z = i == R.id.chipConfidence;
        if (z) {
            str = "Tin cậy";
        } else if (i == R.id.chipAccel) {
            str = "Gia tốc";
        } else {
            str = i == R.id.chipGyro ? "Con quay" : "Cả hai";
        }
        String strT = AppText.t(str);
        this.binding.btnChartMode.setText(strT);
        this.binding.btnChartMode.setContentDescription(AppText.t("Chọn biểu đồ. Đang xem ") + (i == R.id.chipBoth ? AppText.t("cả hai cảm biến") : strT));
        int i4 = 8;
        this.binding.liveConfidenceChart.setVisibility((this.recognitionChart || !z) ? 8 : 0);
        this.binding.recognitionSensorChart.setVisibility(this.recognitionChart ? 0 : 8);
        this.binding.btnChartMode.setVisibility(this.recognitionChart ? 8 : 0);
        this.binding.tabRecognition.setChecked(this.recognitionChart);
        this.binding.tabSensors.setChecked(!this.recognitionChart);
        LiveImuChartView liveImuChartView = this.binding.liveImuChart;
        if (!z && !this.recognitionChart) {
            i4 = 0;
        }
        liveImuChartView.setVisibility(i4);
        LiveImuChartView liveImuChartView2 = this.binding.liveImuChart;
        if (i != R.id.chipAccel) {
            i3 = i == R.id.chipGyro ? 2 : 0;
        }
        liveImuChartView2.setMode(i3);
        updateSessionStatus();
    }

    private void updateCurrentActionUi(String str) {
        int i;
        String str2 = str == null ? "" : str;
        if (this.binding == null || Objects.equals(this.lastRenderedAction, str2)) {
            return;
        }
        this.lastRenderedAction = str2;
        ActivityPresentation.Item itemForLabel = ActivityPresentation.forLabel(str2);
        int i2 = itemForLabel.icon;
        int i3 = itemForLabel.background;
        String strTitle = itemForLabel.title();
        String strT = itemForLabel == ActivityPresentation.WAITING ? AppText.t("Chờ bắt đầu phiên") : itemForLabel.label;
        if (!strTitle.contentEquals(this.binding.tvCurrentAction.getText())) {
            this.binding.tvCurrentAction.setText(strTitle);
        }
        this.binding.tvCurrentActionEnglish.setText(strT);
        this.currentActionIcon = i2;
        this.currentActionBackground = i3;
        AnimatedActionIcon.show(this.binding.ivCurrentAction, i2);
        this.binding.ivCurrentAction.setBackgroundResource(i3);
        boolean zEquals = ActivityStateFilter.TRANSITION.equals(ActivityStateFilter.normalize(str2));
        boolean zEquals2 = ActivityStateFilter.FALLING.equals(ActivityStateFilter.normalize(str2));
        LinearLayout linearLayout = this.binding.activitySummaryCard;
        if (zEquals2) {
            i = R.drawable.bg_recognition_fall;
        } else {
            i = zEquals ? R.drawable.bg_recognition_transition : R.drawable.bg_glass_card_focus;
        }
        linearLayout.setBackgroundResource(i);
        this.binding.tvCurrentAction.setTextColor(ContextCompat.getColor(requireContext(), zEquals2 ? R.color.red_status : R.color.text_primary));
        refreshRecognitionPopup();
    }

    private void updateRecognitionHint() {
        String strT;
        if (this.binding == null) {
            return;
        }
        AppState appState = AppState.get();
        boolean zEquals = Boolean.TRUE.equals(appState.connected().getValue());
        boolean z = zEquals && Boolean.TRUE.equals(appState.recognizing().getValue());
        boolean z2 = z && this.currentResult.receivedAtMs >= 0 && SystemClock.elapsedRealtime() - this.currentResult.receivedAtMs > 2000;
        int i = R.color.text_secondary;
        if (!zEquals) {
            strT = AppText.t("Kết nối cảm biến để bắt đầu theo dõi.");
        } else if (Boolean.TRUE.equals(appState.recording().getValue())) {
            strT = AppText.t("Bạn đang thu dữ liệu. Dừng thu để nhận diện.");
        } else if (!z) {
            strT = AppText.t(this.liveSession > 0 ? "Phiên đã dừng. Bắt đầu để theo dõi tiếp." : "Đeo chắc cảm biến, rồi nhấn Bắt đầu.");
        } else if (z2) {
            strT = AppText.t("Kết quả đã cũ · Kiểm tra tín hiệu thiết bị.");
            i = R.color.orange;
        } else if (this.pendingAction.isEmpty()) {
            switch (this.currentResult.reason) {
                case CONFIRMING:
                    strT = AppText.t("Đang xác nhận hoạt động mới…");
                    i = R.color.orange;
                    break;
                case UNCERTAIN:
                    strT = AppText.t("Chưa đủ chắc chắn để xác định hoạt động.");
                    i = R.color.orange;
                    break;
                case MODEL_TRANSITION:
                    strT = AppText.t("Thiết bị nhận diện giai đoạn chuyển động.");
                    break;
                case FALL_HELD:
                    strT = AppText.t("Vừa ghi nhận ngã · Đang xác nhận chuyển động tiếp theo.");
                    i = R.color.red_status;
                    break;
                case STABLE:
                    strT = ActivityStateFilter.FALLING.equals(this.currentResult.label) ? AppText.t("Đã nhận diện Ngã · Điện thoại rung đến khi đổi trạng thái.") : this.currentResult.confidencePercent < 0.0f ? AppText.t("Đang theo dõi · Thiết bị chưa gửi độ tin cậy.") : AppText.t("Đã xác nhận · Tiếp tục theo dõi chuyển động.");
                    if (ActivityStateFilter.FALLING.equals(this.currentResult.label)) {
                        i = R.color.red_status;
                    }
                    break;
                default:
                    strT = AppText.t("Đang chờ kết quả từ cảm biến…");
                    break;
            }
        } else {
            strT = AppText.t("Đang chuyển trạng thái…");
            i = R.color.orange;
        }
        setTextIfChanged(this.binding.tvRecognitionHint, strT);
        int color = ContextCompat.getColor(requireContext(), i);
        if (this.binding.tvRecognitionHint.getCurrentTextColor() != color) {
            this.binding.tvRecognitionHint.setTextColor(color);
        }
        boolean z3 = this.pendingAction.isEmpty() && !z2 && RecognitionResult.validPercent(this.currentResult.confidencePercent);
        setTextIfChanged(this.binding.tvConfidence, z3 ? String.format(Locale.getDefault(), "%.0f%%", Float.valueOf(this.currentResult.confidencePercent)) : "—");
        String strT2 = z3 ? AppText.t("Độ tin cậy ") + ((Object) this.binding.tvConfidence.getText()) : AppText.t("Chưa có độ tin cậy cho kết quả hiện tại");
        if (TextUtils.equals(this.binding.tvConfidence.getContentDescription(), strT2)) {
            return;
        }
        this.binding.tvConfidence.setContentDescription(strT2);
    }

    private void updateRecognitionUi() {
        String str;
        int i;
        if (this.binding == null) {
            return;
        }
        AppState appState = AppState.get();
        boolean zEquals = Boolean.TRUE.equals(appState.connected().getValue());
        boolean zEquals2 = Boolean.TRUE.equals(appState.recognizing().getValue());
        boolean zEquals3 = Boolean.TRUE.equals(appState.recording().getValue());
        this.binding.statusDot.setActivated(zEquals);
        this.binding.tvRecognitionState.setText(AppText.t(zEquals ? "Sẵn sàng" : "Chưa sẵn sàng"));
        this.binding.tvRecognitionState.setTextColor(ContextCompat.getColor(requireContext(), zEquals ? R.color.green_status : R.color.red_status));
        this.binding.tvRecognitionState.setBackgroundResource(zEquals ? R.drawable.bg_live_badge : R.drawable.bg_live_badge_offline);
        this.binding.deviceShortcut.setContentDescription(AppText.t(zEquals ? "Thiết bị đã kết nối. Mở Cài đặt" : "Chưa kết nối thiết bị. Mở Cài đặt"));
        MaterialButton materialButton = this.binding.btnOverviewStart;
        if (!zEquals) {
            str = "Kết nối thiết bị";
        } else if (zEquals3) {
            str = "Xem phiên thu dữ liệu";
        } else {
            str = zEquals2 ? "Dừng và lưu phiên" : "Bắt đầu nhận diện";
        }
        materialButton.setText(AppText.t(str));
        MaterialButton materialButton2 = this.binding.btnOverviewStart;
        if (zEquals) {
            i = zEquals2 ? R.drawable.ic_stop_outline : R.drawable.ic_play_outline;
        } else {
            i = R.drawable.ic_nav_device;
        }
        materialButton2.setIconResource(i);
        this.binding.btnOverviewStart.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), zEquals2 ? R.color.surface_variant : R.color.primary)));
        this.binding.btnOverviewStart.setTextColor(ContextCompat.getColor(requireContext(), zEquals2 ? R.color.text_primary : R.color.on_primary));
        this.binding.btnOverviewStart.setIconTint(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), zEquals2 ? R.color.text_primary : R.color.on_primary)));
        updateSessionStatus();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void updateSessionStatus() {
        String str;
        boolean z;
        String str2;
        String strT;
        boolean zIsEmpty;
        String str3;
        String strT2;
        String str4;
        if (this.binding == null) {
            return;
        }
        AppState appState = AppState.get();
        boolean zEquals = Boolean.TRUE.equals(appState.connected().getValue());
        boolean z2 = zEquals && Boolean.TRUE.equals(appState.recognizing().getValue());
        if (z2 && appState.getRecognitionStartEpochMs() > 0) {
            if (this.liveSession != appState.getRecognitionStartEpochMs()) {
                resetLiveCharts(appState.getRecognitionStartEpochMs());
            }
            this.elapsedMs = Math.max(0L, SystemClock.elapsedRealtime() - this.sessionStartRealtime);
        }
        this.binding.liveImuChart.setPlayback(this.sessionStartRealtime, this.elapsedMs, z2, isResumed() && !isHidden());
        long j = this.elapsedMs / 1000;
        String str5 = j >= 3600 ? String.format(Locale.getDefault(), "%d:%02d:%02d", Long.valueOf(j / 3600), Long.valueOf((j / 60) % 60), Long.valueOf(j % 60)) : String.format(Locale.getDefault(), "%02d:%02d", Long.valueOf(j / 60), Long.valueOf(j % 60));
        setTextIfChanged(this.binding.tvSessionDuration, str5);
        this.binding.tvSessionDuration.setContentDescription(AppText.t("Thời gian phiên ") + str5 + ". " + this.predictionCount + AppText.t(" kết quả nhận diện."));
        this.binding.getRoot().setKeepScreenOn(z2 && isResumed() && !isHidden());
        long jElapsedRealtime = SystemClock.elapsedRealtime();
        boolean z3 = this.currentResult.reason != RecognitionResult.Reason.WAITING;
        boolean z4 = z2 && z3 && jElapsedRealtime - this.currentResult.receivedAtMs <= 2000;
        TextView textView = this.binding.tvActionCaption;
        if (z4) {
            str = "HOẠT ĐỘNG HIỆN TẠI";
        } else if (z3) {
            str = "KẾT QUẢ GẦN NHẤT";
        } else {
            str = z2 ? "ĐANG NHẬN DIỆN" : "HOẠT ĐỘNG CỦA BẠN";
        }
        setTextIfChanged(textView, AppText.t(str));
        if (!z3) {
            TextView textView2 = this.binding.tvCurrentActionEnglish;
            if (zEquals) {
                str4 = z2 ? "Đang chờ kết quả…" : "Nhấn bắt đầu để theo dõi";
            } else {
                str4 = "Kết nối để bắt đầu";
            }
            textView2.setText(AppText.t(str4));
        }
        long j2 = this.chartMode == R.id.chipConfidence ? this.lastConfidenceAt : this.lastImuAt;
        int i = R.color.text_secondary;
        if (zEquals) {
            z = zEquals;
            if (!z2) {
                strT = AppText.t(this.liveSession > 0L ? "Đã dừng · Phiên gần nhất" : "Bắt đầu để xem tín hiệu");
            } else if (j2 == 0L) {
                strT = AppText.t(this.chartMode == R.id.chipConfidence ? "Chờ kết quả nhận diện…" : "Chờ dữ liệu cảm biến…");
            } else if (jElapsedRealtime - j2 > 2000) {
                strT = AppText.t("Thiếu tín hiệu · Kiểm tra thiết bị");
                i = R.color.orange;
            } else {
                if (this.chartMode == R.id.chipConfidence) {
                    strT = AppText.t("Trực tiếp · 30 giây gần nhất");
                } else if (this.receivedHz > 0.0f) {
                    strT = String.format(Locale.getDefault(), AppText.t(this.receivedHz < 10.0f ? "IMU · %.0f mẫu/s · thiết bị gửi chậm" : "IMU trực tiếp · %.0f mẫu/s"), Float.valueOf(this.receivedHz));
                } else {
                    strT = AppText.t("IMU trực tiếp · Đang đo nhịp");
                }
                i = R.color.green_status;
            }
        } else {
            z = zEquals;
            strT = AppText.t(this.liveSession > 0 ? "Mất kết nối · Phiên đã dừng" : "Kết nối thiết bị để xem");
            i = R.color.red_status;
        }
        setTextIfChanged(this.binding.tvLiveStatus, strT);
        this.binding.tvLiveStatus.setTextColor(ContextCompat.getColor(requireContext(), i));
        if (this.chartMode == R.id.chipConfidence) {
            zIsEmpty = this.lastConfidenceAt == 0L;
        } else {
            zIsEmpty = this.livePoints.isEmpty();
        }
        this.binding.chartEmptyState.setVisibility(zIsEmpty ? 0 : 8);
        TextView textView3 = this.binding.tvChartEmptyTitle;
        if (z) {
            str3 = !z2 ? "Sẵn sàng theo từng chuyển động" : "Đang chờ tín hiệu đầu tiên";
        } else {
            str3 = "Kết nối để theo dõi";
        }
        setTextIfChanged(textView3, AppText.t(str3));
        TextView textView4 = this.binding.tvChartEmptyHint;
        if (!z) {
            strT2 = AppText.t("Chạm Kết nối thiết bị ở trên để bắt đầu.");
        } else if (z2) {
            strT2 = this.chartMode == R.id.chipConfidence ? AppText.t("Thiết bị cần gửi kết quả kèm độ tin cậy.") : AppText.t("Giữ cảm biến kết nối; biểu đồ sẽ hiện khi có dữ liệu.");
        } else {
            strT2 = AppText.t("Nhấn Bắt đầu nhận diện. Gia tốc và con quay sẽ xuất hiện tại đây.");
        }
        setTextIfChanged(textView4, strT2);
        updateRecognitionHint();
        refreshRecognitionPopup();
    }

    private String visibleAction() {
        if (this.pendingAction.isEmpty()) {
            return this.displayedAction.isEmpty() ? this.currentResult.label : this.displayedAction;
        }
        return ActivityStateFilter.TRANSITION;
    }

    void bindRecognitionPopup(DialogRecognitionBinding dialogRecognitionBinding) {
        int i;
        if (this.binding == null) {
            return;
        }
        if (!TextUtils.equals(this.binding.tvCurrentAction.getText(), dialogRecognitionBinding.tvPopupAction.getText())) {
            dialogRecognitionBinding.tvPopupAction.setText(this.binding.tvCurrentAction.getText());
        }
        AnimatedActionIcon.show(dialogRecognitionBinding.ivPopupAction, this.currentActionIcon);
        dialogRecognitionBinding.ivPopupAction.setImageTintList(null);
        dialogRecognitionBinding.ivPopupAction.setBackgroundResource(this.currentActionBackground);
        setTextIfChanged(dialogRecognitionBinding.tvPopupEnglish, this.binding.tvCurrentActionEnglish.getText());
        setTextIfChanged(dialogRecognitionBinding.tvPopupHint, this.binding.tvRecognitionHint.getText());
        dialogRecognitionBinding.tvPopupHint.setTextColor(this.binding.tvRecognitionHint.getTextColors());
        setTextIfChanged(dialogRecognitionBinding.tvPopupConfidence, this.binding.tvConfidence.getText());
        dialogRecognitionBinding.tvPopupAction.setTextColor(this.binding.tvCurrentAction.getTextColors());
        setTextIfChanged(dialogRecognitionBinding.tvPopupDuration, this.binding.tvSessionDuration.getText());
        setTextIfChanged(dialogRecognitionBinding.btnPopupRecognition, this.binding.btnOverviewStart.getText());
        dialogRecognitionBinding.btnPopupRecognition.setTextColor(this.binding.btnOverviewStart.getTextColors());
        dialogRecognitionBinding.btnPopupRecognition.setBackgroundTintList(this.binding.btnOverviewStart.getBackgroundTintList());
        dialogRecognitionBinding.btnPopupRecognition.setEnabled(!this.commandPending);
        boolean zEquals = Boolean.TRUE.equals(AppState.get().connected().getValue());
        boolean z = zEquals && Boolean.TRUE.equals(AppState.get().recognizing().getValue());
        setTextIfChanged(dialogRecognitionBinding.tvPopupState, zEquals ? this.binding.tvActionCaption.getText() : AppText.t("CHƯA KẾT NỐI THIẾT BỊ"));
        TextView textView = dialogRecognitionBinding.tvPopupState;
        Context contextRequireContext = requireContext();
        if (zEquals) {
            i = z ? R.color.primary : R.color.text_secondary;
        } else {
            i = R.color.red_status;
        }
        textView.setTextColor(ContextCompat.getColor(contextRequireContext, i));
        dialogRecognitionBinding.getRoot().setKeepScreenOn(z && isResumed() && !isHidden());
    }

    @Override // androidx.fragment.app.Fragment
    public View onCreateView(LayoutInflater layoutInflater, ViewGroup viewGroup, Bundle bundle) {
        this.binding = FragmentOverviewBinding.inflate(layoutInflater, viewGroup, false);
        return this.binding.getRoot();
    }

    @Override // androidx.fragment.app.Fragment
    public void onDestroyView() {
        BleManager.get(requireContext()).removePersistentListener(this);
        this.handler.removeCallbacksAndMessages(null);
        this.pendingAction = "";
        this.displayedAction = "";
        this.commandPending = false;
        if (this.binding != null) {
            this.binding.getRoot().removeCallbacks(this.renderResult);
        }
        this.resultRenderPending = false;
        if (this.binding != null) {
            this.binding.overviewScroll.getViewTreeObserver().removeOnGlobalLayoutListener(this.fitDashboard);
        }
        if (this.binding != null) {
            this.binding.getRoot().setKeepScreenOn(false);
        }
        this.lastRenderedAction = null;
        super.onDestroyView();
        this.binding = null;
    }

    @Override // androidx.fragment.app.Fragment
    public void onHiddenChanged(boolean z) {
        super.onHiddenChanged(z);
        if (z) {
            dismissRecognitionPopup();
        } else {
            scheduleResultRender();
            showRecognitionHistory();
        }
        if (this.binding != null) {
            updateSessionStatus();
        }
    }

    @Override // com.ssalab.logger.ble.BleManager.Listener
    public void onImuBatch(List<ImuSample> list, long j) {
        List<ImuSample> list2 = list;
        AppState appState = AppState.get();
        if (this.binding != null && Boolean.TRUE.equals(appState.connected().getValue()) && Boolean.TRUE.equals(appState.recognizing().getValue())) {
            long recognitionStartEpochMs = appState.getRecognitionStartEpochMs();
            long j2 = 0;
            if (recognitionStartEpochMs <= 0) {
                return;
            }
            if (this.liveSession != recognitionStartEpochMs) {
                resetLiveCharts(recognitionStartEpochMs);
            }
            if (j < this.sessionStartRealtime) {
                return;
            }
            boolean zIsEmpty = this.livePoints.isEmpty();
            if (list2.isEmpty()) {
                return;
            }
            float[] map = this.imuTimeline.map(list2, j);
            int i = 0;
            while (i < list2.size()) {
                ImuSample imuSample = list2.get(i);
                SensorPatternMatcher.Result resultAccept = this.matcher.accept(imuSample, this.currentResult, j);
                long j3 = j2;
                this.binding.recognitionSensorChart.append(map[i], imuSample, this.currentResult.label, resultAccept.green);
                if (resultAccept.updated) {
                    this.binding.matchComment.setText(resultAccept.text);
                    this.binding.matchComment.setTextColor(ContextCompat.getColor(requireContext(), resultAccept.green ? R.color.green_status : R.color.text_secondary));
                }
                this.livePoints.add(new ImuChartStore.Point(map[i], imuSample.ax, imuSample.ay, imuSample.az, imuSample.gx, imuSample.gy, imuSample.gz));
                i++;
                list2 = list;
                j2 = j3;
            }
            long j4 = j2;
            if (this.rateWindowStart == j4) {
                this.rateWindowStart = j;
            }
            this.rateSamples += (long) list.size();
            long j5 = j - this.rateWindowStart;
            if (j5 >= 1000) {
                this.receivedHz = (this.rateSamples * 1000.0f) / j5;
                this.rateSamples = j4;
                this.rateWindowStart = j;
            }
            this.lastImuAt = j;
            this.lastPacketAt = j;
            this.binding.liveImuChart.setPoints(this.livePoints);
            if (zIsEmpty) {
                updateSessionStatus();
            }
        }
    }

    @Override // com.ssalab.logger.ble.BleManager.Listener
    public void onImuSample(ImuSample imuSample, long j) {
        onImuBatch(Collections.singletonList(imuSample), j);
    }

    @Override // com.ssalab.logger.ble.BleManager.Listener
    public void onMessage(String str) {
        AppState appState = AppState.get();
        if (this.binding != null && Boolean.TRUE.equals(appState.connected().getValue()) && Boolean.TRUE.equals(appState.recognizing().getValue())) {
            long recognitionStartEpochMs = appState.getRecognitionStartEpochMs();
            if (recognitionStartEpochMs <= 0) {
                return;
            }
            if (this.liveSession != recognitionStartEpochMs) {
                resetLiveCharts(recognitionStartEpochMs);
            }
            this.elapsedMs = Math.max(0L, SystemClock.elapsedRealtime() - this.sessionStartRealtime);
            float f = this.elapsedMs / 1000.0f;
            try {
                if (str.startsWith("PREDICT:") || str.startsWith("PREDICT_STABLE:")) {
                    String[] strArrSplit = str.substring(str.startsWith("PREDICT_STABLE:") ? 15 : 8).split(",");
                    if (strArrSplit.length != 2 || strArrSplit[0].trim().isEmpty()) {
                        return;
                    }
                    float f2 = Float.parseFloat(strArrSplit[1].trim());
                    if (Float.isNaN(f2) || Float.isInfinite(f2) || f2 < 0.0f || f2 > 100.0f || ActivityStateFilter.normalize(strArrSplit[0]).isEmpty()) {
                        return;
                    }
                    this.predictionCount++;
                    long jElapsedRealtime = SystemClock.elapsedRealtime();
                    this.lastConfidenceAt = jElapsedRealtime;
                    this.lastPacketAt = jElapsedRealtime;
                    this.binding.liveConfidenceChart.append(f, f2);
                    if (this.predictionCount == 1) {
                        updateSessionStatus();
                    }
                }
            } catch (NumberFormatException e) {
            }
        }
    }

    @Override // androidx.fragment.app.Fragment
    public void onPause() {
        this.handler.removeCallbacks(this.refresh);
        if (this.binding != null) {
            this.binding.getRoot().setKeepScreenOn(false);
            this.binding.getRoot().removeCallbacks(this.renderResult);
            this.binding.liveImuChart.setPlayback(this.sessionStartRealtime, this.elapsedMs, Boolean.TRUE.equals(AppState.get().connected().getValue()) && Boolean.TRUE.equals(AppState.get().recognizing().getValue()), false);
        }
        this.resultRenderPending = false;
        super.onPause();
    }

    @Override // androidx.fragment.app.Fragment
    public void onResume() {
        super.onResume();
        showRecognitionHistory();
        scheduleResultRender();
        refreshRecognitionPopup();
        this.handler.removeCallbacks(this.refresh);
        this.handler.post(this.refresh);
    }

    @Override // androidx.fragment.app.Fragment
    /* JADX INFO: renamed from: onSaveInstanceState */
    public void onSaveInstanceState(Bundle bundle) {
        super.onSaveInstanceState(bundle);
        if (this.binding == null) {
            return;
        }
        bundle.putLong("liveSession", this.liveSession);
        bundle.putLong("sessionStartRealtime", this.sessionStartRealtime);
        bundle.putLong("elapsedMs", this.elapsedMs);
        bundle.putLong("lastPacketAt", this.lastPacketAt);
        bundle.putLong("lastImuAt", this.lastImuAt);
        bundle.putLong("lastConfidenceAt", this.lastConfidenceAt);
        bundle.putInt("predictionCount", this.predictionCount);
        bundle.putInt("chartMode", this.chartMode);
        bundle.putBoolean("recognitionChart", this.recognitionChart);
        bundle.putFloatArray("confidencePoints", this.binding.liveConfidenceChart.snapshot());
        float[] fArr = new float[this.livePoints.size() * 7];
        int i = 0;
        for (ImuChartStore.Point point : this.livePoints) {
            int i2 = i + 1;
            fArr[i] = point.t;
            int i3 = i2 + 1;
            fArr[i2] = point.ax;
            int i4 = i3 + 1;
            fArr[i3] = point.ay;
            int i5 = i4 + 1;
            fArr[i4] = point.az;
            int i6 = i5 + 1;
            fArr[i5] = point.gx;
            int i7 = i6 + 1;
            fArr[i6] = point.gy;
            fArr[i7] = point.gz;
            i = i7 + 1;
        }
        bundle.putFloatArray("imuPoints", fArr);
    }

    @Override // com.ssalab.logger.ble.BleManager.Listener
    public void onScanResults(List<ScanResult> list) {
    }

    @Override // com.ssalab.logger.ble.BleManager.Listener
    public void onStatus(String str) {
    }

    @Override // androidx.fragment.app.Fragment
    public void onViewCreated(View view, Bundle bundle) {
        if (bundle != null) {
            this.liveSession = bundle.getLong("liveSession");
            this.sessionStartRealtime = bundle.getLong("sessionStartRealtime");
            this.elapsedMs = bundle.getLong("elapsedMs");
            this.lastPacketAt = bundle.getLong("lastPacketAt");
            this.lastImuAt = bundle.getLong("lastImuAt");
            this.lastConfidenceAt = bundle.getLong("lastConfidenceAt");
            this.predictionCount = bundle.getInt("predictionCount");
            this.binding.liveConfidenceChart.restore(bundle.getFloatArray("confidencePoints"));
            float[] floatArray = bundle.getFloatArray("imuPoints");
            this.livePoints.clear();
            if (floatArray != null) {
                for (int i = 0; i + 6 < floatArray.length; i += 7) {
                    this.livePoints.add(new ImuChartStore.Point(floatArray[i], floatArray[i + 1], floatArray[i + 2], floatArray[i + 3], floatArray[i + 4], floatArray[i + 5], floatArray[i + 6]));
                }
            }
            this.chartMode = bundle.getInt("chartMode", R.id.chipBoth);
            this.recognitionChart = bundle.getBoolean("recognitionChart", false);
        }
        if (this.sessionStartRealtime <= 0 || this.sessionStartRealtime > SystemClock.elapsedRealtime()) {
            this.sessionStartRealtime = Math.max(0L, SystemClock.elapsedRealtime() - this.elapsedMs);
        }
        this.binding.liveImuChart.setPoints(this.livePoints);
        this.imuTimeline.reset(this.sessionStartRealtime, this.livePoints.isEmpty() ? -1.0d : this.livePoints.get(this.livePoints.size() - 1).t);
        final AppState appState = AppState.get();
        this.binding.btnQuickHelp.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.overview.OverviewFragment$$ExternalSyntheticLambda13
            @Override // android.view.View.OnClickListener
            public final void onClick(View view2) {
                OverviewFragment.this.showHelpMenu(view2);
            }
        });
        this.binding.deviceShortcut.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.overview.OverviewFragment$$ExternalSyntheticLambda15
            @Override // android.view.View.OnClickListener
            public final void onClick(View view2) {
                OverviewFragment.this.lambda$onViewCreated$3(view2);
            }
        });
        this.binding.overviewScroll.getViewTreeObserver().addOnGlobalLayoutListener(this.fitDashboard);
        this.binding.btnChartMode.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.overview.OverviewFragment$$ExternalSyntheticLambda16
            @Override // android.view.View.OnClickListener
            public final void onClick(View view2) {
                OverviewFragment.this.showChartModes(view2);
            }
        });
        this.binding.tabRecognition.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.overview.OverviewFragment$$ExternalSyntheticLambda1
            @Override // android.view.View.OnClickListener
            public final void onClick(View view2) {
                OverviewFragment.this.lambda$onViewCreated$4(view2);
            }
        });
        this.binding.tabSensors.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.overview.OverviewFragment$$ExternalSyntheticLambda2
            @Override // android.view.View.OnClickListener
            public final void onClick(View view2) {
                OverviewFragment.this.lambda$onViewCreated$5(view2);
            }
        });
        BleManager.get(requireContext()).addPersistentListener(this);
        appState.connected().observe(getViewLifecycleOwner(), new Observer() { // from class: com.ssalab.logger.ui.overview.OverviewFragment$$ExternalSyntheticLambda3
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                OverviewFragment.this.lambda$onViewCreated$6((Boolean) obj);
            }
        });
        appState.recording().observe(getViewLifecycleOwner(), new Observer() { // from class: com.ssalab.logger.ui.overview.OverviewFragment$$ExternalSyntheticLambda4
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                OverviewFragment.this.lambda$onViewCreated$7((Boolean) obj);
            }
        });
        appState.recognizing().observe(getViewLifecycleOwner(), new Observer() { // from class: com.ssalab.logger.ui.overview.OverviewFragment$$ExternalSyntheticLambda5
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                OverviewFragment.this.lambda$onViewCreated$8((Boolean) obj);
            }
        });
        appState.recognitionResult().observe(getViewLifecycleOwner(), new Observer() { // from class: com.ssalab.logger.ui.overview.OverviewFragment$$ExternalSyntheticLambda6
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                OverviewFragment.this.lambda$onViewCreated$9(appState, (RecognitionResult) obj);
            }
        });
        SessionSaveManager.get(requireContext()).notice().observe(getViewLifecycleOwner(), new Observer() { // from class: com.ssalab.logger.ui.overview.OverviewFragment$$ExternalSyntheticLambda7
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                OverviewFragment.this.lambda$onViewCreated$10((SessionSaveManager.Result) obj);
            }
        });
        this.binding.btnOverviewStart.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.overview.OverviewFragment$$ExternalSyntheticLambda14
            @Override // android.view.View.OnClickListener
            public final void onClick(View view2) {
                OverviewFragment.this.lambda$onViewCreated$11(view2);
            }
        });
        this.binding.recognitionHistoryIndicator.setScrollView(this.binding.recognitionHistoryScroll);
        updateChartMode();
        showRecognitionHistory();
        updateCurrentActionUi(visibleAction());
    }

    void toggleRecognition() {
        if (this.commandPending) {
            return;
        }
        AppState appState = AppState.get();
        BleManager bleManager = BleManager.get(requireContext());
        if (!bleManager.isConnected()) {
            openSettings();
            return;
        }
        if (Boolean.TRUE.equals(appState.recording().getValue())) {
            dismissRecognitionPopup();
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).openCollectionScreen();
                return;
            }
            return;
        }
        boolean zEquals = Boolean.TRUE.equals(appState.recognizing().getValue());
        this.commandPending = true;
        this.binding.btnOverviewStart.setEnabled(false);
        refreshRecognitionPopup();
        if (!bleManager.send(zEquals ? "STOP" : "VIEW")) {
            Snackbar.make(this.binding.getRoot(), AppText.t("Không gửi được lệnh. Hãy kiểm tra kết nối."), 0).show();
        } else if (zEquals) {
            this.elapsedMs = Math.max(0L, SystemClock.elapsedRealtime() - this.sessionStartRealtime);
            dismissRecognitionPopup();
        } else {
            long jCurrentTimeMillis = System.currentTimeMillis();
            resetLiveCharts(jCurrentTimeMillis);
            appState.setRecognitionStartEpochMs(jCurrentTimeMillis);
            appState.setRecognizing(true);
        }
        this.handler.postDelayed(new Runnable() { // from class: com.ssalab.logger.ui.overview.OverviewFragment$$ExternalSyntheticLambda0
            @Override // java.lang.Runnable
            public final void run() {
                OverviewFragment.this.lambda$toggleRecognition$13();
            }
        }, 350L);
    }
}
