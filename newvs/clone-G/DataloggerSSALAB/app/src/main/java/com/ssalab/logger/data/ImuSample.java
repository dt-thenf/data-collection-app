package com.ssalab.logger.data;

/* JADX INFO: loaded from: classes8.dex */
public final class ImuSample {
    public final float ax;
    public final float ay;
    public final float az;
    public final double deviceTimeMs;
    public final float gx;
    public final float gy;
    public final float gz;
    public final String label;
    public final String message;

    private ImuSample(String str, String str2, double[] dArr, int i) {
        this.label = str;
        this.message = str2;
        this.deviceTimeMs = i == 1 ? dArr[0] : Double.NaN;
        this.ax = (float) dArr[i];
        this.ay = (float) dArr[i + 1];
        this.az = (float) dArr[i + 2];
        this.gx = (float) dArr[i + 3];
        this.gy = (float) dArr[i + 4];
        this.gz = (float) dArr[i + 5];
    }

    public static ImuSample parse(String str) {
        if (str == null || str.isEmpty()) {
            return null;
        }
        int i = 0;
        int iIndexOf = str.indexOf(58);
        String strNormalize = "";
        if (iIndexOf >= 0) {
            String strTrim = str.substring(0, iIndexOf).trim();
            strNormalize = ActivityStateFilter.normalize(strTrim);
            if (strNormalize.isEmpty() && !"IMU".equalsIgnoreCase(strTrim) && !"DATA".equalsIgnoreCase(strTrim)) {
                return null;
            }
            i = iIndexOf + 1;
        }
        double[] dArr = new double[7];
        int i2 = 0;
        while (i <= str.length()) {
            try {
                if (i2 == 7) {
                    return null;
                }
                int iIndexOf2 = str.indexOf(44, i);
                double d = Double.parseDouble(str.substring(i, iIndexOf2 < 0 ? str.length() : iIndexOf2).trim());
                if (Double.isNaN(d) || Double.isInfinite(d)) {
                    return null;
                }
                int i3 = i2 + 1;
                try {
                    dArr[i2] = d;
                    if (iIndexOf2 < 0) {
                        i2 = i3;
                        break;
                    }
                    i = iIndexOf2 + 1;
                    i2 = i3;
                } catch (NumberFormatException e) {
                    return null;
                }
            } catch (NumberFormatException e2) {
            }
        }
        if (i2 != 6 && i2 != 7) {
            return null;
        }
        int i4 = i2 == 7 ? 1 : 0;
        if (i4 == 1 && dArr[0] < 0.0d) {
            return null;
        }
        for (int i5 = i4; i5 < i2; i5++) {
            if (Math.abs(dArr[i5]) > 3.4028234663852886E38d) {
                return null;
            }
        }
        return new ImuSample(strNormalize, str, dArr, i4);
    }
}
