package app.mg4dash.radiodash;

import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.database.ContentObserver;
import android.media.AudioManager;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Radio d'origine des anciens firmwares (SWI68…, lanceur com.saicmotor.hmi.launcher, même test que Focus). La radio y
 * est en deux applis, qui restent installées à côté de MG4Radio : l'écran com.saicmotor.hmi.radio et le service tuner
 * com.saicmotor.service.radio. Le widget et la carte radio de l'écran d'accueil d'origine, la touche source et la voix
 * ouvrent ou lancent cette radio-là par son nom de composant : MG4Radio n'est jamais appelée. Les deux radios ouvrent le
 * même tuner ; c'est le focus audio qui décide laquelle joue (celle qui le perd se coupe).
 *
 * Ici, quand la radio d'origine prend la main (signe sûr : son écran est au premier plan, ou le gestionnaire de sources
 * de la voiture annonce com.saicmotor.service.radio), MG4Radio reprend la lecture, ce qui coupe la radio d'origine, et
 * ouvre son propre écran si celui d'origine est devant. Une seule reprise par fenêtre de 10 s : revenir tout de suite à
 * la radio d'origine la laisse jouer, et jamais de ping-pong. Rien n'est désactivé. Clé Settings.Global
 * « radiodash_stock_takeover » = 1 : allumé ; éteint par défaut, tant que ce n'est pas essayé sur une voiture SWI68
 * (l'interrupteur est dans MG4Dash). Éteint, rien n'est planifié. Sur SWI69, rien de tout cela ne tourne.
 *
 * Déclencheurs, sans attente active : la perte définitive du focus audio (Focus.skip), et l'annonce de changement de
 * source du firmware, quand elle existe sous forme d'interface. Le contrôle se fait 0,5 s plus tard sur un fil à part.
 */
public final class StockRadio {
    private static final String TAG = "RadioDash";
    static final String KEY = "radiodash_stock_takeover";
    static final String STOCK_UI = "com.saicmotor.hmi.radio";
    static final String STOCK_SERVICE = "com.saicmotor.service.radio";
    private static final String OWN_UI = "com.saicmotor.radio.view.RadioMainActivity";
    static final long WINDOW_MS = 10_000;
    private static final long CHECK_DELAY_MS = 500;

    static final int NONE = 0, PLAY = 1, OPEN_AND_PLAY = 2;

    private static volatile Context app;
    private static volatile MediaSession.Token token;
    /** Annonce de la source d'origine reçue depuis le dernier contrôle (lue et remise à zéro d'un seul geste). */
    private static final AtomicBoolean ANNOUNCED = new AtomicBoolean();
    private static Handler handler;
    private static long lastTakeover;
    private static final Runnable CHECK = new Runnable() { @Override public void run() { check(); } };
    /** Garde une référence forte : le firmware peut ne garder qu'une référence faible de l'écouteur. */
    private static Object sourceListener;
    /** Écouteur des sources déjà inscrit : une seule fois par processus, même si le service est recréé. */
    private static boolean listening;
    /** Suivi de la clé déjà posé : une seule fois par processus. */
    private static boolean observing;

    private StockRadio() {}

    /**
     * RadioMBService.onCreate (via Bands.session) : retient la session, suit la clé et, reprise allumée, écoute les
     * changements de source du firmware.
     */
    static void attach(Context service, MediaSession session) {
        try {
            if (!Focus.legacy(service)) return;
            // Pont radio installé : la radio d'origine n'est plus là, rien à reprendre
            if (BridgeInstall.bridged(service)) { Log.i(TAG, "radio d'origine remplacée par le pont : pas de reprise"); return; }
            app = service.getApplicationContext();
            token = session.getSessionToken();
            boolean on = enabled(setting(app));
            // Éteint (par défaut) : rien n'est inscrit auprès du gestionnaire de sources du firmware (PR 28). La clé
            // allumée plus tard (interrupteur, fin du mode maintenance) l'inscrit tout de suite (observe), sinon schedule().
            if (on) listenSources(service);
            observe(app);
            Log.i(TAG, "radio d'origine : reprise " + (on ? "allumée" : "éteinte"));
        } catch (Throwable t) {
            Log.w(TAG, "radio d'origine : " + t);
        }
    }

    /**
     * Focus.skip, perte définitive du focus sur un ancien firmware : le contrôle dira qui l'a pris. Seulement une fois
     * la session connue (attach) : sans elle, MG4Radio ne pourrait pas reprendre le son.
     */
    static void lost() {
        try {
            if (app == null || token == null) return;
            schedule(false);
        } catch (Throwable t) {
            Log.w(TAG, "radio d'origine : " + t);
        }
    }

    /**
     * Décision, sans Android. {@code stockTook} : signe sûr que la radio d'origine a pris la main ; {@code stockOnTop} :
     * son écran est devant (le signe le plus sûr, et la seule raison d'ouvrir l'écran de MG4Radio).
     */
    static int decide(boolean enabled, boolean stockTook, boolean stockOnTop, boolean playing, long now, long last) {
        if (!enabled || playing) return NONE;
        if (!stockTook && !stockOnTop) return NONE;
        if (last > 0 && now - last < WINDOW_MS) return NONE;
        return stockOnTop ? OPEN_AND_PLAY : PLAY;
    }

    /** Valeur de la clé : seul "1" allume (éteint par défaut, clé absente comprise). */
    static boolean enabled(String value) { return value != null && "1".equals(value.trim()); }

    private static String setting(Context c) {
        try { return Settings.Global.getString(c.getContentResolver(), KEY); } catch (Throwable t) { return null; }
    }

    private static synchronized void schedule(boolean stockAnnounced) {
        Context c = app;
        // Éteint (par défaut) : aucun fil créé, rien de planifié
        if (c == null || !enabled(setting(c))) return;
        // Une annonce prouve que l'écouteur est déjà inscrit : pas de ré-entrée depuis son propre rappel
        if (!stockAnnounced) listenSources(c);
        if (handler == null) {
            HandlerThread t = new HandlerThread("RadioDash-stock");
            t.start();
            handler = new Handler(t.getLooper());
        }
        if (stockAnnounced) ANNOUNCED.set(true);
        handler.removeCallbacks(CHECK);
        handler.postDelayed(CHECK, CHECK_DELAY_MS);
    }

    private static void check() {
        try {
            Context c = app;
            if (c == null) return;
            boolean took = ANNOUNCED.getAndSet(false);
            boolean onTop = STOCK_UI.equals(topPackage(c));
            MediaController mc = token == null ? null : new MediaController(c, token);
            PlaybackState ps = mc == null ? null : mc.getPlaybackState();
            boolean playing = ps != null && ps.getState() == PlaybackState.STATE_PLAYING;
            long now = SystemClock.elapsedRealtime();
            int d = decide(enabled(setting(c)), took, onTop, playing, now, lastTakeover);
            Log.i(TAG, "radio d'origine : annoncée " + took + ", écran devant " + onTop + ", MG4Radio joue " + playing + " → "
                    + (d == NONE ? "rien" : d == PLAY ? "reprise du son" : "reprise du son et de l'écran"));
            if (d == NONE) return;
            lastTakeover = now;
            if (d == OPEN_AND_PLAY) {
                // TASK_ON_HOME : le retour depuis MG4Radio mène à l'accueil, pas à l'écran d'origine (qui rejouerait)
                Intent i = new Intent().setComponent(new ComponentName(c.getPackageName(), OWN_UI))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_TASK_ON_HOME);
                c.startActivity(i);
            }
            if (mc != null) mc.getTransportControls().play();
        } catch (Throwable t) {
            Log.w(TAG, "radio d'origine : " + t);
        }
    }

    @SuppressWarnings("deprecation")
    private static String topPackage(Context c) {
        try {
            ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            List<ActivityManager.RunningTaskInfo> tasks = am == null ? null : am.getRunningTasks(1);
            if (tasks == null || tasks.isEmpty() || tasks.get(0).topActivity == null) return null;
            return tasks.get(0).topActivity.getPackageName();
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Clé allumée pendant que la radio tourne : l'écouteur est inscrit tout de suite, et non à la première perte du son
     * (un essai fait juste après avoir allumé l'interrupteur aurait semblé ne pas marcher). Ne touche pas au firmware.
     */
    private static synchronized void observe(final Context c) {
        if (observing) return;
        observing = true;
        try {
            c.getContentResolver().registerContentObserver(Settings.Global.getUriFor(KEY), false,
                    new ContentObserver(new Handler(Looper.getMainLooper())) {
                        @Override public void onChange(boolean selfChange) {
                            if (enabled(setting(c))) listenSources(c);
                        }
                    });
        } catch (Throwable t) {
            Log.w(TAG, "radio d'origine, suivi de la clé : " + t);
        }
    }

    /**
     * Annonce de changement de source du firmware SAIC (AudioManager.registerAudioSourceChange, absente du SDK) : appelée
     * avec le paquet qui vient de prendre la source. Elle prévient même quand MG4Radio était en pause (pas de focus à
     * perdre). Branchée seulement si son écouteur est une interface ; sinon, seule la perte de focus déclenche.
     */
    private static synchronized void listenSources(Context c) {
        if (listening) return;
        try {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            Method register = null;
            for (Method m : AudioManager.class.getMethods()) {
                if ("registerAudioSourceChange".equals(m.getName()) && m.getParameterTypes().length == 2) { register = m; break; }
            }
            if (am == null) return;
            if (register == null || !register.getParameterTypes()[0].isInterface()) {
                listening = true; // absente de ce firmware : inutile de la rechercher à chaque création du service
                Log.i(TAG, "radio d'origine : pas d'annonce de source, seule la perte du focus déclenche");
                return;
            }
            Class<?> type = register.getParameterTypes()[0];
            sourceListener = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, new InvocationHandler() {
                @Override public Object invoke(Object proxy, Method m, Object[] args) {
                    String name = m.getName();
                    if ("equals".equals(name)) return args != null && args.length == 1 && proxy == args[0];
                    if ("hashCode".equals(name)) return System.identityHashCode(proxy);
                    if ("toString".equals(name)) return "RadioDash.StockRadio";
                    try {
                        if (args != null) for (Object a : args) {
                            if (STOCK_SERVICE.equals(a) || STOCK_UI.equals(a)) { schedule(true); break; }
                        }
                    } catch (Throwable ignored) {}
                    // Jamais null pour un type primitif : l'appelant (fil du firmware) planterait
                    Class<?> r = m.getReturnType();
                    if (r == boolean.class) return Boolean.FALSE;
                    if (r == int.class) return 0;
                    if (r == long.class) return 0L;
                    return null;
                }
            });
            // Un vrai Handler, comme la radio d'origine (SWI68 R46 et R73, SWI133 R36) : un Handler null n'y est jamais passé
            register.invoke(am, sourceListener, new Handler(Looper.getMainLooper()));
            listening = true;
            Log.i(TAG, "radio d'origine : annonce de source écoutée");
        } catch (Throwable t) {
            Log.w(TAG, "radio d'origine, annonce de source : " + t);
        }
    }
}
