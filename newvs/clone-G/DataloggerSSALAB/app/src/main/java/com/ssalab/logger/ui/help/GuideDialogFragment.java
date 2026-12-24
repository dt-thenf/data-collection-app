package com.ssalab.logger.ui.help;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.os.Bundle;
import androidx.fragment.app.DialogFragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.ssalab.logger.ui.AppText;

/* JADX INFO: loaded from: classes11.dex */
public final class GuideDialogFragment extends DialogFragment {
    static GuideDialogFragment index() {
        GuideDialogFragment guideDialogFragment = new GuideDialogFragment();
        Bundle bundle = new Bundle();
        bundle.putBoolean("index", true);
        guideDialogFragment.setArguments(bundle);
        return guideDialogFragment;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateDialog$0(DialogInterface dialogInterface, int i) {
        Context contextRequireContext = requireContext();
        dismiss();
        switch (i) {
            case 0:
                UserGuide.overview(contextRequireContext);
                break;
            case 1:
                UserGuide.actions(contextRequireContext);
                break;
            case 2:
                UserGuide.charts(contextRequireContext);
                break;
            case 3:
                UserGuide.collection(contextRequireContext);
                break;
            case 4:
                UserGuide.settings(contextRequireContext);
                break;
            default:
                UserGuide.history(contextRequireContext);
                break;
        }
    }

    static GuideDialogFragment text(String str, String str2) {
        GuideDialogFragment guideDialogFragment = new GuideDialogFragment();
        Bundle bundle = new Bundle();
        bundle.putString("title", str);
        bundle.putString("message", str2);
        guideDialogFragment.setArguments(bundle);
        return guideDialogFragment;
    }

    @Override // androidx.fragment.app.DialogFragment
    public Dialog onCreateDialog(Bundle bundle) {
        MaterialAlertDialogBuilder materialAlertDialogBuilder = new MaterialAlertDialogBuilder(requireContext());
        if (requireArguments().getBoolean("index")) {
            materialAlertDialogBuilder.setTitle((CharSequence) AppText.t("Hướng dẫn & hỗ trợ")).setItems((CharSequence[]) new String[]{AppText.t("Bắt đầu nhận diện"), AppText.t("11 hành động hỗ trợ"), AppText.t("Cách đọc biểu đồ"), AppText.t("Thu dữ liệu"), AppText.t("Kết nối và file TXT"), AppText.t("Dữ liệu và lịch sử")}, new DialogInterface.OnClickListener() { // from class: com.ssalab.logger.ui.help.GuideDialogFragment$$ExternalSyntheticLambda0
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i) {
                    GuideDialogFragment.this.lambda$onCreateDialog$0(dialogInterface, i);
                }
            }).setNegativeButton((CharSequence) AppText.t("Đóng"), (DialogInterface.OnClickListener) null);
        } else {
            materialAlertDialogBuilder.setTitle((CharSequence) requireArguments().getString("title")).setMessage((CharSequence) requireArguments().getString("message")).setPositiveButton((CharSequence) AppText.t("Đã hiểu"), (DialogInterface.OnClickListener) null);
        }
        return materialAlertDialogBuilder.create();
    }
}
