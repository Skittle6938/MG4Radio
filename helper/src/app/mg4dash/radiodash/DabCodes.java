package app.mg4dash.radiodash;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Codes DAB+ d'un favori, gardés d'une ville à l'autre (MG4Radio #33).
 *
 * La même station change de code en route : un autre service (triple j à Canberra et à Melbourne), ou le même service sur un
 * autre multiplex et une autre fréquence (stations nationales). Un code est donc le trio service, multiplex, fréquence : ce
 * qu'il faut au tuner pour accorder la station, sans nouveau scan.
 *
 * Les codes d'un favori vont du plus récent au plus ancien : le premier est le dernier qui a marché, gardé même voiture
 * éteinte. Un code passe en tête quand le tuner le capte (sa liste de stations, Stations.learn) ou quand il donne du son
 * (DabFollow). Le favori enregistré par la radio n'est jamais modifié ; retirer son étoile oublie ses codes.
 *
 * Écritures (mémoire eMMC) : seulement quand l'ordre change, et pour un favori au plus une toutes les 10 min ; entre-temps
 * l'ordre est tenu en mémoire. Un favori capté sous son seul code n'écrit jamais rien.
 */
final class DabCodes {
    private static final String TAG = "RadioDash";
    static final String KEY = "rd_fav_dab_";
    /** Codes gardés par favori, les plus récents (une station nationale peut en avoir un par région traversée). */
    static final int MAX = 12;
    /** Deux écritures d'un même favori sont espacées d'au moins ce temps. */
    static final long WRITE_MS = 10 * 60_000L;

    private DabCodes() {}

    /** Un code : ce que demande le constructeur de RadioDabStation. */
    static final class Code {
        final long sid;
        final int pty, ensembleId, frequencyIndex, type, frequencyChannel;
        final String name, ensemble;
        /** Le code seul (service, multiplex, fréquence). */
        final String key;

        private Code(long sid, int pty, int ensembleId, int frequencyIndex, int type, int frequencyChannel, String name, String ensemble) {
            this.sid = sid;
            this.pty = pty;
            this.ensembleId = ensembleId;
            this.frequencyIndex = frequencyIndex;
            this.type = type;
            this.frequencyChannel = frequencyChannel;
            this.name = name;
            this.ensemble = ensemble;
            key = DabCodes.key(sid, ensembleId, frequencyIndex);
        }

        static Code of(Object st) {
            return new Code(longOf(st, "getServiceId"), intOf(st, "getPty"), intOf(st, "getEnsembleId"), intOf(st, "getFrequencyIndex"),
                    intOf(st, "getType"), intOf(st, "getFrequencyChannel"), clean(callQuiet(st, "getServiceName")), clean(callQuiet(st, "getEnsembleName")));
        }

        boolean is(Object st) { return key.equals(keyOf(st)); }

        String line() {
            return sid + ";" + pty + ";" + ensembleId + ";" + frequencyIndex + ";" + type + ";" + frequencyChannel + ";" + name + ";" + ensemble;
        }

        static Code parse(String line) {
            String[] p = line.split(";", 8);
            if (p.length < 8) return null;
            try {
                Code k = new Code(Long.parseLong(p[0].trim()), Integer.parseInt(p[1].trim()), Integer.parseInt(p[2].trim()),
                        Integer.parseInt(p[3].trim()), Integer.parseInt(p[4].trim()), Integer.parseInt(p[5].trim()), p[6], p[7]);
                return k.sid > 0 ? k : null;
            } catch (NumberFormatException e) {
                return null;
            }
        }

        /** Station de la radio pour ce code, à accorder même si la liste du tuner ne l'a pas ; null si la classe a changé. */
        Object station() {
            try {
                return Class.forName("com.android.car.radio.service.RadioDabStation")
                        .getConstructor(int.class, String.class, long.class, String.class, int.class, int.class, int.class, int.class)
                        .newInstance(pty, name, sid, ensemble, ensembleId, frequencyIndex, type, frequencyChannel);
            } catch (Throwable t) {
                return null;
            }
        }

        private static String clean(Object s) {
            return s == null ? "" : s.toString().replace(';', ' ').replace('\n', ' ').trim();
        }
    }

    private static String key(long sid, int ensembleId, int frequencyIndex) {
        return Long.toHexString(sid) + "/" + Integer.toHexString(ensembleId) + "/" + frequencyIndex;
    }

    static String keyOf(Object st) { return key(longOf(st, "getServiceId"), intOf(st, "getEnsembleId"), intOf(st, "getFrequencyIndex")); }

    static boolean same(Object a, Object b) { return a == b || a != null && b != null && keyOf(a).equals(keyOf(b)); }

    static List<Code> parse(String text) {
        List<Code> out = new ArrayList<>();
        if (text != null) for (String line : text.split("\n")) {
            Code k = Code.parse(line);
            if (k != null) out.add(k);
        }
        return out;
    }

    static String text(List<Code> codes) {
        StringBuilder b = new StringBuilder();
        for (Code k : codes) { if (b.length() > 0) b.append('\n'); b.append(k.line()); }
        return b.toString();
    }

    private static int index(List<Code> codes, String key) {
        for (int i = 0; i < codes.size(); i++) if (codes.get(i).key.equals(key)) return i;
        return -1;
    }

    /** Vrai si l'un de ces codes porte ce service. */
    static boolean has(List<Code> codes, long sid) {
        for (Code k : codes) if (k.sid == sid) return true;
        return false;
    }

    /** Codes de chaque favori (service du favori → liste, jamais modifiée sur place), lus une fois. */
    private static final Map<Long, List<Code>> known = new HashMap<>();
    /** Favoris dont l'ordre n'est pas encore écrit, et heure de leur dernière écriture. */
    private static final Set<Long> unsaved = new HashSet<>();
    private static final Map<Long, Long> wroteAt = new HashMap<>();

    /** Codes d'un favori, du plus récent au plus ancien ; le sien y est toujours, en dernier s'il n'a pas encore été rangé. */
    static synchronized List<Code> of(Context c, Object favourite) {
        long sid = longOf(favourite, "getServiceId");
        List<Code> codes = c == null ? null : known.get(sid);
        if (codes != null) return codes;
        codes = c == null ? new ArrayList<Code>() : parse(Stations.prefs(c).getString(KEY + sid, ""));
        Code own = Code.of(favourite);
        if (index(codes, own.key) < 0) codes.add(own);
        if (c != null) known.put(sid, codes);
        return codes;
    }

    /** Le favori est reçu sous ce code : il passe en tête. */
    static void received(Context c, Object favourite, Object st) { put(c, favourite, st, true); }

    /** Le favori est aussi capté sous ce code : s'il est nouveau, il est gardé juste derrière le premier. */
    static void also(Context c, Object favourite, Object st) { put(c, favourite, st, false); }

    private static synchronized void put(Context c, Object favourite, Object st, boolean first) {
        long sid = longOf(favourite, "getServiceId");
        if (c == null || sid <= 0 || longOf(st, "getServiceId") <= 0) return;
        List<Code> codes = of(c, favourite);
        int i = index(codes, keyOf(st));
        if (first ? i != 0 : i < 0) {
            Code k = Code.of(st);
            List<Code> next = new ArrayList<>(codes);
            if (i > 0) next.remove(i);
            next.add(first ? 0 : 1, k);
            // Le code du favori enregistré reste, même ancien
            while (next.size() > MAX) next.remove(next.size() - (next.get(next.size() - 1).is(favourite) ? 2 : 1));
            known.put(sid, next);
            unsaved.add(sid);
            Log.i(TAG, "favori DAB+ " + k.name + " : code " + k.key + (i < 0 ? " ajouté" : " en premier"));
        }
        if (!unsaved.contains(sid)) return;
        // Deux villes à la limite l'une de l'autre : l'ordre change souvent, il n'est pas écrit à chaque fois
        long now = Follow.now();
        Long at = wroteAt.get(sid);
        if (at != null && now >= at && now - at < WRITE_MS) return;
        unsaved.remove(sid);
        wroteAt.put(sid, now);
        SharedPreferences p = Stations.prefs(c);
        String text = text(known.get(sid));
        if (!text.equals(p.getString(KEY + sid, ""))) p.edit().putString(KEY + sid, text).apply();
    }

    /** Étoile retirée ou remise : les codes du favori sont oubliés. */
    static synchronized void forget(Context c, Object favourite) {
        long sid = longOf(favourite, "getServiceId");
        known.remove(sid);
        unsaved.remove(sid);
        wroteAt.remove(sid);
        if (c != null && Stations.prefs(c).contains(KEY + sid)) Stations.prefs(c).edit().remove(KEY + sid).apply();
    }

    // ── Codes annoncés par le tuner mais restés sans son ─────────────────────

    /** Codes de la liste du tuner essayés sans succès : sa liste est ancienne. Oubliés à la prochaine liste. */
    private static final Set<String> silent = new HashSet<>();

    static void silent(String key) { synchronized (silent) { silent.add(key); } }

    static boolean isSilent(Object st) { synchronized (silent) { return !silent.isEmpty() && silent.contains(keyOf(st)); } }

    static void newList() { synchronized (silent) { silent.clear(); } }

    /** Tests : tout ce qui est tenu en mémoire est oublié, comme au démarrage de la radio. */
    static synchronized void reset() {
        known.clear();
        unsaved.clear();
        wroteAt.clear();
        newList();
    }

    // ── Outils ───────────────────────────────────────────────────────────────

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
