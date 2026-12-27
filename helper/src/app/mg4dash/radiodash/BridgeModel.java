package app.mg4dash.radiodash;

import android.content.Context;
import android.os.Bundle;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * Ce que Radio Dash donne au pont radio (BridgeService) : stations au format de {@link BridgeProtocol}, lues dans la base
 * de la radio (RadioStorage, par réflexion comme {@link Stations}). Les listes sont celles que parcourent le volant et le
 * lecteur (Stations.cycle : les favoris en mode ★ Favoris, sinon toutes les stations) : le combiné montre ce que montre
 * Radio Dash. Bandes de la radio : 0 AM, 1 FM, 4 DAB+.
 */
final class BridgeModel {
    private BridgeModel() {}

    static Object storage(Context c) {
        try {
            Class<?> cls = Reflect.cls("com.saicmotor.radio.model.RadioStorage");
            Method m = Reflect.method(cls, "getInstance", Context.class);
            return m == null ? null : m.invoke(null, c.getApplicationContext());
        } catch (Throwable t) {
            return null;
        }
    }

    /** Bande enregistrée par la radio (FM si elle ne répond pas). */
    static int band(Object storage) {
        Object b = callQuiet(storage, "getStoredRadioBand");
        return b instanceof Number ? ((Number) b).intValue() : 1;
    }

    /** Type SAIC d'une bande de la radio. */
    static int type(int band) {
        return band == 4 ? BridgeProtocol.TYPE_DAB : band == 0 ? BridgeProtocol.TYPE_AM : BridgeProtocol.TYPE_FM;
    }

    /**
     * La station en cours, état de lecture et source compris. Sans station connue, un Bundle sans type (le pont garde
     * alors la dernière qu'il a vue).
     * @param current la station FM / AM du service radio (getCurrentRadioStation, avec son RDS), ou null
     */
    static Bundle station(Context c, Object storage, Object current, boolean playing, boolean source) {
        Bundle b = new Bundle();
        if (storage != null) {
            int band = band(storage);
            if (band == 4) {
                Object dab = callQuiet(storage, "getCurrentDabStation");
                if (dab != null) b = dab(storage, dab);
            } else {
                int key = band == 0 ? 0 : 1;
                int ch = Stations.currentChannel(storage, key);
                if (ch > 0) b = fm(c, storage, current != null && channelOf(current) == ch ? current : null, ch, key);
            }
        }
        b.putInt(BridgeProtocol.STATE_KEY, playing ? BridgeProtocol.STATE_PLAYING : BridgeProtocol.STATE_STOPPED);
        b.putBoolean(BridgeProtocol.SOURCE, source);
        return b;
    }

    /** La dernière station : celle en cours, sinon la première de la liste FM, sinon 87,5 MHz (jamais vide). */
    static Bundle last(Context c, Object storage, Bundle station) {
        if (station != null && station.getInt(BridgeProtocol.TYPE) != 0) return new Bundle(station);
        List<Bundle> fm = list(c, storage, BridgeProtocol.TYPE_FM);
        Bundle b = fm.isEmpty() ? fm(c, storage, null, Stations.FM_MIN, 1) : new Bundle(fm.get(0));
        b.putInt(BridgeProtocol.STATE_KEY, BridgeProtocol.STATE_STOPPED);
        return b;
    }

    /** Stations d'un type SAIC ; favoris (type 3) : ceux de la FM, du DAB+ puis de l'AM. */
    static ArrayList<Bundle> list(Context c, Object storage, int type) {
        ArrayList<Bundle> out = new ArrayList<>();
        if (storage == null) return out;
        try {
            if (type == BridgeProtocol.TYPE_COLLECTION) {
                for (int band : new int[] {1, 4, 0}) {
                    List<?> f = Stations.favorites(c, storage, band);
                    if (f != null) for (Object st : f) out.add(item(c, storage, st, band));
                }
            } else if (type == BridgeProtocol.TYPE_FM || type == BridgeProtocol.TYPE_AM || type == BridgeProtocol.TYPE_DAB) {
                int band = type == BridgeProtocol.TYPE_DAB ? 4 : type == BridgeProtocol.TYPE_AM ? 0 : 1;
                for (Object st : Stations.cycle(c, storage, band)) out.add(item(c, storage, st, band));
            }
        } catch (Throwable ignored) {
            // liste partielle plutôt que rien
        }
        return out;
    }

    private static Bundle item(Context c, Object storage, Object st, int band) {
        return band == 4 ? dab(storage, st) : fm(c, storage, st, channelOf(st), band == 0 ? 0 : 1);
    }

    /** Station FM (key 1) ou AM (key 0). st : l'objet de la radio, avec son RDS, ou null (nom gardé par Radio Dash). */
    static Bundle fm(Context c, Object storage, Object st, int ch, int key) {
        Bundle b = new Bundle();
        b.putInt(BridgeProtocol.TYPE, key == 0 ? BridgeProtocol.TYPE_AM : BridgeProtocol.TYPE_FM);
        b.putInt(BridgeProtocol.KHZ, ch);
        String n = st != null ? Stations.name(c, st) : savedName(c, ch, key);
        if (n != null && !n.trim().isEmpty()) b.putString(BridgeProtocol.NAME, n.trim());
        b.putBoolean(BridgeProtocol.FAVORITE, favoriteChannels(storage, key).contains(ch));
        return b;
    }

    /** Service DAB+ : SId, EId, index de fréquence, ensemble, nom affiché par Radio Dash. */
    static Bundle dab(Object storage, Object st) {
        Bundle b = new Bundle();
        b.putInt(BridgeProtocol.TYPE, BridgeProtocol.TYPE_DAB);
        long sid = longOf(st, "getServiceId");
        b.putLong(BridgeProtocol.SID, sid);
        b.putInt(BridgeProtocol.EID, intOf(st, "getEnsembleId"));
        b.putInt(BridgeProtocol.INDEX, intOf(st, "getFrequencyIndex"));
        int khz = RadioDash.dabKhz(st);
        b.putInt(BridgeProtocol.KHZ, khz > 0 ? khz : 174928);               // le combiné SWI68 ignore un RadioBean à 0 kHz (#35)
        Object e = callQuiet(st, "getEnsembleName");
        if (e != null && !e.toString().trim().isEmpty()) b.putString(BridgeProtocol.ENSEMBLE, e.toString().trim());
        b.putString(BridgeProtocol.NAME, Stations.dabLabel(st));
        b.putBoolean(BridgeProtocol.FAVORITE, Stations.favoriteOf(storage, st, 4) != null);
        return b;
    }

    /**
     * Le service DAB+ demandé par le pont (accueil, barre système, combiné) : même SId, et de préférence même EId (un
     * service peut passer par deux ensembles). Cherché dans la liste de la radio puis ses favoris, telles quelles (la
     * liste de Radio Dash ne garde qu'un ensemble par service), et enfin parmi les favoris tels que Radio Dash les montre
     * (code gardé d'une ville à l'autre, DabCodes). Version à jour de la radio si elle en a une.
     */
    static Object findDab(Object storage, long sid, int eid) {
        if (storage == null || sid <= 0) return null;
        Object any = null, match = null;
        for (Object l : new Object[] {callQuiet(storage, "getDabStationList"), callQuiet(storage, "getDabFavorite"), Stations.favorites(storage, 4)}) {
            if (!(l instanceof List)) continue;
            for (Object st : (List<?>) l) {
                if (st == null || longOf(st, "getServiceId") != sid) continue;
                if (any == null) any = st;
                if (match == null && eid != 0 && intOf(st, "getEnsembleId") == eid) match = st;
            }
        }
        Object st = match != null ? match : any;
        if (st == null) return null;
        st = Stations.here(storage, st);   // favori d'une autre ville : la station du même nom captée ici
        Object fresh = callArg(storage, "getDabStationForServiceId", st);
        return fresh != null ? fresh : st;
    }

    /** Station FM / AM à accorder (com.android.car.radio.service.RadioStation, sans RDS), ou null. */
    static Object newStation(int khz, int band) {
        try {
            Class<?> rs = Reflect.cls("com.android.car.radio.service.RadioStation");
            Class<?> rds = Reflect.cls("com.android.car.radio.service.RadioRds");
            java.lang.reflect.Constructor<?> c = Reflect.ctor(rs, int.class, int.class, int.class, rds);
            return c == null ? null : c.newInstance(khz, 0, band, null);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Empreinte d'une station ou d'une liste : change quand ce que verrait le pont change. */
    static String signature(Bundle b) {
        if (b == null) return "-";
        StringBuilder s = new StringBuilder();
        for (String k : new TreeSet<>(b.keySet())) s.append(k).append('=').append(b.get(k)).append(';');
        return s.toString();
    }

    static String signature(List<Bundle> list) {
        StringBuilder s = new StringBuilder();
        for (Bundle b : list) s.append(signature(b)).append('|');
        return s.toString();
    }

    // ── Outils ──

    private static String savedName(Context c, int ch, int key) {
        if (c == null) return "";
        if (key == 0) return Stations.amName(c, ch);
        if (key != 1) return "";
        String n = Stations.prefs(c).getString(Stations.NAME_KEY + ch, "").trim();
        return FmLogo.misnamed(c, ch, n) ? "" : n;
    }

    private static TreeSet<Integer> favoriteChannels(Object storage, int key) {
        TreeSet<Integer> s = new TreeSet<>();
        List<?> f = Stations.favorites(storage, key);
        if (f != null) for (Object o : f) s.add(channelOf(o));
        return s;
    }

    private static int channelOf(Object st) { return intOf(st, "getChannelNumber"); }

    private static int intOf(Object st, String getter) {
        Object v = callQuiet(st, getter);
        return v instanceof Number ? ((Number) v).intValue() : 0;
    }

    private static long longOf(Object st, String getter) {
        Object v = callQuiet(st, getter);
        return v instanceof Number ? ((Number) v).longValue() : 0L;
    }

    static Object callQuiet(Object target, String name) {
        return Reflect.call(target, name);
    }

    private static Object callArg(Object target, String name, Object arg) {
        try {
            for (Method m : target.getClass().getMethods()) {
                if (m.getName().equals(name) && m.getParameterTypes().length == 1 && m.getParameterTypes()[0].isInstance(arg)) {
                    return m.invoke(target, arg);
                }
            }
        } catch (Throwable ignored) { }
        return null;
    }
}
