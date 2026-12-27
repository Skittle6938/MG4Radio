package app.mg4dash.radiodash;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.hardware.display.DisplayManager;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.DeadObjectException;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.Display;
import android.view.Gravity;
import android.view.WindowManager;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/**
 * Overlay de pochette/logo radio sur la page média du combiné d'instrumentation (SWI68/SWI133, MG4Radio #35 #11).
 * Inactif et sans thread sur les voitures sans écran secondaire (ex. SWI69). Ne s'affiche que lorsque Radio Dash
 * détient le focus radio et laisse immédiatement la place lorsqu'une autre appli demande le combiné via le broadcast
 * {@link ClusterPolicy#ACTION_YIELD_LINK} (MG4Link, MG4 Control) ou {@link ClusterPolicy#ACTION_YIELD_RADIO}.
 */
public final class ClusterOverlay {
    private static final String TAG = "RadioDash";
    private static final long TICK_MS = 500L;
    private static final long IDLE_TICK_MS = 2_000L;
    private static final String KEY_CAR_SOURCE_TYPE = "key_car_source_type";

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static WeakReference<Context> serviceRef = new WeakReference<>(null);
    private static MediaController controller;
    private static MediaMetadata cachedMeta;
    private static PlaybackState cachedState;
    private static HandlerThread ioThread;
    private static Handler io;
    private static ClusterCarReader carReader;
    private static WindowManager windows;
    private static ClusterCard card;
    private static boolean attached;
    private static boolean yieldRegistered;
    private static boolean readPending;
    private static int readGen;
    private static boolean dormantLogged;
    private static boolean showFailedLogged;
    private static Integer lastTab;
    private static long lastTabAtMs;
    private static Integer lastGear;
    private static boolean lastOtherSessionPlaying;
    private static Integer lastCarSource;
    private static Boolean lastRadioFocus;
    private static boolean lastScreenOn = true;
    private static Boolean cachedOn;
    private static Boolean cachedFadeOn;
    private static volatile boolean displayCached;
    private static volatile Display cachedDisplay;
    private static boolean displayListenerRegistered;
    private static volatile String lastRdsText = "";
    private static volatile int lastRdsTextCh = -1;
    private static volatile String lastRdsName = "";
    private static volatile int lastRdsNameCh = -1;

    private ClusterOverlay() {}

    static boolean hasClusterDisplay(Context c) {
        return clusterDisplay(c) != null;
    }

    static boolean isOn(Context c) {
        if (cachedOn != null) return cachedOn;
        if (c == null) return true;
        try {
            boolean on = ClusterPolicy.enabled(Settings.Global.getString(c.getContentResolver(), ClusterPolicy.PREF_KEY));
            cachedOn = on;
            return on;
        } catch (Throwable t) {
            return true;
        }
    }

    static void setOn(Context c, boolean on) {
        cachedOn = on;
        if (c == null) return;
        try {
            Settings.Global.putString(c.getContentResolver(), ClusterPolicy.PREF_KEY, on ? "1" : "0");
        } catch (Throwable t) {
            Log.w(TAG, "combiné : réglage impossible : " + t);
        }
        main.post(refreshTask);
    }

    static boolean isFadeOn(Context c) {
        if (cachedFadeOn != null) return cachedFadeOn;
        if (c == null) return false;
        try {
            boolean on = ClusterPolicy.fadeEnabled(Settings.Global.getString(c.getContentResolver(), ClusterPolicy.FADE_KEY));
            cachedFadeOn = on;
            return on;
        } catch (Throwable t) {
            return false;
        }
    }

    static void setFadeOn(Context c, boolean on) {
        cachedFadeOn = on;
        if (c == null) return;
        try {
            Settings.Global.putString(c.getContentResolver(), ClusterPolicy.FADE_KEY, on ? "1" : "0");
        } catch (Throwable t) {
            Log.w(TAG, "combiné : réglage fondu impossible : " + t);
        }
        main.post(refreshTask);
    }

    static void onRdsText(int ch, String text) {
        lastRdsTextCh = ch;
        lastRdsText = text == null ? "" : text.trim();
        if (attached && io != null) main.post(refreshTask);
    }

    static void onRdsName(int ch, String name) {
        lastRdsNameCh = ch;
        lastRdsName = name == null ? "" : name.trim();
        if (attached && io != null) main.post(refreshTask);
    }

    static void attach(Context mbService, MediaSession session) {
        if (mbService == null || session == null) return;
        Context app = mbService.getApplicationContext();
        serviceRef = new WeakReference<>(mbService);

        if (clusterDisplay(app) == null) {
            if (!dormantLogged) {
                dormantLogged = true;
                Log.i(TAG, "combiné : aucun écran secondaire");
            }
            return;
        }

        if (!yieldRegistered) {
            IntentFilter f = new IntentFilter();
            f.addAction(ClusterPolicy.ACTION_YIELD_LINK);
            f.addAction(ClusterPolicy.ACTION_YIELD_RADIO);
            try {
                app.registerReceiver(yieldReceiver, f);
                yieldRegistered = true;
            } catch (Throwable t) {
                Log.w(TAG, "combiné : écouteur d'arbitrage impossible : " + t);
            }
        }

        if (controller != null) {
            try { controller.unregisterCallback(sessionCallback); } catch (Throwable ignored) {}
        }
        try {
            controller = session.getController();
            if (controller != null) {
                controller.registerCallback(sessionCallback, main);
                cachedMeta = controller.getMetadata();
                cachedState = controller.getPlaybackState();
            } else {
                cachedMeta = null;
                cachedState = null;
            }
        } catch (Throwable t) {
            Log.w(TAG, "combiné : callback session impossible : " + t);
        }

        if (io == null) {
            ioThread = new HandlerThread("rd-cluster");
            ioThread.start();
            io = new Handler(ioThread.getLooper());
            carReader = new ClusterCarReader(app);
        }
        cachedOn = null;
        cachedFadeOn = null;
        attached = true;
        main.post(refreshTask);
    }

    private static final BroadcastReceiver yieldReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            String action = intent.getAction();
            if (!ClusterPolicy.ACTION_YIELD_LINK.equals(action) && !ClusterPolicy.ACTION_YIELD_RADIO.equals(action)) return;
            boolean hidden = intent.getBooleanExtra(ClusterPolicy.EXTRA_HIDDEN, true);
            String page = intent.getStringExtra(ClusterPolicy.EXTRA_PAGE);
            if (ClusterPolicy.requestYield(hidden, page, SystemClock.elapsedRealtime())) {
                Log.i(TAG, "combiné : média " + (hidden ? "laissé à une autre appli" : "repris") + " (page=" + page + ")");
                main.post(refreshTask);
            }
        }
    };

    private static final MediaController.Callback sessionCallback = new MediaController.Callback() {
        @Override public void onMetadataChanged(MediaMetadata metadata) {
            cachedMeta = metadata;
            main.post(refreshTask);
        }

        @Override public void onPlaybackStateChanged(PlaybackState state) {
            cachedState = state;
            main.post(refreshTask);
        }
    };

    private static final Runnable refreshTask = new Runnable() {
        @Override public void run() {
            refresh();
        }
    };

    private static void refresh() {
        main.removeCallbacks(refreshTask);
        try {
            Context svc = serviceRef.get();
            if (svc == null || !attached) {
                hide();
                clearCarState();
                return;
            }
            Context app = svc.getApplicationContext();
            if (!isOn(app)) {
                hide();
                clearCarState();
                return;
            }
            int pbState = cachedState == null ? ClusterPolicy.STATE_NONE : cachedState.getState();
            if (pbState != ClusterPolicy.STATE_PLAYING
                    && pbState != ClusterPolicy.STATE_PAUSED
                    && pbState != ClusterPolicy.STATE_BUFFERING) {
                hide();
                clearCarState();
                return;
            }
            Display display = clusterDisplay(app);
            if (display == null) {
                hide();
                clearCarState();
                return;
            }
            if (!readPending && io != null && carReader != null) {
                final int gen = readGen;
                readPending = true;
                final Context appCtx = app;
                final Context svcCtx = svc;
                boolean posted = io.post(new Runnable() {
                    @Override public void run() {
                        boolean rFocus = false;
                        boolean scrOn = true;
                        Integer tab = null;
                        long tabAt = 0L;
                        Integer gear = null;
                        boolean otherPlaying = false;
                        Integer carSrc = null;
                        try {
                            rFocus = Boolean.TRUE.equals(readRadioFocus(svcCtx));
                            PowerManager pm = appCtx.getSystemService(PowerManager.class);
                            scrOn = pm == null || pm.isInteractive();
                            if (rFocus) {
                                tab = carReader.readTab();
                                if (tab != null) tabAt = SystemClock.elapsedRealtime();
                                gear = carReader.readGear();
                                otherPlaying = otherSessionPlaying(appCtx);
                                carSrc = readCarSource(appCtx);
                            }
                        } catch (Throwable ignored) {
                        } finally {
                            final boolean fFocus = rFocus;
                            final boolean fScr = scrOn;
                            final Integer fTab = tab;
                            final long fTabAt = tabAt;
                            final Integer fGear = gear;
                            final boolean fOther = otherPlaying;
                            final Integer fSrc = carSrc;
                            main.post(new Runnable() {
                                @Override public void run() {
                                    readPending = false;
                                    if (gen != readGen) return;
                                    boolean changed = !Boolean.valueOf(fFocus).equals(lastRadioFocus)
                                            || fScr != lastScreenOn
                                            || !equalsObj(fTab, lastTab)
                                            || !equalsObj(fGear, lastGear)
                                            || fOther != lastOtherSessionPlaying
                                            || !equalsObj(fSrc, lastCarSource);
                                    lastRadioFocus = fFocus;
                                    lastScreenOn = fScr;
                                    lastTab = fTab;
                                    if (fTab != null) lastTabAtMs = fTabAt;
                                    lastGear = fGear;
                                    lastOtherSessionPlaying = fOther;
                                    lastCarSource = fSrc;
                                    if (changed) refresh();
                                }
                            });
                        }
                    }
                });
                if (!posted) readPending = false;
            }
            if (lastRadioFocus == null) {
                // Premier relevé asynchrone en cours : son callback relancera refresh() aussitôt
                return;
            }
            boolean radioFocus = lastRadioFocus;
            if (!radioFocus) {
                hide();
                clearCarFields();
                // En pause sans focus (ex. AA/BT/Spotify), ne pas poller hasFocus() en boucle :
                // onPlaybackStateChanged relancera la vérification dès que la radio reprend.
                if (pbState == ClusterPolicy.STATE_PLAYING || pbState == ClusterPolicy.STATE_BUFFERING) {
                    main.postDelayed(refreshTask, IDLE_TICK_MS);
                }
                return;
            }

            boolean focusOk = ClusterPolicy.hasRadioFocus(radioFocus, pbState, lastOtherSessionPlaying, lastCarSource);
            Object storage = BridgeModel.storage(app);
            int band = BridgeModel.band(storage);
            MediaMetadata meta = cachedMeta;
            String title = resolveTitle(app, storage, band, meta);
            String sub = resolveSubtitle(storage, band, meta);
            Bitmap cover = meta == null ? null : meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if (cover != null && cover.isRecycled()) cover = null;
            String kind = meta == null ? null : meta.getString(FmLogo.KIND_KEY);
            boolean isLogo = cover != null && ("logo".equals(kind) || (band != 4 && FmLogo.isLogo(cover)) || Art.isLogo(cover));
            boolean hasContent = !title.isEmpty() || cover != null;
            long now = SystemClock.elapsedRealtime();

            boolean show = ClusterPolicy.visible(true, focusOk, hasContent, ClusterPolicy.yielded(now),
                    lastTab, now - lastTabAtMs, lastGear, lastScreenOn);
            if (show) {
                if (card == null) showCard(app, display);
                if (card != null) card.bind(title, sub, cover, isLogo, isFadeOn(app));
            } else {
                hide();
            }
            main.postDelayed(refreshTask, TICK_MS);
        } catch (Throwable t) {
            Log.w(TAG, "combiné : " + t);
            if (attached) main.postDelayed(refreshTask, IDLE_TICK_MS);
        }
    }

    private static void clearCarFields() {
        lastTab = null;
        lastTabAtMs = 0L;
        lastGear = null;
        lastOtherSessionPlaying = false;
        lastCarSource = null;
    }

    private static void clearCarState() {
        readGen++;
        clearCarFields();
        lastRadioFocus = null;
    }

    private static boolean equalsObj(Object a, Object b) {
        return a == null ? b == null : a.equals(b);
    }

    private static Boolean readRadioFocus(Context mbService) {
        try {
            Object rm = Reflect.fieldValue(mbService, "mRadioManager");
            if (rm == null) return Boolean.FALSE;
            Object res = Reflect.call(rm, "hasFocus");
            return res instanceof Boolean ? (Boolean) res : Boolean.FALSE;
        } catch (Throwable t) {
            return Boolean.FALSE;
        }
    }

    private static Integer readCarSource(Context app) {
        try {
            AudioManager am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return null;
            try {
                Object attrs = Reflect.call(am, "getCurrentSource");
                if (attrs instanceof AudioAttributes) {
                    Object rawBundle = Reflect.call(attrs, "getBundle");
                    if (rawBundle instanceof Bundle) {
                        Bundle bundle = (Bundle) rawBundle;
                        if (bundle.containsKey(KEY_CAR_SOURCE_TYPE)) return bundle.getInt(KEY_CAR_SOURCE_TYPE);
                    }
                }
            } catch (Throwable ignored) {}
            try {
                Object last = Reflect.call(am, "getLastSource");
                if (last instanceof Integer) return (Integer) last;
            } catch (Throwable ignored) {}
        } catch (Throwable ignored) {}
        return null;
    }

    private static boolean otherSessionPlaying(Context app) {
        try {
            MediaSessionManager mgr = (MediaSessionManager) app.getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (mgr == null) return false;
            List<MediaController> list = mgr.getActiveSessions(null);
            if (list == null) return false;
            String own = app.getPackageName();
            for (MediaController mc : list) {
                if (mc == null) continue;
                PlaybackState ps = mc.getPlaybackState();
                boolean playing = ps != null && ps.getState() == PlaybackState.STATE_PLAYING;
                if (ClusterPolicy.isOtherPlayingSession(mc.getPackageName(), playing, own)) return true;
            }
        } catch (SecurityException ignored) {
        } catch (Throwable ignored) {}
        return false;
    }

    private static String resolveTitle(Context app, Object storage, int band, MediaMetadata meta) {
        String metaTitle = "";
        if (meta != null) {
            String t = meta.getString(MediaMetadata.METADATA_KEY_TITLE);
            if (t != null) metaTitle = t.trim();
        }
        if (band == 0) {
            int ch = Stations.currentChannel(storage, 0);
            if (ch > 0) {
                String am = Stations.amName(app, ch);
                if (!am.isEmpty()) return am;
            }
            if (!metaTitle.isEmpty()) return Names.pretty(metaTitle);
            return ch > 0 ? Names.frequency(ch, true) + " kHz" : "AM";
        }
        if (band == 4) {
            if (!metaTitle.isEmpty()) return Names.pretty(metaTitle);
            Object st = BridgeModel.callQuiet(storage, "getCurrentDabStation");
            String label = st == null ? "" : Stations.dabLabel(st);
            return label == null || label.trim().isEmpty() ? "DAB+" : Names.pretty(label);
        }
        int ch = Stations.currentChannel(storage, 1);
        if (!lastRdsName.isEmpty() && ch > 0 && lastRdsNameCh == ch) return Names.pretty(lastRdsName);
        if (!metaTitle.isEmpty()) return Names.pretty(metaTitle);
        return ch > 0 ? Names.frequency(ch, false) + " MHz" : "FM";
    }

    private static String resolveSubtitle(Object storage, int band, MediaMetadata meta) {
        if (band == 4) {
            if (meta != null) {
                String a = meta.getString(MediaMetadata.METADATA_KEY_ARTIST);
                if (a != null && !a.trim().isEmpty()) return a.trim();
            }
            return "DAB+";
        }
        if (band == 1) {
            int ch = Stations.currentChannel(storage, 1);
            if (!lastRdsText.isEmpty() && ch > 0 && lastRdsTextCh == ch) return lastRdsText;
        }
        return band == 0 ? "AM" : "FM";
    }

    private static Display clusterDisplay(Context app) {
        if (displayCached) {
            Display d = cachedDisplay;
            if (d == null || d.isValid()) return d;
            displayCached = false;
        }
        try {
            DisplayManager dm = app.getSystemService(DisplayManager.class);
            if (dm == null) return null;
            if (!displayListenerRegistered) {
                displayListenerRegistered = true;
                try {
                    dm.registerDisplayListener(new DisplayManager.DisplayListener() {
                        @Override public void onDisplayAdded(int displayId) { displayCached = false; }
                        @Override public void onDisplayRemoved(int displayId) { displayCached = false; }
                        @Override public void onDisplayChanged(int displayId) { displayCached = false; }
                    }, main);
                } catch (Throwable ignored) {}
            }
            Display fallback = null;
            Display found = null;
            for (Display d : dm.getDisplays()) {
                if (d == null || d.getDisplayId() == Display.DEFAULT_DISPLAY || !d.isValid()) continue;
                Object typeObj = Reflect.call(d, "getType");
                Integer type = typeObj instanceof Integer ? (Integer) typeObj : null;
                if (type != null && type != 1 && type != 2) continue;
                if (d.getDisplayId() == 1) { found = d; break; }
                if (type != null && fallback == null) fallback = d;
            }
            cachedDisplay = found != null ? found : fallback;
            displayCached = true;
            return cachedDisplay;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void showCard(Context app, Display display) {
        try {
            Point size = new Point();
            display.getRealSize(size);
            int[] b = ClusterPolicy.bounds(size.x, size.y);
            if (b[2] <= 0) return;
            Context dc = app.createDisplayContext(display);
            WindowManager wm = dc.getSystemService(WindowManager.class);
            if (wm == null) return;
            ClusterCard next = new ClusterCard(dc, b[2]);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    b[2], b[2],
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.x = b[0];
            lp.y = b[1];
            lp.setTitle("RadioDash cluster media");
            wm.addView(next.view, lp);
            windows = wm;
            card = next;
            showFailedLogged = false;
            Log.i(TAG, "combiné : carte affichée sur écran " + display.getDisplayId() + " (" + size.x + "x" + size.y + ")");
        } catch (Throwable t) {
            if (!showFailedLogged) {
                showFailedLogged = true;
                Log.w(TAG, "combiné : impossible d'afficher la carte : " + t);
            }
        }
    }

    private static void hide() {
        if (card == null) return;
        try {
            if (windows != null) windows.removeViewImmediate(card.view);
        } catch (Throwable ignored) {}
        card.release();
        card = null;
        windows = null;
        Log.i(TAG, "combiné : carte masquée");
    }

    /** Lecture de la page combiné et du rapport via android.car.Car (thread IO uniquement). */
    private static final class ClusterCarReader {
        private final Context context;
        private volatile Object car;
        private volatile Object vendorCluster;
        private volatile boolean vendorClusterUnsupported;
        private volatile Object propertyMgr;

        private final ServiceConnection conn = new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName name, IBinder service) {
                vendorCluster = null;
                vendorClusterUnsupported = false;
                propertyMgr = null;
            }
            @Override public void onServiceDisconnected(ComponentName name) {
                vendorCluster = null;
                propertyMgr = null;
            }
        };

        ClusterCarReader(Context context) {
            this.context = context;
        }

        private Object ensureCar() {
            Object existing = car;
            if (existing != null) return existing;
            try {
                Class<?> cls = Reflect.cls("android.car.Car");
                Method create = Reflect.method(cls, "createCar", Context.class, ServiceConnection.class);
                Object c = create == null ? null : create.invoke(null, context, conn);
                if (c == null) return null;
                Reflect.call(c, "connect");
                car = c;
                return c;
            } catch (Throwable t) {
                return null;
            }
        }

        private Object getVendorCluster(Object c, Method getMgr) {
            if (vendorClusterUnsupported) return null;
            Object vc = vendorCluster;
            if (vc != null) return vc;
            try {
                vc = getMgr.invoke(c, "vendorinstrumentcluster");
                if (vc == null) vendorClusterUnsupported = true;
                else vendorCluster = vc;
            } catch (Throwable t) {
                if (!resetIfDead(t)) vendorClusterUnsupported = true;
            }
            return vc;
        }

        Integer readTab() {
            Object c = ensureCar();
            if (c == null) return null;
            try {
                Method getMgr = Reflect.method(c.getClass(), "getCarManager", String.class);
                if (getMgr == null) return null;
                Object vc = getVendorCluster(c, getMgr);
                Integer v = readInt(vc, true, ClusterPolicy.TAB_PROPERTY, 0, 7);
                if (v != null) return v;
                Object pm = propertyMgr;
                if (pm == null) {
                    try {
                        pm = getMgr.invoke(c, "property");
                        propertyMgr = pm;
                    } catch (Throwable t) {
                        resetIfDead(t);
                    }
                }
                return readInt(pm, false, ClusterPolicy.TAB_PROPERTY, 0, 7);
            } catch (Throwable t) {
                resetIfDead(t);
                return null;
            }
        }

        Integer readGear() {
            Object c = ensureCar();
            if (c == null) return null;
            try {
                Method getMgr = Reflect.method(c.getClass(), "getCarManager", String.class);
                if (getMgr == null) return null;
                Object pm = propertyMgr;
                if (pm == null) {
                    try {
                        pm = getMgr.invoke(c, "property");
                        propertyMgr = pm;
                    } catch (Throwable t) {
                        resetIfDead(t);
                    }
                }
                Integer v = readInt(pm, false, ClusterPolicy.GEAR_PROPERTY, 0, 10);
                if (v != null) return v;
                Object vc = getVendorCluster(c, getMgr);
                return readInt(vc, true, ClusterPolicy.GEAR_PROPERTY, 0, 10);
            } catch (Throwable t) {
                resetIfDead(t);
                return null;
            }
        }

        private boolean resetIfDead(Throwable t) {
            Throwable cur = t;
            while (cur != null) {
                if (cur instanceof DeadObjectException || cur.getClass().getSimpleName().contains("CarNotConnected")) {
                    vendorCluster = null;
                    vendorClusterUnsupported = false;
                    propertyMgr = null;
                    return true;
                }
                cur = cur.getCause();
            }
            return false;
        }

        private Integer readInt(Object mgr, boolean vendor, int prop, int min, int max) {
            if (mgr == null) return null;
            Method getProp = vendor
                    ? Reflect.method(mgr.getClass(), "getGlobalProperty", Class.class, int.class)
                    : Reflect.method(mgr.getClass(), "getProperty", Class.class, int.class, int.class);
            if (getProp == null) return null;
            int[] areas = vendor ? new int[]{0} : new int[]{0x1000000, 0};
            for (int area : areas) {
                try {
                    Object raw = vendor ? getProp.invoke(mgr, Integer.class, prop) : getProp.invoke(mgr, Integer.class, prop, area);
                    Object val = raw;
                    if (raw != null && !(raw instanceof Integer)) {
                        Object st = Reflect.call(raw, "getStatus");
                        if (st instanceof Integer && (Integer) st != 0) continue;
                        val = Reflect.call(raw, "getValue");
                    }
                    if (val instanceof Integer) {
                        int n = (Integer) val;
                        if (n >= min && n <= max) return n;
                    }
                } catch (Throwable t) {
                    resetIfDead(t);
                }
            }
            return null;
        }
    }
}
