package com.ssalab.logger.ui.history;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.ssalab.logger.R;
import com.ssalab.logger.data.CollectionActions;
import com.ssalab.logger.data.CollectionDataCache;
import com.ssalab.logger.data.MergedFiles;
import com.ssalab.logger.databinding.ItemHistoryBinding;
import com.ssalab.logger.model.HistoryEntry;
import com.ssalab.logger.ui.ActivityPresentation;
import com.ssalab.logger.ui.AnimatedActionIcon;
import com.ssalab.logger.ui.AppText;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/* JADX INFO: loaded from: classes9.dex */
public class HistoryAdapter extends RecyclerView.Adapter<HistoryAdapter.Holder> {
    private final ClickListener clickListener;
    private CollectionDataCache dataCache;
    private final DeleteListener deleteListener;
    private SelectionListener selectionListener;
    private final List<HistoryEntry> items = new ArrayList();
    private final Set<String> selectedIds = new HashSet();
    private boolean isSelectionMode = false;

    public interface ClickListener {
        void onClick(HistoryEntry historyEntry);
    }

    public interface DeleteListener {
        void onDelete(HistoryEntry historyEntry);
    }

    final class Holder extends RecyclerView.ViewHolder {
        final ItemHistoryBinding b;

        Holder(ItemHistoryBinding itemHistoryBinding) {
            super(itemHistoryBinding.getRoot());
            this.b = itemHistoryBinding;
        }

        private void applyActionStyle(String str) {
            ActivityPresentation.Item itemForLabel = ActivityPresentation.forLabel(str);
            AnimatedActionIcon.show(this.b.ivHistoryAction, itemForLabel.icon);
            this.b.historyIconContainer.setBackgroundResource(itemForLabel.background);
            this.b.tvHistoryLabel.setTextColor(ContextCompat.getColor(this.b.getRoot().getContext(), itemForLabel.color));
        }

        private String formatDuration(long j) {
            long jMax = Math.max(0L, j) / 1000;
            long j2 = jMax / 3600;
            long j3 = (jMax % 3600) / 60;
            long j4 = jMax % 60;
            return j2 > 0 ? String.format(Locale.getDefault(), "%02d:%02d:%02d", Long.valueOf(j2), Long.valueOf(j3), Long.valueOf(j4)) : String.format(Locale.getDefault(), "%02d:%02d", Long.valueOf(j3), Long.valueOf(j4));
        }

        private String formatFileSize(long j) {
            if (j <= 0) {
                return "";
            }
            if (j < 1024) {
                return j + " B";
            }
            return j < 1048576 ? String.format(Locale.getDefault(), "%.1f KB", Float.valueOf(j / 1024.0f)) : String.format(Locale.getDefault(), "%.2f MB", Float.valueOf(j / 1048576.0f));
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$bind$0(HistoryEntry historyEntry, CompoundButton compoundButton, boolean z) {
            if (z) {
                HistoryAdapter.this.selectedIds.add(historyEntry.id);
            } else {
                HistoryAdapter.this.selectedIds.remove(historyEntry.id);
            }
            if (HistoryAdapter.this.selectionListener != null) {
                HistoryAdapter.this.selectionListener.onSelectionChanged(HistoryAdapter.this.selectedIds.size());
            }
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$bind$1(HistoryEntry historyEntry, View view) {
            if (!HistoryAdapter.this.isSelectionMode) {
                HistoryAdapter.this.clickListener.onClick(historyEntry);
                return;
            }
            boolean z = !HistoryAdapter.this.selectedIds.contains(historyEntry.id);
            if (z) {
                HistoryAdapter.this.selectedIds.add(historyEntry.id);
            } else {
                HistoryAdapter.this.selectedIds.remove(historyEntry.id);
            }
            this.b.chkSelectHistory.setChecked(z);
            if (HistoryAdapter.this.selectionListener != null) {
                HistoryAdapter.this.selectionListener.onSelectionChanged(HistoryAdapter.this.selectedIds.size());
            }
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ boolean lambda$bind$2(HistoryEntry historyEntry, View view) {
            if (HistoryAdapter.this.isSelectionMode) {
                return false;
            }
            HistoryAdapter.this.setSelectionMode(true);
            HistoryAdapter.this.selectedIds.add(historyEntry.id);
            HistoryAdapter.this.notifyDataSetChanged();
            if (HistoryAdapter.this.selectionListener != null) {
                HistoryAdapter.this.selectionListener.onSelectionChanged(HistoryAdapter.this.selectedIds.size());
            }
            return true;
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$bind$3(HistoryEntry historyEntry, View view) {
            HistoryAdapter.this.deleteListener.onDelete(historyEntry);
        }

        void bind(final HistoryEntry historyEntry) {
            boolean zEquals = HistoryEntry.TYPE_RECOGNITION.equals(historyEntry.type);
            this.b.tvHistoryTime.setText(historyEntry.endTime);
            if (HistoryAdapter.this.isSelectionMode) {
                this.b.chkSelectHistory.setVisibility(0);
                this.b.chkSelectHistory.setOnCheckedChangeListener(null);
                this.b.chkSelectHistory.setChecked(HistoryAdapter.this.selectedIds.contains(historyEntry.id));
                this.b.chkSelectHistory.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.ssalab.logger.ui.history.HistoryAdapter$Holder$$ExternalSyntheticLambda0
                    @Override // android.widget.CompoundButton.OnCheckedChangeListener
                    public final void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                        HistoryAdapter.Holder.this.lambda$bind$0(historyEntry, compoundButton, z);
                    }
                });
                this.b.btnDeleteSession.setVisibility(8);
            } else {
                this.b.chkSelectHistory.setVisibility(8);
                this.b.btnDeleteSession.setVisibility(0);
            }
            if (zEquals) {
                this.b.tvHistoryLabel.setText(AppText.t("Phiên nhận diện"));
                this.b.tvHistoryType.setText(historyEntry.detailsCaptured ? historyEntry.actions.size() + AppText.t(" hành động · Chạm xem chi tiết") : AppText.t("Phiên cũ · Kết quả cuối"));
                this.b.tvHistoryFile.setVisibility(8);
                this.b.tvHistorySamples.setText(AppText.t("Thời lượng: ") + formatDuration(historyEntry.durationMs));
                this.b.tvHistoryConfidence.setText((historyEntry.confidence < 0.0f || historyEntry.confidence > 100.0f) ? "—" : String.format(Locale.getDefault(), "%.1f%%", Float.valueOf(historyEntry.confidence)));
                this.b.tvHistoryConfidence.setVisibility(8);
            } else {
                boolean z = MergedFiles.isMerged(historyEntry.fileName) || "Merged".equals(historyEntry.title);
                TextView textView = this.b.tvHistoryLabel;
                Context context = this.b.getRoot().getContext();
                textView.setText(z ? context.getString(R.string.history_merged_title) : CollectionActions.title(context, historyEntry.title));
                this.b.tvHistoryType.setText(z ? this.b.getRoot().getContext().getString(R.string.history_merged_hint) : AppText.t("Dữ liệu cảm biến"));
                this.b.tvHistoryFile.setVisibility(0);
                long jFileSize = HistoryAdapter.this.dataCache != null ? HistoryAdapter.this.dataCache.fileSize((historyEntry.localDataKey == null || historyEntry.localDataKey.isEmpty()) ? historyEntry.fileName : historyEntry.localDataKey) : 0L;
                if (jFileSize <= 0 && historyEntry.samples > 0) {
                    jFileSize = historyEntry.samples * 56;
                }
                String fileSize = formatFileSize(jFileSize);
                this.b.tvHistoryFile.setText("File: " + historyEntry.fileName + (fileSize.isEmpty() ? "" : "  •  Dung lượng: " + fileSize));
                this.b.tvHistorySamples.setText(historyEntry.samples + AppText.t(" mẫu  •  ") + historyEntry.targetHz + AppText.t(" Hz cài đặt  •  ") + String.format(Locale.getDefault(), AppText.t("%.2f Hz thực tế"), Float.valueOf(historyEntry.actualHz)));
                this.b.tvHistoryConfidence.setVisibility(8);
            }
            applyActionStyle(zEquals ? "" : historyEntry.title);
            this.b.getRoot().setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.history.HistoryAdapter$Holder$$ExternalSyntheticLambda1
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    HistoryAdapter.Holder.this.lambda$bind$1(historyEntry, view);
                }
            });
            this.b.getRoot().setOnLongClickListener(new View.OnLongClickListener() { // from class: com.ssalab.logger.ui.history.HistoryAdapter$Holder$$ExternalSyntheticLambda2
                @Override // android.view.View.OnLongClickListener
                public final boolean onLongClick(View view) {
                    return HistoryAdapter.Holder.this.lambda$bind$2(historyEntry, view);
                }
            });
            this.b.btnDeleteSession.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.history.HistoryAdapter$Holder$$ExternalSyntheticLambda3
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    HistoryAdapter.Holder.this.lambda$bind$3(historyEntry, view);
                }
            });
        }
    }

    public interface SelectionListener {
        void onSelectionChanged(int i);
    }

    public HistoryAdapter(ClickListener clickListener, DeleteListener deleteListener) {
        this.clickListener = clickListener;
        this.deleteListener = deleteListener;
    }

    public void clearSelection() {
        this.selectedIds.clear();
        notifyDataSetChanged();
        if (this.selectionListener != null) {
            this.selectionListener.onSelectionChanged(0);
        }
    }

    @Override // androidx.recyclerview.widget.RecyclerView.Adapter
    public int getItemCount() {
        return this.items.size();
    }

    public int getSelectedCount() {
        return this.selectedIds.size();
    }

    public List<HistoryEntry> getSelectedItems() {
        ArrayList arrayList = new ArrayList();
        for (HistoryEntry historyEntry : this.items) {
            if (historyEntry != null && this.selectedIds.contains(historyEntry.id)) {
                arrayList.add(historyEntry);
            }
        }
        return arrayList;
    }

    public boolean isSelectionMode() {
        return this.isSelectionMode;
    }

    @Override // androidx.recyclerview.widget.RecyclerView.Adapter
    public void onBindViewHolder(Holder holder, int i) {
        holder.bind(this.items.get(i));
    }

    @Override // androidx.recyclerview.widget.RecyclerView.Adapter
    public Holder onCreateViewHolder(ViewGroup viewGroup, int i) {
        if (this.dataCache == null) {
            this.dataCache = new CollectionDataCache(viewGroup.getContext());
        }
        return new Holder(ItemHistoryBinding.inflate(LayoutInflater.from(viewGroup.getContext()), viewGroup, false));
    }

    public void selectAll() {
        this.selectedIds.clear();
        for (HistoryEntry historyEntry : this.items) {
            if (historyEntry != null && historyEntry.id != null) {
                this.selectedIds.add(historyEntry.id);
            }
        }
        notifyDataSetChanged();
        if (this.selectionListener != null) {
            this.selectionListener.onSelectionChanged(this.selectedIds.size());
        }
    }

    public void setSelectionListener(SelectionListener selectionListener) {
        this.selectionListener = selectionListener;
    }

    public void setSelectionMode(boolean z) {
        if (this.isSelectionMode != z) {
            this.isSelectionMode = z;
            if (!z) {
                this.selectedIds.clear();
            }
            notifyDataSetChanged();
            if (this.selectionListener != null) {
                this.selectionListener.onSelectionChanged(this.selectedIds.size());
            }
        }
    }

    public void submit(List<HistoryEntry> list) {
        this.items.clear();
        if (list != null) {
            this.items.addAll(list);
        }
        notifyDataSetChanged();
    }
}
