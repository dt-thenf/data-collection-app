package com.ssalab.logger.ui.history;

import android.bluetooth.le.ScanResult;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.ssalab.logger.R;
import com.ssalab.logger.ble.BleManager;
import com.ssalab.logger.data.AppState;
import com.ssalab.logger.data.CollectionActions;
import com.ssalab.logger.data.CollectionDataCache;
import com.ssalab.logger.data.LocalSessionStore;
import com.ssalab.logger.data.MergedCollection;
import com.ssalab.logger.data.MergedFiles;
import com.ssalab.logger.databinding.FragmentHistoryBinding;
import com.ssalab.logger.model.HistoryEntry;
import com.ssalab.logger.ui.AppText;
import com.ssalab.logger.ui.help.UserGuide;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Predicate;

/* JADX INFO: loaded from: classes9.dex */
public class HistoryFragment extends Fragment implements BleManager.Listener {
    private HistoryAdapter adapter;
    private FragmentHistoryBinding binding;
    private BleManager ble;
    private CollectionDataCache dataCache;
    private LocalSessionStore store;
    private HistoryEntry pendingCollection = null;
    private boolean historyDownloadActive = false;
    private AlertDialog loadingDialog = null;

    private String buildCollectionInfo(HistoryEntry historyEntry) {
        return ((MergedFiles.isMerged(historyEntry.fileName) || "Merged".equals(historyEntry.title)) ? getString(R.string.history_merged_title) + "\n" + mergedActionNames(historyEntry.collectionActions) : AppText.t("Trạng thái: ") + historyEntry.title) + "\n" + AppText.t("Thời gian: ") + historyEntry.startTime + " → " + historyEntry.endTime + "\n" + AppText.t("Số mẫu: ") + historyEntry.samples + "\n" + AppText.t("Tần số cài đặt: ") + historyEntry.targetHz + " Hz\n" + String.format(Locale.getDefault(), AppText.t("Tần số thực tế: %.2f Hz\n"), Float.valueOf(historyEntry.actualHz)) + (historyEntry.localDataKey.isEmpty() ? "" : getString(R.string.history_ble_snapshot) + "\n") + "File: " + historyEntry.fileName;
    }

    private void confirmDeleteAll() {
        new AlertDialog.Builder(requireContext()).setTitle(AppText.t("Xóa toàn bộ lịch sử")).setMessage(AppText.t("Xóa các phiên thuộc chế độ hiện tại?")).setNegativeButton(AppText.t("Hủy"), (DialogInterface.OnClickListener) null).setPositiveButton(AppText.t("Tiếp tục"), new DialogInterface.OnClickListener() { // from class: com.ssalab.logger.ui.history.HistoryFragment$$ExternalSyntheticLambda6
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                HistoryFragment.this.lambda$confirmDeleteAll$9(dialogInterface, i);
            }
        }).show();
    }

    private void confirmDeleteSelected() {
        final List<HistoryEntry> selectedItems = this.adapter.getSelectedItems();
        if (selectedItems.isEmpty()) {
            return;
        }
        new AlertDialog.Builder(requireContext()).setTitle(AppText.t("Xóa ") + selectedItems.size() + AppText.t(" file đã chọn")).setMessage(AppText.t("Bạn có chắc chắn muốn xóa ") + selectedItems.size() + AppText.t(" phiên đã chọn khỏi điện thoại?")).setNegativeButton(AppText.t("Hủy"), (DialogInterface.OnClickListener) null).setPositiveButton(AppText.t("XÓA"), new DialogInterface.OnClickListener() { // from class: com.ssalab.logger.ui.history.HistoryFragment$$ExternalSyntheticLambda4
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                HistoryFragment.this.lambda$confirmDeleteSelected$4(selectedItems, dialogInterface, i);
            }
        }).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void confirmDeleteSession(final HistoryEntry historyEntry) {
        new AlertDialog.Builder(requireContext()).setTitle(AppText.t("Xóa phiên lịch sử")).setMessage(AppText.t("Bạn muốn xóa ") + AppText.t(HistoryEntry.TYPE_RECOGNITION.equals(historyEntry.type) ? "phiên nhận diện" : "phiên thu dữ liệu") + " “" + historyEntry.title + AppText.t("” khỏi lịch sử trên điện thoại?")).setNegativeButton(AppText.t("Hủy"), (DialogInterface.OnClickListener) null).setPositiveButton(AppText.t("Tiếp tục"), new DialogInterface.OnClickListener() { // from class: com.ssalab.logger.ui.history.HistoryFragment$$ExternalSyntheticLambda7
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                HistoryFragment.this.lambda$confirmDeleteSession$6(historyEntry, dialogInterface, i);
            }
        }).show();
    }

    private void dismissLoading() {
        if (this.loadingDialog != null) {
            try {
                this.loadingDialog.dismiss();
            } catch (Exception e) {
            }
        }
        this.loadingDialog = null;
    }

    private String formatDuration(long j) {
        long jMax = Math.max(0L, j) / 1000;
        return String.format(Locale.getDefault(), "%02d:%02d", Long.valueOf(jMax / 60), Long.valueOf(jMax % 60));
    }

    private String historyDataKey(HistoryEntry historyEntry) {
        return (historyEntry.localDataKey == null || historyEntry.localDataKey.isEmpty()) ? historyEntry.fileName : historyEntry.localDataKey;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$confirmDeleteAll$8(DialogInterface dialogInterface, int i) {
        for (HistoryEntry historyEntry : new ArrayList<>(this.store.getAllHistory())) {
            boolean z = false;
            if (getArguments() != null && getArguments().getBoolean("collectionWorkspace", false)) {
                z = true;
            }
            if (z != HistoryEntry.TYPE_RECOGNITION.equals(historyEntry.type)) {
                this.store.deleteHistoryEntry(historyEntry);
            }
        }
        load();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$confirmDeleteAll$9(DialogInterface dialogInterface, int i) {
        new AlertDialog.Builder(requireContext()).setTitle(AppText.t("Xóa toàn bộ lịch sử")).setMessage(AppText.t("Không thể khôi phục lịch sử sau khi xóa. File TXT trên thẻ SD vẫn được giữ nguyên.")).setNegativeButton(AppText.t("Không"), (DialogInterface.OnClickListener) null).setPositiveButton(AppText.t("XÓA TẤT CẢ"), new DialogInterface.OnClickListener() { // from class: com.ssalab.logger.ui.history.HistoryFragment$$ExternalSyntheticLambda5
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface2, int i2) {
                HistoryFragment.this.lambda$confirmDeleteAll$8(dialogInterface2, i2);
            }
        }).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$confirmDeleteSelected$4(List list, DialogInterface dialogInterface, int i) {
        Iterator it = list.iterator();
        while (it.hasNext()) {
            this.store.deleteHistoryEntry((HistoryEntry) it.next());
        }
        this.adapter.setSelectionMode(false);
        load();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$confirmDeleteSession$6(HistoryEntry historyEntry, DialogInterface dialogInterface, int i) {
        secondDeleteSession(historyEntry);
    }

    static /* synthetic */ boolean lambda$load$5(boolean z, HistoryEntry historyEntry) {
        return z == HistoryEntry.TYPE_RECOGNITION.equals(historyEntry.type);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$0(View view) {
        this.adapter.setSelectionMode(!this.adapter.isSelectionMode());
        updateSelectionUi(this.adapter.getSelectedCount());
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$1(View view) {
        if (this.adapter.getSelectedCount() == this.adapter.getItemCount()) {
            this.adapter.clearSelection();
        } else {
            this.adapter.selectAll();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$2(View view) {
        if (!this.adapter.isSelectionMode() || this.adapter.getSelectedCount() <= 0) {
            confirmDeleteAll();
        } else {
            confirmDeleteSelected();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$3(View view) {
        UserGuide.history(requireContext());
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$secondDeleteSession$7(HistoryEntry historyEntry, DialogInterface dialogInterface, int i) {
        this.store.deleteHistoryEntry(historyEntry);
        load();
    }

    private void load() {
        if (this.binding == null || this.store == null) {
            return;
        }
        if (Boolean.TRUE.equals(AppState.get().recording().getValue()) || MergedCollection.get(requireContext()).isBusy()) {
            this.binding.tvHistoryHint.setText(AppText.t("Đang thu dữ liệu. Hãy dừng phiên thu trước khi quản lý file."));
        } else {
            this.binding.tvHistoryHint.setText(AppText.t("Chạm để xem chi tiết hoặc dữ liệu file. Giữ hoặc bấm 'Chọn nhiều' để chọn xóa."));
        }
        ArrayList arrayList = new ArrayList(this.store.getAllHistory());
        final boolean z = getArguments() != null && getArguments().getBoolean("collectionWorkspace", false);
        arrayList.removeIf(new Predicate() { // from class: com.ssalab.logger.ui.history.HistoryFragment$$ExternalSyntheticLambda8
            @Override // java.util.function.Predicate
            public final boolean test(Object obj) {
                return HistoryFragment.lambda$load$5(z, (HistoryEntry) obj);
            }
        });
        this.adapter.submit(arrayList);
        this.binding.tvHistoryCount.setText(AppText.t("Tổng: ") + arrayList.size() + AppText.t(" phiên"));
        this.binding.tvEmptyHistory.setVisibility(arrayList.isEmpty() ? 0 : 8);
        updateSelectionUi(this.adapter.getSelectedCount());
    }

    private String mergedActionNames(String str) {
        if (str == null || str.isEmpty()) {
            return getString(R.string.history_merged_hint);
        }
        ArrayList arrayList = new ArrayList();
        for (String str2 : str.split(",")) {
            arrayList.add(CollectionActions.title(requireContext(), str2));
        }
        return TextUtils.join(" → ", arrayList);
    }

    private void openCachedDataDialog(HistoryEntry historyEntry) {
        String preview = this.dataCache.readPreview(historyDataKey(historyEntry), 1200);
        if (preview == null || preview.trim().isEmpty()) {
            Toast.makeText(requireContext(), AppText.t("File dữ liệu cục bộ đang rỗng"), 0).show();
            return;
        }
        TextView textView = new TextView(requireContext());
        textView.setText(buildCollectionInfo(historyEntry) + "\n\n" + ((MergedFiles.isMerged(historyEntry.fileName) || "Merged".equals(historyEntry.title)) ? this.dataCache.mergedSummary(requireContext(), historyDataKey(historyEntry)) + "\n\n" : "") + AppText.t("----- DỮ LIỆU TXT -----\n") + preview);
        textView.setTextSize(12.0f);
        textView.setTypeface(Typeface.MONOSPACE);
        textView.setTextIsSelectable(true);
        int i = (int) (getResources().getDisplayMetrics().density * 16.0f);
        textView.setPadding(i, i, i, i);
        ScrollView scrollView = new ScrollView(requireContext());
        scrollView.addView(textView);
        new AlertDialog.Builder(requireContext()).setTitle(AppText.t("Dữ liệu ") + historyEntry.fileName).setView(scrollView).setPositiveButton(AppText.t("Đóng"), (DialogInterface.OnClickListener) null).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void openHistoryEntry(HistoryEntry historyEntry) {
        if (historyEntry == null) {
            return;
        }
        if (HistoryEntry.TYPE_RECOGNITION.equals(historyEntry.type)) {
            showRecognitionDetails(historyEntry);
        } else {
            showCollectionData(historyEntry);
        }
    }

    private void secondDeleteSession(final HistoryEntry historyEntry) {
        new AlertDialog.Builder(requireContext()).setTitle(AppText.t("Xóa phiên lịch sử")).setMessage(AppText.t("Dữ liệu lịch sử sau khi xóa không thể khôi phục. File TXT trên thẻ SD không bị xóa.")).setNegativeButton(AppText.t("Không"), (DialogInterface.OnClickListener) null).setPositiveButton(AppText.t("XÓA"), new DialogInterface.OnClickListener() { // from class: com.ssalab.logger.ui.history.HistoryFragment$$ExternalSyntheticLambda0
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                HistoryFragment.this.lambda$secondDeleteSession$7(historyEntry, dialogInterface, i);
            }
        }).show();
    }

    private void showCollectionData(HistoryEntry historyEntry) {
        if (this.dataCache != null && this.dataCache.has(historyDataKey(historyEntry))) {
            openCachedDataDialog(historyEntry);
            return;
        }
        if (this.ble == null || !this.ble.isConnected()) {
            new AlertDialog.Builder(requireContext()).setTitle(AppText.t("Dữ liệu ") + historyEntry.fileName).setMessage(buildCollectionInfo(historyEntry) + "\n\n" + AppText.t("Phiên này chưa có bản TXT lưu cục bộ. ") + AppText.t("Hãy kết nối ESP32-S3 để app tải đúng file từ thẻ SD.")).setPositiveButton(AppText.t("Đóng"), (DialogInterface.OnClickListener) null).show();
            return;
        }
        this.pendingCollection = historyEntry;
        this.historyDownloadActive = true;
        this.loadingDialog = new AlertDialog.Builder(requireContext()).setTitle(AppText.t("Đang tải ") + historyEntry.fileName).setMessage(AppText.t("Đang lấy dữ liệu phiên thu từ thẻ SD...")).setCancelable(false).create();
        this.loadingDialog.show();
        if (this.ble.send("DOWNLOAD_PATH," + historyEntry.fileName)) {
            return;
        }
        this.historyDownloadActive = false;
        this.pendingCollection = null;
        dismissLoading();
        Toast.makeText(requireContext(), AppText.t("Không gửi được yêu cầu tải file"), 0).show();
    }

    private void showRecognitionDetails(HistoryEntry historyEntry) {
        if (getChildFragmentManager().isStateSaved() || getChildFragmentManager().findFragmentByTag("session_details") != null) {
            return;
        }
        RecognitionDetailsDialog.forSession(historyEntry.id).showNow(getChildFragmentManager(), "session_details");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void updateSelectionUi(int i) {
        if (this.binding == null) {
            return;
        }
        boolean zIsSelectionMode = this.adapter.isSelectionMode();
        this.binding.btnToggleSelect.setText(zIsSelectionMode ? "Hủy chọn" : "Chọn nhiều");
        this.binding.btnSelectAll.setVisibility(zIsSelectionMode ? 0 : 8);
        this.binding.btnSelectAll.setText((i != this.adapter.getItemCount() || i <= 0) ? "Tất cả" : "Bỏ tất cả");
        if (!zIsSelectionMode || i <= 0) {
            this.binding.btnDeleteAll.setText(AppText.t("Xóa tất cả"));
        } else {
            this.binding.btnDeleteAll.setText("Xóa (" + i + ")");
        }
    }

    @Override // androidx.fragment.app.Fragment
    public View onCreateView(LayoutInflater layoutInflater, ViewGroup viewGroup, Bundle bundle) {
        this.binding = FragmentHistoryBinding.inflate(layoutInflater, viewGroup, false);
        this.store = new LocalSessionStore(requireContext());
        this.dataCache = new CollectionDataCache(requireContext());
        this.ble = BleManager.get(requireContext());
        this.adapter = new HistoryAdapter(new HistoryAdapter.ClickListener() { // from class: com.ssalab.logger.ui.history.HistoryFragment$$ExternalSyntheticLambda9
            @Override // com.ssalab.logger.ui.history.HistoryAdapter.ClickListener
            public final void onClick(HistoryEntry historyEntry) {
                HistoryFragment.this.openHistoryEntry(historyEntry);
            }
        }, new HistoryAdapter.DeleteListener() { // from class: com.ssalab.logger.ui.history.HistoryFragment$$ExternalSyntheticLambda10
            @Override // com.ssalab.logger.ui.history.HistoryAdapter.DeleteListener
            public final void onDelete(HistoryEntry historyEntry) {
                HistoryFragment.this.confirmDeleteSession(historyEntry);
            }
        });
        this.adapter.setSelectionListener(new HistoryAdapter.SelectionListener() { // from class: com.ssalab.logger.ui.history.HistoryFragment$$ExternalSyntheticLambda11
            @Override // com.ssalab.logger.ui.history.HistoryAdapter.SelectionListener
            public final void onSelectionChanged(int i) {
                HistoryFragment.this.updateSelectionUi(i);
            }
        });
        this.binding.historyList.setLayoutManager(new LinearLayoutManager(requireContext()));
        this.binding.historyList.setAdapter(this.adapter);
        this.binding.btnToggleSelect.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.history.HistoryFragment$$ExternalSyntheticLambda12
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                HistoryFragment.this.lambda$onCreateView$0(view);
            }
        });
        this.binding.btnSelectAll.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.history.HistoryFragment$$ExternalSyntheticLambda1
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                HistoryFragment.this.lambda$onCreateView$1(view);
            }
        });
        this.binding.btnDeleteAll.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.history.HistoryFragment$$ExternalSyntheticLambda2
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                HistoryFragment.this.lambda$onCreateView$2(view);
            }
        });
        this.binding.btnHistoryHelp.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.history.HistoryFragment$$ExternalSyntheticLambda3
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                HistoryFragment.this.lambda$onCreateView$3(view);
            }
        });
        load();
        return this.binding.getRoot();
    }

    @Override // androidx.fragment.app.Fragment
    public void onDestroyView() {
        dismissLoading();
        if (this.dataCache != null && this.historyDownloadActive) {
            this.dataCache.abort();
        }
        this.historyDownloadActive = false;
        this.pendingCollection = null;
        if (this.ble != null) {
            this.ble.removeListener(this);
        }
        super.onDestroyView();
        this.binding = null;
    }

    @Override // com.ssalab.logger.ble.BleManager.Listener
    public void onMessage(String str) {
        if (!this.historyDownloadActive || this.pendingCollection == null || this.dataCache == null || str == null) {
            return;
        }
        if (str.startsWith("DOWNLOAD_BEGIN:")) {
            this.dataCache.begin(historyDataKey(this.pendingCollection));
            return;
        }
        if (str.startsWith("DOWNLOAD_DATA:")) {
            this.dataCache.appendLine(str.substring("DOWNLOAD_DATA:".length()));
            return;
        }
        if (Objects.equals(str, "DOWNLOAD_END")) {
            this.dataCache.finish();
            HistoryEntry historyEntry = this.pendingCollection;
            this.historyDownloadActive = false;
            this.pendingCollection = null;
            dismissLoading();
            openCachedDataDialog(historyEntry);
            return;
        }
        if (str.startsWith("DOWNLOAD_ERROR") || str.startsWith("ERR_") || Objects.equals(str, "DOWNLOAD_CANCELLED")) {
            this.dataCache.abort();
            this.historyDownloadActive = false;
            this.pendingCollection = null;
            dismissLoading();
            Toast.makeText(requireContext(), AppText.t("Không đọc được file: ") + str, 1).show();
        }
    }

    @Override // androidx.fragment.app.Fragment
    public void onResume() {
        super.onResume();
        if (this.ble != null) {
            this.ble.setListener(this);
        }
        load();
    }

    @Override // com.ssalab.logger.ble.BleManager.Listener
    public void onScanResults(List<ScanResult> list) {
    }

    @Override // com.ssalab.logger.ble.BleManager.Listener
    public void onStatus(String str) {
    }
}
