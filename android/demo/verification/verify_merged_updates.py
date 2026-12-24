"""Compile actual collection/OTA controllers against a deterministic transport and clock."""
from pathlib import Path
import ast,subprocess,tempfile
project=Path(__file__).resolve().parents[1]
source=project/'app/src/main/java/com/ssalab/logger'
tree=ast.parse(Path(__file__).with_name('verify_ble_transport.py').read_text())
stubs=next(ast.literal_eval(n.value) for n in tree.body if isinstance(n,ast.Assign) and any(isinstance(t,ast.Name) and t.id=='stubs' for t in n.targets))
stubs.pop('BleRegression.java')
stubs['com/ssalab/logger/ui/ActivityPresentation.java']='''package com.ssalab.logger.ui;public class ActivityPresentation {public static class Item {public String title;Item(String t){title=t;}}public static Item forLabel(String t){return new Item(t);}}'''
stubs['com/ssalab/logger/ble/BleManager.java']='''package com.ssalab.logger.ble;import java.util.*;import android.bluetooth.le.ScanResult;import com.ssalab.logger.data.ImuSample;
public class BleManager {public interface Listener {void onScanResults(List<ScanResult> r);void onStatus(String m);void onMessage(String m);default void onImuBatch(List<ImuSample> s,long t){}}
public static final BleManager I=new BleManager();public static BleManager get(android.content.Context c){return I;}public final List<String> sent=new ArrayList<>();public boolean connected=true,ok=true;public boolean isConnected(){return connected;}public boolean send(String s){if(!connected||!ok)return false;sent.add(s);return true;}public void addPersistentListener(Listener l){} }'''
stubs['ControllerTests.java']='''import com.ssalab.logger.data.*;import com.ssalab.logger.ui.update.*;import com.ssalab.logger.ble.*;import android.os.*;import java.util.*;
public class ControllerTests {
static int checks;static void ok(boolean v,String m){checks++;if(!v)throw new AssertionError(m);}static void delay(long ms){for(var e:new ArrayList<>(Handler.delayed.entrySet()))if(e.getValue()==ms){Handler.delayed.remove(e.getKey());e.getKey().run();}Handler.drain();}
public static void main(String[]args){var c=new android.content.Context();var ble=BleManager.I;var m=MergedCollection.get(c);
ok(m.start("Running",100),"start merged");ok(ble.sent.get(0).equals("DATASET,Running,100"),"SD command not VIEW/local capture");ok(m.isAwaiting(),"await start ack");
m.onMessage("DATASET:RECORD,Running");ok(m.isActive()&&!m.isAwaiting(),"start confirmed");
m.switchLabel("Standing");ok(m.isAwaiting()&&m.getLabel().equals("Running"),"do not assume label changed");m.onMessage("DATASET:PAUSE,Standing");ok(m.isAwaiting(),"remain paused until firmware resumes");m.onMessage("DATASET:RECORD,Standing");ok(!m.isAwaiting()&&m.getLabel().equals("Standing"),"resume confirmed");
m.onMessage("RECORD:Standing,80,2000,99.8,0,0,100");Handler.drain();ok(AppState.get().sampleCount().getValue()==80L,"real counters");
ble.ok=false;m.switchLabel("Sitting");ok(m.isActive()&&m.getLabel().equals("Standing"),"failed write keeps previous capture");ble.ok=true;
m.finish();m.onMessage("STOP:dataset all.txt 1024");ok(m.isBusy(),"STOP is not a save confirmation");delay(8000);ok(!m.isBusy()&&m.status.getValue().contains("Chưa nhận"),"timeout does not lie about saving");
m.start("Sitting",50);m.onMessage("DATASET:RECORD,Sitting");m.finish();m.onMessage("DATASET:SAVED,dataset all.txt");ok(!m.isBusy()&&m.status.getValue().startsWith("Đã tự lưu"),"explicit save ack");
m.start("Standing",100);m.onMessage("ERR_SD");ok(!m.isBusy()&&m.status.getValue().contains("Chưa xác nhận"),"SD error");
m.start("Lying",100);m.onStatus("BLE_DISCONNECTED");ok(!m.isBusy()&&!m.status.getValue().startsWith("Đã"),"disconnect has no invented success");
m.start("Standing",100);delay(5000);ok(!m.isBusy()&&ble.sent.get(ble.sent.size()-1).equals("STOP"),"old firmware timeout cancels");
var w=WearableUpdater.get(c);w.start();ok(w.pending&&UpdateLock.deviceBusy,"pending OTA locks sessions");w.onMessage("OTA:READY,1.1.0-ota1,ActivityHuman-123456,abcdef1234567890");ok(w.active&&w.password.length()==16&&!w.pending,"receive WiFi credentials");w.onStatus("BLE_DISCONNECTED");ok(w.active&&UpdateLock.deviceBusy,"browser WiFi flow survives BLE drop");w.onMessage("OTA:OFF,1.1.0-ota1");ok(!UpdateLock.deviceBusy&&!w.active,"off acknowledgment releases lock");w.start();w.onMessage("ERR_COMMAND");ok(!w.pending&&!UpdateLock.deviceBusy,"old firmware unsupported command");w.start();delay(10000);ok(!w.pending&&UpdateLock.deviceBusy,"missing ack remains uncertain and offers cancel");w.stop();w.onMessage("OTA:OFF,1.1.0-ota1");w.start();w.onMessage("OTA:READY,1.1.0-ota1,ActivityHuman-123456,abcdef1234567890");w.onMessage("OTA:REBOOT");ok(!w.active&&!UpdateLock.deviceBusy,"successful reboot releases lock");
System.out.println("PASS: "+checks+" merged SD and wearable OTA controller checks (simulated Android)");}}
'''
with tempfile.TemporaryDirectory() as tmp:
 root=Path(tmp)
 for name,body in stubs.items():
  p=root/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(body)
 sources=list(root.rglob('*.java'))+[source/x for x in ['data/MergedCollection.java','data/UpdateLock.java','data/AppState.java','data/ImuSample.java','data/ActivityStateFilter.java','data/RecognitionResult.java','model/RecognitionItem.java','model/RecognizedAction.java','data/RecognitionSessionLog.java','ui/update/WearableUpdater.java']]
 subprocess.run(['java','com.sun.tools.javac.Main','-d',str(root/'classes'),*map(str,sources)],check=True)
 subprocess.run(['java','-cp',str(root/'classes'),'ControllerTests'],check=True)
