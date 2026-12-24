package com.ssalab.logger.ui.report;

import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.ssalab.logger.databinding.ItemRecognitionBinding;
import com.ssalab.logger.databinding.ViewRecognitionSummaryBinding;
import com.ssalab.logger.model.RecognitionItem;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The summary and sessions share one RecyclerView, so every row remains reachable. */
public class RecognitionAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    public interface DeleteListener { void onDelete(RecognitionItem item); }
    private final List<RecognitionItem> items = new ArrayList<>();
    private final DeleteListener listener;
    private final Runnable clearAll;
    public interface OpenListener { void onOpen(RecognitionItem item); }
    private final OpenListener open;
    private boolean active;
    private String currentAction = "—";

    public RecognitionAdapter(DeleteListener listener, Runnable clearAll, OpenListener open) {
        this.open = open;
        this.listener = listener;
        this.clearAll = clearAll;
    }

    public void updateSummary(boolean active, String action) {
        String next = displayAction(action);
        if (this.active == active && currentAction.equals(next)) return;
        this.active = active;
        currentAction = next;
        notifyItemChanged(0);
    }

    public void submit(List<RecognitionItem> data) {
        items.clear();
        items.addAll(data);
        notifyDataSetChanged();
    }

    @NonNull @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if (viewType == 0) return new SummaryHolder(ViewRecognitionSummaryBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
        return new Holder(ItemRecognitionBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (holder instanceof SummaryHolder) ((SummaryHolder) holder).bind();
        else ((Holder) holder).bind(items.get(position - 1));
    }
    @Override public int getItemViewType(int position) { return position == 0 ? 0 : 1; }
    @Override public int getItemCount() { return items.size() + 1; }

    final class SummaryHolder extends RecyclerView.ViewHolder {
        final ViewRecognitionSummaryBinding b;
        SummaryHolder(ViewRecognitionSummaryBinding binding) { super(binding.getRoot()); b = binding; }
        void bind() {
            int count = items.size();
            b.tvReportScore.setText(active ? "●" : String.valueOf(count));
            b.tvReportLevel.setText(active ? com.ssalab.logger.ui.AppText.t("Đang nhận diện") : count == 0 ? com.ssalab.logger.ui.AppText.t("Chưa có báo cáo") : com.ssalab.logger.ui.AppText.t("Đã lưu ") + count + com.ssalab.logger.ui.AppText.t(" phiên"));
            b.tvReportAction.setText(com.ssalab.logger.ui.AppText.t("Hoạt động: ") + currentAction);
            b.tvReportSamples.setVisibility(View.GONE);
            b.tvReportAction.setVisibility(active ? View.VISIBLE : View.GONE);
            b.tvReportComment.setText(active ? com.ssalab.logger.ui.AppText.t("Tự động lưu nếu thiết bị mất kết nối.")
                    : count == 0 ? com.ssalab.logger.ui.AppText.t("Bắt đầu nhận diện ở Tổng quan để tạo phiên đầu tiên.")
                    : com.ssalab.logger.ui.AppText.t("Chạm một phiên bên dưới để xem các hành động."));
            b.tvReportSuggestion.setVisibility(View.GONE);
            b.tvEmptyRecognition.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
            b.btnClearRecognitionReports.setEnabled(count > 0);
            b.btnClearRecognitionReports.setOnClickListener(v -> clearAll.run());
        }
    }

    final class Holder extends RecyclerView.ViewHolder {
        final ItemRecognitionBinding b;
        Holder(ItemRecognitionBinding binding) { super(binding.getRoot()); b = binding; }

        void bind(RecognitionItem item) {
            b.tvRecognitionAction.setText(item.detailsCaptured ? com.ssalab.logger.ui.AppText.t("Phiên nhận diện · ") + item.actions.size() + com.ssalab.logger.ui.AppText.t(" hành động") : com.ssalab.logger.ui.AppText.t("Phiên nhận diện cũ"));
            b.getRoot().setOnClickListener(v -> open.onOpen(item));
            b.tvRecognitionTime.setText(item.startTime + "  →  " + item.endTime);
            b.tvRecognitionDuration.setText(format(item.durationMs) + ("disconnected".equals(item.endReason) ? com.ssalab.logger.ui.AppText.t(" · Tự lưu khi mất kết nối") : com.ssalab.logger.ui.AppText.t(" · Đã lưu")));
            b.btnDeleteRecognition.setOnClickListener(v -> listener.onDelete(item));
        }
    }

    private static String displayAction(String action) {
        if (action == null || action.trim().isEmpty()) return "—";
        if ("Transition".equalsIgnoreCase(action)) return com.ssalab.logger.ui.AppText.t("Đang nhận diện");
        if ("Jumping".equalsIgnoreCase(action)) return com.ssalab.logger.ui.AppText.t("Nhảy");
        if ("Climbing".equalsIgnoreCase(action)) return com.ssalab.logger.ui.AppText.t("Leo thang");
        com.ssalab.logger.ui.ActivityPresentation.Item item = com.ssalab.logger.ui.ActivityPresentation.forLabel(action);
        return item == com.ssalab.logger.ui.ActivityPresentation.WAITING ? action : item.title();
    }

    private String format(long ms) {
        long sec = Math.max(0, ms) / 1000;
        return String.format(Locale.getDefault(), "%02d:%02d", sec / 60, sec % 60);
    }
}
