package com.ssalab.logger.ui.history;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.ssalab.logger.R;
import com.ssalab.logger.databinding.ItemHistoryBinding;
import com.ssalab.logger.model.HistoryEntry;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class HistoryAdapter extends RecyclerView.Adapter<HistoryAdapter.Holder> {
    public interface ClickListener {
        void onClick(HistoryEntry item);
    }

    public interface DeleteListener {
        void onDelete(HistoryEntry item);
    }

    private final List<HistoryEntry> items =
            new ArrayList<>();

    private final ClickListener clickListener;
    private final DeleteListener deleteListener;

    public HistoryAdapter(
            ClickListener clickListener,
            DeleteListener deleteListener
    ) {
        this.clickListener = clickListener;
        this.deleteListener = deleteListener;
    }

    public void submit(List<HistoryEntry> data) {
        items.clear();
        if (data != null) items.addAll(data);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemHistoryBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        holder.bind(items.get(position));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    final class Holder extends RecyclerView.ViewHolder {
        final ItemHistoryBinding b;

        Holder(ItemHistoryBinding binding) {
            super(binding.getRoot());
            b = binding;
        }

        void bind(HistoryEntry item) {
            boolean recognition = HistoryEntry.TYPE_RECOGNITION.equals(item.type);

            b.tvHistoryTime.setText(item.endTime);

            if (recognition) {
                String[] names = actionNames(item.title);
                b.tvHistoryLabel.setText(com.ssalab.logger.ui.AppText.t("Phiên nhận diện"));
                b.tvHistoryType.setText(item.detailsCaptured ? item.actions.size() + com.ssalab.logger.ui.AppText.t(" hành động · Chạm xem chi tiết") : com.ssalab.logger.ui.AppText.t("Phiên cũ · Kết quả cuối"));
                b.tvHistoryFile.setVisibility(android.view.View.GONE);
                b.tvHistorySamples.setText(com.ssalab.logger.ui.AppText.t("Thời lượng: ") + formatDuration(item.durationMs));
                b.tvHistoryConfidence.setText(item.confidence >= 0f && item.confidence <= 100f
                        ? String.format(Locale.getDefault(), "%.1f%%", item.confidence) : "—");
                b.tvHistoryConfidence.setVisibility(android.view.View.GONE);
            } else {
                boolean mergedFile=(com.ssalab.logger.data.MergedFiles.isMerged(item.fileName) || "Merged".equals(item.title));
                b.tvHistoryLabel.setText(mergedFile ? b.getRoot().getContext().getString(com.ssalab.logger.R.string.history_merged_title) : com.ssalab.logger.data.CollectionActions.title(b.getRoot().getContext(), item.title));
                b.tvHistoryType.setText(mergedFile ? b.getRoot().getContext().getString(com.ssalab.logger.R.string.history_merged_hint) : com.ssalab.logger.ui.AppText.t("Dữ liệu cảm biến"));
                b.tvHistoryFile.setVisibility(android.view.View.VISIBLE);
                b.tvHistoryFile.setText("File: " + item.fileName);
                b.tvHistorySamples.setText(
                        item.samples + com.ssalab.logger.ui.AppText.t(" mẫu  •  ") + item.targetHz + com.ssalab.logger.ui.AppText.t(" Hz cài đặt  •  ")
                                + String.format(Locale.getDefault(), com.ssalab.logger.ui.AppText.t("%.2f Hz thực tế"), item.actualHz));
                b.tvHistoryConfidence.setVisibility(android.view.View.GONE);
            }
            applyActionStyle(recognition ? "" : item.title);

            b.getRoot().setOnClickListener(
                    v -> clickListener.onClick(item)
            );

            b.btnDeleteSession.setOnClickListener(
                    v -> deleteListener.onDelete(item)
            );
        }


        private String[] actionNames(String raw) {
            com.ssalab.logger.ui.ActivityPresentation.Item item =
                    com.ssalab.logger.ui.ActivityPresentation.forLabel(raw);
            return item == com.ssalab.logger.ui.ActivityPresentation.WAITING
                    ? new String[]{com.ssalab.logger.ui.AppText.t("Chưa xác định"), com.ssalab.logger.ui.AppText.t("Chưa có kết quả")} : new String[]{item.title(), item.label};
        }

        private void applyActionStyle(String raw) {
            com.ssalab.logger.ui.ActivityPresentation.Item item =
                    com.ssalab.logger.ui.ActivityPresentation.forLabel(raw);
            com.ssalab.logger.ui.AnimatedActionIcon.show(b.ivHistoryAction, item.icon);
            b.historyIconContainer.setBackgroundResource(item.background);
            b.tvHistoryLabel.setTextColor(androidx.core.content.ContextCompat.getColor(b.getRoot().getContext(), item.color));
        }
        private String formatDuration(long ms) {
            long totalSeconds = Math.max(0L, ms) / 1000L;
            long hours = totalSeconds / 3600L;
            long minutes = (totalSeconds % 3600L) / 60L;
            long seconds = totalSeconds % 60L;
            if (hours > 0) {
                return String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds);
            }
            return String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds);
        }
    }
}
