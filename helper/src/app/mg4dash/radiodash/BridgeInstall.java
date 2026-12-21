package app.mg4dash.radiodash;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.IntentSender;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Log;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Installation automatique du pont radio et du raccourci (bridge/, embarqués dans les assets de Radio Dash) sur les
 * voitures dont la radio d'origine est en deux applis : SWI68 (pont sans uid partagé, 52 fonctions) et SWI133 (pont en
 * uid system, 58 fonctions). La voiture est reconnue à la table de son service radio d'usine ({@link BridgeTable}),
 * lue dans l'APK du système même quand le pont est installé par-dessus, et à son écran radio d'origine. Ailleurs
 * (radio A9 : SWI69…, ou firmware inconnu), rien n'est installé.
 *
 * Quand : à l'allumage et après une mise à jour de Radio Dash (BridgeReceiver), au démarrage de sa session média
 * (MG4Dash la relie dès l'allumage) et de son écran. Installation et retrait sans écran de confirmation (Radio Dash
 * tourne en uid system). La première installation se fait seulement quand la radio d'origine ne peut pas jouer : Radio
 * Dash en lecture (elle a alors le focus audio) ; sinon elle attend la prochaine lecture de Radio Dash. Tant que le
 * service radio ou l'écran radio est désactivé (l'ancien réglage « Couper la radio d'origine » de MG4Dash), rien n'est
 * installé : l'installation le rallumerait (Android 9 rallume un paquet système mis à jour), puis ce réglage le
 * recouperait, pont compris. Un pont déjà en place qu'on rallume demande ensuite un soft reset, comme une installation.
 * Le pont n'est remplacé que quand son numéro change (bridge/VERSION, méta-donnée « radiodash.bridge »). Après une
 * installation ou un retrait, l'écran de Radio Dash dit une fois de faire un soft reset de l'écran (l'accueil, la barre
 * système et le combiné ne retrouvent la radio qu'après) ; la page de réglages le rappelle tant qu'il n'est pas fait.
 * Radio Dash ne redémarre jamais l'écran elle-même : après pm.reboot, l'écran d'une voiture est resté noir jusqu'au
 * soft reset (MG4Radio #30).
 *
 * L'interrupteur « Remplacer la radio d'origine » (page de réglages) est allumé par défaut sur SWI68 et SWI133 depuis la
 * 1.6.5 bêta 20 ({@link #DEFAULT_ON}) : choix du propriétaire du 20/12/2026, après les essais, le pont devient le seul
 * réglage de la radio d'origine (la reprise de la main et la coupure de MG4Dash sont retirées). Seul un interrupteur
 * éteint à la main reste éteint. Sur SWI165, il est éteint par défaut depuis la 1.6.5 bêta 23 ({@link #defaultOn(String)}) :
 * son service radio a la même table que celui de SWI68, le pont s'y installait donc tout seul alors que le propriétaire
 * voulait attendre un essai sur SWI165 ; chez le seul testeur, le DAB+ ne trouve rien (MG4Radio #33). Allumé à la main, il
 * reste allumé. Allumé, Radio Dash installe le pont dès que possible ; éteint, elle retire le pont et le raccourci, et ne
 * réinstalle plus rien. Si le pont disparaît sans elle (retiré à la main, mise à jour
 * SAIC) ou passe en mode neutre (BridgeService.NEUTRAL_KEY), elle ne le remet pas et l'interrupteur passe sur éteint.
 * Trois échecs d'installation d'un même pont : elle n'essaie plus avant le suivant.
 */
final class BridgeInstall {
    private BridgeInstall() {}

    private static final String TAG = "RadioDash";
    static final String SERVICE = "com.saicmotor.service.radio";
    static final String SCREEN = "com.saicmotor.hmi.radio";
    static final String ASSETS = "bridge/";
    static final String SWI68_APK = "radiodash-bridge-swi68.apk", SWI133_APK = "radiodash-bridge-swi133.apk";
    static final String SHORTCUT_APK = "radiodash-shortcut.apk";
    static final String BRIDGE_PREFIX = "radiodash-bridge-", SHORTCUT_PREFIX = "radiodash-shortcut-";
    /** Numéro du pont embarqué (bridge/VERSION), posé dans le manifeste par la construction. */
    static final String META = "radiodash.bridge";
    /** PackageManager.MATCH_FACTORY_ONLY (API système d'Android 9) : l'APK du système sous une mise à jour. */
    private static final int MATCH_FACTORY_ONLY = 0x00200000;
    private static final String STATUS_ACTION = "app.mg4dash.radiodash.BRIDGE_STATUS";
    private static final long RESULT_TIMEOUT_S = 120;
    static final int MAX_FAILURES = 3;

    // Réglages de Radio Dash (Stations.prefs), écrits seulement quand ils changent
    static final String ON = "rd_bridge_on";
    /**
     * Allumé par défaut sur SWI68 et SWI133 depuis la 1.6.5 bêta 20 (éteint pendant les essais, bêtas 16 à 19) ; sur
     * SWI165, éteint par défaut ({@link #defaultOn(String)}).
     */
    static final boolean DEFAULT_ON = true;
    static final String INSTALLED = "rd_bridge_installed";
    static final String CAR = "rd_bridge_car";
    static final String STATE = "rd_bridge_state";
    static final String NOTE = "rd_bridge_note";
    static final String FAILURES = "rd_bridge_failures";
    static final String REBOOT = "rd_bridge_reboot";
    static final String REBOOT_SHOWN = "rd_bridge_reboot_shown";
    /** Pont vu installé mais désactivé : un soft reset sera à faire quand il est rallumé. */
    static final String BLOCKED = "rd_bridge_blocked";

    /** Voiture : pas de radio en deux applis, SWI68, SWI133, inconnue, ou table illisible pour l'instant (rien ne bouge). */
    static final int CAR_NONE = 0, CAR_SWI68 = 1, CAR_SWI133 = 2, CAR_UNKNOWN = 3, CAR_UNREADABLE = 4;
    static final int DO_NOTHING = 0, DO_INSTALL = 1, DO_REMOVE = 2, DO_WAIT = 3, DO_FORGET = 4, DO_BLOCKED = 5;
    /** Situation montrée par la page de réglages. */
    static final int ST_NONE = 0, ST_ACTIVE = 1, ST_WAITING = 2, ST_OFF = 3, ST_UNKNOWN = 4, ST_FAILED = 5, ST_BLOCKED = 6;

    /** Textes (Texts) : interrupteur, explication, redémarrage, plus tard, inconnue, en attente, échec, coupée. */
    static final int T_SWITCH = 30, T_DETAIL = 31, T_RESTART_TITLE = 32, T_RESTART = 33, T_LATER = 34, T_UNKNOWN = 35,
            T_WAITING = 36, T_FAILED = 37, T_BLOCKED = 58;

    private static Handler worker;
    private static volatile Context app;
    private static volatile MediaSession.Token token;
    /** Installation en attente de la lecture de Radio Dash. */
    private static volatile boolean waiting;
    private static MediaController watched;
    private static final SecureRandom RANDOM = new SecureRandom();

    // ── Décisions, sans Android ──────────────────────────────────────────────

    /** SWI68 : 52 fonctions sans uid partagé ; SWI133 : 58 fonctions en uid system ; sinon inconnue. */
    static int carOf(boolean screen, int functions, String diff, String sharedUserId) {
        if (screen && functions < 0) return CAR_UNREADABLE;
        if (!screen || diff != null) return CAR_UNKNOWN;
        if (functions == BridgeTable.SWI68_FUNCTIONS && sharedUserId == null) return CAR_SWI68;
        if (functions == BridgeTable.SWI133_FUNCTIONS && "android.uid.system".equals(sharedUserId)) return CAR_SWI133;
        return CAR_UNKNOWN;
    }

    /**
     * Ce qu'il faut faire.
     * @param bridge numéro du pont installé, -1 si c'est l'origine
     * @param shortcut numéro du raccourci installé, -1 si c'est l'origine
     * @param embedded numéro du pont embarqué dans cette Radio Dash
     * @param installed numéro noté à la dernière installation par Radio Dash, 0 s'il n'y en a pas
     * @param safe la radio d'origine ne peut pas jouer (déjà remplacée, ou Radio Dash joue)
     * @param off le service radio ou l'écran radio est désactivé (ancien réglage « Couper » de MG4Dash, qui recouperait
     *            le pont après son installation)
     */
    static int decide(int car, boolean on, boolean neutral, int bridge, int shortcut, int embedded, int installed,
            boolean safe, int failures, boolean off) {
        boolean ours = bridge >= 0 || shortcut >= 0;
        boolean supported = car == CAR_SWI68 || car == CAR_SWI133;
        // Table pas lue cette fois (erreur passagère) : ni installation ni retrait d'un pont qui marche
        if (car == CAR_UNREADABLE) return DO_NOTHING;
        if (!supported || !on || neutral) return ours ? DO_REMOVE : DO_NOTHING;
        if (embedded <= 0) return DO_NOTHING;
        // Retiré sans Radio Dash (à la main, mise à jour SAIC) : ne pas le remettre
        if (installed > 0 && (bridge < 0 || shortcut < 0)) return DO_FORGET;
        // Coupé : rien à installer ni à remplacer tant qu'il n'est pas rallumé
        if (off) return DO_BLOCKED;
        if (bridge == embedded && shortcut == embedded) return DO_NOTHING;
        if (failures >= MAX_FAILURES) return DO_NOTHING;
        return safe || bridge >= 0 ? DO_INSTALL : DO_WAIT;
    }

    /** Numéro d'un nom de version « radiodash-bridge-N » (ou du raccourci), -1 pour tout autre. */
    static int number(String versionName, String prefix) {
        if (versionName == null || !versionName.startsWith(prefix)) return -1;
        try {
            int n = Integer.parseInt(versionName.substring(prefix.length()).trim());
            return n > 0 ? n : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    // ── Appels de Radio Dash ─────────────────────────────────────────────────

    /** RadioMBService.onCreate (Bands.session) : vérification, et lecture suivie tant qu'une installation attend. */
    static void attach(Context service, MediaSession session) {
        token = session.getSessionToken();
        check(service, "session média", null);
    }

    /** Allumage (BridgeReceiver) : le redémarrage proposé est fait, quel qu'en soit le moyen. */
    static void booted(Context c) {
        SharedPreferences p = Stations.prefs(c);
        if (p.getBoolean(REBOOT, false) || p.getBoolean(REBOOT_SHOWN, false)) {
            p.edit().putBoolean(REBOOT, false).putBoolean(REBOOT_SHOWN, false).apply();
        }
    }

    /** Vérifie et fait ce qu'il faut, sur un fil à part ; {@code done} est appelé à la fin (fil à part). */
    static void check(Context c, final String why, final Runnable done) {
        try {
            final Context a = c.getApplicationContext();
            app = a;
            worker().post(new Runnable() {
                @Override public void run() {
                    try {
                        apply(a, why);
                    } catch (Throwable t) {
                        Log.w(TAG, "pont radio : vérification (" + why + ") : " + t);
                    } finally {
                        if (done != null) done.run();
                    }
                }
            });
        } catch (Throwable t) {
            Log.w(TAG, "pont radio : " + t);
            if (done != null) done.run();
        }
    }

    /** Le pont de Radio Dash remplace le service radio d'origine (n'importe quel numéro). */
    static boolean bridged(Context c) {
        return number(versionName(c.getPackageManager(), SERVICE), BRIDGE_PREFIX) > 0;
    }

    static boolean isOn(Context c) { return Stations.prefs(c).getBoolean(ON, defaultOn()); }

    /**
     * Interrupteur par défaut (jamais touché) selon le firmware : éteint sur SWI165, dont le service radio a la même
     * table que celui de SWI68 mais où le pont n'a pas encore été essayé avec succès (MG4Radio #33) ; {@link #DEFAULT_ON}
     * partout ailleurs, firmware illisible compris (la table du service décide alors seule, comme avant).
     */
    static boolean defaultOn(String firmware) {
        if (firmware != null && firmware.trim().toUpperCase(Locale.ROOT).startsWith("SWI165")) return false;
        return DEFAULT_ON;
    }

    static boolean defaultOn() { return defaultOn(firmware()); }

    private static volatile String firmware;

    /**
     * Firmware de la voiture (« SWI165-29176-1100R11 »), lu comme MG4Dash : ro.build.mt2712.version, sinon
     * ro.build.version.incremental ; "" si illisible.
     */
    static String firmware() {
        String f = firmware;
        if (f == null) {
            f = property("ro.build.mt2712.version");
            if (f.isEmpty()) f = property("ro.build.version.incremental");
            firmware = f;
        }
        return f;
    }

    private static String property(String key) {
        try {
            Object v = Class.forName("android.os.SystemProperties").getMethod("get", String.class, String.class)
                    .invoke(null, key, "");
            String s = v == null ? "" : v.toString().trim();
            return "0".equals(s) ? "" : s;
        } catch (Throwable t) {   // hors voiture (tests sans Android), la méthode native manque
            return "";
        }
    }

    /**
     * Interrupteur de la page de réglages : allumé, installe dès que possible ; éteint, retire tout. {@code done} est
     * appelé sur le fil principal à la fin.
     */
    static void setOn(Context c, boolean on, final Runnable done) {
        SharedPreferences p = Stations.prefs(c);
        SharedPreferences.Editor e = p.edit().putBoolean(ON, on);
        if (on) e.remove(FAILURES);
        e.apply();
        check(c, on ? "interrupteur allumé" : "interrupteur éteint", done == null ? null : new Runnable() {
            @Override public void run() { new Handler(Looper.getMainLooper()).post(done); }
        });
    }

    /** Situation pour la page de réglages, lue dans les réglages (rien de lent sur le fil principal). */
    static int state(Context c) { return Stations.prefs(c).getInt(STATE, ST_NONE); }

    static String note(Context c) { return Stations.prefs(c).getString(NOTE, ""); }

    static boolean rebootPending(Context c) { return Stations.prefs(c).getBoolean(REBOOT, false); }

    /** Écran de Radio Dash revenu devant : propose une fois le redémarrage en attente. */
    static void offerReboot(final Activity a) {
        try {
            SharedPreferences p = Stations.prefs(a);
            if (!p.getBoolean(REBOOT, false) || p.getBoolean(REBOOT_SHOWN, false)) return;
            p.edit().putBoolean(REBOOT_SHOWN, true).apply();
            // Radio Dash ne redémarre plus l'écran elle-même : sur certaines voitures il restait noir (#30)
            RdsPage.tell(a, tr(T_RESTART_TITLE), tr(T_RESTART));
        } catch (Throwable t) {
            Log.w(TAG, "pont radio : redémarrage proposé : " + t);
        }
    }

    // ── Vérification (fil à part) ────────────────────────────────────────────

    private static synchronized Handler worker() {
        if (worker == null) {
            HandlerThread t = new HandlerThread("RadioDash-bridge");
            t.start();
            worker = new Handler(t.getLooper());
        }
        return worker;
    }

    private static void apply(Context c, String why) {
        PackageManager pm = c.getPackageManager();
        SharedPreferences p = Stations.prefs(c);
        int car = car(c, p, pm);
        if (car == CAR_NONE) {
            setState(p, ST_NONE, "");
            return;
        }
        if (car == CAR_UNREADABLE) return;   // table pas lue cette fois : rien ne change, nouvel essai au prochain appel
        String neutralRaw = p.getString(BridgeService.NEUTRAL_KEY, "");
        boolean neutral = neutralRaw != null && !neutralRaw.isEmpty();
        int bridge = number(versionName(pm, SERVICE), BRIDGE_PREFIX);
        int shortcut = number(versionName(pm, SCREEN), SHORTCUT_PREFIX);
        int embedded = embedded(c, pm);
        int installed = p.getInt(INSTALLED, 0);
        int failures = failures(p, embedded);
        boolean on = p.getBoolean(ON, defaultOn());
        boolean off = disabled(pm, SERVICE) || disabled(pm, SCREEN);
        boolean safe = bridge >= 0 || playing(c);
        int d = decide(car, on, neutral, bridge, shortcut, embedded, installed, safe, failures, off);
        Log.i(TAG, "pont radio (" + why + ") : voiture " + car + ", pont " + bridge + ", raccourci " + shortcut + ", embarqué "
                + embedded + ", installé par Radio Dash " + installed + (on ? "" : ", éteint") + (neutral ? ", mode neutre " + neutralRaw : "")
                + (off ? ", radio d'origine désactivée" : "") + (safe ? "" : ", la radio d'origine peut jouer") + " → " + d);
        waiting = d == DO_WAIT;
        watchPlayback(c);
        // Pont désactivé puis rallumé (ancienne coupure de MG4Dash) : l'accueil, la barre système et le combiné ne le
        // retrouvent qu'après un soft reset
        if (!off && p.getBoolean(BLOCKED, false)) {
            SharedPreferences.Editor e = p.edit().remove(BLOCKED);
            if (bridge >= 0) e.putBoolean(REBOOT, true).putBoolean(REBOOT_SHOWN, false);
            e.apply();
            if (bridge >= 0) Log.i(TAG, "pont radio rallumé : redémarrage de l'écran à proposer");
        }
        switch (d) {
            case DO_INSTALL: {
                String bridgeApk = car == CAR_SWI133 ? SWI133_APK : SWI68_APK;
                String err = null;
                boolean changed = false;
                if (bridge != embedded) {
                    err = install(c, bridgeApk, SERVICE);
                    changed = err == null;
                }
                if (err == null && shortcut != embedded) err = install(c, SHORTCUT_APK, SCREEN);
                SharedPreferences.Editor e = p.edit();
                // Pont changé : l'accueil, la barre système et le combiné ne le retrouvent qu'après un redémarrage
                if (changed) e.putBoolean(REBOOT, true).putBoolean(REBOOT_SHOWN, false);
                if (err == null) e.putInt(INSTALLED, embedded).remove(FAILURES);
                else e.putString(FAILURES, embedded + "|" + (failures + 1));
                e.apply();
                setState(p, err == null ? ST_ACTIVE : ST_FAILED, err == null ? "" : err);
                if (err == null) Log.i(TAG, "pont radio " + embedded + " en place" + (changed ? " : redémarrage de l'écran à proposer" : ""));
                return;
            }
            case DO_FORGET:
            case DO_REMOVE: {
                boolean removed = false;
                if (bridge >= 0) removed |= uninstall(c, SERVICE) == null;
                if (shortcut >= 0) removed |= uninstall(c, SCREEN) == null;
                SharedPreferences.Editor e = p.edit().putInt(INSTALLED, 0);
                if (d == DO_FORGET || neutral) e.putBoolean(ON, false);
                if (neutral) e.remove(BridgeService.NEUTRAL_KEY);
                if (removed) e.putBoolean(REBOOT, true).putBoolean(REBOOT_SHOWN, false);
                e.apply();
                setState(p, stateWhenIdle(car, p.getBoolean(ON, defaultOn()), true), car == CAR_UNKNOWN ? factoryVersion(pm) : "");
                return;
            }
            case DO_WAIT:
                setState(p, ST_WAITING, "");
                return;
            case DO_BLOCKED:
                if (bridge >= 0 && !p.getBoolean(BLOCKED, false)) p.edit().putBoolean(BLOCKED, true).apply();
                setState(p, ST_BLOCKED, "");
                return;
            default:
                setState(p, failures >= MAX_FAILURES ? ST_FAILED : stateWhenIdle(car, on, bridge < 0),
                        failures >= MAX_FAILURES ? p.getString(NOTE, "") : car == CAR_UNKNOWN ? factoryVersion(pm) : "");
        }
    }

    private static int stateWhenIdle(int car, boolean on, boolean stockThere) {
        if (car == CAR_UNKNOWN) return ST_UNKNOWN;
        if (car == CAR_UNREADABLE) return ST_NONE;
        if (!on || stockThere) return ST_OFF;
        return ST_ACTIVE;
    }

    private static void setState(SharedPreferences p, int state, String note) {
        String n = note == null ? "" : note;
        if (p.getInt(STATE, ST_NONE) == state && n.equals(p.getString(NOTE, ""))) return;
        p.edit().putInt(STATE, state).putString(NOTE, n).apply();
    }

    private static int failures(SharedPreferences p, int embedded) {
        String f = p.getString(FAILURES, "");
        int bar = f == null ? -1 : f.indexOf('|');
        if (bar <= 0) return 0;
        try {
            return Integer.parseInt(f.substring(0, bar)) == embedded ? Integer.parseInt(f.substring(bar + 1)) : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Voiture reconnue ; la table d'usine n'est relue que si l'APK du système change (gardée dans les réglages). */
    private static int car(Context c, SharedPreferences p, PackageManager pm) {
        PackageInfo f = factory(pm, SERVICE);
        if (f == null || f.applicationInfo == null || f.applicationInfo.sourceDir == null) return CAR_NONE;
        String apk = f.applicationInfo.sourceDir;
        boolean screen = factory(pm, SCREEN) != null;
        File file = new File(apk);
        String key = apk + "|" + f.versionName + "|" + file.length() + "|" + file.lastModified() + "|" + screen;
        String cached = p.getString(CAR, "");
        int eq = cached == null ? -1 : cached.lastIndexOf('=');
        if (eq > 0 && cached.substring(0, eq).equals(key)) {
            try { return Integer.parseInt(cached.substring(eq + 1)); } catch (NumberFormatException ignored) { }
        }
        BridgeTable.Factory t = screen ? BridgeTable.read(apk) : null;
        int car = carOf(screen, t == null ? 0 : t.functions, t == null ? null : t.diff, f.sharedUserId);
        Log.i(TAG, "pont radio : service d'usine " + f.versionName + " (" + apk + "), écran d'origine " + screen
                + (t == null ? "" : ", " + t) + ", uid partagé " + f.sharedUserId + " → voiture " + car);
        if (car != CAR_UNREADABLE) p.edit().putString(CAR, key + "=" + car).apply();
        return car;
    }

    private static PackageInfo factory(PackageManager pm, String pkg) {
        try {
            return pm.getPackageInfo(pkg, MATCH_FACTORY_ONLY);
        } catch (Throwable t) {
            return null;
        }
    }

    private static String factoryVersion(PackageManager pm) {
        PackageInfo f = factory(pm, SERVICE);
        return f == null || f.versionName == null ? "?" : f.versionName;
    }

    private static String versionName(PackageManager pm, String pkg) {
        try {
            return pm.getPackageInfo(pkg, 0).versionName;
        } catch (Throwable t) {
            return null;
        }
    }

    private static int embedded(Context c, PackageManager pm) {
        try {
            ApplicationInfo ai = pm.getApplicationInfo(c.getPackageName(), PackageManager.GET_META_DATA);
            Object v = ai.metaData == null ? null : ai.metaData.get(META);
            if (v instanceof Number) return ((Number) v).intValue();
            return v == null ? 0 : Integer.parseInt(String.valueOf(v).trim());
        } catch (Throwable t) {
            return 0;
        }
    }

    /** Paquet désactivé (ancien réglage « Couper la radio d'origine » de MG4Dash). */
    private static boolean disabled(PackageManager pm, String pkg) {
        try {
            int s = pm.getApplicationEnabledSetting(pkg);
            return s == PackageManager.COMPONENT_ENABLED_STATE_DISABLED || s == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
                    || s == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Radio Dash joue (sa session média) : elle a le focus audio, la radio d'origine ne joue pas. */
    private static boolean playing(Context c) {
        MediaSession.Token t = token;
        if (t == null) return false;
        try {
            PlaybackState s = new MediaController(c, t).getPlaybackState();
            return s != null && s.getState() == PlaybackState.STATE_PLAYING;
        } catch (Throwable e) {
            return false;
        }
    }

    /** Tant qu'une installation attend, la mise en lecture de Radio Dash relance la vérification. */
    private static void watchPlayback(final Context c) {
        final MediaSession.Token t = token;
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override public void run() {
                try {
                    if (!waiting || t == null) {
                        if (watched != null) watched.unregisterCallback(playback);
                        watched = null;
                        return;
                    }
                    if (watched != null) return;
                    watched = new MediaController(c, t);
                    watched.registerCallback(playback);
                } catch (Throwable e) {
                    Log.w(TAG, "pont radio : suivi de la lecture : " + e);
                }
            }
        });
    }

    private static final MediaController.Callback playback = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState state) {
            Context c = app;
            if (waiting && c != null && state != null && state.getState() == PlaybackState.STATE_PLAYING) {
                waiting = false;
                check(c, "lecture", null);
            }
        }
    };

    // ── Installation et retrait sans écran (uid system) ──────────────────────

    /** Installe un APK embarqué par-dessus l'appli d'origine ; nul si c'est fait, sinon ce qui a échoué. */
    private static String install(Context c, String asset, String pkg) {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.Session s = null;
        try {
            PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            sp.setAppPackageName(pkg);
            int id = pi.createSession(sp);
            s = pi.openSession(id);
            try (InputStream in = c.getAssets().open(ASSETS + asset); OutputStream out = s.openWrite(asset, 0, -1)) {
                byte[] buf = new byte[16384];
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
                s.fsync(out);
            }
            final Result r = new Result(c);
            s.commit(r.sender());
            String err = r.await();
            Log.i(TAG, "pont radio : installation de " + asset + " → " + (err == null ? "faite" : err));
            return err;
        } catch (Throwable t) {
            if (s != null) {
                try { s.abandon(); } catch (Throwable ignored) { }
            }
            Log.w(TAG, "pont radio : installation de " + asset + " : " + t);
            return String.valueOf(t);
        } finally {
            if (s != null) {
                try { s.close(); } catch (Throwable ignored) { }
            }
        }
    }

    /** Retire la mise à jour (le pont ou le raccourci) : l'appli d'origine revient avec ses données. */
    private static String uninstall(Context c, String pkg) {
        try {
            final Result r = new Result(c);
            c.getPackageManager().getPackageInstaller().uninstall(pkg, r.sender());
            String err = r.await();
            Log.i(TAG, "pont radio : retrait de " + pkg + " → " + (err == null ? "fait" : err));
            return err;
        } catch (Throwable t) {
            Log.w(TAG, "pont radio : retrait de " + pkg + " : " + t);
            return String.valueOf(t);
        }
    }

    /**
     * Réponse du système à une installation ou un retrait : diffusion privée, que seul un émetteur ayant le droit
     * d'installer peut envoyer, avec un jeton tiré au hasard. Attendue sur le fil de la vérification.
     */
    private static final class Result extends BroadcastReceiver {
        private final Context c;
        private final String token = Long.toHexString(RANDOM.nextLong());
        private final CountDownLatch done = new CountDownLatch(1);
        private volatile int status = PackageInstaller.STATUS_FAILURE;
        private volatile String message;

        Result(Context c) {
            this.c = c;
            c.registerReceiver(this, new IntentFilter(STATUS_ACTION), "android.permission.INSTALL_PACKAGES",
                    new Handler(Looper.getMainLooper()));
        }

        IntentSender sender() {
            Intent i = new Intent(STATUS_ACTION).setPackage(c.getPackageName()).putExtra("token", token);
            return PendingIntent.getBroadcast(c, token.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT).getIntentSender();
        }

        @Override public void onReceive(Context ctx, Intent i) {
            if (!token.equals(i.getStringExtra("token"))) return;
            int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            // Une confirmation demandée à l'utilisateur n'est jamais ouverte : sans écran, ou rien
            if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                status = st;
                message = "confirmation demandée";
            } else {
                status = st;
                message = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            }
            done.countDown();
        }

        /** Nul si c'est fait, sinon la raison. */
        String await() throws InterruptedException {
            try {
                if (!done.await(RESULT_TIMEOUT_S, TimeUnit.SECONDS)) return "pas de réponse du système";
                return status == PackageInstaller.STATUS_SUCCESS ? null : "statut " + status + (message == null ? "" : " : " + message);
            } finally {
                try { c.unregisterReceiver(this); } catch (Throwable ignored) { }
            }
        }
    }

    private static String tr(int i) { return Texts.tr(Locale.getDefault(), i); }
}
