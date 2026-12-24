from pathlib import Path
import subprocess, tempfile

# Compile the real manager and recognition code against a controllable Android transport.
# This checks callback order and protocol behavior; it is not a Bluetooth hardware test.
stubs = {
'com/ssalab/logger/data/SessionSaveManager.java': """package com.ssalab.logger.data; public class SessionSaveManager {
 public static final SessionSaveManager INSTANCE=new SessionSaveManager();
 public final java.util.List<com.ssalab.logger.model.RecognitionItem> saved=new java.util.ArrayList<>();
 public static SessionSaveManager get(android.content.Context c){return INSTANCE;}
 public void save(com.ssalab.logger.model.RecognitionItem item){saved.add(item);}
}""",
'android/annotation/SuppressLint.java': 'package android.annotation; public @interface SuppressLint {String[] value();}',
'androidx/annotation/NonNull.java': 'package androidx.annotation; public @interface NonNull {}',
'android/os/Looper.java': 'package android.os; public class Looper {static final Looper MAIN=new Looper();public static Looper getMainLooper(){return MAIN;}public static Looper myLooper(){return MAIN;}}',
 'android/os/Build.java': 'package android.os;public class Build {public static class VERSION {public static int SDK_INT=35;}public static class VERSION_CODES {public static final int O=26;}}',
'android/os/VibrationEffect.java': 'package android.os;public class VibrationEffect {public static final int DEFAULT_AMPLITUDE=-1;public int repeat=-1;public static VibrationEffect createWaveform(long[] p,int r){VibrationEffect v=new VibrationEffect();v.repeat=r;return v;}public static VibrationEffect createOneShot(long ms,int a){return new VibrationEffect();}}',
'android/os/Vibrator.java': 'package android.os;public class Vibrator {public static final Vibrator INSTANCE=new Vibrator();public int loops,pings,cancels;public boolean hasVibrator(){return true;}public void vibrate(VibrationEffect e){if(e.repeat>=0)loops++;else pings++;}public void vibrate(long[] p,int r){loops++;}public void vibrate(long ms){pings++;}public void cancel(){cancels++;}}',
'androidx/lifecycle/Observer.java': 'package androidx.lifecycle;public interface Observer<T> {void onChanged(T value);}',
'android/os/SystemClock.java': 'package android.os; public class SystemClock {public static long time; public static long elapsedRealtime(){return time;}}',
'android/os/Handler.java': '''package android.os; import java.util.*; public class Handler {
 static Queue<Runnable> q=new java.util.concurrent.ConcurrentLinkedQueue<>(); public static Map<Runnable,Long> delayed=new HashMap<>();
 public Handler(Looper l){} public void post(Runnable r){q.add(r);} public void postDelayed(Runnable r,long t){delayed.put(r,t);}
 public void removeCallbacks(Runnable r){delayed.remove(r);q.remove(r);} public static void drain(){int n=0;while(!q.isEmpty()){if(++n>1000)throw new AssertionError("loop");q.remove().run();}}
}''',
'android/content/Context.java': '''package android.content; public class Context {
 public static final String BLUETOOTH_SERVICE="bluetooth",VIBRATOR_SERVICE="vibrator"; public static final int MODE_PRIVATE=0;
 public Context getApplicationContext(){return this;} public Object getSystemService(String s){return VIBRATOR_SERVICE.equals(s)?android.os.Vibrator.INSTANCE:new android.bluetooth.BluetoothManager();}
 final SharedPreferences prefs=new SharedPreferences(); public SharedPreferences getSharedPreferences(String n,int m){return prefs;}
}''',
'android/content/SharedPreferences.java': '''package android.content;import java.util.*; public class SharedPreferences {
 final Map<String,String> values=new HashMap<>();public String getString(String k,String d){return values.getOrDefault(k,d);}
 public Editor edit(){return new Editor();} public class Editor {public Editor putString(String k,String v){values.put(k,v);return this;}
 public Editor remove(String k){values.remove(k);return this;} public void apply(){}}
}''',
'android/bluetooth/BluetoothManager.java': 'package android.bluetooth;public class BluetoothManager {public BluetoothAdapter getAdapter(){return new BluetoothAdapter();}}',
'android/bluetooth/BluetoothAdapter.java': 'package android.bluetooth;public class BluetoothAdapter {public boolean isEnabled(){return true;} public android.bluetooth.le.BluetoothLeScanner getBluetoothLeScanner(){return new android.bluetooth.le.BluetoothLeScanner();}}',
'android/bluetooth/BluetoothProfile.java': 'package android.bluetooth;public class BluetoothProfile {public static final int STATE_CONNECTED=2,STATE_DISCONNECTED=0;}',
'android/bluetooth/BluetoothDevice.java': '''package android.bluetooth;public class BluetoothDevice {
 public static final int TRANSPORT_LE=2; public BluetoothGatt last;public String address="AA:BB:CC:DD:EE:FF",name="Test sensor";public String getAddress(){return address;} public String getName(){return name;}
 public BluetoothGatt connectGatt(android.content.Context c,boolean b,BluetoothGattCallback cb,int t){last=new BluetoothGatt(this,cb);return last;}
}''',
'android/bluetooth/BluetoothGattCallback.java': '''package android.bluetooth; public class BluetoothGattCallback {
 public void onConnectionStateChange(BluetoothGatt g,int s,int n){} public void onServicesDiscovered(BluetoothGatt g,int s){} public void onMtuChanged(BluetoothGatt g,int m,int s){}
 public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c){} public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] v){}
 public void onCharacteristicWrite(BluetoothGatt g,BluetoothGattCharacteristic c,int s){} public void onDescriptorWrite(BluetoothGatt g,BluetoothGattDescriptor d,int s){}
}''',
'android/bluetooth/BluetoothGatt.java': '''package android.bluetooth;import java.util.*;public class BluetoothGatt {
 public static final int GATT_SUCCESS=0,CONNECTION_PRIORITY_HIGH=1,CONNECTION_PRIORITY_BALANCED=0;
 public final BluetoothGattCallback cb;public final BluetoothDevice device;public boolean closed,descriptorOk=true,mtuAccepted=true;public int descriptorWrites,mtuRequests;
 public final BluetoothGattService service=new BluetoothGattService();public BluetoothGatt(BluetoothDevice d,BluetoothGattCallback c){device=d;cb=c;}
 public BluetoothDevice getDevice(){return device;}public void close(){closed=true;}public void disconnect(){}public boolean discoverServices(){return true;}
 public BluetoothGattService getService(UUID u){return service;} public boolean setCharacteristicNotification(BluetoothGattCharacteristic c,boolean b){return true;}
 public boolean writeDescriptor(BluetoothGattDescriptor d){descriptorWrites++;return descriptorOk;}public boolean writeCharacteristic(BluetoothGattCharacteristic c){return true;}
 public boolean requestConnectionPriority(int p){return true;} public boolean requestMtu(int m){mtuRequests++;return mtuAccepted;}
}''',
'android/bluetooth/BluetoothGattService.java': '''package android.bluetooth;import java.util.*;public class BluetoothGattService {
 final Map<UUID,BluetoothGattCharacteristic> channels=new HashMap<>();public BluetoothGattCharacteristic getCharacteristic(UUID u){return channels.computeIfAbsent(u,BluetoothGattCharacteristic::new);}
}''',
'android/bluetooth/BluetoothGattCharacteristic.java': '''package android.bluetooth;import java.util.*;public class BluetoothGattCharacteristic {
 public static final int WRITE_TYPE_DEFAULT=2;final UUID id;byte[] value;final Map<UUID,BluetoothGattDescriptor> descriptors=new HashMap<>();
 public BluetoothGattCharacteristic(UUID u){id=u;}public UUID getUuid(){return id;}public byte[] getValue(){return value;}public boolean setValue(byte[] v){value=v;return true;}
 public void setWriteType(int t){}public BluetoothGattDescriptor getDescriptor(UUID u){return descriptors.computeIfAbsent(u,k->new BluetoothGattDescriptor(k,this));}
}''',
'android/bluetooth/BluetoothGattDescriptor.java': '''package android.bluetooth;import java.util.*;public class BluetoothGattDescriptor {
 public static final byte[] ENABLE_NOTIFICATION_VALUE={1,0};final UUID id;final BluetoothGattCharacteristic c;
 public BluetoothGattDescriptor(UUID u,BluetoothGattCharacteristic c){id=u;this.c=c;}public UUID getUuid(){return id;}
 public BluetoothGattCharacteristic getCharacteristic(){return c;}public boolean setValue(byte[] v){return true;}
}''',
'android/bluetooth/le/BluetoothLeScanner.java': 'package android.bluetooth.le;public class BluetoothLeScanner {public static ScanCallback last;public void startScan(Object f,ScanSettings s,ScanCallback c){last=c;} public void stopScan(ScanCallback c){}}',
'android/bluetooth/le/ScanSettings.java': '''package android.bluetooth.le;public class ScanSettings {
 public static final int SCAN_MODE_LOW_LATENCY=2,CALLBACK_TYPE_ALL_MATCHES=1;public static class Builder {
 public Builder setScanMode(int m){return this;}public Builder setCallbackType(int t){return this;}public Builder setReportDelay(int d){return this;}public ScanSettings build(){return new ScanSettings();}}
}''',
'android/bluetooth/le/ScanCallback.java': '''package android.bluetooth.le;import java.util.*;public class ScanCallback {
 public static final int SCAN_FAILED_ALREADY_STARTED=1,SCAN_FAILED_APPLICATION_REGISTRATION_FAILED=2,SCAN_FAILED_INTERNAL_ERROR=3,SCAN_FAILED_FEATURE_UNSUPPORTED=4;
 public void onBatchScanResults(List<ScanResult> r){}public void onScanResult(int c,ScanResult r){}public void onScanFailed(int e){}
}''',
'android/bluetooth/le/ScanRecord.java': 'package android.bluetooth.le;public class ScanRecord {public String name="Test sensor";public String getDeviceName(){return name;}}',
'android/bluetooth/le/ScanResult.java': '''package android.bluetooth.le;public class ScanResult {final android.bluetooth.BluetoothDevice d;
 public ScanRecord record=new ScanRecord();public ScanResult(android.bluetooth.BluetoothDevice d){this.d=d;}public android.bluetooth.BluetoothDevice getDevice(){return d;}
 public ScanRecord getScanRecord(){return record;}public int getRssi(){return -40;}}''',
'androidx/lifecycle/LiveData.java': 'package androidx.lifecycle; public class LiveData<T> {protected T value;protected final java.util.List<Observer<? super T>> observers=new java.util.ArrayList<>();public T getValue(){return value;}public void observeForever(Observer<? super T> o){if(!observers.contains(o))observers.add(o);o.onChanged(value);}public void removeObserver(Observer<? super T> o){observers.remove(o);}}',
'androidx/lifecycle/MutableLiveData.java': '''package androidx.lifecycle;public class MutableLiveData<T> extends LiveData<T> {
 public MutableLiveData(){}public MutableLiveData(T v){value=v;}public void setValue(T v){value=v;for(Observer<? super T> o:new java.util.ArrayList<>(observers))o.onChanged(v);}
 public void postValue(T v){new android.os.Handler(android.os.Looper.getMainLooper()).post(()->setValue(v));}
}''',
'BleRegression.java': '''import android.bluetooth.*;import android.bluetooth.le.*;import android.os.*;import com.ssalab.logger.ble.BleManager;
import com.ssalab.logger.data.*;import java.util.*;import java.nio.charset.StandardCharsets;
public class BleRegression {
 static int checks;static void ok(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
 static void drain(){
  try {
   java.lang.reflect.Field f=BleManager.class.getDeclaredField("decoderWorker");f.setAccessible(true);
   ((java.util.concurrent.ExecutorService)f.get(BleManager.get(new android.content.Context()))).submit(()->{}).get(3,java.util.concurrent.TimeUnit.SECONDS);
   Handler.drain();
  } catch(Exception e){throw new AssertionError(e);}
 }
 static BluetoothGattDescriptor descriptor(BluetoothGatt g){return g.service.getCharacteristic(BleManager.TX_UUID).getDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"));}
 static void ready(BluetoothGatt g){g.cb.onServicesDiscovered(g,0);drain();g.cb.onMtuChanged(g,247,0);drain();g.cb.onDescriptorWrite(g,descriptor(g),0);drain();}
 static void fireDelay(long delay){for(Map.Entry<Runnable,Long> e:new ArrayList<>(Handler.delayed.entrySet()))if(e.getValue()==delay){Handler.delayed.remove(e.getKey());e.getKey().run();}drain();}
 static ScanResult scan(String address,String advertised,String cached){BluetoothDevice d=new BluetoothDevice();d.address=address;d.name=cached;ScanResult r=new ScanResult(d);r.record.name=advertised;return r;}
 static void notify(BluetoothGatt g,String s){g.cb.onCharacteristicChanged(g,g.service.getCharacteristic(BleManager.TX_UUID),s.getBytes(StandardCharsets.UTF_8));drain();}
 public static void main(String[] args){
 BleManager ble=BleManager.get(new android.content.Context());BluetoothDevice device=new BluetoothDevice();List<String> messages=new ArrayList<>();
 ble.addPersistentListener(new BleManager.Listener(){public void onScanResults(List<ScanResult> r){}public void onStatus(String s){}public void onMessage(String s){messages.add(s);}});
 List<ScanResult> found=new ArrayList<>();
 ble.setListener(new BleManager.Listener(){public void onScanResults(List<ScanResult> r){found.clear();found.addAll(r);}public void onStatus(String s){}public void onMessage(String s){}});
 ble.startScan();drain();
 BluetoothLeScanner.last.onBatchScanResults(Arrays.asList(scan("01",null,null),scan("02","  ","  "),scan("03"," Motion A ",null),scan("04",null,"Motion B")));
 fireDelay(200);ok(found.size()==2,"Only genuine named devices appear in batch results");
 BluetoothLeScanner.last.onScanResult(1,scan("03",null,null));
 BluetoothLeScanner.last.onScanResult(1,scan("05","",null));fireDelay(200);
 ok(found.size()==2&&BleManager.displayName(found.get(0)).equals("Motion A"),"Unnamed subsequent advertisements cannot replace named rows");
 ScanResult cached=scan("06",null,"Cached sensor");cached.record=null;
 BluetoothLeScanner.last.onScanResult(1,cached);fireDelay(200);ok(found.size()==3,"Missing scan record can use a real cached device name");
 ble.connect(new ScanResult(device));BluetoothGatt first=device.last;drain();
 ok(!ble.isConnected(),"Physical link is not yet ready");ok(!ble.send("VIEW"),"Commands blocked before subscription");
 first.cb.onConnectionStateChange(first,0,BluetoothProfile.STATE_CONNECTED);drain();
 first.cb.onServicesDiscovered(first,0);drain();ok(!ble.isConnected()&&!AppState.get().connected().getValue(),"Discovering RX/TX is insufficient");
 ok(first.mtuRequests==1&&first.descriptorWrites==0,"CCCD waits until optional MTU procedure completes");
 first.cb.onMtuChanged(first,247,0);drain();ok(first.descriptorWrites==1&&!ble.isConnected(),"MTU success alone is not readiness");
 first.cb.onDescriptorWrite(first,descriptor(first),133);drain();ok(!ble.isConnected()&&first.closed,"Descriptor failure closes connection");
 ble.connect(new ScanResult(device));BluetoothGatt second=device.last;ready(second);ok(ble.isConnected()&&AppState.get().connected().getValue(),"Only successful CCCD makes ready");
 AppState.ConnectionNotice notice=AppState.get().takeConnectionNotice();
 ok(notice!=null&&notice.deviceName.equals("Test sensor"),"Successful subscription creates a named notice");
 ok(AppState.get().takeConnectionNotice()==null,"Notice is consumed once across Activity recreation");
 second.cb.onDescriptorWrite(second,descriptor(second),0);drain();
 ok(AppState.get().connectionNotice().getValue().id==notice.id,"Repeated CCCD callback cannot vibrate or announce twice");
 first.cb.onDescriptorWrite(first,descriptor(first),0);first.cb.onConnectionStateChange(first,0,0);drain();ok(ble.isConnected(),"Old GATT callbacks cannot alter new link");
 final List<ImuSample> samples=new ArrayList<>();final List<Long> timestamps=new ArrayList<>();
 ble.setListener(new BleManager.Listener(){public void onScanResults(List<ScanResult> r){}public void onStatus(String s){}public void onMessage(String s){}
 public void onImuSample(ImuSample s,long at){samples.add(s);timestamps.add(at);}});
 SystemClock.time=1000;second.cb.onCharacteristicChanged(second,second.service.getCharacteristic(BleManager.TX_UUID),"IMU:1,2,3,4,5,6$".getBytes(StandardCharsets.UTF_8));
 SystemClock.time=1200;drain();
 ok(samples.size()==1&&timestamps.get(0)==1000L&&samples.get(0).gz==6,"Six axes reach listeners with callback receipt time, without an extra queue hop");
 ok(messages.get(messages.size()-1).equals("IMU:1,2,3,4,5,6"),"Default IMU listener preserves legacy message delivery");messages.clear();
 ok(ble.send("VIEW"),"VIEW accepted when ready");
 final List<String> batchOrder=new ArrayList<>();final List<ImuSample> batched=new ArrayList<>();
 BleManager.Listener batchObserver=new BleManager.Listener(){
  public void onScanResults(List<ScanResult> r){}public void onStatus(String s){}
  public void onMessage(String s){batchOrder.add(s);}
  public void onImuBatch(List<ImuSample> burst,long at){
   batchOrder.add("B"+burst.size());batched.addAll(burst);
   ok(at==1350,"Batch retains the BLE callback time");
   ok(Boolean.TRUE.equals(AppState.get().recognizing().getValue()),"Buffered IMU delivered before a following STOP changes state");
  }
 };
 ble.addPersistentListener(batchObserver);AppState.get().setRecognizing(true);SystemClock.time=1350;
 notify(second,"IMU:1700000000000,1,2,3,4,5,6$IMU:1700000000010,2,3,4,5,6,7$STATUS:ping$IMU:1700000000020,3,4,5,6,7,8$STOP:done$");
 ok(batchOrder.equals(Arrays.asList("B2","STATUS:ping","B1","STOP:done")),"Burst/control boundaries preserve wire order");
 ok(batched.size()==3 && batched.get(2).deviceTimeMs-batched.get(0).deviceTimeMs==20,"Batch delivery preserves precise device times");
 ok(samples.get(samples.size()-1).gz==8,"Legacy single-sample listener still receives every batched sample");
 ble.removePersistentListener(batchObserver);messages.clear();ble.send("VIEW");
 ble.removeListener(batchObserver);int stillActive=samples.size();
 notify(second,"IMU:1,2,3,4,5,6$");ok(samples.size()==stillActive+1,"A departing screen cannot clear a different active listener");messages.clear();
 notify(second,"PREDICT:Walk");ok(messages.isEmpty(),"Split frame waits for delimiter");
 for(int n=0;n<6;n++){SystemClock.time=n*150;notify(second,(n==0?"ing,95$":"PREDICT:Walking,95$"));}
 ok(AppState.get().recognitionResult().getValue().label.equals("Walking"),"Split and complete frames decode in order");
 notify(second,"ACTION:Falling$Falling:0,1,2,3,4,5$");ok(AppState.get().recognitionResult().getValue().label.equals("Walking"),"Companion packets cannot override model");
 int before=messages.size();notify(first,"PREDICT:Falling,99$");ok(messages.size()==before,"Old notification rejected before listener dispatch");
 notify(second,"PREDICT:Falling,99");ble.disconnect();drain();ble.connect(new ScanResult(device));BluetoothGatt third=device.last;ready(third);ble.send("VIEW");
 notify(second,"garbage");notify(third,"$PREDICT:Standing,95$");ok(AppState.get().recognitionResult().getValue().rawLabel.equals("Standing"),"Partial frames cannot cross reconnect");
 notify(third,"X".repeat(65537));notify(third,"discard$PREDICT:Falling,95$");ok(AppState.get().recognitionResult().getValue().label.equals("Falling"),"Oversize frame recovery resumes only at delimiter");
 ble.send("STOP");notify(third,"PREDICT:Walking,99$");ok(AppState.get().recognitionResult().getValue().label.equals("Falling"),"Stopped session ignores late predictions");
 ble.send("VIEW");notify(third,"STOP:done$PREDICT:Falling,99$");ok(AppState.get().recognitionResult().getValue().reason==RecognitionResult.Reason.WAITING,"Remote STOP also ends recognition input");
 third.cb.onCharacteristicWrite(third,third.service.getCharacteristic(BleManager.RX_UUID),133);drain();ok(!ble.isConnected(),"Write failure cannot leave false readiness");
 ble.connect(new ScanResult(device));BluetoothGatt fourth=device.last;
 fourth.mtuAccepted=false;ready(fourth);ok(ble.isConnected()&&fourth.descriptorWrites==1,"MTU request rejection falls back to default payload");
 ble.disconnect();drain();ok(AppState.get().takeConnectionNotice()==null,"Do not announce a connection that is already lost");
 ble.connect(new ScanResult(device));BluetoothGatt fifth=device.last;
 fifth.cb.onServicesDiscovered(fifth,0);drain();fireDelay(1500);
 ok(fifth.descriptorWrites==1&&!ble.isConnected(),"MTU timeout falls back without claiming readiness");
 fifth.cb.onMtuChanged(fifth,247,0);drain();ok(fifth.descriptorWrites==1,"Late MTU response cannot duplicate CCCD write");
 fifth.cb.onDescriptorWrite(fifth,descriptor(fifth),0);drain();ok(ble.isConnected(),"Timeout fallback remains usable");
 AppState.ConnectionNotice reconnected=AppState.get().takeConnectionNotice();
 ok(reconnected!=null&&reconnected.id>notice.id,"A later successful reconnect gets a new notice");
 ble.disconnect();ble.connect(new ScanResult(device));BluetoothGatt sixth=device.last;
 fifth.cb.onMtuChanged(fifth,247,0);drain();ok(sixth.descriptorWrites==0,"Stale MTU callback cannot touch the new connection");
 sixth.cb.onServicesDiscovered(sixth,0);drain();sixth.cb.onMtuChanged(sixth,23,133);drain();
 ok(sixth.descriptorWrites==1,"Failed MTU callback still permits default-payload subscription");
 // Shared feedback continues across tabs/recreation and stops on every exit from Fall.
 sixth.cb.onDescriptorWrite(sixth,descriptor(sixth),0);drain();
 DeviceFeedback feedback=DeviceFeedback.get(new android.content.Context());feedback.start();
 AppState state=AppState.get();state.setRecognizing(true);drain();ble.send("VIEW");
 SystemClock.time=10000;notify(sixth,"PREDICT:Falling,99$");
 ok(Vibrator.INSTANCE.loops==1,"A confirmed fall starts one repeating waveform");
 for(int n=0;n<100;n++){SystemClock.time=10000+n*10;notify(sixth,"PREDICT:Falling,99$");}
 ok(Vibrator.INSTANCE.loops==1,"Repeated Fall packets do not restart the rhythm");
 feedback.start();feedback.start();ok(Vibrator.INSTANCE.loops==1,"Activity recreation/tab changes do not duplicate observers or vibrations");
 int pings=Vibrator.INSTANCE.pings;feedback.connected();ok(Vibrator.INSTANCE.pings==pings,"Connection ping cannot interrupt a fall waveform");
 int cancels=Vibrator.INSTANCE.cancels;SystemClock.time=14000;notify(sixth,"PREDICT:Walking,99$");
 ok(Vibrator.INSTANCE.cancels==cancels+1,"Leaving displayed Fall for Transition stops vibration immediately");
 SystemClock.time=14500;notify(sixth,"PREDICT:Falling,99$");ok(Vibrator.INSTANCE.loops==2,"A later fall starts a fresh alert");
 cancels=Vibrator.INSTANCE.cancels;notify(sixth,"STOP:done$");ok(Vibrator.INSTANCE.cancels==cancels+1,"Remote STOP cancels the loop");
 ble.send("VIEW");state.setRecognizing(true);drain();SystemClock.time=16000;notify(sixth,"PREDICT:Falling,99$");
 cancels=Vibrator.INSTANCE.cancels;ble.disconnect();drain();ok(Vibrator.INSTANCE.cancels==cancels+1,"Disconnect cancels the loop from any tab");
 state.connectionReady("Any tab sensor");AppState.ConnectionNotice pending=state.peekConnectionNotice();
 for(int tab=0;tab<5;tab++)ok(state.peekConnectionNotice()==pending,"Pending notice stays available until a global popup actually opens, tab "+tab);
 state.acknowledgeConnectionNotice(pending.id);ok(state.peekConnectionNotice()==null,"Acknowledged popup cannot repeat after navigation");
 state.setRecognizing(true);drain();state.setRecognitionResult(new RecognitionResult("Falling",99,"Falling",99,17000,RecognitionResult.Reason.STABLE));
 cancels=Vibrator.INSTANCE.cancels;feedback.stop();ok(Vibrator.INSTANCE.cancels==cancels+1,"Finishing the app cancels its repeating vibration");
 state.setRecognitionResult(RecognitionResult.waiting());
 android.os.Build.VERSION.SDK_INT=23;feedback.start();state.setRecognitionResult(new RecognitionResult("Falling",99,"Falling",99,18000,RecognitionResult.Reason.STABLE));
 cancels=Vibrator.INSTANCE.cancels;state.setRecognizing(false);drain();ok(Vibrator.INSTANCE.cancels==cancels+1,"Legacy Android waveform also stops with recognition");feedback.stop();
 ble.connect(new ScanResult(device));BluetoothGatt loss=device.last;ready(loss);
 SystemClock.time=10000;ble.send("VIEW");AppState.get().setRecognitionStartEpochMs(100000);AppState.get().setRecognizing(true);drain();
 for(int n=0;n<6;n++){SystemClock.time=10100+n*150;notify(loss,"PREDICT:Jumping,95$");}
 SystemClock.time=11500;loss.cb.onConnectionStateChange(loss,0,BluetoothProfile.STATE_DISCONNECTED);drain();
 int savedCount=SessionSaveManager.INSTANCE.saved.size();ok(savedCount==1,"Disconnect saves session without an Overview observer");
 com.ssalab.logger.model.RecognitionItem saved=SessionSaveManager.INSTANCE.saved.get(0);
 ok(saved.actions.size()==1&&saved.actions.get(0).label.equals("Jumping"),"Automatic save preserves recorded actions");
 ok(saved.durationMs==1500&&saved.endReason.equals("disconnected"),"Save loss reason and monotonic duration");
 ble.disconnect();drain();ok(SessionSaveManager.INSTANCE.saved.size()==savedCount,"Repeated close cannot save the same session twice");
 ble.connect(new ScanResult(device));BluetoothGatt manual=device.last;ready(manual);
 SystemClock.time=12000;ble.send("VIEW");AppState.get().setRecognitionStartEpochMs(102000);AppState.get().setRecognizing(true);drain();
 SystemClock.time=12500;ble.send("STOP");ble.disconnect();drain();
 ok(SessionSaveManager.INSTANCE.saved.size()==savedCount+1,"STOP followed by disconnect saves exactly once");
 ok(SessionSaveManager.INSTANCE.saved.get(savedCount).endReason.equals("manual"),"Manual stop keeps its own reason");
 System.out.println("PASS: "+checks+" BLE transport checks (simulated Android callbacks, actual manager)");
 }
}'''
}
project=Path(__file__).resolve().parents[1]/'app/src/main/java/com/ssalab/logger'
with tempfile.TemporaryDirectory(prefix='ble_regression_') as tmp:
    root=Path(tmp)
    for name,body in stubs.items():
        file=root/name;file.parent.mkdir(parents=True,exist_ok=True);file.write_text(body)
    sources=list(root.rglob('*.java'))+[project/'ble/BleManager.java',project/'model/RecognitionItem.java',project/'model/RecognizedAction.java']
    sources += [project/'data'/(n+'.java') for n in ['RecognitionResult','RecognitionStream','ActivityStateFilter','AppState','ImuSample','FallAlertController','DeviceFeedback','RecognitionSessionLog','BleFrameDecoder','UpdateLock']]
    subprocess.run(['java','com.sun.tools.javac.Main','-encoding','UTF-8','-d',str(root/'classes'),*map(str,sources)],check=True)
    subprocess.run(['java','-cp',str(root/'classes'),'BleRegression'],check=True)
