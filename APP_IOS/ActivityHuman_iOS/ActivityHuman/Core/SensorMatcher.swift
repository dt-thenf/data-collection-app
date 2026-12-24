import Foundation

/// Comparison against a reference captured in the same session. Not a learned classifier or accuracy measure.
struct SensorMatcher {
    struct Result: Equatable {
        enum Stage { case waiting, sampling, reference, compared }
        var stage = Stage.waiting
        var label = ""
        var score: Int? = nil
        var green: Bool { (score ?? 0) >= 80 }
    }
    private var references: [String: [Double]] = [:]
    private var sums = Array(repeating: 0.0, count: 6)
    private var squares = Array(repeating: 0.0, count: 6)
    private var count = 0
    private var since: Double = -1
    private var last: Double = -1
    private var label = ""
    private var result = Result()
    mutating func reset() { self = SensorMatcher() }
    private mutating func clear() { sums = Array(repeating: 0, count: 6); squares = Array(repeating: 0, count: 6); count = 0 }
    mutating func accept(_ sample: IMUSample, prediction: RecognitionValue, predictionAt: Double, now: Double) -> Result {
        guard prediction.label != "Transition", prediction.label != "Waiting", (prediction.confidence ?? -1) >= 80,
              now >= predictionAt, now - predictionAt <= 1.5 else {
            clear(); since = -1; label = ""; result = Result(); return result
        }
        if label != prediction.label || since < 0 || (last >= 0 && now - last > 0.5) {
            label = prediction.label; since = now; clear(); result = Result(stage: .sampling, label: label)
        }
        last = now
        for axis in 0..<6 { sums[axis] += sample.axes[axis]; squares[axis] += sample.axes[axis] * sample.axes[axis] }; count += 1
        guard now - since >= 1, count >= 20 else { return result }
        var features = Array(repeating: 0.0, count: 12)
        for axis in 0..<6 { features[axis] = sums[axis] / Double(count); features[axis + 6] = sqrt(max(0, squares[axis] / Double(count) - features[axis] * features[axis])) }
        if let reference = references[label] {
            var error = 0.0
            for axis in 0..<12 {
                let group = axis % 6 < 3 ? 0 : 3
                var scale = 0.0
                for index in group..<(group + 3) { scale += reference[index] * reference[index] + reference[index + 6] * reference[index + 6] }
                let floor = max(0.0001, sqrt(scale) * 0.15)
                error += min(1, abs(features[axis] - reference[axis]) / max(floor, abs(reference[axis])))
            }
            result = Result(stage: .compared, label: label, score: Int((100 * (1 - error / 12)).rounded()))
        } else { references[label] = features; result = Result(stage: .reference, label: label) }
        clear(); since = now; return result
    }
}
