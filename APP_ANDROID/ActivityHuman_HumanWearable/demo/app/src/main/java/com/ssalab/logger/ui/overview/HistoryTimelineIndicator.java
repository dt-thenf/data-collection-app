package com.ssalab.logger.ui.overview;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.TouchDelegate;
import android.view.View;
import androidx.core.content.ContextCompat;
import com.ssalab.logger.R;

/** Two fine strokes: the full history track and the draggable visible window. */
public class HistoryTimelineIndicator extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF shape = new RectF();
    private AutoScrollHistoryView scrollView;
    private boolean dragging;

    public HistoryTimelineIndicator(Context context, AttributeSet attrs) {
        super(context, attrs);
        setClickable(true);
    }

    /** Keep a 48 dp drag target while drawing a 14 dp high timeline. */
    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        post(() -> {
            if (!(getParent() instanceof View) || getWidth() == 0) return;
            View parent = (View) getParent();
            Rect area = new Rect();
            getHitRect(area);
            int minimum = Math.round(48f * getResources().getDisplayMetrics().density);
            int extra = Math.max(0, minimum - area.height());
            area.top -= extra / 2;
            area.bottom += extra - extra / 2;
            parent.setTouchDelegate(new TouchDelegate(area, this));
        });
    }

    public void setScrollView(AutoScrollHistoryView view) {
        scrollView = view;
        view.setIndicator(this);
        invalidate();
    }

    private int contentWidth() {
        return scrollView == null || scrollView.getChildCount() == 0
                ? 0 : scrollView.getChildAt(0).getWidth();
    }

    private float thumbWidth() {
        int content = contentWidth();
        if (content <= 0 || scrollView == null) return getWidth();
        return Math.min(getWidth(), Math.max(36f * getResources().getDisplayMetrics().density,
                getWidth() * Math.min(1f, (float) scrollView.getWidth() / content)));
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float width = getWidth();
        if (width <= 0) return;
        float center = getHeight() / 2f;
        float density = getResources().getDisplayMetrics().density;
        paint.setColor(ContextCompat.getColor(getContext(), R.color.glass_stroke));
        shape.set(0, center-density, width, center+density);
        canvas.drawRoundRect(shape, density, density, paint);

        int range = scrollView == null ? 0 : Math.max(0, contentWidth() - scrollView.getWidth());
        float thumb = thumbWidth();
        float left = range == 0 ? 0 : (width-thumb) * scrollView.getScrollX() / range;
        left = Math.max(0, Math.min(width-thumb, left));
        paint.setColor(ContextCompat.getColor(getContext(), R.color.primary));
        shape.set(left, center-1.5f*density, left+thumb, center+1.5f*density);
        canvas.drawRoundRect(shape, 2*density, 2*density, paint);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (scrollView == null) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragging = true;
                scrollView.pauseForManualScroll();
                getParent().requestDisallowInterceptTouchEvent(true);
                moveTo(event.getX());
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragging) moveTo(event.getX());
                return true;
            case MotionEvent.ACTION_UP:
                if (dragging) {
                    moveTo(event.getX());
                    performClick();
                }
                // fall through
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                scrollView.resumeAfterManualScroll();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override public boolean performClick() {
        super.performClick();
        return true;
    }

    private void moveTo(float x) {
        int range = Math.max(0, contentWidth() - scrollView.getWidth());
        float available = getWidth() - thumbWidth();
        if (range > 0 && available > 0) {
            float fraction = Math.max(0, Math.min(1, (x-thumbWidth()/2) / available));
            scrollView.scrollTo(Math.round(range*fraction), 0);
        }
        invalidate();
    }
}
