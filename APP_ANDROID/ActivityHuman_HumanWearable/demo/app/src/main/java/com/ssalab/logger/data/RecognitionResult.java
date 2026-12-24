package com.ssalab.logger.data;

/** One coherent UI result. Confidence always belongs to its displayed label, in percent. */
public final class RecognitionResult {
    public enum Reason { WAITING, STABLE, CONFIRMING, UNCERTAIN, MODEL_TRANSITION, FALL_HELD }
    public final String label;
    public final float confidencePercent;
    public final String rawLabel;
    public final float rawConfidencePercent;
    public final long receivedAtMs;
    public final Reason reason;

    public RecognitionResult(String label, float confidencePercent, String rawLabel,
            float rawConfidencePercent, long receivedAtMs, Reason reason) {
        this.label = label;
        this.confidencePercent = confidencePercent;
        this.rawLabel = rawLabel;
        this.rawConfidencePercent = rawConfidencePercent;
        this.receivedAtMs = receivedAtMs;
        this.reason = reason;
    }
    public static RecognitionResult waiting() {
        return new RecognitionResult("Chưa nhận diện", -1, "", -1, -1, Reason.WAITING);
    }
    public static boolean validPercent(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value) && value >= 0 && value <= 100;
    }
}
