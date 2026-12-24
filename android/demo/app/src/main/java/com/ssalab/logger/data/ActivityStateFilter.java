package com.ssalab.logger.data;

import java.util.Locale;
import static com.ssalab.logger.data.RecognitionResult.Reason.*;

/**
 * App-side temporal display gate, not an extra learned activity class.
 * Feed raw predictions once. All confidence inputs are percentages, never probabilities.
 * Defaults must be evaluated against the device's actual inference cadence and recorded data.
 */
public final class ActivityStateFilter {
    public static final String TRANSITION = "Transition";
    public static final String FALLING = "Falling";
    public static final String LYING = "Lying";
    private static final long MAX_GAP_MS = 1500, MIN_FALL_HOLD_MS = 2000;
    private static final int ACTIVITY_CONFIRM_PACKETS = 3;
    private static final long ACTIVITY_CONFIRM_MS = 650, LEGACY_CONFIRM_MS = 800;
    private final Streak activity = new Streak(), fall = new Streak();
    private String stable = TRANSITION;
    private long lastAt = -1, fallStartedAt = -1;
    private RecognitionResult last = RecognitionResult.waiting();

    public void reset() {
        stable = TRANSITION;
        lastAt = fallStartedAt = -1;
        activity.clear();
        fall.clear();
        last = RecognitionResult.waiting();
    }
    public RecognitionResult update(String rawLabel, float confidencePercent, long nowMs) {
        return accept(rawLabel, confidencePercent, nowMs, false);
    }
    /** Legacy packets have no confidence; they use a longer confirmation interval. */
    public RecognitionResult updateWithoutConfidence(String rawLabel, long nowMs) {
        return accept(rawLabel, -1, nowMs, true);
    }
    /** Firmware has already confirmed this state. Do not apply a second settling interval. */
    public RecognitionResult updateConfirmed(String label, float confidence, long now) {
        if (now < 0 || (lastAt >= 0 && now < lastAt)) return last;
        String raw = normalize(label);
        if (raw.isEmpty()) return last;
        lastAt = now;
        float percent = RecognitionResult.validPercent(confidence) ? confidence : -1;
        // PREDICT_STABLE already includes the device's confirmation/hold policy.
        // A newly confirmed posture must replace the old fall immediately.
        // Applying another phone-side hold here could turn confirmed Lying into Falling.
        activity.clear(); fall.clear();
        if (FALLING.equals(raw)) {
            // -1 reports a held label, not a fresh model decision. It can only
            // continue an existing, unexpired fall; it cannot create a new alert.
            if (percent < 0) {
                if (FALLING.equals(stable) && fallStartedAt >= 0
                        && now - fallStartedAt < MIN_FALL_HOLD_MS)
                    return result(FALLING, -1, raw, percent, now, FALL_HELD);
                stable = TRANSITION;
                fallStartedAt = -1;
                return result(TRANSITION, -1, raw, percent, now, UNCERTAIN);
            }
            if (!FALLING.equals(stable)) fallStartedAt = now;
            stable = FALLING;
            return result(FALLING, percent, raw, percent, now,
                    percent < 0 ? FALL_HELD : STABLE);
        }
        if (TRANSITION.equals(raw)) {
            stable = TRANSITION;
            fallStartedAt = -1;
            return result(TRANSITION, -1, raw, percent, now, CONFIRMING);
        }
        stable = raw;
        fallStartedAt = -1;
        return result(raw, percent, raw, percent, now, STABLE);
    }
    private RecognitionResult accept(String label, float confidence, long now, boolean legacy) {
        if (now < 0 || (lastAt >= 0 && now < lastAt)) return last;
        if (lastAt >= 0 && now - lastAt > MAX_GAP_MS) {
            // Missing packets clear candidate evidence, but must not cancel the brief fall hold.
            if (fallStartedAt >= 0 && now - fallStartedAt < MIN_FALL_HOLD_MS) {
                activity.clear(); fall.clear();
            } else reset();
        }
        lastAt = now;
        String raw = normalize(label);
        boolean valid = RecognitionResult.validPercent(confidence);
        float percent = valid ? confidence : -1;
        boolean trusted = legacy || (valid && confidence >= 62);
        boolean held = fallStartedAt >= 0 && now - fallStartedAt < MIN_FALL_HOLD_MS;

        if (FALLING.equals(raw) && (legacy || (valid && confidence >= 60))) {
            fall.offer(raw, now);
            boolean confirmed = fall.ready(2, 250, now);
            if (confirmed) {
                if (!FALLING.equals(stable)) fallStartedAt = now;
                stable = FALLING;
                activity.clear();
                return result(FALLING, percent, raw, percent, now, STABLE);
            }
        } else {
            fall.clear();
        }

        if (raw.isEmpty() || !trusted || TRANSITION.equals(raw)) {
            activity.clear();
            if (held) return result(FALLING, -1, raw, percent, now, FALL_HELD);
            boolean modelTransition = TRANSITION.equals(raw) && trusted;
            return result(TRANSITION, modelTransition ? percent : -1, raw, percent, now,
                    modelTransition ? MODEL_TRANSITION : UNCERTAIN);
        }
        if (raw.equals(stable) && raw.equals(last.label)) {
            activity.clear();
            return result(stable, percent, raw, percent, now, STABLE);
        }
        activity.offer(raw, now);
        if (held) return result(FALLING, -1, raw, percent, now, FALL_HELD);
        if (!FALLING.equals(raw) && activity.ready(ACTIVITY_CONFIRM_PACKETS,
                legacy ? LEGACY_CONFIRM_MS : ACTIVITY_CONFIRM_MS, now)) {
            stable = raw;
            fallStartedAt = -1;
            activity.clear();
            return result(stable, percent, raw, percent, now, STABLE);
        }
        return result(TRANSITION, -1, raw, percent, now, CONFIRMING);
    }
    private RecognitionResult result(String label, float confidence, String raw, float rawConfidence,
            long now, RecognitionResult.Reason reason) {
        last = new RecognitionResult(label, confidence, raw, rawConfidence, now, reason);
        return last;
    }
    private static final class Streak {
        String label = "";
        int count;
        long since, countedAt;
        void clear() { label = ""; count = 0; since = countedAt = -1; }
        void offer(String next, long now) {
            if (!next.equals(label)) { label = next; count = 1; since = countedAt = now; }
            else if (now - countedAt >= 40) { count++; countedAt = now; }
        }
        boolean ready(int required, long duration, long now) {
            return count >= required && now - since >= duration;
        }
    }
    /** Empty means unrecognized protocol text; never stabilize arbitrary metadata. */
    public static String normalize(String label) {
        if (label == null) return "";
        String key = label.trim().replace('_', ' ').replace('-', ' ').toLowerCase(Locale.ROOT)
                .replace(" ", "").replace("\t", "");
        switch (key) {
            case "walk": case "walking": return "Walking";
            case "run": case "running": return "Running";
            case "jump": case "jumping": case "nhảy": return "Jumping";
            case "climb": case "climbing": case "ladderclimbing": case "climbingladder":
            case "leothang": return "Climbing";
            case "stand": case "standing": return "Standing";
            case "sit": case "sitting": return "Sitting";
            case "lie": case "lying": return LYING;
            case "fall": case "falling": return FALLING;
            case "crawl": case "crawling": return "Crawling";
            case "lowcrawl": return "LowCrawl";
            case "bentwalking": case "bentwalk": return "BentWalking";
            case "transition": case "transitional": case "chuyển": case "dangchuyen":
            case "đangchuyển": case "đangnhậndiện": case "dangnhandien": return TRANSITION;
            default: return "";
        }
    }

    /** Transition remains a display state, but is not a selectable data-collection activity. */
    public static boolean isCollectable(String label) {
        String normalized = normalize(label);
        return !normalized.isEmpty() && !TRANSITION.equals(normalized);
    }
}
