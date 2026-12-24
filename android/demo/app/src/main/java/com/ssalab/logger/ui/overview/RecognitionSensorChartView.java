package com.ssalab.logger.ui.overview;

import android.content.Context;
import android.util.AttributeSet;
import android.graphics.*;
import android.view.View;
import androidx.core.content.ContextCompat;
import com.ssalab.logger.R;
import com.ssalab.logger.data.ImuSample;
import com.ssalab.logger.ui.ActivityPresentation;
import java.util.ArrayDeque;

/** Action band and sensor magnitudes on the same received timeline. */
public class RecognitionSensorChartView extends View {
    private static class Point {float t,a,g;String label;boolean green;}
    private final ArrayDeque<Point> points=new ArrayDeque<>();
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private float last=-1;
    public RecognitionSensorChartView(Context context,AttributeSet attrs){super(context,attrs);}
    public void clear(){points.clear();last=-1;invalidate();}
    public void append(float time,ImuSample sample,String label,boolean green){
        if(last>=0 && time<last)return;
        last=time;Point p=new Point();p.t=time;p.label=label;p.green=green;
        p.a=(float)Math.sqrt(sample.ax*sample.ax+sample.ay*sample.ay+sample.az*sample.az);
        p.g=(float)Math.sqrt(sample.gx*sample.gx+sample.gy*sample.gy+sample.gz*sample.gz);
        points.add(p);while(!points.isEmpty() && (time-points.peek().t>30 || points.size()>3200))points.remove();
        postInvalidateOnAnimation();
    }
    protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        float d=getResources().getDisplayMetrics().density;
        float left=8*d,right=getWidth()-8*d,top=54*d,bottom=getHeight()-25*d;
        if(right<=left || bottom<=top || points.isEmpty())return;
        paint.setTextSize(10*getResources().getDisplayMetrics().scaledDensity);
        paint.setColor(ContextCompat.getColor(getContext(),R.color.text_secondary));
        canvas.drawText(com.ssalab.logger.ui.AppText.t("Nhãn nhận diện / đoạn xanh: tương đồng"),left,12*d,paint);
        float end=points.peekLast().t,start=Math.max(0,end-30),span=Math.max(5,end-start);
        float maxA=0.001f,maxG=0.001f;
        for(Point p:points){maxA=Math.max(maxA,p.a);maxG=Math.max(maxG,p.g);}
        Point previous=null;float px=left,pa=bottom,pg=bottom,lastText=-1000;
        for(Point p:points){
            float x=left+(p.t-start)/span*(right-left);
            if(previous!=null){
                paint.setColor(ContextCompat.getColor(getContext(),previous.green?R.color.green_status:ActivityPresentation.forLabel(previous.label).color));
                canvas.drawRect(px,18*d,x+1,38*d,paint);
            }
            if((previous==null || !previous.label.equals(p.label)) && x-lastText>65*d){
                paint.setColor(ContextCompat.getColor(getContext(),R.color.text_primary));
                canvas.drawText(ActivityPresentation.forLabel(p.label).title(),x,50*d,paint);lastText=x;
            }
            float a=bottom-p.a/maxA*(bottom-top),g=bottom-p.g/maxG*(bottom-top);
            paint.setStrokeWidth(1.5f*d);
            if(previous!=null){
                paint.setColor(ContextCompat.getColor(getContext(),p.green?R.color.green_status:R.color.chart_ax));canvas.drawLine(px,pa,x,a,paint);
                paint.setColor(ContextCompat.getColor(getContext(),p.green?R.color.green_status:R.color.chart_gz));canvas.drawLine(px,pg,x,g,paint);
            }
            previous=p;px=x;pa=a;pg=g;
        }
        paint.setColor(ContextCompat.getColor(getContext(),R.color.text_secondary));
        canvas.drawText(com.ssalab.logger.ui.AppText.t("|a| cam · |g| tím · chuẩn hóa riêng · 30 giây"),left,getHeight()-7*d,paint);
    }
}
