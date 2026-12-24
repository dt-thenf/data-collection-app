package com.ssalab.logger.ui.device;

import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import androidx.fragment.app.DialogFragment;
import com.ssalab.logger.MainActivity;
import com.ssalab.logger.databinding.DialogDeviceConnectedBinding;
import com.ssalab.logger.ui.AppText;

/* JADX INFO: loaded from: classes3.dex */
public final class ConnectionDialogFragment extends DialogFragment {
    public static final String TAG = "global_device_connected";
    private DialogDeviceConnectedBinding binding;

    public static ConnectionDialogFragment create(String str) {
        ConnectionDialogFragment connectionDialogFragment = new ConnectionDialogFragment();
        Bundle bundle = new Bundle();
        bundle.putString("deviceName", str);
        connectionDialogFragment.setArguments(bundle);
        return connectionDialogFragment;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateDialog$0(View view) {
        dismiss();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateDialog$1(View view) {
        dismiss();
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).openDeviceScreen();
        }
    }

    @Override // androidx.fragment.app.DialogFragment
    public Dialog onCreateDialog(Bundle bundle) {
        this.binding = DialogDeviceConnectedBinding.inflate(LayoutInflater.from(requireContext()));
        this.binding.tvConnectedDevice.setText(requireArguments().getString("deviceName", AppText.t("Thiết bị BLE")));
        Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(1);
        dialog.setTitle(AppText.t("Đã kết nối thiết bị"));
        dialog.setContentView(this.binding.getRoot());
        dialog.setCanceledOnTouchOutside(true);
        this.binding.btnContinue.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.ConnectionDialogFragment$$ExternalSyntheticLambda0
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                ConnectionDialogFragment.this.lambda$onCreateDialog$0(view);
            }
        });
        this.binding.btnViewDevice.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.ConnectionDialogFragment$$ExternalSyntheticLambda1
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                ConnectionDialogFragment.this.lambda$onCreateDialog$1(view);
            }
        });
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
