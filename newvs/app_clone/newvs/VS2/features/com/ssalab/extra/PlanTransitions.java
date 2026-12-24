package com.ssalab.extra;

import java.util.*;

final class PlanTransitions {
    static final double TRANSITION_SECONDS = 4.0;
    static final double HOLD_SECONDS = 5.0;

    private static final Map<String, String> DEFAULTS = new HashMap<>();
    private static final Set<String> UPRIGHT = new HashSet<>(Arrays.asList(
            "Standing", "Walking", "Jogging", "Jumping",
            "WalkStoop", "Climbing", "UpStair", "DownStair", "StandUp"
    ));

    static {
        DEFAULTS.put("Standing", "Đứng");
        DEFAULTS.put("Walking", "Đi bộ");
        DEFAULTS.put("Jogging", "Chạy bộ");
        DEFAULTS.put("Jumping", "Nhảy");
        DEFAULTS.put("WalkStoop", "Đi khom lưng");
        DEFAULTS.put("Climbing", "Leo thang");
        DEFAULTS.put("UpStair", "Lên cầu thang");
        DEFAULTS.put("DownStair", "Xuống cầu thang");
        DEFAULTS.put("StandUp", "Đứng dậy");
        DEFAULTS.put("Sitting", "Ngồi");
        DEFAULTS.put("SittingDown", "Ngồi xuống");
        DEFAULTS.put("Rising", "Ngồi dậy");
        DEFAULTS.put("Lying", "Nằm");
        DEFAULTS.put("LyingDown", "Nằm xuống");
        DEFAULTS.put("Falling", "Ngã");
        DEFAULTS.put("Crawling", "Bò thấp");
        DEFAULTS.put("Slithering", "Bò trườn");
    }

    static final class Result {
        final List<Sequence.Step> steps;
        final int inserted;
        final List<String> notes;

        Result(List<Sequence.Step> steps, int inserted, List<String> notes) {
            this.steps = steps;
            this.inserted = inserted;
            this.notes = notes;
        }
    }

    private PlanTransitions() {}

    static boolean isKnown(String code) {
        return DEFAULTS.containsKey(code);
    }

    static String label(String code, Map<String, String> actions) {
        if (actions != null) {
            String v = actions.get(code);
            if (v != null && !v.trim().isEmpty()) return v.trim();
        }
        String fallback = DEFAULTS.get(code);
        return fallback != null ? fallback : code;
    }

    private static double defaultSeconds(String code) {
        if ("SittingDown".equals(code) || "LyingDown".equals(code)
                || "Rising".equals(code) || "StandUp".equals(code)) {
            return TRANSITION_SECONDS;
        }
        return HOLD_SECONDS;
    }

    private static boolean isUpright(String code) {
        return UPRIGHT.contains(code);
    }

    private static boolean isProneOrLying(String code) {
        return "Lying".equals(code) || "Falling".equals(code) || "Slithering".equals(code);
    }

    private static boolean isSittingEntry(String code) {
        return "SittingDown".equals(code) || "Rising".equals(code);
    }

    static List<String> between(String prev, String next) {
        if (next == null || !isKnown(next)) return Collections.emptyList();
        if (prev == null) {
            if ("Sitting".equals(next)) return Collections.singletonList("SittingDown");
            if ("Slithering".equals(next)) return Collections.singletonList("LyingDown");
            return Collections.emptyList();
        }
        if (!isKnown(prev)) return Collections.emptyList();

        if ("Sitting".equals(next)) {
            if ("Sitting".equals(prev) || isSittingEntry(prev)) return Collections.emptyList();
            if (isProneOrLying(prev) || "LyingDown".equals(prev)) return Collections.singletonList("Rising");
            return Collections.singletonList("SittingDown");
        }

        if ("SittingDown".equals(next)) {
            if (isUpright(prev) || "Crawling".equals(prev)) return Collections.emptyList();
            if ("Sitting".equals(prev)) return Arrays.asList("StandUp", "Standing");
            if (isSittingEntry(prev)) return Arrays.asList("Sitting", "StandUp", "Standing");
            if (isProneOrLying(prev)) return Arrays.asList("Rising", "Sitting", "StandUp", "Standing");
            if ("LyingDown".equals(prev)) return Arrays.asList("Lying", "Rising", "Sitting", "StandUp", "Standing");
            return Collections.emptyList();
        }

        if ("Lying".equals(next)) {
            if (isProneOrLying(prev) || "LyingDown".equals(prev)) return Collections.emptyList();
            if ("Sitting".equals(prev) || "Crawling".equals(prev)) return Collections.singletonList("LyingDown");
            if (isSittingEntry(prev)) return Arrays.asList("Sitting", "LyingDown");
            return Arrays.asList("SittingDown", "Sitting", "LyingDown");
        }

        if ("LyingDown".equals(next)) {
            if ("Sitting".equals(prev) || "Crawling".equals(prev)) return Collections.emptyList();
            if (isSittingEntry(prev)) return Collections.singletonList("Sitting");
            if (isUpright(prev)) return Arrays.asList("SittingDown", "Sitting");
            if (isProneOrLying(prev) || "LyingDown".equals(prev)) return Arrays.asList("Rising", "Sitting");
            return Collections.emptyList();
        }

        if ("Slithering".equals(next)) {
            if ("Slithering".equals(prev) || "LyingDown".equals(prev) || "Lying".equals(prev) || "Falling".equals(prev)) {
                return Collections.emptyList();
            }
            if ("Crawling".equals(prev) || "Sitting".equals(prev)) return Collections.singletonList("LyingDown");
            if (isSittingEntry(prev)) return Arrays.asList("Sitting", "LyingDown");
            return Arrays.asList("SittingDown", "Sitting", "LyingDown");
        }

        if ("Rising".equals(next)) {
            if (isProneOrLying(prev) || "LyingDown".equals(prev)) return Collections.emptyList();
            if ("Sitting".equals(prev)) return Arrays.asList("LyingDown", "Lying");
            if (isSittingEntry(prev)) return Arrays.asList("Sitting", "LyingDown", "Lying");
            if ("Crawling".equals(prev)) return Arrays.asList("LyingDown", "Lying");
            return Arrays.asList("SittingDown", "Sitting", "LyingDown", "Lying");
        }

        if ("StandUp".equals(next)) {
            if ("Sitting".equals(prev)) return Collections.emptyList();
            if (isSittingEntry(prev)) return Collections.singletonList("Sitting");
            if (isProneOrLying(prev)) return Arrays.asList("Rising", "Sitting");
            if ("LyingDown".equals(prev)) return Arrays.asList("Lying", "Rising", "Sitting");
            return Arrays.asList("SittingDown", "Sitting");
        }

        if ("Crawling".equals(next)) {
            if ("Crawling".equals(prev) || isUpright(prev) || "Slithering".equals(prev) || "Sitting".equals(prev)) {
                return Collections.emptyList();
            }
            if (isSittingEntry(prev)) return Collections.singletonList("Sitting");
            if ("Lying".equals(prev) || "Falling".equals(prev)) return Arrays.asList("Rising", "Sitting");
            if ("LyingDown".equals(prev)) return Arrays.asList("Lying", "Rising", "Sitting");
            return Collections.emptyList();
        }

        if ("Falling".equals(next)) {
            if (isUpright(prev) || "Crawling".equals(prev)) return Collections.emptyList();
            if ("Sitting".equals(prev)) return Arrays.asList("StandUp", "Standing");
            if (isSittingEntry(prev)) return Arrays.asList("Sitting", "StandUp", "Standing");
            if (isProneOrLying(prev)) return Arrays.asList("Rising", "Sitting", "StandUp", "Standing");
            if ("LyingDown".equals(prev)) return Arrays.asList("Lying", "Rising", "Sitting", "StandUp", "Standing");
            return Collections.emptyList();
        }

        // Upright active/static states (Standing, Walking, Jogging, Jumping, WalkStoop, Climbing, UpStair, DownStair)
        if (isUpright(prev) || "Crawling".equals(prev)) return Collections.emptyList();
        boolean needStandingAfter = !"Standing".equals(next);
        List<String> out = new ArrayList<>();
        if (isProneOrLying(prev)) {
            out.add("Rising");
            out.add("Sitting");
        } else if ("LyingDown".equals(prev)) {
            out.add("Lying");
            out.add("Rising");
            out.add("Sitting");
        } else if (isSittingEntry(prev)) {
            out.add("Sitting");
        }
        out.add("StandUp");
        if (needStandingAfter) out.add("Standing");
        return out;
    }

    static Result normalize(List<Sequence.Step> items, Map<String, String> actions) {
        ArrayList<Sequence.Step> out = new ArrayList<>();
        ArrayList<String> notes = new ArrayList<>();
        int inserted = 0;
        String prev = null;
        for (int i = 0; i < items.size(); i++) {
            Sequence.Step step = items.get(i);
            List<String> bridge = between(prev, step.code);
            if (!bridge.isEmpty()) {
                StringBuilder desc = new StringBuilder();
                desc.append(prev == null ? "Đầu kịch bản" : label(prev, actions))
                        .append(" → ")
                        .append(label(step.code, actions))
                        .append(": chèn ");
                for (int j = 0; j < bridge.size(); j++) {
                    String code = bridge.get(j);
                    String vi = label(code, actions);
                    out.add(new Sequence.Step(code, vi, defaultSeconds(code)));
                    inserted++;
                    if (j > 0) desc.append(" → ");
                    desc.append(vi);
                }
                notes.add(desc.toString());
            }
            out.add(step);
            prev = step.code;
        }
        return new Result(out, inserted, notes);
    }

    static List<String> issues(List<Sequence.Step> items, Map<String, String> actions) {
        return normalize(items, actions).notes;
    }
}
