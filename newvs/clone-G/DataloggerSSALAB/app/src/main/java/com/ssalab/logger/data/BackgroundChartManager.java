package com.ssalab.logger.data;

import android.bluetooth.le.ScanResult;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.ssalab.logger.ble.BleManager;
import com.ssalab.logger.ui.AppText;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/* JADX INFO: loaded from: classes8.dex */
public final class BackgroundChartManager implements BleManager.Listener {
    private static BackgroundChartManager instance;
    private final Context appContext;
    private final BleManager ble;
    private final ImuChartStore chartStore;
    private ImuChartStore.StreamCollector collector;
    private final CollectionDataCache dataCache;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String currentRemoteFile = "";
    private String requestedRemoteFile = "";
    private String cacheKey = "";
    private boolean drawChart = true;
    private String offeredRemoteFile = "";
    private final MutableLiveData<String> chartChoice = new MutableLiveData<>("");
    private boolean pending = false;
    private boolean active = false;
    private long expectedBytes = 0;
    private long receivedBytes = 0;

    private BackgroundChartManager(Context context) {
        this.appContext = context;
        this.ble = BleManager.get(context);
        this.chartStore = new ImuChartStore(context);
        this.dataCache = new CollectionDataCache(context);
        this.ble.addPersistentListener(this);
    }

    private void beginAfterResult() {
        if (this.active || this.pending) {
            return;
        }
        this.pending = true;
        AppState.get().setChartPreparing(true);
        AppState.get().setChartProgress(0, AppText.t("Đang chuẩn bị dữ liệu để vẽ biểu đồ…"));
        this.handler.postDelayed(this::requestExactFile, 650L);
    }

    private void cancelBecauseDisconnected() {
        this.handler.removeCallbacksAndMessages(null);
        this.pending = false;
        this.active = false;
        this.collector = null;
        this.expectedBytes = 0L;
        this.receivedBytes = 0L;
        this.dataCache.abort();
        AppState.get().setChartPreparing(false);
        AppState.get().setChartProgress(0, "");
    }

    private void fail(String str) {
        this.pending = false;
        this.active = false;
        this.collector = null;
        this.expectedBytes = 0L;
        this.receivedBytes = 0L;
        this.dataCache.abort();
        AppState.get().setChartProgress(0, str);
        AppState.get().setChartPreparing(false);
    }

    private void finishSuccessfully() {
        boolean z = false;
        String str = "";
        AppState.get().setChartProgress(97, AppText.t("Đang xử lý dữ liệu biểu đồ…"));
        if (this.drawChart && this.collector != null) {
            ImuChartStore.Series seriesFinish = this.collector.finish();
            this.collector = null;
            if (seriesFinish.points != null && seriesFinish.points.size() >= 2) {
                this.chartStore.saveSeries(seriesFinish);
                str = seriesFinish.label;
                z = true;
            }
        }
        this.dataCache.finish();
        this.active = false;
        this.pending = false;
        this.expectedBytes = 0L;
        this.receivedBytes = 0L;
        if (!this.drawChart) {
            this.collector = null;
            AppState.get().setChartPreparing(false);
            AppState.get().setChartProgress(0, "");
        } else {
            if (!z) {
                fail(AppText.t("TXT không có dữ liệu IMU hợp lệ"));
                return;
            }
            AppState.get().setChartProgress(100, AppText.t("Biểu đồ đã sẵn sàng: ") + str);
            AppState.get().setChartPreparing(false);
            this.handler.postDelayed(new Runnable() { // from class: com.ssalab.logger.data.BackgroundChartManager$$ExternalSyntheticLambda1
                @Override // java.lang.Runnable
                public final void run() {
                    AppState.get().setChartProgress(0, "");
                }
            }, 150L);
        }
    }

    public static synchronized BackgroundChartManager get(Context context) {
        if (instance == null) {
            instance = new BackgroundChartManager(context.getApplicationContext());
        }
        return instance;
    }

    private void offerChart(String str) {
        if (this.active || this.pending || !this.offeredRemoteFile.isEmpty()) {
            return;
        }
        this.offeredRemoteFile = str == null ? "" : str.trim();
        if (this.offeredRemoteFile.isEmpty() || this.offeredRemoteFile.equals("—")) {
            return;
        }
        this.chartChoice.setValue(this.offeredRemoteFile);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void requestExactFile() {
        this.pending = false;
        if (!this.ble.isConnected()) {
            cancelBecauseDisconnected();
            return;
        }
        if (Boolean.TRUE.equals(AppState.get().recording().getValue())) {
            this.pending = true;
            this.handler.postDelayed(this::requestExactFile, 350L);
            return;
        }
        String value = this.requestedRemoteFile;
        if (value == null || value.trim().isEmpty()) {
            value = AppState.get().fileName().getValue();
        }
        this.active = true;
        this.expectedBytes = 0L;
        this.receivedBytes = 0L;
        this.collector = null;
        if ((value == null || value.trim().isEmpty() || value.equals("—")) ? this.ble.send("DOWNLOAD,0") : this.ble.send("DOWNLOAD_PATH," + value.trim())) {
            return;
        }
        fail(AppText.t("Không gửi được yêu cầu tải TXT"));
    }

    public void answerChartChoice(String str, boolean z) {
        if (str.equals(this.offeredRemoteFile)) {
            this.offeredRemoteFile = "";
            this.chartChoice.setValue("");
            if (!z) {
                AppState.get().setChartPreparing(false);
                AppState.get().setChartProgress(0, "");
                return;
            }
            boolean zIsMerged = MergedFiles.isMerged(str);
            if (z) {
                this.requestedRemoteFile = str;
                this.drawChart = z;
                this.cacheKey = zIsMerged ? MergedCollection.get(this.appContext).getLocalDataKey() : str;
                beginAfterResult();
            }
        }
    }

    public LiveData<String> chartChoice() {
        return this.chartChoice;
    }

    @Override // com.ssalab.logger.ble.BleManager.Listener
    public void onMessage(String str) {
        if (str == null || str.trim().isEmpty()) {
            return;
        }
        if (str.startsWith("writing to file:")) {
            String strTrim = str.substring(str.indexOf(58) + 1).trim();
            if (strTrim.isEmpty()) {
                return;
            }
            this.currentRemoteFile = strTrim;
            AppState.get().setFileName(strTrim);
            return;
        }
        if (str.startsWith("FILE:")) {
            String strTrim2 = str.substring("FILE:".length()).trim();
            if (strTrim2.isEmpty()) {
                return;
            }
            this.currentRemoteFile = strTrim2;
            AppState.get().setFileName(strTrim2);
            return;
        }
        if (str.startsWith("RESULT:")) {
            if (MergedFiles.isMerged(this.currentRemoteFile)) {
                return;
            }
            offerChart(this.currentRemoteFile);
            return;
        }
        if (str.startsWith("DATASET:SAVED,")) {
            String strTrim3 = str.substring("DATASET:SAVED,".length()).trim();
            if (MergedFiles.isMerged(strTrim3)) {
                this.currentRemoteFile = strTrim3;
                offerChart(strTrim3);
                return;
            }
            return;
        }
        if (this.active) {
            if (str.startsWith("DOWNLOAD_BEGIN:")) {
                String strTrim4 = str.substring("DOWNLOAD_BEGIN:".length()).trim();
                int iLastIndexOf = strTrim4.lastIndexOf(44);
                String strTrim5 = iLastIndexOf >= 0 ? strTrim4.substring(0, iLastIndexOf).trim() : strTrim4;
                long j = 0;
                if (iLastIndexOf >= 0) {
                    try {
                        j = Long.parseLong(strTrim4.substring(iLastIndexOf + 1).trim());
                    } catch (Exception e) {
                    }
                }
                this.expectedBytes = Math.max(0L, j);
                this.receivedBytes = 0L;
                this.collector = new ImuChartStore.StreamCollector(strTrim5);
                this.dataCache.begin(this.cacheKey.isEmpty() ? strTrim5 : this.cacheKey);
                AppState.get().setChartPreparing(true);
                AppState.get().setChartProgress(0, AppText.t("Đang tải TXT để tạo biểu đồ…"));
                return;
            }
            if (str.startsWith("DOWNLOAD_DATA:")) {
                String strSubstring = str.substring("DOWNLOAD_DATA:".length());
                if (this.collector != null) {
                    this.collector.accept(strSubstring);
                }
                this.dataCache.appendLine(strSubstring);
                this.receivedBytes += ((long) strSubstring.getBytes(StandardCharsets.UTF_8).length) + 1;
                AppState.get().setChartProgress(this.expectedBytes > 0 ? (int) Math.min(95L, (this.receivedBytes * 95) / this.expectedBytes) : 0, AppText.t("Đang tải TXT để tạo biểu đồ…"));
                return;
            }
            if (str.equals("DOWNLOAD_END")) {
                finishSuccessfully();
            } else if (str.startsWith("DOWNLOAD_ERROR") || str.startsWith("ERR_") || str.equals("DOWNLOAD_CANCELLED")) {
                fail(AppText.t("Không tạo được biểu đồ: ") + str);
            }
        }
    }

    @Override // com.ssalab.logger.ble.BleManager.Listener
    public void onScanResults(List<ScanResult> list) {
    }

    @Override // com.ssalab.logger.ble.BleManager.Listener
    public void onStatus(String str) {
        if (str == null) {
            return;
        }
        String lowerCase = str.trim().toLowerCase(Locale.ROOT);
        if (lowerCase.contains("đã ngắt kết nối ble") || lowerCase.contains("ble bị ngắt") || lowerCase.contains("mất kết nối ble") || lowerCase.contains("disconnected") || lowerCase.contains("ble_disconnected")) {
            if (this.active || this.pending) {
                cancelBecauseDisconnected();
            }
        }
    }

    public void start() {
    }
}
