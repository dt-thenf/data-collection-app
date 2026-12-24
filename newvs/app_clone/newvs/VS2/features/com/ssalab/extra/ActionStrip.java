package com.ssalab.extra;

import android.graphics.Typeface;
import android.graphics.Color;
import android.widget.*;
import java.util.*;

final class ActionStrip {
    private final Studio ui;
    private final HorizontalScrollView scroll;
    private final LinearLayout track;
    private final ProgressBar progress;
    private final List<TextView> cards = new ArrayList<>();
    private int segment = -1, active = -1;
    private Sequence.Phase phase;
    private List<Sequence.Step> displayed;
    private int cardWidth;
    private final int gap;

    ActionStrip(Studio ui, LinearLayout parent) {
        this.ui = ui;
        gap = ui.dp(16);
        cardWidth = ui.dp(120);
        scroll = new HorizontalScrollView(ui);
        scroll.addOnLayoutChangeListener((v,left,top,right,bottom,oldLeft,oldTop,oldRight,oldBottom) -> {
            int width = right-left;
            if (width <= 0 || width == oldRight-oldLeft) return;
            int visible = Math.max(2, (width+gap)/(ui.dp(108)+gap));
            cardWidth = (width-gap*(visible-1))/visible;
            for (TextView card : cards) {
                card.getLayoutParams().width = cardWidth;
                card.requestLayout();
            }
            if (active >= 0) scroll.scrollTo(position(),0);
        });
        scroll.setHorizontalScrollBarEnabled(true);
        track = ui.box(null,true);
        scroll.addView(track);
        parent.addView(scroll,new LinearLayout.LayoutParams(-1,-2));
        progress = new ProgressBar(ui,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(Studio.TEAL));
        progress.setVisibility(android.view.View.GONE);
        parent.addView(progress,new LinearLayout.LayoutParams(-1,ui.dp(12)));
    }

    void show(List<Sequence.Step> items) {
        displayed=items;
        cards.clear();
        track.removeAllViews();
        for (int i=0; i<items.size(); i++) {
            if (i>0) {
                TextView arrow = ui.text(track,"→",12,Studio.MUTED);
                arrow.setGravity(android.view.Gravity.CENTER);
                arrow.setLayoutParams(new LinearLayout.LayoutParams(gap,-2));
            }
            TextView card = ui.text(track,"",13,Studio.INK);
            card.setPadding(ui.dp(6),ui.dp(9),ui.dp(6),ui.dp(9));
            card.setTypeface(Typeface.DEFAULT_BOLD);
            card.setLayoutParams(new LinearLayout.LayoutParams(cardWidth,-2));
            cards.add(card);
            display(i,items.get(i),"",Studio.PALE,Studio.INK);
        }
    }

    private void display(int i, Sequence.Step item, String status, int background, int foreground) {
        TextView card = cards.get(i);
        String label = status.isEmpty() ? "Bước "+(i+1) : status;
        String time = ui.remoteMode ? "Nút bấm"
                : (Sequence.manual(displayed,i) ? "Bấm chuyển" : ui.seconds(item.millis).replace('.',',')+" s");
        card.setText(label+"\n"+item.vi+"\n"+time);
        card.setBackground(ui.bg(background,12));
        card.setTextColor(foreground);
    }

    private int position() {
        boolean wide = scroll.getWidth() >= 3*cardWidth+2*gap;
        return Math.max(0,active-(wide ? 1 : 0))*(cardWidth+gap);
    }

    void follow(Sequence seq, long now) {
        List<Sequence.Step> items = seq.segment().items;
        if (segment != seq.segmentIndex) {
            show(items);
            segment = seq.segmentIndex;
            active = -1;
            progress.setVisibility(seq.manualStep() ? android.view.View.GONE : android.view.View.VISIBLE);
        }
        int current = seq.localStep()-1;
        boolean moved = current != active;
        if (moved || phase != seq.phase) {
            if (moved && active >= 0)
                display(active,items.get(active),"✓ Xong",0xffeff2f3,Studio.MUTED);
            active = current;
            phase = seq.phase;
            String status;
            switch (phase) {
                case RECORD: status="Đang thu"; break;
                case READY: status="Chờ bấm"; break;
                case SAVE: status="Đang lưu"; break;
                case ABORT: status="Đang dừng"; break;
                default: status = seq.remoteMode ? "Đang chuyển" : "Chờ bíp";
            }
            display(active,seq.current(),status,Studio.TEAL,Color.WHITE);
            if (current+1 < items.size())
                display(current+1,items.get(current+1),"Tiếp theo",0xffffefcb,0xff714600);
            if (moved || phase==Sequence.Phase.RECORD) {
                scroll.post(() -> scroll.smoothScrollTo(position(),0));
            }
        }
        progress.setVisibility(seq.manualStep() ? android.view.View.GONE : android.view.View.VISIBLE);
        long elapsed = Math.max(0,now-seq.start);
        int value = phase==Sequence.Phase.SAVE ? 1000 : 0;
        if (phase==Sequence.Phase.RECORD && !seq.remoteMode)
            value = (int)Math.min(1000,elapsed*1000/seq.current().millis);
        progress.setProgress(value);
    }
}
