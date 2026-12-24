package com.ssalab.extra;

import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Semantic Material 3 light/dark design tokens and shared UI primitives. */
final class UiTheme {
    final boolean dark;
    final boolean animationsEnabled;
    final float density;

    final int bg;
    final int surface;
    final int surfaceSubtle;
    final int surfaceTinted;
    final int surfaceTintedStroke;
    final int primary;
    final int onPrimary;
    final int primaryRipple;
    final int ink;
    final int muted;
    final int divider;
    final int stroke;
    final int amber;
    final int amberBg;
    final int amberStroke;
    final int danger;
    final int dangerBg;
    final int dangerStroke;
    final int success;
    final int successBg;
    final int doneBg;

    private UiTheme(Context context) {
        int nightMask = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        this.dark = nightMask == Configuration.UI_MODE_NIGHT_YES;
        this.density = context.getResources().getDisplayMetrics().density;
        float scale = 1f;
        try {
            scale = Settings.Global.getFloat(context.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        } catch (RuntimeException ignored) {
            scale = 1f;
        }
        this.animationsEnabled = scale > 0f;

        if (dark) {
            bg = 0xFF0E1419;
            surface = 0xFF162029;
            surfaceSubtle = 0xFF1E2B36;
            surfaceTinted = 0xFF133632;
            surfaceTintedStroke = 0xFF215B54;
            primary = 0xFF3CC2B2;
            onPrimary = 0xFF052420;
            primaryRipple = 0x33FFFFFF;
            ink = 0xFFEDF3F8;
            muted = 0xFFA2B5C4;
            divider = 0xFF283745;
            stroke = 0xFF2D3E4E;
            amber = 0xFFFFCA6C;
            amberBg = 0xFF33250B;
            amberStroke = 0xFF634715;
            danger = 0xFFFF8F9C;
            dangerBg = 0xFF3B161D;
            dangerStroke = 0xFF6D2936;
            success = 0xFF6BE0A5;
            successBg = 0xFF123325;
            doneBg = 0xFF1B2630;
        } else {
            bg = 0xFFF3F7FB;
            surface = 0xFFFFFFFF;
            surfaceSubtle = 0xFFEEF3F7;
            surfaceTinted = 0xFFE0F2EE;
            surfaceTintedStroke = 0xFFB6DBD2;
            primary = 0xFF006B61;
            onPrimary = 0xFFFFFFFF;
            primaryRipple = 0x26006B61;
            ink = 0xFF182C3D;
            muted = 0xFF485F72;
            divider = 0xFFD9E4ED;
            stroke = 0xFFCEDCE7;
            amber = 0xFF8C4C00;
            amberBg = 0xFFFFF3D6;
            amberStroke = 0xFFF0D28C;
            danger = 0xFFB4233A;
            dangerBg = 0xFFFDECEF;
            dangerStroke = 0xFFF3BEC8;
            success = 0xFF116B43;
            successBg = 0xFFE3F5EC;
            doneBg = 0xFFEAF0F4;
        }
    }

    static UiTheme of(Context context) {
        return new UiTheme(context);
    }

    int dp(int value) {
        return Math.round(value * density);
    }

    GradientDrawable rounded(int fillColor, int cornerDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fillColor);
        d.setCornerRadius(dp(cornerDp));
        return d;
    }

    GradientDrawable bordered(int fillColor, int strokeColor, int strokeDp, int cornerDp) {
        GradientDrawable d = rounded(fillColor, cornerDp);
        if (strokeColor != Color.TRANSPARENT && strokeDp > 0) {
            d.setStroke(dp(strokeDp), strokeColor);
        }
        return d;
    }

    Drawable ripple(int fillColor, int rippleColor, int strokeColor, int strokeDp, int cornerDp) {
        GradientDrawable content = bordered(fillColor, strokeColor, strokeDp, cornerDp);
        GradientDrawable mask = rounded(Color.WHITE, cornerDp);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
    }

    void attachPressFeedback(final View view) {
        if (!animationsEnabled) return;
        view.setOnTouchListener((v, event) -> {
            if (!v.isEnabled()) return false;
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(0.98f).scaleY(0.98f).setDuration(90)
                        .setInterpolator(new DecelerateInterpolator()).start();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f).setDuration(130)
                        .setInterpolator(new DecelerateInterpolator()).start();
            }
            return false;
        });
    }

    static void hapticTap(View v) {
        if (v != null) v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }

    static void hapticConfirm(View v) {
        if (v != null) {
            int code = Build.VERSION.SDK_INT >= 30
                    ? HapticFeedbackConstants.CONFIRM
                    : HapticFeedbackConstants.VIRTUAL_KEY;
            v.performHapticFeedback(code);
        }
    }

    LinearLayout row(Context context, ViewGroup parent) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        if (parent != null) {
            parent.addView(layout, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        return layout;
    }

    LinearLayout column(Context context, ViewGroup parent) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        if (parent != null) {
            parent.addView(layout, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        return layout;
    }

    LinearLayout card(Context context, ViewGroup parent, int topMarginDp) {
        LinearLayout card = column(context, parent);
        card.setBackground(bordered(surface, stroke, 1, 20));
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) card.getLayoutParams();
        lp.topMargin = dp(topMarginDp);
        card.setLayoutParams(lp);
        return card;
    }

    TextView text(ViewGroup parent, String content, float spSize, int color, boolean bold) {
        return text(parent.getContext(), parent, content, spSize, color, bold);
    }

    TextView text(Context context, ViewGroup parent, String content, float spSize, int color, boolean bold) {
        TextView tv = new TextView(context);
        tv.setText(content);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, spSize);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        else tv.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        if (parent != null) parent.addView(tv);
        return tv;
    }

    TextView pillBadge(Context context, ViewGroup parent, String label, int bgColor, int fgColor, int strokeColor) {
        TextView badge = text(context, parent, label, 12f, fgColor, true);
        badge.setBackground(bordered(bgColor, strokeColor, strokeColor == Color.TRANSPARENT ? 0 : 1, 100));
        badge.setPadding(dp(10), dp(4), dp(10), dp(4));
        badge.setSingleLine(true);
        badge.setEllipsize(TextUtils.TruncateAt.END);
        return badge;
    }

    Button button(Context context, ViewGroup parent, String label, int bgColor, int fgColor,
                  int strokeColor, int minHeightDp, final Runnable action) {
        Button b = new Button(context);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setTextColor(fgColor);
        b.setStateListAnimator(null);
        b.setMinWidth(dp(48));
        b.setMinimumWidth(dp(48));
        b.setMinHeight(dp(minHeightDp));
        b.setMinimumHeight(dp(minHeightDp));
        b.setPadding(dp(14), dp(8), dp(14), dp(8));
        int rippleColor = fgColor == onPrimary ? 0x33FFFFFF : primaryRipple;
        b.setBackground(ripple(bgColor, rippleColor, strokeColor, strokeColor == Color.TRANSPARENT ? 0 : 1, 14));
        attachPressFeedback(b);
        if (parent != null) {
            boolean horizontal = parent instanceof LinearLayout
                    && ((LinearLayout) parent).getOrientation() == LinearLayout.HORIZONTAL;
            LinearLayout.LayoutParams lp = horizontal
                    ? new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            parent.addView(b, lp);
        }
        b.setOnClickListener(v -> {
            hapticTap(v);
            if (action != null) action.run();
        });
        return b;
    }

    Button primaryButton(ViewGroup parent, String label, Runnable action) {
        return primaryButton(parent.getContext(), parent, label, action);
    }

    Button primaryButton(Context context, ViewGroup parent, String label, Runnable action) {
        return button(context, parent, label, primary, onPrimary, Color.TRANSPARENT, 50, action);
    }

    Button tonalButton(ViewGroup parent, String label, Runnable action) {
        return tonalButton(parent.getContext(), parent, label, action);
    }

    Button tonalButton(Context context, ViewGroup parent, String label, Runnable action) {
        return button(context, parent, label, surfaceTinted, dark ? primary : 0xFF005A51,
                surfaceTintedStroke, 48, action);
    }

    Button subtleButton(ViewGroup parent, String label, Runnable action) {
        return subtleButton(parent.getContext(), parent, label, action);
    }

    Button subtleButton(Context context, ViewGroup parent, String label, Runnable action) {
        return button(context, parent, label, surfaceSubtle, ink, stroke, 48, action);
    }

    Button dangerButton(ViewGroup parent, String label, Runnable action) {
        return dangerButton(parent.getContext(), parent, label, action);
    }

    Button dangerButton(Context context, ViewGroup parent, String label, Runnable action) {
        return button(context, parent, label, dangerBg, danger, dangerStroke, 48, action);
    }

    Button iconPillButton(Context context, ViewGroup parent, String label, String a11y,
                          int bgColor, int fgColor, int strokeColor, Runnable action) {
        Button b = button(context, parent, label, bgColor, fgColor, strokeColor, 48, action);
        b.setPadding(dp(12), 0, dp(12), 0);
        b.setContentDescription(a11y);
        return b;
    }

    View divider(Context context, ViewGroup parent, int verticalMarginDp) {
        View line = new View(context);
        line.setBackgroundColor(divider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lp.topMargin = dp(verticalMarginDp);
        lp.bottomMargin = dp(verticalMarginDp);
        if (parent != null) parent.addView(line, lp);
        return line;
    }

    void enableTransitions(ViewGroup group) {
        if (!animationsEnabled) {
            group.setLayoutTransition(null);
            return;
        }
        android.animation.LayoutTransition lt = new android.animation.LayoutTransition();
        lt.setDuration(170);
        lt.disableTransitionType(android.animation.LayoutTransition.DISAPPEARING);
        group.setLayoutTransition(lt);
    }

    void applyDialogWindow(Dialog dialog, boolean fillHeight) {
        Window window = dialog.getWindow();
        if (window == null) return;
        window.setBackgroundDrawable(bordered(surface, stroke, 1, 24));
        int widthPx = dialog.getContext().getResources().getDisplayMetrics().widthPixels;
        int heightPx = dialog.getContext().getResources().getDisplayMetrics().heightPixels;
        int maxWidth = Math.min(widthPx - dp(24), dp(540));
        int targetHeight = fillHeight
                ? (int) (heightPx * 0.86f)
                : WindowManager.LayoutParams.WRAP_CONTENT;
        window.setLayout(maxWidth, targetHeight);
        window.setDimAmount(dark ? 0.68f : 0.45f);
    }

    void configureSystemBars(Window window) {
        if (window == null) return;
        window.setStatusBarColor(bg);
        window.setNavigationBarColor(surface);
        View decor = window.getDecorView();
        if (Build.VERSION.SDK_INT >= 26) {
            int flags = decor.getSystemUiVisibility();
            if (dark) {
                flags &= ~(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
            } else {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            decor.setSystemUiVisibility(flags);
        } else {
            int flags = decor.getSystemUiVisibility();
            if (dark) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            decor.setSystemUiVisibility(flags);
        }
    }

    void applySafeInsets(View target) {
        target.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets sys = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
            } else {
                v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
    }

    static void setMargin(View view, int left, int top, int right, int bottom) {
        ViewGroup.LayoutParams raw = view.getLayoutParams();
        if (raw instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) raw;
            lp.setMargins(left, top, right, bottom);
            view.setLayoutParams(lp);
        }
    }

    static void animateProgress(ValueAnimator existing, android.widget.ProgressBar bar, int target) {
        if (existing != null) existing.cancel();
        bar.setProgress(target);
    }
}
