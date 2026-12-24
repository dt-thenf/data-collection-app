package com.ssalab.logger.ui;

import com.ssalab.logger.R;
import com.ssalab.logger.data.ActivityStateFilter;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** One visual definition for the catalogue, live recognition and saved history. */
public final class ActivityPresentation {
    public static final class Item {
        public final String label, title;
        public final int icon, background, color;
        public String title() { return AppText.t(title); }
        private Item(String label, String title, int icon, int background, int color) {
            this.label=label; this.title=title; this.icon=icon; this.background=background; this.color=color;
        }
    }
    private static final List<Item> ACTIVITIES = Collections.unmodifiableList(Arrays.asList(
        new Item("Walking", "Đi bộ", R.drawable.ic_action_walking, R.drawable.bg_action_cyan, R.color.activity_cyan),
        new Item("Standing", "Đứng", R.drawable.ic_action_standing, R.drawable.bg_action_blue, R.color.activity_blue),
        new Item("Lying", "Nằm", R.drawable.ic_action_lying, R.drawable.bg_action_purple, R.color.activity_purple),
        new Item("Sitting", "Ngồi", R.drawable.ic_action_sitting, R.drawable.bg_action_purple, R.color.activity_purple),
        new Item("Running", "Chạy bộ", R.drawable.ic_action_running, R.drawable.bg_action_green, R.color.activity_green),
        new Item("BentWalking", "Đi khom lưng", R.drawable.ic_action_bent, R.drawable.bg_action_orange, R.color.activity_orange),
        new Item("LowCrawl", "Bò thấp", R.drawable.ic_action_lowcrawl, R.drawable.bg_action_yellow, R.color.activity_yellow),
        new Item("Crawling", "Bò trườn", R.drawable.ic_action_crawl, R.drawable.bg_action_cyan, R.color.activity_cyan),
        new Item("Falling", "Ngã", R.drawable.ic_action_falling, R.drawable.bg_action_red, R.color.activity_red),
        new Item("Jumping", "Nhảy", R.drawable.ic_action_jumping, R.drawable.bg_action_orange, R.color.activity_orange),
        new Item("Climbing", "Leo thang", R.drawable.ic_action_climbing, R.drawable.bg_action_blue, R.color.activity_blue)
    ));
    public static final Item WAITING = new Item("Chờ nhận diện", "Chờ bắt đầu", R.drawable.ic_action_recognition,
            R.drawable.bg_activity_recognition, R.color.activity_blue);
    public static final Item TRANSITION = new Item("Transition", "Đang chuyển trạng thái", R.drawable.ic_action_transition,
            R.drawable.bg_activity_transition, R.color.primary);
    private ActivityPresentation() { }
    public static List<Item> activities() { return ACTIVITIES; }
    public static Item forLabel(String raw) {
        String label = ActivityStateFilter.normalize(raw);
        if (ActivityStateFilter.TRANSITION.equals(label)) return TRANSITION;
        for (Item item : ACTIVITIES) if (item.label.equals(label)) return item;
        return WAITING;
    }
}
