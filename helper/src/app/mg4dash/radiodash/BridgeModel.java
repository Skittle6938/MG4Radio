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
        int band = 1;
        if (storage != null) {
            band = band(storage);
            if (band == 4) {
                Object dab = callQuiet(storage, "getCurrentDabStation");
                if (dab != null) b = dab(storage, dab);
                if (c != null && b.getInt(BridgeProtocol.TYPE) != 0) {
                    String lk = dabTileKey(c, b.getLong(BridgeProtocol.SID));
                    if (!lk.isEmpty()) b.putString(BridgeProtocol.LOGO_KEY, lk);
                }
            } else {
                int key = band == 0 ? 0 : 1;
                int ch = Stations.currentChannel(storage, key);
                if (ch > 0) {
                    Object cur = current != null && channelOf(current) == ch ? current : null;
                    b = fm(c, storage, cur, ch, key);
                    if (cur != null) {
                        String rt = radioText(cur);
                        if (!rt.isEmpty()) b.putString(BridgeProtocol.RT, rt);
                    }
                    if (c != null && key == 1 && FmLogo.hasFmLogo(c, ch, 0, false)) {
                        b.putString(BridgeProtocol.LOGO_KEY, "fm:" + ch + ":" + FmLogo.stamp());
                    }
                }
            }
        }
        b.putInt(BridgeProtocol.BAND, band);
        b.putBoolean(BridgeProtocol.FAV_ONLY, Stations.favOnly(c));
        if (band == 4) {
            int[] sig = Signal.now(android.os.SystemClock.elapsedRealtime());
            b.putInt(BridgeProtocol.SIGNAL_STATE, sig[0]);
            b.putInt(BridgeProtocol.SIGNAL_BARS, sig[1]);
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

    /** Cache jetable le temps d'une passe de listes (checkLists) : évite de relire RadioStorage/Follow à chaque type. */
    static final class ListCache {
        private Boolean favOnly;
        private List<Follow.Fm> fmFavs;
        private boolean fmFavsLoaded;
        private List<?> fmFavStations, dabFavStations, amFavStations;
        private boolean fmFavStationsLoaded, dabFavStationsLoaded, amFavStationsLoaded;
        private java.util.Set<Integer> fmFavChannels, amFavChannels;
        private Stations.DabFavIndex dabFavIndex;
        private List<Object> fmAll, dabAll, amAll;

        boolean favOnly(Context c) {
            if (favOnly == null) favOnly = Stations.favOnly(c);
            return favOnly;
        }

        List<Follow.Fm> fmFavorites(Context c, Object storage) {
            if (!fmFavsLoaded) {
                fmFavsLoaded = true;
                fmFavs = Stations.fmFavorites(c != null ? c : Follow.ctx(), storage);
            }
            return fmFavs;
        }

        List<?> favorites(Context c, Object storage, int band) {
            if (band == 1) {
                if (!fmFavStationsLoaded) {
                    fmFavStationsLoaded = true;
                    Context ctx = c != null ? c : Follow.ctx();
                    List<Follow.Fm> fm = fmFavorites(ctx, storage);
                    if (fm != null) {
                        List<Object> out = new ArrayList<>();
                        java.util.Set<Integer> seen = new java.util.HashSet<>();
                        for (int i = 0; i < fm.size(); i++)
                            if (Follow.owns(fm, i) && seen.add(fm.get(i).khz)) out.add(Stations.station(ctx, fm.get(i)));
                        fmFavStations = out;
                    }
                }
                return fmFavStations;
            }
            if (band == 4) {
                if (!dabFavStationsLoaded) {
                    dabFavStationsLoaded = true;
                    dabFavStations = Stations.favorites(c, storage, 4);
                }
                return dabFavStations;
            }
            if (!amFavStationsLoaded) {
                amFavStationsLoaded = true;
                amFavStations = Stations.favorites(c, storage, 0);
            }
            return amFavStations;
        }

        java.util.Set<Integer> favChannels(Context c, Object storage, int key) {
            if (key == 1) {
                if (fmFavChannels == null) {
                    fmFavChannels = new TreeSet<>();
                    List<?> f = favorites(c, storage, 1);
                    if (f != null) for (Object o : f) fmFavChannels.add(channelOf(o));
                }
                return fmFavChannels;
            }
            if (amFavChannels == null) {
                amFavChannels = new TreeSet<>();
                List<?> f = favorites(c, storage, 0);
                if (f != null) for (Object o : f) amFavChannels.add(channelOf(o));
            }
            return amFavChannels;
        }

        Stations.DabFavIndex dabFavIndex(Object storage) {
            if (dabFavIndex == null) dabFavIndex = Stations.dabFavIndex(storage);
            return dabFavIndex;
        }

        List<Object> all(Context c, Object storage, int band) {
            if (band == 4) {
                if (dabAll == null) dabAll = Stations.all(c, storage, 4);
                return dabAll;
            }
            if (band == 0) {
                if (amAll == null) amAll = Stations.all(c, storage, 0);
                return amAll;
            }
            if (fmAll == null) fmAll = Stations.all(c, storage, 1);
            return fmAll;
        }
    }

    /** Stations d'un type SAIC ; favoris (type 3) : ceux de la FM, du DAB+ puis de l'AM. */
    static ArrayList<Bundle> list(Context c, Object storage, int type) {
        return list(c, storage, type, new ListCache());
    }

    static ArrayList<Bundle> list(Context c, Object storage, int type, ListCache cache) {
        ArrayList<Bundle> out = new ArrayList<>();
        if (storage == null) return out;
        if (cache == null) cache = new ListCache();
        try {
            if (type == BridgeProtocol.TYPE_COLLECTION) {
                for (int band : new int[] {1, 4, 0}) {
                    List<?> f = cache.favorites(c, storage, band);
                    if (f != null) {
                        for (Object st : f) {
                            out.add(band == 4 ? dab(storage, st, true)
                                    : fm(c, storage, st, channelOf(st), band == 0 ? 0 : 1, true));
                        }
                    }
                }
            } else if (type == BridgeProtocol.TYPE_FM || type == BridgeProtocol.TYPE_AM || type == BridgeProtocol.TYPE_DAB) {
                int band = type == BridgeProtocol.TYPE_DAB ? 4 : type == BridgeProtocol.TYPE_AM ? 0 : 1;
                if (cache.favOnly(c)) {
                    List<?> f = cache.favorites(c, storage, band);
                    if (f != null) {
                        for (Object st : f) {
                            out.add(band == 4 ? dab(storage, st, true)
                                    : fm(c, storage, st, channelOf(st), band, true));
                        }
                    }
                } else if (band == 4) {
                    List<Object> all = cache.all(c, storage, 4);
                    if (!all.isEmpty()) {
                        Stations.DabFavIndex favs = cache.dabFavIndex(storage);
                        for (Object st : all) out.add(dab(storage, st, favs.isFavorite(st)));
                    }
                } else {
                    java.util.Set<Integer> favs = cache.favChannels(c, storage, band);
                    for (Object st : cache.all(c, storage, band)) {
                        int ch = channelOf(st);
                        out.add(fm(c, storage, st, ch, band, favs.contains(ch)));
                    }
                }
            } else if (type == BridgeProtocol.TYPE_FM_ALL || type == BridgeProtocol.TYPE_AM_ALL || type == BridgeProtocol.TYPE_DAB_ALL) {
                int band = type == BridgeProtocol.TYPE_DAB_ALL ? 4 : type == BridgeProtocol.TYPE_AM_ALL ? 0 : 1;
                if (band == 4) {
                    List<Object> all = cache.all(c, storage, 4);
                    if (!all.isEmpty()) {
                        Stations.DabFavIndex favs = cache.dabFavIndex(storage);
                        for (Object st : all)
                            out.add(richDabItem(c, storage, st, favs.isFavorite(st), favs.orderKey(st)));
                    }
                } else {
                    java.util.Set<Integer> favs = cache.favChannels(c, storage, band);
                    for (Object st : cache.all(c, storage, band)) {
                        int ch = channelOf(st);
                        out.add(richFmItem(c, storage, st, ch, band, favs.contains(ch)));
                    }
                }
            } else if (type == BridgeProtocol.TYPE_FM_FAVS) {
                List<Follow.Fm> fm = cache.fmFavorites(c, storage);
                if (fm != null) for (Follow.Fm f : fm) out.add(fmFollowItem(c, storage, f));
            } else if (type == BridgeProtocol.TYPE_DAB_FAVS) {
                List<?> f = cache.favorites(c, storage, 4);
                if (f != null) {
                    Stations.DabFavIndex favs = cache.dabFavIndex(storage);
                    for (Object st : f) out.add(richDabItem(c, storage, st, true, favs.orderKey(st)));
                }
            } else if (type == BridgeProtocol.TYPE_AM_FAVS) {
                List<?> f = cache.favorites(c, storage, 0);
                if (f != null) {
                    for (Object st : f) out.add(richFmItem(c, storage, st, channelOf(st), 0, true));
                }
            }
        } catch (Throwable ignored) {
            // liste partielle plutôt que rien
        }
        return out;
    }

    private static Bundle richDabItem(Context c, Object storage, Object st, boolean favorite, long orderKey) {
        Bundle b = dab(storage, st, favorite);
        b.putInt(BridgeProtocol.BAND, 4);
        b.putLong(BridgeProtocol.ORDER_KEY, orderKey);
        long sid = b.getLong(BridgeProtocol.SID);
        if (c != null && sid > 0) {
            String lk = dabTileKey(c, sid);
            if (!lk.isEmpty()) b.putString(BridgeProtocol.LOGO_KEY, lk);
        }
        return b;
    }

    private static Bundle richFmItem(Context c, Object storage, Object st, int ch, int band, boolean favorite) {
        Bundle b = fm(c, storage, st, ch, band, favorite);
        b.putInt(BridgeProtocol.BAND, band);
        b.putLong(BridgeProtocol.ORDER_KEY, ch);
        if (c != null && band == 1 && FmLogo.hasFmLogo(c, ch, 0, false)) {
            b.putString(BridgeProtocol.LOGO_KEY, "fm:" + ch + ":" + FmLogo.stamp());
        }
        return b;
    }

    private static Bundle fmFollowItem(Context c, Object storage, Follow.Fm f) {
        Context ctx = c != null ? c : Follow.ctx();
        Bundle b = new Bundle();
        b.putInt(BridgeProtocol.TYPE, BridgeProtocol.TYPE_FM);
        b.putInt(BridgeProtocol.BAND, 1);
        b.putInt(BridgeProtocol.KHZ, f.khz);
        b.putInt(BridgeProtocol.PI, f.pi);
        b.putBoolean(BridgeProtocol.OTHER_CITY, f.other);
        b.putBoolean(BridgeProtocol.FAVORITE, true);
        b.putLong(BridgeProtocol.ORDER_KEY, f.saved > 0 ? f.saved : f.khz);
        String n = Stations.name(ctx, f);
        if (n != null && !n.trim().isEmpty()) b.putString(BridgeProtocol.NAME, n.trim());
        if (ctx != null) {
            if (!f.other && FmLogo.hasFmLogo(ctx, f.khz, 0, false)) b.putString(BridgeProtocol.LOGO_KEY, "fm:" + f.khz + ":" + FmLogo.stamp());
            else if (f.pi > 0 && FmLogo.hasFmLogo(ctx, 0, f.pi, true)) b.putString(BridgeProtocol.LOGO_KEY, "pi:" + f.pi + ":" + FmLogo.stamp());
        }
        return b;
    }

    private static String dabTileKey(Context c, long sid) {
        if (c == null || sid <= 0) return "";
        try {
            String k = Art.tileKey(c, sid);
            if (k == null || k.isEmpty() || "-".equals(k)) return "";
            return "dab:" + sid + ":" + k + (("F".equals(k) || "N".equals(k)) ? ":" + FmLogo.stamp() : "");
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String radioText(Object st) {
        try {
            Object rds = callQuiet(st, "getRds");
            if (rds == null) return "";
            Object aObj = callQuiet(rds, "getSongArtist");
            Object tObj = callQuiet(rds, "getSongTitle");
            String artist = aObj == null ? "" : aObj.toString().trim();
            String title = tObj == null ? "" : tObj.toString().trim();
            if (!artist.isEmpty() && !title.isEmpty()) return artist + " - " + title;
            if (!title.isEmpty()) return title;
            if (!artist.isEmpty()) return artist;
            Object rt = callQuiet(rds, "getRadioText");
            return rt == null ? "" : rt.toString().trim();
        } catch (Throwable ignored) { return ""; }
    }

    /** Retourne {Bitmap, Boolean isLogo} pour une case de la grille MG4Dash (sans réseau bloquant). */
    static Object[] tileLogo(Context c, int band, int khz, long sid, int pi, int maxPx) {
        if (c == null) return null;
        try {
            android.graphics.Bitmap b = null;
            boolean isLogo = true;
            if (band == 4 && sid > 0) {
                b = Art.forTile(c, sid);
                isLogo = b != null && Art.isLogo(b);
            } else if (band == 1) {
                if (khz > 0) b = FmLogo.forChannel(c, khz);
                if (b == null && pi > 0) b = FmLogo.forCode(c, pi);
                isLogo = true;
            }
            if (b == null || b.isRecycled()) return null;
            int w = b.getWidth(), h = b.getHeight();
            if (maxPx > 0 && (w > maxPx || h > maxPx)) {
                float k = (float) maxPx / Math.max(w, h);
                b = android.graphics.Bitmap.createScaledBitmap(b, Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)), true);
            }
            return new Object[] {b, isLogo};
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Station FM (key 1) ou AM (key 0). st : l'objet de la radio, avec son RDS, ou null (nom gardé par Radio Dash). */
    static Bundle fm(Context c, Object storage, Object st, int ch, int key) {
        return fm(c, storage, st, ch, key, favoriteChannels(c, storage, key).contains(ch));
    }

    static Bundle fm(Context c, Object storage, Object st, int ch, int key, boolean favorite) {
        Bundle b = new Bundle();
        b.putInt(BridgeProtocol.TYPE, key == 0 ? BridgeProtocol.TYPE_AM : BridgeProtocol.TYPE_FM);
        b.putInt(BridgeProtocol.KHZ, ch);
        String n = st != null ? Stations.name(c, st) : savedName(c, ch, key);
        if (n != null && !n.trim().isEmpty()) b.putString(BridgeProtocol.NAME, n.trim());
        b.putBoolean(BridgeProtocol.FAVORITE, favorite);
        return b;
    }

    /** Service DAB+ : SId, EId, index de fréquence, ensemble, nom affiché par Radio Dash. */
    static Bundle dab(Object storage, Object st) {
        return dab(storage, st, Stations.favoriteOf(storage, st, 4) != null);
    }

    static Bundle dab(Object storage, Object st, boolean favorite) {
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
        b.putBoolean(BridgeProtocol.FAVORITE, favorite);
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
        for (String k : new TreeSet<>(b.keySet())) {
            Object v = b.get(k);
            s.append(k).append('=').append(v instanceof int[] ? java.util.Arrays.toString((int[]) v) : v).append(';');
        }
        return s.toString();
    }

    private static final String[] CORE_KEYS = {
            BridgeProtocol.ANNOUNCEMENT, BridgeProtocol.EID, BridgeProtocol.ENSEMBLE, BridgeProtocol.FAVORITE,
            BridgeProtocol.INDEX, BridgeProtocol.KHZ, BridgeProtocol.NAME, BridgeProtocol.SID,
            BridgeProtocol.SOURCE, BridgeProtocol.STATE_KEY, BridgeProtocol.TYPE
    };

    /** Empreinte SAIC seule (SWI68/SWI133) : ignore les champs MG4Dash volatils (RT, barres signal, scan). */
    static String coreSignature(Bundle b) {
        if (b == null) return "-";
        StringBuilder s = new StringBuilder();
        for (String k : CORE_KEYS) {
            if (b.containsKey(k)) s.append(k).append('=').append(b.get(k)).append(';');
        }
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

    private static TreeSet<Integer> favoriteChannels(Context c, Object storage, int key) {
        TreeSet<Integer> s = new TreeSet<>();
        List<?> f = Stations.favorites(c, storage, key);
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
