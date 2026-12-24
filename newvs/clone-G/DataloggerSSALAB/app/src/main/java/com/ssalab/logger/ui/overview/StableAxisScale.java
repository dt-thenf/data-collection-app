package com.ssalab.logger.ui.overview;

/* JADX INFO: loaded from: classes12.dex */
public final class StableAxisScale {
    private double limit;
    private float quietSince = -1.0f;

    private static double nice(double d) {
        int i;
        double dPow = Math.pow(10.0d, Math.floor(Math.log10(d)));
        double d2 = d / dPow;
        if (d2 <= 1.0d) {
            i = 1;
        } else if (d2 <= 2.0d) {
            i = 2;
        } else {
            i = d2 <= 5.0d ? 5 : 10;
        }
        return ((double) i) * dPow;
    }

    public double fit(double d, float f) {
        double dNice = nice(d > 1.0E-6d ? 1.12d * d : 1.0d);
        if (this.limit == 0.0d || dNice > this.limit) {
            this.limit = dNice;
            this.quietSince = -1.0f;
        } else if (dNice < this.limit * 0.45d) {
            if (this.quietSince < 0.0f || f < this.quietSince) {
                this.quietSince = f;
            }
            if (f - this.quietSince >= 2.0f) {
                this.limit = dNice;
                this.quietSince = -1.0f;
            }
        } else {
            this.quietSince = -1.0f;
        }
        return this.limit;
    }

    public void reset() {
        this.limit = 0.0d;
        this.quietSince = -1.0f;
    }
}
