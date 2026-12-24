package com.ssalab.logger.ui.overview;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import androidx.core.content.ContextCompat;
import com.ssalab.logger.R;
import com.ssalab.logger.data.ImuSample;
import com.ssalab.logger.ui.ActivityPresentation;
import com.ssalab.logger.ui.AppText;
import java.util.ArrayDeque;

/* JADX INFO: loaded from: classes12.dex */
public class RecognitionSensorChartView extends View {
    private float last;
    private final Paint paint;
    private final ArrayDeque<Point> points;

    private static class Point {
        float a;
        float g;
        boolean green;
        String label;
        float t;

        private Point() {
        }
    }

    public RecognitionSensorChartView(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        this.points = new ArrayDeque<>();
        this.paint = new Paint(1);
        this.last = -1.0f;
    }

    public void append(float f, ImuSample imuSample, String str, boolean z) {
        if (this.last < 0.0f || f >= this.last) {
            this.last = f;
            Point point = new Point();
            point.t = f;
            point.label = str;
            point.green = z;
            point.a = (float) Math.sqrt((imuSample.ax * imuSample.ax) + (imuSample.ay * imuSample.ay) + (imuSample.az * imuSample.az));
            point.g = (float) Math.sqrt((imuSample.gx * imuSample.gx) + (imuSample.gy * imuSample.gy) + (imuSample.gz * imuSample.gz));
            this.points.add(point);
            while (!this.points.isEmpty() && (f - this.points.peek().t > 30.0f || this.points.size() > 3200)) {
                this.points.remove();
            }
            postInvalidateOnAnimation();
        }
    }

    public void clear() {
        this.points.clear();
        this.last = -1.0f;
        invalidate();
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        float f;
        Point point;
        float f2;
        Canvas canvas2;
        float f3;
        super.onDraw(canvas);
        float f4 = getResources().getDisplayMetrics().density;
        float f5 = f4 * 8.0f;
        float width = getWidth() - (8.0f * f4);
        float f6 = f4 * 54.0f;
        float height = getHeight() - (25.0f * f4);
        if (width <= f5 || height <= f6) {
            return;
        }
        if (this.points.isEmpty()) {
            return;
        }
        this.paint.setTextSize(getResources().getDisplayMetrics().scaledDensity * 10.0f);
        this.paint.setColor(ContextCompat.getColor(getContext(), R.color.text_secondary));
        canvas.drawText(AppText.t("Nhãn nhận diện / đoạn xanh: tương đồng"), f5, 12.0f * f4, this.paint);
        float f7 = this.points.peekLast().t;
        float fMax = Math.max(0.0f, f7 - 30.0f);
        float fMax2 = Math.max(5.0f, f7 - fMax);
        float fMax3 = 0.001f;
        float fMax4 = 0.001f;
        for (Point point2 : this.points) {
            fMax3 = Math.max(fMax3, point2.a);
            fMax4 = Math.max(fMax4, point2.g);
        }
        float f8 = f5;
        Point point3 = null;
        float f9 = height;
        float f10 = -1000.0f;
        float f11 = height;
        for (Point point4 : this.points) {
            float f12 = (((point4.t - fMax) / fMax2) * (width - f5)) + f5;
            if (point3 != null) {
                this.paint.setColor(ContextCompat.getColor(getContext(), point3.green ? R.color.green_status : ActivityPresentation.forLabel(point3.label).color));
                f = f8;
                f2 = f12;
                point = point4;
                canvas2 = canvas;
                canvas2.drawRect(f, f4 * 18.0f, 1.0f + f12, 38.0f * f4, this.paint);
            } else {
                f = f8;
                point = point4;
                f2 = f12;
                canvas2 = canvas;
            }
            if ((point3 == null || !point3.label.equals(point.label)) && f2 - f10 > 65.0f * f4) {
                this.paint.setColor(ContextCompat.getColor(getContext(), R.color.text_primary));
                canvas2.drawText(ActivityPresentation.forLabel(point.label).title(), f2, 50.0f * f4, this.paint);
                f10 = f2;
            }
            f11 = height - ((point.a / fMax3) * (height - f6));
            float f13 = height - ((point.g / fMax4) * (height - f6));
            this.paint.setStrokeWidth(1.5f * f4);
            if (point3 != null) {
                this.paint.setColor(ContextCompat.getColor(getContext(), point.green ? R.color.green_status : R.color.chart_ax));
                f8 = f2;
                canvas2.drawLine(f, f11, f8, f11, this.paint);
                this.paint.setColor(ContextCompat.getColor(getContext(), point.green ? R.color.green_status : R.color.chart_gz));
                f3 = f13;
                canvas.drawLine(f, f9, f8, f3, this.paint);
            } else {
                f8 = f2;
                f3 = f13;
            }
            f9 = f3;
            point3 = point;
            fMax4 = fMax4;
            f4 = f4;
            width = width;
            f6 = f6;
        }
        this.paint.setColor(ContextCompat.getColor(getContext(), R.color.text_secondary));
        canvas.drawText(AppText.t("|a| cam · |g| tím · chuẩn hóa riêng · 30 giây"), f5, getHeight() - (7.0f * f4), this.paint);
    }
}
