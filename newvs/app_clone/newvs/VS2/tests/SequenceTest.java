package com.ssalab.extra;
import java.util.*;
public class SequenceTest implements Sequence.Port {
    long t; int id; String name, result;
    List<String> calls=new ArrayList<>();
    Sequence q=new Sequence(this);
    int opened,closed;
    public boolean openSegment(){opened++;return true;}
    public boolean closeSegment(){closed++;return true;}
    public void stopSpeaking(){}
    public long now(){return t;}
    public void speak(String n,int i){name=n;id=i;}
    int beeps;
    boolean sound=true;
    public boolean beep(){beeps++;return sound;}
    public boolean send(String p,String c){calls.add(p+":"+c);return true;}
    public void event(String a,String b){}
    public void finish(String reason){result=reason;}
    void start(){start(10);}
    void start(double duration){
        calls.clear();beeps=0;t=0;result=null;
        q.begin(Arrays.asList(new Sequence.Step("Walking","Đi bộ",duration),new Sequence.Step("Sitting","Ngồi",5)),Arrays.asList("A","B"),50);
    }
    void record(){
        q.spoken(id,true);
        for(String p:q.team)q.message(p,"DATASET:RECORD,Walking");
    }
    void saved(){
        for(String p:q.team)q.message(p,"DATASET:SAVED,file");
    }
    void testQueue() {
        Sequence.Segment a = new Sequence.Segment("A",100,Collections.singletonList(
                new Sequence.Step("Walking","Đi bộ",6.7)));
        Sequence.Segment b = new Sequence.Segment("B",50,Arrays.asList(
                new Sequence.Step("Sitting","Ngồi",3.4),
                new Sequence.Step("Standing","Đứng",6)));
        q.beginQueue(Arrays.asList(a,b),Arrays.asList("A","B"));
        record();
        assert calls.get(0).equals("A:DATASET,Walking,100");
        assert q.segmentIndex==0 && q.localStep()==1 && q.nextWake()==3700;
        t=3700;q.tick();assert name.equals("Ngồi");
        q.spoken(id,true);
        t=6700;q.tick();
        q.message("A","DATASET:SAVED,file");
        assert q.segment()==a && calls.size()==4;
        q.message("B","DATASET:SAVED,file");
        assert q.segment()==b && q.localStep()==1 && q.index==1;
        assert calls.get(4).equals("A:DATASET,Sitting,50");
        for(String peer:q.team)q.message(peer,"DATASET:RECORD,Sitting");
        assert beeps==2 && q.deadline==10100;
        t=7100;q.tick();assert name.equals("Đứng");
        q.spoken(id,true);
        t=10100;q.tick();
        assert calls.get(6).equals("A:DATASET_LABEL,Standing");
        assert q.segment()==b && q.localStep()==2;
        for(String peer:q.team)q.message(peer,"DATASET:RECORD,Standing");
        t=16100;q.tick();saved();
        assert beeps==3 && !q.busy() && result==null && calls.size()==10 && opened==2 && closed==1;
        System.out.println("PASS: queue, rate switch, preview, local step, save barrier, completion");
    }
    void test(){
        start(); assert calls.isEmpty()&&name.equals("Đi bộ");
        int first=id;q.spoken(first-1,true);assert calls.isEmpty();
        q.spoken(first,true);assert calls.equals(Arrays.asList("A:DATASET,Walking,50","B:DATASET,Walking,50"));
        q.message("A","DATASET:RECORD,Walking");t=500;q.tick();assert q.phase==Sequence.Phase.START;
        assert beeps==0;
        q.message("B","DATASET:RECORD,Walking");assert beeps==1&&q.nextWake()==7500;
        t=7499;q.tick();assert id==first;
        t++;q.tick();assert id==first+1&&name.equals("Ngồi")&&q.current().code.equals("Walking");
        assert q.phase==Sequence.Phase.RECORD&&calls.size()==2&&beeps==1;
        q.spoken(first,false);q.spoken(id,true);q.spoken(id,false);
        t=10499;q.tick();assert calls.size()==2&&id==first+1&&beeps==1;
        t++;q.tick();
        assert calls.subList(2,4).equals(Arrays.asList("A:DATASET_LABEL,Sitting","B:DATASET_LABEL,Sitting"));
        assert q.recording.get("B")==0;
        q.message("B","DATASET:PAUSE,Sitting");
        assert !q.recording.containsKey("B") && q.recording.get("A")==0;
        q.message("A","DATASET:PAUSE,Sitting");
        q.message("B","DATASET:RECORD,Sitting");assert beeps==1 && q.recording.get("B")==1;
        t+=1000;q.message("A","DATASET:RECORD,Sitting");assert beeps==2&&q.start==t;
        q.message("A","DATASET:RECORD,Sitting");assert beeps==2;
        t+=5000;q.tick();saved();
        assert calls.size()==6&&!q.busy()&&result==null&&beeps==2&&id==first+1;
        for(double duration:new double[]{0.1,0.5,2.1,4.6}){
            start(duration);record();
            long end=Math.round(duration*1000);
            assert q.deadline==end;
            t=q.nextWake();q.tick();q.spoken(id,true);
            t=end-1;q.tick();assert q.phase==Sequence.Phase.RECORD;
            t=end;q.tick();assert q.phase==Sequence.Phase.START;
            q.abort("cancel");saved();
        }
        start(1);record();int before=id;t=249;q.tick();assert id==before;
        t++;q.tick();assert id==before+1&&q.speaking;
        t=1000;q.tick();assert calls.size()==2&&beeps==1&&q.phase==Sequence.Phase.RECORD;
        q.spoken(id,true);assert calls.size()==4&&beeps==1;
        q.abort("cancel");saved();assert beeps==1;
        start();record();t=7000;q.tick();q.spoken(id,false);saved();assert result!=null&&beeps==1&&!q.busy();
        start();sound=false;record();saved();assert result.contains("bíp")&&!q.busy();sound=true;
        start();record();t=7000;q.tick();q.abort("cancel");q.spoken(id,true);saved();assert beeps==1&&!q.busy();
        start();q.spoken(id,false);assert !q.busy()&&calls.isEmpty()&&result!=null;
        start();q.spoken(id,true);q.message("A","DATASET:RECORD,Walking");t+=10000;q.tick();
        assert calls.size()==4;t+=12000;q.tick();assert !q.busy()&&result.contains("kiểm tra");
        start();q.spoken(id,true);q.message("B","DATASET:RECORD,Sitting"); assert calls.size()==4;
        t+=12000;q.tick();assert !q.busy();
        start();q.spoken(id,true);q.abort("disconnect");assert calls.contains("A:STOP")&&calls.contains("B:STOP");
        System.out.println("PASS: 3s preview, 1s/2s steps, beep after both ACKs, save barrier, stale callbacks, voice and beep failures, cancellation, timeout, wrong label, disconnect");
    }
    void testStairs(){
        Sequence.Step up=new Sequence.Step("UpStair","Lên cầu thang",5);
        Sequence.Step down=new Sequence.Step("DownStair","Xuống cầu thang",4);
        Sequence.Step stand=new Sequence.Step("Standing","Đứng",3);
        q.begin(Arrays.asList(up,stand,stand,down),Arrays.asList("A","B"),100);
        q.spoken(id,true);
        t=60000;q.tick();
        assert q.phase==Sequence.Phase.READY && opened==0 && calls.isEmpty();
        q.press();q.press();assert calls.size()==2 && opened==1;
        for(String peer:q.team)q.message(peer,"DATASET:RECORD,UpStair");
        t+=30000;q.tick();q.spoken(id,true);
        t+=30000;q.tick();assert q.index==0 && q.canPress();
        q.press();q.press();assert calls.size()==4;
        for(String peer:q.team)q.message(peer,"DATASET:RECORD,Standing");
        t+=250;q.tick();q.spoken(id,true);t+=2750;q.tick();
        assert q.index==2 && q.canPress() && calls.size()==4;
        t+=500;q.press();q.spoken(id,true);
        assert calls.get(4).equals("A:DATASET_LABEL,DownStair");
        for(String peer:q.team)q.message(peer,"DATASET:RECORD,DownStair");
        t+=200000;q.tick();assert q.canPress() && calls.size()==6;
        q.press();saved();
        assert !q.busy() && result==null && calls.size()==8;
        System.out.println("PASS: manual first and last stairs, long holds, repeated labels, early and double press");
    }
    void testRemoteMode() {
        calls.clear(); beeps = 0; t = 0; result = null; opened = 0; closed = 0;
        sound = false; // Beep is NOT used in remoteMode!
        Sequence.Segment s1 = new Sequence.Segment("S1", 100, Arrays.asList(
                new Sequence.Step("Standing", "Đứng", 10),
                new Sequence.Step("SittingDown", "Ngồi xuống", 4),
                new Sequence.Step("Sitting", "Ngồi", 10)));
        Sequence.Segment s2 = new Sequence.Segment("S2", 50, Arrays.asList(
                new Sequence.Step("Lying", "Nằm", 5),
                new Sequence.Step("Rising", "Ngồi dậy", 4)));
        q.beginQueue(Arrays.asList(s1, s2), Arrays.asList("A", "B"), true);
        assert q.phase == Sequence.Phase.SPEAK && name.equals("Đứng");
        q.spoken(id, true);
        assert q.phase == Sequence.Phase.READY && q.canPress() && calls.isEmpty();
        t = 120000; q.tick();
        assert q.phase == Sequence.Phase.READY && calls.isEmpty(); // No timeout in READY!
        q.press();
        assert q.phase == Sequence.Phase.START && calls.get(0).equals("A:DATASET,Standing,100");
        for (String peer : q.team) q.message(peer, "DATASET:RECORD,Standing");
        assert q.phase == Sequence.Phase.RECORD && beeps == 0 && q.deadline == Long.MAX_VALUE;
        q.tick();
        assert q.speaking && name.equals("Tiếp theo, Ngồi xuống") && q.nextWake() == q.speechDeadline;
        // Hardware bounce < 300ms must be ignored
        t += 150; q.press();
        assert q.index == 0 && q.phase == Sequence.Phase.RECORD;
        // Pressing button interrupts TTS and switches immediately
        t += 200; q.press();
        assert !q.speaking && q.index == 1 && q.phase == Sequence.Phase.START;
        assert calls.get(2).equals("A:DATASET_LABEL,SittingDown");
        for (String peer : q.team) q.message(peer, "DATASET:RECORD,SittingDown");
        q.tick();
        assert name.equals("Tiếp theo, Ngồi");
        q.spoken(id, true);
        assert q.nextWake() == Long.MAX_VALUE;
        t += 500000; q.tick(); // Unlimited duration without timer advance!
        assert q.index == 1 && q.phase == Sequence.Phase.RECORD;
        q.press();
        for (String peer : q.team) q.message(peer, "DATASET:RECORD,Sitting");
        q.tick();
        assert q.lastInPlan() && !q.speaking && q.buttonText().contains("Lưu");
        t += 400; q.press();
        assert q.phase == Sequence.Phase.SAVE;
        saved();
        assert q.segmentIndex == 1 && q.phase == Sequence.Phase.SPEAK && name.equals("Nằm");
        q.spoken(id, true);
        assert q.phase == Sequence.Phase.READY && q.canPress();
        q.press();
        assert calls.contains("A:DATASET,Lying,50");
        for (String peer : q.team) q.message(peer, "DATASET:RECORD,Lying");
        q.tick();
        assert name.equals("Tiếp theo, Ngồi dậy");
        q.spoken(id, true);
        t += 400; q.press();
        for (String peer : q.team) q.message(peer, "DATASET:RECORD,Rising");
        q.tick();
        t += 400; q.press();
        saved();
        assert !q.busy() && result == null && beeps == 0 && opened == 2 && closed == 1;
        sound = true;
        System.out.println("PASS: ESP remote mode (no timer, no beep, cue-before-press, bounce guard, queue)");
    }

    static List<String> codes(List<Sequence.Step> list) {
        List<String> out = new ArrayList<>();
        for (Sequence.Step s : list) out.add(s.code);
        return out;
    }

    void testTransitions() {
        List<String> all = Arrays.asList(
                "Standing", "Walking", "Jogging", "Jumping", "WalkStoop",
                "Climbing", "UpStair", "DownStair", "StandUp",
                "Sitting", "SittingDown", "Rising",
                "Lying", "LyingDown", "Falling",
                "Crawling", "Slithering"
        );
        for (String a : all) {
            for (String b : all) {
                List<Sequence.Step> input = Arrays.asList(
                        new Sequence.Step(a, PlanTransitions.label(a, null), 5),
                        new Sequence.Step(b, PlanTransitions.label(b, null), 5));
                PlanTransitions.Result first = PlanTransitions.normalize(input, null);
                PlanTransitions.Result second = PlanTransitions.normalize(first.steps, null);
                if (second.inserted != 0) {
                    throw new AssertionError("Not idempotent for " + a + " -> " + b + ": " + codes(first.steps) + " -> " + codes(second.steps));
                }
            }
        }
        assert codes(PlanTransitions.normalize(Collections.singletonList(new Sequence.Step("Sitting", "Ngồi", 5)), null).steps)
                .equals(Arrays.asList("SittingDown", "Sitting"));
        assert codes(PlanTransitions.normalize(Arrays.asList(
                new Sequence.Step("Standing", "Đứng", 5),
                new Sequence.Step("Sitting", "Ngồi", 5)), null).steps)
                .equals(Arrays.asList("Standing", "SittingDown", "Sitting"));
        assert codes(PlanTransitions.normalize(Arrays.asList(
                new Sequence.Step("Sitting", "Ngồi", 5),
                new Sequence.Step("Standing", "Đứng", 5)), null).steps)
                .equals(Arrays.asList("SittingDown", "Sitting", "StandUp", "Standing"));
        assert codes(PlanTransitions.normalize(Arrays.asList(
                new Sequence.Step("Sitting", "Ngồi", 5),
                new Sequence.Step("Lying", "Nằm", 5)), null).steps)
                .equals(Arrays.asList("SittingDown", "Sitting", "LyingDown", "Lying"));
        assert codes(PlanTransitions.normalize(Arrays.asList(
                new Sequence.Step("Standing", "Đứng", 5),
                new Sequence.Step("Sitting", "Ngồi", 5),
                new Sequence.Step("Lying", "Nằm", 5)), null).steps)
                .equals(Arrays.asList("Standing", "SittingDown", "Sitting", "LyingDown", "Lying"));
        assert codes(PlanTransitions.normalize(Arrays.asList(
                new Sequence.Step("Lying", "Nằm", 5),
                new Sequence.Step("Standing", "Đứng", 5)), null).steps)
                .equals(Arrays.asList("Lying", "Rising", "Sitting", "StandUp", "Standing"));
        assert codes(PlanTransitions.normalize(Arrays.asList(
                new Sequence.Step("Lying", "Nằm", 5),
                new Sequence.Step("Walking", "Đi bộ", 5)), null).steps)
                .equals(Arrays.asList("Lying", "Rising", "Sitting", "StandUp", "Standing", "Walking"));
        assert codes(PlanTransitions.normalize(Arrays.asList(
                new Sequence.Step("Crawling", "Bò thấp", 5),
                new Sequence.Step("Slithering", "Bò trườn", 5)), null).steps)
                .equals(Arrays.asList("Crawling", "LyingDown", "Slithering"));
        assert codes(PlanTransitions.normalize(Arrays.asList(
                new Sequence.Step("Standing", "Đứng", 5),
                new Sequence.Step("Slithering", "Bò trườn", 5)), null).steps)
                .equals(Arrays.asList("Standing", "SittingDown", "Sitting", "LyingDown", "Slithering"));
        System.out.println("PASS: PlanTransitions exhaustive 17x17 idempotence & posture rules");
    }

    void testDataset(String file) throws Exception {
        List<Sequence.Segment> queue=new ArrayList<>();
        for(String line:java.nio.file.Files.readAllLines(java.nio.file.Paths.get(file))){
            List<Sequence.Step> steps=new ArrayList<>();
            for(String field:line.split(" ")){
                String[] parts=field.split(":");
                steps.add(new Sequence.Step(parts[0],parts[0],Double.parseDouble(parts[1])));
            }
            queue.add(new Sequence.Segment("KB"+(queue.size()+1),100,steps));
        }
        q.beginQueue(queue,Arrays.asList("A","B"));
        int presses=0;
        while(q.busy()){
            assert result==null && t<20000000;
            if(q.speaking){q.spoken(id,true);continue;}
            switch(q.phase){
                case START:
                    String code=q.current().code;
                    if(q.localStep()>1){
                        for(String peer:q.team)q.message(peer,"DATASET:PAUSE,"+code);
                        t+=1000;
                    }
                    for(String peer:q.team)q.message(peer,"DATASET:RECORD,"+code);
                    break;
                case RECORD:
                    t=q.nextWake();
                    if(t==Long.MAX_VALUE){
                        t=q.deadline+45000;
                        int at=q.index;
                        q.tick();
                        assert q.index==at && q.canPress() && q.recording.size()==2;
                        q.press();
                        presses++;
                    }else q.tick();
                    break;
                case SAVE:
                    q.message("A","DATASET:SAVED,a.txt");
                    assert q.phase==Sequence.Phase.SAVE;
                    q.message("B","DATASET:SAVED,b.txt");
                    break;
                default:throw new AssertionError(q.phase);
            }
        }
        assert opened==15 && closed==14 && beeps==401 && presses==64 && result==null;
        for(String peer:q.team){
            int starts=0, switches=0, stops=0;
            for(String call:calls){
                if(call.startsWith(peer+":DATASET,"))starts++;
                if(call.startsWith(peer+":DATASET_LABEL,"))switches++;
                if(call.equals(peer+":STOP"))stops++;
            }
            assert starts==15 && switches==386 && stops==15;
            System.out.println(peer+" PASS: "+starts+" files, "+switches+" switches, "+stops+" STOP, "+presses+" manual presses");
        }
    }
    public static void main(String[] args) throws Exception{
        new SequenceTest().testQueue();
        new SequenceTest().test();
        new SequenceTest().testStairs();
        new SequenceTest().testRemoteMode();
        new SequenceTest().testTransitions();
        if(args.length>0)new SequenceTest().testDataset(args[0]);
    }
}
