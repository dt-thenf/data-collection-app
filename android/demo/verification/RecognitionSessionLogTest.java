package com.ssalab.logger.data;
import com.ssalab.logger.model.RecognizedAction;
import java.util.List;
public final class RecognitionSessionLogTest {
    static void ok(boolean b,String why) { if(!b)throw new AssertionError(why); }
    static RecognitionResult result(String label,float c,long t) {
        return new RecognitionResult(label,c,label,c,t,RecognitionResult.Reason.STABLE);
    }
    public static void main(String[] args) {
        RecognitionSessionLog log=new RecognitionSessionLog(); log.reset(1000);
        log.accept(result("Walking",90,1100)); log.accept(result("Walking",100,1200));
        log.accept(new RecognitionResult("Transition",-1,"Running",99,1300,RecognitionResult.Reason.CONFIRMING));
        log.accept(result("Walking",95,1400)); log.accept(result("Jumping",-1,1500));
        log.accept(result("Climbing",80,1600)); log.accept(result("Walking",95,1700));
        List<RecognizedAction> rows=log.snapshot();
        ok(rows.size()==3,"Retain every confirmed activity, not only last");
        ok(rows.get(0).occurrences==2,"Count separated bouts, not individual predictions or uncertain frames");
        ok(rows.get(0).firstOffsetMs==100 && rows.get(0).lastOffsetMs==700,"Use relative monotonic times");
        ok(rows.get(0).averageConfidence()==95,"Average only measured confidence");
        ok(rows.get(1).averageConfidence()==-1,"Legacy values stay unknown");
        rows.get(0).occurrences=99;
        ok(log.snapshot().get(0).occurrences==2,"Save snapshots cannot mutate active session");
        log.accept(result("Falling",99,100)); ok(log.snapshot().size()==3,"Reject old session packets");
        log.reset(2000); ok(log.snapshot().isEmpty(),"New session clears previous actions");
        System.out.println("PASS: session action aggregation, counts, confidence, timestamps, snapshot isolation and reset");
    }
}
