package com.ssalab.extra;

import android.annotation.SuppressLint;
import android.bluetooth.*;
import android.os.SystemClock;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

@SuppressLint("MissingPermission")
final class RemoteButton extends BluetoothGattCallback {
    static final UUID SERVICE = Sensor.nus(1);
    static final UUID RX = Sensor.nus(2);
    static final UUID TX = Sensor.nus(3);
    static final UUID CCC = Sensor.CCC;

    final Studio host;
    final BluetoothDevice device;
    final String id, name;
    String status = "Đang kết nối";
    boolean ready, subscribed;
    long lastPressAt;
    int pressCount;
    BluetoothGatt link;
    final StringBuilder partial = new StringBuilder();

    RemoteButton(Studio host, BluetoothDevice device, String name) {
        this.host = host;
        this.device = device;
        this.id = device.getAddress();
        this.name = name == null || name.trim().isEmpty() ? "ESP32-Remote" : name.trim();
    }

    void connect() {
        try {
            link = device.connectGatt(host, false, this, BluetoothDevice.TRANSPORT_LE);
            if (link == null) {
                fail("Không thể kết nối ESP Remote");
                return;
            }
            host.main.postDelayed(() -> {
                if (link != null && !ready) fail("Quá thời gian kết nối ESP Remote");
            }, 15000);
        } catch (RuntimeException e) {
            fail("Kiểm tra Bluetooth và quyền");
        }
    }

    void close() {
        BluetoothGatt g = link;
        link = null;
        ready = false;
        subscribed = false;
        if (g != null) {
            try {
                g.disconnect();
                g.close();
            } catch (RuntimeException ignored) {}
        }
    }

    void fail(String cause) {
        close();
        status = cause;
        host.onRemoteStateChanged();
    }

    private void post(BluetoothGatt g, Runnable task) {
        host.main.post(() -> {
            if (link != g) return;
            try {
                task.run();
            } catch (RuntimeException ex) {
                fail("Lỗi BLE • " + ex.getClass().getSimpleName());
            }
        });
    }

    @Override
    public void onConnectionStateChange(BluetoothGatt g, int s, int state) {
        post(g, () -> {
            if (s != 0 || state == BluetoothProfile.STATE_DISCONNECTED) {
                fail("Mất kết nối • " + s);
                return;
            }
            if (state == BluetoothProfile.STATE_CONNECTED && !g.discoverServices()) {
                fail("Không đọc được dịch vụ BLE");
            }
        });
    }

    @Override
    public void onServicesDiscovered(BluetoothGatt g, int s) {
        post(g, () -> {
            BluetoothGattService service = g.getService(SERVICE);
            if (s != 0 || service == null || service.getCharacteristic(TX) == null) {
                fail("Thiết bị không hỗ trợ dịch vụ ESP Remote");
                return;
            }
            if (!g.requestMtu(247)) subscribe(g);
        });
    }

    @Override
    public void onMtuChanged(BluetoothGatt g, int mtu, int s) {
        post(g, () -> {
            if (!subscribed) subscribe(g);
        });
    }

    private void subscribe(BluetoothGatt g) {
        subscribed = true;
        BluetoothGattService service = g.getService(SERVICE);
        BluetoothGattCharacteristic tx = service == null ? null : service.getCharacteristic(TX);
        if (tx == null || !g.setCharacteristicNotification(tx, true)) {
            fail("Không bật được nhận nút bấm BLE");
            return;
        }
        BluetoothGattDescriptor d = tx.getDescriptor(CCC);
        if (d == null || !d.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) || !g.writeDescriptor(d)) {
            fail("Không đăng ký được thông báo BLE");
        }
    }

    @Override
    public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, int s) {
        post(g, () -> {
            if (s != 0) {
                fail("Lỗi đăng ký BLE " + s);
                return;
            }
            ready = true;
            status = "Sẵn sàng";
            g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH);
            host.onRemoteStateChanged();
        });
    }

    @Override
    public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c) {
        receive(g, c, c.getValue());
    }

    @Override
    public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c, byte[] data) {
        receive(g, c, data);
    }

    private void receive(BluetoothGatt g, BluetoothGattCharacteristic c, byte[] data) {
        if (data == null || !TX.equals(c.getUuid())) return;
        String chunk = new String(data, StandardCharsets.UTF_8);
        post(g, () -> {
            partial.append(chunk);
            int cut;
            while ((cut = nextDelimiter(partial)) >= 0) {
                String frame = partial.substring(0, cut).trim();
                partial.delete(0, cut + 1);
                if (!frame.isEmpty()) handleFrame(frame);
            }
            if (partial.length() > 4096) partial.setLength(0);
        });
    }

    private static int nextDelimiter(StringBuilder sb) {
        for (int i = 0; i < sb.length(); i++) {
            char ch = sb.charAt(i);
            if (ch == '$' || ch == '\n' || ch == '\r') return i;
        }
        return -1;
    }

    private void handleFrame(String frame) {
        if (frame.startsWith("REMOTE:NEXT") || frame.equals("NEXT")
                || frame.startsWith("BTN:NEXT") || frame.equals("PRESS")) {
            long now = SystemClock.elapsedRealtime();
            if (now - lastPressAt < 250) return;
            lastPressAt = now;
            pressCount++;
            host.onRemotePress(frame);
        }
    }
}
