package com.ssalab.extra;

import java.util.*;
import java.io.*;
import org.json.*;
import android.util.AtomicFile;
import android.content.Context;

final class Plan {
    String name="Kịch bản mới",id=UUID.randomUUID().toString();
    int hz=50;
    final ArrayList<Sequence.Step> items=new ArrayList<>();
    static LinkedHashMap<String,String> catalog(Context c) throws Exception {
        LinkedHashMap<String,String> map=new LinkedHashMap<>();
        Class<?> type=Class.forName("com.ssalab.logger.data.CollectionActions");
        for(Object item:(List<?>)type.getMethod("all",Context.class).invoke(null,c)){
            Class<?> k=item.getClass();
            map.put((String)k.getField("code").get(item),(String)k.getField("vi").get(item));
        }
        return map;
    }
    long total(){
        long sum=0;for(Sequence.Step s:items)sum+=s.millis;return sum;
    }
    String json() throws JSONException {
        JSONArray steps=new JSONArray();
        for(Sequence.Step s:items)steps.put(new JSONObject().put("action",s.code).put("vi",s.vi).put("seconds",s.millis/1000.0));
        return new JSONObject().put("name",name).put("hz",hz).put("steps",steps).toString(2);
    }
    static int number(Object n){
        if(!(n instanceof Number)||((Number)n).doubleValue()!=((Number)n).intValue())throw new IllegalArgumentException("Tần số phải là số nguyên");
        return ((Number)n).intValue();
    }
    static Plan parse(String text,Map<String,String> actions)throws Exception{
        JSONObject j=new JSONObject(text);
        Plan p=new Plan();
        if(!(j.get("name") instanceof String)||(p.name=j.getString("name").trim()).isEmpty())throw new IOException("Thiếu tên kịch bản");
        if(j.has("hz"))p.hz=number(j.get("hz"));
        if(p.hz!=50&&p.hz!=100)throw new IOException("Chọn 50 hoặc 100 Hz");
        JSONArray steps=j.getJSONArray("steps");
        if(steps.length()==0)throw new IOException("Kịch bản trống");
        for(int i=0;i<steps.length();i++){
            JSONObject step=steps.getJSONObject(i);
            String code=step.getString("action");
            if(!actions.containsKey(code))throw new IOException("Bước "+(i+1)+" chưa có mã "+code+". Thêm hoạt động trong màn hình thu đơn trước.");
            Object duration=step.get("seconds");
            if(!(duration instanceof Number))throw new IOException("Thời lượng bước "+(i+1)+" phải là số");
            p.items.add(new Sequence.Step(code,actions.get(code),((Number)duration).doubleValue()));
        }
        return p;
    }
    static String read(InputStream in)throws IOException{
        try(Reader r=new InputStreamReader(in,"UTF-8")){
            StringBuilder b=new StringBuilder();char[] buf=new char[4096];int n;
            while((n=r.read(buf))!=-1)b.append(buf,0,n);
            return b.toString();
        }
    }
    File file(File dir){return new File(dir,id+".json");}
    void save(File dir)throws Exception{
        if(name.trim().isEmpty()||items.isEmpty())throw new IOException("Nhập tên và thêm ít nhất một bước");
        AtomicFile a=new AtomicFile(file(dir));
        FileOutputStream out=a.startWrite();
        try{out.write(json().getBytes("UTF-8"));a.finishWrite(out);}
        catch(Exception e){a.failWrite(out);throw e;}
    }
}
