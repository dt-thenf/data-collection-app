import Foundation

enum TXTReader {
    struct Result { let samples: [IMUSample]; let truncated: Bool }
    static func read(_ url: URL, hz: Int) throws -> Result {
        let handle = try FileHandle(forReadingFrom: url); defer { try? handle.close() }
        var pending = Data(); var samples: [IMUSample] = []; var count = 0
        var clock = SampleClock(); var firstTime: Double?
        func process(_ line: Data) {
            guard let raw = String(data: line, encoding: .utf8) else { return }
            let text = raw.trimmingCharacters(in:.whitespacesAndNewlines).trimmingCharacters(in:CharacterSet(charactersIn:";"))
            guard !text.isEmpty, !text.hasPrefix("#") else { return }
            let fields = text.split(separator: ",", omittingEmptySubsequences: false)
            let payload = fields.count >= 8 ? fields.prefix(7).joined(separator: ",") : text
            guard let point = IMUSample.parse(payload, at: Double(count) / Double(max(1, hz))) else { return }
            count += 1
            guard samples.count < 50_000 else { return }
            if firstTime == nil { firstTime = point.deviceTimeMS }
            let relativeDevice = point.deviceTimeMS.map { $0 - (firstTime ?? $0) }
            let time = clock.time(deviceMS: relativeDevice, arrival: Double(count - 1) / Double(max(1, hz)), index: 0, count: 1, hz: hz)
            let label = fields.count >= 8 ? String(fields[7]) : point.label
            samples.append(IMUSample(time: time, deviceTimeMS: point.deviceTimeMS, label: label, axes: point.axes))
        }
        while let chunk = try handle.read(upToCount: 65536), !chunk.isEmpty {
            for byte in chunk {
                if byte == 10 { process(pending); pending.removeAll(keepingCapacity: true) }
                else if pending.count < 65536 { pending.append(byte) }
            }
        }
        if !pending.isEmpty { process(pending) }
        if samples.isEmpty { throw ReaderError.empty }
        return Result(samples: samples, truncated: count > samples.count)
    }
    enum ReaderError: LocalizedError {
        case empty
        var errorDescription: String? { "TXT không có dữ liệu IMU hợp lệ / TXT contains no valid IMU data" }
    }
}
