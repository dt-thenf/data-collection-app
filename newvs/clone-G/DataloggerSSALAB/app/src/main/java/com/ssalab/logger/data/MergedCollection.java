package com.ssalab.logger.data;

import android.bluetooth.le.ScanResult;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import androidx.lifecycle.CoroutineLiveDataKt;
import androidx.lifecycle.MutableLiveData;
import com.ssalab.logger.ble.BleManager;
import com.ssalab.logger.model.HistoryItem;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/* JADX INFO: loaded from: classes8.dex */
public final class MergedCollection implements BleManager.Listener {
    private static final String KEY_ACTIONS = "session_actions";
    private static final String KEY_ACTIVE = "active";
    private static final String KEY_LABEL = "label";
    private static final String KEY_LOCAL_KEY = "local_key";
    private static final String KEY_REMOTE_FILE = "remote_file";
    private static final String PREFS_NAME = "merged_collection_state";
    private static MergedCollection instance;
    private boolean active;
    private boolean awaiting;
    private final BleManager ble;
    private long confirmationGeneration;
    private final Context context;
    private boolean finishing;
    private long generation;
    private boolean historySaved;
    private final CollectionDataCache localCache;
    private long localOrigin;
    private long receivedSamples;
    private boolean switching;
    private final Handler main = new Handler(Looper.getMainLooper());
    public final MutableLiveData<String> status = new MutableLiveData<>("Chọn hành động và bấm Bắt đầu thu. Trong khi thu, chạm hành động khác để chuyển.");
    public final MutableLiveData<String> switchConfirmation = new MutableLiveData<>();
    private String pendingLabel = "";
    private String label = "";
    private String remoteFile = "";
    private final ArrayList<String> sessionActions = new ArrayList<>();
    private final ExecutorService localWriter = Executors.newSingleThreadExecutor();
    private String localKey = "";
    private final Runnable poll = new Runnable() { // from class: com.ssalab.logger.data.MergedCollection.1
        @Override // java.lang.Runnable
        public void run() {
            if (MergedCollection.this.active) {
                if (!MergedCollection.this.awaiting && MergedCollection.this.ble.isConnected()) {
                    MergedCollection.this.ble.send("STATUS");
                }
                MergedCollection.this.main.postDelayed(this, 1000L);
            }
        }
    };

    private MergedCollection(Context context) {
        this.context = context;
        this.localCache = new CollectionDataCache(context);
        this.ble = BleManager.get(context);
        this.ble.addPersistentListener(this);
        restoreState();
    }

    private void adoptActiveSession(String str) {
        this.active = true;
        this.finishing = false;
        this.awaiting = false;
        this.label = str;
        if (this.sessionActions.isEmpty()) {
            this.sessionActions.add(str);
        }
        AppState appState = AppState.get();
        appState.setRecording(true);
        appState.setRecognizing(false);
        appState.setLockedLabel(str);
        persistState(true, this.label, this.remoteFile, this.localKey, this.sessionActions);
        this.status.setValue("Đang thu " + title(this.label) + (this.remoteFile.isEmpty() ? "" : " · " + this.remoteFile));
        this.main.removeCallbacks(this.poll);
        this.main.postDelayed(this.poll, 1000L);
    }

    private void awaitReply() {
        final long j = this.generation + 1;
        this.generation = j;
        this.main.postDelayed(new Runnable() { // from class: com.ssalab.logger.data.MergedCollection$$ExternalSyntheticLambda0
            @Override // java.lang.Runnable
            public final void run() {
                MergedCollection.this.lambda$awaitReply$3(j);
            }
        }, CoroutineLiveDataKt.DEFAULT_TIMEOUT);
    }

    private void clearSwitch() {
        this.confirmationGeneration++;
        this.pendingLabel = "";
        this.switching = false;
        this.switchConfirmation.setValue(null);
    }

    private void finishState(String str) {
        this.main.removeCallbacks(this.poll);
        saveMergedHistory();
        this.generation++;
        this.awaiting = false;
        this.finishing = false;
        this.active = false;
        clearSwitch();
        persistState(false, "", "", "", null);
        AppState.get().setRecording(false);
        AppState.get().setRecognizing(false);
        AppState.get().setLockedLabel("");
        this.status.setValue(str);
    }

    public static synchronized MergedCollection get(Context context) {
        if (instance == null) {
            instance = new MergedCollection(context.getApplicationContext());
        }
        return instance;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$awaitReply$3(long j) {
        if (this.awaiting && j == this.generation && this.active) {
            this.ble.send("STOP");
            finishState("Không nhận được xác nhận thu gộp. Kiểm tra kết nối và firmware hỗ trợ dataset all.");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$finish$4(long j) {
        if (this.finishing && j == this.generation) {
            finishState("Chưa nhận được xác nhận lưu. Kiểm tra file thu gộp trên thẻ nhớ.");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onImuBatch$5(String str) {
        this.localCache.appendLine(str);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$saveMergedHistory$1(HistoryItem historyItem) {
        this.localCache.finish();
        new LocalSessionStore(this.context).addCollection(historyItem);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$showSwitchConfirmation$0(long j) {
        if (j == this.confirmationGeneration) {
            this.switchConfirmation.setValue(null);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$start$2(String str) {
        this.localCache.begin(str);
    }

    private void persistState(boolean z, String str, String str2, String str3, List<String> list) {
        try {
            SharedPreferences.Editor editorEdit = this.context.getSharedPreferences(PREFS_NAME, 0).edit();
            editorEdit.putBoolean(KEY_ACTIVE, z);
            editorEdit.putString(KEY_LABEL, str != null ? str : "");
            editorEdit.putString(KEY_REMOTE_FILE, str2 != null ? str2 : "");
            editorEdit.putString(KEY_LOCAL_KEY, str3 != null ? str3 : "");
            editorEdit.putString(KEY_ACTIONS, list != null ? TextUtils.join(",", list) : "");
            editorEdit.apply();
        } catch (Exception e) {
        }
    }

    private void restoreState() {
        try {
            SharedPreferences sharedPreferences = this.context.getSharedPreferences(PREFS_NAME, 0);
            if (sharedPreferences.getBoolean(KEY_ACTIVE, false)) {
                String string = sharedPreferences.getString(KEY_LABEL, "");
                if (string.isEmpty()) {
                    return;
                }
                this.active = true;
                this.finishing = false;
                this.awaiting = false;
                this.label = string;
                this.remoteFile = sharedPreferences.getString(KEY_REMOTE_FILE, "");
                this.localKey = sharedPreferences.getString(KEY_LOCAL_KEY, "");
                String string2 = sharedPreferences.getString(KEY_ACTIONS, "");
                this.sessionActions.clear();
                if (!string2.isEmpty()) {
                    for (String str : string2.split(",")) {
                        if (!str.trim().isEmpty()) {
                            this.sessionActions.add(str.trim());
                        }
                    }
                }
                if (this.sessionActions.isEmpty()) {
                    this.sessionActions.add(this.label);
                }
                AppState appState = AppState.get();
                appState.setRecording(true);
                appState.setRecognizing(false);
                appState.setLockedLabel(this.label);
                if (!this.remoteFile.isEmpty()) {
                    appState.setFileName(this.remoteFile);
                }
                this.status.setValue("Đang thu " + title(this.label) + (this.remoteFile.isEmpty() ? "" : " · " + this.remoteFile));
                this.main.removeCallbacks(this.poll);
                this.main.postDelayed(this.poll, 1000L);
            }
        } catch (Exception e) {
        }
    }

    private void saveMergedHistory() {
        if (this.historySaved || this.localKey.isEmpty() || this.sessionActions.isEmpty()) {
            return;
        }
        this.historySaved = true;
        AppState appState = AppState.get();
        final HistoryItem historyItem = new HistoryItem();
        historyItem.label = "Merged";
        historyItem.fileName = this.remoteFile;
        historyItem.localDataKey = this.localKey;
        historyItem.collectionActions = TextUtils.join(",", this.sessionActions);
        SimpleDateFormat simpleDateFormat = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault());
        historyItem.startTime = simpleDateFormat.format(new Date(appState.getCollectionStartEpochMs()));
        historyItem.endTime = simpleDateFormat.format(new Date());
        historyItem.samples = this.receivedSamples;
        historyItem.targetHz = appState.getTargetSampleRateHzValue();
        historyItem.actualHz = appState.actualSampleRateHz().getValue() == null ? 0.0f : appState.actualSampleRateHz().getValue().floatValue();
        this.localWriter.execute(new Runnable() { // from class: com.ssalab.logger.data.MergedCollection$$ExternalSyntheticLambda1
            @Override // java.lang.Runnable
            public final void run() {
                MergedCollection.this.lambda$saveMergedHistory$1(historyItem);
            }
        });
    }

    private void showSwitchConfirmation(String str) {
        final long j = this.confirmationGeneration + 1;
        this.confirmationGeneration = j;
        this.switchConfirmation.setValue(str);
        this.main.postDelayed(new Runnable() { // from class: com.ssalab.logger.data.MergedCollection$$ExternalSyntheticLambda3
            @Override // java.lang.Runnable
            public final void run() {
                MergedCollection.this.lambda$showSwitchConfirmation$0(j);
            }
        }, 300L);
    }

    private String title(String str) {
        return CollectionActions.canonicalTitle(this.context, str);
    }

    public void finish() {
        if (!this.active || this.finishing) {
            return;
        }
        if (!this.ble.send("STOP")) {
            this.status.setValue("Chưa gửi được lệnh dừng; hãy thử Dừng thu lần nữa.");
            return;
        }
        this.active = false;
        this.finishing = true;
        this.awaiting = false;
        clearSwitch();
        this.status.setValue("Đang hoàn tất phiên thu gộp…");
        final long j = this.generation + 1;
        this.generation = j;
        this.main.postDelayed(new Runnable() { // from class: com.ssalab.logger.data.MergedCollection$$ExternalSyntheticLambda2
            @Override // java.lang.Runnable
            public final void run() {
                MergedCollection.this.lambda$finish$4(j);
            }
        }, 8000L);
    }

    public String getLabel() {
        return this.label;
    }

    public String getLocalDataKey() {
        return this.localKey;
    }

    public boolean isActive() {
        return this.active;
    }

    public boolean isAwaiting() {
        return this.awaiting;
    }

    public boolean isBusy() {
        return this.active || this.finishing;
    }

    public boolean isSwitchBlocked() {
        return this.awaiting;
    }

    @Override // com.ssalab.logger.ble.BleManager.Listener
    public void onImuBatch(List<ImuSample> list, long j) {
        if (!this.active || this.awaiting || list.isEmpty()) {
            return;
        }
        String str = this.label;
        long jMax = Math.max(0L, j - this.localOrigin);
        StringBuilder sb = new StringBuilder();
        for (ImuSample imuSample : list) {
            sb.append(jMax).append(',').append(imuSample.ax).append(',').append(imuSample.ay).append(',').append(imuSample.az).append(',').append(imuSample.gx).append(',').append(imuSample.gy).append(',').append(imuSample.gz).append(',').append(str).append('\n');
        }
        this.receivedSamples += (long) list.size();
        final String string = sb.toString();
        this.localWriter.execute(new Runnable() { // from class: com.ssalab.logger.data.MergedCollection$$ExternalSyntheticLambda4
            @Override // java.lang.Runnable
            public final void run() {
                MergedCollection.this.lambda$onImuBatch$5(string);
            }
        });
    }

    @Override // com.ssalab.logger.ble.BleManager.Listener
    public void onMessage(String str) {
        if (str == null) {
            return;
        }
        if (!isBusy()) {
            if (!str.startsWith("DATASET:RECORD,") && !str.startsWith("DATASET:PAUSE,")) {
                return;
            }
            String strTrim = str.substring(str.indexOf(44) + 1).trim();
            if (!strTrim.isEmpty() && CollectionActions.contains(this.context, strTrim)) {
                adoptActiveSession(strTrim);
            }
        }
        if (str.startsWith("writing to file:")) {
            this.remoteFile = str.substring(str.indexOf(58) + 1).trim();
            AppState.get().setFileName(this.remoteFile);
            persistState(true, this.label, this.remoteFile, this.localKey, this.sessionActions);
            return;
        }
        if (str.startsWith("RECORD:")) {
            String[] strArrSplit = str.substring(7).split(",");
            if (strArrSplit.length >= 7) {
                try {
                    AppState appState = AppState.get();
                    appState.setSampleCount(Long.parseLong(strArrSplit[1]));
                    appState.setDeviceElapsedMs(Long.parseLong(strArrSplit[2]));
                    appState.setActualSampleRateHz(Float.parseFloat(strArrSplit[3]));
                    appState.setMissedSamples(Long.parseLong(strArrSplit[4]));
                    appState.setDuplicateSamples(Long.parseLong(strArrSplit[5]));
                    appState.setTargetSampleRateHz(Integer.parseInt(strArrSplit[6]));
                    return;
                } catch (NumberFormatException e) {
                    return;
                }
            }
            return;
        }
        if (str.startsWith("DATASET:RECORD,") && this.active) {
            String strTrim2 = str.substring("DATASET:RECORD,".length()).trim();
            if (this.awaiting && this.pendingLabel.equals(strTrim2)) {
                boolean z = this.switching;
                this.label = strTrim2;
                this.awaiting = false;
                this.generation++;
                this.pendingLabel = "";
                this.switching = false;
                if (z) {
                    showSwitchConfirmation(this.label);
                }
                if (this.sessionActions.isEmpty() || !this.sessionActions.get(this.sessionActions.size() - 1).equals(this.label)) {
                    this.sessionActions.add(this.label);
                }
                persistState(true, this.label, this.remoteFile, this.localKey, this.sessionActions);
                this.main.removeCallbacks(this.poll);
                this.main.postDelayed(this.poll, 1000L);
                AppState.get().setLockedLabel(this.label);
                AppState.get().setAction(this.label);
                this.status.setValue("Đang thu " + title(this.label) + " · " + this.remoteFile);
                return;
            }
            return;
        }
        if (str.startsWith("DATASET:PAUSE,") && this.active) {
            String strTrim3 = str.substring("DATASET:PAUSE,".length()).trim();
            if (this.awaiting && this.pendingLabel.equals(strTrim3)) {
                this.status.setValue("Nghỉ 1 giây · Chuẩn bị thu " + title(strTrim3));
                return;
            }
            return;
        }
        if (str.startsWith("DATASET:SAVED,")) {
            this.remoteFile = str.substring("DATASET:SAVED,".length()).trim();
            AppState.get().setFileName(this.remoteFile);
            finishState("Đã lưu trên thẻ nhớ: " + this.remoteFile);
        } else if (this.finishing && (str.startsWith("STOP:") || str.startsWith("RESULT:"))) {
            this.status.setValue("Đang chờ xác nhận lưu trên thẻ nhớ…");
        } else if (str.startsWith("ERR_")) {
            if (this.active) {
                this.ble.send("STOP");
            }
            finishState("Thiết bị báo lỗi: " + str + ". Chưa xác nhận lưu thành công.");
        }
    }

    @Override // com.ssalab.logger.ble.BleManager.Listener
    public void onScanResults(List<ScanResult> list) {
    }

    @Override // com.ssalab.logger.ble.BleManager.Listener
    public void onStatus(String str) {
        if ("BLE_DISCONNECTED".equals(str) && isBusy()) {
            finishState("Mất kết nối. Kiểm tra file thu gộp sau khi kết nối lại.");
        }
    }

    public boolean start(String str, int i) {
        if (isBusy() || !CollectionActions.contains(this.context, str) || !this.ble.isConnected()) {
            return false;
        }
        int i2 = i != 50 ? 100 : 50;
        this.active = true;
        this.finishing = false;
        this.awaiting = true;
        this.label = str;
        clearSwitch();
        this.pendingLabel = str;
        this.sessionActions.clear();
        this.remoteFile = "";
        this.historySaved = false;
        this.receivedSamples = 0L;
        this.localOrigin = SystemClock.elapsedRealtime();
        this.localKey = "merged_" + UUID.randomUUID() + ".txt";
        final String str2 = this.localKey;
        this.localWriter.execute(new Runnable() { // from class: com.ssalab.logger.data.MergedCollection$$ExternalSyntheticLambda5
            @Override // java.lang.Runnable
            public final void run() {
                MergedCollection.this.lambda$start$2(str2);
            }
        });
        if (!this.ble.send("DATASET," + str + "," + i2)) {
            finishState("Không gửi được lệnh thu gộp. Hãy thử lại.");
            return false;
        }
        AppState appState = AppState.get();
        appState.resetSamplingDiagnostics();
        appState.setFileName("—");
        appState.setLockedLabel(str);
        appState.setTargetSampleRateHz(i2);
        appState.setCollectionStartEpochMs(System.currentTimeMillis());
        appState.setRecording(true);
        appState.setRecognizing(false);
        persistState(true, this.label, this.remoteFile, this.localKey, this.sessionActions);
        this.status.setValue("Đang chờ thiết bị bắt đầu thu " + title(str) + "…");
        awaitReply();
        return true;
    }

    public boolean switchLabel(String str) {
        if (!this.active || isSwitchBlocked() || !CollectionActions.contains(this.context, str) || this.label.equals(str)) {
            return false;
        }
        clearSwitch();
        if (!this.ble.send("DATASET_LABEL," + str)) {
            this.status.setValue("Chưa đổi được tư thế; thiết bị vẫn thu " + title(this.label) + ". Hãy thử lại.");
            return false;
        }
        this.awaiting = true;
        this.pendingLabel = str;
        this.switching = true;
        this.main.removeCallbacks(this.poll);
        this.status.setValue("Đang chuyển sang " + title(str) + "…");
        awaitReply();
        return true;
    }
}
