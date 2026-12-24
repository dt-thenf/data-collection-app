package com.ssalab.logger.ui.overview;

import android.content.Context;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.widget.HorizontalScrollView;

/** Slow, frame-synchronised history browsing; touch always takes precedence. */
public class AutoScrollHistoryView extends HorizontalScrollView {
    private static final float SPEED_DP_PER_SECOND = 12f;
    private long lastFrame, resumeAt;
    private float remainder;
    private int direction = 1;
    private boolean touching, attached;
    private HistoryTimelineIndicator indicator;

    public AutoScrollHistoryView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    void setIndicator(HistoryTimelineIndicator indicator) {
        this.indicator = indicator;
        indicator.invalidate();
    }

    void pauseForManualScroll() {
        touching = true;
        lastFrame = 0;
        remainder = 0;
    }

    void resumeAfterManualScroll() {
        touching = false;
        lastFrame = 0;
        resumeAt = SystemClock.uptimeMillis() + 4000;
    }

    @Override protected void onScrollChanged(int l, int t, int oldl, int oldt) {
        super.onScrollChanged(l, t, oldl, oldt);
        if (indicator != null) indicator.invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (indicator != null) indicator.invalidate();
    }

    private final Runnable advance = new Runnable() {
        @Override public void run() {
            if (!attached) return;
            long now = SystemClock.uptimeMillis();
            boolean reduceMotion = android.os.Build.VERSION.SDK_INT >= 26
                    && !android.animation.ValueAnimator.areAnimatorsEnabled();
            android.view.accessibility.AccessibilityManager accessibility =
                    (android.view.accessibility.AccessibilityManager) getContext()
                            .getSystemService(Context.ACCESSIBILITY_SERVICE);
            boolean reading = accessibility != null && accessibility.isTouchExplorationEnabled();
            if (!isShown() || !hasWindowFocus() || touching || now < resumeAt || reduceMotion || reading) {
                lastFrame = 0;
                postDelayed(this, 100);
                return;
            }
            int range = getChildCount() == 0 ? 0 : Math.max(0,
                    getChildAt(0).getWidth() - getWidth() + getPaddingLeft() + getPaddingRight());
            if (range == 0) {
                lastFrame = 0;
                remainder = 0;
                postDelayed(this, 250);
                return;
            }
            if (lastFrame != 0) {
                float distance = SPEED_DP_PER_SECOND * getResources().getDisplayMetrics().density
                        * Math.min(50, now - lastFrame) / 1000f + remainder;
                int pixels = (int) distance;
                remainder = distance - pixels;
                int target = Math.max(0, Math.min(range, getScrollX() + direction * pixels));
                scrollTo(target, 0);
                if ((direction > 0 && target >= range) || (direction < 0 && target <= 0)) {
                    // Pause to read the last card, then return gently without jumping.
                    direction = -direction;
                    resumeAt = now + 2000;
                    remainder = 0;
                }
            }
            lastFrame = now;
            postOnAnimation(this);
        }
    };

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        touching = false;
        lastFrame = 0;
        resumeAt = SystemClock.uptimeMillis() + 2000;
        removeCallbacks(advance);
        postOnAnimation(advance);
    }

    @Override protected void onDetachedFromWindow() {
        attached = false;
        removeCallbacks(advance);
        super.onDetachedFromWindow();
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            pauseForManualScroll();
        } else if (event.getActionMasked() == MotionEvent.ACTION_UP
                || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            resumeAfterManualScroll();
        }
        return super.dispatchTouchEvent(event);
    }
}
