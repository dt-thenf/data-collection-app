package com.ssalab.logger.ui.overview;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;
import androidx.core.content.ContextCompat;
import com.ssalab.logger.R;
import com.ssalab.logger.data.ImuChartStore;
import com.ssalab.logger.ui.AppText;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/* JADX INFO: loaded from: classes12.dex */
public final class LiveImuChartView extends View {
    public static final int MODE_ACCEL = 1;
    public static final int MODE_BOTH = 0;
    public static final int MODE_GYRO = 2;
    private double accelLimit;
    private final StableAxisScale accelScale;
    private final TraceCache accelTrace;
    private boolean animate;
    private final String[] axes;
    private final LiveChartClock clock;
    private final int[] colors;
    private final DecimalFormat decimal;
    private final int gridColor;
    private double gyroLimit;
    private final StableAxisScale gyroScale;
    private final TraceCache gyroTrace;
    private int mode;
    private final Paint paint;
    private List<ImuChartStore.Point> points;
    private long pointsRevision;
    private final int primaryText;
    private int rangeFirst;
    private long rangeRevision;
    int rangeScanCount;
    private Object rangeSource;
    private ImuChartStore.Point readingSource;
    private final String[] readings;
    private final DecimalFormat scientific;
    private final int secondaryText;
    private final String[] tickLabels;
    private long tickSecond;
    private final Typeface titleTypeface;
    int traceBuildCount;
    private final DecimalFormat whole;
    private boolean windowFocused;

    private static final class TraceCache {
        float bottom;
        boolean hasPoints;
        double labelLimit;
        final int[] lastIndex;
        float lastTime;
        final float[] lastX;
        final float[] lastY;
        float left;
        double limit;
        final Path[] lines;
        final float[] maximum;
        final int[] maximumIndex;
        final float[] minimum;
        final int[] minimumIndex;
        float origin;
        long revision;
        float right;
        Object source;
        float top;
        final String[] yLabels;

        private TraceCache() {
            this.lines = new Path[]{new Path(), new Path(), new Path()};
            this.lastX = new float[3];
            this.lastY = new float[3];
            this.lastIndex = new int[3];
            this.minimumIndex = new int[3];
            this.maximumIndex = new int[3];
            this.minimum = new float[3];
            this.maximum = new float[3];
            this.yLabels = new String[3];
            this.labelLimit = Double.NaN;
            this.revision = Long.MIN_VALUE;
        }
    }

    public LiveImuChartView(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        this.mode = 0;
        this.points = Collections.emptyList();
        this.paint = new Paint(1);
        this.clock = new LiveChartClock();
        this.windowFocused = true;
        this.accelTrace = new TraceCache();
        this.gyroTrace = new TraceCache();
        this.rangeRevision = Long.MIN_VALUE;
        this.rangeFirst = -1;
        this.accelLimit = 1.0d;
        this.gyroLimit = 1.0d;
        this.tickSecond = Long.MIN_VALUE;
        this.tickLabels = new String[3];
        this.colors = new int[6];
        this.readings = new String[]{"—", "—", "—", "—", "—", "—"};
        this.axes = new String[]{"X", "Y", "Z"};
        this.titleTypeface = Typeface.create("sans-serif-medium", 0);
        this.whole = new DecimalFormat("0", DecimalFormatSymbols.getInstance(Locale.getDefault()));
        this.decimal = new DecimalFormat("0.00", DecimalFormatSymbols.getInstance(Locale.getDefault()));
        this.scientific = new DecimalFormat("0E0", DecimalFormatSymbols.getInstance(Locale.US));
        this.accelScale = new StableAxisScale();
        this.gyroScale = new StableAxisScale();
        int[] iArr = {R.color.chart_ax, R.color.chart_ay, R.color.chart_az, R.color.chart_gx, R.color.chart_gy, R.color.chart_gz};
        for (int i = 0; i < iArr.length; i++) {
            this.colors[i] = color(iArr[i]);
        }
        this.primaryText = color(R.color.text_primary);
        this.secondaryText = color(R.color.text_secondary);
        this.gridColor = color(R.color.divider);
    }

    private void appendIndex(TraceCache traceCache, int i, int i2, int i3) {
        int i4 = traceCache.lastIndex[i];
        if (i3 <= i4) {
            return;
        }
        ImuChartStore.Point point = this.points.get(i3);
        float f = traceCache.left + (((point.t - traceCache.origin) / 10.0f) * (traceCache.right - traceCache.left));
        float fValue = ((traceCache.top + traceCache.bottom) / 2.0f) - ((((float) (((double) value(point, i2 + i)) / traceCache.limit)) * (traceCache.bottom - traceCache.top)) / 2.0f);
        if (i4 < 0 || point.t - this.points.get(i4).t > 1.0f) {
            traceCache.lines[i].moveTo(f, fValue);
        } else {
            traceCache.lines[i].lineTo(f, fValue);
        }
        traceCache.lastIndex[i] = i3;
        traceCache.lastX[i] = f;
        traceCache.lastY[i] = fValue;
        traceCache.lastTime = point.t;
        traceCache.hasPoints = true;
    }

    private void buildEnvelope(TraceCache traceCache, int i) {
        int i2 = Integer.MIN_VALUE;
        int i3 = -1;
        int i4 = -1;
        for (int i5 = this.rangeFirst; i5 < this.points.size(); i5++) {
            ImuChartStore.Point point = this.points.get(i5);
            int iFloor = (int) Math.floor(((point.t - traceCache.origin) / 10.0f) * (traceCache.right - traceCache.left));
            boolean z = i3 < 0 || iFloor != i2;
            if (z && i3 >= 0) {
                for (int i6 = 0; i6 < 3; i6++) {
                    emitBucket(traceCache, i6, i, i3, traceCache.minimumIndex[i6], traceCache.maximumIndex[i6], i4);
                }
            }
            if (z) {
                i2 = iFloor;
                i3 = i5;
            }
            for (int i7 = 0; i7 < 3; i7++) {
                float fValue = value(point, i + i7);
                if (z) {
                    float[] fArr = traceCache.minimum;
                    traceCache.maximum[i7] = fValue;
                    fArr[i7] = fValue;
                    int[] iArr = traceCache.minimumIndex;
                    traceCache.maximumIndex[i7] = i5;
                    iArr[i7] = i5;
                } else {
                    if (fValue < traceCache.minimum[i7]) {
                        traceCache.minimum[i7] = fValue;
                        traceCache.minimumIndex[i7] = i5;
                    }
                    if (fValue > traceCache.maximum[i7]) {
                        traceCache.maximum[i7] = fValue;
                        traceCache.maximumIndex[i7] = i5;
                    }
                }
            }
            i4 = i5;
        }
        if (i3 >= 0) {
            for (int i8 = 0; i8 < 3; i8++) {
                emitBucket(traceCache, i8, i, i3, traceCache.minimumIndex[i8], traceCache.maximumIndex[i8], i4);
            }
        }
    }

    private int color(int i) {
        return ContextCompat.getColor(getContext(), i);
    }

    private long dataRevision() {
        return this.points instanceof LiveImuBuffer ? ((LiveImuBuffer) this.points).revision() : this.pointsRevision;
    }

    private float dp(float f) {
        return getResources().getDisplayMetrics().density * f;
    }

    private void drawPanel(Canvas canvas, boolean z, float f, float f2, float f3, float f4, float f5, float f6) {
        int i;
        int i2;
        int i3 = z ? 3 : 0;
        this.paint.setStyle(Paint.Style.FILL);
        this.paint.setTextAlign(Paint.Align.LEFT);
        this.paint.setTypeface(this.titleTypeface);
        this.paint.setTextSize(sp(13.0f));
        String strT = z ? "Con quay · Gyro" : AppText.t("Gia tốc · Acc");
        boolean z2 = (this.paint.measureText(strT) + (sp(27.0f) * 3.0f)) + dp(12.0f) > f4;
        float fSp = f + sp(43.0f);
        float fDp = f2 - dp(4.0f);
        if (fDp <= fSp) {
            return;
        }
        this.paint.setColor(this.primaryText);
        float f7 = 1.0f;
        canvas.drawText(strT, dp(1.0f), f + sp(14.0f), this.paint);
        this.paint.setTypeface(Typeface.DEFAULT);
        this.paint.setTextSize(sp(10.0f));
        float fSp2 = f + sp(32.0f);
        float fDp2 = (f4 - dp(1.0f)) / 3.0f;
        int i4 = 0;
        while (i4 < 3) {
            float fDp3 = dp(f7) + (i4 * fDp2);
            this.paint.setColor(this.colors[i3 + i4]);
            canvas.drawText(this.axes[i4] + " " + this.readings[i3 + i4], fDp3, fSp2, this.paint);
            i4++;
            f7 = 1.0f;
        }
        float f8 = this.points.isEmpty() ? 0.0f : this.points.get(this.points.size() - 1).t;
        double d = z ? this.gyroLimit : this.accelLimit;
        TraceCache traceCache = z ? this.gyroTrace : this.accelTrace;
        if (traceCache.labelLimit != d) {
            traceCache.labelLimit = d;
            int i5 = 0;
            for (int i6 = 3; i5 < i6; i6 = 3) {
                traceCache.yLabels[i5] = format(((double) (1 - i5)) * d);
                i5++;
                i3 = i3;
            }
            i = i3;
        } else {
            i = i3;
        }
        float f9 = 2.0f;
        float f10 = (fSp + fDp) / 2.0f;
        this.paint.setStrokeWidth(dp(0.65f));
        float f11 = 10.0f;
        this.paint.setTextSize(sp(10.0f));
        int i7 = 0;
        while (i7 < 3) {
            float f12 = (((fDp - fSp) * i7) / f9) + fSp;
            float f13 = f9;
            this.paint.setColor(this.gridColor);
            TraceCache traceCache2 = traceCache;
            canvas.drawLine(f3, f12, f4, f12, this.paint);
            this.paint.setColor(this.secondaryText);
            this.paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(traceCache2.yLabels[i7], f3 - dp(5.0f), f12 + sp(3.0f), this.paint);
            i7++;
            fDp = fDp;
            traceCache = traceCache2;
            fSp2 = fSp2;
            f9 = f13;
            f10 = f10;
            f11 = 10.0f;
        }
        float f14 = f11;
        float f15 = f9;
        float f16 = f10;
        float f17 = fDp;
        TraceCache traceCache3 = traceCache;
        if (this.points.isEmpty()) {
            this.paint.setTextAlign(Paint.Align.CENTER);
            this.paint.setTextSize(sp(11.0f));
            canvas.drawText(AppText.t("Chờ dữ liệu cảm biến"), (f3 + f4) / f15, f16 + sp(3.0f), this.paint);
            return;
        }
        canvas.save();
        canvas.clipRect(f3 - dp(f15), fSp - dp(f15), dp(f15) + f4, f17 + dp(f15));
        if (traceCache3.source == this.points && traceCache3.revision == dataRevision() && traceCache3.left == f3 && traceCache3.right == f4 && traceCache3.top == fSp && traceCache3.bottom == f17 && traceCache3.limit == d) {
            i2 = i;
        } else {
            traceCache3.source = this.points;
            traceCache3.revision = dataRevision();
            traceCache3.left = f3;
            traceCache3.right = f4;
            traceCache3.top = fSp;
            traceCache3.bottom = f17;
            traceCache3.limit = d;
            traceCache3.origin = Math.max(0.0f, f8 - f14);
            traceCache3.hasPoints = false;
            for (int i8 = 0; i8 < 3; i8++) {
                traceCache3.lines[i8].rewind();
                traceCache3.lastIndex[i8] = -1;
            }
            i2 = i;
            buildEnvelope(traceCache3, i2);
            this.traceBuildCount++;
        }
        canvas.translate(((traceCache3.origin - f5) / f14) * (f4 - f3), 0.0f);
        int i9 = 0;
        while (i9 < 3) {
            this.paint.setStyle(Paint.Style.STROKE);
            this.paint.setStrokeWidth(dp(2.0f));
            this.paint.setStrokeJoin(Paint.Join.ROUND);
            this.paint.setColor(this.colors[i2 + i9]);
            canvas.drawPath(traceCache3.lines[i9], this.paint);
            if (traceCache3.hasPoints && traceCache3.lastTime >= f5) {
                this.paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(traceCache3.lastX[i9], traceCache3.lastY[i9], dp(2.5f), this.paint);
            }
            i9++;
            i2 = i2;
        }
        canvas.restore();
        this.paint.setStyle(Paint.Style.FILL);
    }

    private void emitBucket(TraceCache traceCache, int i, int i2, int i3, int i4, int i5, int i6) {
        appendIndex(traceCache, i, i2, i3);
        appendIndex(traceCache, i, i2, Math.min(i4, i5));
        appendIndex(traceCache, i, i2, Math.max(i4, i5));
        appendIndex(traceCache, i, i2, i6);
    }

    private String format(double d) {
        if (Math.abs(d) < 1.0E-7d) {
            return "0";
        }
        if (Math.abs(d) >= 1000.0d || Math.abs(d) < 0.01d) {
            return this.scientific.format(d);
        }
        return (Math.abs(d) >= 10.0d ? this.whole : this.decimal).format(d);
    }

    private float sp(float f) {
        return getResources().getDisplayMetrics().scaledDensity * f;
    }

    private void updateDescription() {
        String strT;
        if (this.mode == 0) {
            strT = AppText.t("Gia tốc và con quay cùng trục thời gian. Mỗi biểu đồ có ba đường X, Y, Z và thang giá trị riêng.");
        } else {
            strT = this.mode == 1 ? AppText.t("Biểu đồ gia tốc, ba trục X, Y, Z.") : AppText.t("Biểu đồ con quay, ba trục X, Y, Z.");
        }
        setContentDescription(strT);
    }

    private void updateRange(float f) {
        int i = 0;
        int size = this.points.size();
        while (i < size) {
            int i2 = (i + size) >>> 1;
            if (this.points.get(i2).t < f) {
                i = i2 + 1;
            } else {
                size = i2;
            }
        }
        long jDataRevision = dataRevision();
        if (this.rangeSource == this.points && this.rangeRevision == jDataRevision && this.rangeFirst == i) {
            return;
        }
        this.rangeSource = this.points;
        this.rangeRevision = jDataRevision;
        this.rangeFirst = i;
        double dMax = 0.0d;
        double dMax2 = 0.0d;
        int i3 = i;
        while (i3 < this.points.size()) {
            ImuChartStore.Point point = this.points.get(i3);
            dMax = Math.max(dMax, Math.max(Math.abs(point.ax), Math.max(Math.abs(point.ay), Math.abs(point.az))));
            dMax2 = Math.max(dMax2, Math.max(Math.abs(point.gx), Math.max(Math.abs(point.gy), Math.abs(point.gz))));
            i3++;
            size = size;
            i = i;
        }
        float f2 = this.points.isEmpty() ? 0.0f : this.points.get(this.points.size() - 1).t;
        this.accelLimit = this.accelScale.fit(dMax, f2);
        this.gyroLimit = this.gyroScale.fit(dMax2, f2);
        this.rangeScanCount++;
    }

    private float value(ImuChartStore.Point point, int i) {
        switch (i) {
            case 0:
                return point.ax;
            case 1:
                return point.ay;
            case 2:
                return point.az;
            case 3:
                return point.gx;
            case 4:
                return point.gy;
            default:
                return point.gz;
        }
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        float f;
        super.onDraw(canvas);
        float fSp = sp(44.0f);
        float width = getWidth() - dp(6.0f);
        float height = getHeight() - sp(19.0f);
        if (width > fSp && height >= sp(48.0f)) {
            float fEndSeconds = this.clock.endSeconds(SystemClock.elapsedRealtime(), this.points.isEmpty() ? 0.0f : this.points.get(this.points.size() - 1).t);
            float f2 = 10.0f;
            float f3 = fEndSeconds - 10.0f;
            updateRange(f3);
            ImuChartStore.Point point = this.points.isEmpty() ? null : this.points.get(this.points.size() - 1);
            if (point != this.readingSource) {
                this.readingSource = point;
                for (int i = 0; i < 6; i++) {
                    this.readings[i] = point == null ? "—" : format(value(point, i));
                }
            }
            if (this.mode == 0) {
                float fDp = (height - dp(10.0f)) / 2.0f;
                drawPanel(canvas, false, 0.0f, fDp, fSp, width, f3, fEndSeconds);
                drawPanel(canvas, true, fDp + dp(10.0f), height, fSp, width, f3, fEndSeconds);
            } else {
                drawPanel(canvas, this.mode == 2, 0.0f, height, fSp, width, f3, fEndSeconds);
            }
            this.paint.setStyle(Paint.Style.FILL);
            this.paint.setTextSize(sp(11.0f));
            this.paint.setColor(this.secondaryText);
            long jMax = Math.max(0L, ((long) Math.ceil(f3 / 5.0f)) * 5);
            if (this.tickSecond != jMax) {
                this.tickSecond = jMax;
                int i2 = 0;
                while (i2 < 3) {
                    this.tickLabels[i2] = this.whole.format(((long) (i2 * 5)) + jMax) + " s";
                    i2++;
                    f2 = f2;
                }
                f = f2;
            } else {
                f = 10.0f;
            }
            int i3 = 0;
            for (int i4 = 3; i3 < i4; i4 = 3) {
                float f4 = ((long) (i3 * 5)) + jMax;
                if (f4 > fEndSeconds) {
                    break;
                }
                float f5 = (((f4 - f3) / f) * (width - fSp)) + fSp;
                this.paint.setTextAlign(f5 > width - sp(18.0f) ? Paint.Align.RIGHT : f5 < sp(18.0f) + fSp ? Paint.Align.LEFT : Paint.Align.CENTER);
                canvas.drawText(this.tickLabels[i3], f5, getHeight() - dp(2.0f), this.paint);
                i3++;
            }
            if (this.animate && this.windowFocused && isShown() && getWindowVisibility() == 0 && !this.points.isEmpty()) {
                postInvalidateOnAnimation();
            }
        }
    }

    @Override // android.view.View
    public void onWindowFocusChanged(boolean z) {
        super.onWindowFocusChanged(z);
        this.windowFocused = z;
        if (z) {
            invalidate();
        }
    }

    public void setMode(int i) {
        this.mode = (i == 1 || i == 2) ? i : 0;
        updateDescription();
        if (this.windowFocused) {
            invalidate();
        }
    }

    public void setPlayback(long j, long j2, boolean z, boolean z2) {
        this.clock.update(j, j2, z, SystemClock.elapsedRealtime());
        boolean z3 = z && z2;
        if (this.animate != z3) {
            this.animate = z3;
            invalidate();
        }
    }

    public void setPoints(List<ImuChartStore.Point> list) {
        this.points = list == null ? Collections.emptyList() : list;
        this.pointsRevision++;
        if (this.points.isEmpty()) {
            this.accelScale.reset();
            this.gyroScale.reset();
        }
        if (this.windowFocused && isShown()) {
            postInvalidateOnAnimation();
        }
    }
}
