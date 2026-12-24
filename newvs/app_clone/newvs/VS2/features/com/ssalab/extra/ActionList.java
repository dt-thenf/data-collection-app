package com.ssalab.extra;

import android.graphics.Typeface;
import android.view.*;
import android.widget.*;
import java.util.List;

/** Preview times exclude the device acknowledgement and speech waits. */
final class ActionList extends BaseAdapter {
    private final Studio ui;
    private final List<Sequence.Step> items;
    private final long[] times;
    private long longest;

    ActionList(Studio ui, List<Sequence.Step> items) {
        this.ui = ui;
        this.items = items;
        times = new long[items.size()+1];
        for (int i=0; i<items.size(); i++) {
            long ms = items.get(i).millis;
            times[i+1] = times[i] + ms;
            longest = Math.max(longest,ms);
        }
    }

    public int getCount() { return items.size(); }
    public Sequence.Step getItem(int i) { return items.get(i); }
    public long getItemId(int i) { return i; }
    public boolean areAllItemsEnabled() { return false; }
    public boolean isEnabled(int i) { return false; }

    private final class Row {
        final LinearLayout root = ui.box(null,true);
        final TextView number, action, length, range;
        final View bar;

        Row() {
            root.setPadding(0,ui.dp(6),0,ui.dp(6));
            number = ui.text(root,"",14,Studio.TEAL);
            number.setGravity(Gravity.CENTER);
            number.setBackground(ui.bg(Studio.PALE,18));
            number.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(36),ui.dp(36)));
            LinearLayout info = ui.box(root,false);
            ui.grow(info);
            info.setPadding(ui.dp(10),0,0,0);
            LinearLayout header = ui.box(info,true);
            action = ui.text(header,"",16,Studio.INK);
            action.setTypeface(Typeface.DEFAULT_BOLD);
            ui.grow(action);
            length = ui.text(header,"",15,Studio.TEAL);
            range = ui.text(info,"",13,Studio.MUTED);
            LinearLayout track = ui.box(info,true);
            track.setWeightSum(1);
            track.setBackground(ui.bg(Studio.PALE,3));
            bar = new View(ui);
            bar.setBackground(ui.bg(Studio.TEAL,3));
            track.addView(bar,new LinearLayout.LayoutParams(0,ui.dp(4)));
            root.setTag(this);
        }
    }

    public View getView(int i, View old, ViewGroup parent) {
        Row row = old == null ? new Row() : (Row) old.getTag();
        Sequence.Step item = getItem(i);
        row.number.setText(String.valueOf(i+1));
        row.action.setText(item.vi);
        boolean manual = ui.remoteMode || Sequence.manual(items,i);
        row.length.setText(ui.remoteMode ? "Nút bấm" : (manual?"Thủ công":ui.seconds(item.millis).replace('.',',')+" s"));
        row.range.setText(ui.remoteMode
                ? "Chuyển trạng thái bằng nút ESP Remote hoặc nút màn hình"
                : (manual ? "Giữ nhãn tới khi bấm nút" : "≈ "+ui.duration(times[i])+"  →  "+ui.duration(times[i+1])));
        row.bar.setVisibility(manual ? View.INVISIBLE : View.VISIBLE);
        LinearLayout.LayoutParams size = (LinearLayout.LayoutParams) row.bar.getLayoutParams();
        size.weight = (float)item.millis / longest;
        row.bar.setLayoutParams(size);
        return row.root;
    }
}
