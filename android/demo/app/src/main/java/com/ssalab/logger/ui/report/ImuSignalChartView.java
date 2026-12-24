package com.ssalab.logger.ui.report;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.GestureDetector;

import androidx.annotation.Nullable;

import com.ssalab.logger.data.ImuChartStore;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ImuSignalChartView extends View {
    public static final int MODE_ACCEL = 0;
    public static final int MODE_GYRO = 1;
    private int mode = MODE_ACCEL;
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint axisPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF plot = new RectF();
    private List<ImuChartStore.Point> points = new ArrayList<>();

    // Interactive chart viewport
    private ScaleGestureDetector scaleDetector;
    private GestureDetector gestureDetector;
    private float zoomX = 1f;
    private float offsetX = 0f; // normalized 0..1 over full time range
    private static final float MIN_ZOOM_X = 1f;
    private static final float MAX_ZOOM_X = 20f;

    private final int[] colors = new int[6];

    private final String[] names = {"ax", "ay", "az", "gx", "gy", "gz"};

    public ImuSignalChartView(Context context) {
        super(context);
        init();
    }

    public ImuSignalChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public ImuSignalChartView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        int[] ids = {com.ssalab.logger.R.color.chart_ax, com.ssalab.logger.R.color.chart_ay,
                com.ssalab.logger.R.color.chart_az, com.ssalab.logger.R.color.chart_gx,
                com.ssalab.logger.R.color.chart_gy, com.ssalab.logger.R.color.chart_gz};
        for (int i=0; i<ids.length; i++) colors[i] = androidx.core.content.ContextCompat.getColor(getContext(), ids[i]);
        setMinimumHeight(dp(300));
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(dpF(1.35f));
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);

        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(dpF(0.7f));

        axisPaint.setStyle(Paint.Style.STROKE);
        axisPaint.setStrokeWidth(dpF(1.0f));

        textPaint.setTextSize(sp(11));

        scaleDetector = new ScaleGestureDetector(
                getContext(),
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScale(ScaleGestureDetector detector) {
                        if (points == null || points.size() < 2) return false;

                        float oldZoom = zoomX;
                        float newZoom = clamp(
                                oldZoom * detector.getScaleFactor(),
                                MIN_ZOOM_X,
                                MAX_ZOOM_X
                        );

                        if (Math.abs(newZoom - oldZoom) < 0.0001f) {
                            return true;
                        }

                        float focusNorm = plot.width() > 0
                                ? clamp(
                                        (detector.getFocusX() - plot.left)
                                                / plot.width(),
                                        0f,
                                        1f
                                )
                                : 0.5f;

                        float oldWindow = 1f / oldZoom;
                        float newWindow = 1f / newZoom;
                        float focusData =
                                offsetX + focusNorm * oldWindow;

                        zoomX = newZoom;
                        offsetX = focusData - focusNorm * newWindow;
                        clampOffset();
                        invalidate();
                        return true;
                    }
                }
        );

        gestureDetector = new GestureDetector(
                getContext(),
                new GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onDown(MotionEvent e) {
                        return true;
                    }

                    @Override
                    public boolean onScroll(
                            MotionEvent e1,
                            MotionEvent e2,
                            float distanceX,
                            float distanceY
                    ) {
                        if (zoomX <= 1f || plot.width() <= 0f) {
                            return false;
                        }

                        float window = 1f / zoomX;
                        offsetX +=
                                (distanceX / plot.width()) * window;
                        clampOffset();
                        invalidate();
                        return true;
                    }

                    @Override
                    public boolean onDoubleTap(MotionEvent e) {
                        resetViewport();
                        return true;
                    }
                }
        );

        setClickable(true);
    }

    public void setMode(int mode) {
        this.mode = mode;
        invalidate();
    }

    public void setPoints(List<ImuChartStore.Point> data) {
        points = data == null ? new ArrayList<>() : data;
        resetViewport();
    }

    public void resetViewport() {
        zoomX = 1f;
        offsetX = 0f;
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event == null) return false;

        int action = event.getActionMasked();
        lockPageScroll(action != MotionEvent.ACTION_UP && action != MotionEvent.ACTION_CANCEL);
        if (scaleDetector != null) scaleDetector.onTouchEvent(event);
        if (gestureDetector != null) gestureDetector.onTouchEvent(event);
        if (action == MotionEvent.ACTION_UP) performClick();
        return true;
    }

    private void lockPageScroll(boolean locked) {
        android.view.ViewParent parent = getParent();
        while (parent != null) {
            parent.requestDisallowInterceptTouchEvent(locked);
            parent = parent.getParent();
        }
    }

    @Override public boolean performClick() { super.performClick(); return true; }

    @Override protected void onDetachedFromWindow() {
        lockPageScroll(false);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        boolean dark = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;

        int textColor = androidx.core.content.ContextCompat.getColor(getContext(), com.ssalab.logger.R.color.text_secondary);
        int gridColor = androidx.core.content.ContextCompat.getColor(getContext(), com.ssalab.logger.R.color.divider);

        textPaint.setColor(textColor);
        axisPaint.setColor(textColor);
        gridPaint.setColor(gridColor);

        float left = dpF(82);
        float right = getWidth() - dpF(14);
        float top = dpF(54);
        float bottom = getHeight() - dpF(48);
        plot.set(left, top, right, bottom);

        drawLegend(canvas, textColor);

        if (points == null || points.size() < 2 || plot.width() <= 0 || plot.height() <= 0) {
            textPaint.setTextSize(sp(13));
            canvas.drawText(com.ssalab.logger.ui.AppText.t("Chưa có dữ liệu tín hiệu"), left, top + dpF(30), textPaint);
            return;
        }

        float fullMinT = points.get(0).t;
        float fullMaxT = points.get(points.size() - 1).t;
        if (fullMaxT <= fullMinT) fullMaxT = fullMinT + 1f;

        clampOffset();

        float fullRangeT = fullMaxT - fullMinT;
        float windowNorm = 1f / zoomX;
        float minT = fullMinT + offsetX * fullRangeT;
        float maxT = minT + windowNorm * fullRangeT;

        float minY = Float.POSITIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;

        // Auto-scale Y only from the currently visible X window.
        for (ImuChartStore.Point p : points) {
            if (p.t < minT || p.t > maxT) continue;

            float[] v = mode == MODE_ACCEL
                    ? new float[]{p.ax, p.ay, p.az}
                    : new float[]{p.gx, p.gy, p.gz};

            for (float value : v) {
                if (!Float.isFinite(value)) continue;
                minY = Math.min(minY, value);
                maxY = Math.max(maxY, value);
            }
        }

        if (!Float.isFinite(minY) || !Float.isFinite(maxY)) return;
        if (Math.abs(maxY - minY) < 0.001f) {
            minY -= 1f;
            maxY += 1f;
        }

        float pad = (maxY - minY) * 0.08f;
        minY -= pad;
        maxY += pad;

        // Grid + Y labels
        textPaint.setTextSize(sp(10));
        for (int i = 0; i <= 4; i++) {
            float y = plot.top + plot.height() * i / 4f;
            canvas.drawLine(plot.left, y, plot.right, y, gridPaint);

            float value = maxY - (maxY - minY) * i / 4f;
            String label = String.format(Locale.getDefault(), "%.2f", value);
            float labelWidth = textPaint.measureText(label);
            canvas.drawText(
                    label,
                    plot.left - dpF(10) - labelWidth,
                    y + dpF(3),
                    textPaint
            );
        }

        // X grid + labels
        for (int i = 0; i <= 4; i++) {
            float x = plot.left + plot.width() * i / 4f;
            canvas.drawLine(x, plot.top, x, plot.bottom, gridPaint);

            float t = minT + (maxT - minT) * i / 4f;
            String label = String.format(Locale.getDefault(), "%.1f", t);
            float w = textPaint.measureText(label);
            canvas.drawText(label, x - w / 2f, plot.bottom + dpF(17), textPaint);
        }

        canvas.drawRect(plot, axisPaint);

        // Axis titles
        textPaint.setTextSize(sp(11));
        String xTitle = com.ssalab.logger.ui.AppText.t("Thời gian (s)");
        canvas.drawText(
                xTitle,
                plot.centerX() - textPaint.measureText(xTitle) / 2f,
                getHeight() - dpF(6),
                textPaint
        );

        String yTitle = mode == MODE_ACCEL
                ? com.ssalab.logger.ui.AppText.t("Gia tốc (g)")
                : com.ssalab.logger.ui.AppText.t("Vận tốc góc (rad/s)");

        textPaint.setTextSize(sp(10));
        canvas.save();
        canvas.rotate(-90, dpF(14), plot.centerY());
        canvas.drawText(
                yTitle,
                dpF(14) - textPaint.measureText(yTitle) / 2f,
                plot.centerY() + dpF(3),
                textPaint
        );
        canvas.restore();

        int startSeries = mode == MODE_ACCEL ? 0 : 3;
        int endSeries = startSeries + 3;

        canvas.save();
        canvas.clipRect(plot);

        for (int series = startSeries; series < endSeries; series++) {
            Path path = new Path();
            boolean first = true;

            for (ImuChartStore.Point p : points) {
                if (p.t < minT || p.t > maxT) continue;

                float value = getValue(p, series);
                float x = plot.left
                        + (p.t - minT)
                        / (maxT - minT)
                        * plot.width();
                float y = plot.bottom
                        - (value - minY)
                        / (maxY - minY)
                        * plot.height();

                if (first) {
                    path.moveTo(x, y);
                    first = false;
                } else {
                    path.lineTo(x, y);
                }
            }

            linePaint.setColor(colors[series]);
            canvas.drawPath(path, linePaint);
        }

        canvas.restore();
    }

    private void drawLegend(Canvas canvas, int textColor) {
        textPaint.setTextSize(sp(10));
        textPaint.setColor(textColor);
        float x = dpF(12);
        float y = dpF(27);

        int startSeries = mode == MODE_ACCEL ? 0 : 3;
        int endSeries = startSeries + 3;

        for (int i = startSeries; i < endSeries; i++) {
            linePaint.setColor(colors[i]);
            linePaint.setStrokeWidth(dpF(2.5f));
            canvas.drawLine(x, y, x + dpF(15), y, linePaint);
            canvas.drawText(names[i], x + dpF(19), y + dpF(3), textPaint);
            x += dpF(62);
        }
        linePaint.setStrokeWidth(dpF(1.35f));
    }

    private float getValue(ImuChartStore.Point p, int index) {
        switch (index) {
            case 0: return p.ax;
            case 1: return p.ay;
            case 2: return p.az;
            case 3: return p.gx;
            case 4: return p.gy;
            default: return p.gz;
        }
    }

    private void clampOffset() {
        float maxOffset = Math.max(0f, 1f - 1f / zoomX);
        offsetX = clamp(offsetX, 0f, maxOffset);
    }

    private float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private float dpF(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    private float sp(float value) {
        return value * getResources().getDisplayMetrics().scaledDensity;
    }
}
