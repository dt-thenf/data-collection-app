package com.ssalab.logger.data;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.ssalab.logger.model.RecognitionItem;
import com.ssalab.logger.model.RecognizedAction;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/* JADX INFO: loaded from: classes8.dex */
public final class AppState {
    private static final AppState INSTANCE = new AppState();
    private long connectionSequence;
    private long consumedConnectionSequence;
    private long recognitionStartRealtimeMs;
    private final MutableLiveData<Boolean> connected = new MutableLiveData<>(false);
    private final MutableLiveData<ConnectionNotice> connectionNotice = new MutableLiveData<>();
    private final MutableLiveData<Boolean> recording = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> recognizing = new MutableLiveData<>(false);
    private final MutableLiveData<String> action = new MutableLiveData<>("Chưa nhận diện");
    private final Handler main = new Handler(Looper.getMainLooper());
    private final MutableLiveData<RecognitionResult> recognitionResult = new MutableLiveData<>(RecognitionResult.waiting());
    private final MutableLiveData<Float> recognitionConfidence = new MutableLiveData<>(Float.valueOf(-1.0f));
    private final MutableLiveData<String> fileName = new MutableLiveData<>("—");
    private final MutableLiveData<Long> sampleCount = new MutableLiveData<>(0L);
    private final MutableLiveData<String> lockedLabel = new MutableLiveData<>("");
    private final MutableLiveData<Long> deviceElapsedMs = new MutableLiveData<>(0L);
    private final MutableLiveData<Float> actualSampleRateHz = new MutableLiveData<>(Float.valueOf(0.0f));
    private final MutableLiveData<Long> missedSamples = new MutableLiveData<>(0L);
    private final MutableLiveData<Long> duplicateSamples = new MutableLiveData<>(0L);
    private final MutableLiveData<Integer> targetSampleRateHz = new MutableLiveData<>(100);
    private final MutableLiveData<Boolean> chartPreparing = new MutableLiveData<>(false);
    private final MutableLiveData<Integer> chartProgress = new MutableLiveData<>(0);
    private final MutableLiveData<String> chartProgressStatus = new MutableLiveData<>("");
    private long collectionStartEpochMs = 0;
    private long recognitionStartEpochMs = 0;
    private final RecognitionSessionLog sessionLog = new RecognitionSessionLog();

    public static final class ConnectionNotice {
        public final String deviceName;
        public final long id;

        private ConnectionNotice(long j, String str) {
            this.id = j;
            this.deviceName = str;
        }
    }

    public static AppState get() {
        return INSTANCE;
    }

    public void acknowledgeConnectionNotice(long j) {
        if (j <= this.consumedConnectionSequence || j > this.connectionSequence) {
            return;
        }
        this.consumedConnectionSequence = j;
    }

    public LiveData<String> action() {
        return this.action;
    }

    public LiveData<Float> actualSampleRateHz() {
        return this.actualSampleRateHz;
    }

    public LiveData<Boolean> chartPreparing() {
        return this.chartPreparing;
    }

    public LiveData<Integer> chartProgress() {
        return this.chartProgress;
    }

    public LiveData<String> chartProgressStatus() {
        return this.chartProgressStatus;
    }

    public LiveData<Boolean> connected() {
        return this.connected;
    }

    public LiveData<ConnectionNotice> connectionNotice() {
        return this.connectionNotice;
    }

    /* JADX INFO: renamed from: connectionReady, reason: merged with bridge method [inline-methods] */
    public void lambda$connectionReady$0(final String str) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            this.main.post(new Runnable() { // from class: com.ssalab.logger.data.AppState$$ExternalSyntheticLambda1
                @Override // java.lang.Runnable
                public final void run() {
                    AppState.this.lambda$connectionReady$0(str);
                }
            });
            return;
        }
        this.connected.setValue(true);
        MutableLiveData<ConnectionNotice> mutableLiveData = this.connectionNotice;
        long j = this.connectionSequence + 1;
        this.connectionSequence = j;
        mutableLiveData.setValue(new ConnectionNotice(j, str));
    }

    public LiveData<Long> deviceElapsedMs() {
        return this.deviceElapsedMs;
    }

    public LiveData<Long> duplicateSamples() {
        return this.duplicateSamples;
    }

    public LiveData<String> fileName() {
        return this.fileName;
    }

    public RecognitionItem finishRecognitionSession(String str) {
        if (this.recognitionStartEpochMs <= 0) {
            return null;
        }
        long jElapsedRealtime = SystemClock.elapsedRealtime();
        RecognitionItem recognitionItem = new RecognitionItem();
        recognitionItem.id = UUID.randomUUID().toString();
        recognitionItem.detailsCaptured = true;
        recognitionItem.actions = this.sessionLog.snapshot();
        recognitionItem.endReason = str;
        recognitionItem.durationMs = Math.max(0L, jElapsedRealtime - this.recognitionStartRealtimeMs);
        SimpleDateFormat simpleDateFormat = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault());
        recognitionItem.startTime = simpleDateFormat.format(new Date(this.recognitionStartEpochMs));
        recognitionItem.endTime = simpleDateFormat.format(new Date(this.recognitionStartEpochMs + recognitionItem.durationMs));
        RecognitionResult value = this.recognitionResult.getValue();
        if (value != null) {
            recognitionItem.action = value.label;
            recognitionItem.confidence = jElapsedRealtime - value.receivedAtMs <= 2000 ? value.confidencePercent : -1.0f;
        }
        this.recognitionStartEpochMs = 0L;
        this.recognizing.setValue(false);
        return recognitionItem;
    }

    public long getCollectionStartEpochMs() {
        return this.collectionStartEpochMs;
    }

    public String getLockedLabelValue() {
        String value = this.lockedLabel.getValue();
        return value == null ? "" : value;
    }

    public long getRecognitionStartEpochMs() {
        return this.recognitionStartEpochMs;
    }

    public int getTargetSampleRateHzValue() {
        Integer value = this.targetSampleRateHz.getValue();
        if (value == null) {
            return 100;
        }
        return value.intValue();
    }

    public boolean isChartPreparing() {
        return Boolean.TRUE.equals(this.chartPreparing.getValue());
    }

    public LiveData<String> lockedLabel() {
        return this.lockedLabel;
    }

    public LiveData<Long> missedSamples() {
        return this.missedSamples;
    }

    public ConnectionNotice peekConnectionNotice() {
        ConnectionNotice value = this.connectionNotice.getValue();
        if (!Boolean.TRUE.equals(this.connected.getValue()) || value == null || value.id <= this.consumedConnectionSequence) {
            return null;
        }
        return value;
    }

    public List<RecognizedAction> recognitionActions() {
        return this.sessionLog.snapshot();
    }

    public LiveData<Float> recognitionConfidence() {
        return this.recognitionConfidence;
    }

    public LiveData<RecognitionResult> recognitionResult() {
        return this.recognitionResult;
    }

    public LiveData<Boolean> recognizing() {
        return this.recognizing;
    }

    public LiveData<Boolean> recording() {
        return this.recording;
    }

    public void resetSamplingDiagnostics() {
        this.sampleCount.postValue(0L);
        this.deviceElapsedMs.postValue(0L);
        this.actualSampleRateHz.postValue(Float.valueOf(0.0f));
        this.missedSamples.postValue(0L);
        this.duplicateSamples.postValue(0L);
    }

    public LiveData<Long> sampleCount() {
        return this.sampleCount;
    }

    public void setAction(String str) {
        this.action.postValue(str);
    }

    public void setActualSampleRateHz(float f) {
        this.actualSampleRateHz.postValue(Float.valueOf(Math.max(0.0f, f)));
    }

    public void setChartPreparing(boolean z) {
        this.chartPreparing.postValue(Boolean.valueOf(z));
    }

    public void setChartProgress(int i, String str) {
        this.chartProgress.postValue(Integer.valueOf(Math.max(0, Math.min(100, i))));
        this.chartProgressStatus.postValue(str == null ? "" : str);
    }

    public void setCollectionStartEpochMs(long j) {
        this.collectionStartEpochMs = j;
    }

    /* JADX INFO: renamed from: setConnected, reason: merged with bridge method [inline-methods] */
    public void lambda$setConnected$1(final boolean z) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            this.connected.setValue(Boolean.valueOf(z));
        } else {
            this.main.post(new Runnable() { // from class: com.ssalab.logger.data.AppState$$ExternalSyntheticLambda2
                @Override // java.lang.Runnable
                public final void run() {
                    AppState.this.lambda$setConnected$1(z);
                }
            });
        }
    }

    public void setDeviceElapsedMs(long j) {
        this.deviceElapsedMs.postValue(Long.valueOf(Math.max(0L, j)));
    }

    public void setDuplicateSamples(long j) {
        this.duplicateSamples.postValue(Long.valueOf(Math.max(0L, j)));
    }

    public void setFileName(String str) {
        this.fileName.postValue(str);
    }

    public void setLockedLabel(String str) {
        this.lockedLabel.postValue(str == null ? "" : str);
    }

    public void setMissedSamples(long j) {
        this.missedSamples.postValue(Long.valueOf(Math.max(0L, j)));
    }

    public void setRecognitionConfidence(float f) {
        this.recognitionConfidence.postValue(Float.valueOf(RecognitionResult.validPercent(f) ? f : -1.0f));
    }

    /* JADX INFO: renamed from: setRecognitionResult, reason: merged with bridge method [inline-methods] */
    public void lambda$setRecognitionResult$2(final RecognitionResult recognitionResult) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            this.main.post(new Runnable() { // from class: com.ssalab.logger.data.AppState$$ExternalSyntheticLambda0
                @Override // java.lang.Runnable
                public final void run() {
                    AppState.this.lambda$setRecognitionResult$2(recognitionResult);
                }
            });
            return;
        }
        if (!Objects.equals(this.action.getValue(), recognitionResult.label)) {
            this.action.setValue(recognitionResult.label);
        }
        if (!Objects.equals(this.recognitionConfidence.getValue(), Float.valueOf(recognitionResult.confidencePercent))) {
            this.recognitionConfidence.setValue(Float.valueOf(recognitionResult.confidencePercent));
        }
        if (this.recognitionStartEpochMs > 0) {
            this.sessionLog.accept(recognitionResult);
        }
        this.recognitionResult.setValue(recognitionResult);
    }

    public void setRecognitionStartEpochMs(long j) {
        if (j > 0 && j != this.recognitionStartEpochMs) {
            this.recognitionStartRealtimeMs = SystemClock.elapsedRealtime();
            this.sessionLog.reset(this.recognitionStartRealtimeMs);
        }
        this.recognitionStartEpochMs = j;
    }

    public void setRecognizing(boolean z) {
        this.recognizing.postValue(Boolean.valueOf(z));
    }

    public void setRecording(boolean z) {
        this.recording.postValue(Boolean.valueOf(z));
    }

    public void setSampleCount(long j) {
        this.sampleCount.postValue(Long.valueOf(j));
    }

    public void setTargetSampleRateHz(int i) {
        this.targetSampleRateHz.postValue(Integer.valueOf(i != 50 ? 100 : 50));
    }

    public ConnectionNotice takeConnectionNotice() {
        ConnectionNotice connectionNoticePeekConnectionNotice = peekConnectionNotice();
        if (connectionNoticePeekConnectionNotice != null) {
            acknowledgeConnectionNotice(connectionNoticePeekConnectionNotice.id);
        }
        return connectionNoticePeekConnectionNotice;
    }

    public LiveData<Integer> targetSampleRateHz() {
        return this.targetSampleRateHz;
    }
}
