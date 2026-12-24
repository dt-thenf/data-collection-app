package com.ssalab.logger.ui.overview;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import com.ssalab.logger.ui.AppText;
import java.util.Locale;

/* JADX INFO: loaded from: classes12.dex */
public class RecognitionComparisonChartView extends View {
    private String action;
    private float liveConfidence;
    private final Paint paint;
    private final RectF rect;
    private final Paint textPaint;
    private float trainingAccuracy;

    public RecognitionComparisonChartView(Context context) {
        super(context);
        this.paint = new Paint(1);
        this.textPaint = new Paint(1);
        this.rect = new RectF();
        this.action = AppText.t("Chưa nhận diện");
        this.liveConfidence = -1.0f;
        this.trainingAccuracy = -1.0f;
        init();
    }

    public RecognitionComparisonChartView(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        this.paint = new Paint(1);
        this.textPaint = new Paint(1);
        this.rect = new RectF();
        this.action = AppText.t("Chưa nhận diện");
        this.liveConfidence = -1.0f;
        this.trainingAccuracy = -1.0f;
        init();
    }

    public RecognitionComparisonChartView(Context context, AttributeSet attributeSet, int i) {
        super(context, attributeSet, i);
        this.paint = new Paint(1);
        this.textPaint = new Paint(1);
        this.rect = new RectF();
        this.action = AppText.t("Chưa nhận diện");
        this.liveConfidence = -1.0f;
        this.trainingAccuracy = -1.0f;
        init();
    }

    private float dp(float f) {
        return getResources().getDisplayMetrics().density * f;
    }

    private void drawBar(Canvas canvas, float f, float f2, float f3, float f4, float f5, int i, String str) {
        float fMax = f4 - (((f3 < 0.0f ? 0.0f : Math.max(0.0f, Math.min(100.0f, f3))) / 100.0f) * (f4 - f5));
        this.rect.set(f, fMax, f + f2, f4);
        this.paint.setStyle(Paint.Style.FILL);
        this.paint.setColor(i);
        canvas.drawRoundRect(this.rect, dp(7.0f), dp(7.0f), this.paint);
        this.textPaint.setTextSize(sp(10.0f));
        canvas.drawText(str, ((f2 / 2.0f) + f) - (this.textPaint.measureText(str) / 2.0f), dp(18.0f) + f4, this.textPaint);
        String str2 = f3 < 0.0f ? "—" : String.format(Locale.getDefault(), "%.1f%%", Float.valueOf(f3));
        canvas.drawText(str2, ((f2 / 2.0f) + f) - (this.textPaint.measureText(str2) / 2.0f), Math.max(f5 + dp(12.0f), fMax - dp(6.0f)), this.textPaint);
    }

    private void init() {
        setMinimumHeight(Math.round(dp(220.0f)));
        this.textPaint.setTextSize(sp(11.0f));
    }

    private float sp(float f) {
        return getResources().getDisplayMetrics().scaledDensity * f;
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        boolean z = (getResources().getConfiguration().uiMode & 48) == 32;
        int iRgb = z ? Color.rgb(230, 230, 235) : Color.rgb(50, 50, 55);
        int iRgb2 = z ? Color.rgb(70, 70, 78) : Color.rgb(220, 220, 225);
        this.textPaint.setColor(iRgb);
        float fDp = dp(54.0f);
        float width = getWidth() - dp(18.0f);
        float fDp2 = dp(30.0f);
        float height = getHeight() - dp(48.0f);
        if (width > fDp && height > fDp2) {
            this.paint.setStrokeWidth(dp(1.0f));
            this.paint.setColor(iRgb2);
            int i = 0;
            while (i <= 4) {
                float f = i * 25.0f;
                float f2 = height - ((f / 100.0f) * (height - fDp2));
                canvas.drawLine(fDp, f2, width, f2, this.paint);
                canvas.drawText(String.format(Locale.getDefault(), "%.0f%%", Float.valueOf(f)), dp(6.0f), dp(4.0f) + f2, this.textPaint);
                i++;
                width = width;
            }
            float f3 = width;
            float f4 = f3 - fDp;
            float f5 = 0.24f * f4;
            float f6 = f4 * 0.15f;
            float f7 = (fDp + f3) / 2.0f;
            drawBar(canvas, (f7 - (f6 / 2.0f)) - f5, f5, this.liveConfidence, height, fDp2, Color.rgb(255, 140, 0), AppText.t("Nhận diện"));
            drawBar(canvas, f7 + (f6 / 2.0f), f5, this.trainingAccuracy, height, fDp2, Color.rgb(45, 90, 190), "Training");
            this.textPaint.setTextSize(sp(12.0f));
            this.textPaint.setColor(iRgb);
            canvas.drawText(AppText.t("Hành động: ") + this.action, fDp, dp(18.0f), this.textPaint);
            if (this.liveConfidence < 0.0f) {
                this.textPaint.setTextSize(sp(10.0f));
                canvas.drawText(AppText.t("Chưa nhận confidence từ ESP32"), fDp, getHeight() - dp(8.0f), this.textPaint);
            } else if (this.trainingAccuracy < 0.0f) {
                this.textPaint.setTextSize(sp(10.0f));
                canvas.drawText(AppText.t("Chưa có metrics training trong app"), fDp, getHeight() - dp(8.0f), this.textPaint);
            }
        }
    }

    public void setValues(String str, float f, float f2) {
        this.action = (str == null || str.trim().isEmpty()) ? AppText.t("Chưa nhận diện") : str.trim();
        this.liveConfidence = f;
        this.trainingAccuracy = f2;
        invalidate();
    }
}
