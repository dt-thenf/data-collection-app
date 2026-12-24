package com.ssalab.extra;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Horizontal timeline strip of scenario steps with smooth progress tracking. */
final class ActionStrip {
    interface StepListener {
        void onStepTap(int index);
    }

    private final Studio ui;
    private final HorizontalScrollView scroll;
    private final LinearLayout track;
    private final ProgressBar progress;
    private final List<LinearLayout> cards = new ArrayList<>();
    private final List<TextView> statusViews = new ArrayList<>();
    private final List<TextView> nameViews = new ArrayList<>();
    private final List<TextView> metaViews = new ArrayList<>();
    private StepListener listener;
    private int segment = -1, active = -1;
    private Sequence.Phase phase;
    private List<Sequence.Step> displayed;
    private int cardWidth;
    private final int gap;

    ActionStrip(Studio ui, LinearLayout parent) {
        this.ui = ui;
        UiTheme t = ui.theme;
        gap = t.dp(10);
        cardWidth = t.dp(122);

        scroll = new HorizontalScrollView(ui);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        scroll.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            int width = right - left;
            if (width <= 0 || width == oldRight - oldLeft) return;
            int visible = Math.max(2, (width + gap) / (t.dp(116) + gap));
            cardWidth = Math.max(t.dp(106), (width - gap * (visible - 1)) / visible);
            for (LinearLayout card : cards) {
                card.getLayoutParams().width = cardWidth;
                card.requestLayout();
            }
            if (active >= 0) scroll.scrollTo(position(), 0);
        });
        track = t.row(ui, null);
        track.setPadding(0, t.dp(4), 0, t.dp(4));
        scroll.addView(track);
        parent.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        progress = new ProgressBar(ui, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(10000);
        progress.setProgressTintList(ColorStateList.valueOf(t.primary));
        progress.setProgressBackgroundTintList(ColorStateList.valueOf(t.surfaceSubtle));
        progress.setVisibility(View.GONE);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, t.dp(8));
        barLp.topMargin = t.dp(8);
        parent.addView(progress, barLp);
    }

    void show(List<Sequence.Step> items) {
        show(items, null);
    }

    void show(List<Sequence.Step> items, StepListener stepListener) {
        UiTheme t = ui.theme;
        displayed = items;
        listener = stepListener;
        cards.clear();
        statusViews.clear();
        nameViews.clear();
        metaViews.clear();
        track.removeAllViews();

        for (int i = 0; i < items.size(); i++) {
            final int index = i;
            if (i > 0) {
                TextView arrow = t.text(track, "›", 15f, t.muted, false);
                arrow.setGravity(Gravity.CENTER);
                arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                arrow.setLayoutParams(new LinearLayout.LayoutParams(gap, LinearLayout.LayoutParams.WRAP_CONTENT));
            }
            LinearLayout card = t.column(ui, track);
            card.setPadding(t.dp(10), t.dp(9), t.dp(10), t.dp(9));
            card.setLayoutParams(new LinearLayout.LayoutParams(cardWidth, LinearLayout.LayoutParams.WRAP_CONTENT));

            TextView st = t.text(card, "", 11f, t.muted, true);
            st.setSingleLine(true);
            st.setEllipsize(TextUtils.TruncateAt.END);

            TextView name = t.text(card, "", 13.5f, t.ink, true);
            name.setMaxLines(2);
            name.setEllipsize(TextUtils.TruncateAt.END);
            UiTheme.setMargin(name, 0, t.dp(2), 0, t.dp(2));

            TextView meta = t.text(card, "", 11.5f, t.muted, false);
            meta.setSingleLine(true);
            meta.setFontFeatureSettings("tnum");

            if (listener != null) {
                card.setClickable(true);
                card.setFocusable(true);
                card.setOnClickListener(v -> {
                    UiTheme.hapticTap(v);
                    listener.onStepTap(index);
                });
            }

            cards.add(card);
            statusViews.add(st);
            nameViews.add(name);
            metaViews.add(meta);
            display(i, items.get(i), "", t.surfaceSubtle, t.ink, t.muted, t.stroke);
        }
    }

    private void display(int i, Sequence.Step item, String status, int bg, int fg, int subColor, int strokeColor) {
        UiTheme t = ui.theme;
        LinearLayout card = cards.get(i);
        String label = status.isEmpty() ? "Bước " + (i + 1) : status;
        String time = ui.remoteMode ? "Nút bấm"
                : (Sequence.manual(displayed, i) ? "Bấm chuyển" : ui.seconds(item.millis).replace('.', ',') + " s");
        statusViews.get(i).setText(label);
        statusViews.get(i).setTextColor(subColor);
        nameViews.get(i).setText(item.vi);
        nameViews.get(i).setTextColor(fg);
        metaViews.get(i).setText(time);
        metaViews.get(i).setTextColor(subColor);
        card.setBackground(listener != null
                ? t.ripple(bg, t.primaryRipple, strokeColor, strokeColor == Color.TRANSPARENT ? 0 : 1, 14)
                : t.bordered(bg, strokeColor, strokeColor == Color.TRANSPARENT ? 0 : 1, 14));
    }

    private int position() {
        boolean wide = scroll.getWidth() >= 3 * cardWidth + 2 * gap;
        return Math.max(0, active - (wide ? 1 : 0)) * (cardWidth + gap);
    }

    void follow(Sequence seq, long now) {
        UiTheme t = ui.theme;
        List<Sequence.Step> items = seq.segment().items;
        if (segment != seq.segmentIndex) {
            show(items);
            segment = seq.segmentIndex;
            active = -1;
            progress.setVisibility(seq.manualStep() ? View.GONE : View.VISIBLE);
        }
        int current = seq.localStep() - 1;
        boolean moved = current != active;
        if (moved || phase != seq.phase) {
            if (moved && active >= 0) {
                display(active, items.get(active), "✓ Xong", t.doneBg, t.muted, t.muted, Color.TRANSPARENT);
            }
            active = current;
            phase = seq.phase;
            String status;
            switch (phase) {
                case RECORD:
                    status = "● Đang thu";
                    break;
                case READY:
                    status = "Chờ bấm";
                    break;
                case SAVE:
                    status = "Đang lưu";
                    break;
                case ABORT:
                    status = "Đang dừng";
                    break;
                default:
                    status = seq.remoteMode ? "Đang chuyển" : "Chờ bíp";
            }
            display(active, seq.current(), status, t.primary, t.onPrimary, t.onPrimary, Color.TRANSPARENT);
            if (current + 1 < items.size()) {
                display(current + 1, items.get(current + 1), "Tiếp theo", t.amberBg, t.amber, t.amber, t.amberStroke);
            }
            if (moved || phase == Sequence.Phase.RECORD) {
                scroll.post(() -> {
                    if (t.animationsEnabled) scroll.smoothScrollTo(position(), 0);
                    else scroll.scrollTo(position(), 0);
                });
            }
        }
        tickProgress(seq, now);
    }

    void tickProgress(Sequence seq, long now) {
        progress.setVisibility(seq.manualStep() ? View.GONE : View.VISIBLE);
        if (seq.manualStep()) return;
        long elapsed = Math.max(0, now - seq.start);
        int value = seq.phase == Sequence.Phase.SAVE ? 10000 : 0;
        if (seq.phase == Sequence.Phase.RECORD && !seq.remoteMode) {
            value = (int) Math.min(10000L, elapsed * 10000L / Math.max(1L, seq.current().millis));
        }
        progress.setProgress(value);
    }
}
