package com.ssalab.logger.ui.report;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import com.ssalab.logger.R;
import com.ssalab.logger.data.ActivityStateFilter;
import com.ssalab.logger.databinding.ItemRecognitionBinding;
import com.ssalab.logger.databinding.ViewRecognitionSummaryBinding;
import com.ssalab.logger.model.RecognitionItem;
import com.ssalab.logger.ui.ActivityPresentation;
import com.ssalab.logger.ui.AppText;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/* JADX INFO: loaded from: classes4.dex */
public class RecognitionAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private boolean active;
    private final Runnable clearAll;
    private final DeleteListener listener;
    private final OpenListener open;
    private final List<RecognitionItem> items = new ArrayList();
    private String currentAction = "—";

    public interface DeleteListener {
        void onDelete(RecognitionItem recognitionItem);
    }

    final class Holder extends RecyclerView.ViewHolder {
        final ItemRecognitionBinding b;

        Holder(ItemRecognitionBinding itemRecognitionBinding) {
            super(itemRecognitionBinding.getRoot());
            this.b = itemRecognitionBinding;
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$bind$0(RecognitionItem recognitionItem, View view) {
            RecognitionAdapter.this.open.onOpen(recognitionItem);
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$bind$1(RecognitionItem recognitionItem, View view) {
            RecognitionAdapter.this.listener.onDelete(recognitionItem);
        }

        void bind(final RecognitionItem recognitionItem) {
            this.b.tvRecognitionAction.setText(recognitionItem.detailsCaptured ? AppText.t("Phiên nhận diện · ") + recognitionItem.actions.size() + AppText.t(" hành động") : AppText.t("Phiên nhận diện cũ"));
            this.b.getRoot().setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.report.RecognitionAdapter$Holder$$ExternalSyntheticLambda0
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    RecognitionAdapter.Holder.this.lambda$bind$0(recognitionItem, view);
                }
            });
            this.b.tvRecognitionTime.setText(recognitionItem.startTime + "  →  " + recognitionItem.endTime);
            this.b.tvRecognitionDuration.setText(RecognitionAdapter.this.format(recognitionItem.durationMs) + AppText.t("disconnected".equals(recognitionItem.endReason) ? " · Tự lưu khi mất kết nối" : " · Đã lưu"));
            this.b.btnDeleteRecognition.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.report.RecognitionAdapter$Holder$$ExternalSyntheticLambda1
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    RecognitionAdapter.Holder.this.lambda$bind$1(recognitionItem, view);
                }
            });
        }
    }

    public interface OpenListener {
        void onOpen(RecognitionItem recognitionItem);
    }

    final class SummaryHolder extends RecyclerView.ViewHolder {
        final ViewRecognitionSummaryBinding b;

        SummaryHolder(ViewRecognitionSummaryBinding viewRecognitionSummaryBinding) {
            super(viewRecognitionSummaryBinding.getRoot());
            this.b = viewRecognitionSummaryBinding;
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$bind$0(View view) {
            RecognitionAdapter.this.clearAll.run();
        }

        void bind() {
            int size = RecognitionAdapter.this.items.size();
            this.b.tvReportScore.setText(RecognitionAdapter.this.active ? "●" : String.valueOf(size));
            String strT;
            if (RecognitionAdapter.this.active) {
                strT = AppText.t("Đang nhận diện");
            } else if (size == 0) {
                strT = AppText.t("Chưa có báo cáo");
            } else {
                strT = AppText.t("Đã lưu ") + size + AppText.t(" phiên");
            }
            this.b.tvReportLevel.setText(strT);
            this.b.tvReportAction.setText(AppText.t("Hoạt động: ") + RecognitionAdapter.this.currentAction);
            this.b.tvReportSamples.setVisibility(8);
            this.b.tvReportAction.setVisibility(RecognitionAdapter.this.active ? 0 : 8);
            String strT2;
            if (RecognitionAdapter.this.active) {
                strT2 = AppText.t("Tự động lưu nếu thiết bị mất kết nối.");
            } else if (size == 0) {
                strT2 = this.b.getRoot().getContext().getString(R.string.workspace_start_hint);
            } else {
                strT2 = AppText.t("Chạm một phiên bên dưới để xem các hành động.");
            }
            this.b.tvReportComment.setText(strT2);
            this.b.tvReportSuggestion.setVisibility(8);
            this.b.tvEmptyRecognition.setVisibility(size == 0 ? 0 : 8);
            this.b.btnClearRecognitionReports.setEnabled(size > 0);
            this.b.btnClearRecognitionReports.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.report.RecognitionAdapter$SummaryHolder$$ExternalSyntheticLambda0
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    RecognitionAdapter.SummaryHolder.this.lambda$bind$0(view);
                }
            });
        }
    }

    public RecognitionAdapter(DeleteListener deleteListener, Runnable runnable, OpenListener openListener) {
        this.open = openListener;
        this.listener = deleteListener;
        this.clearAll = runnable;
    }

    private static String displayAction(String str) {
        if (str == null || str.trim().isEmpty()) {
            return "—";
        }
        if (ActivityStateFilter.TRANSITION.equalsIgnoreCase(str)) {
            return AppText.t("Đang nhận diện");
        }
        if ("Jumping".equalsIgnoreCase(str)) {
            return AppText.t("Nhảy");
        }
        if ("Climbing".equalsIgnoreCase(str)) {
            return AppText.t("Leo thang");
        }
        ActivityPresentation.Item itemForLabel = ActivityPresentation.forLabel(str);
        return itemForLabel == ActivityPresentation.WAITING ? str : itemForLabel.title();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public String format(long j) {
        long jMax = Math.max(0L, j) / 1000;
        return String.format(Locale.getDefault(), "%02d:%02d", Long.valueOf(jMax / 60), Long.valueOf(jMax % 60));
    }

    @Override // androidx.recyclerview.widget.RecyclerView.Adapter
    public int getItemCount() {
        return this.items.size() + 1;
    }

    @Override // androidx.recyclerview.widget.RecyclerView.Adapter
    public int getItemViewType(int i) {
        return i == 0 ? 0 : 1;
    }

    @Override // androidx.recyclerview.widget.RecyclerView.Adapter
    public void onBindViewHolder(RecyclerView.ViewHolder viewHolder, int i) {
        if (viewHolder instanceof SummaryHolder) {
            ((SummaryHolder) viewHolder).bind();
        } else {
            ((Holder) viewHolder).bind(this.items.get(i - 1));
        }
    }

    @Override // androidx.recyclerview.widget.RecyclerView.Adapter
    public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup viewGroup, int i) {
        return i == 0 ? new SummaryHolder(ViewRecognitionSummaryBinding.inflate(LayoutInflater.from(viewGroup.getContext()), viewGroup, false)) : new Holder(ItemRecognitionBinding.inflate(LayoutInflater.from(viewGroup.getContext()), viewGroup, false));
    }

    public void submit(List<RecognitionItem> list) {
        this.items.clear();
        this.items.addAll(list);
        notifyDataSetChanged();
    }

    public void updateSummary(boolean z, String str) {
        String strDisplayAction = displayAction(str);
        if (this.active == z && this.currentAction.equals(strDisplayAction)) {
            return;
        }
        this.active = z;
        this.currentAction = strDisplayAction;
        notifyItemChanged(0);
    }
}
