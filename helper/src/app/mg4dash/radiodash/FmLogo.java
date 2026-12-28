package app.mg4dash.radiodash;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkInfo;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.telephony.TelephonyManager;
import android.util.Log;
import android.util.LruCache;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Logos des stations FM (MG4Dash #210). Seule classe de Radio Dash qui va sur le réseau.
 *
 * Le tuner donne le code PI de la station (RadioRdsInfo.MainInfo.getPiCode ; vu sur SWI69 : 10350 = 103,5 MHz en
 * dizaines de kHz, PI 62178 = F2E2). Avec le pays de réception, que MG4Dash
 * publie dans Settings.Global « mg4dash_fm_country » (ISO, « FR » ; sinon le pays du réseau mobile), on cherche :
 *  1. la collection FM-DX : https://tef.noobish.eu/logos/<pays>/<PI>.png ;
 *  2. en secours RadioDNS : fréquence + PI + code pays étendu → nom du diffuseur (DNS), puis son fichier SI.xml.
 *
 * Données 4G : seulement la station écoutée, une fois arrêté dessus ({@link #SETTLE_MS}), un logo de 200 Ko au plus,
 * gardé sur la mémoire (cache de 10 Mo au plus) ; un échec est gardé 14 jours pour ne pas réessayer à chaque passage.
 * En FM, le logo va à MG4Dash par la session média (ALBUM_ART + « radiodash.art_kind » = « logo »), voir
 * /mnt/project-files/logos-fm/plan-commun.md ; en DAB+, comme une pochette, sans cette marque (Art.cover). Une réponse
 * arrivée après un changement de station est jetée.
 *
 * Branché dans le smali : RadioService$InternalRadioCallback.onRdsMainInfoChanged → rds() ;
 * RadioMBService.toSetSessionMetadataTitle → meta().
 */
public final class FmLogo {
    private static final String TAG = "RadioDash";
    /** Marquage des données mobiles lu par MG4Dash (même contrat que MG4Link) : ne pas changer sans MG4Dash. */
    static final int STATS_TAG = 0x4D47000A;
    static final String COUNTRY_KEY = "mg4dash_fm_country";
    static final String KIND_KEY = "radiodash.art_kind";
    static final long SETTLE_MS = 2000;
    static final int MAX_SIDE = 320;
    static final int MAX_LOGO_BYTES = 1024 * 1024;   // des logos de la collection dépassent 300 Ko (OUI FM) ; réduits à 320 px ensuite
    static final int MAX_SI_BYTES = 1024 * 1024;
    static final long CACHE_BYTES = 10L * 1024 * 1024;
    static final long MISS_TTL = 14L * 24 * 3600 * 1000;
    private static final int TIMEOUT_MS = 6000;

    /** Fil principal, fil réseau et logos en mémoire : à part, pour que les règles se testent sur la JVM. */
    private static final class Run {
        static final Handler main = new Handler(Looper.getMainLooper());
        // Fil réseau unique, marqué pour le compteur de données de MG4Dash (ligne « MG4Radio ») : toute connexion
        // des logos (FM-DX, RadioDNS, contrôle mensuel) s'ouvre sur ce fil, donc avec ce marquage.
        static final ExecutorService net = Executors.newSingleThreadExecutor(new java.util.concurrent.ThreadFactory() {
            @Override public Thread newThread(final Runnable r) {
                return new Thread(new Runnable() {
                    @Override public void run() {
                        android.net.TrafficStats.setThreadStatsTag(STATS_TAG);
                        try { r.run(); } finally { android.net.TrafficStats.clearThreadStatsTag(); }
                    }
                }, "RadioDash-logos");
            }
        });
        // 24 Mo : une soixantaine de logos de 320 px, assez pour la liste de toutes les stations DAB+ d'une région
        static final LruCache<String, Bitmap> memory = new LruCache<String, Bitmap>(24 * 1024 * 1024) {
            @Override protected int sizeOf(String k, Bitmap v) { return v.getByteCount(); }
        };
    }

    /** Ensemble O(1) des bitmaps de logos téléchargés (références faibles : libérés avec le Bitmap). */
    private static final java.util.WeakHashMap<Bitmap, Boolean> logoBitmaps = new java.util.WeakHashMap<>();

    private static void putMemory(String key, Bitmap b) {
        if (b == null) return;
        synchronized (logoBitmaps) { logoBitmaps.put(b, Boolean.TRUE); }
        Run.memory.put(key, b);
    }

    private static final java.util.concurrent.atomic.AtomicBoolean prewarming = new java.util.concurrent.atomic.AtomicBoolean();
    private static int resetGen;

    /** Précharge index, noms, écoutes, liste du dossier cache et pays hors fil principal dès onCreate. */
    static void prewarm(Context ctx) {
        if (ctx == null || prewarming.get()) return;
        final Context c = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        Art.IO.execute(new Runnable() {
            @Override public void run() { prewarmSync(c); }
        });
    }

    /** Variante synchrone (appelée depuis un fil IO) : lit le disque hors verrou pour ne jamais bloquer le fil UI. */
    static void prewarmSync(Context c) {
        if (c == null || !prewarming.compareAndSet(false, true)) return;
        try {
            init(c);
            country(c);
            File d = dir(c);
            int gen;
            boolean needIdx, needNames, needSeen;
            synchronized (FmLogo.class) {
                gen = resetGen;
                needIdx = index == null;
                needNames = names == null;
                needSeen = heardAt == null;
            }
            if (needIdx) {
                Map<Integer, String> m = parseIndex(readText(new File(d, "index")));
                synchronized (FmLogo.class) { if (resetGen == gen && index == null) index = m; }
            }
            if (needNames) {
                Map<String, String> m = parseNames(readText(new File(d, "names")));
                synchronized (FmLogo.class) { if (resetGen == gen && names == null) { names = m; namesByBrand = null; } }
            }
            if (needSeen) {
                Map<Integer, Long> m = parseSeen(readText(new File(d, "seen")));
                synchronized (FmLogo.class) { if (resetGen == gen && heardAt == null) heardAt = m; }
            }
            int curStamp = stamp.get();
            boolean needDisk;
            synchronized (diskPngs) { needDisk = seenStamp != curStamp; }
            if (needDisk) {
                String[] list = d.list();
                if (list != null) {
                    synchronized (diskPngs) {
                        if (seenStamp != curStamp && stamp.get() == curStamp) {
                            diskPngs.clear();
                            for (String name : list) {
                                if (name.endsWith(".png")) diskPngs.add(name.substring(0, name.length() - 4));
                            }
                            seenStamp = curStamp;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        } finally {
            prewarming.set(false);
        }
    }

    /** Station suivie : fréquence (kHz) et PI vus en dernier, numéro de recherche (une réponse d'avant est jetée). */
    private static int wantKhz, wantPi;
    private static int generation;
    /** Logo prêt pour la fréquence shownKhz. */
    private static Bitmap shown;
    private static int shownKhz;
    private static WeakReference<Context> service = new WeakReference<>(null);
    private static WeakReference<Context> radio = new WeakReference<>(null);

    private FmLogo() {}

    // ── Branchements smali ───────────────────────────────────────────────────

    /**
     * onRdsMainInfoChanged : RadioRdsInfo.MainInfo, lu par réflexion (getPiCode n'est vérifié que sur SWI69 ; s'il
     * manque, pas de logo).
     */
    public static void rds(Context c, Object info) {
        try {
            init(c);
            if (info == null) return;
            Object f = Reflect.call(info, "getFrequency");
            Object pi = Reflect.call(info, "getPiCode");
            if (f instanceof Number && pi instanceof Number && rds(c, ((Number) f).intValue(), ((Number) pi).intValue()))
                named(c, khz(((Number) f).intValue()), ((Number) pi).intValue(), psOf(info));
        } catch (Throwable t) {
            if (!piMissingLogged) { piMissingLogged = true; Log.i(TAG, "logo FM : PI indisponible (" + t + ")"); }
        }
    }

    /**
     * onRdsMainInfoChanged, avant tout le reste : le message RDS du tuner dit pour quelle fréquence il vaut. Le nom
     * qu'il porte n'est posé que sur cette fréquence (RadioDash.rdsName, rdsFavoriteName) : un nom arrivé après un
     * changement de station restait sinon sur la suivante (favori 100.3, NRJ, nommé « EUROPE 2 », 12/12/2026).
     */
    public static void heard(Context c, Object info) {
        try {
            heardKhz = 0;
            if (info == null) return;
            Object f = Reflect.call(info, "getFrequency");
            if (!(f instanceof Number)) return;
            int khz = khz(((Number) f).intValue());
            if (khz <= 0) return;
            String name = psOf(info);
            heardKhz = khz;
            if (name.length() >= 2) synchronized (heardNames) { heardNames.put(khz, name); }
        } catch (Throwable ignored) { heardKhz = 0; }
    }

    /** Fréquence (kHz) du message RDS en cours de traitement ; 0 si le tuner ne la donne pas (alors rien n'est filtré). */
    static int heardKhz() { return heardKhz; }
    private static volatile int heardKhz;
    /** Dernier nom que le tuner a donné pour chaque fréquence, depuis le démarrage. */
    private static final Map<Integer, String> heardNames = new HashMap<>();

    /** Vrai si le tuner a bien donné ce nom pour cette fréquence (à la casse, aux espaces et aux signes près). */
    static boolean heardFor(int channel, String name) {
        String n;
        synchronized (heardNames) { n = heardNames.get(khz(channel)); }
        return sameName(n, name);
    }

    private static final Pattern NON_ALNUM = Pattern.compile("[^\\p{L}\\p{N}]");
    private static final Pattern KEY_PATTERN = Pattern.compile("[A-Z]{2}_[0-9A-F]{4}");
    private static final Pattern ISO_PATTERN = Pattern.compile("[A-Z]{2}");

    static boolean sameName(String a, String b) {
        if (a == null || b == null) return false;
        String x = NON_ALNUM.matcher(a).replaceAll("").toUpperCase(Locale.ROOT), y = NON_ALNUM.matcher(b).replaceAll("").toUpperCase(Locale.ROOT);
        return !x.isEmpty() && x.equals(y);
    }

    private static String psOf(Object info) throws Exception {
        Object ps = Reflect.call(info, "getPsName");
        return ps instanceof char[] ? Rds.decode(new String((char[]) ps)).replace('\0', ' ').trim() : ps == null ? "" : ps.toString().trim();
    }

    /** Nom RDS reçu dans le même message que le code PI : le seul nom sûr d'une station (voir « lien par le nom »). */
    private static void named(final Context c, final int khz, final int pi, final String name) {
        if (!validPi(pi) || name.isEmpty()) return;
        Run.main.post(new Runnable() {
            @Override public void run() {
                try {
                    String cc = country(c);
                    if (cc != null) rememberName(c, cacheKey(cc, pi), name, khz);
                } catch (Throwable t) { Log.w(TAG, "logo FM (nom) : " + t); }
            }
        });
    }
    private static boolean piMissingLogged;

    /**
     * onProgramInfoChanged : RadioManager.ProgramInfo. Certaines stations (Radio Classique, nom RDS qui défile) ne
     * donnent jamais de MainInfo ; leur code PI n'arrive que dans les métadonnées du programme (RDS_PI). Celles que le
     * tuner relève de lui-même en DAB+ y donnent aussi leur nom (RDS_PS).
     */
    public static void program(Context c, Object info) {
        try {
            init(c);
            if (info == null) return;
            Object ch = info.getClass().getMethod("getChannel").invoke(info);
            Object md = info.getClass().getMethod("getMetadata").invoke(info);
            if (!(ch instanceof Number) || md == null) return;
            int f = ((Number) ch).intValue();
            if (!fmBand(khz(f))) return;
            Object pi = md.getClass().getMethod("getInt", String.class).invoke(md, "android.hardware.radio.metadata.RDS_PI");
            if (!(pi instanceof Number) || !rds(c, f, ((Number) pi).intValue())) return;
            Object ps = md.getClass().getMethod("getString", String.class).invoke(md, "android.hardware.radio.metadata.RDS_PS");
            if (ps != null) named(c, khz(f), ((Number) pi).intValue(), Rds.decode(ps.toString()).replace('\0', ' ').trim());
        } catch (Throwable ignored) { }
    }

    /** Code PI reçu pour une fréquence ; faux s'il n'est pas le sien (écho du DAB+). */
    static boolean rds(final Context c, final int frequency, final int pi) {
        try {
            final int khz = khz(frequency);
            if (!validPi(pi) || khz <= 0) return true;
            boolean dab = band(c) == 4 || DabFollow.starting();
            if (dab && khz == lastFm(c) && DabFollow.recent(pi)) return false;
            synchronized (livePi) { livePi.put(khz, pi); liveAt.put(khz, Follow.now()); }
            Follow.heard(khz, pi);   // favori FM choisi dans une autre ville : est-ce sa station ? (MG4Radio #33)
            if (dab) overheard(c, khz, pi);
            Run.main.post(new Runnable() {
                @Override public void run() { onStation(c, khz, pi); }
            });
        } catch (Throwable t) { Log.w(TAG, "logo FM (RDS) : " + t); }
        return true;
    }

    /*
     * Écho du DAB+ (relevé du 12/12/2026) : en DAB+, le tuner donne pour la dernière fréquence FM écoutée le code de la station
     * DAB+ du moment (105.9, vraiment F215, donnée FE10). Gardé, il enverrait la bascule et les favoris sur une autre station.
     * Une à deux secondes après l'accord DAB+, la radio est encore notée en FM : même filtre (DabFollow.starting).
     */

    /** Stations FM que le tuner relève de lui-même en DAB+ (kHz → code), en attente d'être rangées. */
    private static final Map<Integer, Integer> overheard = new HashMap<>();

    /** Il en donne une quinzaine en 40 ms : elles sont rangées ensemble, en une écriture. */
    private static void overheard(final Context c, int khz, int pi) {
        synchronized (overheard) {
            boolean waiting = !overheard.isEmpty();
            overheard.put(khz, pi);
            if (waiting) return;
        }
        Run.main.postDelayed(new Runnable() {
            @Override public void run() {
                Map<Integer, Integer> all;
                synchronized (overheard) { all = new HashMap<>(overheard); overheard.clear(); }
                try { rememberAll(c, country(c), all, minute()); }
                catch (Throwable t) { Log.w(TAG, "logo FM (stations relevées en DAB+) : " + t); }
            }
        }, SETTLE_MS);
    }

    /** Codes de plusieurs fréquences, sans logo cherché : l'index est écrit une fois s'il change, l'heure d'écoute aux mêmes conditions que d'habitude. */
    static void rememberAll(Context c, String cc, Map<Integer, Integer> codes, long nowMin) {
        if (cc == null || codes.isEmpty()) return;
        Follow.learn(c);
        synchronized (FmLogo.class) {
            Map<Integer, String> m = index(c);
            boolean changed = false;
            for (Map.Entry<Integer, Integer> e : codes.entrySet()) {
                String key = cacheKey(cc, e.getValue());
                changed |= !key.equals(m.put(e.getKey(), key));
            }
            if (changed) { writeIndex(c, m); stamp.incrementAndGet(); }
            heardAt(c, codes.keySet(), nowMin);
        }
    }

    /**
     * toSetSessionMetadataTitle, juste avant build() : ajoute le logo s'il est celui de la fréquence écoutée.
     * Au changement de fréquence la radio repasse ici : le logo de la station d'avant n'est jamais repris.
     */
    public static void meta(Context svc, MediaMetadata.Builder b) {
        try {
            service = new WeakReference<>(svc);
            init(svc);
            int khz = currentKhz(svc);
            Bitmap known = khz > 0 ? forChannel(svc, khz) : null;   // logo déjà trouvé sur cette fréquence : tout de suite
            boolean tuned;
            synchronized (FmLogo.class) {
                if (khz <= 0) { shown = null; shownKhz = 0; return; }
                tuned = khz != shownKhz;
                if (tuned) { shown = known; shownKhz = khz; }
                if (shown != null) b.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, shown).putString(KIND_KEY, "logo");
            }
            // Station déjà identifiée mais encore sans logo (téléchargement raté, logo ajouté depuis) : nouvel essai
            // sans attendre le tuner, qui ne renvoie pas toujours le code en revenant sur une fréquence.
            if (tuned && known == null) {
                String key;
                synchronized (FmLogo.class) { key = index(svc).get(khz); }
                final int pi = piOf(key);
                final int k = khz;
                final Context app = svc;
                if (pi > 0) Run.main.post(new Runnable() {
                    @Override public void run() { wantKhz = 0; onStation(app, k, pi); }
                });
            }
        } catch (Throwable t) { Log.w(TAG, "logo FM (session) : " + t); }
    }

    // ── Réglages de MG4Dash (plan commun, section 9) ─────────────────────────

    static final String ENABLED_KEY = "mg4dash_fm_logos";
    static final String CACHE_KEY = "radiodash_fm_logo_cache";
    static final String CLEAR_KEY = "mg4dash_fm_logo_clear";

    private static final Object initLock = new Object();
    private static volatile boolean inited;

    /** Une fois par démarrage de la radio : taille du cache publiée si absente, demande d'effacement suivie. */
    private static void init(Context ctx) {
        if (inited || ctx == null) return;
        synchronized (initLock) {
            if (inited) return;
            final Context c = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
            try { Reception.watch(c); } catch (Throwable ignored) {}
            try {
                if (Settings.Global.getString(c.getContentResolver(), CACHE_KEY) == null) publishCache(c);
                c.getContentResolver().registerContentObserver(Settings.Global.getUriFor(CLEAR_KEY), false,
                        new android.database.ContentObserver(Run.main) {
                            @Override public void onChange(boolean self) { checkClear(c); }
                        });
                c.getContentResolver().registerContentObserver(Settings.Global.getUriFor(COUNTRY_KEY), false,
                        new android.database.ContentObserver(Run.main) {
                            @Override public void onChange(boolean self) {
                                synchronized (countryLock) {
                                    cachedCountry = null;
                                    countryGen++;
                                }
                            }
                        });
                synchronized (countryLock) {
                    countryObserved = true;
                    cachedCountry = null;
                    countryGen++;
                }
                Run.main.post(new Runnable() { @Override public void run() { checkClear(c); } });
            } catch (Throwable t) { Log.w(TAG, "logo FM (réglages) : " + t); }
            inited = true;
        }
    }

    /** Bouton « Tout effacer » de MG4Dash : chaque nouvelle valeur de la clé vide le cache une fois. */
    private static void checkClear(final Context c) {
        try {
            final String asked = Settings.Global.getString(c.getContentResolver(), CLEAR_KEY);
            final File done = new File(c.getFilesDir(), "fm_logos_cleared");
            if (!needsClear(asked, readText(done))) return;
            // Sur le fil réseau : un téléchargement en cours finit avant, rien n'est récrit après l'effacement
            Run.net.execute(new Runnable() {
                @Override public void run() {
                    wipe(dir(c));
                    synchronized (FmLogo.class) { index = new HashMap<>(); names = new HashMap<>(); namesByBrand = null; }
                    Run.memory.evictAll();
                    synchronized (askedSids) { askedSids.clear(); }
                    try (FileOutputStream o = new FileOutputStream(done)) { o.write(asked.trim().getBytes(StandardCharsets.UTF_8)); }
                    catch (Throwable t) { Log.w(TAG, "logo FM (effacement) : " + t); }
                    stamp.incrementAndGet();
                    publishCache(c);
                    Run.main.post(new Runnable() {
                        @Override public void run() {
                            int khz;
                            synchronized (FmLogo.class) { khz = shownKhz; }
                            clear(khz);
                            // La station écoutée peut être cherchée de nouveau (si le téléchargement est permis)
                            int k = wantKhz, p = wantPi;
                            wantKhz = 0;
                            Context r = radio.get();
                            if (r != null && k > 0 && validPi(p)) onStation(r, k, p);
                        }
                    });
                }
            });
        } catch (Throwable t) { Log.w(TAG, "logo FM (effacement) : " + t); }
    }

    private static void publishCache(Context c) {
        try {
            String now = cacheValue(dir(c));
            if (!now.equals(Settings.Global.getString(c.getContentResolver(), CACHE_KEY)))
                Settings.Global.putString(c.getContentResolver(), CACHE_KEY, now);
        } catch (Throwable ignored) { }
    }

    /** Absent, vide ou « 1 » : permis. Seul « 0 » coupe. */
    static boolean allowed(String v) { return v == null || !v.trim().equals("0"); }

    /** « nombre;octets » des logos gardés (ni empreintes, ni échecs, ni index). */
    static String cacheValue(File d) {
        int n = 0;
        long bytes = 0;
        File[] fs = d.listFiles();
        if (fs != null) for (File f : fs) if (f.isFile() && f.getName().endsWith(".png")) { n++; bytes += f.length(); }
        return n + ";" + bytes;
    }

    /** Vrai si MG4Dash a demandé un effacement pas encore fait (valeur nouvelle de la clé). */
    static boolean needsClear(String asked, String done) {
        if (asked == null || asked.trim().isEmpty()) return false;
        return done == null || !asked.trim().equals(done.trim());
    }

    /** Vide tout le cache : logos, empreintes, échecs et index. */
    static void wipe(File d) {
        File[] fs = d.listFiles();
        if (fs != null) for (File f : fs) f.delete();
    }

    // ── Suivi de la station ──────────────────────────────────────────────────

    private static void onStation(Context c, int khz, int pi) {
        radio = new WeakReference<>(c);
        int cur = currentKhz(c);
        if (cur > 0 && cur != khz) return;   // reste de la station d'avant
        // Une lecture valide suffit : le tuner n'en envoie qu'une par station tant que le nom ne change pas (vu sur
        // la voiture : NRJ, Europe 2). Un PI différent reçu ensuite sur la même fréquence relance l'attente.
        if (khz == wantKhz && pi == wantPi) return;
        wantKhz = khz;
        wantPi = pi;
        final int gen = ++generation;
        Run.main.removeCallbacksAndMessages(TOKEN);
        Run.main.postAtTime(new Runnable() {
            @Override public void run() { if (gen == generation) lookup(gen); }
        }, TOKEN, android.os.SystemClock.uptimeMillis() + SETTLE_MS);
    }

    private static final Object TOKEN = new Object();

    private static void lookup(final int gen) {
        final Context c = radio.get();
        if (c == null) return;
        final int khz = wantKhz, pi = wantPi;
        final String cc = country(c);
        if (cc == null) { Log.i(TAG, "logo FM : pays de réception inconnu"); return; }
        final String key = cacheKey(cc, pi);
        Bitmap b = Run.memory.get(key);
        if (b == null) {
            File f = new File(dir(c), key + ".png");
            if (f.isFile()) {
                b = BitmapFactory.decodeFile(f.getPath());
                if (b != null) putMemory(key, b);
            }
        }
        // Cette fréquence portait une autre station (autre région) : son logo ne reste pas affiché. Le code de la
        // station est retenu même sans logo : le tuner ne le redonne pas toujours en revenant sur la fréquence.
        String before;
        synchronized (FmLogo.class) { before = index(c).get(khz); }
        if (before != null && !before.equals(key)) Follow.learn(c);
        if (forget(c, khz, key)) clear(khz);
        remember(c, khz, key);
        heardAt(c, Collections.singleton(khz), minute());
        final File miss = new File(dir(c), key + ".nologo");   // « .none » et « .miss » : anciens échecs (avant les SVG, ou réseau raté compté à tort), ignorés
        if (b != null) {
            show(gen, khz, b);
            // Déjà là : jamais retéléchargé, sauf une fois par mois au cas où il aurait changé (en tâche de fond)
            final File f = new File(dir(c), key + ".png");
            final long had = f.lastModified();
            if (!stale(had, System.currentTimeMillis()) || !online(c)) return;
            f.setLastModified(System.currentTimeMillis());   // pas de nouvel essai avant un mois, même en cas d'échec
            Run.net.execute(new Runnable() {
                @Override public void run() {
                    // L'ancien logo reste tant qu'un nouveau n'est pas arrivé entier ; inchangé sur le serveur (304) : rien n'est téléchargé
                    netError = false;
                    byte[] png = null;
                    String[] tag = parseTag(readText(new File(dir(c), key + ".etag")));
                    if (tag != null) {
                        // Même adresse, avec l'empreinte reçue la dernière fois : « 304 » = inchangé, rien n'est téléchargé
                        ifNoneMatch = tag[1];
                        try { png = fetch(tag[0]); } finally { ifNoneMatch = null; }
                        if (unchanged || netError) return;
                    }
                    if (png == null) png = find(c, cc, khz, pi);
                    final Bitmap bmp = png == null ? null : square(decode(png));
                    if (bmp == null) return;
                    store(c, key, bmp, miss);
                    putMemory(key, bmp);
                    stamp.incrementAndGet();
                    Run.main.post(new Runnable() { @Override public void run() { if (fresh(gen, generation)) show(gen, khz, bmp); } });
                }
            });
            return;
        }
        if (missed(c, miss)) { note(c, khz, pi, "miss"); return; }
        if (!online(c)) return;
        Run.net.execute(new Runnable() {
            @Override public void run() {
                netError = false;
                byte[] png = find(c, cc, khz, pi);
                Bitmap bmp = png == null ? null : square(decode(png));
                // Téléchargement raté (réseau faible, délai dépassé) : pas un « sans logo », on réessaiera au prochain passage
                if (bmp == null && netError) { note(c, khz, pi, "net"); return; }
                store(c, key, bmp, miss);
                note(c, khz, pi, bmp == null ? "none" : "ok");
                if (bmp == null) { Log.i(TAG, "logo FM " + key + " : aucun"); return; }
                putMemory(key, bmp);
                stamp.incrementAndGet();
                final Bitmap fb = bmp;
                Run.main.post(new Runnable() { @Override public void run() { show(gen, khz, fb); } });
            }
        });
    }

    /** Logo publié seulement si la station n'a pas changé depuis la demande. */
    private static void show(int gen, int khz, Bitmap b) {
        if (!fresh(gen, generation)) { Log.i(TAG, "logo FM arrivé après un changement de station : ignoré"); return; }
        synchronized (FmLogo.class) {
            if (shown == b && shownKhz == khz) return;   // déjà publié au changement de fréquence (logo connu)
            shown = b; shownKhz = khz;
        }
        Context svc = service.get();
        if (svc == null) return;
        try {
            if (currentKhz(svc) != khz) return;
            MediaSession s = session(svc);
            if (s == null) return;
            MediaMetadata now = new MediaController(svc, s.getSessionToken()).getMetadata();
            MediaMetadata.Builder mb = now == null ? new MediaMetadata.Builder() : new MediaMetadata.Builder(now);
            s.setMetadata(mb.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, b).putString(KIND_KEY, "logo").build());
            Log.i(TAG, "logo FM publié pour " + khz + " kHz");
        } catch (Throwable t) { Log.w(TAG, "logo FM (publication) : " + t); }
    }

    static boolean fresh(int requestGen, int currentGen) { return requestGen == currentGen; }

    static final long REFRESH_MS = 30L * 24 * 3600 * 1000;

    /** Logo du cache à revérifier : plus d'un mois (une horloge revenue en arrière ne déclenche rien). */
    static boolean stale(long savedAt, long now) { return savedAt > 0 && now - savedAt > REFRESH_MS; }

    /** Retire de la session et du lecteur le logo affiché pour cette fréquence. */
    private static void clear(int khz) {
        synchronized (FmLogo.class) { if (shownKhz != khz || shown == null) return; shown = null; }
        Context svc = service.get();
        if (svc == null) return;
        try {
            MediaSession s = session(svc);
            MediaMetadata now = s == null ? null : new MediaController(svc, s.getSessionToken()).getMetadata();
            if (now == null) return;
            MediaMetadata.Builder mb = new MediaMetadata.Builder();
            for (String k : new String[]{MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_ARTIST})
                if (now.getString(k) != null) mb.putString(k, now.getString(k));
            s.setMetadata(mb.build());
        } catch (Throwable t) { Log.w(TAG, "logo FM (retrait) : " + t); }
    }

    // ── Stations DAB+ : la même base que la FM ───────────────────────────────

    /**
     * Code de station d'un service DAB+ (SId audio, 16 bits) : le même que le PI de la station en FM quand elle y est
     * aussi diffusée, donc le même fichier de la collection et la même entrée du cache. 0 si ce n'est pas un tel code.
     */
    static int sidCode(long sid) {
        if (sid <= 0 || sid > 0xFFFFFFL) return 0;   // SId de données sur 32 bits : pas une station de radio
        int code = (int) (sid & 0xFFFF);             // un éventuel ECC devant (E1 F201) est retiré
        return validPi(code) ? code : 0;
    }

    /** Recherches DAB+ déjà lancées (clé du cache → heure) : une par station, nouvel essai au plus tôt 10 min après. */
    private static final Map<String, Long> askedSids = new HashMap<>();
    static final long ASK_AGAIN_MS = 10 * 60 * 1000L;

    static boolean askNow(Long last, long now) { return last == null || now - last >= ASK_AGAIN_MS || now < last; }

    /** Logo du cache pour une station DAB+, sans réseau ; null s'il n'y est pas. */
    static Bitmap forSid(Context c, long sid) {
        try {
            String key = sidKey(c, sid);
            if (key == null) return null;
            Bitmap b = Run.memory.get(key);
            if (b != null) return b;
            b = BitmapFactory.decodeFile(new File(dir(c), key + ".png").getPath());
            if (b != null) putMemory(key, b);
            return b;
        } catch (Throwable t) { return null; }
    }

    /** Variante mémoire seule (0 décodage disque sur le fil UI). */
    static Bitmap forSidCached(Context c, long sid) {
        try {
            String key = sidKey(c, sid);
            return key == null ? null : Run.memory.get(key);
        } catch (Throwable t) { return null; }
    }

    /** Variante mémoire seule pour le logo du réseau (0 décodage disque sur le fil UI). */
    static Bitmap forNetworkCached(Context c, long sid) {
        try {
            String key = country(c) == null ? null : networkLink(c, sid);
            return key == null ? null : Run.memory.get(key);
        } catch (Throwable t) { return null; }
    }

    /** Vrai si le logo de cette station DAB+ est dans le cache (sans le lire : pour l'empreinte de la liste). */
    static boolean hasSid(Context c, long sid) {
        try { return sidKey(c, sid) != null; } catch (Throwable t) { return false; }
    }

    /**
     * Entrée du cache qui porte le logo d'une station DAB+ : sous son propre code, sinon celle de la même station
     * en FM, reliée par le nom (voir link). null si aucune n'est là.
     */
    private static String sidKey(Context c, long sid) {
        String cc = country(c);
        if (cc == null) return null;
        int pi = sidCode(sid);
        if (pi != 0) {
            String key = cacheKey(cc, pi);
            if (Run.memory.get(key) != null || onDisk(c, key)) return key;
        }
        return link(c, sid);
    }

    // ── Même station en DAB+ sous un autre code qu'en FM : lien par le nom ───
    // Vu sur la voiture d'essai (12/12/2026) : RTL et RFI ont le même code en DAB+ et en FM, mais EUROPE 2 (F20E en
    // DAB+, F2E2 en FM) et RTL2 (F2F6, F215) non, et la collection ne connaît que les codes FM.
    // Le nom FM vient du message RDS qui porte aussi le code PI (named), pas du nom gardé par fréquence : celui-ci
    // peut rester d'une autre station (favori 100.3 nommé « EUROPE 2 » avec le logo NRJ : EUROPE 2 en DAB+ prenait
    // le logo NRJ).

    /**
     * Réseaux français dont le code FM a été relevé avec leur nom, sur la même voiture : leur logo est trouvé sans attendre
     * qu'ils aient été écoutés en FM.
     */
    private static final Map<String, String> MEASURED = new HashMap<>();
    private static final Map<String, Set<String>> MEASURED_BY_BRAND = new HashMap<>();
    static {
        String[] m = {"F211", "RTL", "F215", "RTL2", "F216", "RMC", "F217", "FUN RADIO", "F21D", "OUI FM", "F220", "NRJ",
                "F221", "RADIO CLASSIQUE", "F224", "CHERIE FM", "F225", "M RADIO", "F2E2", "EUROPE 2"};
        for (int i = 0; i < m.length; i += 2) {
            String key = "FR_" + m[i], val = m[i + 1];
            MEASURED.put(key, val);
            String b = brand(val);
            if (!b.isEmpty()) {
                Set<String> ks = MEASURED_BY_BRAND.get(b);
                if (ks == null) MEASURED_BY_BRAND.put(b, ks = new HashSet<>());
                ks.add(key);
            }
        }
    }

    /** Une station DAB+ vue (liste des stations, station écoutée) : les marques qui la relient à la FM. */
    private static final class Dab {
        final String name, multiplex, brand;
        /** Marques de son réseau si son nom porte celui d'une ville, la plus sûre d'abord (LocalName). */
        final List<String> networks;
        Dab(String name, String multiplex) {
            this.name = name;
            this.multiplex = multiplex;
            brand = brand(name);
            networks = LocalName.prefixes(name);
            String network = LocalName.network(name, multiplex);
            networks.remove(network);
            if (!network.isEmpty()) networks.add(0, network);
        }
    }

    private static final Map<Long, Dab> dabStations = new HashMap<>();

    /** La liste et le lecteur donnent le nom du service DAB+ et de son multiplex : ce sont eux qui relient à la FM quand le code diffère. */
    static void label(long sid, String name, String multiplex) {
        if (sid <= 0 || name == null) return;
        String mux = multiplex == null ? "" : multiplex;
        synchronized (dabStations) {
            Dab d = dabStations.get(sid);
            if (d == null || !d.name.equals(name) || !d.multiplex.equals(mux)) dabStations.put(sid, new Dab(name, mux));
        }
    }

    private static Dab dab(long sid) { synchronized (dabStations) { return dabStations.get(sid); } }

    /** Logo de la station FM du même nom, null s'il n'est pas dans le cache. */
    private static String link(Context c, long sid) {
        Dab d = dab(sid);
        return d == null ? null : links(c).logo(c, d.brand);
    }

    /** Station qui porte le nom d'une ville : logo de la station FM de son réseau (« NRJ PARIS » : NRJ), null s'il n'est pas dans le cache. */
    private static String networkLink(Context c, long sid) {
        Dab d = dab(sid);
        if (d != null) for (String b : d.networks) {
            String key = links(c).logo(c, b);
            if (key != null) return key;
        }
        return null;
    }

    /** Logo du réseau d'une station DAB+, sans réseau mobile ; null s'il n'est pas là. */
    static Bitmap forNetwork(Context c, long sid) {
        try {
            String key = country(c) == null ? null : networkLink(c, sid);
            return key == null ? null : cached(c, key);
        } catch (Throwable t) { return null; }
    }

    static boolean hasNetwork(Context c, long sid) {
        try { return country(c) != null && networkLink(c, sid) != null; } catch (Throwable t) { return false; }
    }

    /** Stations FM dont le nom est connu, et leurs logos déjà cherchés par marque ; refait quand le cache ou un nom change, et toutes les minutes. */
    private static final class Links {
        final int of = stamp.get();
        final long at = android.os.SystemClock.elapsedRealtime();
        /** Entrée du cache → nom : celui que la voiture a reçu, sinon celui relevé (MEASURED). */
        final Map<String, String> names;
        private final Map<String, List<String>> byBrand = new HashMap<>();
        /** Marque → entrée du cache qui a son logo, "" si aucune. */
        private final Map<String, String> found = new HashMap<>();

        Links(Context c) {
            synchronized (FmLogo.class) { names = new HashMap<>(names(c)); }
            String cc = country(c) + "_";
            for (Map.Entry<String, String> e : MEASURED.entrySet()) {
                String key = e.getKey(), had = names.get(key);
                if (key.startsWith(cc) && (!Stations.dabNamed(had) || wrongName(key, had, MEASURED))) names.put(key, e.getValue());
            }
            for (String key : new java.util.TreeSet<>(names.keySet())) {
                String b = brand(names.get(key));
                List<String> same = byBrand.get(b);
                if (same == null) byBrand.put(b, same = new ArrayList<>());
                same.add(key);
            }
        }

        /** Codes FM (entrées du cache) des stations de cette marque, dans l'ordre. */
        List<String> codes(String brand) {
            List<String> same = brand.isEmpty() ? null : byBrand.get(brand);
            return same == null ? Collections.<String>emptyList() : same;
        }

        synchronized String logo(Context c, String brand) {
            String known = found.get(brand);
            if (known == null) {
                Map<String, Long> sizes = new HashMap<>();
                for (String key : codes(brand)) if (onDisk(c, key)) sizes.put(key, new File(dir(c), key + ".png").length());
                String key = linkedKey(brand, names, sizes);
                found.put(brand, known = key == null ? "" : key);
            }
            return known.isEmpty() ? null : known;
        }
    }

    private static volatile Links links;
    static final long LINK_TTL_MS = 60_000L;

    private static Links links(Context c) {
        Links l = links;
        long now = android.os.SystemClock.elapsedRealtime();
        if (l == null || l.of != stamp.get() || now - l.at > LINK_TTL_MS || now < l.at) links = l = new Links(c);
        return l;
    }

    /**
     * Nom d'une station ramené à sa marque, pour comparer un service DAB+ et une station FM : majuscules, sans
     * accents, espaces ni signes, sans « DAB » ou « DAB+ » final, sans « FM » final (« CHERIE FM » en DAB+,
     * « CHERIEFM » en RDS). "" si ce qui reste fait moins de 3 caractères : trop court pour relier sans risque.
     */
    static String brand(String name) { return brandOf(words(name)); }

    static String brandOf(List<String> words) {
        StringBuilder sb = new StringBuilder();
        for (String w : words) sb.append(w);
        String out = sb.toString();
        if (out.endsWith("FM") && out.length() >= 5) out = out.substring(0, out.length() - 2);
        return out.length() >= 3 ? out : "";
    }

    /** Mots d'un nom de station : majuscules et chiffres, sans accents ni signes, sans « DAB » ou « DAB+ » final. */
    static List<String> words(String name) {
        List<String> words = new ArrayList<>();
        if (name == null) return words;
        String s = java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD).toUpperCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i <= s.length(); i++) {
            char ch = i < s.length() ? s.charAt(i) : ' ';
            if ((ch >= 'A' && ch <= 'Z') || (ch >= '0' && ch <= '9')) { sb.append(ch); continue; }
            if (Character.getType(ch) == Character.NON_SPACING_MARK) continue;   // accent détaché de sa lettre
            if (sb.length() > 0) { words.add(sb.toString()); sb.setLength(0); }
        }
        while (words.size() > 1 && words.get(words.size() - 1).equals("DAB")) words.remove(words.size() - 1);
        return words;
    }

    /**
     * Entrée du cache de la station FM qui porte exactement ce nom (même marque, voir brand) et dont le logo est là
     * (logoSizes : entrée → taille du fichier) ; null sinon. Seulement l'égalité, pas de début de nom. Si plusieurs
     * stations FM portent ce nom avec des logos différents, aucune n'est prise : mieux vaut pas de logo que celui d'une
     * autre station. Même logo, ou antennes régionales de la même station (codes voisins) : le premier code.
     */
    static String linkedKey(String dabName, Map<String, String> fmNames, Map<String, Long> logoSizes) {
        String b = brand(dabName);
        if (b.isEmpty() || fmNames == null || logoSizes == null) return null;
        String found = null;
        long size = -1;
        for (String key : new java.util.TreeSet<>(fmNames.keySet())) {
            Long len = logoSizes.get(key);
            if (len == null || !b.equals(brand(fmNames.get(key)))) continue;
            if (found == null) { found = key; size = len; }
            else if (len != size && Follow.match(piOf(found), piOf(key)) == Follow.OTHER) return null;
        }
        return found;
    }

    /**
     * Fréquence FM (kHz) de la même station qu'un service DAB+, pour la bascule DAB+ → FM (DabFallback) : même code,
     * sinon même nom, sinon nom de son réseau si elle porte celui d'une ville (« NRJ PARIS » : NRJ), parmi les fréquences
     * déjà entendues avec leur code (index). 0 si aucune n'est connue.
     */
    static int fmKhz(Context c, long sid, String dabName, String multiplex, int preferKhz) {
        try {
            String cc = country(c);
            if (cc == null) return 0;
            Map<Integer, String> idx;
            synchronized (FmLogo.class) { idx = new HashMap<>(index(c)); }
            Map<String, String> fm = links(c).names;
            Map<Integer, Long> heard = heardMinutes(c);
            int code = sidCode(sid);
            int khz = DabFallback.fallbackKhz(code == 0 ? null : cacheKey(cc, code), brand(dabName), idx, fm, heard, preferKhz);
            return khz > 0 ? khz : DabFallback.fallbackKhz(null, LocalName.core(dabName, multiplex), idx, fm, heard, preferKhz);
        } catch (Throwable t) { return 0; }
    }

    /**
     * Vrai si le nom affiché pour une fréquence FM est celui d'une autre station : le tuner l'a donné pour un autre
     * code PI, et pas pour celui de cette fréquence. La case montre alors sa fréquence en attendant son vrai nom.
     */
    static boolean misnamed(Context c, int channel, String name) {
        try {
            if (c == null || brand(name).isEmpty()) return false;
            if (heardFor(channel, name)) return false;   // le tuner vient de donner ce nom pour cette fréquence
            synchronized (FmLogo.class) { return wrongName(index(c).get(khz(channel)), name, names(c)); }
        } catch (Throwable t) { return false; }
    }

    /** Faux si ce nom est connu comme celui d'une autre station que celle de ce code PI. */
    static boolean nameSuits(Context c, int pi, String name) {
        try {
            String cc = country(c);
            if (cc == null || brand(name).isEmpty()) return true;
            synchronized (FmLogo.class) { return !wrongName(cacheKey(cc, pi), name, names(c)); }
        } catch (Throwable t) { return true; }
    }

    /** Nom RDS reçu avec ce code PI, vide s'il n'est pas connu. */
    static String nameOf(Context c, int pi) {
        try {
            String cc = country(c);
            if (cc == null) return "";
            synchronized (FmLogo.class) { String n = names(c).get(cacheKey(cc, pi)); return n == null ? "" : n; }
        } catch (Throwable t) { return ""; }
    }

    static boolean wrongName(String key, String name, Map<String, String> fmNames) {
        String b = brand(name);
        // Fréquence sans code connu (aucun RDS reçu, comme NRJ 100.3 dans un parking couvert) : le nom d'une station connue
        // ailleurs n'est pas le sien non plus, tant que le tuner ne l'a pas donné pour elle
        if (b.isEmpty() || fmNames == null) return false;
        Set<String> indexed = fmNames == MEASURED ? MEASURED_BY_BRAND.get(b)
                : fmNames == names ? namesByBrand(fmNames).get(b) : null;
        if (fmNames == MEASURED || fmNames == names) {
            return indexed != null && !indexed.isEmpty() && (key == null || !indexed.contains(key));
        }
        boolean other = false;
        for (Map.Entry<String, String> e : fmNames.entrySet()) {
            if (!b.equals(brand(e.getValue()))) continue;
            if (e.getKey().equals(key)) return false;   // c'est bien le nom de cette station
            other = true;
        }
        return other;
    }

    private static Map<String, Set<String>> namesByBrand;
    private static Map<String, Set<String>> namesByBrand(Map<String, String> fmNames) {
        if (namesByBrand == null) {
            Map<String, Set<String>> m = new HashMap<>();
            for (Map.Entry<String, String> e : fmNames.entrySet()) {
                String b = brand(e.getValue());
                if (b.isEmpty()) continue;
                Set<String> ks = m.get(b);
                if (ks == null) m.put(b, ks = new HashSet<>());
                ks.add(e.getKey());
            }
            namesByBrand = m;
        }
        return namesByBrand;
    }

    /** Entrée du cache → nom RDS reçu avec ce code PI ; "" : perdu par une version d'avant la 1.6.6. Fichier « names ». */
    private static Map<String, String> names;
    /** Noms qui n'ont pas encore duré assez pour être gardés (entrée du cache → nom). */
    private static final Map<String, NewName> newNames = new HashMap<>();
    /** Noms gardés puis remplacés, par station depuis le démarrage : au plus NAME_CHANGES_MAX. */
    private static final Map<String, Integer> nameChanges = new HashMap<>();
    static final int NAME_CHANGES_MAX = 3;
    /** Temps au bout duquel un nom est sûr. */
    static final long NAME_LASTS_MS = 30_000;
    /** Dernière station nommée : son nom renvoyé juste après sous un autre code est un reste, pas le nom de la suivante. */
    private static String prevKey, prevBrand;
    private static boolean savingNames;

    private static final class NewName {
        final String name;
        final long at;
        NewName(String name, long at) { this.name = name; this.at = at; }
    }

    private static synchronized Map<String, String> names(Context c) {
        if (names == null) { names = parseNames(readText(new File(dir(c), "names"))); namesByBrand = null; }
        return names;
    }

    static Map<String, String> parseNames(String text) {
        Map<String, String> m = new HashMap<>();
        if (text != null) for (String line : text.split("\n")) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String key = line.substring(0, eq).trim();
            if (KEY_PATTERN.matcher(key).matches()) m.put(key, line.substring(eq + 1).trim());
        }
        return m;
    }

    static final int IGNORE = 0, KEEP = 1, WAIT = 2;

    /**
     * Que faire d'un nom reçu pour une station. Quand la réception est mauvaise, le tuner en donne un abîmé, une seule fois
     * tant qu'il ne change pas (relevé du 12/12/2026 sur NRJ : « HQJ » pendant 7 s, « J J » pendant 72 s). Le nom d'une
     * station DAB+ (dab ; keptDab pour celui déjà gardé) est donc pris tout de suite, et un autre ne le remplace plus : le
     * DAB+ n'abîme pas les noms. Tout autre nom doit durer : ni un nom abîmé, ni les mots d'un nom qui défile ne durent.
     */
    static int nameAction(String name, String kept, boolean dab, boolean keptDab) {
        String b = brand(name);
        if (b.isEmpty() || b.equals(brand(kept)) || keptDab && !dab) return IGNORE;
        return dab && !keptDab ? KEEP : WAIT;
    }

    /** Nom reçu avec le code d'une station, sur la fréquence khz. */
    private static synchronized void rememberName(final Context c, final String key, final String name, final int khz) {
        String b = brand(name), kept = names(c).get(key);
        boolean on = khz == currentKhz(c);
        if (on && !b.isEmpty()) {
            if (b.equals(prevBrand) && Follow.match(piOf(prevKey), piOf(key)) == Follow.OTHER) return;
            prevKey = key;
            prevBrand = b;
        }
        boolean keptDab = Stations.dabNamed(kept);
        int action = nameAction(name, kept, Stations.dabNamed(name), keptDab);
        if (action == KEEP) keepName(c, key, name);
        if (action != WAIT) { newNames.remove(key); return; }
        NewName had = newNames.get(key);
        long now = android.os.SystemClock.elapsedRealtime();
        final NewName n = had != null && b.equals(brand(had.name)) ? had : new NewName(name, now);
        newNames.put(key, n);
        long left = n.at + NAME_LASTS_MS - now;
        if (left <= 0) lasted(c, key, n);
        // Il ne sera pas redonné tant qu'il ne change pas. À la place de celui d'une station DAB+, il doit pourtant être reçu deux fois
        else if (on && !keptDab) Run.main.postDelayed(new Runnable() {
            @Override public void run() {
                synchronized (FmLogo.class) { if (newNames.get(key) == n && khz == currentKhz(c)) lasted(c, key, n); }
            }
        }, left);
    }

    private static void lasted(Context c, String key, NewName n) {
        newNames.remove(key);
        if (!brand(names(c).get(key)).isEmpty()) {
            Integer changes = nameChanges.get(key);
            if (changes != null && changes >= NAME_CHANGES_MAX) return;
            nameChanges.put(key, changes == null ? 1 : changes + 1);
        }
        keepName(c, key, n.name);
    }

    /** En DAB+, une quinzaine de noms arrivent ensemble : ils sont écrits en une fois. */
    private static void keepName(final Context c, String key, String name) {
        names(c).put(key, name);
        namesByBrand = null;
        stamp.incrementAndGet();   // les liens DAB+ sont refaits
        if (savingNames) return;
        savingNames = true;
        Run.main.postDelayed(new Runnable() { @Override public void run() { writeNames(c); } }, SETTLE_MS);
    }

    private static synchronized void writeNames(Context c) {
        savingNames = false;
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : names(c).entrySet()) sb.append(e.getKey()).append('=').append(e.getValue()).append('\n');
        try (FileOutputStream o = new FileOutputStream(new File(dir(c), "names"))) {
            o.write(sb.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Throwable t) { Log.w(TAG, "logo FM (noms) : " + t); }
    }

    /** Présence du fichier, retenue par un seul list() du dossier jusqu'au prochain changement du cache. */
    private static boolean onDisk(Context c, String key) {
        synchronized (diskPngs) {
            int cur = stamp.get();
            if (seenStamp != cur) {
                diskPngs.clear();
                String[] list = dir(c).list();
                if (list != null) for (String name : list) {
                    if (name.endsWith(".png")) diskPngs.add(name.substring(0, name.length() - 4));
                }
                seenStamp = cur;
            }
            return !key.isEmpty() && diskPngs.contains(key);
        }
    }
    private static final Set<String> diskPngs = new HashSet<>();
    private static int seenStamp = -1;

    /** Vrai si cette image est un logo téléchargé (fond transparent), pas une image diffusée par la station. */
    static boolean isLogo(Bitmap b) {
        if (b == null) return false;
        synchronized (logoBitmaps) { return logoBitmaps.containsKey(b); }
    }

    /**
     * Station DAB+ : cherche son logo dans la collection, en tâche de fond, une station après l'autre : sous son propre
     * code, sinon sous celui de la station FM du même nom ; et, si elle ne diffuse pas de logo non plus (network), sous
     * celui de son réseau. Rien si le téléchargement est coupé, ou pour un code déjà cherché sans succès (missed). À
     * l'arrivée, la liste et la session média se mettent à jour.
     */
    static void wantSid(final Context ctx, final long sid, boolean network) {
        try {
            if (ctx == null || sid <= 0) return;
            final Context c = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
            init(c);
            final String cc = country(c);
            if (cc == null) return;
            final int pi = sidCode(sid);
            final List<String> keys = new ArrayList<>();
            long now = android.os.SystemClock.elapsedRealtime();
            synchronized (askedSids) {
                for (String key : wanted(c, cc, sid, network)) {
                    if (!askNow(askedSids.get(key), now)) continue;
                    askedSids.put(key, now);
                    keys.add(key);
                }
            }
            if (keys.isEmpty()) return;
            Run.net.execute(new Runnable() {
                @Override public void run() {
                    try {
                        for (String key : keys) {
                            if (onDisk(c, key)) return;
                            boolean found = fetchLogo(c, key, pi != 0 && key.equals(cacheKey(cc, pi)));
                            if (found) Run.main.post(new Runnable() { @Override public void run() { Art.logoArrived(sid); } });
                            if (found || netError) return;   // réseau raté : nouvel essai plus tard
                        }
                    } catch (Throwable t) { Log.w(TAG, "logo DAB+ : " + t); }
                }
            });
        } catch (Throwable t) { Log.w(TAG, "logo DAB+ : " + t); }
    }

    /** Codes (entrées du cache) sous lesquels chercher le logo d'une station DAB+, dans l'ordre. */
    static List<String> wanted(Context c, String cc, long sid, boolean network) {
        List<String> keys = new ArrayList<>();
        if (sidCode(sid) != 0) keys.add(cacheKey(cc, sidCode(sid)));
        Dab d = dab(sid);
        if (d == null) return keys;
        List<String> brands = new ArrayList<>(Collections.singletonList(d.brand));
        if (network) brands.addAll(d.networks);
        for (String b : brands) for (String key : links(c).codes(b)) if (!keys.contains(key)) keys.add(key);
        return keys;
    }

    /** Sur le fil réseau : le logo de ce code, pris dans la collection ; vrai s'il est arrivé. */
    private static boolean fetchLogo(Context c, String key, boolean own) {
        netError = false;
        File none = new File(dir(c), key + ".nologo");
        // Code d'une station FM : l'échec est noté à part, l'écouter en FM permet encore de le chercher par RadioDNS
        File miss = own ? none : new File(dir(c), key + ".nodab");
        if (missed(c, none) || missed(c, miss) || !online(c)) return false;
        byte[] png = find(c, key.substring(0, 2), 0, piOf(key));
        Bitmap bmp = png == null ? null : square(decode(png));
        if (bmp == null && netError) return false;
        store(c, key, bmp, miss);
        if (bmp == null) return false;
        putMemory(key, bmp);
        stamp.incrementAndGet();
        return true;
    }

    /** Vrai si ce logo a été cherché sans succès depuis moins de 14 jours, et depuis la dernière mise à jour de Radio Dash. */
    private static boolean missed(Context c, File miss) {
        long at = miss.lastModified();
        if (at == 0 || System.currentTimeMillis() - at >= MISS_TTL) return false;
        try { return at >= c.getPackageManager().getPackageInfo(c.getPackageName(), 0).lastUpdateTime; } catch (Throwable t) { return true; }
    }

    // ── Affichage dans Radio Dash ────────────────────────────────────────────

    /** Lecteur FM : le logo de la fréquence écoutée, sinon null. */
    static Bitmap shown(Context c) {
        int khz = currentKhz(c);
        if (khz <= 0) return null;
        synchronized (FmLogo.class) { if (khz == shownKhz) return shown; }
        return forChannel(c, khz);
    }

    /** Case d'une station FM (fréquence du tuner) : son logo s'il est déjà dans le cache, sans réseau. */
    static Bitmap forChannel(Context c, int channel) {
        try {
            String key;
            synchronized (FmLogo.class) { key = index(c).get(khz(channel)); }
            return key == null ? null : cached(c, key);
        } catch (Throwable t) { return null; }
    }

    /** Case d'un favori FM : le logo de sa station, d'après son code PI ; seulement s'il est déjà dans le cache. */
    static Bitmap forCode(Context c, int pi) {
        try {
            String cc = country(c);
            return cc == null || !validPi(pi) ? null : cached(c, cacheKey(cc, pi));
        } catch (Throwable t) { return null; }
    }

    interface Ready { void onReady(Bitmap b); }

    /** Variante mémoire seule (0 décodage disque sur le fil UI). */
    static Bitmap forChannelCached(Context c, int channel) {
        try {
            String key;
            synchronized (FmLogo.class) { key = index(c).get(khz(channel)); }
            return key == null ? null : Run.memory.get(key);
        } catch (Throwable t) { return null; }
    }

    /** Variante mémoire seule (0 décodage disque sur le fil UI). */
    static Bitmap forCodeCached(Context c, int pi) {
        try {
            String cc = country(c);
            return cc == null || !validPi(pi) ? null : Run.memory.get(cacheKey(cc, pi));
        } catch (Throwable t) { return null; }
    }

    /** Vrai si le logo de cette station FM est sur disque (décodage asynchrone utile). */
    static boolean hasFmLogo(Context c, int ch, int pi, boolean other) {
        try {
            if (!other) {
                String key;
                synchronized (FmLogo.class) { key = index(c).get(khz(ch)); }
                if (key != null && (Run.memory.get(key) != null || onDisk(c, key))) return true;
            }
            if (pi > 0) {
                String cc = country(c);
                if (cc != null && validPi(pi)) {
                    String key = cacheKey(cc, pi);
                    return Run.memory.get(key) != null || onDisk(c, key);
                }
            }
            return false;
        } catch (Throwable t) { return false; }
    }

    /** Décode un logo FM hors fil principal puis appelle cb sur le fil principal. */
    static void decodeFmAsync(final Context c, final int ch, final int pi, final boolean other, final Ready cb) {
        if (c == null || cb == null) return;
        final Context app = c.getApplicationContext() != null ? c.getApplicationContext() : c;
        Art.IO.execute(new Runnable() {
            @Override public void run() {
                Bitmap b = other ? null : forChannel(app, ch);
                if (b == null && pi > 0) b = forCode(app, pi);
                final Bitmap out = b;
                if (out != null) Run.main.post(new Runnable() {
                    @Override public void run() { cb.onReady(out); }
                });
            }
        });
    }

    private static Bitmap cached(Context c, String key) {
        Bitmap b = Run.memory.get(key);
        if (b != null || !onDisk(c, key)) return b;
        b = BitmapFactory.decodeFile(new File(dir(c), key + ".png").getPath());
        if (b != null) putMemory(key, b);
        return b;
    }

    /** Change quand un logo arrive : les cases FM sont redessinées. */
    static int stamp() { return stamp.get(); }
    private static final java.util.concurrent.atomic.AtomicInteger stamp = new java.util.concurrent.atomic.AtomicInteger();

    /** Fréquence (kHz) → logo du cache : une ligne « 104300=FR_F211 » par station déjà trouvée. */
    private static Map<Integer, String> index;

    private static synchronized Map<Integer, String> index(Context c) {
        if (index == null) index = parseIndex(readText(new File(dir(c), "index")));
        return index;
    }

    /** Fréquence (kHz) → dernier code PI reçu sur elle, pour les favoris (Follow) ; refait quand l'index change, jamais modifié. */
    static Map<Integer, Integer> codes(Context c) {
        try {
            synchronized (FmLogo.class) {
                Map<Integer, String> idx = index(c);
                int curStamp = stamp.get();
                if (codes == null || codesOf != idx || codesStamp != curStamp) {
                    Map<Integer, Integer> m = new HashMap<>();
                    for (Map.Entry<Integer, String> e : idx.entrySet()) {
                        int pi = piOf(e.getValue());
                        if (pi > 0) m.put(e.getKey(), pi);
                    }
                    codes = m;
                    codesOf = idx;
                    codesStamp = curStamp;
                }
                return codes;
            }
        } catch (Throwable t) { return new HashMap<>(); }
    }
    private static Map<Integer, Integer> codes;
    private static Map<Integer, String> codesOf;
    private static int codesStamp;

    /**
     * Fréquence (kHz) → dernière réception de son code, en minutes : la plus récente est essayée d'abord (Follow, DabFallback).
     * Celles gardées ne sont écrites que de temps en temps ; celles reçues depuis le démarrage sont connues à la minute.
     */
    static Map<Integer, Long> heardMinutes(Context c) {
        try {
            Map<Integer, Long> m;
            synchronized (FmLogo.class) { m = new HashMap<>(heardAt(c)); }
            long now = minute(), t = Follow.now();
            synchronized (livePi) {
                for (Map.Entry<Integer, Long> e : liveAt.entrySet()) {
                    long at = now - (t - e.getValue()) / 60_000;
                    Long had = m.get(e.getKey());
                    if (had == null || at > had) m.put(e.getKey(), at);
                }
            }
            return m;
        } catch (Throwable t) { return new HashMap<>(); }
    }

    /** Fréquence FM écoutée (kHz) ; -1 hors FM, ou inconnue. */
    static int listening(Context c) { return currentKhz(c); }

    /** Adresse et empreinte d'un logo gardé, sur deux lignes ; null si l'une manque (alors recherche complète). */
    static String tagLine(String url, String etag) {
        if (url == null || etag == null || etag.trim().isEmpty() || etag.indexOf('\n') >= 0 || etag.indexOf('\r') >= 0) return null;
        return url + "\n" + etag.trim();
    }

    static String[] parseTag(String text) {
        if (text == null) return null;
        String[] p = text.split("\n");
        if (p.length != 2 || !p[0].startsWith("https://") || p[1].trim().isEmpty()) return null;
        return new String[]{p[0].trim(), p[1].trim()};
    }

    /** Bande FM (kHz) : le PI d'un programme n'est lu que là. */
    static boolean fmBand(int khz) { return khz >= 64_000 && khz <= 108_000; }

    /** Code PI d'une entrée de l'index (« FR_F21D » → 0xF21D), 0 si illisible. */
    static int piOf(String key) {
        if (key == null || !KEY_PATTERN.matcher(key).matches()) return 0;
        return Integer.parseInt(key.substring(3), 16);
    }

    static Map<Integer, String> parseIndex(String text) {
        Map<Integer, String> m = new HashMap<>();
        for (String line : text.split("\n")) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String key = line.substring(eq + 1).trim();
            if (!KEY_PATTERN.matcher(key).matches()) continue;
            try { m.put(Integer.parseInt(line.substring(0, eq).trim()), key); } catch (NumberFormatException ignored) {}
        }
        return m;
    }

    /** Écrit seulement si la fréquence change de logo : une écriture par nouvelle station, pas à chaque écoute. */
    private static synchronized void remember(Context c, int khz, String key) {
        Map<Integer, String> m = index(c);
        if (key.equals(m.get(khz))) return;
        m.put(khz, key);
        writeIndex(c, m);
        stamp.incrementAndGet();
    }

    /** Oublie le logo d'une fréquence s'il n'est pas celui de la station reçue ; true s'il y en avait un autre. */
    private static synchronized boolean forget(Context c, int khz, String key) {
        Map<Integer, String> m = index(c);
        String had = m.get(khz);
        if (had == null || had.equals(key)) return false;
        m.remove(khz);
        writeIndex(c, m);
        stamp.incrementAndGet();
        return true;
    }

    /**
     * Fréquence (kHz) → dernière écoute avec son code (minutes depuis 1970) : la bascule DAB+ → FM prend, pour une
     * station nationale, la fréquence entendue en dernier, donc celle de la région où l'on roule.
     */
    private static Map<Integer, Long> heardAt;
    /** Une écriture au plus par fréquence toutes les 6 h : assez pour suivre un changement de région. */
    static final long SEEN_WRITE_MIN = 6 * 60;

    private static synchronized Map<Integer, Long> heardAt(Context c) {
        if (heardAt == null) heardAt = parseSeen(readText(new File(dir(c), "seen")));
        return heardAt;
    }

    static Map<Integer, Long> parseSeen(String text) {
        Map<Integer, Long> m = new HashMap<>();
        for (String line : text.split("\n")) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            try { m.put(Integer.parseInt(line.substring(0, eq).trim()), Long.parseLong(line.substring(eq + 1).trim())); }
            catch (NumberFormatException ignored) {}
        }
        return m;
    }

    /** Retour sur une fréquence après en avoir écouté une autre : noté si la dernière note a 10 min ou plus. */
    static final long SEEN_SWITCH_MIN = 10;

    /**
     * Vrai s'il faut écrire : fréquence jamais notée, notée il y a 6 h ou plus, ou une autre fréquence notée depuis
     * (aller-retour A → B → A : sans cela, B resterait la plus récente pendant 6 h). Pas plus d'une fois toutes les
     * 10 min, pour qu'un va-et-vient entre deux stations n'écrive pas à chaque fois.
     */
    static boolean seenWorthWriting(Long had, long newestOther, long nowMin) {
        if (had == null || nowMin - had >= SEEN_WRITE_MIN) return true;
        return newestOther > had && nowMin - had >= SEEN_SWITCH_MIN;
    }

    /** Heure des réceptions gardées, en minutes ; avancée dans les tests. */
    private static long minute() { return System.currentTimeMillis() / 60_000 + minutesAhead; }
    static long minutesAhead;

    /** Fréquences reçues ensemble : une écriture au plus. */
    private static synchronized void heardAt(Context c, Set<Integer> heard, long nowMin) {
        Map<Integer, Long> m = heardAt(c);
        Set<Integer> worth = new HashSet<>();
        for (int khz : heard) {
            long newestOther = Long.MIN_VALUE;
            for (Map.Entry<Integer, Long> e : m.entrySet())
                if (e.getKey() != khz && e.getValue() > newestOther) newestOther = e.getValue();
            if (seenWorthWriting(m.get(khz), newestOther, nowMin)) worth.add(khz);
        }
        if (worth.isEmpty()) return;
        for (int khz : worth) m.put(khz, nowMin);
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Integer, Long> e : m.entrySet()) sb.append(e.getKey()).append('=').append(e.getValue()).append('\n');
        try (FileOutputStream o = new FileOutputStream(new File(dir(c), "seen"))) {
            o.write(sb.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Throwable t) { Log.w(TAG, "logo FM (écoutes) : " + t); }
    }

    private static void writeIndex(Context c, Map<Integer, String> m) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Integer, String> e : m.entrySet()) sb.append(e.getKey()).append('=').append(e.getValue()).append('\n');
        try (FileOutputStream o = new FileOutputStream(new File(dir(c), "index"))) {
            o.write(sb.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Throwable t) { Log.w(TAG, "logo FM (index) : " + t); }
    }

    private static String readText(File f) {
        try { return new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8); }
        catch (Throwable t) { return ""; }
    }

    // ── Recherche ────────────────────────────────────────────────────────────

    private static byte[] find(Context c, String cc, int khz, int pi) {
        for (String u : fmdxUrls(cc, pi)) {
            byte[] b = fetch(u);
            if (b != null) { Log.i(TAG, "logo FM : " + u); return b; }
        }
        // Nommé « PI_NOM.png » dans la collection (Portugal : 8201_RTPANTENA1.png, MG4Dash #210) : pris dans la liste
        // du dossier du pays, lue au plus une fois par jour
        for (String u : namedUrls(cc, pi)) {
            byte[] b = fetch(u);
            if (b != null) { Log.i(TAG, "logo FM : " + u); return b; }
        }
        foundUrl = foundTag = null;
        if (khz <= 0) return null;   // station DAB+ : pas de recherche RadioDNS par fréquence FM
        try {
            String host = radioDnsName(khz, pi, cc);
            if (host == null) return null;
            List<InetAddress> dns = dnsServers(c);
            String cname = Dns.cname(dns, host);
            if (cname == null) return null;
            String[] srv = Dns.srv(dns, "_radioepg._tcp." + cname);
            if (srv == null) return null;
            byte[] si = get("http://" + srv[0] + ":" + srv[1] + "/radiodns/spi/3.1/SI.xml", MAX_SI_BYTES);
            if (si == null) return null;
            String logo = logoFromSi(new String(si, StandardCharsets.UTF_8), bearer(khz, pi, cc));
            if (logo == null) return null;
            byte[] b = get(logo, MAX_LOGO_BYTES);
            if (b != null) Log.i(TAG, "logo FM (RadioDNS) : " + logo);
            return b;
        } catch (Throwable t) {
            Log.w(TAG, "logo FM (RadioDNS) : " + t);
            return null;
        }
    }

    static final int MAX_LIST_BYTES = 512 * 1024;
    static final long LIST_TTL_MS = 24 * 3600_000L;
    private static final Map<String, String> lists = new HashMap<>();
    private static final Map<String, Long> listsAt = new HashMap<>();

    /** Adresses des fichiers « PI_….png/svg/jpg » du dossier du pays (liste gardée en mémoire un jour). */
    private static List<String> namedUrls(String cc, int pi) {
        String dir = fmdxDir(cc);
        String html;
        synchronized (lists) {
            Long at = listsAt.get(dir);
            html = at != null && System.currentTimeMillis() - at < LIST_TTL_MS ? lists.get(dir) : null;
        }
        if (html == null) {
            byte[] b = get(dir, MAX_LIST_BYTES);
            if (b == null) return new ArrayList<>();
            html = new String(b, StandardCharsets.UTF_8);
            synchronized (lists) { lists.put(dir, html); listsAt.put(dir, System.currentTimeMillis()); }
        }
        return namedFiles(dir, html, pi);
    }

    private static final Pattern HREF = Pattern.compile("href=\"([^\"?#/]+)\"");

    /**
     * Page d'index du dossier (nginx autoindex : href en UTF-8 encodé en %) → adresses des fichiers « PI_NOM.ext »
     * de ce code PI, PNG d'abord, puis SVG, puis JPEG.
     */
    static List<String> namedFiles(String dirUrl, String html, int pi) {
        String prefix = piHex(pi) + "_";
        List<String> png = new ArrayList<>(), svg = new ArrayList<>(), jpg = new ArrayList<>();
        Matcher m = HREF.matcher(html == null ? "" : html);
        while (m.find()) {
            String href = m.group(1), name;
            try { name = java.net.URLDecoder.decode(href.replace("+", "%2B"), "UTF-8"); } catch (Exception e) { continue; }
            if (!name.toUpperCase(Locale.ROOT).startsWith(prefix)) continue;
            String low = name.toLowerCase(Locale.ROOT);
            String url = dirUrl + href;
            if (low.endsWith(".png")) png.add(url);
            else if (low.endsWith(".svg")) svg.add(url);
            else if (low.endsWith(".jpg") || low.endsWith(".jpeg")) jpg.add(url);
        }
        png.addAll(svg);
        png.addAll(jpg);
        return png;
    }

    /** Un logo de la collection (PNG, JPEG, WebP, ou SVG dessiné en PNG) ; retient son adresse et son empreinte (ETag). */
    static byte[] fetch(String url) {
        unchanged = false;
        foundUrl = foundTag = null;
        byte[] b = get(url, MAX_LOGO_BYTES);
        String tag = lastTag;
        if (b == null) return null;
        if (url.toLowerCase(Locale.ROOT).endsWith(".svg")) b = svgToPng(b);
        if (b == null || !isImage(b)) return null;
        foundUrl = url;
        foundTag = tag;
        return b;
    }

    private static byte[] get(String url, int max) {
        lastTag = null;
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(url).openConnection();
            h.setConnectTimeout(TIMEOUT_MS);
            h.setReadTimeout(TIMEOUT_MS);
            h.setRequestProperty("User-Agent", "RadioDash");
            if (ifNoneMatch != null) h.setRequestProperty("If-None-Match", ifNoneMatch);
            int code = h.getResponseCode();
            if (code == 304) { unchanged = true; return null; }
            if (code != 200) { if (!definitive(code)) netError = true; return null; }
            if (h.getContentLength() > max) return null;
            lastTag = h.getHeaderField("ETag");
            InputStream in = h.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                if (out.size() + n > max) return null;
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } catch (Throwable t) {
            netError = true;
            return null;
        } finally {
            if (h != null) h.disconnect();
        }
    }

    /** Vrai si un téléchargement de la recherche en cours a échoué sans réponse nette du serveur (fil réseau unique). */
    private static volatile boolean netError;
    /** Vérification mensuelle : empreinte (ETag) du logo gardé, renvoyée au serveur pour ne rien télécharger s'il n'a pas changé. */
    private static volatile String ifNoneMatch, lastTag, foundUrl, foundTag;
    private static volatile boolean unchanged;

    /** Dernières recherches (fréquence, code PI, résultat), lisibles par « settings get global » : seul moyen de voir le PI reçu. */
    private static void note(Context c, int khz, int pi, String result) {
        try {
            String old = Settings.Global.getString(c.getContentResolver(), TRACE_KEY);
            String now = trace(old, khz, pi, result);
            if (!now.equals(old)) Settings.Global.putString(c.getContentResolver(), TRACE_KEY, now);
        } catch (Throwable ignored) { }
    }

    // ── Règles (testées) ─────────────────────────────────────────────────────

    static final String TRACE_KEY = "radiodash_fm_logo_trace";
    static final int TRACE_MAX = 12;

    /** Réponse nette du serveur : le fichier n'existe pas. Tout le reste (5xx, 429, redirection ratée) se réessaie. */
    static boolean definitive(int httpCode) { return httpCode == 404 || httpCode == 410 || httpCode == 403; }

    /** Trace courte, la plus récente en tête ; une entrée déjà présente n'est pas réécrite (pas d'écriture inutile). */
    static String trace(String old, int khz, int pi, String result) {
        String e = khz + ":" + String.format(Locale.ROOT, "%04X", pi & 0xFFFF) + ":" + result;
        String prefix = khz + ":";
        StringBuilder sb = new StringBuilder(e);
        int n = 1;
        if (old != null) for (String o : old.split(",")) {
            if (o.isEmpty()) continue;
            if (o.equals(e)) return old;
            if (o.startsWith(prefix)) continue;
            if (n++ >= TRACE_MAX) break;
            sb.append(',').append(o);
        }
        return sb.toString();
    }

    /** Fréquence du tuner en kHz, qu'elle vienne en kHz (98200), en 10 kHz (9820) ou en Hz. */
    static int khz(int f) {
        if (f >= 64_000_000) return f / 1000;
        if (f >= 64_000) return f;
        if (f >= 6_400) return f * 10;
        return -1;
    }

    static boolean validPi(int pi) { return pi > 0 && pi < 0xFFFF && (pi & 0xFFFF) == pi && (pi >> 12) != 0; }

    static String piHex(int pi) { return String.format(Locale.ROOT, "%04X", pi); }

    static String cacheKey(String cc, int pi) { return cc + "_" + piHex(pi); }

    /** Dernier code PI donné par le tuner pour chaque fréquence, depuis le démarrage (aussitôt, sans attendre l'index), et son heure. */
    private static final Map<Integer, Integer> livePi = new HashMap<>();
    private static final Map<Integer, Long> liveAt = new HashMap<>();

    /** Code donné par le tuner pour cette fréquence depuis le démarrage, 0 sinon (il ne le répète pas toujours). */
    static int livePi(int khz) {
        Integer p;
        synchronized (livePi) { p = livePi.get(khz); }
        return p == null ? 0 : p;
    }

    /** Temps écoulé depuis ce code (ms), -1 sans code. */
    static long liveAge(int khz) {
        Long at;
        synchronized (livePi) { at = liveAt.get(khz); }
        return at == null ? -1 : Math.max(0, Follow.now() - at);
    }

    /** Tests : tout ce qui est tenu en mémoire sur les stations est oublié, comme au démarrage de la radio. */
    static synchronized void reset() {
        resetGen++;
        index = null;
        names = null;
        namesByBrand = null;
        heardAt = null;
        codes = null;
        nameChanges.clear();
        newNames.clear();
        prevKey = prevBrand = null;
        savingNames = false;
        synchronized (dabStations) { dabStations.clear(); }
        links = null;
        synchronized (diskPngs) { diskPngs.clear(); seenStamp = -1; stamp.incrementAndGet(); }
        synchronized (logoBitmaps) { logoBitmaps.clear(); }
        synchronized (countryLock) {
            countryGen++;
            cachedCountry = null;
        }
        wantKhz = wantPi = heardKhz = 0;
        synchronized (livePi) { livePi.clear(); liveAt.clear(); }
        synchronized (heardNames) { heardNames.clear(); }
        synchronized (overheard) { overheard.clear(); }
    }

    /** Code PI d'une fréquence (hex), entendu depuis le démarrage, sinon celui de l'index ; null si inconnu. */
    static String stationOf(Context c, int khz) {
        Integer p;
        synchronized (livePi) { p = livePi.get(khz); }
        if (p != null) return piHex(p);
        String key;
        synchronized (FmLogo.class) { key = index(c).get(khz); }
        return piOfKey(key);
    }

    /** « FR_F211 » → « F211 ». */
    static String piOfKey(String key) {
        if (key == null) return null;
        int u = key.lastIndexOf('_');
        String pi = u < 0 ? key : key.substring(u + 1);
        return pi.isEmpty() ? null : pi.toUpperCase(Locale.ROOT);
    }

    /** 1 même station (même code PI), 0 autre station, -1 pas encore su. */
    static int sameStation(String piA, String piB) {
        if (piA == null || piB == null) return -1;
        return piA.equalsIgnoreCase(piB) ? 1 : 0;
    }

    /**
     * Adresse dans la collection FM-DX : dossiers en codes ITU (F, D, HOL, BEL…), vérifié le 11/12/2026 ; un pays
     * absent de la table est essayé sous son code ISO.
     */
    static List<String> fmdxUrls(String cc, int pi) {
        List<String> out = new ArrayList<>();
        // PNG d'abord ; quelques stations n'ont que le SVG (Europe 1, Europe 2) ou, plus rarement, un JPEG
        for (String ext : new String[]{".png", ".svg", ".jpg"}) out.add(fmdxDir(cc) + piHex(pi) + ext);
        return out;
    }

    /** Dossier du pays dans la collection, avec la barre finale (sa page d'index liste les fichiers). */
    static String fmdxDir(String cc) {
        String itu = ITU.get(cc);
        return "https://tef.noobish.eu/logos/" + (itu == null ? cc : itu) + "/";
    }

    /** Nom RadioDNS : 09820.f201.fe1.fm.radiodns.org (fréquence en 10 kHz, PI, premier chiffre du PI + ECC). */
    static String radioDnsName(int khz, int pi, String cc) {
        String gcc = gcc(pi, cc);
        if (gcc == null) return null;
        return String.format(Locale.ROOT, "%05d", khz / 10) + "." + piHex(pi).toLowerCase(Locale.ROOT) + "." + gcc + ".fm.radiodns.org";
    }

    static String bearer(int khz, int pi, String cc) {
        return "fm:" + gcc(pi, cc) + "." + piHex(pi).toLowerCase(Locale.ROOT) + "." + String.format(Locale.ROOT, "%05d", khz / 10);
    }

    static String gcc(int pi, String cc) {
        String ecc = ECC.get(cc);
        return ecc == null ? null : Integer.toHexString(pi >> 12) + ecc;
    }

    private static final Pattern SERVICE = Pattern.compile("<service[\\s>].*?</service>", Pattern.DOTALL);
    private static final Pattern BEARER = Pattern.compile("<bearer\\b[^>]*\\bid=\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern MEDIA = Pattern.compile("<multimedia\\b[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern ATTR = Pattern.compile("(\\w+)=\"([^\"]*)\"");

    /**
     * Dans un SI.xml (RadioDNS SPI), l'adresse du logo carré de la station qui porte ce bearer (la fréquence peut y
     * être « * ») : le plus petit d'au moins 320 px, sinon le plus grand.
     */
    static String logoFromSi(String xml, String bearer) {
        String any = bearer.substring(0, bearer.lastIndexOf('.') + 1) + "*";
        Matcher s = SERVICE.matcher(xml);
        while (s.find()) {
            String svc = s.group();
            boolean match = false;
            Matcher b = BEARER.matcher(svc);
            while (b.find() && !match) {
                String id = b.group(1).trim().toLowerCase(Locale.ROOT);
                match = id.equals(bearer) || id.equals(any);
            }
            if (!match) continue;
            String best = null;
            int bestSide = 0;
            Matcher m = MEDIA.matcher(svc);
            while (m.find()) {
                Map<String, String> a = new HashMap<>();
                Matcher at = ATTR.matcher(m.group());
                while (at.find()) a.put(at.group(1), at.group(2));
                String url = a.get("url");
                if (url == null || !url.startsWith("http")) continue;
                String type = a.get("type");
                int w = num(a.get("width")), h = num(a.get("height"));
                boolean square = "logo_colour_square".equals(type) || (w > 0 && w == h);
                if (!square || url.toLowerCase(Locale.ROOT).endsWith(".svg")) continue;
                int side = w > 0 ? w : 32;
                boolean better = best == null
                        || (side >= MAX_SIDE && (bestSide < MAX_SIDE || side < bestSide))
                        || (side < MAX_SIDE && bestSide < MAX_SIDE && side > bestSide);
                if (better) { best = url.replace("&amp;", "&"); bestSide = side; }
            }
            if (best != null) return best;
        }
        return null;
    }

    private static int num(String s) {
        try { return s == null ? 0 : Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return 0; }
    }

    static boolean isJpeg(byte[] b) { return b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8; }

    static boolean isWebp(byte[] b) {
        return b.length > 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
    }

    /**
     * Image qu'Android sait lire, reconnue à ses premiers octets et pas à son nom : dans la collection, F835.png
     * (VIRGIN RADIO) est un WebP (vérifié le 22/12/2026) ; refusé, il laissait la station sans logo.
     */
    static boolean isImage(byte[] b) { return isPng(b) || isJpeg(b) || isWebp(b); }

    /** Logo SVG dessiné en PNG (320 px au plus grand côté, fond transparent) ; null si le SVG n'est pas compris. */
    private static byte[] svgToPng(byte[] svg) {
        try {
            Svg s = Svg.parse(new String(svg, StandardCharsets.UTF_8));
            if (s == null) return null;
            float k = MAX_SIDE / Math.max(s.width, s.height);
            int w = Math.max(1, Math.round(s.width * k)), h = Math.max(1, Math.round(s.height * k));
            if (w < 16 || h < 16) return null;
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(b);
            cv.scale(k, k);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            for (Svg.Shape sh : s.shapes) {
                android.graphics.Path path = new android.graphics.Path();
                path.setFillType(sh.evenOdd ? android.graphics.Path.FillType.EVEN_ODD : android.graphics.Path.FillType.WINDING);
                for (float[] o : sh.ops) {
                    switch ((int) o[0]) {
                        case 0: path.moveTo(o[1], o[2]); break;
                        case 1: path.lineTo(o[1], o[2]); break;
                        case 2: path.cubicTo(o[1], o[2], o[3], o[4], o[5], o[6]); break;
                        default: path.close();
                    }
                }
                paint.setColor(sh.color);
                cv.drawPath(path, paint);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
            return out.toByteArray();
        } catch (Throwable t) {
            Log.w(TAG, "logo FM (SVG) : " + t);
            return null;
        }
    }

    static boolean isPng(byte[] b) {
        return b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
    }

    private static final Object countryLock = new Object();
    private static volatile boolean countryObserved;
    private static int countryGen;
    private static volatile String cachedCountry;

    /** Pays de réception : MG4Dash (mis en cache via ContentObserver quand défini), sinon le réseau mobile. */
    static String country(Context c) {
        int gen;
        boolean observed;
        synchronized (countryLock) {
            if (countryObserved && cachedCountry != null) return cachedCountry;
            observed = countryObserved;
            gen = countryGen;
        }
        String v = null;
        try { v = Settings.Global.getString(c.getContentResolver(), COUNTRY_KEY); } catch (Throwable ignored) {}
        v = iso(v);
        if (v != null) {
            synchronized (countryLock) {
                if (observed && countryObserved && countryGen == gen) cachedCountry = v;
            }
            return v;
        }
        // Fallback réseau mobile non observé : ne jamais figer null ni un pays mobile définitivement
        synchronized (countryLock) {
            if (countryGen == gen) cachedCountry = null;
        }
        try {
            TelephonyManager t = (TelephonyManager) c.getSystemService(Context.TELEPHONY_SERVICE);
            if (t != null) v = iso(t.getNetworkCountryIso());
        } catch (Throwable ignored) {}
        return v;
    }

    static String iso(String v) {
        if (v == null) return null;
        v = v.trim().toUpperCase(Locale.ROOT);
        return ISO_PATTERN.matcher(v).matches() ? v : null;
    }

    // ── Image ────────────────────────────────────────────────────────────────

    /** Décodage borné : une grande image est lue réduite, pour ne jamais tenir des dizaines de Mo en mémoire. */
    private static Bitmap decode(byte[] b) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(b, 0, b.length, o);
        o.inSampleSize = sample(o.outWidth, o.outHeight);
        o.inJustDecodeBounds = false;
        return BitmapFactory.decodeByteArray(b, 0, b.length, o);
    }

    /** Réduction à la lecture (puissance de 2) qui garde au moins deux fois la taille finale. */
    static int sample(int w, int h) {
        int n = 1;
        while (Math.max(w, h) / (n * 2) >= MAX_SIDE * 2) n *= 2;
        return n;
    }

    /** Logo entier, centré dans un carré transparent de 320 px au plus (contrat avec MG4Dash). */
    private static Bitmap square(Bitmap b) {
        if (b == null || b.getWidth() < 16 || b.getHeight() < 16) return null;
        int side = Math.min(MAX_SIDE, Math.max(b.getWidth(), b.getHeight()));
        float k = (float) side / Math.max(b.getWidth(), b.getHeight());
        int w = Math.max(1, Math.round(b.getWidth() * k)), h = Math.max(1, Math.round(b.getHeight() * k));
        Bitmap out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        new Canvas(out).drawBitmap(b, null, new Rect((side - w) / 2, (side - h) / 2, (side - w) / 2 + w, (side - h) / 2 + h),
                new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
        return out;
    }

    // ── Cache sur la mémoire ─────────────────────────────────────────────────

    private static File dir(Context c) {
        File d = new File(c.getFilesDir(), "fm_logos");
        if (!d.isDirectory()) d.mkdirs();
        return d;
    }

    private static void store(Context c, String key, Bitmap b, File miss) {
        try {
            if (b == null) {
                if (!miss.createNewFile()) miss.setLastModified(System.currentTimeMillis());
                return;
            }
            File f = new File(dir(c), key + ".png");
            // Écrit à côté puis renommé : un logo déjà là n'est jamais abîmé par une écriture interrompue
            File tmp = new File(dir(c), key + ".tmp");
            boolean ok;
            try (FileOutputStream o = new FileOutputStream(tmp)) { ok = b.compress(Bitmap.CompressFormat.PNG, 100, o); }
            if (!ok || !tmp.renameTo(f)) { tmp.delete(); return; }
            File tag = new File(dir(c), key + ".etag");
            String line = tagLine(foundUrl, foundTag);
            if (line == null) tag.delete();
            else try (FileOutputStream o = new FileOutputStream(tag)) { o.write(line.getBytes(StandardCharsets.UTF_8)); }
            miss.delete();
            trim(dir(c));
            publishCache(c);
        } catch (Throwable t) { Log.w(TAG, "logo FM (cache) : " + t); }
    }

    /** Fichiers de suivi jamais retirés par le ménage du cache (petits, et la bascule DAB+ → FM s'en sert). */
    static final java.util.Set<String> KEPT = new java.util.HashSet<>(Arrays.asList("index", "names", "seen"));

    /** Cache plafonné : les logos les plus anciens partent d'abord. */
    static void trim(File d) {
        File[] fs = d.listFiles();
        if (fs == null) return;
        long total = 0;
        for (File f : fs) total += f.length();
        if (total <= CACHE_BYTES) return;
        Arrays.sort(fs, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
        for (File f : fs) {
            if (total <= CACHE_BYTES) break;
            if (KEPT.contains(f.getName())) continue;
            total -= f.length();
            f.delete();
        }
    }

    // ── Outils ───────────────────────────────────────────────────────────────

    private static boolean online(Context c) {
        try {
            // Réglage de MG4Dash « téléchargement des logos » coupé : aucune connexion, le cache reste affiché
            if (!allowed(Settings.Global.getString(c.getContentResolver(), ENABLED_KEY))) return false;
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo n = cm == null ? null : cm.getActiveNetworkInfo();
            return n != null && n.isConnected();
        } catch (Throwable t) { return false; }
    }

    private static List<InetAddress> dnsServers(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network n = cm.getActiveNetwork();
            LinkProperties lp = n == null ? null : cm.getLinkProperties(n);
            if (lp != null) return lp.getDnsServers();
        } catch (Throwable ignored) {}
        return new ArrayList<>();
    }

    /** Fréquence FM écoutée, en kHz (-1 hors FM ou inconnue). */
    private static int currentKhz(Context c) { return band(c) == 1 ? lastFm(c) : -1; }

    private static Object storage(Context c) throws Exception {
        Class<?> cls = Reflect.cls("com.saicmotor.radio.model.RadioStorage");
        Method m = Reflect.method(cls, "getInstance", Context.class);
        return m == null ? null : m.invoke(null, c.getApplicationContext());
    }

    /** Bande de la radio : 4 = DAB+, 1 = FM, 0 = AM ; -1 si elle ne se lit pas. */
    private static int band(Context c) {
        try {
            Object st = storage(c), band = Reflect.call(st, "getStoredRadioBand");
            return band instanceof Number ? ((Number) band).intValue() : -1;
        } catch (Throwable t) { return -1; }
    }

    /** Dernière fréquence FM de la radio (kHz), même si elle est maintenant sur une autre bande ; -1 si elle ne se lit pas. */
    private static int lastFm(Context c) {
        try {
            Object st = storage(c);
            Method m = st == null ? null : Reflect.method(st.getClass(), "getStoredRadioChannel", int.class);
            Object ch = m == null ? null : m.invoke(st, 1);
            return ch instanceof Number ? khz(((Number) ch).intValue()) : -1;
        } catch (Throwable t) { return -1; }
    }

    private static MediaSession session(Context svc) throws Exception {
        return (MediaSession) Reflect.fieldValue(svc, "mSession");
    }

    /** Requêtes DNS minimales (CNAME, SRV) pour RadioDNS : Android 9 n'a pas d'API pour ces types. */
    static final class Dns {
        static String cname(List<InetAddress> servers, String name) {
            byte[] r = ask(servers, name, 5);
            return r == null ? null : (String) answer(r, 5);
        }

        static String[] srv(List<InetAddress> servers, String name) {
            byte[] r = ask(servers, name, 33);
            return r == null ? null : (String[]) answer(r, 33);
        }

        private static byte[] ask(List<InetAddress> servers, String name, int type) {
            byte[] q = query(0x4d47, name, type);
            for (InetAddress s : servers) {
                try (DatagramSocket sock = new DatagramSocket()) {
                    sock.setSoTimeout(3000);
                    sock.send(new DatagramPacket(q, q.length, s, 53));
                    byte[] buf = new byte[1500];
                    DatagramPacket p = new DatagramPacket(buf, buf.length);
                    sock.receive(p);
                    return Arrays.copyOf(buf, p.getLength());
                } catch (Throwable ignored) {}
            }
            return null;
        }

        static byte[] query(int id, String name, int type) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            o.write(id >> 8); o.write(id & 0xFF);
            o.write(0x01); o.write(0x00);           // récursion demandée
            o.write(0); o.write(1);                 // une question
            for (int i = 0; i < 6; i++) o.write(0);
            for (String label : name.split("\\.")) {
                byte[] l = label.getBytes(StandardCharsets.US_ASCII);
                o.write(l.length);
                o.write(l, 0, l.length);
            }
            o.write(0);
            o.write(type >> 8); o.write(type & 0xFF);
            o.write(0); o.write(1);
            return o.toByteArray();
        }

        /** Premier enregistrement du type voulu : nom (CNAME) ou {cible, port} (SRV). */
        static Object answer(byte[] r, int type) {
            if (r.length < 12 || (r[3] & 0x0F) != 0) return null;
            int qd = u16(r, 4), an = u16(r, 6);
            int p = 12;
            for (int i = 0; i < qd; i++) p = skipName(r, p) + 4;
            for (int i = 0; i < an; i++) {
                p = skipName(r, p);
                int t = u16(r, p), len = u16(r, p + 8);
                int data = p + 10;
                if (t == type) {
                    if (type == 5) return name(r, data);
                    return new String[]{name(r, data + 6), String.valueOf(u16(r, data + 4))};
                }
                p = data + len;
            }
            return null;
        }

        private static int u16(byte[] r, int p) { return ((r[p] & 0xFF) << 8) | (r[p + 1] & 0xFF); }

        private static int skipName(byte[] r, int p) {
            while (true) {
                int l = r[p] & 0xFF;
                if (l == 0) return p + 1;
                if ((l & 0xC0) == 0xC0) return p + 2;
                p += l + 1;
            }
        }

        static String name(byte[] r, int p) {
            StringBuilder b = new StringBuilder();
            for (int hops = 0; hops < 20; ) {
                int l = r[p] & 0xFF;
                if (l == 0) break;
                if ((l & 0xC0) == 0xC0) { p = ((l & 0x3F) << 8) | (r[p + 1] & 0xFF); hops++; continue; }
                if (b.length() > 0) b.append('.');
                b.append(new String(r, p + 1, l, StandardCharsets.US_ASCII));
                p += l + 1;
            }
            return b.toString();
        }
    }

    /** Dossiers FM-DX : code ITU de chaque pays (Belgique = BEL ; B est le Brésil). */
    static final Map<String, String> ITU = new HashMap<>();
    /** Code pays étendu RDS (ECC, IEC 62106) : sert à RadioDNS. */
    static final Map<String, String> ECC = new HashMap<>();
    static {
        String[] itu = {"FR", "F", "DE", "D", "IT", "I", "ES", "E", "GB", "G", "NL", "HOL", "BE", "BEL", "CH", "SUI",
                "AT", "AUT", "PT", "POR", "LU", "LUX", "TR", "TUR", "CZ", "CZE", "PL", "POL", "SE", "S", "NO", "NOR",
                "DK", "DNK", "FI", "FIN", "IE", "IRL", "SK", "SVK", "HU", "HNG", "SI", "SVN", "HR", "HRV", "GR", "GRC",
                "RO", "ROU", "BG", "BUL", "MC", "MCO", "AD", "AND"};
        for (int i = 0; i < itu.length; i += 2) ITU.put(itu[i], itu[i + 1]);
        String[] ecc = {"DE", "e0", "IT", "e0", "BE", "e0", "AT", "e0", "HU", "e0", "MT", "e0", "AD", "e0",
                "FR", "e1", "GB", "e1", "CH", "e1", "LU", "e1", "DK", "e1", "FI", "e1", "GR", "e1", "CY", "e1",
                "RO", "e1", "BG", "e1", "SM", "e1",
                "ES", "e2", "CZ", "e2", "PL", "e2", "SK", "e2", "NO", "e2", "IS", "e2", "MC", "e2", "LT", "e2",
                "RS", "e2", "LI", "e2",
                "NL", "e3", "IE", "e3", "TR", "e3", "SE", "e3", "HR", "e3", "LV", "e3",
                "PT", "e4", "SI", "e4", "EE", "e4", "UA", "e4"};
        for (int i = 0; i < ecc.length; i += 2) ECC.put(ecc[i], ecc[i + 1]);
    }
}
