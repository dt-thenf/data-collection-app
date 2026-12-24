package com.ssalab.logger.data;

import java.util.List;

/* JADX INFO: loaded from: classes8.dex */
public final class ImuTimeline {
    private long originMs;
    private long previousArrivalMs = -1;
    private double lastMappedMs = -1.0d;
    private double lastDeviceMs = Double.NaN;
    private double deviceOffsetMs = Double.NaN;
    private double estimatedPeriodMs = 10.0d;

    private static double clamp(double d, double d2, double d3) {
        return Math.max(d2, Math.min(d3, d));
    }

    public float[] map(List<ImuSample> list, long j) {
        List<ImuSample> list2 = list;
        int size = list2.size();
        float[] fArr = new float[size];
        if (size == 0) {
            return fArr;
        }
        double dMax = Math.max(this.originMs, j);
        double d2 = list2.get(0).deviceTimeMs;
        double d3 = list2.get(size - 1).deviceTimeMs;
        boolean z = !Double.isNaN(d2);
        for (int i2 = 1; i2 < size && z; i2++) {
            double cur = list2.get(i2).deviceTimeMs;
            z = !Double.isNaN(cur) && cur > list2.get(i2 - 1).deviceTimeMs;
        }
        double d4 = d2;
        boolean z3 = (!Double.isNaN(d3) && d3 - d4 <= 10000.0d) & z;
        double d5 = 1000.0d;
        if (z3) {
            if (Double.isNaN(this.deviceOffsetMs) || d4 <= this.lastDeviceMs || Math.abs((this.deviceOffsetMs + d3) - dMax) > 1000.0d) {
                this.deviceOffsetMs = dMax - d3;
            }
            if (this.deviceOffsetMs + d3 > dMax) {
                this.deviceOffsetMs = dMax - d3;
            }
            int i4 = 0;
            while (i4 < size) {
                double d6 = d5;
                double dMax2 = Math.max(this.lastMappedMs, Math.min(dMax, Math.max(this.originMs, list2.get(i4).deviceTimeMs + this.deviceOffsetMs)));
                fArr[i4] = (float) ((dMax2 - this.originMs) / d6);
                this.lastMappedMs = dMax2;
                i4++;
                list2 = list;
                z3 = z3;
                d5 = d6;
            }
            if (size > 1) {
                this.estimatedPeriodMs = clamp((d3 - d4) / ((double) (size - 1)), 1.0d, 100.0d);
            }
            this.lastDeviceMs = d3;
        } else {
            long j2 = this.previousArrivalMs < 0 ? 0L : j - this.previousArrivalMs;
            if (j2 > 0 && j2 <= 250) {
                this.estimatedPeriodMs += (clamp(j2 / ((double) size), 1.0d, 100.0d) - this.estimatedPeriodMs) * 0.25d;
            }
            double dMax3 = Math.max(Math.max(this.originMs, dMax - (this.estimatedPeriodMs * ((double) (size - 1)))), this.lastMappedMs);
            double dMax4 = size > 1 ? Math.max(0.0d, dMax - dMax3) / ((double) (size - 1)) : 0.0d;
            int i5 = 0;
            while (i5 < size) {
                double d7 = d3;
                double dMax5 = Math.max(this.lastMappedMs, size == 1 ? dMax : (((double) i5) * dMax4) + dMax3);
                fArr[i5] = (float) ((dMax5 - this.originMs) / 1000.0d);
                this.lastMappedMs = dMax5;
                i5++;
                d3 = d7;
            }
            this.deviceOffsetMs = Double.NaN;
            this.lastDeviceMs = Double.NaN;
        }
        this.previousArrivalMs = j;
        return fArr;
    }

    public void reset(long j, double d) {
        this.originMs = j;
        this.lastMappedMs = d < 0.0d ? -1.0d : this.originMs + (1000.0d * d);
        this.previousArrivalMs = -1L;
        this.deviceOffsetMs = Double.NaN;
        this.lastDeviceMs = Double.NaN;
        this.estimatedPeriodMs = 10.0d;
    }
}
