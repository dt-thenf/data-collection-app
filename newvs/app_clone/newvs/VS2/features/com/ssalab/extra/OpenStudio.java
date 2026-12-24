package com.ssalab.extra;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Launch button embedded in Workspace and Device fragments with unified M3 styling. */
public final class OpenStudio extends Button {
    public OpenStudio(Context c, AttributeSet attrs) {
        super(c, attrs);
        styleControl(c);
        setOnClickListener(v -> {
            UiTheme.hapticTap(v);
            openStudio(c);
        });
    }

    private void styleControl(Context c) {
        UiTheme theme = UiTheme.of(c);
        boolean chooseMode = "choose".equals(getTag());
        String label = getText() == null ? "" : getText().toString();
        boolean primaryStyle = chooseMode || label.contains("·");

        setBackgroundTintList(null);
        setStateListAnimator(null);
        setAllCaps(false);
        setGravity(Gravity.CENTER);
        setMinHeight(theme.dp(52));
        setMinimumHeight(theme.dp(52));
        setPadding(theme.dp(14), theme.dp(10), theme.dp(14), theme.dp(10));
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));

        if (primaryStyle) {
            setTextColor(theme.onPrimary);
            setBackground(theme.ripple(theme.primary, 0x33FFFFFF, Color.TRANSPARENT, 0, 16));
        } else {
            int fg = theme.dark ? theme.primary : 0xFF005A51;
            setTextColor(fg);
            setBackground(theme.ripple(theme.surfaceTinted, theme.primaryRipple, theme.surfaceTintedStroke, 1, 16));
        }
        theme.attachPressFeedback(this);
    }

    private void openStudio(Context c) {
        try {
            Class<?> state = Class.forName("com.ssalab.logger.data.AppState");
            Object app = state.getMethod("get").invoke(null);
            for (String field : new String[]{"recording", "recognizing"}) {
                Object data = state.getMethod(field).invoke(app);
                if (Boolean.TRUE.equals(data.getClass().getMethod("getValue").invoke(data))) {
                    Toast.makeText(c, "Dừng phiên đang chạy trước khi mở kịch bản", Toast.LENGTH_LONG).show();
                    return;
                }
            }
            Class<?> ble = Class.forName("com.ssalab.logger.ble.BleManager");
            Object client = ble.getMethod("get", Context.class).invoke(null, c);
            Runnable enter = () -> {
                try {
                    ble.getMethod("stopScan").invoke(client);
                    ble.getMethod("disconnect").invoke(client);
                    Intent intent = new Intent(c, Studio.class);
                    intent.putExtra("choosePlans", "choose".equals(getTag()));
                    c.startActivity(intent);
                } catch (Exception e) {
                    Toast.makeText(c, "Không chuyển được chế độ BLE", Toast.LENGTH_LONG).show();
                }
            };
            if (Boolean.TRUE.equals(ble.getMethod("isConnected").invoke(client))) {
                showSwitchConfirm(c, enter);
            } else {
                enter.run();
            }
        } catch (Exception e) {
            Toast.makeText(c, "Không đọc được trạng thái phiên thu", Toast.LENGTH_LONG).show();
        }
    }

    private void showSwitchConfirm(Context c, Runnable enter) {
        UiTheme theme = UiTheme.of(c);
        LinearLayout root = theme.column(c, null);
        root.setPadding(theme.dp(20), theme.dp(18), theme.dp(20), theme.dp(16));
        theme.text(root, "Chuyển sang Thu theo kịch bản?", 18f, theme.ink, true);
        TextView msg = theme.text(root,
                "Kết nối BLE đơn hiện tại sẽ được ngắt để bạn chọn một hoặc nhiều cảm biến cho phiên thu gộp.",
                14f, theme.muted, false);
        UiTheme.setMargin(msg, 0, theme.dp(8), 0, theme.dp(16));
        LinearLayout actions = theme.row(c, root);
        final android.app.Dialog dialog = new android.app.Dialog(c);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        dialog.setContentView(root);
        Button cancel = theme.subtleButton(actions, "Ở lại", dialog::dismiss);
        UiTheme.setMargin(cancel, 0, 0, theme.dp(8), 0);
        theme.primaryButton(actions, "Chuyển ngay", () -> {
            dialog.dismiss();
            enter.run();
        });
        dialog.show();
        theme.applyDialogWindow(dialog, false);
    }
}
