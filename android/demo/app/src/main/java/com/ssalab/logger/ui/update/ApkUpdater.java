package com.ssalab.logger.ui.update;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import androidx.core.content.pm.PackageInfoCompat;
import java.io.*;
import java.net.URL;
import java.util.*;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;

/** User-initiated APK staging. Never trusts a filename or download server as proof of identity. */
public final class ApkUpdater {
    private static final ApkUpdater INSTANCE = new ApkUpdater();
    public static ApkUpdater get() { return INSTANCE; }
    private final java.util.concurrent.ExecutorService worker = Executors.newSingleThreadExecutor();
    public volatile boolean busy;
    public volatile int progress = -1;
    public volatile String status = com.ssalab.logger.ui.AppText.t("Tải APK từ liên kết HTTPS hoặc chọn file đã tải về.");
    public volatile File ready;
    private volatile boolean cancelled;
    private static final long MAX_BYTES = 150L * 1024 * 1024;
    private ApkUpdater() {}
    public void cancel() { cancelled = true; status = com.ssalab.logger.ui.AppText.t("Đang hủy tải…"); }
    private synchronized boolean begin() {
        if (busy) return false;
        busy = true; cancelled = false; ready = null; progress = -1;
        status = com.ssalab.logger.ui.AppText.t("Đang chuẩn bị bản cập nhật…"); return true;
    }
    public void download(Context supplied, String address) {
        if (!begin()) return;
        Context context = supplied.getApplicationContext();
        worker.execute(() -> {
            HttpsURLConnection connection = null;
            try {
                URL url = new URL(address.trim());
                for (int redirects = 0; ; redirects++) {
                    if (!"https".equalsIgnoreCase(url.getProtocol()) || url.getHost().isEmpty() || url.getUserInfo() != null)
                        throw new IOException(com.ssalab.logger.ui.AppText.t("Chỉ nhận liên kết HTTPS trực tiếp đến APK."));
                    if (cancelled) throw new IOException(com.ssalab.logger.ui.AppText.t("Đã hủy tải."));
                    connection = (HttpsURLConnection) url.openConnection();
                    connection.setConnectTimeout(15000); connection.setReadTimeout(15000);
                    connection.setInstanceFollowRedirects(false);
                    int code = connection.getResponseCode();
                    if (code >= 300 && code < 400) {
                        String location = connection.getHeaderField("Location");
                        if (redirects >= 5 || location == null) throw new IOException(com.ssalab.logger.ui.AppText.t("Liên kết chuyển hướng không hợp lệ."));
                        url = new URL(url, location); connection.disconnect(); continue;
                    }
                    if (code != 200) throw new IOException(com.ssalab.logger.ui.AppText.t("Máy chủ trả về HTTP ") + code);
                    long size = connection.getContentLengthLong();
                    try (InputStream in = connection.getInputStream()) { stage(context, in, size); }
                    break;
                }
            } catch (Exception e) { fail(e); }
            finally { if (connection != null) connection.disconnect(); busy = false; }
        });
    }
    public void select(Context supplied, Uri uri) {
        if (!begin()) return;
        Context context = supplied.getApplicationContext();
        worker.execute(() -> {
            try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException(com.ssalab.logger.ui.AppText.t("Không đọc được file APK."));
                stage(context, in, -1);
            } catch (Exception e) { fail(e); }
            finally { busy = false; }
        });
    }
    private void fail(Exception e) { ready = null; status = e.getMessage() == null ? com.ssalab.logger.ui.AppText.t("Không chuẩn bị được APK.") : e.getMessage(); }
    private void stage(Context context, InputStream in, long expected) throws Exception {
        if (expected > MAX_BYTES) throw new IOException(com.ssalab.logger.ui.AppText.t("APK vượt quá 150 MB."));
        File dir = new File(context.getCacheDir(), "updates");
        if (!dir.exists() && !dir.mkdirs()) throw new IOException(com.ssalab.logger.ui.AppText.t("Không tạo được thư mục cập nhật."));
        File part = new File(dir, "pending.part");
        File apk = new File(dir, "update.apk");
        boolean completed = false;
        try {
            try (FileOutputStream out = new FileOutputStream(part)) {
                byte[] buffer = new byte[32768]; long total = 0; int read;
                while ((read = in.read(buffer)) != -1) {
                    if (cancelled) throw new IOException(com.ssalab.logger.ui.AppText.t("Đã hủy tải."));
                    total += read;
                    if (total > MAX_BYTES) throw new IOException(com.ssalab.logger.ui.AppText.t("APK vượt quá 150 MB."));
                    out.write(buffer, 0, read);
                    progress = expected > 0 ? (int)Math.min(99, total * 100 / expected) : -1;
                    status = expected > 0 ? com.ssalab.logger.ui.AppText.t("Đang tải APK · ") + progress + "%" : com.ssalab.logger.ui.AppText.t("Đang đọc APK · ") + total / 1024 + " KB";
                }
                if (expected >= 0 && total != expected) throw new IOException(com.ssalab.logger.ui.AppText.t("APK tải chưa đầy đủ."));
                out.getFD().sync();
            }
            if (cancelled) throw new IOException(com.ssalab.logger.ui.AppText.t("Đã hủy tải."));
            validate(context, part);
            if (apk.exists() && !apk.delete()) throw new IOException(com.ssalab.logger.ui.AppText.t("Không thay được file cập nhật trước."));
            if (!part.renameTo(apk)) throw new IOException(com.ssalab.logger.ui.AppText.t("Không hoàn tất được file APK."));
            ready = apk; progress = 100; status = com.ssalab.logger.ui.AppText.t("Đã kiểm tra bản cập nhật. Chạm Cài đặt để tiếp tục.");
            completed = true;
        } finally { if (!completed) part.delete(); }
    }
    @SuppressWarnings("deprecation")
    public static void validate(Context context, File apk) throws Exception {
        PackageManager pm = context.getPackageManager();
        int flags = Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
        PackageInfo incoming = pm.getPackageArchiveInfo(apk.getAbsolutePath(), flags);
        PackageInfo installed = pm.getPackageInfo(context.getPackageName(), flags);
        if (incoming == null || !context.getPackageName().equals(incoming.packageName))
            throw new IOException(com.ssalab.logger.ui.AppText.t("APK không phải ứng dụng ActivityHuman này."));
        if (PackageInfoCompat.getLongVersionCode(incoming) <= PackageInfoCompat.getLongVersionCode(installed))
            throw new IOException(com.ssalab.logger.ui.AppText.t("Hãy chọn APK có phiên bản mới hơn bản đang cài."));
        Signature[] a = Build.VERSION.SDK_INT >= 28 && incoming.signingInfo != null ? incoming.signingInfo.getApkContentsSigners() : incoming.signatures;
        Signature[] b = Build.VERSION.SDK_INT >= 28 && installed.signingInfo != null ? installed.signingInfo.getApkContentsSigners() : installed.signatures;
        if (a == null || b == null || a.length == 0 || a.length != b.length ||
                !new HashSet<>(Arrays.asList(a)).equals(new HashSet<>(Arrays.asList(b))))
            throw new IOException(com.ssalab.logger.ui.AppText.t("APK khác chữ ký. Cần bản được ký bằng cùng khóa với app đang cài."));
    }
}
