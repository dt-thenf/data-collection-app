package com.ssalab.logger.ui.overview;

import com.ssalab.logger.data.ActivityStateFilter;
import com.ssalab.logger.data.ImuSample;
import com.ssalab.logger.data.RecognitionResult;
import com.ssalab.logger.ui.ActivityPresentation;
import com.ssalab.logger.ui.AppText;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/* JADX INFO: loaded from: classes12.dex */
public final class SensorPatternMatcher {
    private int count;
    private final Map<String, double[]> references = new HashMap();
    private final double[] sum = new double[6];
    private final double[] square = new double[6];
    private long since = -1;
    private long last = -1;
    private String label = "";
    private final Result result = new Result();

    public static final class Result {
        public boolean green;
        public String text = AppText.t("Chờ dữ liệu để so sánh");
        public boolean updated;
    }

    private void clearWindow() {
        Arrays.fill(this.sum, 0.0d);
        Arrays.fill(this.square, 0.0d);
        this.count = 0;
    }

    public Result accept(ImuSample imuSample, RecognitionResult recognitionResult, long j) {
        this.result.updated = false;
        if (!(ActivityStateFilter.isCollectable(recognitionResult.label) && recognitionResult.confidencePercent >= 80.0f && j >= recognitionResult.receivedAtMs && j - recognitionResult.receivedAtMs <= 1500)) {
            clearWindow();
            this.since = -1L;
            this.label = "";
            this.result.green = false;
            this.result.updated = true;
            this.result.text = AppText.t("Chờ nhãn mới có độ tin cậy ≥80% để so sánh cảm biến");
            return this.result;
        }
        if (!this.label.equals(recognitionResult.label) || this.since < 0 || (this.last >= 0 && j - this.last > 500)) {
            this.label = recognitionResult.label;
            this.since = j;
            clearWindow();
            this.result.green = false;
            this.result.updated = true;
            this.result.text = AppText.t("Đang lấy mẫu cảm biến · ") + ActivityPresentation.forLabel(this.label).title();
        }
        this.last = j;
        int i = 3;
        double[] dArr = {imuSample.ax, imuSample.ay, imuSample.az, imuSample.gx, imuSample.gy, imuSample.gz};
        for (int i2 = 0; i2 < 6; i2++) {
            double[] dArr2 = this.sum;
            dArr2[i2] = dArr2[i2] + dArr[i2];
            double[] dArr3 = this.square;
            dArr3[i2] = dArr3[i2] + (dArr[i2] * dArr[i2]);
        }
        this.count++;
        if (j - this.since < 1000 || this.count < 20) {
            return this.result;
        }
        int i3 = 12;
        double[] dArr4 = new double[12];
        for (int i4 = 0; i4 < 6; i4++) {
            dArr4[i4] = this.sum[i4] / ((double) this.count);
            dArr4[i4 + 6] = Math.sqrt(Math.max(0.0d, (this.square[i4] / ((double) this.count)) - (dArr4[i4] * dArr4[i4])));
        }
        double[] dArr5 = this.references.get(this.label);
        this.result.updated = true;
        if (dArr5 == null) {
            this.references.put(this.label, dArr4);
            this.result.green = false;
            this.result.text = AppText.t("Đã lấy mẫu ") + ActivityPresentation.forLabel(this.label).title() + AppText.t(" · chờ đoạn tiếp theo");
        } else {
            int i5 = 0;
            double dMin = 0.0d;
            int i6 = 0;
            while (i6 < i3) {
                int i7 = i6 % 6 < i ? i5 : i;
                double d = 0.0d;
                for (int i8 = i7; i8 < i7 + 3; i8++) {
                    d += (dArr5[i8] * dArr5[i8]) + (dArr5[i8 + 6] * dArr5[i8 + 6]);
                }
                dMin += Math.min(1.0d, Math.abs(dArr4[i6] - dArr5[i6]) / Math.max(Math.max(1.0E-4d, Math.sqrt(d) * 0.15d), Math.abs(dArr5[i6])));
                i6++;
                i3 = 12;
                i5 = 0;
                i = 3;
            }
            int iRound = (int) Math.round((1.0d - (dMin / 12.0d)) * 100.0d);
            this.result.green = iRound >= 80;
            this.result.text = AppText.t(this.result.green ? "Tương đồng" : "Khác mẫu") + " · " + ActivityPresentation.forLabel(this.label).title() + " · " + iRound + AppText.t("% (mẫu trong phiên)");
        }
        clearWindow();
        this.since = j;
        return this.result;
    }

    public void reset() {
        this.references.clear();
        this.label = "";
        this.last = -1L;
        this.since = -1L;
        clearWindow();
        this.result.green = false;
    }
}
