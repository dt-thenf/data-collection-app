package com.ssalab.logger.data;

import com.ssalab.logger.model.RecognizedAction;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;

/* JADX INFO: loaded from: classes8.dex */
public final class RecognitionSessionLog {
    private long origin;
    private final LinkedHashMap<String, RecognizedAction> actions = new LinkedHashMap<>();
    private long lastAt = -1;
    private String previous = "";

    public void accept(RecognitionResult recognitionResult) {
        if (recognitionResult == null || recognitionResult.receivedAtMs < this.origin || recognitionResult.receivedAtMs < this.lastAt || !ActivityStateFilter.isCollectable(recognitionResult.label)) {
            return;
        }
        if (recognitionResult.reason == RecognitionResult.Reason.STABLE || recognitionResult.reason == RecognitionResult.Reason.FALL_HELD) {
            RecognizedAction recognizedAction = this.actions.get(recognitionResult.label);
            if (recognizedAction == null) {
                recognizedAction = new RecognizedAction();
                recognizedAction.label = recognitionResult.label;
                recognizedAction.firstOffsetMs = recognitionResult.receivedAtMs - this.origin;
                this.actions.put(recognitionResult.label, recognizedAction);
            }
            long j = recognitionResult.receivedAtMs - this.origin;
            if (!this.previous.equals(recognitionResult.label) || (this.lastAt >= 0 && recognitionResult.receivedAtMs - this.lastAt > 4000)) {
                recognizedAction.occurrences++;
                recognizedAction.intervals.add(new RecognizedAction.Occurrence(j, j));
            } else if (!recognizedAction.intervals.isEmpty()) {
                recognizedAction.intervals.get(recognizedAction.intervals.size() - 1).endOffsetMs = j;
            }
            recognizedAction.lastOffsetMs = recognitionResult.receivedAtMs - this.origin;
            if (RecognitionResult.validPercent(recognitionResult.confidencePercent)) {
                recognizedAction.confidenceSum += (double) recognitionResult.confidencePercent;
                recognizedAction.confidenceCount++;
            }
            this.previous = recognitionResult.label;
            this.lastAt = recognitionResult.receivedAtMs;
        }
    }

    public void reset(long j) {
        this.actions.clear();
        this.origin = j;
        this.lastAt = -1L;
        this.previous = "";
    }

    public List<RecognizedAction> snapshot() {
        ArrayList arrayList = new ArrayList();
        Iterator<RecognizedAction> it = this.actions.values().iterator();
        while (it.hasNext()) {
            arrayList.add(it.next().copy());
        }
        return arrayList;
    }
}
