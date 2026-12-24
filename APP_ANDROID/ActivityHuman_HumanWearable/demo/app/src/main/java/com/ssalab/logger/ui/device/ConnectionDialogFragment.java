package com.ssalab.logger.ui.device;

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
import com.ssalab.logger.MainActivity;
import com.ssalab.logger.databinding.DialogDeviceConnectedBinding;

/** Hosted by the Activity's FragmentManager, above every tab and child recognition popup. */
public final class ConnectionDialogFragment extends DialogFragment {
    public static final String TAG = "global_device_connected";
    private DialogDeviceConnectedBinding binding;

    public static ConnectionDialogFragment create(String deviceName) {
        ConnectionDialogFragment fragment = new ConnectionDialogFragment();
        Bundle args = new Bundle(); args.putString("deviceName", deviceName); fragment.setArguments(args);
        return fragment;
    }

    @NonNull @Override public Dialog onCreateDialog(@Nullable Bundle savedState) {
        binding = DialogDeviceConnectedBinding.inflate(android.view.LayoutInflater.from(requireContext()));
        binding.tvConnectedDevice.setText(requireArguments().getString("deviceName", com.ssalab.logger.ui.AppText.t("Thiết bị BLE")));
        Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setTitle(com.ssalab.logger.ui.AppText.t("Đã kết nối thiết bị"));
        dialog.setContentView(binding.getRoot());
        dialog.setCanceledOnTouchOutside(true);
        binding.btnContinue.setOnClickListener(v -> dismiss());
        binding.btnViewDevice.setOnClickListener(v -> {
            dismiss();
            if (getActivity() instanceof MainActivity) ((MainActivity) getActivity()).openDeviceScreen();
        });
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
