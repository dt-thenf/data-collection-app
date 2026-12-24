package com.ssalab.logger.ui.history;

import com.ssalab.logger.model.RecognitionItem;
import com.ssalab.logger.model.RecognizedAction;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Clock times for recorded activity intervals; older sessions retain elapsed-time markers. */
public final class RecognitionTimeFormatter {
    private RecognitionTimeFormatter() {}

    public static String intervals(RecognitionItem session, RecognizedAction action) {
        if (action.intervals.isEmpty()) {
            if (action.occurrences <= 0) return com.ssalab.logger.ui.AppText.t("Chưa có mốc thời gian");
            return com.ssalab.logger.ui.AppText.t("Mốc đầu → cuối: ") + elapsed(action.firstOffsetMs) + " → " + elapsed(action.lastOffsetMs)
                    + com.ssalab.logger.ui.AppText.t(" (từ đầu phiên)");
        }
        Date startDate;
        try {
            startDate = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).parse(session.startTime);
        } catch (Exception ignored) {
            startDate = null;
        }
        SimpleDateFormat clock=new SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault());
        StringBuilder times=new StringBuilder();
        for (int i=0;i<action.intervals.size();i++) {
            RecognizedAction.Occurrence occurrence=action.intervals.get(i);
            if (i>0) times.append('\n');
            times.append(com.ssalab.logger.ui.AppText.t("Lần ")).append(i+1).append(": ");
            if (startDate==null) {
                times.append(elapsed(occurrence.startOffsetMs)).append(" → ")
                        .append(elapsed(occurrence.endOffsetMs)).append(com.ssalab.logger.ui.AppText.t(" (từ đầu phiên)"));
            } else {
                times.append(clock.format(new Date(startDate.getTime()+occurrence.startOffsetMs)))
                        .append(" → ")
                        .append(clock.format(new Date(startDate.getTime()+occurrence.endOffsetMs)));
            }
        }
        return times.toString();
    }

    public static String occurrence(RecognitionItem session, RecognizedAction.Occurrence interval) {
        Date started;
        try {
            started=new SimpleDateFormat("dd/MM/yyyy HH:mm:ss",Locale.getDefault()).parse(session.startTime);
        } catch (Exception ignored) {
            started=null;
        }
        if (started==null) return elapsed(interval.startOffsetMs)+" → "+elapsed(interval.endOffsetMs)+com.ssalab.logger.ui.AppText.t(" (từ đầu phiên)");
        SimpleDateFormat clock=new SimpleDateFormat("dd/MM HH:mm:ss",Locale.getDefault());
        return clock.format(new Date(started.getTime()+interval.startOffsetMs))+" →\n"
                +clock.format(new Date(started.getTime()+interval.endOffsetMs));
    }

    public static String occurrenceStart(RecognitionItem session, RecognizedAction.Occurrence interval) {
        String span=occurrence(session,interval);
        int arrow=span.indexOf(" →");
        return arrow<0 ? span : span.substring(0,arrow);
    }

    /** A short clock range for a fixed-width dashboard tile. */
    public static String compactOccurrence(RecognitionItem session, RecognizedAction.Occurrence interval) {
        Date started;
        try {
            started=new SimpleDateFormat("dd/MM/yyyy HH:mm:ss",Locale.getDefault()).parse(session.startTime);
        } catch (Exception ignored) { started=null; }
        if (started==null) return elapsed(interval.startOffsetMs)+" – "+elapsed(interval.endOffsetMs);
        Date first=new Date(started.getTime()+interval.startOffsetMs);
        Date last=new Date(started.getTime()+interval.endOffsetMs);
        SimpleDateFormat day=new SimpleDateFormat("dd/MM/yyyy",Locale.getDefault());
        SimpleDateFormat clock=new SimpleDateFormat("HH:mm:ss",Locale.getDefault());
        if (day.format(first).equals(day.format(last)))
            return clock.format(first)+" – "+clock.format(last);
        return new SimpleDateFormat("dd/MM HH:mm",Locale.getDefault()).format(first)
                +" – "+new SimpleDateFormat("dd/MM HH:mm",Locale.getDefault()).format(last);
    }

    public static String compactStart(RecognitionItem session, RecognizedAction.Occurrence interval) {
        String range=compactOccurrence(session,interval);
        int separator=range.indexOf(" – ");
        return separator<0 ? range : range.substring(0,separator);
    }

    private static String elapsed(long ms) {
        long sec=Math.max(0,ms)/1000;
        return sec>=3600
                ? String.format(Locale.getDefault(),"%02d:%02d:%02d",sec/3600,sec/60%60,sec%60)
                : String.format(Locale.getDefault(),"%02d:%02d",sec/60,sec%60);
    }
}
