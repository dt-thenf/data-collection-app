package com.ssalab.logger.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.ssalab.logger.model.HistoryItem;
import com.ssalab.logger.model.RecognitionItem;
import com.ssalab.logger.model.HistoryEntry;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Comparator;

public final class LocalSessionStore {
    private static final String PREFS = "local_session_store";
    private static final String KEY_COLLECTIONS = "collection_sessions";
    private static final String KEY_RECOGNITIONS = "recognition_sessions";
    private static final Object RECOGNITION_LOCK = new Object();

    private final SharedPreferences prefs;

    public LocalSessionStore(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public synchronized void addCollection(HistoryItem item) {
        if (item.id == null || item.id.isEmpty()) item.id = UUID.randomUUID().toString();
        JSONArray array = readArray(KEY_COLLECTIONS);
        array.put(toJson(item));
        prefs.edit().putString(KEY_COLLECTIONS, array.toString()).apply();
    }

    public synchronized List<HistoryItem> getCollections() {
        JSONArray array = readArray(KEY_COLLECTIONS);
        List<HistoryItem> result = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject o = array.optJSONObject(i);
            if (o != null) result.add(historyFromJson(o));
        }
        Collections.reverse(result);
        return result;
    }

    public synchronized void deleteCollection(String id) {
        JSONArray old = readArray(KEY_COLLECTIONS);
        JSONArray fresh = new JSONArray();
        for (int i = 0; i < old.length(); i++) {
            JSONObject o = old.optJSONObject(i);
            if (o != null && !id.equals(o.optString("id"))) fresh.put(o);
        }
        prefs.edit().putString(KEY_COLLECTIONS, fresh.toString()).apply();
    }

    public synchronized void clearCollections() {
        prefs.edit().remove(KEY_COLLECTIONS).apply();
    }

    /** Run on a worker: success means the disk write completed, not just a queued apply(). */
    public boolean addRecognition(RecognitionItem item) {
        synchronized (RECOGNITION_LOCK) {
            if (item.id == null || item.id.isEmpty()) item.id = UUID.randomUUID().toString();
            JSONArray old = readArray(KEY_RECOGNITIONS);
            JSONArray array = new JSONArray();
            // Retrying a failed commit must not duplicate an item already present in memory.
            for (int i = 0; i < old.length(); i++) {
                JSONObject existing = old.optJSONObject(i);
                if (existing != null && !item.id.equals(existing.optString("id"))) array.put(existing);
            }
            array.put(toJson(item));
            return prefs.edit().putString(KEY_RECOGNITIONS, array.toString()).commit();
        }
    }

    public synchronized List<RecognitionItem> getRecognitions() {
        JSONArray array = readArray(KEY_RECOGNITIONS);
        List<RecognitionItem> result = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject o = array.optJSONObject(i);
            if (o != null) result.add(recognitionFromJson(o));
        }
        Collections.reverse(result);
        return result;
    }

    public synchronized void deleteRecognition(String id) {
        synchronized (RECOGNITION_LOCK) {
        JSONArray old = readArray(KEY_RECOGNITIONS);
        JSONArray fresh = new JSONArray();
        for (int i = 0; i < old.length(); i++) {
            JSONObject o = old.optJSONObject(i);
            if (o != null && !id.equals(o.optString("id"))) fresh.put(o);
        }
        prefs.edit().putString(KEY_RECOGNITIONS, fresh.toString()).apply();
        }
    }

    public synchronized void clearRecognitions() {
        synchronized (RECOGNITION_LOCK) { prefs.edit().remove(KEY_RECOGNITIONS).apply(); }
    }

    public synchronized List<HistoryEntry> getAllHistory() {
        List<HistoryEntry> result = new ArrayList<>();

        for (HistoryItem item : getCollections()) {
            HistoryEntry e = new HistoryEntry();
            e.id = item.id;
            e.type = HistoryEntry.TYPE_COLLECTION;
            e.title = item.label;
            e.collectionActions = item.collectionActions;
            e.localDataKey = item.localDataKey;
            e.startTime = item.startTime;
            e.endTime = item.endTime;
            e.samples = item.samples;
            e.fileName = item.fileName;
            e.targetHz = item.targetHz;
            e.actualHz = item.actualHz;
            e.missedSamples = item.missedSamples;
            e.duplicateSamples = item.duplicateSamples;
            e.sortTimeMs = parseDate(item.startTime);
            result.add(e);
        }

        for (RecognitionItem item : getRecognitions()) {
            HistoryEntry e = new HistoryEntry();
            e.id = item.id;
            e.type = HistoryEntry.TYPE_RECOGNITION;
            e.title = item.action;
            e.startTime = item.startTime;
            e.endTime = item.endTime;
            e.durationMs = item.durationMs;
            e.confidence = item.confidence;
            e.detailsCaptured = item.detailsCaptured;
            e.endReason = item.endReason;
            e.actions = item.actions;
            e.sortTimeMs = parseDate(item.startTime);
            result.add(e);
        }

        result.sort((a, b) -> Long.compare(b.sortTimeMs, a.sortTimeMs));
        return result;
    }

    public synchronized void deleteHistoryEntry(HistoryEntry entry) {
        if (entry == null) return;
        if (HistoryEntry.TYPE_RECOGNITION.equals(entry.type)) {
            deleteRecognition(entry.id);
        } else {
            deleteCollection(entry.id);
        }
    }

    public synchronized void clearAllHistory() {
        synchronized (RECOGNITION_LOCK) {
            prefs.edit().remove(KEY_COLLECTIONS).remove(KEY_RECOGNITIONS).apply();
        }
    }

    private long parseDate(String value) {
        try {
            SimpleDateFormat df = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault());
            Date d = df.parse(value);
            return d == null ? 0L : d.getTime();
        } catch (Exception e) {
            return 0L;
        }
    }

    private JSONArray readArray(String key) {
        try { return new JSONArray(prefs.getString(key, "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }

    private JSONObject toJson(HistoryItem i) {
        JSONObject o = new JSONObject();
        try {
            o.put("id", i.id); o.put("label", i.label); o.put("collectionActions",i.collectionActions); o.put("localDataKey",i.localDataKey); o.put("startTime", i.startTime);
            o.put("endTime", i.endTime); o.put("samples", i.samples); o.put("fileName", i.fileName);
            o.put("targetHz", i.targetHz); o.put("actualHz", i.actualHz);
            o.put("missedSamples", i.missedSamples); o.put("duplicateSamples", i.duplicateSamples);
        } catch (Exception ignored) {}
        return o;
    }

    private HistoryItem historyFromJson(JSONObject o) {
        HistoryItem i = new HistoryItem();
        i.collectionActions = o.optString("collectionActions", "");
        i.localDataKey = o.optString("localDataKey", "");
        i.id = o.optString("id", ""); i.label = o.optString("label", com.ssalab.logger.ui.AppText.t("Không rõ"));
        i.startTime = o.optString("startTime", "—"); i.endTime = o.optString("endTime", "—");
        i.samples = o.optLong("samples", 0); i.fileName = o.optString("fileName", "—");
        i.targetHz = o.optInt("targetHz", 100); i.actualHz = (float)o.optDouble("actualHz", 0);
        i.missedSamples = o.optLong("missedSamples", 0); i.duplicateSamples = o.optLong("duplicateSamples", 0);
        return i;
    }

    private JSONObject toJson(RecognitionItem i) {
        JSONObject o = new JSONObject();
        try {
            o.put("id", i.id); o.put("action", i.action); o.put("startTime", i.startTime);
            o.put("endTime", i.endTime); o.put("durationMs", i.durationMs);
            o.put("confidence", i.confidence);
            o.put("detailsCaptured", i.detailsCaptured);
            o.put("endReason", i.endReason);
            JSONArray actions = new JSONArray();
            for (com.ssalab.logger.model.RecognizedAction a : i.actions) {
                JSONObject row = new JSONObject();
                row.put("label", a.label); row.put("occurrences", a.occurrences);
                row.put("firstOffsetMs", a.firstOffsetMs); row.put("lastOffsetMs", a.lastOffsetMs);
                row.put("confidenceSum", a.confidenceSum); row.put("confidenceCount", a.confidenceCount);
                JSONArray intervals = new JSONArray();
                for (com.ssalab.logger.model.RecognizedAction.Occurrence interval:a.intervals) {
                    JSONObject span = new JSONObject();
                    span.put("startOffsetMs", interval.startOffsetMs);
                    span.put("endOffsetMs", interval.endOffsetMs);
                    intervals.put(span);
                }
                row.put("intervals", intervals);
                actions.put(row);
            }
            o.put("actions", actions);
        } catch (Exception ignored) {}
        return o;
    }

    private RecognitionItem recognitionFromJson(JSONObject o) {
        RecognitionItem i = new RecognitionItem();
        i.id = o.optString("id", ""); i.action = o.optString("action", com.ssalab.logger.ui.AppText.t("Chưa nhận diện"));
        i.startTime = o.optString("startTime", "—"); i.endTime = o.optString("endTime", "—");
        i.durationMs = o.optLong("durationMs", 0);
        i.confidence = (float)o.optDouble("confidence", -1);
        i.detailsCaptured = o.optBoolean("detailsCaptured", false);
        i.endReason = o.optString("endReason", "manual");
        JSONArray actions = o.optJSONArray("actions");
        if (actions != null) for (int n=0; n<actions.length(); n++) {
            JSONObject row=actions.optJSONObject(n); if (row==null) continue;
            com.ssalab.logger.model.RecognizedAction a = new com.ssalab.logger.model.RecognizedAction();
            a.label=ActivityStateFilter.normalize(row.optString("label"));
            if (!ActivityStateFilter.isCollectable(a.label)) continue;
            a.occurrences=row.optInt("occurrences", 0);
            a.firstOffsetMs=row.optLong("firstOffsetMs", 0); a.lastOffsetMs=row.optLong("lastOffsetMs", 0);
            a.confidenceSum=row.optDouble("confidenceSum", 0); a.confidenceCount=row.optInt("confidenceCount", 0);
            JSONArray intervals=row.optJSONArray("intervals");
            if (intervals!=null) for (int j=0;j<intervals.length();j++) {
                JSONObject span=intervals.optJSONObject(j);
                if (span==null) continue;
                long start=Math.max(0,span.optLong("startOffsetMs",0));
                long end=Math.max(start,span.optLong("endOffsetMs",start));
                a.intervals.add(new com.ssalab.logger.model.RecognizedAction.Occurrence(start,end));
            }
            i.actions.add(a);
        }
        return i;
    }
}
