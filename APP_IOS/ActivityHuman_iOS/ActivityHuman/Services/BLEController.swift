import Foundation
import Combine
import CoreBluetooth

final class BLEController: NSObject, ObservableObject, CBCentralManagerDelegate, CBPeripheralDelegate {
    struct Device: Identifiable { let id: UUID; let name: String; let rssi: Int; let peripheral: CBPeripheral }
    static let service = CBUUID(string: "6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
    static let rx = CBUUID(string: "6E400002-B5A3-F393-E0A9-E50E24DCCA9E")
    static let tx = CBUUID(string: "6E400003-B5A3-F393-E0A9-E50E24DCCA9E")
    @Published private(set) var devices: [Device] = []
    @Published private(set) var ready = false
    @Published private(set) var scanning = false
    @Published private(set) var state = CBManagerState.unknown
    @Published private(set) var deviceName = ""
    var onFrames: (([String], Double) -> Void)?
    var onConnection: ((Bool) -> Void)?
    var onError: ((String) -> Void)?
    private var central: CBCentralManager!
    private var peripheral: CBPeripheral?
    private var rxCharacteristic: CBCharacteristic?
    private let parsing = DispatchQueue(label: "com.ssalab.logger.frames")
    private var decoder = FrameDecoder()
    private var generation = 0
    private var intentionalDisconnect = false
    private var retryCount = 0
    private var scanDeadline: DispatchWorkItem?
    private var connectionDeadline: DispatchWorkItem?
    private var writeDeadline: DispatchWorkItem?
    private struct Write { let data: Data; let completion: ((Bool) -> Void)? }
    private var writes: [Write] = []
    private var currentWrite: Write?
    override init() { super.init(); central = CBCentralManager(delegate: self, queue: .main) }
    var maximumWriteLength: Int { peripheral?.maximumWriteValueLength(for: .withResponse) ?? 0 }
    func scan() {
        guard central.state == .poweredOn else { onError?("Bluetooth chưa sẵn sàng / Bluetooth is not ready"); return }
        devices = []; scanning = true
        central.scanForPeripherals(withServices: nil, options: [CBCentralManagerScanOptionAllowDuplicatesKey: false])
        scanDeadline?.cancel()
        let job = DispatchWorkItem { [weak self] in self?.stopScan() }; scanDeadline = job
        DispatchQueue.main.asyncAfter(deadline: .now() + 15, execute: job)
    }
    func stopScan() { central.stopScan(); scanning = false; scanDeadline?.cancel() }
    func connect(_ device: Device) {
        if ready && peripheral?.identifier == device.id { return }
        clearTransport(); onConnection?(false)
        if let old = peripheral { central.cancelPeripheralConnection(old) }
        stopScan(); intentionalDisconnect = false; retryCount = 0
        peripheral = device.peripheral; deviceName = device.name
        open(device.peripheral)
    }
    private func open(_ device: CBPeripheral) {
        device.delegate = self
        central.connect(device, options: nil)
        connectionDeadline?.cancel()
        let job = DispatchWorkItem { [weak self, weak device] in
            guard let self = self, let device = device, !self.ready else { return }
            self.onError?("Kết nối quá lâu / Connection timed out"); self.central.cancelPeripheralConnection(device)
        }; connectionDeadline = job
        DispatchQueue.main.asyncAfter(deadline: .now() + 12, execute: job)
    }
    func disconnect() {
        intentionalDisconnect = true; stopScan()
        if let peripheral = peripheral { central.cancelPeripheralConnection(peripheral) }
    }
    @discardableResult func send(_ command: String, completion: ((Bool) -> Void)? = nil) -> Bool {
        write(Data(command.utf8), completion: completion)
    }
    @discardableResult func write(_ data: Data, completion: ((Bool) -> Void)? = nil) -> Bool {
        guard ready, let characteristic = rxCharacteristic, characteristic.properties.contains(.write),
              !data.isEmpty, data.count <= maximumWriteLength, writes.count < 64 else {
            onError?("Không gửi được lệnh; kiểm tra kết nối / Unable to send; check connection")
            return false
        }
        writes.append(Write(data: data, completion: completion)); drain(); return true
    }
    private func drain() {
        guard currentWrite == nil, !writes.isEmpty, let peripheral = peripheral, let characteristic = rxCharacteristic, ready else { return }
        currentWrite = writes.removeFirst()
        peripheral.writeValue(currentWrite!.data, for: characteristic, type: .withResponse)
        let token = generation
        let job = DispatchWorkItem { [weak self] in
            guard let self = self, token == self.generation, self.currentWrite != nil else { return }
            self.onError?("Bluetooth không phản hồi lệnh / Bluetooth write timed out")
            self.central.cancelPeripheralConnection(peripheral)
        }; writeDeadline = job
        DispatchQueue.main.asyncAfter(deadline: .now() + 5, execute: job)
    }
    private func clearTransport() {
        generation += 1; ready = false; rxCharacteristic = nil
        connectionDeadline?.cancel(); writeDeadline?.cancel()
        let old = currentWrite; let queued = writes; currentWrite = nil; writes.removeAll()
        old?.completion?(false); queued.forEach { $0.completion?(false) }
        parsing.async { [weak self] in self?.decoder.reset() }
    }
    func centralManagerDidUpdateState(_ central: CBCentralManager) {
        state = central.state
        if state != .poweredOn { clearTransport(); onConnection?(false); return }
        if !intentionalDisconnect, let device = peripheral, device.state != .connected, device.state != .connecting { open(device); return }
        if !intentionalDisconnect, peripheral == nil, let text = UserDefaults.standard.string(forKey: "savedPeripheral"), let id = UUID(uuidString: text),
           let saved = central.retrievePeripherals(withIdentifiers: [id]).first {
            peripheral = saved; deviceName = saved.name ?? "ActivityLogger"; open(saved)
        }
    }
    func centralManager(_ central: CBCentralManager, didDiscover device: CBPeripheral, advertisementData: [String: Any], rssi RSSI: NSNumber) {
        let name = ((advertisementData[CBAdvertisementDataLocalNameKey] as? String) ?? device.name ?? "").trimmingCharacters(in: .whitespaces)
        guard !name.isEmpty else { return }
        let row = Device(id: device.identifier, name: name, rssi: RSSI.intValue, peripheral: device)
        devices.removeAll { $0.id == row.id }; devices.append(row); devices.sort { $0.rssi > $1.rssi }
    }
    func centralManager(_ central: CBCentralManager, didConnect device: CBPeripheral) {
        guard device == peripheral else { return }
        device.discoverServices([Self.service])
    }
    func centralManager(_ central: CBCentralManager, didFailToConnect device: CBPeripheral, error: Error?) {
        guard device == peripheral else { return }
        clearTransport(); onConnection?(false); onError?(error?.localizedDescription ?? "Không kết nối được / Connection failed"); reconnect()
    }
    func centralManager(_ central: CBCentralManager, didDisconnectPeripheral device: CBPeripheral, error: Error?) {
        guard device == peripheral else { return }
        clearTransport(); onConnection?(false)
        if !intentionalDisconnect { reconnect() }
    }
    private func reconnect() {
        guard !intentionalDisconnect, central.state == .poweredOn, retryCount < 5, let device = peripheral else { return }
        retryCount += 1; let token = generation
        DispatchQueue.main.asyncAfter(deadline: .now() + Double(min(retryCount, 4))) { [weak self] in
            guard let self = self, token == self.generation, !self.intentionalDisconnect else { return }
            self.open(device)
        }
    }
    func peripheral(_ peripheral: CBPeripheral, didDiscoverServices error: Error?) {
        guard peripheral == self.peripheral else { return }
        guard error == nil, let service = peripheral.services?.first(where: { $0.uuid == Self.service }) else {
            onError?("Thiết bị không có dịch vụ ActivityLogger / ActivityLogger service missing"); central.cancelPeripheralConnection(peripheral); return
        }
        peripheral.discoverCharacteristics([Self.rx, Self.tx], for: service)
    }
    func peripheral(_ peripheral: CBPeripheral, didDiscoverCharacteristicsFor service: CBService, error: Error?) {
        guard peripheral == self.peripheral else { return }
        guard error == nil, let rx = service.characteristics?.first(where: { $0.uuid == Self.rx }), rx.properties.contains(.write),
              let tx = service.characteristics?.first(where: { $0.uuid == Self.tx }), tx.properties.contains(.notify) || tx.properties.contains(.indicate) else {
            onError?("Thiếu kênh BLE / Missing BLE characteristics"); central.cancelPeripheralConnection(peripheral); return
        }
        rxCharacteristic = rx; peripheral.setNotifyValue(true, for: tx)
    }
    func peripheral(_ peripheral: CBPeripheral, didUpdateNotificationStateFor characteristic: CBCharacteristic, error: Error?) {
        guard peripheral == self.peripheral, characteristic.uuid == Self.tx else { return }
        guard error == nil, characteristic.isNotifying else { central.cancelPeripheralConnection(peripheral); return }
        connectionDeadline?.cancel(); ready = true; retryCount = 0
        deviceName = peripheral.name ?? deviceName
        UserDefaults.standard.set(peripheral.identifier.uuidString, forKey: "savedPeripheral")
        onConnection?(true)
    }
    func peripheral(_ peripheral: CBPeripheral, didUpdateValueFor characteristic: CBCharacteristic, error: Error?) {
        guard peripheral == self.peripheral, characteristic.uuid == Self.tx, error == nil, let data = characteristic.value else { return }
        let token = generation; let arrival = ProcessInfo.processInfo.systemUptime
        parsing.async { [weak self] in
            guard let self = self else { return }
            let frames = self.decoder.accept(data)
            DispatchQueue.main.async { [weak self] in
                guard let self = self, token == self.generation else { return }
                self.onFrames?(frames, arrival)
            }
        }
    }
    func peripheral(_ peripheral: CBPeripheral, didWriteValueFor characteristic: CBCharacteristic, error: Error?) {
        guard peripheral == self.peripheral, characteristic.uuid == Self.rx, let current = currentWrite else { return }
        writeDeadline?.cancel(); currentWrite = nil
        current.completion?(error == nil)
        if error != nil { onError?(error!.localizedDescription) }
        drain()
    }
}
