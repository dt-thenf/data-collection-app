package com.ssalab.logger.ui;

import com.ssalab.logger.R;
import com.ssalab.logger.data.ActivityStateFilter;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/* JADX INFO: loaded from: classes11.dex */
public final class ActivityPresentation {
    private static final List<Item> ACTIVITIES;
    public static final Item TRANSITION;
    public static final Item WAITING = new Item("Chờ nhận diện", "Chờ bắt đầu", R.drawable.ic_action_recognition, R.drawable.bg_activity_recognition, R.color.activity_blue);

    public static final class Item {
        public final int background;
        public final int color;
        public final int icon;
        public final String label;
        public final String title;

        private Item(String str, String str2, int i, int i2, int i3) {
            this.label = str;
            this.title = str2;
            this.icon = i;
            this.background = i2;
            this.color = i3;
        }

        public String title() {
            return AppText.t(this.title);
        }
    }

    static {
        ACTIVITIES = Collections.unmodifiableList(Arrays.asList(new Item("Walking", "Đi bộ", R.drawable.ic_action_walking, R.drawable.bg_action_cyan, R.color.activity_cyan), new Item("Standing", "Đứng", R.drawable.ic_action_standing, R.drawable.bg_action_blue, R.color.activity_blue), new Item(ActivityStateFilter.LYING, "Nằm", R.drawable.ic_action_lying, R.drawable.bg_action_purple, R.color.activity_purple), new Item("Sitting", "Ngồi", R.drawable.ic_action_sitting, R.drawable.bg_action_purple, R.color.activity_purple), new Item("Jogging", "Chạy bộ", R.drawable.ic_action_jogging, R.drawable.bg_action_green, R.color.activity_green), new Item("WalkStoop", "Đi khom lưng", R.drawable.ic_action_walkstoop, R.drawable.bg_action_orange, R.color.activity_orange), new Item("Slithering", "Bò trườn", R.drawable.ic_action_crawl, R.drawable.bg_action_cyan, R.color.activity_cyan), new Item("Crawling", "Bò thấp", R.drawable.ic_action_slithering, R.drawable.bg_action_yellow, R.color.activity_yellow), new Item(ActivityStateFilter.FALLING, "Ngã", R.drawable.ic_action_falling, R.drawable.bg_action_red, R.color.activity_red), new Item("Jumping", "Nhảy", R.drawable.ic_action_jumping, R.drawable.bg_action_orange, R.color.activity_orange), new Item("Climbing", "Leo thang", R.drawable.ic_action_climbing, R.drawable.bg_action_blue, R.color.activity_blue), new Item("UpStair", "Lên cầu thang", R.drawable.ic_action_upstair, R.drawable.bg_action_cyan, R.color.activity_cyan), new Item("DownStair", "Xuống cầu thang", R.drawable.ic_action_downstair, R.drawable.bg_action_cyan, R.color.activity_cyan), new Item("Rising", "Ngồi dậy", R.drawable.ic_action_rising, R.drawable.bg_action_purple, R.color.activity_purple), new Item("LyingDown", "Nằm xuống", R.drawable.ic_action_lyingdown, R.drawable.bg_action_purple, R.color.activity_purple), new Item("StandUp", "Đứng dậy", R.drawable.ic_action_standup, R.drawable.bg_action_blue, R.color.activity_blue), new Item("SittingDown", "Ngồi xuống", R.drawable.ic_action_sittingdown, R.drawable.bg_action_purple, R.color.activity_purple)));
        TRANSITION = new Item(ActivityStateFilter.TRANSITION, "Chuyển trạng thái", R.drawable.ic_action_transition, R.drawable.bg_activity_transition, R.color.primary);
    }

    private ActivityPresentation() {
    }

    public static List<Item> activities() {
        return ACTIVITIES;
    }

    public static Item forLabel(String str) {
        if (str == null) {
            return WAITING;
        }
        String strNormalize = ActivityStateFilter.normalize(str);
        if (ActivityStateFilter.TRANSITION.equals(strNormalize)) {
            return TRANSITION;
        }
        for (Item item : ACTIVITIES) {
            if (item.label.equalsIgnoreCase(strNormalize) || item.label.equalsIgnoreCase(str)) {
                return item;
            }
        }
        return WAITING;
    }
}
