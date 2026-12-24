# Human Activity VS2

VS2 là bản sao dự án giải mã A. Mã gói com.ssalab.logger.vs2, phiên bản 2.8 (mã 37). Bản đóng gói VS1 ở thư mục cha giữ nguyên APK đầu vào, bộ công cụ và mã tham khảo. Khi giải nén VS2.zip, giữ APK gốc bên cạnh thư mục VS2 để dùng verify.py. Build chỉ cần thư mục VS2 và công cụ trên máy.

## Thu gộp và điều khiển cầu thang

Mỗi kịch bản mở một tệp thu gộp trên thẻ nhớ của từng cảm biến. Điện thoại tạo một CSV cho mỗi kịch bản, gồm mẫu BLE của các thiết bị, vị trí, nhãn, sự kiện đổi nhãn và xác nhận tệp SD. Với 2 cảm biến và 3 kịch bản, mỗi thẻ có 3 tệp, điện thoại có 3 CSV. Chọn Các phiên đã thu để xuất từng CSV.

- Với Đi bộ → Lên cầu thang → Đứng, app tiếp tục thu Đi bộ cho đến khi bấm **Bắt đầu Lên cầu thang**. Khi cả nhóm xác nhận, điện thoại bíp và đồng hồ đếm tăng. Đi hết cầu thang thì bấm **Đã đi hết · Chuyển sang Đứng**. Chờ bíp để chuyển động tác. Xuống cầu thang hoạt động tương tự.
- Hai đầu đoạn cầu thang đều do người dùng quyết định. Có thể bấm trước hoặc sau mốc thời lượng trong CSV. Lời nhắc dựa trên thời gian tham khảo. Bấm ngay lúc đang đọc sẽ ngắt lời nhắc để gửi lệnh. Trong khi chờ bấm, cảm biến tiếp tục thu nhãn hiện tại.
- Kịch bản bắt đầu bằng cầu thang sẽ chờ nút bắt đầu sau lời nhắc. Kịch bản kết thúc bằng cầu thang sẽ chờ nút kết thúc để lưu. Nếu hai động tác cầu thang liền nhau, một lần bấm chuyển giữa chúng.
- Áp dụng cho mã UpStair và DownStair trong mọi kịch bản, kể cả bản đã lưu. Climbing là leo thang riêng. Thời lượng hiển thị có dấu ≈ là ước tính.

## Chọn và xem trước

- Sau khi nhập CSV có nhiều kịch bản, chạm **Chọn riêng**. Chạm tên để xem thời lượng, khoảng thời gian và thứ tự từng hành động. Chọn **Chọn thu kịch bản này** để chuẩn bị thu một kịch bản hoặc **Quay lại** để xem mục khác. **Chọn nhiều** cho phép đánh dấu một nhóm trong lần nhập.
- **Bộ vừa nhập** mở lại danh sách của lần nhập gần nhất. Nếu CSV đã được nhập ở phiên bản cũ, vào **Thư viện** và chạm tên để xem trước. Nhập lại sẽ tạo bản sao.
- Trước khi thu, vuốt ngang để xem chuỗi hoặc bấm **Xem toàn bộ**. Bấm **Chỉnh sửa** để đổi các bước. Khi chạy nhiều kịch bản, chạm tên từng mục để xem trước.
- Trong lúc thu, thẻ xanh đậm hiển thị trạng thái bước hiện tại, thẻ vàng là bước tiếp theo, thẻ xám có dấu ✓ là bước đã xong. Thanh tiến độ tính theo thời lượng bước. Dải tự cuộn khi đổi bước. Nếu sắp chuyển kịch bản, tên động tác đầu tiên của kịch bản sau hiện bên dưới.

## Chạy nhiều kịch bản

- Chạm **Chọn kịch bản** ở màn hình chính hoặc màn hình thu nhóm. Đánh dấu theo thứ tự muốn chạy, hoặc chọn tất cả rồi nhấn **Dùng**. Dùng ↑ và ↓ để đổi thứ tự. Danh sách này được lưu trên máy. Chọn một kịch bản để sửa từng bước.
- Khi nhập ZIP, nhấn **Dùng cả bộ** để chọn riêng các kịch bản vừa nhập. Bộ 15 kịch bản 100 Hz có 401 bước. Mỗi bước được đặt ngẫu nhiên một lần từ 3 đến 7 giây, với 6 đến 7 giây cho bước trước Ngã, Lên cầu thang hoặc Xuống cầu thang.
- Bấm **Bắt đầu thu** để chạy liên tiếp. Cuối mỗi kịch bản, điện thoại đọc trước động tác đầu của kịch bản sau. Chờ bíp để chuyển động tác. CSV từng kịch bản có thêm plan_index, plan_name, plan_step và hz. Cột step đếm từ đầu phiên.

## Một người đeo nhiều cảm biến

1. Vào màn hình chọn chế độ, Thu dữ liệu hoặc Cài đặt → Kịch bản · Thu nhiều thiết bị. Dừng phiên thu đơn hoặc nhận diện trước khi chuyển. Nếu đang kết nối đơn, app hỏi trước khi ngắt. Khi quay về cần nối lại thiết bị đơn.
2. Tạo mới, nhập tên và chọn 50 hoặc 100 Hz. Thêm từng hành động, đặt thời lượng từ 0,1 giây. Chạm trực tiếp vào tên hành động để chọn, hoặc gõ số giây ngay trên dòng, ví dụ 2,1 hoặc 4.6. Mốc thời gian tự cập nhật. Nhấn Lưu để giữ thay đổi. Mũi tên đổi thứ tự. Tổng thời gian chỉ tính lúc thu. Một bước cũng là một phiên thu nhóm hợp lệ.
3. Lưu, lưu bản sao hoặc mở Thư viện để sửa, xóa. Mỗi kịch bản có một định danh riêng trong bộ nhớ app. Không đặt hạn mức số kịch bản, vẫn phụ thuộc dung lượng và RAM. Xuất JSON để giữ bản dự phòng trước khi gỡ app.
4. Bật Bluetooth và cấp quyền quét, kết nối. Trên Android cũ cần bật vị trí. Bấm Quét và kết nối BLE, chọn từng cảm biến, Xong. Đặt vị trí riêng như Thắt lưng, Chân trái, Chân phải. Chỉ giữ các thiết bị đã sẵn sàng. Số kết nối phụ thuộc điện thoại, firmware và băng thông.
5. Cài giọng đọc tiếng Việt trong bộ chuyển văn bản thành giọng nói Android. Bật âm lượng đa phương tiện, kiểm tra đường ra loa và bấm **Nghe thử giọng đọc và tiếng bíp**. Giữ app ở màn hình thu. Rời màn hình khi chạy sẽ yêu cầu dừng.
6. Bấm **Bắt đầu thu gộp**. Điện thoại đọc tên bước đầu, chờ đọc xong rồi gửi lệnh thu. Khi tất cả thiết bị xác nhận, điện thoại phát một tiếng bíp 180 ms và bắt đầu tính giờ. Hãy bắt đầu hoặc chuyển động tác khi nghe bíp.
   - Khi còn 3 giây, điện thoại chỉ đọc tên động tác tiếp theo. Vẫn thực hiện động tác hiện tại trong lúc nghe. Với bước dài tối đa 3 giây, lời nhắc bắt đầu sau 0,25 giây hoặc ở giữa bước nếu bước ngắn hơn 0,5 giây.
   - Hết thời lượng của bước tự động, app chờ đọc xong và đổi nhãn trong cùng tệp. Cuối kịch bản mới gửi STOP và đợi tất cả cảm biến báo đã lưu trước khi bắt đầu kịch bản sau. Giữ động tác cũ trong lúc chờ. Tiếng bíp tiếp theo chỉ phát khi cả nhóm xác nhận đang thu bước mới.
   - Bước cuối của cả phiên không có lời nhắc tiếp theo. Khi kết thúc, app hiện kết quả phiên. Để giảm độ trễ âm thanh, nên dùng loa điện thoại.
7. Mở Các phiên đã thu để xuất CSV. Mỗi dòng có thời gian tính từ đầu phiên, thời gian hệ thống, địa chỉ BLE, vị trí, số bước, mã hành động, sự kiện, thời gian cảm biến nếu có và sáu trục IMU. Lọc event=IMU khi phân tích mẫu. Các dòng khác mô tả lệnh, phản hồi, tên tệp và kết quả. Nếu firmware chỉ lưu thẻ nhớ, số mẫu IMU trên điện thoại có thể bằng 0. CSV này nằm riêng với lịch sử thu đơn.

## Nhập kịch bản CSV

Chọn **Nhập CSV / JSON / ZIP**. Mỗi dòng là một hành động, theo đúng thứ tự trong tệp. Dùng [mẫu ngắn](examples/mau-kich-ban.csv) hoặc [15 kịch bản trong một CSV](examples/15-kich-ban-100Hz-3-7s.csv). Lưu ở dạng CSV UTF-8. App đọc cả CSV trong thư mục con của ZIP.

- Hai cột bắt buộc là Hành động (action) và Thời lượng (giây) (seconds). Nhập tên tiếng Việt hoặc mã trong danh mục. Thời lượng từ 0,1 giây, tối đa 3 chữ số thập phân.
- Cột Kịch bản (name) nhóm các dòng trùng tên, ô trống dùng lại tên gần nhất. Nếu thiếu cột này, app dùng tên tệp. Cột Hz nhận 50 hoặc 100, mặc định 100. Mỗi kịch bản dùng một tần số.
- Dùng dấu chấm phẩy, dấu phẩy hoặc tab để phân cột. Với dấu phẩy phân cột, đặt số thập phân dạng "4,6" trong ngoặc kép hoặc nhập 4.6.
- Nếu có lỗi, sửa dòng được báo rồi nhập lại tệp. Mỗi lần nhập thành công tạo các bản mới.

## JSON

Chọn **Nhập CSV / JSON / ZIP** rồi chọn [15 kịch bản 100 Hz](examples/15-kich-ban-100Hz.zip) trực tiếp. App đọc cả thư mục con, lưu từng kịch bản hợp lệ và báo số lỗi. Bạn có thể chọn nhiều tệp JSON và ZIP cùng lúc. Giới hạn mỗi JSON là 4 MB, tổng dung lượng giải nén mỗi ZIP là 64 MB với tối đa 10.000 mục. Mỗi tệp là một đối tượng như [ví dụ](examples/di-bo.json). name là tên, hz có thể bỏ qua để dùng 50, steps là mảng theo thứ tự. Mỗi phần tử có action và seconds. Trong JSON, dùng dấu chấm cho số thập phân, ví dụ 2.1. Dùng đúng chữ hoa thường của mã. App lấy tên đọc tiếng Việt từ danh mục đang có, kể cả hoạt động tự thêm trong phần thu đơn. Hãy xuất một kịch bản mẫu để xem tên mã. Nhập tạo bản mới, không ghi đè kịch bản cũ.

Mã mặc định gồm Walking, Standing, Lying, Sitting, Jogging, WalkStoop, Slithering, Crawling, Falling, Jumping, Climbing, UpStair, DownStair, Rising, LyingDown, StandUp, SittingDown.

## Giao thức và giới hạn

Mỗi thiết bị cần hỗ trợ BLE UART 6E400001, RX 6E400002 và TX 6E400003 như bản A. Lệnh DATASET,<mã>,<Hz> dùng UTF-8, phản hồi phân cách bằng $. Cần DATASET:RECORD,<mã> trong 10 giây và DATASET:SAVED,<tệp> trong 12 giây sau STOP. Khi chuyển nhãn trong cùng kịch bản, app gửi DATASET_LABEL,<mã>. Firmware ESP32 trong dự án báo DATASET:PAUSE,<mã>, nghỉ khoảng 1 giây rồi báo DATASET:RECORD,<mã>. Nhãn liền nhau giống nhau tiếp tục trong cùng đoạn trên thẻ, CSV vẫn phân biệt số bước. Dừng thủ công hoặc lỗi sẽ kết thúc sớm phiên thu.

Gửi lệnh lần lượt trong cùng vòng điều phối. Không đồng bộ đồng hồ phần cứng. CSV gắn nhãn theo phản hồi từng cảm biến, bỏ qua lúc thiết bị báo tạm nghỉ. Tần số BLE có thể thấp hơn số mẫu thực ghi trên thẻ nhớ. Nếu mất BLE, app gửi STOP cho các thiết bị còn liên lạc và đánh dấu lỗi. Kiểm tra thủ công cảm biến mất liên lạc hoặc khi hệ điều hành đóng app. Chờ TTS tối đa 30 giây. Nếu giọng Việt lỗi thì dừng, không tự chuyển sang ngôn ngữ khác.

## Sửa và build

## Sửa và build

Mở VS2 bằng VS Code. Chỉnh Java ở features/com/ssalab/extra. Studio phụ trách màn hình và phiên thu, UiTheme cung cấp token giao diện sáng/tối Material 3, Plan lưu JSON, Sensor điều khiển từng GATT, Sequence điều phối thời gian. OpenStudio là nút trong decoded/res/layout/fragment_device.xml và fragment_workspace.xml. Phần cũ dùng Smali và tài nguyên bản A. Chạy python build.py hoặc Ctrl+Shift+B trên máy đã thiết lập. Đầu ra out/Human-Activity-VS2.apk ký bằng khóa debug. Kiểm tra bằng python verify.py.

Kiểm thử bộ điều phối không cần thiết bị, chạy từ VS2

```powershell
javac -encoding UTF-8 -d out/test features/com/ssalab/extra/Sequence.java tests/SequenceTest.java
java -ea -cp out/test com.ssalab.extra.SequenceTest
```

