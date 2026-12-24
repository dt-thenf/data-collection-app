import SwiftUI
import UIKit
import ImageIO

/// Shared visual language used by every screen, including sheets and iPad detail views.
enum AppTheme {
    static let accent = Color(uiColor: UIColor { traits in
        traits.userInterfaceStyle == .dark ? UIColor(red: 0.26, green: 0.84, blue: 0.76, alpha: 1) : UIColor(red: 0.02, green: 0.40, blue: 0.38, alpha: 1)
    })
    static let canvas = Color(uiColor: .systemGroupedBackground)
    static let surface = Color(uiColor: .secondarySystemGroupedBackground)
    static let inset = Color(uiColor: .tertiarySystemGroupedBackground)
    static let border = Color.primary.opacity(0.07)
    static let pageWidth: CGFloat = 820
    static let dashboardWidth: CGFloat = 1120
}
struct GlassCard<Content: View>: View {
    @Environment(\.colorScheme) private var scheme
    let content: Content
    init(@ViewBuilder content: () -> Content) { self.content = content() }
    var body: some View {
        content.padding(18).frame(maxWidth: .infinity, alignment: .leading)
            .background(AppTheme.surface, in: RoundedRectangle(cornerRadius: 24, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 24, style: .continuous).stroke(AppTheme.border, lineWidth: 1))
            .shadow(color: .black.opacity(scheme == .dark ? 0.10 : 0.025), radius: 12, x: 0, y: 5)
    }
}
struct AdaptivePage<Content: View>: View {
    @Environment(\.horizontalSizeClass) private var sizeClass
    let content: Content
    let maxWidth: CGFloat
    init(maxWidth: CGFloat = AppTheme.pageWidth, @ViewBuilder content: () -> Content) {
        self.maxWidth = maxWidth
        self.content = content()
    }
    var body: some View {
        ScrollView {
            content.frame(maxWidth: maxWidth)
                .padding(.horizontal, sizeClass == .regular ? 28 : 16).padding(.vertical, 20)
                .frame(maxWidth: .infinity)
        }.background {
            LinearGradient(colors: [AppTheme.accent.opacity(0.045), AppTheme.canvas, AppTheme.canvas], startPoint: .topLeading, endPoint: .bottomTrailing).ignoresSafeArea()
        }
    }
}
struct AppLogo: View {
    var size: CGFloat = 40
    var body: some View {
        Image("AppLogo").resizable().scaledToFit().frame(width: size, height: size)
            .accessibilityLabel("ActivityHuman")
    }
}
struct BrandHeader: View {
    let subtitle: String
    var body: some View {
        HStack(spacing: 12) {
            AppLogo(size: 44).accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 3) {
                Text("ActivityHuman").font(.title3.weight(.bold))
                if !subtitle.isEmpty { Text(subtitle).font(.caption).foregroundStyle(.secondary) }
            }
            Spacer(minLength: 0)
        }.frame(maxWidth: .infinity, alignment: .leading).accessibilityElement(children: .combine)
    }
}
struct PageIntro: View {
    let eyebrow: String
    let title: String
    let subtitle: String
    var body: some View {
        VStack(alignment: .leading, spacing: 7) {
            if !eyebrow.isEmpty { Text(eyebrow).font(.caption2.weight(.semibold)).tracking(1.2).foregroundStyle(AppTheme.accent) }
            Text(title).font(.title2.weight(.bold)).foregroundStyle(.primary)
            if !subtitle.isEmpty { Text(subtitle).font(.subheadline).foregroundStyle(.secondary).fixedSize(horizontal: false, vertical: true) }
        }.frame(maxWidth: .infinity, alignment: .leading).padding(.vertical, 2)
    }
}
struct CardHeading: View {
    let title: String
    let icon: String
    var detail = ""
    var body: some View {
        HStack(spacing: 10) {
            Image(systemName: icon).font(.subheadline.weight(.semibold)).foregroundStyle(AppTheme.accent)
                .frame(width: 34, height: 34).background(AppTheme.accent.opacity(0.09), in: RoundedRectangle(cornerRadius: 11))
            Text(title).font(.headline)
            Spacer(minLength: 4)
            if !detail.isEmpty { Text(detail).font(.caption.monospacedDigit()).foregroundStyle(.secondary) }
        }.accessibilityElement(children: .combine)
    }
}
struct StatusBadge: View {
    let text: String
    var active = false
    var warning = false
    private var color: Color { active ? AppTheme.accent : warning ? .red : .secondary }
    var body: some View {
        HStack(spacing: 6) {
            Circle().fill(color).frame(width: 6, height: 6)
            Text(text).font(.caption.weight(.semibold)).lineLimit(2)
        }.foregroundStyle(color)
            .padding(.horizontal, 10).padding(.vertical, 7)
            .background(color.opacity(0.09), in: Capsule())
            .accessibilityElement(children: .combine)
    }
}
struct MetricCell: View {
    let title: String
    let value: String
    let icon: String
    var body: some View {
        VStack(alignment: .leading, spacing: 9) {
            Label(title, systemImage: icon).font(.caption).foregroundStyle(.secondary)
            Text(value).font(.title3.weight(.semibold).monospacedDigit()).foregroundStyle(.primary)
                .lineLimit(1).minimumScaleFactor(0.65)
        }.frame(maxWidth: .infinity, minHeight: 64, alignment: .leading).padding(14)
            .background(AppTheme.inset, in: RoundedRectangle(cornerRadius: 16))
            .accessibilityElement(children: .combine)
    }
}
struct AppButtonStyle: ButtonStyle {
    enum Kind { case primary, secondary, danger }
    var kind: Kind = .primary
    @Environment(\.isEnabled) private var enabled
    private var foreground: Color { kind == .primary ? Color(uiColor: .systemBackground) : kind == .danger ? .red : AppTheme.accent }
    private var background: Color { kind == .primary ? AppTheme.accent : kind == .danger ? Color.red.opacity(0.08) : AppTheme.accent.opacity(0.09) }
    func makeBody(configuration: Configuration) -> some View {
        configuration.label.font(.subheadline.weight(.semibold)).multilineTextAlignment(.center)
            .frame(maxWidth: .infinity, minHeight: 48).padding(.horizontal, 12)
            .foregroundStyle(foreground).background(background, in: RoundedRectangle(cornerRadius: 15, style: .continuous))
            .opacity(enabled ? (configuration.isPressed ? 0.75 : 1) : 0.38)
    }
}
struct EmptyPanel: View {
    let icon: String
    let title: String
    let message: String
    var body: some View {
        VStack(spacing: 10) {
            Image(systemName: icon).font(.system(size: 28, weight: .light)).foregroundStyle(AppTheme.accent)
                .frame(width: 64, height: 64).background(AppTheme.accent.opacity(0.08), in: RoundedRectangle(cornerRadius: 20))
            Text(title).font(.headline)
            Text(message).font(.subheadline).foregroundStyle(.secondary).multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
        }.frame(maxWidth: .infinity).padding(.vertical, 22)
    }
}
struct InfoBanner: View {
    let text: String
    var icon = "info.circle"
    var body: some View {
        HStack(alignment: .top, spacing: 9) {
            Image(systemName: icon).foregroundStyle(AppTheme.accent)
            Text(text).foregroundStyle(.secondary).fixedSize(horizontal: false, vertical: true)
        }.font(.caption).frame(maxWidth: .infinity, alignment: .leading)
            .padding(13).background(AppTheme.accent.opacity(0.05), in: RoundedRectangle(cornerRadius: 13))
    }
}
struct PlotPanel: View {
    let title: String
    let samples: [IMUSample]
    let axes: [Int]
    var live = false
    var english = false
    var height: CGFloat = 210
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text(title).font(.subheadline.weight(.semibold))
                Spacer()
                HStack(spacing: 10) {
                    ForEach(0..<3) { index in
                        HStack(spacing: 4) {
                            Circle().fill([Color.red, .green, .blue][index]).frame(width: 5, height: 5)
                            Text(["X", "Y", "Z"][index]).font(.caption2.weight(.medium))
                        }
                    }
                }.foregroundStyle(.secondary)
            }
            SignalPlot(samples: samples, axes: axes, live: live, english: english).frame(height: height)
        }.padding(12).background(AppTheme.inset, in: RoundedRectangle(cornerRadius: 17))
    }
}
struct SettingsActionLabel: View {
    let title: String
    let subtitle: String
    let icon: String
    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: icon).font(.body).foregroundStyle(AppTheme.accent).frame(width: 30)
            VStack(alignment: .leading, spacing: 4) {
                Text(title).font(.subheadline.weight(.semibold)).foregroundStyle(.primary)
                Text(subtitle).font(.caption).foregroundStyle(.secondary)
            }
            Spacer(minLength: 4)
            Image(systemName: "chevron.right").font(.caption.weight(.semibold)).foregroundStyle(.tertiary)
        }.frame(minHeight: 48).contentShape(Rectangle())
    }
}
struct SetupHeading: View {
    let number: String
    let title: String
    var body: some View {
        HStack(spacing: 9) {
            Text(number).font(.caption2.weight(.bold).monospacedDigit()).foregroundStyle(AppTheme.accent)
                .frame(width: 25, height: 25).background(AppTheme.accent.opacity(0.10), in: RoundedRectangle(cornerRadius: 8))
            Text(title).font(.subheadline.weight(.semibold))
        }.accessibilityElement(children: .combine)
    }
}
struct CollectionModeOption: View {
    let title: String
    let subtitle: String
    let icon: String
    let selected: Bool
    var body: some View {
        VStack(alignment: .leading, spacing: 9) {
            HStack {
                Image(systemName: icon).font(.title3).foregroundStyle(AppTheme.accent)
                Spacer(minLength: 4)
                Image(systemName: selected ? "checkmark.circle.fill" : "circle").font(.caption).foregroundStyle(selected ? AppTheme.accent : Color.secondary)
            }
            Text(title).font(.subheadline.weight(.semibold)).foregroundStyle(.primary)
            Text(subtitle).font(.caption).foregroundStyle(.secondary).fixedSize(horizontal: false, vertical: true)
        }.frame(maxWidth: .infinity, minHeight: 90, alignment: .topLeading).padding(13)
            .background(selected ? AppTheme.accent.opacity(0.09) : AppTheme.inset, in: RoundedRectangle(cornerRadius: 16))
            .overlay(RoundedRectangle(cornerRadius: 16).stroke(selected ? AppTheme.accent.opacity(0.6) : AppTheme.border, lineWidth: 1))
            .accessibilityElement(children: .combine).accessibilityAddTraits(selected ? [.isSelected] : [])
    }
}
struct ConnectionPrompt: View {
    let english: Bool
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Image(systemName: "sensor.tag.radiowaves.forward").font(.title3).foregroundStyle(AppTheme.accent)
                    .frame(width: 42, height: 42).background(AppTheme.accent.opacity(0.10), in: RoundedRectangle(cornerRadius: 13))
                VStack(alignment: .leading, spacing: 4) {
                    Text(english ? "Connect your sensor" : "Kết nối cảm biến").font(.subheadline.weight(.semibold)).foregroundStyle(.primary)
                    Text(english ? "Open Bluetooth settings to get started" : "Mở cài đặt Bluetooth để bắt đầu").font(.caption).foregroundStyle(.secondary)
                }
                Spacer(minLength: 0)
                Image(systemName: "chevron.right").font(.caption.weight(.semibold)).foregroundStyle(AppTheme.accent)
            }.padding(14).background(AppTheme.surface, in: RoundedRectangle(cornerRadius: 19))
                .overlay(RoundedRectangle(cornerRadius: 19).stroke(AppTheme.accent.opacity(0.2), lineWidth: 1))
        }.buttonStyle(.plain)
    }
}

struct DurationEditor: View {
    @Binding var seconds: Int
    let english: Bool
    @Environment(\.dynamicTypeSize) private var typeSize
    private var minutes: Binding<Int> {
        Binding(get: { seconds / 60 }, set: { seconds = $0 * 60 + seconds % 60 })
    }
    private var remainder: Binding<Int> {
        Binding(get: { seconds % 60 }, set: { seconds = (seconds / 60) * 60 + $0 })
    }
    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(english ? "Recording duration" : "Thời gian thu").font(.subheadline.weight(.medium))
            LazyVGrid(columns: typeSize.isAccessibilitySize ? [GridItem(.flexible())] : [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                DurationUnitControl(title: english ? "Minutes" : "Phút", value: minutes, range: 0...99)
                DurationUnitControl(title: english ? "Seconds" : "Giây", value: remainder, range: 0...59)
            }
            Text(seconds > 0 ? (english ? "Auto-stop after " : "Tự dừng sau ") + String(format: "%02d:%02d", seconds / 60, seconds % 60) : (english ? "Choose at least 1 second." : "Chọn thời gian từ 1 giây trở lên."))
                .font(.caption.monospacedDigit()).foregroundStyle(seconds > 0 ? Color.secondary : Color.red)
        }
    }
}
private struct DurationUnitControl: View {
    let title: String
    @Binding var value: Int
    let range: ClosedRange<Int>
    var body: some View {
        VStack(spacing: 9) {
            Text(title).font(.caption).foregroundStyle(.secondary)
            Text(String(format: "%02d", value)).font(.title2.weight(.semibold).monospacedDigit())
            Stepper(title, value: $value, in: range).labelsHidden()
                .accessibilityLabel(title).accessibilityValue("\(value)")
        }.frame(maxWidth: .infinity).padding(12).background(AppTheme.inset, in: RoundedRectangle(cornerRadius: 15))
    }
}
struct RecognitionTimeline: View {
    let items: [ActionOccurrence]
    let english: Bool
    let definition: (String) -> ActivityDefinition
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.dynamicTypeSize) private var typeSize
    @State private var position = 0
    @State private var direction = 1
    @State private var resumeAt = Date().addingTimeInterval(2)
    private var tileWidth: CGFloat { typeSize.isAccessibilitySize ? 116 : english ? 82 : 74 }
    var body: some View {
        ScrollViewReader { proxy in
            ScrollView(.horizontal, showsIndicators: true) {
                HStack(alignment: .top, spacing: 0) {
                    ForEach(Array(items.enumerated()), id: \.element.id) { index, action in
                        TimelineItem(action: action, activity: definition(action.label), english: english, newest: index == 0, width: tileWidth)
                            .id(action.id)
                    }
                }.padding(.bottom, 5)
            }
            .simultaneousGesture(DragGesture().onChanged { _ in resumeAt = Date().addingTimeInterval(4) }.onEnded { _ in resumeAt = Date().addingTimeInterval(4) })
            .onChange(of: items.first?.id) { _ in
                position = 0; direction = 1; resumeAt = Date().addingTimeInterval(4)
            }
            .onReceive(Timer.publish(every: 4, on: .main, in: .common).autoconnect()) { _ in
                guard !reduceMotion, Date() >= resumeAt, items.count > 1 else { return }
                position = min(position, items.count - 1)
                let candidate = position + direction
                if candidate >= items.count || candidate < 0 { direction *= -1 }
                position = max(0, min(items.count - 1, position + direction))
                withAnimation(.linear(duration: 3.5)) { proxy.scrollTo(items[position].id, anchor: .leading) }
            }
        }.accessibilityLabel(english ? "Recent activity timeline" : "Thanh trạng thái gần đây")
    }
}
private struct TimelineItem: View {
    let action: ActionOccurrence
    let activity: ActivityDefinition
    let english: Bool
    let newest: Bool
    let width: CGFloat
    private static let clockFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.dateFormat = "HH:mm:ss"
        return formatter
    }()
    private var clock: String { Self.clockFormatter.string(from: action.started) }
    var body: some View {
        VStack(spacing: 3) {
            ZStack {
                HStack(spacing: 0) {
                    Rectangle().fill(newest ? Color.clear : AppTheme.border)
                    Rectangle().fill(AppTheme.border)
                }.frame(height: 1)
                PersonAnimation(activity: activity).frame(width: 26, height: 26).clipped().padding(4)
                    .background(AppTheme.surface, in: Circle())
                    .overlay(Circle().stroke(newest ? AppTheme.accent : AppTheme.border, lineWidth: newest ? 1.5 : 1))
                    .accessibilityHidden(true)
            }.frame(height: 36)
            Text(activity.title(english)).font(.caption2.weight(.medium)).foregroundStyle(newest ? AppTheme.accent : Color.primary)
                .multilineTextAlignment(.center).fixedSize(horizontal: false, vertical: true)
            Text(clock).font(.caption2.monospacedDigit()).foregroundStyle(.secondary)
        }.frame(width: width, alignment: .top).accessibilityElement(children: .combine)
    }
}

struct AppListAppearance: ViewModifier {
    func body(content: Content) -> some View {
        content.listStyle(.insetGrouped).scrollContentBackground(.hidden).background(AppTheme.canvas).tint(AppTheme.accent)
    }
}

private final class AnimatedPersonView: UIImageView {
    override func didMoveToWindow() { super.didMoveToWindow(); if window == nil { stopAnimating() } else if !UIAccessibility.isReduceMotionEnabled { startAnimating() } }
}
private final class GIFFrames {
    let images: [UIImage]; let duration: Double
    init(_ images: [UIImage],duration: Double) { self.images = images; self.duration = duration }
}
private enum CustomGIFLoader {
    static let queue = DispatchQueue(label:"com.ssalab.logger.gif",qos:.userInitiated)
    static let cache: NSCache<NSString,GIFFrames> = {
        let cache = NSCache<NSString,GIFFrames>(); cache.totalCostLimit = 40 * 1024 * 1024; return cache
    }()
    static func load(_ filename: String) -> GIFFrames? {
        if let frames = cache.object(forKey:filename as NSString) { return frames }
        let url = FileManager.default.urls(for:.documentDirectory,in:.userDomainMask)[0].appendingPathComponent("ActivityHuman").appendingPathComponent(URL(fileURLWithPath:filename).lastPathComponent)
        guard let source = CGImageSourceCreateWithURL(url as CFURL,nil) else { return nil }
        let count = CGImageSourceGetCount(source)
        // Sample long GIFs across their full duration; keep decoded memory bounded.
        let stride = max(1,Int(ceil(Double(count)/80)))
        var images: [UIImage] = []; var duration = 0.0; var cost = 0
        for i in 0..<count {
            let properties = CGImageSourceCopyPropertiesAtIndex(source,i,nil) as? [String:Any]
            let gif = properties?[kCGImagePropertyGIFDictionary as String] as? [String:Any]
            let delay = gif?[kCGImagePropertyGIFUnclampedDelayTime as String] as? Double ?? gif?[kCGImagePropertyGIFDelayTime as String] as? Double ?? 0.1
            duration += delay.isFinite ? max(0.02,delay) : 0.1
            if i % stride != 0 { continue }
            let options: [CFString:Any] = [kCGImageSourceCreateThumbnailFromImageAlways:true,kCGImageSourceThumbnailMaxPixelSize:256,kCGImageSourceShouldCacheImmediately:true]
            if let image = CGImageSourceCreateThumbnailAtIndex(source,i,options as CFDictionary) {
                images.append(UIImage(cgImage:image)); cost += image.bytesPerRow * image.height
            }
        }
        guard !images.isEmpty else { return nil }
        let frames = GIFFrames(images,duration:duration); cache.setObject(frames,forKey:filename as NSString,cost:cost); return frames
    }
}
struct PersonAnimation: UIViewRepresentable {
    let activity: ActivityDefinition
    private static let cache = NSCache<NSString, NSArray>()
    func makeUIView(context: Context) -> UIImageView {
        let view = AnimatedPersonView(); view.contentMode = .scaleAspectFit
        view.setContentHuggingPriority(.defaultLow, for: .horizontal); view.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        view.setContentHuggingPriority(.defaultLow, for: .vertical)
        view.setContentCompressionResistancePriority(.defaultLow, for: .vertical)
        view.clipsToBounds = true
        return view
    }
    func updateUIView(_ view: UIImageView, context: Context) {
        let key = activity.gifFile ?? activity.sprite
        guard view.accessibilityIdentifier != key else { return }
        view.accessibilityIdentifier = key; view.stopAnimating(); view.animationImages = nil; view.image = nil
        context.coordinator.key = key
        if let filename = activity.gifFile {
            let coordinator = context.coordinator
            CustomGIFLoader.queue.async { [weak view,weak coordinator] in
                let frames = CustomGIFLoader.load(filename)
                DispatchQueue.main.async {
                    guard let view = view, let coordinator = coordinator, coordinator.key == key, let frames = frames else { return }
                    view.animationImages = frames.images; view.image = frames.images.first; view.animationDuration = frames.duration
                    view.animationRepeatCount = 0
                    if view.window != nil && !UIAccessibility.isReduceMotionEnabled { view.startAnimating() }
                }
            }
            return
        }
        let frames: [UIImage]
        if let cached = Self.cache.object(forKey: activity.sprite as NSString) as? [UIImage] { frames = cached }
        else if let sheet = UIImage(named: "ic_action_" + activity.sprite)?.cgImage {
            let width = sheet.width / 4, height = sheet.height / 2
            frames = (0..<8).compactMap { index in
                sheet.cropping(to: CGRect(x: CGFloat((index % 4) * width), y: CGFloat((index / 4) * height), width: CGFloat(width), height: CGFloat(height))).map { UIImage(cgImage: $0) }
            }
            Self.cache.countLimit = 16; Self.cache.setObject(frames as NSArray, forKey: activity.sprite as NSString)
        } else { frames = [] }
        var animated = frames
        if activity.code == "Falling", let last = frames.last { animated += Array(repeating: last, count: 5) }
        view.animationImages = animated; view.image = frames.first
        let interval: Double = activity.code == "Running" ? 0.085 : activity.code == "Walking" || activity.code == "Jumping" ? 0.11 : ["Standing", "Lying", "Waiting"].contains(activity.code) ? 0.18 : 0.14
        view.animationDuration = Double(animated.count) * interval; view.animationRepeatCount = 0
        if view.window != nil && !UIAccessibility.isReduceMotionEnabled { view.startAnimating() }
    }
    class Coordinator { var key: String? }
    func makeCoordinator() -> Coordinator { Coordinator() }
    static func dismantleUIView(_ view: UIImageView, coordinator: Coordinator) { coordinator.key = nil; view.stopAnimating(); view.animationImages = nil; view.image = nil }
}

/// A UIKit gesture surface makes the surrounding page wait while chart gestures are active.
struct SignalPlot: UIViewRepresentable {
    let samples: [IMUSample]
    var axes: [Int] = [0, 1, 2]
    var live = false
    var english = false
    func makeUIView(context: Context) -> PlotView { PlotView() }
    func updateUIView(_ view: PlotView, context: Context) {
        view.samples = samples; view.axes = axes; view.live = live; view.english = english; view.setNeedsDisplay()
    }
}
final class PlotView: UIView, UIGestureRecognizerDelegate {
    var samples: [IMUSample] = []
    var axes: [Int] = [0, 1, 2]
    var live = false
    var english = false
    private var zoom = 1.0
    private var offset = 0.0
    private var initialZoom = 1.0
    private var initialOffset = 0.0
    private lazy var pan = UIPanGestureRecognizer(target: self, action: #selector(panned(_:)))
    private lazy var pinch = UIPinchGestureRecognizer(target: self, action: #selector(pinched(_:)))
    private let colors: [UIColor] = [.systemRed, .systemGreen, .systemBlue, .systemRed, .systemGreen, .systemBlue]
    override init(frame: CGRect) {
        super.init(frame: frame); backgroundColor = .clear; isOpaque = false; isMultipleTouchEnabled = true
        pan.delegate = self; pinch.delegate = self; addGestureRecognizer(pan); addGestureRecognizer(pinch)
        let tap = UITapGestureRecognizer(target: self, action: #selector(reset)); tap.numberOfTapsRequired = 2; addGestureRecognizer(tap)
        accessibilityLabel = "IMU chart"; accessibilityTraits = .allowsDirectInteraction
    }
    required init?(coder: NSCoder) { fatalError("init(coder:) not used") }
    override func didMoveToWindow() {
        super.didMoveToWindow()
        var parent = superview
        while let ancestor = parent {
            if let scroll = ancestor as? UIScrollView { scroll.panGestureRecognizer.require(toFail: pan) }
            parent = ancestor.superview
        }
    }
    func gestureRecognizer(_ gestureRecognizer: UIGestureRecognizer, shouldRecognizeSimultaneouslyWith otherGestureRecognizer: UIGestureRecognizer) -> Bool {
        (gestureRecognizer == pan && otherGestureRecognizer == pinch) || (gestureRecognizer == pinch && otherGestureRecognizer == pan)
    }
    @objc private func reset() { zoom = 1; offset = 0; setNeedsDisplay() }
    @objc private func panned(_ gesture: UIPanGestureRecognizer) {
        if gesture.state == .began { initialOffset = offset }
        let width = max(1, bounds.width - 55)
        offset = min(max(0, initialOffset - Double(gesture.translation(in: self).x / width) / zoom), 1 - 1 / zoom)
        setNeedsDisplay()
    }
    @objc private func pinched(_ gesture: UIPinchGestureRecognizer) {
        if gesture.state == .began { initialZoom = zoom }
        zoom = min(20, max(1, initialZoom * Double(gesture.scale))); offset = min(offset, 1 - 1 / zoom); setNeedsDisplay()
    }
    override func draw(_ rect: CGRect) {
        guard let context = UIGraphicsGetCurrentContext() else { return }
        let plot = CGRect(x: 46, y: 14, width: max(1, bounds.width - 58), height: max(1, bounds.height - 48))
        let attrs: [NSAttributedString.Key: Any] = [.font: UIFont.monospacedDigitSystemFont(ofSize: 10, weight: .regular), .foregroundColor: UIColor.secondaryLabel]
        guard samples.count > 1, let first = samples.first, let last = samples.last else {
            (english ? "Waiting for sensor data" : "Chờ dữ liệu cảm biến").draw(at: CGPoint(x: 18, y: bounds.midY), withAttributes: attrs); return
        }
        let fullStart = live ? max(first.time, last.time - 10) : first.time
        let fullDuration = max(0.01, last.time - fullStart)
        let start = fullStart + offset * fullDuration; let duration = fullDuration / zoom
        let visible = samples.filter { $0.time >= start && $0.time <= start + duration }
        let values = visible.flatMap { point in axes.filter { $0 < point.axes.count }.map { point.axes[$0] } }
        let minimum = min(values.min() ?? -1, 0), maximum = max(values.max() ?? 1, 0)
        let span = max(0.02, maximum - minimum); let low = minimum - span * 0.08; let high = maximum + span * 0.08
        context.setStrokeColor(UIColor.separator.withAlphaComponent(0.4).cgColor); context.setLineWidth(0.5)
        for line in 0...4 {
            let y = plot.minY + CGFloat(line) * plot.height / 4
            context.move(to: CGPoint(x: plot.minX, y: y)); context.addLine(to: CGPoint(x: plot.maxX, y: y)); context.strokePath()
            String(format: "%.2f", high - Double(line) * (high - low) / 4).draw(at: CGPoint(x: 0, y: y - 5), withAttributes: attrs)
        }
        context.saveGState(); context.clip(to: plot)
        for axis in axes where (0..<6).contains(axis) {
            context.setStrokeColor(colors[axis].cgColor); context.setLineWidth(1.25)
            var begun = false
            for sample in visible where sample.axes.count == 6 {
                let point = CGPoint(x: plot.minX + CGFloat((sample.time - start) / duration) * plot.width,
                                    y: plot.maxY - CGFloat((sample.axes[axis] - low) / (high - low)) * plot.height)
                if begun { context.addLine(to: point) } else { context.move(to: point); begun = true }
            }
            context.strokePath()
        }
        context.restoreGState()
        String(format: "%.1f s", start).draw(at: CGPoint(x: plot.minX, y: plot.maxY + 8), withAttributes: attrs)
        String(format: "%.1f s", start + duration).draw(at: CGPoint(x: max(plot.minX, plot.maxX - 50), y: plot.maxY + 8), withAttributes: attrs)
    }
}

struct ConfidencePlot: View {
    let points: [ConfidencePoint]
    var body: some View {
        Canvas { context, size in
            guard let last = points.last else { return }
            let start = max(0, last.time - 30); var path = Path()
            for (index, point) in points.enumerated() {
                let position = CGPoint(x: CGFloat((point.time - start) / 30) * size.width, y: size.height * CGFloat(1 - point.value / 100))
                if index == 0 { path.move(to: position) } else { path.addLine(to: position) }
            }
            context.stroke(path, with: .color(AppTheme.accent), lineWidth: 2)
        }.frame(height: 120).overlay(alignment: .topLeading) { Text("100%").font(.caption2).foregroundStyle(.secondary) }
    }
}

func durationText(_ seconds: Double) -> String {
    let value = max(0, Int(seconds)); return String(format: "%02d:%02d:%02d", value / 3600, value / 60 % 60, value % 60)
}
