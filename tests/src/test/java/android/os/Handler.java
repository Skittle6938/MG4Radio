package android.os;

import java.util.ArrayList;
import java.util.List;

/**
 * Remplace le Handler d'Android pendant les tests : une seule file, exécutée par advance() dans l'ordre des heures prévues,
 * sur le fil du test. Rien ne s'exécute tout seul.
 */
public class Handler {
    private static final class Task {
        final Handler handler; final Runnable run; final Object token; final long at;
        Task(Handler handler, Runnable run, Object token, long at) { this.handler = handler; this.run = run; this.token = token; this.at = at; }
    }

    private static final List<Task> queue = new ArrayList<>();

    public Handler() {}
    public Handler(Looper looper) {}

    public final boolean post(Runnable r) { return postAtTime(r, null, SystemClock.uptimeMillis()); }
    public final boolean postDelayed(Runnable r, long ms) { return postAtTime(r, null, SystemClock.uptimeMillis() + ms); }
    public final boolean postAtTime(Runnable r, long at) { return postAtTime(r, null, at); }
    public final boolean postAtTime(Runnable r, Object token, long at) {
        synchronized (queue) { queue.add(new Task(this, r, token, at)); }
        return true;
    }

    public final void removeCallbacks(Runnable r) { remove(r, null); }
    public final void removeCallbacksAndMessages(Object token) { remove(null, token); }

    private void remove(Runnable r, Object token) {
        synchronized (queue) {
            for (int i = queue.size() - 1; i >= 0; i--) {
                Task t = queue.get(i);
                if (t.handler == this && (r == null || t.run == r) && (token == null || t.token == token)) queue.remove(i);
            }
        }
    }

    /** Fait passer ce temps (SystemClock.now posé d'abord) ; chaque tâche s'exécute à son heure. */
    public static void advance(long ms) {
        long end = SystemClock.now + ms;
        for (Task t; (t = next(end)) != null; ) {
            SystemClock.now = Math.max(SystemClock.now, t.at);
            t.run.run();
        }
        SystemClock.now = end;
    }

    /** Première tâche prévue d'ici là, retirée de la file ; à la même heure, la plus ancienne. */
    private static Task next(long end) {
        synchronized (queue) {
            int first = -1;
            for (int i = 0; i < queue.size(); i++) if (queue.get(i).at <= end && (first < 0 || queue.get(i).at < queue.get(first).at)) first = i;
            return first < 0 ? null : queue.remove(first);
        }
    }

    /** Oublie tout ce qui est prévu. */
    public static void clear() { synchronized (queue) { queue.clear(); } }
}
