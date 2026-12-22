package app.mg4dash.radiodash;

import android.content.Context;
import android.content.ContextWrapper;
import android.media.session.ISessionController;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.SystemClock;

import com.android.car.radio.service.RadioDabStation;
import com.android.car.radio.service.RadioStation;
import com.saicmotor.radio.model.RadioStorage;
import com.saicmotor.radio.utils.FeatureUtil;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Voiture simulée : la base de la radio, son service et le tuner, avec les délais relevés sur une vraie voiture (12 et
 * 22/12/2026). Tout le code de Radio Dash qui suit les stations tourne pour de vrai, sur l'horloge des faux Handler et
 * SystemClock : run() fait passer le temps, here change de ville.
 */
public final class FakeCar {
    static final int DAB = 4, FM = 1;

    /** Ce qui se capte à un endroit. */
    static final class City {
        final Map<Integer, Integer> fm = new TreeMap<>();
        final List<RadioDabStation> dab = new ArrayList<>();
        City fm(int khz, int pi) { fm.put(khz, pi); return this; }
        City dab(String name, int sid, int eid, int index) { return dab(name, sid, eid, index, "Mux " + Integer.toHexString(eid)); }
        City dab(String name, int sid, int eid, int index, String mux) { dab.add(new RadioDabStation(0, name, sid, mux, eid, index, 0, index)); return this; }
    }

    /** Hors de portée de tout émetteur. */
    static final City NOWHERE = new City();

    final FakeContext app = new FakeContext();
    final Storage storage = new Storage();
    final Manager radio = new Manager();
    /** Tenus ici : Radio Dash n'en garde que des références faibles, le ramasse-miettes les prendrait en plein essai. */
    private Service service;
    private MediaSession session;
    /** Nom RDS de chaque code PI. */
    final Map<Integer, String> names = new HashMap<>();
    City here = NOWHERE;
    boolean playing = true, autoFm;
    /** Accords demandés au tuner, dans l'ordre : « DAB nom@multiplex » ou « FM 100300 ». */
    final List<String> tuned = new ArrayList<>();

    private int tunerBand, khz, quality, bandChange;
    private RadioDabStation on;
    private long tunedAt, measureAt, listAt, burstAt;
    private boolean answered, reading;
    private final List<RadioDabStation> tunerList = new ArrayList<>();

    /** Base de la radio. */
    public static final class Storage extends RadioStorage {
        int band = DAB, channel = -1;
        RadioDabStation current;
        final List<RadioDabStation> dabFavorites = new ArrayList<>(), dabList = new ArrayList<>();
        final List<RadioStation> fmFavorites = new ArrayList<>();
        @Override public int getStoredRadioBand() { return band; }
        @Override public int getStoredRadioChannel(int b) { return b == FM ? channel : -1; }
        public void storeRadioChannel(int b, int ch) { if (b == FM) channel = ch; }
        public RadioDabStation getCurrentDabStation() { return current; }
        public void storeCurrentDabStation(RadioDabStation st) { current = st; }
        public List<RadioDabStation> getDabStationList() { return dabList; }
        public RadioDabStation getDabStationForServiceId(RadioDabStation st) {
            for (RadioDabStation o : dabList) if (o.getServiceId() == st.getServiceId() && o.getEnsembleId() == st.getEnsembleId()) return o;
            return null;
        }
        public List<RadioDabStation> getDabFavorite() { return dabFavorites; }
        public void storeDabFavorite(RadioDabStation st) { dabFavorites.add(st); }
        public void removeDabFavorite(RadioDabStation st) { dabFavorites.remove(st); }
        public List<RadioStation> getFavoriteForBand(int b) { return b == FM ? fmFavorites : new ArrayList<RadioStation>(); }
        public void storeFavorite(RadioStation st) { fmFavorites.add(st); }
        public void removeFavorite(RadioStation st) { fmFavorites.remove(st); }
        public List<RadioStation> getPreScannedStationsForBand(int b) { return new ArrayList<>(); }
    }

    /** RadioService : ce que Radio Dash y appelle, et ses crochets dans le smali. */
    public final class Manager {
        public void dabTune(RadioDabStation st) {
            storage.storeCurrentDabStation(st);
            DabFollow.tuned(app, st);
            on = st;
            tuned.add("DAB " + st.getServiceName() + "@" + Integer.toHexString(st.getEnsembleId()));
            tune(DAB);
            frame(tuneFrame());
        }

        public void tune(RadioStation st) {
            storage.storeRadioChannel(FM, st.getChannelNumber());
            khz = st.getChannelNumber();
            tuned.add("FM " + khz);
            tune(FM);
        }

        private void tune(final int band) {
            tunerBand = band;
            tunedAt = SystemClock.now;
            answered = false;
            final int n = ++bandChange;
            // La bande n'est enregistrée qu'une à deux secondes après l'accord
            new Handler().postDelayed(new Runnable() { @Override public void run() { if (n == bandChange) storage.band = band; } }, 1_200);
        }
    }

    /** RadioMBService. */
    public static final class Service extends ContextWrapper {
        final Manager mRadioManager;
        private final Storage storage;
        Service(FakeCar car) { super(car.app); mRadioManager = car.radio; storage = car.storage; }
        @SuppressWarnings("unused") private void changeSource(int before, boolean forward) {
            List<Integer> bands = FeatureUtil.bands;
            int target = bands.get((bands.indexOf(before) + 1) % bands.size());
            if (target == DAB) mRadioManager.dabTune(storage.getCurrentDabStation());
            else mRadioManager.tune(RadioStation.fm(storage.channel));
        }
    }

    // ── Messages du tuner, lus par réflexion ──

    public static final class MainInfo {
        private final int khz, pi; private final String name;
        MainInfo(int khz, int pi, String name) { this.khz = khz; this.pi = pi; this.name = name; }
        public int getFrequency() { return khz / 10; }
        public int getPiCode() { return pi; }
        public char[] getPsName() { return name.toCharArray(); }
    }

    public static final class ProgramInfo {
        private final int khz, pi; private final String name;
        ProgramInfo(int khz, int pi, String name) { this.khz = khz; this.pi = pi; this.name = name; }
        public int getChannel() { return khz; }
        public ProgramInfo getMetadata() { return this; }
        public int getInt(String key) { return key.endsWith("RDS_PI") ? pi : 0; }
        public String getString(String key) { return key.endsWith("RDS_PS") ? name : null; }
    }

    // ── Vie de la voiture ──

    FakeCar(File files) {
        app.files = files;
        app.country = "fr";
        SystemClock.now = 60_000;
        FeatureUtil.bands = Arrays.asList(DAB, FM);
        RadioStorage.instance = storage;
        Follow.context = app;
        forget();
        start();
    }

    /** À la fin du test. */
    void close() {
        DabFallback.setEnabled(false);
        forget();
        RadioStorage.instance = null;
        FeatureUtil.bands = null;
        Follow.context = null;
        FmLogo.minutesAhead = 0;
        SystemClock.now = -1;
    }

    /** Tout ce que Radio Dash tient en mémoire, perdu avec la voiture éteinte. */
    private void forget() {
        Handler.clear();
        Follow.reset();
        DabFollow.reset();
        DabCodes.reset();
        Stations.reset();
        FmLogo.reset();
        DabFallback.Machine m = (DabFallback.Machine) Statics.get(DabFallback.class, "machine");
        m.userTook();
        m.tuned(Long.MIN_VALUE / 2);
        for (String f : new String[] {"ticking", "on"}) Statics.set(DabFallback.class, f, false);
        for (String f : new String[] {"lostDab", "resume"}) Statics.set(DabFallback.class, f, null);
        for (String f : new String[] {"fmKhz", "userFmChannel", "otherKhz"}) Statics.set(DabFallback.class, f, 0);
        for (String f : new String[] {"fallbackSid", "hereSid", "hereAt"}) Statics.set(DabFallback.class, f, 0L);
        Statics.set(DabFallback.class, "ownActionAt", Long.MIN_VALUE / 2);
        reading = false;
    }

    private void start() {
        service = new Service(this);
        session = session();
        measureAt = listAt = burstAt = SystemClock.now;
        listAt += 22_000;
        burstAt += 40_000;
        DabFallback.attach(service, session);
        DabFallback.setEnabled(autoFm);
    }

    /** Voiture éteinte pendant ce temps, puis rallumée : la radio reprend sa dernière station. */
    void off(int minutes) {
        run(1);
        forget();
        FmLogo.minutesAhead += minutes;
        start();
        if (storage.band == DAB && storage.current != null) radio.dabTune(storage.current);
        else if (storage.band == FM && storage.channel > 0) radio.tune(RadioStation.fm(storage.channel));
    }

    void autoFm(boolean on) { autoFm = on; DabFallback.setEnabled(on); }

    /** Le temps passe. */
    void run(int seconds) {
        for (long end = SystemClock.now + seconds * 1000L; SystemClock.now < end; ) {
            long before = SystemClock.now;
            Handler.advance(Math.min(500, end - before));
            step();
            FmLogo.minutesAhead += SystemClock.now / 60_000 - before / 60_000;
        }
    }

    private void step() {
        long now = SystemClock.now;
        if (now >= measureAt) {
            measureAt += 2_000;
            if (tunerBand == DAB) measure(now - tunedAt);
            else if (tunerBand == FM) Reception.fm("RadioSignal [signalStrength=" + (here.fm.containsKey(khz) ? 75 : 16) + ", usn=7, wam=13]");
        }
        if (tunerBand == FM && !answered && now - tunedAt >= 4_500) {
            answered = true;
            Integer pi = here.fm.get(khz);
            if (pi != null) rds(khz, pi);
        }
        if (tunerBand != DAB) return;
        long t = now - tunedAt;
        if (!received() && (at(t, 6_000) || at(t, 12_000) || at(t, 21_000))) frame(tuneFrame());   // il se recale tout seul
        if (now >= listAt) list();
        if (now >= burstAt) burst();
    }

    private static boolean at(long t, long when) { return t >= when && t < when + 500; }

    /** Le tuner donne le code et le nom de la fréquence FM écoutée. */
    void rds(int khz, int pi) {
        MainInfo info = new MainInfo(khz, pi, name(pi));
        FmLogo.heard(app, info);
        FmLogo.rds(app, info);
    }

    private String name(int pi) { return names.containsKey(pi) ? names.get(pi) : ""; }

    /** Vrai si le tuner reçoit la station DAB+ accordée. */
    private boolean received() { return on != null && received(on); }

    private boolean received(RadioDabStation st) {
        for (RadioDabStation o : here.dab) if (DabCodes.same(o, st)) return true;
        return false;
    }

    /** Mesure 0c : juste après un accord, encore celle de la station d'avant. */
    private void measure(long t) {
        if (t >= 1_700) quality = received() && t >= 2_500 ? 100 : 0;
        frame(0x0c, quality, 0);
    }

    private int[] tuneFrame() { return new int[] {0x01, on.getFrequencyIndex(), on.getEnsembleId(), (int) on.getServiceId()}; }

    /** Fil de lecture du journal du tuner (Reception.read) : seulement tant que quelqu'un le demande, sans la première ligne. */
    private void frame(int... f) {
        if (!autoFm && !DabFollow.following()) { reading = false; return; }
        boolean replay = !reading;
        reading = true;
        long now = SystemClock.now;
        if (!DabFollow.again(f, now)) DabFallback.frame(f, now);
        if (!replay) DabFollow.frame(f, now);
    }

    /** Liste du tuner, toutes les 22 s en DAB+ : la radio vide la sienne, puis la remplit ; l'écran se redessine entre les deux. */
    void list() {
        listAt = SystemClock.now + 22_000;
        if (here.dab.isEmpty()) return;
        storage.dabList.clear();
        shown();
        Handler.advance(100);
        storage.dabList.addAll(here.dab);
        tunerList.clear();
        tunerList.addAll(here.dab);
        DabFollow.list(tunerList);
    }

    /** Stations FM relevées en DAB+, en un seul paquet ; la dernière fréquence FM y porte le code du service DAB+ écouté. */
    private void burst() {
        burstAt = SystemClock.now + 60_000;
        for (Map.Entry<Integer, Integer> e : here.fm.entrySet())
            if (e.getKey() != storage.channel) FmLogo.program(app, new ProgramInfo(e.getKey(), e.getValue(), name(e.getValue())));
        if (storage.channel > 0 && on != null)
            FmLogo.program(app, new ProgramInfo(storage.channel, (int) on.getServiceId() & 0xFFFF, on.getServiceName()));
    }

    // ── L'utilisateur ──

    /** Cases des favoris, telles qu'affichées : nom et multiplex, ou fréquence et nom. */
    List<String> shown() {
        List<String> out = new ArrayList<>();
        for (Object o : Stations.favorites(storage, DAB)) out.add(((RadioDabStation) o).getServiceName() + "@" + Integer.toHexString(((RadioDabStation) o).getEnsembleId()));
        for (Follow.Fm f : Stations.fmFavorites(app, storage)) out.add(f.khz + " " + Stations.name(app, f));
        return out;
    }

    void tapDab(int i) { radio.dabTune((RadioDabStation) Stations.favorites(storage, DAB).get(i)); }

    void tapFm(int i) {
        RadioStation st = (RadioStation) Stations.favorites(storage, FM).get(i);
        radio.tune(st);
        Follow.aimFm(app, storage, st.getChannelNumber());
    }

    /** Étoile mise sur la station écoutée, comme sur le lecteur. */
    void star() {
        if (tunerBand == DAB) Stations.setFavorite(storage, on, DAB, true);
        else {
            Integer pi = here.fm.get(khz);
            Stations.setFavorite(storage, RadioStation.fm(khz, pi == null ? "" : names.get(pi)), FM, true);
        }
    }

    /** Recherche des stations FM : chaque fréquence reçue donne son code. */
    void scanFm() {
        int back = khz;
        for (int f : new ArrayList<>(here.fm.keySet())) { radio.tune(RadioStation.fm(f)); run(8); }
        radio.tune(RadioStation.fm(back));
        run(8);
        tuned.clear();
    }

    /** Ce qui sort des haut-parleurs ; vide : rien. */
    String hears() {
        if (tunerBand == DAB) return received() ? "DAB " + on.getServiceName() : "";
        Integer pi = here.fm.get(khz);
        return pi == null ? "" : "FM " + names.get(pi);
    }

    // ── Session média : la radio joue-t-elle ? ──

    private MediaSession session() {
        try {
            Field f = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
            f.setAccessible(true);
            Object unsafe = f.get(null);
            Method make = unsafe.getClass().getMethod("allocateInstance", Class.class);
            MediaSession s = (MediaSession) make.invoke(unsafe, MediaSession.class);
            MediaController c = (MediaController) make.invoke(unsafe, MediaController.class);
            set(s, "mController", c);
            set(c, "mSessionBinder", Proxy.newProxyInstance(FakeCar.class.getClassLoader(), new Class<?>[] {ISessionController.class}, new InvocationHandler() {
                @Override public Object invoke(Object p, Method m, Object[] a) {
                    int state = playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED;
                    return m.getName().equals("getPlaybackState") ? new PlaybackState.Builder().setState(state, 0, 1f, 0).build() : null;
                }
            }));
            return s;
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static void set(Object target, String name, Object value) throws ReflectiveOperationException {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }
}
