package com.ssalab.logger.ui.history;

import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import androidx.core.view.GravityCompat;
import androidx.fragment.app.DialogFragment;
import com.ssalab.logger.R;
import com.ssalab.logger.data.LocalSessionStore;
import com.ssalab.logger.databinding.DialogRecognitionDetailsBinding;
import com.ssalab.logger.model.RecognitionItem;
import com.ssalab.logger.model.RecognizedAction;
import com.ssalab.logger.ui.ActivityPresentation;
import com.ssalab.logger.ui.AnimatedActionIcon;
import com.ssalab.logger.ui.AppText;
import java.util.Locale;

/* JADX INFO: loaded from: classes9.dex */
public final class RecognitionDetailsDialog extends DialogFragment {
    private DialogRecognitionDetailsBinding binding;

    private void addRow(String str, String str2, String str3, float f) {
        ActivityPresentation.Item itemForLabel = ActivityPresentation.forLabel(str);
        LinearLayout linearLayout = new LinearLayout(requireContext());
        linearLayout.setGravity(16);
        linearLayout.setPadding(0, dp(12), 0, dp(12));
        ImageView imageView = new ImageView(requireContext());
        AnimatedActionIcon.show(imageView, itemForLabel.icon);
        imageView.setBackgroundResource(itemForLabel.background);
        imageView.setPadding(dp(9), dp(9), dp(9), dp(9));
        imageView.setImportantForAccessibility(2);
        linearLayout.addView(imageView, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout linearLayout2 = new LinearLayout(requireContext());
        linearLayout2.setOrientation(1);
        linearLayout2.setPadding(dp(12), 0, dp(6), 0);
        linearLayout2.addView(text(itemForLabel.title(), 15, R.color.text_primary));
        TextView textViewText = text(str2, 12, R.color.text_secondary);
        textViewText.setPadding(0, dp(4), 0, 0);
        linearLayout2.addView(textViewText);
        linearLayout.addView(linearLayout2, new LinearLayout.LayoutParams(0, -2, 1.0f));
        if (!str3.isEmpty()) {
            TextView textViewText2 = text(str3 + "\n" + (f < 0.0f ? "—" : String.format(Locale.getDefault(), "%.1f%%", Float.valueOf(f))), 13, itemForLabel.color);
            textViewText2.setGravity(GravityCompat.END);
            linearLayout.addView(textViewText2);
        }
        this.binding.actionRows.addView(linearLayout);
    }

    private void bindSession(RecognitionItem recognitionItem) {
        boolean zEquals = "disconnected".equals(recognitionItem.endReason);
        this.binding.tvSessionStatus.setText(zEquals ? AppText.t("Tự động lưu · Thiết bị mất kết nối") : AppText.t(recognitionItem.detailsCaptured ? "Đã lưu trên điện thoại" : "Bản ghi từ phiên bản trước"));
        this.binding.tvSessionStatus.setTextColor(color(zEquals ? R.color.orange : R.color.text_secondary));
        this.binding.tvDuration.setText(time(recognitionItem.durationMs));
        this.binding.tvActionCount.setText(recognitionItem.detailsCaptured ? String.valueOf(recognitionItem.actions.size()) : "—");
        this.binding.tvStarted.setText(AppText.t("Bắt đầu    ") + recognitionItem.startTime);
        this.binding.tvEnded.setText(AppText.t("Kết thúc   ") + recognitionItem.endTime);
        if (!recognitionItem.detailsCaptured) {
            this.binding.tvActionsHeading.setText(AppText.t("Kết quả được lưu"));
            addRow(recognitionItem.action, AppText.t("Hành động cuối phiên"), "", -1.0f);
            this.binding.tvDetailsNote.setText(AppText.t("Phiên cũ chưa lưu danh sách đầy đủ. Các phiên mới sẽ có chi tiết từng hành động."));
        } else {
            if (recognitionItem.actions.isEmpty()) {
                this.binding.tvDetailsNote.setText(AppText.t("Phiên đã được lưu nhưng chưa có hành động nào được xác nhận."));
                return;
            }
            for (RecognizedAction recognizedAction : recognitionItem.actions) {
                addRow(recognizedAction.label, RecognitionTimeFormatter.intervals(recognitionItem, recognizedAction), recognizedAction.occurrences + AppText.t(" lần"), recognizedAction.averageConfidence());
            }
            this.binding.tvDetailsNote.setText(AppText.t("Mỗi lần hiển thị thời điểm bắt đầu và kết thúc. Phiên cũ chỉ có mốc đầu → cuối từ lúc bắt đầu phiên; % là độ tin cậy trung bình."));
        }
    }

    private int color(int i) {
        return ContextCompat.getColor(requireContext(), i);
    }

    private int dp(int i) {
        return Math.round(i * getResources().getDisplayMetrics().density);
    }

    public static RecognitionDetailsDialog forSession(String str) {
        RecognitionDetailsDialog recognitionDetailsDialog = new RecognitionDetailsDialog();
        Bundle bundle = new Bundle();
        bundle.putString("sessionId", str);
        recognitionDetailsDialog.setArguments(bundle);
        return recognitionDetailsDialog;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateDialog$0(View view) {
        dismiss();
    }

    private TextView text(String str, int i, int i2) {
        TextView textView = new TextView(requireContext());
        textView.setText(str);
        textView.setTextSize(i);
        textView.setTextColor(color(i2));
        return textView;
    }

    private static String time(long j) {
        long jMax = Math.max(0L, j) / 1000;
        return jMax >= 3600 ? String.format(Locale.getDefault(), "%02d:%02d:%02d", Long.valueOf(jMax / 3600), Long.valueOf((jMax / 60) % 60), Long.valueOf(jMax % 60)) : String.format(Locale.getDefault(), "%02d:%02d", Long.valueOf(jMax / 60), Long.valueOf(jMax % 60));
    }

    @Override // androidx.fragment.app.DialogFragment
    public Dialog onCreateDialog(Bundle bundle) {
        this.binding = DialogRecognitionDetailsBinding.inflate(LayoutInflater.from(requireContext()));
        RecognitionItem recognitionItem = null;
        String string = requireArguments().getString("sessionId", "");
        for (RecognitionItem recognitionItem2 : new LocalSessionStore(requireContext()).getRecognitions()) {
            if (recognitionItem2.id.equals(string)) {
                recognitionItem = recognitionItem2;
                break;
            }
        }
        this.binding.btnCloseDetails.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.history.RecognitionDetailsDialog$$ExternalSyntheticLambda0
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                RecognitionDetailsDialog.this.lambda$onCreateDialog$0(view);
            }
        });
        if (recognitionItem == null) {
            this.binding.tvSessionStatus.setText(AppText.t("Phiên này không còn trong lịch sử."));
            this.binding.tvDuration.setText("—");
            this.binding.tvActionCount.setText("—");
            this.binding.tvActionsHeading.setVisibility(8);
        } else {
            bindSession(recognitionItem);
        }
        Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(1);
        dialog.setTitle(AppText.t("Chi tiết phiên nhận diện"));
        dialog.setContentView(this.binding.getRoot());
        dialog.setCanceledOnTouchOutside(true);
        return dialog;
    }

    @Override // androidx.fragment.app.DialogFragment, androidx.fragment.app.Fragment
    public void onDestroyView() {
        this.binding = null;
        super.onDestroyView();
    }

    @Override // androidx.fragment.app.DialogFragment, androidx.fragment.app.Fragment
    public void onStart() {
        super.onStart();
        Window window = requireDialog().getWindow();
        if (window == null || this.binding == null) {
            return;
        }
        View decorView = requireActivity().getWindow().getDecorView();
        int width = decorView.getWidth() > 0 ? decorView.getWidth() : getResources().getDisplayMetrics().widthPixels;
        int height = decorView.getHeight() > 0 ? decorView.getHeight() : getResources().getDisplayMetrics().heightPixels;
        int iMax = Math.max(1, Math.min(dp(560), width - dp(32)));
        int iMax2 = Math.max(1, height - dp(80));
        this.binding.getRoot().measure(View.MeasureSpec.makeMeasureSpec(iMax, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(iMax2, Integer.MIN_VALUE));
        window.setBackgroundDrawable(new ColorDrawable(0));
        window.setGravity(17);
        window.addFlags(2);
        window.setDimAmount(0.6f);
        window.setLayout(iMax, Math.min(iMax2, this.binding.getRoot().getMeasuredHeight()));
    }
}
