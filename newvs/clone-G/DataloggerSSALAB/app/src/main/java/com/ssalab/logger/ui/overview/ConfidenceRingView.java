package com.ssalab.logger.ui.overview;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;
import androidx.core.content.ContextCompat;
import com.ssalab.logger.R;
import com.ssalab.logger.ui.AppText;

/* JADX INFO: loaded from: classes12.dex */
public final class ConfidenceRingView extends View {
    private final RectF bounds;
    private float confidence;
    private final Paint paint;

    public ConfidenceRingView(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        this.paint = new Paint(1);
        this.bounds = new RectF();
        this.confidence = -1.0f;
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float f = getResources().getDisplayMetrics().density;
        float fMin = Math.min(getWidth(), getHeight());
        float width = getWidth() / 2.0f;
        float height = getHeight() / 2.0f;
        float f2 = (fMin / 2.0f) - (6.0f * f);
        this.bounds.set(width - f2, height - f2, width + f2, height + f2);
        this.paint.setStyle(Paint.Style.STROKE);
        this.paint.setStrokeWidth(5.0f * f);
        this.paint.setStrokeCap(Paint.Cap.ROUND);
        this.paint.setColor(ContextCompat.getColor(getContext(), R.color.divider));
        canvas.drawArc(this.bounds, 135.0f, 270.0f, false, this.paint);
        if (this.confidence >= 0.0f) {
            this.paint.setColor(ContextCompat.getColor(getContext(), R.color.primary));
            canvas.drawArc(this.bounds, 135.0f, (this.confidence * 270.0f) / 100.0f, false, this.paint);
        }
        this.paint.setStyle(Paint.Style.FILL);
        this.paint.setTextAlign(Paint.Align.CENTER);
        this.paint.setTypeface(Typeface.create("sans-serif-medium", 0));
        this.paint.setTextSize(Math.min(25.0f * f, 0.28f * fMin));
        this.paint.setColor(ContextCompat.getColor(getContext(), R.color.text_primary));
        canvas.drawText(this.confidence < 0.0f ? "—" : Math.round(this.confidence) + "%", width, height - ((this.paint.ascent() + this.paint.descent()) / 2.0f), this.paint);
    }

    public void setConfidence(float f) {
        this.confidence = (Float.isNaN(f) || Float.isInfinite(f)) ? -1.0f : Math.min(100.0f, f);
        setContentDescription(this.confidence < 0.0f ? AppText.t("Chưa có độ tin cậy") : AppText.t("Độ tin cậy ") + Math.round(this.confidence) + AppText.t(" phần trăm"));
        invalidate();
    }
}
