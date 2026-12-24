import SwiftUI
import UniformTypeIdentifiers

struct DataScreen: View {
    @EnvironmentObject var model: AppModel
    @State private var recognitionTab = false
    var body: some View {
        VStack(spacing: 0) {
            Picker(model.t("Loại dữ liệu", "Data type"), selection: $recognitionTab) {
                Text(model.t("Cảm biến", "Sensors")).tag(false)
                Text(model.t("Nhận diện", "Recognition")).tag(true)
            }.pickerStyle(.segmented).padding(.horizontal, 16).padding(.vertical, 12)
            if recognitionTab { HistoryScreen(recognitionOnly: true) } else { SensorDataScreen() }
        }.background(AppTheme.canvas)
    }
}

struct SensorDataScreen: View {
    @EnvironmentObject var model: AppModel
    @State private var importing = false
    @State private var files: [URL] = []
    @State private var selectedURL: URL?
    @State private var samples: [IMUSample] = []
    @State private var loading = false
    @State private var loadToken = UUID()
    @State private var truncated = false
    @State private var fileQuery = ""
    private var visibleFiles: [URL] { files.filter { fileQuery.isEmpty || $0.lastPathComponent.localizedCaseInsensitiveContains(fileQuery) } }
    var body: some View {
        AdaptivePage {
            VStack(spacing: 18) {
                PageIntro(eyebrow: "", title: model.t("Thư viện bản ghi", "Recording library"), subtitle: model.t("Chọn TXT để xem tín hiệu cảm biến.", "Choose a TXT recording to view sensor signals."))
                GlassCard {
                    VStack(alignment: .leading, spacing: 14) {
                        CardHeading(title: model.t("Bản ghi cục bộ", "Local recordings"), icon: "folder", detail: "\(files.count)")
                        Button { importing = true } label: { Label(model.t("Nhập file TXT", "Import TXT file"), systemImage: "plus") }.buttonStyle(AppButtonStyle())
                        if files.isEmpty {
                            EmptyPanel(icon: "doc.text.magnifyingglass", title: model.t("Chưa có bản ghi", "No recordings yet"), message: model.t("Nhập TXT từ Files hoặc tải bản ghi từ ESP32 bên dưới.", "Import a TXT from Files or download a recording from the ESP32 below."))
                        }
                        if !files.isEmpty {
                            HStack(spacing: 8) {
                                Image(systemName: "magnifyingglass").foregroundStyle(.secondary)
                                TextField(model.t("Tìm theo tên file", "Search file names"), text: $fileQuery).textInputAutocapitalization(.never).autocorrectionDisabled()
                                if !fileQuery.isEmpty { Button { fileQuery = "" } label: { Image(systemName: "xmark.circle.fill").foregroundStyle(.secondary).frame(width: 44, height: 44) }.accessibilityLabel(model.t("Xóa tìm kiếm", "Clear search")) }
                            }.font(.subheadline).padding(.horizontal, 12).frame(minHeight: 48).background(AppTheme.inset, in: RoundedRectangle(cornerRadius: 13))
                        }
                        if !files.isEmpty && visibleFiles.isEmpty { Text(model.t("Không có file phù hợp.", "No matching files.")).font(.subheadline).foregroundStyle(.secondary).padding(.vertical, 8) }
                        ForEach(visibleFiles, id: \.self) { url in
                            Button { load(url) } label: {
                                HStack(spacing: 12) {
                                    Image(systemName: selectedURL == url ? "checkmark.circle.fill" : "doc.text").font(.title3).foregroundStyle(AppTheme.accent)
                                    Text(url.lastPathComponent).font(.subheadline).lineLimit(2).foregroundStyle(.primary)
                                    Spacer(minLength: 4)
                                    Image(systemName: "chevron.right").font(.caption).foregroundStyle(.tertiary)
                                }.padding(13).frame(maxWidth: .infinity, minHeight: 48, alignment: .leading)
                                    .background(selectedURL == url ? AppTheme.accent.opacity(0.09) : AppTheme.inset, in: RoundedRectangle(cornerRadius: 13))
                            }.buttonStyle(.plain).accessibilityAddTraits(selectedURL == url ? [.isSelected] : [])
                        }
                        if let selectedURL = selectedURL {
                            ShareLink(item: selectedURL) { Label(model.t("Xuất bản ghi", "Export recording"), systemImage: "square.and.arrow.up") }.buttonStyle(AppButtonStyle(kind: .secondary))
                        }
                        if loading { ProgressView(model.t("Đang đọc bản ghi…", "Reading recording…")).font(.caption).frame(maxWidth: .infinity).padding(.vertical, 8) }
                        if truncated { InfoBanner(text: model.t("Biểu đồ hiển thị 50.000 mẫu đầu; file xuất vẫn đầy đủ.", "Chart displays the first 50,000 samples; exported file remains complete.")) }
                    }
                }
                if !samples.isEmpty {
                    GlassCard {
                        VStack(alignment: .leading, spacing: 14) {
                            CardHeading(title: model.t("Phân tích tín hiệu", "Signal analysis"), icon: "waveform.path.ecg", detail: "\(samples.count) " + model.t("mẫu", "samples"))
                            PlotPanel(title: model.t("Gia tốc", "Accelerometer"), samples: samples, axes: [0,1,2], english: model.english, height: 280)
                            PlotPanel(title: model.t("Con quay hồi chuyển", "Gyroscope"), samples: samples, axes: [3,4,5], english: model.english, height: 280)
                            InfoBanner(text: model.t("Chụm hai ngón để phóng to · Kéo để xem · Chạm hai lần để đặt lại. Giá trị giữ nguyên theo dữ liệu cảm biến.", "Pinch to zoom · Drag to browse · Double-tap to reset. Values are preserved from the sensor data."), icon: "hand.draw")
                        }
                    }
                }

                RemoteFilesCard()
            }
        }
        .onAppear { files = model.store.txtFiles; if let url = model.chartURL { load(url) } }
        .onChange(of: model.downloadedURL) { _ in files = model.store.txtFiles }
        .onChange(of:model.chartRequest) { _ in files = model.store.txtFiles; if let url = model.chartURL { load(url) } }
        .fileImporter(isPresented: $importing, allowedContentTypes: [.plainText, .commaSeparatedText, .data]) { result in
            do { let url = try model.store.importTXT(result.get()); files = model.store.txtFiles; load(url) }
            catch { model.error = error.localizedDescription }
        }
    }
    private func load(_ url: URL) {
        selectedURL = url; loading = true; samples = []; truncated = false
        let token = UUID(); loadToken = token; let hz = model.sampleRate
        DispatchQueue.global(qos: .userInitiated).async {
            do {
                let parsed = try TXTReader.read(url, hz: hz)
                DispatchQueue.main.async { guard token == loadToken else { return }; samples = parsed.samples; truncated = parsed.truncated; loading = false }
            } catch { DispatchQueue.main.async { guard token == loadToken else { return }; loading = false; model.error = error.localizedDescription } }
        }
    }
}

struct HistoryScreen: View {
    var recognitionOnly = false
    @EnvironmentObject var model: AppModel
    @State private var deleting: SavedSession?
    @State private var query = ""
    @State private var filter = "all"
    private var displayedSessions: [SavedSession] {
        var result: [SavedSession] = []
        for session in model.store.sessions {
            if recognitionOnly && session.kind != "recognition" { continue }
            if !matchesSessionType(session) { continue }
            if !query.isEmpty {
                let keywords: String = searchText(for: session)
                if !keywords.localizedCaseInsensitiveContains(query) { continue }
            }
            result.append(session)
        }
        return result
    }
    private func matchesSessionType(_ session: SavedSession) -> Bool {
        switch filter {
        case "recognition": return session.kind == "recognition"
        case "collection": return session.kind != "recognition"
        default: return true
        }
    }
    private func searchText(for session: SavedSession) -> String {
        var parts: [String] = []
        let title: String
        if session.kind == "recognition" {
            title = model.t("Phiên nhận diện", "Recognition session")
        } else {
            title = session.kind == "merged" ? model.t("Phiên thu gộp", "Merged session") : model.t("Phiên thu dữ liệu", "Collection session")
        }
        parts.append(title)
        let dateText: String = session.started.formatted(date: .abbreviated, time: .shortened)
        parts.append(dateText)
        if let filename = session.remoteFile { parts.append(filename) }
        for occurrence in session.occurrences {
            let definition: ActivityDefinition = model.definition(occurrence.label)
            let activityTitle: String = definition.title(model.english)
            parts.append(activityTitle)
        }
        return parts.joined(separator: " ")
    }
    var body: some View {
        List {
            Section {
                VStack(alignment: .leading, spacing: 7) {
                    Text(model.t("PHIÊN ĐÃ LƯU", "SAVED SESSIONS")).font(.caption.weight(.semibold)).tracking(1.4).foregroundStyle(AppTheme.accent)
                    Text(model.t("Lịch sử hoạt động", "Activity history")).font(.title2.weight(.bold))
                    Text("\(displayedSessions.count) " + model.t("phiên", "sessions")).font(.subheadline).foregroundStyle(.secondary)
                }.padding(.vertical, 7)
            }.listRowBackground(Color.clear).listRowInsets(EdgeInsets(top: 0, leading: 4, bottom: 8, trailing: 4))
            if !recognitionOnly {
                Section {
                    Picker(model.t("Loại phiên", "Session type"), selection: $filter) {
                        Text(model.t("Tất cả", "All")).tag("all")
                        Text(model.t("Nhận diện", "Recognition")).tag("recognition")
                        Text(model.t("Thu dữ liệu", "Collection")).tag("collection")
                    }.pickerStyle(.segmented)
                }.listRowBackground(Color.clear).listRowInsets(EdgeInsets(top: 0, leading: 0, bottom: 0, trailing: 0))
            }
            if displayedSessions.isEmpty {
                EmptyPanel(icon: "clock.arrow.circlepath", title: model.store.sessions.isEmpty ? model.t("Chưa có phiên đã lưu", "No sessions yet") : model.t("Không tìm thấy phiên", "No matching sessions"), message: model.store.sessions.isEmpty ? model.t("Hoàn tất phiên nhận diện hoặc thu dữ liệu để xem lại tại đây.", "Complete a recognition or recording session to review it here.") : model.t("Thử đổi bộ lọc hoặc từ khóa tìm kiếm.", "Try another filter or search term."))
            }
            ForEach(displayedSessions) { session in
                NavigationLink { SessionDetailScreen(session: session) } label: {
                    HStack(spacing: 12) {
                        Image(systemName: session.kind == "recognition" ? "figure.walk" : "waveform").foregroundStyle(AppTheme.accent).font(.title2)
                            .frame(width: 48, height: 56).background(AppTheme.accent.opacity(0.08), in: RoundedRectangle(cornerRadius: 14))
                        VStack(alignment: .leading, spacing: 5) {
                            Text(session.kind == "recognition" ? model.t("Phiên nhận diện", "Recognition session") : session.kind == "merged" ? model.t("Phiên thu gộp", "Merged session") : model.t("Phiên thu dữ liệu", "Collection session")).font(.headline)
                            Text(session.started.formatted(date: .abbreviated, time: .shortened)).font(.caption).foregroundStyle(.secondary)
                            Text(durationText(session.ended.timeIntervalSince(session.started)) + " · \(session.sampleCount) " + model.t("mẫu", "samples")).font(.caption).foregroundStyle(.secondary)
                        }
                    }
                }.swipeActions { Button(role: .destructive) { deleting = session } label: { Label(model.t("Xóa", "Delete"), systemImage: "trash") } }
            }
        }.modifier(AppListAppearance()).searchable(text: $query, prompt: model.t("Tìm hành động, ngày hoặc file", "Search activity, date or file")).confirmationDialog(model.t("Xóa phiên này?", "Delete this session?"), isPresented: Binding(get: { deleting != nil }, set: { if !$0 { deleting = nil } }), titleVisibility: .visible) {
            Button(model.t("Xóa", "Delete"), role: .destructive) {
                if let session = deleting { do { try model.store.delete(session.id) } catch { model.error = error.localizedDescription } }; deleting = nil
            }
        }
    }
}
struct SessionDetailScreen: View {
    @EnvironmentObject var model: AppModel
    let session: SavedSession
    private var item: SavedSession { model.store.sessions.first(where:{$0.id == session.id}) ?? session }
    var body: some View {
        List {
            Section(model.t("Phiên", "Session")) {
                LabeledContent(model.t("Bắt đầu", "Start"), value: item.started.formatted(date: .abbreviated, time: .standard))
                LabeledContent(model.t("Kết thúc", "End"), value: item.ended.formatted(date: .abbreviated, time: .standard))
                LabeledContent(model.t("Thời lượng", "Duration"), value: durationText(item.ended.timeIntervalSince(item.started)))
                LabeledContent(model.t("Số mẫu nhận qua BLE", "Samples received via BLE"), value: "\(item.sampleCount)")
                if let name = item.remoteFile { LabeledContent(model.t("File SD", "SD file"),value:name) }
                if let count = item.deviceSamples { LabeledContent(model.t("Số mẫu ghi trên SD", "Samples recorded on SD"),value:"\(count)") }
                if let rate = item.actualRate { LabeledContent(model.t("Tần số thực", "Actual rate"),value:String(format:"%.1f Hz",rate)) }
                if let missed = item.missedSamples, let duplicates = item.duplicateSamples {
                    LabeledContent(model.t("Mất / trùng mẫu", "Missed / duplicate samples"),value:"\(missed) / \(duplicates)")
                }
                if item.sdConfirmed == true { Label(model.t("Đã xác nhận lưu SD", "SD saving confirmed"),systemImage:"checkmark.circle.fill").foregroundStyle(AppTheme.accent) }
                if ["unconfirmed", "background_unconfirmed"].contains(item.endReason) { Text(model.t("Thiết bị chưa xác nhận lưu file.", "Device file saving was not confirmed.")).foregroundStyle(.orange) }
                if let filename = item.localFile { ShareLink(item: model.store.fileURL(filename)) { Label(model.t("Xuất TXT nhận được", "Export received TXT"), systemImage: "square.and.arrow.up") } }
                if let filename = item.confidenceFile { ShareLink(item:model.store.fileURL(filename)) { Label(model.t("Xuất kết quả nhận diện CSV", "Export recognition CSV"),systemImage:"square.and.arrow.up") } }
                ShareLink(item: summary) { Label(model.t("Xuất báo cáo phiên", "Export session report"), systemImage: "doc.text") }
            }
            if item.localFile != nil || item.remoteFile != nil {
                Section(model.t("Dữ liệu và biểu đồ", "Data and chart")) {
                    if item.localFile != nil || item.sdFile != nil {
                        Button(model.t("Xem biểu đồ bản cục bộ", "View local chart")) { model.openLocalChart(item.id) }
                    }
                    if let filename = item.sdFile { ShareLink(item:model.store.fileURL(filename)) { Label(model.t("Xuất bản đầy đủ từ SD", "Export complete SD copy"),systemImage:"square.and.arrow.up") } }
                    Button(model.t("Tải file đầy đủ từ SD", "Download complete SD file")) { model.downloadSession(item.id,draw:false) }.disabled(model.busy || !model.ble.ready || item.remoteFile == nil)
                    Button(model.t("Tải SD và vẽ biểu đồ", "Download SD and draw chart")) { model.downloadSession(item.id,draw:true) }.disabled(model.busy || !model.ble.ready || item.remoteFile == nil)
                    if model.fileBusy { ProgressView(value:model.downloadProgress); Button(model.t("Hủy tải", "Cancel transfer")) { model.cancelDownload() } }
                }
            }
            Section(model.t("Số lần theo hành động", "Occurrences by activity")) {
                ForEach(Array(Set(item.occurrences.map(\.label))).sorted(), id: \.self) { label in
                    LabeledContent(model.definition(label).title(model.english), value: "\(item.occurrences.filter { $0.label == label }.count)")
                }
            }
            Section(model.t("Chi tiết hành động", "Activity details")) {
                ForEach(item.occurrences) { action in
                    HStack {
                        PersonAnimation(activity: model.definition(action.label)).frame(width: 50, height: 58)
                        VStack(alignment: .leading, spacing: 4) {
                            Text(model.definition(action.label).title(model.english)).font(.headline)
                            Text(action.started.formatted(date: .omitted, time: .standard) + " → " + action.ended.formatted(date: .omitted, time: .standard)).font(.caption.monospacedDigit())
                            if let confidence = action.confidence { Text(String(format: "%.1f%%", confidence)).font(.caption).foregroundStyle(.secondary) }
                        }
                    }
                }
            }
        }.modifier(AppListAppearance()).navigationTitle(model.t("Chi tiết phiên", "Session details")).navigationBarTitleDisplayMode(.inline)
    }
    private var summary: String {
        let header = "activity,start,end,confidence_percent\n"
        return header + item.occurrences.map { a in "\(a.label),\(a.started.ISO8601Format()),\(a.ended.ISO8601Format()),\(a.confidence.map { String($0) } ?? "")" }.joined(separator: "\n")
    }
}
