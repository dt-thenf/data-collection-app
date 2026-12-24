package com.ssalab.logger.data;

/** Main-thread session decoder. Fresh PREDICT packets take priority; stale sources yield to available packets. */
public final class RecognitionStream {
    private final ActivityStateFilter filter=new ActivityStateFilter();
    private String emittedLabel="";
    private long emittedAt=-1;
    private boolean active;
    private int source;
    private long preferredAt = -1;
    public void start() { active = true; source = 0; preferredAt = -1; emittedLabel=""; emittedAt=-1; filter.reset(); }
    public void stop() { active = false; source = 0; preferredAt = -1; emittedLabel=""; emittedAt=-1; filter.reset(); }

    public RecognitionResult acceptImuLabel(String label, long now) {
        if (!active || (source > 1 && now-preferredAt < 1200) || label == null || label.isEmpty()) return null;
        source = 1;
        return acceptFiltered(label, -1, now, true, false);
    }

    private RecognitionResult acceptFiltered(String label, float confidence, long now, boolean legacy, boolean confirmed) {
        String normalized = ActivityStateFilter.normalize(label);
        if (normalized.isEmpty()) return null;
        RecognitionResult result = confirmed ? filter.updateConfirmed(normalized,confidence,now)
                : legacy ? filter.updateWithoutConfidence(normalized,now) : filter.update(normalized,confidence,now);
        if (result.label.equals(emittedLabel) && now-emittedAt<100) return null;
        emittedLabel=result.label; emittedAt=now;
        return result;
    }

    public RecognitionResult accept(String message, long now) {
        if (!active || message == null) return null;
        String label;
        float confidence = -1;
        int nextSource;
        boolean confirmed = message.startsWith("PREDICT_STABLE:");
        if (confirmed || message.startsWith("PREDICT:")) {
            nextSource = confirmed ? 4 : 3;
            String[] fields = message.substring(confirmed ? 15 : 8).split(",", -1);
            if (confirmed && fields.length != 2) return null;
            label = fields.length > 0 ? fields[0] : "";
            if (fields.length == 2) {
                try { confidence = Float.parseFloat(fields[1].trim()); }
                catch (NumberFormatException ignored) { if (confirmed) return null; }
            }
        } else if (message.startsWith("ACTION:")) {
            nextSource = 2;
            label = message.substring(7);
        } else {
            ImuSample sample = ImuSample.parse(message);
            return sample == null ? null : acceptImuLabel(sample.label, now);
        }
        if (confirmed && !(confidence == -1 || RecognitionResult.validPercent(confidence))) return null;
        label = ActivityStateFilter.normalize(label);
        if (label.isEmpty() || (nextSource < source && now-preferredAt < 1200)) return null;
        preferredAt = now;
        source = nextSource;
        return acceptFiltered(label, confidence, now, nextSource < 3, confirmed);
    }
}
