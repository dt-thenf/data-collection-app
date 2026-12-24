package com.ssalab.logger.data;

import android.bluetooth.le.ScanResult;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.ssalab.logger.ble.BleManager;

import java.nio.charset.StandardCharsets;
import java.util.List;

public final class BackgroundChartManager
        implements BleManager.Listener {

    private static BackgroundChartManager instance;

    public static synchronized BackgroundChartManager get(
            Context context
    ) {
        if (instance == null) {
            instance = new BackgroundChartManager(
                    context.getApplicationContext()
            );
        }

        return instance;
    }

    private final BleManager ble;
    private final ImuChartStore chartStore;
    private final CollectionDataCache dataCache;
    private final Handler handler =
            new Handler(Looper.getMainLooper());

    private String currentRemoteFile = "";
    private String requestedRemoteFile = "";
    private String cacheKey = "";
    private boolean drawChart = true;
    private final Context appContext;
    private String offeredRemoteFile = "";
    private final androidx.lifecycle.MutableLiveData<String> chartChoice = new androidx.lifecycle.MutableLiveData<>("");
    public androidx.lifecycle.LiveData<String> chartChoice() { return chartChoice; }

    private void offerChart(String file) {
        if (active || pending || !offeredRemoteFile.isEmpty()) return;
        offeredRemoteFile = file == null ? "" : file.trim();
        if (offeredRemoteFile.isEmpty() || offeredRemoteFile.equals("—")) return;
        chartChoice.setValue(offeredRemoteFile);
    }

    public void answerChartChoice(String file, boolean draw) {
        if (!file.equals(offeredRemoteFile)) return;
        offeredRemoteFile = "";
        chartChoice.setValue("");
        if (!draw) {
            AppState.get().setChartPreparing(false);
            AppState.get().setChartProgress(0, "");
            return;
        }
        boolean mergedFile=com.ssalab.logger.data.MergedFiles.isMerged(file);
        if (draw) {
            requestedRemoteFile = file; drawChart=draw;
            cacheKey=mergedFile ? MergedCollection.get(appContext).getLocalDataKey() : file;
            beginAfterResult();
        }
    }


    private boolean pending = false;
    private boolean active = false;

    private long expectedBytes = 0L;
    private long receivedBytes = 0L;

    private ImuChartStore.StreamCollector collector;

    private BackgroundChartManager(Context context) {
        appContext=context;
        ble = BleManager.get(context);
        chartStore = new ImuChartStore(context);
        dataCache = new CollectionDataCache(context);

        // Listener này sống cùng app, không phụ thuộc Fragment/tab.
        ble.addPersistentListener(this);
    }

    public void start() {
        // Chỉ dùng để ép singleton được khởi tạo từ MainActivity.
    }

    @Override
    public void onScanResults(List<ScanResult> results) {
        // Không dùng.
    }

    @Override
    public void onStatus(String message) {
        if (message == null) return;

        String lower =
                message.trim().toLowerCase(
                        java.util.Locale.ROOT
                );

        boolean disconnected =
                lower.contains("đã ngắt kết nối ble")
                || lower.contains("ble bị ngắt")
                || lower.contains("mất kết nối ble")
                || lower.contains("disconnected")
                || lower.contains("ble_disconnected");

        if (disconnected && (active || pending)) {
            cancelBecauseDisconnected();
        }
    }

    @Override
    public void onMessage(String message) {
        if (message == null || message.trim().isEmpty()) {
            return;
        }

        if (message.startsWith("writing to file:")) {
            String path =
                    message.substring(
                            message.indexOf(':') + 1
                    ).trim();

            if (!path.isEmpty()) {
                currentRemoteFile = path;
                AppState.get().setFileName(path);
            }

            return;
        }

        if (message.startsWith("FILE:")) {
            String path =
                    message.substring("FILE:".length()).trim();

            if (!path.isEmpty()) {
                currentRemoteFile = path;
                AppState.get().setFileName(path);
            }

            return;
        }

        if (message.startsWith("RESULT:")) {
            if (!MergedFiles.isMerged(currentRemoteFile)) offerChart(currentRemoteFile);
            return;
        }
        if (message.startsWith("DATASET:SAVED,")) {
            String file = message.substring("DATASET:SAVED,".length()).trim();
            if (MergedFiles.isMerged(file)) { currentRemoteFile=file; offerChart(file); }
            return;
        }

        if (!active) {
            return;
        }

        if (message.startsWith("DOWNLOAD_BEGIN:")) {
            String info =
                    message.substring(
                            "DOWNLOAD_BEGIN:".length()
                    ).trim();

            int comma = info.lastIndexOf(',');

            String remoteName =
                    comma >= 0
                            ? info.substring(0, comma).trim()
                            : info;

            long total = 0L;

            if (comma >= 0) {
                try {
                    total = Long.parseLong(
                            info.substring(comma + 1).trim()
                    );
                } catch (Exception ignored) {}
            }

            expectedBytes = Math.max(0L, total);
            receivedBytes = 0L;

            collector =
                    new ImuChartStore.StreamCollector(
                            remoteName
                    );

            dataCache.begin(cacheKey.isEmpty() ? remoteName : cacheKey);

            AppState.get().setChartPreparing(true);
            AppState.get().setChartProgress(
                    0,
                    com.ssalab.logger.ui.AppText.t("Đang tải TXT để tạo biểu đồ…")
            );

            return;
        }

        if (message.startsWith("DOWNLOAD_DATA:")) {
            String line =
                    message.substring(
                            "DOWNLOAD_DATA:".length()
                    );

            if (collector != null) {
                collector.accept(line);
            }

            dataCache.appendLine(line);

            receivedBytes +=
                    line.getBytes(
                            StandardCharsets.UTF_8
                    ).length + 1L;

            int percent = 0;

            if (expectedBytes > 0L) {
                percent =
                        (int) Math.min(
                                95L,
                                receivedBytes
                                        * 95L
                                        / expectedBytes
                        );
            }

            AppState.get().setChartProgress(
                    percent,
                    com.ssalab.logger.ui.AppText.t("Đang tải TXT để tạo biểu đồ…")
            );

            return;
        }

        if (message.equals("DOWNLOAD_END")) {
            finishSuccessfully();
            return;
        }

        if (message.startsWith("DOWNLOAD_ERROR")
                || message.startsWith("ERR_")
                || message.equals("DOWNLOAD_CANCELLED")) {
            fail(
                    com.ssalab.logger.ui.AppText.t("Không tạo được biểu đồ: ")
                            + message
            );
        }
    }

    private void beginAfterResult() {
        if (active || pending) {
            return;
        }

        pending = true;

        AppState.get().setChartPreparing(true);
        AppState.get().setChartProgress(
                0,
                com.ssalab.logger.ui.AppText.t("Đang chuẩn bị dữ liệu để vẽ biểu đồ…")
        );

        handler.postDelayed(
                this::requestExactFile,
                650
        );
    }

    private void requestExactFile() {
        pending = false;

        if (!ble.isConnected()) {
            cancelBecauseDisconnected();
            return;
        }

        if (Boolean.TRUE.equals(
                AppState.get()
                        .recording()
                        .getValue()
        )) {
            pending = true;

            handler.postDelayed(
                    this::requestExactFile,
                    350
            );

            return;
        }

        String file = requestedRemoteFile;

        if (file == null || file.trim().isEmpty()) {
            file = AppState.get().fileName().getValue();
        }

        active = true;
        expectedBytes = 0L;
        receivedBytes = 0L;
        collector = null;

        boolean sent;

        if (file != null
                && !file.trim().isEmpty()
                && !file.equals("—")) {
            sent = ble.send(
                    "DOWNLOAD_PATH,"
                            + file.trim()
            );
        } else {
            sent = ble.send("DOWNLOAD,0");
        }

        if (!sent) {
            fail(
                    com.ssalab.logger.ui.AppText.t("Không gửi được yêu cầu tải TXT")
            );
        }
    }

    private void finishSuccessfully() {
        boolean saved = false;
        String label = "";

        AppState.get().setChartProgress(
                97,
                com.ssalab.logger.ui.AppText.t("Đang xử lý dữ liệu biểu đồ…")
        );

        if (drawChart && collector != null) {
            ImuChartStore.Series series =
                    collector.finish();

            collector = null;

            if (series.points != null
                    && series.points.size() >= 2) {
                chartStore.saveSeries(series);
                label = series.label;
                saved = true;
            }
        }

        dataCache.finish();

        active = false;
        pending = false;
        expectedBytes = 0L;
        receivedBytes = 0L;

        if (!drawChart) {
            collector=null;
            AppState.get().setChartPreparing(false);
            AppState.get().setChartProgress(0, "");
            return;
        }
        if (saved) {
            // Báo hoàn tất rồi ẩn thanh ngay.
            AppState.get().setChartProgress(
                    100,
                    com.ssalab.logger.ui.AppText.t("Biểu đồ đã sẵn sàng: ")
                            + label
            );

            AppState.get().setChartPreparing(false);

            // Reset tiến trình để lần thu sau bắt đầu lại từ 0%.
            handler.postDelayed(
                    () -> AppState.get().setChartProgress(
                            0,
                            ""
                    ),
                    150
            );
        } else {
            fail(
                    com.ssalab.logger.ui.AppText.t("TXT không có dữ liệu IMU hợp lệ")
            );
        }
    }

    private void cancelBecauseDisconnected() {
        handler.removeCallbacksAndMessages(null);

        pending = false;
        active = false;
        collector = null;

        expectedBytes = 0L;
        receivedBytes = 0L;

        dataCache.abort();

        // Reset ngay để thanh % biến mất.
        AppState.get().setChartPreparing(false);
        AppState.get().setChartProgress(
                0,
                ""
        );
    }

    private void fail(String reason) {
        pending = false;
        active = false;
        collector = null;
        expectedBytes = 0L;
        receivedBytes = 0L;

        dataCache.abort();

        AppState.get().setChartProgress(
                0,
                reason
        );

        AppState.get().setChartPreparing(false);
    }
}
