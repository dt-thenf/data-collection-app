package com.ssalab.extra;

import android.bluetooth.*;
import android.os.*;
import android.annotation.SuppressLint;
import java.util.*;
import java.nio.charset.StandardCharsets;

@SuppressLint("MissingPermission")
final class Sensor extends BluetoothGattCallback {
    static UUID nus(int n){return UUID.fromString("6e40000"+n+"-b5a3-f393-e0a9-e50e24dcca9e");}
    static final UUID CCC=UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    final Studio host;
    final BluetoothDevice device;
    final String id,name;
    String position, status="Đang kết nối";
    boolean ready,writing;
    String queuedCommand;
    String remoteFile="";
    long sdSamples=-1;
    int payload=20,count;
    BluetoothGatt link;
    BluetoothGattCharacteristic rx;
    final StringBuilder partial=new StringBuilder();
    Sensor(Studio s,BluetoothDevice d,String n,String pos){
        host=s;device=d;name=n;id=d.getAddress();position=pos;
    }
    void connect(){
        try{
            link=device.connectGatt(host,false,this,BluetoothDevice.TRANSPORT_LE);
            if(link==null){fail("Không thể kết nối");return;}
            host.main.postDelayed(()->{if(link!=null&&!ready)fail("Quá thời gian kết nối");},20000);
        }catch(RuntimeException e){fail("Kiểm tra Bluetooth và quyền");}
    }
    void close(){
        BluetoothGatt g=link;link=null;ready=false;
        if(g!=null)try{g.disconnect();g.close();}catch(RuntimeException ignored){}
    }
    void fail(String cause){
        close();status=cause;host.lost(this);
    }
    void post(BluetoothGatt g,Runnable task){
        host.main.post(()->{
            if(link!=g)return;
            try{task.run();}catch(RuntimeException ex){fail("Lỗi BLE • "+ex.getClass().getSimpleName());}
        });
    }
    @Override public void onConnectionStateChange(BluetoothGatt g,int s,int state){
        post(g,()->{
            if(s!=0||state==BluetoothProfile.STATE_DISCONNECTED){fail("Mất kết nối • "+s);return;}
            if(state==BluetoothProfile.STATE_CONNECTED&&!g.discoverServices())fail("Không đọc được dịch vụ");
        });
    }
    @Override public void onServicesDiscovered(BluetoothGatt g,int s){
        post(g,()->{
            BluetoothGattService service=g.getService(nus(1));
            if(s!=0||service==null||(rx=service.getCharacteristic(nus(2)))==null){fail("Không hỗ trợ BLE UART");return;}
            if(!g.requestMtu(247))subscribe(g);
        });
    }
    boolean subscribed;
    @Override public void onMtuChanged(BluetoothGatt g,int mtu,int s){
        post(g,()->{if(s==0)payload=mtu-3;if(rx!=null&&!subscribed)subscribe(g);});
    }
    void subscribe(BluetoothGatt g){
        subscribed=true;
        BluetoothGattCharacteristic tx=g.getService(nus(1)).getCharacteristic(nus(3));
        if(tx==null||!g.setCharacteristicNotification(tx,true)){fail("Không bật được dữ liệu");return;}
        BluetoothGattDescriptor d=tx.getDescriptor(CCC);
        if(d==null||!d.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)||!g.writeDescriptor(d))
            fail("Không đăng ký được thông báo");
    }
    @Override public void onDescriptorWrite(BluetoothGatt g,BluetoothGattDescriptor d,int s){
        post(g,()->{
            if(s!=0){fail("Lỗi đăng ký "+s);return;}
            ready=true;status="Sẵn sàng";
            g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH);
            host.refreshDevices();
        });
    }
    boolean send(String cmd){
        if(!ready)return false;
        if(writing){
            // A notification can arrive before the write callback. STOP takes priority.
            if(queuedCommand!=null && !cmd.equals("STOP")) return false;
            queuedCommand=cmd;
            return true;
        }
        byte[] bytes=cmd.getBytes(StandardCharsets.UTF_8);
        if(bytes.length>payload)return false;
        try{
            rx.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
            rx.setValue(bytes);
            writing=link.writeCharacteristic(rx);
            return writing;
        }catch(RuntimeException ex){return false;}
    }
    @Override public void onCharacteristicWrite(BluetoothGatt g,BluetoothGattCharacteristic c,int s){
        post(g,()->{
            writing=false;
            String next=queuedCommand;
            queuedCommand=null;
            if(s!=0 && !"STOP".equals(next)) host.writeFailed(this);
            else if(next!=null && !send(next)) host.writeFailed(this);
        });
    }
    @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c){
        receive(g,c,c.getValue());
    }
    @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] data){
        receive(g,c,data);
    }
    void receive(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] data){
        if(data==null||!nus(3).equals(c.getUuid()))return;
        long at=SystemClock.elapsedRealtime();
        String chunk=new String(data,StandardCharsets.UTF_8);
        post(g,()->{
            partial.append(chunk);
            int n;
            while((n=partial.indexOf("$"))>=0){
                String frame=partial.substring(0,n).trim();partial.delete(0,n+1);
                if(!frame.isEmpty())host.frame(this,frame,at);
            }
            if(partial.length()>65536)fail("Dữ liệu sai định dạng");
        });
    }
}
