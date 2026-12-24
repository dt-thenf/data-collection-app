import SwiftUI
import UniformTypeIdentifiers
import CoreBluetooth

struct RootView: View {
    @EnvironmentObject var model: AppModel
    @Environment(\.horizontalSizeClass) private var sizeClass
    @State private var selected = Page.overview
    enum Page: String, CaseIterable, Identifiable {
        case overview, collection, data, history, settings
        var id: String { rawValue }
        var icon: String { switch self { case .overview: return "figure.walk"; case .collection: return "record.circle"; case .data: return "waveform.path.ecg"; case .history: return "clock"; case .settings: return "gearshape" } }
        func title(_ english: Bool) -> String {
            switch self {
            case .overview: return english ? "Overview" : "Tổng quan"
            case .collection: return english ? "Collection" : "Thu dữ liệu"
            case .data: return english ? "Data" : "Dữ liệu"
            case .history: return english ? "History" : "Lịch sử"
            case .settings: return english ? "Settings" : "Cài đặt"
            }
        }
    }
    var body: some View {
        Group {
            if sizeClass == .regular {
                NavigationSplitView {
                    List(selection: Binding<Page?>(get: { selected }, set: { if let page = $0 { selected = page } })) {
                        Section {
                            ForEach(Page.allCases) { page in
                                Label(page.title(model.english), systemImage: page.icon).padding(.vertical, 6).tag(page)
                            }
                        } header: {
                            VStack(alignment: .leading, spacing: 7) {
                                BrandHeader(subtitle: model.t("Theo dõi chuyển động", "Movement tracking"))
                            }.padding(.bottom, 12)
                        }
                    }.listStyle(.sidebar).navigationTitle("ActivityHuman")
                        .safeAreaInset(edge: .bottom) {
                            VStack(alignment: .leading, spacing: 8) {
                                StatusBadge(text: connectionText, active: model.ble.ready)
                                Text("Design by PD").font(.caption2).foregroundStyle(.secondary)
                            }.frame(maxWidth: .infinity, alignment: .leading).padding(20)
                        }
                } detail: { NavigationStack { pageContent(selected) } }
            } else {
                TabView(selection: $selected) {
                    ForEach(Page.allCases) { page in
                        NavigationStack { pageContent(page) }
                            .tabItem { Label(page.title(model.english), systemImage: page.icon) }.tag(page)
                    }
                }
            }
        }.tint(AppTheme.accent)
        .preferredColorScheme(model.appearance == "dark" ? .dark : model.appearance == "light" ? .light : nil)
        .alert(model.t("Thông báo", "Notice"), isPresented: Binding(get: { (model.notice != nil || model.error != nil) && !model.chartChoice && !model.fallAlert }, set: { if !$0 { model.notice = nil; model.error = nil } })) {
            Button("OK") { model.notice = nil; model.error = nil }
        } message: { Text(model.languageText(model.error ?? model.notice ?? "")) }
        .alert(model.t("Có vẽ biểu đồ không?", "Draw a chart?"),isPresented:$model.chartChoice) {
            Button(model.t("Vẽ biểu đồ", "Draw chart")) { model.answerChart(true) }
            Button(model.t("Không vẽ", "Skip chart"),role:.cancel) { model.answerChart(false) }
        } message: { Text(model.t("Vẽ biểu đồ sẽ tải file đầy đủ từ SD. Không vẽ vẫn giữ phiên và bản dữ liệu BLE trong lịch sử.", "Drawing downloads the full SD file. Skipping keeps the session and BLE snapshot in history.")) }
        .alert(model.t("Phát hiện ngã", "Fall detected"),isPresented:$model.fallAlert) {
            Button(model.t("Đã kiểm tra", "Acknowledged")) { model.acknowledgeFall() }
        } message: { Text(model.t("Kiểm tra người đeo thiết bị.", "Check the person wearing the device.")) }
        .onChange(of:model.chartRequest) { _ in if model.chartURL != nil { selected = .data } }
    }
    private var connectionText: String { model.ble.ready ? model.t("Đã kết nối", "Connected") : model.t("Chưa kết nối", "Disconnected") }
    private func pageContent(_ page: Page) -> some View {
        screen(page).navigationTitle(page.title(model.english)).navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .principal) {
                    HStack(spacing: 8) {
                        AppLogo(size: 26).accessibilityHidden(true)
                        Text(page.title(model.english)).font(.headline)
                    }.accessibilityElement(children: .combine)
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button { selected = .settings } label: {
                        Image(systemName: model.ble.ready ? "sensor.tag.radiowaves.forward.fill" : "sensor.tag.radiowaves.forward")
                            .foregroundStyle(model.ble.ready ? AppTheme.accent : Color.secondary)
                    }.accessibilityLabel(connectionText + " · " + model.t("Mở cài đặt thiết bị", "Open device settings"))
                }
            }
    }
    @ViewBuilder private func screen(_ page: Page) -> some View {
        switch page {
        case .overview: OverviewScreen(openSettings: { selected = .settings })
        case .collection: CollectionScreen(openSettings: { selected = .settings })
        case .data: DataScreen()
        case .history: HistoryScreen()
        case .settings: SettingsScreen()
        }
    }
}

struct OverviewScreen: View {
    var openSettings: () -> Void = {}
    @EnvironmentObject var model: AppModel
    @Environment(\.horizontalSizeClass) private var sizeClass
    @Environment(\.dynamicTypeSize) private var typeSize
    @State private var showConfidence = false
    private var wide: Bool { sizeClass == .regular && !typeSize.isAccessibilitySize }
    private var timelineItems: [ActionOccurrence] {
        var all: [ActionOccurrence] = []
        if model.phase == .recognition { all.append(contentsOf: model.recent) }
        for session in model.store.sessions where session.kind == "recognition" {
            all.append(contentsOf: session.occurrences)
        }
        all.sort { $0.started > $1.started }
        var seen = Set<UUID>()
        var result: [ActionOccurrence] = []
        for item in all where seen.insert(item.id).inserted {
            result.append(item)
            if result.count == 40 { break }
        }
        return result
    }
    var body: some View {
        AdaptivePage(maxWidth: AppTheme.dashboardWidth) {
            VStack(spacing: 16) {
                BrandHeader(subtitle: model.t("Theo dõi hoạt động trực tiếp", "Live activity tracking"))
                HStack(spacing: 10) {
                    StatusBadge(text: model.ble.ready ? model.t("Sẵn sàng", "Ready") : model.t("Chưa sẵn sàng", "Not ready"), active: model.ble.ready, warning: !model.ble.ready)
                    Spacer(minLength: 0)
                    Text(model.ble.deviceName.isEmpty ? model.t("Chưa có thiết bị", "No device") : model.ble.deviceName)
                        .font(.caption).foregroundStyle(.secondary).lineLimit(1)
                }
                if !model.ble.ready { ConnectionPrompt(english: model.english, action: openSettings) }
                if wide {
                    ViewThatFits(in: .horizontal) {
                        HStack(alignment: .top, spacing: 16) { activityCard.frame(minWidth: 340, maxWidth: .infinity); charts.frame(minWidth: 340, maxWidth: .infinity) }
                        VStack(spacing: 18) { activityCard; charts }
                    }
                    if !timelineItems.isEmpty { recentActivities }
                } else {
                    activityCard
                    if !timelineItems.isEmpty { recentActivities }
                    charts
                }
                if model.phase != .idle { InfoBanner(text: model.t("Giữ app mở trong khi theo dõi hoặc thu dữ liệu.", "Keep the app open during tracking or collection."), icon: "iphone") }
            }
        }
    }
    private var activityCard: some View {
        GlassCard {
            VStack(spacing: 18) {
                HStack {
                    Text(model.t("HOẠT ĐỘNG CỦA BẠN", "YOUR ACTIVITY")).font(.caption.weight(.semibold)).tracking(1.3).foregroundStyle(AppTheme.accent)
                    Spacer()
                    StatusBadge(text: model.phase == .recognition ? model.t("Trực tiếp", "Live") : model.phaseTitle, active: model.phase == .recognition)
                }
                PersonAnimation(activity: model.definition(model.recognition.label))
                    .frame(height: wide ? 320 : 285).clipped().padding(.vertical, 4)
                    .frame(maxWidth: .infinity)
                    .background(RadialGradient(colors: [AppTheme.accent.opacity(0.10), AppTheme.accent.opacity(0.01)], center: .center, startRadius: 8, endRadius: 180), in: RoundedRectangle(cornerRadius: 20))
                    .accessibilityHidden(true)
                VStack(spacing: 7) {
                    Text(model.definition(model.recognition.label).title(model.english)).font(.largeTitle.weight(.bold)).multilineTextAlignment(.center)
                    Text(hint).font(.subheadline).foregroundStyle(.secondary).multilineTextAlignment(.center)
                }
                LazyVGrid(columns: typeSize.isAccessibilitySize ? [GridItem(.flexible())] : [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                    MetricCell(title: model.t("Độ tin cậy", "Confidence"), value: model.recognition.confidence.map { String(format: "%.1f%%", $0) } ?? "—", icon: "checkmark.shield")
                    MetricCell(title: model.t("Thời gian", "Elapsed"), value: durationText(model.elapsed), icon: "timer")
                }
                Button {
                    if model.phase == .recognition { model.stop() } else { model.startRecognition() }
                } label: {
                    Label(model.phase == .recognition ? model.t("Dừng và lưu phiên", "Stop and save session") : model.t("Bắt đầu nhận diện", "Start recognition"), systemImage: model.phase == .recognition ? "stop.fill" : "play.fill")
                }.buttonStyle(AppButtonStyle(kind: model.phase == .recognition ? .danger : .primary))
                    .disabled(!model.ble.ready || (model.busy && model.phase != .recognition))
            }
        }
    }
    private var hint: String {
        switch model.recognition.reason {
        case .waiting: return model.t("Kết nối thiết bị để bắt đầu phiên mới.", "Connect your device to start a new session.")
        case .stable: return model.t("Đã xác nhận trạng thái.", "Activity confirmed.")
        case .confirming: return model.t("Đang xác nhận thay đổi hoạt động…", "Confirming activity change…")
        case .uncertain: return model.t("Chưa đủ độ tin cậy.", "Insufficient confidence.")
        case .modelTransition: return model.t("Thiết bị nhận diện chuyển động trung gian.", "Device identified a transition.")
        case .fallHeld: return model.t("Vừa ghi nhận ngã.", "Fall just recorded.")
        }
    }
    private var charts: some View {
        GlassCard {
            VStack(alignment: .leading, spacing: 14) {
                CardHeading(title: model.t("Tín hiệu trực tiếp", "Live signals"), icon: "waveform.path.ecg", detail: String(format: "%.0f Hz", model.actualHz))
                HStack(alignment: .top, spacing: 7) {
                    Image(systemName: model.comparison.green ? "checkmark.circle.fill" : "waveform").foregroundStyle(model.comparison.green ? AppTheme.accent : Color.secondary)
                    Text(comparisonText).foregroundStyle(.secondary).fixedSize(horizontal: false, vertical: true)
                }.font(.caption)
                PlotPanel(title: model.t("Gia tốc", "Accelerometer"), samples: model.points, axes: [0,1,2], live: true, english: model.english)
                PlotPanel(title: model.t("Con quay hồi chuyển", "Gyroscope"), samples: model.points, axes: [3,4,5], live: true, english: model.english)
                DisclosureGroup(isExpanded: $showConfidence) {
                    ConfidencePlot(points: model.confidencePoints).padding(12).background(AppTheme.inset, in: RoundedRectangle(cornerRadius: 16)).padding(.top, 8)
                } label: { Label(model.t("Độ tin cậy theo thời gian", "Confidence over time"), systemImage: "chart.xyaxis.line").font(.subheadline) }
            }
        }
    }
    private var comparisonText: String {
        let title = model.definition(model.comparison.label).title(model.english)
        switch model.comparison.stage {
        case .waiting: return model.t("Chờ nhãn có độ tin cậy ≥80% để so sánh.", "Waiting for confidence ≥80% to compare.")
        case .sampling: return model.t("Đang lấy mẫu · ", "Sampling · ") + title
        case .reference: return model.t("Đã lấy mẫu · chờ đoạn tiếp theo · ", "Reference captured · waiting for next segment · ") + title
        case .compared: return (model.comparison.green ? model.t("Tương đồng", "Match") : model.t("Khác mẫu", "Mismatch")) + " · " + title + " · \(model.comparison.score ?? 0)%"
        }
    }
    private var recentActivities: some View {
        GlassCard {
            RecognitionTimeline(items: timelineItems, english: model.english, definition: { model.definition($0) })
        }
    }
}

struct CollectionScreen: View {
    var openSettings: () -> Void = {}
    @EnvironmentObject var model: AppModel
    @State private var showAdd = false
    @Environment(\.dynamicTypeSize) private var typeSize
    @State private var showCollectionGuide = false
    var body: some View {
        ScrollViewReader { proxy in
        AdaptivePage {
            VStack(spacing: 16) {
                PageIntro(eyebrow: "", title: model.t("Thiết lập phiên thu", "Set up your recording"), subtitle: model.t("Chọn cách thu, hành động và tần số lấy mẫu.", "Choose your recording mode, activity and sampling rate."))
                if !model.ble.ready { ConnectionPrompt(english: model.english, action: openSettings) }
                GlassCard {
                    VStack(spacing: 16) {
                        VStack(alignment: .leading, spacing: 8) {
                            CardHeading(title: model.t("Điều khiển và theo dõi", "Controls and live metrics"), icon: "record.circle")
                            StatusBadge(text: model.phaseTitle, active: [.single, .merged, .switching].contains(model.phase))
                        }.frame(maxWidth: .infinity, alignment: .leading)
                        if typeSize.isAccessibilitySize { VStack(spacing:8) { collectionButtons } }
                        else { HStack(spacing:10) { collectionButtons } }
                        Text(durationText(model.elapsed)).font(.system(.largeTitle, design: .rounded).weight(.semibold).monospacedDigit()).padding(.vertical, 4)
                        LazyVGrid(columns: typeSize.isAccessibilitySize ? [GridItem(.flexible())] : [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                            MetricCell(title: model.t("Mẫu BLE", "BLE samples"), value: "\(model.sampleCount)", icon: "waveform")
                            MetricCell(title: model.t("Tần số thực", "Actual rate"), value: String(format: "%.1f Hz", model.actualHz), icon: "speedometer")
                        }
                        HStack {
                            Text(model.t("Mẫu SD: ","SD samples: ") + "\(model.deviceSamples)")
                            Spacer()
                            Text(model.t("Mất / trùng: ","Missed / duplicates: ") + "\(model.missedSamples) / \(model.duplicateSamples)")
                        }.font(.caption).foregroundStyle(.secondary)
                        if !model.remoteFilename.isEmpty { Label(model.remoteFilename, systemImage: "doc.text").font(.caption).foregroundStyle(.secondary).textSelection(.enabled) }
                        HStack(spacing: 8) {
                            PersonAnimation(activity: model.definition([.single, .merged, .switching, .stopping].contains(model.phase) ? model.recognition.label : model.selectedAction)).frame(width: 28, height: 28).clipped().accessibilityHidden(true)
                            Text(model.definition([.single, .merged, .switching, .stopping].contains(model.phase) ? model.recognition.label : model.selectedAction).title(model.english)).font(.subheadline.weight(.semibold))
                            Spacer()
                            Text("\(model.sampleRate) Hz").font(.caption.monospacedDigit()).foregroundStyle(.secondary)
                        }.padding(12).background(AppTheme.inset, in: RoundedRectangle(cornerRadius: 14))
                    }
                } .id("collectionControls")
                GlassCard {
                    VStack(alignment: .leading, spacing: 18) {
                        SetupHeading(number: "01", title: model.t("Cách thu", "Recording mode"))
                        LazyVGrid(columns: [GridItem(.adaptive(minimum: typeSize.isAccessibilitySize ? 250 : 135))], spacing: 10) {
                            Button { model.mergedMode = false } label: {
                                CollectionModeOption(title: model.t("Thu riêng", "Separate"), subtitle: model.t("Một hành động · một file", "One activity · one file"), icon: "doc", selected: !model.mergedMode)
                            }.buttonStyle(.plain).disabled(model.phase != .idle)
                            Button { model.mergedMode = true } label: {
                                CollectionModeOption(title: model.t("Thu gộp", "Merged"), subtitle: model.t("Nhiều hành động · một file", "Multiple activities · one file"), icon: "square.stack", selected: model.mergedMode)
                            }.buttonStyle(.plain).disabled(model.phase != .idle)
                        }
                        Divider()
                        HStack {
                            SetupHeading(number: "02", title: model.t("Chọn hành động", "Choose activity"))
                            Spacer(minLength: 4)
                            Button { showAdd = true } label: { Image(systemName: "plus").font(.subheadline.weight(.semibold)).frame(width: 40, height: 40).background(AppTheme.accent.opacity(0.08), in: RoundedRectangle(cornerRadius: 12)) }
                                .accessibilityLabel(model.t("Thêm hành động mới", "Add new activity")).disabled(model.busy)
                        }
                        Group {
                            LazyVGrid(columns: [GridItem(.adaptive(minimum: typeSize.isAccessibilitySize ? 145 : 94), spacing: 8)], spacing: 8) {
                                ForEach(model.store.actions) { action in
                                    Button { model.selectAction(action.code) } label: {
                                        VStack(spacing: 5) {
                                            PersonAnimation(activity: action).frame(width: 32, height: 32).clipped().accessibilityHidden(true)
                                            Text(action.title(model.english)).font(.caption.weight(.semibold)).multilineTextAlignment(.center).fixedSize(horizontal: false, vertical: true)
                                        }.frame(maxWidth: .infinity, minHeight: typeSize.isAccessibilitySize ? 90 : 72).padding(8)
                                            .foregroundStyle(model.selectedAction == action.code ? AppTheme.accent : Color.primary)
                                            .background(model.selectedAction == action.code ? AppTheme.accent.opacity(0.10) : AppTheme.inset, in: RoundedRectangle(cornerRadius: 16))
                                            .overlay(alignment: .topTrailing) {
                                                if model.selectedAction == action.code { Image(systemName: "checkmark.circle.fill").font(.system(size: 10, weight: .semibold)).foregroundStyle(AppTheme.accent).padding(6) }
                                            }
                                            .overlay(RoundedRectangle(cornerRadius: 16).stroke(model.selectedAction == action.code ? AppTheme.accent.opacity(0.6) : Color.clear, lineWidth: 1.5))
                                    }.buttonStyle(.plain).disabled(model.phase != .idle && model.phase != .merged)
                                        .accessibilityAddTraits(model.selectedAction == action.code ? [.isSelected] : [])
                                }
                            }
                        }
                        Divider()
                        SetupHeading(number: "03", title: model.t("Thông số thu", "Recording parameters"))
                        VStack(alignment: .leading, spacing: 8) {
                            Text(model.t("Tần số lấy mẫu", "Sampling rate")).font(.subheadline.weight(.medium))
                            Picker(model.t("Tần số lấy mẫu", "Sampling rate"), selection: $model.sampleRate) { Text("50 Hz").tag(50); Text("100 Hz").tag(100) }.pickerStyle(.segmented).disabled(model.phase != .idle)
                        }
                        if !model.mergedMode {
                            DurationEditor(seconds: $model.duration, english: model.english).disabled(model.phase != .idle)
                        }

                        DisclosureGroup(isExpanded: $showCollectionGuide) {
                            Text(model.mergedMode ? model.t("Chọn trạng thái và bấm Bắt đầu thu. Chạm hành động khác để chuyển; thiết bị nghỉ 1 giây rồi xác nhận thu tiếp.", "Choose an activity and tap Start collection. Tap another activity to switch; the device pauses for 1 second before confirming recording.") : model.t("Mỗi hành động ghi vào một file riêng và tự dừng sau thời gian đã chọn.", "Each activity has its own file and stops after the chosen duration.")).font(.caption).foregroundStyle(.secondary).padding(.top, 8)
                        } label: { Label(model.t("Cách sử dụng", "How it works"), systemImage: "questionmark.circle").font(.subheadline) }
                    }
                }
                RemoteFilesCard()
                InfoBanner(text: model.t("Hành động mới cần firmware chấp nhận mã mới. Muốn nhận diện cần huấn luyện lại mô hình.", "New activities require firmware that accepts custom codes. Recognition requires retraining the model."))
            }
        }.onChange(of:model.phase) { phase in
            if phase == .starting { withAnimation { proxy.scrollTo("collectionControls",anchor:.top) } }
        }.sheet(isPresented: $showAdd) { AddActivitySheet() }
        }
    }
    @ViewBuilder private var collectionButtons: some View {
        Button { model.startCollection() } label: { Label(model.phase == .merged ? model.t("Chuyển hành động", "Switch activity") : model.t("Bắt đầu thu", "Start collection"), systemImage: model.phase == .merged ? "arrow.triangle.2.circlepath" : "record.circle") }
            .buttonStyle(AppButtonStyle()).disabled(!model.ble.ready || (model.busy && model.phase != .merged) || (!model.mergedMode && model.duration < 1) || (model.phase == .merged && model.recognition.label == model.selectedAction))
        if [.starting, .single, .merged, .switching, .stopping].contains(model.phase) {
            Button { model.stop() } label: { Label(model.t("Dừng thu", "Stop collection"), systemImage: "stop.fill") }
                .buttonStyle(AppButtonStyle(kind: .danger)).disabled(model.phase == .stopping)
        }
    }
}
struct AddActivitySheet: View {
    @EnvironmentObject var model: AppModel
    @Environment(\.dismiss) private var dismiss
    @State private var code = ""; @State private var vi = ""; @State private var en = ""; @State private var error = ""
    @State private var gif: Data?
    @State private var importingGIF = false
    var body: some View {
        NavigationStack {
            Form {
                Section(model.t("Thông tin hành động", "Activity information")) {
                TextField(model.t("Mã (ví dụ: Cycling)", "Code (e.g. Cycling)"), text: $code).textInputAutocapitalization(.never).autocorrectionDisabled()
                TextField(model.t("Tên tiếng Việt", "Vietnamese name"), text: $vi)
                TextField(model.t("Tên tiếng Anh", "English name"), text: $en)
                }
                Section(model.t("Hình chuyển động", "Animation")) {
                    Button(gif == nil ? model.t("Chọn file GIF", "Choose GIF file") : model.t("Đã chọn GIF", "GIF selected")) { importingGIF = true }
                    if gif != nil { Button(model.t("Bỏ GIF", "Remove GIF"),role:.destructive) { gif = nil } }
                    Text(model.t("GIF tối đa 10 MB. Không chọn GIF sẽ dùng hình mặc định.", "GIF up to 10 MB. Omitting it uses the default illustration.")).font(.caption)
                }
                Text(model.t("Mã 1–32 ký tự ASCII, bắt đầu bằng chữ; không trùng mã/tên có sẵn.", "Use a unique 1–32 character ASCII code starting with a letter.")).font(.caption)
                if !error.isEmpty { Text(model.languageText(error)).foregroundStyle(.red) }
            }.modifier(AppListAppearance()).navigationTitle(model.t("Thêm hành động", "Add activity")).navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button(model.t("Hủy", "Cancel")) { dismiss() } }
                    ToolbarItem(placement: .confirmationAction) { Button(model.t("Lưu", "Save")) {
                        do { let key = code.trimmingCharacters(in: .whitespaces); try model.store.add(code: key, vi: vi, en: en, gif:gif); model.selectedAction = key; dismiss() } catch { self.error = error.localizedDescription }
                    } }
                }
        }.fileImporter(isPresented:$importingGIF,allowedContentTypes:[.gif]) { result in
            do {
                let url = try result.get(); let access = url.startAccessingSecurityScopedResource()
                defer { if access { url.stopAccessingSecurityScopedResource() } }
                let size = try url.resourceValues(forKeys:[.fileSizeKey]).fileSize ?? 0
                guard size <= 10_000_000 else { throw SessionStore.StoreError.invalidGIF }
                let data = try Data(contentsOf:url)
                guard data.starts(with:Data("GIF8".utf8)) else { throw SessionStore.StoreError.invalidGIF }
                gif = data
            } catch { self.error = error.localizedDescription }
        }
    }
}

struct RemoteFilesCard: View {
    @EnvironmentObject var model: AppModel
    @State private var clearConfirmation = false
    var body: some View {
        GlassCard {
            VStack(alignment: .leading, spacing: 12) {
                CardHeading(title: model.t("File trên thiết bị", "Device files"), icon: "externaldrive")
                HStack(spacing: 10) {
                    Button { model.listRemoteFiles() } label: { Label(model.t("Lấy danh sách", "Refresh files"), systemImage: "arrow.clockwise") }.buttonStyle(AppButtonStyle(kind: .secondary)).disabled(model.busy || !model.ble.ready)
                    Button(role: .destructive) { clearConfirmation = true } label: { Image(systemName: "trash").frame(width: 44, height: 48) }
                        .buttonStyle(.bordered).tint(.red).disabled(model.busy || !model.ble.ready)
                        .accessibilityLabel(model.t("Xóa tất cả file", "Delete all files"))
                }
                if model.remoteFiles.isEmpty && !model.fileBusy {
                    Text(model.t("Lấy danh sách TXT từ ESP32 để tải về điện thoại.", "Refresh the ESP32 file list to download TXT recordings.")).font(.caption).foregroundStyle(.secondary)
                }
                ForEach(model.remoteFiles) { file in
                    HStack(spacing: 10) {
                        Image(systemName: "doc.text").foregroundStyle(AppTheme.accent)
                        Text(file.name).font(.subheadline).lineLimit(2)
                        Spacer(minLength: 6)
                        Button { model.download(file) } label: { Image(systemName: "arrow.down.circle").font(.title3).frame(minWidth: 44, minHeight: 44) }
                            .disabled(model.busy).accessibilityLabel(model.t("Tải ", "Download ") + file.name)
                    }.padding(.horizontal, 12).background(AppTheme.inset, in: RoundedRectangle(cornerRadius: 13))
                }
                if model.fileBusy {
                    ProgressView(value: model.downloadProgress).tint(AppTheme.accent)
                    Button(model.t("Hủy tải", "Cancel transfer")) { model.cancelDownload() }.buttonStyle(AppButtonStyle(kind: .secondary))
                }
                if let url = model.downloadedURL { ShareLink(item: url) { Label(model.t("Xuất TXT đã tải", "Export downloaded TXT"), systemImage: "square.and.arrow.up") }.buttonStyle(AppButtonStyle(kind: .secondary)) }

            }
        }.confirmationDialog(model.t("Xóa toàn bộ TXT trên ESP32?", "Delete all TXT files on ESP32?"), isPresented: $clearConfirmation, titleVisibility: .visible) {
            Button(model.t("Xóa tất cả", "Delete all"), role: .destructive) { model.clearRemoteFiles() }
        } message: { Text(model.t("Tải các file cần giữ trước khi xóa.", "Download the files you want to keep first.")) }
    }
}
