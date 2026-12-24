package com.ssalab.logger.ui.overview;

/** Advance the viewport with a monotonic display clock, independently of BLE arrival cadence. */
public final class LiveChartClock {
    private long originMs = Long.MIN_VALUE;
    private boolean running;
    private float frozenSeconds;

    public void update(long sessionStartMs, long elapsedMs, boolean active, long nowMs) {
        if (originMs != sessionStartMs) {
            originMs = sessionStartMs;
            frozenSeconds = Math.max(0, elapsedMs) / 1000f;
        } else if (running && !active) {
            frozenSeconds = Math.max(frozenSeconds, Math.max(0, nowMs-originMs) / 1000f);
        } else if (!running && !active) {
            frozenSeconds = Math.max(frozenSeconds, Math.max(0, elapsedMs) / 1000f);
        }
        running = active;
    }

    public float endSeconds(long nowMs, float latestSampleSeconds) {
        float elapsed = running ? Math.max(0, nowMs-originMs) / 1000f : frozenSeconds;
        return Math.max(0, Math.max(latestSampleSeconds, elapsed));
    }
}
