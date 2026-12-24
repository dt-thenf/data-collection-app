package com.ssalab.logger.model;

public class RecognitionItem {
    public String id = "";
    public String action = com.ssalab.logger.ui.AppText.t("Chưa nhận diện");
    public String startTime = "—";
    public String endTime = "—";
    public long durationMs = 0;
    public float confidence = -1f;
    public String endReason = "manual";
    public boolean detailsCaptured;
    public java.util.List<RecognizedAction> actions = new java.util.ArrayList<>();

    public RecognitionItem() {}
}
