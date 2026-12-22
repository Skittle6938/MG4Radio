package android.os;

/** Remplace l'horloge d'Android pendant les tests (celle du framework appelle du code natif) : l'heure réelle, ou celle posée par now. */
public final class SystemClock {
    /** Heure tenue par un test (ms) ; -1 : l'heure réelle. Handler.advance la fait avancer. */
    public static volatile long now = -1;

    private SystemClock() {}

    public static long elapsedRealtime() { return now >= 0 ? now : System.nanoTime() / 1_000_000; }
    public static long uptimeMillis() { return elapsedRealtime(); }
    public static long elapsedRealtimeNanos() { return elapsedRealtime() * 1_000_000; }
}
