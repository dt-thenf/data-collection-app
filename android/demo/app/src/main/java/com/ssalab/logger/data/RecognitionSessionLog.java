package com.ssalab.logger.data;

import com.ssalab.logger.model.RecognizedAction;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/** Bounded to the activity catalogue; independent of Fragment visibility and rotation. */
public final class RecognitionSessionLog {
    private final LinkedHashMap<String, RecognizedAction> actions = new LinkedHashMap<>();
    private long origin, lastAt = -1;
    private String previous = "";
    public void reset(long now) { actions.clear(); origin=now; lastAt=-1; previous=""; }
    public void accept(RecognitionResult result) {
        if (result == null || result.receivedAtMs < origin || result.receivedAtMs < lastAt) return;
        // Uncertain/confirming frames do not split a continuous activity into extra occurrences.
        if (!ActivityStateFilter.isCollectable(result.label)) return;
        if (result.reason != RecognitionResult.Reason.STABLE && result.reason != RecognitionResult.Reason.FALL_HELD) return;
        RecognizedAction action = actions.get(result.label);
        if (action == null) { action=new RecognizedAction(); action.label=result.label;
            action.firstOffsetMs=result.receivedAtMs-origin; actions.put(result.label, action); }
        long offset=result.receivedAtMs-origin;
        if (!previous.equals(result.label) || (lastAt >= 0 && result.receivedAtMs-lastAt > 4000)) {
            action.occurrences++;
            action.intervals.add(new RecognizedAction.Occurrence(offset,offset));
        } else if (!action.intervals.isEmpty()) {
            action.intervals.get(action.intervals.size()-1).endOffsetMs=offset;
        }
        action.lastOffsetMs=result.receivedAtMs-origin;
        if (RecognitionResult.validPercent(result.confidencePercent)) {
            action.confidenceSum+=result.confidencePercent; action.confidenceCount++;
        }
        previous=result.label; lastAt=result.receivedAtMs;
    }
    public List<RecognizedAction> snapshot() {
        List<RecognizedAction> copy=new ArrayList<>();
        for (RecognizedAction action:actions.values()) copy.add(action.copy());
        return copy;
    }
}
