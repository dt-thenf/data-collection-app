package com.ssalab.logger.data;

/** Pure row encoder; gaps use monotonic packet arrival times, labels are manually selected. */
public final class MergedSampleEncoder {
    private String label;
    private long origin,resumeAt;
    private int segment;
    public void begin(String label,long now){this.label=label;origin=resumeAt=now;segment=1;}
    public void switchTo(String next,long now){
        if(next.equals(label))return;
        label=next;segment++;resumeAt=now+1000;
    }
    public String encode(ImuSample s,long receivedAt){
        if(label==null||receivedAt<resumeAt)return "";
        return Math.max(0,receivedAt-origin)+","+s.ax+","+s.ay+","+s.az+","+s.gx+","+s.gy+","+s.gz+","+label+","+segment+","+
                (Double.isNaN(s.deviceTimeMs)?"":Double.toString(s.deviceTimeMs))+"\n";
    }
}
