package com.ssalab.logger.data;

import android.content.Context;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import androidx.lifecycle.Observer;

/* JADX INFO: loaded from: classes8.dex */
public final class DeviceFeedback {
    private static DeviceFeedback instance;
    private boolean started;
    private final Vibrator vibrator;
    private final Observer<Boolean> stateObserver = new Observer() { // from class: com.ssalab.logger.data.DeviceFeedback$$ExternalSyntheticLambda0
        @Override // androidx.lifecycle.Observer
        public final void onChanged(Object obj) {
            DeviceFeedback.this.lambda$new$0((Boolean) obj);
        }
    };
    private final Observer<RecognitionResult> resultObserver = new Observer() { // from class: com.ssalab.logger.data.DeviceFeedback$$ExternalSyntheticLambda1
        @Override // androidx.lifecycle.Observer
        public final void onChanged(Object obj) {
            DeviceFeedback.this.lambda$new$1((RecognitionResult) obj);
        }
    };
    private final FallAlertController fall = new FallAlertController(new FallAlertController.Motor() { // from class: com.ssalab.logger.data.DeviceFeedback.1
        @Override // com.ssalab.logger.data.FallAlertController.Motor
        public void cancel() {
            if (DeviceFeedback.this.vibrator != null) {
                try {
                    DeviceFeedback.this.vibrator.cancel();
                } catch (SecurityException e) {
                }
            }
        }

        @Override // com.ssalab.logger.data.FallAlertController.Motor
        public void startRepeating() {
            if (DeviceFeedback.this.vibrator == null || !DeviceFeedback.this.vibrator.hasVibrator()) {
                return;
            }
            long[] jArr = {0, 400, 160};
            try {
                if (Build.VERSION.SDK_INT >= 26) {
                    DeviceFeedback.this.vibrator.vibrate(VibrationEffect.createWaveform(jArr, 0));
                } else {
                    DeviceFeedback.this.vibrator.vibrate(jArr, 0);
                }
            } catch (SecurityException e) {
            }
        }
    });

    private DeviceFeedback(Context context) {
        this.vibrator = (Vibrator) context.getSystemService("vibrator");
    }

    public static synchronized DeviceFeedback get(Context context) {
        if (instance == null) {
            instance = new DeviceFeedback(context.getApplicationContext());
        }
        return instance;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$0(Boolean bool) {
        refresh();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$1(RecognitionResult recognitionResult) {
        refresh();
    }

    private void refresh() {
        AppState appState = AppState.get();
        RecognitionResult value = appState.recognitionResult().getValue();
        this.fall.update(Boolean.TRUE.equals(appState.connected().getValue()), Boolean.TRUE.equals(appState.recognizing().getValue()), value == null ? "" : value.label);
    }

    public void connected() {
        if (this.fall.isRinging() || this.vibrator == null || !this.vibrator.hasVibrator()) {
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                this.vibrator.vibrate(VibrationEffect.createOneShot(120L, -1));
            } else {
                this.vibrator.vibrate(120L);
            }
        } catch (SecurityException e) {
        }
    }

    public void start() {
        if (this.started) {
            return;
        }
        this.started = true;
        AppState appState = AppState.get();
        appState.connected().observeForever(this.stateObserver);
        appState.recognizing().observeForever(this.stateObserver);
        appState.recognitionResult().observeForever(this.resultObserver);
    }

    public void stop() {
        AppState appState = AppState.get();
        appState.connected().removeObserver(this.stateObserver);
        appState.recognizing().removeObserver(this.stateObserver);
        appState.recognitionResult().removeObserver(this.resultObserver);
        this.started = false;
        this.fall.stop();
    }
}
