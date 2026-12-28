package app.mg4dash.radiodash;

import android.content.Context;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.util.LruCache;

import java.io.File;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Images DAB+ d'une station. Une station en envoie de deux sortes, par deux canaux distincts :
 *  - le diaporama (MOT SlideShow) : pochettes, animateurs, pubs… ; une image chasse l'autre, sans indication de genre.
 *    Le patch DAB+ garde la dernière dans fichiers/dab_<serviceId>.jpg ;
 *  - le logo SPI, diffusé à part avec le guide des programmes ; la radio le range par station dans sa base
 *    (RadioStorage.getDabLogoInfoList, table dab_logo_info_list_table) et le garde.
 *
 * Règle : une image du diaporama (en général la pochette ou l'émission en cours) ne vaut que 5 minutes après son
 * arrivée (ou jusqu'à la suivante) : plus vieille, elle ne correspond plus à ce qui passe (choix du propriétaire,
 * 14/12/2026). Lecteur et MG4Dash (session média) : diaporama récent, sinon ce que montre la case de la station. Liste des
 * stations : logo d'abord (il identifie la station), sinon la dernière image du diaporama, même ancienne (choix du
 * propriétaire, 15/12/2026), sinon le nom seul.
 * Logo : celui de la collection de logos, la même base que la FM (FmLogo, en général le vrai logo de la station), avant
 * celui que la station diffuse (SPI), qui ne sert qu'en attendant ou à défaut (choix du propriétaire, 14/12/2026).
 * MG4Dash reçoit ce logo comme une pochette, déjà posé sur son fond (cover), et non marqué « logo » comme en FM (demande
 * du propriétaire, 22/12/2026).
 *
 * Branché dans le smali : DabTunerCallback.onDabSlideShowChanged → live() ; RadioMBService.toSetSessionMetadataDabBitmap
 * → session() ; RadioMBService.toSetSessionMetadataDabTitle → current().
 */
public final class Art {
    private static final String TAG = "RadioDash";
    /** Durée de vie d'une image du diaporama. */
    static final long SLIDE_TTL = 5 * 60 * 1000L;
    private static final int LOGO_MAX = 320;

    private static final Handler main = new Handler(Looper.getMainLooper());
    static final java.util.concurrent.ExecutorService IO = java.util.concurrent.Executors.newFixedThreadPool(2);
    private static final java.util.Set<Bitmap> spiLogoBitmaps =
            java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new WeakHashMap<Bitmap, Boolean>()));
    private static final java.util.concurrent.atomic.AtomicInteger slideGen = new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.concurrent.ConcurrentHashMap<Long, Long> slideMtimes = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile boolean slidesScanned;
    private static final java.util.concurrent.atomic.AtomicBoolean slideScanStarted = new java.util.concurrent.atomic.AtomicBoolean();
    private static volatile Runnable onSlidesReady;

    static void setOnSlidesReady(Runnable cb) { onSlidesReady = cb; }

    /** Indexe en une passe IO les diaporamas DAB+ déjà sur disque : évite des stat() synchrones sur le fil principal. */
    static void prewarmSlides(Context ctx) {
        if (ctx == null || slidesScanned || !slideScanStarted.compareAndSet(false, true)) return;
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        IO.execute(new Runnable() {
            @Override public void run() {
                try {
                    File dir = app.getFilesDir();
                    if (dir == null) {
                        slideScanStarted.set(false);
                        return;
                    }
                    File[] fs = dir.listFiles();
                    if (fs == null) {
                        slideScanStarted.set(false);
                        return;
                    }
                    boolean found = false;
                    for (File f : fs) {
                        String name = f.getName();
                        if (name.startsWith("dab_") && name.endsWith(".jpg")) {
                            try {
                                long sid = Long.parseLong(name.substring(4, name.length() - 4));
                                long m = f.lastModified();
                                if (m > 0) {
                                    slideMtimes.putIfAbsent(sid, m);
                                    found = true;
                                }
                            } catch (NumberFormatException ignored) {}
                        }
                    }
                    slidesScanned = true;
                    if (found) {
                        slideGen.incrementAndGet();
                        Runnable cb = onSlidesReady;
                        if (cb != null) main.post(cb);
                    }
                } catch (Throwable ignored) {
                    slideScanStarted.set(false);
                }
            }
        });
    }

    interface TileReady { void onReady(Bitmap b, boolean logo); }
    private static final ThreadLocal<TileReady> asyncTileCb = new ThreadLocal<>();

    static int slideStamp() { return slideGen.get(); }
    static void setAsyncTileCallback(TileReady cb) {
        if (cb == null) asyncTileCb.remove();
        else asyncTileCb.set(cb);
    }
    /** Image que le diaporama vient d'envoyer, reconnue quand elle arrive à la session média. */
    private static WeakReference<Bitmap> pending = new WeakReference<>(null);
    /** Diaporama de la station écoutée, reçu en direct (horloge de démarrage : insensible au réglage de l'heure). */
    private static long liveSid = -1, liveAt, liveGen;
    private static Bitmap liveBitmap;
    private static WeakReference<Object> service = new WeakReference<>(null);

    /** Relit sur IO la date de dab_<sid>.jpg après son écriture différée par DabTunerCallback (avec un essai de secours). */
    private static void scheduleSlideStat(Context ctx, final long sid) {
        scheduleSlideStat(ctx, sid, 800, true);
    }

    private static void scheduleSlideStat(Context ctx, final long sid, long delayMs, final boolean retryIfMissing) {
        if (ctx == null || sid <= 0) return;
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        main.postDelayed(new Runnable() {
            @Override public void run() {
                IO.execute(new Runnable() {
                    @Override public void run() {
                        try {
                            long m = file(app, sid).lastModified();
                            if (m == 0 && retryIfMissing) {
                                scheduleSlideStat(app, sid, 1_500, false);
                                return;
                            }
                            slideMtimes.put(sid, m);
                            if (m > 0) {
                                slideGen.incrementAndGet();
                                Runnable cb = onSlidesReady;
                                if (cb != null) main.post(cb);
                            }
                        } catch (Throwable ignored) {}
                    }
                });
            }
        }, delayMs);
    }

    private Art() {}

    // ── Branchements smali ───────────────────────────────────────────────────

    /** DabTunerCallback.onDabSlideShowChanged, juste avant l'envoi de l'image (déjà mise au carré) à la session. */
    public static void live(Bitmap b) {
        pending = new WeakReference<>(b);
        slideGen.incrementAndGet();
    }

    /**
     * RadioMBService.toSetSessionMetadataDabBitmap : l'image à publier. Celle du diaporama qui arrive passe telle quelle
     * et lance le compte à rebours ; les autres envois de la radio (image en cache au changement de station, logo ou
     * rien au réglage) sont remplacés par la règle.
     */
    public static Bitmap session(Context svc, Object station, Bitmap incoming) {
        try {
            long sid = sid(station);
            if (incoming != null && incoming == pending.get() && sid > 0) {
                pending = new WeakReference<>(null);   // reconnue une seule fois : un renvoi plus tard ne la rajeunit pas
                synchronized (Art.class) {
                    liveSid = sid;
                    liveAt = SystemClock.elapsedRealtime();
                    liveBitmap = incoming;
                    liveGen++;
                }
                slideMtimes.put(sid, -1L);
                scheduleSlideStat(svc, sid);
                slideGen.incrementAndGet();
                service = new WeakReference<Object>(svc);
                logoOut = false;
                main.removeCallbacks(expire);
                main.postDelayed(expire, SLIDE_TTL + 1000);
                return incoming;
            }
            Bitmap b = current(svc, station);
            if (b != incoming) Log.i(TAG, "image DAB+ " + sid + " : " + (b == null ? "aucune" : b == liveBitmap ? "diaporama" : "logo ou diaporama en cache"));
            return b;
        } catch (Throwable t) {
            Log.w(TAG, "image DAB+ (session) : " + t);
            return incoming;
        }
    }

    /** Session média (c est son service) : voir forPlayer, la même règle que le lecteur de la radio ; un logo par cover. */
    public static Bitmap current(Context c, Object station) {
        if (c == null || station == null) return null;
        service = new WeakReference<Object>(c);
        try { Stations.label(station); } catch (Throwable ignored) { }
        Bitmap b = forPlayer(c, sid(station));
        logoOut = isLogo(b);
        if (!logoOut) return b;
        watchTheme(c);
        try { return cover(b, Palette.panel(c)); } catch (Throwable t) {
            Log.w(TAG, "image DAB+ (logo) : " + t);
            return b;
        }
    }

    /** Cinq minutes après la dernière image du diaporama : la session repasse au logo, sinon garde cette image (forPlayer). */
    private static final Runnable expire = new Runnable() {
        @Override public void run() { republish("diaporama de plus de 5 min"); }
    };

    /** Station écoutée en DAB+ : l'image de la session est choisie de nouveau, sans attendre le prochain envoi de la radio. */
    private static void republish(String why) {
        Object svc = service.get();
        if (svc == null) return;
        try {
            Field f = svc.getClass().getDeclaredField("mRadioDabStation");
            f.setAccessible(true);
            Object st = f.get(svc);
            if (st == null) return;
            Method m = svc.getClass().getDeclaredMethod("toSetSessionMetadataDabBitmap",
                    Class.forName("com.android.car.radio.service.RadioDabStation"), Bitmap.class);
            m.setAccessible(true);
            Log.i(TAG, "image DAB+ de la session remise à jour : " + why);
            m.invoke(svc, st, null);
        } catch (Throwable t) {
            Log.w(TAG, "image DAB+ (" + why + ") : " + t);
        }
    }

    // ── Logo publié comme une pochette ───────────────────────────────────────

    /**
     * Logo d'une station DAB+ tel que la session le donne : posé sur son fond (LogoBack, comme dans le lecteur) et sans la
     * marque « logo » de la FM. La carte média de MG4Dash le montre donc d'emblée en grand, puis l'image du diaporama à sa
     * place (demande du propriétaire, 22/12/2026). Marqué comme en FM, il passait en petit en haut à droite à chaque
     * changement de station, puis en grand : dès que le texte de la station arrive, la radio republie la même image, sans
     * marque (RadioMBService$4.setSessionMetadataDabArtist, code d'origine). Un logo très large est centré dans un carré.
     */
    static Bitmap cover(Bitmap logo, int theme) {
        synchronized (covers) {
            Object[] known = covers.get(logo);
            if (known != null && (Integer) known[0] == theme && !((Bitmap) known[1]).isRecycled()) return (Bitmap) known[1];
        }
        int w = logo.getWidth(), h = logo.getHeight(), height = LogoBack.coverHeight(w, h);
        Bitmap out = Bitmap.createBitmap(w, height, Bitmap.Config.ARGB_8888);
        out.eraseColor(LogoBack.backing(Pixels.shapeOf(logo), theme));
        new android.graphics.Canvas(out).drawBitmap(logo, 0, (height - h) / 2, null);
        int[] px = new int[w * height];
        out.getPixels(px, 0, w, 0, 0, w, height);
        LogoBack.asCover(px, w, height);
        out.setPixels(px, 0, w, 0, 0, w, height);
        synchronized (covers) { covers.put(logo, new Object[]{theme, out}); }
        return out;
    }
    /** Une image publiée par logo en mémoire (clé faible : elle part avec le logo), avec le thème pour lequel elle est faite. */
    private static final Map<Bitmap, Object[]> covers = new WeakHashMap<>();
    /** La dernière image publiée en DAB+ est un logo : son fond suit le thème. */
    private static volatile boolean logoOut;

    static boolean isLogoOut() { return logoOut; }

    /** Thème de MG4Dash changé (phares, réglage) : le fond du logo publié suit, même si l'écran de la radio est fermé. */
    private static void watchTheme(Context c) {
        if (themeWatched) return;
        themeWatched = true;
        try {
            c.getApplicationContext().getContentResolver().registerContentObserver(
                    Settings.Global.getUriFor("mg4dash_theme"), false, new ContentObserver(main) {
                        @Override public void onChange(boolean selfChange) { themeChanged(); }
                    });
        } catch (Throwable t) { Log.w(TAG, "image DAB+ (thème) : " + t); }
    }
    private static boolean themeWatched;

    static void themeChanged() { if (logoOut) refresh(); }

    // ── Choix de l'image ─────────────────────────────────────────────────────

    /**
     * Session média (carte média de MG4Dash) et lecteur de la radio, une seule règle (le propriétaire, 15/12/2026 : tout
     * traité comme en FM, et sans logo FM garder l'image DAB même de plus de 5 minutes) : l'image du diaporama reçue il y
     * a moins de 5 minutes (pas toute noire), sinon ce que montre la case de la liste (forTile), sinon rien (le lecteur
     * montre son icône radio).
     */
    static Bitmap forPlayer(Context c, long sid) {
        if (sid <= 0) return null;
        Bitmap s = slide(c, sid);
        if (s != null && !Pixels.isBlank(s)) return s;
        return forTile(c, sid);
    }

    /**
     * Logo de la station : celui de la collection de logos (la même base que la FM, FmLogo : sous le code du service
     * DAB+, sinon sous celui de la station FM du même nom), demandé en tâche de fond s'il n'est pas encore là ; en
     * attendant, ou s'il n'y en a pas, celui que la station diffuse (SPI). Station qui porte le nom d'une ville, sans
     * logo à elle : celui de son réseau (NRJ pour « NRJ PARIS » ; demande du propriétaire, 22/12/2026).
     */
    private static Bitmap stationLogo(Context c, long sid) {
        Bitmap l = FmLogo.forSid(c, sid);
        if (l != null) return l;
        l = logo(c, sid);
        FmLogo.wantSid(c, sid, l == null);
        return l != null ? l : FmLogo.forNetwork(c, sid);
    }

    /** Un logo téléchargé vient d'arriver : la session média de la station écoutée est remise à jour (cases : FmLogo.stamp). */
    static void logoArrived(long sid) {
        Object svc = service.get();
        if (svc == null) return;
        try {
            Field f = svc.getClass().getDeclaredField("mRadioDabStation");
            f.setAccessible(true);
            if (sid(f.get(svc)) != sid) return;
            refresh();
        } catch (Throwable t) { Log.w(TAG, "logo DAB+ arrivé : " + t); }
    }

    private static void refresh() {
        main.removeCallbacks(refreshed);
        main.post(refreshed);
    }
    private static final Runnable refreshed = new Runnable() {
        @Override public void run() { republish("logo arrivé ou thème changé"); }
    };

    /**
     * Case de la liste : logo (stationLogo), sinon la dernière image du diaporama quel que soit son âge (beaucoup de
     * multiplexes ne diffusent aucun logo SPI : la liste n'aurait plus que des noms), sinon null (la case montre le nom).
     */
    static Bitmap forTile(Context c, long sid) {
        if (sid <= 0) return null;
        final TileReady cb = asyncTileCb.get();
        if (cb != null) {
            Bitmap cached = forTileInMemory(c, sid);
            if (cached != null) return cached;
            final Context app = c.getApplicationContext();
            final long fSid = sid;
            IO.execute(new Runnable() {
                @Override public void run() {
                    Bitmap l = stationLogo(app, fSid);
                    final Bitmap decoded = l != null ? l : lastSlide(app, fSid);
                    if (decoded == null) return;
                    final boolean isL = isLogo(decoded);
                    if (isL) {
                        Pixels.shapeOf(decoded);
                        Pixels.shades(decoded);
                    }
                    main.post(new Runnable() {
                        @Override public void run() { cb.onReady(decoded, isL); }
                    });
                }
            });
            return null;
        }
        Bitmap l = stationLogo(c, sid);
        return l != null ? l : lastSlide(c, sid);
    }

    private static Bitmap forTileInMemory(Context c, long sid) {
        // Respecte strictement l'ordre de priorité de stationLogo() + lastSlide() :
        // si une source plus prioritaire existe sur disque / RadioStorage mais n'est pas encore en mémoire
        // ou si le tampon/fichier a changé, on retourne null pour déclencher son décodage asynchrone sur IO.
        if (FmLogo.hasSid(c, sid)) {
            return FmLogo.forSidCached(c, sid);
        }
        Object bean = logoBean(c, sid);
        if (bean != null) {
            byte[] buf = (byte[]) callQuiet(bean, "getmLogoBuffer");
            synchronized (logos) {
                Object[] e = logos.get(sid);
                if (e != null && e[0] == buf) {
                    Bitmap b = (Bitmap) e[1];
                    if (b != null && !b.isRecycled()) {
                        FmLogo.wantSid(c, sid, false);
                        return b;
                    }
                }
            }
            return null;
        }
        if (FmLogo.hasNetwork(c, sid)) {
            Bitmap net = FmLogo.forNetworkCached(c, sid);
            if (net != null) FmLogo.wantSid(c, sid, false);
            return net;
        }
        FmLogo.wantSid(c, sid, true);
        synchronized (Art.class) {
            if (sid == liveSid && liveBitmap != null && !liveBitmap.isRecycled()) return liveBitmap;
        }
        Long mtime = slideMtimes.get(sid);
        synchronized (slides) {
            Object[] e = slides.get(sid);
            if (e != null && mtime != null && mtime.equals(e[0])) {
                Bitmap b = (Bitmap) e[1];
                if (b != null && !b.isRecycled()) return b;
            }
        }
        return null;
    }

    /**
     * Vrai si cette image est un logo, téléchargé (collection, comme en FM) ou diffusé par la station (SPI), et non une
     * image du diaporama : le lecteur et les cases le traitent comme un logo FM (le propriétaire, 15/12/2026 : « tout
     * traité comme ce qui est fait par la FM »), et la session le publie sur son fond (cover).
     */
    static boolean isLogo(Bitmap b) {
        if (b == null) return false;
        if (FmLogo.isLogo(b)) return true;
        return spiLogoBitmaps.contains(b);
    }

    /** Ce que montre la case, dans l'ordre de forTile : change quand un logo ou une image arrive. */
    static String tileKey(Context c, long sid) {
        if (FmLogo.hasSid(c, sid)) return "F";   // logo de la collection
        Object bean = logoBean(c, sid);
        if (bean != null) {
            byte[] buf = (byte[]) callQuiet(bean, "getmLogoBuffer");
            return "L" + (buf == null ? 0 : buf.length);
        }
        if (FmLogo.hasNetwork(c, sid)) return "N";   // logo de son réseau
        synchronized (Art.class) {
            if (sid == liveSid && liveBitmap != null && !liveBitmap.isRecycled()) return "V" + liveGen;
        }
        boolean scanned = slidesScanned;
        Long cached = slideMtimes.get(sid);
        if (cached != null && cached >= 0L) return cached > 0 ? "S" + cached : "-";
        if (cached == null && scanned) return "-";
        Looper ml = Looper.getMainLooper();
        if (ml != null && Looper.myLooper() == ml) {
            if (!scanned) prewarmSlides(c);
            return "-";
        }
        long m = file(c, sid).lastModified();
        slideMtimes.put(sid, m);
        return m > 0 ? "S" + m : "-";
    }

    /**
     * Dernière image du diaporama gardée pour la station, même ancienne : cases de la liste, lecteur et session quand
     * la station n'a ni image récente ni logo.
     */
    private static Bitmap lastSlide(Context c, long sid) {
        if (sid <= 0) return null;
        synchronized (Art.class) {
            if (sid == liveSid && liveBitmap != null && !liveBitmap.isRecycled()) return liveBitmap;
        }
        File f = file(c, sid);
        long m = f.lastModified();
        slideMtimes.put(sid, m);
        if (m == 0) return null;
        synchronized (slides) {
            Object[] e = slides.get(sid);
            if (e != null && (Long) e[0] == m) return (Bitmap) e[1];
            Bitmap b = decodeDownsampled(f.getPath(), LOGO_MAX);
            if (b != null) slides.put(sid, new Object[]{m, b});
            return b;
        }
    }

    private static Bitmap decodeDownsampled(String path, int maxSide) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, o);
        int side = Math.max(o.outWidth, o.outHeight);
        int sample = 1;
        while (side / (sample * 2) >= maxSide) sample *= 2;
        BitmapFactory.Options dec = new BitmapFactory.Options();
        dec.inSampleSize = sample;
        return BitmapFactory.decodeFile(path, dec);
    }

    /** Heure du fichier de la dernière image du diaporama si elle a moins de 5 minutes, sinon 0. */
    private static long slideTime(Context c, long sid) {
        synchronized (Art.class) {
            if (sid == liveSid && liveAt > 0) {
                // Station écoutée : l'heure d'arrivée en mémoire fait foi
                if (SystemClock.elapsedRealtime() - liveAt >= SLIDE_TTL) return 0;
                long m = file(c, sid).lastModified();
                return m > 0 ? m : 1;
            }
        }
        long m = file(c, sid).lastModified();
        if (m == 0) return 0;
        long age = System.currentTimeMillis() - m;
        return age >= 0 && age < SLIDE_TTL ? m : 0;
    }

    private static Bitmap slide(Context c, long sid) {
        synchronized (Art.class) {
            if (sid == liveSid && liveBitmap != null && !liveBitmap.isRecycled()
                    && SystemClock.elapsedRealtime() - liveAt < SLIDE_TTL) return liveBitmap;
        }
        long m = slideTime(c, sid);
        if (m <= 1) return null;
        synchronized (slides) {
            Object[] e = slides.get(sid);
            if (e != null && (Long) e[0] == m) return (Bitmap) e[1];
            Bitmap b = BitmapFactory.decodeFile(file(c, sid).getPath());
            if (b != null) slides.put(sid, new Object[]{m, b});
            return b;
        }
    }

    private static Bitmap logo(Context c, long sid) {
        Object bean = logoBean(c, sid);
        if (bean == null) return null;
        byte[] buf = (byte[]) callQuiet(bean, "getmLogoBuffer");
        if (buf == null || buf.length == 0) return null;
        synchronized (logos) {
            Object[] e = logos.get(sid);
            if (e != null && e[0] == buf) return (Bitmap) e[1];
            Bitmap b = BitmapFactory.decodeByteArray(buf, 0, buf.length);
            if (b == null) return null;
            Log.i(TAG, "logo DAB+ " + sid + " : " + b.getWidth() + "×" + b.getHeight());
            // Les grands logos SPI (jusqu'à 600 px) ramenés à 320 px : bien assez pour les cases et le lecteur
            int side = Math.max(b.getWidth(), b.getHeight());
            if (side > LOGO_MAX) b = Bitmap.createScaledBitmap(b, Math.max(1, b.getWidth() * LOGO_MAX / side),
                    Math.max(1, b.getHeight() * LOGO_MAX / side), true);
            spiLogoBitmaps.add(b);
            logos.put(sid, new Object[]{buf, b});
            return b;
        }
    }

    /** Le plus grand logo que la radio a rangé pour la station (sa base, plus celui qu'elle vient de recevoir). */
    private static Object logoBean(Context c, long sid) {
        if (sid <= 0) return null;
        Map<Long, Object> idx = logoIndex(c);
        return idx == null ? null : idx.get(sid);
    }

    private static List<?> indexedList;
    private static Object indexedCurrent;
    private static int indexedSize = -1;
    private static Map<Long, Object> index;

    private static synchronized Map<Long, Object> logoIndex(Context c) {
        Object storage = storage(c);
        if (storage == null) return null;
        Object list = callQuiet(storage, "getDabLogoInfoList");
        Object cur = callQuiet(storage, "getRadioDabLogoBean");
        List<?> l = list instanceof List ? (List<?>) list : null;
        int size = l == null ? 0 : l.size();
        if (index != null && l == indexedList && size == indexedSize && cur == indexedCurrent) return index;
        Map<Long, Object> m = new HashMap<>();
        if (l != null) {
            try {
                for (Object b : l) add(m, b);
            } catch (Throwable t) {
                Log.w(TAG, "logos DAB+ : " + t);   // liste remplacée pendant la lecture : on reprend au prochain appel
                return index;
            }
        }
        add(m, cur);
        index = m;
        indexedList = l;
        indexedSize = size;
        indexedCurrent = cur;
        return m;
    }

    private static void add(Map<Long, Object> m, Object bean) {
        if (bean == null) return;
        Object id = callQuiet(bean, "getmLogoServiceId");
        Object buf = callQuiet(bean, "getmLogoBuffer");
        if (!(id instanceof Number) || !(buf instanceof byte[]) || ((byte[]) buf).length == 0) return;
        long sid = ((Number) id).longValue();
        Object prev = m.get(sid);
        if (prev == null || width(bean) > width(prev)) m.put(sid, bean);
    }

    private static int width(Object bean) {
        Object w = callQuiet(bean, "getmLogoWidth");
        return w instanceof Number ? ((Number) w).intValue() : 0;
    }

    private static final LruCache<Long, Object[]> slides = new LruCache<Long, Object[]>(8 * 1024 * 1024) {
        @Override protected int sizeOf(Long k, Object[] v) { return ((Bitmap) v[1]).getByteCount(); }
    };
    // Assez pour les logos de toutes les stations d'une région (liste Toutes les stations redessinée sans tout relire)
    private static final LruCache<Long, Object[]> logos = new LruCache<Long, Object[]>(24 * 1024 * 1024) {
        @Override protected int sizeOf(Long k, Object[] v) { return ((Bitmap) v[1]).getByteCount(); }
    };

    // ── Outils ───────────────────────────────────────────────────────────────

    private static File file(Context c, long sid) {
        return new File(c.getFilesDir(), "dab_" + sid + ".jpg");
    }

    private static long sid(Object station) {
        Object id = station == null ? null : callQuiet(station, "getServiceId");
        return id instanceof Number ? ((Number) id).longValue() : -1;
    }

    private static Object storage(Context c) {
        try {
            Class<?> cls = Reflect.cls("com.saicmotor.radio.model.RadioStorage");
            Method m = Reflect.method(cls, "getInstance", Context.class);
            return m == null ? null : m.invoke(null, c.getApplicationContext());
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object callQuiet(Object target, String name) {
        return Reflect.call(target, name);
    }
}
