package com.ssalab.logger.model;

public class HistoryItem {
    public String collectionActions = "";
    public String localDataKey = "";
    public String id = "";
    public String label = com.ssalab.logger.ui.AppText.t("Không rõ");
    public String startTime = "—";
    public String endTime = "—";
    public long samples = 0;
    public String fileName = "—";
    public int targetHz = 100;
    public float actualHz = 0f;
    public long missedSamples = 0;
    public long duplicateSamples = 0;

    public HistoryItem() {}
}
