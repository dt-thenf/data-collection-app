"""Actual UI mapping/adapters/dialog launcher with a controlled Android boundary; no device rendering."""
from pathlib import Path
import subprocess,tempfile,re
project=Path(__file__).resolve().parents[1]/'app/src/main/java/com/ssalab/logger'
stubs={
'android/content/res/ColorStateList.java':'package android.content.res;public class ColorStateList {public static ColorStateList valueOf(int n){return new ColorStateList();}}',
'androidx/annotation/NonNull.java':'package androidx.annotation;public @interface NonNull {}',
'android/content/Context.java':'package android.content;public class Context {}',
'android/content/ContextWrapper.java':'package android.content;public class ContextWrapper extends Context {private final Context base;public ContextWrapper(Context c){base=c;}public Context getBaseContext(){return base;}}',
'android/view/View.java':'''package android.view;public class View {
 public static final int VISIBLE=0,GONE=8;public int visibility=VISIBLE,background;public OnClickListener click;
 public static final java.util.Queue<Runnable> pending=new java.util.ArrayDeque<>();
 public android.content.Context getContext(){return new android.content.Context();}
 public void post(Runnable r){pending.add(r);}public static void drain(){while(!pending.isEmpty())pending.remove().run();}
 public interface OnClickListener {void onClick(View v);}public void setOnClickListener(OnClickListener l){click=l;}public void performClick(){click.onClick(this);}
 public void setVisibility(int v){visibility=v;}public void setBackgroundResource(int r){background=r;}
}''',
'android/view/ViewGroup.java':'package android.view;public class ViewGroup extends View {}',
'android/view/Window.java':'package android.view;public class Window {final View decor=new View();public View getDecorView(){return decor;}}',
'android/view/LayoutInflater.java':'package android.view;public class LayoutInflater {public static LayoutInflater from(android.content.Context c){return new LayoutInflater();}}',
'android/widget/TextView.java':'package android.widget;public class TextView extends android.view.View {public CharSequence text="";public int color;public void setText(CharSequence s){text=s;}public void setTextColor(int c){color=c;}}',
'android/widget/ImageView.java':'package android.widget;public class ImageView extends android.view.View {public int icon;public Object tint="old";public void setImageResource(int r){icon=r;}public void setImageTintList(Object t){tint=t;}}',
'androidx/core/content/ContextCompat.java':'package androidx.core.content;public class ContextCompat {public static int getColor(android.content.Context c,int id){return id;}}',
'com/ssalab/logger/ui/AnimatedActionIcon.java':'package com.ssalab.logger.ui;public final class AnimatedActionIcon {public static void show(android.widget.ImageView v,int icon){v.setImageTintList(null);v.setImageResource(icon);}}',
'androidx/recyclerview/widget/RecyclerView.java':'''package androidx.recyclerview.widget;public class RecyclerView {
 public static class ViewHolder {public final android.view.View itemView;public ViewHolder(android.view.View v){itemView=v;}}
 public abstract static class Adapter<T extends ViewHolder> {public abstract T onCreateViewHolder(android.view.ViewGroup p,int type);public abstract void onBindViewHolder(T h,int p);public abstract int getItemCount();public void notifyDataSetChanged(){}}
}''',
'androidx/lifecycle/Lifecycle.java':'package androidx.lifecycle;public class Lifecycle {public enum State {DESTROYED,CREATED,STARTED,RESUMED;public boolean isAtLeast(State x){return ordinal()>=x.ordinal();}}public State state=State.RESUMED;public State getCurrentState(){return state;}}',
'androidx/fragment/app/FragmentManager.java':'''package androidx.fragment.app;public class FragmentManager {
 public boolean saved;public int shows;public final java.util.Map<String,DialogFragment> dialogs=new java.util.HashMap<>();
 public boolean isStateSaved(){return saved;}public DialogFragment findFragmentByTag(String t){return dialogs.get(t);}
}''',
'androidx/fragment/app/FragmentActivity.java':'''package androidx.fragment.app;public class FragmentActivity extends android.content.Context {
 public boolean finishing,destroyed;public final FragmentManager manager=new FragmentManager();public final androidx.lifecycle.Lifecycle life=new androidx.lifecycle.Lifecycle();private final android.view.Window window=new android.view.Window();
 public boolean isFinishing(){return finishing;}public boolean isDestroyed(){return destroyed;}public androidx.lifecycle.Lifecycle getLifecycle(){return life;}public FragmentManager getSupportFragmentManager(){return manager;}public android.view.Window getWindow(){return window;}
}''',
'androidx/fragment/app/DialogFragment.java':'package androidx.fragment.app;public class DialogFragment {public void showNow(FragmentManager m,String tag){if(m.saved)throw new AssertionError("State saved");m.shows++;m.dialogs.put(tag,this);}}',
'com/ssalab/logger/ui/overview/ActionCatalogueDialogFragment.java':'package com.ssalab.logger.ui.overview;public class ActionCatalogueDialogFragment extends androidx.fragment.app.DialogFragment {public static final String TAG="action_catalogue";}',
'com/ssalab/logger/ui/help/GuideDialogFragment.java':'package com.ssalab.logger.ui.help;public class GuideDialogFragment extends androidx.fragment.app.DialogFragment {static GuideDialogFragment index(){return new GuideDialogFragment();}static GuideDialogFragment text(String t,String m){return new GuideDialogFragment();}}',
'com/ssalab/logger/databinding/ItemHistoryBinding.java':'''package com.ssalab.logger.databinding;public class ItemHistoryBinding {
 public final android.widget.TextView tvHistoryTime=new android.widget.TextView(),tvHistoryLabel=new android.widget.TextView(),tvHistoryType=new android.widget.TextView(),tvHistoryFile=new android.widget.TextView(),tvHistorySamples=new android.widget.TextView(),tvHistoryConfidence=new android.widget.TextView();
 public final android.widget.ImageView ivHistoryAction=new android.widget.ImageView();public final android.view.View historyIconContainer=new android.view.View(),btnDeleteSession=new android.view.View(),root=new android.view.View();
 public android.view.View getRoot(){return root;}public static ItemHistoryBinding inflate(android.view.LayoutInflater i,android.view.ViewGroup p,boolean attach){return new ItemHistoryBinding();}
}''',
'com/ssalab/logger/ui/history/UiRegressionTest.java':'''package com.ssalab.logger.ui.history;
import java.util.*;import android.view.*;import com.ssalab.logger.R;import com.ssalab.logger.ui.ActivityPresentation;import com.ssalab.logger.ui.overview.CatalogueLayout;import com.ssalab.logger.ui.help.UserGuide;import com.ssalab.logger.model.HistoryEntry;import androidx.fragment.app.FragmentActivity;import androidx.lifecycle.Lifecycle;
public class UiRegressionTest {
 static int checks;static void ok(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
 public static void main(String[] args){
  String[] labels={"Walking","Standing","Lying","Sitting","Running","BentWalking","LowCrawl","Crawling","Falling","Jumping","Climbing"};
  List<ActivityPresentation.Item> items=ActivityPresentation.activities();ok(items.size()==11,"Catalogue includes all eleven activities");
  Set<Integer> icons=new HashSet<>();for(int i=0;i<labels.length;i++){ActivityPresentation.Item item=items.get(i);ok(item.label.equals(labels[i]),"Stable catalogue order");ok(ActivityPresentation.forLabel(labels[i])==item,"History/live and catalogue share the same definition");icons.add(item.icon);}
  ok(icons.size()==11,"All activities have their distinct icons");
  ok(ActivityPresentation.forLabel("Đang chuyển")==ActivityPresentation.TRANSITION,"Vietnamese transition alias uses the white transition silhouette");
  ok(ActivityPresentation.forLabel(null)==ActivityPresentation.WAITING,"Empty result uses the recognition silhouette");
  ok(ActivityPresentation.TRANSITION.icon!=ActivityPresentation.WAITING.icon,"Waiting and transition remain visually distinct");
  ok(ActivityPresentation.forLabel("Walking").icon==R.drawable.ic_action_walking,"Original walking icon remains unchanged");
  for(float density:new float[]{1,2,3.5f})for(int width:new int[]{240,320,360,390,600})for(float font:new float[]{1,1.3f,2}){
   int columns=CatalogueLayout.columns(Math.round((width-32)*density),density,font);
   ok(columns>=1&&columns<=3,"Catalogue can adapt from one to three columns");
   ok(columns==1 || (width-32-24)/columns>=104*font-1,"Large text retains adequate cell width");
  }
  List<HistoryEntry> clicks=new ArrayList<>(),deletes=new ArrayList<>();HistoryAdapter adapter=new HistoryAdapter(clicks::add,deletes::add);
  HistoryEntry item=new HistoryEntry();item.type=HistoryEntry.TYPE_RECOGNITION;item.title="Transition";item.confidence=-1;item.durationMs=65000;
  adapter.submit(Arrays.asList(item));HistoryAdapter.Holder h=adapter.onCreateViewHolder(new ViewGroup(),0);adapter.onBindViewHolder(h,0);
  ok(h.b.ivHistoryAction.icon==R.drawable.ic_action_recognition && h.b.ivHistoryAction.tint==null,"Transition uses its own theme-independent icon and clears recycled tint");
  ok(h.b.historyIconContainer.background==R.drawable.bg_activity_recognition,"Transition has the same readable background in history and overview");
  ok(h.b.tvHistoryLabel.text.equals("Phiên nhận diện")&&h.b.tvHistoryConfidence.text.equals("—"),"History shows readable state and absent confidence");
  ok(h.b.tvHistoryFile.visibility==View.GONE,"Recognition row omits the redundant truncated result label");
  HistoryEntry collection=new HistoryEntry();collection.type=HistoryEntry.TYPE_COLLECTION;collection.title="Walking";adapter.submit(Arrays.asList(collection));adapter.onBindViewHolder(h,0);
  ok(h.b.ivHistoryAction.icon==R.drawable.ic_action_walking&&h.b.tvHistoryFile.visibility==View.VISIBLE,"Recycled row restores collection file and original icon");
  ok(h.b.tvHistoryConfidence.visibility==View.GONE,"Collection cannot retain recognition confidence");
  HistoryEntry climbing=new HistoryEntry();climbing.type=HistoryEntry.TYPE_RECOGNITION;climbing.title="Climbing";climbing.confidence=98;adapter.submit(Arrays.asList(climbing));adapter.onBindViewHolder(h,0);
  h.b.getRoot().performClick();h.b.btnDeleteSession.performClick();ok(clicks.get(0)==climbing&&deletes.get(0)==climbing,"Recycled row clicks target the displayed session");
  ok(h.b.tvHistoryLabel.text.equals("Phiên nhận diện"),"Last catalogue activity also renders correctly in history");
  FragmentActivity activity=new FragmentActivity();UserGuide.actions(new android.content.ContextWrapper(activity));UserGuide.actions(activity);
  ok(activity.manager.shows==0,"Dialog creation is deferred out of the current callback");View.drain();ok(activity.manager.shows==1,"Rapid repeated taps open one catalogue window");
  activity.manager.dialogs.clear();UserGuide.actions(activity);activity.manager.saved=true;View.drain();ok(activity.manager.shows==1,"No transaction after state saving between tap and delivery");
  activity.manager.saved=false;activity.life.state=Lifecycle.State.STARTED;UserGuide.actions(activity);View.drain();ok(activity.manager.shows==1,"Paused activity cannot open a new window");
  activity.life.state=Lifecycle.State.RESUMED;UserGuide.actions(activity);activity.destroyed=true;View.drain();ok(activity.manager.shows==1,"Rotation destroys the old host before pending delivery");
  FragmentActivity restored=new FragmentActivity();UserGuide.actions(restored);View.drain();ok(restored.manager.shows==1,"New Activity can reopen the catalogue after rotation");
  UserGuide.center(restored);UserGuide.center(restored);View.drain();ok(restored.manager.shows==2,"Help centre also coalesces repeated taps");
  UserGuide.charts(restored);View.drain();ok(restored.manager.shows==3,"Guide opens through the same lifecycle-managed host");
  System.out.println("PASS: "+checks+" UI checks (11 activities, adaptive columns, history recycling, safe dialog delivery)");
 }
}'''
}
fields={}
for kind,name in re.findall(r'R\.(\w+)\.(\w+)',(project/'ui/ActivityPresentation.java').read_text()):fields.setdefault(kind,set()).add(name)
r='package com.ssalab.logger;public final class R {'
for kind,names in fields.items():r+='public static final class '+kind+'{'+''.join('public static final int '+n+'='+str(i+1)+';' for i,n in enumerate(sorted(names)))+'}'
stubs['com/ssalab/logger/R.java']=r+'}'
with tempfile.TemporaryDirectory(prefix='ui_runtime_') as tmp:
 root=Path(tmp)
 for name,body in stubs.items():
  p=root/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(body)
 sources=list(root.rglob('*.java'))+[project/x for x in ['ui/ActivityPresentation.java','ui/overview/CatalogueLayout.java','ui/history/HistoryAdapter.java','model/HistoryEntry.java','model/RecognizedAction.java','data/ActivityStateFilter.java','data/RecognitionResult.java','ui/help/UserGuide.java']]
 subprocess.run(['java','com.sun.tools.javac.Main','-encoding','UTF-8','-d',str(root/'classes'),*map(str,sources)],check=True)
 subprocess.run(['java','-cp',str(root/'classes'),'com.ssalab.logger.ui.history.UiRegressionTest'],check=True)
