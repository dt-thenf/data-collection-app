package com.ssalab.logger.ble;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import com.ssalab.logger.data.AppState;
import com.ssalab.logger.data.BleFrameDecoder;
import com.ssalab.logger.data.ImuSample;
import com.ssalab.logger.data.RecognitionResult;
import com.ssalab.logger.data.RecognitionStream;
import com.ssalab.logger.data.SessionSaveManager;
import com.ssalab.logger.data.UpdateLock;
import com.ssalab.logger.model.RecognitionItem;
import com.ssalab.logger.ui.AppText;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicLong;

/* JADX INFO: loaded from: classes5.dex */
public final class BleManager {
    private static final long AUTO_SEARCH_RETRY_MS = 5000;
    private static final int MAX_RECONNECT_ATTEMPTS = 4;
    private static final String PREFS_NAME = "ble_saved_device";
    private static final String PREF_LAST_DEVICE_ADDRESS = "last_device_address";
    private static final String PREF_LAST_DEVICE_NAME = "last_device_name";
    private static BleManager instance;
    private final Context context;
    private volatile BluetoothGatt gatt;
    private BluetoothDevice lastDevice;
    private Listener listener;
    private boolean mtuPending;
    private volatile boolean notificationReady;
    private boolean otaWritePending;
    private boolean realtimePriorityRequested;
    private BluetoothGattCharacteristic rx;
    private BluetoothLeScanner scanner;
    private boolean scanning;
    public static final UUID SERVICE_UUID = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E");
    public static final UUID RX_UUID = UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E");
    public static final UUID TX_UUID = UUID.fromString("6E400003-B5A3-F393-E0A9-E50E24DCCA9E");
    private static final UUID CCCD_UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, ScanResult> devices = new LinkedHashMap();
    private final RecognitionStream recognitionStream = new RecognitionStream();
    private volatile int negotiatedMtu = 23;
    private final Runnable mtuTimeout = new Runnable() { // from class: com.ssalab.logger.ble.BleManager$$ExternalSyntheticLambda5
        @Override // java.lang.Runnable
        public final void run() {
            BleManager.this.lambda$new$0();
        }
    };
    private final ExecutorService decoderWorker = Executors.newSingleThreadExecutor(new ThreadFactory() { // from class: com.ssalab.logger.ble.BleManager$$ExternalSyntheticLambda6
        @Override // java.util.concurrent.ThreadFactory
        public final Thread newThread(Runnable runnable) {
            return BleManager.lambda$new$1(runnable);
        }
    });
    private final BleFrameDecoder decoder = new BleFrameDecoder();
    private final AtomicLong transportGeneration = new AtomicLong(0);
    private long decoderGeneration = -1;
    private final Runnable connectionTimeout = new Runnable() { // from class: com.ssalab.logger.ble.BleManager$$ExternalSyntheticLambda7
        @Override // java.lang.Runnable
        public final void run() {
            BleManager.this.lambda$new$2();
        }
    };
    private boolean manualDisconnect = false;
    private int reconnectAttempts = 0;
    private boolean autoSearchEnabled = false;
    private boolean autoConnectingSavedDevice = false;
    private final CopyOnWriteArrayList<Listener> persistentListeners = new CopyOnWriteArrayList<>();
    private final Runnable stopScanRunnable = new Runnable() { // from class: com.ssalab.logger.ble.BleManager$$ExternalSyntheticLambda8
        @Override // java.lang.Runnable
        public final void run() {
            BleManager.this.stopScan();
        }
    };
    private final Runnable autoSearchRunnable = new Runnable() { // from class: com.ssalab.logger.ble.BleManager$$ExternalSyntheticLambda9
        @Override // java.lang.Runnable
        public final void run() {
            BleManager.this.runAutoSearchCycle();
        }
    };
    private boolean publishScheduled = false;
    private final Runnable publishRunnable = new Runnable() { // from class: com.ssalab.logger.ble.BleManager$$ExternalSyntheticLambda10
        @Override // java.lang.Runnable
        public final void run() {
            BleManager.this.lambda$new$3();
        }
    };
    private final Runnable reconnectRunnable = new Runnable() { // from class: com.ssalab.logger.ble.BleManager$$ExternalSyntheticLambda11
        @Override // java.lang.Runnable
        public final void run() {
            BleManager.this.reconnectLastDevice();
        }
    };
    private final ScanCallback scanCallback = new ScanCallback() { // from class: com.ssalab.logger.ble.BleManager.1
        @Override // android.bluetooth.le.ScanCallback
        public void onBatchScanResults(List<ScanResult> list) {
            for (ScanResult scanResult : list) {
                if (scanResult != null && scanResult.getDevice() != null) {
                    if (!BleManager.deviceName(scanResult).isEmpty()) {
                        BleManager.this.devices.put(scanResult.getDevice().getAddress(), scanResult);
                    }
                    BleManager.this.maybeAutoConnectSavedDevice(scanResult);
                }
            }
            BleManager.this.publishDevices();
        }

        @Override // android.bluetooth.le.ScanCallback
        public void onScanFailed(int i) {
            String strT;
            BleManager.this.scanning = false;
            switch (i) {
                case 1:
                    strT = AppText.t("đã có phiên quét đang chạy");
                    break;
                case 2:
                    strT = AppText.t("Android không đăng ký được bộ quét");
                    break;
                case 3:
                    strT = AppText.t("lỗi Bluetooth nội bộ");
                    break;
                case 4:
                    strT = AppText.t("thiết bị không hỗ trợ kiểu quét này");
                    break;
                default:
                    strT = AppText.t("mã ") + i;
                    break;
            }
            BleManager.this.status(AppText.t("Quét BLE lỗi: ") + strT);
            BleManager.this.scheduleNextAutoSearch();
        }

        @Override // android.bluetooth.le.ScanCallback
        public void onScanResult(int i, ScanResult scanResult) {
            if (scanResult == null || scanResult.getDevice() == null) {
                return;
            }
            if (!BleManager.deviceName(scanResult).isEmpty()) {
                BleManager.this.devices.put(scanResult.getDevice().getAddress(), scanResult);
            }
            BleManager.this.maybeAutoConnectSavedDevice(scanResult);
            BleManager.this.publishDevices();
        }
    };
    private final BluetoothGattCallback gattCallback = new AnonymousClass2();

    /* JADX INFO: renamed from: com.ssalab.logger.ble.BleManager$2, reason: invalid class name */
    class AnonymousClass2 extends BluetoothGattCallback {
        AnonymousClass2() {
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$onCharacteristicWrite$5(BluetoothGatt bluetoothGatt, int i) {
            if (bluetoothGatt != BleManager.this.gatt) {
                return;
            }
            if (BleManager.this.otaWritePending) {
                BleManager.this.otaWritePending = false;
                Iterator it = BleManager.this.persistentListeners.iterator();
                while (it.hasNext()) {
                    ((Listener) it.next()).onOtaWriteResult();
                }
                if (BleManager.this.listener != null && !BleManager.this.persistentListeners.contains(BleManager.this.listener)) {
                    BleManager.this.listener.onOtaWriteResult();
                }
            }
            if (i != 0) {
                BleManager.this.failConnection(AppText.t("Thiết bị chưa nhận được lệnh. Hãy kết nối lại."));
            }
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$onConnectionStateChange$0(BluetoothGatt bluetoothGatt, int i, int i2) {
            if (bluetoothGatt != BleManager.this.gatt) {
                return;
            }
            if (i != 0 || i2 == 0) {
                BleManager.this.failConnection(AppText.t(BleManager.this.manualDisconnect ? "Đã ngắt kết nối BLE" : "BLE bị ngắt, đang thử kết nối lại…"));
                return;
            }
            if (i2 == 2) {
                BleManager.this.status(AppText.t("Đã kết nối, đang tìm dịch vụ…"));
                try {
                    if (bluetoothGatt.discoverServices()) {
                        return;
                    }
                    BleManager.this.failConnection(AppText.t("Không tìm được dịch vụ thiết bị"));
                } catch (IllegalStateException | SecurityException e) {
                    BleManager.this.failConnection(AppText.t("Không thể đọc dịch vụ Bluetooth"));
                }
            }
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$onConnectionStateChange$1(final BluetoothGatt bluetoothGatt, final int i, final int i2) {
            BleManager.this.main.post(new Runnable() { // from class: com.ssalab.logger.ble.BleManager$2$$ExternalSyntheticLambda5
                @Override // java.lang.Runnable
                public final void run() {
                    lambda$onConnectionStateChange$0(bluetoothGatt, i, i2);
                }
            });
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$onDescriptorWrite$4(BluetoothGatt bluetoothGatt, BluetoothGattDescriptor bluetoothGattDescriptor, int i) {
            if (bluetoothGatt == BleManager.this.gatt && Objects.equals(BleManager.CCCD_UUID, bluetoothGattDescriptor.getUuid()) && Objects.equals(BleManager.TX_UUID, bluetoothGattDescriptor.getCharacteristic().getUuid()) && !BleManager.this.notificationReady) {
                if (i != 0) {
                    BleManager.this.failConnection(AppText.t("Không bật được dữ liệu trực tiếp. Đang thử lại…"));
                    return;
                }
                BleManager.this.notificationReady = true;
                BleManager.this.reconnectAttempts = 0;
                BleManager bleManager = BleManager.this;
                BleManager.this.autoConnectingSavedDevice = false;
                bleManager.autoSearchEnabled = false;
                BleManager.this.main.removeCallbacks(BleManager.this.connectionTimeout);
                BleManager.this.main.removeCallbacks(BleManager.this.autoSearchRunnable);
                String savedDeviceName = BleManager.this.getSavedDeviceName();
                if (savedDeviceName.trim().isEmpty()) {
                    savedDeviceName = AppText.t("Thiết bị BLE");
                }
                AppState.get().lambda$connectionReady$0(savedDeviceName);
                BleManager.this.status(AppText.t("Đã kết nối ") + savedDeviceName);
            }
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$onMtuChanged$3(BluetoothGatt bluetoothGatt, int i, int i2) {
            if (bluetoothGatt == BleManager.this.gatt && BleManager.this.mtuPending) {
                BleManager.this.main.removeCallbacks(BleManager.this.mtuTimeout);
                BleManager.this.mtuPending = false;
                BleManager.this.negotiatedMtu = i == 0 ? i2 : 23;
                BleManager.this.enableNotifications(bluetoothGatt, 0);
            }
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$onServicesDiscovered$2(BluetoothGatt bluetoothGatt, int i) {
            BleManager.this.negotiateMtu(bluetoothGatt, i);
        }

        @Override // android.bluetooth.BluetoothGattCallback
        public void onCharacteristicChanged(BluetoothGatt bluetoothGatt, BluetoothGattCharacteristic bluetoothGattCharacteristic) {
            byte[] value = bluetoothGattCharacteristic.getValue();
            if (value != null) {
                BleManager.this.receiveNotification(bluetoothGatt, bluetoothGattCharacteristic, (byte[]) value.clone());
            }
        }

        @Override // android.bluetooth.BluetoothGattCallback
        public void onCharacteristicChanged(BluetoothGatt bluetoothGatt, BluetoothGattCharacteristic bluetoothGattCharacteristic, byte[] bArr) {
            BleManager.this.receiveNotification(bluetoothGatt, bluetoothGattCharacteristic, (byte[]) bArr.clone());
        }

        @Override // android.bluetooth.BluetoothGattCallback
        public void onCharacteristicWrite(final BluetoothGatt bluetoothGatt, BluetoothGattCharacteristic bluetoothGattCharacteristic, final int i) {
            BleManager.this.main.post(new Runnable() { // from class: com.ssalab.logger.ble.BleManager$2$$ExternalSyntheticLambda1
                @Override // java.lang.Runnable
                public final void run() {
                    lambda$onCharacteristicWrite$5(bluetoothGatt, i);
                }
            });
        }

        @Override // android.bluetooth.BluetoothGattCallback
        public void onConnectionStateChange(final BluetoothGatt bluetoothGatt, final int i, final int i2) {
            BleManager.this.decoderWorker.execute(new Runnable() { // from class: com.ssalab.logger.ble.BleManager$2$$ExternalSyntheticLambda4
                @Override // java.lang.Runnable
                public final void run() {
                    lambda$onConnectionStateChange$1(bluetoothGatt, i, i2);
                }
            });
        }

        @Override // android.bluetooth.BluetoothGattCallback
        public void onDescriptorWrite(final BluetoothGatt bluetoothGatt, final BluetoothGattDescriptor bluetoothGattDescriptor, final int i) {
            BleManager.this.main.post(new Runnable() { // from class: com.ssalab.logger.ble.BleManager$2$$ExternalSyntheticLambda3
                @Override // java.lang.Runnable
                public final void run() {
                    lambda$onDescriptorWrite$4(bluetoothGatt, bluetoothGattDescriptor, i);
                }
            });
        }

        @Override // android.bluetooth.BluetoothGattCallback
        public void onMtuChanged(final BluetoothGatt bluetoothGatt, final int i, final int i2) {
            BleManager.this.main.post(new Runnable() { // from class: com.ssalab.logger.ble.BleManager$2$$ExternalSyntheticLambda2
                @Override // java.lang.Runnable
                public final void run() {
                    lambda$onMtuChanged$3(bluetoothGatt, i2, i);
                }
            });
        }

        @Override // android.bluetooth.BluetoothGattCallback
        public void onServicesDiscovered(final BluetoothGatt bluetoothGatt, final int i) {
            BleManager.this.main.post(new Runnable() { // from class: com.ssalab.logger.ble.BleManager$2$$ExternalSyntheticLambda0
                @Override // java.lang.Runnable
                public final void run() {
                    lambda$onServicesDiscovered$2(bluetoothGatt, i);
                }
            });
        }
    }

    public interface Listener {
        default void onImuBatch(List<ImuSample> list, long j) {
            Iterator<ImuSample> it = list.iterator();
            while (it.hasNext()) {
                onImuSample(it.next(), j);
            }
        }

        default void onImuSample(ImuSample imuSample, long j) {
            onMessage(imuSample.message);
        }

        void onMessage(String str);

        default void onOtaWriteResult() {
        }

        void onScanResults(List<ScanResult> list);

        void onStatus(String str);
    }

    private BleManager(Context context) {
        this.context = context;
    }

    private void closeGattOnly() {
        saveRecognition("disconnected");
        this.main.removeCallbacks(this.connectionTimeout);
        this.main.removeCallbacks(this.mtuTimeout);
        this.mtuPending = false;
        this.negotiatedMtu = 23;
        this.otaWritePending = false;
        this.notificationReady = false;
        this.recognitionStream.stop();
        this.transportGeneration.incrementAndGet();
        if (this.gatt != null) {
            try {
                this.gatt.close();
            } catch (Exception e) {
            }
        }
        this.gatt = null;
        this.rx = null;
        this.realtimePriorityRequested = false;
        AppState.get().lambda$setConnected$1(false);
        AppState.get().setRecognizing(false);
        AppState.get().setRecognitionStartEpochMs(0L);
    }

    public static String deviceName(ScanResult scanResult) {
        String name = null;
        if (scanResult != null && scanResult.getScanRecord() != null) {
            name = scanResult.getScanRecord().getDeviceName();
        }
        if ((name == null || name.trim().isEmpty()) && scanResult != null && scanResult.getDevice() != null) {
            try {
                name = scanResult.getDevice().getName();
            } catch (SecurityException e) {
            }
        }
        return name == null ? "" : name.trim();
    }

    private void dispatchDecoded(List<BleFrameDecoder.Frame> list, long j) {
        ArrayList arrayList = new ArrayList();
        for (BleFrameDecoder.Frame frame : list) {
            if (frame.sample != null) {
                arrayList.add(frame.sample);
            } else {
                dispatchImuBatch(arrayList, j);
                arrayList.clear();
                String str = frame.message;
                if (Objects.equals(str, "ERR_OTA_ACTIVE")) {
                    UpdateLock.deviceBusy = true;
                    AppState.get().setRecording(false);
                    AppState.get().setRecognizing(false);
                    this.recognitionStream.stop();
                } else if (str.startsWith("OTA:OFF,")) {
                    UpdateLock.deviceBusy = false;
                }
                if (str.startsWith("writing to file:") || str.startsWith("RECORD:")) {
                    saveRecognition("mode_changed");
                    this.recognitionStream.stop();
                    AppState.get().setRecognizing(false);
                    AppState.get().setRecording(true);
                } else if (str.startsWith("STOP:")) {
                    saveRecognition("device_stopped");
                    this.recognitionStream.stop();
                    AppState.get().setRecognizing(false);
                    AppState.get().setRecording(false);
                }
                RecognitionResult recognitionResultAccept = this.recognitionStream.accept(str, j);
                if (recognitionResultAccept != null) {
                    AppState.get().lambda$setRecognitionResult$2(recognitionResultAccept);
                }
                Listener listener = this.listener;
                if (listener != null) {
                    listener.onMessage(str);
                }
                for (Listener listener2 : this.persistentListeners) {
                    if (listener2 != listener) {
                        listener2.onMessage(str);
                    }
                }
            }
        }
        dispatchImuBatch(arrayList, j);
    }

    private void dispatchImuBatch(List<ImuSample> list, long j) {
        if (list.isEmpty()) {
            return;
        }
        Iterator<ImuSample> it = list.iterator();
        while (it.hasNext()) {
            RecognitionResult recognitionResultAcceptImuLabel = this.recognitionStream.acceptImuLabel(it.next().label, j);
            if (recognitionResultAcceptImuLabel != null) {
                AppState.get().lambda$setRecognitionResult$2(recognitionResultAcceptImuLabel);
            }
        }
        List<ImuSample> listUnmodifiableList = Collections.unmodifiableList(list);
        Listener listener = this.listener;
        if (listener != null) {
            listener.onImuBatch(listUnmodifiableList, j);
        }
        for (Listener listener2 : this.persistentListeners) {
            if (listener2 != listener) {
                listener2.onImuBatch(listUnmodifiableList, j);
            }
        }
    }

    public static String displayName(ScanResult scanResult) {
        String strDeviceName = deviceName(scanResult);
        return strDeviceName.isEmpty() ? AppText.t("Thiết bị BLE") : strDeviceName;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void enableNotifications(BluetoothGatt bluetoothGatt, int i) {
        if (bluetoothGatt != this.gatt) {
            return;
        }
        if (i != 0) {
            failConnection(AppText.t("Không đọc được dịch vụ BLE"));
            return;
        }
        BluetoothGattService service = bluetoothGatt.getService(SERVICE_UUID);
        if (service == null) {
            failConnection(AppText.t("Thiết bị không có dịch vụ ActivityLogger"));
            return;
        }
        this.rx = service.getCharacteristic(RX_UUID);
        BluetoothGattCharacteristic characteristic = service.getCharacteristic(TX_UUID);
        if (this.rx == null || characteristic == null) {
            failConnection(AppText.t("Thiết bị thiếu kênh gửi hoặc nhận dữ liệu"));
            return;
        }
        BluetoothGattDescriptor descriptor = characteristic.getDescriptor(CCCD_UUID);
        if (descriptor != null) {
            try {
                if (bluetoothGatt.setCharacteristicNotification(characteristic, true)) {
                    descriptor.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                    if (bluetoothGatt.writeDescriptor(descriptor)) {
                        status(AppText.t("Đang xác nhận kênh dữ liệu…"));
                        return;
                    } else {
                        failConnection(AppText.t("Không đăng ký được dữ liệu trực tiếp"));
                        return;
                    }
                }
            } catch (IllegalStateException | SecurityException e) {
                failConnection(AppText.t("Không thể đăng ký dữ liệu Bluetooth"));
                return;
            }
        }
        failConnection(AppText.t("Không bật được kênh dữ liệu cảm biến"));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void failConnection(String str) {
        closeGattOnly();
        this.autoConnectingSavedDevice = false;
        status("BLE_DISCONNECTED");
        status(str);
        if (this.manualDisconnect || this.lastDevice == null) {
            return;
        }
        this.main.removeCallbacks(this.reconnectRunnable);
        this.main.postDelayed(this.reconnectRunnable, 1200L);
    }

    public static synchronized BleManager get(Context context) {
        if (instance == null) {
            instance = new BleManager(context.getApplicationContext());
        }
        return instance;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$0() {
        if (!this.mtuPending || this.gatt == null) {
            return;
        }
        this.mtuPending = false;
        enableNotifications(this.gatt, 0);
    }

    static /* synthetic */ Thread lambda$new$1(Runnable runnable) {
        Thread thread = new Thread(runnable, "imu-decoder");
        thread.setDaemon(true);
        return thread;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$2() {
        failConnection(AppText.t("Kết nối quá lâu. Đang thử lại…"));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$3() {
        this.publishScheduled = false;
        publishDevicesNow();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$receiveNotification$4(BluetoothGatt bluetoothGatt, long j, List list, long j2) {
        if (bluetoothGatt == this.gatt && this.notificationReady && j == this.transportGeneration.get()) {
            dispatchDecoded(list, j2);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$receiveNotification$5(final long j, final BluetoothGatt bluetoothGatt, byte[] bArr, final long j2) {
        if (j == this.transportGeneration.get() && bluetoothGatt == this.gatt && this.notificationReady) {
            if (this.decoderGeneration != j) {
                this.decoder.reset();
                this.decoderGeneration = j;
            }
            final List<BleFrameDecoder.Frame> listAccept = this.decoder.accept(new String(bArr, StandardCharsets.UTF_8));
            if (listAccept.isEmpty()) {
                return;
            }
            this.main.post(new Runnable() { // from class: com.ssalab.logger.ble.BleManager$$ExternalSyntheticLambda4
                @Override // java.lang.Runnable
                public final void run() {
                    BleManager.this.lambda$receiveNotification$4(bluetoothGatt, j, listAccept, j2);
                }
            });
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$status$7(String str) {
        Listener listener = this.listener;
        if (listener != null) {
            listener.onStatus(str);
        }
        for (Listener listener2 : this.persistentListeners) {
            if (listener2 != listener) {
                listener2.onStatus(str);
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void maybeAutoConnectSavedDevice(ScanResult scanResult) {
        if (!this.autoSearchEnabled || this.manualDisconnect || this.autoConnectingSavedDevice || isConnected() || scanResult == null || scanResult.getDevice() == null) {
            return;
        }
        String savedDeviceAddress = getSavedDeviceAddress();
        String address = scanResult.getDevice().getAddress();
        if (savedDeviceAddress.trim().isEmpty() || !savedDeviceAddress.equalsIgnoreCase(address)) {
            return;
        }
        this.autoConnectingSavedDevice = true;
        this.main.removeCallbacks(this.autoSearchRunnable);
        status(AppText.t("Đã tìm thấy ") + displayName(scanResult) + AppText.t(", đang tự kết nối…"));
        connect(scanResult);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void negotiateMtu(BluetoothGatt bluetoothGatt, int i) {
        if (bluetoothGatt != this.gatt || this.notificationReady || this.mtuPending) {
            return;
        }
        if (i != 0) {
            enableNotifications(bluetoothGatt, i);
            return;
        }
        try {
            this.mtuPending = true;
            if (bluetoothGatt.requestMtu(247)) {
                this.main.postDelayed(this.mtuTimeout, 1500L);
                return;
            }
        } catch (IllegalStateException e) {
        } catch (SecurityException e2) {
        }
        this.mtuPending = false;
        enableNotifications(bluetoothGatt, 0);
    }

    private void openGatt() {
        try {
            this.gatt = this.lastDevice.connectGatt(this.context, false, this.gattCallback, 2);
            if (this.gatt == null) {
                failConnection(AppText.t("Không mở được kết nối Bluetooth"));
            } else {
                this.main.postDelayed(this.connectionTimeout, 15000L);
            }
        } catch (IllegalStateException | SecurityException e) {
            failConnection(AppText.t("Không mở được Bluetooth. Kiểm tra quyền và thử lại."));
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void publishDevices() {
        if (this.publishScheduled) {
            return;
        }
        this.publishScheduled = true;
        this.main.postDelayed(this.publishRunnable, 200L);
    }

    private void publishDevicesNow() {
        ArrayList arrayList = new ArrayList(this.devices.values());
        arrayList.sort(new Comparator() { // from class: com.ssalab.logger.ble.BleManager$$ExternalSyntheticLambda1
            @Override // java.util.Comparator
            public final int compare(Object obj, Object obj2) {
                return Integer.compare(((ScanResult) obj2).getRssi(), ((ScanResult) obj).getRssi());
            }
        });
        Listener listener = this.listener;
        if (listener != null) {
            listener.onScanResults(arrayList);
        }
        for (Listener listener2 : this.persistentListeners) {
            if (listener2 != listener) {
                listener2.onScanResults(arrayList);
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void receiveNotification(final BluetoothGatt bluetoothGatt, BluetoothGattCharacteristic bluetoothGattCharacteristic, final byte[] bArr) {
        if (Objects.equals(TX_UUID, bluetoothGattCharacteristic.getUuid())) {
            final long jElapsedRealtime = SystemClock.elapsedRealtime();
            final long j = this.transportGeneration.get();
            this.decoderWorker.execute(new Runnable() { // from class: com.ssalab.logger.ble.BleManager$$ExternalSyntheticLambda3
                @Override // java.lang.Runnable
                public final void run() {
                    BleManager.this.lambda$receiveNotification$5(j, bluetoothGatt, bArr, jElapsedRealtime);
                }
            });
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void reconnectLastDevice() {
        if (this.manualDisconnect || this.lastDevice == null || isConnected()) {
            return;
        }
        if (this.reconnectAttempts < 4) {
            this.reconnectAttempts++;
            status(AppText.t("Đang tự kết nối lại BLE (") + this.reconnectAttempts + "/4)…");
            closeGattOnly();
            openGatt();
            return;
        }
        this.reconnectAttempts = 0;
        this.autoSearchEnabled = true;
        this.autoConnectingSavedDevice = false;
        status(AppText.t("Chưa thấy thiết bị. App sẽ tiếp tục tự tìm BLE đã lưu…"));
        scheduleNextAutoSearch();
    }

    private void requestRealtimePriority(boolean z) {
        BluetoothGatt bluetoothGatt = this.gatt;
        if (bluetoothGatt == null || this.realtimePriorityRequested == z) {
            return;
        }
        try {
            if (bluetoothGatt.requestConnectionPriority(z ? 1 : 0)) {
                this.realtimePriorityRequested = z;
            }
        } catch (IllegalStateException e) {
        } catch (SecurityException e2) {
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void runAutoSearchCycle() {
        if (!this.autoSearchEnabled || this.manualDisconnect || isConnected()) {
            return;
        }
        BluetoothManager bluetoothManager = (BluetoothManager) this.context.getSystemService("bluetooth");
        BluetoothAdapter adapter = bluetoothManager == null ? null : bluetoothManager.getAdapter();
        if (adapter == null) {
            status(AppText.t("Điện thoại không hỗ trợ Bluetooth"));
            scheduleNextAutoSearch();
        } else if (!adapter.isEnabled()) {
            status(AppText.t("Đang chờ Bluetooth được bật để tự kết nối thiết bị cũ…"));
            scheduleNextAutoSearch();
        } else {
            if (this.autoConnectingSavedDevice) {
                scheduleNextAutoSearch();
                return;
            }
            if (!this.scanning) {
                startScan();
            }
            scheduleNextAutoSearch();
        }
    }

    private void saveLastDevice(String str, String str2) {
        if (str == null || str.trim().isEmpty()) {
            return;
        }
        this.context.getSharedPreferences(PREFS_NAME, 0).edit().putString(PREF_LAST_DEVICE_ADDRESS, str.trim()).putString(PREF_LAST_DEVICE_NAME, str2 != null ? str2 : "").apply();
    }

    private void saveRecognition(String str) {
        RecognitionItem recognitionItemFinishRecognitionSession = AppState.get().finishRecognitionSession(str);
        if (recognitionItemFinishRecognitionSession != null) {
            SessionSaveManager.get(this.context).save(recognitionItemFinishRecognitionSession);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void scheduleNextAutoSearch() {
        if (!this.autoSearchEnabled || this.manualDisconnect || isConnected()) {
            return;
        }
        this.main.removeCallbacks(this.autoSearchRunnable);
        this.main.postDelayed(this.autoSearchRunnable, 5000L);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void status(final String str) {
        this.main.post(new Runnable() { // from class: com.ssalab.logger.ble.BleManager$$ExternalSyntheticLambda2
            @Override // java.lang.Runnable
            public final void run() {
                BleManager.this.lambda$status$7(str);
            }
        });
    }

    public void addPersistentListener(Listener listener) {
        if (listener == null || this.persistentListeners.contains(listener)) {
            return;
        }
        this.persistentListeners.add(listener);
    }

    public boolean autoConnectSavedDevice() {
        if (getSavedDeviceAddress().trim().isEmpty()) {
            return false;
        }
        this.manualDisconnect = false;
        this.autoSearchEnabled = true;
        this.autoConnectingSavedDevice = false;
        this.main.removeCallbacks(this.autoSearchRunnable);
        this.main.post(this.autoSearchRunnable);
        return true;
    }

    public void clearSavedDevice() {
        this.context.getSharedPreferences(PREFS_NAME, 0).edit().remove(PREF_LAST_DEVICE_ADDRESS).remove(PREF_LAST_DEVICE_NAME).apply();
        this.lastDevice = null;
        this.autoSearchEnabled = false;
        this.autoConnectingSavedDevice = false;
        this.main.removeCallbacks(this.autoSearchRunnable);
    }

    public void connect(ScanResult scanResult) {
        stopScan();
        this.main.removeCallbacks(this.reconnectRunnable);
        closeGattOnly();
        this.lastDevice = scanResult.getDevice();
        this.manualDisconnect = false;
        this.reconnectAttempts = 0;
        saveLastDevice(this.lastDevice.getAddress(), displayName(scanResult));
        status(AppText.t("Đang kết nối ") + displayName(scanResult) + "…");
        openGatt();
    }

    public void disconnect() {
        this.manualDisconnect = true;
        this.autoSearchEnabled = false;
        this.autoConnectingSavedDevice = false;
        this.reconnectAttempts = 0;
        this.main.removeCallbacks(this.reconnectRunnable);
        this.main.removeCallbacks(this.autoSearchRunnable);
        if (this.gatt != null) {
            try {
                this.gatt.disconnect();
            } catch (Exception e) {
            }
        }
        closeGattOnly();
        AppState.get().lambda$setConnected$1(false);
        AppState.get().setRecognizing(false);
        AppState.get().setRecognitionStartEpochMs(0L);
        status("BLE_DISCONNECTED");
        status(AppText.t("Đã ngắt kết nối BLE"));
    }

    public String getSavedDeviceAddress() {
        return this.context.getSharedPreferences(PREFS_NAME, 0).getString(PREF_LAST_DEVICE_ADDRESS, "");
    }

    public String getSavedDeviceName() {
        return this.context.getSharedPreferences(PREFS_NAME, 0).getString(PREF_LAST_DEVICE_NAME, "");
    }

    public boolean isConnected() {
        return (this.gatt == null || this.rx == null || !this.notificationReady) ? false : true;
    }

    public void removeListener(Listener listener) {
        if (this.listener == listener) {
            this.listener = null;
        }
    }

    public void removePersistentListener(Listener listener) {
        if (listener != null) {
            this.persistentListeners.remove(listener);
        }
    }

    public boolean send(String str) {
        boolean zWriteCharacteristic;
        if (UpdateLock.deviceBusy && !str.startsWith("OTA_") && !str.startsWith("OB_")) {
            status(AppText.t("Hãy tắt Wi-Fi cập nhật trước khi bắt đầu phiên mới"));
            return false;
        }
        if (!isConnected()) {
            status(AppText.t("Thiết bị chưa sẵn sàng"));
            return false;
        }
        byte[] bytes = str.getBytes(StandardCharsets.UTF_8);
        this.rx.setWriteType(2);
        this.rx.setValue(bytes);
        try {
            zWriteCharacteristic = this.gatt.writeCharacteristic(this.rx);
        } catch (IllegalStateException | SecurityException e) {
            zWriteCharacteristic = false;
        }
        if (!zWriteCharacteristic) {
            status(AppText.t("Không gửi được lệnh"));
        }
        if (zWriteCharacteristic && "VIEW".equals(str)) {
            this.recognitionStream.start();
            AppState.get().lambda$setRecognitionResult$2(RecognitionResult.waiting());
            requestRealtimePriority(true);
        } else if (zWriteCharacteristic && (str.startsWith("DATASET,") || str.startsWith("DATASET_LABEL,"))) {
            requestRealtimePriority(true);
        } else if (zWriteCharacteristic && ("STOP".equals(str) || str.startsWith("START,"))) {
            saveRecognition("STOP".equals(str) ? "manual" : "mode_changed");
            this.recognitionStream.stop();
            requestRealtimePriority(false);
        }
        return zWriteCharacteristic;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void startScan() {
        stopScan();
        BluetoothManager bluetoothManager = (BluetoothManager) this.context.getSystemService("bluetooth");
        BluetoothAdapter adapter = bluetoothManager == null ? null : bluetoothManager.getAdapter();
        if (adapter == null) {
            status(AppText.t("Điện thoại không hỗ trợ Bluetooth"));
            return;
        }
        if (!adapter.isEnabled()) {
            status(AppText.t("Hãy bật Bluetooth rồi quét lại"));
            return;
        }
        this.scanner = adapter.getBluetoothLeScanner();
        if (this.scanner == null) {
            status(AppText.t("Không thể mở bộ quét BLE"));
            return;
        }
        this.devices.clear();
        publishDevices();
        this.scanning = true;
        try {
            this.scanner.startScan((List<ScanFilter>) null, new ScanSettings.Builder().setScanMode(2).setCallbackType(1).setReportDelay(0L).build(), this.scanCallback);
            status(AppText.t("Đang quét BLE… đưa ActivityLogger lại gần điện thoại"));
            this.main.removeCallbacks(this.stopScanRunnable);
            this.main.postDelayed(this.stopScanRunnable, 15000L);
        } catch (SecurityException e) {
            this.scanning = false;
            status(AppText.t("Chưa cấp đủ quyền Bluetooth"));
        }
    }

    public void stopScan() {
        this.main.removeCallbacks(this.stopScanRunnable);
        if (this.scanning && this.scanner != null) {
            try {
                this.scanner.stopScan(this.scanCallback);
            } catch (SecurityException e) {
            }
        }
        this.scanning = false;
    }

    public boolean supportsBleOta() {
        return isConnected() && this.negotiatedMtu >= 145;
    }

    public boolean writeOtaFrame(byte[] bArr) {
        if (!supportsBleOta() || bArr == null || bArr.length > this.negotiatedMtu - 3 || this.otaWritePending) {
            return false;
        }
        this.otaWritePending = true;
        this.rx.setWriteType(2);
        this.rx.setValue(bArr);
        try {
            if (this.gatt.writeCharacteristic(this.rx)) {
                return true;
            }
        } catch (IllegalStateException e) {
        } catch (SecurityException e2) {
        }
        this.otaWritePending = false;
        return false;
    }
}
