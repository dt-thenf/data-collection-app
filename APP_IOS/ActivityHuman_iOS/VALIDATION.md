# Validation — sửa trực tiếp bản iOS/iPadOS được gửi

## Đã thực hiện

- Chạy `python3 scripts/check_bundle.py`: toàn bộ 12 source được đăng ký, không có ID project trùng/thiếu; iOS 16, iPhone/iPad, scheme XML, Info.plist và asset JSON hợp lệ.
- Đối chiếu nguyên byte 31 file asset của ZIP đầu vào: giữ logo, AppIcon và 13 animation sheet.
- Giữ mã định danh app, Info.plist, entry point, BLE UUID, OTA controller và cấu hình iPhone/iPad.
- Kiểm tra delimiter của source/test, các nhánh thu gộp theo tiền tố, đọc 8 cột/dấu `;`, popup không tải khi bỏ qua, vị trí điều khiển và GIF import.
- Đối chiếu giao thức và định dạng writer với `.ino` đầy đủ đã được người dùng gửi, và với MergedCollection/RecognitionStream/ActivityStateFilter/TrainingMetricsStore của Android.
- Đăng ký metadata huấn luyện gốc của Android trong Resources. Metadata hiện chứa -1, app hiển thị chưa có dữ liệu thay vì tự tạo số liệu.
- Bổ sung 6 ca Core test: phản hồi gộp đánh số và BLE chia gói; TXT firmware 8/7 cột; statistics; stable/fall; JSON lịch sử/hành động cũ; metadata. Điều chỉnh ca fall hiện có để khớp Android (2 gói, 250 ms; giữ 2 giây).

## Chưa thực hiện

- Swift compiler/type checking, 15 ca `swift test`.
- Xcode build, simulator/iPhone/iPad launch, signing hoặc export IPA.
- Kiểm tra BLE với thiết bị, byte comparison file tải, mất sóng, nền/khóa màn hình, cảnh báo và OTA.

Các kiểm tra Python là kiểm tra cấu trúc/mã tĩnh, không thay thế build hoặc chạy test Swift. Bản đầu vào do người dùng xác nhận chạy được; bản chỉnh sửa này vẫn cần chạy `bash scripts/check_on_mac.sh` trên Mac và checklist trong README.
