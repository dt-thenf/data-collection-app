import Foundation
import Combine

/// Stop-and-wait transfer matches the Android OB_* protocol. No progress is treated as success without OB_DONE.
final class OTAController: ObservableObject {
    @Published private(set) var busy = false
    @Published private(set) var progress = 0.0
    @Published private(set) var status = "Chọn firmware .bin / Select .bin firmware"
    private let ble: BLEController
    private var image = Data()
    private var offset = 0
    private var sequence = 0
    private var retries = 0
    private var pending = Data()
    private var phase = "idle"
    private var deadline: DispatchWorkItem?
    private var writePending = false
    private var earlyAck = false
    @Published private(set) var abortPending = false
    var locked: Bool { busy || abortPending }
    init(ble: BLEController) { self.ble = ble }
    func start(_ url: URL) {
        guard !busy, !abortPending, ble.ready else { return }
        guard ble.maximumWriteLength >= 135 else { status = "BLE không đủ độ dài gói; dùng cập nhật Wi-Fi / BLE packet size too small; use Wi-Fi update"; return }
        let accessible = url.startAccessingSecurityScopedResource(); defer { if accessible { url.stopAccessingSecurityScopedResource() } }
        do {
            let size = try url.resourceValues(forKeys: [.fileSizeKey]).fileSize ?? 0
            guard size >= 32 && size <= 8_000_000 else { status = "Firmware phải từ 32 Byte đến 8 MB / Firmware must be 32 bytes to 8 MB"; return }
            image = try Data(contentsOf: url)
            guard image.first == 0xE9, image.count == size else { status = "Firmware ESP32 không hợp lệ / Invalid ESP32 firmware"; image = Data(); return }
            busy = true; progress = 0; offset = 0; sequence = 0; phase = "arming"
            status = "Giữ nút trên thiết bị 2 giây / Hold the device button for 2 seconds"
            if !ble.send("OB_ARM") { fail("Không gửi được lệnh / Command failed"); return }; armTimeout(35)
        } catch { status = error.localizedDescription }
    }
    func receive(_ message: String) {
        if abortPending && message == "OB_OFF" { abortPending = false; deadline?.cancel(); return }
        guard busy else { return }
        if message.hasPrefix("OB_ERR,") { fail(String(message.dropFirst(7))); return }
        if message == "OB_HOLD" && phase == "arming" {
            phase = "holding"; armTimeout(35)
        } else if message.hasPrefix("OB_READY,") && phase == "holding" {
            guard let capacity = Int(message.dropFirst(9)), capacity >= image.count else { fail("Firmware lớn hơn phân vùng / Firmware exceeds partition"); return }
            phase = "starting"
            let crc = String(format: "%08X", FirmwareCodec.crc32(image))
            if !ble.send("OB_BEGIN,\(image.count),\(crc)") { fail("Không bắt đầu được / Unable to start"); return }; armTimeout(10)
        } else if message == "OB_GO" && phase == "starting" {
            phase = "sending"; nextBlock()
        } else if message.hasPrefix("OB_ACK,") && phase == "sending", let ack = Int(message.dropFirst(7)), ack == sequence {
            if writePending { earlyAck = true } else { completeBlock() }
        } else if message.hasPrefix("OB_NACK,") && phase == "sending" && !writePending {
            guard Int(message.dropFirst(8)) == sequence else { return }
            if retries < 3 { retries += 1; sendBlock() } else { fail("Thiết bị từ chối gói / Device rejected block") }
        } else if message == "OB_DONE" && phase == "finishing" {
            deadline?.cancel(); busy = false; phase = "idle"; image = Data(); pending = Data(); progress = 1
            status = "Đã xác minh firmware; thiết bị đang khởi động lại / Firmware verified; device restarting"
        }
    }
    private func nextBlock() {
        if offset == image.count {
            phase = "finishing"; status = "Đang xác minh firmware / Verifying firmware"
            if !ble.send("OB_END") { fail("Không gửi được OB_END / OB_END failed") } else { armTimeout(15) }; return
        }
        let payload = image.subdata(in: offset..<min(offset + 128, image.count))
        pending = FirmwareCodec.block(payload, sequence: sequence); retries = 0; sendBlock()
    }
    private func sendBlock() {
        writePending = true; earlyAck = false
        guard ble.write(pending, completion: { [weak self] ok in
            guard let self = self, self.busy, self.phase == "sending" else { return }
            self.writePending = false
            if !ok { self.fail("Lỗi ghi Bluetooth / Bluetooth write failed") }
            else if self.earlyAck { self.completeBlock() }
            else { self.armTimeout(3.5) }
        }) else { writePending = false; fail("Không gửi được gói / Unable to send block"); return }
        armTimeout(5)
    }
    private func completeBlock() {
        deadline?.cancel(); offset += pending.count - 7; sequence += 1
        progress = Double(offset) / Double(image.count); status = "OTA · \(Int(progress * 100))%"
        pending = Data(); writePending = false; earlyAck = false; nextBlock()
    }
    private func armTimeout(_ seconds: Double) {
        deadline?.cancel()
        let job = DispatchWorkItem { [weak self] in
            guard let self = self, self.busy else { return }
            if self.phase == "sending" && !self.writePending && self.retries < 3 { self.retries += 1; self.sendBlock() }
            else { self.fail("Thiết bị không phản hồi / Device did not respond") }
        }; deadline = job; DispatchQueue.main.asyncAfter(deadline: .now() + seconds, execute: job)
    }
    func cancel() { if busy { fail("Đã yêu cầu hủy cập nhật / Update cancellation requested") } }
    func disconnected() { deadline?.cancel(); busy = false; abortPending = false; phase = "idle"; image = Data(); pending = Data(); status = "Mất kết nối khi cập nhật / Disconnected during update" }
    private func fail(_ text: String) {
        deadline?.cancel(); status = text; busy = false; phase = "idle"; image = Data(); pending = Data(); writePending = false
        if ble.ready {
            abortPending = true
            if !ble.send("OB_ABORT") { abortPending = false; ble.disconnect(); return }
            let job = DispatchWorkItem { [weak self] in
                guard let self = self, self.abortPending else { return }; self.ble.disconnect(); self.abortPending = false
            }; deadline = job; DispatchQueue.main.asyncAfter(deadline: .now() + 6, execute: job)
        }
    }
}
