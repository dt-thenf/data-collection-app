package com.ssalab.extra;

import java.util.*;

// All events are serialized on the activity's main looper.
final class Sequence {
    static final class Step {
        final String code, vi;
        final long millis;
        boolean stairs() {
            return "UpStair".equals(code) || "DownStair".equals(code);
        }
        Step(String code,String vi,double seconds) {
            if(code==null || !code.matches("[A-Za-z][A-Za-z0-9_]{0,31}") ||
                vi==null || vi.trim().isEmpty() || !(seconds>=0.1 && seconds<=Integer.MAX_VALUE)) throw new IllegalArgumentException("Bước không hợp lệ");
            this.code=code; this.vi=vi.trim(); this.millis=Math.round(seconds*1000);
        }
    }
    static final class Segment {
        final String name;
        final int hz;
        final List<Step> items;
        Segment(String name, int hz, List<Step> items) {
            if (items.isEmpty() || (hz != 50 && hz != 100)) throw new IllegalArgumentException();
            this.name = name;
            this.hz = hz;
            this.items = new ArrayList<>(items);
        }
    }
    final List<Segment> segments = new ArrayList<>();
    int segmentIndex, segmentStart;
    Segment segment() { return segments.get(segmentIndex); }
    int localStep() { return index - segmentStart + 1; }

    static boolean manual(List<Step> items, int i) {
        return items.get(i).stairs() || (i+1 < items.size() && items.get(i+1).stairs());
    }
    enum Phase {IDLE, SPEAK, READY, START, RECORD, SAVE, ABORT}
    static final long LEAD_MS=3000;
    static final int BEEP_MS=180;
    interface Port {
        long now();
        void speak(String name,int ticket);
        void stopSpeaking();
        boolean beep();
        boolean openSegment();
        boolean closeSegment();
        boolean send(String id,String cmd);
        void event(String id,String message);
        void finish(String error);
    }
    final Port port;
    Phase phase=Phase.IDLE;
    int index,ticket;
    long deadline,start,speechDeadline;
    boolean announced,speaking,remoteMode;
    List<Step> steps;
    final Set<String> team=new LinkedHashSet<>(), pending=new HashSet<>(), active=new LinkedHashSet<>();
    // Notifications can arrive at different times on each GATT connection.
    final Map<String,Integer> recording = new HashMap<>();
    String error;
    Sequence(Port p){port=p;}
    boolean busy(){return phase!=Phase.IDLE;}
    Step current(){return steps.get(index);}
    boolean hasNext(){return index+1<steps.size();}
    boolean lastInPlan(){return localStep()==segment().items.size();}
    boolean manualStep(){return remoteMode || manual(segment().items,localStep()-1);}
    boolean canPress(){
        return phase==Phase.READY || (phase==Phase.RECORD && manualStep());
    }
    String buttonText(){
        if(phase==Phase.READY) return "Bắt đầu "+current().vi;
        if(lastInPlan()) {
            return hasNext() ? "Xong kịch bản · Lưu & sang kịch bản sau" : "Kết thúc · Lưu kịch bản";
        }
        String next=steps.get(index+1).vi;
        if(remoteMode) return "Chuyển sang "+next;
        return current().stairs() ? "Đã đi hết · Chuyển sang "+next : "Bắt đầu "+next;
    }

    void begin(List<Step> plan,Collection<String> devices,int rate){
        begin(plan, devices, rate, false);
    }
    void begin(List<Step> plan,Collection<String> devices,int rate,boolean remote){
        beginQueue(Collections.singletonList(new Segment("", rate, plan)), devices, remote);
    }
    void beginQueue(List<Segment> queue, Collection<String> devices) {
        beginQueue(queue, devices, false);
    }
    void beginQueue(List<Segment> queue, Collection<String> devices, boolean remote) {
        if (busy() || queue.isEmpty() || devices.isEmpty()) throw new IllegalStateException();
        remoteMode = remote;
        segments.clear();
        segments.addAll(queue);
        steps = new ArrayList<>();
        for (Segment item : segments) steps.addAll(item.items);
        team.clear();
        team.addAll(devices);
        segmentIndex = segmentStart = index = 0;
        error = null;
        phase=Phase.SPEAK;
        announce(current());
    }

    void announce(Step step){
        speaking=true;
        speechDeadline=port.now()+30000;
        if(phase==Phase.SPEAK) deadline=speechDeadline;
        String prompt = (remoteMode && phase==Phase.RECORD) ? "Tiếp theo, "+step.vi : step.vi;
        port.event("", (phase==Phase.SPEAK?"Đọc • ":"Nhắc trước • ")+step.vi);
        port.speak(prompt,++ticket);
    }
    long nextWake(){
        if(phase!=Phase.RECORD) return deadline;
        if(speaking) return speechDeadline;
        if(remoteMode) {
            if(!lastInPlan() && !announced) return start;
            return Long.MAX_VALUE;
        }
        if(hasNext() && !announced){
            long delay=Math.min(BEEP_MS+70,current().millis/2);
            return Math.max(start+delay,deadline-LEAD_MS);
        }
        return manualStep() ? Long.MAX_VALUE : deadline;
    }
    void spoken(int id,boolean ok){
        if(!speaking || id!=ticket || !busy() || phase==Phase.ABORT) return;
        speaking=false;
        if(!ok){abort("Không đọc được lời nhắc tiếng Việt");return;}
        if(phase==Phase.SPEAK) prepareFirst();
        else if(phase==Phase.RECORD) tick();
    }
    void prepareFirst(){
        if(remoteMode || current().stairs()){
            phase=Phase.READY;
            deadline=Long.MAX_VALUE;
        } else startStep();
    }
    void press(){
        if(!canPress()) return;
        if(remoteMode && phase==Phase.RECORD && port.now()-start<300) return;
        if(phase==Phase.READY){
            startStep();
            return;
        }
        if(speaking){
            speaking=false;
            announced=false;
            port.stopSpeaking();
        }
        port.event("", "Chuyển bằng nút • "+buttonText());
        advance();
    }

    private void advance(){
        if(lastInPlan()){
            stopAll();
            return;
        }
        index++;
        if(current().code.equals(steps.get(index-1).code)){
            for(String peer:active) recording.put(peer,index);
            record();
        } else startStep();
    }
    private void startStep(){
        boolean first=index==segmentStart;
        if(first && !port.openSegment()){
            abort("Không mở được tệp thu gộp trên điện thoại");
            return;
        }
        phase=Phase.START;
        deadline=port.now()+10000;
        pending.clear();
        pending.addAll(team);
        String command=first ? "DATASET,"+current().code+","+segment().hz
                             : "DATASET_LABEL,"+current().code;
        for(String peer:team){
            if(!port.send(peer,command)){
                abort("Không gửi được lệnh thu gộp tới "+peer);
                return;
            }
            active.add(peer);
        }
    }
    private void record(){
        if(!remoteMode && !port.beep()){abort("Không phát được tiếng bíp chuyển bước");return;}
        phase=Phase.RECORD;
        start=port.now();
        deadline=remoteMode ? Long.MAX_VALUE : start+current().millis;
        announced=false;
        port.event("",(remoteMode?"Chờ nút • ":"Bíp • ")+"Bắt đầu thu "+current().code);
    }
    void message(String peer,String msg){
        if(!busy()||!team.contains(peer)) return;
        if(msg.startsWith("ERR")||msg.equals("SD_FAIL")){abort(peer+" • "+msg);return;}
        if(msg.startsWith("DATASET:PAUSE,")){
            if(phase==Phase.START && pending.contains(peer)){
                if(!msg.substring("DATASET:PAUSE,".length()).trim().equals(current().code)){abort("Sai nhãn từ "+peer);return;}
                recording.remove(peer);
                port.event(peer,msg);
            }
        }else if(msg.startsWith("DATASET:RECORD,")){
            if(phase!=Phase.START && phase!=Phase.RECORD) return;
            if(!msg.substring("DATASET:RECORD,".length()).trim().equals(current().code)){abort("Sai nhãn từ "+peer);return;}
            if(phase==Phase.START && pending.remove(peer)){
                recording.put(peer,index);
                port.event(peer,msg);
                if(pending.isEmpty()) record();
            }
        }else if(msg.startsWith("DATASET:SAVED,") && !msg.substring("DATASET:SAVED,".length()).trim().isEmpty()){
            if(!active.remove(peer))return;
            recording.remove(peer);
            port.event(peer,msg);
            if(phase!=Phase.SAVE&&phase!=Phase.ABORT){abort("Thiết bị dừng sớm "+peer);return;}
            if(!active.isEmpty())return;
            if(phase==Phase.ABORT || !hasNext()){end();return;}
            if(!port.closeSegment()){
                abort("Không hoàn tất được CSV của kịch bản");
                return;
            }
            segmentIndex++;
            segmentStart=++index;
            if(!remoteMode && announced) prepareFirst();
            else {
                phase=Phase.SPEAK;
                announce(current());
            }
        }else if(msg.startsWith("STOP:")&&(phase==Phase.START||phase==Phase.RECORD)){
            abort("Dừng ngoài dự kiến "+peer);
        }
    }

    void tick(){
        if(!busy() || phase==Phase.READY) return;
        long now=port.now();
        if(speaking && now>=speechDeadline){abort("Quá thời gian đọc");return;}
        if(phase==Phase.RECORD){
            boolean shouldAnnounce = remoteMode ? (!lastInPlan() && !announced) : (hasNext() && !announced);
            if(shouldAnnounce && now>=nextWake()){
                announced=true;
                announce(steps.get(index+1));
            }
            if(phase==Phase.RECORD && !manualStep() && !speaking && now>=deadline) advance();
            return;
        }
        if(now<deadline)return;
        if(phase==Phase.ABORT||phase==Phase.SAVE){
            error=(error==null?"":error+" • ")+"Chưa xác nhận lưu, kiểm tra thiết bị "+active;
            end();
        }else abort("Thiếu xác nhận thu "+pending);
    }
    void stopAll(){
        phase=error==null?Phase.SAVE:Phase.ABORT;
        deadline=port.now()+12000;
        for(String peer:active)if(!port.send(peer,"STOP")){error="Không gửi được STOP tới "+peer;phase=Phase.ABORT;}
        if(active.isEmpty())end();
    }
    void abort(String reason){
        if(!busy()||phase==Phase.ABORT)return;
        if(speaking){speaking=false;port.stopSpeaking();}
        error=reason;
        if(phase==Phase.SAVE && !active.isEmpty())phase=Phase.ABORT;
        else stopAll();
    }
    void end(){
        phase=Phase.IDLE;
        speaking=false;
        active.clear();
        pending.clear();
        recording.clear();
        port.finish(error);
    }
}
