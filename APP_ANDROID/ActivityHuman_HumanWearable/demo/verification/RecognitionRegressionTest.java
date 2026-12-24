package com.ssalab.logger.data;

/** Plain-Java checks for the current transition gate and BLE label decoding. */
public final class RecognitionRegressionTest {
    private static int checks;
    private static void expect(boolean pass, String why) {
        checks++;
        if (!pass) throw new AssertionError(why);
    }
    private static RecognitionResult update(ActivityStateFilter f, String value, long t) {
        return f.update(value, 95, t);
    }
    private static void stable(ActivityStateFilter f, String value, long start) {
        RecognitionResult r = update(f, value, start);
        expect("Transition".equals(r.label), "first candidate stays in transition");
        r = update(f, value, start + 350);
        expect("Transition".equals(r.label), "candidate still settles");
        r = update(f, value, start + 700);
        expect(value.equals(r.label), "candidate confirmed after the longer settling window");
    }
    public static void main(String[] args) {
        ActivityStateFilter f = new ActivityStateFilter();
        for (String value : new String[]{"Walking", "Standing", "Lying", "Sitting", "Running",
                "BentWalking", "LowCrawl", "Crawling", "Falling", "Jumping", "Climbing"})
            expect(ActivityStateFilter.isCollectable(value), "collectable: " + value);
        expect(!ActivityStateFilter.isCollectable("Transition"), "Transition stays display-only");
        stable(f, "Standing", 0);
        update(f, "Walking", 800); update(f, "Sitting", 900);
        expect("Transition".equals(update(f, "Sitting", 1250).label), "intermediate state is not flashed");
        expect("Sitting".equals(update(f, "Sitting", 1600).label), "new state eventually appears");

        RecognitionStream stream = new RecognitionStream();
        expect(stream.accept("PREDICT:Walking,95", 0) == null, "inactive stream rejects packets");
        stream.start();
        expect("Transition".equals(stream.accept("PREDICT:Walking,95", 0).label), "model candidate enters transition");
        stream.accept("PREDICT:Walking,95", 350);
        expect("Walking".equals(stream.accept("PREDICT:Walking,95", 700).label), "model state settles");
        expect("Transition".equals(stream.accept("PREDICT:Running,95", 800).label), "new model state starts transition");
        stream.accept("PREDICT:Running,95", 1150);
        expect("Running".equals(stream.accept("PREDICT:Running,95", 1500).label), "new model state settles");
        expect(stream.accept("PREDICT:Unknown,99", 1600) == null, "unknown labels rejected");
        stream.stop();
        expect(stream.accept("PREDICT:Falling,99", 1800) == null, "stopped stream rejects late packets");

        ImuSample sample = ImuSample.parse("Jumping:1234,1,-2,3,4,5,6");
        expect(sample != null && sample.label.equals("Jumping") && sample.ax == 1 && sample.gz == 6,
                "timestamp and six axes decode");
        expect(ImuSample.parse("IMU:1,2,3,4,5,6") != null, "six-axis frame accepted");
        expect(ImuSample.parse("IMU:1,2,3,4,5") == null, "short frame rejected");
        System.out.println("Recognition regression checks passed: " + checks);
    }
}
