"""Compile the actual Android BLE OTA controller against a deterministic fake transport."""
from pathlib import Path
import subprocess,tempfile
root=Path(__file__).resolve().parents[1]/'app/src/main/java/com/ssalab/logger'
stubs={
'android/content/Context.java':'''package android.content;public class Context { public Context getApplicationContext(){return this;}public java.io.File getCacheDir(){return new java.io.File(System.getProperty("java.io.tmpdir"));}public ContentResolver getContentResolver(){return new ContentResolver();}}''',
'android/content/ContentResolver.java':'''package android.content;public class ContentResolver {public java.io.InputStream openInputStream(android.net.Uri uri){byte[] data=new byte[256];data[0]=(byte)0xE9;return new java.io.ByteArrayInputStream(data);}}''',
'android/net/Uri.java':'package android.net;public class Uri {}',
'android/os/Looper.java':'package android.os;public class Looper {public static Looper getMainLooper(){return new Looper();}}',
'android/os/Handler.java':'''package android.os;public class Handler {public Handler(Looper l){}public void post(Runnable r){r.run();}public void postDelayed(Runnable r,long ms){}public void removeCallbacks(Runnable r){}}''',
'android/bluetooth/le/ScanResult.java':'package android.bluetooth.le;public class ScanResult {}',
'com/ssalab/logger/ble/BleManager.java':'''package com.ssalab.logger.ble;
public class BleManager {public interface Listener {void onScanResults(java.util.List<android.bluetooth.le.ScanResult> results);void onStatus(String status);void onMessage(String message);default void onOtaWriteResult(boolean success){}}
public static final BleManager INSTANCE=new BleManager();public static BleManager get(android.content.Context c){return INSTANCE;}
public Listener listener;public byte[] frame;public String lastCommand;public boolean connected=true,mtu=true;
public void addPersistentListener(Listener l){listener=l;}public boolean isConnected(){return connected;}public boolean supportsBleOta(){return mtu;}
public void disconnect(){connected=false;if(listener!=null)listener.onStatus("BLE_DISCONNECTED");}public boolean send(String s){lastCommand=s;return true;}public boolean writeOtaFrame(byte[] value){frame=value;return true;}}
''',
'BleOtaTests.java':'''import com.ssalab.logger.ui.update.BleOtaTransfer;import com.ssalab.logger.ble.BleManager;
public class BleOtaTests {static void ok(boolean b,String s){if(!b)throw new AssertionError(s);}public static void main(String[]args)throws Exception{
 BleOtaTransfer ota=BleOtaTransfer.get(new android.content.Context());BleManager ble=BleManager.INSTANCE;
 ota.start(new android.net.Uri());for(int i=0;i<100&&!"OB_ARM".equals(ble.lastCommand);i++)Thread.sleep(10);
 ok("OB_ARM".equals(ble.lastCommand),"staging and arm");ota.onMessage("OB_HOLD");ota.onMessage("OB_READY,4096");
 ok(ble.lastCommand.startsWith("OB_BEGIN,256,"),"length and checksum sent");ota.onMessage("OB_GO");
 for(int seq=0;seq<2;seq++) {byte[] packet=ble.frame;ok(packet.length==135&&packet[0]==(byte)0xA5&&packet[1]==0x5A&&packet[2]==seq,"framing and order");
 int crc=0xFFFF;for(int j=2;j<133;j++){crc^=(packet[j]&255)<<8;for(int b=0;b<8;b++)crc=(crc&0x8000)!=0?((crc<<1)^0x1021)&0xFFFF:(crc<<1)&0xFFFF;}
 ok((packet[133]&255)==(crc&255)&&(packet[134]&255)==(crc>>>8),"CRC16 matches device");
 ota.onOtaWriteResult(true);ota.onMessage("OB_ACK,"+seq);}
 ok("OB_END".equals(ble.lastCommand)&&ota.progress==100,"finished file waits for verification");
 ota.onMessage("OB_DONE");ok(!ota.busy&&ota.status.contains("Đã cập nhật"),"device acknowledgement completes update");
 System.out.println("PASS: 9 BLE OTA Android controller checks");}}
'''}
with tempfile.TemporaryDirectory() as tmp:
    dest=Path(tmp)
    for path,src in stubs.items():
        p=dest/path;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(src)
    files=list(dest.rglob('*.java'))+[root/'data/UpdateLock.java',root/'ui/update/BleOtaTransfer.java']
    subprocess.run(['java','com.sun.tools.javac.Main','-d',str(dest/'classes'),*map(str,files)],check=True)
    subprocess.run(['java','-cp',str(dest/'classes'),'BleOtaTests'],check=True)
