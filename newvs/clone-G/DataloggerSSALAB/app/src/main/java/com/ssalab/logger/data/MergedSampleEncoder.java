package com.ssalab.logger.data;

/* JADX INFO: loaded from: classes8.dex */
public final class MergedSampleEncoder {
    private String label;
    private long origin;
    private long resumeAt;
    private int segment;

    public void begin(String str, long j) {
        this.label = str;
        this.resumeAt = j;
        this.origin = j;
        this.segment = 1;
    }

    public String encode(ImuSample imuSample, long j) {
        if (this.label == null || j < this.resumeAt) {
            return "";
        }
        return Math.max(0L, j - this.origin) + "," + imuSample.ax + "," + imuSample.ay + "," + imuSample.az + "," + imuSample.gx + "," + imuSample.gy + "," + imuSample.gz + "," + this.label + "," + this.segment + "," + (Double.isNaN(imuSample.deviceTimeMs) ? "" : Double.toString(imuSample.deviceTimeMs)) + "\n";
    }

    public void switchTo(String str, long j) {
        if (str.equals(this.label)) {
            return;
        }
        this.label = str;
        this.segment++;
        this.resumeAt = 1000 + j;
    }
}
