"""Exercise the real async save coordinator with controllable disk and main-loop boundaries."""
from pathlib import Path
import subprocess, tempfile

project=Path(__file__).resolve().parents[1]/'app/src/main/java/com/ssalab/logger'
stubs={
'android/content/Context.java': 'package android.content; public class Context {public Context getApplicationContext(){return this;}}',
'android/os/Looper.java': 'package android.os; public class Looper {public static Looper getMainLooper(){return new Looper();}}',
'android/os/Handler.java': '''package android.os;
public class Handler {
 public static final java.util.concurrent.BlockingQueue<Runnable> q=new java.util.concurrent.LinkedBlockingQueue<>();
 public Handler(Looper l){} public void post(Runnable r){q.add(r);}
 public static void next() throws Exception {Runnable r=q.poll(3,java.util.concurrent.TimeUnit.SECONDS);if(r==null)throw new AssertionError("Missing main callback");r.run();}
}''',
'androidx/lifecycle/LiveData.java': 'package androidx.lifecycle;public class LiveData<T> {protected T value;public T getValue(){return value;}}',
'androidx/lifecycle/MutableLiveData.java': 'package androidx.lifecycle;public class MutableLiveData<T> extends LiveData<T> {public void setValue(T v){value=v;}}',
'com/ssalab/logger/data/LocalSessionStore.java': '''package com.ssalab.logger.data;
public class LocalSessionStore {
 public static final java.util.concurrent.Semaphore entered=new java.util.concurrent.Semaphore(0),release=new java.util.concurrent.Semaphore(0);
 public static volatile int writes;public static volatile boolean success=true,crash;public static volatile Thread thread;
 public LocalSessionStore(android.content.Context c){}
 public boolean addRecognition(com.ssalab.logger.model.RecognitionItem item){
  thread=Thread.currentThread();writes++;entered.release();
  try {if(!release.tryAcquire(3,java.util.concurrent.TimeUnit.SECONDS))throw new AssertionError("Disk was never released");}
  catch(InterruptedException e){throw new AssertionError(e);}
  if(crash)throw new IllegalStateException("Simulated storage failure");return success;
 }
}''',
'com/ssalab/logger/data/SessionSaveTest.java': '''package com.ssalab.logger.data;
import android.content.Context;import android.os.Handler;import com.ssalab.logger.model.RecognitionItem;
public class SessionSaveTest {
 static int checks;static void ok(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
 static void waitForDisk() throws Exception {ok(LocalSessionStore.entered.tryAcquire(3,java.util.concurrent.TimeUnit.SECONDS),"Disk task starts");}
 public static void main(String[] args) throws Exception {
  SessionSaveManager manager=SessionSaveManager.get(new Context());RecognitionItem item=new RecognitionItem();
  manager.save(item);waitForDisk();manager.save(item);manager.save(item);
  ok(!item.id.isEmpty(),"Session has an identity before asynchronous writing");
  ok(LocalSessionStore.writes==1,"Repeated save while a write is pending cannot duplicate it");
  ok(LocalSessionStore.thread!=Thread.currentThread(),"Disk write does not block the UI thread");
  ok(manager.peek()==null && manager.notice().getValue()==null,"Success cannot be announced before commit returns");
  LocalSessionStore.release.release();Handler.next();
  SessionSaveManager.Result first=manager.peek();ok(first!=null&&first.success&&first.item==item,"Successful commit publishes the saved session");
  ok(SessionSaveManager.get(new Context()).peek()==first,"Activity recreation retains undelivered results");
  manager.acknowledge("wrong-event");ok(manager.peek()==first,"Unrelated acknowledgments cannot consume a notice");
  manager.acknowledge(first.eventId);ok(manager.peek()==null,"Displayed result cannot be delivered twice");
  LocalSessionStore.success=false;manager.save(new RecognitionItem());waitForDisk();LocalSessionStore.release.release();Handler.next();
  SessionSaveManager.Result failed=manager.peek();ok(!failed.success,"A failed commit never creates a success notice");
  manager.acknowledge(failed.eventId);LocalSessionStore.success=true;manager.save(failed.item);waitForDisk();LocalSessionStore.release.release();Handler.next();
  SessionSaveManager.Result retry=manager.peek();ok(retry.success&&retry.item.id.equals(failed.item.id),"Retry keeps the session identity for idempotent storage");
  ok(!retry.eventId.equals(failed.eventId),"Retry has a fresh delivery identity");manager.acknowledge(retry.eventId);
  LocalSessionStore.crash=true;manager.save(new RecognitionItem());waitForDisk();LocalSessionStore.release.release();Handler.next();
  ok(!manager.peek().success,"Storage exception produces a retryable failure, not a crash/success popup");
  manager.acknowledge(manager.peek().eventId);LocalSessionStore.crash=false;
  RecognitionItem second=new RecognitionItem(),third=new RecognitionItem();manager.save(second);manager.save(third);
  waitForDisk();LocalSessionStore.release.release();Handler.next();waitForDisk();LocalSessionStore.release.release();Handler.next();
  ok(manager.peek().item==second,"Multiple undelivered saves keep FIFO order");
  manager.acknowledge(manager.peek().eventId);ok(manager.peek().item==third,"Acknowledgment exposes the next waiting save");
  manager.acknowledge(manager.peek().eventId);ok(manager.peek()==null,"Queue drains without duplicate delivery");
  java.lang.reflect.Field worker=SessionSaveManager.class.getDeclaredField("writer");worker.setAccessible(true);
  ((java.util.concurrent.ExecutorService)worker.get(manager)).shutdown();
  System.out.println("PASS: "+checks+" async session-save checks (commit result, UI thread, retry, queue, recreation)");
 }
}'''
}
with tempfile.TemporaryDirectory(prefix='session_save_') as tmp:
    root=Path(tmp)
    for name,body in stubs.items():
        file=root/name;file.parent.mkdir(parents=True,exist_ok=True);file.write_text(body)
    sources=list(root.rglob('*.java'))+[project/'data/SessionSaveManager.java',project/'model/RecognitionItem.java',project/'model/RecognizedAction.java']
    subprocess.run(['java','com.sun.tools.javac.Main','-encoding','UTF-8','-d',str(root/'classes'),*map(str,sources)],check=True)
    subprocess.run(['java','-cp',str(root/'classes'),'com.ssalab.logger.data.SessionSaveTest'],check=True,timeout=20)
