package com.ssalab.logger.ui.overview;

import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import androidx.fragment.app.DialogFragment;
import com.ssalab.logger.databinding.DialogSessionSavedBinding;
import com.ssalab.logger.model.RecognitionItem;
import com.ssalab.logger.ui.AppText;
import java.util.Locale;

/* JADX INFO: loaded from: classes12.dex */
public final class SessionSavedDialogFragment extends DialogFragment {
    public static final String TAG = "session_saved";
    private DialogSessionSavedBinding binding;

    public static SessionSavedDialogFragment create(RecognitionItem recognitionItem) {
        SessionSavedDialogFragment sessionSavedDialogFragment = new SessionSavedDialogFragment();
        Bundle bundle = new Bundle();
        bundle.putLong("durationMs", recognitionItem.durationMs);
        bundle.putString("endTime", recognitionItem.endTime);
        bundle.putString("endReason", recognitionItem.endReason);
        sessionSavedDialogFragment.setArguments(bundle);
        return sessionSavedDialogFragment;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateDialog$0(View view) {
        dismiss();
    }

    @Override // androidx.fragment.app.DialogFragment
    public Dialog onCreateDialog(Bundle bundle) {
        this.binding = DialogSessionSavedBinding.inflate(LayoutInflater.from(requireContext()));
        long jMax = Math.max(0L, requireArguments().getLong("durationMs")) / 1000;
        this.binding.tvSavedDuration.setText(jMax >= 3600 ? String.format(Locale.getDefault(), "%02d:%02d:%02d", Long.valueOf(jMax / 3600), Long.valueOf((jMax / 60) % 60), Long.valueOf(jMax % 60)) : String.format(Locale.getDefault(), "%02d:%02d", Long.valueOf(jMax / 60), Long.valueOf(jMax % 60)));
        this.binding.tvSavedTime.setText(requireArguments().getString("endTime", "") + ("disconnected".equals(requireArguments().getString("endReason")) ? AppText.t("\nTự động lưu khi mất kết nối") : ""));
        this.binding.btnDone.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.overview.SessionSavedDialogFragment$$ExternalSyntheticLambda0
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                SessionSavedDialogFragment.this.lambda$onCreateDialog$0(view);
            }
        });
        Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(1);
        dialog.setTitle(AppText.t("Đã lưu phiên thành công"));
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
        float f = getResources().getDisplayMetrics().density;
        int width = decorView.getWidth() > 0 ? decorView.getWidth() : getResources().getDisplayMetrics().widthPixels;
        int height = decorView.getHeight() > 0 ? decorView.getHeight() : getResources().getDisplayMetrics().heightPixels;
        int iMax = Math.max(1, Math.min(Math.round(380.0f * f), width - Math.round(40.0f * f)));
        int iMax2 = Math.max(1, height - Math.round(64.0f * f));
        window.setBackgroundDrawable(new ColorDrawable(0));
        window.setGravity(17);
        window.addFlags(2);
        window.setDimAmount(0.48f);
        this.binding.getRoot().measure(View.MeasureSpec.makeMeasureSpec(iMax, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(iMax2, Integer.MIN_VALUE));
        window.setLayout(iMax, Math.min(iMax2, this.binding.getRoot().getMeasuredHeight()));
    }
}
