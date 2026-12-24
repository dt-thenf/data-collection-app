"""Compile and exercise the real player against controlled Android graphics boundaries.
Requires Python 3 and JDK 17; this is not a device or APK build.
"""
from pathlib import Path
import subprocess,tempfile
ROOT=Path(__file__).resolve().parents[1]
stubs={
'android/content/res/ColorStateList.java':'''package android.content.res; public class ColorStateList {int color;public ColorStateList(int c){color=c;}public static ColorStateList valueOf(int c){return new ColorStateList(c);}public int getColorForState(int[]s,int d){return color;}public int getDefaultColor(){return color;}public boolean isStateful(){return false;}}''',
'android/content/res/Resources.java':'''package android.content.res;public class Resources {public String getResourceEntryName(int id){return names[id-1];}public static String[] names={"ic_action_walking","ic_action_standing","ic_action_lying","ic_action_sitting","ic_action_running","ic_action_bent","ic_action_lowcrawl","ic_action_crawl","ic_action_falling","ic_action_jumping","ic_action_climbing","ic_action_recognition","ic_action_transition","ic_action_missing"};}''',
'android/content/res/AssetManager.java':'''package android.content.res;public class AssetManager {public static int opens;public java.io.InputStream open(String s)throws java.io.IOException {if(!s.startsWith("action_people/")||s.contains("missing"))throw new java.io.IOException();opens++;return new java.io.ByteArrayInputStream(new byte[]{1});}}''',
'android/content/Context.java':'''package android.content;public class Context {public android.content.res.AssetManager getAssets(){return new android.content.res.AssetManager();}}''',
'android/graphics/Bitmap.java':'''package android.graphics;public class Bitmap {public enum Config {ARGB_8888}public int getWidth(){return 1024;}public int getHeight(){return 512;}public int getAllocationByteCount(){return 1024*512*4;}}''',
'android/graphics/BitmapFactory.java':'''package android.graphics;public class BitmapFactory {public static class Options {public boolean inJustDecodeBounds;public int outWidth,outHeight,inSampleSize;public Bitmap.Config inPreferredConfig;}public static Bitmap decodeStream(java.io.InputStream s,Object r,Options o){o.outWidth=1024;o.outHeight=512;return o.inJustDecodeBounds?null:new Bitmap();}}''',
'android/graphics/Rect.java':'''package android.graphics;public class Rect {public int left,top,right,bottom;public Rect(){}public Rect(int l,int t,int r,int b){set(l,t,r,b);}public void set(int l,int t,int r,int b){left=l;top=t;right=r;bottom=b;}public int width(){return right-left;}public int height(){return bottom-top;}public boolean isEmpty(){return width()<=0||height()<=0;}}''',
'android/graphics/ColorFilter.java':'package android.graphics;public class ColorFilter {}',
'android/graphics/PorterDuff.java':'package android.graphics;public class PorterDuff {public enum Mode {SRC_IN}}',
'android/graphics/PorterDuffColorFilter.java':'package android.graphics;public class PorterDuffColorFilter extends ColorFilter {public PorterDuffColorFilter(int c,PorterDuff.Mode m){}}',
'android/graphics/Paint.java':'''package android.graphics;public class Paint {public static final int ANTI_ALIAS_FLAG=1,FILTER_BITMAP_FLAG=2;public int alpha=255;public ColorFilter filter;public Paint(int f){}public void setAlpha(int n){alpha=n;}public void setColorFilter(ColorFilter f){filter=f;}}''',
'android/graphics/Canvas.java':'''package android.graphics;public class Canvas {public int draws;public Rect source,destination;public Paint paint;public void drawBitmap(Bitmap b,Rect s,Rect d,Paint p){draws++;source=new Rect(s.left,s.top,s.right,s.bottom);destination=new Rect(d.left,d.top,d.right,d.bottom);paint=p;}public int save(){return 0;}public void translate(float x,float y){}public void scale(float x,float y){}public void restoreToCount(int n){}}''',
'android/graphics/Movie.java':'''package android.graphics;public class Movie {public static Movie decodeStream(java.io.InputStream s){return null;}public int width(){return 240;}public int height(){return 240;}public int duration(){return 1000;}public void setTime(int n){}public void draw(Canvas c,float x,float y,Paint p){}}''',
'android/graphics/PixelFormat.java':'package android.graphics;public class PixelFormat {public static final int TRANSLUCENT=-3;}',
'android/graphics/drawable/Drawable.java':'''package android.graphics.drawable;public abstract class Drawable {private android.graphics.Rect bounds=new android.graphics.Rect();private boolean visible=true;public abstract void draw(android.graphics.Canvas c);public abstract void setAlpha(int a);public abstract void setColorFilter(android.graphics.ColorFilter f);public abstract int getOpacity();public void setTintList(android.content.res.ColorStateList c){}public android.graphics.Rect getBounds(){return bounds;}public void setBounds(int l,int t,int r,int b){bounds.set(l,t,r,b);}public boolean isVisible(){return visible;}public boolean setVisible(boolean v,boolean restart){visible=v;return true;}public void invalidateSelf(){}public int[] getState(){return new int[0];}protected boolean onStateChange(int[] s){return false;}public boolean isStateful(){return false;}public int getIntrinsicWidth(){return -1;}public int getIntrinsicHeight(){return -1;}}''',
'android/os/SystemClock.java':'package android.os;public class SystemClock {public static long now;public static long uptimeMillis(){return now;}}',
'android/util/LruCache.java':'''package android.util;public class LruCache<K,V>{java.util.Map<K,V> m=new java.util.HashMap<>();public LruCache(int n){}protected int sizeOf(K k,V v){return 1;}public V get(K k){return m.get(k);}public V put(K k,V v){return m.put(k,v);}}''',
'android/view/View.java':'package android.view;public class View {public static final int VISIBLE=0,LAYER_TYPE_NONE=0,LAYER_TYPE_SOFTWARE=1;}',
'android/widget/ImageView.java':'''package android.widget;public class ImageView extends android.view.View {public android.graphics.drawable.Drawable drawable;public boolean shown=true;public int window=0,posts,resource,layer;public android.content.res.ColorStateList tint;public android.content.Context getContext(){return new android.content.Context();}public android.content.res.Resources getResources(){return new android.content.res.Resources();}public android.graphics.drawable.Drawable getDrawable(){return drawable;}public void setImageDrawable(android.graphics.drawable.Drawable d){drawable=d;d.setTintList(tint);}public void setImageTintList(android.content.res.ColorStateList c){tint=c;if(drawable!=null)drawable.setTintList(c);}public void setLayerType(int l,Object p){layer=l;}public boolean isShown(){return shown;}public int getWindowVisibility(){return window;}public void postInvalidateDelayed(long ms){posts++;}public void setImageResource(int n){resource=n;drawable=null;}}''',
'androidx/core/content/ContextCompat.java':'package androidx.core.content;public class ContextCompat {public static int getColor(android.content.Context c,int n){return n;}}',
'com/ssalab/logger/R.java':'package com.ssalab.logger;public class R {public static class color {public static int text_primary=1;}}',
'com/ssalab/logger/ui/ActivityPresentation.java':'''package com.ssalab.logger.ui;public class ActivityPresentation {public static class Item {public int icon,color;}public static java.util.List<Item> activities(){return java.util.Collections.emptyList();}}''',
'com/ssalab/logger/ui/PersonAnimationTest.java':'''package com.ssalab.logger.ui;
import android.widget.ImageView;import android.graphics.*;import android.graphics.drawable.Drawable;import android.os.SystemClock;
public class PersonAnimationTest {
 static int checks;static void ok(boolean b,String message){checks++;if(!b)throw new AssertionError(message);}
 public static void main(String[] args){
  for(int id=1;id<=13;id++){
   SystemClock.now=0;ImageView v=new ImageView();v.setImageTintList(android.content.res.ColorStateList.valueOf(123));AnimatedActionIcon.show(v,id);
   Drawable d=v.getDrawable();ok(d!=null&&d.getIntrinsicWidth()==256&&d.getIntrinsicHeight()==256,"Person for action "+id);ok(v.tint==null&&v.layer==0,"Full color and hardware canvas");
   d.setBounds(0,0,240,180);Canvas c=new Canvas();d.draw(c);ok(c.source.left==0&&c.source.top==0,"Starts at frame zero");ok(c.destination.left==30&&c.destination.width()==180,"FitCenter preserves proportions");
   d.setTintList(android.content.res.ColorStateList.valueOf(456));d.setColorFilter(new ColorFilter());d.setAlpha(90);d.draw(c);ok(c.paint.filter==null&&c.paint.alpha==90,"Ignore tint, preserve alpha");
   int opens=android.content.res.AssetManager.opens;SystemClock.now=200;AnimatedActionIcon.show(v,id);ok(v.getDrawable()==d&&android.content.res.AssetManager.opens==opens,"Rebind keeps clock and sheet");
   ImageView other=new ImageView();AnimatedActionIcon.show(other,id);ok(other.getDrawable()!=d&&android.content.res.AssetManager.opens==opens,"Independent drawable uses cached sheet");
   int posts=v.posts,draws=c.draws;v.shown=false;d.draw(c);ok(v.posts==posts&&c.draws==draws,"No redraw while hidden");v.shown=true;v.window=8;d.draw(c);ok(v.posts==posts,"No redraw when window hidden");v.window=0;d.setVisible(false,false);d.draw(c);ok(v.posts==posts,"Invisible drawable stops");
  }
  SystemClock.now=0;ImageView run=new ImageView();AnimatedActionIcon.show(run,5);Drawable d=run.getDrawable();d.setBounds(0,0,256,256);Canvas c=new Canvas();
  for(int f=0;f<8;f++){SystemClock.now=f*85;d.draw(c);ok(c.source.left==(f%4)*256&&c.source.top==(f/4)*256,"Frame selection "+f);}SystemClock.now=680;d.draw(c);ok(c.source.left==0&&c.source.top==0,"Cycle wraps");
  SystemClock.now=0;ImageView fall=new ImageView();AnimatedActionIcon.show(fall,9);d=fall.getDrawable();d.setBounds(0,0,256,256);SystemClock.now=1500;d.draw(c);ok(c.source.left==768&&c.source.top==256,"Fall holds final pose");SystemClock.now=1820;d.draw(c);ok(c.source.left==0&&c.source.top==0,"Fall reset after dwell");
  for(int id=14;id<=14;id++){ImageView v=new ImageView();AnimatedActionIcon.show(v,id);ok(v.resource==id,"Unknown resource fallback retained");}
  System.out.println("PASS: "+checks+" animation checks (11 actions + waiting/transition, full color, clocks, caching, frames, hidden views, fallback)");
 }
}'''
}
with tempfile.TemporaryDirectory(prefix='person_animation_') as tmp:
 root=Path(tmp)
 for name,code in stubs.items():
  p=root/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(code)
 sources=list(root.rglob('*.java'))+[ROOT/'app/src/main/java/com/ssalab/logger/ui/AnimatedActionIcon.java']
 subprocess.run(['java','com.sun.tools.javac.Main','-encoding','UTF-8','-d',str(root/'classes'),*map(str,sources)],check=True)
 subprocess.run(['java','-cp',str(root/'classes'),'com.ssalab.logger.ui.PersonAnimationTest'],check=True)
