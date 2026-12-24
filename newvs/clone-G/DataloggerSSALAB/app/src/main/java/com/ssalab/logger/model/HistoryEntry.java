package com.ssalab.logger.model;

import com.ssalab.logger.ui.AppText;
import java.util.ArrayList;
import java.util.List;

/* JADX INFO: loaded from: classes7.dex */
public class HistoryEntry {
    public static final String TYPE_COLLECTION = "COLLECTION";
    public static final String TYPE_RECOGNITION = "RECOGNITION";
    public boolean detailsCaptured;
    public String collectionActions = "";
    public String localDataKey = "";
    public String id = "";
    public String type = TYPE_COLLECTION;
    public String title = AppText.t("Không rõ");
    public String startTime = "—";
    public String endTime = "—";
    public long samples = 0;
    public String fileName = "—";
    public int targetHz = 0;
    public float actualHz = 0.0f;
    public long missedSamples = 0;
    public long duplicateSamples = 0;
    public long durationMs = 0;
    public float confidence = -1.0f;
    public String endReason = "manual";
    public List<RecognizedAction> actions = new ArrayList();
    public long sortTimeMs = 0;
}
