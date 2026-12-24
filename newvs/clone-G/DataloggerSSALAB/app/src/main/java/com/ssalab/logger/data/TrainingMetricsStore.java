package com.ssalab.logger.data;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

/* JADX INFO: loaded from: classes8.dex */
public final class TrainingMetricsStore {
    private final Context context;

    public TrainingMetricsStore(Context context) {
        this.context = context.getApplicationContext();
    }

    private JSONObject readJson() throws Exception {
        try (InputStream inputStreamOpen = this.context.getAssets().open("activity_training_metrics.json");
             ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream()) {
            byte[] bArr = new byte[4096];
            int i;
            while ((i = inputStreamOpen.read(bArr)) > 0) {
                byteArrayOutputStream.write(bArr, 0, i);
            }
            return new JSONObject(byteArrayOutputStream.toString(StandardCharsets.UTF_8.name()));
        }
    }

    public float getClassRecallPercent(String str) {
        if (str == null || str.trim().isEmpty()) {
            return -1.0f;
        }
        try {
            JSONObject jSONObjectOptJSONObject = readJson().optJSONObject("per_class_recall_percent");
            if (jSONObjectOptJSONObject != null && jSONObjectOptJSONObject.has(str)) {
                double dOptDouble = jSONObjectOptJSONObject.optDouble(str, Double.NaN);
                return Double.isNaN(dOptDouble) ? getOverallAccuracyPercent() : (float) Math.max(0.0d, Math.min(100.0d, dOptDouble));
            }
            return getOverallAccuracyPercent();
        } catch (Exception e) {
            return getOverallAccuracyPercent();
        }
    }

    public float getOverallAccuracyPercent() {
        try {
            JSONObject json = readJson();
            double dOptDouble = json.optDouble("test_accuracy_percent", Double.NaN);
            if (Double.isNaN(dOptDouble)) {
                dOptDouble = json.optDouble("test_accuracy", Double.NaN);
                if (!Double.isNaN(dOptDouble) && dOptDouble >= 0.0d && dOptDouble <= 1.0d) {
                    dOptDouble *= 100.0d;
                }
            }
            if (Double.isNaN(dOptDouble)) {
                return -1.0f;
            }
            return (float) Math.max(0.0d, Math.min(100.0d, dOptDouble));
        } catch (Exception e) {
            return -1.0f;
        }
    }
}
