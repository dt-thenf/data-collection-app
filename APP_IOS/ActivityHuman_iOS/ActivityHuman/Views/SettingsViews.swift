import SwiftUI
import CoreBluetooth
import UniformTypeIdentifiers

struct SettingsScreen: View {
    @EnvironmentObject var model: AppModel
    @State private var updating = false
    @State private var help = false
    var body: some View {
        AdaptivePage {
            VStack(spacing: 18) {
                GlassCard {
                    BrandHeader(subtitle: model.t("Thiết bị & giao diện", "Device & appearance"))
                }
                GlassCard {
                    VStack(alignment: .leading, spacing: 10) {
                        CardHeading(title: model.t("Trạng thái thiết bị", "Device status"), icon: "sensor.tag.radiowaves.forward")
                        HStack { Text("Bluetooth").font(.subheadline); Spacer(); StatusBadge(text: model.ble.ready ? model.t("Đã kết nối", "Connected") : bluetoothState, active: model.ble.ready, warning: !model.ble.ready) }
                        Divider()
                        LabeledContent(model.t("Thiết bị", "Device"), value: model.ble.deviceName.isEmpty ? "—" : model.ble.deviceName)
                        LabeledContent(model.t("Thẻ SD", "SD card"), value: model.sdStatus)
                        if !model.lastResponse.isEmpty && model.lastResponse != "—" {
                            DisclosureGroup(model.t("Phản hồi thiết bị", "Device response")) { Text(model.lastResponse).font(.caption.monospaced()).foregroundStyle(.secondary).textSelection(.enabled).padding(.top, 6) }.font(.caption)
                        }
                    }
                }
                GlassCard {
                    VStack(alignment: .leading, spacing: 10) {
                        CardHeading(title: model.t("Giao diện", "Appearance"), icon: "paintpalette")
                        Toggle(isOn: $model.english) {
                            VStack(alignment: .leading, spacing: 4) {
                                Text(model.t("Ngôn ngữ", "Language")).font(.subheadline.weight(.medium))
                                Text(model.english ? "English" : "Tiếng Việt").font(.caption).foregroundStyle(.secondary)
                            }
                        }
                        Divider()
                        Picker(model.t("Chế độ", "Theme"), selection: $model.appearance) {
                            Text(model.t("Hệ thống", "System")).tag("system"); Text(model.t("Sáng", "Light")).tag("light"); Text(model.t("Tối", "Dark")).tag("dark")
                        }.pickerStyle(.segmented)
                    }
                }
                GlassCard {
                    VStack(alignment: .leading, spacing: 12) {
                        CardHeading(title: "Bluetooth", icon: "antenna.radiowaves.left.and.right")
                        Button {
                            if model.ble.scanning { model.ble.stopScan() } else { model.ble.scan() }
                        } label: { Label(model.ble.scanning ? model.t("Dừng quét", "Stop scan") : model.t("Quét thiết bị", "Scan devices"), systemImage: model.ble.scanning ? "stop.fill" : "magnifyingglass") }
                            .buttonStyle(AppButtonStyle(kind: .secondary)).disabled(model.busy)
                        if model.ble.ready {
                            Button(model.t("Ngắt kết nối", "Disconnect")) { model.ble.disconnect() }.font(.subheadline).foregroundStyle(.red).frame(minHeight: 44).disabled(model.busy)
                        }
                        if model.ble.scanning { ProgressView(model.t("Đang tìm thiết bị…", "Searching for devices…")).font(.caption).frame(maxWidth: .infinity).padding(8) }
                        if model.ble.devices.isEmpty && !model.ble.scanning {
                            InfoBanner(text: model.t("Bật ESP32, để gần điện thoại rồi chọn Quét thiết bị.", "Turn on your ESP32, place it nearby, then tap Scan devices."), icon: "dot.radiowaves.left.and.right")
                        }
                        ForEach(model.ble.devices) { device in
                            Button { model.ble.connect(device) } label: {
                                HStack(spacing: 12) {
                                    Image(systemName: "sensor.tag.radiowaves.forward").foregroundStyle(AppTheme.accent).frame(width: 28)
                                    VStack(alignment: .leading, spacing: 4) {
                                        Text(device.name).font(.subheadline.weight(.medium)).foregroundStyle(.primary)
                                        Text("\(device.rssi) dBm").font(.caption.monospacedDigit()).foregroundStyle(.secondary)
                                    }
                                    Spacer()
                                    Image(systemName: "chevron.right").font(.caption).foregroundStyle(.tertiary)
                                }.frame(minHeight: 48).padding(12).background(AppTheme.inset, in: RoundedRectangle(cornerRadius: 14))
                            }.buttonStyle(.plain).disabled(model.busy)
                        }

                        if model.ble.state == .unauthorized {
                            Button(model.t("Mở cài đặt quyền Bluetooth", "Open Bluetooth permissions")) { if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) } }
                        }
                    }
                }
                RemoteFilesCard()
                GlassCard {
                    VStack(alignment: .leading, spacing: 12) {
                        CardHeading(title: model.t("Thông tin", "Information"), icon: "info.circle")
                        Button { help = true } label: { SettingsActionLabel(title: model.t("Hướng dẫn sử dụng", "User guide"), subtitle: model.t("Kết nối, nhận diện và thu dữ liệu", "Connect, recognize and record"), icon: "book.closed") }.buttonStyle(.plain)
                        Divider()
                        Button { updating = true } label: { SettingsActionLabel(title: model.t("Cập nhật thiết bị", "Device update"), subtitle: "Bluetooth OTA · Wi-Fi OTA", icon: "arrow.down.circle") }.buttonStyle(.plain).disabled(model.phase != .idle || model.fileBusy)
                        Divider()
                        LabeledContent(model.t("Phiên bản app", "App version"), value: "1.0 · iOS / iPadOS")
                        LabeledContent(model.t("Firmware", "Firmware"), value: model.firmwareVersion)
                    }
                }
                GlassCard {
                    VStack(alignment:.leading,spacing:12) {
                        CardHeading(title:model.t("Kết quả mô hình", "Model metrics"),icon:"chart.bar")
                        if let accuracy = model.trainingMetrics.accuracy {
                            LabeledContent(model.t("Độ chính xác tập kiểm tra", "Test accuracy"),value:String(format:"%.2f%%",accuracy))
                        } else { Text(model.t("Chưa có số liệu đánh giá từ lần huấn luyện.", "Training evaluation data is not available yet.")).font(.subheadline).foregroundStyle(.secondary) }
                        ForEach(ActivityDefinition.builtIn) { action in
                            if let recall = model.trainingMetrics.recall[action.code] {
                                LabeledContent(action.title(model.english),value:String(format:"%.2f%% recall",recall))
                            }
                        }
                        Text(model.t("Số liệu từ file huấn luyện, khác với độ tin cậy trực tiếp.", "Values from the training file differ from live prediction confidence.")).font(.caption).foregroundStyle(.secondary)
                    }
                }
                VStack(spacing: 7) {
                    AppLogo(size: 48)
                    Text("ActivityHuman").font(.subheadline.weight(.semibold))
                    Text("Design by PD").font(.caption).foregroundStyle(.secondary)
                }.frame(maxWidth: .infinity).padding(.vertical, 12)
            }.frame(maxWidth: AppTheme.pageWidth)
        }.sheet(isPresented: $updating) { FirmwareSheet() }.sheet(isPresented: $help) { GuideSheet() }
    }
    private var bluetoothState: String {
        switch model.ble.state {
        case .poweredOff: return model.t("Bluetooth đang tắt", "Bluetooth is off")
        case .unauthorized: return model.t("Chưa cấp quyền", "Permission denied")
        case .unsupported: return model.t("Không hỗ trợ", "Unsupported")
        default: return model.t("Chưa kết nối", "Disconnected")
        }
    }
}
struct FirmwareSheet: View {
    @EnvironmentObject var model: AppModel
    @Environment(\.dismiss) private var dismiss
    @State private var selecting = false
    @State private var confirmURL: URL?
    var body: some View {
        NavigationStack {
            Form {
                Section("Bluetooth OTA") {
                    Text(model.languageText(model.ota.status)).font(.caption)
                    ProgressView(value: model.ota.progress)
                    Button(model.t("Chọn firmware .bin", "Select .bin firmware")) { selecting = true }.disabled(model.busy)
                    Button(model.t("Hủy cập nhật", "Cancel update"), role: .destructive) { model.ota.cancel() }.disabled(!model.ota.busy)
                    Text(model.t("Chọn đúng firmware của bo mạch. Giữ nguồn và giữ nút thiết bị 2 giây khi được yêu cầu.", "Choose firmware for your board. Keep power connected and hold the device button for 2 seconds when prompted.")).font(.caption)
                }
                Section("Wi-Fi OTA") {
                    Button(model.t("Bật Wi-Fi cập nhật", "Enable update Wi-Fi")) { model.startWiFiUpdate() }.disabled(model.busy || !model.ble.ready)
                    if !model.wifiSSID.isEmpty {
                        LabeledContent("SSID", value: model.wifiSSID)
                        LabeledContent(model.t("Mật khẩu", "Password"), value: model.wifiPassword).textSelection(.enabled)
                        Button(model.t("Sao chép mật khẩu", "Copy password")) { UIPasteboard.general.string = model.wifiPassword }
                        Text(model.t("Vào Cài đặt iPhone/iPad → Wi-Fi, kết nối mạng này rồi mở trang bên dưới. Mạng thiết bị không có Internet.", "Open iPhone/iPad Settings → Wi-Fi, join this network, then open the page below. The device network has no Internet.")).font(.caption)
                        Link(model.t("Mở trang cập nhật", "Open update page"), destination: URL(string: "http://192.168.4.1")!)
                    }
                    Button(model.t("Tắt Wi-Fi cập nhật", "Disable update Wi-Fi")) { model.stopWiFiUpdate() }.disabled(!model.wifiUpdateActive || !model.ble.ready)
                }
            }.modifier(AppListAppearance()).navigationTitle(model.t("Cập nhật thiết bị", "Device update")).navigationBarTitleDisplayMode(.inline)
                .toolbar { ToolbarItem(placement: .confirmationAction) { Button(model.t("Đóng", "Close")) { dismiss() }.disabled(model.ota.busy) } }
        }
        .interactiveDismissDisabled(model.ota.busy)
        .fileImporter(isPresented: $selecting, allowedContentTypes: [.data]) { result in
            do { confirmURL = try result.get() } catch { model.error = error.localizedDescription }
        }
        .confirmationDialog(model.t("Nạp firmware đã chọn vào ESP32?", "Flash the selected firmware to ESP32?"), isPresented: Binding(get: { confirmURL != nil }, set: { if !$0 { confirmURL = nil } }), titleVisibility: .visible) {
            Button(model.t("Bắt đầu cập nhật", "Start update")) { if let url = confirmURL { model.ota.start(url) }; confirmURL = nil }
        }
    }
}
struct GuideSheet: View {
    @EnvironmentObject var model: AppModel
    @Environment(\.dismiss) private var dismiss
    var body: some View {
        NavigationStack {
            List {
                Section(model.t("Bắt đầu", "Getting started")) {
                    Text(model.t("1. Kết nối ESP32 ở Cài đặt → Bluetooth.\n2. Cố định cảm biến tại vị trí đã dùng khi thu dữ liệu.\n3. Nhấn Bắt đầu nhận diện ở Tổng quan; giữ app mở.\n4. Dừng và lưu phiên; xem lại tại Lịch sử.", "1. Connect ESP32 in Settings → Bluetooth.\n2. Secure the sensor in the position used for collection.\n3. Tap Start recognition in Overview and keep the app open.\n4. Stop and save; review in History."))
                }
                Section(model.t("Thu dữ liệu", "Collection")) {
                    Text(model.t("Thu riêng tự dừng theo thời gian. Thu gộp hiện sẵn mọi trạng thái; chạm trạng thái mới để chuyển. Thiết bị nghỉ 1 giây và lưu một file dataset all (n).txt mới. App lưu thêm bản các mẫu thực nhận qua BLE; tải TXT từ thiết bị để lấy bản đầy đủ đã ghi trên thiết bị.", "Separate collection stops after the selected duration. Merged collection shows all activities; tap the next activity to switch. The device pauses for 1 second and saves a new dataset all (n).txt file. The app also saves received BLE samples; download TXT to obtain the full device recording."))
                }
                Section(model.t("Hành động hỗ trợ", "Supported activities")) {
                    ForEach(model.store.actions) { action in HStack { PersonAnimation(activity: action).frame(width: 50, height: 55); Text(action.title(model.english)) } }
                }
                Section(model.t("Lưu ý", "Notes")) {
                    Text(model.t("Mô hình chạy trên ESP32. Thêm nhãn thu không thay đổi mô hình nhận diện. Độ tin cậy là điểm mô hình, không phải độ chính xác đã kiểm chứng. iPad có thể không hỗ trợ rung. Bản này thu ở tiền cảnh; khi chuyển app ra nền, app yêu cầu dừng phiên và lưu dữ liệu nhận được.", "The model runs on ESP32. Adding collection labels does not change the recognition model. Confidence is a model score, not verified accuracy. iPad may not support vibration. This version collects in the foreground; moving it to the background requests session stop and saves received data."))
                }
            }.modifier(AppListAppearance()).navigationTitle(model.t("Hướng dẫn", "Guide")).navigationBarTitleDisplayMode(.inline).toolbar { ToolbarItem(placement: .confirmationAction) { Button(model.t("Đóng", "Close")) { dismiss() } } }
        }
    }
}
