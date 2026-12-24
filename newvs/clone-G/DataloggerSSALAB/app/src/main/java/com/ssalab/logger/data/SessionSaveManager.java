package com.ssalab.logger.data;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.ssalab.logger.model.RecognitionItem;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/* JADX INFO: loaded from: classes8.dex */
public final class SessionSaveManager {
    private static SessionSaveManager instance;
    private final LocalSessionStore store;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService writer = Executors.newSingleThreadExecutor();
    private final MutableLiveData<Result> notice = new MutableLiveData<>();
    private final ArrayDeque<Result> pending = new ArrayDeque<>();
    private final Set<String> inFlight = new HashSet();

    public static final class Result {
        public final String eventId = UUID.randomUUID().toString();
        public final RecognitionItem item;
        public final boolean success;

        Result(RecognitionItem recognitionItem, boolean z) {
            this.item = recognitionItem;
            this.success = z;
        }
    }

    private SessionSaveManager(Context context) {
        this.store = new LocalSessionStore(context);
    }

    public static synchronized SessionSaveManager get(Context context) {
        if (instance == null) {
            instance = new SessionSaveManager(context.getApplicationContext());
        }
        return instance;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$save$0(RecognitionItem recognitionItem, Result result) {
        this.inFlight.remove(recognitionItem.id);
        this.pending.addLast(result);
        this.notice.setValue(this.pending.peekFirst());
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$save$1(final RecognitionItem recognitionItem) {
        boolean zAddRecognition;
        try {
            zAddRecognition = this.store.addRecognition(recognitionItem);
        } catch (RuntimeException e) {
            zAddRecognition = false;
        }
        final Result result = new Result(recognitionItem, zAddRecognition);
        this.main.post(new Runnable() { // from class: com.ssalab.logger.data.SessionSaveManager$$ExternalSyntheticLambda1
            @Override // java.lang.Runnable
            public final void run() {
                SessionSaveManager.this.lambda$save$0(recognitionItem, result);
            }
        });
    }

    public void acknowledge(String str) {
        if (this.pending.isEmpty() || !this.pending.peekFirst().eventId.equals(str)) {
            return;
        }
        this.pending.removeFirst();
        this.notice.setValue(this.pending.peekFirst());
    }

    public LiveData<Result> notice() {
        return this.notice;
    }

    public Result peek() {
        return this.pending.peekFirst();
    }

    public void save(final RecognitionItem recognitionItem) {
        if (recognitionItem == null) {
            return;
        }
        if (recognitionItem.id == null || recognitionItem.id.isEmpty()) {
            recognitionItem.id = UUID.randomUUID().toString();
        }
        if (this.inFlight.add(recognitionItem.id)) {
            this.writer.execute(new Runnable() { // from class: com.ssalab.logger.data.SessionSaveManager$$ExternalSyntheticLambda0
                @Override // java.lang.Runnable
                public final void run() {
                    SessionSaveManager.this.lambda$save$1(recognitionItem);
                }
            });
        }
    }
}
