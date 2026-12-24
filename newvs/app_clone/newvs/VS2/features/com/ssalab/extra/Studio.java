package com.ssalab.extra;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Dialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanCallback;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.OpenableColumns;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.method.DigitsKeyListener;
import android.util.AtomicFile;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@SuppressLint("MissingPermission")
public final class Studio extends Activity implements Sequence.Port {
    final Handler main = new Handler(Looper.getMainLooper());
    final Sequence seq = new Sequence(this);
    final Map<String, Sensor> devices = new LinkedHashMap<>();
    final Map<String, ScanResult> found = new LinkedHashMap<>();
    final ArrayList<Plan> queue = new ArrayList<>();
    final ArrayList<File> runFiles = new ArrayList<>();
    final Map<Sequence.Step, String> invalidTimes = new IdentityHashMap<>();
    final List<TextView> timelines = new ArrayList<>();

    UiTheme theme;
    RemoteButton remote;
    Map<String, String> actions;
    Plan plan = new Plan();
    File plans, runs, session, exportFile;
    String exportText, previewId, outcome = "";
    TextToSpeech voice;
    ToneGenerator tone;
    int previewCount;
    boolean vi, dirty, dead, remoteMode, scanningRemote, compact, failed, showUnnamedScan;
    BluetoothLeScanner scanner;
    BufferedWriter log;
    long origin, nextStatus;

    // Root shell & live references
    LinearLayout root, topBar, bottomBar, body, peers, steps, scanNamedList, scanUnnamedList, audioBanner;
    View bottomHairline;
    ScrollView scroll;
    TextView topTitle, topSubtitle, summary, transitionWarn, remoteStatusView, bottomStatus;
    TextView heroPhase, heroAction, heroClock, heroCue, nextBannerTitle, nextBannerSub;
    TextView remoteRunStatus, runProgressMeta;
    LinearLayout nextBannerCard, telemetryList;
    Button fixTransitionsBtn, bottomPrimaryBtn, manualButton, historyBtn, scanUnnamedToggle;
    EditText name;
    ActionStrip liveStrip;
    Dialog scanDialog, activeDialog;

    int dp(int n) { return theme.dp(n); }
    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    String seconds(long ms) {
        return BigDecimal.valueOf(ms, 3).stripTrailingZeros().toPlainString();
    }

    String duration(long ms) {
        String sec = seconds(ms % 60000);
        return String.format(Locale.US, "%02d:%s%s", ms / 60000, ms % 60000 < 10000 ? "0" : "", sec.replace('.', ','));
    }

    double parseSeconds(EditText input) {
        String value = input.getText().toString().trim().replace(',', '.');
        if (!value.matches("[0-9]+([.][0-9]{1,3})?")) throw new IllegalArgumentException();
        double parsed = Double.parseDouble(value);
        if (parsed < 0.1) throw new IllegalArgumentException();
        return parsed;
    }

    EditText styledField(LinearLayout parent, String hint, String value) {
        EditText e = new EditText(this);
        e.setSingleLine();
        e.setHint(hint);
        e.setText(value);
        e.setTextColor(theme.ink);
        e.setHintTextColor(theme.muted);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        e.setMinHeight(dp(48));
        e.setPadding(dp(14), dp(10), dp(14), dp(10));
        e.setBackground(theme.bordered(theme.surfaceSubtle, theme.stroke, 1, 14));
        if (parent != null) parent.addView(e, new LinearLayout.LayoutParams(-1, -2));
        return e;
    }

    EditText durationField(LinearLayout form, String value) {
        EditText input = styledField(form, "Giây", value);
        input.setKeyListener(DigitsKeyListener.getInstance("0123456789,."));
        input.setRawInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setFontFeatureSettings("tnum");
        return input;
    }

    void confirm(String title, String msg, String okLabel, boolean danger, Runnable onOk) {
        LinearLayout content = theme.column(this, null);
        content.setPadding(dp(20), dp(18), dp(20), dp(16));
        theme.text(content, title, 18f, theme.ink, true);
        if (msg != null && !msg.isEmpty()) {
            TextView bodyText = theme.text(content, msg, 14f, theme.muted, false);
            bodyText.setLineSpacing(dp(2), 1f);
            UiTheme.setMargin(bodyText, 0, dp(8), 0, dp(16));
        } else {
            View spacer = new View(this);
            content.addView(spacer, new LinearLayout.LayoutParams(1, dp(16)));
        }
        LinearLayout row = theme.row(this, content);
        final Dialog d = newDialog(content);
        Button cancel = theme.subtleButton(row, "Hủy", d::dismiss);
        UiTheme.setMargin(cancel, 0, 0, dp(8), 0);
        Runnable runOk = () -> { d.dismiss(); onOk.run(); };
        if (danger) theme.dangerButton(row, okLabel, runOk);
        else theme.primaryButton(row, okLabel, runOk);
        showTrackedDialog(d, false);
    }

    Dialog newDialog(View content) {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(content);
        return d;
    }

    void showTrackedDialog(Dialog d, boolean fillHeight) {
        if (dead || isFinishing()) return;
        if (d != scanDialog) {
            if (activeDialog != null && activeDialog.isShowing() && activeDialog != d) activeDialog.dismiss();
            activeDialog = d;
        }
        d.show();
        theme.applyDialogWindow(d, fillHeight);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        theme = UiTheme.of(this);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        theme.configureSystemBars(getWindow());

        plans = getDir("plans", 0);
        runs = getDir("runs", 0);
        remoteMode = getPreferences(0).getBoolean("remoteMode", false);
        try {
            actions = Plan.catalog(this);
        } catch (Exception e) {
            toast("Không tải được danh mục hành động");
            finish();
            return;
        }

        buildShell();

        File last = new File(plans, getPreferences(0).getString("last", "none") + ".json");
        if (last.exists()) {
            try { plan = load(last); compact = true; }
            catch (Exception e) { toast(e.getMessage()); }
        }
        if (plan.items.isEmpty()) {
            plan.name = "Đứng • Đi bộ • Ngồi";
            plan.items.add(new Sequence.Step("Standing", actions.get("Standing"), 10));
            plan.items.add(new Sequence.Step("Walking", actions.get("Walking"), 10));
            plan.items.add(new Sequence.Step("Standing", actions.get("Standing"), 5));
            plan.items.add(new Sequence.Step("SittingDown", actions.get("SittingDown"), 4));
            plan.items.add(new Sequence.Step("Sitting", actions.get("Sitting"), 10));
            compact = true;
        }
        restoreSelection();
        setup();
        if (getIntent().getBooleanExtra("choosePlans", false)) {
            main.post(() -> openLibrary(false));
        }

        voice = new TextToSpeech(this, status -> main.post(() -> {
            if (dead || status != TextToSpeech.SUCCESS) return;
            Locale locale = new Locale("vi", "VN");
            vi = voice.setLanguage(locale) >= 0;
            if (vi) {
                voice.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build());
            }
            refreshAudioBanner();
        }));
        voice.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            public void onStart(String id) {}
            public void onDone(String id) { reply(id, true); }
            public void onError(String id) { reply(id, false); }
            public void onStop(String id, boolean interrupted) { reply(id, false); }
        });
    }

    private void buildShell() {
        root = theme.column(this, null);
        root.setBackgroundColor(theme.bg);
        theme.applySafeInsets(root);

        topBar = theme.row(this, root);
        topBar.setBackgroundColor(theme.surface);
        topBar.setPadding(dp(8), dp(8), dp(12), dp(8));

        View topHairline = new View(this);
        topHairline.setBackgroundColor(theme.divider);
        root.addView(topHairline, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(theme.bg);
        scroll.setFocusableInTouchMode(true);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(-1, 0, 1f);
        root.addView(scroll, scrollLp);

        FrameLayout centerWrap = new FrameLayout(this);
        scroll.addView(centerWrap, new ScrollView.LayoutParams(-1, -2));

        body = theme.column(this, null);
        body.setFocusableInTouchMode(true);
        int screenWidthDp = getResources().getConfiguration().screenWidthDp;
        int maxWidthPx = screenWidthDp >= 600 ? dp(620) : ViewGroup.LayoutParams.MATCH_PARENT;
        FrameLayout.LayoutParams bodyLp = new FrameLayout.LayoutParams(maxWidthPx, -2, Gravity.CENTER_HORIZONTAL);
        body.setPadding(dp(16), dp(10), dp(16), dp(24));
        centerWrap.addView(body, bodyLp);

        bottomHairline = new View(this);
        bottomHairline.setBackgroundColor(theme.divider);
        root.addView(bottomHairline, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));

        bottomBar = theme.column(this, root);
        bottomBar.setBackgroundColor(theme.surface);
        bottomBar.setPadding(dp(16), dp(10), dp(16), dp(12));

        setContentView(root);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        theme = UiTheme.of(this);
        theme.configureSystemBars(getWindow());
        buildShell();
        if (seq.busy()) {
            drawRun();
            render();
        } else {
            setup();
        }
    }

    void reply(String id, boolean ok) {
        main.post(() -> {
            if (dead || id == null) return;
            if (id.equals(previewId)) {
                previewId = null;
                if (!seq.busy() && (!ok || (!remoteMode && !beep()))) {
                    toast(remoteMode ? "Không đọc được lời nhắc" : "Không phát được lời nhắc và tiếng bíp");
                }
            } else if (id.startsWith("step-")) {
                seq.spoken(Integer.parseInt(id.substring(5)), ok);
                main.removeCallbacks(pulse);
                pulse.run();
            }
        });
    }

    boolean isVolumeOn() {
        AudioManager am = getSystemService(AudioManager.class);
        return am != null && am.getStreamVolume(AudioManager.STREAM_MUSIC) > 0;
    }

    boolean volumeReady() {
        if (isVolumeOn()) return true;
        toast(remoteMode ? "Hãy tăng âm lượng đa phương tiện để nghe lời nhắc"
                : "Hãy tăng âm lượng đa phương tiện để nghe lời nhắc và tiếng bíp");
        return false;
    }

    boolean audioReady() {
        if (!volumeReady()) return false;
        if (remoteMode) return true;
        try {
            if (tone == null) tone = new ToneGenerator(AudioManager.STREAM_MUSIC, 85);
            return true;
        } catch (RuntimeException e) {
            toast("Không khởi tạo được tiếng bíp");
            return false;
        }
    }

    public boolean beep() {
        try {
            return audioReady() && tone.startTone(ToneGenerator.TONE_DTMF_5, Sequence.BEEP_MS);
        } catch (RuntimeException e) {
            return false;
        }
    }

    void previewAudio() {
        if (plan.items.isEmpty() || !speechReady() || !audioReady()) return;
        previewId = "preview-" + (++previewCount);
        String txt = remoteMode ? "Tiếp theo, " + plan.items.get(0).vi : plan.items.get(0).vi;
        if (voice.speak(txt, TextToSpeech.QUEUE_FLUSH, null, previewId) == TextToSpeech.ERROR) {
            previewId = null;
            toast("Không đọc được lời nhắc");
        }
    }

    boolean hasVietnameseVoice() {
        return vi && voice != null && voice.getVoice() != null
                && "vi".equals(voice.getVoice().getLocale().getLanguage());
    }

    boolean speechReady() {
        if (hasVietnameseVoice()) return true;
        toast("Chưa có giọng Việt. Cài dữ liệu đọc tiếng Việt trong cài đặt TTS rồi mở lại.");
        return false;
    }

    void openTtsSettings() {
        try {
            startActivity(new Intent("com.android.settings.TTS_SETTINGS"));
        } catch (ActivityNotFoundException e) {
            toast("Mở Cài đặt > Hỗ trợ tiếp cận > Chuyển văn bản thành giọng nói");
        }
    }

    public void stopSpeaking() { if (voice != null) voice.stop(); }

    public void speak(String s, int id) {
        if (!speechReady() || voice.speak(s, TextToSpeech.QUEUE_FLUSH, null, "step-" + id) == TextToSpeech.ERROR) {
            seq.spoken(id, false);
        }
    }

    Plan load(File f) throws Exception {
        Plan p = Plan.parse(Plan.read(new AtomicFile(f).openRead()), actions);
        p.id = f.getName().replace(".json", "");
        return p;
    }

    void rememberSelection() {
        ArrayList<String> ids = new ArrayList<>();
        for (Plan item : queue) ids.add(item.id);
        getPreferences(0).edit()
                .putString("queue", TextUtils.join(",", ids))
                .putString("last", plan.id)
                .apply();
    }

    void restoreSelection() {
        String saved = getPreferences(0).getString("queue", "");
        if (saved.isEmpty()) return;
        try {
            for (String id : saved.split(",")) queue.add(load(new File(plans, id + ".json")));
            plan = queue.get(0);
        } catch (Exception e) {
            queue.clear();
            toast("Hãy chọn lại danh sách kịch bản");
        }
    }

    void usePlans(List<Plan> selected) {
        if (selected.isEmpty()) return;
        Runnable apply = () -> {
            compact = true;
            plan = selected.get(0);
            queue.clear();
            if (selected.size() > 1) queue.addAll(selected);
            dirty = false;
            rememberSelection();
            setup();
        };
        if (changed()) confirm("Bỏ thay đổi chưa lưu?", "Các chỉnh sửa hiện tại chưa được lưu sẽ bị hủy.", "Chuyển kịch bản", false, apply);
        else apply.run();
    }

    String estimate(Plan item) {
        for (Sequence.Step step : item.items) if (step.stairs()) return "≈ " + duration(item.total());
        return duration(item.total());
    }

    String planInfo(Plan item) {
        if (remoteMode) return item.items.size() + " bước · Nút bấm · " + item.hz + " Hz";
        return item.items.size() + " bước · " + estimate(item) + " · " + item.hz + " Hz";
    }

    void switchMode(boolean useRemote) {
        if (remoteMode == useRemote) return;
        if (name != null) plan.name = name.getText().toString().trim();
        remoteMode = useRemote;
        getPreferences(0).edit().putBoolean("remoteMode", remoteMode).apply();
        setup();
    }

    // =========================================================================
    // SETUP SCREEN
    // =========================================================================

    void setup() {
        invalidTimes.clear();
        transitionWarn = null;
        fixTransitionsBtn = null;
        remoteStatusView = null;
        remoteRunStatus = null;
        liveStrip = null;

        renderSetupTopBar();
        body.removeAllViews();
        body.requestFocus();
        scroll.scrollTo(0, 0);

        audioBanner = theme.column(this, body);
        refreshAudioBanner();

        drawDevicesAndModeCard();
        drawPlanSectionCard();
        renderSetupBottomBar();
    }

    private void renderSetupTopBar() {
        topBar.removeAllViews();
        Button back = theme.iconPillButton(this, topBar, "←", "Quay lại",
                theme.surfaceSubtle, theme.ink, Color.TRANSPARENT, this::onBackPressed);
        back.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        back.setMinWidth(dp(42));
        back.setMinimumWidth(dp(42));
        back.setMinHeight(dp(42));
        back.setMinimumHeight(dp(42));
        back.setPadding(0, 0, 0, 0);
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(42)));

        LinearLayout titleCol = theme.column(this, topBar);
        titleCol.setPadding(dp(8), 0, dp(4), 0);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        topTitle = theme.text(titleCol, "Thu dữ liệu", 16f, theme.ink, true);
        topTitle.setMaxLines(2);
        topTitle.setEllipsize(TextUtils.TruncateAt.END);
        topSubtitle = theme.text(titleCol, remoteMode ? "ESP Remote" : "Tự động",
                11.5f, theme.primary, true);
        topSubtitle.setSingleLine(true);
        topSubtitle.setEllipsize(TextUtils.TruncateAt.END);

        int csvCount = files(runs, ".csv").length;
        String histLabel = csvCount > 0 ? "CSV (" + csvCount + ")" : "Lịch sử";
        historyBtn = theme.button(this, topBar, histLabel, theme.surfaceSubtle, theme.ink, theme.stroke, 40, this::history);
        historyBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        historyBtn.setSingleLine(true);
        historyBtn.setMinWidth(0);
        historyBtn.setMinimumWidth(0);
        historyBtn.setMinHeight(dp(40));
        historyBtn.setMinimumHeight(dp(40));
        historyBtn.setPadding(dp(11), 0, dp(11), 0);
        historyBtn.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(40)));
        UiTheme.setMargin(historyBtn, 0, 0, dp(6), 0);

        Button help = theme.iconPillButton(this, topBar, "?", "Hướng dẫn nhanh",
                theme.surfaceTinted, theme.primary, theme.surfaceTintedStroke, this::showHelp);
        help.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
        help.setMinWidth(dp(40));
        help.setMinimumWidth(dp(40));
        help.setMinHeight(dp(40));
        help.setMinimumHeight(dp(40));
        help.setPadding(0, 0, 0, 0);
    }

    void refreshAudioBanner() {
        if (audioBanner == null || dead) return;
        audioBanner.removeAllViews();
        boolean volOk = isVolumeOn();
        boolean ttsOk = hasVietnameseVoice();
        if (volOk && ttsOk) {
            audioBanner.setVisibility(View.GONE);
            return;
        }
        audioBanner.setVisibility(View.VISIBLE);
        LinearLayout box = theme.row(this, audioBanner);
        box.setBackground(theme.bordered(theme.amberBg, theme.amberStroke, 1, 16));
        box.setPadding(dp(12), dp(10), dp(12), dp(10));
        UiTheme.setMargin(box, 0, dp(4), 0, 0);

        LinearLayout info = theme.column(this, box);
        info.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        String msg = !ttsOk
                ? "Chưa có giọng đọc tiếng Việt (TTS)"
                : "Âm lượng đa phương tiện đang tắt";
        theme.text(info, msg, 13.5f, theme.amber, true);
        theme.text(info, !ttsOk ? "Cài dữ liệu tiếng Việt để máy đọc lời nhắc."
                : "Tăng âm lượng để nghe nhắc bước và tiếng bíp.", 12f, theme.muted, false);

        Button action = theme.button(this, box, !ttsOk ? "Cài TTS" : "Thử âm",
                theme.surface, theme.amber, theme.amberStroke, 44,
                !ttsOk ? this::openTtsSettings : this::previewAudio);
        action.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        action.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(44)));
        UiTheme.setMargin(action, dp(8), 0, 0, 0);
    }

    private void drawDevicesAndModeCard() {
        LinearLayout card = theme.card(this, body, 6);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));

        LinearLayout header = theme.row(this, card);
        TextView title = theme.text(header, "1. Thiết bị", 16.5f, theme.ink, true);
        title.setSingleLine(true);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));

        Button testAudio = theme.button(this, header, "Thử âm", theme.surfaceSubtle, theme.primary,
                theme.stroke, 38, this::previewAudio);
        testAudio.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        testAudio.setMinHeight(dp(38));
        testAudio.setMinimumHeight(dp(38));
        testAudio.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(38)));
        testAudio.setPadding(dp(12), 0, dp(12), 0);

        // Segmented pill switch with crisp non-truncating labels
        LinearLayout track = theme.row(this, card);
        track.setBackground(theme.bordered(theme.surfaceSubtle, theme.stroke, 1, 14));
        track.setPadding(dp(4), dp(4), dp(4), dp(4));
        UiTheme.setMargin(track, 0, dp(8), 0, dp(5));

        addModeTab(track, "Tự động", !remoteMode, () -> switchMode(false));
        addModeTab(track, "ESP Remote", remoteMode, () -> switchMode(true));

        TextView modeHint = theme.text(card,
                remoteMode ? "Không giới hạn giờ & không bíp. Chuyển bước bằng nút ESP32 (GPIO5) hoặc nút màn hình."
                           : "Tự đếm giờ từng bước và phát bíp chuyển (cầu thang bấm tay).",
                12f, theme.muted, false);
        modeHint.setLineSpacing(dp(2), 1f);

        theme.divider(this, card, 8);

        LinearLayout sensorHeader = theme.row(this, card);
        TextView sLabel = theme.text(sensorHeader, "Cảm biến IMU", 14.5f, theme.ink, true);
        sLabel.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        theme.pillBadge(this, sensorHeader,
                devices.isEmpty() ? "Chưa kết nối" : devices.size() + " thiết bị",
                devices.isEmpty() ? theme.surfaceSubtle : theme.surfaceTinted,
                devices.isEmpty() ? theme.muted : theme.primary,
                devices.isEmpty() ? theme.stroke : theme.surfaceTintedStroke);

        peers = theme.column(this, card);
        theme.enableTransitions(peers);
        UiTheme.setMargin(peers, 0, dp(6), 0, dp(6));
        refreshDevices();

        Button scanBtn = devices.isEmpty()
                ? theme.tonalButton(this, card, "+ Quét cảm biến BLE", () -> scan(false))
                : theme.subtleButton(this, card, "+ Thêm cảm biến BLE", () -> scan(false));
        scanBtn.setMinHeight(dp(44));
        scanBtn.setMinimumHeight(dp(44));

        if (remoteMode) {
            theme.divider(this, card, 10);
            LinearLayout rBox = theme.column(this, card);
            rBox.setBackground(theme.bordered(theme.surfaceSubtle, theme.stroke, 1, 14));
            rBox.setPadding(dp(12), dp(10), dp(12), dp(10));
            theme.text(rBox, "ESP32 Remote (GPIO5 · Tùy chọn)", 14f, theme.ink, true);
            remoteStatusView = theme.text(rBox, "", 12.5f, theme.muted, false);
            UiTheme.setMargin(remoteStatusView, 0, dp(2), 0, dp(8));
            LinearLayout rBtns = theme.row(this, rBox);
            Button rScan = theme.tonalButton(this, rBtns, "Quét & nối Remote", () -> scan(true));
            rScan.setMinHeight(dp(44));
            rScan.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            if (remote != null) {
                UiTheme.setMargin(rScan, 0, 0, dp(8), 0);
                Button rDisc = theme.subtleButton(this, rBtns, "Ngắt", () -> {
                    if (remote != null) { remote.close(); remote = null; refreshRemoteUi(); toast("Đã ngắt ESP Remote"); }
                });
                rDisc.setMinHeight(dp(44));
                rDisc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            }
            refreshRemoteUi();
        }
    }

    private void addModeTab(LinearLayout track, String label, boolean selected, Runnable onClick) {
        TextView tab = theme.text(track, label, 13f, selected ? theme.primary : theme.muted, selected);
        tab.setGravity(Gravity.CENTER);
        tab.setMinHeight(dp(42));
        tab.setPadding(dp(6), dp(6), dp(6), dp(6));
        tab.setMaxLines(2);
        tab.setEllipsize(TextUtils.TruncateAt.END);
        tab.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        if (selected) {
            tab.setBackground(theme.bordered(theme.surface, theme.stroke, 1, 11));
        } else {
            tab.setBackground(theme.ripple(Color.TRANSPARENT, theme.primaryRipple, Color.TRANSPARENT, 0, 11));
        }
        tab.setClickable(true);
        tab.setFocusable(true);
        tab.setOnClickListener(v -> { UiTheme.hapticTap(v); onClick.run(); });
    }

    private void drawPlanSectionCard() {
        LinearLayout card = theme.card(this, body, 10);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));

        LinearLayout header = theme.row(this, card);
        TextView title = theme.text(header, "2. Kịch bản", 16.5f, theme.ink, true);
        title.setSingleLine(true);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));

        Button bNew = theme.button(this, header, "+ Tạo mới", theme.surfaceSubtle,
                theme.ink, theme.stroke, 40, () -> replacePlan(new Plan()));
        bNew.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        bNew.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(40)));

        // Roomy 2-button quick action row (safe at 360dp & large font scales)
        LinearLayout quickRow = theme.row(this, card);
        UiTheme.setMargin(quickRow, 0, dp(10), 0, dp(10));
        Button pickBtn = theme.tonalButton(this, quickRow, "Thư viện ▾", () -> openLibrary(false));
        pickBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        pickBtn.setSingleLine(true);
        pickBtn.setMinHeight(dp(44));
        pickBtn.setMinimumHeight(dp(44));
        UiTheme.setMargin(pickBtn, 0, 0, dp(8), 0);

        Button bImport = theme.subtleButton(this, quickRow, "Nhập tệp", this::pickFile);
        bImport.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        bImport.setSingleLine(true);
        bImport.setMinHeight(dp(44));
        bImport.setMinimumHeight(dp(44));

        if (!getPreferences(0).getString("recentIds", "").isEmpty()) {
            Button bRecent = theme.button(this, card, "Mở bộ vừa nhập ›", theme.surfaceTinted,
                    theme.primary, theme.surfaceTintedStroke, 42, () -> openLibrary(true));
            bRecent.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            UiTheme.setMargin(bRecent, 0, 0, 0, dp(10));
        }

        theme.divider(this, card, 4);

        if (queue.isEmpty()) {
            if (compact && !plan.items.isEmpty()) drawSelectedPlan(card);
            else drawEditor(card);
        } else {
            name = null;
            timelines.clear();
            steps = null;
            summary = null;
            drawQueue(card);
        }
    }

    private void drawSelectedPlan(LinearLayout card) {
        name = null;
        timelines.clear();
        steps = null;
        summary = null;

        TextView pTitle = theme.text(card, plan.name, 17.5f, theme.ink, true);
        pTitle.setMaxLines(2);
        pTitle.setEllipsize(TextUtils.TruncateAt.END);
        UiTheme.setMargin(pTitle, 0, dp(6), 0, dp(6));

        LinearLayout chips = theme.row(this, card);
        UiTheme.setMargin(chips, 0, 0, 0, dp(8));

        TextView stepPill = theme.pillBadge(this, chips, plan.items.size() + " bước",
                theme.surfaceSubtle, theme.ink, theme.stroke);
        UiTheme.setMargin(stepPill, 0, 0, dp(6), 0);

        TextView timePill = theme.pillBadge(this, chips,
                remoteMode ? "Nút bấm" : estimate(plan),
                theme.surfaceSubtle, theme.ink, theme.stroke);
        timePill.setFontFeatureSettings("tnum");
        UiTheme.setMargin(timePill, 0, 0, dp(6), 0);

        // Quick 1-tap rate chip
        TextView ratePill = theme.pillBadge(this, chips, plan.hz + " Hz ⇄",
                theme.surfaceTinted, theme.primary, theme.surfaceTintedStroke);
        ratePill.setClickable(true);
        ratePill.setFocusable(true);
        ratePill.setContentDescription("Đổi tần số lấy mẫu");
        ratePill.setOnClickListener(v -> {
            UiTheme.hapticTap(v);
            plan.hz = plan.hz == 50 ? 100 : 50;
            ratePill.setText(plan.hz + " Hz ⇄");
            try { plan.save(plans); getPreferences(0).edit().putString("last", plan.id).apply(); }
            catch (Exception ignored) {}
            renderSetupBottomBar();
            toast("Đã đặt tần số " + plan.hz + " Hz");
        });

        ActionStrip strip = new ActionStrip(this, card);
        strip.show(plan.items, idx -> previewDialog(plan, null));

        List<String> issues = PlanTransitions.issues(plan.items, actions);
        if (!issues.isEmpty()) {
            LinearLayout warnRow = theme.row(this, card);
            warnRow.setBackground(theme.bordered(theme.amberBg, theme.amberStroke, 1, 12));
            warnRow.setPadding(dp(10), dp(8), dp(10), dp(8));
            UiTheme.setMargin(warnRow, 0, dp(8), 0, 0);
            TextView warnTxt = theme.text(warnRow, "Thiếu " + issues.size() + " đoạn chuyển tiếp (tự chèn khi thu).",
                    12.5f, theme.amber, false);
            warnTxt.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
            Button fixNow = theme.button(this, warnRow, "Chèn ngay", theme.surface, theme.amber,
                    theme.amberStroke, 38, () -> {
                        PlanTransitions.Result res = PlanTransitions.normalize(plan.items, actions);
                        if (res.inserted > 0) {
                            plan.items.clear();
                            plan.items.addAll(res.steps);
                            try { plan.save(plans); } catch (Exception ignored) {}
                            setup();
                            toast("Đã chèn " + res.inserted + " bước chuyển tiếp");
                        }
                    });
            fixNow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            fixNow.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(38)));
            UiTheme.setMargin(fixNow, dp(8), 0, 0, 0);
        }

        LinearLayout row = theme.row(this, card);
        UiTheme.setMargin(row, 0, dp(10), 0, 0);
        Button viewAll = theme.subtleButton(this, row, "Xem bước", () -> previewDialog(plan, null));
        viewAll.setSingleLine(true);
        UiTheme.setMargin(viewAll, 0, 0, dp(8), 0);
        Button editBtn = theme.tonalButton(this, row, "Chỉnh sửa", () -> { compact = false; setup(); });
        editBtn.setSingleLine(true);
    }

    private void drawQueue(LinearLayout card) {
        long total = 0;
        int stepsCount = 0;
        for (Plan item : queue) {
            total += item.total();
            stepsCount += item.items.size();
        }
        LinearLayout top = theme.row(this, card);
        UiTheme.setMargin(top, 0, dp(6), 0, dp(6));
        LinearLayout info = theme.column(this, top);
        info.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        theme.text(info, queue.size() + " kịch bản liên tiếp", 17f, theme.ink, true);
        TextView sub = theme.text(info,
                remoteMode ? stepsCount + " bước · Điều khiển nút bấm"
                           : stepsCount + " bước · ≈ " + duration(total),
                13f, theme.primary, true);
        sub.setFontFeatureSettings("tnum");

        Button clearQ = theme.button(this, top, "Chọn 1", theme.surfaceSubtle, theme.muted,
                theme.stroke, 40, () -> usePlans(Collections.singletonList(queue.get(0))));
        clearQ.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        clearQ.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(40)));

        for (int i = 0; i < queue.size(); i++) {
            final int n = i;
            Plan item = queue.get(i);
            LinearLayout row = theme.row(this, card);
            row.setBackground(theme.bordered(theme.surfaceSubtle, theme.stroke, 1, 14));
            row.setPadding(dp(12), dp(8), dp(8), dp(8));
            UiTheme.setMargin(row, 0, dp(6), 0, 0);

            LinearLayout qInfo = theme.column(this, row);
            qInfo.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
            qInfo.setClickable(true);
            qInfo.setFocusable(true);
            qInfo.setOnClickListener(v -> previewDialog(item, null));
            TextView qTitle = theme.text(qInfo, (n + 1) + ". " + item.name, 14.5f, theme.ink, true);
            qTitle.setMaxLines(2);
            qTitle.setEllipsize(TextUtils.TruncateAt.END);
            theme.text(qInfo, planInfo(item) + " · Chạm xem", 12f, theme.muted, false);

            for (int dir : new int[]{-1, 1}) {
                Button arrow = theme.iconPillButton(this, row, dir < 0 ? "↑" : "↓",
                        (dir < 0 ? "Đưa lên " : "Đưa xuống ") + item.name,
                        theme.surface, theme.ink, theme.stroke, () -> {
                            Collections.swap(queue, n, n + dir);
                            plan = queue.get(0);
                            rememberSelection();
                            setup();
                        });
                arrow.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(42)));
                arrow.setPadding(0, 0, 0, 0);
                arrow.setVisibility(n + dir < 0 || n + dir >= queue.size() ? View.INVISIBLE : View.VISIBLE);
                UiTheme.setMargin(arrow, dp(4), 0, 0, 0);
            }
        }
    }

    private void drawEditor(LinearLayout card) {
        TextView nameLabel = theme.text(card, "Tên kịch bản", 12.5f, theme.muted, true);
        UiTheme.setMargin(nameLabel, 0, dp(8), 0, dp(4));
        name = styledField(card, "Ví dụ: Kịch bản đi bộ cơ bản", plan.name);

        LinearLayout rateRow = theme.row(this, card);
        UiTheme.setMargin(rateRow, 0, dp(10), 0, dp(8));
        summary = theme.text(rateRow, "", 13.5f, theme.muted, true);
        summary.setFontFeatureSettings("tnum");
        summary.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));

        // 50/100 Hz toggle pill
        LinearLayout hzTrack = theme.row(this, rateRow);
        hzTrack.setBackground(theme.bordered(theme.surfaceSubtle, theme.stroke, 1, 12));
        hzTrack.setPadding(dp(3), dp(3), dp(3), dp(3));
        hzTrack.setLayoutParams(new LinearLayout.LayoutParams(-2, -2));
        for (final int hzOption : new int[]{50, 100}) {
            boolean active = plan.hz == hzOption;
            TextView pill = theme.text(hzTrack, hzOption + " Hz", 12.5f,
                    active ? theme.primary : theme.muted, active);
            pill.setPadding(dp(12), dp(7), dp(12), dp(7));
            pill.setGravity(Gravity.CENTER);
            if (active) pill.setBackground(theme.bordered(theme.surface, theme.stroke, 1, 9));
            pill.setClickable(true);
            pill.setFocusable(true);
            pill.setOnClickListener(v -> {
                if (plan.hz == hzOption) return;
                UiTheme.hapticTap(v);
                plan.hz = hzOption;
                dirty = true;
                plan.name = name.getText().toString().trim();
                setup();
            });
        }

        if (plan.items.isEmpty()) {
            LinearLayout emptyBox = theme.column(this, card);
            emptyBox.setBackground(theme.bordered(theme.surfaceSubtle, theme.stroke, 1, 14));
            emptyBox.setPadding(dp(14), dp(12), dp(14), dp(12));
            UiTheme.setMargin(emptyBox, 0, dp(4), 0, dp(8));
            theme.text(emptyBox, "Kịch bản chưa có bước nào", 14f, theme.ink, true);
            theme.text(emptyBox, "Thêm từng hành động hoặc chọn nhanh mẫu khởi tạo:", 12.5f, theme.muted, false);
            LinearLayout presetRow = theme.row(this, emptyBox);
            UiTheme.setMargin(presetRow, 0, dp(8), 0, 0);
            Button pBasic = theme.tonalButton(this, presetRow, "Mẫu cơ bản", () -> {
                if (name.getText().toString().trim().isEmpty()) name.setText("Cơ bản · Đứng Đi Ngồi");
                plan.items.add(new Sequence.Step("Standing", actions.get("Standing"), 5));
                plan.items.add(new Sequence.Step("Walking", actions.get("Walking"), 10));
                plan.items.add(new Sequence.Step("SittingDown", actions.get("SittingDown"), 4));
                plan.items.add(new Sequence.Step("Sitting", actions.get("Sitting"), 10));
                dirty = true;
                drawSteps();
            });
            pBasic.setMinHeight(dp(42));
            pBasic.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            UiTheme.setMargin(pBasic, 0, 0, dp(6), 0);

            Button pStairs = theme.tonalButton(this, presetRow, "Mẫu cầu thang", () -> {
                if (name.getText().toString().trim().isEmpty()) name.setText("Cầu thang");
                plan.items.add(new Sequence.Step("Walking", actions.get("Walking"), 6));
                plan.items.add(new Sequence.Step("UpStair", actions.get("UpStair"), 6));
                plan.items.add(new Sequence.Step("Standing", actions.get("Standing"), 5));
                plan.items.add(new Sequence.Step("DownStair", actions.get("DownStair"), 6));
                plan.items.add(new Sequence.Step("Standing", actions.get("Standing"), 5));
                dirty = true;
                drawSteps();
            });
            pStairs.setMinHeight(dp(42));
            pStairs.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        }

        transitionWarn = theme.text(card, "", 12.5f, theme.amber, false);
        transitionWarn.setBackground(theme.bordered(theme.amberBg, theme.amberStroke, 1, 12));
        transitionWarn.setPadding(dp(10), dp(8), dp(10), dp(8));
        transitionWarn.setVisibility(View.GONE);

        fixTransitionsBtn = theme.button(this, card, "", theme.amberBg, theme.amber,
                theme.amberStroke, 44, this::fixTransitions);
        fixTransitionsBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        fixTransitionsBtn.setVisibility(View.GONE);
        UiTheme.setMargin(fixTransitionsBtn, 0, dp(6), 0, dp(4));

        steps = theme.column(this, card);
        theme.enableTransitions(steps);
        drawSteps();

        Button addBtn = theme.tonalButton(this, card, "+ Thêm hành động", this::addStep);
        UiTheme.setMargin(addBtn, 0, dp(8), 0, dp(10));

        LinearLayout tools1 = theme.row(this, card);
        Button saveBtn = theme.primaryButton(this, tools1, "Lưu kịch bản", () -> {
            if (save()) {
                compact = true;
                setup();
                toast("Đã lưu kịch bản");
            }
        });
        UiTheme.setMargin(saveBtn, 0, 0, dp(6), 0);
        Button doneBtn = theme.subtleButton(this, tools1, "Thu gọn", () -> {
            if (plan.items.isEmpty()) { toast("Thêm ít nhất 1 bước"); return; }
            if (changed()) confirm("Lưu trước khi thu gọn?", "Bạn có muốn lưu thay đổi vừa chỉnh sửa?", "Lưu & thu gọn", false, () -> {
                if (save()) { compact = true; setup(); }
            });
            else { compact = true; setup(); }
        });

        LinearLayout tools2 = theme.row(this, card);
        UiTheme.setMargin(tools2, 0, dp(6), 0, 0);
        Button copyBtn = theme.subtleButton(this, tools2, "Lưu bản sao", () -> {
            String old = plan.id;
            plan.id = UUID.randomUUID().toString();
            if (save()) toast("Đã lưu bản sao");
            else plan.id = old;
        });
        copyBtn.setMinHeight(dp(44));
        copyBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        UiTheme.setMargin(copyBtn, 0, 0, dp(6), 0);

        Button jsonBtn = theme.subtleButton(this, tools2, "Xuất JSON", () -> {
            if (save()) {
                try {
                    exportText = plan.json();
                    exportFile = null;
                    export("application/json", "kich-ban.json");
                } catch (Exception e) {
                    toast(e.toString());
                }
            }
        });
        jsonBtn.setMinHeight(dp(44));
        jsonBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
    }

    private void renderSetupBottomBar() {
        bottomBar.removeAllViews();
        bottomBar.setVisibility(View.VISIBLE);
        if (bottomHairline != null) bottomHairline.setVisibility(View.VISIBLE);
        bottomStatus = theme.text(bottomBar, "", 12.5f, theme.muted, true);
        bottomStatus.setMaxLines(2);
        bottomStatus.setEllipsize(TextUtils.TruncateAt.END);
        UiTheme.setMargin(bottomStatus, 0, 0, 0, dp(8));

        bottomPrimaryBtn = theme.primaryButton(this, bottomBar, "", () -> {
            if (devices.isEmpty()) {
                toast("Chọn ít nhất 1 cảm biến IMU để bắt đầu thu");
                scan(false);
            } else {
                startRun();
            }
        });
        bottomPrimaryBtn.setMinHeight(dp(50));
        bottomPrimaryBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        updateBottomCta();
    }

    void updateBottomCta() {
        if (bottomStatus == null || bottomPrimaryBtn == null || seq.busy() || dead) return;
        boolean hasPlan = queue.isEmpty() ? !plan.items.isEmpty() : !queue.isEmpty();
        if (devices.isEmpty()) {
            bottomStatus.setText("Bước tiếp theo: Kết nối ít nhất 1 cảm biến IMU");
            bottomStatus.setTextColor(theme.amber);
            bottomPrimaryBtn.setText("Bắt đầu thu dữ liệu");
            bottomPrimaryBtn.setEnabled(true);
            bottomPrimaryBtn.setAlpha(0.72f);
            return;
        }
        int readyCount = 0;
        String waitingPos = null;
        String brokenPos = null;
        for (Sensor s : devices.values()) {
            if (s.ready && !s.writing) readyCount++;
            else if (s.link != null && waitingPos == null) waitingPos = s.position;
            else if (s.link == null && brokenPos == null) brokenPos = s.position;
        }
        if (brokenPos != null) {
            bottomStatus.setText("Mất kết nối " + brokenPos + " · Bấm Nối lại hoặc Bỏ");
            bottomStatus.setTextColor(theme.danger);
            bottomPrimaryBtn.setText("Bắt đầu thu dữ liệu");
            bottomPrimaryBtn.setEnabled(false);
            bottomPrimaryBtn.setAlpha(0.48f);
            return;
        }
        if (waitingPos != null || readyCount == 0) {
            bottomStatus.setText("Đang kết nối " + (waitingPos == null ? "cảm biến" : waitingPos) + "…");
            bottomStatus.setTextColor(theme.amber);
            bottomPrimaryBtn.setText("Đang kết nối cảm biến…");
            bottomPrimaryBtn.setEnabled(false);
            bottomPrimaryBtn.setAlpha(0.55f);
            return;
        }
        if (!hasPlan) {
            bottomStatus.setText("Thêm ít nhất 1 bước vào kịch bản trước khi thu");
            bottomStatus.setTextColor(theme.amber);
            bottomPrimaryBtn.setText("Bắt đầu thu dữ liệu");
            bottomPrimaryBtn.setEnabled(false);
            bottomPrimaryBtn.setAlpha(0.48f);
            return;
        }
        String summaryStr = queue.isEmpty()
                ? plan.items.size() + " bước · " + (remoteMode ? "Nút bấm" : estimate(plan)) + " · " + plan.hz + " Hz"
                : queue.size() + " kịch bản liên tiếp";
        bottomStatus.setText("✓ " + readyCount + " cảm biến sẵn sàng · " + summaryStr);
        bottomStatus.setTextColor(theme.success);
        bottomPrimaryBtn.setText(queue.isEmpty() ? "Bắt đầu thu dữ liệu" : "Thu " + queue.size() + " kịch bản liên tiếp");
        bottomPrimaryBtn.setEnabled(true);
        bottomPrimaryBtn.setAlpha(1f);
    }

    // =========================================================================
    // STEPS EDITOR
    // =========================================================================

    void fixTransitions() {
        PlanTransitions.Result res = PlanTransitions.normalize(plan.items, actions);
        if (res.inserted == 0) return;
        plan.items.clear();
        plan.items.addAll(res.steps);
        dirty = true;
        drawSteps();
        toast("Đã chèn " + res.inserted + " bước chuyển trạng thái");
    }

    void drawSteps() {
        steps.removeAllViews();
        timelines.clear();
        for (int i = 0; i < plan.items.size(); i++) {
            final int n = i;
            Sequence.Step st = plan.items.get(i);
            LinearLayout item = theme.column(this, steps);
            item.setBackground(theme.bordered(theme.surfaceSubtle, theme.stroke, 1, 14));
            item.setPadding(dp(10), dp(10), dp(10), dp(8));
            UiTheme.setMargin(item, 0, dp(6), 0, 0);

            LinearLayout topLine = theme.row(this, item);
            TextView numBadge = theme.text(topLine, String.valueOf(n + 1), 12.5f, theme.primary, true);
            numBadge.setGravity(Gravity.CENTER);
            numBadge.setBackground(theme.bordered(theme.surfaceTinted, theme.surfaceTintedStroke, 1, 14));
            numBadge.setLayoutParams(new LinearLayout.LayoutParams(dp(28), dp(28)));
            UiTheme.setMargin(numBadge, 0, 0, dp(8), 0);

            Button actionBtn = theme.button(this, topLine, st.vi + " ▾", theme.surface, theme.ink,
                    theme.stroke, 44, () -> chooseAction(n));
            actionBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            actionBtn.setMaxLines(2);
            actionBtn.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            actionBtn.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
            UiTheme.setMargin(actionBtn, 0, 0, dp(8), 0);

            if (remoteMode) {
                theme.pillBadge(this, topLine, "Nút bấm", theme.surfaceTinted, theme.primary, theme.surfaceTintedStroke);
                timelines.add(theme.text(item, "", 12f, theme.muted, false));
            } else {
                EditText time = durationField(topLine, invalidTimes.getOrDefault(st, seconds(st.millis).replace('.', ',')));
                time.setBackground(theme.bordered(theme.surface, theme.stroke, 1, 10));
                time.setLayoutParams(new LinearLayout.LayoutParams(dp(74), dp(44)));
                time.setMinHeight(dp(44));
                time.setPadding(dp(8), 0, dp(8), 0);
                time.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
                time.setTextColor(theme.primary);
                time.setSelectAllOnFocus(true);
                time.setContentDescription("Thời lượng bước " + (n + 1) + " tính bằng giây");
                time.setImeOptions(EditorInfo.IME_ACTION_DONE);
                TextView unit = theme.text(topLine, "s", 13.5f, theme.muted, true);
                UiTheme.setMargin(unit, dp(4), 0, 0, 0);

                TextView tl = theme.text(item, "", 12f, theme.muted, false);
                tl.setFontFeatureSettings("tnum");
                timelines.add(tl);

                time.addTextChangedListener(new TextWatcher() {
                    public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    public void onTextChanged(CharSequence s, int start, int before, int count) {}
                    public void afterTextChanged(Editable value) {
                        Sequence.Step current = plan.items.get(n);
                        try {
                            Sequence.Step updated = new Sequence.Step(current.code, current.vi, parseSeconds(time));
                            invalidTimes.remove(current);
                            plan.items.set(n, updated);
                        } catch (IllegalArgumentException e) {
                            invalidTimes.put(current, value.toString());
                        }
                        dirty = true;
                        refreshTimeline();
                    }
                });
            }

            LinearLayout bottomLine = theme.row(this, item);
            UiTheme.setMargin(bottomLine, 0, dp(6), 0, 0);
            TextView tlView = timelines.get(n);
            ((ViewGroup) tlView.getParent()).removeView(tlView);
            tlView.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
            bottomLine.addView(tlView);

            Button up = theme.iconPillButton(this, bottomLine, "↑", "Đưa lên bước " + (n + 1),
                    theme.surface, theme.ink, theme.stroke, () -> move(n, -1));
            up.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(38)));
            up.setMinHeight(dp(38));
            up.setMinimumHeight(dp(38));
            up.setPadding(0, 0, 0, 0);
            up.setVisibility(n == 0 ? View.INVISIBLE : View.VISIBLE);
            UiTheme.setMargin(up, dp(4), 0, 0, 0);

            Button down = theme.iconPillButton(this, bottomLine, "↓", "Đưa xuống bước " + (n + 1),
                    theme.surface, theme.ink, theme.stroke, () -> move(n, 1));
            down.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(38)));
            down.setMinHeight(dp(38));
            down.setMinimumHeight(dp(38));
            down.setPadding(0, 0, 0, 0);
            down.setVisibility(n == plan.items.size() - 1 ? View.INVISIBLE : View.VISIBLE);
            UiTheme.setMargin(down, dp(4), 0, 0, 0);

            Button del = theme.iconPillButton(this, bottomLine, "✕", "Xóa bước " + (n + 1),
                    theme.dangerBg, theme.danger, theme.dangerStroke, () -> {
                        invalidTimes.remove(plan.items.remove(n));
                        dirty = true;
                        drawSteps();
                    });
            del.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(38)));
            del.setMinHeight(dp(38));
            del.setMinimumHeight(dp(38));
            del.setPadding(0, 0, 0, 0);
            UiTheme.setMargin(del, dp(6), 0, 0, 0);
        }
        refreshTimeline();
        updateBottomCta();
    }

    void refreshTimeline() {
        long at = 0;
        boolean known = true;
        for (int i = 0; i < plan.items.size(); i++) {
            Sequence.Step step = plan.items.get(i);
            TextView label = timelines.get(i);
            if (remoteMode) {
                label.setTextColor(theme.muted);
                label.setText(step.code + " · Chuyển bằng nút bấm");
                continue;
            }
            boolean invalid = invalidTimes.containsKey(step);
            label.setTextColor(invalid ? theme.danger : theme.muted);
            if (invalid) {
                label.setText("Nhập ≥ 0,1 giây (tối đa 3 lẻ)");
                known = false;
            } else if (known) {
                long end = at + step.millis;
                String hint = Sequence.manual(plan.items, i) ? " · Bấm chuyển" : "";
                label.setText("≈ " + duration(at) + " → " + duration(end) + " · " + step.code + hint);
                at = end;
            } else {
                label.setText(step.code);
            }
        }
        if (summary != null) {
            summary.setText(remoteMode
                    ? plan.items.size() + " bước · Nút bấm"
                    : plan.items.size() + " bước · " + (known ? estimate(plan) : "—"));
        }
        if (transitionWarn != null && fixTransitionsBtn != null) {
            PlanTransitions.Result res = PlanTransitions.normalize(plan.items, actions);
            if (res.inserted > 0) {
                StringBuilder msg = new StringBuilder("Thiếu bước chuyển trạng thái:");
                for (String note : res.notes) msg.append("\n• ").append(note);
                transitionWarn.setText(msg.toString());
                transitionWarn.setVisibility(View.VISIBLE);
                fixTransitionsBtn.setText("Tự động chèn chuyển tiếp (+" + res.inserted + ")");
                fixTransitionsBtn.setVisibility(View.VISIBLE);
            } else {
                transitionWarn.setVisibility(View.GONE);
                fixTransitionsBtn.setVisibility(View.GONE);
            }
        }
    }

    void move(int i, int delta) {
        Collections.swap(plan.items, i, i + delta);
        dirty = true;
        drawSteps();
    }

    void chooseAction(int index) {
        Sequence.Step step = plan.items.get(index);
        LinearLayout content = theme.column(this, null);
        content.setPadding(dp(16), dp(16), dp(16), dp(14));
        theme.text(content, "Chọn hành động (Bước " + (index + 1) + ")", 17.5f, theme.ink, true);

        ScrollView sv = new ScrollView(this);
        sv.setPadding(0, dp(10), 0, dp(10));
        GridLayout grid = buildActionGrid(step.code, null);
        sv.addView(grid);
        content.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        final Dialog dialog = newDialog(content);
        for (int i = 0; i < grid.getChildCount(); i++) {
            View child = grid.getChildAt(i);
            final String code = (String) child.getTag();
            child.setOnClickListener(v -> {
                UiTheme.hapticTap(v);
                Sequence.Step updated = new Sequence.Step(code, actions.get(code), step.millis / 1000.0);
                if (invalidTimes.containsKey(step)) invalidTimes.put(updated, invalidTimes.remove(step));
                plan.items.set(index, updated);
                dirty = true;
                drawSteps();
                dialog.dismiss();
            });
        }
        theme.subtleButton(content, "Đóng", dialog::dismiss);
        showTrackedDialog(dialog, true);
    }

    private GridLayout buildActionGrid(String selectedCode, String[] holder) {
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(2);
        for (Map.Entry<String, String> entry : actions.entrySet()) {
            String code = entry.getKey();
            String viName = entry.getValue();
            boolean selected = code.equals(selectedCode);
            TextView tile = theme.text(this, null, viName, 13.5f, selected ? theme.onPrimary : theme.ink, selected);
            tile.setTag(code);
            tile.setGravity(Gravity.CENTER);
            tile.setMinHeight(dp(46));
            tile.setPadding(dp(10), dp(8), dp(10), dp(8));
            tile.setBackground(theme.ripple(
                    selected ? theme.primary : theme.surfaceSubtle,
                    selected ? 0x33FFFFFF : theme.primaryRipple,
                    selected ? Color.TRANSPARENT : theme.stroke,
                    selected ? 0 : 1, 12));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = 0;
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            grid.addView(tile, lp);
        }
        return grid;
    }

    void addStep() {
        LinearLayout content = theme.column(this, null);
        content.setPadding(dp(18), dp(16), dp(18), dp(14));
        theme.text(content, "Thêm hành động mới", 18f, theme.ink, true);

        final String[] pickedCode = {actions.keySet().iterator().next()};
        ScrollView sv = new ScrollView(this);
        sv.setPadding(0, dp(8), 0, dp(8));
        final GridLayout grid = buildActionGrid(pickedCode[0], pickedCode);
        sv.addView(grid);
        content.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        for (int i = 0; i < grid.getChildCount(); i++) {
            View child = grid.getChildAt(i);
            child.setOnClickListener(v -> {
                UiTheme.hapticTap(v);
                pickedCode[0] = (String) v.getTag();
                for (int j = 0; j < grid.getChildCount(); j++) {
                    TextView tv = (TextView) grid.getChildAt(j);
                    boolean sel = pickedCode[0].equals(tv.getTag());
                    tv.setTextColor(sel ? theme.onPrimary : theme.ink);
                    tv.setTypeface(Typeface.create(sel ? "sans-serif-medium" : "sans-serif", sel ? Typeface.BOLD : Typeface.NORMAL));
                    tv.setBackground(theme.ripple(
                            sel ? theme.primary : theme.surfaceSubtle,
                            sel ? 0x33FFFFFF : theme.primaryRipple,
                            sel ? Color.TRANSPARENT : theme.stroke,
                            sel ? 0 : 1, 12));
                }
            });
        }

        final EditText input;
        if (remoteMode) {
            TextView note = theme.text(content, "Chế độ nút bấm: không cần đặt thời lượng.", 13f, theme.muted, false);
            UiTheme.setMargin(note, 0, dp(4), 0, dp(10));
            input = null;
        } else {
            TextView durLbl = theme.text(content, "Thời lượng nhanh (giây)", 12.5f, theme.muted, true);
            UiTheme.setMargin(durLbl, 0, dp(6), 0, dp(4));
            input = durationField(content, "5");
            LinearLayout presets = theme.row(this, content);
            UiTheme.setMargin(presets, 0, dp(6), 0, dp(10));
            for (final String sec : new String[]{"3", "4", "5", "10", "15"}) {
                TextView chip = theme.pillBadge(this, presets, sec + "s",
                        theme.surfaceSubtle, theme.ink, theme.stroke);
                chip.setLayoutParams(new LinearLayout.LayoutParams(0, dp(38), 1f));
                chip.setGravity(Gravity.CENTER);
                chip.setClickable(true);
                chip.setFocusable(true);
                UiTheme.setMargin(chip, dp(2), 0, dp(2), 0);
                chip.setOnClickListener(v -> {
                    UiTheme.hapticTap(v);
                    input.setText(sec);
                    input.setError(null);
                });
            }
        }

        final Dialog dialog = newDialog(content);
        LinearLayout actionsRow = theme.row(this, content);
        Button cancel = theme.subtleButton(actionsRow, "Hủy", dialog::dismiss);
        UiTheme.setMargin(cancel, 0, 0, dp(8), 0);
        theme.primaryButton(actionsRow, "Thêm bước", () -> {
            String code = pickedCode[0];
            try {
                double sec = input == null ? PlanTransitions.HOLD_SECONDS : parseSeconds(input);
                plan.items.add(new Sequence.Step(code, actions.get(code), sec));
                dirty = true;
                drawSteps();
                dialog.dismiss();
            } catch (IllegalArgumentException e) {
                if (input != null) input.setError("Nhập từ 0,1 giây (tối đa 3 lẻ)");
            }
        });
        showTrackedDialog(dialog, true);
    }

    boolean changed() {
        return dirty || (name != null && !name.getText().toString().trim().equals(plan.name));
    }

    void replacePlan(Plan p) {
        Runnable apply = () -> {
            compact = false;
            queue.clear();
            plan = p;
            dirty = false;
            rememberSelection();
            setup();
        };
        if (changed()) confirm("Bỏ thay đổi chưa lưu?", "Kịch bản đang chỉnh sửa có thay đổi chưa lưu.", "Bỏ thay đổi", true, apply);
        else apply.run();
    }

    boolean save() {
        if (!remoteMode && !invalidTimes.isEmpty()) {
            toast("Kiểm tra các thời lượng được đánh dấu đỏ");
            return false;
        }
        PlanTransitions.Result res = PlanTransitions.normalize(plan.items, actions);
        if (res.inserted > 0) {
            plan.items.clear();
            plan.items.addAll(res.steps);
            if (steps != null) drawSteps();
            toast("Đã tự động chèn " + res.inserted + " bước chuyển trạng thái");
        }
        String old = plan.name;
        try {
            plan.name = name != null ? name.getText().toString().trim() : plan.name;
            plan.save(plans);
            getPreferences(0).edit().putString("last", plan.id).apply();
            dirty = false;
            return true;
        } catch (Exception e) {
            plan.name = old;
            toast(e.getMessage());
            return false;
        }
    }

    File[] files(File dir, String ext) {
        File[] a = dir.listFiles(f -> f.getName().endsWith(ext));
        if (a == null) return new File[0];
        Arrays.sort(a, (x, y) -> Long.compare(y.lastModified(), x.lastModified()));
        return a;
    }

    // =========================================================================
    // UNIFIED SCENARIO HUB (LIBRARY / RECENT / MULTI-SELECT / SEARCH)
    // =========================================================================

    void openLibrary(final boolean startWithRecent) {
        ArrayList<Plan> allSaved = new ArrayList<>();
        for (File file : files(plans, ".json")) {
            try { allSaved.add(load(file)); }
            catch (Exception ignored) {}
        }
        if (allSaved.isEmpty()) {
            confirm("Chưa có kịch bản nào", "Bạn muốn nhập tệp CSV/JSON/ZIP hay tạo kịch bản mới?", "Nhập tệp", false, this::pickFile);
            return;
        }
        allSaved.sort((a, b) -> a.name.compareToIgnoreCase(b.name));

        ArrayList<Plan> recentList = new ArrayList<>();
        String recentRaw = getPreferences(0).getString("recentIds", "");
        if (!recentRaw.isEmpty()) {
            for (String id : recentRaw.split(",")) {
                File f = new File(plans, id + ".json");
                if (!f.exists()) continue;
                try { recentList.add(load(f)); } catch (Exception ignored) {}
            }
        }

        final boolean[] recentTab = {startWithRecent && !recentList.isEmpty()};
        final boolean[] multiMode = {false};
        final ArrayList<Plan> selected = new ArrayList<>();

        LinearLayout content = theme.column(this, null);
        content.setPadding(dp(16), dp(16), dp(16), dp(14));

        LinearLayout head = theme.row(this, content);
        final TextView titleTv = theme.text(head, "Thư viện kịch bản", 18.5f, theme.ink, true);
        titleTv.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        final Dialog dialog = newDialog(content);
        Button closeBtn = theme.iconPillButton(this, head, "✕", "Đóng",
                theme.surfaceSubtle, theme.muted, theme.stroke, dialog::dismiss);
        closeBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(42)));
        closeBtn.setMinHeight(dp(42));
        closeBtn.setMinimumHeight(dp(42));
        closeBtn.setPadding(0, 0, 0, 0);

        // Scrollable filter strip so chips never squeeze at large font scales
        android.widget.HorizontalScrollView filterScroll = new android.widget.HorizontalScrollView(this);
        filterScroll.setHorizontalScrollBarEnabled(false);
        UiTheme.setMargin(filterScroll, 0, dp(10), 0, dp(8));
        LinearLayout filterRow = theme.row(this, null);
        filterScroll.addView(filterRow);
        content.addView(filterScroll);

        final Button tabAll = theme.button(this, filterRow, "Tất cả (" + allSaved.size() + ")",
                theme.surfaceSubtle, theme.ink, theme.stroke, 40, null);
        tabAll.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(40)));
        tabAll.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        UiTheme.setMargin(tabAll, 0, 0, dp(6), 0);

        final Button tabRecent = recentList.isEmpty() ? null
                : theme.button(this, filterRow, "Vừa nhập (" + recentList.size() + ")",
                        theme.surfaceSubtle, theme.ink, theme.stroke, 40, null);
        if (tabRecent != null) {
            tabRecent.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(40)));
            tabRecent.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            UiTheme.setMargin(tabRecent, 0, 0, dp(6), 0);
        }

        final Button multiToggle = theme.button(this, filterRow, "Chọn nhiều",
                theme.surfaceSubtle, theme.ink, theme.stroke, 40, null);
        multiToggle.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(40)));
        multiToggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);

        EditText search = styledField(content, "Tìm tên kịch bản…", "");
        search.setMinHeight(dp(44));
        UiTheme.setMargin(search, 0, 0, 0, dp(8));

        ScrollView listScroll = new ScrollView(this);
        final LinearLayout listBox = theme.column(this, null);
        listScroll.addView(listBox);
        content.addView(listScroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        final LinearLayout multiBar = theme.row(this, content);
        UiTheme.setMargin(multiBar, 0, dp(10), 0, 0);
        final Button selectAllBtn = theme.subtleButton(this, multiBar, "Chọn tất cả", null);
        selectAllBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        UiTheme.setMargin(selectAllBtn, 0, 0, dp(8), 0);
        final Button applyMultiBtn = theme.primaryButton(this, multiBar, "Dùng đã chọn", null);
        applyMultiBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);

        final Runnable[] renderList = new Runnable[1];
        Runnable syncTabs = () -> {
            boolean isRecent = recentTab[0];
            tabAll.setBackground(theme.ripple(!isRecent ? theme.surfaceTinted : theme.surfaceSubtle,
                    theme.primaryRipple, !isRecent ? theme.surfaceTintedStroke : theme.stroke, 1, 12));
            tabAll.setTextColor(!isRecent ? theme.primary : theme.muted);
            if (tabRecent != null) {
                tabRecent.setBackground(theme.ripple(isRecent ? theme.surfaceTinted : theme.surfaceSubtle,
                        theme.primaryRipple, isRecent ? theme.surfaceTintedStroke : theme.stroke, 1, 12));
                tabRecent.setTextColor(isRecent ? theme.primary : theme.muted);
            }
            multiToggle.setBackground(theme.ripple(multiMode[0] ? theme.primary : theme.surfaceSubtle,
                    theme.primaryRipple, multiMode[0] ? Color.TRANSPARENT : theme.stroke, multiMode[0] ? 0 : 1, 12));
            multiToggle.setTextColor(multiMode[0] ? theme.onPrimary : theme.ink);

            multiBar.setVisibility(multiMode[0] ? View.VISIBLE : View.GONE);
            if (multiMode[0]) {
                long totalMs = 0;
                for (Plan p : selected) totalMs += p.total();
                titleTv.setText(selected.isEmpty() ? "Chọn nhiều kịch bản"
                        : "Đã chọn " + selected.size() + (remoteMode ? "" : " · ≈ " + duration(totalMs)));
                applyMultiBtn.setEnabled(!selected.isEmpty());
                applyMultiBtn.setAlpha(selected.isEmpty() ? 0.5f : 1f);
                applyMultiBtn.setText(selected.isEmpty() ? "Chọn ít nhất 1" : "Dùng " + selected.size() + " kịch bản");
            } else {
                titleTv.setText(isRecent ? "Bộ vừa nhập · " + recentList.size() : "Thư viện · " + allSaved.size());
            }
        };

        renderList[0] = () -> {
            syncTabs.run();
            listBox.removeAllViews();
            List<Plan> source = recentTab[0] ? recentList : allSaved;
            String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
            ArrayList<Plan> filtered = new ArrayList<>();
            for (Plan p : source) {
                if (q.isEmpty() || p.name.toLowerCase(Locale.ROOT).contains(q)) filtered.add(p);
            }
            selectAllBtn.setText(selected.size() == source.size() && !source.isEmpty() ? "Bỏ chọn" : "Chọn tất cả");

            if (filtered.isEmpty()) {
                TextView empty = theme.text(listBox, "Không tìm thấy kịch bản phù hợp.", 14f, theme.muted, false);
                empty.setPadding(dp(8), dp(20), dp(8), dp(20));
                return;
            }
            for (final Plan item : filtered) {
                boolean isChecked = selected.contains(item);
                boolean isActive = queue.isEmpty() ? item.id.equals(plan.id) : queueContains(item.id);
                LinearLayout row = theme.row(this, listBox);
                row.setBackground(theme.ripple(
                        isChecked ? theme.surfaceTinted : theme.surfaceSubtle,
                        theme.primaryRipple,
                        isChecked ? theme.surfaceTintedStroke : (isActive ? theme.primary : theme.stroke),
                        1, 14));
                row.setPadding(dp(12), dp(10), dp(12), dp(10));
                UiTheme.setMargin(row, 0, dp(4), 0, dp(4));

                if (multiMode[0]) {
                    int idx = selected.indexOf(item);
                    TextView check = theme.text(row, idx >= 0 ? String.valueOf(idx + 1) : "", 13f,
                            idx >= 0 ? theme.onPrimary : theme.muted, true);
                    check.setGravity(Gravity.CENTER);
                    check.setBackground(idx >= 0 ? theme.rounded(theme.primary, 14)
                            : theme.bordered(theme.surface, theme.stroke, 1, 14));
                    check.setLayoutParams(new LinearLayout.LayoutParams(dp(28), dp(28)));
                    UiTheme.setMargin(check, 0, 0, dp(10), 0);
                }

                LinearLayout info = theme.column(this, row);
                info.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
                TextView nameTv = theme.text(info, item.name, 14.5f, theme.ink, true);
                nameTv.setMaxLines(2);
                nameTv.setEllipsize(TextUtils.TruncateAt.END);
                theme.text(info, planInfo(item) + (isActive && !multiMode[0] ? " · Đang chọn" : ""),
                        12f, isActive ? theme.primary : theme.muted, isActive);

                if (!multiMode[0]) {
                    TextView arrow = theme.text(row, "›", 20f, theme.muted, false);
                    UiTheme.setMargin(arrow, dp(8), 0, 0, 0);
                }

                row.setClickable(true);
                row.setFocusable(true);
                row.setOnClickListener(v -> {
                    UiTheme.hapticTap(v);
                    if (multiMode[0]) {
                        if (selected.contains(item)) selected.remove(item);
                        else selected.add(item);
                        renderList[0].run();
                    } else {
                        previewDialog(item, dialog);
                    }
                });
            }
        };

        tabAll.setOnClickListener(v -> { recentTab[0] = false; renderList[0].run(); });
        if (tabRecent != null) tabRecent.setOnClickListener(v -> { recentTab[0] = true; renderList[0].run(); });
        multiToggle.setOnClickListener(v -> {
            multiMode[0] = !multiMode[0];
            if (multiMode[0] && selected.isEmpty()) {
                List<Plan> source = recentTab[0] ? recentList : allSaved;
                for (Plan p : source) {
                    if (queue.isEmpty() ? p.id.equals(plan.id) : queueContains(p.id)) selected.add(p);
                }
            }
            renderList[0].run();
        });
        selectAllBtn.setOnClickListener(v -> {
            List<Plan> source = recentTab[0] ? recentList : allSaved;
            boolean selectAll = selected.size() != source.size();
            selected.clear();
            if (selectAll) selected.addAll(source);
            renderList[0].run();
        });
        applyMultiBtn.setOnClickListener(v -> {
            if (!selected.isEmpty()) {
                dialog.dismiss();
                usePlans(selected);
            }
        });
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable s) { renderList[0].run(); }
        });

        renderList[0].run();
        showTrackedDialog(dialog, true);
    }

    private boolean queueContains(String id) {
        for (Plan p : queue) if (p.id.equals(id)) return true;
        return false;
    }

    void removeSaved(Plan item) {
        new AtomicFile(item.file(plans)).delete();
        if (queue.removeIf(p -> p.id.equals(item.id))) {
            plan = queue.isEmpty() ? new Plan() : queue.get(0);
            if (queue.size() == 1) queue.clear();
            rememberSelection();
        } else if (plan.id.equals(item.id)) {
            plan = new Plan();
            dirty = false;
            compact = false;
            rememberSelection();
        }
        setup();
    }

    void previewDialog(Plan item, Dialog parent) {
        LinearLayout content = theme.column(this, null);
        content.setPadding(dp(18), dp(16), dp(18), dp(14));

        TextView heading = theme.text(content, item.name, 18f, theme.ink, true);
        heading.setMaxLines(2);
        heading.setEllipsize(TextUtils.TruncateAt.END);
        TextView infoTv = theme.text(content, planInfo(item), 13.5f, theme.primary, true);
        infoTv.setFontFeatureSettings("tnum");
        UiTheme.setMargin(infoTv, 0, dp(3), 0, dp(10));

        theme.divider(this, content, 2);

        ListView list = new ListView(this);
        list.setDivider(null);
        list.setAdapter(new ActionList(this, item.items));
        content.addView(list, new LinearLayout.LayoutParams(-1, 0, 1f));

        theme.divider(this, content, 6);

        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(content);
        Runnable closeBoth = () -> {
            dialog.dismiss();
            if (parent != null) parent.dismiss();
        };

        Button useBtn = theme.primaryButton(this, content, "Chọn thu kịch bản này", () -> {
            closeBoth.run();
            usePlans(Collections.singletonList(item));
        });
        UiTheme.setMargin(useBtn, 0, dp(4), 0, dp(8));

        LinearLayout controls = theme.row(this, content);
        Button backBtn = theme.subtleButton(this, controls, "Quay lại", dialog::dismiss);
        UiTheme.setMargin(backBtn, 0, 0, dp(6), 0);
        Button editBtn = theme.tonalButton(this, controls, "Sửa", () -> {
            closeBoth.run();
            replacePlan(item);
        });
        if (parent != null) {
            UiTheme.setMargin(editBtn, 0, 0, dp(6), 0);
            theme.dangerButton(this, controls, "Xóa", () ->
                    confirm("Xóa kịch bản?", "Xóa vĩnh viễn \"" + item.name + "\" khỏi thiết bị?", "Xóa", true, () -> {
                        closeBoth.run();
                        removeSaved(item);
                    }));
        }
        showTrackedDialog(dialog, true);
    }

    // =========================================================================
    // IMPORT & EXPORT
    // =========================================================================

    void pickFile() {
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .setType("*/*")
                .addCategory(Intent.CATEGORY_OPENABLE)
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), 1);
    }

    private final class ImportBatch implements PlanFiles.Receiver {
        final ArrayList<Plan> importedPlans = new ArrayList<>();
        int saved, errors, normalizedSteps;
        String firstError;

        public void accept(String name, String text) {
            try {
                List<Plan> parsed = text.trim().startsWith("{")
                        ? Collections.singletonList(Plan.parse(text, actions))
                        : CsvPlans.parse(text, name, actions);
                for (Plan imported : parsed) {
                    PlanTransitions.Result res = PlanTransitions.normalize(imported.items, actions);
                    if (res.inserted > 0) {
                        imported.items.clear();
                        imported.items.addAll(res.steps);
                        normalizedSteps += res.inserted;
                    }
                    imported.save(plans);
                    importedPlans.add(imported);
                    saved++;
                }
            } catch (Exception e) {
                failed(name, e);
            }
        }

        void failed(String name, Exception error) {
            if (errors++ == 0) firstError = name + " • " + error.getMessage();
        }
    }

    String documentName(Uri uri, int index) {
        String column = OpenableColumns.DISPLAY_NAME;
        try (Cursor cursor = getContentResolver().query(uri, new String[]{column}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) return cursor.getString(0);
        } catch (RuntimeException ignored) {}
        return "Kịch bản " + index;
    }

    void importPlans(Intent data) {
        ClipData clips = data.getClipData();
        int count = clips == null ? 1 : clips.getItemCount();
        LinearLayout progView = theme.row(this, null);
        progView.setPadding(dp(20), dp(18), dp(20), dp(18));
        theme.text(progView, "Đang nhập kịch bản…", 15f, theme.ink, true);
        final Dialog progress = newDialog(progView);
        progress.setCancelable(false);
        showTrackedDialog(progress, false);

        new Thread(() -> {
            ImportBatch batch = new ImportBatch();
            for (int i = 0; i < count; i++) {
                try {
                    Uri uri = clips == null ? data.getData() : clips.getItemAt(i).getUri();
                    String filename = documentName(uri, i + 1);
                    PlanFiles.read(getContentResolver().openInputStream(uri), filename, batch);
                } catch (Exception e) {
                    batch.failed("Tệp " + (i + 1), e);
                }
            }
            main.post(() -> {
                if (dead || isFinishing()) return;
                progress.dismiss();
                if (batch.saved == 0) {
                    confirm("Chưa nhập được kịch bản",
                            batch.errors > 0 ? batch.firstError : "Không tìm thấy kịch bản hợp lệ.",
                            "Đóng", false, () -> {});
                    return;
                }
                ArrayList<String> ids = new ArrayList<>();
                for (Plan item : batch.importedPlans) ids.add(item.id);
                getPreferences(0).edit().putString("recentIds", TextUtils.join(",", ids)).apply();
                if (batch.saved == 1) {
                    usePlans(batch.importedPlans);
                    toast("Đã nhập 1 kịch bản" + (batch.normalizedSteps > 0 ? " (tự chèn " + batch.normalizedSteps + " chuyển tiếp)" : ""));
                    return;
                }
                showImportResultDialog(batch);
            });
        }, "plan-import").start();
    }

    private void showImportResultDialog(ImportBatch batch) {
        LinearLayout content = theme.column(this, null);
        content.setPadding(dp(20), dp(18), dp(20), dp(16));
        theme.text(content, "Đã nhập " + batch.saved + " kịch bản", 18.5f, theme.ink, true);

        StringBuilder msg = new StringBuilder("Chạy liên tiếp toàn bộ theo thứ tự trong tệp hoặc chọn từng kịch bản để xem trước.");
        if (batch.normalizedSteps > 0) msg.append("\n• Tự chèn ").append(batch.normalizedSteps).append(" bước chuyển trạng thái.");
        if (batch.errors > 0) msg.append("\n• ").append(batch.errors).append(" lỗi: ").append(batch.firstError);
        TextView bodyTxt = theme.text(content, msg.toString(), 14f, theme.muted, false);
        bodyTxt.setLineSpacing(dp(3), 1f);
        UiTheme.setMargin(bodyTxt, 0, dp(8), 0, dp(16));

        final Dialog d = newDialog(content);
        Button useAll = theme.primaryButton(this, content, "Dùng cả bộ (" + batch.saved + " kịch bản)", () -> {
            d.dismiss();
            usePlans(batch.importedPlans);
        });
        UiTheme.setMargin(useAll, 0, 0, dp(0), dp(8));

        LinearLayout secondary = theme.row(this, content);
        Button pickOne = theme.tonalButton(this, secondary, "Chọn từng mục", () -> {
            d.dismiss();
            openLibrary(true);
        });
        UiTheme.setMargin(pickOne, 0, 0, dp(8), 0);
        theme.subtleButton(this, secondary, "Để sau", () -> { d.dismiss(); setup(); });
        showTrackedDialog(d, false);
    }

    void export(String mime, String filename) {
        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .setType(mime)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .putExtra(Intent.EXTRA_TITLE, filename), 2);
    }

    void history() {
        File[] filesArr = files(runs, ".csv");
        if (filesArr.length == 0) {
            toast("Chưa có phiên thu nào được lưu");
            return;
        }
        selectCsv(filesArr);
    }

    void selectCsv(File[] initialFiles) {
        final ArrayList<File> list = new ArrayList<>(Arrays.asList(initialFiles));
        LinearLayout content = theme.column(this, null);
        content.setPadding(dp(18), dp(16), dp(18), dp(14));

        LinearLayout head = theme.row(this, content);
        TextView title = theme.text(head, "Các phiên đã thu (" + list.size() + ")", 18f, theme.ink, true);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        final Dialog dialog = newDialog(content);

        ScrollView sv = new ScrollView(this);
        UiTheme.setMargin(sv, 0, dp(10), 0, dp(10));
        final LinearLayout box = theme.column(this, null);
        sv.addView(box);
        content.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        final SimpleDateFormat df = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault());
        final Runnable[] renderCsvs = new Runnable[1];
        renderCsvs[0] = () -> {
            box.removeAllViews();
            title.setText("Các phiên đã thu (" + list.size() + ")");
            if (list.isEmpty()) {
                theme.text(box, "Không còn tệp CSV nào.", 14f, theme.muted, false);
                return;
            }
            for (final File f : new ArrayList<>(list)) {
                LinearLayout row = theme.row(this, box);
                row.setBackground(theme.bordered(theme.surfaceSubtle, theme.stroke, 1, 14));
                row.setPadding(dp(12), dp(10), dp(10), dp(10));
                UiTheme.setMargin(row, 0, dp(4), 0, dp(4));

                LinearLayout info = theme.column(this, row);
                info.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
                TextView fName = theme.text(info, f.getName(), 13.5f, theme.ink, true);
                fName.setMaxLines(2);
                fName.setEllipsize(TextUtils.TruncateAt.MIDDLE);
                long kb = Math.max(1L, f.length() / 1024L);
                theme.text(info, df.format(new Date(f.lastModified())) + " · " + kb + " KB", 12f, theme.muted, false);

                Button exp = theme.tonalButton(this, row, "Xuất", () -> {
                    exportFile = f;
                    exportText = null;
                    export("text/csv", f.getName());
                });
                exp.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(40)));
                exp.setMinHeight(dp(40));
                exp.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                UiTheme.setMargin(exp, dp(8), 0, dp(4), 0);

                Button del = theme.iconPillButton(this, row, "✕", "Xóa " + f.getName(),
                        theme.dangerBg, theme.danger, theme.dangerStroke, () ->
                                confirm("Xóa tệp CSV?", f.getName(), "Xóa", true, () -> {
                                    if (f.delete()) {
                                        list.remove(f);
                                        renderCsvs[0].run();
                                        if (!seq.busy()) renderSetupTopBar();
                                    }
                                }));
                del.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
                del.setMinHeight(dp(40));
                del.setPadding(0, 0, 0, 0);
            }
        };
        renderCsvs[0].run();

        theme.subtleButton(content, "Đóng", dialog::dismiss);
        showTrackedDialog(dialog, true);
    }

    @Override
    protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (result != RESULT_OK || data == null) return;
        if (req == 1) {
            importPlans(data);
        } else if (req == 2) {
            final File file = exportFile;
            final String json = exportText;
            new Thread(() -> {
                try (OutputStream out = getContentResolver().openOutputStream(data.getData(), "wt")) {
                    if (file != null) {
                        try (InputStream in = new FileInputStream(file)) {
                            byte[] buf = new byte[65536];
                            int n;
                            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                        }
                    } else {
                        out.write(json.getBytes("UTF-8"));
                    }
                } catch (Exception e) {
                    main.post(() -> toast("Không xuất được tệp"));
                    return;
                }
                main.post(() -> toast("Đã xuất tệp thành công"));
            }).start();
        }
    }

    // =========================================================================
    // BLE SCANNING & DEVICE MANAGEMENT
    // =========================================================================

    final ScanCallback callback = new ScanCallback() {
        public void onScanResult(int type, ScanResult r) {
            if (scanner == null) return;
            String id = r.getDevice().getAddress();
            if (found.containsKey(id)) return;
            if (scanningRemote) {
                if (devices.containsKey(id)) return;
                if (remote != null && id.equals(remote.id) && remote.ready) return;
            } else {
                if (devices.containsKey(id)) return;
                if (remote != null && id.equals(remote.id)) return;
            }
            found.put(id, r);
            String raw = r.getScanRecord() == null ? null : r.getScanRecord().getDeviceName();
            if (raw == null || raw.trim().isEmpty()) raw = r.getDevice().getName();
            final boolean hasName = raw != null && !raw.trim().isEmpty();
            final String label = hasName ? raw.trim() : "Thiết bị BLE";
            boolean looksRemote = label.toLowerCase(Locale.ROOT).contains("remote");

            LinearLayout targetList = hasName ? scanNamedList : scanUnnamedList;
            if (targetList == null) return;

            LinearLayout row = theme.row(Studio.this, targetList);
            row.setBackground(theme.ripple(
                    looksRemote && scanningRemote ? theme.surfaceTinted : theme.surfaceSubtle,
                    theme.primaryRipple,
                    looksRemote && scanningRemote ? theme.surfaceTintedStroke : theme.stroke,
                    1, 14));
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            UiTheme.setMargin(row, 0, dp(4), 0, dp(4));

            LinearLayout info = theme.column(Studio.this, row);
            info.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
            theme.text(info, label, 14.5f, theme.ink, true);
            theme.text(info, id, 12f, theme.muted, false);

            if (looksRemote) {
                theme.pillBadge(Studio.this, row, "Remote", theme.surfaceTinted, theme.primary, theme.surfaceTintedStroke);
            } else {
                theme.pillBadge(Studio.this, row, "Kết nối", theme.surface, theme.primary, theme.stroke);
            }

            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> {
                UiTheme.hapticTap(v);
                if (scanningRemote) {
                    if (devices.containsKey(id)) { toast("Thiết bị đang dùng làm cảm biến IMU"); return; }
                    if (remote != null) remote.close();
                    remote = new RemoteButton(Studio.this, r.getDevice(), label);
                    remote.connect();
                    refreshRemoteUi();
                    toast("Đang kết nối ESP Remote: " + label);
                    stopScan();
                    if (scanDialog != null) scanDialog.dismiss();
                    return;
                }
                if (devices.containsKey(id)) return;
                if (remote != null && id.equals(remote.id)) { toast("Thiết bị đang dùng làm ESP Remote"); return; }
                Sensor s = new Sensor(Studio.this, r.getDevice(), label,
                        getPreferences(0).getString(id, defaultPositionName(devices.size())));
                devices.put(id, s);
                s.connect();
                refreshDevices();
                row.setEnabled(false);
                row.setAlpha(0.5f);
                toast("Đang nối " + label);
            });

            if (!hasName && scanUnnamedToggle != null) {
                scanUnnamedToggle.setVisibility(View.VISIBLE);
                scanUnnamedToggle.setText((showUnnamedScan ? "Ẩn " : "Hiện ")
                        + "thiết bị chưa đặt tên (" + scanUnnamedList.getChildCount() + ")");
            }
        }

        public void onScanFailed(int err) {
            toast("Không quét được BLE • Mã " + err);
            stopScan();
        }
    };

    private static String defaultPositionName(int index) {
        String[] defaults = {"Thắt lưng", "Cổ tay phải", "Cổ tay trái", "Đùi phải", "Chân trái", "Chân phải"};
        return index < defaults.length ? defaults[index] : "Vị trí " + (index + 1);
    }

    final Runnable endScan = this::stopScan;

    void stopScan() {
        main.removeCallbacks(endScan);
        if (scanner != null) {
            try { scanner.stopScan(callback); } catch (Exception ignored) {}
        }
        scanner = null;
    }

    void scan(boolean forRemote) {
        scanningRemote = forRemote;
        String[] perms = Build.VERSION.SDK_INT >= 31
                ? new String[]{"android.permission.BLUETOOTH_SCAN", "android.permission.BLUETOOTH_CONNECT"}
                : new String[]{"android.permission.ACCESS_FINE_LOCATION"};
        for (String p : perms) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(perms, 7);
                return;
            }
        }
        stopScan();
        BluetoothAdapter adapter = getSystemService(BluetoothManager.class).getAdapter();
        if (adapter == null || !adapter.isEnabled()) {
            toast("Hãy bật Bluetooth trước khi quét");
            return;
        }
        scanner = adapter.getBluetoothLeScanner();
        if (scanner == null) {
            toast("Không có bộ quét BLE");
            return;
        }
        found.clear();
        showUnnamedScan = false;

        LinearLayout content = theme.column(this, null);
        content.setPadding(dp(18), dp(16), dp(18), dp(14));
        theme.text(content, forRemote ? "Chọn ESP32-Remote" : "Quét cảm biến IMU (BLE)", 18f, theme.ink, true);
        TextView hint = theme.text(content, forRemote
                ? "Chạm vào ESP32-Remote để kết nối nút bấm (20s)."
                : "Chạm từng cảm biến để kết nối nhiều thiết bị cùng lúc.", 13f, theme.muted, false);
        UiTheme.setMargin(hint, 0, dp(3), 0, dp(10));

        ScrollView pane = new ScrollView(this);
        LinearLayout scanWrap = theme.column(this, null);
        scanNamedList = theme.column(this, scanWrap);
        scanUnnamedToggle = theme.subtleButton(this, scanWrap, "", () -> {
            showUnnamedScan = !showUnnamedScan;
            scanUnnamedList.setVisibility(showUnnamedScan ? View.VISIBLE : View.GONE);
            scanUnnamedToggle.setText((showUnnamedScan ? "Ẩn " : "Hiện ")
                    + "thiết bị chưa đặt tên (" + scanUnnamedList.getChildCount() + ")");
        });
        scanUnnamedToggle.setVisibility(View.GONE);
        scanUnnamedToggle.setMinHeight(dp(42));
        scanUnnamedToggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        UiTheme.setMargin(scanUnnamedToggle, 0, dp(8), 0, dp(4));

        scanUnnamedList = theme.column(this, scanWrap);
        scanUnnamedList.setVisibility(View.GONE);
        pane.addView(scanWrap);
        content.addView(pane, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout footer = theme.row(this, content);
        UiTheme.setMargin(footer, 0, dp(10), 0, 0);
        Button rescan = theme.subtleButton(this, footer, "Quét lại", () -> {
            if (scanDialog != null) scanDialog.dismiss();
            scan(forRemote);
        });
        UiTheme.setMargin(rescan, 0, 0, dp(8), 0);
        theme.primaryButton(this, footer, "Xong", () -> {
            if (scanDialog != null) scanDialog.dismiss();
        });

        scanDialog = newDialog(content);
        scanDialog.setOnDismissListener(d -> { stopScan(); scanDialog = null; });
        showTrackedDialog(scanDialog, true);

        try {
            scanner.startScan(callback);
            main.postDelayed(endScan, 20000);
        } catch (Exception ex) {
            stopScan();
            toast("Không thể quét BLE");
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] p, int[] grants) {
        super.onRequestPermissionsResult(req, p, grants);
        if (req == 7 && grants.length > 0) {
            for (int g : grants) {
                if (g != 0) { toast("Cần cấp quyền Bluetooth để quét cảm biến"); return; }
            }
            scan(scanningRemote);
        }
    }

    void refreshDevices() {
        if (seq.busy() || dead || peers == null) return;
        peers.removeAllViews();
        if (devices.isEmpty()) {
            LinearLayout empty = theme.column(this, peers);
            empty.setBackground(theme.bordered(theme.surfaceSubtle, theme.stroke, 1, 14));
            empty.setPadding(dp(12), dp(10), dp(12), dp(10));
            theme.text(empty, "Chưa có cảm biến IMU · Bấm nút bên dưới để quét BLE", 13f, theme.muted, true);
            updateBottomCta();
            return;
        }
        for (final Sensor s : devices.values()) {
            LinearLayout row = theme.column(this, peers);
            row.setBackground(theme.bordered(theme.surfaceSubtle,
                    s.ready ? theme.surfaceTintedStroke : theme.stroke, 1, 14));
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            UiTheme.setMargin(row, 0, dp(4), 0, dp(4));

            LinearLayout top = theme.row(this, row);
            int stColor = s.ready ? theme.success : (s.link != null ? theme.amber : theme.danger);
            int stBg = s.ready ? theme.successBg : (s.link != null ? theme.amberBg : theme.dangerBg);

            Button posBtn = theme.button(this, top, s.position + " ✎", theme.surface, theme.ink,
                    theme.stroke, 40, () -> editPlacement(s));
            posBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            posBtn.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(40)));
            posBtn.setPadding(dp(10), 0, dp(10), 0);
            UiTheme.setMargin(posBtn, 0, 0, dp(8), 0);

            TextView statusPill = theme.pillBadge(this, top, "● " + s.status, stBg, stColor, Color.TRANSPARENT);
            UiTheme.setMargin(statusPill, 0, 0, dp(8), 0);

            View spacer = new View(this);
            top.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

            Button remove = theme.iconPillButton(this, top, "✕", "Bỏ " + s.position,
                    theme.surface, theme.muted, theme.stroke, () -> {
                        s.close();
                        devices.remove(s.id);
                        refreshDevices();
                    });
            remove.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
            remove.setMinHeight(dp(40));
            remove.setPadding(0, 0, 0, 0);

            LinearLayout bottom = theme.row(this, row);
            UiTheme.setMargin(bottom, 0, dp(6), 0, 0);
            TextView devMeta = theme.text(bottom, s.name + " · " + s.id, 12f, theme.muted, false);
            devMeta.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));

            if (s.link == null) {
                Button retry = theme.button(this, bottom, "Nối lại", theme.primary, theme.onPrimary,
                        Color.TRANSPARENT, 38, () -> {
                            Sensor retrySensor = new Sensor(this, s.device, s.name, s.position);
                            devices.put(s.id, retrySensor);
                            retrySensor.connect();
                            refreshDevices();
                        });
                retry.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(38)));
                retry.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            }
        }
        updateBottomCta();
    }

    private void editPlacement(final Sensor s) {
        LinearLayout content = theme.column(this, null);
        content.setPadding(dp(20), dp(18), dp(20), dp(16));
        theme.text(content, "Vị trí đeo cảm biến", 18f, theme.ink, true);
        TextView sub = theme.text(content, s.name + " (" + s.id + ")", 12.5f, theme.muted, false);
        UiTheme.setMargin(sub, 0, dp(2), 0, dp(10));

        final EditText edit = styledField(content, "Nhập vị trí đeo", s.position);
        edit.setSelectAllOnFocus(true);

        TextView quickLbl = theme.text(content, "Chọn nhanh vị trí phổ biến:", 12.5f, theme.muted, true);
        UiTheme.setMargin(quickLbl, 0, dp(12), 0, dp(6));

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(2);
        String[] presets = {"Thắt lưng", "Ngực", "Cổ tay trái", "Cổ tay phải", "Đùi phải", "Chân trái", "Chân phải", "Lưng trên"};
        for (final String p : presets) {
            TextView chip = theme.text(this, null, p, 13f, theme.ink, false);
            chip.setGravity(Gravity.CENTER);
            chip.setMinHeight(dp(42));
            chip.setPadding(dp(8), dp(6), dp(8), dp(6));
            chip.setBackground(theme.ripple(theme.surfaceSubtle, theme.primaryRipple, theme.stroke, 1, 12));
            chip.setOnClickListener(v -> {
                UiTheme.hapticTap(v);
                edit.setText(p);
                edit.setSelection(p.length());
            });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = 0;
            lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            lp.setMargins(dp(3), dp(3), dp(3), dp(3));
            grid.addView(chip, lp);
        }
        content.addView(grid);

        final Dialog d = newDialog(content);
        LinearLayout actionsRow = theme.row(this, content);
        UiTheme.setMargin(actionsRow, 0, dp(14), 0, 0);
        Button cancel = theme.subtleButton(this, actionsRow, "Hủy", d::dismiss);
        UiTheme.setMargin(cancel, 0, 0, dp(8), 0);
        theme.primaryButton(this, actionsRow, "Lưu vị trí", () -> {
            String pos = edit.getText().toString().trim();
            if (!pos.isEmpty()) {
                s.position = pos;
                getPreferences(0).edit().putString(s.id, pos).apply();
                refreshDevices();
            }
            d.dismiss();
        });
        showTrackedDialog(d, false);
    }

    void refreshRemoteUi() {
        if (dead) return;
        if (remoteStatusView != null) {
            if (remote == null) {
                remoteStatusView.setText("Chưa nối ESP Remote · Vẫn bấm được nút trên màn hình");
                remoteStatusView.setTextColor(theme.muted);
            } else {
                remoteStatusView.setText(remote.name + " (" + remote.id + ") • " + remote.status
                        + (remote.pressCount > 0 ? " · " + remote.pressCount + " lần bấm" : ""));
                remoteStatusView.setTextColor(remote.ready ? theme.success : theme.danger);
            }
        }
        if (remoteRunStatus != null) {
            if (remote == null) {
                remoteRunStatus.setText("ESP Remote: Chưa nối — dùng nút lớn trên màn hình");
                remoteRunStatus.setTextColor(theme.muted);
            } else {
                remoteRunStatus.setText("ESP Remote (" + remote.name + "): " + remote.status
                        + (remote.ready ? " · " + remote.pressCount + " lần" : " — dùng nút màn hình"));
                remoteRunStatus.setTextColor(remote.ready ? theme.success : theme.danger);
            }
        }
    }

    void onRemoteStateChanged() {
        if (dead) return;
        refreshRemoteUi();
    }

    void onRemotePress(String frame) {
        if (dead) return;
        if (!seq.busy()) {
            refreshRemoteUi();
            toast("ESP Remote: Đã nhận tín hiệu nút bấm (" + frame + ")");
            return;
        }
        triggerAdvance("ESP Remote");
    }

    // =========================================================================
    // LIVE COLLECTION EXECUTION & TELEMETRY
    // =========================================================================

    public long now() { return SystemClock.elapsedRealtime(); }

    public boolean send(String id, String cmd) {
        boolean ok = devices.get(id).send(cmd);
        event(id, (ok ? "Gửi " : "Lỗi gửi ") + cmd);
        return ok;
    }

    static String quote(String s) {
        return "\"" + s.replace("\"", "\"\"").replace("\n", " ").replace("\r", " ") + "\"";
    }

    void row(String id, String event, String values, long at, int stepIndex) {
        if (log == null || failed) return;
        Sensor sensor = devices.get(id);
        try {
            log.write((at - origin) + "," + System.currentTimeMillis() + "," + id + ","
                    + quote(sensor == null ? "" : sensor.position) + "," + (stepIndex + 1) + ","
                    + seq.steps.get(stepIndex).code + "," + quote(event) + "," + values
                    + "," + (seq.segmentIndex + 1) + "," + quote(seq.segment().name) + ","
                    + (stepIndex - seq.segmentStart + 1) + "," + seq.segment().hz + "\n");
            if (!event.equals("IMU") || sensor.count % 100 == 0) log.flush();
        } catch (IOException e) {
            failed = true;
            main.post(() -> seq.abort("Không ghi được dữ liệu"));
        }
    }

    public void event(String id, String message) { row(id, message, ",,,,,,", now(), seq.index); }

    void lost(Sensor s) {
        if (seq.busy()) seq.abort(s.position + " • " + s.status);
        else refreshDevices();
    }

    void writeFailed(Sensor s) {
        if (seq.busy()) seq.abort("Lỗi ghi lệnh ở " + s.position);
        else toast("Lỗi gửi lệnh " + s.position);
    }

    void frame(Sensor s, String line, long at) {
        if (!seq.busy()) return;
        if (line.startsWith("writing to file:") || line.startsWith("DATASET:SAVED,")) {
            s.remoteFile = line.substring(line.startsWith("DATASET:") ? "DATASET:SAVED,".length() : "writing to file:".length()).trim();
            if (line.startsWith("writing")) { event(s.id, line); return; }
        }
        if (line.startsWith("RECORD:") || line.startsWith("RESULT:")) {
            String[] status = line.substring(7).split(",");
            if (status.length >= 2) try { s.sdSamples = Long.parseLong(status[1]); } catch (NumberFormatException ignored) {}
            if (line.startsWith("RESULT:")) event(s.id, line);
            return;
        }
        if (line.startsWith("DATASET:") || line.equals("SD_FAIL") || line.startsWith("STOP:") || line.startsWith("ERR")) {
            Sequence.Phase previous = seq.phase;
            seq.message(s.id, line);
            if (previous == Sequence.Phase.START && seq.phase == Sequence.Phase.RECORD) {
                main.removeCallbacks(pulse);
                pulse.run();
            }
            return;
        }
        Integer stepIndex = seq.recording.get(s.id);
        if (stepIndex == null) return;
        int colon = line.indexOf(':');
        if (colon >= 0) {
            String prefix = line.substring(0, colon).trim();
            if (!prefix.equalsIgnoreCase("IMU") && !prefix.equalsIgnoreCase("DATA")
                    && !prefix.equalsIgnoreCase(seq.steps.get(stepIndex).code)) return;
            line = line.substring(colon + 1);
        }
        String[] fields = line.split(",", -1);
        if (fields.length != 6 && fields.length != 7) return;
        try {
            for (String value : fields) if (!Double.isFinite(Double.parseDouble(value))) return;
        } catch (NumberFormatException e) {
            return;
        }
        row(s.id, "IMU", fields.length == 6 ? "," + line : line, at, stepIndex);
        s.count++;
    }

    void startRun() {
        if (seq.busy() || !speechReady() || !audioReady()) return;
        if (devices.isEmpty()) { toast("Chọn ít nhất một thiết bị"); return; }
        HashSet<String> positions = new HashSet<>();
        for (Sensor s : devices.values()) {
            if (!s.ready || s.writing) { toast("Chưa sẵn sàng • " + s.position); return; }
            if (!positions.add(s.position.toLowerCase(Locale.ROOT))) { toast("Đặt tên riêng cho từng vị trí đeo"); return; }
            s.count = 0;
            s.remoteFile = "";
            s.sdSamples = -1;
        }
        if (queue.isEmpty() && name != null && !save()) return;
        ArrayList<Sequence.Segment> runPlans = new ArrayList<>();
        int autoFixed = 0;
        for (Plan item : queue.isEmpty() ? Collections.singletonList(plan) : queue) {
            PlanTransitions.Result res = PlanTransitions.normalize(item.items, actions);
            autoFixed += res.inserted;
            runPlans.add(new Sequence.Segment(item.name, item.hz, res.steps));
        }
        if (autoFixed > 0) toast("Đã tự chèn " + autoFixed + " bước chuyển trạng thái");
        previewId = null;
        if (voice != null) voice.stop();
        runFiles.clear();
        session = null;
        failed = false;
        drawRun();
        seq.beginQueue(runPlans, devices.keySet(), remoteMode);
        if (seq.busy()) pulse.run();
    }

    public boolean openSegment() {
        origin = now();
        nextStatus = origin + 1000;
        for (Sensor sensor : devices.values()) {
            sensor.count = 0;
            sensor.sdSamples = -1;
            sensor.remoteFile = "";
        }
        String stamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss-SSS", Locale.US).format(new Date());
        String label = seq.segment().name.replaceAll("[^\\p{L}\\p{N}]+", "_");
        if (label.length() > 40) label = label.substring(0, 40);
        String fileName = stamp + String.format(Locale.US, "_%02d_", seq.segmentIndex + 1) + label + ".csv";
        File target = new File(runs, fileName);
        try {
            if (!target.createNewFile()) return false;
            log = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(target), "UTF-8"), 65536);
            log.write("elapsed_ms,epoch_ms,device,position,step,action,event,device_ms,ax,ay,az,gx,gy,gz,plan_index,plan_name,plan_step,hz\n");
            session = target;
            runFiles.add(target);
            event("", "Thu gộp • " + seq.segment().name + " • " + seq.segment().hz + " Hz" + (remoteMode ? " • Nút bấm" : ""));
            return !failed;
        } catch (IOException e) {
            closeLog();
            failed = true;
            return false;
        }
    }

    public boolean closeSegment() {
        event("", "Cả nhóm đã lưu kịch bản");
        closeLog();
        return !failed;
    }

    void triggerAdvance(String source) {
        if (!seq.canPress()) return;
        if (seq.remoteMode && seq.phase == Sequence.Phase.RECORD && now() - seq.start < 300) return;
        UiTheme.hapticConfirm(manualButton);
        manualButton.setEnabled(false);
        event("", "Nguồn nút • " + source);
        seq.press();
        main.removeCallbacks(pulse);
        pulse.run();
    }

    void drawRun() {
        remoteStatusView = null;
        transitionWarn = null;
        fixTransitionsBtn = null;
        bottomStatus = null;
        bottomPrimaryBtn = null;

        // Top bar during recording
        topBar.removeAllViews();
        LinearLayout titleCol = theme.column(this, topBar);
        titleCol.setPadding(dp(8), 0, dp(8), 0);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        topTitle = theme.text(titleCol, plan.name, 16.5f, theme.ink, true);
        topTitle.setMaxLines(1);
        topTitle.setEllipsize(TextUtils.TruncateAt.END);
        runProgressMeta = theme.text(titleCol, "", 12f, theme.primary, true);
        runProgressMeta.setFontFeatureSettings("tnum");

        Button stopBtn = theme.dangerButton(this, topBar, "Dừng", () ->
                confirm("Dừng phiên thu?", "Dữ liệu đã thu trên các cảm biến sẽ được lưu lại.", "Dừng phiên", true, () -> {
                    seq.abort("Đã dừng theo yêu cầu");
                    if (voice != null) voice.stop();
                    render();
                }));
        stopBtn.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(44)));
        stopBtn.setMinHeight(dp(44));
        stopBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);

        body.removeAllViews();
        body.requestFocus();
        scroll.scrollTo(0, 0);

        // Hero Live Card
        LinearLayout hero = theme.card(this, body, 8);
        hero.setPadding(dp(18), dp(16), dp(18), dp(16));

        heroPhase = theme.pillBadge(this, hero, "CHUẨN BỊ", theme.surfaceTinted, theme.primary, theme.surfaceTintedStroke);
        heroAction = theme.text(hero, "", 28f, theme.ink, true);
        heroAction.setMaxLines(2);
        UiTheme.setMargin(heroAction, 0, dp(10), 0, dp(4));

        heroClock = theme.text(hero, "", 36f, theme.primary, true);
        heroClock.setFontFeatureSettings("tnum");

        heroCue = theme.text(hero, "", 13.5f, theme.muted, true);
        heroCue.setPadding(dp(10), dp(8), dp(10), dp(8));
        heroCue.setBackground(theme.rounded(theme.surfaceSubtle, 12));
        UiTheme.setMargin(heroCue, 0, dp(8), 0, dp(10));

        liveStrip = new ActionStrip(this, hero);

        // Next Action Card
        nextBannerCard = theme.row(this, body);
        nextBannerCard.setBackground(theme.bordered(theme.amberBg, theme.amberStroke, 1, 16));
        nextBannerCard.setPadding(dp(14), dp(10), dp(14), dp(10));
        UiTheme.setMargin(nextBannerCard, 0, dp(10), 0, 0);
        LinearLayout nbInfo = theme.column(this, nextBannerCard);
        nbInfo.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        nextBannerTitle = theme.text(nbInfo, "", 14.5f, theme.amber, true);
        nextBannerSub = theme.text(nbInfo, "", 12f, theme.muted, false);
        nextBannerSub.setFontFeatureSettings("tnum");

        // Telemetry card
        LinearLayout teleCard = theme.card(this, body, 10);
        theme.text(teleCard, "Trạng thái cảm biến", 14.5f, theme.ink, true);
        telemetryList = theme.column(this, teleCard);
        UiTheme.setMargin(telemetryList, 0, dp(6), 0, 0);

        TextView note = theme.text(body,
                remoteMode ? "Chế độ nút bấm: Không giới hạn thời gian và không tiếng bíp."
                           : "Giữ động tác hiện tại đến khi nghe bíp rồi chuyển.",
                12.5f, theme.muted, false);
        note.setGravity(Gravity.CENTER);
        UiTheme.setMargin(note, 0, dp(12), 0, 0);

        // Sticky Thumb-Zone Controls in Bottom Bar
        bottomBar.removeAllViews();
        remoteRunStatus = theme.text(bottomBar, "", 12.5f, theme.muted, true);
        remoteRunStatus.setVisibility(remoteMode ? View.VISIBLE : View.GONE);
        UiTheme.setMargin(remoteRunStatus, 0, 0, 0, dp(6));

        manualButton = theme.primaryButton(this, bottomBar, "", () -> triggerAdvance("Màn hình"));
        manualButton.setMinHeight(dp(remoteMode ? 80 : 62));
        manualButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, remoteMode ? 17.5f : 16f);
        manualButton.setVisibility(View.GONE);
        bottomBar.setVisibility(remoteMode ? View.VISIBLE : View.GONE);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    final Runnable smoothFrame = new Runnable() {
        public void run() {
            if (dead || !seq.busy() || seq.phase != Sequence.Phase.RECORD || seq.manualStep()) return;
            if (liveStrip != null) liveStrip.tickProgress(seq, now());
            if (heroClock != null) {
                heroClock.setText(duration((Math.max(0, seq.deadline - now() + 99) / 100) * 100));
            }
            if (heroClock != null && theme.animationsEnabled) heroClock.postOnAnimation(this);
        }
    };

    final Runnable pulse = new Runnable() {
        public void run() {
            if (!seq.busy() || dead) return;
            seq.tick();
            if (seq.phase == Sequence.Phase.RECORD && now() >= nextStatus) {
                nextStatus = now() + 1000;
                for (Sensor sensor : devices.values()) {
                    if (!sensor.writing && sensor.ready && !sensor.send("STATUS")) {
                        seq.abort("Không đọc được trạng thái " + sensor.position);
                        break;
                    }
                }
            }
            render();
            if (seq.busy()) main.postDelayed(this, Math.min(150, Math.max(1, seq.nextWake() - now())));
        }
    };

    void render() {
        if (!seq.busy()) return;
        Sequence.Segment current = seq.segment();

        if (!current.name.contentEquals(topTitle.getText())) topTitle.setText(current.name);
        String meta = (seq.segments.size() > 1 ? "KB " + (seq.segmentIndex + 1) + "/" + seq.segments.size() + " · " : "")
                + "Bước " + seq.localStep() + "/" + current.items.size() + " · " + current.hz + " Hz";
        runProgressMeta.setText(meta);

        String phaseLabel;
        int phaseBg = theme.surfaceTinted, phaseFg = theme.primary;
        String clockStr;
        switch (seq.phase) {
            case SPEAK:
                phaseLabel = "🔊 ĐANG ĐỌC BƯỚC";
                clockStr = "Chuẩn bị";
                break;
            case READY:
                phaseLabel = "👆 CHỜ BẮT ĐẦU";
                clockStr = "Sẵn sàng";
                break;
            case START:
                phaseLabel = (seq.remoteMode ? "⏳ CHUYỂN NHÃN · " : "⏳ CHỜ BÍP · ") + seq.pending.size() + " thiết bị";
                phaseFg = theme.amber;
                phaseBg = theme.amberBg;
                clockStr = "Đồng bộ";
                break;
            case RECORD:
                phaseLabel = "● ĐANG THU DỮ LIỆU";
                phaseFg = theme.success;
                phaseBg = theme.successBg;
                if (seq.remoteMode) clockStr = "Chờ bấm nút";
                else if (seq.manualStep()) clockStr = "Đã thu " + duration((now() - seq.start) / 100 * 100);
                else clockStr = duration((Math.max(0, seq.deadline - now() + 99) / 100) * 100);
                break;
            case ABORT:
                phaseLabel = "■ ĐANG DỪNG";
                phaseFg = theme.danger;
                phaseBg = theme.dangerBg;
                clockStr = "Đang dừng";
                break;
            default:
                phaseLabel = "💾 ĐANG LƯU DỮ LIỆU";
                clockStr = "Đang lưu";
        }

        heroPhase.setText(phaseLabel);
        heroPhase.setTextColor(phaseFg);
        heroPhase.setBackground(theme.rounded(phaseBg, 100));
        heroAction.setText(seq.current().vi);
        heroClock.setText(clockStr);

        // Next cue banner & inline instruction
        if (seq.remoteMode) {
            heroCue.setVisibility(View.VISIBLE);
            if (seq.phase == Sequence.Phase.READY) {
                heroCue.setText("Nhấn nút ESP Remote hoặc nút bên dưới để bắt đầu thu.");
                heroCue.setBackground(theme.rounded(theme.surfaceSubtle, 12));
                heroCue.setTextColor(theme.ink);
            } else {
                heroCue.setText("Đang thu nhãn hiện tại · Nhấn nút khi muốn chuyển bước.");
                heroCue.setBackground(theme.rounded(theme.surfaceTinted, 12));
                heroCue.setTextColor(theme.primary);
            }
        } else if (seq.canPress()) {
            heroCue.setVisibility(View.VISIBLE);
            heroCue.setText("Đoạn cầu thang · Nhấn nút bên dưới khi hoàn thành và đợi bíp.");
            heroCue.setBackground(theme.rounded(theme.amberBg, 12));
            heroCue.setTextColor(theme.amber);
        } else if (seq.phase == Sequence.Phase.RECORD && seq.announced) {
            heroCue.setVisibility(View.VISIBLE);
            heroCue.setText("🔔 Sắp chuyển bước! Giữ động tác hiện tại đến khi nghe bíp.");
            heroCue.setBackground(theme.rounded(theme.amberBg, 12));
            heroCue.setTextColor(theme.amber);
        } else {
            heroCue.setVisibility(View.GONE);
        }

        if (seq.hasNext()) {
            Sequence.Step nxt = seq.steps.get(seq.index + 1);
            nextBannerCard.setVisibility(View.VISIBLE);
            String prefix = seq.localStep() == current.items.size() ? "Kịch bản sau: " : "Tiếp theo: ";
            nextBannerTitle.setText(prefix + nxt.vi);
            nextBannerSub.setText(seq.remoteMode ? "Chuyển bằng nút bấm" : seconds(nxt.millis).replace('.', ',') + " s");
        } else {
            nextBannerCard.setVisibility(View.GONE);
        }

        boolean showBottom = seq.remoteMode || seq.canPress();
        bottomBar.setVisibility(showBottom ? View.VISIBLE : View.GONE);
        if (bottomHairline != null) bottomHairline.setVisibility(showBottom ? View.VISIBLE : View.GONE);
        manualButton.setVisibility(seq.canPress() ? View.VISIBLE : View.GONE);
        if (seq.canPress()) {
            manualButton.setText(seq.buttonText());
            boolean enabled = seq.phase == Sequence.Phase.READY || now() - seq.start >= 300;
            manualButton.setEnabled(enabled);
            manualButton.setAlpha(enabled ? 1f : 0.6f);
        }
        refreshRemoteUi();

        liveStrip.follow(seq, now());
        if (seq.phase == Sequence.Phase.RECORD && !seq.manualStep() && theme.animationsEnabled && heroClock != null) {
            heroClock.removeCallbacks(smoothFrame);
            heroClock.postOnAnimation(smoothFrame);
        }

        // Update telemetry cards
        telemetryList.removeAllViews();
        for (Sensor s : devices.values()) {
            LinearLayout row = theme.row(this, telemetryList);
            row.setBackground(theme.rounded(theme.surfaceSubtle, 12));
            row.setPadding(dp(10), dp(8), dp(10), dp(8));
            UiTheme.setMargin(row, 0, dp(3), 0, dp(3));

            LinearLayout left = theme.column(this, row);
            left.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
            theme.text(left, (s.ready ? "● " : "○ ") + s.position, 13.5f,
                    s.ready ? theme.ink : theme.danger, true);
            if (!s.remoteFile.isEmpty()) {
                TextView rf = theme.text(left, s.remoteFile, 11f, theme.muted, false);
                rf.setMaxLines(1);
                rf.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            }

            String stats = s.ready
                    ? s.count + " BLE" + (s.sdSamples >= 0 ? " · " + s.sdSamples + " SD" : "")
                    : s.status;
            TextView st = theme.text(row, stats, 12.5f, s.ready ? theme.primary : theme.danger, true);
            st.setFontFeatureSettings("tnum");
        }
    }

    void closeLog() {
        if (log != null) {
            try { log.close(); } catch (IOException e) { failed = true; }
        }
        log = null;
    }

    public void finish(String err) {
        main.removeCallbacks(pulse);
        if (heroClock != null) heroClock.removeCallbacks(smoothFrame);
        if (voice != null) voice.stop();
        liveStrip = null;
        remoteRunStatus = null;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        outcome = err == null ? "Đã nhận xác nhận lưu từ tất cả cảm biến" : err;
        event("", outcome);
        closeLog();
        if (err != null) {
            for (Sensor s : devices.values()) {
                s.close();
                s.status = "Cần kết nối lại";
            }
        }
        if (dead) return;
        setup();

        boolean ok = err == null && !failed;
        LinearLayout content = theme.column(this, null);
        content.setPadding(dp(20), dp(18), dp(20), dp(16));

        TextView badge = theme.pillBadge(this, content,
                ok ? "✓ Hoàn tất phiên thu" : "⚠ Phiên chưa hoàn tất",
                ok ? theme.successBg : theme.dangerBg,
                ok ? theme.success : theme.danger,
                Color.TRANSPARENT);
        UiTheme.setMargin(badge, 0, 0, 0, dp(10));

        StringBuilder b = new StringBuilder(failed ? "Lỗi ghi CSV. Kiểm tra bộ nhớ." : outcome);
        for (Sensor s : devices.values()) {
            b.append("\n• ").append(s.position).append(": ").append(s.count).append(" mẫu BLE");
            if (s.sdSamples >= 0) b.append(" / ").append(s.sdSamples).append(" mẫu SD");
            if (!s.remoteFile.isEmpty()) b.append("\n  Tệp SD: ").append(s.remoteFile);
        }
        if (!runFiles.isEmpty()) b.append("\n• ").append(runFiles.size()).append(" tệp CSV đã lưu trên điện thoại");
        TextView msg = theme.text(content, b.toString(), 13.5f, theme.ink, false);
        msg.setLineSpacing(dp(3), 1f);
        UiTheme.setMargin(msg, 0, 0, 0, dp(16));

        final Dialog d = newDialog(content);
        LinearLayout row = theme.row(this, content);
        if (!runFiles.isEmpty()) {
            Button exp = theme.tonalButton(this, row, "Xuất CSV", () -> {
                d.dismiss();
                selectCsv(runFiles.toArray(new File[0]));
            });
            UiTheme.setMargin(exp, 0, 0, dp(8), 0);
        }
        theme.primaryButton(this, row, "Đóng", d::dismiss);
        showTrackedDialog(d, false);
    }

    private void showHelp() {
        LinearLayout content = theme.column(this, null);
        content.setPadding(dp(20), dp(18), dp(20), dp(16));
        theme.text(content, "Hướng dẫn thu nhanh", 18.5f, theme.ink, true);

        String[] items = {
            "1. Kết nối BLE: Bật Bluetooth và nối 1 hoặc nhiều cảm biến IMU; chạm vào nhãn vị trí để đổi nhanh tên vị trí đeo.",
            "2. Chọn kịch bản: Mở Thư viện để chọn 1 hoặc nhiều kịch bản nối tiếp, hoặc nhập tệp CSV/JSON/ZIP.",
            "3. Chế độ thu: Chọn Tự động (đếm giờ + bíp) hoặc ESP Remote (chuyển bước bằng nút ESP32 GPIO5 hoặc nút trên màn hình).",
            "4. Cầu thang: Các bước Lên/Xuống cầu thang luôn chờ bấm thủ công ở 2 đầu để khớp chính xác thời điểm đi."
        };
        for (String line : items) {
            TextView tv = theme.text(content, line, 13.5f, theme.ink, false);
            tv.setLineSpacing(dp(2), 1f);
            UiTheme.setMargin(tv, 0, dp(8), 0, 0);
        }

        final Dialog d = newDialog(content);
        LinearLayout row = theme.row(this, content);
        UiTheme.setMargin(row, 0, dp(16), 0, 0);
        Button ttsBtn = theme.subtleButton(this, row, "Cài TTS", () -> {
            d.dismiss();
            openTtsSettings();
        });
        ttsBtn.setSingleLine(true);
        UiTheme.setMargin(ttsBtn, 0, 0, dp(8), 0);
        Button okBtn = theme.primaryButton(this, row, "Đã hiểu", d::dismiss);
        okBtn.setSingleLine(true);
        showTrackedDialog(d, false);
    }

    @Override
    public void onBackPressed() {
        if (seq.busy()) {
            confirm("Dừng phiên đang thu?", "Cần dừng phiên và đợi cảm biến lưu trước khi thoát.", "Dừng phiên", true, () -> {
                seq.abort("Đã dừng theo yêu cầu");
                if (voice != null) voice.stop();
                render();
            });
            return;
        }
        if (changed()) {
            confirm("Thoát và bỏ thay đổi?", "Chỉnh sửa kịch bản hiện tại chưa được lưu.", "Thoát", true, () -> super.finish());
        } else {
            super.finish();
        }
    }

    @Override
    protected void onStop() {
        previewId = null;
        if (seq.busy()) seq.abort("Phiên bị gián đoạn do rời màn hình");
        if (voice != null) voice.stop();
        stopScan();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        dead = true;
        if (scanDialog != null && scanDialog.isShowing()) scanDialog.dismiss();
        if (activeDialog != null && activeDialog.isShowing()) activeDialog.dismiss();
        if (seq.busy()) {
            seq.abort("Đóng phiên");
            if (seq.busy()) seq.end();
        }
        stopScan();
        for (Sensor s : devices.values()) s.close();
        if (remote != null) { remote.close(); remote = null; }
        if (voice != null) voice.shutdown();
        if (tone != null) tone.release();
        main.removeCallbacksAndMessages(null);
        closeLog();
        super.onDestroy();
    }
}
