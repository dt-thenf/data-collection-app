package com.ssalab.logger.ui.overview;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import com.ssalab.logger.databinding.DialogSessionSavedBinding;
import com.ssalab.logger.model.RecognitionItem;
import java.util.Locale;

/** A restorable, Activity-owned success window, shown after a confirmed local save. */
public final class SessionSavedDialogFragment extends DialogFragment {
    public static final String TAG = "session_saved";
    private DialogSessionSavedBinding binding;

    public static SessionSavedDialogFragment create(RecognitionItem item) {
        SessionSavedDialogFragment fragment = new SessionSavedDialogFragment();
        Bundle args = new Bundle();
        args.putLong("durationMs", item.durationMs);
        args.putString("endTime", item.endTime);
        args.putString("endReason", item.endReason);
        fragment.setArguments(args);
        return fragment;
    }

    @NonNull @Override public Dialog onCreateDialog(@Nullable Bundle savedState) {
        binding = DialogSessionSavedBinding.inflate(android.view.LayoutInflater.from(requireContext()));
        long seconds = Math.max(0, requireArguments().getLong("durationMs")) / 1000;
        String duration = seconds >= 3600
                ? String.format(Locale.getDefault(), "%02d:%02d:%02d", seconds/3600, seconds/60%60, seconds%60)
                : String.format(Locale.getDefault(), "%02d:%02d", seconds/60, seconds%60);
        binding.tvSavedDuration.setText(duration);
        binding.tvSavedTime.setText(requireArguments().getString("endTime", "")
                + ("disconnected".equals(requireArguments().getString("endReason")) ? com.ssalab.logger.ui.AppText.t("\nTự động lưu khi mất kết nối") : ""));
        binding.btnDone.setOnClickListener(v -> dismiss());
        Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setTitle(com.ssalab.logger.ui.AppText.t("Đã lưu phiên thành công"));
        dialog.setContentView(binding.getRoot());
        dialog.setCanceledOnTouchOutside(true);
        return dialog;
    }

    @Override public void onStart() {
        super.onStart();
        Window window = requireDialog().getWindow();
        if (window == null || binding == null) return;
        View screen = requireActivity().getWindow().getDecorView();
        float density = getResources().getDisplayMetrics().density;
        int availableWidth = screen.getWidth() > 0 ? screen.getWidth() : getResources().getDisplayMetrics().widthPixels;
        int availableHeight = screen.getHeight() > 0 ? screen.getHeight() : getResources().getDisplayMetrics().heightPixels;
        int width = Math.max(1, Math.min(Math.round(380*density), availableWidth-Math.round(40*density)));
        int maxHeight = Math.max(1, availableHeight-Math.round(64*density));
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.CENTER);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(.48f);
        binding.getRoot().measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(maxHeight, View.MeasureSpec.AT_MOST));
        window.setLayout(width, Math.min(maxHeight, binding.getRoot().getMeasuredHeight()));
    }

    @Override public void onDestroyView() { binding = null; super.onDestroyView(); }
}
