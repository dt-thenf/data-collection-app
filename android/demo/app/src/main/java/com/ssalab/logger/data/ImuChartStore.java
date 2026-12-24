package com.ssalab.logger.data;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class ImuChartStore {
    private static final String PREFS = "imu_chart_store";
    private static final String KEY = "latest_series_by_action";
    private static final String KEY_LAST_LABEL = "last_chart_label";
    private static final int MAX_POINTS = 700;

    private final SharedPreferences prefs;

    public static final class Point {
        public float t, ax, ay, az, gx, gy, gz;

        public Point() {}

        public Point(float t, float ax, float ay, float az,
                     float gx, float gy, float gz) {
            this.t = t;
            this.ax = ax; this.ay = ay; this.az = az;
            this.gx = gx; this.gy = gy; this.gz = gz;
        }
    }

    public static final class Series {
        public String label = "Unknown";
        public String source = "";
        public final List<Point> points = new ArrayList<>();
    }

    public static final class StreamCollector {
        private final Series series = new Series();
        private long firstTimestamp = Long.MIN_VALUE;
        private int rawIndex = 0;
        private int stride = 1;

        public StreamCollector(String sourceName) {
            series.source = sourceName == null ? "" : sourceName;
            series.label = com.ssalab.logger.data.MergedFiles.isMerged(series.source) ? "Merged" : inferLabel(series.source);
        }

        public void accept(String rawLine) {
            // Both formats begin with timestamp and six IMU axes; extra dataset columns are labels/metadata.
            Point p = parsePoint(rawLine, firstTimestamp);
            if (p == null) return;

            long ts = parseTimestamp(rawLine);
            if (firstTimestamp == Long.MIN_VALUE) {
                firstTimestamp = ts;
                p.t = 0f;
            } else {
                p.t = (ts - firstTimestamp) / 1000f;
            }

            rawIndex++;
            if ((rawIndex - 1) % stride == 0) {
                series.points.add(p);
            }

            if (series.points.size() > MAX_POINTS) {
                List<Point> reduced = new ArrayList<>(MAX_POINTS / 2 + 1);
                for (int i = 0; i < series.points.size(); i += 2) {
                    reduced.add(series.points.get(i));
                }
                series.points.clear();
                series.points.addAll(reduced);
                stride *= 2;
            }
        }

        public Series finish() {
            return series;
        }
    }

    public ImuChartStore(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public synchronized void saveSeries(Series series) {
        if (series == null || series.points.size() < 2) return;

        JSONObject root = readRoot();
        try {
            root.put(normalizeKey(series.label), toJson(series));
            prefs.edit()
                    .putString(KEY, root.toString())
                    .putString(KEY_LAST_LABEL, series.label)
                    .apply();
        } catch (Exception ignored) {}
    }

    public synchronized String getLastLabel() {
        return prefs.getString(KEY_LAST_LABEL, "");
    }

    public synchronized List<Series> getAllSeries() {
        JSONObject root = readRoot();
        List<Series> result = new ArrayList<>();

        JSONArray names = root.names();
        if (names != null) {
            for (int i = 0; i < names.length(); i++) {
                String key = names.optString(i);
                JSONObject value = root.optJSONObject(key);
                if (value != null) {
                    Series s = fromJson(value);
                    if (s.points.size() >= 2) result.add(s);
                }
            }
        }

        List<String> preferred = Arrays.asList(
                "Walking",
                "Standing",
                "Lying",
                "Sitting",
                "Running",
                "BentWalking",
                "LowCrawl",
                "Crawling",
                "Falling",
                "Jumping",
                "Climbing",
                "Transition"
        );

        result.sort(Comparator.comparingInt(s -> {
            int p = preferred.indexOf(s.label);
            return p >= 0 ? p : 1000;
        }));
        return result;
    }

    public synchronized void clear() {
        prefs.edit()
                .remove(KEY)
                .remove(KEY_LAST_LABEL)
                .apply();
    }

    public Series parseTxt(InputStream input, String sourceName) throws Exception {
        StreamCollector collector = new StreamCollector(sourceName);
        BufferedReader reader = new BufferedReader(new InputStreamReader(input));
        String line;
        while ((line = reader.readLine()) != null) collector.accept(line);
        return collector.finish();
    }

    private JSONObject readRoot() {
        try {
            return new JSONObject(prefs.getString(KEY, "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private JSONObject toJson(Series s) {
        JSONObject o = new JSONObject();
        JSONArray arr = new JSONArray();
        try {
            o.put("label", s.label);
            o.put("source", s.source);
            for (Point p : s.points) {
                JSONArray row = new JSONArray();
                row.put(p.t);
                row.put(p.ax); row.put(p.ay); row.put(p.az);
                row.put(p.gx); row.put(p.gy); row.put(p.gz);
                arr.put(row);
            }
            o.put("points", arr);
        } catch (Exception ignored) {}
        return o;
    }

    private Series fromJson(JSONObject o) {
        Series s = new Series();
        s.label = o.optString("label", "Unknown");
        s.source = o.optString("source", "");
        JSONArray arr = o.optJSONArray("points");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONArray row = arr.optJSONArray(i);
                if (row == null || row.length() < 7) continue;
                s.points.add(new Point(
                        (float) row.optDouble(0, 0),
                        (float) row.optDouble(1, 0),
                        (float) row.optDouble(2, 0),
                        (float) row.optDouble(3, 0),
                        (float) row.optDouble(4, 0),
                        (float) row.optDouble(5, 0),
                        (float) row.optDouble(6, 0)
                ));
            }
        }
        return s;
    }

    private static long parseTimestamp(String line) {
        try {
            String clean = line == null ? "" : line.trim().replace(";", "");
            String[] v = clean.split(",");
            return Long.parseLong(v[0].trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private static Point parsePoint(String line, long firstTs) {
        try {
            String clean = line == null ? "" : line.trim().replace(";", "");
            String[] v = clean.split(",");
            if (v.length < 7) return null;

            long ts = Long.parseLong(v[0].trim());
            float t = firstTs == Long.MIN_VALUE ? 0f : (ts - firstTs) / 1000f;

            return new Point(
                    t,
                    Float.parseFloat(v[1].trim()),
                    Float.parseFloat(v[2].trim()),
                    Float.parseFloat(v[3].trim()),
                    Float.parseFloat(v[4].trim()),
                    Float.parseFloat(v[5].trim()),
                    Float.parseFloat(v[6].trim())
            );
        } catch (Exception e) {
            return null;
        }
    }

    public static String inferLabel(String source) {
        if (source == null || source.trim().isEmpty()) return "Unknown";

        String s = source.replace('\\', '/');
        String[] parts = s.split("/");
        String file = parts[parts.length - 1];

        int dot = file.lastIndexOf('.');
        if (dot > 0) file = file.substring(0, dot);

        String lower = file.toLowerCase(Locale.ROOT);

        // Quy ước file ActivityHuman:
        // 0xx Walking
        // 1xx Standing
        // 2xx Lying
        // 3xx Sitting
        // 4xx Running
        // 5xx BentWalking
        // 6xx LowCrawl
        // 7xx Crawling
        // 8xx Falling
        if (lower.matches("0\\d{2}")) return "Walking";
        if (lower.matches("1\\d{2}")) return "Standing";
        if (lower.matches("2\\d{2}")) return "Lying";
        if (lower.matches("3\\d{2}")) return "Sitting";
        if (lower.matches("4\\d{2}")) return "Running";
        if (lower.matches("5\\d{2}")) return "BentWalking";
        if (lower.matches("6\\d{2}")) return "LowCrawl";
        if (lower.matches("7\\d{2}")) return "Crawling";
        if (lower.matches("8\\d{2}")) return "Falling";
        // Unassigned legacy codes must not inherit an unrelated folder's activity.
        if (lower.matches("\\d{3}|[a-z]\\.\\d{2}")) return "Unknown";

        // Nếu file cũ còn được đặt trong folder trạng thái.
        if (parts.length >= 2) {
            String folder = parts[parts.length - 2].trim();
            String folderLabel = ActivityStateFilter.normalize(folder);
            if (!folderLabel.isEmpty()) return folderLabel;
        }

        file = file.replaceFirst("_[0-9]+$", "");
        return pretty(file);
    }

    private static String pretty(String value) {
        String label = ActivityStateFilter.normalize(value);
        return label.isEmpty() ? (value.matches("[A-Za-z][A-Za-z0-9_]{0,31}") ? value : "Unknown") : label;
    }

    private static String normalizeKey(String value) {
        return value == null ? "unknown" : value.trim().toLowerCase(Locale.ROOT);
    }
}
