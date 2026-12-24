package com.ssalab.logger.ui.overview;

/* JADX INFO: loaded from: classes12.dex */
public final class LiveChartClock {
    private float frozenSeconds;
    private long originMs = Long.MIN_VALUE;
    private boolean running;

    public float endSeconds(long j, float f) {
        return Math.max(0.0f, Math.max(f, this.running ? Math.max(0L, j - this.originMs) / 1000.0f : this.frozenSeconds));
    }

    public void update(long j, long j2, boolean z, long j3) {
        if (this.originMs != j) {
            this.originMs = j;
            this.frozenSeconds = Math.max(0L, j2) / 1000.0f;
        } else if (this.running && !z) {
            this.frozenSeconds = Math.max(this.frozenSeconds, Math.max(0L, j3 - this.originMs) / 1000.0f);
        } else if (!this.running && !z) {
            this.frozenSeconds = Math.max(this.frozenSeconds, Math.max(0L, j2) / 1000.0f);
        }
        this.running = z;
    }
}
