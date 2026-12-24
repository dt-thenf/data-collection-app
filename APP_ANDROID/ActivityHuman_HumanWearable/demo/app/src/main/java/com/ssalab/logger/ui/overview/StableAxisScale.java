package com.ssalab.logger.ui.overview;

/** Change the axis, never the samples: grow immediately, shrink only after a sustained quiet period. */
public final class StableAxisScale {
    private double limit;
    private float quietSince = -1;
    public void reset() { limit = 0; quietSince = -1; }
    public double fit(double peak, float timeSeconds) {
        double target = nice(peak > 0.000001 ? peak * 1.12 : 1);
        if (limit == 0 || target > limit) {
            limit = target;
            quietSince = -1;
        } else if (target < limit * .45) {
            if (quietSince < 0 || timeSeconds < quietSince) quietSince = timeSeconds;
            if (timeSeconds - quietSince >= 2) { limit = target; quietSince = -1; }
        } else quietSince = -1;
        return limit;
    }
    private static double nice(double value) {
        double power = Math.pow(10, Math.floor(Math.log10(value)));
        double unit = value / power;
        return (unit <= 1 ? 1 : unit <= 2 ? 2 : unit <= 5 ? 5 : 10) * power;
    }
}
