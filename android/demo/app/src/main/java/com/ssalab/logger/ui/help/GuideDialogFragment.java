package com.ssalab.logger.ui.help;

import android.app.Dialog;
import android.os.Bundle;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** Help windows are restored and dismissed by FragmentManager with the Activity lifecycle. */
public final class GuideDialogFragment extends DialogFragment {
    static GuideDialogFragment index() {
        GuideDialogFragment dialog = new GuideDialogFragment();
        Bundle args = new Bundle(); args.putBoolean("index", true); dialog.setArguments(args);
        return dialog;
    }
    static GuideDialogFragment text(String title, String message) {
        GuideDialogFragment dialog = new GuideDialogFragment();
        Bundle args = new Bundle(); args.putString("title", title); args.putString("message", message); dialog.setArguments(args);
        return dialog;
    }
    @NonNull @Override public Dialog onCreateDialog(@Nullable Bundle state) {
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext());
        if (requireArguments().getBoolean("index")) {
            String[] topics = {com.ssalab.logger.ui.AppText.t("Bắt đầu nhận diện"), com.ssalab.logger.ui.AppText.t("11 hành động hỗ trợ"), com.ssalab.logger.ui.AppText.t("Cách đọc biểu đồ"), com.ssalab.logger.ui.AppText.t("Thu dữ liệu"), com.ssalab.logger.ui.AppText.t("Kết nối và file TXT"), com.ssalab.logger.ui.AppText.t("Dữ liệu và lịch sử")};
            builder.setTitle(com.ssalab.logger.ui.AppText.t("Hướng dẫn & hỗ trợ")).setItems(topics, (dialog, which) -> {
                android.content.Context context = requireContext();
                dismiss();
                switch (which) {
                    case 0: UserGuide.overview(context); break;
                    case 1: UserGuide.actions(context); break;
                    case 2: UserGuide.charts(context); break;
                    case 3: UserGuide.collection(context); break;
                    case 4: UserGuide.settings(context); break;
                    default: UserGuide.history(context); break;
                }
            }).setNegativeButton(com.ssalab.logger.ui.AppText.t("Đóng"), null);
        } else {
            builder.setTitle(requireArguments().getString("title"))
                    .setMessage(requireArguments().getString("message"))
                    .setPositiveButton(com.ssalab.logger.ui.AppText.t("Đã hiểu"), null);
        }
        return builder.create();
    }
}
