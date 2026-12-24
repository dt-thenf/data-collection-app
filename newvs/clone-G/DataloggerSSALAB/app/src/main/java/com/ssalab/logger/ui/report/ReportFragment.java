package com.ssalab.logger.ui.report;

import android.bluetooth.le.ScanResult;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Observer;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.google.android.material.card.MaterialCardView;
import com.ssalab.logger.R;
import com.ssalab.logger.ble.BleManager;
import com.ssalab.logger.data.AppState;
import com.ssalab.logger.data.CollectionActions;
import com.ssalab.logger.data.CollectionDataCache;
import com.ssalab.logger.data.ImuChartStore;
import com.ssalab.logger.data.LocalSessionStore;
import com.ssalab.logger.databinding.FragmentReportBinding;
import com.ssalab.logger.model.HistoryEntry;
import com.ssalab.logger.model.RecognitionItem;
import com.ssalab.logger.ui.AppText;
import com.ssalab.logger.ui.help.UserGuide;
import com.ssalab.logger.ui.history.RecognitionDetailsDialog;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/* JADX INFO: loaded from: classes4.dex */
public class ReportFragment extends Fragment implements BleManager.Listener {
    private static final String[] CHART_TYPES = {"Cả hai", "Accelerometer", "Gyroscope"};
    private FragmentReportBinding binding;
    private BleManager ble;
    private ImuChartStore chartStore;
    private int localReadGeneration;
    private RecognitionAdapter recognitionAdapter;
    private LocalSessionStore store;
    private boolean waitingSdChartList = false;
    private boolean downloadingSdChart = false;
    private final StringBuilder sdChartListBuffer = new StringBuilder();
    private ImuChartStore.StreamCollector sdChartCollector = null;
    private final List<String> chartStateCodes = new ArrayList();
    private String selectedChartState = "Walking";
    private String selectedChartType = "Cả hai";
    private boolean showingSensorTab = true;
    private final ActivityResultLauncher<String[]> importTxtLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocument(), new ActivityResultCallback() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda4
        @Override // androidx.activity.result.ActivityResultCallback
        public final void onActivityResult(Object obj) {
            ReportFragment.this.lambda$new$0((Uri) obj);
        }
    });

    private void addSignalChart(LinearLayout linearLayout, String str, int i, ImuChartStore.Series series) {
        TextView textView = new TextView(requireContext());
        textView.setText(str);
        textView.setTextSize(14.0f);
        textView.setTextColor(themeColor(i == 0 ? R.color.green_status : R.color.orange));
        textView.setTypeface(textView.getTypeface(), 1);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = dp(12);
        linearLayout.addView(textView, layoutParams);
        ImuSignalChartView imuSignalChartView = new ImuSignalChartView(requireContext());
        imuSignalChartView.setMode(i);
        imuSignalChartView.setPoints(series.points);
        linearLayout.addView(imuSignalChartView, new LinearLayout.LayoutParams(-1, dp(300)));
    }

    private String chartSelectionTitle() {
        return CollectionActions.contains(requireContext(), this.selectedChartState) ? displayChartState(this.selectedChartState) : getString(R.string.workspace_selected_recording);
    }

    private void chooseLocalRecording() {
        final CollectionDataCache collectionDataCache = new CollectionDataCache(requireContext());
        final ArrayList arrayList = new ArrayList();
        ArrayList arrayList2 = new ArrayList();
        for (HistoryEntry historyEntry : this.store.getAllHistory()) {
            if (!HistoryEntry.TYPE_RECOGNITION.equals(historyEntry.type)) {
                if (collectionDataCache.has((historyEntry.localDataKey == null || historyEntry.localDataKey.isEmpty()) ? historyEntry.fileName : historyEntry.localDataKey)) {
                    arrayList.add(historyEntry);
                    arrayList2.add(historyEntry.startTime + " · " + displayChartState(historyEntry.title) + "\n" + historyEntry.fileName);
                }
            }
        }
        if (arrayList.isEmpty()) {
            Toast.makeText(requireContext(), R.string.workspace_local_empty, 1).show();
        } else {
            new AlertDialog.Builder(requireContext()).setTitle(R.string.workspace_local).setItems((CharSequence[]) arrayList2.toArray(new String[0]), new DialogInterface.OnClickListener() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda13
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i) {
                    ReportFragment.this.lambda$chooseLocalRecording$16(arrayList, collectionDataCache, dialogInterface, i);
                }
            }).setNegativeButton(android.R.string.cancel, (DialogInterface.OnClickListener) null).show();
        }
    }

    private void completeSdChartDownload() {
        if (this.sdChartCollector == null) {
            this.downloadingSdChart = false;
            this.binding.tvEmptyCharts.setVisibility(0);
            this.binding.tvEmptyCharts.setText(AppText.t("File tải về không có dữ liệu biểu đồ."));
            return;
        }
        ImuChartStore.Series seriesFinish = this.sdChartCollector.finish();
        this.sdChartCollector = null;
        this.downloadingSdChart = false;
        if (seriesFinish.points == null || seriesFinish.points.size() < 2) {
            this.binding.tvEmptyCharts.setVisibility(0);
            this.binding.tvEmptyCharts.setText(AppText.t("Không đọc được dữ liệu IMU hợp lệ từ file TXT đã chọn."));
            return;
        }
        this.chartStore.saveSeries(seriesFinish);
        this.selectedChartState = seriesFinish.label;
        this.binding.dropdownChartState.setText((CharSequence) chartSelectionTitle(), false);
        Toast.makeText(requireContext(), AppText.t("Đã tạo biểu đồ ") + seriesFinish.label + AppText.t(" từ thẻ SD"), 0).show();
        loadCharts();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void confirmClearAll() {
        new AlertDialog.Builder(requireContext()).setTitle(AppText.t("Xóa toàn bộ báo cáo")).setMessage(AppText.t("Xóa toàn bộ lịch sử nhận diện lưu trên điện thoại?")).setNegativeButton(AppText.t("Hủy"), (DialogInterface.OnClickListener) null).setPositiveButton(AppText.t("Xóa tất cả"), new DialogInterface.OnClickListener() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda12
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                ReportFragment.this.lambda$confirmClearAll$23(dialogInterface, i);
            }
        }).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void confirmDeleteRecognition(final RecognitionItem recognitionItem) {
        new AlertDialog.Builder(requireContext()).setTitle(AppText.t("Xóa báo cáo nhận diện")).setMessage(AppText.t("Bạn muốn xóa phiên nhận diện “") + recognitionItem.action + "”?").setNegativeButton(AppText.t("Hủy"), (DialogInterface.OnClickListener) null).setPositiveButton(AppText.t("Xóa"), new DialogInterface.OnClickListener() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda7
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                ReportFragment.this.lambda$confirmDeleteRecognition$22(recognitionItem, dialogInterface, i);
            }
        }).show();
    }

    private View createChartCard(ImuChartStore.Series series) {
        MaterialCardView materialCardView = new MaterialCardView(requireContext());
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = dp(12);
        materialCardView.setLayoutParams(layoutParams);
        materialCardView.setRadius(dp(18));
        materialCardView.setCardElevation(0.0f);
        materialCardView.setCardBackgroundColor(themeColor(R.color.glass_surface));
        materialCardView.setStrokeColor(themeColor(R.color.glass_stroke));
        materialCardView.setStrokeWidth(dp(1));
        LinearLayout linearLayout = new LinearLayout(requireContext());
        linearLayout.setOrientation(1);
        linearLayout.setPadding(dp(14), dp(14), dp(14), dp(12));
        TextView textView = new TextView(requireContext());
        textView.setText(displayChartState(series.label));
        textView.setTextSize(18.0f);
        textView.setTextColor(resolveTextColor(true));
        textView.setTypeface(textView.getTypeface(), 1);
        linearLayout.addView(textView);
        TextView textView2 = new TextView(requireContext());
        textView2.setText(AppText.t("Nguồn: ") + shortFileName(series.source) + " • " + series.points.size() + AppText.t(" điểm hiển thị"));
        textView2.setTextSize(11.0f);
        textView2.setTextColor(resolveTextColor(false));
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams2.topMargin = dp(3);
        linearLayout.addView(textView2, layoutParams2);
        if (this.selectedChartType.equals("Cả hai") || this.selectedChartType.equals("Accelerometer")) {
            addSignalChart(linearLayout, "Accelerometer (ax, ay, az)", 0, series);
        }
        if (this.selectedChartType.equals("Cả hai") || this.selectedChartType.equals("Gyroscope")) {
            addSignalChart(linearLayout, "Gyroscope (gx, gy, gz)", 1, series);
        }
        materialCardView.addView(linearLayout);
        return materialCardView;
    }

    /* JADX WARN: Can't fix incorrect switch cases order, some code will duplicate */
    /* JADX WARN: Code duplicated, block: B:58:0x00df  */
    private String displayChartState(String str) {
        if (str == null) {
            return AppText.t("Đi");
        }
        if (CollectionActions.contains(requireContext(), str)) {
            return CollectionActions.title(requireContext(), str);
        }
        switch (str.trim().toLowerCase(Locale.ROOT).replace("_", "").replace(" ", "")) {
            case "merged":
                return getString(R.string.workspace_merged);
            case "walking":
                return AppText.t("Đi");
            case "standing":
                return AppText.t("Đứng");
            case "lying":
                return AppText.t("Nằm");
            case "sitting":
                return AppText.t("Ngồi");
            case "running":
                return AppText.t("Chạy bộ");
            case "bentwalking":
                return AppText.t("Đi khom lưng");
            case "lowcrawl":
            case "crawling":
                return AppText.t("Bò trườn");
            case "falling":
            case "fall":
                return AppText.t("Ngã");
            case "jumping":
                return AppText.t("Nhảy");
            case "climbing":
                return AppText.t("Leo thang");
            case "transition":
            case "đangchuyển":
                return AppText.t("Đang nhận diện");
            default:
                return str;
        }
    }

    private void downloadSdTxtForChart(int i, String str) {
        if (this.ble == null || !this.ble.isConnected()) {
            return;
        }
        this.downloadingSdChart = true;
        this.waitingSdChartList = false;
        this.sdChartCollector = null;
        this.binding.tvEmptyCharts.setVisibility(0);
        this.binding.tvEmptyCharts.setText(AppText.t("Đang tải ") + str + AppText.t(" từ thẻ SD để vẽ biểu đồ..."));
        if (this.ble.send("DOWNLOAD," + i)) {
            return;
        }
        this.downloadingSdChart = false;
        this.binding.tvEmptyCharts.setText(AppText.t("Không gửi được lệnh tải file từ thẻ SD."));
    }

    private int dp(int i) {
        return (int) ((i * getResources().getDisplayMetrics().density) + 0.5f);
    }

    private String getDisplayName(Uri uri) {
        int columnIndex;
        String string = "IMU.TXT";
        try {
            try {
                Cursor cursorQuery = requireContext().getContentResolver().query(uri, null, null, null, null);
                if (cursorQuery != null) {
                    try {
                        if (cursorQuery.moveToFirst() && (columnIndex = cursorQuery.getColumnIndex("_display_name")) >= 0) {
                            string = cursorQuery.getString(columnIndex);
                        }
                    } catch (Throwable th) {
                        if (cursorQuery == null) {
                            throw th;
                        }
                        try {
                            cursorQuery.close();
                            throw th;
                        } catch (Throwable th2) {
                            th.addSuppressed(th2);
                            throw th;
                        }
                    }
                }
                if (cursorQuery != null) {
                    cursorQuery.close();
                }
            } catch (Exception e) {
            }
        } catch (Exception e2) {
        }
        return string;
    }

    private void importTxtForChart(final Uri uri) {
        Toast.makeText(requireContext(), AppText.t("Đang đọc dữ liệu TXT…"), 0).show();
        new Thread(new Runnable() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda14
            @Override // java.lang.Runnable
            public final void run() {
                ReportFragment.this.lambda$importTxtForChart$21(uri);
            }
        }).start();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$chooseLocalRecording$14(int i, ImuChartStore.Series series) {
        if (this.binding == null || i != this.localReadGeneration) {
            return;
        }
        this.binding.btnLocalRecordings.setEnabled(true);
        if (series == null || series.points.size() < 2) {
            this.binding.tvEmptyCharts.setText(R.string.workspace_local_invalid);
            return;
        }
        this.chartStore.saveSeries(series);
        refreshChartStateChoices();
        this.selectedChartState = series.label;
        this.binding.dropdownChartState.setText((CharSequence) chartSelectionTitle(), false);
        loadCharts();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$chooseLocalRecording$15(CollectionDataCache collectionDataCache, String str, ImuChartStore imuChartStore, HistoryEntry historyEntry, Handler handler, final int i) {
        ImuChartStore.Series txt = null;
        try (InputStream inputStreamOpenRead = collectionDataCache.openRead(str)) {
            txt = imuChartStore.parseTxt(inputStreamOpenRead, historyEntry.fileName);
        } catch (Exception e) {
        }
        final ImuChartStore.Series series = txt;
        handler.post(new Runnable() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda3
            @Override // java.lang.Runnable
            public final void run() {
                ReportFragment.this.lambda$chooseLocalRecording$14(i, series);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$chooseLocalRecording$16(List list, final CollectionDataCache collectionDataCache, DialogInterface dialogInterface, int i) {
        final HistoryEntry historyEntry = (HistoryEntry) list.get(i);
        final String str = (historyEntry.localDataKey == null || historyEntry.localDataKey.isEmpty()) ? historyEntry.fileName : historyEntry.localDataKey;
        final int i2 = this.localReadGeneration + 1;
        this.localReadGeneration = i2;
        this.binding.btnLocalRecordings.setEnabled(false);
        this.binding.tvEmptyCharts.setVisibility(0);
        this.binding.tvEmptyCharts.setText(R.string.workspace_reading);
        final ImuChartStore imuChartStore = this.chartStore;
        final Handler handler = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda5
            @Override // java.lang.Runnable
            public final void run() {
                ReportFragment.this.lambda$chooseLocalRecording$15(collectionDataCache, str, imuChartStore, historyEntry, handler, i2);
            }
        }, "local-recording-parser").start();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$confirmClearAll$23(DialogInterface dialogInterface, int i) {
        this.store.clearRecognitions();
        loadRecognitionHistory();
        updateCurrentRecognition();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$confirmDeleteRecognition$22(RecognitionItem recognitionItem, DialogInterface dialogInterface, int i) {
        this.store.deleteRecognition(recognitionItem.id);
        loadRecognitionHistory();
        updateCurrentRecognition();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$importTxtForChart$18() {
        Toast.makeText(requireContext(), AppText.t("File TXT không có dữ liệu IMU hợp lệ."), 1).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$importTxtForChart$19(ImuChartStore.Series series) {
        Toast.makeText(requireContext(), AppText.t("Đã cập nhật biểu đồ ") + series.label, 0).show();
        loadCharts();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$importTxtForChart$20(Exception exc) {
        Toast.makeText(requireContext(), AppText.t("Không đọc được TXT: ") + exc.getMessage(), 1).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$importTxtForChart$21(Uri uri) {
        try {
            InputStream inputStreamOpenInputStream = requireContext().getContentResolver().openInputStream(uri);
            try {
                if (inputStreamOpenInputStream == null) {
                    throw new Exception(AppText.t("Không mở được file"));
                }
                final ImuChartStore.Series txt = this.chartStore.parseTxt(inputStreamOpenInputStream, getDisplayName(uri));
                if (txt.points.size() < 2) {
                    requireActivity().runOnUiThread(new Runnable() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda8
                        @Override // java.lang.Runnable
                        public final void run() {
                            ReportFragment.this.lambda$importTxtForChart$18();
                        }
                    });
                    if (inputStreamOpenInputStream != null) {
                        inputStreamOpenInputStream.close();
                        return;
                    }
                    return;
                }
                this.chartStore.saveSeries(txt);
                requireActivity().runOnUiThread(new Runnable() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda9
                    @Override // java.lang.Runnable
                    public final void run() {
                        ReportFragment.this.lambda$importTxtForChart$19(txt);
                    }
                });
                if (inputStreamOpenInputStream != null) {
                    inputStreamOpenInputStream.close();
                }
            } catch (Throwable th) {
                if (inputStreamOpenInputStream != null) {
                    try {
                        inputStreamOpenInputStream.close();
                    } catch (Throwable th2) {
                        th.addSuppressed(th2);
                    }
                }
                throw th;
            }
        } catch (Exception e) {
            requireActivity().runOnUiThread(new Runnable() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda10
                @Override // java.lang.Runnable
                public final void run() {
                    ReportFragment.this.lambda$importTxtForChart$20(e);
                }
            });
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$0(Uri uri) {
        if (uri != null) {
            importTxtForChart(uri);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$1(RecognitionItem recognitionItem) {
        if (getChildFragmentManager().isStateSaved() || getChildFragmentManager().findFragmentByTag("session_details") != null) {
            return;
        }
        RecognitionDetailsDialog.forSession(recognitionItem.id).showNow(getChildFragmentManager(), "session_details");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$10(AdapterView adapterView, View view, int i, long j) {
        this.selectedChartType = CHART_TYPES[i];
        loadCharts();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$2(View view) {
        showReportTab(true);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$3(View view) {
        showReportTab(false);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$4(View view) {
        this.importTxtLauncher.launch(new String[]{"text/plain", "text/*", "*/*"});
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$5(View view) {
        chooseLocalRecording();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$6(View view) {
        requestSdTxtListForChart();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$7(View view) {
        this.binding.dropdownChartState.showDropDown();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$8(AdapterView adapterView, View view, int i, long j) {
        this.selectedChartState = this.chartStateCodes.get(i);
        loadCharts();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$9(View view) {
        this.binding.dropdownChartType.showDropDown();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$11(View view) {
        UserGuide.history(requireContext());
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$12(String str) {
        updateCurrentRecognition();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$13(Boolean bool) {
        updateCurrentRecognition();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$showSdChartFilePicker$17(ArrayList arrayList, ArrayList arrayList2, DialogInterface dialogInterface, int i) {
        downloadSdTxtForChart(((Integer) arrayList.get(i)).intValue(), (String) arrayList2.get(i));
    }

    private void loadCharts() {
        if (this.binding == null || this.chartStore == null || !this.showingSensorTab) {
            return;
        }
        List<ImuChartStore.Series> allSeries = this.chartStore.getAllSeries();
        this.binding.chartsContainer.removeAllViews();
        ImuChartStore.Series series = null;
        for (ImuChartStore.Series series2 : allSeries) {
            if (series2.label != null && normalizeActivity(series2.label).equals(normalizeActivity(this.selectedChartState))) {
                series = series2;
                break;
            }
        }
        if (series == null) {
            for (ImuChartStore.Series series3 : allSeries) {
                if (normalizeActivity(shortFileName(series3.source)).startsWith(normalizeActivity(this.selectedChartState))) {
                    series = series3;
                    break;
                }
            }
        }
        this.binding.tvSelectedChartInfo.setText(displayChartState(this.selectedChartState) + " • " + AppText.t(this.selectedChartType));
        if (series == null) {
            this.binding.tvEmptyCharts.setVisibility(0);
            this.binding.tvEmptyCharts.setText(R.string.workspace_chart_empty);
            return;
        }
        this.binding.tvEmptyCharts.setVisibility(8);
        this.binding.chartsContainer.setVisibility(0);
        this.binding.chartsContainer.addView(createChartCard(series));
        this.binding.chartsContainer.requestLayout();
        this.binding.chartsContainer.invalidate();
    }

    private void loadRecognitionHistory() {
        if (this.binding == null || this.store == null || this.recognitionAdapter == null) {
            return;
        }
        this.recognitionAdapter.submit(this.store.getRecognitions());
        updateCurrentRecognition();
    }

    private String normalizeActivity(String str) {
        if (str == null) {
            return "";
        }
        String lowerCase = str.trim().toLowerCase(Locale.ROOT);
        if (lowerCase.endsWith(".txt")) {
            lowerCase = lowerCase.substring(0, lowerCase.length() - 4);
        }
        int iIndexOf = lowerCase.indexOf(95);
        if (iIndexOf > 0) {
            lowerCase = lowerCase.substring(0, iIndexOf);
        }
        return lowerCase.replace(" ", "");
    }

    private void refreshChartStateChoices() {
        if (this.binding == null) {
            return;
        }
        ArrayList arrayList = new ArrayList();
        this.chartStateCodes.clear();
        for (CollectionActions.Action action : CollectionActions.all(requireContext())) {
            this.chartStateCodes.add(action.code);
            arrayList.add(action.title());
        }
        this.binding.dropdownChartState.setAdapter(new ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, arrayList));
        this.binding.dropdownChartState.setText((CharSequence) chartSelectionTitle(), false);
    }

    private void requestSdTxtListForChart() {
        if (this.ble == null || !this.ble.isConnected()) {
            Toast.makeText(requireContext(), AppText.t("Hãy kết nối ESP32-S3 trước"), 0).show();
            return;
        }
        if (Boolean.TRUE.equals(AppState.get().recording().getValue())) {
            Toast.makeText(requireContext(), AppText.t("Hãy dừng thu trước khi đọc file từ thẻ SD"), 0).show();
            return;
        }
        this.waitingSdChartList = true;
        this.downloadingSdChart = false;
        this.sdChartListBuffer.setLength(0);
        this.binding.tvEmptyCharts.setVisibility(0);
        this.binding.tvEmptyCharts.setText(AppText.t("Đang đọc danh sách file TXT trên thẻ SD..."));
        if (this.ble.send("LOAD")) {
            return;
        }
        this.waitingSdChartList = false;
        this.binding.tvEmptyCharts.setText(AppText.t("Không gửi được lệnh LOAD tới ESP32."));
    }

    private int resolveTextColor(boolean z) {
        if ((getResources().getConfiguration().uiMode & 48) == 32) {
            return Color.rgb(z ? 238 : 180, z ? 238 : 180, z ? 242 : 186);
        }
        return Color.rgb(z ? 40 : 105, z ? 40 : 105, z ? 45 : 110);
    }

    private String shortFileName(String str) {
        if (str == null || str.isEmpty()) {
            return "TXT";
        }
        String strReplace = str.replace('\\', '/');
        int iLastIndexOf = strReplace.lastIndexOf(47);
        return iLastIndexOf >= 0 ? strReplace.substring(iLastIndexOf + 1) : strReplace;
    }

    private void showReportTab(boolean z) {
        this.showingSensorTab = z;
        if (this.binding == null) {
            return;
        }
        this.binding.sensorTabContent.setVisibility(z ? 0 : 8);
        this.binding.recognitionTabContent.setVisibility(z ? 8 : 0);
        this.binding.btnSensorTab.setTextColor(themeColor(z ? R.color.primary : R.color.text_secondary));
        this.binding.btnRecognitionTab.setTextColor(themeColor(z ? R.color.text_secondary : R.color.purple_accent));
        this.binding.btnSensorTab.setStrokeWidth(z ? 1 : 0);
        this.binding.btnRecognitionTab.setStrokeWidth(!z ? 1 : 0);
        this.binding.btnSensorTab.setStrokeColor(ColorStateList.valueOf(themeColor(R.color.primary)));
        this.binding.btnRecognitionTab.setStrokeColor(ColorStateList.valueOf(themeColor(R.color.purple_accent)));
        this.binding.btnSensorTab.setBackgroundTintList(ColorStateList.valueOf(z ? themeColor(R.color.cyan_glow) : 0));
        this.binding.btnRecognitionTab.setBackgroundTintList(ColorStateList.valueOf(z ? 0 : themeColor(R.color.purple_glow)));
    }

    private void showSdChartFilePicker(String str) {
        String[] strArrSplit = str.split("\\r?\\n");
        final ArrayList arrayList = new ArrayList();
        final ArrayList arrayList2 = new ArrayList();
        for (String str2 : strArrSplit) {
            String strTrim = str2.trim();
            if (!strTrim.isEmpty() && !strTrim.matches("\\d+\\s+Files?")) {
                Matcher matcher = Pattern.compile("^(\\d+)\\s+(.+?\\.TXT)(?:\\s+\\d+)?$", 2).matcher(strTrim);
                if (matcher.find()) {
                    try {
                        arrayList2.add(Integer.valueOf(Integer.parseInt(matcher.group(1))));
                        arrayList.add(matcher.group(2));
                    } catch (Exception e) {
                    }
                }
            }
        }
        if (!arrayList.isEmpty()) {
            new AlertDialog.Builder(requireContext()).setTitle(AppText.t("Chọn file TXT từ thẻ SD")).setItems((CharSequence[]) arrayList.toArray(new String[0]), new DialogInterface.OnClickListener() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda6
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i) {
                    ReportFragment.this.lambda$showSdChartFilePicker$17(arrayList2, arrayList, dialogInterface, i);
                }
            }).setNegativeButton(AppText.t("Hủy"), (DialogInterface.OnClickListener) null).show();
        } else {
            this.binding.tvEmptyCharts.setVisibility(0);
            this.binding.tvEmptyCharts.setText(AppText.t("Không tìm thấy file TXT trên thẻ SD."));
        }
    }

    private int themeColor(int i) {
        return ContextCompat.getColor(requireContext(), i);
    }

    private void updateCurrentRecognition() {
        if (this.binding == null || this.recognitionAdapter == null) {
            return;
        }
        this.recognitionAdapter.updateSummary(Boolean.TRUE.equals(AppState.get().recognizing().getValue()), AppState.get().action().getValue());
    }

    public boolean isFileOperationActive() {
        return this.waitingSdChartList || this.downloadingSdChart;
    }

    @Override // androidx.fragment.app.Fragment
    public View onCreateView(LayoutInflater layoutInflater, ViewGroup viewGroup, Bundle bundle) {
        this.binding = FragmentReportBinding.inflate(layoutInflater, viewGroup, false);
        this.store = new LocalSessionStore(requireContext());
        this.chartStore = new ImuChartStore(requireContext());
        this.ble = BleManager.get(requireContext());
        this.recognitionAdapter = new RecognitionAdapter(new RecognitionAdapter.DeleteListener() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda0
            @Override // com.ssalab.logger.ui.report.RecognitionAdapter.DeleteListener
            public final void onDelete(RecognitionItem recognitionItem) {
                ReportFragment.this.confirmDeleteRecognition(recognitionItem);
            }
        }, new Runnable() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda19
            @Override // java.lang.Runnable
            public final void run() {
                ReportFragment.this.confirmClearAll();
            }
        }, new RecognitionAdapter.OpenListener() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda20
            @Override // com.ssalab.logger.ui.report.RecognitionAdapter.OpenListener
            public final void onOpen(RecognitionItem recognitionItem) {
                ReportFragment.this.lambda$onCreateView$1(recognitionItem);
            }
        });
        this.binding.recognitionList.setLayoutManager(new LinearLayoutManager(requireContext()));
        this.binding.recognitionList.setAdapter(this.recognitionAdapter);
        this.binding.recognitionList.setItemAnimator(null);
        this.binding.btnSensorTab.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda21
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                ReportFragment.this.lambda$onCreateView$2(view);
            }
        });
        this.binding.btnRecognitionTab.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda22
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                ReportFragment.this.lambda$onCreateView$3(view);
            }
        });
        if (bundle != null) {
            this.showingSensorTab = bundle.getBoolean("sensorTab", true);
        }
        showReportTab(getArguments() == null || getArguments().getBoolean("collectionWorkspace", true));
        this.binding.reportSubtitle.setText(this.showingSensorTab ? R.string.workspace_data_sensor : R.string.workspace_data_recognition);
        this.binding.btnRecognitionTab.setVisibility(8);
        this.binding.btnSensorTab.setVisibility(8);
        this.binding.btnImportChartTxt.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda23
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                ReportFragment.this.lambda$onCreateView$4(view);
            }
        });
        this.binding.btnLocalRecordings.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda24
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                ReportFragment.this.lambda$onCreateView$5(view);
            }
        });
        this.binding.btnImportChartSd.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda25
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                ReportFragment.this.lambda$onCreateView$6(view);
            }
        });
        refreshChartStateChoices();
        this.binding.dropdownChartState.setFocusable(false);
        this.binding.dropdownChartState.setClickable(true);
        this.binding.dropdownChartState.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda1
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                ReportFragment.this.lambda$onCreateView$7(view);
            }
        });
        this.binding.dropdownChartState.setText((CharSequence) chartSelectionTitle(), false);
        this.binding.dropdownChartState.setOnItemClickListener(new AdapterView.OnItemClickListener() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda2
            @Override // android.widget.AdapterView.OnItemClickListener
            public final void onItemClick(AdapterView adapterView, View view, int i, long j) {
                ReportFragment.this.lambda$onCreateView$8(adapterView, view, i, j);
            }
        });
        this.binding.dropdownChartType.setAdapter(new ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, new String[]{AppText.t("Cả hai"), "Accelerometer", "Gyroscope"}));
        this.binding.dropdownChartType.setFocusable(false);
        this.binding.dropdownChartType.setClickable(true);
        this.binding.dropdownChartType.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda11
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                ReportFragment.this.lambda$onCreateView$9(view);
            }
        });
        this.binding.dropdownChartType.setText((CharSequence) AppText.t(this.selectedChartType), false);
        this.binding.dropdownChartType.setOnItemClickListener(new AdapterView.OnItemClickListener() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda18
            @Override // android.widget.AdapterView.OnItemClickListener
            public final void onItemClick(AdapterView adapterView, View view, int i, long j) {
                ReportFragment.this.lambda$onCreateView$10(adapterView, view, i, j);
            }
        });
        return this.binding.getRoot();
    }

    @Override // androidx.fragment.app.Fragment
    public void onDestroyView() {
        this.localReadGeneration++;
        if (this.ble != null) {
            this.ble.removeListener(this);
        }
        this.waitingSdChartList = false;
        this.downloadingSdChart = false;
        this.sdChartCollector = null;
        super.onDestroyView();
        this.binding = null;
    }

    @Override // com.ssalab.logger.ble.BleManager.Listener
    public void onMessage(String str) {
        if (this.binding == null || str == null) {
            return;
        }
        if (this.waitingSdChartList) {
            if (this.sdChartListBuffer.length() > 0) {
                this.sdChartListBuffer.append('\n');
            }
            this.sdChartListBuffer.append(str);
            if (str.matches("\\d+\\s+Files?")) {
                this.waitingSdChartList = false;
                String string = this.sdChartListBuffer.toString();
                this.sdChartListBuffer.setLength(0);
                showSdChartFilePicker(string);
                return;
            }
            if (str.equals("0 File") || str.startsWith("ERR_")) {
                this.waitingSdChartList = false;
                this.sdChartListBuffer.setLength(0);
                this.binding.tvEmptyCharts.setVisibility(0);
                this.binding.tvEmptyCharts.setText(str);
                return;
            }
            return;
        }
        if (this.downloadingSdChart) {
            if (str.startsWith("DOWNLOAD_BEGIN:")) {
                String strTrim = str.substring("DOWNLOAD_BEGIN:".length()).trim();
                int iLastIndexOf = strTrim.lastIndexOf(44);
                String strTrim2 = iLastIndexOf >= 0 ? strTrim.substring(0, iLastIndexOf).trim() : strTrim;
                this.sdChartCollector = new ImuChartStore.StreamCollector(strTrim2);
                this.binding.tvEmptyCharts.setVisibility(0);
                this.binding.tvEmptyCharts.setText(AppText.t("Đang đọc dữ liệu ") + strTrim2 + "...");
                return;
            }
            if (str.startsWith("DOWNLOAD_DATA:")) {
                if (this.sdChartCollector != null) {
                    this.sdChartCollector.accept(str.substring("DOWNLOAD_DATA:".length()));
                }
            } else {
                if (str.equals("DOWNLOAD_END")) {
                    completeSdChartDownload();
                    return;
                }
                if (str.startsWith("DOWNLOAD_ERROR") || str.equals("DOWNLOAD_CANCELLED") || str.startsWith("ERR_")) {
                    this.downloadingSdChart = false;
                    this.sdChartCollector = null;
                    this.binding.tvEmptyCharts.setVisibility(0);
                    this.binding.tvEmptyCharts.setText(AppText.t("Không tải được file từ thẻ SD: ") + str);
                }
            }
        }
    }

    @Override // androidx.fragment.app.Fragment
    public void onResume() {
        super.onResume();
        refreshChartStateChoices();
        if (this.ble != null) {
            this.ble.setListener(this);
        }
        loadRecognitionHistory();
        updateCurrentRecognition();
        if (this.chartStore != null) {
            String lastLabel = this.chartStore.getLastLabel();
            String str = this.chartStateCodes.contains(lastLabel) ? lastLabel : "";
            if (!str.isEmpty()) {
                this.selectedChartState = str;
                if (this.binding != null) {
                    this.binding.dropdownChartState.setText((CharSequence) chartSelectionTitle(), false);
                }
            }
        }
        loadCharts();
    }

    @Override // androidx.fragment.app.Fragment
    /* JADX INFO: renamed from: onSaveInstanceState */
    public void onSaveInstanceState(Bundle bundle) {
        bundle.putBoolean("sensorTab", this.showingSensorTab);
        super.onSaveInstanceState(bundle);
    }

    @Override // com.ssalab.logger.ble.BleManager.Listener
    public void onScanResults(List<ScanResult> list) {
    }

    @Override // com.ssalab.logger.ble.BleManager.Listener
    public void onStatus(String str) {
    }

    @Override // androidx.fragment.app.Fragment
    public void onViewCreated(View view, Bundle bundle) {
        this.binding.btnReportHelp.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda15
            @Override // android.view.View.OnClickListener
            public final void onClick(View view2) {
                ReportFragment.this.lambda$onViewCreated$11(view2);
            }
        });
        AppState appState = AppState.get();
        appState.action().observe(getViewLifecycleOwner(), new Observer() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda16
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                ReportFragment.this.lambda$onViewCreated$12((String) obj);
            }
        });
        appState.recognizing().observe(getViewLifecycleOwner(), new Observer() { // from class: com.ssalab.logger.ui.report.ReportFragment$$ExternalSyntheticLambda17
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                ReportFragment.this.lambda$onViewCreated$13((Boolean) obj);
            }
        });
        loadRecognitionHistory();
        loadCharts();
    }
}
