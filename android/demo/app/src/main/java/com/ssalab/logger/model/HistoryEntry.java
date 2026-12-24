package com.ssalab.logger.model;

public class HistoryEntry {
    public String collectionActions = "";
    public String localDataKey = "";
    public static final String TYPE_COLLECTION = "COLLECTION";
    public static final String TYPE_RECOGNITION = "RECOGNITION";

    public String id = "";
    public String type = TYPE_COLLECTION;
    public String title = com.ssalab.logger.ui.AppText.t("Không rõ");
    public String startTime = "—";
    public String endTime = "—";

    // Thu dữ liệu
    public long samples = 0;
    public String fileName = "—";
    public int targetHz = 0;
    public float actualHz = 0f;
    public long missedSamples = 0;
    public long duplicateSamples = 0;

    // Nhận diện
    public long durationMs = 0;
    public float confidence = -1f;
    public String endReason = "manual";
    public boolean detailsCaptured;
    public java.util.List<RecognizedAction> actions = new java.util.ArrayList<>();

    public long sortTimeMs = 0L;

    public HistoryEntry() {}
}
