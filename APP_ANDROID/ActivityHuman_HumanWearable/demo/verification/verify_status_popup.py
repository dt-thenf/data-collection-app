"""Exercise the actual popup binding method with a controlled UI boundary."""
from pathlib import Path
import subprocess,tempfile
ROOT=Path(__file__).resolve().parents[1]
source=(ROOT/'app/src/main/java/com/ssalab/logger/ui/overview/OverviewFragment.java').read_text()
start=source.index('    void bindRecognitionPopup(');stop=source.index('    private static void setTextIfChanged',start)
method=source[start:stop]
# The view receives waiting/restored artwork before the first BLE result.
created=source[source.index('    @Override public void onViewCreated('):source.index('    private static final class RecentState')]
assert 'updateCurrentActionUi(currentResult.label);' in created
code='''package test;
import android.text.TextUtils;
class Text {CharSequence value="Chờ bắt đầu";int color;Object tint;boolean enabled;CharSequence getText(){return value;}void setText(CharSequence s){value=s;}Object getTextColors(){return color;}void setTextColor(Object c){}Object getBackgroundTintList(){return tint;}void setBackgroundTintList(Object t){tint=t;}void setEnabled(boolean b){enabled=b;}}
class Icon {int icon,background;Object tint;void setImageTintList(Object t){tint=t;}void setBackgroundResource(int r){background=r;}}
class Root {boolean awake;void setKeepScreenOn(boolean b){awake=b;}}
class Binding {Text tvCurrentAction=new Text(),tvCurrentActionEnglish=new Text(),tvRecognitionHint=new Text(),tvConfidence=new Text(),tvSessionDuration=new Text(),btnOverviewStart=new Text(),tvActionCaption=new Text();}
class DialogRecognitionBinding {Icon ivPopupAction=new Icon();Text tvPopupAction=new Text(),tvPopupEnglish=new Text(),tvPopupHint=new Text(),tvPopupConfidence=new Text(),tvPopupDuration=new Text(),btnPopupRecognition=new Text(),tvPopupState=new Text();Root root=new Root();Root getRoot(){return root;}}
class AnimatedActionIcon {static void show(Icon i,int id){i.icon=id;}}
class Value {Boolean getValue(){return true;}}
class AppState {static AppState get(){return new AppState();}Value connected(){return new Value();}Value recognizing(){return new Value();}}
class R {static class color {static int red_status=1,primary=2,text_secondary=3;}}
class ContextCompat {static int getColor(Object c,int n){return n;}}
public class StatusPopupTest {
 Binding binding=new Binding();int currentActionIcon=12,currentActionBackground=112;boolean commandPending;
 Object requireContext(){return this;}boolean isResumed(){return true;}boolean isHidden(){return false;}
 static void setTextIfChanged(Text v,CharSequence t){if(!TextUtils.equals(v.getText(),t))v.setText(t);}
'''+method+'''
 static void ok(boolean b,String m){if(!b)throw new AssertionError(m);}
 public static void main(String[] args){
  StatusPopupTest host=new StatusPopupTest();DialogRecognitionBinding popup=new DialogRecognitionBinding();
  // Regression: XML's default text already matches waiting, but no image exists.
  host.bindRecognitionPopup(popup);ok(popup.ivPopupAction.icon==12,"Equal waiting labels still attach waiting person");ok(popup.ivPopupAction.tint==null,"Waiting person retains full color");ok(popup.ivPopupAction.background==112,"Waiting background attached");
  host.binding.tvCurrentAction.setText("Đang nhận diện");host.currentActionIcon=13;host.currentActionBackground=113;host.bindRecognitionPopup(popup);ok(popup.ivPopupAction.icon==13,"Transition attaches scanning person");ok(popup.tvPopupAction.getText().equals("Đang nhận diện"),"Status text follows overview");
  popup.ivPopupAction.icon=0;host.bindRecognitionPopup(popup);ok(popup.ivPopupAction.icon==13,"Same transition text cannot suppress missing artwork");
  host.binding=null;host.bindRecognitionPopup(popup);ok(popup.ivPopupAction.icon==13,"Destroyed view is ignored safely");
  System.out.println("PASS: waiting initialization and 7 popup checks (matching labels, transition, full color, destroyed view)");
 }
}
'''
with tempfile.TemporaryDirectory(prefix='status_popup_') as tmp:
 root=Path(tmp);(root/'test').mkdir();(root/'android/text').mkdir(parents=True)
 (root/'test/StatusPopupTest.java').write_text(code)
 (root/'android/text/TextUtils.java').write_text('package android.text;public class TextUtils {public static boolean equals(CharSequence a,CharSequence b){return java.util.Objects.equals(a,b);}}')
 subprocess.run(['java','com.sun.tools.javac.Main','-encoding','UTF-8','-d',str(root/'classes'),*map(str,root.rglob('*.java'))],check=True)
 subprocess.run(['java','-cp',str(root/'classes'),'test.StatusPopupTest'],check=True)
