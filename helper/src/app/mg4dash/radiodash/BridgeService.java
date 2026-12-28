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
    private static final long CALL_TIMEOUT_MS = 4_000;
    private static final long REFRESH_DELAY_MS = 150;
    private static final long INITIAL_LIST_CHECK_MS = 2_000;
    private static final long STORAGE_DEBOUNCE_MS = 400;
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
    /** Sous-ensemble des clients étendus (MG4Dash radio intégrée) recevant aussi les listes 11..24. */
    private final CopyOnWriteArrayList<IBinder> extendedEvents = new CopyOnWriteArrayList<>();
    private final Set<Integer> trusted = Collections.synchronizedSet(new HashSet<Integer>());

    // Fil principal seulement, à partir d'ici
    private MediaBrowser browser;
    private MediaController controller;
    private Object radioManager;
    private boolean radioBound;
    private Object storage;
    private final List<Object[]> storageListeners = new ArrayList<>();
    private String stationSig;
    private String coreStationSig;
    private String artSig = "";
    private volatile Bitmap art;
    private volatile boolean artReady;
    private final Map<Integer, String> listSigs = new HashMap<>();
    private final Set<Integer> timedOutLists = new HashSet<>();
    private final Object clientLock = new Object();
    private final AtomicBoolean needFullReset = new AtomicBoolean();
    private final AtomicBoolean needExtReset = new AtomicBoolean();
    private volatile boolean destroyed;
    private boolean dashViewing;
    private boolean scanning;
    private int scanGen;
    private final Runnable slidesReady = new Runnable() {
        @Override public void run() {
            if (destroyed || extendedEvents.isEmpty()) return;
            Runnable action = new Runnable() {
                @Override public void run() {
                    if (destroyed || extendedEvents.isEmpty()) return;
                    refreshSoon();
                    scheduleSlideLists();
                }
            };
            if (Looper.myLooper() == Looper.getMainLooper()) action.run();
            else main.post(action);
        }
    };
    private final Runnable stopScanFlag = new Runnable() {
        @Override public void run() {
            if (scanning) {
                scanning = false;
                refreshSoon();
            }
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        Log.i(TAG, "pont radio : service de Radio Dash créé");
        storage = BridgeModel.storage(this);
        watchStorage();
        bindRadio();
        connectSession();
        try { Art.setOnSlidesReady(slidesReady); } catch (Throwable ignored) {}
        try { FmLogo.prewarm(this); } catch (Throwable ignored) {}
        try { Art.prewarmSlides(this); } catch (Throwable ignored) {}
        try { RadioDash.prewarmInBackground(this); } catch (Throwable ignored) {}
    }

    @Override public IBinder onBind(Intent intent) { return server; }

    @Override public void onDestroy() {
        destroyed = true;
        try { Art.setOnSlidesReady(null); } catch (Throwable ignored) {}
        if (dashViewing) {
            dashViewing = false;
            try { Reception.viewing(false); } catch (Throwable ignored) {}
        }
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
        extendedEvents.clear();
        Log.i(TAG, "pont radio : service de Radio Dash arrêté");
        super.onDestroy();
    }

    // ── Appels du pont ───────────────────────────────────────────────────────

    private final Binder server = new Binder() {
        @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (code == INTERFACE_TRANSACTION) { reply.writeString(BridgeProtocol.DESCRIPTOR); return true; }
            if (code < BridgeProtocol.HELLO || code > BridgeProtocol.TILE_LOGO) return super.onTransact(code, data, reply, flags);
            if (reply == null) return false;   // le pont attend toujours une réponse
            data.enforceInterface(BridgeProtocol.DESCRIPTOR);
            if (!trusted(Binder.getCallingUid())) throw new SecurityException("appelant non signé de la même clé que Radio Dash");
            try {
                switch (code) {
                    case BridgeProtocol.HELLO: {
                        int version = data.readInt();
                        hello(data.readStrongBinder(), version, isDashCaller(Binder.getCallingUid(), Binder.getCallingPid()));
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
                        final boolean ext = type > BridgeProtocol.TYPE_DAB;
                        final AtomicBoolean timedOut = new AtomicBoolean();
                        List<Bundle> l;
                        try {
                            l = onMain(new Callable<List<Bundle>>() {
                                @Override public List<Bundle> call() {
                                    List<Bundle> res = BridgeModel.list(BridgeService.this, storage, type);
                                    boolean hasTarget = ext ? !extendedEvents.isEmpty() : !events.isEmpty();
                                    if (!timedOut.get() && hasTarget) {
                                        timedOutLists.remove(type);
                                        if (!listSigs.containsKey(type)) {
                                            listSigs.put(type, BridgeModel.signature(res));
                                        }
                                    }
                                    return res;
                                }
                            });
                        } catch (Exception e) {
                            timedOut.set(true);
                            if (ext ? !extendedEvents.isEmpty() : !events.isEmpty()) {
                                main.post(new Runnable() {
                                    @Override public void run() {
                                        if (destroyed) return;
                                        boolean hasTarget = ext ? !extendedEvents.isEmpty() : !events.isEmpty();
                                        if (!hasTarget) {
                                            timedOutLists.remove(type);
                                        } else {
                                            timedOutLists.add(type);
                                            listSigs.remove(type);
                                            main.removeCallbacks(listCheck);
                                            main.postDelayed(listCheck, INITIAL_LIST_CHECK_MS);
                                        }
                                    }
                                });
                            }
                            throw e;
                        }
                        reply.writeNoException();
                        reply.writeTypedList(l);
                        return true;
                    }
                    case BridgeProtocol.LOGO: {
                        Bitmap raw = artReady ? art : onMain(new Callable<Bitmap>() {
                            @Override public Bitmap call() { readArt(); return art; }
                        });
                        Bitmap b = scaleLogo(raw);
                        reply.writeNoException();
                        if (b == null) {
                            reply.writeInt(0);
                        } else {
                            reply.writeInt(1);
                            b.writeToParcel(reply, 0);
                        }
                        return true;
                    }
                    case BridgeProtocol.TILE_LOGO: {
                        int band = data.readInt();
                        int khz = data.readInt();
                        long sid = data.readLong();
                        int pi = data.readInt();
                        Object[] res = BridgeModel.tileLogo(BridgeService.this, band, khz, sid, pi, LOGO_MAX);
                        reply.writeNoException();
                        if (res == null || !(res[0] instanceof Bitmap)) {
                            reply.writeInt(0);
                        } else {
                            reply.writeInt(1);
                            reply.writeInt(Boolean.TRUE.equals(res[1]) ? 1 : 0);
                            ((Bitmap) res[0]).writeToParcel(reply, 0);
                        }
                        return true;
                    }
                    default: {
                        final String name = data.readString();
                        Bundle in = data.readBundle(BridgeService.class.getClassLoader());
                        final Bundle args = in != null ? in : new Bundle();
                        Bundle r = onMain(new Callable<Bundle>() {
                            @Override public Bundle call() { return commandResult(name == null ? "" : name, args); }
                        });
                        reply.writeNoException();
                        reply.writeBundle(r != null ? r : new Bundle());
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
        boolean ok = getPackageManager().checkSignatures(uid, Process.myUid()) == PackageManager.SIGNATURE_MATCH
                || isDashUid(uid);
        if (ok) trusted.add(uid);
        return ok;
    }

    private boolean isDashUid(int uid) {
        String[] pkgs = getPackageManager().getPackagesForUid(uid);
        if (pkgs == null) return false;
        for (String p : pkgs) {
            if ("app.mg4dash".equals(p) || "app.mg4dash.emu".equals(p)) return true;
        }
        return false;
    }

    /** Sur SWI133, app.mg4dash et com.saicmotor.service.radio partagent l'UID système : on distingue par PID. */
    private boolean isDashCaller(int uid, int pid) {
        if (!isDashUid(uid)) return false;
        String[] pkgs = getPackageManager().getPackagesForUid(uid);
        if (pkgs == null || pkgs.length <= 1) return true;
        try {
            android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
            List<android.app.ActivityManager.RunningAppProcessInfo> procs = am == null ? null : am.getRunningAppProcesses();
            if (procs != null) {
                for (android.app.ActivityManager.RunningAppProcessInfo p : procs) {
                    if (p.pid == pid) return "app.mg4dash".equals(p.processName) || "app.mg4dash.emu".equals(p.processName);
                }
            }
        } catch (Throwable ignored) {}
        return false;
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

    private void hello(final IBinder ev, int version, final boolean extended) {
        Log.i(TAG, "pont radio relié (contrat " + version + ", Radio Dash " + BridgeProtocol.VERSION + (extended ? ", MG4Dash" : "") + ")");
        if (ev == null) return;
        synchronized (clientLock) {
            events.addIfAbsent(ev);
            if (extended) extendedEvents.addIfAbsent(ev);
        }
        try {
            ev.linkToDeath(new IBinder.DeathRecipient() {
                @Override public void binderDied() {
                    removeClient(ev);
                    Log.i(TAG, "pont radio parti");
                }
            }, 0);
        } catch (RemoteException e) {
            removeClient(ev);
            return;   // déjà mort
        }
        synchronized (clientLock) {
            if (!events.contains(ev)) return;
            main.post(new Runnable() { @Override public void run() { baseline(ev); } });
        }
    }

    private void removeClient(IBinder ev) {
        synchronized (clientLock) {
            boolean wasExt = extendedEvents.remove(ev);
            boolean removed = events.remove(ev);
            boolean emptyAll = removed && events.isEmpty();
            boolean emptyExt = wasExt && extendedEvents.isEmpty();
            if (emptyAll) needFullReset.set(true);
            if (emptyExt) needExtReset.set(true);
            if (emptyAll || emptyExt) {
                main.post(new Runnable() {
                    @Override public void run() { applyPendingClientResets(); }
                });
            }
        }
    }

    private void clearExtendedTimedOutLists() {
        for (java.util.Iterator<Integer> it = timedOutLists.iterator(); it.hasNext(); ) {
            if (it.next() > BridgeProtocol.TYPE_DAB) it.remove();
        }
    }

    private void applyPendingClientResets() {
        if (destroyed) return;
        if (needFullReset.compareAndSet(true, false)) {
            needExtReset.set(false);
            listSigs.clear();
            if (events.isEmpty()) timedOutLists.clear();
            else if (extendedEvents.isEmpty()) clearExtendedTimedOutLists();
            coreStationSig = null;
            stationSig = null;
            if (dashViewing) {
                dashViewing = false;
                try { Reception.viewing(false); } catch (Throwable ignored) {}
            }
        } else if (needExtReset.compareAndSet(true, false)) {
            for (java.util.Iterator<Integer> it = listSigs.keySet().iterator(); it.hasNext(); ) {
                if (it.next() > BridgeProtocol.TYPE_DAB) it.remove();
            }
            if (extendedEvents.isEmpty()) clearExtendedTimedOutLists();
            if (dashViewing) {
                dashViewing = false;
                try { Reception.viewing(false); } catch (Throwable ignored) {}
            }
        }
    }

    // ── Ce que voit le pont (fil principal) ─────────────────────────────────

    private Bundle station() {
        int band = BridgeModel.band(storage);
        Object current = band == 4 ? null : radio("getCurrentRadioStation");
        Object focus = radio("hasFocus");
        Bundle b = BridgeModel.station(this, storage, current, playing(), focus instanceof Boolean && (Boolean) focus);
        b.putBoolean(BridgeProtocol.SCANNING, scanning);
        Bitmap a = art;
        boolean isLogo = band != 4 || a == null || Art.isLogoOut();
        b.putBoolean(BridgeProtocol.ART_IS_LOGO, isLogo);
        if (band == 4 && (!b.containsKey(BridgeProtocol.RT) || b.getString(BridgeProtocol.RT, "").isEmpty())) {
            MediaController c = controller;
            MediaMetadata m = c == null ? null : c.getMetadata();
            if (m != null) {
                String dls = m.getString(MediaMetadata.METADATA_KEY_ARTIST);
                if (dls != null && !dls.trim().isEmpty()) b.putString(BridgeProtocol.RT, dls.trim());
            }
        }
        List<Integer> bands = Bands.radioBands();
        List<Integer> outBands = new ArrayList<>();
        boolean allowAm = Bands.amAllowed(this);
        for (int bn : bands) {
            if (bn == 0 && !allowAm) continue;
            outBands.add(bn);
        }
        if (outBands.isEmpty()) outBands.add(1);
        int[] arr = new int[outBands.size()];
        for (int i = 0; i < outBands.size(); i++) arr[i] = outBands.get(i);
        b.putIntArray(BridgeProtocol.BANDS, arr);
        if (dashViewing) {
            try { Reception.viewing(band == 4); } catch (Throwable ignored) {}
        }
        return b;
    }

    private Bundle last() { return BridgeModel.last(this, storage, station()); }

    private boolean playing() {
        MediaController c = controller;
        PlaybackState s = c == null ? null : c.getPlaybackState();
        if (s != null) return s.getState() == PlaybackState.STATE_PLAYING;
        Object focus = radio("hasFocus"), muted = radio("isMute");
        return Boolean.TRUE.equals(focus) && !Boolean.TRUE.equals(muted);
    }

    /** L'image que publie la session (celle de la carte de MG4Dash et du lecteur), réduite pour le pont (hors fil UI). */
    private static Bitmap scaleLogo(Bitmap b) {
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
                String coreSig = BridgeModel.coreSignature(s);
                String sig = BridgeModel.signature(s);
                if (!coreSig.equals(coreStationSig)) {
                    coreStationSig = coreSig;
                    stationSig = sig;
                    send(BridgeProtocol.EV_STATION, s);
                    // L'image toujours après la station, même inchangée : envoyée avant, le combiné ne la montrait
                    // qu'à la diffusion suivante (MG4Radio #33 ; la radio d'origine envoie aussi la station d'abord)
                    logo = true;
                } else if (!sig.equals(stationSig)) {
                    stationSig = sig;
                    sendTo(extendedEvents, BridgeProtocol.EV_STATION, s);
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
        artReady = true;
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
            checkLists(false);
            main.postDelayed(this, LIST_CHECK_MS);
        }
    };

    private final Runnable storageListCheck = new Runnable() {
        @Override public void run() {
            if (destroyed || events.isEmpty()) return;
            checkLists(false);
        }
    };

    private final Runnable slideListCheck = new Runnable() {
        @Override public void run() {
            if (destroyed || extendedEvents.isEmpty()) return;
            checkListsForTypes(new int[] {BridgeProtocol.TYPE_DAB_ALL, BridgeProtocol.TYPE_DAB_FAVS}, false);
        }
    };

    private void scheduleStorageLists() {
        main.removeCallbacks(storageListCheck);
        main.postDelayed(storageListCheck, STORAGE_DEBOUNCE_MS);
    }

    private void scheduleSlideLists() {
        main.removeCallbacks(slideListCheck);
        main.postDelayed(slideListCheck, STORAGE_DEBOUNCE_MS);
    }

    private void checkLists() { checkLists(true); }

    private void checkLists(boolean notifyIfUnseeded) {
        boolean hasExt = !extendedEvents.isEmpty();
        int[] types = hasExt
                ? new int[] {
                        BridgeProtocol.TYPE_FM, BridgeProtocol.TYPE_DAB, BridgeProtocol.TYPE_AM, BridgeProtocol.TYPE_COLLECTION,
                        BridgeProtocol.TYPE_FM_ALL, BridgeProtocol.TYPE_DAB_ALL, BridgeProtocol.TYPE_AM_ALL,
                        BridgeProtocol.TYPE_FM_FAVS, BridgeProtocol.TYPE_DAB_FAVS, BridgeProtocol.TYPE_AM_FAVS}
                : new int[] {BridgeProtocol.TYPE_FM, BridgeProtocol.TYPE_DAB, BridgeProtocol.TYPE_AM, BridgeProtocol.TYPE_COLLECTION};
        checkListsForTypes(types, notifyIfUnseeded);
    }

    private void checkListsForTypes(int[] types, boolean notifyIfUnseeded) {
        BridgeModel.ListCache cache = new BridgeModel.ListCache();
        for (int type : types) {
            try {
                String sig = BridgeModel.signature(BridgeModel.list(this, storage, type, cache));
                String before = listSigs.put(type, sig);
                boolean recovered = timedOutLists.remove(type);
                if (recovered
                        || (before != null && !before.equals(sig))
                        || (notifyIfUnseeded && before == null)) {
                    Bundle a = new Bundle();
                    a.putInt(BridgeProtocol.TYPE, type);
                    sendTo(type > BridgeProtocol.TYPE_DAB ? extendedEvents : events, BridgeProtocol.EV_LIST, a);
                }
            } catch (Throwable t) {
                Log.w(TAG, "pont radio : liste " + type + " : " + t);
            }
        }
    }

    /** Un pont vient de se relier : il lit tout lui-même ; on note l'état de départ sans bloquer STATE derrière checkLists (#37). */
    private void baseline(IBinder ev) {
        if (destroyed) return;
        applyPendingClientResets();
        if (!events.contains(ev)) return;
        try {
            boolean hadArt = art != null;
            boolean hasNewArt = readArt();
            Bundle s = station();
            String coreSig = BridgeModel.coreSignature(s);
            String sig = BridgeModel.signature(s);
            if (coreStationSig == null) {
                coreStationSig = coreSig;
                stationSig = sig;
                listSigs.clear();
            } else {
                if (!coreSig.equals(coreStationSig)) {
                    coreStationSig = coreSig;
                    stationSig = sig;
                    send(BridgeProtocol.EV_STATION, s);
                    hasNewArt = true;
                } else if (stationSig != null && !sig.equals(stationSig)) {
                    stationSig = sig;
                    sendTo(extendedEvents, BridgeProtocol.EV_STATION, s);
                } else {
                    coreStationSig = coreSig;
                    stationSig = sig;
                }
            }
            if (hasNewArt && (art != null || hadArt)) send(BridgeProtocol.EV_LOGO, new Bundle());
        } catch (Throwable t) {
            Log.w(TAG, "pont radio : état de départ : " + t);
        }
        main.removeCallbacks(listCheck);
        main.postDelayed(listCheck, INITIAL_LIST_CHECK_MS);
    }

    private void send(String name, Bundle args) { sendTo(events, name, args); }

    private void sendTo(CopyOnWriteArrayList<IBinder> targets, String name, Bundle args) {
        for (IBinder b : targets) {
            Parcel d = Parcel.obtain();
            try {
                d.writeInterfaceToken(BridgeProtocol.EVENTS_DESCRIPTOR);
                d.writeString(name);
                d.writeBundle(args);
                b.transact(BridgeProtocol.EVENT, d, null, IBinder.FLAG_ONEWAY);
            } catch (RemoteException | RuntimeException e) {
                removeClient(b);
                Log.w(TAG, "pont radio injoignable : " + e);
            } finally {
                d.recycle();
            }
        }
    }

    // ── Commandes (fil principal) ────────────────────────────────────────────

    private Bundle commandResult(String name, Bundle a) {
        if (BridgeProtocol.CMD_RDS_GET.equals(name)) {
            Bundle r = new Bundle();
            r.putBoolean(BridgeProtocol.OK, true);
            r.putBoolean("dabFallback", DabFallback.isOn(this));
            try {
                String fmOn = android.provider.Settings.Global.getString(getContentResolver(), FmLogo.ENABLED_KEY);
                r.putBoolean("fmLogos", FmLogo.allowed(fmOn));
            } catch (Throwable ignored) { r.putBoolean("fmLogos", true); }
            int cfg = readRdsConfig();
            if (cfg >= 0) {
                r.putBoolean("reg", (cfg & 0x1) != 0);
                r.putBoolean("af", (cfg & 0x4) != 0);
                r.putBoolean("ta", (cfg & 0x8) != 0);
                r.putBoolean("dabFollow", (cfg & 0x10) != 0);
            }
            return r;
        }
        Bundle r = new Bundle();
        r.putBoolean(BridgeProtocol.OK, command(name, a));
        return r;
    }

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
            case BridgeProtocol.CMD_SET_BAND: {
                int band = a.getInt(BridgeProtocol.BAND, 1);
                boolean ok = setBand(band == 4 ? "DAB" : band == 0 ? "AM" : "FM");
                if (ok) refreshSoon();
                return ok;
            }
            case BridgeProtocol.CMD_TOGGLE_FAVORITE:
                return toggleFavorite(a);
            case BridgeProtocol.CMD_SET_FAV_ONLY: {
                boolean on = a.getBoolean(BridgeProtocol.FAV_ONLY, true);
                Stations.setFavOnly(this, on);
                refreshSoon();
                checkLists();
                return true;
            }
            case BridgeProtocol.CMD_REORDER_FAVORITES: {
                int band = a.getInt(BridgeProtocol.BAND, BridgeModel.band(storage));
                long[] raw = a.getLongArray(BridgeProtocol.ORDER_KEYS);
                if (raw == null) return false;
                List<Long> keys = new ArrayList<>(raw.length);
                for (long k : raw) keys.add(k);
                Stations.saveFavoriteOrder(this, band, keys);
                checkLists();
                return true;
            }
            case BridgeProtocol.CMD_SCAN:
                return scanCommand(a);
            case BridgeProtocol.CMD_STEP: {
                int band = a.getInt(BridgeProtocol.BAND, BridgeModel.band(storage));
                boolean forward = a.getBoolean(BridgeProtocol.FORWARD, true);
                if (band == 4) return command(forward ? BridgeProtocol.CMD_NEXT : BridgeProtocol.CMD_PREVIOUS, a);
                int key = band == 0 ? 0 : 1;
                int ch = Stations.currentChannel(storage, key);
                if (ch <= 0) return false;
                int step = key == 0 ? 9 : 100;
                int next = forward ? ch + step : ch - step;
                if (key == 1) {
                    if (next > Stations.FM_MAX) next = Stations.FM_MIN;
                    else if (next < Stations.FM_MIN) next = Stations.FM_MAX;
                } else {
                    if (next > 1701) next = 522;
                    else if (next < 522) next = 1701;
                }
                return tune(key == 0 ? BridgeProtocol.TYPE_AM : BridgeProtocol.TYPE_FM, next);
            }
            case BridgeProtocol.CMD_SET_AM_NAME: {
                int khz = a.getInt(BridgeProtocol.KHZ, 0);
                String n = a.getString(BridgeProtocol.NAME, "");
                if (khz <= 0) return false;
                Stations.setAmName(this, khz, n);
                refreshSoon();
                checkLists();
                return true;
            }
            case BridgeProtocol.CMD_VIEWING: {
                dashViewing = a.getBoolean(BridgeProtocol.ACTIVE, false);
                try { Reception.viewing(dashViewing && BridgeModel.band(storage) == 4); } catch (Throwable ignored) {}
                return true;
            }
            case BridgeProtocol.CMD_RDS_SET:
                return rdsSet(a.getString(BridgeProtocol.KEY, ""), a.getBoolean(BridgeProtocol.VALUE, false));
            default:
                Log.w(TAG, "pont radio : commande inconnue " + name);
                return false;
        }
    }

    private boolean toggleFavorite(Bundle a) {
        if (storage == null) return false;
        int band = a.containsKey(BridgeProtocol.BAND) ? a.getInt(BridgeProtocol.BAND) : BridgeModel.band(storage);
        Object st = null;
        if (band == 4) {
            long sid = a.getLong(BridgeProtocol.SID, 0L);
            int eid = a.getInt(BridgeProtocol.EID, 0);
            st = sid > 0 ? BridgeModel.findDab(storage, sid, eid) : BridgeModel.callQuiet(storage, "getCurrentDabStation");
        } else {
            int key = band == 0 ? 0 : 1;
            int khz = a.getInt(BridgeProtocol.KHZ, 0);
            if (khz <= 0) khz = Stations.currentChannel(storage, key);
            if (khz > 0) st = BridgeModel.newStation(khz, key);
        }
        if (st == null) return false;
        boolean currentlyFav = Stations.favoriteOf(storage, st, band) != null;
        boolean want = a.containsKey(BridgeProtocol.FAVORITE) ? a.getBoolean(BridgeProtocol.FAVORITE) : !currentlyFav;
        Stations.setFavorite(storage, st, band, want);
        refreshSoon();
        checkLists();
        return true;
    }

    private boolean scanCommand(Bundle a) {
        boolean stop = a.getBoolean(BridgeProtocol.STOP, false);
        int band = a.containsKey(BridgeProtocol.BAND) ? a.getInt(BridgeProtocol.BAND) : BridgeModel.band(storage);
        final int gen = ++scanGen;
        main.removeCallbacks(stopScanFlag);
        scanning = false;
        if (stop) {
            if (!radioCall("cancelSeekingOrScanning")) radioCall("cancel");
            refreshSoon();
            return true;
        }
        boolean ok;
        if (band == 4) {
            if (BridgeModel.band(storage) == 4) {
                radioCall("dabSwitchSource", 4);
                ok = radioCall("dabScan", 1);
                if (!ok) ok = radioCall("queryDabStationList");
            } else {
                ok = setBand("DAB");
                if (ok) {
                    main.postDelayed(new Runnable() {
                        @Override public void run() {
                            if (destroyed || !scanning || gen != scanGen) return;
                            radioCall("dabSwitchSource", 4);
                            if (!radioCall("dabScan", 1) && !radioCall("queryDabStationList")) {
                                scanning = false;
                                main.removeCallbacks(stopScanFlag);
                                refreshSoon();
                            }
                        }
                    }, BAND_SWITCH_MS);
                }
            }
            if (ok) {
                scanning = true;
                main.postDelayed(stopScanFlag, 20_000);
                main.postDelayed(new Runnable() { @Override public void run() { if (!destroyed && scanning && gen == scanGen) { radioCall("queryDabStationList"); checkLists(); } } }, 4_500);
                main.postDelayed(new Runnable() { @Override public void run() { if (!destroyed && scanning && gen == scanGen) { radioCall("queryDabStationList"); checkLists(); } } }, 12_500);
            }
        } else {
            final int targetBand = band == 0 ? 0 : 1;
            if (BridgeModel.band(storage) == targetBand) {
                ok = radioCall("scan");
            } else {
                ok = setBand(targetBand == 0 ? "AM" : "FM");
                if (ok) {
                    main.postDelayed(new Runnable() {
                        @Override public void run() {
                            if (destroyed || !scanning || gen != scanGen) return;
                            if (!radioCall("scan")) {
                                scanning = false;
                                main.removeCallbacks(stopScanFlag);
                                refreshSoon();
                            }
                        }
                    }, BAND_SWITCH_MS);
                }
            }
            if (ok) {
                scanning = true;
                main.postDelayed(stopScanFlag, 22_000);
            }
        }
        refreshSoon();
        return ok;
    }

    private int readRdsConfig() {
        try {
            Class<?> cls = Reflect.cls("com.saicmotor.radio.utils.RadioSharedPreference");
            Method gi = Reflect.method(cls, "getInstance", android.content.Context.class);
            Object sp = gi == null ? null : gi.invoke(null, getApplicationContext());
            Object v = Reflect.call(sp, "getRdsInfo");
            return v instanceof Number ? ((Number) v).intValue() : -1;
        } catch (Throwable ignored) { return -1; }
    }

    private boolean writeRdsBit(int bit, boolean on) {
        try {
            Class<?> cls = Reflect.cls("com.saicmotor.radio.utils.RadioSharedPreference");
            Method gi = Reflect.method(cls, "getInstance", android.content.Context.class);
            Object sp = gi == null ? null : gi.invoke(null, getApplicationContext());
            if (sp == null) return false;
            Object v = Reflect.call(sp, "getRdsInfo");
            int cfg = v instanceof Number ? ((Number) v).intValue() : 0x1F;
            cfg = on ? (cfg | bit) : (cfg & ~bit);
            Method put = Reflect.method(cls, "putRdsInfo", int.class);
            if (put != null) put.invoke(sp, cfg);
            Class<?> mgrCls = Reflect.cls("com.saicmotor.radio.manager.RadioStationManager");
            Method mgi = Reflect.method(mgrCls, "getInstance");
            Object mgr = mgi == null ? null : mgi.invoke(null);
            Method set = Reflect.method(mgrCls, "setRdsConfig", int.class);
            if (mgr != null && set != null) set.invoke(mgr, cfg);
            return true;
        } catch (Throwable ignored) { return false; }
    }

    private boolean rdsSet(String key, boolean val) {
        if (key == null || key.isEmpty()) return false;
        switch (key) {
            case "dabFallback":
                DabFallback.setOn(this, val);
                return true;
            case "fmLogos":
                try {
                    android.provider.Settings.Global.putString(getContentResolver(), FmLogo.ENABLED_KEY, val ? "1" : "0");
                    return true;
                } catch (Throwable ignored) { return false; }
            case "reg":
                return writeRdsBit(0x1, val);
            case "af":
                return writeRdsBit(0x4, val);
            case "ta":
                return writeRdsBit(0x8, val);
            case "dabFollow":
                return writeRdsBit(0x10, val);
            default:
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
                                    if (destroyed) return;
                                    refreshSoon();
                                    if (!events.isEmpty()) scheduleStorageLists();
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
