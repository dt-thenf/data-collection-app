package com.ssalab.logger.model;

import com.ssalab.logger.ui.AppText;
import java.util.ArrayList;
import java.util.List;

/* JADX INFO: loaded from: classes7.dex */
public class RecognitionItem {
    public boolean detailsCaptured;
    public String id = "";
    public String action = AppText.t("Chưa nhận diện");
    public String startTime = "—";
    public String endTime = "—";
    public long durationMs = 0;
    public float confidence = -1.0f;
    public String endReason = "manual";
    public List<RecognizedAction> actions = new ArrayList();
}
