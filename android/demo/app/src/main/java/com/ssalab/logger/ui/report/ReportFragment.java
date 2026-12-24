package com.ssalab.logger.ui.report;

import android.bluetooth.le.ScanResult;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.ssalab.logger.ble.BleManager;
import com.ssalab.logger.data.AppState;
import com.ssalab.logger.data.ImuChartStore;
import com.ssalab.logger.data.LocalSessionStore;
import com.ssalab.logger.databinding.FragmentReportBinding;
import com.ssalab.logger.model.RecognitionItem;
import com.google.android.material.card.MaterialCardView;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

public class ReportFragment extends Fragment implements BleManager.Listener {
    public boolean isFileOperationActive() {
        return waitingSdChartList || downloadingSdChart;
    }

    private FragmentReportBinding binding;
    private LocalSessionStore store;
    private ImuChartStore chartStore;
    private RecognitionAdapter recognitionAdapter;
    private BleManager ble;

    // Chọn TXT trực tiếp từ thẻ SD của ESP32.
    private boolean waitingSdChartList = false;
    private boolean downloadingSdChart = false;
    private final StringBuilder sdChartListBuffer = new StringBuilder();
    private ImuChartStore.StreamCollector sdChartCollector = null;

    private final java.util.List<String> chartStateCodes = new java.util.ArrayList<>();
    private static final String[] CHART_TYPES = {"Cả hai", "Accelerometer", "Gyroscope"};
    private String selectedChartState = "Walking";
    private String selectedChartType = "Cả hai";
    private boolean showingSensorTab = true;

    private final ActivityResultLauncher<String[]> importTxtLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) importTxtForChart(uri);
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentReportBinding.inflate(inflater, container, false);
        store = new LocalSessionStore(requireContext());
        chartStore = new ImuChartStore(requireContext());
        ble = BleManager.get(requireContext());

        recognitionAdapter = new RecognitionAdapter(this::confirmDeleteRecognition, this::confirmClearAll, item -> {
            if (!getChildFragmentManager().isStateSaved() && getChildFragmentManager().findFragmentByTag("session_details") == null)
                com.ssalab.logger.ui.history.RecognitionDetailsDialog.forSession(item.id)
                    .showNow(getChildFragmentManager(), "session_details");
        });
        binding.recognitionList.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.recognitionList.setAdapter(recognitionAdapter);
        binding.recognitionList.setItemAnimator(null);

        binding.btnSensorTab.setOnClickListener(v -> showReportTab(true));
        binding.btnRecognitionTab.setOnClickListener(v -> showReportTab(false));
        if (savedInstanceState != null) showingSensorTab = savedInstanceState.getBoolean("sensorTab", true);
        showReportTab(getArguments() == null || getArguments().getBoolean("collectionWorkspace", true));
        binding.reportSubtitle.setText(showingSensorTab ? com.ssalab.logger.R.string.workspace_data_sensor : com.ssalab.logger.R.string.workspace_data_recognition);
        binding.btnRecognitionTab.setVisibility(View.GONE);
        binding.btnSensorTab.setVisibility(View.GONE);
        binding.btnImportChartTxt.setOnClickListener(v ->
                importTxtLauncher.launch(new String[]{"text/plain", "text/*", "*/*"}));

        binding.btnLocalRecordings.setOnClickListener(v -> chooseLocalRecording());

        binding.btnImportChartSd.setOnClickListener(v -> requestSdTxtListForChart());

        refreshChartStateChoices();
        binding.dropdownChartState.setFocusable(false);
        binding.dropdownChartState.setClickable(true);
        binding.dropdownChartState.setOnClickListener(v -> binding.dropdownChartState.showDropDown());
        binding.dropdownChartState.setText(chartSelectionTitle(), false);
        binding.dropdownChartState.setOnItemClickListener((parent, view, position, id) -> {
            selectedChartState = chartStateCodes.get(position);
            loadCharts();
        });

        ArrayAdapter<String> typeAdapter = new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_list_item_1,
                new String[]{com.ssalab.logger.ui.AppText.t("Cả hai"), "Accelerometer", "Gyroscope"}
        );
        binding.dropdownChartType.setAdapter(typeAdapter);
        binding.dropdownChartType.setFocusable(false);
        binding.dropdownChartType.setClickable(true);
        binding.dropdownChartType.setOnClickListener(v -> binding.dropdownChartType.showDropDown());
        binding.dropdownChartType.setText(com.ssalab.logger.ui.AppText.t(selectedChartType), false);
        binding.dropdownChartType.setOnItemClickListener((parent, view, position, id) -> {
            selectedChartType = CHART_TYPES[position];
            loadCharts();
        });

        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        binding.btnReportHelp.setOnClickListener(v -> com.ssalab.logger.ui.help.UserGuide.history(requireContext()));
        AppState state = AppState.get();

        state.action().observe(getViewLifecycleOwner(), action ->
                updateCurrentRecognition());

        state.recognizing().observe(getViewLifecycleOwner(), recognizing ->
                updateCurrentRecognition());

        loadRecognitionHistory();
        loadCharts();
    }

    private void refreshChartStateChoices() {
        if (binding == null) return;
        java.util.List<String> titles=new java.util.ArrayList<>();
        chartStateCodes.clear();
        for (com.ssalab.logger.data.CollectionActions.Action action : com.ssalab.logger.data.CollectionActions.all(requireContext())) {
            chartStateCodes.add(action.code); titles.add(action.title());
        }
        binding.dropdownChartState.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_list_item_1, titles));
        binding.dropdownChartState.setText(chartSelectionTitle(),false);
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshChartStateChoices();

        if (ble != null) {
            ble.setListener(this);
        }

        loadRecognitionHistory();
        updateCurrentRecognition();

        if (chartStore != null) {
            String lastLabel = chartStore.getLastLabel();
            String supportedLabel = chartStateCodes.contains(lastLabel) ? lastLabel : "";
            if (!supportedLabel.isEmpty()) {
                selectedChartState = supportedLabel;

                if (binding != null) {
                    binding.dropdownChartState.setText(
                            chartSelectionTitle(),
                            false
                    );
                }
            }
        }

        loadCharts();
    }

    private int themeColor(int resource) {
        return androidx.core.content.ContextCompat.getColor(requireContext(), resource);
    }

    private void showReportTab(boolean sensorTab) {
        showingSensorTab = sensorTab;
        if (binding == null) return;
        binding.sensorTabContent.setVisibility(sensorTab ? View.VISIBLE : View.GONE);
        binding.recognitionTabContent.setVisibility(sensorTab ? View.GONE : View.VISIBLE);

        binding.btnSensorTab.setTextColor(sensorTab ? themeColor(com.ssalab.logger.R.color.primary) : themeColor(com.ssalab.logger.R.color.text_secondary));
        binding.btnRecognitionTab.setTextColor(sensorTab ? themeColor(com.ssalab.logger.R.color.text_secondary) : themeColor(com.ssalab.logger.R.color.purple_accent));
        binding.btnSensorTab.setStrokeWidth(sensorTab ? 1 : 0);
        binding.btnRecognitionTab.setStrokeWidth(sensorTab ? 0 : 1);
        binding.btnSensorTab.setStrokeColor(android.content.res.ColorStateList.valueOf(themeColor(com.ssalab.logger.R.color.primary)));
        binding.btnRecognitionTab.setStrokeColor(android.content.res.ColorStateList.valueOf(themeColor(com.ssalab.logger.R.color.purple_accent)));
        binding.btnSensorTab.setBackgroundTintList(android.content.res.ColorStateList.valueOf(sensorTab ? themeColor(com.ssalab.logger.R.color.cyan_glow) : android.graphics.Color.TRANSPARENT));
        binding.btnRecognitionTab.setBackgroundTintList(android.content.res.ColorStateList.valueOf(sensorTab ? android.graphics.Color.TRANSPARENT : themeColor(com.ssalab.logger.R.color.purple_glow)));
    }

    private void updateCurrentRecognition() {
        if (binding == null || recognitionAdapter == null) return;
        recognitionAdapter.updateSummary(Boolean.TRUE.equals(AppState.get().recognizing().getValue()),
                AppState.get().action().getValue());
    }

    private void loadRecognitionHistory() {
        if (binding == null || store == null || recognitionAdapter == null) return;
        List<RecognitionItem> list = store.getRecognitions();
        recognitionAdapter.submit(list);
        updateCurrentRecognition();
    }

    @Override public void onSaveInstanceState(@NonNull Bundle outState) {
        outState.putBoolean("sensorTab", showingSensorTab);
        super.onSaveInstanceState(outState);
    }

    private void loadCharts() {
        if (binding == null || chartStore == null || !showingSensorTab) return;

        List<ImuChartStore.Series> seriesList = chartStore.getAllSeries();
        binding.chartsContainer.removeAllViews();

        ImuChartStore.Series selected = null;

        for (ImuChartStore.Series series : seriesList) {
            if (series.label != null &&
                    normalizeActivity(series.label).equals(normalizeActivity(selectedChartState))) {
                selected = series;
                break;
            }
        }

        // Một số dữ liệu cũ lưu label không chuẩn nhưng source vẫn là Walking.TXT...
        if (selected == null) {
            for (ImuChartStore.Series series : seriesList) {
                String sourceName = shortFileName(series.source);
                if (normalizeActivity(sourceName).startsWith(normalizeActivity(selectedChartState))) {
                    selected = series;
                    break;
                }
            }
        }

        binding.tvSelectedChartInfo.setText(
                displayChartState(selectedChartState) + " • " + com.ssalab.logger.ui.AppText.t(selectedChartType)
        );

        if (selected == null) {
            binding.tvEmptyCharts.setVisibility(View.VISIBLE);
            binding.tvEmptyCharts.setText(com.ssalab.logger.R.string.workspace_chart_empty);
            return;
        }

        binding.tvEmptyCharts.setVisibility(View.GONE);
        binding.chartsContainer.setVisibility(View.VISIBLE);
        binding.chartsContainer.addView(createChartCard(selected));
        binding.chartsContainer.requestLayout();
        binding.chartsContainer.invalidate();
    }

    private View createChartCard(ImuChartStore.Series series) {
        MaterialCardView card = new MaterialCardView(requireContext());
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        cardLp.topMargin = dp(12);
        card.setLayoutParams(cardLp);
        card.setRadius(dp(18));
        card.setCardElevation(0);
        card.setCardBackgroundColor(themeColor(com.ssalab.logger.R.color.glass_surface));
        card.setStrokeColor(themeColor(com.ssalab.logger.R.color.glass_stroke));
        card.setStrokeWidth(dp(1));

        LinearLayout body = new LinearLayout(requireContext());
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(14), dp(14), dp(14), dp(12));

        TextView title = new TextView(requireContext());
        title.setText(displayChartState(series.label));
        title.setTextSize(18);
        title.setTextColor(resolveTextColor(true));
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        body.addView(title);

        TextView source = new TextView(requireContext());
        source.setText(com.ssalab.logger.ui.AppText.t("Nguồn: ") + shortFileName(series.source)
                + " • " + series.points.size() + com.ssalab.logger.ui.AppText.t(" điểm hiển thị"));
        source.setTextSize(11);
        source.setTextColor(resolveTextColor(false));

        LinearLayout.LayoutParams sourceLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        sourceLp.topMargin = dp(3);
        body.addView(source, sourceLp);

        if (selectedChartType.equals("Cả hai") ||
                selectedChartType.equals("Accelerometer")) {
            addSignalChart(
                    body,
                    "Accelerometer (ax, ay, az)",
                    ImuSignalChartView.MODE_ACCEL,
                    series
            );
        }

        if (selectedChartType.equals("Cả hai") ||
                selectedChartType.equals("Gyroscope")) {
            addSignalChart(
                    body,
                    "Gyroscope (gx, gy, gz)",
                    ImuSignalChartView.MODE_GYRO,
                    series
            );
        }

        card.addView(body);
        return card;
    }

    private void addSignalChart(
            LinearLayout body,
            String titleText,
            int mode,
            ImuChartStore.Series series
    ) {
        TextView chartTitle = new TextView(requireContext());
        chartTitle.setText(titleText);
        chartTitle.setTextSize(14);
        chartTitle.setTextColor(mode == ImuSignalChartView.MODE_ACCEL
                ? themeColor(com.ssalab.logger.R.color.green_status) : themeColor(com.ssalab.logger.R.color.orange));
        chartTitle.setTypeface(
                chartTitle.getTypeface(),
                android.graphics.Typeface.BOLD
        );

        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        titleLp.topMargin = dp(12);
        body.addView(chartTitle, titleLp);

        ImuSignalChartView chart = new ImuSignalChartView(requireContext());
        chart.setMode(mode);
        chart.setPoints(series.points);

        LinearLayout.LayoutParams chartLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(300)
        );

        body.addView(chart, chartLp);
    }

    private int localReadGeneration;
    private void chooseLocalRecording() {
        com.ssalab.logger.data.CollectionDataCache cache = new com.ssalab.logger.data.CollectionDataCache(requireContext());
        java.util.List<com.ssalab.logger.model.HistoryEntry> entries = new java.util.ArrayList<>();
        java.util.List<String> titles = new java.util.ArrayList<>();
        for (com.ssalab.logger.model.HistoryEntry entry : store.getAllHistory()) {
            if (com.ssalab.logger.model.HistoryEntry.TYPE_RECOGNITION.equals(entry.type)) continue;
            String key = entry.localDataKey == null || entry.localDataKey.isEmpty() ? entry.fileName : entry.localDataKey;
            if (!cache.has(key)) continue;
            entries.add(entry);
            titles.add(entry.startTime + " · " + displayChartState(entry.title) + "\n" + entry.fileName);
        }
        if (entries.isEmpty()) {
            Toast.makeText(requireContext(), com.ssalab.logger.R.string.workspace_local_empty, Toast.LENGTH_LONG).show(); return;
        }
        new AlertDialog.Builder(requireContext()).setTitle(com.ssalab.logger.R.string.workspace_local)
            .setItems(titles.toArray(new String[0]), (dialog, index) -> {
                com.ssalab.logger.model.HistoryEntry entry = entries.get(index);
                String key = entry.localDataKey == null || entry.localDataKey.isEmpty() ? entry.fileName : entry.localDataKey;
                int generation = ++localReadGeneration;
                binding.btnLocalRecordings.setEnabled(false);
                binding.tvEmptyCharts.setVisibility(View.VISIBLE);
                binding.tvEmptyCharts.setText(com.ssalab.logger.R.string.workspace_reading);
                ImuChartStore parser = chartStore;
                android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
                new Thread(() -> {
                    ImuChartStore.Series parsed = null;
                    try (java.io.InputStream input = cache.openRead(key)) { parsed = parser.parseTxt(input, entry.fileName); }
                    catch (Exception ignored) { }
                    final ImuChartStore.Series result = parsed;
                    main.post(() -> {
                        if (binding == null || generation != localReadGeneration) return;
                        binding.btnLocalRecordings.setEnabled(true);
                        if (result == null || result.points.size() < 2) {
                            binding.tvEmptyCharts.setText(com.ssalab.logger.R.string.workspace_local_invalid); return;
                        }
                        chartStore.saveSeries(result); refreshChartStateChoices(); selectedChartState = result.label;
                        binding.dropdownChartState.setText(chartSelectionTitle(), false); loadCharts();
                    });
                }, "local-recording-parser").start();
            }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private void requestSdTxtListForChart() {
        if (ble == null || !ble.isConnected()) {
            Toast.makeText(
                    requireContext(),
                    com.ssalab.logger.ui.AppText.t("Hãy kết nối ESP32-S3 trước"),
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        if (Boolean.TRUE.equals(AppState.get().recording().getValue())) {
            Toast.makeText(
                    requireContext(),
                    com.ssalab.logger.ui.AppText.t("Hãy dừng thu trước khi đọc file từ thẻ SD"),
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        waitingSdChartList = true;
        downloadingSdChart = false;
        sdChartListBuffer.setLength(0);

        binding.tvEmptyCharts.setVisibility(View.VISIBLE);
        binding.tvEmptyCharts.setText(com.ssalab.logger.ui.AppText.t("Đang đọc danh sách file TXT trên thẻ SD..."));

        if (!ble.send("LOAD")) {
            waitingSdChartList = false;
            binding.tvEmptyCharts.setText(com.ssalab.logger.ui.AppText.t("Không gửi được lệnh LOAD tới ESP32."));
        }
    }

    private void showSdChartFilePicker(String listText) {
        String[] rawLines = listText.split("\\r?\\n");

        ArrayList<String> names = new ArrayList<>();
        ArrayList<Integer> indexes = new ArrayList<>();

        for (String raw : rawLines) {
            String line = raw.trim();

            if (line.isEmpty() || line.matches("\\d+\\s+Files?")) {
                continue;
            }

            java.util.regex.Matcher matcher =
                    java.util.regex.Pattern
                            .compile(
                                    "^(\\d+)\\s+(.+?\\.TXT)(?:\\s+\\d+)?$",
                                    java.util.regex.Pattern.CASE_INSENSITIVE
                            )
                            .matcher(line);

            if (matcher.find()) {
                try {
                    indexes.add(Integer.parseInt(matcher.group(1)));
                    names.add(matcher.group(2));
                } catch (Exception ignored) {}
            }
        }

        if (names.isEmpty()) {
            binding.tvEmptyCharts.setVisibility(View.VISIBLE);
            binding.tvEmptyCharts.setText(com.ssalab.logger.ui.AppText.t("Không tìm thấy file TXT trên thẻ SD."));
            return;
        }

        new AlertDialog.Builder(requireContext())
                .setTitle(com.ssalab.logger.ui.AppText.t("Chọn file TXT từ thẻ SD"))
                .setItems(
                        names.toArray(new String[0]),
                        (dialog, which) ->
                                downloadSdTxtForChart(
                                        indexes.get(which),
                                        names.get(which)
                                )
                )
                .setNegativeButton(com.ssalab.logger.ui.AppText.t("Hủy"), null)
                .show();
    }

    private void downloadSdTxtForChart(int index, String remoteName) {
        if (ble == null || !ble.isConnected()) {
            return;
        }

        downloadingSdChart = true;
        waitingSdChartList = false;
        sdChartCollector = null;

        binding.tvEmptyCharts.setVisibility(View.VISIBLE);
        binding.tvEmptyCharts.setText(
                com.ssalab.logger.ui.AppText.t("Đang tải ") + remoteName + com.ssalab.logger.ui.AppText.t(" từ thẻ SD để vẽ biểu đồ...")
        );

        // Dùng index do chính danh sách LOAD trả về.
        if (!ble.send("DOWNLOAD," + index)) {
            downloadingSdChart = false;
            binding.tvEmptyCharts.setText(com.ssalab.logger.ui.AppText.t("Không gửi được lệnh tải file từ thẻ SD."));
        }
    }

    private void completeSdChartDownload() {
        if (sdChartCollector == null) {
            downloadingSdChart = false;
            binding.tvEmptyCharts.setVisibility(View.VISIBLE);
            binding.tvEmptyCharts.setText(com.ssalab.logger.ui.AppText.t("File tải về không có dữ liệu biểu đồ."));
            return;
        }

        ImuChartStore.Series series = sdChartCollector.finish();
        sdChartCollector = null;
        downloadingSdChart = false;

        if (series.points == null || series.points.size() < 2) {
            binding.tvEmptyCharts.setVisibility(View.VISIBLE);
            binding.tvEmptyCharts.setText(
                    com.ssalab.logger.ui.AppText.t("Không đọc được dữ liệu IMU hợp lệ từ file TXT đã chọn.")
            );
            return;
        }

        chartStore.saveSeries(series);

        selectedChartState = series.label;
        binding.dropdownChartState.setText(chartSelectionTitle(), false);

        Toast.makeText(
                requireContext(),
                com.ssalab.logger.ui.AppText.t("Đã tạo biểu đồ ") + series.label + com.ssalab.logger.ui.AppText.t(" từ thẻ SD"),
                Toast.LENGTH_SHORT
        ).show();

        loadCharts();
    }

    @Override
    public void onScanResults(List<ScanResult> results) {
        // Tab Báo cáo không sử dụng kết quả quét.
    }

    @Override
    public void onStatus(String message) {
        // Không thay đổi giao diện Báo cáo với status BLE chung.
    }

    @Override
    public void onMessage(String message) {
        if (binding == null || message == null) return;

        if (waitingSdChartList) {
            if (sdChartListBuffer.length() > 0) {
                sdChartListBuffer.append('\n');
            }

            sdChartListBuffer.append(message);

            if (message.matches("\\d+\\s+Files?")) {
                waitingSdChartList = false;

                String completeList = sdChartListBuffer.toString();
                sdChartListBuffer.setLength(0);

                showSdChartFilePicker(completeList);
                return;
            }

            if (message.equals("0 File") || message.startsWith("ERR_")) {
                waitingSdChartList = false;
                sdChartListBuffer.setLength(0);
                binding.tvEmptyCharts.setVisibility(View.VISIBLE);
                binding.tvEmptyCharts.setText(message);
                return;
            }

            return;
        }

        if (!downloadingSdChart) {
            return;
        }

        if (message.startsWith("DOWNLOAD_BEGIN:")) {
            String info =
                    message.substring("DOWNLOAD_BEGIN:".length()).trim();

            int comma = info.lastIndexOf(',');
            String remoteName =
                    comma >= 0
                            ? info.substring(0, comma).trim()
                            : info;

            sdChartCollector =
                    new ImuChartStore.StreamCollector(remoteName);

            binding.tvEmptyCharts.setVisibility(View.VISIBLE);
            binding.tvEmptyCharts.setText(
                    com.ssalab.logger.ui.AppText.t("Đang đọc dữ liệu ") + remoteName + "..."
            );
            return;
        }

        if (message.startsWith("DOWNLOAD_DATA:")) {
            if (sdChartCollector != null) {
                sdChartCollector.accept(
                        message.substring("DOWNLOAD_DATA:".length())
                );
            }
            return;
        }

        if (message.equals("DOWNLOAD_END")) {
            completeSdChartDownload();
            return;
        }

        if (message.startsWith("DOWNLOAD_ERROR") ||
                message.equals("DOWNLOAD_CANCELLED") ||
                message.startsWith("ERR_")) {

            downloadingSdChart = false;
            sdChartCollector = null;

            binding.tvEmptyCharts.setVisibility(View.VISIBLE);
            binding.tvEmptyCharts.setText(
                    com.ssalab.logger.ui.AppText.t("Không tải được file từ thẻ SD: ") + message
            );
        }
    }

    private void importTxtForChart(Uri uri) {
        Toast.makeText(requireContext(), com.ssalab.logger.ui.AppText.t("Đang đọc dữ liệu TXT…"), Toast.LENGTH_SHORT).show();

        new Thread(() -> {
            try (InputStream input =
                         requireContext().getContentResolver().openInputStream(uri)) {

                if (input == null) throw new Exception(com.ssalab.logger.ui.AppText.t("Không mở được file"));

                String fileName = getDisplayName(uri);
                ImuChartStore.Series series = chartStore.parseTxt(input, fileName);

                if (series.points.size() < 2) {
                    requireActivity().runOnUiThread(() ->
                            Toast.makeText(requireContext(),
                                    com.ssalab.logger.ui.AppText.t("File TXT không có dữ liệu IMU hợp lệ."),
                                    Toast.LENGTH_LONG).show());
                    return;
                }

                chartStore.saveSeries(series);

                requireActivity().runOnUiThread(() -> {
                    Toast.makeText(requireContext(),
                            com.ssalab.logger.ui.AppText.t("Đã cập nhật biểu đồ ") + series.label,
                            Toast.LENGTH_SHORT).show();
                    loadCharts();
                });

            } catch (Exception e) {
                requireActivity().runOnUiThread(() ->
                        Toast.makeText(requireContext(),
                                com.ssalab.logger.ui.AppText.t("Không đọc được TXT: ") + e.getMessage(),
                                Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private String getDisplayName(Uri uri) {
        String result = "IMU.TXT";

        try (Cursor cursor = requireContext().getContentResolver().query(
                uri, null, null, null, null)) {

            if (cursor != null && cursor.moveToFirst()) {
                int column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (column >= 0) result = cursor.getString(column);
            }
        } catch (Exception ignored) {}

        return result;
    }

    private void confirmDeleteRecognition(RecognitionItem item) {
        new AlertDialog.Builder(requireContext())
                .setTitle(com.ssalab.logger.ui.AppText.t("Xóa báo cáo nhận diện"))
                .setMessage(com.ssalab.logger.ui.AppText.t("Bạn muốn xóa phiên nhận diện “") + item.action + "”?")
                .setNegativeButton(com.ssalab.logger.ui.AppText.t("Hủy"), null)
                .setPositiveButton(com.ssalab.logger.ui.AppText.t("Xóa"), (d, w) -> {
                    store.deleteRecognition(item.id);
                    loadRecognitionHistory();
                    updateCurrentRecognition();
                })
                .show();
    }

    private void confirmClearAll() {
        new AlertDialog.Builder(requireContext())
                .setTitle(com.ssalab.logger.ui.AppText.t("Xóa toàn bộ báo cáo"))
                .setMessage(com.ssalab.logger.ui.AppText.t("Xóa toàn bộ lịch sử nhận diện lưu trên điện thoại?"))
                .setNegativeButton(com.ssalab.logger.ui.AppText.t("Hủy"), null)
                .setPositiveButton(com.ssalab.logger.ui.AppText.t("Xóa tất cả"), (d, w) -> {
                    store.clearRecognitions();
                    loadRecognitionHistory();
                    updateCurrentRecognition();
                })
                .show();
    }

    private int resolveTextColor(boolean primary) {
        boolean dark = (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;

        if (dark) return android.graphics.Color.rgb(primary ? 238 : 180,
                primary ? 238 : 180, primary ? 242 : 186);

        return android.graphics.Color.rgb(primary ? 40 : 105,
                primary ? 40 : 105, primary ? 45 : 110);
    }

    private String shortFileName(String source) {
        if (source == null || source.isEmpty()) return "TXT";
        String s = source.replace('\\', '/');
        int slash = s.lastIndexOf('/');
        return slash >= 0 ? s.substring(slash + 1) : s;
    }

    private String normalizeActivity(String value) {
        if (value == null) return "";
        String v = value.trim().toLowerCase(java.util.Locale.ROOT);
        if (v.endsWith(".txt")) v = v.substring(0, v.length() - 4);
        // Bỏ hậu tố phiên/tần số nếu dữ liệu cũ có dạng Walking_50HZ, Walking_001...
        int underscore = v.indexOf('_');
        if (underscore > 0) v = v.substring(0, underscore);
        return v.replace(" ", "");
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    public void onDestroyView() {
        localReadGeneration++;
        if (ble != null) {
            ble.removeListener(this);
        }

        waitingSdChartList = false;
        downloadingSdChart = false;
        sdChartCollector = null;

        super.onDestroyView();
        binding = null;
    }
    private String chartSelectionTitle() {
        return com.ssalab.logger.data.CollectionActions.contains(requireContext(), selectedChartState)
                ? displayChartState(selectedChartState)
                : getString(com.ssalab.logger.R.string.workspace_selected_recording);
    }

    private String displayChartState(String internal) {
        if (internal == null) return com.ssalab.logger.ui.AppText.t("Đi");
        if (com.ssalab.logger.data.CollectionActions.contains(requireContext(), internal))
            return com.ssalab.logger.data.CollectionActions.title(requireContext(), internal);
        String key = internal.trim().toLowerCase(java.util.Locale.ROOT).replace("_", "").replace(" ", "");
        switch (key) {
            case "merged": return getString(com.ssalab.logger.R.string.workspace_merged);
            case "walking": return com.ssalab.logger.ui.AppText.t("Đi");
            case "standing": return com.ssalab.logger.ui.AppText.t("Đứng");
            case "lying": return com.ssalab.logger.ui.AppText.t("Nằm");
            case "sitting": return com.ssalab.logger.ui.AppText.t("Ngồi");
            case "running": return com.ssalab.logger.ui.AppText.t("Chạy bộ");
            case "bentwalking": return com.ssalab.logger.ui.AppText.t("Đi khom lưng");
            case "lowcrawl": return com.ssalab.logger.ui.AppText.t("Bò thấp");
            case "crawling": return com.ssalab.logger.ui.AppText.t("Bò trườn");
            case "falling": case "fall": return com.ssalab.logger.ui.AppText.t("Ngã");
            case "jumping": return com.ssalab.logger.ui.AppText.t("Nhảy");
            case "climbing": return com.ssalab.logger.ui.AppText.t("Leo thang");
            case "transition": case "đangchuyển": return com.ssalab.logger.ui.AppText.t("Đang nhận diện");
            default: return internal;
        }
    }


}
