package app.mg4dash.radiodash;

import android.content.Context;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;

import java.lang.ref.WeakReference;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Bascule DAB+ → FM faite par Radio Dash, avec retour au DAB+ (MG4Radio #22 ; choix du propriétaire, 12/12/2026 : « il faudra le faire
 * nous-même la bascule automatique et que ça revienne tout seul en DAB quand la réception est suffisante »).
 *
 * Seul signe de réception en DAB+ : la trame 0c du tuner, toutes les 2 s (voir Reception). Octet 1 = qualité du son
 * en % (100 reçu, 0 coupé), octet 2 = état (0 bon, 1 dégradé, 2 perdu). Relevé du trajet du 12/12/2026 : 100 % sur
 * toute la route ; à l'entrée d'un parking couvert 69, 93, 92, 76 % (état 1) puis 0 (état 2) ; après chaque accord, 0 % avec
 * l'état 0 pendant 2 à 4 s, le temps de caler. Le « Service suivant » du tuner n'est pas passé en FM.
 *
 * Station perdue (état 2 ou qualité 0) pendant 4 s, hors des 8 s qui suivent un accord, radio en lecture : la radio
 * passe en FM sur la fréquence de la même station (même code qu'en DAB+, sinon même nom ; fréquence déjà entendue
 * avec son code, voir FmLogo.fmKhz). Sans fréquence connue, rien ne change.
 *
 * Station d'une autre ville (MG4Radio #33) : un favori peut avoir plusieurs codes DAB+, et DabFollow les essaie avant de
 * penser à la FM ; la bascule attend qu'il ait fini, et passe en FM dès qu'aucun n'est reçu. Pour une station sans étoile,
 * si le tuner capte un service du même nom, c'est celui-ci qui est accordé d'abord.
 *
 * Retour : en FM le tuner ne dit rien du DAB+. La radio réessaie donc le DAB+ après 1, 2, 4 puis 8 minutes (puis
 * toutes les 8 min) ; l'essai réussit dès une mesure à 90 % ou plus, il échoue après deux mesures « perdu » ou 6 s,
 * et la radio repasse en FM. À partir du 3e essai, un sur deux vise un autre code du favori : la voiture a pu changer de
 * ville. Une action de l'utilisateur (autre station, autre bande) arrête tout.
 *
 * Éteint par défaut (choix du propriétaire, 12/12/2026). Interrupteur dans la page de réglages de la radio (roue dentée,
 * onglet DAB+, RdsPage ; avant la 1.6.5 bêta 15, bouton « Bascule FM » en haut à droite des stations), qui écrit la clé
 * Settings.Global « radiodash_dab_fallback » : 1 allumé, 0 éteint.
 */
public final class DabFallback {
    private static final String TAG = "RadioDash";

    static final String KEY = "radiodash_dab_fallback";
    /**
     * Station FM à remettre quand le DAB+ reprend (« canal;kHz de la bascule »), gardée hors de la mémoire du processus
     * pour survivre à un redémarrage de la radio pendant la bascule. Écrite à la bascule et au retour seulement.
     */
    static final String PENDING_KEY = "radiodash_dab_fallback_fm";

    static boolean enabled(String value) { return value != null && value.trim().equals("1"); }

    /** État de l'interrupteur (éteint si la clé manque ou ne se lit pas). */
    static boolean isOn(Context c) {
        try { return enabled(Settings.Global.getString(c.getContentResolver(), KEY)); } catch (Throwable t) { return false; }
    }

    /** Interrupteur : la clé change, Reception.apply allume ou éteint la bascule et la lecture du tuner. */
    static void setOn(Context c, boolean value) {
        try {
            Settings.Global.putString(c.getContentResolver(), KEY, value ? "1" : "0");
            Log.i(TAG, "bascule DAB+ vers FM " + (value ? "allumée" : "éteinte"));
        } catch (Throwable t) { Log.w(TAG, "bascule DAB+ vers FM : " + t); }
    }

    /** Après un accord, la qualité reste à 0 le temps de caler : 2 à 4 s vus sur la route. */
    static final long SETTLE_MS = 8_000;
    /** Station perdue depuis ce temps : bascule (trois mesures de suite à 2 s d'écart). */
    static final long LOST_MS = 4_000;
    /** Essai de retour réussi dès une mesure à cette qualité, avec l'état « bon ». */
    static final int GOOD_QUALITY = 90;
    /** Essai de retour raté après ce temps sans bonne mesure. */
    static final long TRY_MS = 6_000;
    /** Attente avant chaque essai de retour (choix retenu : 1, 2, 4, 8 min, puis 8 min). */
    static final long[] RETRY_MS = {60_000, 120_000, 240_000, 480_000};
    /** Après une action de Radio Dash, la radio met une à deux secondes à enregistrer la bande : pas lue avant. */
    static final long OWN_ACTION_MS = 6_000;

    /** Station sans fréquence FM connue : nouvel essai après ce temps. */
    static final long NO_FM_MS = 60_000;

    static final int NORMAL = 0, ON_FM = 1, TRYING = 2;
    /** Autre fréquence FM pendant la bascule, code PI pas encore reçu : attente du RDS avant de décider. */
    static final long AF_WAIT_MS = 10_000;
    static final int AF = 1, USER = 0, WAIT = -1;
    static final int NONE = 0, TO_FM = 1, TRY_DAB = 2, BACK_TO_FM = 3, BACK_ON_DAB = 4;

    /** Décisions seules, sans Android : mesures et temps en entrée, action à faire en sortie. */
    static final class Machine {
        private final long[] retry;
        int state = NORMAL;
        int tries;
        private long tunedAt = Long.MIN_VALUE / 2, lostSince = -1, tryAt, nextTryAt;
        private int lostFrames;
        private long noFmUntil = Long.MIN_VALUE;

        Machine(long[] retry) { this.retry = retry; }

        /** Accord DAB+ (trame 01) : la qualité est à 0 quelques secondes, ce n'est pas une perte. */
        void tuned(long now) {
            tunedAt = now;
            lostSince = -1;
            noFmUntil = Long.MIN_VALUE;
        }

        /** Vrai tant que la station écoutée n'a pas de fréquence FM connue. */
        boolean noFm(long now) { return now < noFmUntil; }

        /** Mesure 0c d'une station DAB+ écoutée. */
        int frame(int quality, int status, long now, boolean playing) {
            boolean lost = status == 2 || quality == 0;
            switch (state) {
                case NORMAL:
                    if (!playing || noFm(now) || now - tunedAt < SETTLE_MS || !lost) { lostSince = -1; return NONE; }
                    if (lostSince < 0) lostSince = now;
                    return now - lostSince >= LOST_MS ? TO_FM : NONE;
                case TRYING:
                    if (quality >= GOOD_QUALITY && status == 0) {
                        state = NORMAL;
                        tries = 0;
                        lostSince = -1;
                        tunedAt = now;
                        return BACK_ON_DAB;
                    }
                    if (status == 2 && ++lostFrames >= 2) return fail(now);
                    return NONE;
                default:
                    return NONE;
            }
        }

        /** Toutes les 2 s hors de l'état normal : essai de retour à l'heure, essai trop long. */
        int tick(long now, boolean playing) {
            if (state == TRYING && now - tryAt >= TRY_MS) return fail(now);
            if (state == ON_FM && playing && retry.length > 0 && now >= nextTryAt) {
                state = TRYING;
                tryAt = now;
                lostFrames = 0;
                return TRY_DAB;
            }
            return NONE;
        }

        /** La radio est passée en FM. */
        void fellBack(long now) {
            state = ON_FM;
            tries = 0;
            nextTryAt = now + wait(0);
        }

        /** Pas de fréquence FM connue pour cette station : cherchée de nouveau au prochain accord, ou une minute après. */
        void noFmAt(long now) {
            noFmUntil = now + NO_FM_MS;
            lostSince = -1;
        }

        /** L'utilisateur a changé de station ou de bande : il reprend la main. */
        void userTook() {
            state = NORMAL;
            tries = 0;
            lostSince = -1;
        }

        private int fail(long now) {
            state = ON_FM;
            tries++;
            nextTryAt = now + wait(tries);
            return BACK_TO_FM;
        }

        long wait(int n) { return retry.length == 0 ? Long.MAX_VALUE / 4 : retry[Math.min(n, retry.length - 1)]; }
    }

    /**
     * Fréquence FM (kHz) de la station d'un service DAB+ : celle de l'index des logos (fréquence → code déjà entendu)
     * sous le même code, sinon sous un code dont le nom RDS a la même marque. La fréquence FM écoutée en dernier
     * passe en premier si elle convient ; sinon, parmi plusieurs fréquences d'une station nationale, celle entendue
     * le plus récemment (seen : kHz → minutes), donc celle de la région où l'on roule ; à égalité, la plus basse.
     * 0 si aucune n'est connue.
     */
    static int fallbackKhz(String ownKey, String brand, Map<Integer, String> index, Map<String, String> names,
                           Map<Integer, Long> seen, int preferKhz) {
        if (index == null || index.isEmpty()) return 0;
        Set<String> keys = new HashSet<>();
        if (ownKey != null && index.containsValue(ownKey)) keys.add(ownKey);
        else if (brand != null && !brand.isEmpty() && names != null) {
            for (Map.Entry<String, String> e : names.entrySet())
                if (brand.equals(FmLogo.brand(e.getValue()))) keys.add(e.getKey());
        }
        if (keys.isEmpty()) return 0;
        if (preferKhz > 0 && FmLogo.fmBand(preferKhz) && keys.contains(index.get(preferKhz))) return preferKhz;
        int best = 0;
        long bestSeen = Long.MIN_VALUE;
        for (Map.Entry<Integer, String> e : new TreeMap<>(index).entrySet()) {
            if (!FmLogo.fmBand(e.getKey()) || !keys.contains(e.getValue())) continue;
            Long t = seen == null ? null : seen.get(e.getKey());
            long when = t == null ? -1 : t;
            if (best == 0 || when > bestSeen) { best = e.getKey(); bestSeen = when; }
        }
        return best;
    }

    // ── Sur la voiture ───────────────────────────────────────────────────────

    private static final Machine machine = new Machine(RETRY_MS);
    private static volatile boolean on;
    private static WeakReference<Context> service = new WeakReference<>(null);
    private static WeakReference<MediaSession> session = new WeakReference<>(null);
    private static volatile android.media.session.MediaController cachedController;
    private static Handler main;
    private static int fmKhz;
    /** Service DAB+ perdu au moment de la bascule, et station FM enregistrée avant elle (0 = rien à remettre). */
    private static long fallbackSid;
    private static int userFmChannel;
    /** Station DAB+ de la bascule en cours, à retrouver ; null hors d'une bascule. */
    private static Object lostDab;
    private static long ownActionAt = Long.MIN_VALUE / 2;
    private static boolean ticking;
    /** Service DAB+ d'une autre ville déjà remplacé par celui du même nom, et quand : un seul essai avant la FM. */
    private static long hereSid;
    private static long hereAt;
    static final long HERE_AGAIN_MS = 60_000;

    /** RadioMBService.onCreate (par Bands.session) : service qui change de bande, session qui dit si la radio joue. */
    static void attach(Context mbService, MediaSession s) {
        service = new WeakReference<>(mbService);
        session = new WeakReference<>(s);
        try { cachedController = s == null ? null : s.getController(); } catch (Throwable t) { cachedController = null; }
        if (main == null) main = new Handler(Looper.getMainLooper());
        loadPending(mbService);
    }

    /**
     * La fréquence FM a changé pendant la bascule : même code PI que la station de la bascule = la radio a suivi la
     * station sur une autre fréquence (RDS AF), pas un choix de l'utilisateur. Code pas encore reçu : on attend
     * 10 s ; ensuite, c'est un choix.
     */
    static int fmChange(int same, long waitedMs) {
        if (same == 1) return AF;
        if (same == 0) return USER;
        return waitedMs < AF_WAIT_MS ? WAIT : USER;
    }

    /** « canal;kHz;service DAB+ » → {canal, kHz, service}, null si illisible. Canal 0 : aucune station FM d'avant. */
    static long[] parsePending(String value) {
        if (value == null) return null;
        String[] p = value.trim().split(";");
        if (p.length != 3) return null;
        try {
            long ch = Long.parseLong(p[0].trim()), khz = Long.parseLong(p[1].trim()), sid = Long.parseLong(p[2].trim(), 16);
            return ch >= 0 && khz > 0 ? new long[] {ch, khz, sid} : null;
        } catch (NumberFormatException e) { return null; }
    }

    static String pendingValue(int channel, int khz, long sid) {
        return Math.max(channel, 0) + ";" + khz + ";" + Long.toHexString(sid).toUpperCase(java.util.Locale.ROOT);
    }

    /** Bascule notée avant un redémarrage de la radio : station FM d'avant à remettre, essais de retour à reprendre. */
    private static long[] resume;

    private static void loadPending(Context c) {
        if (c == null || machine.state != NORMAL) return;
        try {
            long[] p = parsePending(Settings.Global.getString(c.getContentResolver(), PENDING_KEY));
            if (p == null) return;
            userFmChannel = (int) p[0];
            fmKhz = (int) p[1];
            fallbackSid = p[2];
            resume = p;
            resumeIfOn();
        } catch (Throwable t) { Log.w(TAG, "bascule FM (station d'avant, lecture) : " + t); }
    }

    /**
     * Radio redémarrée pendant une bascule, interrupteur allumé, toujours en FM sur la station de la bascule : les
     * essais de retour vers le DAB+ reprennent depuis le premier (1 min).
     */
    private static void resumeIfOn() {
        Handler h = main;
        if (h == null) return;
        h.post(new Runnable() {
            @Override public void run() {
                try {
                    Context c = service.get();
                    if (!on || resume == null || c == null || machine.state != NORMAL) return;
                    resume = null;
                    Object storage = storage(c);
                    if (band(storage) != 1 || FmLogo.khz(channel(storage, 1)) != fmKhz) return;
                    long now = Follow.now();
                    ownActionAt = now;
                    lostDab = current(storage);
                    fallbackSid = sid(lostDab);
                    machine.fellBack(now);
                    Reception.note("B;resume;" + fmKhz);
                    schedule();
                } catch (Throwable t) { Log.w(TAG, "bascule DAB/FM (reprise) : " + t); }
            }
        });
    }

    private static void savePending(Context c, String value) {
        if (c == null) return;
        try {
            String now = Settings.Global.getString(c.getContentResolver(), PENDING_KEY);
            if (value.equals(now == null ? "" : now)) return;   // pas d'écriture inutile (démarrage interrupteur éteint)
            Settings.Global.putString(c.getContentResolver(), PENDING_KEY, value);
        }
        catch (Throwable t) { Log.w(TAG, "bascule FM (station d'avant, écriture) : " + t); }
    }

    static void setEnabled(boolean enabled) {
        on = enabled;
        if (enabled) resumeIfOn();
        Handler h = main;
        if (!enabled && h != null) h.post(new Runnable() { @Override public void run() { switchedOff(); } });
    }

    /**
     * Interrupteur éteint : plus de bascule. En DAB+ (pendant un essai), la station FM d'avant est remise tout de
     * suite. En FM, la station de la bascule reste celle qu'on écoute : rien à remettre.
     */
    private static void switchedOff() {
        resume = null;
        machine.userTook();
        if (userFmChannel <= 0) { dropPending(); return; }
        try {
            Context c = service.get();
            if (c == null) return;
            Object storage = storage(c);
            if (band(storage) == 4) restoreFm(storage);
            else dropPending();
        } catch (Throwable t) { Log.w(TAG, "bascule DAB/FM : " + t); }
    }

    /** Fil de lecture du tuner (Reception) : chaque trame « Respond#86 » ; traitée sur le fil principal. */
    static void frame(final int[] f, final long now) {
        if (!on || f == null || f.length < 1 || (f[0] != 0x0c && f[0] != 0x01)) return;
        Handler h = main;
        if (h == null) return;
        h.post(new Runnable() { @Override public void run() { onFrame(f, now); } });
    }

    private static void onFrame(int[] f, long now) {
        try {
            Context c = service.get();
            if (c == null || !on) return;
            Object storage = storage(c);
            int band = band(storage);
            watchUser(storage, band, now);
            if (machine.state == NORMAL && userFmChannel > 0) settlePending(storage, band);
            // Un autre code du favori est essayé (DabFollow) : c'est un accord comme un autre, la bascule attend
            if (f[0] == 0x01 || machine.state == NORMAL && DabFollow.trying()) { machine.tuned(now); return; }
            if (machine.state == NORMAL && band != 4) return;
            act(c, storage, machine.frame(f.length > 1 ? f[1] : 0, f.length > 2 ? f[2] : 0, now, playing()), now);
        } catch (Throwable t) { Log.w(TAG, "bascule DAB/FM : " + t); }
    }

    private static final Runnable tick = new Runnable() {
        @Override public void run() {
            ticking = false;
            try {
                Context c = service.get();
                if (c == null || !on || machine.state == NORMAL) return;
                long now = Follow.now();
                Object storage = storage(c);
                // Pendant l'attente du code PI d'une autre fréquence FM, pas d'essai de retour : s'il s'agit d'un
                // choix de l'utilisateur, l'essai le perdrait
                if (watchUser(storage, band(storage), now)) return;
                act(c, storage, machine.tick(now, playing()), now);
            } catch (Throwable t) { Log.w(TAG, "bascule DAB/FM : " + t); }
            finally { schedule(); }
        }
    };

    private static void schedule() {
        if (ticking || machine.state == NORMAL || main == null) return;
        ticking = true;
        main.postDelayed(tick, 2_000);
    }

    /**
     * Vrai si l'utilisateur a repris la main hors de l'état normal. Une autre station DAB+ que celle de la bascule se
     * voit tout de suite, même pendant un essai de retour (l'essai remet la même station). Une autre bande ou une
     * autre fréquence FM se voit après les 6 s où la radio enregistre l'action de Radio Dash.
     */
    static boolean userTookOver(int state, int band, int fmChannelKhz, int fmKhz, long dabSid, long fallbackSid, boolean ownActionRecent) {
        if (state == NORMAL) return false;
        if (band == 4 && fallbackSid != 0 && dabSid != 0 && dabSid != fallbackSid) return true;
        // Pendant un essai, Radio Dash ne touche pas à la fréquence FM : une autre fréquence est le choix de
        // l'utilisateur, à garder même dans les 6 s de l'essai (sinon l'échec de l'essai la remplacerait).
        if (state == TRYING && band == 1 && fmChannelKhz > 0 && fmChannelKhz != fmKhz) return true;
        if (ownActionRecent) return false;
        return state == ON_FM ? band != 1 || fmChannelKhz != fmKhz : band == 1 && fmChannelKhz != fmKhz;
    }

    private static int otherKhz;
    private static long otherSince;

    /** Vrai pendant l'attente du code PI d'une autre fréquence FM (rien d'autre à faire jusque-là). */
    private static boolean watchUser(Object storage, int band, long now) {
        int ch = FmLogo.khz(channel(storage, 1));
        if (ch == fmKhz) otherKhz = 0;   // de retour sur la fréquence de la bascule : prochaine attente depuis zéro
        if (machine.state != NORMAL && band == 1 && ch > 0 && fmKhz > 0 && ch != fmKhz) {
            if (ch != otherKhz) { otherKhz = ch; otherSince = now; }
            Context c = service.get();
            int d = fmChange(FmLogo.sameStation(FmLogo.stationOf(c, ch), FmLogo.stationOf(c, fmKhz)), now - otherSince);
            if (d == WAIT) return true;
            if (d == AF) {
                fmKhz = ch;
                savePending(c, pendingValue(userFmChannel, ch, fallbackSid));
                Reception.note("B;af;" + ch);
            }
        }
        if (!userTookOver(machine.state, band, ch, fmKhz, sid(current(storage)), fallbackSid,
                now - ownActionAt < OWN_ACTION_MS)) return false;
        machine.userTook();
        lostDab = null;
        // Choix à la main en DAB+ : la station FM d'avant la bascule redevient celle de la bande FM
        if (band == 4) {
            restoreFm(storage);
            DabFollow.follow(storage, now);
        }
        else if (userFmChannel <= 0) dropPending();   // rien à remettre : la bascule notée est oubliée
        Reception.note("B;user");
        return false;
    }

    /**
     * Station FM d'avant encore à remettre hors d'une bascule (radio redémarrée, ou reprise par l'utilisateur) :
     * remise en DAB+ si la bande FM est toujours sur la fréquence de la bascule ; oubliée si l'utilisateur a choisi
     * une autre fréquence FM entre-temps.
     */
    private static void settlePending(Object storage, int band) {
        int khz = FmLogo.khz(channel(storage, 1));
        if (khz > 0 && khz != fmKhz && FmLogo.sameStation(FmLogo.stationOf(service.get(), khz),
                FmLogo.stationOf(service.get(), fmKhz)) != 1) dropPending();
        else if (band == 4) restoreFm(storage);
    }

    private static void dropPending() {
        userFmChannel = 0;
        savePending(service.get(), "");
    }

    /** Station FM choisie à la main avant la bascule : remise dans la bande FM (sans l'accorder) quand le DAB+ reprend. */
    private static void restoreFm(Object storage) {
        int ch = userFmChannel;
        dropPending();
        if (ch <= 0) return;
        try {
            java.lang.reflect.Method m = Reflect.method(storage.getClass(), "storeRadioChannel", int.class, int.class);
            if (m != null) m.invoke(storage, 1, ch);
        }
        catch (Throwable t) { Log.w(TAG, "bascule FM (station d'avant) : " + t); }
    }

    private static void act(Context c, Object storage, int action, long now) {
        switch (action) {
            case TO_FM: {
                if (DabFollow.jump(now)) { machine.tuned(now); return; }
                Object dab = current(storage);
                if (!DabFollow.following() && tuneHere(c, storage, dab, now)) return;
                fallBack(c, storage, dab, now);
                return;
            }
            case TRY_DAB:
                ownActionAt = now;
                aimHere(storage);
                Bands.setBand(c, "DAB");
                Reception.note("B;try;" + machine.tries);
                schedule();
                return;
            case BACK_TO_FM:
                // Essai sous un autre code : la station de la bascule redevient celle du DAB+, si l'utilisateur y revient lui-même
                if (lostDab != null && !DabCodes.same(current(storage), lostDab) && store(storage, lostDab)) fallbackSid = sid(lostDab);
                toFm(c, storage, now);
                Reception.note("B;fail;" + machine.tries);
                schedule();
                return;
            case BACK_ON_DAB:
                lostDab = null;
                restoreFm(storage);
                DabFollow.follow(storage, now);
                Reception.note("B;dab");
                Log.i(TAG, "DAB+ revenu");
                notifySwitch(c, Texts.tr(java.util.Locale.getDefault(), 63));
                return;
            default:
        }
    }

    /** Station DAB+ perdue : la radio passe en FM sur la même station ; faux si aucune fréquence n'est connue pour elle. */
    private static boolean fallBack(Context c, Object storage, Object dab, long now) {
        long sid = sid(dab);
        int khz = FmLogo.fmKhz(c, sid, Stations.serviceName(dab), Stations.multiplex(dab), FmLogo.khz(channel(storage, 1)));
        if (khz <= 0) {
            machine.noFmAt(now);
            Reception.note("B;nofm;" + sidHex(dab));
            return false;
        }
        if (!DabCodes.same(dab, current(storage))) store(storage, dab);
        fmKhz = khz;
        fallbackSid = sid;
        lostDab = dab;
        userFmChannel = channel(storage, 1);
        savePending(c, pendingValue(userFmChannel, khz, sid));
        toFm(c, storage, now);
        machine.fellBack(now);
        DabFollow.stop();
        Reception.note("B;fm;" + khz + ";" + sidHex(dab));
        Log.i(TAG, "DAB+ perdu : bascule en FM " + khz);
        schedule();
        try {
            notifySwitch(c, String.format(java.util.Locale.getDefault(), Texts.tr(java.util.Locale.getDefault(), 62),
                    Names.frequency(khz, false) + " MHz"));
        } catch (Throwable ignored) {}
        return true;
    }

    private static void notifySwitch(final Context c, final String msg) {
        if (c == null || msg == null || msg.isEmpty()) return;
        Handler h = main;
        if (h == null) return;
        h.post(new Runnable() {
            @Override public void run() {
                try {
                    android.widget.Toast.makeText(c.getApplicationContext(), msg, android.widget.Toast.LENGTH_SHORT).show();
                } catch (Throwable ignored) {}
            }
        });
    }

    /**
     * Aucun code du favori n'est reçu (DabFollow) : la FM tout de suite, sans attendre une nouvelle perte. dab : la station à
     * retrouver ensuite en DAB+. Faux si la bascule est éteinte, ou sans fréquence FM connue.
     */
    static boolean toFmNow(Object dab, long now) {
        Context c = service.get();
        if (!on || c == null || dab == null || machine.state != NORMAL) return false;
        Object storage = storage();
        return band(storage) == 4 && fallBack(c, storage, dab, now);
    }

    /**
     * Station sans étoile perdue, mais dont le tuner capte ici un service du même nom : celui-ci est accordé. Un essai par
     * minute au plus : si la station n'y est pas reçue non plus, la bascule passe en FM.
     */
    private static boolean tuneHere(Context c, Object storage, Object dab, long now) {
        Object here = Stations.here(storage, dab);
        if (DabCodes.same(here, dab) || !tryHere(sid(dab), hereSid, now - hereAt)) return false;
        hereSid = sid(dab);
        hereAt = now;
        if (!radio("dabTune", here)) return false;
        machine.tuned(now);
        Reception.note("B;here;" + sidHex(here));
        Log.i(TAG, "DAB+ perdu : même station sous un autre code");
        return true;
    }

    static boolean tryHere(long sid, long lastSid, long since) { return sid != lastSid || since >= HERE_AGAIN_MS; }

    /** Essai de retour n° tries (depuis 0) : vrai s'il vise un autre code du favori que celui de la bascule. */
    static boolean elsewhere(int tries) { return tries >= 2 && tries % 2 == 0; }

    /** Essai de retour au DAB+ : il accorde la station DAB+ enregistrée, posée ici d'abord sous le code à essayer. */
    private static void aimHere(Object storage) {
        Object cur = current(storage), dab = lostDab != null ? lostDab : cur;
        Object here = elsewhere(machine.tries) ? Stations.otherCode(storage, dab, machine.tries / 2 - 1) : null;
        if (here == null) here = Stations.here(storage, dab);
        if (!DabCodes.same(here, cur)) {
            if (!store(storage, here)) return;
            Reception.note("B;here;" + sidHex(here));
        }
        fallbackSid = sid(here);
    }

    /** Station DAB+ enregistrée comme celle en cours, sans l'accorder. */
    private static boolean store(Object storage, Object dab) {
        try {
            Class<?> dabCls = Reflect.cls("com.android.car.radio.service.RadioDabStation");
            java.lang.reflect.Method m = Reflect.method(storage.getClass(), "storeCurrentDabStation", dabCls);
            if (m == null) return false;
            m.invoke(storage, dab);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "bascule DAB/FM (station DAB+) : " + t);
            return false;
        }
    }

    private static long sid(Object station) {
        Object id = call(station, "getServiceId");
        return id instanceof Number ? ((Number) id).longValue() : 0;
    }

    private static String sidHex(Object station) { return Long.toHexString(sid(station)).toUpperCase(java.util.Locale.ROOT); }

    /**
     * Accord par le service radio auquel RadioMBService est relié, celui de ses propres changements de bande : « dabTune »
     * (station DAB+) ou « tune » (station FM). Faux si la radio n'est pas prête.
     */
    static boolean radio(String method, Object station) {
        try {
            Context mbService = service.get();
            if (mbService == null || station == null) return false;
            Object rm = Reflect.fieldValue(mbService, "mRadioManager");
            if (rm == null) return false;
            for (java.lang.reflect.Method m : rm.getClass().getMethods()) {
                if (!m.getName().equals(method) || m.getParameterTypes().length != 1) continue;
                m.setAccessible(true);
                m.invoke(rm, station);
                return true;
            }
        } catch (Throwable t) { Log.w(TAG, "accord (" + method + ") : " + t); }
        return false;
    }

    /** Vrai pendant une bascule : la radio est en FM à la place du DAB+, ou essaie d'y revenir. */
    static boolean away() { return machine.state != NORMAL; }

    /** Vrai si la bascule est allumée et peut servir à la station écoutée. */
    static boolean watching() { return on && !machine.noFm(Follow.now()); }

    /** Fréquence FM enregistrée d'abord : le changement de bande de la radio accorde la fréquence enregistrée. */
    private static void toFm(Context c, Object storage, long now) {
        ownActionAt = now;
        try {
            storage.getClass().getMethod("storeRadioChannel", int.class, int.class).invoke(storage, 1, fmKhz);
        } catch (Throwable t) { Log.w(TAG, "bascule FM (fréquence) : " + t); }
        Bands.setBand(c, "FM");
    }

    /** Vrai si la radio est en lecture (n'importe quelle bande). */
    static boolean playing() {
        try {
            android.media.session.MediaController mc = cachedController;
            if (mc == null) {
                MediaSession s = session.get();
                mc = s == null ? null : s.getController();
                cachedController = mc;
            }
            PlaybackState p = mc == null ? null : mc.getPlaybackState();
            return p != null && p.getState() == PlaybackState.STATE_PLAYING;
        } catch (Throwable t) { return false; }
    }

    private static Object storage(Context c) throws Exception {
        Class<?> cls = Reflect.cls("com.saicmotor.radio.model.RadioStorage");
        java.lang.reflect.Method m = Reflect.method(cls, "getInstance", Context.class);
        return m == null ? null : m.invoke(null, c.getApplicationContext());
    }

    /** Base de la radio, null si elle ne se lit pas (radio pas encore prête). */
    static Object storage() {
        try {
            Context c = service.get();
            return storage(c != null ? c : Follow.ctx());
        } catch (Throwable t) { return null; }
    }

    /** Station DAB+ enregistrée comme celle en cours. */
    static Object current(Object storage) { return call(storage, "getCurrentDabStation"); }

    static int band(Object storage) {
        Object b = call(storage, "getStoredRadioBand");
        return b instanceof Number ? ((Number) b).intValue() : -1;
    }

    private static int channel(Object storage, int band) {
        try {
            java.lang.reflect.Method m = Reflect.method(storage.getClass(), "getStoredRadioChannel", int.class);
            return m == null ? -1 : ((Number) m.invoke(storage, band)).intValue();
        } catch (Throwable t) { return -1; }
    }

    private static Object call(Object target, String name) {
        return Reflect.call(target, name);
    }
}
