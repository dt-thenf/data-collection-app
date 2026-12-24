package com.ssalab.logger.ui.overview;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import androidx.core.content.ContextCompat;
import com.ssalab.logger.R;

/** Displays the actual model confidence. An empty ring means no result yet. */
public final class ConfidenceRingView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds = new RectF();
    private float confidence = -1;
    public ConfidenceRingView(Context context, AttributeSet attrs) { super(context, attrs); }
    public void setConfidence(float value) {
        confidence = Float.isNaN(value) || Float.isInfinite(value) ? -1 : Math.min(100, value);
        setContentDescription(confidence < 0 ? com.ssalab.logger.ui.AppText.t("Chưa có độ tin cậy") : com.ssalab.logger.ui.AppText.t("Độ tin cậy ") + Math.round(confidence) + com.ssalab.logger.ui.AppText.t(" phần trăm"));
        invalidate();
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        float side = Math.min(getWidth(), getHeight());
        float cx=getWidth()/2f, cy=getHeight()/2f, radius=side/2f-6*density;
        bounds.set(cx-radius,cy-radius,cx+radius,cy+radius);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(5*density);paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(ContextCompat.getColor(getContext(), R.color.divider));canvas.drawArc(bounds,135,270,false,paint);
        if(confidence>=0) {
            paint.setColor(ContextCompat.getColor(getContext(), R.color.primary));canvas.drawArc(bounds,135,270*confidence/100,false,paint);
        }
        paint.setStyle(Paint.Style.FILL);paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        paint.setTextSize(Math.min(25*density, side*0.28f));paint.setColor(ContextCompat.getColor(getContext(), R.color.text_primary));
        String value=confidence<0 ? "—" : Math.round(confidence)+"%";
        canvas.drawText(value,cx,cy-(paint.ascent()+paint.descent())/2,paint);
    }
}
