package com.ssalab.logger.ui.history;

import android.app.Dialog;
import android.os.Bundle;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.*;
import android.widget.*;
import androidx.annotation.NonNull;
import androidx.fragment.app.DialogFragment;
import androidx.core.content.ContextCompat;
import com.ssalab.logger.R;
import com.ssalab.logger.databinding.DialogRecognitionDetailsBinding;
import com.ssalab.logger.data.LocalSessionStore;
import com.ssalab.logger.model.RecognitionItem;
import com.ssalab.logger.model.RecognizedAction;
import com.ssalab.logger.ui.ActivityPresentation;
import java.util.Locale;

/** App-themed report, sized to its content and restored by session ID. */
public final class RecognitionDetailsDialog extends DialogFragment {
    private DialogRecognitionDetailsBinding binding;
    public static RecognitionDetailsDialog forSession(String id) {
        RecognitionDetailsDialog dialog=new RecognitionDetailsDialog();
        Bundle args=new Bundle(); args.putString("sessionId",id); dialog.setArguments(args); return dialog;
    }
    @NonNull @Override public Dialog onCreateDialog(Bundle savedState) {
        binding=DialogRecognitionDetailsBinding.inflate(LayoutInflater.from(requireContext()));
        RecognitionItem session=null;
        String id=requireArguments().getString("sessionId", "");
        for (RecognitionItem candidate:new LocalSessionStore(requireContext()).getRecognitions())
            if (candidate.id.equals(id)) { session=candidate; break; }
        binding.btnCloseDetails.setOnClickListener(v -> dismiss());
        if (session==null) {
            binding.tvSessionStatus.setText(com.ssalab.logger.ui.AppText.t("Phiên này không còn trong lịch sử."));
            binding.tvDuration.setText("—"); binding.tvActionCount.setText("—");
            binding.tvActionsHeading.setVisibility(View.GONE);
        } else bindSession(session);
        Dialog dialog=new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setTitle(com.ssalab.logger.ui.AppText.t("Chi tiết phiên nhận diện"));
        dialog.setContentView(binding.getRoot()); dialog.setCanceledOnTouchOutside(true);
        return dialog;
    }
    private void bindSession(RecognitionItem session) {
        boolean disconnected="disconnected".equals(session.endReason);
        binding.tvSessionStatus.setText(disconnected ? com.ssalab.logger.ui.AppText.t("Tự động lưu · Thiết bị mất kết nối")
                : session.detailsCaptured ? com.ssalab.logger.ui.AppText.t("Đã lưu trên điện thoại") : com.ssalab.logger.ui.AppText.t("Bản ghi từ phiên bản trước"));
        binding.tvSessionStatus.setTextColor(color(disconnected ? R.color.orange : R.color.text_secondary));
        binding.tvDuration.setText(time(session.durationMs));
        binding.tvActionCount.setText(session.detailsCaptured ? String.valueOf(session.actions.size()) : "—");
        binding.tvStarted.setText(com.ssalab.logger.ui.AppText.t("Bắt đầu    ") + session.startTime);
        binding.tvEnded.setText(com.ssalab.logger.ui.AppText.t("Kết thúc   ") + session.endTime);
        if (!session.detailsCaptured) {
            binding.tvActionsHeading.setText(com.ssalab.logger.ui.AppText.t("Kết quả được lưu"));
            addRow(session.action, com.ssalab.logger.ui.AppText.t("Hành động cuối phiên"), "", -1);
            binding.tvDetailsNote.setText(com.ssalab.logger.ui.AppText.t("Phiên cũ chưa lưu danh sách đầy đủ. Các phiên mới sẽ có chi tiết từng hành động."));
        } else if (session.actions.isEmpty()) {
            binding.tvDetailsNote.setText(com.ssalab.logger.ui.AppText.t("Phiên đã được lưu nhưng chưa có hành động nào được xác nhận."));
        } else {
            for (RecognizedAction action:session.actions)
                addRow(action.label, RecognitionTimeFormatter.intervals(session,action),
                        action.occurrences+com.ssalab.logger.ui.AppText.t(" lần"), action.averageConfidence());
            binding.tvDetailsNote.setText(com.ssalab.logger.ui.AppText.t("Mỗi lần hiển thị thời điểm bắt đầu và kết thúc. Phiên cũ chỉ có mốc đầu → cuối từ lúc bắt đầu phiên; % là độ tin cậy trung bình."));
        }
    }
    private void addRow(String label,String subtitle,String count,float confidence) {
        ActivityPresentation.Item style=ActivityPresentation.forLabel(label);
        LinearLayout row=new LinearLayout(requireContext()); row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0,dp(12),0,dp(12));
        ImageView icon=new ImageView(requireContext()); com.ssalab.logger.ui.AnimatedActionIcon.show(icon, style.icon);

        icon.setBackgroundResource(style.background); icon.setPadding(dp(9),dp(9),dp(9),dp(9));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(icon,new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout names=new LinearLayout(requireContext()); names.setOrientation(LinearLayout.VERTICAL); names.setPadding(dp(12),0,dp(6),0);
        names.addView(text(style.title(),15,R.color.text_primary));
        TextView sub=text(subtitle,12,R.color.text_secondary); sub.setPadding(0,dp(4),0,0); names.addView(sub);
        row.addView(names,new LinearLayout.LayoutParams(0,-2,1));
        if (!count.isEmpty()) {
            TextView stats=text(count+"\n"+(confidence<0 ? "—" : String.format(Locale.getDefault(),"%.1f%%",confidence)),13,style.color);
            stats.setGravity(Gravity.END); row.addView(stats);
        }
        binding.actionRows.addView(row);
    }
    @Override public void onStart() {
        super.onStart();
        Window window=requireDialog().getWindow(); if (window==null || binding==null) return;
        View decor=requireActivity().getWindow().getDecorView();
        int availableWidth=decor.getWidth()>0 ? decor.getWidth() : getResources().getDisplayMetrics().widthPixels;
        int availableHeight=decor.getHeight()>0 ? decor.getHeight() : getResources().getDisplayMetrics().heightPixels;
        int width=Math.max(1,Math.min(dp(560),availableWidth-dp(32)));
        int maxHeight=Math.max(1,availableHeight-dp(80));
        binding.getRoot().measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(maxHeight,View.MeasureSpec.AT_MOST));
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.CENTER); window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND); window.setDimAmount(.60f);
        window.setLayout(width,Math.min(maxHeight,binding.getRoot().getMeasuredHeight()));
    }
    @Override public void onDestroyView() { binding=null; super.onDestroyView(); }
    private TextView text(String value,int size,int color) {
        TextView view=new TextView(requireContext()); view.setText(value); view.setTextSize(size); view.setTextColor(color(color)); return view;
    }
    private int color(int id) { return ContextCompat.getColor(requireContext(),id); }
    private int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    private static String time(long ms) {
        long sec=Math.max(0,ms)/1000; return sec>=3600
            ? String.format(Locale.getDefault(),"%02d:%02d:%02d",sec/3600,sec/60%60,sec%60)
            : String.format(Locale.getDefault(),"%02d:%02d",sec/60,sec%60);
    }
}
