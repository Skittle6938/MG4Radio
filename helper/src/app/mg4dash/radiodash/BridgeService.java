package app.mg4dash.radiodash;

import android.app.Service;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.browse.MediaBrowser;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import android.os.Binder;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.Process;
import android.os.RemoteException;
import android.util.Log;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Service réservé au pont radio (bridge/service : appli au nom du service radio d'origine des SWI68 et SWI133). Il lui
 * donne la station en cours, les listes et l'image affichée, et reçoit ses commandes (accueil, barre système, combiné,
 * volant). Contrat : {@link BridgeProtocol}. Seuls les appelants signés de la même clé que Radio Dash passent.
 *
 * Sources, dans le processus de la radio :
 *  - sa session média (RadioMBService), comme MG4Dash : image publiée, lecture ou pause, et les commandes lecture,
 *    pause, suivant, précédent, recherche et changement de bande (mêmes chemins que le volant et la carte de MG4Dash) ;
 *  - son service (IRadioManager, RadioService) : accord d'une station, fin d'annonce, focus ;
 *  - sa base (RadioStorage) : bande et fréquence en cours, service DAB+, listes et favoris ({@link BridgeModel}).
 * Rien ici ne lance la lecture : se relier à la session ou au service radio ne joue rien.
 *
 * Les appels du pont arrivent sur des fils Binder et passent sur le fil principal (comme le lecteur et la session),
 * avec un délai maximal : au-delà, le pont reçoit une erreur et garde ce qu'il avait. Les événements vers le pont
 * partent en sens unique : Radio Dash n'attend jamais le pont.
 */
public final class BridgeService extends Service {
    private static final String TAG = "RadioDash";
    private static final long CALL_TIMEOUT_MS = 2_000;
    private static final long REFRESH_DELAY_MS = 150;
    private static final long LIST_CHECK_MS = 30_000;
    private static final long RETRY_MS = 5_000;
    /** Changement de bande demandé avant un accord sur une autre bande : le tuner doit s'ouvrir avant. */
    private static final long BAND_SWITCH_MS = 1_500;
    private static final int LOGO_MAX = 256;
    private static final String MB_SERVICE = "com.saicmotor.radio.service.RadioMBService";
    /** Le service radio de la radio, lié par son nom comme le fait sa session média (RadioMBService). */
    private static final String RADIO_SERVICE = "com.saicmotor.radio.service.RadioService";
    /** Le pont est passé en mode neutre (raison | heure) : l'installation automatique le retire. */
    static final String NEUTRAL_KEY = "rd_bridge_neutral";
    /** Annonce DAB+ en cours (RadioService$DabTunerCallback) : sans annonce, stopDabAnnouncement ré-accorde la station (#30). */
    private static final AtomicBoolean dabAnnouncement = new AtomicBoolean();

    /** Appelé par RadioService$DabTunerCallback.onDabAnnouncementsStatusChanged. */
    public static void onDabAnnouncement(boolean active) {
        dabAnnouncement.set(active);
    }

    static boolean consumeDabAnnouncement() {
        return dabAnnouncement.compareAndSet(true, false);
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    /** Binders des événements des ponts reliés (en général un seul). */
    private final CopyOnWriteArrayList<IBinder> events = new CopyOnWriteArrayList<>();
    private final Set<Integer> trusted = Collections.synchronizedSet(new HashSet<Integer>());

    // Fil principal seulement, à partir d'ici
    private MediaBrowser browser;
    private MediaController controller;
    private Object radioManager;
    private boolean radioBound;
    private Object storage;
    private final List<Object[]> storageListeners = new ArrayList<>();
    private String stationSig;
    private String artSig = "";
    private Bitmap art;
    private final Map<Integer, String> listSigs = new HashMap<>();
    private boolean destroyed;

    @Override public void onCreate() {
        super.onCreate();
        Log.i(TAG, "pont radio : service de Radio Dash créé");
        storage = BridgeModel.storage(this);
        watchStorage();
        bindRadio();
        connectSession();
    }

    @Override public IBinder onBind(Intent intent) { return server; }

    @Override public void onDestroy() {
        destroyed = true;
        main.removeCallbacksAndMessages(null);
        for (Object[] l : storageListeners) {
            try { storage.getClass().getMethod((String) l[0], (Class<?>) l[1]).invoke(storage, l[2]); } catch (Throwable ignored) { }
        }
        storageListeners.clear();
        if (controller != null) controller.unregisterCallback(sessionCallback);
        controller = null;
        if (browser != null) browser.disconnect();
        browser = null;
        if (radioBound) {
            try { unbindService(radioConnection); } catch (IllegalArgumentException ignored) { }
            radioBound = false;
        }
        events.clear();
        Log.i(TAG, "pont radio : service de Radio Dash arrêté");
        super.onDestroy();
    }

    // ── Appels du pont ───────────────────────────────────────────────────────

    private final Binder server = new Binder() {
        @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (code == INTERFACE_TRANSACTION) { reply.writeString(BridgeProtocol.DESCRIPTOR); return true; }
            if (code < BridgeProtocol.HELLO || code > BridgeProtocol.COMMAND) return super.onTransact(code, data, reply, flags);
            if (reply == null) return false;   // le pont attend toujours une réponse
            data.enforceInterface(BridgeProtocol.DESCRIPTOR);
            if (!trusted(Binder.getCallingUid())) throw new SecurityException("appelant non signé de la même clé que Radio Dash");
            try {
                switch (code) {
                    case BridgeProtocol.HELLO: {
                        int version = data.readInt();
                        hello(data.readStrongBinder(), version);
                        reply.writeNoException();
                        reply.writeInt(BridgeProtocol.VERSION);
                        return true;
                    }
                    case BridgeProtocol.STATE:
                    case BridgeProtocol.LAST: {
                        final boolean last = code == BridgeProtocol.LAST;
                        Bundle b = onMain(new Callable<Bundle>() {
                            @Override public Bundle call() { return last ? last() : station(); }
                        });
                        reply.writeNoException();
                        reply.writeBundle(b);
                        return true;
                    }
                    case BridgeProtocol.LIST: {
                        final int type = data.readInt();
                        List<Bundle> l = onMain(new Callable<List<Bundle>>() {
                            @Override public List<Bundle> call() { return BridgeModel.list(BridgeService.this, storage, type); }
                        });
                        reply.writeNoException();
                        reply.writeTypedList(l);
                        return true;
                    }
                    case BridgeProtocol.LOGO: {
                        Bitmap b = onMain(new Callable<Bitmap>() { @Override public Bitmap call() { return logo(); } });
                        reply.writeNoException();
                        if (b == null) {
                            reply.writeInt(0);
                        } else {
                            reply.writeInt(1);
                            b.writeToParcel(reply, 0);
                        }
                        return true;
                    }
                    default: {
                        final String name = data.readString();
                        Bundle in = data.readBundle(BridgeService.class.getClassLoader());
                        final Bundle args = in != null ? in : new Bundle();
                        Boolean ok = onMain(new Callable<Boolean>() {
                            @Override public Boolean call() { return command(name == null ? "" : name, args); }
                        });
                        Bundle r = new Bundle();
                        r.putBoolean(BridgeProtocol.OK, ok != null && ok);
                        reply.writeNoException();
                        reply.writeBundle(r);
                        return true;
                    }
                }
            } catch (Exception e) {
                // Délai dépassé ou erreur : le pont garde ce qu'il avait (jamais d'objet vide qui effacerait sa copie)
                Log.w(TAG, "pont radio : appel " + code + " : " + e);
                reply.setDataPosition(0);
                reply.setDataSize(0);
                reply.writeException(new IllegalStateException("Radio Dash : " + e));
                return true;
            }
        }
    };

    private boolean trusted(int uid) {
        if (uid == Process.myUid() || trusted.contains(uid)) return true;
        boolean ok = getPackageManager().checkSignatures(uid, Process.myUid()) == PackageManager.SIGNATURE_MATCH;
        if (ok) trusted.add(uid);
        return ok;
    }

    private <T> T onMain(Callable<T> task) throws Exception {
        if (Looper.myLooper() == Looper.getMainLooper()) return task.call();
        FutureTask<T> f = new FutureTask<>(task);
        main.post(f);
        try {
            return f.get(CALL_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        } finally {
            f.cancel(false);   // trop tard : ne pas le faire quand le fil principal se libère
        }
    }

    private void hello(final IBinder ev, int version) {
        Log.i(TAG, "pont radio relié (contrat " + version + ", Radio Dash " + BridgeProtocol.VERSION + ")");
        if (ev == null) return;
        try {
            ev.linkToDeath(new IBinder.DeathRecipient() {
                @Override public void binderDied() {
                    events.remove(ev);
                    Log.i(TAG, "pont radio parti");
                }
            }, 0);
        } catch (RemoteException e) {
            return;   // déjà mort
        }
        events.addIfAbsent(ev);
        main.post(new Runnable() { @Override public void run() { baseline(); } });
    }

    // ── Ce que voit le pont (fil principal) ─────────────────────────────────

    private Bundle station() {
        Object current = BridgeModel.band(storage) == 4 ? null : radio("getCurrentRadioStation");
        Object focus = radio("hasFocus");
        return BridgeModel.station(this, storage, current, playing(), focus instanceof Boolean && (Boolean) focus);
    }

    private Bundle last() { return BridgeModel.last(this, storage, station()); }

    private boolean playing() {
        MediaController c = controller;
        PlaybackState s = c == null ? null : c.getPlaybackState();
        if (s != null) return s.getState() == PlaybackState.STATE_PLAYING;
        Object focus = radio("hasFocus"), muted = radio("isMute");
        return Boolean.TRUE.equals(focus) && !Boolean.TRUE.equals(muted);
    }

    /** L'image que publie la session (celle de la carte de MG4Dash et du lecteur), réduite pour le pont. */
    private Bitmap logo() {
        Bitmap b = art;
        if (b == null || b.isRecycled()) return null;
        int w = b.getWidth(), h = b.getHeight();
        if (w <= LOGO_MAX && h <= LOGO_MAX) return b;
        float k = (float) LOGO_MAX / Math.max(w, h);
        return Bitmap.createScaledBitmap(b, Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)), true);
    }

    // ── Changements → événements ─────────────────────────────────────────────

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            if (destroyed) return;
            boolean logo = readArt();
            if (events.isEmpty()) return;
            try {
                Bundle s = station();
                String sig = BridgeModel.signature(s);
                if (!sig.equals(stationSig)) {
                    stationSig = sig;
                    send(BridgeProtocol.EV_STATION, s);
                    // L'image toujours après la station, même inchangée : envoyée avant, le combiné ne la montrait
                    // qu'à la diffusion suivante (MG4Radio #33 ; la radio d'origine envoie aussi la station d'abord)
                    logo = true;
                }
            } catch (Throwable t) {
                Log.w(TAG, "pont radio : station : " + t);
            }
            if (logo) send(BridgeProtocol.EV_LOGO, new Bundle());
        }
    };

    private void refreshSoon() {
        main.removeCallbacks(refresh);
        main.postDelayed(refresh, REFRESH_DELAY_MS);
    }

    /** Image de la session ; vrai seulement quand elle change vraiment (chaque métadonnée en apporte une copie). */
    private boolean readArt() {
        MediaController c = controller;
        MediaMetadata m = c == null ? null : c.getMetadata();
        Bitmap b = m == null ? null : m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        String sig = artSignature(b);
        art = b;
        if (sig.equals(artSig)) return false;
        artSig = sig;
        return true;
    }

    /** Taille et 16 points de l'image : assez pour voir qu'une autre image arrive, sans comparer tous les pixels. */
    static String artSignature(Bitmap b) {
        if (b == null || b.isRecycled()) return "-";
        int w = b.getWidth(), h = b.getHeight();
        StringBuilder s = new StringBuilder().append(w).append('x').append(h);
        for (int i = 1; i <= 4; i++) {
            for (int j = 1; j <= 4; j++) s.append(',').append(Integer.toHexString(b.getPixel(w * i / 5, h * j / 5)));
        }
        return s.toString();
    }

    private final Runnable listCheck = new Runnable() {
        @Override public void run() {
            if (destroyed || events.isEmpty()) return;
            checkLists();
            main.postDelayed(this, LIST_CHECK_MS);
        }
    };

    private void checkLists() {
        for (int type : new int[] {BridgeProtocol.TYPE_FM, BridgeProtocol.TYPE_DAB, BridgeProtocol.TYPE_AM, BridgeProtocol.TYPE_COLLECTION}) {
            try {
                String sig = BridgeModel.signature(BridgeModel.list(this, storage, type));
                String before = listSigs.put(type, sig);
                if (before != null && !before.equals(sig)) {
                    Bundle a = new Bundle();
                    a.putInt(BridgeProtocol.TYPE, type);
                    send(BridgeProtocol.EV_LIST, a);
                }
            } catch (Throwable t) {
                Log.w(TAG, "pont radio : liste " + type + " : " + t);
            }
        }
    }

    /** Un pont vient de se relier : il lit tout lui-même ; on note l'état de départ pour ne signaler que les changements. */
    private void baseline() {
        try {
            stationSig = BridgeModel.signature(station());
            if (readArt()) send(BridgeProtocol.EV_LOGO, new Bundle());
            listSigs.clear();
            checkLists();
        } catch (Throwable t) {
            Log.w(TAG, "pont radio : état de départ : " + t);
        }
        main.removeCallbacks(listCheck);
        main.postDelayed(listCheck, LIST_CHECK_MS);
    }

    private void send(String name, Bundle args) {
        for (IBinder b : events) {
            Parcel d = Parcel.obtain();
            try {
                d.writeInterfaceToken(BridgeProtocol.EVENTS_DESCRIPTOR);
                d.writeString(name);
                d.writeBundle(args);
                b.transact(BridgeProtocol.EVENT, d, null, IBinder.FLAG_ONEWAY);
            } catch (RemoteException | RuntimeException e) {
                events.remove(b);
                Log.w(TAG, "pont radio injoignable : " + e);
            } finally {
                d.recycle();
            }
        }
    }

    // ── Commandes (fil principal) ────────────────────────────────────────────

    private boolean command(String name, Bundle a) {
        MediaController c = controller;
        MediaController.TransportControls t = c == null ? null : c.getTransportControls();
        switch (name) {
            case BridgeProtocol.CMD_NEXT:
                if (t != null) t.skipToNext(); else radio("onMediaSessionSkipToNext");
                return true;
            case BridgeProtocol.CMD_PREVIOUS:
                if (t != null) t.skipToPrevious(); else radio("onMediaSessionSkipToPrevious");
                return true;
            case BridgeProtocol.CMD_PLAY:
                if (t != null) t.play(); else radio("onMediaSessionPlay");
                return true;
            case BridgeProtocol.CMD_PAUSE:
                if (t != null) t.pause(); else radio("onMediaSessionPause");
                return true;
            case BridgeProtocol.CMD_TOGGLE:
                return command(playing() ? BridgeProtocol.CMD_PAUSE : BridgeProtocol.CMD_PLAY, a);
            case BridgeProtocol.CMD_SEEK: {
                boolean forward = a.getBoolean(BridgeProtocol.FORWARD, true);
                if (t != null) {
                    if (forward) t.fastForward(); else t.rewind();
                } else {
                    radio(forward ? "onMediaSessionFastForward" : "onMediaSessionRewind");
                }
                return true;
            }
            case BridgeProtocol.CMD_TUNE:
                return tune(a.getInt(BridgeProtocol.TYPE), a.getInt(BridgeProtocol.KHZ));
            case BridgeProtocol.CMD_TUNE_DAB:
                return tuneDab(a.getLong(BridgeProtocol.SID), a.getInt(BridgeProtocol.EID));
            case BridgeProtocol.CMD_STOP_ANNOUNCEMENT:
                if (!consumeDabAnnouncement()) {
                    Log.i(TAG, "pont radio : stopDabAnnouncement ignoré (aucune annonce DAB en cours)");
                    return true;
                }
                return radioCall("stopDabAnnouncement");
            case BridgeProtocol.CMD_NEUTRAL:
                neutral(a.getString(BridgeProtocol.TEXT));
                return true;
            default:
                Log.w(TAG, "pont radio : commande inconnue " + name);
                return false;
        }
    }

    private boolean tune(int type, final int khz) {
        if ((type != BridgeProtocol.TYPE_FM && type != BridgeProtocol.TYPE_AM) || khz <= 0) return false;
        final int band = type == BridgeProtocol.TYPE_AM ? 0 : 1;
        final Object st = BridgeModel.newStation(khz, band);
        if (st == null) return false;
        Log.i(TAG, "pont radio : accord " + (band == 0 ? "AM " : "FM ") + khz);
        if (BridgeModel.band(storage) == band) {
            boolean ok = radioCall("tune", st);
            if (ok && band == 1) Follow.aimFm(this, storage, khz);   // favori choisi dans MG4Dash : sa station est vérifiée
            return ok;
        }
        if (!setBand(band == 0 ? "AM" : "FM")) return false;
        main.postDelayed(new Runnable() {
            @Override public void run() { if (radioCall("tune", st) && band == 1) Follow.aimFm(BridgeService.this, storage, khz); }
        }, BAND_SWITCH_MS);
        return true;
    }

    private boolean tuneDab(long sid, int eid) {
        final Object st = BridgeModel.findDab(storage, sid, eid);
        if (st == null) {
            Log.w(TAG, "pont radio : service DAB+ " + Long.toHexString(sid) + " absent des listes");
            return false;
        }
        Log.i(TAG, "pont radio : accord DAB+ " + Long.toHexString(sid));
        if (BridgeModel.band(storage) == 4) return radioCall("dabTune", st);
        if (!setBand("DAB")) return false;
        main.postDelayed(new Runnable() { @Override public void run() { radioCall("dabTune", st); } }, BAND_SWITCH_MS);
        return true;
    }

    /** Changement de bande par l'action de la session (Bands), comme la carte de MG4Dash. */
    private boolean setBand(String band) {
        MediaController c = controller;
        if (c == null) return false;
        Bundle extras = new Bundle();
        extras.putString("band", band);
        c.getTransportControls().sendCustomAction(Bands.ACTION_SET_BAND, extras);
        return true;
    }

    private void neutral(String reason) {
        Log.w(TAG, "pont radio en mode neutre : " + reason);
        Stations.prefs(this).edit().putString(NEUTRAL_KEY, (reason == null ? "" : reason) + "|" + System.currentTimeMillis()).apply();
        BridgeInstall.check(this, "mode neutre", null);   // retire le pont et propose le redémarrage
    }

    // ── Service radio (IRadioManager, même processus) ───────────────────────

    private final ServiceConnection radioConnection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            try {
                Class<?> stub = Class.forName("com.android.car.radio.service.IRadioManager$Stub");
                radioManager = stub.getMethod("asInterface", IBinder.class).invoke(null, binder);
            } catch (Throwable t) {
                Log.w(TAG, "pont radio : IRadioManager : " + t);
            }
            refreshSoon();
        }
        @Override public void onServiceDisconnected(ComponentName name) { radioManager = null; }
    };

    private void bindRadio() {
        try {
            radioBound = bindService(new Intent().setClassName(getPackageName(), RADIO_SERVICE), radioConnection, BIND_AUTO_CREATE);
        } catch (RuntimeException e) {
            radioBound = false;
        }
        if (!radioBound) {
            Log.w(TAG, "pont radio : service radio non lié, nouvel essai");
            main.postDelayed(new Runnable() { @Override public void run() { if (!destroyed && !radioBound) bindRadio(); } }, RETRY_MS);
        }
    }

    /** Appel sans argument au service radio ; null s'il n'est pas lié ou refuse. */
    private Object radio(String method) {
        Object rm = radioManager;
        if (rm == null) return null;
        try {
            return rm.getClass().getMethod(method).invoke(rm);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Appel au service radio, par nom et nombre d'arguments ; faux s'il n'est pas lié ou échoue. */
    private boolean radioCall(String method, Object... args) {
        Object rm = radioManager;
        if (rm == null) {
            Log.w(TAG, "pont radio : service radio non lié (" + method + ")");
            return false;
        }
        try {
            for (Method m : rm.getClass().getMethods()) {
                if (m.getName().equals(method) && m.getParameterTypes().length == args.length) {
                    m.invoke(rm, args);
                    return true;
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "pont radio : " + method + " : " + t);
        }
        return false;
    }

    // ── Session média de la radio ────────────────────────────────────────────

    private final MediaController.Callback sessionCallback = new MediaController.Callback() {
        @Override public void onMetadataChanged(MediaMetadata metadata) { refreshSoon(); }
        @Override public void onPlaybackStateChanged(PlaybackState state) { refreshSoon(); }
        @Override public void onSessionDestroyed() {
            controller = null;
            reconnectSession();
        }
    };

    private final MediaBrowser.ConnectionCallback browserCallback = new MediaBrowser.ConnectionCallback() {
        @Override public void onConnected() {
            MediaBrowser b = browser;
            if (b == null || destroyed) return;
            try {
                controller = new MediaController(BridgeService.this, b.getSessionToken());
                controller.registerCallback(sessionCallback, main);
                refreshSoon();
            } catch (RuntimeException e) {
                Log.w(TAG, "pont radio : session média : " + e);
                reconnectSession();
            }
        }
        @Override public void onConnectionSuspended() {
            controller = null;
            reconnectSession();
        }
        @Override public void onConnectionFailed() { reconnectSession(); }
    };

    private void connectSession() {
        if (destroyed) return;
        try {
            browser = new MediaBrowser(this, new ComponentName(getPackageName(), MB_SERVICE), browserCallback, null);
            browser.connect();
        } catch (RuntimeException e) {
            Log.w(TAG, "pont radio : session média : " + e);
            reconnectSession();
        }
    }

    private void reconnectSession() {
        if (destroyed) return;
        if (browser != null) {
            try { browser.disconnect(); } catch (RuntimeException ignored) { }
            browser = null;
        }
        main.postDelayed(new Runnable() { @Override public void run() { if (browser == null) connectSession(); } }, RETRY_MS);
    }

    // ── Base de la radio : favoris et listes ─────────────────────────────────

    /** Favoris changés, station enregistrée, liste FM / AM rafraîchie : relire bientôt (ensembles de la radio). */
    private void watchStorage() {
        if (storage == null) return;
        listen("com.saicmotor.radio.model.RadioStorage$FavoriteChangeListener", "addFavoriteChangeListener", "removeFavoriteChangeListener");
        listen("com.saicmotor.radio.model.RadioStorage$PreScannedChannelChangeListener", "addPreScannedChannelChangeListener",
                "removePreScannedChannelChangeListener");
    }

    private void listen(String type, String add, String remove) {
        try {
            Class<?> listener = Class.forName(type);
            Object proxy = Proxy.newProxyInstance(listener.getClassLoader(), new Class<?>[] {listener}, new InvocationHandler() {
                @Override public Object invoke(Object self, Method m, Object[] args) {
                    switch (m.getName()) {
                        case "hashCode": return System.identityHashCode(self);
                        case "equals": return args != null && args.length == 1 && self == args[0];
                        case "toString": return "Radio Dash bridge listener";
                        default:
                            main.post(new Runnable() {
                                @Override public void run() {
                                    refreshSoon();
                                    if (!events.isEmpty()) checkLists();
                                }
                            });
                            return null;
                    }
                }
            });
            storage.getClass().getMethod(add, listener).invoke(storage, proxy);
            storageListeners.add(new Object[] {remove, listener, proxy});
        } catch (Throwable t) {
            Log.w(TAG, "pont radio : écouteur " + type + " : " + t);
        }
    }
}
