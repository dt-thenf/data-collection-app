package com.ssalab.logger.ui.overview;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.TouchDelegate;
import android.view.View;
import androidx.core.content.ContextCompat;
import com.ssalab.logger.R;

/* JADX INFO: loaded from: classes12.dex */
public class HistoryTimelineIndicator extends View {
    private boolean dragging;
    private final Paint paint;
    private AutoScrollHistoryView scrollView;
    private final RectF shape;

    public HistoryTimelineIndicator(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        this.paint = new Paint(1);
        this.shape = new RectF();
        setClickable(true);
    }

    private int contentWidth() {
        if (this.scrollView == null || this.scrollView.getChildCount() == 0) {
            return 0;
        }
        return this.scrollView.getChildAt(0).getWidth();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onSizeChanged$0() {
        if (!(getParent() instanceof View) || getWidth() == 0) {
            return;
        }
        View view = (View) getParent();
        Rect rect = new Rect();
        getHitRect(rect);
        int iMax = Math.max(0, Math.round(getResources().getDisplayMetrics().density * 48.0f) - rect.height());
        rect.top -= iMax / 2;
        rect.bottom += iMax - (iMax / 2);
        view.setTouchDelegate(new TouchDelegate(rect, this));
    }

    private void moveTo(float f) {
        int iMax = Math.max(0, contentWidth() - this.scrollView.getWidth());
        float width = getWidth() - thumbWidth();
        if (iMax > 0 && width > 0.0f) {
            this.scrollView.scrollTo(Math.round(iMax * Math.max(0.0f, Math.min(1.0f, (f - (thumbWidth() / 2.0f)) / width))), 0);
        }
        invalidate();
    }

    private float thumbWidth() {
        int iContentWidth = contentWidth();
        return (iContentWidth <= 0 || this.scrollView == null) ? getWidth() : Math.min(getWidth(), Math.max(getResources().getDisplayMetrics().density * 36.0f, getWidth() * Math.min(1.0f, this.scrollView.getWidth() / iContentWidth)));
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float width = getWidth();
        if (width <= 0.0f) {
            return;
        }
        float height = getHeight() / 2.0f;
        float f = getResources().getDisplayMetrics().density;
        this.paint.setColor(ContextCompat.getColor(getContext(), R.color.glass_stroke));
        this.shape.set(0.0f, height - f, width, height + f);
        canvas.drawRoundRect(this.shape, f, f, this.paint);
        int iMax = this.scrollView != null ? Math.max(0, contentWidth() - this.scrollView.getWidth()) : 0;
        float fThumbWidth = thumbWidth();
        float fMax = Math.max(0.0f, Math.min(width - fThumbWidth, iMax == 0 ? 0.0f : ((width - fThumbWidth) * this.scrollView.getScrollX()) / iMax));
        this.paint.setColor(ContextCompat.getColor(getContext(), R.color.primary));
        this.shape.set(fMax, height - (f * 1.5f), fMax + fThumbWidth, (1.5f * f) + height);
        canvas.drawRoundRect(this.shape, f * 2.0f, 2.0f * f, this.paint);
    }

    @Override // android.view.View
    protected void onSizeChanged(int i, int i2, int i3, int i4) {
        super.onSizeChanged(i, i2, i3, i4);
        post(new Runnable() { // from class: com.ssalab.logger.ui.overview.HistoryTimelineIndicator$$ExternalSyntheticLambda0
            @Override // java.lang.Runnable
            public final void run() {
                HistoryTimelineIndicator.this.lambda$onSizeChanged$0();
            }
        });
    }

    @Override // android.view.View
    public boolean onTouchEvent(MotionEvent motionEvent) {
        if (this.scrollView == null) {
            return false;
        }
        switch (motionEvent.getActionMasked()) {
            case 0:
                this.dragging = true;
                this.scrollView.pauseForManualScroll();
                getParent().requestDisallowInterceptTouchEvent(true);
                moveTo(motionEvent.getX());
                return true;
            case 1:
                if (this.dragging) {
                    moveTo(motionEvent.getX());
                    performClick();
                }
                break;
            case 2:
                if (this.dragging) {
                    moveTo(motionEvent.getX());
                }
                return true;
            case 3:
                break;
            default:
                return super.onTouchEvent(motionEvent);
        }
        this.dragging = false;
        this.scrollView.resumeAfterManualScroll();
        return true;
    }

    @Override // android.view.View
    public boolean performClick() {
        super.performClick();
        return true;
    }

    public void setScrollView(AutoScrollHistoryView autoScrollHistoryView) {
        this.scrollView = autoScrollHistoryView;
        autoScrollHistoryView.setIndicator(this);
        invalidate();
    }
}
