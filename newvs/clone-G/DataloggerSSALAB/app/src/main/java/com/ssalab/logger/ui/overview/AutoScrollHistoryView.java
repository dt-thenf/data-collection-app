package com.ssalab.logger.ui.overview;

import android.animation.ValueAnimator;
import android.content.Context;
import android.os.Build;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityManager;
import android.widget.HorizontalScrollView;

/* JADX INFO: loaded from: classes12.dex */
public class AutoScrollHistoryView extends HorizontalScrollView {
    private static final float SPEED_DP_PER_SECOND = 12.0f;
    private final Runnable advance;
    private boolean attached;
    private int direction;
    private HistoryTimelineIndicator indicator;
    private long lastFrame;
    private float remainder;
    private long resumeAt;
    private boolean touching;

    public AutoScrollHistoryView(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        this.direction = 1;
        this.advance = new Runnable() { // from class: com.ssalab.logger.ui.overview.AutoScrollHistoryView.1
            @Override // java.lang.Runnable
            public void run() {
                if (AutoScrollHistoryView.this.attached) {
                    long jUptimeMillis = SystemClock.uptimeMillis();
                    boolean z = Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled();
                    AccessibilityManager accessibilityManager = (AccessibilityManager) AutoScrollHistoryView.this.getContext().getSystemService("accessibility");
                    boolean z2 = accessibilityManager != null && accessibilityManager.isTouchExplorationEnabled();
                    if (!AutoScrollHistoryView.this.isShown() || !AutoScrollHistoryView.this.hasWindowFocus() || AutoScrollHistoryView.this.touching || jUptimeMillis < AutoScrollHistoryView.this.resumeAt || z || z2) {
                        AutoScrollHistoryView.this.lastFrame = 0L;
                        AutoScrollHistoryView.this.postDelayed(this, 100L);
                        return;
                    }
                    int iMax = AutoScrollHistoryView.this.getChildCount() == 0 ? 0 : Math.max(0, (AutoScrollHistoryView.this.getChildAt(0).getWidth() - AutoScrollHistoryView.this.getWidth()) + AutoScrollHistoryView.this.getPaddingLeft() + AutoScrollHistoryView.this.getPaddingRight());
                    if (iMax == 0) {
                        AutoScrollHistoryView.this.lastFrame = 0L;
                        AutoScrollHistoryView.this.remainder = 0.0f;
                        AutoScrollHistoryView.this.postDelayed(this, 250L);
                        return;
                    }
                    if (AutoScrollHistoryView.this.lastFrame != 0) {
                        float fMin = (((AutoScrollHistoryView.this.getResources().getDisplayMetrics().density * AutoScrollHistoryView.SPEED_DP_PER_SECOND) * Math.min(50L, jUptimeMillis - AutoScrollHistoryView.this.lastFrame)) / 1000.0f) + AutoScrollHistoryView.this.remainder;
                        int i = (int) fMin;
                        AutoScrollHistoryView.this.remainder = fMin - i;
                        int iMax2 = Math.max(0, Math.min(iMax, AutoScrollHistoryView.this.getScrollX() + (AutoScrollHistoryView.this.direction * i)));
                        AutoScrollHistoryView.this.scrollTo(iMax2, 0);
                        if ((AutoScrollHistoryView.this.direction > 0 && iMax2 >= iMax) || (AutoScrollHistoryView.this.direction < 0 && iMax2 <= 0)) {
                            AutoScrollHistoryView.this.direction = -AutoScrollHistoryView.this.direction;
                            AutoScrollHistoryView.this.resumeAt = 2000 + jUptimeMillis;
                            AutoScrollHistoryView.this.remainder = 0.0f;
                        }
                    }
                    AutoScrollHistoryView.this.lastFrame = jUptimeMillis;
                    AutoScrollHistoryView.this.postOnAnimation(this);
                }
            }
        };
    }

    @Override // android.view.ViewGroup, android.view.View
    public boolean dispatchTouchEvent(MotionEvent motionEvent) {
        if (motionEvent.getActionMasked() == 0) {
            pauseForManualScroll();
        } else if (motionEvent.getActionMasked() == 1 || motionEvent.getActionMasked() == 3) {
            resumeAfterManualScroll();
        }
        return super.dispatchTouchEvent(motionEvent);
    }

    @Override // android.view.ViewGroup, android.view.View
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        this.attached = true;
        this.touching = false;
        this.lastFrame = 0L;
        this.resumeAt = SystemClock.uptimeMillis() + 2000;
        removeCallbacks(this.advance);
        postOnAnimation(this.advance);
    }

    @Override // android.view.ViewGroup, android.view.View
    protected void onDetachedFromWindow() {
        this.attached = false;
        removeCallbacks(this.advance);
        super.onDetachedFromWindow();
    }

    @Override // android.view.View
    protected void onScrollChanged(int i, int i2, int i3, int i4) {
        super.onScrollChanged(i, i2, i3, i4);
        if (this.indicator != null) {
            this.indicator.invalidate();
        }
    }

    @Override // android.widget.HorizontalScrollView, android.view.View
    protected void onSizeChanged(int i, int i2, int i3, int i4) {
        super.onSizeChanged(i, i2, i3, i4);
        if (this.indicator != null) {
            this.indicator.invalidate();
        }
    }

    void pauseForManualScroll() {
        this.touching = true;
        this.lastFrame = 0L;
        this.remainder = 0.0f;
    }

    void resumeAfterManualScroll() {
        this.touching = false;
        this.lastFrame = 0L;
        this.resumeAt = SystemClock.uptimeMillis() + 4000;
    }

    void setIndicator(HistoryTimelineIndicator historyTimelineIndicator) {
        this.indicator = historyTimelineIndicator;
        historyTimelineIndicator.invalidate();
    }
}
