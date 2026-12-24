package com.ssalab.logger.ui.history;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import android.bluetooth.le.ScanResult;
import android.graphics.Typeface;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.ssalab.logger.ble.BleManager;
import com.ssalab.logger.data.CollectionDataCache;
import java.util.Locale;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.ssalab.logger.data.LocalSessionStore;
import com.ssalab.logger.databinding.FragmentHistoryBinding;
import com.ssalab.logger.model.HistoryEntry;

import java.util.List;

public class HistoryFragment extends Fragment implements BleManager.Listener {
    private FragmentHistoryBinding binding;
    private HistoryAdapter adapter;
    private LocalSessionStore store;
    private CollectionDataCache dataCache;
    private BleManager ble;

    private HistoryEntry pendingCollection = null;
    private boolean historyDownloadActive = false;
    private AlertDialog loadingDialog = null;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentHistoryBinding.inflate(inflater, container, false);
        store = new LocalSessionStore(requireContext());
        dataCache = new CollectionDataCache(requireContext());
        ble = BleManager.get(requireContext());

        adapter = new HistoryAdapter(
                this::openHistoryEntry,
                this::confirmDeleteSession
        );
        binding.historyList.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.historyList.setAdapter(adapter);
        binding.btnDeleteAll.setOnClickListener(v -> confirmDeleteAll());
        binding.btnHistoryHelp.setOnClickListener(v -> com.ssalab.logger.ui.help.UserGuide.history(requireContext()));
        load();
        return binding.getRoot();
    }

    @Override
    public void onResume() {
        super.onResume();

        if (ble != null) {
            ble.setListener(this);
        }

        load();
    }

    private void load() {
        if (binding == null || store == null) return;
        List<HistoryEntry> list = new java.util.ArrayList<>(store.getAllHistory());
        boolean collection = getArguments() != null && getArguments().getBoolean("collectionWorkspace", false);
        list.removeIf(entry -> collection == HistoryEntry.TYPE_RECOGNITION.equals(entry.type));
        adapter.submit(list);
        binding.tvHistoryCount.setText(com.ssalab.logger.ui.AppText.t("Tổng: ") + list.size() + com.ssalab.logger.ui.AppText.t(" phiên"));
        binding.tvEmptyHistory.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void openHistoryEntry(HistoryEntry item) {
        if (item == null) return;

        if (HistoryEntry.TYPE_RECOGNITION.equals(item.type)) {
            showRecognitionDetails(item);
            return;
        }

        showCollectionData(item);
    }

    private void showRecognitionDetails(HistoryEntry item) {
        if (!getChildFragmentManager().isStateSaved() && getChildFragmentManager().findFragmentByTag("session_details") == null)
            RecognitionDetailsDialog.forSession(item.id).showNow(getChildFragmentManager(), "session_details");
    }

    private String historyDataKey(HistoryEntry item) {
        return item.localDataKey == null || item.localDataKey.isEmpty() ? item.fileName : item.localDataKey;
    }

    private void showCollectionData(HistoryEntry item) {
        if (dataCache != null &&
                dataCache.has(historyDataKey(item))) {
            openCachedDataDialog(item);
            return;
        }

        if (ble == null || !ble.isConnected()) {
            new AlertDialog.Builder(requireContext())
                    .setTitle(com.ssalab.logger.ui.AppText.t("Dữ liệu ") + item.fileName)
                    .setMessage(
                            buildCollectionInfo(item)
                                    + "\n\n"
                                    + com.ssalab.logger.ui.AppText.t("Phiên này chưa có bản TXT lưu cục bộ. ")
                                    + com.ssalab.logger.ui.AppText.t("Hãy kết nối ESP32-S3 để app tải đúng file từ thẻ SD.")
                    )
                    .setPositiveButton(com.ssalab.logger.ui.AppText.t("Đóng"), null)
                    .show();
            return;
        }

        pendingCollection = item;
        historyDownloadActive = true;

        loadingDialog =
                new AlertDialog.Builder(requireContext())
                        .setTitle(com.ssalab.logger.ui.AppText.t("Đang tải ") + item.fileName)
                        .setMessage(
                                com.ssalab.logger.ui.AppText.t("Đang lấy dữ liệu phiên thu từ thẻ SD...")
                        )
                        .setCancelable(false)
                        .create();

        loadingDialog.show();

        boolean sent = ble.send(
                "DOWNLOAD_PATH," + item.fileName
        );

        if (!sent) {
            historyDownloadActive = false;
            pendingCollection = null;
            dismissLoading();
            Toast.makeText(
                    requireContext(),
                    com.ssalab.logger.ui.AppText.t("Không gửi được yêu cầu tải file"),
                    Toast.LENGTH_SHORT
            ).show();
        }
    }

    private void openCachedDataDialog(HistoryEntry item) {
        String data = dataCache.readPreview(
                historyDataKey(item),
                1200
        );

        if (data == null || data.trim().isEmpty()) {
            Toast.makeText(
                    requireContext(),
                    com.ssalab.logger.ui.AppText.t("File dữ liệu cục bộ đang rỗng"),
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        TextView text = new TextView(requireContext());
        text.setText(
                buildCollectionInfo(item)
                        + "\n\n"
                        + ((com.ssalab.logger.data.MergedFiles.isMerged(item.fileName) || "Merged".equals(item.title)) ? dataCache.mergedSummary(requireContext(),historyDataKey(item)) + "\n\n" : "")
                        + com.ssalab.logger.ui.AppText.t("----- DỮ LIỆU TXT -----\n")
                        + data
        );
        text.setTextSize(12);
        text.setTypeface(Typeface.MONOSPACE);
        text.setTextIsSelectable(true);

        int pad = (int) (
                16
                        * getResources()
                        .getDisplayMetrics()
                        .density
        );

        text.setPadding(pad, pad, pad, pad);

        ScrollView scroll = new ScrollView(requireContext());
        scroll.addView(text);

        new AlertDialog.Builder(requireContext())
                .setTitle(com.ssalab.logger.ui.AppText.t("Dữ liệu ") + item.fileName)
                .setView(scroll)
                .setPositiveButton(com.ssalab.logger.ui.AppText.t("Đóng"), null)
                .show();
    }

    private String mergedActionNames(String codes) {
        if (codes == null || codes.isEmpty()) return getString(com.ssalab.logger.R.string.history_merged_hint);
        java.util.List<String> names=new java.util.ArrayList<>();
        for(String code:codes.split(",")) names.add(com.ssalab.logger.data.CollectionActions.title(requireContext(),code));
        return android.text.TextUtils.join(" → ",names);
    }

    private String buildCollectionInfo(HistoryEntry item) {
        return ((com.ssalab.logger.data.MergedFiles.isMerged(item.fileName) || "Merged".equals(item.title))
                ? getString(com.ssalab.logger.R.string.history_merged_title) + "\n" + mergedActionNames(item.collectionActions)
                : com.ssalab.logger.ui.AppText.t("Trạng thái: ") + item.title) + "\n"
                + com.ssalab.logger.ui.AppText.t("Thời gian: ")
                + item.startTime
                + " → "
                + item.endTime
                + "\n"
                + com.ssalab.logger.ui.AppText.t("Số mẫu: ")
                + item.samples
                + "\n"
                + com.ssalab.logger.ui.AppText.t("Tần số cài đặt: ")
                + item.targetHz
                + " Hz\n"
                + String.format(
                        Locale.getDefault(),
                        com.ssalab.logger.ui.AppText.t("Tần số thực tế: %.2f Hz\n"),
                        item.actualHz
                )
                + (item.localDataKey.isEmpty() ? "" : getString(com.ssalab.logger.R.string.history_ble_snapshot) + "\n")
                + "File: "
                + item.fileName;
    }

    private String formatDuration(long ms) {
        long totalSeconds =
                Math.max(0L, ms) / 1000L;

        long minutes = totalSeconds / 60L;
        long seconds = totalSeconds % 60L;

        return String.format(
                Locale.getDefault(),
                "%02d:%02d",
                minutes,
                seconds
        );
    }

    private void dismissLoading() {
        if (loadingDialog != null) {
            try {
                loadingDialog.dismiss();
            } catch (Exception ignored) {}
        }

        loadingDialog = null;
    }

    @Override
    public void onScanResults(List<ScanResult> results) {
        // Lịch sử không dùng kết quả quét.
    }

    @Override
    public void onStatus(String message) {
        // Không hiển thị phản hồi BLE thô ở tab Lịch sử.
    }

    @Override
    public void onMessage(String message) {
        if (!historyDownloadActive ||
                pendingCollection == null ||
                dataCache == null ||
                message == null) {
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

            dataCache.begin(historyDataKey(pendingCollection));
            return;
        }

        if (message.startsWith("DOWNLOAD_DATA:")) {
            dataCache.appendLine(
                    message.substring(
                            "DOWNLOAD_DATA:".length()
                    )
            );
            return;
        }

        if (message.equals("DOWNLOAD_END")) {
            dataCache.finish();

            HistoryEntry finished =
                    pendingCollection;

            historyDownloadActive = false;
            pendingCollection = null;
            dismissLoading();

            openCachedDataDialog(finished);
            return;
        }

        if (message.startsWith("DOWNLOAD_ERROR") ||
                message.startsWith("ERR_") ||
                message.equals("DOWNLOAD_CANCELLED")) {

            dataCache.abort();
            historyDownloadActive = false;
            pendingCollection = null;
            dismissLoading();

            Toast.makeText(
                    requireContext(),
                    com.ssalab.logger.ui.AppText.t("Không đọc được file: ") + message,
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    private void confirmDeleteSession(HistoryEntry item) {
        String kind = HistoryEntry.TYPE_RECOGNITION.equals(item.type)
                ? com.ssalab.logger.ui.AppText.t("phiên nhận diện") : com.ssalab.logger.ui.AppText.t("phiên thu dữ liệu");
        new AlertDialog.Builder(requireContext())
                .setTitle(com.ssalab.logger.ui.AppText.t("Xóa phiên lịch sử"))
                .setMessage(com.ssalab.logger.ui.AppText.t("Bạn muốn xóa ") + kind + " “" + item.title + com.ssalab.logger.ui.AppText.t("” khỏi lịch sử trên điện thoại?"))
                .setNegativeButton(com.ssalab.logger.ui.AppText.t("Hủy"), null)
                .setPositiveButton(com.ssalab.logger.ui.AppText.t("Tiếp tục"), (d, w) -> secondDeleteSession(item))
                .show();
    }

    private void secondDeleteSession(HistoryEntry item) {
        new AlertDialog.Builder(requireContext())
                .setTitle(com.ssalab.logger.ui.AppText.t("Xóa phiên lịch sử"))
                .setMessage(com.ssalab.logger.ui.AppText.t("Dữ liệu lịch sử sau khi xóa không thể khôi phục. File TXT trên thẻ SD không bị xóa."))
                .setNegativeButton(com.ssalab.logger.ui.AppText.t("Không"), null)
                .setPositiveButton(com.ssalab.logger.ui.AppText.t("XÓA"), (d, w) -> {
                    store.deleteHistoryEntry(item);
                    load();
                })
                .show();
    }

    private void confirmDeleteAll() {
        new AlertDialog.Builder(requireContext())
                .setTitle(com.ssalab.logger.ui.AppText.t("Xóa toàn bộ lịch sử"))
                .setMessage(com.ssalab.logger.ui.AppText.t("Xóa các phiên thuộc chế độ hiện tại?"))
                .setNegativeButton(com.ssalab.logger.ui.AppText.t("Hủy"), null)
                .setPositiveButton(com.ssalab.logger.ui.AppText.t("Tiếp tục"), (d, w) ->
                        new AlertDialog.Builder(requireContext())
                                .setTitle(com.ssalab.logger.ui.AppText.t("Xóa toàn bộ lịch sử"))
                                .setMessage(com.ssalab.logger.ui.AppText.t("Không thể khôi phục lịch sử sau khi xóa. File TXT trên thẻ SD vẫn được giữ nguyên."))
                                .setNegativeButton(com.ssalab.logger.ui.AppText.t("Không"), null)
                                .setPositiveButton(com.ssalab.logger.ui.AppText.t("XÓA TẤT CẢ"), (d2, w2) -> {
                                    for (HistoryEntry entry : new java.util.ArrayList<>(store.getAllHistory())) {
                                        boolean collection = getArguments() != null && getArguments().getBoolean("collectionWorkspace", false);
                                        if (collection != HistoryEntry.TYPE_RECOGNITION.equals(entry.type)) store.deleteHistoryEntry(entry);
                                    }
                                    load();
                                })
                                .show())
                .show();
    }

    @Override
    public void onDestroyView() {
        dismissLoading();

        if (dataCache != null &&
                historyDownloadActive) {
            dataCache.abort();
        }

        historyDownloadActive = false;
        pendingCollection = null;

        if (ble != null) {
            ble.removeListener(this);
        }

        super.onDestroyView();
        binding = null;
    }
}
