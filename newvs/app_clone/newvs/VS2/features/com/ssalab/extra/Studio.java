package com.ssalab.extra;

import android.app.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.content.*;
import android.content.pm.PackageManager;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.speech.tts.*;
import android.media.*;
import android.util.AtomicFile;
import java.io.*;
import java.util.*;

@android.annotation.SuppressLint("MissingPermission")
public final class Studio extends Activity implements Sequence.Port {
    final Handler main=new Handler(Looper.getMainLooper());
    final Sequence seq=new Sequence(this);
    final Map<String,Sensor> devices=new LinkedHashMap<>();
    final Map<String,ScanResult> found=new LinkedHashMap<>();
    RemoteButton remote;
    Map<String,String> actions;
    Plan plan=new Plan();
    File plans,runs,session,exportFile;
    String exportText;
    TextToSpeech voice;
    ToneGenerator tone;
    String previewId;
    int previewCount;
    boolean vi,dirty,dead,remoteMode,scanningRemote;
    BluetoothLeScanner scanner;
    LinearLayout body,peers,steps,scanList;
    TextView summary,clock,details,remoteStatusView,remoteRunStatus,transitionWarn;
    Button fixTransitionsBtn;
    EditText name;
    ScrollView scroll;
    BufferedWriter log;
    String outcome="";
    final ArrayList<File> runFiles=new ArrayList<>();
    Button manualButton;
    long nextStatus;

    static final int TEAL=0xff00665f, INK=0xff152f39, MUTED=0xff49616a, PALE=0xffe1f2ee, RED=0xffa13333, AMBER=0xff9a5700, AMBER_BG=0xfffff4db;
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    GradientDrawable bg(int c,int round){
        GradientDrawable g=new GradientDrawable();g.setColor(c);g.setCornerRadius(dp(round));return g;
    }
    LinearLayout box(LinearLayout p,boolean horizontal){
        LinearLayout l=new LinearLayout(this);l.setOrientation(horizontal?0:1);
        if(horizontal)l.setGravity(Gravity.CENTER_VERTICAL);
        if(p!=null)p.addView(l,new LinearLayout.LayoutParams(-1,-2));
        return l;
    }
    LinearLayout card(LinearLayout p){
        LinearLayout l=box(p,false);l.setBackground(bg(Color.WHITE,18));l.setPadding(dp(14),dp(12),dp(14),dp(12));
        ((LinearLayout.LayoutParams)l.getLayoutParams()).topMargin=dp(12);return l;
    }
    void grow(View v){v.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));}
    TextView text(LinearLayout l,String s,int size,int color){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);
        v.setPadding(0,dp(4),0,dp(4));if(size>=18)v.setTypeface(Typeface.DEFAULT_BOLD);l.addView(v);return v;
    }
    Button btn(LinearLayout l,String s,int color,Runnable r){
        Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(14);b.setTextColor(color==PALE||color==AMBER_BG?TEAL:Color.WHITE);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(7),0,dp(7),0);b.setMinHeight(dp(48));b.setBackground(bg(color,12));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(l.getOrientation()==0?0:-1,-2,l.getOrientation()==0?1:0);
        lp.setMargins(dp(2),dp(5),dp(2),dp(3));l.addView(b,lp);b.setOnClickListener(v->r.run());return b;
    }
    EditText field(LinearLayout p,String hint,String value){
        EditText e=new EditText(this);e.setSingleLine();e.setHint(hint);e.setText(value);e.setTextColor(INK);e.setTextSize(17);
        p.addView(e,new LinearLayout.LayoutParams(-1,-2));return e;
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    void confirm(String s,Runnable r){new AlertDialog.Builder(this).setMessage(s).setPositiveButton("Đồng ý",(d,w)->r.run()).setNegativeButton("Hủy",null).show();}
    String seconds(long ms){
        return java.math.BigDecimal.valueOf(ms,3).stripTrailingZeros().toPlainString();
    }
    String duration(long ms){
        String sec=seconds(ms%60000);
        return String.format(Locale.US,"%02d:%s%s",ms/60000,ms%60000<10000?"0":"",sec.replace('.',','));
    }
    double parseSeconds(EditText input){
        String value=input.getText().toString().trim().replace(',','.');
        if(!value.matches("[0-9]+([.][0-9]{1,3})?"))throw new IllegalArgumentException();
        return Double.parseDouble(value);
    }
    EditText durationField(LinearLayout form,String value){
        EditText input=field(form,"Thời lượng (giây)",value);
        input.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789,."));
        input.setRawInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        return input;
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        plans=getDir("plans",0);runs=getDir("runs",0);
        remoteMode=getPreferences(0).getBoolean("remoteMode",false);
        try{actions=Plan.catalog(this);}catch(Exception e){toast("Không tải được danh mục hành động");finish();return;}
        scroll=new ScrollView(this);scroll.setBackgroundColor(0xfff1f6f7);
        scroll.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        scroll.setFocusableInTouchMode(true);scroll.requestFocus();body=box(null,false);body.setFocusableInTouchMode(true);body.requestFocus();body.setPadding(dp(16),dp(16),dp(16),dp(36));scroll.addView(body);setContentView(scroll);
        File last=new File(plans,getPreferences(0).getString("last","none")+".json");
        if(last.exists())try{plan=load(last);compact=true;}catch(Exception e){toast(e.getMessage());}
        if(plan.items.isEmpty()){
            plan.name="Đứng • Đi bộ • Ngồi";
            plan.items.add(new Sequence.Step("Standing",actions.get("Standing"),10));
            plan.items.add(new Sequence.Step("Walking",actions.get("Walking"),10));
            plan.items.add(new Sequence.Step("Standing",actions.get("Standing"),5));
            plan.items.add(new Sequence.Step("SittingDown",actions.get("SittingDown"),4));
            plan.items.add(new Sequence.Step("Sitting",actions.get("Sitting"),10));
        }
        restoreSelection();
        setup();
        if(getIntent().getBooleanExtra("choosePlans",false)) main.post(this::choosePlans);
        voice=new TextToSpeech(this,status->main.post(()->{
            if(dead||status!=TextToSpeech.SUCCESS)return;
            Locale locale=new Locale("vi","VN");
            vi=voice.setLanguage(locale)>=0;
            if(vi)voice.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
        }));
        voice.setOnUtteranceProgressListener(new UtteranceProgressListener(){
            public void onStart(String id){}
            public void onDone(String id){reply(id,true);}
            public void onError(String id){reply(id,false);}
            public void onStop(String id,boolean interrupted){reply(id,false);}
        });
    }
    void reply(String id,boolean ok){
        main.post(()->{
            if(dead||id==null)return;
            if(id.equals(previewId)){
                previewId=null;
                if(!seq.busy()&&(!ok||(!remoteMode&&!beep())))toast(remoteMode?"Không đọc được lời nhắc":"Không phát được lời nhắc và tiếng bíp");
            }else if(id.startsWith("step-")){seq.spoken(Integer.parseInt(id.substring(5)),ok);
                main.removeCallbacks(pulse);
                pulse.run();}
        });
    }
    boolean volumeReady(){
        if(getSystemService(AudioManager.class).getStreamVolume(AudioManager.STREAM_MUSIC)==0){
            toast(remoteMode?"Hãy tăng âm lượng đa phương tiện để nghe kịch bản đọc":"Hãy tăng âm lượng đa phương tiện để nghe lời nhắc và tiếng bíp");
            return false;
        }
        return true;
    }
    boolean audioReady(){
        if(!volumeReady()) return false;
        if(remoteMode) return true;
        try{
            if(tone==null)tone=new ToneGenerator(AudioManager.STREAM_MUSIC,85);
            return true;
        }catch(RuntimeException e){toast("Không khởi tạo được tiếng bíp");return false;}
    }
    public boolean beep(){
        try{return audioReady()&&tone.startTone(ToneGenerator.TONE_DTMF_5,Sequence.BEEP_MS);}
        catch(RuntimeException e){return false;}
    }
    void preview(){
        if(plan.items.isEmpty()||!speechReady()||!audioReady())return;
        previewId="preview-"+(++previewCount);
        String text = remoteMode ? "Tiếp theo, "+plan.items.get(0).vi : plan.items.get(0).vi;
        if(voice.speak(text,TextToSpeech.QUEUE_FLUSH,null,previewId)==TextToSpeech.ERROR){
            previewId=null;toast("Không đọc được lời nhắc");
        }
    }
    boolean speechReady(){
        if(vi && voice.getVoice()!=null && "vi".equals(voice.getVoice().getLocale().getLanguage()))return true;
        toast("Chưa có giọng Việt. Cài dữ liệu đọc tiếng Việt trong cài đặt chuyển văn bản thành giọng nói rồi mở lại.");return false;
    }
    public void stopSpeaking(){voice.stop();}
    public void speak(String s,int id){
        if(!speechReady()||voice.speak(s,TextToSpeech.QUEUE_FLUSH,null,"step-"+id)==TextToSpeech.ERROR)seq.spoken(id,false);
    }
    Plan load(File f)throws Exception{
        Plan p=Plan.parse(Plan.read(new AtomicFile(f).openRead()),actions);p.id=f.getName().replace(".json","");return p;
    }
    final Map<Sequence.Step,String> invalidTimes=new IdentityHashMap<>();
    final List<TextView> timelines=new ArrayList<>();

    // An empty queue means the single plan in the editor is active.
    final ArrayList<Plan> queue = new ArrayList<>();
    TextView runTitle;

    void rememberSelection() {
        ArrayList<String> ids = new ArrayList<>();
        for (Plan item : queue) ids.add(item.id);
        getPreferences(0).edit().putString("queue", android.text.TextUtils.join(",",ids))
                .putString("last", plan.id).apply();
    }
    void restoreSelection() {
        String saved = getPreferences(0).getString("queue", "");
        if (saved.isEmpty()) return;
        try {
            for (String id : saved.split(",")) queue.add(load(new File(plans,id+".json")));
            plan = queue.get(0);
        } catch (Exception e) {
            queue.clear();
            toast("Hãy chọn lại danh sách kịch bản");
        }
    }
    boolean compact;
    Button recentButton;
    void usePlans(List<Plan> selected) {
        if (selected.isEmpty()) return;
        Runnable apply = () -> {
            compact = true;
            plan = selected.get(0);
            queue.clear();
            if (selected.size() > 1) queue.addAll(selected);
            dirty = false;
            rememberSelection();
            setup();
        };
        if (changed()) confirm("Bỏ thay đổi chưa lưu để chuyển kịch bản?", apply);
        else apply.run();
    }
    String estimate(Plan item){
        for(Sequence.Step step:item.items) if(step.stairs()) return "≈ "+duration(item.total());
        return duration(item.total());
    }
    String planInfo(Plan item) {
        if (remoteMode) return item.items.size()+" bước · Nút bấm · "+item.hz+" Hz";
        return item.items.size()+" bước · "+estimate(item)+" · "+item.hz+" Hz";
    }
    void choosePlans() {
        ArrayList<Plan> available = new ArrayList<>();
        for (File f : files(plans,".json")) {
            try { available.add(load(f)); }
            catch (Exception ignored) { /* Unreadable files remain visible in the library. */ }
        }
        if (available.isEmpty()) {
            confirm("Chưa có kịch bản đã lưu. Nhập CSV, JSON hoặc ZIP ngay?", this::pick);
            return;
        }
        available.sort((a,b) -> a.name.compareToIgnoreCase(b.name));
        chooseMultiple(available, true);
    }
    void chooseMultiple(List<Plan> available, boolean retain) {
        ArrayList<Plan> selected = new ArrayList<>();
        Map<String,Plan> byId = new HashMap<>();
        if (retain) for (Plan item : available) byId.put(item.id,item);
        for (Plan item : queue) if (byId.containsKey(item.id)) selected.add(byId.get(item.id));
        if (queue.isEmpty() && byId.containsKey(plan.id)) selected.add(byId.get(plan.id));
        String[] labels = new String[available.size()];
        boolean[] checked = new boolean[labels.length];
        for (int i=0;i<labels.length;i++) {
            Plan item=available.get(i);
            labels[i]=item.name+"\n"+planInfo(item);
            checked[i]=selected.contains(item);
        }
        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle("Chọn kịch bản")
            .setMultiChoiceItems(labels,checked,(d,i,on)->{
                if(on) selected.add(available.get(i));
                else selected.remove(available.get(i));
                updateChoice((AlertDialog)d,selected,labels.length);
            })
            .setPositiveButton("Dùng",(d,i)->usePlans(selected))
            .setNeutralButton("Chọn tất cả",null)
            .setNegativeButton("Hủy",null).show();
        dialog.getButton(-3).setOnClickListener(v->{
            boolean all = selected.size()!=available.size();
            selected.clear();
            if(all) selected.addAll(available);
            for (int i=0;i<labels.length;i++) dialog.getListView().setItemChecked(i,all);
            updateChoice(dialog,selected,labels.length);
        });
        updateChoice(dialog,selected,labels.length);
    }
    void updateChoice(AlertDialog dialog, List<Plan> selected, int count) {
        if (remoteMode) {
            int stepSum = 0;
            for (Plan item : selected) stepSum += item.items.size();
            dialog.setTitle("Đã chọn "+selected.size()+"/"+count+"  ·  "+stepSum+" bước");
        } else {
            long total=0;
            for(Plan item:selected) total+=item.total();
            dialog.setTitle("Đã chọn "+selected.size()+"/"+count+"  ·  ≈ "+duration(total));
        }
        dialog.getButton(-1).setEnabled(!selected.isEmpty());
        dialog.getButton(-3).setText(selected.size()==count?"Bỏ chọn":"Chọn tất cả");
    }
    void drawQueue(LinearLayout panel) {
        panel.removeAllViews();
        long total=0;
        int stepsCount=0;
        for(Plan item:queue) {
            total+=item.total();
            stepsCount+=item.items.size();
        }
        text(panel,queue.size()+" kịch bản liên tiếp",20,INK);
        text(panel, remoteMode ? stepsCount+" bước   ·   Điều khiển nút bấm"
                : stepsCount+" bước   ·   ≈ "+duration(total), 16, TEAL);
        for(int i=0;i<queue.size();i++) {
            final int n=i;
            Plan item=queue.get(i);
            LinearLayout row=box(panel,true);
            row.setPadding(0,dp(6),0,dp(6));
            LinearLayout info=box(row,false);
            grow(info);
            info.setOnClickListener(v -> previewDialog(item,null));
            TextView title=text(info,(n+1)+". "+item.name,15,INK);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            text(info,planInfo(item)+"   ·   Xem trước",13,TEAL);
            for(int direction:new int[]{-1,1}) {
                Button arrow=btn(row,direction<0?"↑":"↓",PALE,()->{
                    Collections.swap(queue,n,n+direction);
                    plan=queue.get(0);
                    rememberSelection();
                    drawQueue(panel);
                });
                arrow.setLayoutParams(new LinearLayout.LayoutParams(dp(42),dp(48)));
                arrow.setVisibility(n+direction<0||n+direction>=queue.size()?View.INVISIBLE:View.VISIBLE);
                arrow.setContentDescription((direction<0?"Đưa lên ":"Đưa xuống ")+item.name);
            }
        }
    }

    void switchMode(boolean useRemote) {
        if (remoteMode == useRemote) return;
        if (name != null) plan.name = name.getText().toString().trim();
        remoteMode = useRemote;
        getPreferences(0).edit().putBoolean("remoteMode", remoteMode).apply();
        setup();
    }

    void drawModeCard() {
        LinearLayout modeCard = card(body);
        text(modeCard, "Chế độ điều khiển", 18, INK);
        LinearLayout toggleRow = box(modeCard, true);
        Button timedBtn = btn(toggleRow, "Tự động · Thời gian & Bíp", !remoteMode ? TEAL : PALE, () -> switchMode(false));
        Button remoteBtn = btn(toggleRow, "ESP Remote / Nút bấm", remoteMode ? TEAL : PALE, () -> switchMode(true));
        timedBtn.setTextSize(13);
        remoteBtn.setTextSize(13);
        text(modeCard, remoteMode
                ? "Không giới hạn thời gian và không tiếng bíp. Máy đọc tên từng bước; nhấn nút trên ESP Remote (GPIO5) hoặc nút trên màn hình để chuyển trạng thái."
                : "Tự động đếm thời lượng từng bước và phát tiếng bíp chuyển bước (cầu thang vẫn bấm thủ công).",
                13, MUTED);
    }

    void setup(){
        invalidTimes.clear();
        transitionWarn = null;
        fixTransitionsBtn = null;
        remoteStatusView = null;
        remoteRunStatus = null;
        body.removeAllViews();body.requestFocus();scroll.scrollTo(0,0);
        text(body,"THU DỮ LIỆU    /    VS2",12,TEAL);
        text(body,"Kịch bản vận động",26,INK);
        btn(body,"Chọn kịch bản  ▾",TEAL,this::choosePlans);
        LinearLayout library=box(body,true);
        btn(library,"Thư viện",PALE,this::library);btn(library,"Tạo mới",PALE,()->replacePlan(new Plan()));
        btn(body,"Nhập CSV / JSON / ZIP",PALE,this::pick);
        recentButton=btn(body,"Bộ vừa nhập",PALE,this::recentPlans);
        if(getPreferences(0).getString("recentIds","").isEmpty()) recentButton.setVisibility(View.GONE);
        drawModeCard();
        if(queue.isEmpty()) {
            if(compact && !plan.items.isEmpty()) drawSelected();
            else drawEditor();
        }
        else {
            name=null;
            timelines.clear();
            steps=null;
            summary=null;
            drawQueue(card(body));
        }
        drawControls();
    }
    void drawSelected() {
        name=null;
        timelines.clear();
        steps=null;
        summary=null;
        LinearLayout panel=card(body);
        text(panel,plan.name,18,INK);
        text(panel,planInfo(plan),14,TEAL);
        ActionStrip strip=new ActionStrip(this,panel);
        strip.show(plan.items);
        List<String> issues = PlanTransitions.issues(plan.items, actions);
        if (!issues.isEmpty()) {
            TextView warn = text(panel, "⚠ Kịch bản có " + issues.size() + " đoạn thiếu bước chuyển tiếp (sẽ tự chuẩn hóa khi chạy).", 13, AMBER);
            warn.setBackground(bg(AMBER_BG, 10));
            warn.setPadding(dp(10), dp(6), dp(10), dp(6));
        }
        LinearLayout row=box(panel,true);
        btn(row,"Xem toàn bộ",PALE,()->previewDialog(plan,null));
        btn(row,"Chỉnh sửa",PALE,()->{compact=false;setup();});
    }

    void drawEditor(){
        LinearLayout editor=card(body);
        name=field(editor,"Tên kịch bản",plan.name);
        LinearLayout rate=box(editor,true);
        summary=text(rate,"",14,MUTED);grow(summary);
        Button toggle=btn(rate,plan.hz+" Hz",PALE,()->{});
        toggle.setOnClickListener(v->{plan.hz=plan.hz==50?100:50;toggle.setText(plan.hz+" Hz");dirty=true;});
        steps=box(editor,false);
        transitionWarn = text(editor, "", 13, AMBER);
        transitionWarn.setBackground(bg(AMBER_BG, 10));
        transitionWarn.setPadding(dp(10), dp(8), dp(10), dp(8));
        transitionWarn.setVisibility(View.GONE);
        fixTransitionsBtn = btn(editor, "", AMBER_BG, this::fixTransitions);
        fixTransitionsBtn.setTextColor(AMBER);
        fixTransitionsBtn.setVisibility(View.GONE);
        drawSteps();
        btn(editor,"＋ Thêm hành động",PALE,this::addStep);
        LinearLayout tools=box(editor,true);
        btn(tools,"Lưu",TEAL,()->{if(save())toast("Đã lưu kịch bản");});
        btn(tools,"Lưu bản sao",PALE,()->{String old=plan.id;plan.id=UUID.randomUUID().toString();if(save())toast("Đã lưu bản sao");else plan.id=old;});
        btn(tools,"Xuất JSON",PALE,()->{if(save())try{exportText=plan.json();exportFile=null;export("application/json","kich-ban.json");}catch(Exception e){toast(e.toString());}});
    }
    void fixTransitions() {
        PlanTransitions.Result res = PlanTransitions.normalize(plan.items, actions);
        if (res.inserted == 0) return;
        plan.items.clear();
        plan.items.addAll(res.steps);
        dirty = true;
        drawSteps();
        toast("Đã tự động chèn " + res.inserted + " bước chuyển trạng thái");
    }
    void drawControls(){
        LinearLayout sensors=card(body);text(sensors,"Thiết bị đeo (Cảm biến IMU)",20,INK);
        text(sensors,"Chọn các cảm biến của cùng một người và đặt vị trí đeo khác nhau.",14,MUTED);
        peers=box(sensors,false);refreshDevices();
        btn(sensors,"Quét và kết nối BLE",PALE,()->scan(false));
        if (remoteMode) {
            LinearLayout remoteCard = card(body);
            text(remoteCard, "ESP Remote (Nút bấm GPIO5 · BLE)", 19, INK);
            text(remoteCard, "Tùy chọn: kết nối ESP32-Remote để chuyển bước bằng nút cứng. Nếu không cầm ESP Remote, bạn vẫn bấm trực tiếp trên màn hình điện thoại.", 13, MUTED);
            remoteStatusView = text(remoteCard, "", 15, MUTED);
            LinearLayout rBtns = box(remoteCard, true);
            btn(rBtns, "Quét & nối ESP Remote", PALE, () -> scan(true));
            btn(rBtns, "Ngắt ESP Remote", PALE, () -> {
                if (remote != null) {
                    remote.close();
                    remote = null;
                    refreshRemoteUi();
                    toast("Đã ngắt ESP Remote");
                }
            });
            refreshRemoteUi();
        }
        LinearLayout run=card(body);
        text(run,"Thu gộp theo kịch bản",18,INK);
        text(run, remoteMode
                ? "Mỗi cảm biến lưu một tệp cho mỗi kịch bản. Không tính thời gian và không tiếng bíp; nhấn nút trên ESP Remote hoặc nút lớn trên màn hình khi chuyển động tác."
                : "Mỗi cảm biến lưu một tệp cho mỗi kịch bản. Trước và sau cầu thang, bấm nút chuyển khi sẵn sàng. Nhãn hiện tại được giữ tới khi bấm.", 14, INK);
        text(run, remoteMode
                ? "Máy vẫn đọc tên bước hiện tại và nhắc trước động tác tiếp theo ngay khi bắt đầu thu bước."
                : "Điện thoại đọc trước động tác tiếp theo khi còn 3 giây. Giữ động tác hiện tại đến khi nghe bíp, rồi chuyển ngay. Với bước ngắn, lời nhắc bắt đầu ngay sau tiếng bíp.", 14, MUTED);
        btn(run, remoteMode ? "Nghe thử giọng đọc" : "Nghe thử giọng đọc và tiếng bíp", PALE, this::preview);
        btn(run,queue.isEmpty()?"Bắt đầu thu gộp":"Thu gộp "+queue.size()+" kịch bản",TEAL,this::startRun);
        btn(run,"Các phiên đã thu • Xuất CSV",PALE,this::history);
        btn(body,"Quay lại",PALE,this::onBackPressed);
    }
    void refreshRemoteUi() {
        if (dead) return;
        if (remoteStatusView != null) {
            if (remote == null) {
                remoteStatusView.setText("Chưa kết nối ESP Remote · Dùng nút trên màn hình");
                remoteStatusView.setTextColor(MUTED);
            } else {
                remoteStatusView.setText(remote.name + " (" + remote.id + ") • " + remote.status
                        + (remote.pressCount > 0 ? " · " + remote.pressCount + " lần bấm" : ""));
                remoteStatusView.setTextColor(remote.ready ? TEAL : RED);
            }
        }
        if (remoteRunStatus != null) {
            if (remote == null) {
                remoteRunStatus.setText("ESP Remote: Chưa kết nối — bấm nút bên dưới trên màn hình");
                remoteRunStatus.setTextColor(MUTED);
            } else {
                remoteRunStatus.setText("ESP Remote (" + remote.name + "): " + remote.status
                        + (remote.ready ? "" : " — dùng nút trên màn hình"));
                remoteRunStatus.setTextColor(remote.ready ? TEAL : RED);
            }
        }
    }
    void onRemoteStateChanged() {
        if (dead) return;
        refreshRemoteUi();
    }
    void onRemotePress(String frame) {
        if (dead) return;
        if (!seq.busy()) {
            refreshRemoteUi();
            toast("ESP Remote: Đã nhận tín hiệu nút bấm (" + frame + ")");
            return;
        }
        triggerAdvance("ESP Remote");
    }
    void drawSteps(){
        steps.removeAllViews();
        timelines.clear();
        int i=0;
        for(Sequence.Step st:plan.items){
            final int n=i++;
            LinearLayout item=box(steps,false);item.setPadding(0,dp(10),0,dp(8));
            LinearLayout line=box(item,true);
            Button action=btn(line,(n+1)+". "+st.vi+" ▾",PALE,()->chooseAction(n));
            action.setLayoutParams(new LinearLayout.LayoutParams(0,-2,2));
            if (remoteMode) {
                TextView badge = text(line, "Chờ bấm", 13, TEAL);
                badge.setGravity(Gravity.CENTER);
                badge.setBackground(bg(PALE, 10));
                badge.setPadding(dp(10), dp(10), dp(10), dp(10));
                timelines.add(text(item,"",13,MUTED));
            } else {
                EditText time=durationField(line,invalidTimes.getOrDefault(st,seconds(st.millis).replace('.',',')));
                time.setLayoutParams(new LinearLayout.LayoutParams(dp(88),-2));
                time.setMinHeight(dp(48));
                time.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
                time.setTextColor(TEAL);
                time.setSelectAllOnFocus(true);
                time.setContentDescription("Thời lượng bước "+(n+1)+" tính bằng giây");
                time.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
                text(line," s",15,MUTED);
                timelines.add(text(item,"",13,MUTED));
                time.addTextChangedListener(new android.text.TextWatcher(){
                    public void beforeTextChanged(CharSequence s,int start,int count,int after){}
                    public void onTextChanged(CharSequence s,int start,int before,int count){}
                    public void afterTextChanged(android.text.Editable value){
                        Sequence.Step current=plan.items.get(n);
                        try{
                            Sequence.Step updated=new Sequence.Step(current.code,current.vi,parseSeconds(time));
                            invalidTimes.remove(current);
                            plan.items.set(n,updated);
                        }catch(IllegalArgumentException e){
                            invalidTimes.put(current,value.toString());
                        }
                        dirty=true;
                        refreshTimeline();
                    }
                });
            }
            LinearLayout actions=box(item,true);
            btn(actions,"↑",PALE,()->move(n,-1)).setVisibility(n==0?View.INVISIBLE:View.VISIBLE);
            btn(actions,"↓",PALE,()->move(n,1)).setVisibility(n==plan.items.size()-1?View.INVISIBLE:View.VISIBLE);
            btn(actions,"Xóa",RED,()->{invalidTimes.remove(plan.items.remove(n));dirty=true;drawSteps();});
        }
        refreshTimeline();
    }
    void refreshTimeline(){
        long at=0;
        boolean known=true;
        for(int i=0;i<plan.items.size();i++){
            Sequence.Step step=plan.items.get(i);
            TextView label=timelines.get(i);
            if (remoteMode) {
                label.setTextColor(MUTED);
                label.setText(step.code + "  ·  Chuyển trạng thái bằng nút bấm");
                continue;
            }
            boolean invalid=invalidTimes.containsKey(step);
            label.setTextColor(invalid?RED:MUTED);
            if(invalid){
                label.setText("Nhập từ 0,1 giây, tối đa 3 chữ số thập phân");
                known=false;
            }else if(known){
                long end=at+step.millis;
                String hint=Sequence.manual(plan.items,i)?"  ·  Bấm để chuyển":"";
                label.setText("≈ "+duration(at)+" → "+duration(end)+" · "+step.code+hint);
                at=end;
            }else{
                label.setText(step.code);
            }
        }
        if (remoteMode) {
            summary.setText(plan.items.size()+" bước  ·  Nút bấm");
        } else {
            summary.setText(plan.items.size()+" bước  ·  "+(known?estimate(plan):"—"));
        }
        if (transitionWarn != null && fixTransitionsBtn != null) {
            PlanTransitions.Result res = PlanTransitions.normalize(plan.items, actions);
            if (res.inserted > 0) {
                StringBuilder msg = new StringBuilder("⚠ Thiếu bước chuyển trạng thái:");
                for (String note : res.notes) msg.append("\n• ").append(note);
                transitionWarn.setText(msg.toString());
                transitionWarn.setVisibility(View.VISIBLE);
                fixTransitionsBtn.setText("Tự động chèn chuyển tiếp (+" + res.inserted + ")");
                fixTransitionsBtn.setVisibility(View.VISIBLE);
            } else {
                transitionWarn.setVisibility(View.GONE);
                fixTransitionsBtn.setVisibility(View.GONE);
            }
        }
    }
    void move(int i,int delta){Collections.swap(plan.items,i,i+delta);dirty=true;drawSteps();}
    void chooseAction(int index){
        Sequence.Step step=plan.items.get(index);
        ArrayList<String> codes=new ArrayList<>(actions.keySet());
        new AlertDialog.Builder(this).setTitle("Chọn hành động")
            .setSingleChoiceItems(actions.values().toArray(new String[0]),codes.indexOf(step.code),(dialog,choice)->{
                String code=codes.get(choice);
                Sequence.Step updated=new Sequence.Step(code,actions.get(code),step.millis/1000.0);
                if(invalidTimes.containsKey(step))invalidTimes.put(updated,invalidTimes.remove(step));
                plan.items.set(index,updated);
                dirty=true;drawSteps();dialog.dismiss();
            }).setNegativeButton("Hủy",null).show();
    }
    void addStep(){
        LinearLayout form=box(null,false);form.setPadding(dp(20),dp(8),dp(20),0);
        ArrayList<String> codes=new ArrayList<>(actions.keySet());
        Spinner list=new Spinner(this);
        list.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new ArrayList<>(actions.values())));
        form.addView(list,new LinearLayout.LayoutParams(-1,dp(54)));
        final EditText input;
        if (remoteMode) {
            text(form, "Chế độ nút bấm: không cần nhập thời lượng.", 14, MUTED);
            input = null;
        } else {
            text(form,"Thời lượng (giây)",14,MUTED);
            input=durationField(form,"10");
        }
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Thêm bước").setView(form)
            .setNegativeButton("Hủy",null).setPositiveButton("Áp dụng",null).show();
        dialog.getButton(-1).setOnClickListener(v->{
            String code=codes.get(list.getSelectedItemPosition());
            try{
                double sec = input == null ? PlanTransitions.HOLD_SECONDS : parseSeconds(input);
                plan.items.add(new Sequence.Step(code,actions.get(code),sec));
                dirty=true;drawSteps();dialog.dismiss();
            }catch(IllegalArgumentException e){if(input!=null)input.setError("Nhập từ 0,1 giây, tối đa 3 chữ số thập phân");}
        });
    }
    boolean changed(){return dirty||(name!=null&&!name.getText().toString().trim().equals(plan.name));}
    void replacePlan(Plan p){
        Runnable apply=()->{compact=false;queue.clear();plan=p;dirty=false;rememberSelection();setup();};
        if(changed())confirm("Bỏ thay đổi chưa lưu?",apply);else apply.run();
    }
    boolean save(){
        if(!remoteMode && !invalidTimes.isEmpty()){
            toast("Kiểm tra các thời lượng được đánh dấu đỏ");
            return false;
        }
        PlanTransitions.Result res = PlanTransitions.normalize(plan.items, actions);
        if (res.inserted > 0) {
            plan.items.clear();
            plan.items.addAll(res.steps);
            if (steps != null) drawSteps();
            toast("Đã tự động chèn " + res.inserted + " bước chuyển trạng thái");
        }
        String old=plan.name;
        try{
            plan.name=name.getText().toString().trim();plan.save(plans);
            getPreferences(0).edit().putString("last",plan.id).apply();dirty=false;return true;
        }catch(Exception e){plan.name=old;toast(e.getMessage());return false;}
    }
    File[] files(File dir,String ext){
        File[] a=dir.listFiles(f->f.getName().endsWith(ext));
        if(a==null)return new File[0];
        Arrays.sort(a,(x,y)->Long.compare(y.lastModified(),x.lastModified()));return a;
    }
    void recentPlans() {
        ArrayList<Plan> recent=new ArrayList<>();
        for(String id:getPreferences(0).getString("recentIds","").split(",")) {
            File f=new File(plans,id+".json");
            if(!f.exists()) continue;
            try { recent.add(load(f)); }
            catch(Exception e) { toast(e.getMessage()); }
        }
        if(recent.isEmpty()) toast("Các kịch bản vừa nhập đã được xóa");
        else browse(recent,true);
    }

    void library() {
        ArrayList<Plan> saved=new ArrayList<>();
        for(File file:files(plans,".json")) {
            try { saved.add(load(file)); }
            catch(Exception e) { toast("Không đọc được "+file.getName()); }
        }
        if(saved.isEmpty()) { toast("Chưa có kịch bản đã lưu"); return; }
        saved.sort((a,b)->a.name.compareToIgnoreCase(b.name));
        browse(saved,false);
    }

    void browse(List<Plan> available, boolean recent) {
        String[] labels=new String[available.size()];
        for(int i=0;i<labels.length;i++) {
            Plan item=available.get(i);
            labels[i]=item.name+"\n"+planInfo(item);
        }
        AlertDialog dialog=new AlertDialog.Builder(this)
                .setTitle((recent?"Bộ vừa nhập":"Thư viện")+"  ·  "+labels.length)
                .setItems(labels,null)
                .setNegativeButton("Đóng",null)
                .setNeutralButton("Chọn nhiều",(d,i)->chooseMultiple(available,false))
                .show();
        dialog.getListView().setOnItemClickListener((list,row,index,id)->
                previewDialog(available.get(index),dialog));
    }

    void removeSaved(Plan item) {
        new AtomicFile(item.file(plans)).delete();
        if(queue.removeIf(p->p.id.equals(item.id))) {
            plan=queue.get(0);
            if(queue.size()==1) queue.clear();
            rememberSelection();
        } else if(plan.id.equals(item.id)) {
            plan=new Plan();
            dirty=false;
            compact=false;
            rememberSelection();
        }
        setup();
    }

    void previewDialog(Plan item, AlertDialog parent) {
        LinearLayout content=box(null,false);
        content.setPadding(dp(18),dp(10),dp(18),dp(4));
        TextView heading=text(content,item.name,18,INK);
        heading.setMaxLines(3);
        heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text(content,planInfo(item),14,TEAL);
        ListView list=new ListView(this);
        list.setDivider(null);
        list.setAdapter(new ActionList(this,item.items));
        content.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        Dialog dialog=new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(content);
        Runnable closeBoth=()->{
            dialog.dismiss();
            if(parent!=null) parent.dismiss();
        };
        btn(content,"Chọn thu kịch bản này",TEAL,()->{
            closeBoth.run();
            usePlans(Collections.singletonList(item));
        });
        LinearLayout controls=box(content,true);
        btn(controls,"Quay lại",PALE,dialog::dismiss);
        btn(controls,"Sửa",PALE,()->{closeBoth.run();replacePlan(item);});
        if(parent!=null) btn(controls,"Xóa",RED,()->confirm("Xóa "+item.name+"?",()->{
            closeBoth.run();
            removeSaved(item);
        }));
        dialog.show();
        Window window=dialog.getWindow();
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                (int)(getResources().getDisplayMetrics().heightPixels*0.88));
    }
    void pick(){
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true),1);
    }
    private final class ImportBatch implements PlanFiles.Receiver {
        final ArrayList<Plan> importedPlans=new ArrayList<>();
        int saved, errors, normalizedSteps;
        String firstError;

        public void accept(String name, String text) {
            try {
                List<Plan> parsed = text.trim().startsWith("{")
                        ? Collections.singletonList(Plan.parse(text, actions))
                        : CsvPlans.parse(text, name, actions);
                for (Plan imported : parsed) {
                    PlanTransitions.Result res = PlanTransitions.normalize(imported.items, actions);
                    if (res.inserted > 0) {
                        imported.items.clear();
                        imported.items.addAll(res.steps);
                        normalizedSteps += res.inserted;
                    }
                    imported.save(plans);
                    importedPlans.add(imported);
                    saved++;
                }
            } catch (Exception e) {
                failed(name, e);
            }
        }

        void failed(String name, Exception error) {
            if (errors++ == 0) firstError = name + " • " + error.getMessage();
        }
    }

    String documentName(android.net.Uri uri, int index) {
        String column = android.provider.OpenableColumns.DISPLAY_NAME;
        try (android.database.Cursor cursor = getContentResolver().query(uri, new String[]{column}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) return cursor.getString(0);
        } catch (RuntimeException ignored) {
            // Some document providers expose the stream only.
        }
        return "Kịch bản " + index;
    }

    void importPlans(Intent data) {
        ClipData clips = data.getClipData();
        int count = clips == null ? 1 : clips.getItemCount();
        AlertDialog progress = new AlertDialog.Builder(this)
                .setMessage("Đang nhập kịch bản…").setCancelable(false).show();
        new Thread(() -> {
            ImportBatch batch = new ImportBatch();
            for (int i = 0; i < count; i++) {
                try {
                    android.net.Uri uri = clips == null ? data.getData() : clips.getItemAt(i).getUri();
                    String filename = documentName(uri, i + 1);
                    PlanFiles.read(getContentResolver().openInputStream(uri), filename, batch);
                } catch (Exception e) {
                    batch.failed("Tệp " + (i + 1), e);
                }
            }
            main.post(() -> {
                if (dead || isFinishing()) return;
                progress.dismiss();
                String result = "Đã nhập " + batch.saved + " kịch bản";
                if (batch.normalizedSteps > 0) result += " (đã tự chèn " + batch.normalizedSteps + " bước chuyển tiếp)";
                if (batch.errors > 0) result += " • " + batch.errors + " lỗi\n" + batch.firstError;
                if (batch.saved == 0) {
                    new AlertDialog.Builder(this).setTitle("Chưa nhập được kịch bản")
                            .setMessage(result).setPositiveButton("Đóng",null).show();
                    return;
                }
                toast(result);
                ArrayList<String> ids=new ArrayList<>();
                for(Plan item:batch.importedPlans) ids.add(item.id);
                getPreferences(0).edit().putString("recentIds",android.text.TextUtils.join(",",ids)).apply();
                recentButton.setVisibility(View.VISIBLE);
                if(batch.saved==1) usePlans(batch.importedPlans);
                if(batch.saved>1) {
                    new AlertDialog.Builder(this).setTitle("Đã nhập "+batch.saved+" kịch bản")
                        .setMessage("Chạy liên tiếp theo thứ tự trong tệp? Bạn có thể đổi thứ tự trước khi thu.")
                        .setPositiveButton("Dùng cả bộ",(d,i)->usePlans(batch.importedPlans))
                        .setNeutralButton("Chọn riêng",(d,i)->browse(batch.importedPlans,true))
                        .setNegativeButton("Để sau",null).show();
                }
            });
        }, "plan-import").start();
    }
    void export(String mime,String filename){
        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(mime).addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,filename),2);
    }
    void history(){
        File[] a=files(runs,".csv");if(a.length==0){toast("Chưa có phiên thu");return;}
        selectCsv(a);
    }
    void selectCsv(File[] a){
        String[] titles=new String[a.length];
        for(int i=0;i<a.length;i++)titles[i]=a[i].getName()+" • "+a[i].length()/1024+" KB";
        new AlertDialog.Builder(this).setTitle("Chọn phiên để xuất CSV").setItems(titles,(d,i)->{
            exportFile=a[i];exportText=null;export("text/csv",exportFile.getName());
        }).show();
    }
    protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(result!=RESULT_OK||data==null)return;
        if(req==1){
            importPlans(data);
        }else if(req==2){
            final File file=exportFile;final String json=exportText;
            new Thread(()->{
                try(OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){
                    if(file!=null)try(InputStream in=new FileInputStream(file)){
                        byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);
                    }else out.write(json.getBytes("UTF-8"));
                }catch(Exception e){main.post(()->toast("Không xuất được tệp"));return;}
                main.post(()->toast("Đã xuất tệp"));
            }).start();
        }
    }
    AlertDialog scanDialog;
    final ScanCallback callback=new ScanCallback(){
        public void onScanResult(int type,ScanResult r){
            if(scanner==null)return;
            String id=r.getDevice().getAddress();
            if(found.containsKey(id))return;
            if(scanningRemote) {
                if(devices.containsKey(id))return;
                if(remote!=null && id.equals(remote.id) && remote.ready)return;
            } else {
                if(devices.containsKey(id))return;
                if(remote!=null && id.equals(remote.id))return;
            }
            found.put(id,r);
            String raw=r.getScanRecord()==null?null:r.getScanRecord().getDeviceName();
            String label=raw==null?"BLE":raw;
            boolean looksRemote = label.toLowerCase(Locale.ROOT).contains("remote");
            String btnLabel = label+"  ·  "+id + (looksRemote ? " [Remote]" : "");
            btn(scanList, btnLabel, looksRemote && scanningRemote ? TEAL : PALE, ()->{
                if(scanningRemote) {
                    if(devices.containsKey(id)){toast("Thiết bị đang dùng làm cảm biến IMU");return;}
                    if(remote!=null) remote.close();
                    remote = new RemoteButton(Studio.this, r.getDevice(), label);
                    remote.connect();
                    refreshRemoteUi();
                    toast("Đang kết nối ESP Remote: "+label);
                    stopScan();
                    if(scanDialog!=null) scanDialog.dismiss();
                    return;
                }
                if(devices.containsKey(id))return;
                if(remote!=null && id.equals(remote.id)){toast("Thiết bị đang dùng làm ESP Remote");return;}
                Sensor s=new Sensor(Studio.this,r.getDevice(),label,getPreferences(0).getString(id,"Vị trí "+(devices.size()+1)));
                devices.put(id,s);s.connect();refreshDevices();
                toast("Đã chọn "+label+" • "+id);
            });
        }
        public void onScanFailed(int err){toast("Không quét được BLE • "+err);stopScan();}
    };
    final Runnable endScan=this::stopScan;
    void stopScan(){
        main.removeCallbacks(endScan);
        if(scanner!=null)try{scanner.stopScan(callback);}catch(Exception ignored){}
        scanner=null;
    }
    void scan(boolean forRemote){
        scanningRemote = forRemote;
        String[] perms=Build.VERSION.SDK_INT>=31?new String[]{"android.permission.BLUETOOTH_SCAN","android.permission.BLUETOOTH_CONNECT"}:
            new String[]{"android.permission.ACCESS_FINE_LOCATION"};
        for(String p:perms)if(checkSelfPermission(p)!=PackageManager.PERMISSION_GRANTED){requestPermissions(perms,7);return;}
        stopScan();
        BluetoothAdapter adapter=getSystemService(BluetoothManager.class).getAdapter();
        if(adapter==null||!adapter.isEnabled()){toast("Hãy bật Bluetooth");return;}
        scanner=adapter.getBluetoothLeScanner();if(scanner==null){toast("Không có bộ quét BLE");return;}
        found.clear();ScrollView pane=new ScrollView(this);scanList=box(null,false);pane.addView(scanList);
        text(scanList, forRemote
                ? "Chạm vào ESP32-Remote để kết nối nút bấm điều khiển (quét 20 giây)."
                : "Chạm từng cảm biến để kết nối. Quét trong 20 giây.", 15, MUTED);
        scanDialog = new AlertDialog.Builder(this)
            .setTitle(forRemote ? "Chọn ESP Remote" : "Chọn thiết bị")
            .setView(pane).setPositiveButton("Xong",null)
            .setOnDismissListener(d->{stopScan(); scanDialog=null;}).show();
        try{scanner.startScan(callback);main.postDelayed(endScan,20000);}catch(Exception ex){stopScan();toast("Không thể quét BLE");}
    }
    public void onRequestPermissionsResult(int req,String[] p,int[] grants){
        super.onRequestPermissionsResult(req,p,grants);
        if(req==7&&grants.length>0){for(int g:grants)if(g!=0){toast("Cần cấp quyền để quét BLE");return;}scan(scanningRemote);}
    }
    void refreshDevices(){
        if(seq.busy()||dead)return;
        peers.removeAllViews();
        for(Sensor s:devices.values()){
            text(peers,s.position+" • "+s.status,17,s.ready?TEAL:RED);
            text(peers,s.name+"  "+s.id,13,MUTED);
            LinearLayout row=box(peers,true);
            btn(row,"Vị trí đeo",PALE,()->{
                EditText edit=new EditText(this);edit.setText(s.position);
                new AlertDialog.Builder(this).setTitle("Ví dụ • Cổ tay trái").setView(edit).setPositiveButton("Lưu",(d,i)->{
                    String pos=edit.getText().toString().trim();
                    if(!pos.isEmpty()){s.position=pos;getPreferences(0).edit().putString(s.id,pos).apply();refreshDevices();}
                }).setNegativeButton("Hủy",null).show();
            });
            if(s.link==null)btn(row,"Nối lại",TEAL,()->{
                Sensor retry=new Sensor(this,s.device,s.name,s.position);devices.put(s.id,retry);retry.connect();refreshDevices();
            });
            btn(row,"Bỏ",PALE,()->{s.close();devices.remove(s.id);refreshDevices();});
        }
    }
    public long now(){return SystemClock.elapsedRealtime();}
    boolean failed;
    public boolean send(String id,String cmd){
        boolean ok=devices.get(id).send(cmd);
        event(id,(ok?"Gửi ":"Lỗi gửi ")+cmd);return ok;
    }
    static String quote(String s){return "\""+s.replace("\"","\"\"").replace("\n"," ").replace("\r"," ")+"\"";}
    long origin;
    void row(String id,String event,String values,long at,int stepIndex){
        if(log==null||failed)return;
        Sensor sensor=devices.get(id);
        try{
            log.write((at-origin)+","+System.currentTimeMillis()+","+id+","+quote(sensor==null?"":sensor.position)+","+(stepIndex+1)+","+seq.steps.get(stepIndex).code+","+quote(event)+","+values
                +","+(seq.segmentIndex+1)+","+quote(seq.segment().name)+","+(stepIndex-seq.segmentStart+1)+","+seq.segment().hz+"\n");
            if(!event.equals("IMU")||sensor.count%100==0)log.flush();
        }catch(IOException e){
            failed=true;main.post(()->seq.abort("Không ghi được dữ liệu"));
        }
    }
    public void event(String id,String message){row(id,message,",,,,,,",now(),seq.index);}
    void lost(Sensor s){
        if(seq.busy())seq.abort(s.position+" • "+s.status);
        else refreshDevices();
    }
    void writeFailed(Sensor s){
        if(seq.busy())seq.abort("Lỗi ghi lệnh ở "+s.position);
        else toast("Lỗi gửi lệnh "+s.position);
    }
    void frame(Sensor s,String line,long at){
        if(!seq.busy())return;
        if(line.startsWith("writing to file:") || line.startsWith("DATASET:SAVED,")){
            s.remoteFile=line.substring(line.startsWith("DATASET:")?"DATASET:SAVED,".length():"writing to file:".length()).trim();
            if(line.startsWith("writing")) { event(s.id,line); return; }
        }
        if(line.startsWith("RECORD:") || line.startsWith("RESULT:")){
            String[] status=line.substring(7).split(",");
            if(status.length>=2)try{s.sdSamples=Long.parseLong(status[1]);}catch(NumberFormatException ignored){}
            if(line.startsWith("RESULT:")) event(s.id,line);
            return;
        }
        if(line.startsWith("DATASET:")||line.equals("SD_FAIL")||line.startsWith("STOP:")||line.startsWith("ERR")){
            Sequence.Phase previous=seq.phase;
            seq.message(s.id,line);
            if(previous==Sequence.Phase.START && seq.phase==Sequence.Phase.RECORD){
                main.removeCallbacks(pulse);
                pulse.run();
            }
            return;
        }
        Integer stepIndex=seq.recording.get(s.id);
        if(stepIndex==null)return;
        int colon=line.indexOf(':');
        if(colon>=0){
            String prefix=line.substring(0,colon).trim();
            if(!prefix.equalsIgnoreCase("IMU")&&!prefix.equalsIgnoreCase("DATA")&&!prefix.equalsIgnoreCase(seq.steps.get(stepIndex).code))return;
            line=line.substring(colon+1);
        }
        String[] fields=line.split(",",-1);
        if(fields.length!=6&&fields.length!=7)return;
        try{for(String value:fields)if(!Double.isFinite(Double.parseDouble(value)))return;}catch(NumberFormatException e){return;}
        row(s.id,"IMU",fields.length==6?","+line:line,at,stepIndex);s.count++;
    }
    ActionStrip liveStrip;
    void startRun(){
        if(seq.busy()||!speechReady()||!audioReady())return;
        if(devices.isEmpty()){toast("Chọn ít nhất một thiết bị");return;}
        HashSet<String> positions=new HashSet<>();
        for(Sensor s:devices.values()){
            if(!s.ready||s.writing){toast("Chưa sẵn sàng • "+s.position);return;}
            if(!positions.add(s.position.toLowerCase(Locale.ROOT))){toast("Đặt tên riêng cho từng vị trí đeo");return;}
            s.count=0;
            s.remoteFile="";
            s.sdSamples=-1;
        }
        if(queue.isEmpty()&&name!=null&&!save())return;
        ArrayList<Sequence.Segment> runPlans=new ArrayList<>();
        int autoFixed = 0;
        for(Plan item:queue.isEmpty()?Collections.singletonList(plan):queue) {
            PlanTransitions.Result res = PlanTransitions.normalize(item.items, actions);
            autoFixed += res.inserted;
            runPlans.add(new Sequence.Segment(item.name, item.hz, res.steps));
        }
        if (autoFixed > 0) toast("Đã tự chèn " + autoFixed + " bước chuyển trạng thái cho kịch bản");
        previewId=null;voice.stop();
        runFiles.clear();
        session=null;
        failed=false;
        drawRun();
        seq.beginQueue(runPlans,devices.keySet(),remoteMode);
        if(seq.busy())pulse.run();
    }
    public boolean openSegment(){
        origin=now();
        nextStatus=origin+1000;
        for(Sensor sensor:devices.values()){
            sensor.count=0;
            sensor.sdSamples=-1;
            sensor.remoteFile="";
        }
        String stamp=new java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm-ss-SSS",Locale.US).format(new Date());
        String label=seq.segment().name.replaceAll("[^\\p{L}\\p{N}]+","_");
        if(label.length()>40) label=label.substring(0,40);
        String fileName=stamp+String.format(Locale.US,"_%02d_",seq.segmentIndex+1)+label+".csv";
        File target=new File(runs,fileName);
        try{
            if(!target.createNewFile()) return false;
            log=new BufferedWriter(new OutputStreamWriter(new FileOutputStream(target),"UTF-8"),65536);
            log.write("elapsed_ms,epoch_ms,device,position,step,action,event,device_ms,ax,ay,az,gx,gy,gz,plan_index,plan_name,plan_step,hz\n");
            session=target;
            runFiles.add(target);
            event("","Thu gộp • "+seq.segment().name+" • "+seq.segment().hz+" Hz"+(remoteMode?" • Nút bấm":""));
            return !failed;
        }catch(IOException e){
            closeLog();
            failed=true;
            return false;
        }
    }
    public boolean closeSegment(){
        event("","Cả nhóm đã lưu kịch bản");
        closeLog();
        return !failed;
    }
    void triggerAdvance(String source){
        if(!seq.canPress())return;
        if(seq.remoteMode && seq.phase==Sequence.Phase.RECORD && now()-seq.start<300)return;
        manualButton.setEnabled(false);
        event("", "Nguồn nút • "+source);
        seq.press();
        main.removeCallbacks(pulse);
        pulse.run();
    }
    void drawRun(){
        remoteStatusView = null;
        transitionWarn = null;
        fixTransitionsBtn = null;
        body.removeAllViews();body.requestFocus();scroll.scrollTo(0,0);
        runTitle=text(body,plan.name,21,INK);LinearLayout panel=card(body);
        runTitle.setMaxLines(2);
        runTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        clock=text(panel,"",24,TEAL);
        remoteRunStatus = text(panel, "", 14, MUTED);
        remoteRunStatus.setVisibility(remoteMode ? View.VISIBLE : View.GONE);
        manualButton=btn(panel,"",TEAL,()->triggerAdvance("Màn hình"));
        manualButton.setMinHeight(dp(remoteMode ? 78 : 58));
        manualButton.setTextSize(remoteMode ? 18 : 17);
        manualButton.setVisibility(View.GONE);
        liveStrip=new ActionStrip(this,panel);
        details=text(panel,"",15,INK);
        btn(body,"Dừng toàn bộ",RED,()->{seq.abort("Đã dừng theo yêu cầu");voice.stop();render();});
        text(body, remoteMode
                ? "Chế độ nút bấm: Không giới hạn thời gian, không tiếng bíp. Nhấn nút trên ESP Remote hoặc nút lớn trên màn hình để chuyển trạng thái."
                : "Chỉ chuyển động tác khi nghe bíp. Giữ màn hình này mở trong suốt phiên thu.", 14, MUTED);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    final Runnable pulse=new Runnable(){
        public void run(){
            if(!seq.busy()||dead)return;
            seq.tick();
            if(seq.phase==Sequence.Phase.RECORD && now()>=nextStatus){
                nextStatus=now()+1000;
                for(Sensor sensor:devices.values()){
                    if(!sensor.writing && sensor.ready && !sensor.send("STATUS")){
                        seq.abort("Không đọc được trạng thái "+sensor.position);
                        break;
                    }
                }
            }
            render();
            if(seq.busy())main.postDelayed(this,Math.min(150,Math.max(1,seq.nextWake()-now())));
        }
    };
    void render(){
        if(!seq.busy())return;
        String title;
        switch(seq.phase){
            case SPEAK:title=seq.remoteMode?"Đang đọc bước":"Đang đọc";break;
            case READY:title=seq.remoteMode?"Chờ nhấn nút để bắt đầu":"Sẵn sàng";break;
            case START:title=(seq.remoteMode?"Đang chuyển nhãn · ":"Chờ bíp · ")+seq.pending.size()+" thiết bị";break;
            case RECORD:
                title=seq.remoteMode ? "Đang thu · Chờ bấm nút chuyển"
                        : (seq.manualStep() ? "Đã thu "+duration((now()-seq.start)/100*100)
                                             : duration((Math.max(0,seq.deadline-now()+99)/100)*100));
                break;
            case ABORT:title="Đang dừng nhóm";break;
            default:title="Đang lưu dữ liệu";
        }
        manualButton.setVisibility(seq.canPress()?View.VISIBLE:View.GONE);
        if(seq.canPress()){
            manualButton.setText(seq.buttonText());
            manualButton.setEnabled(seq.phase==Sequence.Phase.READY || now()-seq.start>=300);
        }
        refreshRemoteUi();
        clock.setText(seq.current().vi+"\n"+title);
        Sequence.Segment current=seq.segment();
        liveStrip.follow(seq,now());
        if(!current.name.contentEquals(runTitle.getText())) runTitle.setText(current.name);
        StringBuilder b=new StringBuilder();
        if(seq.segments.size()>1)b.append("Kịch bản ").append(seq.segmentIndex+1).append(" / ").append(seq.segments.size()).append("\n");
        b.append("Bước "+seq.localStep()+" / "+current.items.size()+"  ·  "+current.hz+" Hz\n");
        if(seq.hasNext())b.append(seq.localStep()==current.items.size()?"Kịch bản sau • ":"Tiếp theo • ").append(seq.steps.get(seq.index+1).vi).append("\n");
        if(seq.remoteMode) {
            if(seq.phase==Sequence.Phase.READY) b.append("Nhấn nút trên ESP Remote hoặc nút trên màn hình để bắt đầu.\n");
            else if(seq.phase==Sequence.Phase.RECORD) b.append("Đang thu nhãn hiện tại. Nhấn nút khi muốn chuyển bước.\n");
        } else {
            if(seq.canPress()) b.append("Bấm khi sẵn sàng. Chờ bíp để chuyển.\n");
            else if(seq.phase==Sequence.Phase.RECORD&&seq.announced)b.append("Giữ động tác hiện tại đến khi nghe bíp.\n");
        }
        for(Sensor s:devices.values()){
            b.append("\n").append(s.position).append("  ·  ").append(s.ready?s.count+" mẫu BLE":s.status);
            if(s.sdSamples>=0)b.append(" · ").append(s.sdSamples).append(" mẫu SD");
            if(!s.remoteFile.isEmpty())b.append("\n").append(s.remoteFile);
        }
        details.setText(b);
    }
    void closeLog(){
        if(log!=null)try{log.close();}catch(IOException e){failed=true;}
        log=null;
    }
    public void finish(String err){
        main.removeCallbacks(pulse);voice.stop();
        liveStrip=null;
        remoteRunStatus=null;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        outcome=err==null?"Đã nhận xác nhận lưu từ cả nhóm":err;
        event("",outcome);closeLog();
        StringBuilder b=new StringBuilder(failed?"Lỗi ghi CSV. Kiểm tra bộ nhớ.":outcome);
        for(Sensor s:devices.values()){
            b.append("\n").append(s.position).append(" • ").append(s.count).append(" mẫu BLE");
            if(!s.remoteFile.isEmpty()) b.append(" • ").append(s.remoteFile);
        }
        if(!runFiles.isEmpty()) b.append("\n").append(runFiles.size()).append(" tệp CSV · mỗi kịch bản một tệp");
        if(session!=null) b.append("\n").append(session.getName());
        if(err!=null)for(Sensor s:devices.values()){s.close();s.status="Cần kết nối lại";}
        if(!dead){
            setup();
            AlertDialog.Builder result=new AlertDialog.Builder(this)
                    .setTitle(err==null&&!failed?"Kết thúc phiên":"Phiên chưa hoàn tất")
                    .setMessage(b).setPositiveButton("Đóng",null);
            if(!runFiles.isEmpty())result.setNeutralButton("Xuất CSV",(d,i)->selectCsv(runFiles.toArray(new File[0])));
            result.show();
        }
    }
    public void onBackPressed(){
        if(seq.busy()){toast("Hãy dừng toàn bộ và chờ lưu");return;}
        if(changed())confirm("Thoát và bỏ thay đổi chưa lưu?",()->super.finish());else super.onBackPressed();
    }
    protected void onStop(){
        previewId=null;
        if(seq.busy())seq.abort("Phiên bị gián đoạn do rời màn hình");
        if(voice!=null)voice.stop();
        stopScan();super.onStop();
    }
    protected void onDestroy(){
        dead=true;
        if(seq.busy()){seq.abort("Đóng phiên");if(seq.busy())seq.end();}
        stopScan();
        for(Sensor s:devices.values())s.close();
        if(remote!=null){remote.close();remote=null;}
        if(voice!=null)voice.shutdown();
        if(tone!=null)tone.release();
        main.removeCallbacksAndMessages(null);closeLog();super.onDestroy();
    }
}
