package com.ssalab.logger.ui.help;

import android.content.Context;
import android.content.ContextWrapper;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.Lifecycle;
import com.ssalab.logger.ui.overview.ActionCatalogueDialogFragment;

/** Contextual, user-facing help shared by the app screens. */
public final class UserGuide {
    private UserGuide() { }
    private static void show(Context context, String title, String message) {
        open(context, GuideDialogFragment.text(title, message), "guide_detail");
    }
    public static void center(Context context) { open(context, GuideDialogFragment.index(), "guide_center"); }
    public static void actions(Context context) { open(context, new ActionCatalogueDialogFragment(), ActionCatalogueDialogFragment.TAG); }
    public static void information(Context context, String title, String message) { show(context, title, message); }

    private static void open(Context context, DialogFragment dialog, String tag) {
        Context current = context;
        while (!(current instanceof FragmentActivity) && current instanceof ContextWrapper) {
            Context next = ((ContextWrapper)current).getBaseContext();
            if (next == current) return;
            current = next;
        }
        if (!(current instanceof FragmentActivity)) return;
        FragmentActivity activity = (FragmentActivity)current;
        // A posted transaction avoids re-entrant show/dismiss callbacks. Re-check after posting.
        activity.getWindow().getDecorView().post(() -> {
            if (activity.isFinishing() || activity.isDestroyed()
                    || !activity.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED)) return;
            FragmentManager manager = activity.getSupportFragmentManager();
            if (!manager.isStateSaved() && manager.findFragmentByTag(tag) == null) dialog.showNow(manager, tag);
        });
    }

    public static void history(Context context) {
        show(context, com.ssalab.logger.ui.AppText.t("Dữ liệu và lịch sử"), com.ssalab.logger.ui.AppText.t("Dữ liệu → Cảm biến\nXem các file tín hiệu đã tải từ thiết bị và chọn hoạt động cần phân tích.\n\n")
                + com.ssalab.logger.ui.AppText.t("Dữ liệu → Nhận diện\nXem phiên đã lưu, mới nhất ở đầu. Vuốt lên để xem các phiên trước.\n\n")
                + com.ssalab.logger.ui.AppText.t("Lịch sử\nGồm cả phiên thu dữ liệu và phiên nhận diện. Chạm vào một phiên để xem chi tiết. Nút thùng rác xóa phiên đã chọn; Xóa tất cả cần xác nhận.\n\n")
                + com.ssalab.logger.ui.AppText.t("Hiểu các ký hiệu\nĐang nhận diện là giai đoạn app đang xác nhận thay đổi hoạt động. Dấu — nghĩa là chưa có độ tin cậy phù hợp cho kết quả đó."));
    }
    public static void overview(Context context) {
        show(context, com.ssalab.logger.ui.AppText.t("Bắt đầu theo dõi"), 
                com.ssalab.logger.ui.AppText.t("1. Kết nối thiết bị\nVào Cài đặt, bật Bluetooth và quét. Chạm tên thiết bị cần dùng. Popup kết nối xuất hiện ngay tại màn hình bạn đang xem. Nhấn Tiếp tục để đóng hoặc Xem thiết bị để mở Cài đặt. Huy hiệu xanh Sẵn sàng cho biết kết nối đã được thiết lập.\n\n")
                + com.ssalab.logger.ui.AppText.t("2. Đeo thiết bị\nCố định cảm biến ở vị trí bạn đã dùng khi thu dữ liệu. Tránh để thiết bị xê dịch khi hoạt động.\n\n")
                + com.ssalab.logger.ui.AppText.t("3. Bắt đầu nhận diện\nNhấn Bắt đầu nhận diện. Hành động và biểu đồ cập nhật khi thiết bị gửi kết quả. Chú thích dưới hoạt động cho biết app đang chờ, đang xác nhận hay đã có kết quả. Khi hiển thị Ngã, điện thoại rung lặp đến khi chuyển trạng thái khác. Dừng nhận diện hoặc mất kết nối cũng dừng rung. Đang nhận diện xuất hiện khi kết quả chưa đủ chắc chắn; đây không phải lúc nào cũng là một nhãn do mô hình dự đoán.\n\n")
                + com.ssalab.logger.ui.AppText.t("4. Xem rõ khi vận động\nTổng quan hiển thị hình động lớn, tên trạng thái nằm bên dưới. Độ tin cậy và thời gian cập nhật theo phiên đang chạy. Màn hình giữ sáng khi đang nhận diện ở Tổng quan; rời app hoặc dừng phiên sẽ bỏ giữ sáng.\n\n")
                + com.ssalab.logger.ui.AppText.t("5. Kết thúc phiên\nNhấn Dừng và lưu phiên, chờ popup Đã lưu phiên thành công rồi chọn Hoàn tất. Biểu đồ giữ lại để xem; bắt đầu phiên mới sẽ xóa đường biểu đồ cũ. Kết quả gần nhất cho biết hoạt động không còn được cập nhật trực tiếp. Chạm Trợ giúp → 11 hành động hỗ trợ để xem danh mục; vuốt lên để xem Nhảy và Leo thang. Đang nhận diện là trạng thái chuyển tiếp bổ sung.\n\n")
                + com.ssalab.logger.ui.AppText.t("Muốn tạo dữ liệu mới?\nDùng tab Thu dữ liệu để chọn hành động và ghi một phiên riêng."));
    }
    public static void charts(Context context) {
        show(context, com.ssalab.logger.ui.AppText.t("Cách đọc biểu đồ"), 
                com.ssalab.logger.ui.AppText.t("Độ tin cậy\nCon số dưới hoạt động thuộc đúng nhãn đang hiển thị. Dấu — nghĩa là chưa có độ tin cậy phù hợp, app đang xác nhận chuyển động, đang giữ thông báo ngã hoặc kết quả đã cũ. Biểu đồ Độ tin cậy hiển thị điểm của dự đoán gốc từ thiết bị, trước bước xác nhận của app; vì vậy có thể khác con số ở thẻ hoạt động. Đây là điểm mô hình, không phải tỷ lệ chính xác đã kiểm chứng. Trục ngang là thời gian phiên; trục dọc từ 0 đến 100%.\n\n")
                + com.ssalab.logger.ui.AppText.t("Gia tốc và con quay\nChế độ Cả hai hiển thị đồng thời Accelerometer (gia tốc) ở trên và Gyroscope (con quay) ở dưới. Hai biểu đồ dùng cùng trục thời gian và thang giá trị riêng. X, Y, Z là ba trục chuyển động; màu đường khớp với chú giải. Chạm Cả hai ở góc biểu đồ để chọn Gia tốc, Con quay hoặc Độ tin cậy. Gia tốc phản ánh thay đổi chuyển động; con quay phản ánh chuyển động xoay. Giá trị cảm biến giữ nguyên theo dữ liệu thiết bị gửi.\n\n")
                + com.ssalab.logger.ui.AppText.t("Khoảng thời gian hiển thị\nĐộ tin cậy hiển thị 30 giây gần nhất. Tín hiệu cảm biến hiển thị cửa sổ 10 giây, đủ mẫu ở tần số 100–200 Hz. Thang đo mở rộng ngay khi có chuyển động lớn và thu nhỏ sau khi tín hiệu ổn định để dễ quan sát. Các đỉnh tín hiệu được giữ lại; trục thời gian cuộn liên tục giữa các lần nhận mẫu.\n\n")
                + com.ssalab.logger.ui.AppText.t("Nếu biểu đồ chưa chạy\nKiểm tra kết nối, nhấn Bắt đầu nhận diện và chờ thiết bị gửi dữ liệu. Biểu đồ phản hồi theo mẫu cảm biến nhận được; tốc độ phản hồi còn phụ thuộc thiết bị và Bluetooth. App không tự tạo đường biểu đồ khi chưa nhận được kết quả."));
    }
    public static void collection(Context context) {
        show(context, com.ssalab.logger.ui.AppText.t("Thu một phiên dữ liệu"), 
                com.ssalab.logger.ui.AppText.t("1. Chuẩn bị\nKết nối thiết bị trong Cài đặt và dừng nhận diện nếu đang chạy.\n\n")
                + com.ssalab.logger.ui.AppText.t("2. Chọn hành động\nChọn hành động có sẵn hoặc Thêm hành động mới bằng mã, tên tiếng Việt và tên tiếng Anh. Thu gộp hiển thị tất cả trạng thái trong thiết lập phiên; chọn trạng thái tiếp theo rồi bấm Bắt đầu thu. Nhãn mới dùng để thu dữ liệu, cần firmware hỗ trợ; muốn nhận diện phải huấn luyện lại mô hình.\n\n")
                + com.ssalab.logger.ui.AppText.t("3. Chọn tần số và thời gian\n50 Hz tương ứng 50 mẫu mỗi giây; 100 Hz tương ứng 100 mẫu mỗi giây. Dùng cùng cấu hình với bộ dữ liệu của bạn.\n\n")
                + com.ssalab.logger.ui.AppText.t("4. Thu dữ liệu\nNhấn Bắt đầu thu, thực hiện hành động đã chọn. App tự dừng khi đủ thời gian hoặc bạn có thể nhấn Dừng thu. Giữ app mở trong quá trình thu.\n\n")
                + com.ssalab.logger.ui.AppText.t("5. Kiểm tra và lưu\nXem số mẫu, tần số thực tế và kết quả phiên. Vào Cài đặt → Điều khiển file TXT để tải bản sao về điện thoại."));
    }
    public static void settings(Context context) {
        show(context, com.ssalab.logger.ui.AppText.t("Kết nối và quản lý thiết bị"), 
                com.ssalab.logger.ui.AppText.t("Trạng thái thiết bị\nMục đầu tiên cho biết kết nối, thẻ SD và phản hồi gần nhất. Chưa có dữ liệu nghĩa là thiết bị chưa gửi thông tin đó.\n\n")
                + com.ssalab.logger.ui.AppText.t("Giao diện\nChọn Sáng, Tối hoặc Hệ thống ngay trong hàng lựa chọn gọn. App nhớ lựa chọn. Nếu đang có phiên hoặc thao tác file, lựa chọn mới được áp dụng sau khi tác vụ kết thúc.\n\n")
                + com.ssalab.logger.ui.AppText.t("Bluetooth\nBật Bluetooth trên điện thoại, cho phép các quyền app yêu cầu, rồi nhấn Quét thiết bị. Danh sách chỉ hiện thiết bị có tên. Chạm tên thiết bị để kết nối. Khi sẵn sàng, popup kết nối xuất hiện trên mọi tab và điện thoại rung ngắn nếu có hỗ trợ rung. Nếu không thấy thiết bị, kiểm tra nguồn, tên Bluetooth và đưa thiết bị lại gần.\n\n")
                + com.ssalab.logger.ui.AppText.t("File TXT\nDanh sách file cho phép xem các file trên thiết bị. Tải về máy sẽ tạo bản sao ở vị trí bạn chọn trên điện thoại. Giữ kết nối trong lúc tải.\n\n")
                + com.ssalab.logger.ui.AppText.t("Xóa file\nTải các file cần giữ trước khi xóa toàn bộ dữ liệu trên thiết bị.\n\n")
                + com.ssalab.logger.ui.AppText.t("Thông tin và phiên bản\nThông tin tập hợp hướng dẫn sử dụng và danh mục 11 hành động. Về thiết bị hiển thị tên, kết nối và chi tiết Bluetooth đã lưu. Về ứng dụng hiển thị phiên bản app đang cài trên điện thoại. Chưa được cung cấp nghĩa là thiết bị chưa gửi thông tin phiên bản đó.\n\n")
                + com.ssalab.logger.ui.AppText.t("Thu dữ liệu\nChức năng này nằm ở tab Thu dữ liệu trên thanh điều hướng."));
    }
}
