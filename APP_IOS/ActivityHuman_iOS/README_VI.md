# ActivityHuman iOS / iPadOS — sửa thu gộp

Bản này chỉnh trực tiếp dự án `ActivityHuman_iOS_iPadOS (1).zip` bạn đã chạy được. Giữ iOS 16+, iPhone/iPad, logo, 13 sprite sheet, cấu trúc project, OTA controller và mã định danh `example.ssalab.ios` để có thể cập nhật app cũ với cùng Team và giữ Documents. Không dùng dự án SSALabLogger tạo trước đó thay thế.

## Mở dự án

1. Giải nén toàn bộ thư mục, mở `ActivityHuman.xcodeproj`.
2. Chọn scheme ActivityHuman, Team và thiết bị như bản đang chạy của bạn.
3. Build và chạy trên iPhone/iPad thật; cấp quyền Bluetooth. Simulator dùng kiểm tra giao diện.
4. Không cần thêm package. File `Resources/activity_training_metrics.json` đã được đăng ký trong Resources của project.

Nếu ghép vào project cũ để giữ cấu hình Team riêng, thay toàn bộ `Core`, `Services`, `Views`, `Tests` và thêm `Resources/activity_training_metrics.json` vào target/Copy Bundle Resources. Giữ nguyên Assets.xcassets. Ưu tiên mở project kèm theo để không bỏ sót thay đổi.

## Những lỗi đã sửa

- Bắt đầu thu gộp giữ tên từ `writing to file:` và `RECORD:`, không gán cố định `dataset all.txt`.
- `DATASET:SAVED,` được đọc theo tiền tố, chấp nhận file đánh số như `dataset all (17).txt`. Không kết thúc nhầm phiên bằng một xác nhận thuộc file khác.
- Tạo bản BLE cục bộ từ lúc gửi START/DATASET; chỉ chuyển sang đang thu khi nhận xác nhận. Thời gian thu riêng bắt đầu tính khi được xác nhận.
- Chạm hành động khác khi đang thu gộp gửi `DATASET_LABEL`. Khóa thao tác đổi trong lúc chờ; chỉ ghi với nhãn đã được thiết bị xác nhận. Dừng vẫn dùng được trong lúc chờ/đổi.
- STOP/RESULT của thu gộp không được coi là xác nhận đã lưu SD; chờ `DATASET:SAVED`. Timeout/mất kết nối giữ bản BLE và đánh dấu chưa xác nhận.
- Thu riêng đợi RESULT để lưu số liệu cuối; nhận diện kết thúc theo loại phiên, kể cả khi app đã chuyển sang trạng thái đang dừng.
- TXTReader đọc được file SD 7 cột có dấu `;`, file thu gộp 8 cột có nhãn và file BLE 9 cột có segment; bỏ dòng `#LABEL` và header CSV.
- Reset mốc cập nhật biểu đồ giữa các phiên để phiên mới có cùng số mẫu không bị giữ màn hình cũ.

## Chức năng bổ sung và đối chiếu Android

| Phần | Hành vi trong bản iOS này |
|---|---|
| Thu riêng / thu gộp | Giữ START / DATASET / DATASET_LABEL, 50–100 Hz, phút và giây cho thu riêng |
| Điều khiển | Nút bắt đầu/dừng, thời gian, số mẫu nằm trên phần hành động; cuộn tới điều khiển khi bắt đầu |
| Chọn hành động | Cùng lưới ô gọn và chuyển động trong cả hai kiểu thu; hỗ trợ cỡ chữ trợ năng |
| Hành động mới | Mã và tên Việt/Anh; chọn GIF thật tối đa 10 MB, lưu cùng app và phát trong các view hành động |
| Popup sau thu | Vẽ: tải đúng file SD rồi mở biểu đồ. Không vẽ: không gửi DOWNLOAD, không đọc file để vẽ |
| Lịch sử thu gộp | Lưu cả phiên, tất cả đoạn hành động, tên file thật, bản BLE, xác nhận SD và số liệu cuối |
| Chi tiết phiên | Xuất bản BLE, tải/xuất bản SD đầy đủ, mở biểu đồ cục bộ hoặc tải SD để vẽ |
| Số liệu | Phân biệt mẫu BLE thực nhận với mẫu ghi SD; Hz thực, mất/trùng mẫu lấy RECORD/RESULT |
| File trên thiết bị | LOAD, DOWNLOAD theo chỉ số hoặc DOWNLOAD_PATH theo tên, tiến trình, hủy, CLEAR có xác nhận |
| Nhận diện | Nhận PREDICT_STABLE ngay, ưu tiên hơn PREDICT/ACTION; giữ trạng thái ngã 2 giây như Android |
| Nhận diện lưu phiên | Danh sách hành động, raw IMU cục bộ và CSV kết quả/confidence; đọc tên file từ TRACKING khi firmware hỗ trợ |
| Cảnh báo ngã | Popup, âm thanh, rung khi chưa xác nhận, thông báo cục bộ khi có quyền; iPad có thể không rung |
| Mô hình | Đóng gói metadata Android; hiển thị accuracy/recall khi có số liệu hợp lệ; -1 hiển thị chưa có dữ liệu |
| Ngôn ngữ / chủ đề | Dùng state của bản đang chạy, không tạo lại cửa sổ app khi đổi Việt/Anh hoặc sáng/tối |
| BLE và OTA | Giữ quét/kết nối lại, hàng đợi ghi có ACK, cập nhật BLE/Wi-Fi từ bản gốc |

Giảm tần suất cập nhật giao diện từ 20 xuống 5 lần/giây. GIF tự thêm được giải mã nền, cache giới hạn 40 MB, ảnh tối đa 256 px và tối đa khoảng 80 khung. Sprite sheet mặc định giữ nguyên. Timeout tải file không còn tạo mới ở từng gói BLE. Đọc biểu đồ TXT vẫn chạy nền; giới hạn 50.000 mẫu đầu như bản gốc, không cắt file xuất.

File SD tải về được lưu riêng vào `sdFile`, không ghi đè bản BLE ban đầu. Các trường lịch sử/GIF mới đều tùy chọn; JSON cũ vẫn đọc được. Các file CSV cảm biến nhập từ Files được liệt kê khi mở lại app. CSV confidence nhận diện xuất trong chi tiết phiên, không đưa vào danh sách IMU.

## Thử thu gộp

1. Kết nối ESP32, chọn Thu gộp → Đi bộ → Bắt đầu.
2. Kiểm tra app nhận `writing to file: dataset all (n).txt` và `DATASET:RECORD,Walking`.
3. Chạm Chạy bộ: chờ PAUSE rồi RECORD; trong lúc đợi không bấm đổi lần hai.
4. Đổi thêm Ngồi, rồi Dừng. Firmware trả RESULT, STOP và DATASET:SAVED với cùng tên file.
5. Chọn Không vẽ: không có lệnh DOWNLOAD hoặc thanh tải. Mở Lịch sử: phiên thu gộp có đủ các hành động và bản BLE để chia sẻ.
6. Vào chi tiết phiên, tải bản SD. Xem được dữ liệu/biểu đồ có nhãn và dấu `;`, xuất được cả hai bản.
7. Thu lần nữa: tên `(n)` khác, các file cũ không bị ghi đè. Thử mất BLE khi đổi hoặc dừng: lưu cục bộ với trạng thái chưa xác nhận.

Firmware phải hỗ trợ các lệnh DATASET và DOWNLOAD_PATH như file ESP32 bạn đã gửi. Nhãn tự thêm chỉ phục vụ thu dữ liệu; không tự bổ sung lớp vào LSTM. OTA chỉ hoạt động với firmware có OB_* hoặc OTA_*; các file `.ino` đã gửi trong cuộc trao đổi này không có các handler OTA đó. Không sửa hay nạp firmware trong gói này.

## Kiểm tra trên Mac

```sh
bash scripts/check_on_mac.sh
```

Script chạy kiểm tra cấu trúc, 15 ca `swift test` và build simulator bằng Xcode. Môi trường chỉnh sửa lần này không có Swift/Xcode, nên mới chạy kiểm tra cấu trúc và so sánh tài nguyên; chưa chạy 15 ca Swift test, build hoặc thử BLE trên thiết bị.

Tiếp tục kiểm tra trên thiết bị thật: thu riêng 10 giây, thu gộp ba hành động, cả hai lựa chọn popup, tải/hủy tải, lịch sử sau mở lại, GIF mới, thay ngôn ngữ, iPad xoay màn hình, mất kết nối và cảnh báo ngã. App giữ cơ chế tiền cảnh của bản gốc: khi ra nền, yêu cầu dừng và lưu; không bảo đảm timer thu riêng chạy chính xác khi iOS treo/tắt app.
