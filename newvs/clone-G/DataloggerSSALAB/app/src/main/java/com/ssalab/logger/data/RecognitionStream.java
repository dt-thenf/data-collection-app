package com.ssalab.logger.data;

/* JADX INFO: loaded from: classes8.dex */
public final class RecognitionStream {
    private boolean active;
    private int source;
    private final ActivityStateFilter filter = new ActivityStateFilter();
    private String emittedLabel = "";
    private long emittedAt = -1;
    private long preferredAt = -1;

    private RecognitionResult acceptFiltered(String str, float f, long j, boolean z, boolean z2) {
        RecognitionResult recognitionResultUpdateWithoutConfidence;
        String strNormalize = ActivityStateFilter.normalize(str);
        if (strNormalize.isEmpty()) {
            return null;
        }
        if (z2) {
            recognitionResultUpdateWithoutConfidence = this.filter.updateConfirmed(strNormalize, f, j);
        } else {
            ActivityStateFilter activityStateFilter = this.filter;
            recognitionResultUpdateWithoutConfidence = z ? activityStateFilter.updateWithoutConfidence(strNormalize, j) : activityStateFilter.update(strNormalize, f, j);
        }
        if (recognitionResultUpdateWithoutConfidence.label.equals(this.emittedLabel) && j - this.emittedAt < 100) {
            return null;
        }
        this.emittedLabel = recognitionResultUpdateWithoutConfidence.label;
        this.emittedAt = j;
        return recognitionResultUpdateWithoutConfidence;
    }

    public RecognitionResult accept(String str, long j) {
        int i;
        String strSubstring;
        if (!this.active || str == null) {
            return null;
        }
        float f = -1.0f;
        boolean zStartsWith = str.startsWith("PREDICT_STABLE:");
        if (zStartsWith || str.startsWith("PREDICT:")) {
            int i2 = zStartsWith ? 4 : 3;
            String[] strArrSplit = str.substring(zStartsWith ? 15 : 8).split(",", -1);
            if (zStartsWith && strArrSplit.length != 2) {
                return null;
            }
            String str2 = strArrSplit.length > 0 ? strArrSplit[0] : "";
            if (strArrSplit.length == 2) {
                try {
                    f = Float.parseFloat(strArrSplit[1].trim());
                } catch (NumberFormatException e) {
                    if (zStartsWith) {
                        return null;
                    }
                }
            }
            i = i2;
            strSubstring = str2;
        } else {
            if (!str.startsWith("ACTION:")) {
                ImuSample imuSample = ImuSample.parse(str);
                if (imuSample == null) {
                    return null;
                }
                return acceptImuLabel(imuSample.label, j);
            }
            i = 2;
            strSubstring = str.substring(7);
        }
        if (zStartsWith && f != -1.0f && !RecognitionResult.validPercent(f)) {
            return null;
        }
        String strNormalize = ActivityStateFilter.normalize(strSubstring);
        if (strNormalize.isEmpty() || (i < this.source && j - this.preferredAt < 1200)) {
            return null;
        }
        this.preferredAt = j;
        this.source = i;
        return acceptFiltered(strNormalize, f, j, i < 3, zStartsWith);
    }

    public RecognitionResult acceptImuLabel(String str, long j) {
        if (this.active) {
            if (this.source <= 1 || j - this.preferredAt >= 1200) {
                if (str != null) {
                    if (!str.isEmpty()) {
                        this.source = 1;
                        return acceptFiltered(str, -1.0f, j, true, false);
                    }
                }
            }
            return null;
        }
        return null;
    }

    public void start() {
        this.active = true;
        this.source = 0;
        this.preferredAt = -1L;
        this.emittedLabel = "";
        this.emittedAt = -1L;
        this.filter.reset();
    }

    public void stop() {
        this.active = false;
        this.source = 0;
        this.preferredAt = -1L;
        this.emittedLabel = "";
        this.emittedAt = -1L;
        this.filter.reset();
    }
}
