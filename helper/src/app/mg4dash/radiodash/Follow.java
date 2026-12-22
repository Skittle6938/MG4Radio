package app.mg4dash.radiodash;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Favourites that follow their station from one city to another (MG4Radio #33).
 *
 * FM: a favourite is a frequency. Its station code (RDS PI) is learned once, from the code FmLogo last heard on that
 * frequency, and kept. Each frequency where FmLogo last heard that same code is a candidate, the most recently heard
 * first (the last active one). A frequency alone never counts: the same frequency carries other stations elsewhere,
 * so it is a candidate only once the favourite's code was received on it. When a favourite is chosen (tile, steering
 * wheel, MG4Dash), the code is checked as the RDS comes in: another code tries the next candidate. The tuner does not
 * always repeat the code when coming back to a frequency, so after CHECK_MS without one the code it gave for that
 * frequency since start-up decides; none at all on a frequency other than the saved one also tries the next. The saved
 * frequency comes last, as before. Exact code only: a regional variant of the station (another code) is not followed.
 *
 * DAB+: each favourite keeps the other codes under which its station was received (same name in another city), with
 * what is needed to tune them. A received code first: the saved one, then a remembered one, then the same name in the
 * tuner's list. Nothing received: the most recently received of them, so a favourite still plays the code that worked
 * last when the tuner's list is not up to date.
 *
 * The saved favourite never changes: codes and frequencies are only added. Removing the star forgets them. Writes stay
 * rare (eMMC): one per learned code, one per new DAB+ code, then at most one per code every SEEN_WRITE_MIN.
 */
final class Follow {
    private static final String TAG = "RadioDash";
    static final String PI_KEY = "rd_fav_pi_";
    static final String DAB_KEY = "rd_fav_dab_";
    /** Time for the RDS code to arrive after a tune, before the next frequency is tried. */
    static final long CHECK_MS = 5000;
    /** A frequency that did not give the favourite's code is skipped for this long. */
    static final long BAD_MS = 30 * 60_000L;
    /** At most this many frequencies tried for one choice of a favourite. */
    static final int MAX_TRIES = 4;
    /** A remembered DAB+ code's last reception is written again only after this many minutes. */
    static final long SEEN_WRITE_MIN = 6 * 60;
    /** Wall clock in minutes before 2025: not set yet (the head unit starts in 2019), receptions are not written. */
    static final long SANE_MIN = 28_928_160L;

    /** Context for callers without one (RadioStorage only); tests set it. */
    static Context context;

    private Follow() {}

    static Context ctx() { return context != null ? context : Stations.app(); }

    // ── FM ───────────────────────────────────────────────────────────────────

    /** What FmLogo learned from the RDS (its index and listening times); tests replace it. */
    interface Source {
        Map<Integer, Integer> codes(Context c);
        Map<Integer, Long> minutes(Context c);
        int listening(Context c);
        /** Code the tuner gave for this frequency since start-up, 0 if none. */
        int live(int khz);
    }

    static Source source = new Source() {
        @Override public Map<Integer, Integer> codes(Context c) { return FmLogo.codes(c); }
        @Override public Map<Integer, Long> minutes(Context c) { return FmLogo.heardMinutes(c); }
        @Override public int listening(Context c) { return FmLogo.listening(c); }
        @Override public int live(int khz) { return FmLogo.livePi(khz); }
    };

    /** Frequencies that did not give the expected code (kHz → until, elapsed ms). */
    private static final Map<Integer, Long> bad = new HashMap<>();

    /** Station code of the favourite saved on this frequency, learned once; 0 if never heard with RDS. */
    static int code(Context c, int orig) {
        if (c == null) return 0;
        try {
            SharedPreferences p = Stations.prefs(c);
            int v = p.getInt(PI_KEY + orig, 0);
            if (v > 0) return v;
            Integer heard = source.codes(c).get(orig);
            if (heard == null || !FmLogo.validPi(heard)) return 0;
            p.edit().putInt(PI_KEY + orig, heard).apply();
            return heard;
        } catch (Throwable t) {
            return 0;
        }
    }

    /**
     * Frequencies to try for a favourite, in order. While the saved frequency still carries the favourite's code (last
     * heard there), it stays first: nothing changes for those who do not travel, nor for a station saved on two
     * frequencies. Once another station was heard on it: the frequencies where the code was heard, the most recent
     * first, then the saved one. Only the saved frequency if the code is unknown.
     */
    static List<Integer> order(int orig, int pi, Map<Integer, Integer> codes, Map<Integer, Long> heard, Set<Integer> skip) {
        List<Integer> out = new ArrayList<>();
        Integer there = codes.get(orig);
        if (pi > 0 && (there == null || there == pi) && !skip.contains(orig)) out.add(orig);
        if (pi > 0) {
            List<Integer> others = new ArrayList<>();
            for (Map.Entry<Integer, Integer> e : codes.entrySet())
                if (e.getValue() == pi && e.getKey() != orig && !skip.contains(e.getKey())) others.add(e.getKey());
            final Map<Integer, Long> h = heard;
            Collections.sort(others, new Comparator<Integer>() {
                @Override public int compare(Integer x, Integer y) {
                    long a = at(h, x), b = at(h, y);
                    if (a != b) return a > b ? -1 : 1;
                    return x.compareTo(y);
                }
            });
            out.addAll(others);
        }
        if (!out.contains(orig)) out.add(orig);
        return out;
    }

    private static long at(Map<Integer, Long> h, int khz) {
        Long v = h.get(khz);
        return v == null ? Long.MIN_VALUE : v;
    }

    /** What FmLogo knows, read once for a whole list of favourites. */
    static final class Fm {
        final Context c;
        final Map<Integer, Integer> codes;
        final Map<Integer, Long> heard;
        final Set<Integer> skip;

        Fm(Context c) {
            this.c = c;
            codes = c == null ? new HashMap<Integer, Integer>() : source.codes(c);
            heard = c == null ? new HashMap<Integer, Long>() : source.minutes(c);
            skip = badNow();
        }

        /** Frequency to play for the favourite saved on orig. */
        int target(int orig) {
            if (c == null) return orig;
            return order(orig, code(c, orig), codes, heard, skip).get(0);
        }
    }

    private static Set<Integer> badNow() {
        Set<Integer> s = new HashSet<>();
        long now = now();
        synchronized (bad) {
            for (java.util.Iterator<Map.Entry<Integer, Long>> it = bad.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<Integer, Long> e = it.next();
                if (e.getValue() <= now) it.remove(); else s.add(e.getKey());
            }
        }
        return s;
    }

    static long clock = -1;   // tests: fixed time
    private static long now() {
        if (clock >= 0) return clock;
        try { return android.os.SystemClock.elapsedRealtime(); } catch (Throwable t) { return System.nanoTime() / 1_000_000; }
    }

    /** The check in progress after a favourite was chosen. */
    static final class Chase {
        final int orig, pi;
        int aimed;
        final Set<Integer> tried = new HashSet<>();
        volatile int gen;
        Chase(int orig, int pi, int aimed) { this.orig = orig; this.pi = pi; this.aimed = aimed; }
    }

    static Chase chase;
    private static int generation;
    private static volatile WeakReference<Context> radioService = new WeakReference<>(null);
    private static volatile Handler handler;

    /**
     * An FM favourite was chosen and this frequency tuned (tile, steering wheel, MG4Dash): its code is checked as the
     * RDS arrives. A frequency that is no favourite's, or a favourite never heard with RDS, is not checked (dial,
     * search: the user picked that frequency).
     */
    static void aimFm(Context c, Object storage, int khz) {
        synchronized (Follow.class) { chase = null; }
        if (c == null || storage == null) return;
        if (canTune(c) && radioService.get() != c) radioService = new WeakReference<>(c);
        try {
            List<?> favs = (List<?>) storage.getClass().getMethod("getFavoriteForBand", int.class).invoke(storage, 1);
            if (favs == null) return;
            int[] shown = Stations.fmShown(c, favs);   // the frequency each tile stands for
            for (int i = 0; i < favs.size(); i++) {
                int orig = Stations.channel(favs.get(i));
                int pi = code(c, orig);
                if (pi <= 0 || shown[i] != khz) continue;
                if (source.live(khz) == pi && source.listening(c) == khz) return;   // already playing it, code heard
                Chase ch = new Chase(orig, pi, khz);
                synchronized (Follow.class) { chase = ch; ch.gen = ++generation; }
                schedule(ch);
                return;
            }
        } catch (Throwable t) {
            Log.w(TAG, "favori FM suivi : " + t);
        }
    }

    /** RadioService.onRdsMainInfoChanged / onProgramInfoChanged (through FmLogo.rds): a code heard on a frequency. */
    static void heard(Context svc, final int khz, final int pi) {
        if (svc != null && radioService.get() != svc) radioService = new WeakReference<>(svc);
        final Chase ch;
        synchronized (Follow.class) { ch = chase; }
        if (ch == null || khz != ch.aimed) return;
        // Tuner callback thread: the check and any retune run on the main thread, like the timeout
        onMain(new Runnable() { @Override public void run() { check(ch, khz, pi); } });
    }

    private static void check(Chase ch, int khz, int pi) {
        synchronized (Follow.class) { if (chase != ch || khz != ch.aimed) return; }
        if (pi == ch.pi) {
            synchronized (Follow.class) { if (chase == ch) chase = null; }
            synchronized (bad) { bad.remove(khz); }
            Log.i(TAG, "favori FM " + ch.orig + " : station confirmée sur " + khz);
            return;
        }
        Log.i(TAG, "favori FM " + ch.orig + " : autre station sur " + khz);
        markBad(khz);
        next(ch);
    }

    /**
     * No code within CHECK_MS. The tuner does not always repeat it when coming back to a frequency: the code it gave for
     * this frequency since start-up decides. None at all: the next frequency, unless this is the saved one. The user
     * went elsewhere meanwhile: nothing more.
     */
    static void timeout(Chase ch) {
        synchronized (Follow.class) { if (ch == null || chase != ch) return; }
        Context svc = radioService.get();
        int cur = svc == null ? -1 : source.listening(svc);
        int live = source.live(ch.aimed);
        // Another frequency, or not FM any more (-1): the user went elsewhere, nothing is tuned behind their back
        if (svc == null || cur != ch.aimed || live == ch.pi || live == 0 && ch.aimed == ch.orig) {
            synchronized (Follow.class) { if (chase == ch) chase = null; }
            return;
        }
        Log.i(TAG, "favori FM " + ch.orig + (live == 0 ? " : pas de code sur " : " : autre station sur ") + ch.aimed);
        markBad(ch.aimed);
        next(ch);
    }

    private static void markBad(int khz) {
        synchronized (bad) { bad.put(khz, now() + BAD_MS); }
    }

    /** Next frequency of the favourite; the saved one at the end; then nothing more. */
    private static void next(Chase ch) {
        ch.tried.add(ch.aimed);
        Context svc = radioService.get();
        Context c = svc != null ? svc : ctx();
        int t = -1;
        if (ch.tried.size() < MAX_TRIES && c != null) {
            for (int k : order(ch.orig, ch.pi, source.codes(c), source.minutes(c), badNow()))
                if (!ch.tried.contains(k)) { t = k; break; }
        }
        if (t < 0 && !ch.tried.contains(ch.orig)) t = ch.orig;
        if (t < 0 || svc == null) {
            synchronized (Follow.class) { if (chase == ch) chase = null; }
            return;
        }
        ch.aimed = t;
        synchronized (Follow.class) { if (chase != ch) return; ch.gen = ++generation; }
        tuner.tune(svc, t);
        schedule(ch);
    }

    /** Tunes an FM frequency through RadioService (tuneRadioTune, as the steering wheel does); tests replace it. */
    interface Tuner { void tune(Context radioService, int khz); }

    static Tuner tuner = new Tuner() {
        @Override public void tune(Context svc, int khz) {
            if (svc == null) return;
            try {
                Object st = BridgeModel.newStation(khz, 1);
                for (Method m : svc.getClass().getMethods()) {
                    if (m.getName().equals("tuneRadioTune") && m.getParameterTypes().length == 1) {
                        m.invoke(svc, st);
                        Log.i(TAG, "favori FM : essai sur " + khz);
                        return;
                    }
                }
            } catch (Throwable t) { Log.w(TAG, "favori FM (accord) : " + t); }
        }
    };

    /** True for RadioService (the context the steering wheel and the RDS come with), which tunes FM. */
    private static boolean canTune(Context c) {
        for (Method m : c.getClass().getMethods())
            if (m.getName().equals("tuneRadioTune") && m.getParameterTypes().length == 1) return true;
        return false;
    }

    /** JVM tests: no main thread, so the work runs at once and timeout() is called directly. */
    static boolean inline;

    private static synchronized Handler main() {
        if (handler == null) handler = new Handler(Looper.getMainLooper());
        return handler;
    }

    private static void onMain(Runnable r) {
        if (inline) { r.run(); return; }
        try { main().post(r); } catch (Throwable t) { Log.w(TAG, "favori FM suivi : " + t); }
    }

    private static void schedule(final Chase ch) {
        if (inline) return;
        try {
            final int gen = ch.gen;
            main().postDelayed(new Runnable() {
                @Override public void run() { if (ch.gen == gen) timeout(ch); }
            }, CHECK_MS);
        } catch (Throwable ignored) { }
    }

    // ── DAB+ ─────────────────────────────────────────────────────────────────

    /** One code of a DAB+ favourite: the fields RadioDabStation needs, and when it was last received (minutes). */
    static final class Code {
        long sid, seen;
        int pty, ensembleId, frequencyIndex, type, frequencyChannel;
        String name = "", ensemble = "";

        String line() {
            return sid + ";" + seen + ";" + pty + ";" + ensembleId + ";" + frequencyIndex + ";" + type + ";" + frequencyChannel
                    + ";" + clean(name) + ";" + clean(ensemble);
        }

        static Code parse(String line) {
            String[] p = line.split(";", 9);
            if (p.length < 9) return null;
            try {
                Code k = new Code();
                k.sid = Long.parseLong(p[0]);
                k.seen = Long.parseLong(p[1]);
                k.pty = Integer.parseInt(p[2]);
                k.ensembleId = Integer.parseInt(p[3]);
                k.frequencyIndex = Integer.parseInt(p[4]);
                k.type = Integer.parseInt(p[5]);
                k.frequencyChannel = Integer.parseInt(p[6]);
                k.name = p[7];
                k.ensemble = p[8];
                return k.sid > 0 ? k : null;
            } catch (NumberFormatException e) {
                return null;
            }
        }

        static Code of(Object st, long seen) {
            Code k = new Code();
            k.sid = longOf(st, "getServiceId");
            k.seen = seen;
            k.pty = intOf(st, "getPty");
            k.ensembleId = intOf(st, "getEnsembleId");
            k.frequencyIndex = intOf(st, "getFrequencyIndex");
            k.type = intOf(st, "getType");
            k.frequencyChannel = intOf(st, "getFrequencyChannel");
            Object n = callQuiet(st, "getServiceName"), e = callQuiet(st, "getEnsembleName");
            k.name = n == null ? "" : n.toString().trim();
            k.ensemble = e == null ? "" : e.toString().trim();
            return k;
        }

        /** The radio's station for this code (to tune it while the tuner's list does not have it); null if it fails. */
        Object station() {
            try {
                Class<?> cls = Class.forName("com.android.car.radio.service.RadioDabStation");
                return cls.getConstructor(int.class, String.class, long.class, String.class, int.class, int.class, int.class, int.class)
                        .newInstance(pty, name, sid, ensemble, ensembleId, frequencyIndex, type, frequencyChannel);
            } catch (Throwable t) {
                return null;
            }
        }

        private static String clean(String s) { return s == null ? "" : s.replace(';', ' ').replace('\n', ' ').trim(); }
    }

    /** The favourite's own code first (its last reception only: line "sid;seen"), then the other codes. */
    static final class Codes {
        long ownSeen;
        final List<Code> others = new ArrayList<>();

        static Codes parse(String text) {
            Codes cs = new Codes();
            if (text == null || text.isEmpty()) return cs;
            String[] lines = text.split("\n");
            try { cs.ownSeen = Long.parseLong(lines[0].trim()); } catch (NumberFormatException ignored) { }
            for (int i = 1; i < lines.length; i++) {
                Code k = Code.parse(lines[i]);
                if (k != null) cs.others.add(k);
            }
            return cs;
        }

        String text() {
            StringBuilder b = new StringBuilder().append(ownSeen);
            for (Code k : others) b.append('\n').append(k.line());
            return b.toString();
        }

        Code find(long sid) {
            for (Code k : others) if (k.sid == sid) return k;
            return null;
        }
    }

    static long minutes() { return clockMin >= 0 ? clockMin : System.currentTimeMillis() / 60_000; }
    static long clockMin = -1;   // tests: fixed time

    static Codes codes(Context c, long favSid) {
        if (c == null) return new Codes();
        return Codes.parse(Stations.prefs(c).getString(DAB_KEY + favSid, ""));
    }

    private static void save(Context c, long favSid, Codes cs) {
        Stations.prefs(c).edit().putString(DAB_KEY + favSid, cs.text()).apply();
    }

    /** True if this reception is worth writing: never written, or written SEEN_WRITE_MIN ago or more. */
    static boolean worth(long had, long now) { return had <= 0 || now - had >= SEEN_WRITE_MIN || now < had; }

    /** The favourite's own code is received: noted (rarely), so that it wins over older codes elsewhere. */
    static void ownReceived(Context c, long favSid) {
        if (c == null || favSid <= 0) return;
        Codes cs = codes(c, favSid);
        if (cs.others.isEmpty()) return;   // nothing to compare with: nothing written
        long now = minutes();
        if (now < SANE_MIN) return;   // clock not set yet (2019 at a cold start): nothing written
        boolean otherNewer = false;
        for (Code k : cs.others) if (k.seen >= cs.ownSeen) otherNewer = true;
        if (!otherNewer && !worth(cs.ownSeen, now)) return;
        cs.ownSeen = now;
        save(c, favSid, cs);
    }

    /** Another code of the favourite is received (same name here, or one remembered): kept, with the time. */
    static void otherReceived(Context c, long favSid, Object st) {
        if (c == null || favSid <= 0 || st == null) return;
        long sid = longOf(st, "getServiceId");
        if (sid <= 0 || sid == favSid) return;
        Codes cs = codes(c, favSid);
        long now = minutes();
        if (now < SANE_MIN) return;   // clock not set yet: learned at the next reception
        Code had = cs.find(sid);
        if (had != null && had.seen > cs.ownSeen && !worth(had.seen, now)) return;
        if (had != null) cs.others.remove(had);
        cs.others.add(0, Code.of(st, now));
        save(c, favSid, cs);
    }

    /** The favourite's remembered codes, as the radio's stations (for the tuner's list lookup). */
    static Set<Long> otherSids(Context c, long favSid) {
        Set<Long> s = new HashSet<>();
        for (Code k : codes(c, favSid).others) s.add(k.sid);
        return s;
    }

    /** Nothing received: the remembered code received more recently than the favourite's own, or null. */
    static Object latest(Context c, long favSid) {
        Codes cs = codes(c, favSid);
        Code best = null;
        for (Code k : cs.others) if (k.seen > cs.ownSeen && (best == null || k.seen > best.seen)) best = k;
        return best == null ? null : best.station();
    }

    // ── Star removed ─────────────────────────────────────────────────────────

    /** The favourite is removed: its learned code (FM) or its other codes (DAB+) go with it. */
    static void forget(Context c, Object favourite, int band) {
        if (c == null || favourite == null) return;
        try {
            SharedPreferences p = Stations.prefs(c);
            String key = band == 4 ? DAB_KEY + longOf(favourite, "getServiceId") : PI_KEY + Stations.channel(favourite);
            if (p.contains(key)) p.edit().remove(key).apply();
        } catch (Throwable ignored) { }
    }

    // ── Tools ────────────────────────────────────────────────────────────────

    private static int intOf(Object st, String getter) {
        Object v = callQuiet(st, getter);
        return v instanceof Number ? ((Number) v).intValue() : 0;
    }

    private static long longOf(Object st, String getter) {
        Object v = callQuiet(st, getter);
        return v instanceof Number ? ((Number) v).longValue() : 0L;
    }

    private static Object callQuiet(Object target, String name) {
        if (target == null) return null;
        try { return target.getClass().getMethod(name).invoke(target); } catch (Throwable t) { return null; }
    }
}
