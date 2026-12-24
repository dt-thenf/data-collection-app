package com.ssalab.logger.ui.overview;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.core.content.ContextCompat;
import com.ssalab.logger.MainActivity;
import com.ssalab.logger.R;
import com.ssalab.logger.ble.BleManager;
import com.ssalab.logger.data.AppState;
import com.ssalab.logger.data.LocalSessionStore;
import com.ssalab.logger.data.SessionSaveManager;
import com.ssalab.logger.data.ImuTimeline;
import com.ssalab.logger.data.ImuChartStore;
import com.ssalab.logger.data.RecognitionResult;
import com.ssalab.logger.data.ActivityStateFilter;
import com.ssalab.logger.data.ImuSample;
import com.ssalab.logger.ui.help.UserGuide;
import com.ssalab.logger.ui.ActivityPresentation;
import com.ssalab.logger.ui.AnimatedActionIcon;
import com.ssalab.logger.model.RecognitionItem;
import com.ssalab.logger.model.RecognizedAction;
import com.ssalab.logger.databinding.FragmentOverviewBinding;
import com.google.android.material.snackbar.Snackbar;
import java.util.Locale;
import com.ssalab.logger.databinding.DialogRecognitionBinding;

public class OverviewFragment extends Fragment implements BleManager.Listener {
    private FragmentOverviewBinding binding;
    private final LiveImuBuffer livePoints = new LiveImuBuffer();
    private final ImuTimeline imuTimeline = new ImuTimeline();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private long liveSession, sessionStartRealtime, lastPacketAt, lastImuAt, lastConfidenceAt, elapsedMs;
    private java.util.List<RecognitionItem> savedRecognitions=new java.util.ArrayList<>();
    private String summarySignature="";
    private boolean recognitionChart;
    private final SensorPatternMatcher matcher = new SensorPatternMatcher();
    private int chartMode = R.id.chipBoth;
    private long rateWindowStart, rateSamples;
    private float receivedHz;
    private int currentActionIcon = R.drawable.ic_action_recognition;
    private int currentActionBackground = R.drawable.bg_activity_recognition;
    private String lastRenderedAction;
    private String lastRecentSignature = "";
    private RecognitionResult currentResult = RecognitionResult.waiting();
    // Presentation-only transition; underlying fall alert is not delayed.
    private String displayedAction = "";
    private String pendingAction = "";
    private long pendingLastPacketAt;
    private final Runnable finishActionTransition = () -> {
        if (binding == null || pendingAction.isEmpty()) return;
        if (SystemClock.elapsedRealtime() - pendingLastPacketAt > 700) {
            pendingAction = "";
            displayedAction = ActivityStateFilter.TRANSITION;
        } else {
            displayedAction = pendingAction;
            pendingAction = "";
        }
        scheduleResultRender();
    };
    private void presentAction(RecognitionResult result) {
        String label = ActivityStateFilter.normalize(result.label);
        if (!ActivityStateFilter.isCollectable(label)) {
            handler.removeCallbacks(finishActionTransition);
            pendingAction = "";
            displayedAction = result.label;
            return;
        }
        if (label.equals(displayedAction)) {
            handler.removeCallbacks(finishActionTransition);
            pendingAction = "";
            return;
        }
        pendingLastPacketAt = SystemClock.elapsedRealtime();
        if (!label.equals(pendingAction)) {
            handler.removeCallbacks(finishActionTransition);
            pendingAction = label;
            handler.postDelayed(finishActionTransition, 500);
        }
    }
    private String visibleAction() {
        return pendingAction.isEmpty() ? (displayedAction.isEmpty() ? currentResult.label : displayedAction)
                : ActivityStateFilter.TRANSITION;
    }
    private boolean resultRenderPending;
    private final Runnable renderResult = () -> {
        resultRenderPending = false;
        if (binding == null || !isResumed() || isHidden()) return;
        updateCurrentActionUi(visibleAction());
        updateRecognitionHint();
        refreshRecognitionPopup();
    };

    private void scheduleResultRender() {
        if (binding == null || resultRenderPending || !isResumed() || isHidden()) return;
        resultRenderPending = true;
        binding.getRoot().postOnAnimation(renderResult);
    }
    private final android.view.ViewTreeObserver.OnGlobalLayoutListener fitDashboard = this::fitDashboardToViewport;

    /** Give charts all remaining height; retain scrolling for large text/small windows. */
    private void fitDashboardToViewport() {
        if (binding == null || binding.overviewScroll.getHeight() == 0) return;
        float density = getResources().getDisplayMetrics().density;
        fitRecognitionHero(density);
        android.widget.LinearLayout body = binding.overviewContent;
        int fixed = body.getPaddingTop() + body.getPaddingBottom();
        for (int i=0; i<body.getChildCount(); i++) {
            View child=body.getChildAt(i);
            if (child.getVisibility() == View.GONE) continue;
            android.view.ViewGroup.MarginLayoutParams lp=(android.view.ViewGroup.MarginLayoutParams)child.getLayoutParams();
            fixed += lp.topMargin + lp.bottomMargin;
            if (child != binding.liveChartCard) fixed += child.getMeasuredHeight();
        }
        int minimumPlot = Math.round(240 * density);
        int minimumCard = binding.liveChartCard.getPaddingTop() + binding.liveChartCard.getPaddingBottom() + minimumPlot;
        // Measure the real controls so smaller tabs give their space to the plot.
        for (int i=0; i<binding.liveChartCard.getChildCount(); i++) {
            View child = binding.liveChartCard.getChildAt(i);
            if (child.getVisibility() == View.GONE) continue;
            android.view.ViewGroup.MarginLayoutParams margins =
                    (android.view.ViewGroup.MarginLayoutParams)child.getLayoutParams();
            minimumCard += margins.topMargin + margins.bottomMargin;
            if (child != binding.livePlotArea) minimumCard += child.getMeasuredHeight();
        }
        int target = Math.max(minimumCard, binding.overviewScroll.getHeight() - fixed);
        android.view.ViewGroup.LayoutParams lp=binding.liveChartCard.getLayoutParams();
        if (lp.height != target) { lp.height=target; binding.liveChartCard.setLayoutParams(lp); }
    }

    private void fitRecognitionHero(float density) {
        android.widget.LinearLayout hero = binding.activityHero;
        if (hero.getWidth() <= 0) return;
        // Keep the large animation above its title, including landscape and tablets.
        int target = Math.round(Math.min(320f, Math.max(220f, hero.getWidth() / density)) * density);
        android.view.ViewGroup.LayoutParams image = binding.ivCurrentAction.getLayoutParams();
        if (image.height != target) {
            image.height = target;
            binding.ivCurrentAction.setLayoutParams(image);
        }
    }

    private void showRecognitionPopup() {
        if (!isAdded() || getChildFragmentManager().isStateSaved() ||
                getChildFragmentManager().findFragmentByTag(RecognitionDialogFragment.TAG) != null) return;
        new RecognitionDialogFragment().showNow(getChildFragmentManager(), RecognitionDialogFragment.TAG);
    }

    private void refreshRecognitionPopup() {
        if (binding == null) return;
        Fragment popup = getChildFragmentManager().findFragmentByTag(RecognitionDialogFragment.TAG);
        if (popup instanceof RecognitionDialogFragment) ((RecognitionDialogFragment)popup).refresh();
    }

    private void dismissRecognitionPopup() {
        Fragment popup = getChildFragmentManager().findFragmentByTag(RecognitionDialogFragment.TAG);
        if (popup instanceof RecognitionDialogFragment) ((RecognitionDialogFragment)popup).dismissAllowingStateLoss();
    }

    // Both surfaces read the same state. No second recognition session or BLE subscription.
    void bindRecognitionPopup(DialogRecognitionBinding popup) {
        if (binding == null) return;
        if (!android.text.TextUtils.equals(binding.tvCurrentAction.getText(), popup.tvPopupAction.getText())) {
            popup.tvPopupAction.setText(binding.tvCurrentAction.getText());
        }
        // The popup's default waiting label can already match the overview text.
        // Bind the image independently so its first frame is never skipped.
        AnimatedActionIcon.show(popup.ivPopupAction, currentActionIcon);
        popup.ivPopupAction.setImageTintList(null);
        popup.ivPopupAction.setBackgroundResource(currentActionBackground);
        setTextIfChanged(popup.tvPopupEnglish, binding.tvCurrentActionEnglish.getText());
        setTextIfChanged(popup.tvPopupHint, binding.tvRecognitionHint.getText());
        popup.tvPopupHint.setTextColor(binding.tvRecognitionHint.getTextColors());
        setTextIfChanged(popup.tvPopupConfidence, binding.tvConfidence.getText());
        popup.tvPopupAction.setTextColor(binding.tvCurrentAction.getTextColors());
        setTextIfChanged(popup.tvPopupDuration, binding.tvSessionDuration.getText());
        setTextIfChanged(popup.btnPopupRecognition, binding.btnOverviewStart.getText());
        popup.btnPopupRecognition.setTextColor(binding.btnOverviewStart.getTextColors());
        popup.btnPopupRecognition.setBackgroundTintList(binding.btnOverviewStart.getBackgroundTintList());
        popup.btnPopupRecognition.setEnabled(!commandPending);
        boolean connected = Boolean.TRUE.equals(AppState.get().connected().getValue());
        boolean active = connected && Boolean.TRUE.equals(AppState.get().recognizing().getValue());
        setTextIfChanged(popup.tvPopupState, connected ? binding.tvActionCaption.getText() : com.ssalab.logger.ui.AppText.t("CHƯA KẾT NỐI THIẾT BỊ"));
        popup.tvPopupState.setTextColor(ContextCompat.getColor(requireContext(),
                !connected ? R.color.red_status : active ? R.color.primary : R.color.text_secondary));
        popup.getRoot().setKeepScreenOn(active && isResumed() && !isHidden());
    }

    private static void setTextIfChanged(android.widget.TextView view, CharSequence text) {
        if (!android.text.TextUtils.equals(view.getText(), text)) view.setText(text);
    }

    private void showChartModes(View anchor) {
        androidx.appcompat.widget.PopupMenu menu = new androidx.appcompat.widget.PopupMenu(requireContext(), anchor);
        menu.inflate(R.menu.live_chart_modes);
        menu.getMenu().removeItem(R.id.chipConfidence);
        android.view.MenuItem selected = menu.getMenu().findItem(chartMode);
        if (selected != null) selected.setChecked(true);
        menu.setOnMenuItemClickListener(item -> {
            chartMode = item.getItemId();
            updateChartMode();
            return true;
        });
        menu.show();
    }

    private void showHelpMenu(View anchor) {
        UserGuide.center(requireContext());
    }
    private int predictionCount;
    private boolean commandPending;
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            if (binding == null) return;
            updateSessionStatus();
            renderRecognizedActions();
            if (lastImuAt > 0 && SystemClock.elapsedRealtime()-lastImuAt > 1500) {
                binding.matchComment.setText(com.ssalab.logger.ui.AppText.t("Tín hiệu cũ · chờ cảm biến"));
                binding.matchComment.setTextColor(ContextCompat.getColor(requireContext(),R.color.text_secondary));
            }
            handler.postDelayed(this, 1000);
        }
    };

    @Nullable @Override public View onCreateView(@NonNull LayoutInflater inflater,
            @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentOverviewBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        if (savedInstanceState != null) {
            liveSession=savedInstanceState.getLong("liveSession");
            sessionStartRealtime=savedInstanceState.getLong("sessionStartRealtime");
            elapsedMs=savedInstanceState.getLong("elapsedMs");
            lastPacketAt=savedInstanceState.getLong("lastPacketAt");
            lastImuAt=savedInstanceState.getLong("lastImuAt");
            lastConfidenceAt=savedInstanceState.getLong("lastConfidenceAt");
            predictionCount=savedInstanceState.getInt("predictionCount");
            binding.liveConfidenceChart.restore(savedInstanceState.getFloatArray("confidencePoints"));
            float[] points=savedInstanceState.getFloatArray("imuPoints");
            livePoints.clear();
            if(points!=null) for(int i=0;i+6<points.length;i+=7)
                livePoints.add(new ImuChartStore.Point(points[i],points[i+1],points[i+2],points[i+3],points[i+4],points[i+5],points[i+6]));
            chartMode=savedInstanceState.getInt("chartMode",R.id.chipBoth);
            recognitionChart=savedInstanceState.getBoolean("recognitionChart",false);
        }
        if (sessionStartRealtime <= 0 || sessionStartRealtime > SystemClock.elapsedRealtime())
            sessionStartRealtime = Math.max(0, SystemClock.elapsedRealtime() - elapsedMs);
        binding.liveImuChart.setPoints(livePoints);
        imuTimeline.reset(sessionStartRealtime, livePoints.isEmpty() ? -1 : livePoints.get(livePoints.size() - 1).t);
        AppState state = AppState.get();
        binding.btnQuickHelp.setOnClickListener(this::showHelpMenu);
        binding.deviceShortcut.setOnClickListener(v -> openSettings());
        binding.overviewScroll.getViewTreeObserver().addOnGlobalLayoutListener(fitDashboard);
        binding.btnChartMode.setOnClickListener(this::showChartModes);
        binding.tabRecognition.setOnClickListener(v -> { recognitionChart=true; chartMode=R.id.chipBoth; updateChartMode(); });
        binding.tabSensors.setOnClickListener(v -> { recognitionChart=false; chartMode=R.id.chipBoth; updateChartMode(); });
        BleManager.get(requireContext()).addPersistentListener(this);
        state.connected().observe(getViewLifecycleOwner(), value -> updateRecognitionUi());
        state.recording().observe(getViewLifecycleOwner(), value -> updateRecognitionUi());
        state.recognizing().observe(getViewLifecycleOwner(), value -> {
            updateRecognitionUi();
            if (!Boolean.TRUE.equals(value)) {
                lastRecentSignature="";
                showRecognitionHistory();
            }
        });
        state.recognitionResult().observe(getViewLifecycleOwner(), result -> {
            if (result == null) return;
            currentResult = result;
            presentAction(result);
            scheduleResultRender();
            refreshLiveHistoryIfChanged(state);
        });
        SessionSaveManager.get(requireContext()).notice().observe(getViewLifecycleOwner(), result -> {
            if (result != null && result.success) showRecognitionHistory();
        });
        binding.btnOverviewStart.setOnClickListener(v -> toggleRecognition());
        binding.recognitionHistoryIndicator.setScrollView(binding.recognitionHistoryScroll);
        updateChartMode();
        showRecognitionHistory();
        // Show waiting/restored recognition artwork immediately, before a BLE packet.
        updateCurrentActionUi(visibleAction());
    }

    private static final class RecentState {
        final RecognitionItem session;
        final RecognizedAction action;
        final RecognizedAction.Occurrence interval;
        final int index;
        final long sortTime;
        final boolean live;
        RecentState(RecognitionItem session, RecognizedAction action,
                    RecognizedAction.Occurrence interval, int index, long sortTime, boolean live) {
            this.session=session; this.action=action; this.interval=interval;
            this.index=index; this.sortTime=sortTime; this.live=live;
        }
    }

    private void refreshLiveHistoryIfChanged(AppState state) {
        if (binding==null || state.getRecognitionStartEpochMs()<=0) return;
        StringBuilder signature=new StringBuilder().append(state.getRecognitionStartEpochMs());
        for (RecognizedAction action:state.recognitionActions())
            signature.append('|').append(action.label).append(':').append(action.occurrences);
        String next=signature.toString();
        if (!next.equals(lastRecentSignature)) {
            lastRecentSignature=next;
            showRecognitionHistory();
        }
    }

    private static long sessionStart(RecognitionItem session) {
        try {
            java.util.Date date=new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm:ss",Locale.getDefault())
                    .parse(session.startTime);
            return date==null ? 0 : date.getTime();
        } catch (Exception ignored) { return 0; }
    }

    private static void appendStates(java.util.List<RecentState> items, RecognitionItem session,
                                     boolean live, long started) {
        if (!session.detailsCaptured) {
            if (ActivityStateFilter.isCollectable(session.action)) {
                RecognizedAction last=new RecognizedAction();
                last.label=session.action;
                items.add(new RecentState(session,last,null,0,started+session.durationMs,false));
            }
            return;
        }
        for (RecognizedAction action:session.actions) {
            if (action.intervals.isEmpty()) {
                if (action.occurrences>0)
                    items.add(new RecentState(session,action,null,0,started+action.firstOffsetMs,live));
            } else for (int i=0;i<action.intervals.size();i++) {
                RecognizedAction.Occurrence interval=action.intervals.get(i);
                items.add(new RecentState(session,action,interval,i+1,started+interval.startOffsetMs,live));
            }
        }
    }

    private void showRecognitionHistory() {
        if (binding==null) return;
        java.util.List<RecentState> items=new java.util.ArrayList<>();
        AppState state=AppState.get();
        long liveStart=state.getRecognitionStartEpochMs();
        if (liveStart>0) {
            RecognitionItem current=new RecognitionItem();
            current.detailsCaptured=true;
            current.startTime=new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm:ss",Locale.getDefault())
                    .format(new java.util.Date(liveStart));
            current.actions=state.recognitionActions();
            appendStates(items,current,true,liveStart);
        }
        savedRecognitions=new LocalSessionStore(requireContext()).getRecognitions();
        for (RecognitionItem session:savedRecognitions)
            appendStates(items,session,false,sessionStart(session));
        items.sort((a,b)->Long.compare(b.sortTime,a.sortTime));
        binding.recognitionHistoryList.removeAllViews();
        binding.recognitionHistoryEmpty.setVisibility(items.isEmpty()?View.VISIBLE:View.GONE);
        binding.recognitionHistoryScroll.setVisibility(items.isEmpty()?View.GONE:View.VISIBLE);
        binding.recognitionHistoryIndicator.setVisibility(items.isEmpty()?View.GONE:View.VISIBLE);
        float density=getResources().getDisplayMetrics().density;
        for (int i=0;i<Math.min(40,items.size());i++)
            addRecentState(items.get(i),density,i==0);
        binding.recognitionHistoryIndicator.invalidate();
        renderRecognizedActions();
    }

    private void addRecentState(RecentState recent,float density,boolean newest) {
        ActivityPresentation.Item style=ActivityPresentation.forLabel(recent.action.label);
        android.widget.LinearLayout card=new android.widget.LinearLayout(requireContext());
        card.setOrientation(android.widget.LinearLayout.VERTICAL);
        card.setGravity(android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL);
        card.setPadding(0,0,0,Math.round(2*density));
        float textScale=Math.max(1f,getResources().getConfiguration().fontScale);
        android.widget.LinearLayout.LayoutParams params=new android.widget.LinearLayout.LayoutParams(
                Math.round((72+28*(textScale-1))*density),-2);
        android.widget.FrameLayout marker=new android.widget.FrameLayout(requireContext());
        android.widget.LinearLayout.LayoutParams markerParams=new android.widget.LinearLayout.LayoutParams(-1,Math.round(36*density));
        android.view.View line=new android.view.View(requireContext());
        line.setBackgroundColor(ContextCompat.getColor(requireContext(),R.color.glass_stroke));
        android.widget.FrameLayout.LayoutParams lineParams=new android.widget.FrameLayout.LayoutParams(-1,Math.max(1,Math.round(density)),android.view.Gravity.TOP);
        lineParams.topMargin=Math.round(18*density);
        if (newest) lineParams.leftMargin=Math.round(36*density);
        marker.addView(line,lineParams);
        android.widget.ImageView icon=new android.widget.ImageView(requireContext());
        icon.setBackgroundResource(style.background);
        icon.setPadding(Math.round(5*density),Math.round(5*density),Math.round(5*density),Math.round(5*density));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        AnimatedActionIcon.show(icon,style.icon);
        android.widget.FrameLayout.LayoutParams iconParams=new android.widget.FrameLayout.LayoutParams(
                Math.round(34*density),Math.round(34*density),android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL);
        iconParams.topMargin=Math.round(density);
        marker.addView(icon,iconParams);
        card.addView(marker,markerParams);
        android.widget.TextView name=recentLabel(style.title(),11,style.color);
        name.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL));
        name.setMaxLines(2);
        name.setGravity(android.view.Gravity.CENTER);
        card.addView(name,new android.widget.LinearLayout.LayoutParams(-1,-2));
        String time=sessionStart(recent.session)>0 && recent.sortTime>0
                ? new java.text.SimpleDateFormat("HH:mm:ss",Locale.getDefault())
                        .format(new java.util.Date(recent.sortTime))
                : recent.interval!=null
                ? "+"+shortElapsed(recent.interval.startOffsetMs)
                : recent.action.occurrences>0
                ? "+"+shortElapsed(recent.action.firstOffsetMs)
                : com.ssalab.logger.ui.AppText.t("Chưa lưu thời điểm");
        android.widget.TextView when=recentLabel(time,10,R.color.text_secondary);
        when.setMaxLines(2);
        when.setGravity(android.view.Gravity.CENTER);
        when.setFontFeatureSettings("tnum");
        android.widget.LinearLayout.LayoutParams timeParams=new android.widget.LinearLayout.LayoutParams(-1,-2);
        timeParams.topMargin=Math.round(density);
        timeParams.leftMargin=Math.round(2*density);
        timeParams.rightMargin=Math.round(2*density);
        card.addView(when,timeParams);
        card.setContentDescription(style.title()+com.ssalab.logger.ui.AppText.t(". Ghi nhận lúc ")+time);
        binding.recognitionHistoryList.addView(card,params);
    }

    private static String shortElapsed(long ms) {
        long sec=Math.max(0,ms)/1000;
        return String.format(Locale.getDefault(),"%02d:%02d",sec/60,sec%60);
    }

    private android.widget.TextView recentLabel(String value,int size,int color) {
        android.widget.TextView label=new android.widget.TextView(requireContext());
        label.setText(value); label.setTextSize(size);
        label.setIncludeFontPadding(false);
        label.setTextColor(ContextCompat.getColor(requireContext(),color));
        return label;
    }

    private void renderRecognizedActions() {
        if (binding==null) return;
        java.util.List<RecognizedAction> actions=AppState.get().recognitionActions();
        RecognitionItem session=new RecognitionItem();
        long start=AppState.get().getRecognitionStartEpochMs();
        if (start>0) session.startTime=new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm:ss",Locale.getDefault()).format(new java.util.Date(start));
        else {
            java.util.List<RecognitionItem> saved=savedRecognitions;
            if (!saved.isEmpty()) { session=saved.get(0); actions=session.actions; }
        }
        StringBuilder signature=new StringBuilder(session.startTime);
        for (RecognizedAction a:actions) {
            signature.append(a.label).append(a.occurrences).append(a.firstOffsetMs);
            for (RecognizedAction.Occurrence occurrence : a.intervals) signature.append(':').append(occurrence.startOffsetMs);
        }
        if(signature.toString().equals(summarySignature) && binding.recognizedActionsList.getChildCount()>0) {
            // Preserve the GIF instance while confidence changes during a live action.
            for (int i=0;i<actions.size();i++) {
                android.widget.LinearLayout row=(android.widget.LinearLayout)binding.recognizedActionsList.getChildAt(i);
                float confidence=actions.get(i).averageConfidence();
                setTextIfChanged((android.widget.TextView)row.getChildAt(2),
                        confidence<0?"—":String.format(Locale.getDefault(),"%.1f%%",confidence));
            }
            return;
        }
        summarySignature=signature.toString();
        binding.recognizedActionsList.removeAllViews();
        if (actions.isEmpty()) {
            binding.recognizedActionsList.addView(recentLabel(com.ssalab.logger.ui.AppText.t("Chưa có hành động trong phiên"),12,R.color.text_secondary));
            return;
        }
        float d=getResources().getDisplayMetrics().density;
        for (RecognizedAction action:actions) {
            ActivityPresentation.Item style=ActivityPresentation.forLabel(action.label);
            android.widget.LinearLayout row=new android.widget.LinearLayout(requireContext());
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setPadding(0,(int)(7*d),0,(int)(7*d));
            android.widget.ImageView icon=new android.widget.ImageView(requireContext());
            icon.setBackgroundResource(style.background);
            icon.setContentDescription(style.title());
            AnimatedActionIcon.show(icon, style.icon);
            row.addView(icon,new android.widget.LinearLayout.LayoutParams((int)(40*d),(int)(40*d)));
            android.widget.LinearLayout info=new android.widget.LinearLayout(requireContext());
            info.setOrientation(android.widget.LinearLayout.VERTICAL); info.setPadding((int)(10*d),0,(int)(6*d),0);
            info.addView(recentLabel(style.title()+" · "+action.occurrences+com.ssalab.logger.ui.AppText.t(" lần"),13,style.color));
            String times=com.ssalab.logger.ui.history.RecognitionTimeFormatter.intervals(session,action);
            info.addView(recentLabel(times,11,R.color.text_secondary));
            row.addView(info,new android.widget.LinearLayout.LayoutParams(0,-2,1));
            float confidence=action.averageConfidence();
            row.addView(recentLabel(confidence<0?"—":String.format(Locale.getDefault(),"%.1f%%",confidence),12,style.color));
            binding.recognizedActionsList.addView(row);
        }
    }

    private void openSettings() {
        dismissRecognitionPopup();
        if (getActivity() instanceof MainActivity) ((MainActivity)getActivity()).openDeviceScreen();
    }

    void toggleRecognition() {
        if (commandPending) return;
        AppState state = AppState.get();
        BleManager ble = BleManager.get(requireContext());
        if (!ble.isConnected()) { openSettings(); return; }
        if (Boolean.TRUE.equals(state.recording().getValue())) {
            dismissRecognitionPopup();
            if (getActivity() instanceof MainActivity) ((MainActivity)getActivity()).openCollectionScreen();
            return;
        }
        boolean recognizing = Boolean.TRUE.equals(state.recognizing().getValue());
        commandPending = true;
        binding.btnOverviewStart.setEnabled(false);
        refreshRecognitionPopup();
        if (ble.send(recognizing ? "STOP" : "VIEW")) {
            if (recognizing) {
                elapsedMs = Math.max(0, SystemClock.elapsedRealtime() - sessionStartRealtime);
                // BleManager owns the one-shot save for manual STOP and disconnection alike.
                dismissRecognitionPopup();
            } else {
                long start=System.currentTimeMillis();
                resetLiveCharts(start);
                state.setRecognitionStartEpochMs(start);
                state.setRecognizing(true);
            }
        } else {
            Snackbar.make(binding.getRoot(), com.ssalab.logger.ui.AppText.t("Không gửi được lệnh. Hãy kiểm tra kết nối."), Snackbar.LENGTH_LONG).show();
        }
        // Avoid duplicate commands before the posted AppState update is delivered.
        handler.postDelayed(() -> {
            commandPending=false;
            if(binding!=null) { binding.btnOverviewStart.setEnabled(true); refreshRecognitionPopup(); }
        }, 350);
    }

    @Override public void onScanResults(java.util.List<android.bluetooth.le.ScanResult> results) { }
    @Override public void onStatus(String message) { }
    @Override public void onMessage(String message) {
        AppState state=AppState.get();
        if(binding==null || !Boolean.TRUE.equals(state.connected().getValue()) ||
                !Boolean.TRUE.equals(state.recognizing().getValue())) return;
        long session=state.getRecognitionStartEpochMs();
        if(session<=0) return;
        if(liveSession!=session) resetLiveCharts(session);
        elapsedMs=Math.max(0,SystemClock.elapsedRealtime()-sessionStartRealtime);
        float seconds=elapsedMs/1000f;
        try {
            if(message.startsWith("PREDICT:") || message.startsWith("PREDICT_STABLE:")) {
                String[] parts=message.substring(message.startsWith("PREDICT_STABLE:") ? 15 : 8).split(",");
                if(parts.length==2 && !parts[0].trim().isEmpty()) {
                    float confidence=Float.parseFloat(parts[1].trim());
                    if((!Float.isNaN(confidence) && !Float.isInfinite(confidence)) && confidence>=0 && confidence<=100) {
                        if (ActivityStateFilter.normalize(parts[0]).isEmpty()) return;
                        predictionCount++;
                        lastPacketAt=lastConfidenceAt=SystemClock.elapsedRealtime();
                        binding.liveConfidenceChart.append(seconds,confidence);
                        if (predictionCount == 1) updateSessionStatus();
                    }
                }
                return;
            }
        } catch(NumberFormatException ignored) { /* Incomplete and non-numeric packets are not plotted. */ }
    }

    @Override public void onImuSample(ImuSample sample, long receivedAtMs) {
        onImuBatch(java.util.Collections.singletonList(sample), receivedAtMs);
    }

    @Override public void onImuBatch(java.util.List<ImuSample> samples, long receivedAtMs) {
        AppState state = AppState.get();
        if (binding == null || !Boolean.TRUE.equals(state.connected().getValue())
                || !Boolean.TRUE.equals(state.recognizing().getValue())) return;
        long session = state.getRecognitionStartEpochMs();
        if (session <= 0) return;
        if (liveSession != session) resetLiveCharts(session);
        if (receivedAtMs < sessionStartRealtime) return;
        boolean firstSample = livePoints.isEmpty();
        if (samples.isEmpty()) return;
        float[] seconds = imuTimeline.map(samples, receivedAtMs);
        for (int i = 0; i < samples.size(); i++) {
            ImuSample sample = samples.get(i);
            SensorPatternMatcher.Result match=matcher.accept(sample,currentResult,receivedAtMs);
            binding.recognitionSensorChart.append(seconds[i],sample,currentResult.label,match.green);
            if (match.updated) {
                binding.matchComment.setText(match.text);
                binding.matchComment.setTextColor(ContextCompat.getColor(requireContext(),match.green?R.color.green_status:R.color.text_secondary));
            }
            livePoints.add(new ImuChartStore.Point(seconds[i], sample.ax, sample.ay, sample.az,
                    sample.gx, sample.gy, sample.gz));
        }
        if (rateWindowStart == 0) rateWindowStart = receivedAtMs;
        rateSamples += samples.size();
        long interval = receivedAtMs - rateWindowStart;
        if (interval >= 1000) { receivedHz = rateSamples * 1000f / interval; rateSamples = 0; rateWindowStart = receivedAtMs; }
        lastPacketAt = lastImuAt = receivedAtMs;
        binding.liveImuChart.setPoints(livePoints);
        if (firstSample) updateSessionStatus();
    }

    private void resetLiveCharts(long start) {
        liveSession=start;
        sessionStartRealtime=SystemClock.elapsedRealtime();
        imuTimeline.reset(sessionStartRealtime, -1);
        livePoints.clear();
        lastPacketAt=lastImuAt=lastConfidenceAt=elapsedMs=0;
        predictionCount=0;
        receivedHz=0; rateSamples=rateWindowStart=0;
        matcher.reset();
        binding.recognitionSensorChart.clear();
        binding.matchComment.setText(com.ssalab.logger.ui.AppText.t("Chờ dữ liệu để so sánh"));
        binding.liveConfidenceChart.clear();
        binding.liveImuChart.setPoints(livePoints);
    }

    private void updateChartMode() {
        if(binding==null) return;
        int mode=chartMode;
        if (mode != R.id.chipAccel && mode != R.id.chipGyro && mode != R.id.chipConfidence) mode = chartMode = R.id.chipBoth;
        boolean confidence=mode==R.id.chipConfidence;
        String label=confidence?com.ssalab.logger.ui.AppText.t("Tin cậy"):mode==R.id.chipAccel?com.ssalab.logger.ui.AppText.t("Gia tốc"):mode==R.id.chipGyro?com.ssalab.logger.ui.AppText.t("Con quay"):com.ssalab.logger.ui.AppText.t("Cả hai");
        binding.btnChartMode.setText(label);
        binding.btnChartMode.setContentDescription(com.ssalab.logger.ui.AppText.t("Chọn biểu đồ. Đang xem ") + (mode==R.id.chipBoth?com.ssalab.logger.ui.AppText.t("cả hai cảm biến"):label));
        binding.liveConfidenceChart.setVisibility(!recognitionChart && confidence?View.VISIBLE:View.GONE);
        binding.recognitionSensorChart.setVisibility(recognitionChart?View.VISIBLE:View.GONE);
        binding.btnChartMode.setVisibility(recognitionChart?View.GONE:View.VISIBLE);
        binding.tabRecognition.setChecked(recognitionChart);
        binding.tabSensors.setChecked(!recognitionChart);
        binding.liveImuChart.setVisibility(confidence || recognitionChart?View.GONE:View.VISIBLE);
        binding.liveImuChart.setMode(mode==R.id.chipAccel?LiveImuChartView.MODE_ACCEL
                :mode==R.id.chipGyro?LiveImuChartView.MODE_GYRO:LiveImuChartView.MODE_BOTH);
        updateSessionStatus();
    }

    private void updateRecognitionUi() {
        if(binding==null) return;
        AppState state=AppState.get();
        boolean connected=Boolean.TRUE.equals(state.connected().getValue());
        boolean recognizing=Boolean.TRUE.equals(state.recognizing().getValue());
        boolean recording=Boolean.TRUE.equals(state.recording().getValue());
        binding.statusDot.setActivated(connected);
        binding.tvRecognitionState.setText(connected?com.ssalab.logger.ui.AppText.t("Sẵn sàng"):com.ssalab.logger.ui.AppText.t("Chưa sẵn sàng"));
        binding.tvRecognitionState.setTextColor(ContextCompat.getColor(requireContext(),connected?R.color.green_status:R.color.red_status));
        binding.tvRecognitionState.setBackgroundResource(connected?R.drawable.bg_live_badge:R.drawable.bg_live_badge_offline);
        binding.deviceShortcut.setContentDescription(connected?com.ssalab.logger.ui.AppText.t("Thiết bị đã kết nối. Mở Cài đặt"):com.ssalab.logger.ui.AppText.t("Chưa kết nối thiết bị. Mở Cài đặt"));
        binding.btnOverviewStart.setText(!connected?com.ssalab.logger.ui.AppText.t("Kết nối thiết bị"):recording?com.ssalab.logger.ui.AppText.t("Xem phiên thu dữ liệu"):recognizing?com.ssalab.logger.ui.AppText.t("Dừng và lưu phiên"):com.ssalab.logger.ui.AppText.t("Bắt đầu nhận diện"));
        binding.btnOverviewStart.setIconResource(!connected?R.drawable.ic_nav_device:recognizing?R.drawable.ic_stop_outline:R.drawable.ic_play_outline);
        binding.btnOverviewStart.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(),recognizing?R.color.surface_variant:R.color.primary)));
        binding.btnOverviewStart.setTextColor(ContextCompat.getColor(requireContext(),recognizing?R.color.text_primary:R.color.on_primary));
        binding.btnOverviewStart.setIconTint(ColorStateList.valueOf(ContextCompat.getColor(requireContext(),recognizing?R.color.text_primary:R.color.on_primary)));

        updateSessionStatus();
    }

    private void updateSessionStatus() {
        if(binding==null) return;
        AppState state=AppState.get();
        boolean connected=Boolean.TRUE.equals(state.connected().getValue());
        boolean active=connected && Boolean.TRUE.equals(state.recognizing().getValue());
        if(active && state.getRecognitionStartEpochMs()>0) {
            if(liveSession!=state.getRecognitionStartEpochMs()) resetLiveCharts(state.getRecognitionStartEpochMs());
            elapsedMs=Math.max(0,SystemClock.elapsedRealtime()-sessionStartRealtime);
        }
        binding.liveImuChart.setPlayback(sessionStartRealtime, elapsedMs, active, isResumed() && !isHidden());
        long seconds=elapsedMs/1000;
        String duration = seconds >= 3600
                ? String.format(Locale.getDefault(),"%d:%02d:%02d",seconds/3600,(seconds/60)%60,seconds%60)
                : String.format(Locale.getDefault(),"%02d:%02d",seconds/60,seconds%60);
        setTextIfChanged(binding.tvSessionDuration, duration);
        binding.tvSessionDuration.setContentDescription(com.ssalab.logger.ui.AppText.t("Thời gian phiên ") + duration + ". " + predictionCount + com.ssalab.logger.ui.AppText.t(" kết quả nhận diện."));
        binding.getRoot().setKeepScreenOn(active && isResumed() && !isHidden());
        long now=SystemClock.elapsedRealtime();
        boolean hasAction = currentResult.reason != RecognitionResult.Reason.WAITING;
        boolean freshResult = active && hasAction && now-currentResult.receivedAtMs<=2000;
        setTextIfChanged(binding.tvActionCaption, freshResult?com.ssalab.logger.ui.AppText.t("HOẠT ĐỘNG HIỆN TẠI"):hasAction?com.ssalab.logger.ui.AppText.t("KẾT QUẢ GẦN NHẤT"):active?com.ssalab.logger.ui.AppText.t("ĐANG NHẬN DIỆN"):com.ssalab.logger.ui.AppText.t("HOẠT ĐỘNG CỦA BẠN"));
        if(!hasAction)
            binding.tvCurrentActionEnglish.setText(!connected?com.ssalab.logger.ui.AppText.t("Kết nối để bắt đầu"):active?com.ssalab.logger.ui.AppText.t("Đang chờ kết quả…"):com.ssalab.logger.ui.AppText.t("Nhấn bắt đầu để theo dõi"));
        long latest = chartMode==R.id.chipConfidence ? lastConfidenceAt : lastImuAt;
        String status;
        int statusColor=R.color.text_secondary;
        if(!connected) {status=liveSession>0?com.ssalab.logger.ui.AppText.t("Mất kết nối · Phiên đã dừng"):com.ssalab.logger.ui.AppText.t("Kết nối thiết bị để xem");statusColor=R.color.red_status;}
        else if(!active) status=liveSession>0?com.ssalab.logger.ui.AppText.t("Đã dừng · Phiên gần nhất"):com.ssalab.logger.ui.AppText.t("Bắt đầu để xem tín hiệu");
        else if(latest==0) status=chartMode==R.id.chipConfidence ? com.ssalab.logger.ui.AppText.t("Chờ kết quả nhận diện…") : com.ssalab.logger.ui.AppText.t("Chờ dữ liệu cảm biến…");
        else if(now-latest>2000) {status=com.ssalab.logger.ui.AppText.t("Thiếu tín hiệu · Kiểm tra thiết bị");statusColor=R.color.orange;}
        else {status=chartMode==R.id.chipConfidence?com.ssalab.logger.ui.AppText.t("Trực tiếp · 30 giây gần nhất"):(receivedHz > 0 ? String.format(Locale.getDefault(), receivedHz < 10 ? com.ssalab.logger.ui.AppText.t("IMU · %.0f mẫu/s · thiết bị gửi chậm") : com.ssalab.logger.ui.AppText.t("IMU trực tiếp · %.0f mẫu/s"), receivedHz) : com.ssalab.logger.ui.AppText.t("IMU trực tiếp · Đang đo nhịp"));statusColor=R.color.green_status;}
        setTextIfChanged(binding.tvLiveStatus, status);
        binding.tvLiveStatus.setTextColor(ContextCompat.getColor(requireContext(),statusColor));
        boolean noSamples = chartMode == R.id.chipConfidence ? lastConfidenceAt == 0 : livePoints.isEmpty();
        binding.chartEmptyState.setVisibility(noSamples ? View.VISIBLE : View.GONE);
        setTextIfChanged(binding.tvChartEmptyTitle, !connected ? com.ssalab.logger.ui.AppText.t("Kết nối để theo dõi") : !active ? com.ssalab.logger.ui.AppText.t("Sẵn sàng theo từng chuyển động") : com.ssalab.logger.ui.AppText.t("Đang chờ tín hiệu đầu tiên"));
        setTextIfChanged(binding.tvChartEmptyHint, !connected ? com.ssalab.logger.ui.AppText.t("Chạm Kết nối thiết bị ở trên để bắt đầu.") : !active
                ? com.ssalab.logger.ui.AppText.t("Nhấn Bắt đầu nhận diện. Gia tốc và con quay sẽ xuất hiện tại đây.")
                : chartMode == R.id.chipConfidence ? com.ssalab.logger.ui.AppText.t("Thiết bị cần gửi kết quả kèm độ tin cậy.")
                : com.ssalab.logger.ui.AppText.t("Giữ cảm biến kết nối; biểu đồ sẽ hiện khi có dữ liệu."));
        updateRecognitionHint();
        refreshRecognitionPopup();

    }

    private void updateRecognitionHint() {
        if (binding == null) return;
        AppState state = AppState.get();
        boolean connected = Boolean.TRUE.equals(state.connected().getValue());
        boolean active = connected && Boolean.TRUE.equals(state.recognizing().getValue());
        boolean stale = active && currentResult.receivedAtMs >= 0
                && SystemClock.elapsedRealtime() - currentResult.receivedAtMs > 2000;
        String hint;
        int color = R.color.text_secondary;
        if (!connected) hint = com.ssalab.logger.ui.AppText.t("Kết nối cảm biến để bắt đầu theo dõi.");
        else if (Boolean.TRUE.equals(state.recording().getValue())) hint = com.ssalab.logger.ui.AppText.t("Bạn đang thu dữ liệu. Dừng thu để nhận diện.");
        else if (!active) hint = liveSession > 0 ? com.ssalab.logger.ui.AppText.t("Phiên đã dừng. Bắt đầu để theo dõi tiếp.") : com.ssalab.logger.ui.AppText.t("Đeo chắc cảm biến, rồi nhấn Bắt đầu.");
        else if (stale) { hint = com.ssalab.logger.ui.AppText.t("Kết quả đã cũ · Kiểm tra tín hiệu thiết bị."); color = R.color.orange; }
        else if (!pendingAction.isEmpty()) { hint = com.ssalab.logger.ui.AppText.t("Đang chuyển trạng thái…"); color = R.color.orange; }
        else switch (currentResult.reason) {
            case CONFIRMING: hint = com.ssalab.logger.ui.AppText.t("Đang xác nhận hoạt động mới…"); color = R.color.orange; break;
            case UNCERTAIN: hint = com.ssalab.logger.ui.AppText.t("Chưa đủ chắc chắn để xác định hoạt động."); color = R.color.orange; break;
            case MODEL_TRANSITION: hint = com.ssalab.logger.ui.AppText.t("Thiết bị nhận diện giai đoạn chuyển động."); break;
            case FALL_HELD: hint = com.ssalab.logger.ui.AppText.t("Vừa ghi nhận ngã · Đang xác nhận chuyển động tiếp theo."); color = R.color.red_status; break;
            case STABLE:
                hint = ActivityStateFilter.FALLING.equals(currentResult.label) ? com.ssalab.logger.ui.AppText.t("Đã nhận diện Ngã · Điện thoại rung đến khi đổi trạng thái.")
                        : currentResult.confidencePercent < 0 ? com.ssalab.logger.ui.AppText.t("Đang theo dõi · Thiết bị chưa gửi độ tin cậy.")
                        : com.ssalab.logger.ui.AppText.t("Đã xác nhận · Tiếp tục theo dõi chuyển động.");
                if (ActivityStateFilter.FALLING.equals(currentResult.label)) color = R.color.red_status;
                break;
            default: hint = com.ssalab.logger.ui.AppText.t("Đang chờ kết quả từ cảm biến…");
        }
        setTextIfChanged(binding.tvRecognitionHint, hint);
        int hintColor = ContextCompat.getColor(requireContext(), color);
        if (binding.tvRecognitionHint.getCurrentTextColor() != hintColor) binding.tvRecognitionHint.setTextColor(hintColor);
        // Stale/held percentages must not look like a fresh measurement.
        boolean showConfidence = pendingAction.isEmpty() && !stale && RecognitionResult.validPercent(currentResult.confidencePercent);
        setTextIfChanged(binding.tvConfidence, showConfidence
                ? String.format(Locale.getDefault(), "%.0f%%", currentResult.confidencePercent) : "—");
        CharSequence description = showConfidence ? com.ssalab.logger.ui.AppText.t("Độ tin cậy ") + binding.tvConfidence.getText()
                : com.ssalab.logger.ui.AppText.t("Chưa có độ tin cậy cho kết quả hiện tại");
        if (!android.text.TextUtils.equals(binding.tvConfidence.getContentDescription(), description))
            binding.tvConfidence.setContentDescription(description);
    }

    @Override public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        if(binding==null)return;
        out.putLong("liveSession",liveSession);
        out.putLong("sessionStartRealtime",sessionStartRealtime);
        out.putLong("elapsedMs",elapsedMs);
        out.putLong("lastPacketAt",lastPacketAt);
        out.putLong("lastImuAt",lastImuAt);
        out.putLong("lastConfidenceAt",lastConfidenceAt);
        out.putInt("predictionCount",predictionCount);
        out.putInt("chartMode",chartMode);
        out.putBoolean("recognitionChart",recognitionChart);
        out.putFloatArray("confidencePoints",binding.liveConfidenceChart.snapshot());
        float[] points=new float[livePoints.size()*7];int i=0;
        for(ImuChartStore.Point p:livePoints) {
            points[i++]=p.t;points[i++]=p.ax;points[i++]=p.ay;points[i++]=p.az;
            points[i++]=p.gx;points[i++]=p.gy;points[i++]=p.gz;
        }
        out.putFloatArray("imuPoints",points);
    }

    @Override public void onResume() {
        super.onResume();
        showRecognitionHistory();
        scheduleResultRender();
        refreshRecognitionPopup();
        handler.removeCallbacks(refresh);
        handler.post(refresh);
    }
    @Override public void onPause() {
        handler.removeCallbacks(refresh);
        if (binding != null) {
            binding.getRoot().setKeepScreenOn(false);
            binding.getRoot().removeCallbacks(renderResult);
            binding.liveImuChart.setPlayback(sessionStartRealtime, elapsedMs,
                    Boolean.TRUE.equals(AppState.get().connected().getValue())
                            && Boolean.TRUE.equals(AppState.get().recognizing().getValue()), false);
        }
        resultRenderPending = false;
        super.onPause();
    }
    @Override public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (hidden) dismissRecognitionPopup();
        else { scheduleResultRender(); showRecognitionHistory(); }
        if (binding != null) updateSessionStatus();
    }
    @Override public void onDestroyView() {
        BleManager.get(requireContext()).removePersistentListener(this);
        handler.removeCallbacksAndMessages(null);
        pendingAction = ""; displayedAction = "";
        commandPending=false;
        if (binding != null) binding.getRoot().removeCallbacks(renderResult);
        resultRenderPending=false;
        if(binding!=null) binding.overviewScroll.getViewTreeObserver().removeOnGlobalLayoutListener(fitDashboard);
        if(binding!=null) binding.getRoot().setKeepScreenOn(false);
        lastRenderedAction=null;
        super.onDestroyView();
        binding=null;
    }

    private void updateCurrentActionUi(String rawAction) {
        String action = rawAction == null ? "" : rawAction;
        if (binding == null || java.util.Objects.equals(lastRenderedAction, action)) return;
        lastRenderedAction=action;
        ActivityPresentation.Item item = ActivityPresentation.forLabel(action);
        int icon = item.icon, iconBg = item.background;
        String label = item.title();
        String english = item == ActivityPresentation.WAITING ? com.ssalab.logger.ui.AppText.t("Chờ bắt đầu phiên") : item.label;
        if (!label.contentEquals(binding.tvCurrentAction.getText())) binding.tvCurrentAction.setText(label);
        binding.tvCurrentActionEnglish.setText(english);
        currentActionIcon=icon;
        currentActionBackground=iconBg;
        AnimatedActionIcon.show(binding.ivCurrentAction, icon);
        binding.ivCurrentAction.setBackgroundResource(iconBg);
        boolean transition = ActivityStateFilter.TRANSITION.equals(ActivityStateFilter.normalize(action));
        boolean falling = ActivityStateFilter.FALLING.equals(ActivityStateFilter.normalize(action));
        binding.activitySummaryCard.setBackgroundResource(falling ? R.drawable.bg_recognition_fall
                : transition ? R.drawable.bg_recognition_transition : R.drawable.bg_glass_card_focus);
        binding.tvCurrentAction.setTextColor(ContextCompat.getColor(requireContext(),
                falling ? R.color.red_status : R.color.text_primary));
        refreshRecognitionPopup();
    }

}
