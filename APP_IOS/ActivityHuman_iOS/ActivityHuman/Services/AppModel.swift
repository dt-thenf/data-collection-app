import Foundation
import Combine
import UIKit
import AudioToolbox
import UserNotifications

final class AppModel: ObservableObject {
    enum Phase: String { case idle, starting, recognition, single, merged, switching, stopping }
    @Published var english = UserDefaults.standard.bool(forKey: "english") { didSet { UserDefaults.standard.set(english, forKey: "english") } }
    @Published var appearance = UserDefaults.standard.string(forKey: "appearance") ?? "system" { didSet { UserDefaults.standard.set(appearance, forKey: "appearance") } }
    @Published private(set) var phase = Phase.idle
    @Published private(set) var recognition = RecognitionValue()
    @Published private(set) var comparison = SensorMatcher.Result()
    private var matcher = SensorMatcher()
    private var predictionAt: Double = -1
    @Published private(set) var points: [IMUSample] = []
    @Published private(set) var confidencePoints: [ConfidencePoint] = []
    @Published private(set) var recent: [ActionOccurrence] = []
    @Published private(set) var elapsed: Double = 0
    @Published private(set) var sampleCount = 0
    @Published private(set) var actualHz: Double = 0
    @Published var selectedAction = "Walking"
    @Published var sampleRate = 100
    @Published var duration = 60
    @Published var mergedMode = false
    @Published private(set) var deviceSamples = 0
    @Published private(set) var missedSamples = 0
    @Published private(set) var duplicateSamples = 0
    @Published var chartChoice = false
    @Published var chartURL: URL?
    @Published var chartRequest = UUID()
    @Published var fallAlert = false
    private var chartSessionID: UUID?
    private var downloadSessionID: UUID?
    private var downloadDraw = false
    private var pendingLabel = ""
    private var hasDeviceStatistics = false
    private var fallAcknowledged = false
    private var lastDownloadDeadline = -1.0
    @Published var notice: String?
    @Published var error: String?
    @Published private(set) var remoteFiles: [RemoteFile] = []
    @Published private(set) var fileBusy = false
    @Published private(set) var downloadProgress: Double = 0
    @Published var downloadedURL: URL?
    @Published var remoteFilename = ""
    @Published var sdStatus = "—"
    @Published var lastResponse = "—"
    @Published var firmwareVersion = "—"
    @Published var wifiSSID = ""
    @Published var wifiPassword = ""
    @Published var wifiUpdateActive = false
    let ble = BLEController()
    let store = SessionStore()
    let trainingMetrics = TrainingMetrics.read(Bundle.main.url(forResource:"activity_training_metrics",withExtension:"json").flatMap { try? Data(contentsOf:$0) })
    lazy var ota: OTAController = OTAController(ble: ble)
    private var subscriptions: Set<AnyCancellable> = []
    private var timer: AnyCancellable?
    private var pendingDeadline: DispatchWorkItem?
    private var fileDeadline: DispatchWorkItem?
    private var filter = RecognitionDecoder()
    private var clock = SampleClock()
    private var livePoints: [IMUSample] = []
    private var liveConfidence: [ConfidencePoint] = []
    private var session: SavedSession?
    private var origin: Double = 0
    private var sampleTotal = 0
    private var rateCount = 0
    private var rateOrigin = ProcessInfo.processInfo.systemUptime
    private var lastPublish = 0.0
    private var lastPoll = 0.0
    private var lastVibration = 0.0
    private var currentOccurrence: Int?
    private var currentLabel = ""
    private var collectingMerged = false
    private var capturedDuration = 60
    private var confidenceWriter: FileHandle?
    private var confidenceRows = ""
    private var trackingWarning = false
    private var writer: FileHandle?
    private var rows = ""
    private var lastFlush = 0.0
    private var downloadHandle: FileHandle?
    private var downloadTemporaryURL: URL?
    private var downloadExpected = 0
    private var downloadReceived = 0
    private var downloadStarted = false
    private var downloadName = ""
    private var lastSnapshotCount = -1
    private var lastConfidenceStamp: Double = -1
    private var listing = false
    private var stoppingForEnd = "manual"
    private var wifiPending = false
    var busy: Bool { phase != .idle || fileBusy || ota.locked || wifiUpdateActive || wifiPending }
    func t(_ vi: String, _ en: String) -> String { english ? en : vi }
    func languageText(_ text: String) -> String {
        guard let range = text.range(of: " / ", options: .backwards) else { return text }
        return english ? String(text[range.upperBound...]) : String(text[..<range.lowerBound])
    }
    func definition(_ code: String) -> ActivityDefinition { store.definition(code) }
    init() {
        ble.objectWillChange.sink { [weak self] in self?.objectWillChange.send() }.store(in: &subscriptions)
        store.objectWillChange.sink { [weak self] in self?.objectWillChange.send() }.store(in: &subscriptions)
        ble.onFrames = { [weak self] frames, now in self?.receive(frames, at: now) }
        ble.onError = { [weak self] message in self?.error = message }
        ble.onConnection = { [weak self] connected in self?.connectionChanged(connected) }
        ota.objectWillChange.sink { [weak self] in self?.objectWillChange.send() }.store(in: &subscriptions)
        timer = Timer.publish(every: 0.2, on: .main, in: .common).autoconnect().sink { [weak self] _ in self?.tick() }
    }
    private func connectionChanged(_ connected: Bool) {
        if connected {
            notice = t("Đã kết nối ", "Connected to ") + ble.deviceName
            UINotificationFeedbackGenerator().notificationOccurred(.success)
            ble.send("OTA_STATUS")
        } else {
            pendingDeadline?.cancel()
            if session != nil { finishSession(reason: "disconnected") }
            phase = .idle; recognition = RecognitionValue(); UIApplication.shared.isIdleTimerDisabled = false
            if fileBusy { cancelDownload(sendCommand: false); error = t("Mất kết nối khi tải file; file chưa hoàn tất đã được bỏ.", "Disconnected during transfer; incomplete file discarded.") }
            if ota.busy { ota.disconnected() }
            // Wi-Fi updater may intentionally disconnect BLE; retain credentials.
        }
    }
    var phaseTitle: String {
        switch phase {
        case .idle: return t("Sẵn sàng", "Ready")
        case .starting: return t("Chờ thiết bị", "Waiting for device")
        case .recognition: return t("Đang nhận diện", "Recognizing")
        case .single: return t("Đang thu riêng", "Collecting separate file")
        case .merged: return t("Đang thu gộp", "Collecting merged file")
        case .switching: return t("Đang đổi trạng thái", "Switching activity")
        case .stopping: return t("Đang dừng", "Stopping")
        }
    }
    func backgrounded() {
        if ota.busy { ota.cancel() }
        if fileBusy { cancelDownload() }
        if phase == .starting {
            if session == nil { ble.send("STOP"); pendingDeadline?.cancel(); phase = .idle; return }
            // A collection session already exists locally while awaiting its first ACK.
        }
        guard session != nil else { return }
        var task: UIBackgroundTaskIdentifier = .invalid
        task = UIApplication.shared.beginBackgroundTask(withName: "Save session") { [weak self] in
            self?.finishSession(reason: "background_unconfirmed")
            if task != .invalid { UIApplication.shared.endBackgroundTask(task); task = .invalid }
        }
        stop(reason: "background")
        DispatchQueue.main.asyncAfter(deadline: .now() + 9) {
            if task != .invalid { UIApplication.shared.endBackgroundTask(task); task = .invalid }
        }
    }

    func startRecognition() {
        guard !busy, ble.ready else { error = t("Kết nối thiết bị và dừng tác vụ hiện tại trước.", "Connect the device and stop the current task first."); return }
        collectingMerged = false; hasDeviceStatistics = false; fallAcknowledged = false; remoteFilename = ""
        UNUserNotificationCenter.current().requestAuthorization(options:[.alert,.sound]) { _,_ in }
        phase = .starting
        if !ble.send("VIEW", completion: { [weak self] ok in
            guard let self = self, self.phase == .starting else { return }
            if ok { self.beginSession(kind: "recognition"); if self.session != nil { self.phase = .recognition; self.filter.reset() } }
            else { self.phase = .idle }
        }) { phase = .idle }
    }
    func startCollection() {
        guard store.actions.contains(where: { $0.code == selectedAction }), ble.ready else { error = t("Chọn hành động và kết nối thiết bị.", "Choose an activity and connect the device."); return }
        if phase == .merged {
            guard currentLabel != selectedAction else { return }
            pendingLabel = selectedAction; phase = .switching
            if !ble.send("DATASET_LABEL,\(selectedAction)") { phase = .merged; return }
            awaitCollectionReply(); return
        }
        guard !busy else { return }
        guard mergedMode || (1...5999).contains(duration) else {
            error = t("Thời gian thu phải từ 1 giây đến 99 phút 59 giây.", "Recording duration must be between 1 second and 99 minutes 59 seconds.")
            return
        }
        collectingMerged = mergedMode; capturedDuration = duration; currentLabel = selectedAction; pendingLabel = selectedAction
        remoteFilename = ""; chartSessionID = nil; chartChoice = false; notice = nil
        deviceSamples = 0; missedSamples = 0; duplicateSamples = 0; hasDeviceStatistics = false
        phase = .starting
        let command = collectingMerged ? "DATASET,\(selectedAction),\(sampleRate)" : "START,\(selectedAction),\(sampleRate)"
        guard ble.send(command) else { phase = .idle; return }
        beginSession(kind:collectingMerged ? "merged" : "single")
        guard session != nil else { return }
        awaitCollectionReply()
    }
    func selectAction(_ code: String) {
        guard phase == .idle || phase == .merged else { return }
        selectedAction = code
        if phase == .merged { startCollection() }
    }
    private func acknowledgeCollection() {
        pendingDeadline?.cancel(); origin = ProcessInfo.processInfo.systemUptime
        rateOrigin = origin; elapsed = 0; session?.started = Date()
    }
    private func awaitCollectionReply() {
        pendingDeadline?.cancel()
        let job = DispatchWorkItem { [weak self] in
            guard let self = self, self.phase == .starting || self.phase == .switching else { return }
            self.ble.send("STOP"); self.error = self.t("Thiết bị chưa xác nhận thu; kiểm tra firmware và nhãn mới.", "Collection not acknowledged; check firmware and custom labels.")
            if self.session != nil { self.phase = .stopping; self.stoppingForEnd = "unconfirmed"; self.awaitStopReply() }
            else { self.phase = .idle }
        }; pendingDeadline = job; DispatchQueue.main.asyncAfter(deadline: .now() + 8, execute: job)
    }
    private func beginSession(kind: String) {
        origin = ProcessInfo.processInfo.systemUptime; elapsed = 0; sampleTotal = 0; sampleCount = 0
        rateCount = 0; rateOrigin = origin; clock.reset(); matcher.reset(); comparison = SensorMatcher.Result(); livePoints = []; points = []; liveConfidence = []; confidencePoints = []; recent = []
        session = SavedSession(id: UUID(), kind: kind, started: Date(), ended: Date(), sampleCount: 0, sampleRate: sampleRate,
                               localFile: nil, remoteFile: nil, occurrences: [], endReason: "")
        recognition = RecognitionValue(); rows = ""; currentOccurrence = nil
        lastSnapshotCount = -1; lastConfidenceStamp = -1; actualHz = 0
        if !remoteFilename.isEmpty { session?.remoteFile = remoteFilename }
        if let id = session?.id {
            let name = "received-\(id.uuidString).txt"; let url = store.fileURL(name)
            do { try Data().write(to: url, options: .atomic); writer = try FileHandle(forWritingTo: url); session?.localFile = name }
            catch { self.error = error.localizedDescription; ble.send("STOP"); session = nil; phase = .idle; return }
        }
        confidenceRows = ""; trackingWarning = false
        if kind == "recognition", let id = session?.id {
            let name = "confidence-" + id.uuidString + ".csv"
            do {
                let url = store.fileURL(name)
                try Data("elapsed_s,label,confidence_percent,reason\n".utf8).write(to:url,options:.atomic)
                confidenceWriter = try FileHandle(forWritingTo:url); session?.confidenceFile = name
            } catch { self.error = error.localizedDescription }
        }
        if kind != "recognition" { updateRecognition(RecognitionValue(label: currentLabel, confidence: nil, reason: .stable)) }
        UIApplication.shared.isIdleTimerDisabled = true
    }
    func stop(reason: String = "manual") {
        guard phase == .starting || phase == .recognition || phase == .single || phase == .merged || phase == .switching else { return }
        stoppingForEnd = reason; let previous = phase; phase = .stopping
        guard ble.send("STOP", completion: { [weak self] ok in
            guard let self = self, self.phase == .stopping else { return }
            if !ok { self.error = self.t("Lệnh dừng thất bại.", "Stop command failed."); self.phase = previous }

        }) else { phase = previous; return }
        awaitStopReply()
    }
    private func awaitStopReply() {
        pendingDeadline?.cancel()
        let job = DispatchWorkItem { [weak self] in
            guard let self = self, self.phase == .stopping else { return }
            self.error = self.t("Chưa xác nhận file trên thiết bị; bản dữ liệu BLE nhận được đã lưu cục bộ.", "Device file not confirmed; received BLE data saved locally.")
            self.finishSession(reason: "unconfirmed")
        }; pendingDeadline = job; DispatchQueue.main.asyncAfter(deadline: .now() + 8, execute: job)
    }
    private func finishSession(reason: String, confirmed: Bool = false) {
        pendingDeadline?.cancel(); sampleCount = sampleTotal; flushRows()
        do { try writer?.close(); try confidenceWriter?.close() } catch { self.error = error.localizedDescription }; writer = nil; confidenceWriter = nil
        if var saved = session {
            saved.ended = Date(); saved.sampleCount = sampleTotal; saved.endReason = reason; saved.sdConfirmed = confirmed
            saved.remoteFile = remoteFilename.isEmpty ? saved.remoteFile : remoteFilename
            saved.deviceSamples = hasDeviceStatistics ? deviceSamples : nil; saved.actualRate = actualHz
            saved.missedSamples = hasDeviceStatistics ? missedSamples : nil; saved.duplicateSamples = hasDeviceStatistics ? duplicateSamples : nil
            if let index = currentOccurrence { saved.occurrences[index].ended = Date() }
            do {
                try store.save(saved)
                if confirmed && saved.kind != "recognition" {
                    chartSessionID = saved.id; notice = nil; chartChoice = true
                } else { notice = t("Đã lưu phiên trên điện thoại.", "Session saved on this device.") }
            }
            catch { self.error = error.localizedDescription }
        }
        session = nil; phase = .idle; fallAlert = false; UIApplication.shared.isIdleTimerDisabled = false
    }
    private func flushRows() {
        if !confidenceRows.isEmpty, let handle = confidenceWriter {
            do { try handle.write(contentsOf:Data(confidenceRows.utf8)) } catch { self.error = error.localizedDescription }
            confidenceRows = ""
        }
        guard !rows.isEmpty, let writer = writer else { rows = ""; return }
        do { try writer.write(contentsOf: Data(rows.utf8)); rows = "" }
        catch { self.error = error.localizedDescription; rows = "" }
    }
    private func tick() {
        let now = ProcessInfo.processInfo.systemUptime
        if session != nil { elapsed = max(0, now - origin) }
        if now - lastPublish >= 0.2 {
            lastPublish = now
            if lastSnapshotCount != sampleTotal { points = livePoints; sampleCount = sampleTotal; lastSnapshotCount = sampleTotal }
            let stamp = liveConfidence.last?.time ?? -1
            if stamp != lastConfidenceStamp { confidencePoints = liveConfidence; lastConfidenceStamp = stamp }
        }
        if now - rateOrigin >= 1 { if !hasDeviceStatistics { actualHz = Double(rateCount) / (now - rateOrigin) }; rateCount = 0; rateOrigin = now }
        if now - lastFlush >= 0.25 { lastFlush = now; flushRows() }
        if now - lastPoll >= 1, (phase == .single || phase == .merged) { lastPoll = now; ble.send("STATUS") }
        if phase == .single && elapsed >= Double(capturedDuration) { stop(reason: "duration") }
        if phase == .recognition && recognition.label == "Falling" && !fallAcknowledged && now - lastVibration >= 1.2 {
            lastVibration = now; AudioServicesPlaySystemSound(kSystemSoundID_Vibrate)
        }
    }
    private func parseSample(_ message: String, at time: Double) -> IMUSample? {
        if let sample = IMUSample.parse(message, at: time) { return sample }
        guard session?.kind != "recognition", !currentLabel.isEmpty, message.hasPrefix(currentLabel + ":"),
              store.actions.contains(where: { $0.code == currentLabel }),
              let sample = IMUSample.parse(String(message.dropFirst(currentLabel.count + 1)), at: time) else { return nil }
        return IMUSample(time: time, deviceTimeMS: sample.deviceTimeMS, label: currentLabel, axes: sample.axes)
    }
    private func receive(_ frames: [String], at now: Double) {
        let arrival = session == nil ? 0 : now - origin
        let samples = frames.compactMap { parseSample($0, at: arrival) }
        var sampleIndex = 0
        for message in frames {
            ota.receive(message)
            if let sample = parseSample(message, at: arrival) {
                if session != nil, [.recognition, .single, .merged, .stopping].contains(phase) {
                    let time = clock.time(deviceMS: sample.deviceTimeMS, arrival: arrival, index: sampleIndex, count: samples.count, hz: sampleRate)
                    let point = IMUSample(time: time, deviceTimeMS: sample.deviceTimeMS, label: sample.label, axes: sample.axes)
                    livePoints.append(point); sampleTotal += 1; rateCount += 1
                    if phase == .recognition {
                        let result = matcher.accept(point, prediction: recognition, predictionAt: predictionAt, now: now)
                        if result != comparison { comparison = result }
                    }
                    if writer != nil {
                        let label = session?.kind == "recognition" ? recognition.label : currentLabel
                        rows += point.csv + ",\(label)" + (collectingMerged ? ",\(session?.occurrences.count ?? 1)" : "") + "\n"
                    }
                }
                sampleIndex += 1
            }
            if phase == .recognition {
                if (message.hasPrefix("PREDICT:") || message.hasPrefix("PREDICT_STABLE:")), let last = message.split(separator: ",").last, let confidence = Double(last), RecognitionValue.valid(confidence) {
                    liveConfidence.append(ConfidencePoint(time: arrival, value: confidence))
                }
                if let value = filter.accept(message, at: now * 1000) { predictionAt = now; updateRecognition(value) }
            }
            if parseSample(message, at: arrival) == nil { handle(message) }
        }
        if livePoints.count > 2400 { livePoints.removeFirst(livePoints.count - 2000) }
        liveConfidence.removeAll { $0.time < arrival - 30 }
    }
    private func updateRecognition(_ value: RecognitionValue) {
        let enteringFall = recognition.label != "Falling" && value.label == "Falling"
        if recognition != value { recognition = value }
        if value.label != "Falling" { fallAcknowledged = false; fallAlert = false }
        if enteringFall && phase == .recognition {
            fallAcknowledged = false; fallAlert = true
            AudioServicesPlayAlertSound(1005)
            let content = UNMutableNotificationContent(); content.title = t("Phát hiện ngã", "Fall detected")
            content.body = t("Kiểm tra người đeo thiết bị.", "Check the person wearing the device."); content.sound = .default
            UNUserNotificationCenter.current().add(UNNotificationRequest(identifier:UUID().uuidString,content:content,trigger:nil))
        }
        guard session != nil else { return }
        if session?.kind == "recognition" {
            let seconds = max(0,ProcessInfo.processInfo.systemUptime-origin)
            let confidence = value.confidence.map { String($0) } ?? ""
            confidenceRows += "\(seconds),\(value.label),\(confidence),\(String(describing:value.reason))\n"
        }
        let now = Date()
        if value.label == "Transition" || value.label == "Waiting" {
            if let index = currentOccurrence { session!.occurrences[index].ended = now }
            currentOccurrence = nil; return
        }
        if let index = currentOccurrence, session!.occurrences[index].label == value.label {
            session!.occurrences[index].ended = now
            if let confidence = value.confidence { session!.occurrences[index].confidenceSum += confidence; session!.occurrences[index].confidenceCount += 1 }
        } else {
            if let index = currentOccurrence { session!.occurrences[index].ended = now }
            session!.occurrences.append(ActionOccurrence(id: UUID(), label: value.label, started: now, ended: now, confidenceSum: value.confidence ?? 0, confidenceCount: value.confidence == nil ? 0 : 1))
            currentOccurrence = session!.occurrences.count - 1
        }
        recent = Array(session!.occurrences.suffix(40).reversed())
    }

    private func handle(_ message: String) {
        if !message.hasPrefix("DOWNLOAD_DATA:") && !message.hasPrefix("PREDICT:") && !message.hasPrefix("PREDICT_STABLE:") && !message.hasPrefix("ACTION:") { lastResponse = String(message.prefix(160)) }
        if message.contains("SD_OK") { sdStatus = "OK" }
        if message.contains("SD_FAIL") || message.contains("SD_ERROR") { sdStatus = t("Lỗi", "Error") }
        if message.hasPrefix("TRACKING:"), session?.kind == "recognition" {
            let fields = message.dropFirst(9).split(separator:",",omittingEmptySubsequences:false)
            if ["WARMUP","RUNNING","STOPPED"].contains(String(fields.first ?? "")), fields.count >= 4 {
                let name = fields.dropFirst(3).joined(separator:",")
                if name != "PENDING", !name.isEmpty { remoteFilename = name; session?.remoteFile = name }
                if fields[0] == "STOPPED" { finishSession(reason:phase == .stopping ? stoppingForEnd : "device_stopped",confirmed:!trackingWarning && session?.remoteFile != nil) }
            } else if fields.first == "WARNING" { trackingWarning = true }
            else if fields.first == "ERROR" { error = message; ble.send("STOP"); finishSession(reason:"error") }
        }
        if let reply = CollectionReply.parse(message), session != nil, session?.kind != "recognition" {
            switch reply {
            case .file(let name):
                remoteFilename = name; session?.remoteFile = name
                if phase == .starting && !collectingMerged { acknowledgeCollection(); phase = .single }
            case .record(let code):
                guard collectingMerged, [.starting,.switching,.merged].contains(phase),
                      store.actions.contains(where:{$0.code == code}), pendingLabel.isEmpty || pendingLabel == code else { return }
                if phase == .starting { acknowledgeCollection() } else { pendingDeadline?.cancel() }; currentLabel = code; selectedAction = code; pendingLabel = ""
                phase = .merged; updateRecognition(RecognitionValue(label:code,confidence:nil,reason:.stable))
            case .pause(let code):
                guard collectingMerged, phase == .switching, code == pendingLabel else { return }
                if let index = currentOccurrence { session?.occurrences[index].ended = Date() }
                currentOccurrence = nil
            case .saved(let name):
                guard collectingMerged else { return }
                if let known = session?.remoteFile, !known.isEmpty,
                   URL(fileURLWithPath:known).lastPathComponent != URL(fileURLWithPath:name).lastPathComponent { return }
                remoteFilename = name; session?.remoteFile = name
                finishSession(reason:phase == .stopping ? stoppingForEnd : "device_stopped",confirmed:true)
            }
        }
        if let statistics = RecordingStatistics.parse(message), session != nil, session?.kind != "recognition" {
            remoteFilename = statistics.filename; session?.remoteFile = remoteFilename
            deviceSamples = statistics.samples; actualHz = statistics.actualHz; missedSamples = statistics.missed
            duplicateSamples = statistics.duplicates; hasDeviceStatistics = true
            if phase == .starting && !collectingMerged { acknowledgeCollection(); phase = .single }
            if message.hasPrefix("RESULT:"), !collectingMerged { finishSession(reason:phase == .stopping ? stoppingForEnd : "device_stopped",confirmed:true) }
        }
        if message.hasPrefix("STOP:"), session != nil {
            if collectingMerged {
                if phase != .stopping { stoppingForEnd = "device_stopped"; phase = .stopping; awaitStopReply() }
            } else if session?.kind == "recognition" { finishSession(reason:phase == .stopping ? stoppingForEnd : "device_stopped") }
            // Separate collection waits for RESULT, rather than closing before final counters.
            else if phase != .stopping { stoppingForEnd = "device_stopped"; phase = .stopping; awaitStopReply() }
        }
        if listing {
            for line in message.components(separatedBy: .newlines) {
                let pattern = "^(\\d+)\\s+(.+?\\.[Tt][Xx][Tt])(?:\\s+\\d+)?$"
                if let regex = try? NSRegularExpression(pattern: pattern), let result = regex.firstMatch(in: line, range: NSRange(line.startIndex..., in: line)),
                   let a = Range(result.range(at: 1), in: line), let b = Range(result.range(at: 2), in: line), let index = Int(line[a]) {
                    remoteFiles.removeAll { $0.id == index }; remoteFiles.append(RemoteFile(id: index, name: String(line[b])))
                }
                if line.range(of: "^\\d+\\s+Files?$", options: .regularExpression) != nil { listing = false; fileBusy = false; fileDeadline?.cancel() }
            }
        }
        if message.hasPrefix("DOWNLOAD_BEGIN:"), fileBusy, !listing {
            let value = String(message.dropFirst(15)); let fields = value.split(separator: ",")
            downloadExpected = fields.last.flatMap { Int($0) } ?? 0
            let returnedName = fields.dropLast().joined(separator: ",")
            guard URL(fileURLWithPath: returnedName).lastPathComponent == URL(fileURLWithPath: downloadName).lastPathComponent,
                  downloadExpected >= 0, downloadExpected <= 64_000_000 else {
                error = t("Thông tin file tải không khớp.", "Download metadata does not match."); cancelDownload(); return
            }
            downloadStarted = true
            downloadReceived = 0
            let name = fields.dropLast().joined(separator: ","); remoteFilename = name.isEmpty ? "download.txt" : name
            resetFileDeadline()
        } else if message.hasPrefix("DOWNLOAD_DATA:"), downloadStarted, let downloadHandle = downloadHandle {
            let text = String(message.dropFirst(14)) + "\n"
            do { try downloadHandle.write(contentsOf: Data(text.utf8)); downloadReceived += text.utf8.count; downloadProgress = downloadExpected > 0 ? min(0.99, Double(downloadReceived) / Double(downloadExpected)) : 0 }
            catch { self.error = error.localizedDescription; cancelDownload() }
            resetFileDeadline()
        } else if message == "DOWNLOAD_END", downloadStarted, let temporary = downloadTemporaryURL {
            do {
                try downloadHandle?.close(); downloadHandle = nil
                let name = "download-\(UUID().uuidString)-\(URL(fileURLWithPath: remoteFilename).lastPathComponent)"
                let destination = store.fileURL(name); try FileManager.default.moveItem(at: temporary, to: destination)
                downloadedURL = destination; downloadProgress = 1; fileBusy = false; downloadStarted = false; downloadTemporaryURL = nil; fileDeadline?.cancel()
                if let id = downloadSessionID, var saved = store.sessions.first(where:{$0.id == id}) {
                    saved.sdFile = name; try store.save(saved)
                }
                if downloadDraw { showChart(destination) }
                downloadSessionID = nil; downloadDraw = false
                if chartURL != destination { notice = t("Tải file hoàn tất.", "File download complete.") }
            } catch { self.error = error.localizedDescription; cancelDownload() }
        }
        if message.hasPrefix("OTA:READY,") {
            let fields = message.dropFirst(10).split(separator: ",", omittingEmptySubsequences: false)
            if fields.count >= 3 { firmwareVersion = String(fields[0]); wifiSSID = String(fields[1]); wifiPassword = String(fields[2]); wifiUpdateActive = true; wifiPending = false }
            else if fields.count == 2 { wifiSSID = String(fields[0]); wifiPassword = String(fields[1]); wifiUpdateActive = true; wifiPending = false }
        } else if message.hasPrefix("OTA:OFF,") { firmwareVersion = String(message.dropFirst(8)); wifiUpdateActive = false; wifiPending = false; wifiSSID = ""; wifiPassword = "" }
        else if message.hasPrefix("OTA:REBOOT") { wifiUpdateActive = false; wifiPending = false }
        if message.hasPrefix("ERR_") || message.hasPrefix("DOWNLOAD_ERROR") {
            error = message
            if fileBusy { cancelDownload(sendCommand: false) }
            if session?.kind != "recognition", session != nil {
                ble.send("STOP"); finishSession(reason:"error")
            } else if phase == .starting { phase = .idle }
            wifiPending = false
        }
    }
    func listRemoteFiles() {
        guard !busy, ble.ready else { return }
        remoteFiles = []; listing = true; fileBusy = true; lastDownloadDeadline = -1
        if !ble.send("LOAD") { listing = false; fileBusy = false; return }; resetFileDeadline()
    }
    func download(_ file: RemoteFile) {
        beginDownload(name:file.name,command:"DOWNLOAD,\(file.id)",sessionID:nil,draw:false)
    }
    func downloadSession(_ id: UUID, draw: Bool) {
        guard let saved = store.sessions.first(where:{$0.id == id}), let name = saved.remoteFile, !name.isEmpty else {
            error = t("Chưa có tên file SD đã xác nhận.", "No confirmed SD filename is available."); return
        }
        beginDownload(name:name,command:"DOWNLOAD_PATH,\(name)",sessionID:id,draw:draw)
    }
    func openLocalChart(_ id: UUID) {
        guard let saved = store.sessions.first(where:{$0.id == id}), let name = saved.sdFile ?? saved.localFile else { return }
        showChart(store.fileURL(name))
    }
    private func showChart(_ url: URL) { chartURL = url; chartRequest = UUID() }
    func answerChart(_ draw: Bool) {
        chartChoice = false
        let id = chartSessionID; chartSessionID = nil
        if draw, let id = id { downloadSession(id,draw:true) }
    }
    func acknowledgeFall() { fallAlert = false; fallAcknowledged = true }
    private func beginDownload(name: String, command: String, sessionID: UUID?, draw: Bool) {
        guard !busy, ble.ready else { error = t("Kết nối thiết bị và dừng tác vụ trước khi tải.", "Connect and stop the current task before downloading."); return }
        do {
            let temporary = store.directory.appendingPathComponent(UUID().uuidString + ".partial")
            try Data().write(to: temporary); downloadHandle = try FileHandle(forWritingTo: temporary); downloadTemporaryURL = temporary
            downloadSessionID = sessionID; downloadDraw = draw
            remoteFilename = name; downloadName = name; downloadStarted = false; fileBusy = true; downloadProgress = 0; lastDownloadDeadline = -1
            if !ble.send(command) { cancelDownload(sendCommand: false) } else { resetFileDeadline() }
        } catch { self.error = error.localizedDescription }
    }
    func cancelDownload(sendCommand: Bool = true) {
        if sendCommand && ble.ready && !listing { ble.send("DOWNLOAD_CANCEL") }
        fileDeadline?.cancel(); try? downloadHandle?.close(); downloadHandle = nil
        if let url = downloadTemporaryURL { try? FileManager.default.removeItem(at: url) }
        downloadTemporaryURL = nil; downloadStarted = false; fileBusy = false; listing = false; downloadProgress = 0; downloadSessionID = nil; downloadDraw = false
    }
    private func resetFileDeadline() {
        let now = ProcessInfo.processInfo.systemUptime
        guard lastDownloadDeadline < 0 || now - lastDownloadDeadline >= 3 else { return }
        lastDownloadDeadline = now
        fileDeadline?.cancel()
        let job = DispatchWorkItem { [weak self] in
            self?.error = self?.t("Tải file quá lâu; chưa có bản hoàn tất.", "File transfer timed out; no complete copy saved.")
            self?.cancelDownload()
        }; fileDeadline = job; DispatchQueue.main.asyncAfter(deadline: .now() + 15, execute: job)
    }
    func clearRemoteFiles() { if !busy { ble.send("CLEAR") } }
    func startWiFiUpdate() {
        guard !busy, ble.ready else { return }
        wifiPending = true
        if !ble.send("OTA_BEGIN") { wifiPending = false; return }
        DispatchQueue.main.asyncAfter(deadline: .now() + 12) { [weak self] in
            guard let self = self, self.wifiPending else { return }; self.wifiPending = false
            self.error = self.t("Firmware chưa phản hồi OTA.", "Firmware has not acknowledged OTA.")
        }
    }
    func stopWiFiUpdate() { if ble.ready { ble.send("OTA_CANCEL") } }
}
