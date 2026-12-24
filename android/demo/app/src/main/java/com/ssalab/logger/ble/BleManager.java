package com.ssalab.logger.ble;

import android.annotation.SuppressLint;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import androidx.annotation.NonNull;
import com.ssalab.logger.data.AppState;
import com.ssalab.logger.data.ImuSample;
import com.ssalab.logger.data.RecognitionResult;
import com.ssalab.logger.data.RecognitionStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class BleManager {
    public interface Listener {
        void onScanResults(List<ScanResult> results);
        void onStatus(String message);
        void onMessage(String message);
        default void onOtaWriteResult(boolean success) {}
        default void onImuSample(ImuSample sample, long receivedAtMs) { onMessage(sample.message); }
        default void onImuBatch(List<ImuSample> samples, long receivedAtMs) {
            for (ImuSample sample : samples) onImuSample(sample, receivedAtMs);
        }
    }

    public static final UUID SERVICE_UUID = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E");
    public static final UUID RX_UUID = UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E");
    public static final UUID TX_UUID = UUID.fromString("6E400003-B5A3-F393-E0A9-E50E24DCCA9E");
    private static final UUID CCCD_UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    private static BleManager instance;
    public static synchronized BleManager get(Context context) {
        if (instance == null) instance = new BleManager(context.getApplicationContext());
        return instance;
    }

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, ScanResult> devices = new LinkedHashMap<>();
    private BluetoothLeScanner scanner;
    private volatile BluetoothGatt gatt;
    private BluetoothGattCharacteristic rx;
    private boolean realtimePriorityRequested;
    private BluetoothDevice lastDevice;
    private final RecognitionStream recognitionStream = new RecognitionStream();
    private volatile boolean notificationReady;
    private boolean mtuPending;
    private volatile int negotiatedMtu = 23;
    private boolean otaWritePending;
    private final Runnable mtuTimeout = () -> {
        if (mtuPending && gatt != null) {
            mtuPending = false;
            enableNotifications(gatt, BluetoothGatt.GATT_SUCCESS);
        }
    };
    private final java.util.concurrent.ExecutorService decoderWorker = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "imu-decoder"); thread.setDaemon(true); return thread;
    });
    private final com.ssalab.logger.data.BleFrameDecoder decoder = new com.ssalab.logger.data.BleFrameDecoder();
    private volatile long transportGeneration;
    private long decoderGeneration = -1;
    private final Runnable connectionTimeout = () -> failConnection(com.ssalab.logger.ui.AppText.t("Kết nối quá lâu. Đang thử lại…"));
    private boolean manualDisconnect = false;
    private int reconnectAttempts = 0;
    private static final int MAX_RECONNECT_ATTEMPTS = 4;
    private static final long AUTO_SEARCH_RETRY_MS = 5000L;
    private boolean autoSearchEnabled = false;
    private boolean autoConnectingSavedDevice = false;

    private static final String PREFS_NAME = "ble_saved_device";
    private static final String PREF_LAST_DEVICE_ADDRESS = "last_device_address";
    private static final String PREF_LAST_DEVICE_NAME = "last_device_name";
    private Listener listener;
    private final java.util.concurrent.CopyOnWriteArrayList<Listener>
            persistentListeners =
            new java.util.concurrent.CopyOnWriteArrayList<>();
    private boolean scanning;
    private final Runnable stopScanRunnable = this::stopScan;
    private final Runnable autoSearchRunnable = this::runAutoSearchCycle;
    private boolean publishScheduled = false;
    private final Runnable publishRunnable = () -> { publishScheduled = false; publishDevicesNow(); };

    private BleManager(Context context) { this.context = context; }
    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** A departing Fragment must not detach a newer screen's listener. */
    public void removeListener(Listener owner) {
        if (listener == owner) listener = null;
    }

    public void addPersistentListener(Listener listener) {
        if (listener != null &&
                !persistentListeners.contains(listener)) {
            persistentListeners.add(listener);
        }
    }

    public void removePersistentListener(Listener listener) {
        if (listener != null) {
            persistentListeners.remove(listener);
        }
    }
    public boolean isConnected() { return gatt != null && rx != null && notificationReady; }
    public boolean supportsBleOta() { return isConnected() && negotiatedMtu >= 145; }
    /** Caller waits for the GATT callback and firmware acknowledgement before the next block. */
    @SuppressLint("MissingPermission")
    public boolean writeOtaFrame(byte[] frame) {
        if (!supportsBleOta() || frame == null || frame.length > negotiatedMtu - 3 || otaWritePending) return false;
        otaWritePending = true;
        rx.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
        rx.setValue(frame);
        try { if (gatt.writeCharacteristic(rx)) return true; }
        catch (SecurityException | IllegalStateException ignored) {}
        otaWritePending = false; return false;
    }

    @SuppressLint("MissingPermission")
    public void startScan() {
        stopScan();

        BluetoothManager manager =
                (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();

        if (adapter == null) {
            status(com.ssalab.logger.ui.AppText.t("Điện thoại không hỗ trợ Bluetooth"));
            return;
        }
        if (!adapter.isEnabled()) {
            status(com.ssalab.logger.ui.AppText.t("Hãy bật Bluetooth rồi quét lại"));
            return;
        }

        scanner = adapter.getBluetoothLeScanner();
        if (scanner == null) {
            status(com.ssalab.logger.ui.AppText.t("Không thể mở bộ quét BLE"));
            return;
        }

        devices.clear();
        publishDevices();
        scanning = true;

        ScanSettings settings = new ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
                .setReportDelay(0)
                .build();

        try {
            scanner.startScan(null, settings, scanCallback);
            status(com.ssalab.logger.ui.AppText.t("Đang quét BLE… đưa ActivityLogger lại gần điện thoại"));
            main.removeCallbacks(stopScanRunnable);
            main.postDelayed(stopScanRunnable, 15000);
        } catch (SecurityException error) {
            scanning = false;
            status(com.ssalab.logger.ui.AppText.t("Chưa cấp đủ quyền Bluetooth"));
        }
    }

    @SuppressLint("MissingPermission")
    public void stopScan() {
        main.removeCallbacks(stopScanRunnable);
        if (scanning && scanner != null) {
            try {
                scanner.stopScan(scanCallback);
            } catch (SecurityException ignored) {
            }
        }
        scanning = false;
    }

    @SuppressLint("MissingPermission")
    public void connect(@NonNull ScanResult result) {
        stopScan();
        main.removeCallbacks(reconnectRunnable);
        closeGattOnly();

        lastDevice = result.getDevice();
        manualDisconnect = false;
        reconnectAttempts = 0;

        saveLastDevice(
                lastDevice.getAddress(),
                displayName(result)
        );

        status(com.ssalab.logger.ui.AppText.t("Đang kết nối ") + displayName(result) + "…");
        openGatt();
    }

    private void saveLastDevice(
            String address,
            String name
    ) {
        if (address == null || address.trim().isEmpty()) {
            return;
        }

        context.getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
        )
        .edit()
        .putString(
                PREF_LAST_DEVICE_ADDRESS,
                address.trim()
        )
        .putString(
                PREF_LAST_DEVICE_NAME,
                name == null ? "" : name
        )
        .apply();
    }

    public String getSavedDeviceAddress() {
        return context.getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
        ).getString(
                PREF_LAST_DEVICE_ADDRESS,
                ""
        );
    }

    public String getSavedDeviceName() {
        return context.getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
        ).getString(
                PREF_LAST_DEVICE_NAME,
                ""
        );
    }

    public void clearSavedDevice() {
        context.getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
        )
        .edit()
        .remove(PREF_LAST_DEVICE_ADDRESS)
        .remove(PREF_LAST_DEVICE_NAME)
        .apply();

        lastDevice = null;
        autoSearchEnabled = false;
        autoConnectingSavedDevice = false;
        main.removeCallbacks(autoSearchRunnable);
    }

    @SuppressLint("MissingPermission")
    public boolean autoConnectSavedDevice() {
        String address = getSavedDeviceAddress();

        if (address == null || address.trim().isEmpty()) {
            return false;
        }

        manualDisconnect = false;
        autoSearchEnabled = true;
        autoConnectingSavedDevice = false;

        main.removeCallbacks(autoSearchRunnable);
        main.post(autoSearchRunnable);
        return true;
    }

    @SuppressLint("MissingPermission")
    private void runAutoSearchCycle() {
        if (!autoSearchEnabled || manualDisconnect || isConnected()) {
            return;
        }

        BluetoothManager manager =
                (BluetoothManager) context.getSystemService(
                        Context.BLUETOOTH_SERVICE
                );

        BluetoothAdapter adapter =
                manager == null ? null : manager.getAdapter();

        if (adapter == null) {
            status(com.ssalab.logger.ui.AppText.t("Điện thoại không hỗ trợ Bluetooth"));
            scheduleNextAutoSearch();
            return;
        }

        if (!adapter.isEnabled()) {
            status(com.ssalab.logger.ui.AppText.t("Đang chờ Bluetooth được bật để tự kết nối thiết bị cũ…"));
            scheduleNextAutoSearch();
            return;
        }

        if (autoConnectingSavedDevice) {
            scheduleNextAutoSearch();
            return;
        }

        // Quét lại theo chu kỳ. scanCallback sẽ so MAC và tự kết nối.
        if (!scanning) {
            startScan();
        }

        scheduleNextAutoSearch();
    }

    private void scheduleNextAutoSearch() {
        if (!autoSearchEnabled || manualDisconnect || isConnected()) {
            return;
        }

        main.removeCallbacks(autoSearchRunnable);
        main.postDelayed(
                autoSearchRunnable,
                AUTO_SEARCH_RETRY_MS
        );
    }

    @SuppressLint("MissingPermission")
    private void maybeAutoConnectSavedDevice(ScanResult result) {
        if (!autoSearchEnabled
                || manualDisconnect
                || autoConnectingSavedDevice
                || isConnected()
                || result == null
                || result.getDevice() == null) {
            return;
        }

        String savedAddress = getSavedDeviceAddress();
        String foundAddress = result.getDevice().getAddress();

        if (savedAddress == null
                || savedAddress.trim().isEmpty()
                || foundAddress == null
                || !savedAddress.equalsIgnoreCase(foundAddress)) {
            return;
        }

        autoConnectingSavedDevice = true;
        main.removeCallbacks(autoSearchRunnable);

        String name = displayName(result);
        status(com.ssalab.logger.ui.AppText.t("Đã tìm thấy ") + name + com.ssalab.logger.ui.AppText.t(", đang tự kết nối…"));

        // connect() sẽ stopScan(), lưu lại MAC và mở GATT.
        connect(result);
    }

    @SuppressLint("MissingPermission")
    public void disconnect() {
        manualDisconnect = true;
        autoSearchEnabled = false;
        autoConnectingSavedDevice = false;
        reconnectAttempts = 0;
        main.removeCallbacks(reconnectRunnable);
        main.removeCallbacks(autoSearchRunnable);

        if (gatt != null) {
            try { gatt.disconnect(); } catch (Exception ignored) {}
        }

        closeGattOnly();
        AppState.get().setConnected(false);
        AppState.get().setRecognizing(false);
        AppState.get().setRecognitionStartEpochMs(0L);
        status("BLE_DISCONNECTED");
        status(com.ssalab.logger.ui.AppText.t("Đã ngắt kết nối BLE"));
    }

    private void saveRecognition(String reason) {
        com.ssalab.logger.model.RecognitionItem item = AppState.get().finishRecognitionSession(reason);
        if (item != null) com.ssalab.logger.data.SessionSaveManager.get(context).save(item);
    }

    private void closeGattOnly() {
        saveRecognition("disconnected");
        main.removeCallbacks(connectionTimeout);
        main.removeCallbacks(mtuTimeout);
        mtuPending = false;
        negotiatedMtu = 23; otaWritePending = false;
        notificationReady = false;
        recognitionStream.stop();
        transportGeneration++;
        if (gatt != null) {
            try { gatt.close(); } catch (Exception ignored) {}
        }
        gatt = null;
        rx = null;
        realtimePriorityRequested = false;
        AppState.get().setConnected(false);
        AppState.get().setRecognizing(false);
        AppState.get().setRecognitionStartEpochMs(0L);
    }

    @SuppressLint("MissingPermission")
    private void openGatt() {
        try {
            gatt = lastDevice.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE);
            if (gatt == null) { failConnection(com.ssalab.logger.ui.AppText.t("Không mở được kết nối Bluetooth")); return; }
            main.postDelayed(connectionTimeout, 15000);
        } catch (SecurityException | IllegalStateException error) {
            failConnection(com.ssalab.logger.ui.AppText.t("Không mở được Bluetooth. Kiểm tra quyền và thử lại."));
        }
    }

    private void failConnection(String message) {
        closeGattOnly();
        autoConnectingSavedDevice = false;
        status("BLE_DISCONNECTED");
        status(message);
        if (!manualDisconnect && lastDevice != null) {
            main.removeCallbacks(reconnectRunnable);
            main.postDelayed(reconnectRunnable, 1200);
        }
    }

    private final Runnable reconnectRunnable = () -> reconnectLastDevice();

    @SuppressLint("MissingPermission")
    private void reconnectLastDevice() {
        if (manualDisconnect || lastDevice == null || isConnected()) return;

        if (reconnectAttempts >= MAX_RECONNECT_ATTEMPTS) {
            reconnectAttempts = 0;
            autoSearchEnabled = true;
            autoConnectingSavedDevice = false;
            status(com.ssalab.logger.ui.AppText.t("Chưa thấy thiết bị. App sẽ tiếp tục tự tìm BLE đã lưu…"));
            scheduleNextAutoSearch();
            return;
        }

        reconnectAttempts++;
        status(com.ssalab.logger.ui.AppText.t("Đang tự kết nối lại BLE (") + reconnectAttempts + "/" +
                MAX_RECONNECT_ATTEMPTS + ")…");

        closeGattOnly();

        openGatt();
    }

    @SuppressLint("MissingPermission")
    public boolean send(String command) {
        if (com.ssalab.logger.data.UpdateLock.deviceBusy && !command.startsWith("OTA_") && !command.startsWith("OB_")) {
            status(com.ssalab.logger.ui.AppText.t("Hãy tắt Wi-Fi cập nhật trước khi bắt đầu phiên mới")); return false;
        }
        if (!isConnected()) { status(com.ssalab.logger.ui.AppText.t("Thiết bị chưa sẵn sàng")); return false; }
        byte[] bytes = command.getBytes(StandardCharsets.UTF_8);
        rx.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
        rx.setValue(bytes);
        boolean ok;
        try { ok = gatt.writeCharacteristic(rx); }
        catch (SecurityException | IllegalStateException error) { ok = false; }
        if (!ok) status(com.ssalab.logger.ui.AppText.t("Không gửi được lệnh"));
        if (ok && "VIEW".equals(command)) {
            recognitionStream.start();
            AppState.get().setRecognitionResult(RecognitionResult.waiting());
            requestRealtimePriority(true);
        } else if (ok && (command.startsWith("DATASET,") || command.startsWith("DATASET_LABEL,"))) {
            // Keep merged SD collection responsive while labels switch without reopening BLE.
            requestRealtimePriority(true);
        } else if (ok && ("STOP".equals(command) || command.startsWith("START,"))) {
            saveRecognition("STOP".equals(command) ? "manual" : "mode_changed");
            recognitionStream.stop();
            requestRealtimePriority(false);
        }
        return ok;
    }

    @SuppressLint("MissingPermission")
    private void requestRealtimePriority(boolean enabled) {
        BluetoothGatt current = gatt;
        if (current == null || realtimePriorityRequested == enabled) return;
        try {
            // Best effort: the controller/peripheral decides the actual connection interval.
            if (current.requestConnectionPriority(enabled ? BluetoothGatt.CONNECTION_PRIORITY_HIGH
                    : BluetoothGatt.CONNECTION_PRIORITY_BALANCED)) realtimePriorityRequested = enabled;
        } catch (SecurityException | IllegalStateException ignored) {
            // Keep the existing connection usable when a priority update is unavailable.
        }
    }

    @SuppressLint("MissingPermission")
    public static String displayName(ScanResult r) {
        String name = deviceName(r);
        return name.isEmpty() ? com.ssalab.logger.ui.AppText.t("Thiết bị BLE") : name;
    }

    @SuppressLint("MissingPermission")
    public static String deviceName(ScanResult r) {
        String name = null;
        if (r != null && r.getScanRecord() != null) {
            name = r.getScanRecord().getDeviceName();
        }
        if ((name == null || name.trim().isEmpty()) && r != null && r.getDevice() != null) {
            try { name = r.getDevice().getName(); } catch (SecurityException ignored) {}
        }
        return name == null ? "" : name.trim();
    }

    private final ScanCallback scanCallback = new ScanCallback() {
        @Override public void onBatchScanResults(List<ScanResult> results) {
            for (ScanResult r : results) {
                if (r != null && r.getDevice() != null) {
                    if (!deviceName(r).isEmpty()) devices.put(r.getDevice().getAddress(), r);
                    maybeAutoConnectSavedDevice(r);
                }
            }
            publishDevices();
        }
        @Override public void onScanResult(int callbackType, ScanResult result) {
            if (result != null && result.getDevice() != null) {
                // An unnamed follow-up advertisement must not replace an earlier named one.
                if (!deviceName(result).isEmpty()) devices.put(result.getDevice().getAddress(), result);
                maybeAutoConnectSavedDevice(result);
                publishDevices();
            }
        }
        @Override public void onScanFailed(int errorCode) {
            scanning = false;
            String reason;
            switch (errorCode) {
                case SCAN_FAILED_ALREADY_STARTED: reason = com.ssalab.logger.ui.AppText.t("đã có phiên quét đang chạy"); break;
                case SCAN_FAILED_APPLICATION_REGISTRATION_FAILED: reason = com.ssalab.logger.ui.AppText.t("Android không đăng ký được bộ quét"); break;
                case SCAN_FAILED_INTERNAL_ERROR: reason = com.ssalab.logger.ui.AppText.t("lỗi Bluetooth nội bộ"); break;
                case SCAN_FAILED_FEATURE_UNSUPPORTED: reason = com.ssalab.logger.ui.AppText.t("thiết bị không hỗ trợ kiểu quét này"); break;
                default: reason = com.ssalab.logger.ui.AppText.t("mã ") + errorCode;
            }
            status(com.ssalab.logger.ui.AppText.t("Quét BLE lỗi: ") + reason);
            scheduleNextAutoSearch();
        }
    };

    private final BluetoothGattCallback gattCallback = new BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        @Override public void onConnectionStateChange(BluetoothGatt g, int statusCode, int newState) {
            decoderWorker.execute(() -> main.post(() -> {
                if (g != gatt) return;
                if (statusCode != BluetoothGatt.GATT_SUCCESS || newState == BluetoothProfile.STATE_DISCONNECTED) {
                    failConnection(manualDisconnect ? com.ssalab.logger.ui.AppText.t("Đã ngắt kết nối BLE") : com.ssalab.logger.ui.AppText.t("BLE bị ngắt, đang thử kết nối lại…"));
                } else if (newState == BluetoothProfile.STATE_CONNECTED) {
                    status(com.ssalab.logger.ui.AppText.t("Đã kết nối, đang tìm dịch vụ…"));
                    try {
                        if (!g.discoverServices()) failConnection(com.ssalab.logger.ui.AppText.t("Không tìm được dịch vụ thiết bị"));
                    } catch (SecurityException | IllegalStateException error) {
                        failConnection(com.ssalab.logger.ui.AppText.t("Không thể đọc dịch vụ Bluetooth"));
                    }
                }
            }));
        }
        @SuppressLint("MissingPermission")
        @Override public void onServicesDiscovered(BluetoothGatt g, int statusCode) {
            main.post(() -> negotiateMtu(g, statusCode));
        }
        @Override public void onMtuChanged(BluetoothGatt g, int mtu, int statusCode) {
            main.post(() -> {
                if (g != gatt || !mtuPending) return;
                main.removeCallbacks(mtuTimeout);
                mtuPending = false;
                negotiatedMtu = statusCode == BluetoothGatt.GATT_SUCCESS ? mtu : 23;
                // MTU is optional. Keep using the default when the peripheral rejects it.
                enableNotifications(g, BluetoothGatt.GATT_SUCCESS);
            });
        }
        @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c) {
            byte[] bytes = c.getValue();
            if (bytes != null) receiveNotification(g, c, bytes.clone());
        }
        @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c, byte[] value) {
            if (value != null) receiveNotification(g, c, value.clone());
        }
        @Override public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor descriptor, int statusCode) {
            main.post(() -> {
                if (g != gatt || !CCCD_UUID.equals(descriptor.getUuid())
                        || !TX_UUID.equals(descriptor.getCharacteristic().getUuid()) || notificationReady) return;
                if (statusCode != BluetoothGatt.GATT_SUCCESS) {
                    failConnection(com.ssalab.logger.ui.AppText.t("Không bật được dữ liệu trực tiếp. Đang thử lại…"));
                    return;
                }
                notificationReady = true;
                reconnectAttempts = 0;
                autoSearchEnabled = autoConnectingSavedDevice = false;
                main.removeCallbacks(connectionTimeout);
                main.removeCallbacks(autoSearchRunnable);
                String name = getSavedDeviceName();
                if (name == null || name.trim().isEmpty()) name = com.ssalab.logger.ui.AppText.t("Thiết bị BLE");
                AppState.get().connectionReady(name);
                status(com.ssalab.logger.ui.AppText.t("Đã kết nối ") + name);
            });
        }
        @Override public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic characteristic, int statusCode) {
            main.post(() -> {
                if (g != gatt) return;
                if (otaWritePending) {
                    otaWritePending = false;
                    for (Listener target : persistentListeners) target.onOtaWriteResult(statusCode == BluetoothGatt.GATT_SUCCESS);
                    if (listener != null && !persistentListeners.contains(listener)) listener.onOtaWriteResult(statusCode == BluetoothGatt.GATT_SUCCESS);
                }
                if (statusCode != BluetoothGatt.GATT_SUCCESS)
                    failConnection(com.ssalab.logger.ui.AppText.t("Thiết bị chưa nhận được lệnh. Hãy kết nối lại."));
            });
        }
    };

    @SuppressLint("MissingPermission")
    private void negotiateMtu(BluetoothGatt g, int statusCode) {
        if (g != gatt || notificationReady || mtuPending) return;
        if (statusCode != BluetoothGatt.GATT_SUCCESS) {
            enableNotifications(g, statusCode);
            return;
        }
        try {
            // A larger payload reduces fragmentation of a six-axis sample. Serialize
            // the CCCD write after this procedure; Android chooses the actual MTU.
            mtuPending = true;
            if (g.requestMtu(247)) {
                main.postDelayed(mtuTimeout, 1500);
                return;
            }
        } catch (SecurityException | IllegalStateException ignored) { }
        mtuPending = false;
        enableNotifications(g, BluetoothGatt.GATT_SUCCESS);
    }

    @SuppressLint("MissingPermission")
    private void enableNotifications(BluetoothGatt g, int statusCode) {
        if (g != gatt) return;
        if (statusCode != BluetoothGatt.GATT_SUCCESS) { failConnection(com.ssalab.logger.ui.AppText.t("Không đọc được dịch vụ BLE")); return; }
        BluetoothGattService service = g.getService(SERVICE_UUID);
        if (service == null) { failConnection(com.ssalab.logger.ui.AppText.t("Thiết bị không có dịch vụ ActivityLogger")); return; }
        rx = service.getCharacteristic(RX_UUID);
        BluetoothGattCharacteristic tx = service.getCharacteristic(TX_UUID);
        if (rx == null || tx == null) { failConnection(com.ssalab.logger.ui.AppText.t("Thiết bị thiếu kênh gửi hoặc nhận dữ liệu")); return; }
        BluetoothGattDescriptor cccd = tx.getDescriptor(CCCD_UUID);
        try {
            if (cccd == null || !g.setCharacteristicNotification(tx, true)) {
                failConnection(com.ssalab.logger.ui.AppText.t("Không bật được kênh dữ liệu cảm biến")); return;
            }
            cccd.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
            if (!g.writeDescriptor(cccd)) { failConnection(com.ssalab.logger.ui.AppText.t("Không đăng ký được dữ liệu trực tiếp")); return; }
            status(com.ssalab.logger.ui.AppText.t("Đang xác nhận kênh dữ liệu…"));
        } catch (SecurityException | IllegalStateException error) {
            failConnection(com.ssalab.logger.ui.AppText.t("Không thể đăng ký dữ liệu Bluetooth"));
        }
    }

    private void receiveNotification(BluetoothGatt g, BluetoothGattCharacteristic c, byte[] value) {
        if (!TX_UUID.equals(c.getUuid())) return;
        long receivedAt = SystemClock.elapsedRealtime();
        long generation = transportGeneration;
        decoderWorker.execute(() -> {
            if (generation != transportGeneration || g != gatt || !notificationReady) return;
            if (decoderGeneration != generation) { decoder.reset(); decoderGeneration = generation; }
            java.util.List<com.ssalab.logger.data.BleFrameDecoder.Frame> frames = decoder.accept(new String(value, StandardCharsets.UTF_8));
            if (frames.isEmpty()) return;
            main.post(() -> {
                if (g == gatt && notificationReady && generation == transportGeneration)
                    dispatchDecoded(frames, receivedAt);
            });
        });
    }

    /** UI thread only delivers decoded values; parsing six axes happens off the rendering thread. */
    private void dispatchDecoded(java.util.List<com.ssalab.logger.data.BleFrameDecoder.Frame> frames, long receivedAt) {
        List<ImuSample> batch = new ArrayList<>();
        for (com.ssalab.logger.data.BleFrameDecoder.Frame frame : frames) {
            if (frame.sample != null) { batch.add(frame.sample); continue; }
            dispatchImuBatch(batch, receivedAt); batch.clear();
            String msg = frame.message;
            if (msg.equals("ERR_OTA_ACTIVE")) {
                com.ssalab.logger.data.UpdateLock.deviceBusy = true;
                AppState.get().setRecording(false); AppState.get().setRecognizing(false);
                recognitionStream.stop();
            } else if (msg.startsWith("OTA:OFF,")) {
                com.ssalab.logger.data.UpdateLock.deviceBusy = false;
            }
            if (msg.startsWith("writing to file:") || msg.startsWith("RECORD:")) {
                saveRecognition("mode_changed"); recognitionStream.stop();
                AppState.get().setRecognizing(false); AppState.get().setRecording(true);
            } else if (msg.startsWith("STOP:")) {
                saveRecognition("device_stopped"); recognitionStream.stop();
                AppState.get().setRecognizing(false); AppState.get().setRecording(false);
            }
            RecognitionResult result = recognitionStream.accept(msg, receivedAt);
            if (result != null) AppState.get().setRecognitionResult(result);
            Listener current = listener;
            if (current != null) current.onMessage(msg);
            for (Listener persistent : persistentListeners) if (persistent != current) persistent.onMessage(msg);
        }
        dispatchImuBatch(batch, receivedAt);
    }

    private void dispatchImuBatch(List<ImuSample> batch, long receivedAt) {
        if (batch.isEmpty()) return;
        for (ImuSample sample : batch) {
            RecognitionResult result = recognitionStream.acceptImuLabel(sample.label, receivedAt);
            if (result != null) AppState.get().setRecognitionResult(result);
        }
        // Synchronous, read-only delivery. Consumers must not retain this reusable list.
        List<ImuSample> samples = Collections.unmodifiableList(batch);
        Listener current = listener;
        if (current != null) current.onImuBatch(samples, receivedAt);
        for (Listener persistent : persistentListeners)
            if (persistent != current) persistent.onImuBatch(samples, receivedAt);
    }

    private void dispatchFrame(Listener target, String message, ImuSample sample, long receivedAt) {
        if (sample == null) target.onMessage(message);
        else target.onImuSample(sample, receivedAt);
    }

    private void publishDevices() {
        if (publishScheduled) return;
        publishScheduled = true;
        main.postDelayed(publishRunnable, 200);
    }

    private void publishDevicesNow() {
        List<ScanResult> copy = new ArrayList<>(devices.values());
        copy.sort((a,b) -> Integer.compare(b.getRssi(), a.getRssi()));
        Listener current = listener;

        if (current != null) {
            current.onScanResults(copy);
        }

        for (Listener persistent : persistentListeners) {
            if (persistent != current) {
                persistent.onScanResults(copy);
            }
        }
    }

    private void status(String s) {
        main.post(() -> {
            Listener current = listener;

            if (current != null) {
                current.onStatus(s);
            }

            for (Listener persistent : persistentListeners) {
                if (persistent != current) {
                    persistent.onStatus(s);
                }
            }
        });
    }
}
