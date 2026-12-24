package com.ssalab.logger.model;

import java.util.ArrayList;
import java.util.List;

/* JADX INFO: loaded from: classes7.dex */
public final class RecognizedAction {
    public int confidenceCount;
    public double confidenceSum;
    public long firstOffsetMs;
    public long lastOffsetMs;
    public int occurrences;
    public String label = "";
    public List<Occurrence> intervals = new ArrayList();

    public static final class Occurrence {
        public long endOffsetMs;
        public long startOffsetMs;

        public Occurrence(long j, long j2) {
            this.startOffsetMs = j;
            this.endOffsetMs = j2;
        }
    }

    public float averageConfidence() {
        if (this.confidenceCount == 0) {
            return -1.0f;
        }
        return (float) (this.confidenceSum / ((double) this.confidenceCount));
    }

    public RecognizedAction copy() {
        RecognizedAction recognizedAction = new RecognizedAction();
        recognizedAction.label = this.label;
        recognizedAction.occurrences = this.occurrences;
        recognizedAction.firstOffsetMs = this.firstOffsetMs;
        recognizedAction.lastOffsetMs = this.lastOffsetMs;
        recognizedAction.confidenceSum = this.confidenceSum;
        recognizedAction.confidenceCount = this.confidenceCount;
        for (Occurrence occurrence : this.intervals) {
            recognizedAction.intervals.add(new Occurrence(occurrence.startOffsetMs, occurrence.endOffsetMs));
        }
        return recognizedAction;
    }
}
