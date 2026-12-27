package app.mg4dash.radiodash;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Relevé de la réception pendant un trajet : essai pour une bascule DAB+ → FM faite par Radio Dash (MG4Radio #22).
 *
 * Android ne donne aucun niveau de réception en DAB+. Le seul signe est le journal du tuner (étiquette radio_hw_resp) :
 * toutes les 2 s en DAB+, deux trames « Respond#86 », type 09 (2 octets) et type 0c (4 octets), dont les valeurs
 * changent quand la station n'est plus reçue (09 : b3 0a reçu, b1 06 non reçu ; 0c : 64 00 00 00 reçu, 00 02 00 00 non
 * reçu ; relevés du 12/12/2026 sur SWI69). Leur sens n'est pas prouvé : le relevé garde les octets tels quels, pour
 * choisir les seuils après un vrai trajet. En FM, le niveau vient du tuner lui-même (onSignalInfoChanged).
 *
 * Éteint par défaut : rien n'est lu ni écrit. Allumé par la clé Settings.Global « radiodash_reception_log » = 1
 * (adb shell settings put global radiodash_reception_log 1). Fichier reception.csv dans le dossier externe de l'appli
 * (lisible par adb), 2 Mo au plus et un seul ancien fichier gardé, une écriture toutes les 30 s au plus. L'état est
 * publié dans « radiodash_reception_state » (« on;chemin », « off », « error;cause »).
 *
 * Lignes du fichier (heure de la voiture) :
 *   hh:mm:ss;D;station;trame 09;trame 0c;suivi   une mesure DAB+, toutes les 2 s (octets en hexadécimal)
 *   hh:mm:ss;T;kHz;ensemble;station              accord DAB+
 *   hh:mm:ss;F;valeur                            « Service Following » du tuner, quand il change
 *   hh:mm:ss;X;type;octets                       autre trame d'état DAB+, quand elle change
 *   hh:mm:ss;M;kHz;signalStrength;usn;wam        une mesure FM, toutes les 2 s
 *   hh:mm:ss;B;évènement                         bascule DAB+ → FM (DabFallback) : fm, try, fail, dab, user, nofm, here ;
 *                                                autre code d'un favori essayé (DabFollow) : code
 *
 * Le même fil de lecture donne ses mesures à la bascule DAB+ → FM (éteinte par défaut), à l'indicateur de réception du
 * lecteur DAB+ (Signal, MG4Radio #22) et aux favoris DAB+ à plusieurs codes (DabFollow, MG4Radio #33) : le journal du tuner
 * est alors lu même relevé éteint, sans rien écrire.
 */
public final class Reception {
    private static final String TAG = "RadioDash";

    static final String KEY = "radiodash_reception_log";
    static final String STATE_KEY = "radiodash_reception_state";
    static final String FILE = "reception.csv", OLD = "reception.1.csv";
    static final long FLUSH_MS = 30_000;
    static final int FLUSH_CHARS = 16 * 1024;
    static final long MAX_BYTES = 2L * 1024 * 1024;
    static final String HEADER = "# time;D;service;frame09;frame0c;following | time;T;kHz;ensemble;service"
            + " | time;F;following | time;X;type;bytes | time;M;kHz;signalStrength;usn;wam | time;B;event\n";
    private static final int RESTARTS_MAX = 5;
    static final int OPEN_TRIES = 20;
    static final long OPEN_RETRY_MS = 15_000;
    private static final String MARK = "Respond#86: ";

    private Reception() {}

    static boolean enabled(String value) { return value != null && value.trim().equals("1"); }

    // ── Trames du tuner ──────────────────────────────────────────────────────

    /**
     * Trame « Respond#86 » d'une ligne du journal : 0d 0a 86 00, longueur, type, octets, somme de contrôle (octet bas
     * de la somme de tout ce qui précède). Rend {type, octets…} ; null si la ligne n'en est pas une, ou est coupée.
     */
    private static int hexDigit(char c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'a' && c <= 'f') return c - 'a' + 10;
        if (c >= 'A' && c <= 'F') return c - 'A' + 10;
        return -1;
    }

    static int[] frame(String line) {
        if (line == null) return null;
        int at = line.indexOf(MARK);
        if (at < 0) return null;
        int pos = at + MARK.length(), n = line.length();
        int[] b = new int[64];
        int count = 0;
        while (pos < n) {
            while (pos < n && line.charAt(pos) <= ' ') pos++;
            if (pos >= n) break;
            if (pos + 2 > n) return null;
            int hi = hexDigit(line.charAt(pos)), lo = hexDigit(line.charAt(pos + 1));
            if (hi < 0 || lo < 0) return null;
            pos += 2;
            if (pos < n && line.charAt(pos) > ' ') return null;
            if (count == b.length) b = java.util.Arrays.copyOf(b, b.length * 2);
            b[count++] = (hi << 4) | lo;
        }
        if (count < 7) return null;
        if (b[0] != 0x0d || b[1] != 0x0a || b[2] != 0x86 || b[3] != 0) return null;
        int len = b[4];
        if (len < 2 || count < 5 + len) return null;
        int sum = 0;
        for (int i = 0; i < 4 + len; i++) sum += b[i];
        if ((sum & 0xff) != b[4 + len]) return null;
        int[] f = new int[len - 1];
        System.arraycopy(b, 5, f, 0, len - 1);
        return f;
    }

    /** Heure d'une ligne « logcat -v time » (« 12-12 13:44:01.232 … ») ; null si la ligne n'en porte pas. */
    static String time(String line) {
        if (line == null || line.length() < 14 || line.charAt(2) != '-' || line.charAt(5) != ' '
                || line.charAt(8) != ':' || line.charAt(11) != ':') return null;
        return line.substring(6, 14);
    }

    private static String hex(int[] f, int from, int to) {
        StringBuilder s = new StringBuilder();
        for (int i = from; i < to && i < f.length; i++) s.append(String.format(Locale.ROOT, "%02x", f[i] & 0xff));
        return s.toString();
    }

    private static long number(int[] f, int from, int to) {
        long v = 0;
        for (int i = from; i < to; i++) v = v << 8 | (f[i] & 0xff);
        return v;
    }

    /** Suite des trames → lignes du relevé. Garde la station accordée, la dernière trame 09 et le suivi de service. */
    static final class Frames {
        private String service = "", level = "", following = "";
        private final Map<Integer, String> last = new HashMap<>();

        String row(String time, int[] f) {
            if (f == null || f.length < 1 || time == null) return null;
            int type = f[0];
            String data = hex(f, 1, f.length);
            switch (type) {
                case 0x09:
                    level = data;
                    return null;
                case 0x0c: {
                    String row = time + ";D;" + service + ";" + level + ";" + data + ";" + following;
                    level = "";
                    return row;
                }
                case 0x0b:
                    if (data.equals(following)) return null;
                    following = data;
                    return time + ";F;" + data;
                case 0x01:
                    if (f.length < 11) return time + ";X;01;" + data;
                    service = String.format(Locale.ROOT, "%X", number(f, 7, 11));
                    last.clear();
                    return time + ";T;" + number(f, 1, 5) + ";" + String.format(Locale.ROOT, "%04X", number(f, 5, 7)) + ";" + service;
                case 0x05:
                    return null;   // liste des stations de l'ensemble
                default:
                    if (f.length > 9 || data.equals(last.get(type))) return null;
                    last.put(type, data);
                    return time + ";X;" + String.format(Locale.ROOT, "%02x", type) + ";" + data;
            }
        }
    }

    private static final Pattern SIGNAL = Pattern.compile("signalStrength=(-?\\d+).*?usn=(-?\\d+).*?wam=(-?\\d+)");

    /** Mesure FM : « RadioSignal [signalStrength=62, usn=7, wam=13] » → ligne M ; null si le texte n'est pas celui-là. */
    static String fmRow(String time, String station, String signal) {
        if (time == null || signal == null) return null;
        Matcher m = SIGNAL.matcher(signal);
        if (!m.find()) return null;
        return time + ";M;" + (station == null ? "" : station) + ";" + m.group(1) + ";" + m.group(2) + ";" + m.group(3);
    }

    // ── Fichier ──────────────────────────────────────────────────────────────

    /**
     * Relevé écrit par paquets : les lignes attendent en mémoire, une écriture toutes les 30 s au plus (ou 16 Ko).
     * Premier dossier de la liste où l'écriture réussit ; un dossier refusé avant toute écriture passe au suivant.
     */
    static final class Journal {
        private File[] dirs;
        private int at;
        private final StringBuilder pending = new StringBuilder();
        private long lastFlush = -1;
        int writes, failures;
        String error;

        Journal(File... dirs) { this.dirs = dirs; }

        /** Dossiers possibles, redonnés tant que rien n'a été écrit (au démarrage la carte peut ne pas être prête). */
        synchronized void dirs(File... d) {
            if (writes > 0) return;
            dirs = d;
            at = 0;
        }

        synchronized File file() { return dirs.length == 0 ? null : new File(dirs[at], FILE); }

        /** Ligne ajoutée sans écrire : le fichier n'est touché que par tick ou flush. */
        synchronized void add(String row, long now) {
            if (row == null) return;
            if (lastFlush < 0) lastFlush = now;
            if (pending.length() < 4 * FLUSH_CHARS) pending.append(row).append('\n');
        }

        synchronized void tick(long now) {
            if (pending.length() == 0) return;
            if (lastFlush < 0) lastFlush = now;
            if (now - lastFlush < FLUSH_MS && pending.length() < FLUSH_CHARS) return;
            flush();
            lastFlush = now;
        }

        synchronized boolean flush() {
            if (pending.length() == 0) return error == null;
            boolean ok = false;
            if (dirs.length == 0) { error = "no folder"; failures++; pending.setLength(0); return false; }
            while (true) {
                try {
                    write(dirs[at]);
                    writes++;
                    error = null;
                    ok = true;
                    break;
                } catch (Throwable t) {
                    error = t.getClass().getSimpleName() + " " + dirs[at];
                    if (writes == 0 && at + 1 < dirs.length) { at++; continue; }
                    failures++;
                    break;
                }
            }
            pending.setLength(0);   // une écriture ratée n'est pas retentée : le tampon ne grossit jamais
            return ok;
        }

        private void write(File dir) throws IOException {
            if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) throw new IOException("mkdirs");
            File f = new File(dir, FILE);
            if (f.length() > 0 && f.length() + pending.length() > MAX_BYTES) {
                File old = new File(dir, OLD);
                old.delete();
                if (!f.renameTo(old)) f.delete();
            }
            boolean fresh = f.length() == 0;
            try (FileOutputStream o = new FileOutputStream(f, true)) {
                if (fresh) o.write(HEADER.getBytes("UTF-8"));
                o.write(pending.toString().getBytes("UTF-8"));
            }
        }
    }

    // ── Marche ───────────────────────────────────────────────────────────────

    private static boolean watching;
    private static Context app;
    /** Non null = relevé allumé. */
    private static volatile Journal journal;
    /** Non null = lecture du journal du tuner en cours (relevé, bascule DAB+ → FM, indicateur du lecteur ou favori suivi). */
    private static volatile Object reader;
    private static Process logcat;
    /** Relevé et bascule demandés (clés à 1) ; lecteur DAB+ à l'écran (Signal) ; favori DAB+ à plusieurs codes écouté (DabFollow). */
    private static volatile boolean logOn, fallbackOn, viewing, following;

    /**
     * Une fois par démarrage de la radio : suit les deux clés. Le journal du tuner n'est lu que si le relevé, la bascule
     * DAB+ → FM (éteinte par défaut, interrupteur en DAB+), le lecteur DAB+ à l'écran (viewing) ou un favori suivi (following)
     * le demande ; le fichier n'est écrit que si le relevé est à 1.
     */
    static synchronized void watch(Context ctx) {
        if (watching || ctx == null) return;
        watching = true;
        final Context c = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        app = c;
        try {
            android.database.ContentObserver o = new android.database.ContentObserver(new Handler(Looper.getMainLooper())) {
                @Override public void onChange(boolean self) { apply(c); }
            };
            c.getContentResolver().registerContentObserver(Settings.Global.getUriFor(KEY), false, o);
            c.getContentResolver().registerContentObserver(Settings.Global.getUriFor(DabFallback.KEY), false, o);
            apply(c);
        } catch (Throwable t) { Log.w(TAG, "relevé de réception : " + t); }
    }

    private static String setting(Context c, String key) {
        try { return Settings.Global.getString(c.getContentResolver(), key); } catch (Throwable t) { return "0"; }
    }

    private static synchronized void apply(final Context c) {
        boolean log = enabled(setting(c, KEY));
        boolean fallback = DabFallback.enabled(setting(c, DabFallback.KEY));
        DabFallback.setEnabled(fallback);
        logOn = log;
        fallbackOn = fallback;
        if (log && journal == null) {
            final Journal j = new Journal();
            journal = j;
            Thread t = new Thread(new Runnable() { @Override public void run() { open(c, j); } }, "RadioDash-reception-open");
            t.setDaemon(true);
            t.start();
        } else if (!log && journal != null) {
            final Journal j = journal;
            journal = null;
            new Thread(new Runnable() {
                @Override public void run() {
                    j.flush();
                    state(c, "off");
                }
            }, "RadioDash-reception-stop").start();
        }
        reading(c);
    }

    /**
     * Lecteur DAB+ à l'écran ou non (RadioDash, à chaque rafraîchissement et à la mise en arrière-plan) : son indicateur
     * de réception lit le journal du tuner, sans rien écrire. Relevé et bascule éteints, la lecture s'arrête avec lui.
     */
    private static Handler mainHandler;
    private static final long STOP_GRACE_MS = 5_000;
    private static final Runnable stopReaderLater = new Runnable() {
        @Override public void run() {
            synchronized (Reception.class) {
                if (logOn || fallbackOn || viewing || following || reader == null) return;
                reader = null;
                Process p = logcat;
                logcat = null;
                if (p != null) try { p.destroy(); } catch (Throwable ignored) {}
            }
        }
    };

    static synchronized void viewing(boolean on) {
        if (viewing == on) return;
        viewing = on;
        if (app == null) return;
        if (on) {
            if (mainHandler != null) mainHandler.removeCallbacks(stopReaderLater);
            reading(app);
        } else if (!logOn && !fallbackOn && !following && reader != null) {
            if (mainHandler == null) mainHandler = new Handler(Looper.getMainLooper());
            mainHandler.removeCallbacks(stopReaderLater);
            mainHandler.postDelayed(stopReaderLater, STOP_GRACE_MS);
        }
    }

    /** Favori DAB+ à plusieurs codes écouté ou non (DabFollow, à chaque changement d'état) : il lui faut les mesures du tuner. */
    static synchronized void following(boolean on) {
        if (following == on) return;
        following = on;
        if (on && mainHandler != null) mainHandler.removeCallbacks(stopReaderLater);
        if (app != null) reading(app);
    }

    /** Lecture du journal du tuner lancée quand l'un des quatre la demande, arrêtée sinon. */
    private static synchronized void reading(final Context c) {
        boolean read = logOn || fallbackOn || viewing || following;
        if (read && mainHandler != null) mainHandler.removeCallbacks(stopReaderLater);
        if (read && reader == null) {
            final Object r = new Object();
            reader = r;
            Thread t = new Thread(new Runnable() { @Override public void run() { read(c, r); } }, "RadioDash-reception");
            t.setDaemon(true);
            t.start();
        } else if (!read && reader != null) {
            reader = null;
            Process p = logcat;
            logcat = null;
            if (p != null) try { p.destroy(); } catch (Throwable ignored) {}
        }
    }

    /** Dossier externe de l'appli, puis /sdcard/RadioDash : lisibles par adb. Vide si la carte n'est pas prête. */
    private static File[] dirs(Context c) {
        File own = null, shared = null;
        try { own = c.getExternalFilesDir(null); } catch (Throwable ignored) {}
        try { shared = new File(android.os.Environment.getExternalStorageDirectory(), "RadioDash"); } catch (Throwable ignored) {}
        if (own == null && shared == null) return new File[0];
        if (own == null || shared == null || own.equals(shared)) return new File[] {own != null ? own : shared};
        return new File[] {own, shared};
    }

    /**
     * Ouverture du fichier du relevé. Au démarrage de la voiture la radio peut partir avant que la carte soit prête :
     * nouvel essai toutes les 15 s pendant 5 minutes, pour qu'un trajet ne soit pas perdu.
     */
    private static void open(Context c, Journal j) {
        boolean ok = false;
        for (int tries = 0; journal == j && !ok && tries < OPEN_TRIES; tries++) {
            if (tries > 0) try { Thread.sleep(OPEN_RETRY_MS); } catch (InterruptedException e) { break; }
            j.dirs(dirs(c));
            j.add(startLine(stamp("yyyy-MM-dd HH:mm:ss"), SystemClock.elapsedRealtime(), android.os.Process.myPid()),
                    SystemClock.elapsedRealtime());
            ok = j.flush();
            if (journal == j) state(c, ok ? "on;" + j.file().getPath() : "error;" + j.error);
        }
        synchronized (Reception.class) {
            if (!ok && journal == j) journal = null;   // fichier impossible : relevé arrêté, la bascule continue
        }
    }

    /**
     * Fil de lecture du journal du tuner, relancé s'il s'arrête : toutes les 10 s, puis toutes les 5 minutes après
     * 5 arrêts rapides de suite. Il ne s'arrête jamais de lui-même tant que le relevé ou la bascule le demande :
     * sinon la bascule resterait allumée sans plus rien surveiller. Un arrêt durable est écrit dans
     * radiodash_reception_state (« error;logcat »).
     */
    private static void read(Context c, Object r) {
        Frames frames = new Frames();
        int restarts = 0;
        boolean failed = false;
        while (reader == r) {
            Process p = null;
            long began = SystemClock.elapsedRealtime();
            try {
                p = new ProcessBuilder("logcat", "-b", "main", "-v", "time", "-T", "1", "radio_hw_resp:I", "*:S")
                        .redirectErrorStream(true).start();
                synchronized (Reception.class) {
                    if (reader != r) break;
                    logcat = p;
                }
                Signal.reset(began);   // rien n'a été vu avant cette lecture : l'indicateur attend une vraie mesure
                BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream(), "ISO-8859-1"), 8192);
                String line;
                // -T 1 : la première ligne peut être une trame ancienne, rejouée ; l'indicateur ne la prend pas (une trame
                // récente ainsi laissée ne coûte que 2 s d'antenne, reset ayant ouvert le délai d'un accord)
                boolean replay = true;
                while (reader == r && (line = in.readLine()) != null) {
                    if (failed) {   // la lecture remarche : l'état « error;logcat » ne doit pas rester
                        failed = false;
                        state(c, recoveredState(journal));
                    }
                    long now = SystemClock.elapsedRealtime();
                    int[] f = frame(line);
                    Journal j = journal;
                    if (f != null) {
                        // Le tuner se recale tout seul sur une station absente : pour la bascule et l'indicateur, rien n'a changé
                        if (!DabFollow.again(f, now)) {
                            DabFallback.frame(f, now);
                            if (!replay) Signal.frame(f, now);
                        }
                        if (!replay) DabFollow.frame(f, now);
                        if (j != null) {
                            String time = time(line);
                            j.add(frames.row(time != null ? time : stamp("HH:mm:ss"), f), now);
                        }
                    }
                    if (j != null) j.tick(now);
                    replay = false;
                }
            } catch (Throwable t) {
                if (reader == r) Log.w(TAG, "relevé de réception (lecture) : " + t);
            } finally {
                if (p != null) try { p.destroy(); } catch (Throwable ignored) {}
            }
            if (reader != r) break;
            restarts = SystemClock.elapsedRealtime() - began < 60_000 ? restarts + 1 : 0;
            // Pour l'indicateur seul (relevé et bascule éteints), rien n'est écrit, pas même l'état
            if (restarts > RESTARTS_MAX && (logOn || fallbackOn)) { failed = true; state(c, "error;logcat"); }
            try { Thread.sleep(restartDelayMs(restarts)); } catch (InterruptedException e) { break; }
        }
    }

    /** État après une panne de lecture réparée : celui du relevé s'il est allumé, sinon « off ». */
    static String recoveredState(Journal j) {
        File f = j == null ? null : j.file();
        return f == null ? "off" : "on;" + f.getPath();
    }

    /** Attente avant de relancer la lecture : 10 s, puis 5 minutes après trop d'arrêts rapides de suite. */
    static long restartDelayMs(int restarts) { return restarts > RESTARTS_MAX ? 300_000 : 10_000; }

    /** Évènement de la bascule DAB+ → FM, ajouté au relevé s'il est allumé (« hh:mm:ss;B;… »). */
    static void note(String row) {
        Journal j = journal;
        if (j != null && row != null) j.add(stamp("HH:mm:ss") + ";" + row, SystemClock.elapsedRealtime());
    }

    /**
     * Ligne de démarrage du relevé : temps depuis le démarrage de l'autoradio et numéro du processus de la radio.
     * Un temps court = l'autoradio entier a redémarré ; un temps long avec un autre numéro = seule la radio a
     * redémarré (le trajet du 12/12/2026 en montrait un en roulant, sans journal pour dire lequel).
     */
    static String startLine(String date, long uptimeMs, int pid) {
        return "# " + date + " start uptime=" + uptimeMs / 1000 + "s pid=" + pid;
    }

    /** Force du signal FM d'une mesure ; -1 si le texte n'est pas celui-là. */
    static int strength(String signal) {
        Matcher m = SIGNAL.matcher(signal);
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }

    /**
     * onSignalInfoChanged (FM, toutes les 2 s) : donné à la recherche d'un favori FM si elle est en cours (Follow), et ajouté
     * au relevé s'il est allumé ; écrit par le fil du relevé.
     */
    public static void fm(Object signal) {
        Journal j = journal;
        if (signal == null || j == null && Follow.hunt == null) return;
        try {
            int v = strength(signal.toString());
            if (v >= 0) Follow.signal(v);
            if (j != null) j.add(fmRow(stamp("HH:mm:ss"), station(app), signal.toString()), SystemClock.elapsedRealtime());
        } catch (Throwable ignored) {}
    }

    private static Method storageInstance;

    /** Fréquence FM ou AM écoutée (kHz), « dab » en DAB+, vide si inconnue. */
    private static String station(Context c) {
        try {
            if (c == null) return "";
            if (storageInstance == null)
                storageInstance = Reflect.method(Reflect.cls("com.saicmotor.radio.model.RadioStorage"), "getInstance", Context.class);
            Object storage = storageInstance == null ? null : storageInstance.invoke(null, c);
            Object bandObj = Reflect.call(storage, "getStoredRadioBand");
            if (!(bandObj instanceof Number)) return "";
            int band = ((Number) bandObj).intValue();
            if (band != 0 && band != 1) return "dab";
            Method chM = Reflect.method(storage.getClass(), "getStoredRadioChannel", int.class);
            Object chObj = chM == null ? null : chM.invoke(storage, band);
            if (!(chObj instanceof Number)) return "";
            int ch = ((Number) chObj).intValue();
            int khz = band == 1 ? FmLogo.khz(ch) : ch;
            return khz > 0 ? String.valueOf(khz) : "";
        } catch (Throwable t) { return ""; }
    }

    private static final ThreadLocal<SimpleDateFormat> FMT_TIME = new ThreadLocal<SimpleDateFormat>() {
        @Override protected SimpleDateFormat initialValue() { return new SimpleDateFormat("HH:mm:ss", Locale.ROOT); }
    };
    private static final ThreadLocal<SimpleDateFormat> FMT_FULL = new ThreadLocal<SimpleDateFormat>() {
        @Override protected SimpleDateFormat initialValue() { return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT); }
    };

    private static String stamp(String pattern) {
        if ("HH:mm:ss".equals(pattern)) return FMT_TIME.get().format(new Date());
        if ("yyyy-MM-dd HH:mm:ss".equals(pattern)) return FMT_FULL.get().format(new Date());
        return new SimpleDateFormat(pattern, Locale.ROOT).format(new Date());
    }

    private static void state(Context c, String value) {
        try {
            if (value.equals(Settings.Global.getString(c.getContentResolver(), STATE_KEY))) return;
            Settings.Global.putString(c.getContentResolver(), STATE_KEY, value);
        } catch (Throwable t) { Log.w(TAG, "relevé de réception (état) : " + t); }
    }
}
