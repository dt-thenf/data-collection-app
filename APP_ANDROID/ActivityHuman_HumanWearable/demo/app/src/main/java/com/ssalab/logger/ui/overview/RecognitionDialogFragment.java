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
import com.ssalab.logger.databinding.DialogRecognitionBinding;

/** A live projection of the overview session; opening/closing never sends BLE commands. */
public final class RecognitionDialogFragment extends DialogFragment {
    static final String TAG = "recognition_popup";
    private DialogRecognitionBinding binding;

    @NonNull @Override public Dialog onCreateDialog(@Nullable Bundle state) {
        binding = DialogRecognitionBinding.inflate(android.view.LayoutInflater.from(requireContext()));
        Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(binding.getRoot());
        dialog.setCanceledOnTouchOutside(true);
        binding.btnClosePopup.setOnClickListener(v -> dismiss());
        binding.btnPopupRecognition.setOnClickListener(v -> {
            if (getParentFragment() instanceof OverviewFragment)
                ((OverviewFragment)getParentFragment()).toggleRecognition();
        });
        return dialog;
    }

    @Override public void onStart() {
        super.onStart();
        Window window = requireDialog().getWindow();
        if (window == null || binding == null) return;
        float density = getResources().getDisplayMetrics().density;
        View activityWindow = requireActivity().getWindow().getDecorView();
        int availableWidth = activityWindow.getWidth() > 0 ? activityWindow.getWidth()
                : getResources().getDisplayMetrics().widthPixels;
        int availableHeight = activityWindow.getHeight() > 0 ? activityWindow.getHeight()
                : getResources().getDisplayMetrics().heightPixels;
        int width = Math.max(1, Math.min(Math.round(420 * density), availableWidth - Math.round(32 * density)));
        int maxHeight = Math.max(1, availableHeight - Math.round(72 * density));
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.CENTER);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(.42f);
        refresh();
        // The scroll container keeps all controls reachable on short windows/large fonts.
        binding.getRoot().measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(maxHeight, View.MeasureSpec.AT_MOST));
        window.setLayout(width, Math.min(maxHeight, binding.getRoot().getMeasuredHeight()));
    }

    void refresh() {
        if (binding != null && getParentFragment() instanceof OverviewFragment)
            ((OverviewFragment)getParentFragment()).bindRecognitionPopup(binding);
    }

    @Override public void onResume() { super.onResume(); refresh(); }

    @Override public void onPause() {
        if (binding != null) binding.getRoot().setKeepScreenOn(false);
        super.onPause();
    }

    @Override public void onDestroyView() {
        if (binding != null) binding.getRoot().setKeepScreenOn(false);
        binding = null;
        super.onDestroyView();
    }
}
