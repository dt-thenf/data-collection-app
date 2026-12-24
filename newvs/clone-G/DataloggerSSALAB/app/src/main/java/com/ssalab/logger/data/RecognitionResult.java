package com.ssalab.logger.data;

/* JADX INFO: loaded from: classes8.dex */
public final class RecognitionResult {
    public final float confidencePercent;
    public final String label;
    public final float rawConfidencePercent;
    public final String rawLabel;
    public final Reason reason;
    public final long receivedAtMs;

    public enum Reason {
        WAITING,
        STABLE,
        CONFIRMING,
        UNCERTAIN,
        MODEL_TRANSITION,
        FALL_HELD
    }

    public RecognitionResult(String str, float f, String str2, float f2, long j, Reason reason) {
        this.label = str;
        this.confidencePercent = f;
        this.rawLabel = str2;
        this.rawConfidencePercent = f2;
        this.receivedAtMs = j;
        this.reason = reason;
    }

    public static boolean validPercent(float f) {
        return !Float.isNaN(f) && !Float.isInfinite(f) && f >= 0.0f && f <= 100.0f;
    }

    public static RecognitionResult waiting() {
        return new RecognitionResult("Chưa nhận diện", -1.0f, "", -1.0f, -1L, Reason.WAITING);
    }
}
