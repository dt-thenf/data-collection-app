package com.ssalab.logger.ui.overview;

import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import androidx.fragment.app.DialogFragment;
import com.ssalab.logger.databinding.DialogRecognitionBinding;

/* JADX INFO: loaded from: classes12.dex */
public final class RecognitionDialogFragment extends DialogFragment {
    static final String TAG = "recognition_popup";
    private DialogRecognitionBinding binding;

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateDialog$0(View view) {
        dismiss();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateDialog$1(View view) {
        if (getParentFragment() instanceof OverviewFragment) {
            ((OverviewFragment) getParentFragment()).toggleRecognition();
        }
    }

    @Override // androidx.fragment.app.DialogFragment
    public Dialog onCreateDialog(Bundle bundle) {
        this.binding = DialogRecognitionBinding.inflate(LayoutInflater.from(requireContext()));
        Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(1);
        dialog.setContentView(this.binding.getRoot());
        dialog.setCanceledOnTouchOutside(true);
        this.binding.btnClosePopup.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.overview.RecognitionDialogFragment$$ExternalSyntheticLambda0
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                RecognitionDialogFragment.this.lambda$onCreateDialog$0(view);
            }
        });
        this.binding.btnPopupRecognition.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.overview.RecognitionDialogFragment$$ExternalSyntheticLambda1
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                RecognitionDialogFragment.this.lambda$onCreateDialog$1(view);
            }
        });
        return dialog;
    }

    @Override // androidx.fragment.app.DialogFragment, androidx.fragment.app.Fragment
    public void onDestroyView() {
        if (this.binding != null) {
            this.binding.getRoot().setKeepScreenOn(false);
        }
        this.binding = null;
        super.onDestroyView();
    }

    @Override // androidx.fragment.app.Fragment
    public void onPause() {
        if (this.binding != null) {
            this.binding.getRoot().setKeepScreenOn(false);
        }
        super.onPause();
    }

    @Override // androidx.fragment.app.Fragment
    public void onResume() {
        super.onResume();
        refresh();
    }

    @Override // androidx.fragment.app.DialogFragment, androidx.fragment.app.Fragment
    public void onStart() {
        super.onStart();
        Window window = requireDialog().getWindow();
        if (window == null || this.binding == null) {
            return;
        }
        float f = getResources().getDisplayMetrics().density;
        View decorView = requireActivity().getWindow().getDecorView();
        int width = decorView.getWidth() > 0 ? decorView.getWidth() : getResources().getDisplayMetrics().widthPixels;
        int height = decorView.getHeight() > 0 ? decorView.getHeight() : getResources().getDisplayMetrics().heightPixels;
        int iMax = Math.max(1, Math.min(Math.round(420.0f * f), width - Math.round(32.0f * f)));
        int iMax2 = Math.max(1, height - Math.round(72.0f * f));
        window.setBackgroundDrawable(new ColorDrawable(0));
        window.setGravity(17);
        window.addFlags(2);
        window.setDimAmount(0.42f);
        refresh();
        this.binding.getRoot().measure(View.MeasureSpec.makeMeasureSpec(iMax, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(iMax2, Integer.MIN_VALUE));
        window.setLayout(iMax, Math.min(iMax2, this.binding.getRoot().getMeasuredHeight()));
    }

    void refresh() {
        if (this.binding == null || !(getParentFragment() instanceof OverviewFragment)) {
            return;
        }
        ((OverviewFragment) getParentFragment()).bindRecognitionPopup(this.binding);
    }
}
