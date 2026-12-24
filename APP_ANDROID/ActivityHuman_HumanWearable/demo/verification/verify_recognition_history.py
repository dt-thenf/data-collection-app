"""Exercise the production adapter against small view doubles, not an Android emulator."""
from pathlib import Path
import subprocess
import tempfile

project = Path(__file__).resolve().parents[1]
java = project / 'app/src/main/java/com/ssalab/logger'
stubs = {
    'androidx/annotation/NonNull.java': 'package androidx.annotation; public @interface NonNull {}',
    'android/content/Context.java': 'package android.content; public class Context {}',
    'android/view/View.java': '''package android.view; public class View {
        public static final int VISIBLE=0,GONE=8; public int visibility; public boolean enabled=true;
        public interface OnClickListener {void onClick(View v);} OnClickListener listener;
        public void setOnClickListener(OnClickListener l){listener=l;} public void click(){if(enabled&&listener!=null)listener.onClick(this);}
        public void setVisibility(int v){visibility=v;} public void setEnabled(boolean v){enabled=v;}
    }''',
    'android/view/ViewGroup.java': '''package android.view; public class ViewGroup extends View {
        public android.content.Context getContext(){return new android.content.Context();}
    }''',
    'android/view/LayoutInflater.java': '''package android.view; public class LayoutInflater {
        public static LayoutInflater from(android.content.Context c){return new LayoutInflater();}
    }''',
    'android/widget/TextView.java': '''package android.widget; public class TextView extends android.view.View {
        public String text="";public void setText(CharSequence s){text=s.toString();}
    }''',
    'androidx/recyclerview/widget/RecyclerView.java': '''package androidx.recyclerview.widget; public class RecyclerView {
        public static class ViewHolder {public ViewHolder(android.view.View v){}}
        public static abstract class Adapter<T extends ViewHolder> {
            public abstract T onCreateViewHolder(android.view.ViewGroup p,int t);
            public abstract void onBindViewHolder(T h,int p); public abstract int getItemCount();
            public int getItemViewType(int p){return 0;} public void notifyDataSetChanged(){}public void notifyItemChanged(int p){}
        }
    }''',
    'com/ssalab/logger/ui/report/HistoryRegression.java': '''package com.ssalab.logger.ui.report;
        import com.ssalab.logger.model.RecognitionItem;import java.util.*;import android.view.*;
        public class HistoryRegression {
            static int checks;static void ok(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
            public static void main(String[] args){
                List<String> deleted=new ArrayList<>();int[] clears={0}; List<String> opened=new ArrayList<>();
                RecognitionAdapter adapter=new RecognitionAdapter(i->deleted.add(i.id),()->clears[0]++, i->opened.add(i.id));
                ViewGroup parent=new ViewGroup();
                RecognitionAdapter.SummaryHolder summary=(RecognitionAdapter.SummaryHolder)adapter.onCreateViewHolder(parent,0);
                adapter.onBindViewHolder(summary,0);
                ok(adapter.getItemCount()==1&&summary.b.tvEmptyRecognition.visibility==View.VISIBLE,"Empty list keeps its summary and instruction");
                ok(!summary.b.btnClearRecognitionReports.enabled,"Empty list cannot clear phantom sessions");
                List<RecognitionItem> items=new ArrayList<>();
                for(int n=0;n<1000;n++){RecognitionItem i=new RecognitionItem();i.id="session-"+n;i.action=n==999?"Climbing":"Jumping";items.add(i);}
                adapter.submit(items);adapter.onBindViewHolder(summary,0);
                ok(adapter.getItemCount()==1001,"All 1000 old sessions remain reachable after the summary");
                ok(summary.b.tvEmptyRecognition.visibility==View.GONE&&summary.b.btnClearRecognitionReports.enabled,"Nonempty list shows sessions");
                RecognitionAdapter.Holder row=(RecognitionAdapter.Holder)adapter.onCreateViewHolder(parent,adapter.getItemViewType(1));
                adapter.onBindViewHolder(row,1);ok(row.b.tvRecognitionAction.text.equals("Phiên nhận diện cũ"),"First session has its own label");
                row.b.btnDeleteRecognition.click();ok(deleted.get(0).equals("session-0"),"Summary offset cannot delete the wrong first session");
                adapter.onBindViewHolder(row,1000);ok(row.b.tvRecognitionAction.text.equals("Phiên nhận diện cũ"),"Last session is bound after a long scroll");
                row.b.getRoot().click();ok(opened.get(0).equals("session-999"),"Open the selected session after recycling");
                row.b.btnDeleteRecognition.click();ok(deleted.get(1).equals("session-999"),"Recycled holder deletes the current last session");
                adapter.updateSummary(true,"Transition");adapter.onBindViewHolder(summary,0);
                ok(summary.b.tvReportAction.text.contains("Đang nhận diện"),"Display transition remains available");
                ok(adapter.getItemCount()==1001,"Live summary changes cannot truncate history");
                summary.b.btnClearRecognitionReports.click();ok(clears[0]==1,"Clear-all callback belongs to the header");
                adapter.submit(Collections.emptyList());adapter.onBindViewHolder(summary,0);
                ok(adapter.getItemCount()==1&&summary.b.tvEmptyRecognition.visibility==View.VISIBLE,"Cleared history returns to an accessible empty state");
                System.out.println("PASS: "+checks+" recognition-history checks (actual adapter, simulated views; gestures require Android)");
            }
        }'''
}
for name, fields in {
    'ItemRecognitionBinding': ['tvRecognitionAction', 'tvRecognitionTime', 'tvRecognitionDuration', 'btnDeleteRecognition'],
    'ViewRecognitionSummaryBinding': ['tvReportScore', 'tvReportLevel', 'tvReportAction', 'tvReportSamples',
                                     'tvReportComment', 'tvReportSuggestion', 'tvEmptyRecognition', 'btnClearRecognitionReports']
}.items():
    stubs[f'com/ssalab/logger/databinding/{name}.java'] = (
        'package com.ssalab.logger.databinding; public class ' + name + ' {'
        + ''.join('public android.widget.TextView ' + f + '=new android.widget.TextView();' for f in fields)
        + 'private final android.view.View root=new android.view.View(); public android.view.View getRoot(){return root;}'
        + f'public static {name} inflate(android.view.LayoutInflater i,android.view.ViewGroup p,boolean b){{return new {name}();}}' + '}')
import re
fields={}
for kind,name in re.findall(r'R\.(\w+)\.(\w+)',(java/'ui/ActivityPresentation.java').read_text()): fields.setdefault(kind,set()).add(name)
stubs['com/ssalab/logger/R.java']='package com.ssalab.logger; public class R {'+''.join('public static class '+k+'{'+''.join('public static final int '+n+'='+str(i+1)+';' for i,n in enumerate(sorted(ns)))+'}' for k,ns in fields.items())+'}'
with tempfile.TemporaryDirectory(prefix='history_checks_') as tmp:
    root = Path(tmp)
    for name, body in stubs.items():
        f = root / name
        f.parent.mkdir(parents=True, exist_ok=True)
        f.write_text(body, encoding='utf-8')
    sources = list(root.rglob('*.java')) + [java / 'ui/report/RecognitionAdapter.java', java / 'model/RecognitionItem.java', java / 'model/RecognizedAction.java', java/'ui/ActivityPresentation.java', java/'data/ActivityStateFilter.java', java/'data/RecognitionResult.java']
    subprocess.run(['java', 'com.sun.tools.javac.Main', '-encoding', 'UTF-8', '-d', str(root / 'classes'), *map(str, sources)], check=True)
    subprocess.run(['java', '-cp', str(root / 'classes'), 'com.ssalab.logger.ui.report.HistoryRegression'], check=True)
