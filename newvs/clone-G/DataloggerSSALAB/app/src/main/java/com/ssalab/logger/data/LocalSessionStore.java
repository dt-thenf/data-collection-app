package com.ssalab.logger.data;

import android.content.Context;
import android.content.SharedPreferences;
import com.ssalab.logger.model.HistoryEntry;
import com.ssalab.logger.model.HistoryItem;
import com.ssalab.logger.model.RecognitionItem;
import com.ssalab.logger.model.RecognizedAction;
import com.ssalab.logger.ui.AppText;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONObject;

/* JADX INFO: loaded from: classes8.dex */
public final class LocalSessionStore {
    private static final String KEY_COLLECTIONS = "collection_sessions";
    private static final String KEY_RECOGNITIONS = "recognition_sessions";
    private static final String PREFS = "local_session_store";
    private static final Object RECOGNITION_LOCK = new Object();
    private final SharedPreferences prefs;

    public LocalSessionStore(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS, 0);
    }

    private HistoryItem historyFromJson(JSONObject jSONObject) {
        HistoryItem historyItem = new HistoryItem();
        historyItem.collectionActions = jSONObject.optString("collectionActions", "");
        historyItem.localDataKey = jSONObject.optString("localDataKey", "");
        historyItem.id = jSONObject.optString("id", "");
        historyItem.label = jSONObject.optString("label", AppText.t("Không rõ"));
        historyItem.startTime = jSONObject.optString("startTime", "—");
        historyItem.endTime = jSONObject.optString("endTime", "—");
        historyItem.samples = jSONObject.optLong("samples", 0L);
        historyItem.fileName = jSONObject.optString("fileName", "—");
        historyItem.targetHz = jSONObject.optInt("targetHz", 100);
        historyItem.actualHz = (float) jSONObject.optDouble("actualHz", 0.0d);
        historyItem.missedSamples = jSONObject.optLong("missedSamples", 0L);
        historyItem.duplicateSamples = jSONObject.optLong("duplicateSamples", 0L);
        return historyItem;
    }

    private long parseDate(String str) {
        try {
            Date date = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).parse(str);
            if (date == null) {
                return 0L;
            }
            return date.getTime();
        } catch (Exception e) {
            return 0L;
        }
    }

    private JSONArray readArray(String str) {
        try {
            return new JSONArray(this.prefs.getString(str, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private RecognitionItem recognitionFromJson(JSONObject jSONObject) {
        RecognitionItem recognitionItem = new RecognitionItem();
        recognitionItem.id = jSONObject.optString("id", "");
        recognitionItem.action = jSONObject.optString("action", AppText.t("Chưa nhận diện"));
        recognitionItem.startTime = jSONObject.optString("startTime", "—");
        recognitionItem.endTime = jSONObject.optString("endTime", "—");
        long j = 0;
        recognitionItem.durationMs = jSONObject.optLong("durationMs", 0L);
        recognitionItem.confidence = (float) jSONObject.optDouble("confidence", -1.0d);
        recognitionItem.detailsCaptured = jSONObject.optBoolean("detailsCaptured", false);
        recognitionItem.endReason = jSONObject.optString("endReason", "manual");
        JSONArray jSONArrayOptJSONArray = jSONObject.optJSONArray("actions");
        if (jSONArrayOptJSONArray != null) {
            int i = 0;
            while (i < jSONArrayOptJSONArray.length()) {
                JSONObject jSONObjectOptJSONObject = jSONArrayOptJSONArray.optJSONObject(i);
                if (jSONObjectOptJSONObject != null) {
                    RecognizedAction recognizedAction = new RecognizedAction();
                    recognizedAction.label = ActivityStateFilter.normalize(jSONObjectOptJSONObject.optString("label"));
                    if (ActivityStateFilter.isCollectable(recognizedAction.label)) {
                        recognizedAction.occurrences = jSONObjectOptJSONObject.optInt("occurrences", 0);
                        recognizedAction.firstOffsetMs = jSONObjectOptJSONObject.optLong("firstOffsetMs", j);
                        recognizedAction.lastOffsetMs = jSONObjectOptJSONObject.optLong("lastOffsetMs", j);
                        recognizedAction.confidenceSum = jSONObjectOptJSONObject.optDouble("confidenceSum", 0.0d);
                        recognizedAction.confidenceCount = jSONObjectOptJSONObject.optInt("confidenceCount", 0);
                        JSONArray jSONArrayOptJSONArray2 = jSONObjectOptJSONObject.optJSONArray("intervals");
                        if (jSONArrayOptJSONArray2 != null) {
                            int i2 = 0;
                            while (i2 < jSONArrayOptJSONArray2.length()) {
                                JSONObject jSONObjectOptJSONObject2 = jSONArrayOptJSONArray2.optJSONObject(i2);
                                if (jSONObjectOptJSONObject2 != null) {
                                    long jMax = Math.max(j, jSONObjectOptJSONObject2.optLong("startOffsetMs", j));
                                    recognizedAction.intervals.add(new RecognizedAction.Occurrence(jMax, Math.max(jMax, jSONObjectOptJSONObject2.optLong("endOffsetMs", jMax))));
                                }
                                i2++;
                                j = 0;
                            }
                        }
                        recognitionItem.actions.add(recognizedAction);
                    }
                }
                i++;
                j = 0;
            }
        }
        return recognitionItem;
    }

    private JSONObject toJson(HistoryItem historyItem) {
        JSONObject jSONObject = new JSONObject();
        try {
            jSONObject.put("id", historyItem.id);
            jSONObject.put("label", historyItem.label);
            jSONObject.put("collectionActions", historyItem.collectionActions);
            jSONObject.put("localDataKey", historyItem.localDataKey);
            jSONObject.put("startTime", historyItem.startTime);
            jSONObject.put("endTime", historyItem.endTime);
            jSONObject.put("samples", historyItem.samples);
            jSONObject.put("fileName", historyItem.fileName);
            jSONObject.put("targetHz", historyItem.targetHz);
            jSONObject.put("actualHz", historyItem.actualHz);
            jSONObject.put("missedSamples", historyItem.missedSamples);
            jSONObject.put("duplicateSamples", historyItem.duplicateSamples);
        } catch (Exception e) {
        }
        return jSONObject;
    }

    private JSONObject toJson(RecognitionItem recognitionItem) {
        JSONObject jSONObject = new JSONObject();
        try {
            jSONObject.put("id", recognitionItem.id);
            jSONObject.put("action", recognitionItem.action);
            jSONObject.put("startTime", recognitionItem.startTime);
            jSONObject.put("endTime", recognitionItem.endTime);
            jSONObject.put("durationMs", recognitionItem.durationMs);
            jSONObject.put("confidence", recognitionItem.confidence);
            jSONObject.put("detailsCaptured", recognitionItem.detailsCaptured);
            jSONObject.put("endReason", recognitionItem.endReason);
            JSONArray jSONArray = new JSONArray();
            for (RecognizedAction recognizedAction : recognitionItem.actions) {
                JSONObject jSONObject2 = new JSONObject();
                jSONObject2.put("label", recognizedAction.label);
                jSONObject2.put("occurrences", recognizedAction.occurrences);
                jSONObject2.put("firstOffsetMs", recognizedAction.firstOffsetMs);
                jSONObject2.put("lastOffsetMs", recognizedAction.lastOffsetMs);
                jSONObject2.put("confidenceSum", recognizedAction.confidenceSum);
                jSONObject2.put("confidenceCount", recognizedAction.confidenceCount);
                JSONArray jSONArray2 = new JSONArray();
                for (RecognizedAction.Occurrence occurrence : recognizedAction.intervals) {
                    JSONObject jSONObject3 = new JSONObject();
                    jSONObject3.put("startOffsetMs", occurrence.startOffsetMs);
                    jSONObject3.put("endOffsetMs", occurrence.endOffsetMs);
                    jSONArray2.put(jSONObject3);
                }
                jSONObject2.put("intervals", jSONArray2);
                jSONArray.put(jSONObject2);
            }
            jSONObject.put("actions", jSONArray);
        } catch (Exception e) {
        }
        return jSONObject;
    }

    public synchronized void addCollection(HistoryItem historyItem) {
        if (historyItem.id == null || historyItem.id.isEmpty()) {
            historyItem.id = UUID.randomUUID().toString();
        }
        JSONArray array = readArray(KEY_COLLECTIONS);
        array.put(toJson(historyItem));
        this.prefs.edit().putString(KEY_COLLECTIONS, array.toString()).apply();
    }

    public boolean addRecognition(RecognitionItem recognitionItem) {
        boolean zCommit;
        synchronized (RECOGNITION_LOCK) {
            if (recognitionItem.id == null || recognitionItem.id.isEmpty()) {
                recognitionItem.id = UUID.randomUUID().toString();
            }
            JSONArray array = readArray(KEY_RECOGNITIONS);
            JSONArray jSONArray = new JSONArray();
            for (int i = 0; i < array.length(); i++) {
                JSONObject jSONObjectOptJSONObject = array.optJSONObject(i);
                if (jSONObjectOptJSONObject != null && !recognitionItem.id.equals(jSONObjectOptJSONObject.optString("id"))) {
                    jSONArray.put(jSONObjectOptJSONObject);
                }
            }
            jSONArray.put(toJson(recognitionItem));
            zCommit = this.prefs.edit().putString(KEY_RECOGNITIONS, jSONArray.toString()).commit();
        }
        return zCommit;
    }

    public synchronized void clearAllHistory() {
        synchronized (RECOGNITION_LOCK) {
            try {
                this.prefs.edit().remove(KEY_COLLECTIONS).remove(KEY_RECOGNITIONS).apply();
            } catch (Throwable th) {
                th = th;
                while (true) {
                    try {
                        throw th;
                    } catch (Throwable th2) {
                        th = th2;
                    }
                }
            }
        }
    }

    public synchronized void clearCollections() {
        this.prefs.edit().remove(KEY_COLLECTIONS).apply();
    }

    public synchronized void clearRecognitions() {
        synchronized (RECOGNITION_LOCK) {
            try {
                this.prefs.edit().remove(KEY_RECOGNITIONS).apply();
            } catch (Throwable th) {
                th = th;
                while (true) {
                    try {
                        throw th;
                    } catch (Throwable th2) {
                        th = th2;
                    }
                }
            }
        }
    }

    public synchronized void deleteCollection(String str) {
        JSONArray array = readArray(KEY_COLLECTIONS);
        JSONArray jSONArray = new JSONArray();
        for (int i = 0; i < array.length(); i++) {
            JSONObject jSONObjectOptJSONObject = array.optJSONObject(i);
            if (jSONObjectOptJSONObject != null && !str.equals(jSONObjectOptJSONObject.optString("id"))) {
                jSONArray.put(jSONObjectOptJSONObject);
            }
        }
        this.prefs.edit().putString(KEY_COLLECTIONS, jSONArray.toString()).apply();
    }

    public synchronized void deleteHistoryEntry(HistoryEntry historyEntry) {
        if (historyEntry == null) {
            return;
        }
        if (HistoryEntry.TYPE_RECOGNITION.equals(historyEntry.type)) {
            deleteRecognition(historyEntry.id);
        } else {
            deleteCollection(historyEntry.id);
        }
    }

    public synchronized void deleteRecognition(String str) {
        synchronized (RECOGNITION_LOCK) {
            try {
                JSONArray array = readArray(KEY_RECOGNITIONS);
                JSONArray jSONArray = new JSONArray();
                for (int i = 0; i < array.length(); i++) {
                    JSONObject jSONObjectOptJSONObject = array.optJSONObject(i);
                    if (jSONObjectOptJSONObject != null && !str.equals(jSONObjectOptJSONObject.optString("id"))) {
                        jSONArray.put(jSONObjectOptJSONObject);
                    }
                }
                this.prefs.edit().putString(KEY_RECOGNITIONS, jSONArray.toString()).apply();
            } catch (Throwable th) {
                th = th;
                while (true) {
                    try {
                        throw th;
                    } catch (Throwable th2) {
                        th = th2;
                    }
                }
            }
        }
    }

    public synchronized List<HistoryEntry> getAllHistory() {
        ArrayList arrayList;
        arrayList = new ArrayList();
        for (HistoryItem historyItem : getCollections()) {
            HistoryEntry historyEntry = new HistoryEntry();
            historyEntry.id = historyItem.id;
            historyEntry.type = HistoryEntry.TYPE_COLLECTION;
            historyEntry.title = historyItem.label;
            historyEntry.collectionActions = historyItem.collectionActions;
            historyEntry.localDataKey = historyItem.localDataKey;
            historyEntry.startTime = historyItem.startTime;
            historyEntry.endTime = historyItem.endTime;
            historyEntry.samples = historyItem.samples;
            historyEntry.fileName = historyItem.fileName;
            historyEntry.targetHz = historyItem.targetHz;
            historyEntry.actualHz = historyItem.actualHz;
            historyEntry.missedSamples = historyItem.missedSamples;
            historyEntry.duplicateSamples = historyItem.duplicateSamples;
            historyEntry.sortTimeMs = parseDate(historyItem.startTime);
            arrayList.add(historyEntry);
        }
        for (RecognitionItem recognitionItem : getRecognitions()) {
            HistoryEntry historyEntry2 = new HistoryEntry();
            historyEntry2.id = recognitionItem.id;
            historyEntry2.type = HistoryEntry.TYPE_RECOGNITION;
            historyEntry2.title = recognitionItem.action;
            historyEntry2.startTime = recognitionItem.startTime;
            historyEntry2.endTime = recognitionItem.endTime;
            historyEntry2.durationMs = recognitionItem.durationMs;
            historyEntry2.confidence = recognitionItem.confidence;
            historyEntry2.detailsCaptured = recognitionItem.detailsCaptured;
            historyEntry2.endReason = recognitionItem.endReason;
            historyEntry2.actions = recognitionItem.actions;
            historyEntry2.sortTimeMs = parseDate(recognitionItem.startTime);
            arrayList.add(historyEntry2);
        }
        arrayList.sort(new Comparator() { // from class: com.ssalab.logger.data.LocalSessionStore$$ExternalSyntheticLambda0
            @Override // java.util.Comparator
            public final int compare(Object obj, Object obj2) {
                return Long.compare(((HistoryEntry) obj2).sortTimeMs, ((HistoryEntry) obj).sortTimeMs);
            }
        });
        return arrayList;
    }

    public synchronized List<HistoryItem> getCollections() {
        ArrayList arrayList;
        JSONArray array = readArray(KEY_COLLECTIONS);
        arrayList = new ArrayList();
        for (int i = 0; i < array.length(); i++) {
            JSONObject jSONObjectOptJSONObject = array.optJSONObject(i);
            if (jSONObjectOptJSONObject != null) {
                arrayList.add(historyFromJson(jSONObjectOptJSONObject));
            }
        }
        Collections.reverse(arrayList);
        return arrayList;
    }

    public synchronized List<RecognitionItem> getRecognitions() {
        ArrayList arrayList;
        JSONArray array = readArray(KEY_RECOGNITIONS);
        arrayList = new ArrayList();
        for (int i = 0; i < array.length(); i++) {
            JSONObject jSONObjectOptJSONObject = array.optJSONObject(i);
            if (jSONObjectOptJSONObject != null) {
                arrayList.add(recognitionFromJson(jSONObjectOptJSONObject));
            }
        }
        Collections.reverse(arrayList);
        return arrayList;
    }
}
