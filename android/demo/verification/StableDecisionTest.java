package com.ssalab.logger.data;
public final class StableDecisionTest {
    static int checks;
    static void ok(boolean condition,String why){checks++;if(!condition)throw new AssertionError(why);}
    static String label(RecognitionResult r){return r == null ? "null" : r.label;}
    public static void main(String[] args){
        RecognitionStream s=new RecognitionStream();s.start();
        ok(label(s.accept("PREDICT_STABLE:Standing,93",0)).equals("Standing"),"confirmed packet has no second gate");
        ok(label(s.accept("PREDICT_STABLE:Transition,-1",300)).equals("Transition"),"pending state stays Transition");
        ok(label(s.accept("PREDICT_STABLE:Sitting,89",600)).equals("Sitting"),"next confirmed state arrives directly");
        ok(label(s.accept("PREDICT_STABLE:Falling,90",900)).equals("Falling"),"fall confirmed on firmware");
        ok(label(s.accept("PREDICT_STABLE:Lying,96",1200)).equals("Lying"),"confirmed Lying replaces the device's completed fall state");
        ok(label(s.accept("PREDICT_STABLE:Lying,96",2400)).equals("Lying"),"confirmed Lying remains Lying");
        ok(label(s.accept("PREDICT_STABLE:Transition,-1",2899)).equals("Transition"),"confirmed Transition replaces previous posture");
        ok(label(s.accept("PREDICT_STABLE:Lying,96",3000)).equals("Lying"),"new confirmed Lying arrives directly");
        ok(s.accept("PREDICT:Running,99",3100)==null,"raw packets cannot override preferred confirmed decisions");
        s.stop();ok(s.accept("PREDICT_STABLE:Falling,99",3300)==null,"late stopped packets rejected");
        s.start();ok(label(s.accept("PREDICT_STABLE:Walking,80",3400)).equals("Walking"),"new session clears old hold");
        s.accept("PREDICT_STABLE:Falling,93",3800);
        s.accept("PREDICT_STABLE:Transition,-1",5900);
        s.accept("PREDICT_STABLE:Falling,93",6200);
        ok(label(s.accept("PREDICT_STABLE:Lying,96",6500)).equals("Lying"),"a later confirmed posture is never overridden by phone fall hold");
        ActivityStateFilter f=new ActivityStateFilter();
        ok(label(f.update("Falling",99,0)).equals("Transition"),"one high-confidence fall does not confirm");
        ok(label(f.update("Falling",99,300)).equals("Falling"),"two fall packets confirm");
        f.update("Lying",95,600);f.update("Lying",95,900);
        ok(label(f.update("Lying",95,1200)).equals("Falling"),"legacy firmware holds fall");
        ok(label(f.update("Lying",95,2100)).equals("Falling"),"legacy hold before 2s");
        ok(label(f.update("Lying",95,2400)).equals("Lying"),"legacy release to stable Lying");
        s.start();s.accept("PREDICT:Walking,NaN",0);s.accept("PREDICT:Walking,NaN",400);
        ok(!label(s.accept("PREDICT:Walking,NaN",800)).equals("Walking"),"malformed confidence cannot become trusted legacy");
        System.out.println("Stable decision checks passed: "+checks);
    }
}
