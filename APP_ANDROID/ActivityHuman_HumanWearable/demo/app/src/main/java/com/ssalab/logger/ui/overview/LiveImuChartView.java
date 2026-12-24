package com.ssalab.logger.ui.overview;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;
import android.os.SystemClock;
import androidx.core.content.ContextCompat;
import com.ssalab.logger.R;
import com.ssalab.logger.data.ImuChartStore;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;

/** Compact live IMU plot. Both panels always use the same samples and time axis. */
public final class LiveImuChartView extends View {
    public static final int MODE_BOTH = 0;
    public static final int MODE_ACCEL = 1;
    public static final int MODE_GYRO = 2;
    private int mode = MODE_BOTH;
    private List<ImuChartStore.Point> points = Collections.emptyList();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final LiveChartClock clock = new LiveChartClock();
    private boolean animate;
    private boolean windowFocused = true;
    private long pointsRevision;
    private final TraceCache accelTrace = new TraceCache(), gyroTrace = new TraceCache();
    private Object rangeSource;
    private long rangeRevision = Long.MIN_VALUE;
    private int rangeFirst = -1;
    private double accelLimit = 1, gyroLimit = 1;
    private long tickSecond = Long.MIN_VALUE;
    private final String[] tickLabels = new String[3];
    int traceBuildCount;
    int rangeScanCount;
    private static final class TraceCache {
        final Path[] lines = {new Path(), new Path(), new Path()};
        final float[] lastX = new float[3], lastY = new float[3];
        final int[] lastIndex = new int[3];
        final int[] minimumIndex = new int[3], maximumIndex = new int[3];
        final float[] minimum = new float[3], maximum = new float[3];
        final String[] yLabels = new String[3];
        double labelLimit = Double.NaN;
        Object source;
        long revision = Long.MIN_VALUE;
        float left, right, top, bottom, origin, lastTime;
        double limit;
        boolean hasPoints;
    }
    private final int[] colors = new int[6];
    private ImuChartStore.Point readingSource;
    private final String[] readings = {"—", "—", "—", "—", "—", "—"};
    private final String[] axes = {"X", "Y", "Z"};
    private final android.graphics.Typeface titleTypeface = android.graphics.Typeface.create("sans-serif-medium", 0);
    private final DecimalFormat whole = new DecimalFormat("0", DecimalFormatSymbols.getInstance(Locale.getDefault()));
    private final DecimalFormat decimal = new DecimalFormat("0.00", DecimalFormatSymbols.getInstance(Locale.getDefault()));
    private final DecimalFormat scientific = new DecimalFormat("0E0", DecimalFormatSymbols.getInstance(Locale.US));
    private final int primaryText, secondaryText, gridColor;
    private final StableAxisScale accelScale = new StableAxisScale(), gyroScale = new StableAxisScale();

    public LiveImuChartView(Context context, AttributeSet attrs) {
        super(context, attrs);
        int[] ids = {R.color.chart_ax, R.color.chart_ay, R.color.chart_az,
                R.color.chart_gx, R.color.chart_gy, R.color.chart_gz};
        for (int i = 0; i < ids.length; i++) colors[i] = color(ids[i]);
        primaryText=color(R.color.text_primary);
        secondaryText=color(R.color.text_secondary);
        gridColor=color(R.color.divider);
    }

    public void setMode(int selected) {
        mode = selected == MODE_ACCEL || selected == MODE_GYRO ? selected : MODE_BOTH;
        updateDescription();
        if (windowFocused) invalidate();
    }

    // Called on the UI thread with the shared bounded ring; onDraw runs on the same thread.
    // Retain the reference, then let Android coalesce arrivals into the next display frame.
    public void setPoints(List<ImuChartStore.Point> samples) {
        points = samples == null ? Collections.emptyList() : samples;
        pointsRevision++;
        if (points.isEmpty()) { accelScale.reset(); gyroScale.reset(); }
        // BLE samples arrive on main. Mark the next traversal dirty immediately;
        // no extra animation callback or 100-ms timer between the sample and rendering.
        if (windowFocused && isShown()) postInvalidateOnAnimation();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        windowFocused = focused;
        // Incoming samples still update the ring under a dialog. Redraw the latest data on return.
        if (focused) invalidate();
    }

    public void setPlayback(long sessionStartMs, long elapsedMs, boolean active, boolean visible) {
        clock.update(sessionStartMs, elapsedMs, active, SystemClock.elapsedRealtime());
        boolean next = active && visible;
        if (animate != next) { animate = next; invalidate(); }
    }

    private long dataRevision() {
        return points instanceof LiveImuBuffer ? ((LiveImuBuffer) points).revision() : pointsRevision;
    }

    private void updateDescription() {
        setContentDescription(mode == MODE_BOTH
                ? com.ssalab.logger.ui.AppText.t("Gia tốc và con quay cùng trục thời gian. Mỗi biểu đồ có ba đường X, Y, Z và thang giá trị riêng.")
                : mode == MODE_ACCEL ? com.ssalab.logger.ui.AppText.t("Biểu đồ gia tốc, ba trục X, Y, Z.")
                : com.ssalab.logger.ui.AppText.t("Biểu đồ con quay, ba trục X, Y, Z."));
    }

    private int color(int id) { return ContextCompat.getColor(getContext(), id); }
    private float dp(float n) { return n * getResources().getDisplayMetrics().density; }
    private float sp(float n) { return n * getResources().getDisplayMetrics().scaledDensity; }
    private float value(ImuChartStore.Point p, int axis) {
        switch (axis) {
            case 0: return p.ax; case 1: return p.ay; case 2: return p.az;
            case 3: return p.gx; case 4: return p.gy; default: return p.gz;
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float left = sp(44), right = getWidth() - dp(6);
        float bottom = getHeight() - sp(19);
        if (right <= left || bottom < sp(48)) return;
        float end = clock.endSeconds(SystemClock.elapsedRealtime(), points.isEmpty() ? 0 : points.get(points.size() - 1).t);
        float start = end - 10;
        updateRange(start);
        ImuChartStore.Point latest = points.isEmpty() ? null : points.get(points.size()-1);
        if (latest != readingSource) {
            readingSource = latest;
            for (int axis=0;axis<6;axis++) readings[axis] = latest == null ? "—" : format(value(latest,axis));
        }
        if (mode == MODE_BOTH) {
            float middle = (bottom - dp(10)) / 2f;
            drawPanel(canvas, false, 0, middle, left, right, start, end);
            drawPanel(canvas, true, middle + dp(10), bottom, left, right, start, end);
        } else {
            drawPanel(canvas, mode == MODE_GYRO, 0, bottom, left, right, start, end);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setTextSize(sp(11));
        paint.setColor(secondaryText);
        // Tick labels travel with their actual time coordinates; no once-per-second jump.
        long second = Math.max(0, (long)Math.ceil(start / 5f) * 5);
        if (tickSecond != second) {
            tickSecond = second;
            for (int i = 0; i < 3; i++) tickLabels[i] = whole.format(second + i * 5) + " s";
        }
        for (int i = 0; i < 3; i++) {
            float time = second + i * 5;
            if (time > end) break;
            float x = left + (time - start) / 10f * (right - left);
            paint.setTextAlign(x > right-sp(18) ? Paint.Align.RIGHT
                    : x < left+sp(18) ? Paint.Align.LEFT : Paint.Align.CENTER);
            canvas.drawText(tickLabels[i], x, getHeight()-dp(2), paint);
        }
        // Move time at the display's cadence, including the gaps between BLE packets.
        // No values are interpolated or extrapolated. Hidden/background charts do not loop.
        if (animate && windowFocused && isShown() && getWindowVisibility() == VISIBLE && !points.isEmpty())
            postInvalidateOnAnimation();
    }

    private void drawPanel(Canvas canvas, boolean gyro, float top, float bottom,
            float left, float right, float start, float end) {
        int offset = gyro ? 3 : 0;
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setTypeface(titleTypeface);
        paint.setTextSize(sp(13));
        String title = gyro ? "Con quay · Gyro" : com.ssalab.logger.ui.AppText.t("Gia tốc · Acc");
        float legendStep = sp(27);
        boolean stackedLegend = paint.measureText(title) + legendStep * 3 + dp(12) > right;
        float plotTop = top + sp(43), plotBottom = bottom - dp(4);
        if (plotBottom <= plotTop) return;
        paint.setColor(primaryText);
        canvas.drawText(title, dp(1), top + sp(14), paint);
        paint.setTypeface(android.graphics.Typeface.DEFAULT);
        paint.setTextSize(sp(10));
        float legendBaseline = top + sp(32);
        // Exact latest received sample for all axes, refreshed with the plotted frame.
        // Numbers describe device values; units remain unspecified until firmware declares them.
        float columnWidth = (right - dp(1)) / 3f;
        for (int axis = 0; axis < 3; axis++) {
            float x = dp(1) + columnWidth * axis;
            paint.setColor(colors[offset + axis]);
            canvas.drawText(axes[axis] + " " + readings[offset+axis], x, legendBaseline, paint);
        }
        float latestTime = points.isEmpty() ? 0 : points.get(points.size() - 1).t;
        double limit = gyro ? gyroLimit : accelLimit;
        TraceCache trace = gyro ? gyroTrace : accelTrace;
        if (trace.labelLimit != limit) {
            trace.labelLimit = limit;
            for (int i = 0; i < 3; i++) trace.yLabels[i] = format(limit * (1 - i));
        }
        float center = (plotTop + plotBottom) / 2f;
        paint.setStrokeWidth(dp(0.65f));
        paint.setTextSize(sp(10));
        for (int i = 0; i < 3; i++) {
            float y = plotTop + (plotBottom - plotTop) * i / 2f;
            paint.setColor(gridColor);
            canvas.drawLine(left, y, right, y, paint);
            paint.setColor(secondaryText);
            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(trace.yLabels[i], left - dp(5), y + sp(3), paint);
        }
        if (points.isEmpty()) {
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(sp(11));
            canvas.drawText(com.ssalab.logger.ui.AppText.t("Chờ dữ liệu cảm biến"), (left + right) / 2f, center + sp(3), paint);
            return;
        }
        canvas.save();
        canvas.clipRect(left - dp(2), plotTop - dp(2), right + dp(2), plotBottom + dp(2));
        if (trace.source != points || trace.revision != dataRevision() || trace.left != left
                || trace.right != right || trace.top != plotTop || trace.bottom != plotBottom || trace.limit != limit) {
            trace.source = points; trace.revision = dataRevision();
            trace.left = left; trace.right = right; trace.top = plotTop; trace.bottom = plotBottom; trace.limit = limit;
            trace.origin = Math.max(0, latestTime - 10);
            trace.hasPoints = false;
            for (int axis = 0; axis < 3; axis++) {
                trace.lines[axis].rewind();
                trace.lastIndex[axis] = -1;
            }
            buildEnvelope(trace, offset);
            traceBuildCount++;
        }
        canvas.translate((trace.origin-start) / 10f * (right-left), 0);
        for (int axis = 0; axis < 3; axis++) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2));
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setColor(colors[offset + axis]);
            canvas.drawPath(trace.lines[axis], paint);
            if (trace.hasPoints && trace.lastTime >= start) {
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(trace.lastX[axis], trace.lastY[axis], dp(2.5f), paint);
            }
        }
        canvas.restore();
        paint.setStyle(Paint.Style.FILL);
    }

    /** Scan the two sensor ranges together, only when samples or the visible first index change. */
    private void updateRange(float start) {
        int low = 0, high = points.size();
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (points.get(mid).t < start) low = mid + 1; else high = mid;
        }
        long revision = dataRevision();
        if (rangeSource == points && rangeRevision == revision && rangeFirst == low) return;
        rangeSource = points; rangeRevision = revision; rangeFirst = low;
        double acc = 0, gyro = 0;
        for (int i = low; i < points.size(); i++) {
            ImuChartStore.Point p = points.get(i);
            acc = Math.max(acc, Math.max(Math.abs((double)p.ax), Math.max(Math.abs((double)p.ay), Math.abs((double)p.az))));
            gyro = Math.max(gyro, Math.max(Math.abs((double)p.gx), Math.max(Math.abs((double)p.gy), Math.abs((double)p.gz))));
        }
        float time = points.isEmpty() ? 0 : points.get(points.size() - 1).t;
        accelLimit = accelScale.fit(acc, time);
        gyroLimit = gyroScale.fit(gyro, time);
        rangeScanCount++;
    }

    /** First/min/max/last per screen pixel, in time order: keep shake/fall peaks without overdraw. */
    private void buildEnvelope(TraceCache trace, int offset) {
        int bucket = Integer.MIN_VALUE, first = -1, last = -1;
        // One traversal per panel: shared time/pixel calculation for X, Y and Z.
        for (int i = rangeFirst; i < points.size(); i++) {
            ImuChartStore.Point point = points.get(i);
            int pixel = (int)Math.floor((point.t-trace.origin)/10f*(trace.right-trace.left));
            boolean next = first < 0 || pixel != bucket;
            if (next && first >= 0) for (int axis=0; axis<3; axis++)
                emitBucket(trace,axis,offset,first,trace.minimumIndex[axis],trace.maximumIndex[axis],last);
            if (next) { bucket=pixel; first=i; }
            for (int axis=0; axis<3; axis++) {
                float v=value(point,offset+axis);
                if (next) {
                    trace.minimum[axis]=trace.maximum[axis]=v;
                    trace.minimumIndex[axis]=trace.maximumIndex[axis]=i;
                } else {
                    if (v<trace.minimum[axis]) { trace.minimum[axis]=v; trace.minimumIndex[axis]=i; }
                    if (v>trace.maximum[axis]) { trace.maximum[axis]=v; trace.maximumIndex[axis]=i; }
                }
            }
            last=i;
        }
        if (first>=0) for (int axis=0; axis<3; axis++)
            emitBucket(trace,axis,offset,first,trace.minimumIndex[axis],trace.maximumIndex[axis],last);
    }

    private void emitBucket(TraceCache trace, int axis, int offset, int first, int min, int max, int last) {
        appendIndex(trace, axis, offset, first);
        appendIndex(trace, axis, offset, Math.min(min, max));
        appendIndex(trace, axis, offset, Math.max(min, max));
        appendIndex(trace, axis, offset, last);
    }

    private void appendIndex(TraceCache trace, int axis, int offset, int index) {
        int previous = trace.lastIndex[axis];
        if (index <= previous) return;
        ImuChartStore.Point point = points.get(index);
        float x = trace.left + (point.t - trace.origin) / 10f * (trace.right - trace.left);
        float y = (trace.top + trace.bottom) / 2f
                - (float)(value(point, offset + axis) / trace.limit) * (trace.bottom - trace.top) / 2f;
        if (previous < 0 || point.t - points.get(previous).t > 1) trace.lines[axis].moveTo(x, y);
        else trace.lines[axis].lineTo(x, y);
        trace.lastIndex[axis] = index;
        trace.lastX[axis] = x; trace.lastY[axis] = y;
        trace.lastTime = point.t; trace.hasPoints = true;
    }

    private String format(double n) {
        if (Math.abs(n) < 0.0000001) return "0";
        if (Math.abs(n) >= 1000 || Math.abs(n) < 0.01) return scientific.format(n);
        return Math.abs(n) >= 10 ? whole.format(n) : decimal.format(n);
    }
}
