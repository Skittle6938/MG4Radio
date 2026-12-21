package app.mg4dash.radiodash;

import android.os.SystemClock;
import android.util.Log;

/**
 * Ce que font les tuners, en lignes courtes du journal de Radio Dash. La radio d'origine les écrit sous son propre nom,
 * et le journal exporté par MG4Dash ne garde que ses lignes qui parlent de bande ou de source : aucune de celles-ci.
 * Sur SWI165, le DAB+ ne trouvait rien et le scan AM restait sur 522 sans que le journal dise pourquoi (MG4Radio #33).
 * Tuner FM/AM (RadioTuner) : contrôle perdu ou repris (une autre appli qui ouvre le tuner le prend), erreurs, accords
 * ratés, antenne, bande réglée. Tuner DAB+ : erreurs, nombre de stations de sa liste, service écouté.
 * Appelé par les rappels de RadioService (dash/smali), sur le fil du tuner : jamais d'exception, rien d'autre que le
 * journal, et une ligne seulement quand quelque chose change.
 */
public final class TunerLog {
    private TunerLog() {}

    private static final String TAG = "RadioDash";
    /** Même nombre de stations DAB+ : redit au plus une fois par minute. */
    static final long DAB_LIST_REPEAT_MS = 60_000;

    private static String lastConfig, lastDabMain;
    private static int lastDabList = -1;
    private static long lastDabListAt;

    /** RadioTuner.Callback.onControlChanged : perdu quand une autre appli prend le tuner. */
    public static void control(boolean control) {
        Log.i(TAG, control ? "tuner : contrôle repris" : "tuner : contrôle perdu, pris par une autre appli");
    }

    /** RadioTuner.Callback.onError (RadioTuner.ERROR_…). */
    public static void error(int status) {
        Log.w(TAG, "tuner : erreur " + status + errorName(status));
    }

    /** RadioTuner.Callback.onTuneFailed (RadioManager.STATUS_…) et la station visée. */
    public static void tuneFailed(int result, Object selector) {
        String what = "";
        try {
            if (selector != null) what = " (" + cut(selector.toString(), 120) + ")";
        } catch (Throwable ignored) {}
        Log.w(TAG, "tuner : accord raté " + result + statusName(result) + what);
    }

    /** RadioTuner.Callback.onAntennaState. */
    public static void antenna(boolean connected) {
        Log.i(TAG, connected ? "tuner : antenne branchée" : "tuner : antenne absente");
    }

    /** RadioTuner.Callback.onConfigurationChanged : bande réglée sur le tuner (type, limites, pas). */
    public static synchronized void config(Object bandConfig) {
        String line = "tuner : bande " + configText(bandConfig);
        if (line.equals(lastConfig)) return;
        lastConfig = line;
        Log.i(TAG, line);
    }

    /** DabTunerCallback.onError. */
    public static void dabError(int code) {
        Log.w(TAG, "tuner DAB+ : erreur " + code);
    }

    /** DabTunerCallback.onDabStationListInfoChanged : stations que le tuner a trouvées (0 = aucune). */
    public static void dabList(Object info) {
        dabListAt(info == null ? -1 : intOf(info, "getListNum"), SystemClock.elapsedRealtime());
    }

    static synchronized void dabListAt(int n, long now) {
        if (n == lastDabList && now - lastDabListAt < DAB_LIST_REPEAT_MS) return;
        lastDabList = n;
        lastDabListAt = now;
        Log.i(TAG, "tuner DAB+ : liste de " + n + " stations");
    }

    /** Tests : oublie les dernières lignes écrites. */
    static synchronized void reset() {
        lastConfig = lastDabMain = null;
        lastDabList = -1;
        lastDabListAt = 0;
    }

    /** DabTunerCallback.onDabMainInfoChanged : service écouté, seulement quand il change. */
    public static synchronized void dabMain(Object info) {
        String line = "tuner DAB+ : service " + dabText(info);
        if (line.equals(lastDabMain)) return;
        lastDabMain = line;
        Log.i(TAG, line);
    }

    // ── Textes ───────────────────────────────────────────────────────────────

    static String errorName(int status) {
        switch (status) {
            case 0: return " (panne du tuner)";
            case 1: return " (service radio mort)";
            case 2: return " (annulé)";
            case 3: return " (recherche trop longue)";
            case 4: return " (réglage refusé)";
            case 5: return " (recherche de fond indisponible)";
            case 6: return " (recherche de fond ratée)";
            default: return "";
        }
    }

    static String statusName(int result) {
        switch (result) {
            case -1: return " (refusé)";
            case -19: return " (pas prêt)";
            case -22: return " (valeur refusée)";
            case -32: return " (service mort)";
            case -38: return " (opération impossible)";
            case -110: return " (délai dépassé)";
            default: return "";
        }
    }

    /** « FM 87500-108000 pas 100 » (AM 0, FM 1, FM HD 2, AM HD 3, autre type tel quel). */
    static String configText(Object c) {
        if (c == null) return "inconnue";
        int type = intOf(c, "getType");
        String name = type == 0 ? "AM" : type == 1 ? "FM" : type == 2 ? "FM HD" : type == 3 ? "AM HD" : "type " + type;
        return name + " " + intOf(c, "getLowerLimit") + "-" + intOf(c, "getUpperLimit") + " pas " + intOf(c, "getSpacing");
    }

    /** « 0xf201 multiplex 0xf001 fréquence 225648 ». */
    static String dabText(Object info) {
        if (info == null) return "aucun";
        long sid = longOf(info, "getServiceId");
        return "0x" + Long.toHexString(sid) + " multiplex 0x" + Integer.toHexString(intOf(info, "getEnsembleId"))
                + " fréquence " + intOf(info, "getFrequency");
    }

    private static String cut(String s, int max) { return s.length() <= max ? s : s.substring(0, max) + "…"; }

    private static int intOf(Object o, String getter) {
        try { return ((Number) o.getClass().getMethod(getter).invoke(o)).intValue(); } catch (Throwable t) { return -1; }
    }

    private static long longOf(Object o, String getter) {
        try { return ((Number) o.getClass().getMethod(getter).invoke(o)).longValue(); } catch (Throwable t) { return -1; }
    }
}
