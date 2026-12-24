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

/** App-scoped save queue: disk I/O never blocks chart frames; results survive tab/rotation changes. */
public final class SessionSaveManager {
    public static final class Result {
        public final String eventId = UUID.randomUUID().toString();
        public final RecognitionItem item;
        public final boolean success;
        Result(RecognitionItem item, boolean success) { this.item = item; this.success = success; }
    }

    private static SessionSaveManager instance;
    public static synchronized SessionSaveManager get(Context context) {
        if (instance == null) instance = new SessionSaveManager(context.getApplicationContext());
        return instance;
    }
    private final LocalSessionStore store;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService writer = Executors.newSingleThreadExecutor();
    private final MutableLiveData<Result> notice = new MutableLiveData<>();
    private final ArrayDeque<Result> pending = new ArrayDeque<>();
    private final Set<String> inFlight = new HashSet<>();
    private SessionSaveManager(Context context) { store = new LocalSessionStore(context); }

    public LiveData<Result> notice() { return notice; }
    public Result peek() { return pending.peekFirst(); }
    public void acknowledge(String eventId) {
        if (pending.isEmpty() || !pending.peekFirst().eventId.equals(eventId)) return;
        pending.removeFirst();
        notice.setValue(pending.peekFirst());
    }

    /** Main-thread entry; repeated taps during the same write are ignored. */
    public void save(RecognitionItem item) {
        if (item == null) return;
        if (item.id == null || item.id.isEmpty()) item.id = UUID.randomUUID().toString();
        if (!inFlight.add(item.id)) return;
        writer.execute(() -> {
            boolean saved;
            try { saved = store.addRecognition(item); }
            catch (RuntimeException error) { saved = false; }
            Result result = new Result(item, saved);
            main.post(() -> {
                inFlight.remove(item.id);
                pending.addLast(result);
                notice.setValue(pending.peekFirst());
            });
        });
    }
}
