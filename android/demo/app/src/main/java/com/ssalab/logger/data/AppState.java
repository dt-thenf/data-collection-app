package com.ssalab.logger.data;

import android.os.Handler;
import android.os.Looper;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

public final class AppState {
    private static final AppState INSTANCE = new AppState();
    public static AppState get() { return INSTANCE; }

    private final MutableLiveData<Boolean> connected = new MutableLiveData<>(false);
    public static final class ConnectionNotice {
        public final long id;
        public final String deviceName;
        private ConnectionNotice(long id, String deviceName) { this.id = id; this.deviceName = deviceName; }
    }
    private final MutableLiveData<ConnectionNotice> connectionNotice = new MutableLiveData<>();
    private long connectionSequence, consumedConnectionSequence;
    private final MutableLiveData<Boolean> recording = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> recognizing = new MutableLiveData<>(false);
    private final MutableLiveData<String> action = new MutableLiveData<>("Chưa nhận diện");
    private final Handler main = new Handler(Looper.getMainLooper());
    private final MutableLiveData<RecognitionResult> recognitionResult =
            new MutableLiveData<>(RecognitionResult.waiting());
    // Độ tin cậy của kết quả nhận diện hiện tại, đơn vị %.
    // -1 nghĩa là firmware chưa gửi confidence.
    private final MutableLiveData<Float> recognitionConfidence =
            new MutableLiveData<>(-1f);
    private final MutableLiveData<String> fileName = new MutableLiveData<>("—");
    private final MutableLiveData<Long> sampleCount = new MutableLiveData<>(0L);
    private final MutableLiveData<String> lockedLabel = new MutableLiveData<>("");

    // Các số liệu kiểm chứng thu dữ liệu do ESP32 trả về.
    // Không được giả lập từ timer của điện thoại.
    private final MutableLiveData<Long> deviceElapsedMs = new MutableLiveData<>(0L);
    private final MutableLiveData<Float> actualSampleRateHz = new MutableLiveData<>(0f);
    private final MutableLiveData<Long> missedSamples = new MutableLiveData<>(0L);
    private final MutableLiveData<Long> duplicateSamples = new MutableLiveData<>(0L);
    private final MutableLiveData<Integer> targetSampleRateHz = new MutableLiveData<>(100);
    private final MutableLiveData<Boolean> chartPreparing =
            new MutableLiveData<>(false);
    private final MutableLiveData<Integer> chartProgress =
            new MutableLiveData<>(0);
    private final MutableLiveData<String> chartProgressStatus =
            new MutableLiveData<>("");
    private long collectionStartEpochMs = 0L;
    private long recognitionStartEpochMs = 0L;
    private long recognitionStartRealtimeMs;
    private final RecognitionSessionLog sessionLog = new RecognitionSessionLog();
    public java.util.List<com.ssalab.logger.model.RecognizedAction> recognitionActions() { return sessionLog.snapshot(); }

    public LiveData<Boolean> connected() { return connected; }
    public LiveData<ConnectionNotice> connectionNotice() { return connectionNotice; }

    /** Called only after the notification channel has been confirmed, on the main thread. */
    public void connectionReady(String deviceName) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post(() -> connectionReady(deviceName));
            return;
        }
        connected.setValue(true);
        connectionNotice.setValue(new ConnectionNotice(++connectionSequence, deviceName));
    }

    /** Consume once across rotation/theme changes; defer delivery while the Activity is paused. */
    public ConnectionNotice takeConnectionNotice() {
        ConnectionNotice notice = peekConnectionNotice();
        if (notice != null) acknowledgeConnectionNotice(notice.id);
        return notice;
    }

    public ConnectionNotice peekConnectionNotice() {
        ConnectionNotice notice = connectionNotice.getValue();
        if (!Boolean.TRUE.equals(connected.getValue()) || notice == null
                || notice.id <= consumedConnectionSequence) return null;
        return notice;
    }

    public void acknowledgeConnectionNotice(long id) {
        if (id > consumedConnectionSequence && id <= connectionSequence) consumedConnectionSequence = id;
    }
    public LiveData<Boolean> recording() { return recording; }
    public LiveData<Boolean> recognizing() { return recognizing; }
    public LiveData<String> action() { return action; }
    public LiveData<RecognitionResult> recognitionResult() { return recognitionResult; }
    public LiveData<Float> recognitionConfidence() { return recognitionConfidence; }
    public LiveData<String> fileName() { return fileName; }
    public LiveData<Long> sampleCount() { return sampleCount; }
    public LiveData<String> lockedLabel() { return lockedLabel; }
    public LiveData<Long> deviceElapsedMs() { return deviceElapsedMs; }
    public LiveData<Float> actualSampleRateHz() { return actualSampleRateHz; }
    public LiveData<Long> missedSamples() { return missedSamples; }
    public LiveData<Long> duplicateSamples() { return duplicateSamples; }
    public LiveData<Integer> targetSampleRateHz() { return targetSampleRateHz; }
    public LiveData<Boolean> chartPreparing() { return chartPreparing; }
    public LiveData<Integer> chartProgress() { return chartProgress; }
    public LiveData<String> chartProgressStatus() { return chartProgressStatus; }

    public void setConnected(boolean value) {
        if (Looper.myLooper() == Looper.getMainLooper()) connected.setValue(value);
        else main.post(() -> setConnected(value));
    }
    public void setRecording(boolean value) { recording.postValue(value); }
    public void setRecognizing(boolean value) { recognizing.postValue(value); }
    public void setAction(String value) { action.postValue(value); }

    public void setRecognitionResult(RecognitionResult result) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post(() -> setRecognitionResult(result));
            return;
        }
        if (!java.util.Objects.equals(action.getValue(), result.label)) action.setValue(result.label);
        if (!java.util.Objects.equals(recognitionConfidence.getValue(), result.confidencePercent))
            recognitionConfidence.setValue(result.confidencePercent);
        if (recognitionStartEpochMs > 0) {
            sessionLog.accept(result);
        }
        recognitionResult.setValue(result);
    }

    public void setRecognitionConfidence(float value) {
        recognitionConfidence.postValue(RecognitionResult.validPercent(value) ? value : -1f);
    }
    public void setFileName(String value) { fileName.postValue(value); }
    public void setSampleCount(long value) { sampleCount.postValue(value); }
    public void setLockedLabel(String value) { lockedLabel.postValue(value == null ? "" : value); }
    public void setDeviceElapsedMs(long value) { deviceElapsedMs.postValue(Math.max(0L, value)); }
    public void setActualSampleRateHz(float value) { actualSampleRateHz.postValue(Math.max(0f, value)); }
    public void setMissedSamples(long value) { missedSamples.postValue(Math.max(0L, value)); }
    public void setDuplicateSamples(long value) { duplicateSamples.postValue(Math.max(0L, value)); }
    public void setTargetSampleRateHz(int value) { targetSampleRateHz.postValue(value == 50 ? 50 : 100); }
    public void setChartPreparing(boolean value) {
        chartPreparing.postValue(value);
    }

    public void setChartProgress(int percent, String status) {
        int p = Math.max(0, Math.min(100, percent));
        chartProgress.postValue(p);
        chartProgressStatus.postValue(status == null ? "" : status);
    }

    public boolean isChartPreparing() {
        return Boolean.TRUE.equals(chartPreparing.getValue());
    }
    public int getTargetSampleRateHzValue() { Integer v = targetSampleRateHz.getValue(); return v == null ? 100 : v; }
    public void setCollectionStartEpochMs(long value) { collectionStartEpochMs = value; }
    public long getCollectionStartEpochMs() { return collectionStartEpochMs; }
    public void setRecognitionStartEpochMs(long value) {
        if (value > 0 && value != recognitionStartEpochMs) {
            recognitionStartRealtimeMs = android.os.SystemClock.elapsedRealtime();
            sessionLog.reset(recognitionStartRealtimeMs);
        }
        recognitionStartEpochMs = value;
    }
    /** Main-thread, one-shot snapshot: STOP and disconnect cannot save the same session twice. */
    public com.ssalab.logger.model.RecognitionItem finishRecognitionSession(String reason) {
        if (recognitionStartEpochMs <= 0) return null;
        long now = android.os.SystemClock.elapsedRealtime();
        com.ssalab.logger.model.RecognitionItem item = new com.ssalab.logger.model.RecognitionItem();
        item.id = java.util.UUID.randomUUID().toString();
        item.detailsCaptured = true;
        item.actions = sessionLog.snapshot();
        item.endReason = reason;
        item.durationMs = Math.max(0, now - recognitionStartRealtimeMs);
        java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm:ss", java.util.Locale.getDefault());
        item.startTime = df.format(new java.util.Date(recognitionStartEpochMs));
        item.endTime = df.format(new java.util.Date(recognitionStartEpochMs + item.durationMs));
        RecognitionResult result = recognitionResult.getValue();
        if (result != null) {
            item.action = result.label;
            item.confidence = now - result.receivedAtMs <= 2000 ? result.confidencePercent : -1;
        }
        recognitionStartEpochMs = 0; // Consume BEFORE notifying observers or scheduling disk I/O.
        recognizing.setValue(false);
        return item;
    }
    public long getRecognitionStartEpochMs() { return recognitionStartEpochMs; }

    public void resetSamplingDiagnostics() {
        sampleCount.postValue(0L);
        deviceElapsedMs.postValue(0L);
        actualSampleRateHz.postValue(0f);
        missedSamples.postValue(0L);
        duplicateSamples.postValue(0L);
    }

    public String getLockedLabelValue() {
        String value = lockedLabel.getValue();
        return value == null ? "" : value;
    }
}
