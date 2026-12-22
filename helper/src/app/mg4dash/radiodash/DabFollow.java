package app.mg4dash.radiodash;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Favori DAB+ dont la station n'est pas reçue sous le code accordé : ses autres codes sont essayés, sans scan (MG4Radio #33 ;
 * demande du propriétaire, 22/12/2026 : « que ça bascule automatiquement de l'un à l'autre en fonction de la disponibilité »).
 *
 * Trois moments : la station vient d'être choisie et reste muette ; elle est perdue en route et le tuner en annonce un autre
 * code ; elle est perdue depuis longtemps. Les codes que le tuner annonce (sa liste, renouvelée toutes les 21 à 24 s en DAB+)
 * passent d'abord. Les autres ne sont essayés à l'aveugle que si cette liste est ancienne : une liste récente dit ce qui est
 * reçu. Le code qui donne du son passe en tête des codes du favori (DabCodes), donc sera le premier la prochaine fois.
 * Aucun code reçu : la FM si la bascule est allumée, sinon retour au dernier code qui a marché, et nouvel essai plus tard.
 *
 * Mesures (trame 0c du tuner, toutes les 2 s, voir Reception) relevées le 12/12/2026 : une station reçue donne 100 % 2 à 4 s
 * après l'accord ; juste après l'accord, la mesure peut encore être celle d'avant (vu à 1,7 s) ; une station absente donne
 * « perdu », ou 0 % sans rien dire ; le tuner se recale alors tout seul vers 6, 12 et 21 s, avec la même trame d'accord.
 *
 * Rien ne tourne pour un favori qui n'a qu'un code, ni pour une station qui n'est pas un favori.
 */
public final class DabFollow {
    private static final String TAG = "RadioDash";

    /** Mesures ignorées après un accord : elles peuvent encore parler de la station d'avant. */
    static final long EARLY_MS = 2_500;
    /** Toujours muette après ce temps : code suivant ; plus long pour une station que le tuner vient d'annoncer. */
    static final long SILENT_MS = 5_000, ANNOUNCED_MS = 8_000;
    /** Liste du tuner plus récente que cela : une station qui n'y est pas n'est pas reçue. */
    static final long FRESH_MS = 60_000;
    /** Station perdue en route : temps avant de prendre un autre code annoncé, puis avant d'essayer les autres. */
    static final long LOST_MS = 4_000, BLIND_MS = 30_000;
    /** Codes essayés à l'aveugle au plus par tour, et attente avant chaque nouveau tour. */
    static final int MAX_BLIND = 4;
    static final long[] AGAIN_MS = {60_000, 120_000, 240_000, 480_000};
    /** Un même code annoncé n'est pas repris en route plus d'une fois par minute (limite entre deux villes). */
    static final long JUMP_MS = 60_000;
    /** Accord demandé par la radio depuis moins longtemps : la trame d'accord est la sienne, pas un recalage du tuner. */
    static final long ASKED_MS = 2_500;
    /** La radio met une à deux secondes à enregistrer qu'elle est passée en DAB+. */
    static final long BAND_LAG_MS = 3_000;
    /** Un essai fait ici revient par RadioService.tuneRadioDab dans ce délai ; plus tard, c'est un choix de l'utilisateur. */
    static final long OWN_MS = 5_000;

    static final int IDLE = 0, TRYING = 1, PLAYING = 2, WAITING = 3;

    private DabFollow() {}

    /** Ce que le tour lit et fait ; simulé dans les tests. */
    interface Radio {
        boolean playing();
        /** Codes du favori, le dernier qui a marché d'abord. */
        List<DabCodes.Code> codes();
        /** Ceux que le tuner annonce, sans ceux restés muets depuis sa liste. */
        List<DabCodes.Code> captured();
        /** Âge de la dernière liste du tuner (ms). */
        long listAge(long now);
        /** Vrai si la bascule DAB+ → FM s'occupe d'une station perdue en route. */
        boolean autoFm();
        boolean tune(DabCodes.Code k);
        /** Ce code donne du son. */
        void worked(DabCodes.Code k);
        /** Ce code est annoncé par le tuner, mais muet. */
        void silent(DabCodes.Code k);
        /** Aucun code reçu : passe en FM, vrai si c'est fait. */
        boolean toFm(DabCodes.Code last);
    }

    /** Décisions seules, sans Android. */
    static final class Round {
        private final Radio radio;
        volatile int state = IDLE;
        private DabCodes.Code cur;
        private long since, lostAt = -1, againAt;
        private int frames, lost, blind, waits;
        private boolean said;
        private final Set<String> tried = new HashSet<>();
        private final Map<String, Long> jumped = new HashMap<>();

        Round(Radio radio) { this.radio = radio; }

        /** Station du favori choisie : son code est accordé. */
        void start(DabCodes.Code k, long now) {
            tried.clear();
            blind = waits = 0;
            aim(k, now);
        }

        /** Station du favori déjà en cours, suivie à partir de maintenant. */
        void play(DabCodes.Code k, long now) {
            waits = 0;
            aim(k, now);
            state = PLAYING;
        }

        void stop() {
            state = IDLE;
            jumped.clear();
        }

        long age(long now) { return now - since; }

        private void aim(DabCodes.Code k, long now) {
            cur = k;
            tried.add(k.key);
            since = now;
            frames = lost = 0;
            lostAt = -1;
            said = false;
            state = TRYING;
        }

        /** Radio en pause : les délais repartent à la reprise. */
        private boolean paused(long now) {
            if (radio.playing()) return false;
            since = now;
            frames = lost = 0;
            lostAt = -1;
            if (state == WAITING) againAt = Math.max(againAt, now + AGAIN_MS[0]);
            return true;
        }

        /** Mesure 0c : qualité du son en %, état 0 bon, 1 dégradé, 2 perdu. */
        void frame(int quality, int status, long now) {
            if (state == IDLE || paused(now)) return;
            frames++;
            if (age(now) < EARLY_MS) return;
            if (status != 2 && quality > 0) {
                lostAt = -1;
                lost = 0;
                state = PLAYING;   // même dégradée, la station est là
                if (!said && status == 0 && quality >= DabFallback.GOOD_QUALITY) {
                    said = true;
                    waits = 0;
                    tried.clear();
                    tried.add(cur.key);
                    radio.worked(cur);
                }
            } else if (state == TRYING) {
                if (status == 2 && ++lost >= 2) next(now);
            } else {
                if (lostAt < 0) lostAt = now;
                away(now);
            }
        }

        /** Chaque seconde ou presque. */
        void tick(long now) {
            if (state == IDLE || paused(now)) return;
            if (state == TRYING) {
                // Sans aucune mesure (journal du tuner illisible), rien ne dit que la station est muette : elle est gardée
                if (frames > 0 && age(now) >= (announced(cur) && fresh(now) ? ANNOUNCED_MS : SILENT_MS)) next(now);
            } else if (state == PLAYING) away(now);
            else if (now >= againAt) again(now);
        }

        /** Nouvelle liste du tuner. */
        void list(long now) {
            if (state == WAITING || state == PLAYING && lostAt >= 0 && now - lostAt >= LOST_MS && !radio.autoFm()) jump(now);
        }

        /** Station perdue en route : un autre code annoncé est accordé ; vrai si c'est fait. */
        boolean jump(long now) {
            if (state != PLAYING && state != WAITING) return false;
            for (DabCodes.Code k : radio.captured()) {
                Long at = jumped.get(k.key);
                if (k.key.equals(cur.key) || at != null && now - at < JUMP_MS) continue;
                jumped.put(k.key, now);
                tried.clear();
                blind = 0;
                if (go(k, now)) return true;
            }
            return false;
        }

        private void away(long now) {
            if (lostAt < 0 || radio.autoFm()) return;
            if (now - lostAt >= LOST_MS && jump(now)) return;
            if (state == PLAYING && now - lostAt >= BLIND_MS) again(now);   // déjà en attente : au prochain tour prévu
        }

        /** Nouveau tour : un code annoncé d'abord, puis ceux que les tours d'avant n'ont pas essayés ; tous l'ont été : on reprend du début. */
        private void again(long now) {
            if (jump(now)) return;
            blind = 0;
            boolean left = false;
            for (DabCodes.Code k : radio.codes()) left |= !tried.contains(k.key);
            if (!left) tried.clear();
            tried.add(cur.key);
            next(now);
        }

        private void next(long now) {
            if (announced(cur)) radio.silent(cur);
            for (DabCodes.Code k : radio.captured()) if (!tried.contains(k.key) && go(k, now)) return;
            if (!fresh(now))
                for (DabCodes.Code k : radio.codes())
                    if (blind < MAX_BLIND && !tried.contains(k.key)) { blind++; if (go(k, now)) return; }
            // Rien d'autre à essayer
            DabCodes.Code last = radio.codes().get(0);
            if (radio.toFm(last)) { state = IDLE; return; }
            if (!last.key.equals(cur.key)) { aim(last, now); radio.tune(last); }
            state = WAITING;
            againAt = now + AGAIN_MS[Math.min(waits++, AGAIN_MS.length - 1)];
        }

        private boolean go(DabCodes.Code k, long now) {
            aim(k, now);
            return radio.tune(k);
        }

        private boolean announced(DabCodes.Code k) {
            for (DabCodes.Code o : radio.captured()) if (o.key.equals(k.key)) return true;
            return false;
        }

        private boolean fresh(long now) { return radio.listAge(now) < FRESH_MS; }
    }

    // ── Sur la voiture ───────────────────────────────────────────────────────

    /** Favori suivi, et code que le tour vient d'accorder lui-même. */
    private static Object favourite;
    private static String expected;
    private static long expectedAt;
    private static volatile long askedAt = Long.MIN_VALUE / 2, listAt = -1;
    private static Handler main;

    private static final Round round = new Round(new Radio() {
        @Override public boolean playing() { return DabFallback.playing(); }
        @Override public List<DabCodes.Code> codes() { return Stations.codes(DabFallback.storage(), favourite); }
        @Override public List<DabCodes.Code> captured() { return Stations.captured(DabFallback.storage(), favourite); }
        @Override public long listAge(long now) { return listAt < 0 ? Long.MAX_VALUE : now - listAt; }
        @Override public boolean autoFm() { return DabFallback.watching(); }
        @Override public boolean tune(DabCodes.Code k) {
            Object station = k.station();
            expected = k.key;
            expectedAt = Follow.now();
            Reception.note("B;code;" + k.key);
            Log.i(TAG, "favori DAB+ " + k.name + " : essai du code " + k.key);
            if (station != null && DabFallback.radio("dabTune", station)) return true;
            expected = null;
            return false;
        }
        @Override public void worked(DabCodes.Code k) { DabCodes.received(Follow.ctx(), favourite, k.station()); }
        @Override public void silent(DabCodes.Code k) { DabCodes.silent(k.key); }
        @Override public boolean toFm(DabCodes.Code last) { return DabFallback.toFmNow(last.station(), Follow.now()); }
    });

    /** RadioService.tuneRadioDab : toute station DAB+ accordée (case, volant, démarrage, bascule, essais d'ici). */
    public static void tuned(Context c, final Object station) {
        try {
            final long now = Follow.now();
            askedAt = now;
            final DabCodes.Code k = DabCodes.Code.of(station);
            synchronized (recent) {
                recent.remove(Integer.valueOf(FmLogo.sidCode(k.sid)));
                recent.addFirst(FmLogo.sidCode(k.sid));
                if (recent.size() > RECENT) recent.removeLast();
            }
            onMain(new Runnable() { @Override public void run() { onTuned(k, station, now); } });
        } catch (Throwable t) { Log.w(TAG, "favori DAB+ suivi : " + t); }
    }

    /** RadioService$DabTunerCallback.onDabStationListInfoChanged : la radio réutilise cette liste, elle est copiée tout de suite. */
    public static void list(List<?> stations) {
        try {
            final List<Object> copy = stations == null ? new ArrayList<Object>() : new ArrayList<Object>(stations);
            final long now = Follow.now();
            DabCodes.newList();
            Stations.given(copy);
            if (!copy.isEmpty()) listAt = now;
            onMain(new Runnable() { @Override public void run() { onList(now); } });
        } catch (Throwable t) { Log.w(TAG, "favori DAB+ suivi (liste) : " + t); }
    }

    private static void onTuned(DabCodes.Code k, Object station, long at) {
        boolean own = k.key.equals(expected) && at - expectedAt < OWN_MS;
        expected = null;
        if (own) return;
        round.stop();
        // Pendant une bascule DAB+ → FM, c'est elle qui essaie le DAB+
        if (!DabFallback.away()) {
            Object storage = DabFallback.storage();
            favourite = Stations.dabFavourite(storage, station);
            if (favourite != null && Stations.codes(storage, favourite).size() > 1) round.start(k, at);
        }
        update();
    }

    private static void onList(long now) {
        Object storage = DabFallback.storage();
        Stations.learn(storage);
        if (round.state != IDLE) round.list(now);
        else follow(storage, now);
        update();
    }

    /** La station DAB+ en cours est suivie si c'est celle d'un favori à plusieurs codes. */
    static void follow(Object storage, long now) {
        if (DabFallback.away() || DabFallback.band(storage) != 4) return;
        Object cur = DabFallback.current(storage);
        favourite = Stations.dabFavourite(storage, cur);
        if (favourite != null && Stations.codes(storage, favourite).size() > 1) round.play(DabCodes.Code.of(cur), now);
        update();
    }

    /** DabFallback, station perdue : un autre code du favori est annoncé par le tuner ; vrai s'il est accordé. */
    static boolean jump(long now) {
        boolean done = round.jump(now);
        update();
        return done;
    }

    /** La radio est passée en FM (DabFallback), ou l'étoile du favori est retirée. */
    static void stop() {
        round.stop();
        onMain(new Runnable() { @Override public void run() { update(); } });
    }

    /** Vrai pendant l'essai d'un code : la bascule DAB+ → FM attend. */
    static boolean trying() { return round.state == TRYING; }

    static boolean following() { return round.state != IDLE; }

    /** Code accordé en ce moment pour ce favori (son service), null s'il n'est pas suivi : c'est la station qu'il désigne. */
    static String aimed(long sid) {
        Map.Entry<Long, String> a = aimed;
        return round.state == IDLE || a == null || a.getKey() != sid ? null : a.getValue();
    }
    private static volatile Map.Entry<Long, String> aimed;

    /** Fil de lecture du tuner : chaque mesure 0c. */
    static void frame(final int[] f, final long now) {
        if (round.state == IDLE || f == null || f.length < 3 || f[0] != 0x0c) return;
        onMain(new Runnable() { @Override public void run() { round.frame(f[1], f[2], now); update(); } });
    }

    // Trame d'accord (01) : kHz, multiplex, service
    private static int[] lastTune;

    /**
     * Vrai si le tuner s'est recalé tout seul sur la même station (même trame d'accord, sans rien que la radio ait demandé) :
     * ce n'est pas un changement de station, et la bascule DAB+ → FM ne doit pas recommencer son attente (elle mettait 33 s).
     */
    static synchronized boolean again(int[] f, long now) {
        if (f == null || f.length < 1 || f[0] != 0x01) return false;
        boolean same = Arrays.equals(lastTune, f);
        lastTune = f;
        return same && now - askedAt > ASKED_MS;
    }

    /** Codes (16 bits) des dernières stations DAB+ accordées : le tuner en donne parfois un pour une fréquence FM (FmLogo.echo). */
    private static final LinkedList<Integer> recent = new LinkedList<>();
    private static final int RECENT = 4;

    static boolean recent(int code) { synchronized (recent) { return recent.contains(code); } }

    /** Vrai juste après un accord DAB+ : la bande n'est pas encore enregistrée. */
    static boolean starting() { return Follow.now() - askedAt < BAND_LAG_MS; }

    /** Le journal du tuner n'est lu que pendant qu'un favori est suivi. */
    private static void update() {
        aimed = favourite == null || round.cur == null ? null
                : new AbstractMap.SimpleImmutableEntry<>(DabCodes.Code.of(favourite).sid, round.cur.key);
        Reception.following(round.state != IDLE);
        schedule();
    }

    /** Délai du prochain battement, 0 sans battement prévu. */
    private static long scheduled;

    private static final Runnable tick = new Runnable() {
        @Override public void run() {
            scheduled = 0;
            if (round.state == IDLE) return;
            try { beat(); } catch (Throwable t) { round.stop(); Log.w(TAG, "favori DAB+ suivi : " + t); }
            update();
        }
    };

    static void beat() {
        long now = Follow.now();
        // La bande peut mettre quelques secondes à être notée après un accord
        if (DabFallback.band(DabFallback.storage()) != 4 && round.age(now) > Follow.BAND_MS) round.stop();
        else round.tick(now);
    }

    private static void schedule() {
        long delay = round.state == TRYING ? 1_000 : 5_000;
        if (round.state == IDLE || scheduled > 0 && scheduled <= delay) return;
        main().removeCallbacks(tick);
        scheduled = delay;
        main().postDelayed(tick, delay);
    }

    private static synchronized Handler main() {
        if (main == null) main = new Handler(Looper.getMainLooper());
        return main;
    }

    private static void onMain(final Runnable r) {
        main().post(new Runnable() {
            @Override public void run() { try { r.run(); } catch (Throwable t) { Log.w(TAG, "favori DAB+ suivi : " + t); } }
        });
    }

    /** Tests : tout ce qui est tenu en mémoire est oublié, comme au démarrage de la radio. */
    static synchronized void reset() {
        round.stop();
        favourite = null;
        aimed = null;
        expected = null;
        askedAt = Long.MIN_VALUE / 2;
        listAt = -1;
        lastTune = null;
        scheduled = 0;
        synchronized (recent) { recent.clear(); }
    }
}
