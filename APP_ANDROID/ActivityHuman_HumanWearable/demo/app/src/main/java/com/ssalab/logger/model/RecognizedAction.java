package com.ssalab.logger.model;

/** Aggregated confirmed activity within one recognition session. */
public final class RecognizedAction {
    public static final class Occurrence {
        public long startOffsetMs, endOffsetMs;
        public Occurrence(long startOffsetMs, long endOffsetMs) {
            this.startOffsetMs=startOffsetMs;
            this.endOffsetMs=endOffsetMs;
        }
    }
    public String label = "";
    public int occurrences;
    public long firstOffsetMs, lastOffsetMs;
    public double confidenceSum;
    public int confidenceCount;
    public java.util.List<Occurrence> intervals = new java.util.ArrayList<>();
    public float averageConfidence() { return confidenceCount == 0 ? -1 : (float)(confidenceSum / confidenceCount); }
    public RecognizedAction copy() {
        RecognizedAction c = new RecognizedAction();
        c.label=label; c.occurrences=occurrences; c.firstOffsetMs=firstOffsetMs; c.lastOffsetMs=lastOffsetMs;
        c.confidenceSum=confidenceSum; c.confidenceCount=confidenceCount;
        for (Occurrence interval:intervals)
            c.intervals.add(new Occurrence(interval.startOffsetMs, interval.endOffsetMs));
        return c;
    }
}
