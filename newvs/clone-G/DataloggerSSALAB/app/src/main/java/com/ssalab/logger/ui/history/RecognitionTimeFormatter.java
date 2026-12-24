package com.ssalab.logger.ui.history;

import com.ssalab.logger.model.RecognitionItem;
import com.ssalab.logger.model.RecognizedAction;
import com.ssalab.logger.ui.AppText;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/* JADX INFO: loaded from: classes9.dex */
public final class RecognitionTimeFormatter {
    private RecognitionTimeFormatter() {
    }

    public static String compactOccurrence(RecognitionItem recognitionItem, RecognizedAction.Occurrence occurrence) {
        Date date;
        try {
            date = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).parse(recognitionItem.startTime);
        } catch (Exception e) {
            date = null;
        }
        if (date == null) {
            return elapsed(occurrence.startOffsetMs) + " – " + elapsed(occurrence.endOffsetMs);
        }
        Date date2 = new Date(date.getTime() + occurrence.startOffsetMs);
        Date date3 = new Date(date.getTime() + occurrence.endOffsetMs);
        SimpleDateFormat simpleDateFormat = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
        SimpleDateFormat simpleDateFormat2 = new SimpleDateFormat("HH:mm:ss", Locale.getDefault());
        return simpleDateFormat.format(date2).equals(simpleDateFormat.format(date3)) ? simpleDateFormat2.format(date2) + " – " + simpleDateFormat2.format(date3) : new SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(date2) + " – " + new SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(date3);
    }

    public static String compactStart(RecognitionItem recognitionItem, RecognizedAction.Occurrence occurrence) {
        String strCompactOccurrence = compactOccurrence(recognitionItem, occurrence);
        int iIndexOf = strCompactOccurrence.indexOf(" – ");
        return iIndexOf < 0 ? strCompactOccurrence : strCompactOccurrence.substring(0, iIndexOf);
    }

    private static String elapsed(long j) {
        long jMax = Math.max(0L, j) / 1000;
        return jMax >= 3600 ? String.format(Locale.getDefault(), "%02d:%02d:%02d", Long.valueOf(jMax / 3600), Long.valueOf((jMax / 60) % 60), Long.valueOf(jMax % 60)) : String.format(Locale.getDefault(), "%02d:%02d", Long.valueOf(jMax / 60), Long.valueOf(jMax % 60));
    }

    public static String intervals(RecognitionItem recognitionItem, RecognizedAction recognizedAction) {
        Date date;
        if (recognizedAction.intervals.isEmpty()) {
            return recognizedAction.occurrences <= 0 ? AppText.t("Chưa có mốc thời gian") : AppText.t("Mốc đầu → cuối: ") + elapsed(recognizedAction.firstOffsetMs) + " → " + elapsed(recognizedAction.lastOffsetMs) + AppText.t(" (từ đầu phiên)");
        }
        try {
            date = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).parse(recognitionItem.startTime);
        } catch (Exception e) {
            date = null;
        }
        SimpleDateFormat simpleDateFormat = new SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault());
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < recognizedAction.intervals.size(); i++) {
            RecognizedAction.Occurrence occurrence = recognizedAction.intervals.get(i);
            if (i > 0) {
                sb.append('\n');
            }
            sb.append(AppText.t("Lần ")).append(i + 1).append(": ");
            if (date == null) {
                sb.append(elapsed(occurrence.startOffsetMs)).append(" → ").append(elapsed(occurrence.endOffsetMs)).append(AppText.t(" (từ đầu phiên)"));
            } else {
                sb.append(simpleDateFormat.format(new Date(date.getTime() + occurrence.startOffsetMs))).append(" → ").append(simpleDateFormat.format(new Date(date.getTime() + occurrence.endOffsetMs)));
            }
        }
        return sb.toString();
    }

    public static String occurrence(RecognitionItem recognitionItem, RecognizedAction.Occurrence occurrence) {
        Date date;
        try {
            date = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).parse(recognitionItem.startTime);
        } catch (Exception e) {
            date = null;
        }
        if (date == null) {
            return elapsed(occurrence.startOffsetMs) + " → " + elapsed(occurrence.endOffsetMs) + AppText.t(" (từ đầu phiên)");
        }
        SimpleDateFormat simpleDateFormat = new SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault());
        return simpleDateFormat.format(new Date(date.getTime() + occurrence.startOffsetMs)) + " →\n" + simpleDateFormat.format(new Date(date.getTime() + occurrence.endOffsetMs));
    }

    public static String occurrenceStart(RecognitionItem recognitionItem, RecognizedAction.Occurrence occurrence) {
        String strOccurrence = occurrence(recognitionItem, occurrence);
        int iIndexOf = strOccurrence.indexOf(" →");
        return iIndexOf < 0 ? strOccurrence : strOccurrence.substring(0, iIndexOf);
    }
}
