import XCTest
@testable import ActivityHumanCore

final class CoreTests: XCTestCase {
    func testFramingWithUTF8AndFragmentedPackets() {
        var decoder = FrameDecoder()
        let bytes = Data("ACTION:Walking$Đã kết nối$IMU:1,2,3,4,5,6$".utf8)
        var output: [String] = []
        for byte in bytes { output += decoder.accept(Data([byte])) }
        XCTAssertEqual(output, ["ACTION:Walking", "Đã kết nối", "IMU:1,2,3,4,5,6"])
        XCTAssertEqual(decoder.accept(Data((String(repeating: "x", count: 65537) + "$ACTION:Running$").utf8)), ["ACTION:Running"])
    }
    func testIMUValidation() {
        XCTAssertEqual(IMUSample.parse("IMU:100,1,2,3,4,5,6", at: 0)?.deviceTimeMS, 100)
        XCTAssertEqual(IMUSample.parse("Walking:1,2,3,4,5,6", at: 0)?.label, "Walking")
        for bad in ["OTA:1,2,3,4,5,6", "1,2,3", "IMU:1,2,NaN,4,5,6", "IMU:-1,1,2,3,4,5,6", "1,2,3,4,5,6,7,8", "1,2,3,4,5,inf"] { XCTAssertNil(IMUSample.parse(bad, at: 0)) }
    }
    func testCodeValidationAndCanonicalLabels() {
        for value in ["Cycling", "Side_Step", String(repeating: "A", count: 32)] { XCTAssertTrue(ActivityDefinition.validNewCode(value)) }
        for value in ["Walking", "walk", "Fall", "Transition", "IMU", "DATA", "STOP", "1Action", "../name", "Cycling,100", "A\nSTOP", String(repeating: "A", count: 33)] { XCTAssertFalse(ActivityDefinition.validNewCode(value)) }
        XCTAssertEqual(ActivityDefinition.normalize("low_crawl"), "LowCrawl")
        XCTAssertEqual(ActivityDefinition.builtIn.count, 11)
    }
    func testTemporalGateAndFallHold() {
        var gate = ActivityGate()
        XCTAssertEqual(gate.update("Walking", confidence: 90, at: 1000).label, "Transition")
        _ = gate.update("Walking", confidence: 90, at: 1400)
        XCTAssertEqual(gate.update("Walking", confidence: 90, at: 1700).label, "Walking")
        XCTAssertEqual(gate.update("Falling", confidence: 90, at: 1800).label, "Transition")
        XCTAssertEqual(gate.update("Falling", confidence: 90, at: 2100).label, "Falling")
        XCTAssertEqual(gate.update("Running", confidence: 90, at: 2150).label, "Falling")
        XCTAssertEqual(gate.update("Running", confidence: 10, at: 4400).label, "Transition")
    }
    func testPredictionPriorityAndConfidenceUnits() {
        var decoder = RecognitionDecoder()
        _ = decoder.accept("PREDICT:Walking,95", at: 1000)
        XCTAssertNil(decoder.accept("ACTION:Running", at: 1100))
        _ = decoder.accept("PREDICT:Walking,95", at: 1400)
        XCTAssertEqual(decoder.accept("PREDICT:Walking,95", at: 1700)?.label, "Walking")
        var low = RecognitionDecoder()
        XCTAssertEqual(low.accept("PREDICT:Walking,0.95", at: 1000)?.label, "Transition")
    }
    func testDeviceClockAndLegacyBursts() {
        var clock = SampleClock()
        let a = clock.time(deviceMS: 1000, arrival: 0, index: 0, count: 2, hz: 100)
        let b = clock.time(deviceMS: 1010, arrival: 0, index: 1, count: 2, hz: 100)
        XCTAssertEqual(b - a, 0.01, accuracy: 0.0001)
        let reset = clock.time(deviceMS: 0, arrival: 0.5, index: 0, count: 1, hz: 100)
        XCTAssertGreaterThan(reset, b)
    }
    func testOTAEncoding() {
        XCTAssertEqual(FirmwareCodec.crc32(Data("123456789".utf8)), 0xCBF43926)
        XCTAssertEqual(Array(FirmwareCodec.block(Data([1,2,3]), sequence: 0)), [0xA5,0x5A,0,0,3,1,2,3,0xFD,0xF4])
    }
    func testSessionLocalSensorSimilarity() {
        var matcher = SensorMatcher()
        let prediction = RecognitionValue(label: "Standing", confidence: 90, reason: .stable)
        var result = SensorMatcher.Result()
        for index in 0...210 {
            let now = Double(index) / 100
            let sample = IMUSample(time: now, deviceTimeMS: nil, label: "Standing", axes: [0,0,1,0,0,0])
            result = matcher.accept(sample, prediction: prediction, predictionAt: now, now: now)
        }
        XCTAssertEqual(result.score, 100); XCTAssertTrue(result.green)
        let sample = IMUSample(time: 3, deviceTimeMS: nil, label: "Standing", axes: [0,0,1,0,0,0])
        let stale = matcher.accept(sample, prediction: prediction, predictionAt: 0, now: 3)
        XCTAssertEqual(stale.stage, .waiting); XCTAssertFalse(stale.green)
    }
    func testMergedTXTAndPersistenceRoundTrip() throws {
        let url = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".txt")
        defer { try? FileManager.default.removeItem(at: url) }
        try Data("timestamp,ax,ay,az,gx,gy,gz,label,segment\n1000,1,2,3,4,5,6,Walking,1\n1010,2,3,4,5,6,7,Cycling,2\n".utf8).write(to: url)
        let result = try TXTReader.read(url, hz: 100)
        XCTAssertEqual(result.samples.count, 2); XCTAssertEqual(result.samples[1].label, "Cycling")
        XCTAssertEqual(result.samples[1].time, 0.01, accuracy: 0.0001)
        let now = Date()
        let session = SavedSession(id: UUID(), kind: "merged", started: now, ended: now, sampleCount: 2, sampleRate: 100, localFile: "file.txt", remoteFile: "dataset all.txt", occurrences: [], endReason: "manual")
        let decoded = try JSONDecoder().decode(SavedSession.self, from: JSONEncoder().encode(session))
        XCTAssertEqual(decoded.id, session.id); XCTAssertEqual(decoded.sampleCount, 2)
    }
    func testNumberedMergedRepliesAndFragmentedFrames() {
        var decoder = FrameDecoder()
        let packets = ["writing to file: dataset all (17).txt$DATASET:REC", "ORD,Walking$DATASET:PAUSE,Running$DATASET:RECORD,Running$DATASET:SAVED,dataset all (17).txt$"]
        let replies = packets.flatMap { decoder.accept(Data($0.utf8)) }.compactMap { CollectionReply.parse($0) }
        XCTAssertEqual(replies,[.file("dataset all (17).txt"),.record("Walking"),.pause("Running"),.record("Running"),.saved("dataset all (17).txt")])
        XCTAssertEqual(CollectionReply.parse("DATASET:SAVED,dataset all.txt"),.saved("dataset all.txt"))
        XCTAssertNil(CollectionReply.parse("DATASET:SAVED,"))
        XCTAssertNil(CollectionReply.parse("DOWNLOAD_DATA:DATASET:SAVED,wrong.txt"))
    }
    func testFirmwareTXTWithEightColumnsAndSemicolons() throws {
        let url = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".txt")
        defer { try? FileManager.default.removeItem(at:url) }
        let contents = "#LABEL,0,Walking,1\n1000,1,2,3,4,5,6,Walking;\n1010,2,3,4,5,6,7,Running;\n1020,3,4,5,6,7,8;\n"
        try Data(contents.utf8).write(to:url)
        let result = try TXTReader.read(url,hz:100)
        XCTAssertEqual(result.samples.count,3)
        XCTAssertEqual(result.samples.map { $0.label },["Walking","Running",""])
        XCTAssertEqual(result.samples[2].axes,[3,4,5,6,7,8])
        XCTAssertEqual(result.samples[1].time,0.01,accuracy:0.0001)
    }
    func testRecordingStatisticsAndMalformedMetadata() {
        let stats = RecordingStatistics.parse("RESULT:dataset all (17).txt,200,2000,99.5,2,1,100")
        XCTAssertEqual(stats?.filename,"dataset all (17).txt")
        XCTAssertEqual(stats?.samples,200); XCTAssertEqual(stats?.actualHz,99.5)
        XCTAssertEqual(stats?.missed,2); XCTAssertEqual(stats?.duplicates,1)
        XCTAssertNil(RecordingStatistics.parse("RECORD:file.txt,200,2000,NaN,0,0,100"))
        XCTAssertNil(RecordingStatistics.parse("RECORD:file.txt,-1,2000,100,0,0,100"))
    }
    func testStablePredictionPriorityAndAndroidFallHold() {
        var decoder = RecognitionDecoder()
        XCTAssertEqual(decoder.accept("PREDICT_STABLE:Walking,95",at:1000)?.label,"Walking")
        XCTAssertNil(decoder.accept("PREDICT:Running,90",at:1100))
        XCTAssertEqual(decoder.accept("PREDICT_STABLE:Falling,88",at:1200)?.label,"Falling")
        XCTAssertEqual(decoder.accept("PREDICT_STABLE:Lying,99",at:1400)?.label,"Falling")
        XCTAssertEqual(decoder.accept("PREDICT_STABLE:Lying,99",at:3300)?.label,"Lying")
        XCTAssertEqual(decoder.accept("PREDICT_STABLE:Transition,-1",at:3400)?.label,"Transition")
        XCTAssertNil(decoder.accept("PREDICT_STABLE:Walking,NaN",at:3500))
    }
    func testOldHistoryAndCustomActionDecodeWithoutNewFields() throws {
        let date = Date()
        let original = SavedSession(id:UUID(),kind:"merged",started:date,ended:date,sampleCount:10,sampleRate:100,localFile:"old.txt",remoteFile:"dataset all (1).txt",occurrences:[],endReason:"manual")
        var json = try XCTUnwrap(JSONSerialization.jsonObject(with:JSONEncoder().encode(original)) as? [String:Any])
        for key in ["sdConfirmed","sdFile","deviceSamples","actualRate","missedSamples","duplicateSamples"] { json.removeValue(forKey:key) }
        let decoded = try JSONDecoder().decode(SavedSession.self,from:JSONSerialization.data(withJSONObject:json))
        XCTAssertEqual(decoded.id,original.id); XCTAssertEqual(decoded.localFile,"old.txt"); XCTAssertNil(decoded.sdFile)
        let action = try JSONDecoder().decode(ActivityDefinition.self,from:Data("{\"code\":\"Cycling\",\"vi\":\"Đạp xe\",\"en\":\"Cycling\",\"sprite\":\"recognition\"}".utf8))
        XCTAssertNil(action.gifFile)
    }
    func testTrainingMetricsUnknownValuesAndFractionAccuracy() {
        let metrics = TrainingMetrics.read(Data("{\"test_accuracy_percent\":-1,\"per_class_recall_percent\":{\"Walking\":-1,\"Running\":90}}".utf8))
        XCTAssertNil(metrics.accuracy); XCTAssertNil(metrics.recall["Walking"]); XCTAssertEqual(metrics.recall["Running"],90)
        XCTAssertEqual(TrainingMetrics.read(Data("{\"test_accuracy\":0.95}".utf8)).accuracy,95)
    }

}
