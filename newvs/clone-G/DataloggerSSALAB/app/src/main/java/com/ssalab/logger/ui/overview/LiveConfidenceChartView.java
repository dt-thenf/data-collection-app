package com.ssalab.logger.ui.overview;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import androidx.core.content.ContextCompat;
import com.ssalab.logger.R;
import com.ssalab.logger.ui.AppText;
import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.Locale;

/* JADX INFO: loaded from: classes12.dex */
public class LiveConfidenceChartView extends View {
    private final Paint paint;
    private final ArrayDeque<float[]> samples;

    public LiveConfidenceChartView(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        this.samples = new ArrayDeque<>();
        this.paint = new Paint(1);
    }

    private int color(int i) {
        return ContextCompat.getColor(getContext(), i);
    }

    private float dp(float f) {
        return getResources().getDisplayMetrics().density * f;
    }

    private float sp(float f) {
        return getResources().getDisplayMetrics().scaledDensity * f;
    }

    public void append(float f, float f2) {
        if (Float.isNaN(f) || Float.isInfinite(f) || f < 0.0f || Float.isNaN(f2) || Float.isInfinite(f2) || f2 < 0.0f || f2 > 100.0f) {
            return;
        }
        this.samples.addLast(new float[]{f, f2});
        while (true) {
            if (this.samples.size() <= 300 && (this.samples.isEmpty() || f - this.samples.peekFirst()[0] <= 30.0f)) {
                break;
            } else {
                this.samples.removeFirst();
            }
        }
        setContentDescription(AppText.t("Độ tin cậy gần nhất ") + Math.round(f2) + AppText.t(" phần trăm. ") + this.samples.size() + AppText.t(" kết quả trên biểu đồ."));
        postInvalidateOnAnimation();
    }

    public void clear() {
        this.samples.clear();
        setContentDescription(AppText.t("Chưa có dữ liệu độ tin cậy"));
        invalidate();
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        float f;
        float f2;
        Path path;
        float f3;
        float f4;
        float f5;
        super.onDraw(canvas);
        float fSp = sp(34.0f);
        float fSp2 = sp(18.0f);
        float width = getWidth() - dp(10.0f);
        float height = getHeight() - sp(28.0f);
        if (width > fSp && height > fSp2) {
            this.paint.setShader(null);
            this.paint.setTextSize(sp(11.0f));
            this.paint.setStrokeWidth(dp(0.7f));
            this.paint.setStyle(Paint.Style.FILL);
            this.paint.setTextAlign(Paint.Align.LEFT);
            int i = 0;
            while (true) {
                f = 0.0f;
                if (i > 100) {
                    break;
                }
                float f6 = height - (((height - fSp2) * i) / 100.0f);
                this.paint.setColor(color(R.color.divider));
                canvas.drawLine(fSp, f6, width, f6, this.paint);
                this.paint.setColor(color(R.color.text_secondary));
                canvas.drawText(String.valueOf(i), 0.0f, sp(3.0f) + f6, this.paint);
                i += 25;
                width = width;
            }
            float f7 = width;
            float fMax = this.samples.isEmpty() ? 30.0f : Math.max(30.0f, this.samples.peekLast()[0]);
            float f8 = fMax - 30.0f;
            canvas.drawText(String.format(Locale.getDefault(), "%.0f s", Float.valueOf(f8)), fSp, height + sp(20.0f), this.paint);
            this.paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(String.format(Locale.getDefault(), "%.0f s", Float.valueOf(fMax)), f7, sp(20.0f) + height, this.paint);
            if (this.samples.isEmpty()) {
                this.paint.setTextAlign(Paint.Align.CENTER);
                this.paint.setTextSize(sp(13.0f));
                canvas.drawText(AppText.t("Chưa có kết quả"), (fSp + f7) / 2.0f, (fSp2 + height) / 2.0f, this.paint);
                return;
            }
            Path path2 = new Path();
            Iterator<float[]> it = this.samples.iterator();
            boolean z = true;
            float f9 = fSp;
            float f10 = height;
            float f11 = -1.0f;
            float f12 = fSp;
            while (true) {
                f2 = f;
                if (!it.hasNext()) {
                    break;
                }
                float[] next = it.next();
                float f13 = fSp + (((next[0] - f8) / 30.0f) * (f7 - fSp));
                float f14 = height - ((next[1] / 100.0f) * (height - fSp2));
                if (z) {
                    f9 = f13;
                    path2.moveTo(f13, f14);
                    z = false;
                } else if (next[0] - f11 > 5.0f) {
                    path2.moveTo(f13, f14);
                } else {
                    path2.lineTo(f13, f14);
                }
                f11 = next[0];
                f12 = f13;
                f10 = f14;
                f = f2;
            }
            float f15 = -1.0f;
            boolean z2 = true;
            for (float[] fArr : this.samples) {
                if (f15 >= f2 && fArr[0] - f15 > 5.0f) {
                    z2 = false;
                }
                f15 = fArr[0];
            }
            if (!z2 || this.samples.size() <= 1) {
                path = path2;
                f3 = 2.0f;
                f4 = f12;
                f5 = f10;
            } else {
                Path path3 = new Path(path2);
                path3.lineTo(f12, height);
                path3.lineTo(f9, height);
                path3.close();
                path = path2;
                f5 = f10;
                f4 = f12;
                f3 = 2.0f;
                this.paint.setShader(new LinearGradient(0.0f, fSp2, 0.0f, height, color(R.color.chart_area_top), color(R.color.chart_area_bottom), Shader.TileMode.CLAMP));
                this.paint.setStyle(Paint.Style.FILL);
                canvas.drawPath(path3, this.paint);
                this.paint.setShader(null);
            }
            this.paint.setColor(color(R.color.primary));
            this.paint.setStyle(Paint.Style.STROKE);
            this.paint.setStrokeWidth(dp(f3));
            this.paint.setStrokeJoin(Paint.Join.ROUND);
            canvas.drawPath(path, this.paint);
            this.paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(f4, f5, dp(3.0f), this.paint);
        }
    }

    public void restore(float[] fArr) {
        clear();
        if (fArr == null) {
            return;
        }
        for (int i = 0; i + 1 < fArr.length; i += 2) {
            append(fArr[i], fArr[i + 1]);
        }
    }

    public float[] snapshot() {
        float[] fArr = new float[this.samples.size() * 2];
        int i = 0;
        for (float[] fArr2 : this.samples) {
            int i2 = i + 1;
            fArr[i] = fArr2[0];
            i = i2 + 1;
            fArr[i2] = fArr2[1];
        }
        return fArr;
    }
}
