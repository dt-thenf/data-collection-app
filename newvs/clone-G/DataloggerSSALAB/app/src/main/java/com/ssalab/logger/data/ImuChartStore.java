package com.ssalab.logger.data;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.core.os.EnvironmentCompat;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.ToIntFunction;
import org.json.JSONArray;
import org.json.JSONObject;

/* JADX INFO: loaded from: classes8.dex */
public final class ImuChartStore {
    private static final String KEY = "latest_series_by_action";
    private static final String KEY_LAST_LABEL = "last_chart_label";
    private static final int MAX_POINTS = 700;
    private static final String PREFS = "imu_chart_store";
    private final SharedPreferences prefs;

    public static final class Point {
        public float ax;
        public float ay;
        public float az;
        public float gx;
        public float gy;
        public float gz;
        public float t;

        public Point() {
        }

        public Point(float f, float f2, float f3, float f4, float f5, float f6, float f7) {
            this.t = f;
            this.ax = f2;
            this.ay = f3;
            this.az = f4;
            this.gx = f5;
            this.gy = f6;
            this.gz = f7;
        }
    }

    public static final class Series {
        public String label = "Unknown";
        public String source = "";
        public final List<Point> points = new ArrayList();
    }

    public static final class StreamCollector {
        private final Series series = new Series();
        private long firstTimestamp = Long.MIN_VALUE;
        private int rawIndex = 0;
        private int stride = 1;

        public StreamCollector(String str) {
            this.series.source = str == null ? "" : str;
            this.series.label = MergedFiles.isMerged(this.series.source) ? "Merged" : ImuChartStore.inferLabel(this.series.source);
        }

        public void accept(String str) {
            Point point = ImuChartStore.parsePoint(str, this.firstTimestamp);
            if (point == null) {
                return;
            }
            long timestamp = ImuChartStore.parseTimestamp(str);
            if (this.firstTimestamp == Long.MIN_VALUE) {
                this.firstTimestamp = timestamp;
                point.t = 0.0f;
            } else {
                point.t = (timestamp - this.firstTimestamp) / 1000.0f;
            }
            this.rawIndex++;
            if ((this.rawIndex - 1) % this.stride == 0) {
                this.series.points.add(point);
            }
            if (this.series.points.size() > 700) {
                ArrayList arrayList = new ArrayList(351);
                for (int i = 0; i < this.series.points.size(); i += 2) {
                    arrayList.add(this.series.points.get(i));
                }
                this.series.points.clear();
                this.series.points.addAll(arrayList);
                this.stride *= 2;
            }
        }

        public Series finish() {
            return this.series;
        }
    }

    public ImuChartStore(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS, 0);
    }

    private Series fromJson(JSONObject jSONObject) {
        Series series = new Series();
        series.label = jSONObject.optString("label", "Unknown");
        series.source = jSONObject.optString("source", "");
        JSONArray jSONArrayOptJSONArray = jSONObject.optJSONArray("points");
        if (jSONArrayOptJSONArray != null) {
            for (int i = 0; i < jSONArrayOptJSONArray.length(); i++) {
                JSONArray jSONArrayOptJSONArray2 = jSONArrayOptJSONArray.optJSONArray(i);
                if (jSONArrayOptJSONArray2 != null && jSONArrayOptJSONArray2.length() >= 7) {
                    series.points.add(new Point((float) jSONArrayOptJSONArray2.optDouble(0, 0.0d), (float) jSONArrayOptJSONArray2.optDouble(1, 0.0d), (float) jSONArrayOptJSONArray2.optDouble(2, 0.0d), (float) jSONArrayOptJSONArray2.optDouble(3, 0.0d), (float) jSONArrayOptJSONArray2.optDouble(4, 0.0d), (float) jSONArrayOptJSONArray2.optDouble(5, 0.0d), (float) jSONArrayOptJSONArray2.optDouble(6, 0.0d)));
                }
            }
        }
        return series;
    }

    public static String inferLabel(String str) {
        if (str == null || str.trim().isEmpty()) {
            return "Unknown";
        }
        String[] strArrSplit = str.replace('\\', '/').split("/");
        String strSubstring = strArrSplit[strArrSplit.length - 1];
        int iLastIndexOf = strSubstring.lastIndexOf(46);
        if (iLastIndexOf > 0) {
            strSubstring = strSubstring.substring(0, iLastIndexOf);
        }
        String lowerCase = strSubstring.toLowerCase(Locale.ROOT);
        if (lowerCase.matches("0\\d{2}")) {
            return "Walking";
        }
        if (lowerCase.matches("1\\d{2}")) {
            return "Standing";
        }
        if (lowerCase.matches("2\\d{2}")) {
            return ActivityStateFilter.LYING;
        }
        if (lowerCase.matches("3\\d{2}")) {
            return "Sitting";
        }
        if (lowerCase.matches("4\\d{2}")) {
            return "Running";
        }
        if (lowerCase.matches("5\\d{2}")) {
            return "BentWalking";
        }
        if (lowerCase.matches("6\\d{2}") || lowerCase.matches("7\\d{2}")) {
            return "Crawling";
        }
        if (lowerCase.matches("8\\d{2}")) {
            return ActivityStateFilter.FALLING;
        }
        if (lowerCase.matches("\\d{3}|[a-z]\\.\\d{2}")) {
            return "Unknown";
        }
        if (strArrSplit.length >= 2) {
            String strNormalize = ActivityStateFilter.normalize(strArrSplit[strArrSplit.length - 2].trim());
            if (!strNormalize.isEmpty()) {
                return strNormalize;
            }
        }
        return pretty(strSubstring.replaceFirst("_[0-9]+$", ""));
    }

    static /* synthetic */ int lambda$getAllSeries$0(List list, Series series) {
        int iIndexOf = list.indexOf(series.label);
        if (iIndexOf >= 0) {
            return iIndexOf;
        }
        return 1000;
    }

    private static String normalizeKey(String str) {
        return str == null ? EnvironmentCompat.MEDIA_UNKNOWN : str.trim().toLowerCase(Locale.ROOT);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static Point parsePoint(String str, long j) {
        String strReplace = "";
        if (str != null) {
            try {
                strReplace = str.trim().replace(";", "");
            } catch (Exception e) {
                return null;
            }
        }
        String[] strArrSplit = strReplace.split(",");
        if (strArrSplit.length < 7) {
            return null;
        }
        return new Point(j == Long.MIN_VALUE ? 0.0f : (Long.parseLong(strArrSplit[0].trim()) - j) / 1000.0f, Float.parseFloat(strArrSplit[1].trim()), Float.parseFloat(strArrSplit[2].trim()), Float.parseFloat(strArrSplit[3].trim()), Float.parseFloat(strArrSplit[4].trim()), Float.parseFloat(strArrSplit[5].trim()), Float.parseFloat(strArrSplit[6].trim()));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static long parseTimestamp(String str) {
        String strReplace = "";
        if (str != null) {
            try {
                strReplace = str.trim().replace(";", "");
            } catch (Exception e) {
                return 0L;
            }
        }
        return Long.parseLong(strReplace.split(",")[0].trim());
    }

    private static String pretty(String str) {
        String strNormalize = ActivityStateFilter.normalize(str);
        if (strNormalize.isEmpty()) {
            return str.matches("[A-Za-z][A-Za-z0-9_]{0,31}") ? str : "Unknown";
        }
        return strNormalize;
    }

    private JSONObject readRoot() {
        try {
            return new JSONObject(this.prefs.getString(KEY, "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private JSONObject toJson(Series series) {
        JSONObject jSONObject = new JSONObject();
        JSONArray jSONArray = new JSONArray();
        try {
            jSONObject.put("label", series.label);
            jSONObject.put("source", series.source);
            for (Point point : series.points) {
                JSONArray jSONArray2 = new JSONArray();
                jSONArray2.put(point.t);
                jSONArray2.put(point.ax);
                jSONArray2.put(point.ay);
                jSONArray2.put(point.az);
                jSONArray2.put(point.gx);
                jSONArray2.put(point.gy);
                jSONArray2.put(point.gz);
                jSONArray.put(jSONArray2);
            }
            jSONObject.put("points", jSONArray);
        } catch (Exception e) {
        }
        return jSONObject;
    }

    public synchronized void clear() {
        this.prefs.edit().remove(KEY).remove(KEY_LAST_LABEL).apply();
    }

    public synchronized List<Series> getAllSeries() {
        ArrayList arrayList;
        JSONObject root = readRoot();
        arrayList = new ArrayList();
        JSONArray jSONArrayNames = root.names();
        if (jSONArrayNames != null) {
            for (int i = 0; i < jSONArrayNames.length(); i++) {
                JSONObject jSONObjectOptJSONObject = root.optJSONObject(jSONArrayNames.optString(i));
                if (jSONObjectOptJSONObject != null) {
                    Series seriesFromJson = fromJson(jSONObjectOptJSONObject);
                    if (seriesFromJson.points.size() >= 2) {
                        arrayList.add(seriesFromJson);
                    }
                }
            }
        }
        final List listAsList = Arrays.asList("Walking", "Standing", ActivityStateFilter.LYING, "Sitting", "Running", "BentWalking", "Crawling", ActivityStateFilter.FALLING, "Jumping", "Climbing", ActivityStateFilter.TRANSITION);
        arrayList.sort(Comparator.comparingInt(new ToIntFunction() { // from class: com.ssalab.logger.data.ImuChartStore$$ExternalSyntheticLambda0
            @Override // java.util.function.ToIntFunction
            public final int applyAsInt(Object obj) {
                return ImuChartStore.lambda$getAllSeries$0(listAsList, (ImuChartStore.Series) obj);
            }
        }));
        return arrayList;
    }

    public synchronized String getLastLabel() {
        return this.prefs.getString(KEY_LAST_LABEL, "");
    }

    public Series parseTxt(InputStream inputStream, String str) throws Exception {
        StreamCollector streamCollector = new StreamCollector(str);
        BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(inputStream));
        while (true) {
            String line = bufferedReader.readLine();
            if (line == null) {
                return streamCollector.finish();
            }
            streamCollector.accept(line);
        }
    }

    public synchronized void saveSeries(Series series) {
        if (series != null) {
            if (series.points.size() >= 2) {
                JSONObject root = readRoot();
                try {
                    root.put(normalizeKey(series.label), toJson(series));
                    this.prefs.edit().putString(KEY, root.toString()).putString(KEY_LAST_LABEL, series.label).apply();
                } catch (Exception e) {
                }
            }
        }
    }
}
