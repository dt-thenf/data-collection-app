package com.ssalab.logger.ui.overview;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import androidx.core.content.ContextCompat;
import com.ssalab.logger.R;
import java.util.ArrayDeque;
import java.util.Locale;

/** Event-driven plot: bounded history, actual sample positions and visible gaps. */
public class LiveConfidenceChartView extends View {
    private final ArrayDeque<float[]> samples = new ArrayDeque<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    public LiveConfidenceChartView(Context context, AttributeSet attrs) { super(context, attrs); }
    public void clear() { samples.clear(); setContentDescription(com.ssalab.logger.ui.AppText.t("Chưa có dữ liệu độ tin cậy")); invalidate(); }
    public void append(float seconds, float confidence) {
        if (Float.isNaN(seconds) || Float.isInfinite(seconds) || seconds<0 ||
            Float.isNaN(confidence) || Float.isInfinite(confidence) || confidence<0 || confidence>100) return;
        samples.addLast(new float[]{seconds, confidence});
        while(samples.size()>300 || (!samples.isEmpty() && seconds-samples.peekFirst()[0]>30)) samples.removeFirst();
        setContentDescription(com.ssalab.logger.ui.AppText.t("Độ tin cậy gần nhất ") + Math.round(confidence) + com.ssalab.logger.ui.AppText.t(" phần trăm. ") + samples.size() + com.ssalab.logger.ui.AppText.t(" kết quả trên biểu đồ."));
        postInvalidateOnAnimation();
    }
    public float[] snapshot() {
        float[] result=new float[samples.size()*2];int i=0;
        for(float[] p:samples){result[i++]=p[0];result[i++]=p[1];}
        return result;
    }
    public void restore(float[] points) {
        clear();if(points==null)return;
        for(int i=0;i+1<points.length;i+=2)append(points[i],points[i+1]);
    }
    private float dp(float n) { return n*getResources().getDisplayMetrics().density; }
    private float sp(float n) { return n*getResources().getDisplayMetrics().scaledDensity; }
    private int color(int id) {return ContextCompat.getColor(getContext(),id);}
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float left=sp(34), top=sp(18), right=getWidth()-dp(10), bottom=getHeight()-sp(28);
        if(right<=left || bottom<=top)return;
        paint.setShader(null);paint.setTextSize(sp(11));paint.setStrokeWidth(dp(0.7f));paint.setStyle(Paint.Style.FILL);paint.setTextAlign(Paint.Align.LEFT);
        for(int value=0;value<=100;value+=25) {
            float y=bottom-(bottom-top)*value/100f;
            paint.setColor(color(R.color.divider));canvas.drawLine(left,y,right,y,paint);
            paint.setColor(color(R.color.text_secondary));canvas.drawText(String.valueOf(value),0,y+sp(3),paint);
        }
        float end=samples.isEmpty()?30:Math.max(30,samples.peekLast()[0]),start=end-30;
        canvas.drawText(String.format(Locale.getDefault(),"%.0f s",start),left,bottom+sp(20),paint);
        paint.setTextAlign(Paint.Align.RIGHT);canvas.drawText(String.format(Locale.getDefault(),"%.0f s",end),right,bottom+sp(20),paint);
        if(samples.isEmpty()) {
            paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(sp(13));
            canvas.drawText(com.ssalab.logger.ui.AppText.t("Chưa có kết quả"),(left+right)/2,(top+bottom)/2,paint);return;
        }
        Path path=new Path();boolean first=true;float lastTime=-1,firstX=left,lastX=left,lastY=bottom;
        for(float[] sample:samples) {
            float x=left+(sample[0]-start)/30*(right-left),y=bottom-sample[1]/100*(bottom-top);
            if(first){firstX=x;path.moveTo(x,y);first=false;}
            else if(sample[0]-lastTime>5)path.moveTo(x,y);
            else path.lineTo(x,y);
            lastTime=sample[0];lastX=x;lastY=y;
        }
        // Subtle area only when the window contains no missing-data gap.
        boolean continuous=true;float previous=-1;
        for(float[] s:samples){if(previous>=0 && s[0]-previous>5)continuous=false;previous=s[0];}
        if(continuous && samples.size()>1) {
            Path area=new Path(path);area.lineTo(lastX,bottom);area.lineTo(firstX,bottom);area.close();
            paint.setShader(new LinearGradient(0,top,0,bottom,color(R.color.chart_area_top),color(R.color.chart_area_bottom),Shader.TileMode.CLAMP));
            paint.setStyle(Paint.Style.FILL);canvas.drawPath(area,paint);paint.setShader(null);
        }
        paint.setColor(color(R.color.primary));paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(2));paint.setStrokeJoin(Paint.Join.ROUND);canvas.drawPath(path,paint);
        paint.setStyle(Paint.Style.FILL);canvas.drawCircle(lastX,lastY,dp(3),paint);
    }
}
