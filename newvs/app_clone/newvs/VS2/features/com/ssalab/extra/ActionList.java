package com.ssalab.extra;

import android.graphics.Color;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;

/** Step list adapter used in scenario preview sheets with semantic M3 styling. */
final class ActionList extends BaseAdapter {
    private final Studio ui;
    private final List<Sequence.Step> items;
    private final long[] times;
    private long longest = 1;

    ActionList(Studio ui, List<Sequence.Step> items) {
        this.ui = ui;
        this.items = items;
        times = new long[items.size() + 1];
        for (int i = 0; i < items.size(); i++) {
            long ms = items.get(i).millis;
            times[i + 1] = times[i] + ms;
            longest = Math.max(longest, ms);
        }
    }

    public int getCount() { return items.size(); }
    public Sequence.Step getItem(int i) { return items.get(i); }
    public long getItemId(int i) { return i; }
    public boolean areAllItemsEnabled() { return false; }
    public boolean isEnabled(int i) { return false; }

    private static boolean isTransitionCode(String code) {
        return "SittingDown".equals(code) || "StandUp".equals(code)
                || "Rising".equals(code) || "LyingDown".equals(code);
    }

    private final class Row {
        final LinearLayout root;
        final TextView number, action, tag, length, range;
        final LinearLayout track;
        final View bar;

        Row() {
            UiTheme t = ui.theme;
            root = t.row(ui, null);
            root.setPadding(t.dp(2), t.dp(9), t.dp(2), t.dp(9));

            number = t.text(root, "", 13f, t.primary, true);
            number.setGravity(Gravity.CENTER);
            number.setFontFeatureSettings("tnum");
            number.setLayoutParams(new LinearLayout.LayoutParams(t.dp(34), t.dp(34)));

            LinearLayout info = t.column(ui, root);
            info.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            info.setPadding(t.dp(12), 0, 0, 0);

            LinearLayout header = t.row(ui, info);
            action = t.text(header, "", 15.5f, t.ink, true);
            action.setMaxLines(2);
            action.setEllipsize(TextUtils.TruncateAt.END);
            action.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            length = t.text(header, "", 14f, t.primary, true);
            length.setFontFeatureSettings("tnum");
            UiTheme.setMargin(length, t.dp(8), 0, 0, 0);

            LinearLayout subRow = t.row(ui, info);
            UiTheme.setMargin(subRow, 0, t.dp(2), 0, t.dp(5));
            range = t.text(subRow, "", 12.5f, t.muted, false);
            range.setFontFeatureSettings("tnum");
            range.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            tag = t.pillBadge(ui, subRow, "", t.surfaceSubtle, t.muted, Color.TRANSPARENT);
            tag.setTextSize(10.5f);
            UiTheme.setMargin(tag, t.dp(6), 0, 0, 0);

            track = t.row(ui, info);
            track.setWeightSum(1f);
            track.setBackground(t.rounded(t.surfaceSubtle, 4));
            bar = new View(ui);
            bar.setBackground(t.rounded(t.primary, 4));
            track.addView(bar, new LinearLayout.LayoutParams(0, t.dp(5)));

            root.setTag(this);
        }
    }

    public View getView(int i, View old, ViewGroup parent) {
        UiTheme t = ui.theme;
        Row row = old == null ? new Row() : (Row) old.getTag();
        Sequence.Step item = getItem(i);
        boolean stairs = item.stairs();
        boolean transition = isTransitionCode(item.code);
        boolean manual = ui.remoteMode || Sequence.manual(items, i);

        row.number.setText(String.valueOf(i + 1));
        if (stairs) {
            row.number.setBackground(t.bordered(t.amberBg, t.amberStroke, 1, 17));
            row.number.setTextColor(t.amber);
        } else if (transition) {
            row.number.setBackground(t.rounded(t.surfaceSubtle, 17));
            row.number.setTextColor(t.muted);
        } else {
            row.number.setBackground(t.bordered(t.surfaceTinted, t.surfaceTintedStroke, 1, 17));
            row.number.setTextColor(t.primary);
        }

        row.action.setText(item.vi);
        if (stairs) {
            row.tag.setVisibility(View.VISIBLE);
            row.tag.setText("Bấm tay");
            row.tag.setBackground(t.bordered(t.amberBg, t.amberStroke, 1, 100));
            row.tag.setTextColor(t.amber);
        } else if (transition) {
            row.tag.setVisibility(View.VISIBLE);
            row.tag.setText("Chuyển tiếp");
            row.tag.setBackground(t.rounded(t.surfaceSubtle, 100));
            row.tag.setTextColor(t.muted);
        } else {
            row.tag.setVisibility(View.GONE);
        }

        row.length.setText(ui.remoteMode ? "Nút bấm"
                : (manual ? "Thủ công" : ui.seconds(item.millis).replace('.', ',') + " s"));
        row.range.setText(ui.remoteMode
                ? item.code + " · Chuyển bằng ESP Remote hoặc màn hình"
                : (manual ? item.code + " · Giữ nhãn tới khi bấm chuyển"
                          : "≈ " + ui.duration(times[i]) + " → " + ui.duration(times[i + 1]) + " · " + item.code));
        row.track.setVisibility(manual ? View.GONE : View.VISIBLE);
        if (!manual) {
            LinearLayout.LayoutParams size = (LinearLayout.LayoutParams) row.bar.getLayoutParams();
            size.weight = Math.max(0.05f, (float) item.millis / longest);
            row.bar.setLayoutParams(size);
        }
        return row.root;
    }
}
