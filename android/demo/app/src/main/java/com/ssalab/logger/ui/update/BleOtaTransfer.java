package com.ssalab.logger.ui.update;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import com.ssalab.logger.ble.BleManager;
import com.ssalab.logger.data.UpdateLock;
import java.io.*;
import java.util.Locale;
import java.util.zip.CRC32;

/** Stop-and-wait firmware transfer: each flash write must be acknowledged by the wearable. */
public final class BleOtaTransfer implements BleManager.Listener {
    private static BleOtaTransfer instance;
    public static synchronized BleOtaTransfer get(Context context) {
        if (instance == null) instance = new BleOtaTransfer(context.getApplicationContext());
        return instance;
    }
    private final Context context;
    private final BleManager ble;
    private final Handler main = new Handler(Looper.getMainLooper());
    private File staged;
    private InputStream stream;
    private long size, sent;
    private int sequence, retries;
    private byte[] pending;
    private boolean writing, awaitingAck, ackEarly;
    private String phase = "idle";
    public String status = com.ssalab.logger.ui.AppText.t("Chọn firmware .bin của thiết bị để cập nhật qua Bluetooth.");
    public int progress;
    public boolean busy;
    private boolean abortPending;
    private final Runnable abortFallback;
    private final Runnable timeout = () -> {
        if (!busy) return;
        if ("sending".equals(phase) && pending != null && !writing && retries++ < 3) {
            awaitingAck = false;
            sendFrame();
        } else if ("sending".equals(phase) && writing) {
            fail(com.ssalab.logger.ui.AppText.t("Bluetooth không phản hồi khi truyền khối dữ liệu."));
        } else fail(com.ssalab.logger.ui.AppText.t("Thiết bị không phản hồi. Kiểm tra kết nối và thử lại."));
    };
    private BleOtaTransfer(Context context) {
        this.context=context;ble=BleManager.get(context);ble.addPersistentListener(this);
        abortFallback = () -> {
            if(abortPending){if(ble.isConnected())ble.disconnect();abortPending=false;UpdateLock.deviceBusy=false;}
        };
    }
    public void start(Uri uri) {
        if (busy || abortPending || UpdateLock.deviceBusy) { status=com.ssalab.logger.ui.AppText.t("Thiết bị đang bận cập nhật. Hãy chờ phiên trước kết thúc.");return; }
        if (!ble.isConnected()) { status=com.ssalab.logger.ui.AppText.t("Hãy kết nối thiết bị trước khi cập nhật.");return; }
        if (!ble.supportsBleOta()) {status=com.ssalab.logger.ui.AppText.t("BLE chưa hỗ trợ gói lớn. Thử kết nối lại hoặc chọn cập nhật Wi-Fi.");return;}
        busy=true;UpdateLock.deviceBusy=true;phase="preparing";progress=0;
        status=com.ssalab.logger.ui.AppText.t("Đang kiểm tra firmware…");
        new Thread(() -> {
            File file = new File(context.getCacheDir(),"wearable-ble-ota.bin");
            CRC32 crc = new CRC32();long length=0;
            try (InputStream in=context.getContentResolver().openInputStream(uri);
                 OutputStream out=new FileOutputStream(file)) {
                if (in==null) throw new IOException(com.ssalab.logger.ui.AppText.t("Không mở được firmware"));
                byte[] buffer=new byte[8192];int n;boolean first=true;
                while((n=in.read(buffer))!=-1) {
                    if(first){if(n==0) continue;first=false;if((buffer[0]&255)!=0xE9) throw new IOException(com.ssalab.logger.ui.AppText.t("Đây không phải firmware ESP32 hợp lệ"));}
                    length+=n;if(length>8_000_000) throw new IOException(com.ssalab.logger.ui.AppText.t("Firmware vượt giới hạn 8 MB"));
                    out.write(buffer,0,n);crc.update(buffer,0,n);
                }
                if(length<32) throw new IOException(com.ssalab.logger.ui.AppText.t("Firmware quá nhỏ"));
                final long count=length, checksum=crc.getValue();
                main.post(() -> {
                    if(!busy || !"preparing".equals(phase)) return;
                    staged=file;size=count;sent=0;sequence=0;
                    phase="arming";status=com.ssalab.logger.ui.AppText.t("Giữ nút trên thiết bị 2 giây để cho phép cập nhật.");
                    if(!ble.send("OB_ARM")) {fail(com.ssalab.logger.ui.AppText.t("Không gửi được yêu cầu cập nhật."));return;}
                    deadline(35000);
                    expectedCrc=checksum;
                });
            } catch(Exception error) {main.post(() -> {if(busy && "preparing".equals(phase)) fail(error.getMessage());});}
        },"ble-ota-prepare").start();
    }
    private long expectedCrc;
    private void deadline(long delay) {main.removeCallbacks(timeout);main.postDelayed(timeout,delay);}
    private void next() {
        if(!busy || !"sending".equals(phase)) return;
        if(sent==size){phase="finishing";status=com.ssalab.logger.ui.AppText.t("Đã gửi xong. Đang xác minh firmware trên thiết bị…");
            if(!ble.send("OB_END")) fail(com.ssalab.logger.ui.AppText.t("Không gửi được yêu cầu xác minh.")); else deadline(15000);return;}
        try {
            byte[] data=new byte[(int)Math.min(128,size-sent)];
            int offset=0;while(offset<data.length){int read=stream.read(data,offset,data.length-offset);if(read<0) throw new EOFException();offset+=read;}
            byte[] frame=new byte[data.length+7];frame[0]=(byte)0xA5;frame[1]=0x5A;
            frame[2]=(byte)sequence;frame[3]=(byte)(sequence>>>8);frame[4]=(byte)data.length;
            System.arraycopy(data,0,frame,5,data.length);
            int crc=0xFFFF;for(int i=2;i<data.length+5;i++){crc^=(frame[i]&255)<<8;for(int b=0;b<8;b++)crc=(crc&0x8000)!=0?((crc<<1)^0x1021)&0xFFFF:(crc<<1)&0xFFFF;}
            frame[frame.length-2]=(byte)crc;frame[frame.length-1]=(byte)(crc>>>8);
            pending=frame;retries=0;sendFrame();
        }catch(IOException error){fail(com.ssalab.logger.ui.AppText.t("Không đọc được firmware đã chọn."));}
    }
    private void sendFrame(){
        writing=true;awaitingAck=false;ackEarly=false;
        if(!ble.writeOtaFrame(pending)){writing=false;fail(com.ssalab.logger.ui.AppText.t("Không gửi được khối firmware qua Bluetooth."));return;}
        deadline(5000);
    }
    @Override public void onOtaWriteResult(boolean success) {
        if(!busy || !"sending".equals(phase) || !writing)return;
        writing=false;if(!success){fail(com.ssalab.logger.ui.AppText.t("Bluetooth báo lỗi khi ghi firmware."));return;}
        awaitingAck=true;
        if (ackEarly) {completeBlock();return;}
        deadline(3500);
    }
    @Override public void onMessage(String message){
        if (abortPending && "OB_OFF".equals(message)) {
            abortPending=false;main.removeCallbacks(abortFallback);UpdateLock.deviceBusy=false;return;
        }
        if(!busy)return;
        if(message.startsWith("OB_ERR,")){fail(com.ssalab.logger.ui.AppText.t("Thiết bị từ chối cập nhật: ")+message.substring(7));return;}
        if("OB_HOLD".equals(message) && "arming".equals(phase)){
            phase="holding";status=com.ssalab.logger.ui.AppText.t("Giữ nút trên thiết bị 2 giây (trong vòng 30 giây).");deadline(35000);
        } else if(message.startsWith("OB_READY,") && "holding".equals(phase)){
            long capacity;try{capacity=Long.parseLong(message.substring(9));}catch(NumberFormatException ex){fail(com.ssalab.logger.ui.AppText.t("Thiết bị báo dung lượng không hợp lệ."));return;}
            if(size>capacity){fail(com.ssalab.logger.ui.AppText.t("Firmware lớn hơn phân vùng cập nhật của thiết bị."));return;}
            phase="starting";status=com.ssalab.logger.ui.AppText.t("Thiết bị đã xác nhận. Đang bắt đầu truyền…");
            String command="OB_BEGIN,"+size+","+String.format(Locale.US,"%08X",expectedCrc);
            if(!ble.send(command))fail(com.ssalab.logger.ui.AppText.t("Không bắt đầu truyền được firmware."));else deadline(10000);
        } else if("OB_GO".equals(message) && "starting".equals(phase)){
            try{stream=new FileInputStream(staged);}catch(IOException error){fail(com.ssalab.logger.ui.AppText.t("Không đọc được firmware."));return;}
            phase="sending";status=com.ssalab.logger.ui.AppText.t("Đang truyền firmware qua Bluetooth…");next();
        } else if(message.startsWith("OB_ACK,") && "sending".equals(phase)){
            int ack;try{ack=Integer.parseInt(message.substring(7));}catch(NumberFormatException ex){return;}
            if(ack!=sequence)return;
            // Firmware only ACKs a block after its flash write succeeds.
            if (writing) {ackEarly=true;return;}
            completeBlock();
        } else if(message.startsWith("OB_NACK,") && "sending".equals(phase) && !writing){
            if(retries++>=3){fail(com.ssalab.logger.ui.AppText.t("Thiết bị liên tiếp báo lỗi gói firmware."));return;}
            sendFrame();
        } else if("OB_DONE".equals(message) && "finishing".equals(phase)){
            finish();progress=100;status=com.ssalab.logger.ui.AppText.t("Đã cập nhật. Thiết bị đang khởi động lại; hãy kết nối để xem phiên bản.");
        }
    }
    private void completeBlock() {
        main.removeCallbacks(timeout);writing=false;awaitingAck=false;ackEarly=false;
        sent+=pending.length-7;sequence++;progress=(int)(sent*100/size);
        status=com.ssalab.logger.ui.AppText.t("Đang cập nhật thiết bị · ")+progress+"%";pending=null;next();
    }
    @Override public void onStatus(String message){
        if ("BLE_DISCONNECTED".equals(message)) {
            if(busy) fail(com.ssalab.logger.ui.AppText.t("Mất kết nối Bluetooth trong khi cập nhật."));
            if(abortPending){abortPending=false;main.removeCallbacks(abortFallback);UpdateLock.deviceBusy=false;}
        }
    }
    @Override public void onScanResults(java.util.List<android.bluetooth.le.ScanResult> results){}
    public void cancel(){if(!busy)return;requestAbort();finish();status=com.ssalab.logger.ui.AppText.t("Đã yêu cầu hủy cập nhật.");}
    private void fail(String error){if(!busy)return;requestAbort();finish();status=error==null?com.ssalab.logger.ui.AppText.t("Cập nhật thất bại."):error;}
    private void requestAbort(){
        if(!ble.isConnected())return;
        abortPending=true;
        if(!ble.send("OB_ABORT")) ble.disconnect();
        else {main.removeCallbacks(abortFallback);main.postDelayed(abortFallback,6000);}
    }
    private void finish(){busy=false;phase="idle";writing=false;awaitingAck=false;ackEarly=false;pending=null;if(!abortPending)UpdateLock.deviceBusy=false;main.removeCallbacks(timeout);
        try{if(stream!=null)stream.close();}catch(IOException ignored){}stream=null;
        if(staged!=null)staged.delete();staged=null;
    }
}
