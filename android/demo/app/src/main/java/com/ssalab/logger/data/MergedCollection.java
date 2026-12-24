package com.ssalab.logger.data;

import android.bluetooth.le.ScanResult;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import androidx.lifecycle.MutableLiveData;
import com.ssalab.logger.ble.BleManager;
import java.util.List;

/** SD collection is acknowledged by firmware. Timeouts never imply successful saving. */
public final class MergedCollection implements BleManager.Listener {
    private static MergedCollection instance;
    public static synchronized MergedCollection get(Context context) {
        if (instance == null) instance = new MergedCollection(context.getApplicationContext());
        return instance;
    }
    private final BleManager ble;
    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    public final MutableLiveData<String> status = new MutableLiveData<>(
            "Chọn hành động và bấm Bắt đầu thu. Trong khi thu, chạm hành động khác để chuyển.");
    // Session-owned timer survives screen recreation and unlocks after one second.
    public final MutableLiveData<String> switchConfirmation = new MutableLiveData<>();
    private String pendingLabel = "";
    private boolean switching;
    public boolean isSwitchBlocked() { return awaiting || switchConfirmation.getValue() != null; }
    private long confirmationGeneration;
    private void showSwitchConfirmation(String confirmedLabel) {
        final long token = ++confirmationGeneration;
        switchConfirmation.setValue(confirmedLabel);
        main.postDelayed(() -> {
            if (token == confirmationGeneration) switchConfirmation.setValue(null);
        }, 1000);
    }
    private void clearSwitch() {
        confirmationGeneration++;
        pendingLabel = "";
        switching = false;
        switchConfirmation.setValue(null);
    }
    private String label = "";
    private String remoteFile = "";
    private boolean active, finishing, awaiting;
    private final java.util.ArrayList<String> sessionActions = new java.util.ArrayList<>();
    private final java.util.concurrent.ExecutorService localWriter=java.util.concurrent.Executors.newSingleThreadExecutor();
    private final CollectionDataCache localCache;
    private String localKey="";
    private long receivedSamples, localOrigin;
    private boolean historySaved;
    private void saveMergedHistory() {
        if(historySaved || localKey.isEmpty() || sessionActions.isEmpty()) return;
        historySaved=true;
        AppState state=AppState.get();
        com.ssalab.logger.model.HistoryItem item=new com.ssalab.logger.model.HistoryItem();
        item.label="Merged"; item.fileName=remoteFile; item.localDataKey=localKey;
        item.collectionActions=android.text.TextUtils.join(",",sessionActions);
        java.text.SimpleDateFormat format=new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm:ss",java.util.Locale.getDefault());
        item.startTime=format.format(new java.util.Date(state.getCollectionStartEpochMs()));
        item.endTime=format.format(new java.util.Date());
        item.samples=receivedSamples;
        item.targetHz=state.getTargetSampleRateHzValue();
        item.actualHz=state.actualSampleRateHz().getValue()==null?0f:state.actualSampleRateHz().getValue();
        localWriter.execute(() -> {
            localCache.finish();

            new LocalSessionStore(context).addCollection(item);
        });
    }
    private long generation;
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (!active) return;
            if (!awaiting && ble.isConnected()) ble.send("STATUS");
            main.postDelayed(this, 1000);
        }
    };
    private MergedCollection(Context context) {
        this.context=context;
        localCache=new CollectionDataCache(context);
        ble = BleManager.get(context); ble.addPersistentListener(this);
    }
    public String getLocalDataKey() { return localKey; }
    public boolean isActive() { return active; }
    public boolean isBusy() { return active || finishing; }
    public boolean isAwaiting() { return awaiting; }
    public String getLabel() { return label; }
    private String title(String value) {
        return CollectionActions.canonicalTitle(context, value);
    }
    public boolean start(String next, int hz) {
        if (isBusy() || !CollectionActions.contains(context, next) || !ble.isConnected()) return false;
        int frequency = hz == 50 ? 50 : 100;
        active = true; finishing = false; awaiting = true; label = next;
        clearSwitch(); pendingLabel = next;
        sessionActions.clear();
        remoteFile=""; historySaved=false; receivedSamples=0; localOrigin=android.os.SystemClock.elapsedRealtime();
        localKey="merged_"+java.util.UUID.randomUUID()+".txt";
        final String key=localKey;
        localWriter.execute(() -> localCache.begin(key));
        if (!ble.send("DATASET," + next + "," + frequency)) {
            finishState("Không gửi được lệnh thu gộp. Hãy thử lại."); return false;
        }
        AppState state = AppState.get();
        state.resetSamplingDiagnostics(); state.setFileName("—");
        state.setLockedLabel(next); state.setTargetSampleRateHz(frequency);
        state.setCollectionStartEpochMs(System.currentTimeMillis());
        state.setRecording(true); state.setRecognizing(false);
        status.setValue("Đang chờ thiết bị bắt đầu thu " + title(next) + "…");
        awaitReply();
        return true;
    }
    public boolean switchLabel(String next) {
        if (!active || isSwitchBlocked() || !CollectionActions.contains(context, next) || label.equals(next)) return false;
        if (!ble.send("DATASET_LABEL," + next)) {
            status.setValue("Chưa đổi được tư thế; thiết bị vẫn thu " + title(label) + ". Hãy thử lại."); return false;
        }
        awaiting = true; pendingLabel = next; switching = true;
        main.removeCallbacks(poll);
        status.setValue("Đang chuyển sang " + title(next) + "…");
        awaitReply();
        return true;
    }
    private void awaitReply() {
        final long token = ++generation;
        main.postDelayed(() -> {
            if (awaiting && token == generation && active) {
                ble.send("STOP");
                finishState("Không nhận được xác nhận thu gộp. Kiểm tra kết nối và firmware hỗ trợ dataset all.");
            }
        }, 5000);
    }
    public void finish() {
        if (!active || finishing) return;
        if (!ble.send("STOP")) {
            status.setValue("Chưa gửi được lệnh dừng; hãy thử Dừng thu lần nữa."); return;
        }
        active = false; finishing = true; awaiting = false;
        clearSwitch();
        status.setValue("Đang hoàn tất phiên thu gộp…");
        final long token = ++generation;
        main.postDelayed(() -> {
            if (finishing && token == generation)
                finishState("Chưa nhận được xác nhận lưu. Kiểm tra file thu gộp trên thẻ nhớ.");
        }, 8000);
    }
    private void finishState(String text) {
        main.removeCallbacks(poll);
        saveMergedHistory();
        generation++; active = finishing = awaiting = false;
        clearSwitch();
        AppState.get().setRecording(false); AppState.get().setRecognizing(false);
        AppState.get().setLockedLabel(""); status.setValue(text);
    }
    @Override public void onMessage(String message) {
        if (message == null || !isBusy()) return;
        if (message.startsWith("writing to file:")) {
            remoteFile=message.substring(message.indexOf(':')+1).trim();
            AppState.get().setFileName(remoteFile);
        } else if (message.startsWith("RECORD:")) {
            String[] fields = message.substring(7).split(",");
            if (fields.length >= 7) try {
                AppState state = AppState.get();
                state.setSampleCount(Long.parseLong(fields[1])); state.setDeviceElapsedMs(Long.parseLong(fields[2]));
                state.setActualSampleRateHz(Float.parseFloat(fields[3])); state.setMissedSamples(Long.parseLong(fields[4]));
                state.setDuplicateSamples(Long.parseLong(fields[5])); state.setTargetSampleRateHz(Integer.parseInt(fields[6]));
            } catch (NumberFormatException ignored) {}
        } else if (message.startsWith("DATASET:RECORD,") && active) {
            String confirmed = message.substring("DATASET:RECORD,".length()).trim();
            // Ignore stale, duplicate or unrelated replies; only the requested label unlocks recording.
            if (!awaiting || !pendingLabel.equals(confirmed)) return;
            boolean showConfirmation = switching;
            label = confirmed; awaiting = false; generation++;
            pendingLabel = ""; switching = false;
            if (showConfirmation) showSwitchConfirmation(label);
            if(sessionActions.isEmpty() || !sessionActions.get(sessionActions.size()-1).equals(label)) sessionActions.add(label);
            main.removeCallbacks(poll); main.postDelayed(poll, 1000);
            AppState.get().setLockedLabel(label); AppState.get().setAction(label);
            status.setValue("Đang thu " + title(label) + " · " + remoteFile);
        } else if (message.startsWith("DATASET:PAUSE,") && active) {
            String next = message.substring("DATASET:PAUSE,".length()).trim();
            if (!awaiting || !pendingLabel.equals(next)) return;
            status.setValue("Nghỉ 1 giây · Chuẩn bị thu " + title(next));
        } else if (message.startsWith("DATASET:SAVED,")) {
            remoteFile=message.substring("DATASET:SAVED,".length()).trim();
            AppState.get().setFileName(remoteFile);
            finishState("Đã lưu trên thẻ nhớ: "+remoteFile);
        } else if (finishing && (message.startsWith("STOP:") || message.startsWith("RESULT:"))) {
            status.setValue("Đang chờ xác nhận lưu trên thẻ nhớ…");
        } else if (message.startsWith("ERR_")) {
            if (active) ble.send("STOP");
            finishState("Thiết bị báo lỗi: " + message + ". Chưa xác nhận lưu thành công.");
        }
    }
    @Override public void onStatus(String message) {
        if ("BLE_DISCONNECTED".equals(message) && isBusy())
            finishState("Mất kết nối. Kiểm tra file thu gộp sau khi kết nối lại.");
    }
    @Override public void onImuBatch(List<ImuSample> samples, long receivedAtMs) {
        if(!active || awaiting || samples.isEmpty()) return;
        final String action=label;
        final long time=Math.max(0,receivedAtMs-localOrigin);
        StringBuilder rows=new StringBuilder();
        for(ImuSample sample:samples) {
            rows.append(time).append(',').append(sample.ax).append(',').append(sample.ay).append(',').append(sample.az)
                .append(',').append(sample.gx).append(',').append(sample.gy).append(',').append(sample.gz)
                .append(',').append(action).append('\n');
        }
        receivedSamples+=samples.size();
        final String payload=rows.toString();
        localWriter.execute(() -> localCache.appendLine(payload));
    }
    @Override public void onScanResults(List<ScanResult> results) {}
}
