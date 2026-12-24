package com.ssalab.logger.ui.report;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewParent;
import androidx.core.content.ContextCompat;
import com.ssalab.logger.R;
import com.ssalab.logger.data.ImuChartStore;
import com.ssalab.logger.ui.AppText;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/* JADX INFO: loaded from: classes4.dex */
public class ImuSignalChartView extends View {
    private static final float MAX_ZOOM_X = 20.0f;
    private static final float MIN_ZOOM_X = 1.0f;
    public static final int MODE_ACCEL = 0;
    public static final int MODE_GYRO = 1;
    private final Paint axisPaint;
    private final int[] colors;
    private GestureDetector gestureDetector;
    private final Paint gridPaint;
    private final Paint linePaint;
    private int mode;
    private final String[] names;
    private float offsetX;
    private final RectF plot;
    private List<ImuChartStore.Point> points;
    private ScaleGestureDetector scaleDetector;
    private final Paint textPaint;
    private float zoomX;

    public ImuSignalChartView(Context context) {
        super(context);
        this.mode = 0;
        this.gridPaint = new Paint(1);
        this.axisPaint = new Paint(1);
        this.textPaint = new Paint(1);
        this.linePaint = new Paint(1);
        this.plot = new RectF();
        this.points = new ArrayList();
        this.zoomX = 1.0f;
        this.offsetX = 0.0f;
        this.colors = new int[6];
        this.names = new String[]{"ax", "ay", "az", "gx", "gy", "gz"};
        init();
    }

    public ImuSignalChartView(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        this.mode = 0;
        this.gridPaint = new Paint(1);
        this.axisPaint = new Paint(1);
        this.textPaint = new Paint(1);
        this.linePaint = new Paint(1);
        this.plot = new RectF();
        this.points = new ArrayList();
        this.zoomX = 1.0f;
        this.offsetX = 0.0f;
        this.colors = new int[6];
        this.names = new String[]{"ax", "ay", "az", "gx", "gy", "gz"};
        init();
    }

    public ImuSignalChartView(Context context, AttributeSet attributeSet, int i) {
        super(context, attributeSet, i);
        this.mode = 0;
        this.gridPaint = new Paint(1);
        this.axisPaint = new Paint(1);
        this.textPaint = new Paint(1);
        this.linePaint = new Paint(1);
        this.plot = new RectF();
        this.points = new ArrayList();
        this.zoomX = 1.0f;
        this.offsetX = 0.0f;
        this.colors = new int[6];
        this.names = new String[]{"ax", "ay", "az", "gx", "gy", "gz"};
        init();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public float clamp(float f, float f2, float f3) {
        return Math.max(f2, Math.min(f3, f));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void clampOffset() {
        this.offsetX = clamp(this.offsetX, 0.0f, Math.max(0.0f, 1.0f - (1.0f / this.zoomX)));
    }

    private int dp(int i) {
        return (int) ((i * getResources().getDisplayMetrics().density) + 0.5f);
    }

    private float dpF(float f) {
        return getResources().getDisplayMetrics().density * f;
    }

    private void drawLegend(Canvas canvas, int i) {
        this.textPaint.setTextSize(sp(10.0f));
        this.textPaint.setColor(i);
        float fDpF = dpF(12.0f);
        float fDpF2 = dpF(27.0f);
        int i2 = this.mode == 0 ? 0 : 3;
        int i3 = i2 + 3;
        float fDpF3 = fDpF;
        int i4 = i2;
        while (i4 < i3) {
            this.linePaint.setColor(this.colors[i4]);
            this.linePaint.setStrokeWidth(dpF(2.5f));
            Canvas canvas2 = canvas;
            canvas2.drawLine(fDpF3, fDpF2, fDpF3 + dpF(15.0f), fDpF2, this.linePaint);
            canvas2.drawText(this.names[i4], dpF(19.0f) + fDpF3, dpF(3.0f) + fDpF2, this.textPaint);
            fDpF3 += dpF(62.0f);
            i4++;
            canvas = canvas2;
        }
        this.linePaint.setStrokeWidth(dpF(1.35f));
    }

    private float getValue(ImuChartStore.Point point, int i) {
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

    private void init() {
        int[] iArr = {R.color.chart_ax, R.color.chart_ay, R.color.chart_az, R.color.chart_gx, R.color.chart_gy, R.color.chart_gz};
        for (int i = 0; i < iArr.length; i++) {
            this.colors[i] = ContextCompat.getColor(getContext(), iArr[i]);
        }
        setMinimumHeight(dp(300));
        this.linePaint.setStyle(Paint.Style.STROKE);
        this.linePaint.setStrokeWidth(dpF(1.35f));
        this.linePaint.setStrokeCap(Paint.Cap.ROUND);
        this.linePaint.setStrokeJoin(Paint.Join.ROUND);
        this.gridPaint.setStyle(Paint.Style.STROKE);
        this.gridPaint.setStrokeWidth(dpF(0.7f));
        this.axisPaint.setStyle(Paint.Style.STROKE);
        this.axisPaint.setStrokeWidth(dpF(1.0f));
        this.textPaint.setTextSize(sp(11.0f));
        this.scaleDetector = new ScaleGestureDetector(getContext(), new ScaleGestureDetector.SimpleOnScaleGestureListener() { // from class: com.ssalab.logger.ui.report.ImuSignalChartView.1
            @Override // android.view.ScaleGestureDetector.SimpleOnScaleGestureListener, android.view.ScaleGestureDetector.OnScaleGestureListener
            public boolean onScale(ScaleGestureDetector scaleGestureDetector) {
                if (ImuSignalChartView.this.points == null || ImuSignalChartView.this.points.size() < 2) {
                    return false;
                }
                float f = ImuSignalChartView.this.zoomX;
                float fClamp = ImuSignalChartView.this.clamp(scaleGestureDetector.getScaleFactor() * f, 1.0f, ImuSignalChartView.MAX_ZOOM_X);
                if (Math.abs(fClamp - f) < 1.0E-4f) {
                    return true;
                }
                float fClamp2 = ImuSignalChartView.this.plot.width() > 0.0f ? ImuSignalChartView.this.clamp((scaleGestureDetector.getFocusX() - ImuSignalChartView.this.plot.left) / ImuSignalChartView.this.plot.width(), 0.0f, 1.0f) : 0.5f;
                float f2 = ImuSignalChartView.this.offsetX + (fClamp2 * (1.0f / f));
                ImuSignalChartView.this.zoomX = fClamp;
                ImuSignalChartView.this.offsetX = f2 - (fClamp2 * (1.0f / fClamp));
                ImuSignalChartView.this.clampOffset();
                ImuSignalChartView.this.invalidate();
                return true;
            }
        });
        this.gestureDetector = new GestureDetector(getContext(), new GestureDetector.SimpleOnGestureListener() { // from class: com.ssalab.logger.ui.report.ImuSignalChartView.2
            @Override // android.view.GestureDetector.SimpleOnGestureListener, android.view.GestureDetector.OnDoubleTapListener
            public boolean onDoubleTap(MotionEvent motionEvent) {
                ImuSignalChartView.this.resetViewport();
                return true;
            }

            @Override // android.view.GestureDetector.SimpleOnGestureListener, android.view.GestureDetector.OnGestureListener
            public boolean onDown(MotionEvent motionEvent) {
                return true;
            }

            @Override // android.view.GestureDetector.SimpleOnGestureListener, android.view.GestureDetector.OnGestureListener
            public boolean onScroll(MotionEvent motionEvent, MotionEvent motionEvent2, float f, float f2) {
                if (ImuSignalChartView.this.zoomX <= 1.0f || ImuSignalChartView.this.plot.width() <= 0.0f) {
                    return false;
                }
                float f3 = 1.0f / ImuSignalChartView.this.zoomX;
                ImuSignalChartView.this.offsetX += (f / ImuSignalChartView.this.plot.width()) * f3;
                ImuSignalChartView.this.clampOffset();
                ImuSignalChartView.this.invalidate();
                return true;
            }
        });
        setClickable(true);
    }

    private void lockPageScroll(boolean z) {
        for (ViewParent parent = getParent(); parent != null; parent = parent.getParent()) {
            parent.requestDisallowInterceptTouchEvent(z);
        }
    }

    private float sp(float f) {
        return getResources().getDisplayMetrics().scaledDensity * f;
    }

    @Override // android.view.View
    protected void onDetachedFromWindow() {
        lockPageScroll(false);
        super.onDetachedFromWindow();
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        int i;
        float[] fArr;
        super.onDraw(canvas);
        int color = ContextCompat.getColor(getContext(), R.color.text_secondary);
        int color2 = ContextCompat.getColor(getContext(), R.color.divider);
        this.textPaint.setColor(color);
        this.axisPaint.setColor(color);
        this.gridPaint.setColor(color2);
        float fDpF = dpF(82.0f);
        float width = getWidth() - dpF(14.0f);
        float fDpF2 = dpF(54.0f);
        this.plot.set(fDpF, fDpF2, width, getHeight() - dpF(48.0f));
        drawLegend(canvas, color);
        if (this.points == null || this.points.size() < 2 || this.plot.width() <= 0.0f || this.plot.height() <= 0.0f) {
            this.textPaint.setTextSize(sp(13.0f));
            canvas.drawText(AppText.t("Chưa có dữ liệu tín hiệu"), fDpF, dpF(30.0f) + fDpF2, this.textPaint);
            return;
        }
        int i2 = 0;
        float f = this.points.get(0).t;
        char c = 1;
        float f2 = this.points.get(this.points.size() - 1).t;
        float f3 = 1.0f;
        if (f2 <= f) {
            f2 = f + 1.0f;
        }
        clampOffset();
        float f4 = f2 - f;
        float f5 = 1.0f / this.zoomX;
        float f6 = f + (this.offsetX * f4);
        float f7 = f6 + (f5 * f4);
        float fMin = Float.POSITIVE_INFINITY;
        float fMax = Float.NEGATIVE_INFINITY;
        Iterator<ImuChartStore.Point> it = this.points.iterator();
        while (true) {
            i2 = i2;
            if (!it.hasNext()) {
                break;
            }
            c = c;
            ImuChartStore.Point next = it.next();
            f3 = f3;
            if (next.t >= f6 && next.t <= f7) {
                if (this.mode == 0) {
                    fArr = new float[3];
                    fArr[i2] = next.ax;
                    fArr[c] = next.ay;
                    fArr[2] = next.az;
                } else {
                    fArr = new float[3];
                    fArr[i2] = next.gx;
                    fArr[c] = next.gy;
                    fArr[2] = next.gz;
                }
                int length = fArr.length;
                for (int i3 = i2; i3 < length; i3++) {
                    float f8 = fArr[i3];
                    if (Float.isFinite(f8)) {
                        fMin = Math.min(fMin, f8);
                        fMax = Math.max(fMax, f8);
                    }
                }
            }
        }
        float f9 = f3;
        if (Float.isFinite(fMin) && Float.isFinite(fMax)) {
            if (Math.abs(fMax - fMin) < 0.001f) {
                fMin -= f9;
                fMax += f9;
            }
            float f10 = (fMax - fMin) * 0.08f;
            float f11 = fMin - f10;
            float f12 = fMax + f10;
            float f13 = 10.0f;
            this.textPaint.setTextSize(sp(10.0f));
            int i4 = 0;
            while (true) {
                i = 4;
                if (i4 > 4) {
                    break;
                }
                float fHeight = this.plot.top + ((this.plot.height() * i4) / 4.0f);
                int i5 = i4;
                canvas.drawLine(this.plot.left, fHeight, this.plot.right, fHeight, this.gridPaint);
                String str = String.format(Locale.getDefault(), "%.2f", Float.valueOf(f12 - (((f12 - f11) * i5) / 4.0f)));
                canvas.drawText(str, (this.plot.left - dpF(f13)) - this.textPaint.measureText(str), dpF(3.0f) + fHeight, this.textPaint);
                i4 = i5 + 1;
                color = color;
                f13 = 10.0f;
            }
            int i6 = 0;
            while (i6 <= i) {
                float fWidth = this.plot.left + ((this.plot.width() * i6) / 4.0f);
                int i7 = i;
                canvas.drawLine(fWidth, this.plot.top, fWidth, this.plot.bottom, this.gridPaint);
                String str2 = String.format(Locale.getDefault(), "%.1f", Float.valueOf(f6 + (((f7 - f6) * i6) / 4.0f)));
                canvas.drawText(str2, fWidth - (this.textPaint.measureText(str2) / 2.0f), this.plot.bottom + dpF(17.0f), this.textPaint);
                i6++;
                i = i7;
            }
            canvas.drawRect(this.plot, this.axisPaint);
            this.textPaint.setTextSize(sp(11.0f));
            String strT = AppText.t("Thời gian (s)");
            canvas.drawText(strT, this.plot.centerX() - (this.textPaint.measureText(strT) / 2.0f), getHeight() - dpF(6.0f), this.textPaint);
            String strT2 = this.mode == 0 ? AppText.t("Gia tốc (g)") : AppText.t("Vận tốc góc (rad/s)");
            this.textPaint.setTextSize(sp(10.0f));
            canvas.save();
            canvas.rotate(-90.0f, dpF(14.0f), this.plot.centerY());
            canvas.drawText(strT2, dpF(14.0f) - (this.textPaint.measureText(strT2) / 2.0f), this.plot.centerY() + dpF(3.0f), this.textPaint);
            canvas.restore();
            int i8 = this.mode == 0 ? i2 : 3;
            int i9 = i8 + 3;
            canvas.save();
            canvas.clipRect(this.plot);
            int i10 = i8;
            while (i10 < i9) {
                Path path = new Path();
                boolean z = true;
                String str3 = strT;
                Iterator<ImuChartStore.Point> it2 = this.points.iterator();
                while (it2.hasNext()) {
                    it2 = it2;
                    ImuChartStore.Point next2 = it2.next();
                    strT2 = strT2;
                    if (next2.t >= f6 && next2.t <= f7) {
                        float value = getValue(next2, i10);
                        float fWidth2 = this.plot.left + (((next2.t - f6) / (f7 - f6)) * this.plot.width());
                        float fHeight2 = this.plot.bottom - (((value - f11) / (f12 - f11)) * this.plot.height());
                        if (z) {
                            path.moveTo(fWidth2, fHeight2);
                            z = false;
                        } else {
                            path.lineTo(fWidth2, fHeight2);
                        }
                    }
                }
                this.linePaint.setColor(this.colors[i10]);
                canvas.drawPath(path, this.linePaint);
                i10++;
                strT = str3;
                strT2 = strT2;
            }
            canvas.restore();
        }
    }

    @Override // android.view.View
    public boolean onTouchEvent(MotionEvent motionEvent) {
        boolean z = false;
        if (motionEvent == null) {
            return false;
        }
        int actionMasked = motionEvent.getActionMasked();
        if (actionMasked != 1 && actionMasked != 3) {
            z = true;
        }
        lockPageScroll(z);
        if (this.scaleDetector != null) {
            this.scaleDetector.onTouchEvent(motionEvent);
        }
        if (this.gestureDetector != null) {
            this.gestureDetector.onTouchEvent(motionEvent);
        }
        if (actionMasked == 1) {
            performClick();
        }
        return true;
    }

    @Override // android.view.View
    public boolean performClick() {
        super.performClick();
        return true;
    }

    public void resetViewport() {
        this.zoomX = 1.0f;
        this.offsetX = 0.0f;
        invalidate();
    }

    public void setMode(int i) {
        this.mode = i;
        invalidate();
    }

    public void setPoints(List<ImuChartStore.Point> list) {
        this.points = list == null ? new ArrayList<>() : list;
        resetViewport();
    }
}
