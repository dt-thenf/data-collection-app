from pathlib import Path
import subprocess, shutil, tempfile, atexit
project=Path(__file__).resolve().parents[1]
root=Path(tempfile.mkdtemp(prefix='imu_checks_'))
atexit.register(shutil.rmtree, root, ignore_errors=True)
src=root/'src';src.mkdir(parents=True,exist_ok=True)
def put(name,body):
 p=src/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(body)
put('android/os/SystemClock.java','package android.os;public class SystemClock {public static long time;public static long elapsedRealtime(){return time;}}')
put('android/util/AttributeSet.java','package android.util; public interface AttributeSet {}')
put('android/util/DisplayMetrics.java','package android.util; public class DisplayMetrics { public static float fontScale=1; public float density=1, scaledDensity=fontScale; }')
put('android/content/res/Resources.java','package android.content.res; public class Resources {public android.util.DisplayMetrics getDisplayMetrics(){return new android.util.DisplayMetrics();}}')
put('android/content/Context.java','package android.content; public class Context {public android.content.res.Resources getResources(){return new android.content.res.Resources();}}')
put('android/view/View.java','''package android.view;
public class View {
 private final android.content.Context context; public static int width=300,height=150;public static final int VISIBLE=0;public int animationRequests;public boolean shown=true;
 public View(android.content.Context c,android.util.AttributeSet a){context=c;}
 public android.content.Context getContext(){return context;}
 public android.content.res.Resources getResources(){return context.getResources();}
 public int getWidth(){return width;} public int getHeight(){return height;}
 public int invalidations;public void invalidate(){invalidations++;}public void onWindowFocusChanged(boolean focused){}public void postInvalidateOnAnimation(){animationRequests++;}public boolean isShown(){return shown;}public int getWindowVisibility(){return VISIBLE;} public void setContentDescription(String s){}
 protected void onDraw(android.graphics.Canvas canvas){}
}''')
put('android/graphics/Typeface.java','package android.graphics; public class Typeface {public static final Typeface DEFAULT=new Typeface();public static Typeface create(String n,int s){return DEFAULT;}}')
put('android/graphics/Paint.java','''package android.graphics;public class Paint {
 public static final int ANTI_ALIAS_FLAG=1;public enum Style {FILL,STROKE}public enum Align {LEFT,RIGHT,CENTER}public enum Join {ROUND}
 public int color;public Paint(int f){}public void setColor(int c){color=c;}public void setStyle(Style s){}
 public float textSize; public void setTextSize(float s){textSize=s;} public float measureText(String s){return s.length()*textSize*.52f;}public void setTextAlign(Align a){}public void setTypeface(Typeface t){}
 public void setStrokeWidth(float w){}public void setStrokeJoin(Join j){}
}''')
put('android/graphics/Path.java','''package android.graphics;import java.util.*;public class Path {
 public final List<float[]> vertices=new ArrayList<>();public void reset(){vertices.clear();}public void rewind(){vertices.clear();}
 public void moveTo(float x,float y){vertices.add(new float[]{x,y});}public void lineTo(float x,float y){vertices.add(new float[]{x,y});}
}''')
put('android/graphics/Canvas.java','''package android.graphics;import java.util.*;public class Canvas {
 float tx,ty;final java.util.Stack<float[]> stack=new java.util.Stack<>();
 public final List<String> texts=new ArrayList<>(); public final List<Float> textY=new ArrayList<>(); public final List<List<float[]>> paths=new ArrayList<>();
 public void drawText(String s,float x,float y,Paint p){check(x,y);texts.add(s);textY.add(y);}public void drawCircle(float x,float y,float r,Paint p){check(x,y);}
 public void drawLine(float x,float y,float x2,float y2,Paint p){check(x,y);check(x2,y2);}
 public void drawPath(Path p,Paint paint){List<float[]> copy=new ArrayList<>();for(float[] v:p.vertices){check(v[0],v[1]);copy.add(new float[]{v[0]+tx,v[1]+ty});}paths.add(copy);}
 public void save(){stack.push(new float[]{tx,ty});}public void restore(){float[] t=stack.pop();tx=t[0];ty=t[1];}public void translate(float x,float y){tx+=x;ty+=y;}public void clipRect(float a,float b,float c,float d){}
 private void check(float x,float y){if(!Float.isFinite(x)||!Float.isFinite(y))throw new AssertionError("Non-finite canvas coordinate");}
}''')
put('androidx/core/content/ContextCompat.java','package androidx.core.content;public class ContextCompat {public static int getColor(android.content.Context c,int id){return id;}}')
put('com/ssalab/logger/ui/AppText.java','package com.ssalab.logger.ui; public class AppText {public static String t(String s){return s;}}')
put('com/ssalab/logger/R.java','package com.ssalab.logger;public class R {public static class color {public static final int chart_ax=1,chart_ay=2,chart_az=3,chart_gx=4,chart_gy=5,chart_gz=6,text_secondary=7,text_primary=8,divider=9;}}')
put('com/ssalab/logger/data/ImuChartStore.java','''package com.ssalab.logger.data;public class ImuChartStore {public static class Point {public float t,ax,ay,az,gx,gy,gz;public Point(float t,float a,float b,float c,float d,float e,float f){this.t=t;ax=a;ay=b;az=c;gx=d;gy=e;gz=f;}}}''')
copy=src/'com/ssalab/logger/ui/overview/LiveImuChartView.java';copy.parent.mkdir(parents=True,exist_ok=True);shutil.copyfile(project/'app/src/main/java/com/ssalab/logger/ui/overview/LiveImuChartView.java',copy)
shutil.copyfile(project/'app/src/main/java/com/ssalab/logger/ui/overview/LiveImuBuffer.java',src/'com/ssalab/logger/ui/overview/LiveImuBuffer.java')
shutil.copyfile(project/'app/src/main/java/com/ssalab/logger/ui/overview/StableAxisScale.java',src/'com/ssalab/logger/ui/overview/StableAxisScale.java')
shutil.copyfile(project/'app/src/main/java/com/ssalab/logger/ui/overview/LiveChartClock.java',src/'com/ssalab/logger/ui/overview/LiveChartClock.java')
put('com/ssalab/logger/ui/overview/LiveImuTest.java','''package com.ssalab.logger.ui.overview;
import java.util.*;import android.graphics.Canvas;import com.ssalab.logger.data.ImuChartStore.Point;
public class LiveImuTest {
 static void expect(boolean value,String why){if(!value)throw new AssertionError(why);}
 static Canvas draw(LiveImuChartView v){Canvas c=new Canvas();v.onDraw(c);return c;}
 public static void main(String[] args){
 LiveImuChartView v=new LiveImuChartView(new android.content.Context(),null);
 Canvas c=draw(v);expect(c.paths.isEmpty(),"Empty state must not create traces");
 expect(Collections.frequency(c.texts,"Chờ dữ liệu cảm biến")==2,"Both empty panels must be visible");
 v.setPoints(Arrays.asList(new Point(1,1,0,-1,100,0,-100),new Point(2,-1,0,1,-100,0,100)));
 c=draw(v);expect(c.paths.size()==6,"Combined mode must draw six traces");
 for(int i=0;i<3;i++)for(int k=0;k<2;k++)expect(c.paths.get(i).get(k)[0]==c.paths.get(i+3).get(k)[0],"Acc/Gyro must share exact time positions");
 float a=Math.abs(c.paths.get(0).get(1)[1]-c.paths.get(0).get(0)[1]);
 float g=Math.abs(c.paths.get(3).get(1)[1]-c.paths.get(3).get(0)[1]);
 expect(Math.abs(a-g)<0.01,"Different sensor magnitudes need independent scales");
 v.setMode(LiveImuChartView.MODE_ACCEL);expect(draw(v).paths.size()==3,"Accel mode must contain three traces");
 v.setMode(LiveImuChartView.MODE_GYRO);expect(draw(v).paths.size()==3,"Gyro mode must contain three traces");
 v.setMode(LiveImuChartView.MODE_BOTH);
 v.setPoints(Arrays.asList(new Point(11,0,0,0,0,0,0)));expect(draw(v).paths.size()==6,"Zero/single sample must render safely");
 v.setPoints(Arrays.asList(new Point(1,1,1,1,2,2,2),new Point(20,1,1,1,2,2,2)));
 c=draw(v);for(List<float[]> path:c.paths)expect(path.size()==1,"Expired samples must leave both panels together");
 v.setPoints(Arrays.asList(new Point(21,Float.MAX_VALUE,0,0,Float.MAX_VALUE,0,0)));draw(v);
 android.view.View.width=240;android.view.View.height=140;draw(v);
 android.util.DisplayMetrics.fontScale=2;android.view.View.width=300;android.view.View.height=320;
 c=draw(v);expect(c.paths.size()==6,"Both plots must remain visible with large text");
 expect(c.texts.stream().anyMatch(t->t.startsWith("X ")) && c.texts.stream().anyMatch(t->t.startsWith("Z ")),"Live readings for X/Y/Z remain visible with large text");
 LiveImuBuffer ring=new LiveImuBuffer();
 for(int n=0;n<100000;n++)ring.add(new Point(n/1000f,n,-n,n+2,n+3,n+4,n+5));
 expect(ring.size()==2048,"High-rate long sessions must stay bounded to 2048 samples");
 expect(ring.get(0).ax==97952 && ring.get(2047).ax==99999,"Ring wrap must retain samples in chronological order");
 expect(ring.get(2047).gz==100004,"Ring must preserve all six axes");
 Object[] snapshot=ring.toArray();expect(((Point)snapshot[0]).ax==97952,"Snapshots must retain ring ordering");
 expect(!ring.add(new Point(0,1,1,1,1,1,1)),"Reject out-of-order timestamps");
 expect(!ring.add(new Point(Float.NaN,1,1,1,1,1,1)),"Reject non-finite time");
 expect(!ring.add(new Point(1001,Float.NaN,1,1,1,1,1)),"Reject non-finite sensor values");
 expect(ring.size()==2048,"Rejected packets must not corrupt the buffer");
 ring.add(new Point(1020,1,1,1,1,1,1));expect(ring.size()==1,"Prune old window after a gap");
 ring.clear();expect(ring.isEmpty(),"New sessions must start empty");
 for(int n=0;n<=2000;n++)ring.add(new Point(n/200f,0,0,0,0,0,0));
 expect(ring.size()==2001 && ring.get(0).t==0 && ring.get(2000).t==10,"Full ten-second history fits at 200 Hz");
 ring.clear();
 ring.add(new Point(0,0,0,0,0,0,0));ring.add(new Point(10,1,1,1,1,1,1));
 expect(ring.size()==2,"Exact ten-second boundary stays included");
 ring.add(new Point(10.01f,2,2,2,2,2,2));expect(ring.size()==2 && ring.get(0).t==10,"Expire samples beyond ten seconds");
 ring.clear();v.setPoints(ring);
 ring.add(new Point(0,0,0,0,0,0,0));draw(v);
 ring.add(new Point(.02f,9,-9,9,90,-90,90));
 c=draw(v);expect(c.paths.size()==6,"Next draw must include all axes after a 20-ms arrival");
 for(List<float[]> path:c.paths)expect(path.size()==2,"Latest shake spike must appear without a delayed snapshot");
 ring.add(new Point(.04f,0,0,0,0,0,0));
 c=draw(v);for(List<float[]> path:c.paths)expect(path.size()==3,"Final sample must not wait for another packet");
 // Scrolling starts in the first ten seconds, not only after the window fills.
 LiveChartClock early=new LiveChartClock();early.update(1000,0,true,1000);
 expect(early.endSeconds(1500,.5f)==.5f,"Live viewport follows the first sensor sample immediately");
 expect(early.endSeconds(1516,.5f)>.5f,"Early session scrolls between packets too");
 // A stream at 50 Hz must still scroll at every display tick between arrivals.
 android.util.DisplayMetrics.fontScale=1;android.view.View.width=400;android.view.View.height=300;
 v=new LiveImuChartView(new android.content.Context(),null);ring.clear();
 ring.add(new Point(11.9f,0,0,0,0,0,0));ring.add(new Point(12f,7,-7,3,70,-70,30));v.setPoints(ring);
 android.os.SystemClock.time=12000;v.setPlayback(0,12000,true,true);c=draw(v);
 float x0=c.paths.get(0).get(1)[0];int builds=v.traceBuildCount;int scans=v.rangeScanCount;
 android.os.SystemClock.time=12016;Canvas next=draw(v);
 float x1=next.paths.get(0).get(1)[0];expect(x1<x0,"Time axis advances between BLE arrivals");
 android.os.SystemClock.time=12032;float x2=draw(v).paths.get(0).get(1)[0];
 expect(Math.abs((x0-x1)-(x1-x2))<0.002f,"Equal frame intervals produce equal scrolling steps");
 expect(v.traceBuildCount==builds,"Vsync scrolling reuses the same six paths without rebuilding geometry");
 expect(v.rangeScanCount==scans,"Between packets cached sensor ranges avoid rescanning the ring on every frame");
 expect(next.paths.get(0).size()==2,"Animation never invents sensor samples");
 expect(v.animationRequests>0,"Visible active chart requests the next display frame");
 int beforePopup=v.animationRequests, dirty=v.invalidations;
 v.onWindowFocusChanged(false);v.setPoints(ring);draw(v);
 expect(v.animationRequests==beforePopup && v.invalidations==dirty,"Modal overlay pauses animation and per-packet invalidation");
 v.onWindowFocusChanged(true);draw(v);
 expect(v.invalidations>dirty && v.animationRequests>beforePopup,"Closing the modal redraws current samples and resumes animation");
 int requests=v.animationRequests;v.setPlayback(0,12032,true,false);draw(v);
 expect(v.animationRequests==requests,"Hidden/background chart cannot run an animation loop");
 v.setPlayback(0,12032,false,true);float frozen=draw(v).paths.get(0).get(1)[0];
 android.os.SystemClock.time=14000;expect(draw(v).paths.get(0).get(1)[0]==frozen,"Stop freezes the final viewport");
 // A whole burst before the next frame updates geometry once per panel, retaining extrema.
 android.os.SystemClock.time=15000;v.setPlayback(0,15000,true,true);builds=v.traceBuildCount;
 for(int n=1;n<=100;n++){ring.add(new Point(12+n/100f,n==50?500:0,0,0,n==51?5000:0,0,0));v.setPoints(ring);}
 c=draw(v);expect(v.traceBuildCount==builds+2,"100 arrivals before a frame rebuild only two panel caches");
 expect(ring.size()==102,"The raw buffer retains every burst sample");
 for(List<float[]> path:c.paths)expect(path.size()<=102,"Pixel envelope adds no synthetic vertices");
 // Dense alternating spikes in a narrow viewport must keep both extrema, in chronological order.
 ring.clear();for(int n=0;n<2001;n++)ring.add(new Point(n/200f,n==1000?500:n==1001?-500:0,0,0,n==1002?5000:n==1003?-5000:0,0,0));
 android.view.View.width=240;v=new LiveImuChartView(new android.content.Context(),null);v.setPoints(ring);
 c=draw(v);expect(c.paths.get(0).size()<1000,"Dense samples reduce actual path work at screen resolution");
 for(int axis:new int[]{0,3}) {
  List<float[]> path=c.paths.get(axis);float zero=path.get(0)[1];float min=zero,max=zero,previous=-Float.MAX_VALUE;
  for(float[] xy:path){min=Math.min(min,xy[1]);max=Math.max(max,xy[1]);expect(xy[0]>=previous,"Envelope keeps chronological x order");previous=xy[0];}
  expect(zero-min>20 && max-zero>20,"Positive and negative shake peaks survive pixel reduction on both sensors");
  expect(Math.abs((zero-min)-(max-zero))<.001f,"Symmetric raw peaks retain their magnitudes");
 }
 System.out.println("PASS: Vsync clock, uniform scrolling, cached geometry, burst peaks, no synthetic samples, stop/background lifecycle");
 System.out.println("PASS: bounded ring, wrap/order/snapshot, invalid packets, time expiry, latest spike and final sample");
 System.out.println("PASS: large-font stacked legends, empty, six traces, shared timeline, separate scales, individual modes, zero/single sample, expired samples, extreme values, compact viewport");
 }
}''')
classes=root/'classes';classes.mkdir(exist_ok=True)
cmd=['java','com.sun.tools.javac.Main','-d',str(classes)]+[str(p) for p in src.rglob('*.java')]
subprocess.run(cmd,check=True)
subprocess.run(['java','-cp',str(classes),'com.ssalab.logger.ui.overview.LiveImuTest'],check=True)
