package com.ssalab.logger.ui.update;
import android.content.Context;
import android.bluetooth.le.ScanResult;
import android.os.Handler;
import android.os.Looper;
import com.ssalab.logger.ble.BleManager;
import com.ssalab.logger.data.ImuSample;
import com.ssalab.logger.data.UpdateLock;
import java.util.List;

/** Retains credentials while Android Wi-Fi settings or the browser is in front. */
public final class WearableUpdater implements BleManager.Listener {
    private static WearableUpdater instance;
    public static synchronized WearableUpdater get(Context c) {
        if (instance == null) instance = new WearableUpdater(c.getApplicationContext());
        return instance;
    }
    private final BleManager ble;
    private final Handler main = new Handler(Looper.getMainLooper());
    public String status = com.ssalab.logger.ui.AppText.t("Kết nối Bluetooth, bật Wi-Fi cập nhật rồi chọn file firmware .bin.");
    public String ssid = "", password = "", version = com.ssalab.logger.ui.AppText.t("Chưa đọc được phiên bản");
    public boolean pending, active;
    private long generation;
    private WearableUpdater(Context c) { ble = BleManager.get(c); ble.addPersistentListener(this); }
    public void start() {
        if (active || pending) return;
        if (!ble.send("OTA_BEGIN")) { status = com.ssalab.logger.ui.AppText.t("Hãy kết nối thiết bị qua Bluetooth trước."); return; }
        pending = true; UpdateLock.deviceBusy = true;
        status = com.ssalab.logger.ui.AppText.t("Đang mở Wi-Fi cập nhật…");
        long token = ++generation;
        main.postDelayed(() -> {
            if (pending && generation == token) {
                pending = false;
                // A lost reply does not prove that Wi-Fi failed to open.
                status = com.ssalab.logger.ui.AppText.t("Chưa nhận được phản hồi OTA. Chạm Tắt Wi-Fi cập nhật để thử hủy; firmware cũ cần nạp hỗ trợ OTA bằng cáp lần đầu.");
            }
        }, 10000);
    }
    public void stop() {
        if (!ble.send("OTA_CANCEL")) { status = com.ssalab.logger.ui.AppText.t("Chưa gửi được lệnh tắt. Wi-Fi cập nhật tự tắt sau 5 phút không thao tác."); return; }
        status = com.ssalab.logger.ui.AppText.t("Đang yêu cầu tắt Wi-Fi cập nhật…");
    }
    public void query() { if (ble.isConnected()) ble.send("OTA_STATUS"); }
    @Override public void onMessage(String message) {
        if (message.startsWith("OTA:READY,")) {
            String[] fields = message.split(",");
            if (fields.length < 4) return;
            ssid = fields[2]; password = fields[3]; version = fields[1];
            active = true; pending = false; UpdateLock.deviceBusy = true; generation++;
            status = com.ssalab.logger.ui.AppText.t("1. Kết nối Wi-Fi ") + ssid + com.ssalab.logger.ui.AppText.t("\n2. Mở trang cập nhật, chọn firmware .bin và chờ thiết bị khởi động lại.");
        } else if (message.startsWith("OTA:OFF,")) {
            version = message.substring(8); clear(); status = com.ssalab.logger.ui.AppText.t("Thiết bị ") + version + com.ssalab.logger.ui.AppText.t(" · Wi-Fi cập nhật đã tắt.");
        } else if (message.startsWith("OTA:REBOOT")) {
            clear(); status = com.ssalab.logger.ui.AppText.t("Đã ghi firmware. Đang chờ thiết bị khởi động lại; kết nối BLE để kiểm tra phiên bản.");
        } else if (message.startsWith("OTA:ERROR,")) {
            status = com.ssalab.logger.ui.AppText.t("Chưa cập nhật được: ") + message.substring(10);
            pending = false;
        } else if (message.startsWith("ERR_OTA")) {
            pending = false;
            if (!active) UpdateLock.deviceBusy = false;
            status = com.ssalab.logger.ui.AppText.t("Thiết bị chưa sẵn sàng cập nhật: ") + message;
        } else if (message.startsWith("ERR_") && pending) {
            clear(); status = com.ssalab.logger.ui.AppText.t("Firmware hiện tại chưa hỗ trợ OTA hoặc thiết bị đang bận. Cần nạp firmware hỗ trợ OTA bằng cáp lần đầu.");
        }
    }
    private void clear() { generation++; pending = active = false; UpdateLock.deviceBusy = false; ssid = password = ""; }
    @Override public void onStatus(String message) {
        if (message.startsWith("Đã kết nối ") && UpdateLock.deviceBusy) main.postDelayed(this::query, 700);
        if ("BLE_DISCONNECTED".equals(message) && (active || pending))
            status = com.ssalab.logger.ui.AppText.t("BLE tạm ngắt. Nếu đang tải firmware, tiếp tục theo dõi trong trình duyệt. Wi-Fi tự tắt sau 5 phút không thao tác.");
    }
    @Override public void onScanResults(List<ScanResult> results) {}
    @Override public void onImuBatch(List<ImuSample> samples, long receivedAtMs) {}
}
