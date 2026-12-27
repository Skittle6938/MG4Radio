package app.mg4dash.radiodash;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Favori FM qui suit sa station d'une ville à l'autre (MG4Radio #33). Pour le DAB+ : DabCodes et DabFollow.
 *
 * Un favori FM est une fréquence, et la même fréquence sert à d'autres radios ailleurs (règle du propriétaire, 22/12/2026 : ne
 * jamais se fier à la fréquence seule). Le favori retient donc le code RDS (PI) de sa station, appris une fois, et toute
 * fréquence où ce code a été reçu devient une fréquence possible (FmLogo : écoute, scan, et stations FM que le tuner relève de
 * lui-même en DAB+). La dernière qui a marché est gardée, même voiture éteinte, et essayée en premier ; les autres viennent
 * ensuite, de la plus récente à la plus ancienne. Le favori enregistré par la radio n'est jamais modifié.
 *
 * Favori choisi (case, ◀ ▶, volant, MG4Dash) : le code reçu est vérifié (Hunt). Une autre station, ou une fréquence vide : la
 * fréquence suivante est essayée. Rien ne se passe si l'utilisateur a changé de station, de bande ou mis en pause entre-temps,
 * ni pour une fréquence choisie au cadran.
 *
 * Délais relevés sur la voiture (12/12/2026) : le code RDS arrive 4 à 6 s après l'accord, jusqu'à 14 s, et le tuner ne le
 * redonne pas toujours en revenant sur une fréquence. Un code en retard ne fait donc jamais quitter une fréquence bien reçue.
 *
 * Antennes régionales (codes voisins) : le réglage RDS d'origine « Rester sur la version régionale » (REG) décide. Allumé,
 * seul le même code compte ; éteint, une autre antenne de la même station convient.
 */
final class Follow {
    private static final String TAG = "RadioDash";
    /** Code de la station du favori enregistré sur cette fréquence ; -1 : étoile neuve, code pas encore reçu. */
    static final String PI_KEY = "rd_fav_pi_";
    /** Dernière fréquence où la station de ce favori a été trouvée, si ce n'est pas celle enregistrée. */
    static final String AT_KEY = "rd_fav_at_";

    /** Juste après un accord, le tuner peut encore parler de la station d'avant. */
    static final long STALE_MS = 2_000;
    /** La radio met parfois quelques secondes à noter un changement de bande : jusque-là, « pas en FM » ne veut rien dire. */
    static final long BAND_MS = 6_000;
    /** Autre code reçu : confirmé s'il n'est pas démenti dans ce délai. */
    static final long CONFIRM_MS = 1_500;
    /**
     * Force du signal (onSignalInfoChanged) : 58 à 90 pour toutes les stations reçues sur la voiture (12/12/2026), et une fois 16,
     * à l'instant même d'un accord. Sous POOR, une fréquence sans code est tenue pour mal reçue ; sous EMPTY, pour vide (valeur
     * prudente : aucun relevé d'une fréquence vide).
     */
    static final int POOR = 55, EMPTY = 40;
    /** Fréquence choisie : temps avant de la quitter si elle est vide, et sans aucun code. */
    static final long FIRST_EMPTY_MS = 8_000, FIRST_MS = 25_000;
    /** Autre fréquence : temps avant de passer à la suivante si elle est vide, et sans aucun code (14 s au plus long sur la voiture). */
    static final long OTHER_EMPTY_MS = 4_000, OTHER_MS = 15_000;
    /** Code reçu ici depuis moins longtemps : la fréquence choisie n'est pas quittée pour un signal faible (tunnel, parking). */
    static final long KNOWN_MS = 20 * 60_000L;
    /** Autres fréquences essayées au plus pour un choix du favori. */
    static final int MAX_TRIES = 4;
    /** Une fréquence essayée sans succès n'est pas reprise avant ce temps. */
    static final long BAD_MS = 60 * 60_000L;
    /** Station réentendue sur la fréquence enregistrée, ce nombre de minutes après l'autre : elle reprend la première place. */
    static final long BACK_MIN = 10;

    /** Contexte des appelants qui n'en ont pas (RadioStorage seul) ; posé par les tests. */
    static Context context;

    private Follow() {}

    static Context ctx() { return context != null ? context : Stations.app(); }

    /** Temps écoulé depuis le démarrage (ms). */
    static long now() { return SystemClock.elapsedRealtime(); }

    // ── Ce que la radio sait ─────────────────────────────────────────────────

    /** Codes entendus par fréquence et noms de stations, station écoutée, réglage REG, accord ; simulé dans les tests. */
    interface Source {
        /** kHz → dernier code reçu sur cette fréquence (gardé par FmLogo). */
        Map<Integer, Integer> codes(Context c);
        /** kHz → dernière réception de ce code, en minutes. */
        Map<Integer, Long> minutes(Context c);
        /** Nom RDS reçu avec ce code, vide s'il n'est pas connu. */
        String name(Context c, int pi);
        /** Faux si ce nom est connu comme celui d'une autre station que celle de ce code. */
        boolean nameSuits(Context c, int pi, String name);
        /** Fréquence FM écoutée ; -1 hors FM ou en pause. */
        int listening(Context c);
        /** Code donné par le tuner pour cette fréquence depuis le démarrage de la radio, 0 sinon. */
        int live(int khz);
        /** Temps écoulé depuis ce code (ms), -1 sans code. */
        long liveAge(int khz);
        /** Réglage d'origine « Rester sur la version régionale » (REG) ; allumé s'il ne se lit pas. */
        boolean regional(Context c);
        void tune(int khz);
    }

    static Source source = new Source() {
        @Override public Map<Integer, Integer> codes(Context c) { return FmLogo.codes(c); }
        @Override public Map<Integer, Long> minutes(Context c) { return FmLogo.heardMinutes(c); }
        @Override public String name(Context c, int pi) { return FmLogo.nameOf(c, pi); }
        @Override public boolean nameSuits(Context c, int pi, String name) { return FmLogo.nameSuits(c, pi, name); }
        @Override public int listening(Context c) { return DabFallback.playing() ? FmLogo.listening(c) : -1; }
        @Override public int live(int khz) { return FmLogo.livePi(khz); }
        @Override public long liveAge(int khz) { return FmLogo.liveAge(khz); }
        @Override public boolean regional(Context c) {
            try {
                Class<?> p = Reflect.cls("com.saicmotor.radio.utils.RadioSharedPreference");
                java.lang.reflect.Method gi = Reflect.method(p, "getInstance", Context.class);
                Object prefs = gi == null ? null : gi.invoke(null, c);
                Object v = Reflect.call(prefs, "getRdsInfo");
                return !(v instanceof Number) || (((Number) v).intValue() & 1) != 0;
            } catch (Throwable t) { return true; }
        }
        @Override public void tune(int khz) {
            Object station = null;
            try { station = BridgeModel.newStation(khz, 1); } catch (Throwable ignored) { }
            if (station == null || !DabFallback.radio("tune", station)) Log.w(TAG, "favori FM : accord impossible sur " + khz);
        }
    };

    // ── Codes ────────────────────────────────────────────────────────────────

    static final int OTHER = 0, REGION = 1, SAME = 2;

    /** Deux codes PI : la même antenne, une autre antenne régionale de la même station (2e chiffre seul différent), ou une autre station. */
    static int match(int a, int b) {
        if (a == b) return SAME;
        return (a & 0xF0FF) == (b & 0xF0FF) ? REGION : OTHER;
    }

    private static boolean suits(Integer code, int pi, boolean regional) {
        if (code == null) return false;
        int m = match(pi, code);
        return m == SAME || m == REGION && !regional;
    }

    /** Étoiles FM mises depuis le démarrage de la radio (kHz → heure). */
    private static final Map<Integer, Long> starredAt = new HashMap<>();

    /**
     * Code RDS de la station du favori, 0 s'il n'est pas encore connu. Il est appris une fois : le dernier reçu sur la fréquence
     * enregistrée (codes), sauf si le nom que la radio garde pour le favori est celui d'une autre station : une autre ville a pu
     * passer par là. Étoile neuve : seulement un code reçu depuis.
     */
    static int code(Context c, Object favourite, List<?> stored, Map<Integer, Integer> codes) {
        int khz = khzOf(favourite);
        if (c == null || khz <= 0) return 0;
        try {
            SharedPreferences p = Stations.prefs(c);
            int v = p.getInt(PI_KEY + khz, 0);
            if (v > 0) return v;
            int heard;
            if (v < 0) {
                Long at;
                synchronized (starredAt) { at = starredAt.get(khz); }
                heard = at != null && source.liveAge(khz) > now() - at ? 0 : source.live(khz);
            } else {
                Integer k = codes.get(khz);
                String name = savedName(favourite);
                heard = k == null || !source.nameSuits(c, k, name) && !leftover(c, name, khz, stored, codes) ? 0 : k;
            }
            if (!FmLogo.validPi(heard)) return 0;
            p.edit().putInt(PI_KEY + khz, heard).apply();
            return heard;
        } catch (Throwable t) {
            return 0;
        }
    }

    /**
     * Vrai si ce nom est celui de la station d'un autre favori : en passant vite de l'un à l'autre, la radio enregistre parfois
     * le nom du précédent sur le suivant. Il ne dit alors rien de la station de celui-ci.
     */
    private static boolean leftover(Context c, String name, int khz, List<?> stored, Map<Integer, Integer> codes) {
        String brand = FmLogo.brand(name);
        for (Object f : stored) {
            int other = khzOf(f), pi = Stations.prefs(c).getInt(PI_KEY + other, 0);
            if (other == khz) continue;
            if (pi <= 0 && codes.get(other) != null) pi = codes.get(other);
            if (pi > 0 && brand.equals(FmLogo.brand(source.name(c, pi)))) return true;
        }
        return false;
    }

    /** Une fréquence va changer de station dans l'index (FmLogo) : les favoris qui n'ont pas encore leur code l'y apprennent avant. */
    static void learn(Context c) {
        List<?> stored = Stations.storedFavorites(DabFallback.storage(), 1);
        if (stored != null) here(c, stored);
    }

    /** Nom RDS que la radio garde avec le favori, vide sans nom. */
    static String savedName(Object favourite) {
        Object rds = callQuiet(favourite, "getRds");
        Object ps = rds == null ? null : callQuiet(rds, "getProgramService");
        return ps == null ? "" : ps.toString().trim();
    }

    /** Vrai si la station entendue maintenant sur la fréquence du favori n'est pas la sienne : son nom ne doit pas être repris. */
    static boolean foreign(Context c, Object favourite) {
        int khz = khzOf(favourite), pi = c == null ? 0 : Stations.prefs(c).getInt(PI_KEY + khz, 0);
        return pi > 0 && !suits(source.live(khz), pi, source.regional(c));
    }

    /** Dernière fréquence où la station du favori a été trouvée ; celle enregistrée tant qu'aucune autre n'a servi. */
    static int last(Context c, int saved) {
        int at = Stations.prefs(c).getInt(AT_KEY + saved, 0);
        return at > 0 ? at : saved;
    }

    private static void remember(Context c, int saved, int khz) {
        if (c == null || last(c, saved) == khz) return;
        SharedPreferences.Editor e = Stations.prefs(c).edit();
        if (khz == saved) e.remove(AT_KEY + saved); else e.putInt(AT_KEY + saved, khz);
        e.apply();
    }

    /**
     * Fréquences possibles d'un favori, dans l'ordre des essais : la dernière qui a marché, puis celles où son code a été reçu,
     * de la plus récente à la plus ancienne ; celle enregistrée y est toujours. Une fréquence où une autre station a été
     * entendue depuis n'est jamais proposée, sauf celle enregistrée, en dernier. De retour chez soi, la station réentendue sur
     * la fréquence enregistrée lui rend la première place.
     */
    static List<Integer> order(int saved, int last, int pi, boolean regional, Map<Integer, Integer> codes, final Map<Integer, Long> heard) {
        List<Integer> out = new ArrayList<>();
        if (pi <= 0) { out.add(saved); return out; }
        int first = last;
        if (first != saved && suits(codes.get(saved), pi, regional) && at(heard, saved) - at(heard, first) >= BACK_MIN) first = saved;
        if (codes.get(first) == null || suits(codes.get(first), pi, regional)) out.add(first);
        List<Integer> others = new ArrayList<>();
        for (Map.Entry<Integer, Integer> e : codes.entrySet())
            if (e.getKey() != first && suits(e.getValue(), pi, regional)) others.add(e.getKey());
        Collections.sort(others, new Comparator<Integer>() {
            @Override public int compare(Integer x, Integer y) {
                long a = at(heard, x), b = at(heard, y);
                return a != b ? (a > b ? -1 : 1) : x.compareTo(y);
            }
        });
        out.addAll(others);
        if (!out.contains(saved)) out.add(saved);
        return out;
    }

    private static long at(Map<Integer, Long> heard, int khz) {
        Long v = heard.get(khz);
        return v == null ? 0 : v;
    }

    // ── Favoris tels qu'ils sont montrés et accordés ici ─────────────────────

    /** Un favori FM ici : la fréquence à écouter et le code de sa station. */
    static final class Fm {
        /** Favori enregistré par la radio, et sa fréquence. */
        final Object stored;
        final int saved;
        /** Code de sa station, 0 s'il n'est pas encore connu. */
        final int pi;
        /** Fréquence à écouter ici : celle de l'essai en cours, sinon la première possible. */
        final int khz;
        /** Vrai si la dernière station entendue sur cette fréquence n'est pas la sienne, et que rien de mieux n'est connu ici. */
        final boolean other;

        Fm(Object stored, int saved, int pi, int khz, boolean other) {
            this.stored = stored;
            this.saved = saved;
            this.pi = pi;
            this.khz = khz;
            this.other = other;
        }
    }

    /** Favoris FM enregistrés → ce qu'ils désignent ici, dans le même ordre. */
    static List<Fm> here(Context c, List<?> stored) {
        List<Fm> out = new ArrayList<>();
        if (stored == null) return out;
        Map<Integer, Integer> codes = c == null ? new HashMap<Integer, Integer>() : source.codes(c);
        Map<Integer, Long> heard = c == null ? new HashMap<Integer, Long>() : source.minutes(c);
        boolean regional = true, read = false;
        Hunt h = hunt;
        for (Object f : stored) {
            int saved = khzOf(f), pi = code(c, f, stored, codes), khz = saved;
            if (pi > 0) {
                if (!read) { regional = source.regional(c); read = true; }
                khz = h != null && h.saved == saved ? h.khz : order(saved, last(c, saved), pi, regional, codes, heard).get(0);
            }
            out.add(new Fm(f, saved, pi, khz, pi > 0 && codes.get(khz) != null && !suits(codes.get(khz), pi, regional)));
        }
        return out;
    }

    /**
     * Deux favoris peuvent tomber sur la même fréquence : celle enregistrée pour l'un sert ici à la station de l'autre. Elle
     * est à celui dont la station y a été entendue ; faux pour l'autre.
     */
    static boolean owns(List<Fm> all, int i) {
        Fm f = all.get(i);
        if (!f.other) return true;
        for (Fm o : all) if (o != f && o.khz == f.khz && !o.other) return false;
        return true;
    }

    // ── Recherche de la station du favori choisi ─────────────────────────────

    /** Décisions seules, sans Android : codes, mesures et temps en entrée ; que faire de la fréquence essayée en sortie. */
    static final class Hunt {
        static final int WAIT = 0, FOUND = 1, NEXT = 2, KEEP = 3;
        final int saved, pi, start;
        private final boolean regional, known;
        /** Fréquence en cours d'essai. */
        volatile int khz;
        private boolean first = true;
        private long since, otherAt;
        private int empty, strength;
        final Set<Integer> tried = new HashSet<>();

        /** known : le tuner a donné ce code sur la fréquence choisie il y a peu ; elle n'est pas quittée pour un signal faible. */
        Hunt(int saved, int pi, boolean regional, int khz, boolean known, long now) {
            this.saved = saved;
            this.pi = pi;
            this.regional = regional;
            this.khz = start = khz;
            this.known = known;
            again(now);
            tried.add(khz);
        }

        /** Même fréquence choisie de nouveau : l'attente repart. */
        final void again(long now) {
            since = now;
            empty = 0;
            strength = -1;
            otherAt = -1;
        }

        void aim(int khz, long now) {
            this.khz = khz;
            first = false;
            tried.add(khz);
            again(now);
        }

        long age(long now) { return now - since; }

        /** Code RDS reçu. Une autre antenne régionale convient sur la fréquence choisie : la station change parfois de code dans la journée. */
        int code(int khz, int code, long now) {
            if (khz != this.khz || age(now) < STALE_MS) return WAIT;
            int m = match(pi, code);
            if (m == SAME || m == REGION && (first || !regional)) { otherAt = -1; return FOUND; }
            if (otherAt < 0) otherAt = now;
            return WAIT;   // confirmé au prochain battement, s'il n'est pas démenti
        }

        /** Force du signal, toutes les 2 s. */
        void signal(int strength, long now) {
            if (age(now) < STALE_MS) return;
            this.strength = strength;
            empty = strength < EMPTY ? empty + 1 : 0;
        }

        /** Chaque seconde. live : code que le tuner a donné ici depuis le démarrage (il ne le répète pas toujours), 0 sinon. */
        int beat(int live, long now) {
            long t = age(now);
            if (otherAt >= 0) return now - otherAt >= CONFIRM_MS ? NEXT : WAIT;
            if (first) {
                if (!known && empty >= 3 && t >= FIRST_EMPTY_MS) return NEXT;
                if (t < FIRST_MS) return WAIT;
                return !known && strength >= 0 && strength < POOR ? NEXT : KEEP;
            }
            if (empty >= 2 && t >= OTHER_EMPTY_MS) return NEXT;
            if (t < OTHER_MS) return WAIT;
            return live != 0 && suits(live, pi, regional) ? FOUND : NEXT;
        }
    }

    /** Recherche en cours (menée sur le fil principal) ; null sinon. */
    static volatile Hunt hunt;
    /** Fréquences essayées sans succès (kHz → heure). */
    private static final Map<Integer, Long> bad = new HashMap<>();

    /**
     * Fréquence accordée pour un favori FM (case, ◀ ▶, volant, MG4Dash) : sa station y est vérifiée. Rien pour une fréquence
     * qui n'est celle d'aucun favori, ni pour un favori dont le code n'est pas connu.
     */
    static void aimFm(Context c, Object storage, int khz) {
        Hunt before = hunt;
        Context app = c != null ? c : ctx();
        List<Fm> all = app == null || storage == null ? new ArrayList<Fm>() : here(app, Stations.storedFavorites(storage, 1));
        hunt = null;
        try {
            for (int i = 0; i < all.size(); i++) {
                Fm f = all.get(i);
                if (f.khz != khz || f.pi <= 0 || !owns(all, i)) continue;
                if (before != null && before.saved == f.saved && before.khz == khz) {
                    before.again(now());   // la case de la recherche en cours, touchée de nouveau : elle continue
                    hunt = before;
                } else {
                    long age = source.live(khz) == f.pi ? source.liveAge(khz) : -1;
                    hunt = new Hunt(f.saved, f.pi, source.regional(app), khz, age >= 0 && age < KNOWN_MS, now());
                }
                schedule();
                return;
            }
        } catch (Throwable t) {
            Log.w(TAG, "favori FM suivi : " + t);
        }
    }

    /** Code RDS reçu sur une fréquence (FmLogo.rds, sur le fil du tuner). */
    static void heard(final int khz, final int code) {
        final Hunt h = hunt;
        if (h == null || khz != h.khz) return;
        onMain(new Runnable() {
            @Override public void run() {
                if (hunt == h && there(h) >= 0 && h.code(khz, code, now()) == Hunt.FOUND) found(h);
            }
        });
    }

    /** Force du signal FM (Reception.fm, sur le fil du tuner), toutes les 2 s. */
    static void signal(final int strength) {
        final Hunt h = hunt;
        if (h == null) return;
        onMain(new Runnable() { @Override public void run() { if (hunt == h) h.signal(strength, now()); } });
    }

    /** Chaque seconde pendant une recherche. */
    static void beat() {
        Hunt h = hunt;
        if (h == null) return;
        if (there(h) > 0) {
            switch (h.beat(source.live(h.khz), now())) {
                case Hunt.FOUND: found(h); break;
                case Hunt.NEXT: next(h); break;
                case Hunt.KEEP: hunt = null; break;
                default:
            }
        }
        if (hunt != null) schedule();
    }

    /** 1 : la fréquence essayée est bien celle écoutée ; 0 : pas encore su ; -1 : l'utilisateur est passé à autre chose, tout s'arrête. */
    private static int there(Hunt h) {
        int cur = source.listening(ctx());
        if (cur == h.khz) return 1;
        long age = h.age(now());
        if (age < STALE_MS || cur <= 0 && age < BAND_MS) return 0;
        hunt = null;
        return -1;
    }

    private static void found(Hunt h) {
        hunt = null;
        synchronized (bad) { bad.remove(h.khz); }
        remember(ctx(), h.saved, h.khz);
        Log.i(TAG, "favori FM " + h.saved + " : sa station est sur " + h.khz);
    }

    private static void next(Hunt h) {
        synchronized (bad) { bad.put(h.khz, now()); }
        int khz = candidate(h);
        Log.i(TAG, "favori FM " + h.saved + " : pas sa station sur " + h.khz + (khz > 0 ? ", essai sur " + khz : ", rien d'autre à essayer"));
        if (khz > 0) {
            h.aim(khz, now());
            source.tune(khz);
            return;
        }
        // Elle n'est reçue nulle part ici : retour à la fréquence choisie
        hunt = null;
        if (h.khz != h.start) source.tune(h.start);
    }

    /** Prochaine fréquence à essayer, 0 s'il n'y en a plus. */
    private static int candidate(Hunt h) {
        Context c = ctx();
        if (c == null || h.tried.size() > MAX_TRIES) return 0;
        for (int khz : order(h.saved, last(c, h.saved), h.pi, h.regional, source.codes(c), source.minutes(c)))
            if (!h.tried.contains(khz) && !isBad(khz)) return khz;
        return 0;
    }

    private static boolean isBad(int khz) {
        synchronized (bad) {
            Long at = bad.get(khz);
            return at != null && now() - at < BAD_MS;
        }
    }

    // ── Étoile ───────────────────────────────────────────────────────────────

    /**
     * Étoile FM mise : le code de la station écoutée, reçu il y a peu (le tuner ne le redit pas pendant l'écoute), sinon le
     * prochain reçu. Retirée : ce que le favori avait appris est oublié.
     */
    static void starred(Context c, Object favourite, boolean on) {
        int khz = khzOf(favourite);
        if (c == null || khz <= 0) return;
        Hunt h = hunt;
        if (h != null && h.saved == khz) hunt = null;
        synchronized (starredAt) { if (on) starredAt.put(khz, now()); else starredAt.remove(khz); }
        SharedPreferences p = Stations.prefs(c);
        if (!on && !p.contains(PI_KEY + khz) && !p.contains(AT_KEY + khz)) return;
        SharedPreferences.Editor e = p.edit().remove(AT_KEY + khz);
        long age = source.liveAge(khz);
        if (on) e.putInt(PI_KEY + khz, age >= 0 && age <= KNOWN_MS && FmLogo.validPi(source.live(khz)) ? source.live(khz) : -1);
        else e.remove(PI_KEY + khz);
        e.apply();
    }

    /** Tests : tout ce qui est tenu en mémoire est oublié, comme au démarrage de la radio. */
    static void reset() {
        hunt = null;
        synchronized (bad) { bad.clear(); }
        synchronized (starredAt) { starredAt.clear(); }
        synchronized (Follow.class) { scheduled = false; }
    }

    // ── Outils ───────────────────────────────────────────────────────────────

    private static Handler main;
    private static boolean scheduled;

    private static synchronized Handler main() {
        if (main == null) main = new Handler(Looper.getMainLooper());
        return main;
    }

    private static void onMain(Runnable r) {
        try { main().post(r); } catch (Throwable t) { Log.w(TAG, "favori FM suivi : " + t); }
    }

    private static final Runnable beat = new Runnable() {
        @Override public void run() {
            synchronized (Follow.class) { scheduled = false; }
            try { beat(); } catch (Throwable t) { hunt = null; Log.w(TAG, "favori FM suivi : " + t); }
        }
    };

    private static synchronized void schedule() {
        if (scheduled) return;
        try {
            scheduled = main().postDelayed(beat, 1_000);
        } catch (Throwable t) { Log.w(TAG, "favori FM suivi : " + t); }
    }

    /** Fréquence (kHz) d'une station FM de la radio, 0 si elle ne se lit pas. */
    static int khzOf(Object station) {
        Object ch = callQuiet(station, "getChannelNumber");
        return ch instanceof Number ? ((Number) ch).intValue() : 0;
    }

    private static Object callQuiet(Object target, String name) {
        return Reflect.call(target, name);
    }
}
