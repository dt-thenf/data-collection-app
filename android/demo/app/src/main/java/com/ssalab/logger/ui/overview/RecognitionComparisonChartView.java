package com.ssalab.logger.ui.overview;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.Locale;

public class RecognitionComparisonChartView extends View {

    private final Paint paint =
            new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint textPaint =
            new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF rect =
            new RectF();

    private String action = com.ssalab.logger.ui.AppText.t("Chưa nhận diện");
    private float liveConfidence = -1f;
    private float trainingAccuracy = -1f;

    public RecognitionComparisonChartView(Context context) {
        super(context);
        init();
    }

    public RecognitionComparisonChartView(
            Context context,
            @Nullable AttributeSet attrs
    ) {
        super(context, attrs);
        init();
    }

    public RecognitionComparisonChartView(
            Context context,
            @Nullable AttributeSet attrs,
            int defStyleAttr
    ) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setMinimumHeight(Math.round(dp(220)));
        textPaint.setTextSize(sp(11));
    }

    public void setValues(
            String action,
            float liveConfidence,
            float trainingAccuracy
    ) {
        this.action =
                action == null || action.trim().isEmpty()
                        ? com.ssalab.logger.ui.AppText.t("Chưa nhận diện")
                        : action.trim();

        this.liveConfidence = liveConfidence;
        this.trainingAccuracy = trainingAccuracy;

        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        boolean dark =
                (getResources()
                        .getConfiguration()
                        .uiMode
                        & Configuration.UI_MODE_NIGHT_MASK)
                        == Configuration.UI_MODE_NIGHT_YES;

        int textColor =
                dark
                        ? Color.rgb(230, 230, 235)
                        : Color.rgb(50, 50, 55);

        int gridColor =
                dark
                        ? Color.rgb(70, 70, 78)
                        : Color.rgb(220, 220, 225);

        textPaint.setColor(textColor);

        float left = dp(54);
        float right = getWidth() - dp(18);
        float top = dp(30);
        float bottom = getHeight() - dp(48);

        if (right <= left || bottom <= top) return;

        // Grid 0..100%
        paint.setStrokeWidth(dp(1));
        paint.setColor(gridColor);

        for (int i = 0; i <= 4; i++) {
            float value = i * 25f;

            float y =
                    bottom
                            - (value / 100f)
                            * (bottom - top);

            canvas.drawLine(
                    left,
                    y,
                    right,
                    y,
                    paint
            );

            String label =
                    String.format(
                            Locale.getDefault(),
                            "%.0f%%",
                            value
                    );

            canvas.drawText(
                    label,
                    dp(6),
                    y + dp(4),
                    textPaint
            );
        }

        float totalWidth = right - left;
        float barWidth = totalWidth * 0.24f;
        float gap = totalWidth * 0.15f;

        float center = (left + right) / 2f;

        float liveLeft =
                center - gap / 2f - barWidth;

        float trainingLeft =
                center + gap / 2f;

        drawBar(
                canvas,
                liveLeft,
                barWidth,
                liveConfidence,
                bottom,
                top,
                Color.rgb(255, 140, 0),
                com.ssalab.logger.ui.AppText.t("Nhận diện")
        );

        drawBar(
                canvas,
                trainingLeft,
                barWidth,
                trainingAccuracy,
                bottom,
                top,
                Color.rgb(45, 90, 190),
                "Training"
        );

        textPaint.setTextSize(sp(12));
        textPaint.setColor(textColor);

        String title =
                com.ssalab.logger.ui.AppText.t("Hành động: ") + action;

        canvas.drawText(
                title,
                left,
                dp(18),
                textPaint
        );

        if (liveConfidence < 0f) {
            textPaint.setTextSize(sp(10));
            canvas.drawText(
                    com.ssalab.logger.ui.AppText.t("Chưa nhận confidence từ ESP32"),
                    left,
                    getHeight() - dp(8),
                    textPaint
            );
        } else if (trainingAccuracy < 0f) {
            textPaint.setTextSize(sp(10));
            canvas.drawText(
                    com.ssalab.logger.ui.AppText.t("Chưa có metrics training trong app"),
                    left,
                    getHeight() - dp(8),
                    textPaint
            );
        }
    }

    private void drawBar(
            Canvas canvas,
            float left,
            float width,
            float value,
            float bottom,
            float top,
            int color,
            String label
    ) {
        float v =
                value < 0f
                        ? 0f
                        : Math.max(
                                0f,
                                Math.min(100f, value)
                        );

        float y =
                bottom
                        - (v / 100f)
                        * (bottom - top);

        rect.set(
                left,
                y,
                left + width,
                bottom
        );

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);

        canvas.drawRoundRect(
                rect,
                dp(7),
                dp(7),
                paint
        );

        textPaint.setTextSize(sp(10));

        float labelWidth =
                textPaint.measureText(label);

        canvas.drawText(
                label,
                left + width / 2f - labelWidth / 2f,
                bottom + dp(18),
                textPaint
        );

        String valueText =
                value < 0f
                        ? "—"
                        : String.format(
                                Locale.getDefault(),
                                "%.1f%%",
                                value
                        );

        float valueWidth =
                textPaint.measureText(valueText);

        canvas.drawText(
                valueText,
                left + width / 2f - valueWidth / 2f,
                Math.max(top + dp(12), y - dp(6)),
                textPaint
        );
    }

    private float dp(float value) {
        return value
                * getResources()
                .getDisplayMetrics()
                .density;
    }

    private float sp(float value) {
        return value
                * getResources()
                .getDisplayMetrics()
                .scaledDensity;
    }
}
