import Foundation

struct ActivityDefinition: Identifiable, Codable, Hashable {
    var id: String { code }
    let code: String
    let vi: String
    let en: String
    let sprite: String
    var gifFile: String? = nil
    func title(_ english: Bool) -> String { english ? en : vi }
    static let builtIn: [ActivityDefinition] = [
        .init(code: "Walking", vi: "Đi bộ", en: "Walking", sprite: "walking"),
        .init(code: "Standing", vi: "Đứng", en: "Standing", sprite: "standing"),
        .init(code: "Lying", vi: "Nằm", en: "Lying", sprite: "lying"),
        .init(code: "Sitting", vi: "Ngồi", en: "Sitting", sprite: "sitting"),
        .init(code: "Running", vi: "Chạy bộ", en: "Running", sprite: "running"),
        .init(code: "BentWalking", vi: "Đi khom lưng", en: "Bent walking", sprite: "bent"),
        .init(code: "LowCrawl", vi: "Bò thấp", en: "Low crawl", sprite: "lowcrawl"),
        .init(code: "Crawling", vi: "Bò trườn", en: "Crawling", sprite: "crawl"),
        .init(code: "Falling", vi: "Ngã", en: "Falling", sprite: "falling"),
        .init(code: "Jumping", vi: "Nhảy", en: "Jumping", sprite: "jumping"),
        .init(code: "Climbing", vi: "Leo thang", en: "Ladder climbing", sprite: "climbing")
    ]
    static let waiting = ActivityDefinition(code: "Waiting", vi: "Chờ bắt đầu", en: "Waiting to start", sprite: "recognition")
    static let transition = ActivityDefinition(code: "Transition", vi: "Đang nhận diện", en: "Recognizing", sprite: "transition")
    static func normalize(_ raw: String) -> String? {
        let key = raw.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
            .replacingOccurrences(of: "_", with: "").replacingOccurrences(of: "-", with: "")
            .replacingOccurrences(of: " ", with: "").replacingOccurrences(of: "\t", with: "")
        let aliases = ["walk":"Walking", "walking":"Walking", "run":"Running", "running":"Running",
                       "jump":"Jumping", "jumping":"Jumping", "nhảy":"Jumping",
                       "climb":"Climbing", "climbing":"Climbing", "ladderclimbing":"Climbing", "climbingladder":"Climbing", "leothang":"Climbing",
                       "stand":"Standing", "standing":"Standing", "sit":"Sitting", "sitting":"Sitting",
                       "lie":"Lying", "lying":"Lying", "fall":"Falling", "falling":"Falling",
                       "crawl":"Crawling", "crawling":"Crawling", "lowcrawl":"LowCrawl",
                       "bentwalk":"BentWalking", "bentwalking":"BentWalking", "transition":"Transition", "transitional":"Transition",
                       "chuyển":"Transition", "dangchuyen":"Transition", "đangchuyển":"Transition", "đangnhậndiện":"Transition", "dangnhandien":"Transition"]
        return aliases[key]
    }
    static func validNewCode(_ code: String) -> Bool {
        let reserved = ["IMU", "DATA", "PREDICT", "ACTION", "STOP", "VIEW", "START", "DATASET", "RECORD", "CLEAR", "LOAD", "FILE", "DOWNLOAD", "STATUS"]
        return code.range(of: "^[A-Za-z][A-Za-z0-9_]{0,31}$", options: .regularExpression) != nil && normalize(code) == nil && !reserved.contains(code.uppercased())
    }
}

struct IMUSample: Identifiable, Codable {
    let id: UUID
    let time: Double // seconds, monotonic session timeline
    let deviceTimeMS: Double?
    let label: String
    let axes: [Double]
    init(time: Double, deviceTimeMS: Double?, label: String, axes: [Double]) {
        self.id = UUID(); self.time = time; self.deviceTimeMS = deviceTimeMS; self.label = label; self.axes = axes
    }
    static func parse(_ message: String, at time: Double) -> IMUSample? {
        var payload = message; var label = ""
        if let colon = message.firstIndex(of: ":") {
            let prefix = String(message[..<colon]).trimmingCharacters(in: .whitespaces)
            if let normalized = ActivityDefinition.normalize(prefix) { label = normalized }
            else if !["IMU", "DATA"].contains(prefix.uppercased()) { return nil }
            payload = String(message[message.index(after: colon)...])
        }
        let pieces = payload.split(separator: ",", omittingEmptySubsequences: false)
        guard pieces.count == 6 || pieces.count == 7 else { return nil }
        let values = pieces.compactMap { Double($0.trimmingCharacters(in: .whitespacesAndNewlines)) }
        guard values.count == pieces.count, values.allSatisfy({ $0.isFinite }) else { return nil }
        let timestamp = values.count == 7 ? values[0] : nil
        guard timestamp == nil || timestamp! >= 0 else { return nil }
        let axes = Array(values.suffix(6))
        guard axes.allSatisfy({ abs($0) <= Double(Float.greatestFiniteMagnitude) }) else { return nil }
        return IMUSample(time: time, deviceTimeMS: timestamp, label: label, axes: axes)
    }
    var csv: String { ([String(deviceTimeMS ?? time * 1000)] + axes.map { String($0) }).joined(separator: ",") }
}

/// Handles arbitrary BLE packet boundaries, including split UTF-8 and multiline file data.
struct FrameDecoder {
    private var buffer = Data()
    private var discarding = false
    mutating func accept(_ data: Data) -> [String] {
        var frames: [String] = []
        for byte in data {
            if byte == 36 { // '$'
                if !discarding, let text = String(data: buffer, encoding: .utf8) {
                    let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
                    if !trimmed.isEmpty { frames.append(trimmed) }
                }
                buffer.removeAll(keepingCapacity: true); discarding = false
            } else if !discarding {
                if buffer.count == 65536 { buffer.removeAll(keepingCapacity: true); discarding = true }
                else { buffer.append(byte) }
            }
        }
        return frames
    }
    mutating func reset() { buffer.removeAll(); discarding = false }
}

struct RecognitionValue: Equatable {
    enum Reason { case waiting, stable, confirming, uncertain, modelTransition, fallHeld }
    var label = "Waiting"
    var confidence: Double? = nil
    var reason = Reason.waiting
    static func valid(_ value: Double) -> Bool { value.isFinite && (0...100).contains(value) }
}

/// Faithful temporal gate from the Android app; not a new trained class.
struct ActivityGate {
    private struct Streak {
        var label = ""; var count = 0; var since: Double = -1; var counted: Double = -1
        mutating func offer(_ next: String, _ now: Double) {
            if next != label { label = next; count = 1; since = now; counted = now }
            else if now - counted >= 40 { count += 1; counted = now }
        }
        func ready(_ required: Int, _ duration: Double, _ now: Double) -> Bool { count >= required && now - since >= duration }
    }
    private var activity = Streak(); private var fall = Streak()
    private var stable = "Transition"; private var lastAt: Double = -1; private var fallStarted: Double = -1
    private var last = RecognitionValue()
    mutating func reset() { self = ActivityGate() }
    mutating func updateConfirmed(_ label: String, confidence: Double?, at now: Double) -> RecognitionValue {
        guard now >= 0, lastAt < 0 || now >= lastAt, let raw = ActivityDefinition.normalize(label) else { return last }
        lastAt = now
        if fallStarted >= 0 && now - fallStarted < 2000 && raw != "Falling" {
            last = RecognitionValue(label:"Falling",confidence:nil,reason:.fallHeld); return last
        }
        activity = Streak(); fall = Streak()
        if raw == "Falling" { if stable != "Falling" { fallStarted = now } }
        else { fallStarted = -1 }
        stable = raw
        last = RecognitionValue(label:raw,confidence:confidence,reason:raw == "Transition" ? .confirming : .stable)
        return last
    }
    mutating func update(_ label: String, confidence: Double?, at now: Double) -> RecognitionValue {
        guard now >= 0, lastAt < 0 || now >= lastAt else { return last }
        if lastAt >= 0 && now - lastAt > 1500 {
            if fallStarted >= 0 && now - fallStarted < 2000 { activity = Streak(); fall = Streak() }
            else { reset() }
        }
        lastAt = now
        let raw = ActivityDefinition.normalize(label) ?? ""
        let valid = confidence.map { RecognitionValue.valid($0) } ?? false
        let legacy = !valid
        let percent = valid ? confidence : nil
        let trusted = legacy || (percent ?? -1) >= 62
        let held = fallStarted >= 0 && now - fallStarted < 2000
        func result(_ label: String, _ confidence: Double?, _ reason: RecognitionValue.Reason) -> RecognitionValue {
            RecognitionValue(label: label, confidence: confidence, reason: reason)
        }
        if raw == "Falling" && (legacy || (percent ?? -1) >= 60) {
            fall.offer(raw, now)
            if fall.ready(2, 250, now) {
                if stable != "Falling" { fallStarted = now }
                stable = "Falling"; activity = Streak(); last = result("Falling", percent, .stable); return last
            }
        } else { fall = Streak() }
        if raw.isEmpty || !trusted || raw == "Transition" {
            activity = Streak()
            if held { last = result("Falling", nil, .fallHeld) }
            else { last = result("Transition", raw == "Transition" && trusted ? percent : nil, raw == "Transition" && trusted ? .modelTransition : .uncertain) }
            return last
        }
        if raw == stable && raw == last.label { activity = Streak(); last = result(stable, percent, .stable); return last }
        activity.offer(raw, now)
        if held { last = result("Falling", nil, .fallHeld); return last }
        if raw != "Falling" && activity.ready(3, legacy ? 800 : 650, now) {
            stable = raw; fallStarted = -1; activity = Streak(); last = result(stable, percent, .stable); return last
        }
        last = result("Transition", nil, .confirming); return last
    }
}

struct RecognitionDecoder {
    private var gate = ActivityGate()
    private var source = 0; private var preferredAt: Double = -1
    private var emittedLabel = ""; private var emittedAt: Double = -1
    mutating func reset() { self = RecognitionDecoder() }
    mutating func accept(_ message: String, at now: Double) -> RecognitionValue? {
        var label: String; var confidence: Double?; var nextSource: Int
        var confirmed = false
        if message.hasPrefix("PREDICT_STABLE:") || message.hasPrefix("PREDICT:") {
            confirmed = message.hasPrefix("PREDICT_STABLE:")
            let fields = message.dropFirst(confirmed ? 15 : 8).split(separator: ",", omittingEmptySubsequences: false)
            guard let first = fields.first else { return nil }
            label = String(first); nextSource = confirmed ? 4 : 3
            confidence = fields.count == 2 ? Double(fields[1].trimmingCharacters(in: .whitespaces)) : nil
            if confirmed && (fields.count != 2 || confidence == nil || !(confidence == -1 || RecognitionValue.valid(confidence!))) { return nil }
        } else if message.hasPrefix("ACTION:") { label = String(message.dropFirst(7)); confidence = nil; nextSource = 2 }
        else if let sample = IMUSample.parse(message, at: now), !sample.label.isEmpty { label = sample.label; confidence = nil; nextSource = 1 }
        else { return nil }
        guard let normalized = ActivityDefinition.normalize(label), !(nextSource < source && now - preferredAt < 1200) else { return nil }
        source = nextSource
        if nextSource > 1 { preferredAt = now }
        let value = confirmed ? gate.updateConfirmed(normalized,confidence:confidence == -1 ? nil : confidence,at:now) : gate.update(normalized, confidence: confidence, at: now)
        if value.label == emittedLabel && now - emittedAt < 100 { return nil }
        emittedLabel = value.label; emittedAt = now; return value
    }
}

/// Device clock when present; evenly spread legacy packets within a BLE burst.
struct SampleClock {
    private var deviceOrigin: Double?; private var lastDevice: Double?; private var lastTime: Double = -1
    mutating func reset() { self = SampleClock() }
    mutating func time(deviceMS: Double?, arrival: Double, index: Int, count: Int, hz: Int) -> Double {
        let step = 1.0 / Double(max(1, hz)); var candidate: Double
        if let stamp = deviceMS {
            if deviceOrigin == nil { deviceOrigin = stamp - max(0, arrival) * 1000 }
            if let previous = lastDevice, stamp < previous {
                deviceOrigin = stamp - max(arrival, lastTime + step) * 1000
            }
            candidate = (stamp - (deviceOrigin ?? stamp)) / 1000; lastDevice = stamp
        } else { candidate = max(0, arrival - Double(count - 1) * step) + Double(index) * step }
        candidate = max(candidate, lastTime < 0 ? 0 : lastTime + (deviceMS == nil ? step : 0.000001))
        lastTime = candidate; return candidate
    }
}

struct ActionOccurrence: Identifiable, Codable {
    let id: UUID
    let label: String
    let started: Date
    var ended: Date
    var confidenceSum: Double
    var confidenceCount: Int
    var confidence: Double? { confidenceCount > 0 ? confidenceSum / Double(confidenceCount) : nil }
}
struct SavedSession: Identifiable, Codable {
    let id: UUID
    let kind: String
    var started: Date
    var ended: Date
    var sampleCount: Int
    var sampleRate: Int
    var localFile: String?
    var remoteFile: String?
    var occurrences: [ActionOccurrence]
    var endReason: String
    // Optional for compatibility with existing history JSON.
    var sdConfirmed: Bool? = nil
    var sdFile: String? = nil
    var confidenceFile: String? = nil
    var deviceSamples: Int? = nil
    var actualRate: Double? = nil
    var missedSamples: Int? = nil
    var duplicateSamples: Int? = nil
}
struct RemoteFile: Identifiable { let id: Int; let name: String }
struct ConfidencePoint: Identifiable { let id = UUID(); let time: Double; let value: Double }

enum FirmwareCodec {
    static func crc32(_ data: Data) -> UInt32 {
        var crc: UInt32 = 0xFFFFFFFF
        for b in data { crc ^= UInt32(b); for _ in 0..<8 { crc = crc & 1 != 0 ? (crc >> 1) ^ 0xEDB88320 : crc >> 1 } }
        return crc ^ 0xFFFFFFFF
    }
    static func block(_ payload: Data, sequence: Int) -> Data {
        var frame = Data([0xA5, 0x5A, UInt8(sequence & 255), UInt8((sequence >> 8) & 255), UInt8(payload.count)])
        frame.append(payload)
        var crc: UInt16 = 0xFFFF
        for byte in frame.dropFirst(2) {
            crc ^= UInt16(byte) << 8
            for _ in 0..<8 { crc = crc & 0x8000 != 0 ? (crc &<< 1) ^ 0x1021 : crc &<< 1 }
        }
        frame.append(UInt8(crc & 255)); frame.append(UInt8(crc >> 8)); return frame
    }
}

/// Firmware replies are prefix based: merged filenames are numbered by the device.
enum CollectionReply: Equatable {
    case file(String), record(String), pause(String), saved(String)
    static func parse(_ raw: String) -> CollectionReply? {
        let text = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        for (prefix, kind) in [("writing to file:",0),("FILE:",0),("DATASET:RECORD,",1),("DATASET:PAUSE,",2),("DATASET:SAVED,",3)] {
            if text.hasPrefix(prefix) {
                let value = String(text.dropFirst(prefix.count)).trimmingCharacters(in: .whitespacesAndNewlines)
                guard !value.isEmpty else { return nil }
                switch kind { case 0: return .file(value); case 1: return .record(value); case 2: return .pause(value); default: return .saved(value) }
            }
        }
        return nil
    }
}
struct RecordingStatistics: Equatable {
    let filename: String; let samples: Int; let elapsedMS: Double; let actualHz: Double
    let missed: Int; let duplicates: Int; let targetHz: Int
    static func parse(_ message: String) -> RecordingStatistics? {
        guard message.hasPrefix("RECORD:") || message.hasPrefix("RESULT:") else { return nil }
        let f = message.dropFirst(7).split(separator:",",omittingEmptySubsequences:false)
        guard f.count >= 7, !f[0].isEmpty, let samples = Int(f[1]), samples >= 0,
              let elapsed = Double(f[2]), elapsed.isFinite, elapsed >= 0,
              let rate = Double(f[3]), rate.isFinite, rate >= 0,
              let missed = Int(f[4]), missed >= 0, let duplicates = Int(f[5]), duplicates >= 0,
              let target = Int(f[6]), target > 0 else { return nil }
        return .init(filename:String(f[0]),samples:samples,elapsedMS:elapsed,actualHz:rate,missed:missed,duplicates:duplicates,targetHz:target)
    }
}

struct TrainingMetrics {
    let accuracy: Double?
    let recall: [String:Double]
    static func read(_ data: Data?) -> TrainingMetrics {
        guard let data = data, let root = (try? JSONSerialization.jsonObject(with:data)) as? [String:Any] else { return .init(accuracy:nil,recall:[:]) }
        var accuracy = root["test_accuracy_percent"] as? Double
        if accuracy == nil, let fraction = root["test_accuracy"] as? Double { accuracy = (0...1).contains(fraction) ? fraction * 100 : fraction }
        if let value = accuracy, !RecognitionValue.valid(value) { accuracy = nil }
        let values = root["per_class_recall_percent"] as? [String:Double] ?? [:]
        return .init(accuracy:accuracy,recall:values.filter { RecognitionValue.valid($0.value) })
    }
}
