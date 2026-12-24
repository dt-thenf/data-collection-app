package com.ssalab.logger.data;

import android.content.Context;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public final class TrainingMetricsStore {

    private final Context context;

    public TrainingMetricsStore(Context context) {
        this.context = context.getApplicationContext();
    }

    public float getOverallAccuracyPercent() {
        try {
            JSONObject root = readJson();

            double value =
                    root.optDouble(
                            "test_accuracy_percent",
                            Double.NaN
                    );

            if (Double.isNaN(value)) {
                value = root.optDouble(
                        "test_accuracy",
                        Double.NaN
                );

                // Colab metadata cũ lưu accuracy 0..1.
                if (!Double.isNaN(value)
                        && value >= 0.0
                        && value <= 1.0) {
                    value *= 100.0;
                }
            }

            if (Double.isNaN(value)) return -1f;

            return (float) Math.max(
                    0.0,
                    Math.min(100.0, value)
            );

        } catch (Exception e) {
            return -1f;
        }
    }

    public float getClassRecallPercent(String label) {
        if (label == null || label.trim().isEmpty()) {
            return -1f;
        }

        try {
            JSONObject root = readJson();
            JSONObject perClass =
                    root.optJSONObject(
                            "per_class_recall_percent"
                    );

            if (perClass == null) {
                return getOverallAccuracyPercent();
            }

            if (!perClass.has(label)) {
                return getOverallAccuracyPercent();
            }

            double value =
                    perClass.optDouble(
                            label,
                            Double.NaN
                    );

            if (Double.isNaN(value)) {
                return getOverallAccuracyPercent();
            }

            return (float) Math.max(
                    0.0,
                    Math.min(100.0, value)
            );

        } catch (Exception e) {
            return getOverallAccuracyPercent();
        }
    }

    private JSONObject readJson() throws Exception {
        try (
                InputStream in =
                        context.getAssets().open(
                                "activity_training_metrics.json"
                        );
                ByteArrayOutputStream out =
                        new ByteArrayOutputStream()
        ) {
            byte[] buffer = new byte[4096];
            int n;

            while ((n = in.read(buffer)) > 0) {
                out.write(buffer, 0, n);
            }

            return new JSONObject(
                    out.toString(
                            StandardCharsets.UTF_8.name()
                    )
            );
        }
    }
}
