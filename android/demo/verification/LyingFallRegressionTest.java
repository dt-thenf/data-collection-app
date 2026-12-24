package com.ssalab.logger.data;

/** End-to-end decoder/filter/alert checks for confirmed Lying from the device. */
public final class LyingFallRegressionTest {
    static int checks;
    static void ok(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
    static final class Motor implements FallAlertController.Motor {
        int starts, stops;
        public void startRepeating() { starts++; }
        public void cancel() { stops++; }
    }
    public static void main(String[] args) {
        RecognitionStream s = new RecognitionStream();
        s.start();
        Motor motor = new Motor();
        FallAlertController alert = new FallAlertController(motor);
        RecognitionResult r = s.accept("PREDICT_STABLE:Falling,91", 0);
        alert.update(true, true, r.label);
        ok(alert.isRinging() && motor.starts == 1, "confirmed fall still alerts");
        r = s.accept("PREDICT_STABLE:Lying,97", 300);
        ok("Lying".equals(r.label), "confirmed Lying must not be relabeled Falling by app hold");
        ok("Lying".equals(r.rawLabel) && r.confidencePercent == 97,
                "display confidence belongs to the confirmed Lying label");
        alert.update(true, true, r.label);
        ok(!alert.isRinging() && motor.stops == 1, "new confirmed posture clears fall vibration");
        for (long t = 600; t <= 6000; t += 300) {
            r = s.accept("PREDICT_STABLE:Lying,96", t);
            ok(r != null && "Lying".equals(r.label), "prolonged Lying never becomes Falling");
        }
        for (String before : new String[]{"Walking","Running","Jumping","Climbing","Sitting","Standing"}) {
            s.start();
            s.accept("PREDICT_STABLE:" + before + ",96", 0);
            ok("Lying".equals(s.accept("PREDICT_STABLE:Lying,95", 300).label),
                    before + " to Lying does not create a fall");
        }
        s.start();
        s.accept("PREDICT_STABLE:Falling,94", 0);
        ok("Standing".equals(s.accept("PREDICT_STABLE:Standing,96", 300).label),
                "all confirmed postures override a phone-side hold");
        ok(s.accept("PREDICT:Falling,99", 400) == null,
                "lower-priority raw result cannot override fresh confirmed posture");
        ok(s.accept("ACTION:Falling", 500) == null,
                "legacy metadata cannot override fresh confirmed posture");
        s.stop();
        ok(s.accept("PREDICT_STABLE:Falling,99", 600) == null, "stopped stream rejects late fall");
        s.start();
        ok("Lying".equals(s.accept("PREDICT_STABLE:Lying,98", 700).label), "new session starts cleanly");
        s.start();
        r = s.accept("PREDICT_STABLE:Falling,-1", 0);
        ok(!"Falling".equals(r.label), "hold-only frame cannot create a new fall event");
        System.out.println("Lying/fall regression checks passed: " + checks);
    }
}
