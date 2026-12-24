package com.ssalab.logger.data;

import android.content.Context;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import androidx.lifecycle.Observer;

/** Application-scoped feedback: tab changes and Activity recreation cannot restart an alert. */
public final class DeviceFeedback {
    private static DeviceFeedback instance;
    public static synchronized DeviceFeedback get(Context context) {
        if (instance == null) instance = new DeviceFeedback(context.getApplicationContext());
        return instance;
    }
    private final Vibrator vibrator;
    private final FallAlertController fall;
    private boolean started;
    private final Observer<Boolean> stateObserver = ignored -> refresh();
    private final Observer<RecognitionResult> resultObserver = ignored -> refresh();

    private DeviceFeedback(Context context) {
        vibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
        fall = new FallAlertController(new FallAlertController.Motor() {
            @Override public void startRepeating() {
                if (vibrator == null || !vibrator.hasVibrator()) return;
                long[] rhythm = {0, 400, 160};
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                        vibrator.vibrate(VibrationEffect.createWaveform(rhythm, 0));
                    else vibrator.vibrate(rhythm, 0);
                } catch (SecurityException ignored) { }
            }
            @Override public void cancel() {
                if (vibrator != null) try { vibrator.cancel(); } catch (SecurityException ignored) { }
            }
        });
    }

    public void start() {
        if (started) return;
        started = true;
        AppState state = AppState.get();
        state.connected().observeForever(stateObserver);
        state.recognizing().observeForever(stateObserver);
        state.recognitionResult().observeForever(resultObserver);
    }

    private void refresh() {
        AppState state = AppState.get();
        RecognitionResult result = state.recognitionResult().getValue();
        fall.update(Boolean.TRUE.equals(state.connected().getValue()),
                Boolean.TRUE.equals(state.recognizing().getValue()), result == null ? "" : result.label);
    }

    public void connected() {
        if (fall.isRinging() || vibrator == null || !vibrator.hasVibrator()) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                vibrator.vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE));
            else vibrator.vibrate(120L);
        } catch (SecurityException ignored) { }
    }

    public void stop() {
        AppState state = AppState.get();
        state.connected().removeObserver(stateObserver);
        state.recognizing().removeObserver(stateObserver);
        state.recognitionResult().removeObserver(resultObserver);
        started = false;
        fall.stop();
    }
}
