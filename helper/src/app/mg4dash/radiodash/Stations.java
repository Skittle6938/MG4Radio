package app.mg4dash.radiodash;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Liste des stations affichée dans la case de droite et parcourue par toutes les commandes de changement de
 * station : volant, accueil et widget MG4Dash (session média), ◀ ▶ et glissé sur le lecteur.
 *
 * Mode Favoris (réglage « ★ Favoris », par défaut) : les favoris de la bande, dans leur ordre.
 * Sinon toutes les stations connues : la liste DAB+ du tuner (par nom), ou en FM / AM la liste de la radio et
 * celle des scans de Radio Dash (par fréquence), sans les stations que le dernier scan complet n'a pas retrouvées.
 * Les favoris y figurent toujours, même hors de portée.
 *
 * Favori DAB+ d'une autre ville : la même station peut y avoir un autre code (triple j à Canberra et à Melbourne, MG4Radio
 * #33). Quand le tuner ne capte pas le service du favori mais en capte un du même nom, le favori désigne celui-ci, partout
 * (cases, étoile, volant, pont). Le favori enregistré n'est pas modifié : de retour chez soi, il reprend sa station.
 *
 * Appelé depuis l'activité et depuis le service radio (même processus) : accès par réflexion aux classes de l'appli.
 * Bandes : 4 = DAB+, 1 = FM, 0 = AM.
 */
final class Stations {
    private static final String TAG = "RadioDash";
    static final String PREFS = "radio_dash";
    private static final String FAV_ONLY = "rd_fav_only";
    static final String NAME_KEY = "rd_fm_name_";
    static final int FM_MIN = 87500, FM_MAX = 108000, AM_MIN = 522, AM_MAX = 1710;

    private Stations() {}

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    /** Contexte de l'appli quand l'appelant n'en a pas (service : seulement RadioStorage sous la main). */
    static Context app() {
        try {
            return (Context) Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null);
        } catch (Throwable t) {
            return null;
        }
    }

    // ── Mode ────────────────────────────────────────────────────────────────

    static boolean favOnly(Context c) { return c == null || prefs(c).getBoolean(FAV_ONLY, true); }

    static void setFavOnly(Context c, boolean on) {
        prefs(c).edit().putBoolean(FAV_ONLY, on).apply();
        Log.i(TAG, on ? "mode favoris" : "mode toutes les stations");
    }

    // ── Listes ──────────────────────────────────────────────────────────────

    /**
     * Favourites of the band. DAB+: each one replaced by the station of the same name received here when its own is
     * not (and by its remembered codes, Follow). FM: each one on the frequency where its station was last heard.
     */
    static List<?> favorites(Object storage, int band) {
        List<?> stored = storedFavorites(storage, band);
        if (stored == null || stored.isEmpty()) return stored;
        if (band == 1) return fmHere(stored);
        if (band != 4) return stored;
        Received here = new Received(storage, true);
        List<Object> out = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (Object f : stored) {
            Object st = here.of(f);
            if (seen.add(sid(st))) out.add(st);
        }
        return out;
    }

    /** FM favourites, each on the frequency to play here (Follow); one tile per frequency. */
    private static List<?> fmHere(List<?> stored) {
        Context c = Follow.ctx();
        if (c == null) return stored;
        int[] shown = fmShown(c, stored);
        List<Object> out = new ArrayList<>();
        for (int i = 0; i < stored.size(); i++) {
            Object f = stored.get(i);
            try {
                out.add(shown[i] == channel(f) ? f : station(c, shown[i], 1));
            } catch (Throwable e) {
                out.add(f);
            }
        }
        return out;
    }

    /**
     * Frequency each FM favourite is shown and played on (Follow). The saved frequencies are kept first: a favourite
     * moves only to a frequency that no other favourite uses, so that no tile disappears and no star stands for two.
     */
    static int[] fmShown(Context c, List<?> stored) {
        int n = stored.size();
        int[] shown = new int[n];
        Set<Integer> used = new HashSet<>();
        for (int i = 0; i < n; i++) {
            try { shown[i] = channel(stored.get(i)); } catch (Throwable e) { shown[i] = -1; }
            used.add(shown[i]);
        }
        Follow.Fm fm = new Follow.Fm(c);
        for (int i = 0; i < n; i++) {
            if (shown[i] <= 0) continue;
            int t = fm.target(shown[i]);
            if (t != shown[i] && used.add(t)) shown[i] = t;
        }
        return shown;
    }

    /** Favoris enregistrés par la radio, tels quels. */
    private static List<?> storedFavorites(Object storage, int band) {
        if (storage == null) return null;
        try {
            if (band == 4) return (List<?>) call(storage, "getDabFavorite");
            return (List<?>) storage.getClass().getMethod("getFavoriteForBand", int.class).invoke(storage, band == 0 ? 0 : 1);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Services DAB+ que le tuner capte (sa dernière liste), pour retrouver une station sous son autre code. */
    private static final class Received {
        private final List<Object> list = new ArrayList<>();
        private final Set<Long> sids = new HashSet<>();
        private final Context c = Follow.ctx();

        /** False for a station to tune at once (DabFallback, MG4Dash): never a code that is not received. */
        private final boolean latest;

        Received(Object storage, boolean latest) {
            this.latest = latest;
            try {
                List<?> l = (List<?>) call(storage, "getDabStationList");
                if (l != null) list.addAll(l);
            } catch (Throwable ignored) { }   // pas de liste : chaque station reste elle-même
            for (Object o : list) sids.add(sid(o));
        }

        /**
         * The station itself if it is received; otherwise one of its remembered codes that is received (Follow), then
         * the first station of the same name that is; nothing received: the remembered code received most recently,
         * otherwise the station itself.
         */
        Object of(Object st) {
            if (st == null) return null;
            long own = sid(st);
            if (sids.contains(own)) { Follow.ownReceived(c, own); return st; }
            if (list.isEmpty()) return latestOr(own, st);
            Set<Long> known = Follow.otherSids(c, own);
            if (!known.isEmpty()) for (Object o : list) if (known.contains(sid(o))) { Follow.otherReceived(c, own, o); return o; }
            String name = serviceName(st);
            if (name.isEmpty()) return latestOr(own, st);
            String brand = FmLogo.brand(name);
            for (Object o : list) {
                String n = serviceName(o);
                if (n.equalsIgnoreCase(name) || !brand.isEmpty() && brand.equals(FmLogo.brand(n))) {
                    Follow.otherReceived(c, own, o);
                    return o;
                }
            }
            return latestOr(own, st);
        }

        private Object latestOr(long own, Object st) {
            Object l = c == null || !latest ? null : Follow.latest(c, own);
            return l != null ? l : st;
        }
    }

    /** Station DAB+ à écouter pour celle-ci : elle-même, ou celle du même nom captée ici quand la sienne ne l'est pas. */
    static Object here(Object storage, Object st) { return storage == null ? st : new Received(storage, false).of(st); }

    /** Liste parcourue par les commandes : les favoris en mode Favoris, sinon toutes les stations. */
    static List<Object> cycle(Context c, Object storage, int band) {
        if (!favOnly(c)) return all(c, storage, band);
        List<?> f = favorites(storage, band);
        return f == null ? new ArrayList<Object>() : new ArrayList<Object>(f);
    }

    /** Toutes les stations connues de la bande, favoris compris. */
    static List<Object> all(Context c, Object storage, int band) {
        List<Object> out = new ArrayList<>();
        if (storage == null) return out;
        try {
            if (band == 4) {
                Set<Long> seen = new HashSet<>();
                List<?> list = (List<?>) call(storage, "getDabStationList");
                if (list != null) for (Object o : list) if (seen.add(serviceId(o))) out.add(o);
                List<?> f = favorites(storage, 4);
                if (f != null) for (Object o : f) if (seen.add(serviceId(o))) out.add(o);
                Collections.sort(out, new Comparator<Object>() {
                    @Override public int compare(Object x, Object y) { return dabLabel(x).compareToIgnoreCase(dabLabel(y)); }
                });
                return out;
            }
            int key = band == 0 ? 0 : 1;
            Set<Integer> hidden = c == null ? Collections.<Integer>emptySet() : channels(c, hiddenKey(key));
            TreeMap<Integer, Object> map = new TreeMap<>();
            List<?> pre = (List<?>) storage.getClass().getMethod("getPreScannedStationsForBand", int.class).invoke(storage, key);
            if (pre != null) for (Object o : pre) {
                int ch = channel(o);
                if (inBand(ch, key) && !hidden.contains(ch)) map.put(ch, o);
            }
            if (c != null) for (int ch : channels(c, foundKey(key))) {
                if (!map.containsKey(ch) && !hidden.contains(ch)) map.put(ch, station(c, ch, key));
            }
            List<?> f = favorites(storage, key);
            if (f != null) for (Object o : f) map.put(channel(o), o);
            out.addAll(map.values());
        } catch (Throwable t) {
            Log.w(TAG, "liste des stations : " + t);
        }
        return out;
    }

    /**
     * Station suivante ou précédente de la liste parcourue, ou null si elle est vide (l'appelant garde alors le
     * comportement d'origine : recherche FM / AM, station DAB+ valide suivante).
     */
    static Object next(Context c, Object storage, int band, boolean forward) {
        if (storage == null) return null;
        List<Object> list = cycle(c, storage, band);
        int n = list.size();
        if (n == 0) return null;
        try {
            int idx = -1;
            if (band == 4) {
                Object cur = call(storage, "getCurrentDabStation");
                long id = cur == null ? -1 : serviceId(cur);
                for (int i = 0; i < n; i++) if (serviceId(list.get(i)) == id) { idx = i; break; }
                if (idx < 0 && cur != null) {
                    // Station d'une autre ville restée en cours : sa place est celle de la station du même nom captée ici
                    long local = sid(here(storage, cur));
                    for (int i = 0; i < n; i++) if (serviceId(list.get(i)) == local) { idx = i; break; }
                }
                int next = idx < 0 ? (forward ? 0 : n - 1) : ((idx + (forward ? 1 : -1)) % n + n) % n;
                Object st = list.get(next);
                Object fresh = callArg(storage, "getDabStationForServiceId", st);
                Log.i(TAG, "DAB " + (next + 1) + "/" + n + (favOnly(c) ? " (favoris)" : " (toutes)"));
                return fresh != null ? fresh : st;
            }
            int cur = currentChannel(storage, band);
            for (int i = 0; i < n; i++) if (channel(list.get(i)) == cur) { idx = i; break; }
            int next;
            if (idx >= 0) next = ((idx + (forward ? 1 : -1)) % n + n) % n;
            else if (favOnly(c)) next = forward ? 0 : n - 1;
            else {
                // Fréquence hors de la liste (triée) : la plus proche dans le sens demandé
                next = forward ? 0 : n - 1;
                for (int i = 0; i < n; i++) {
                    int ch = channel(list.get(i));
                    if (forward && ch > cur) { next = i; break; }
                    if (!forward && ch < cur) next = i;
                }
            }
            Object st = list.get(next);
            if (band == 1 && favOnly(c)) Follow.aimFm(c != null ? c : Follow.ctx(), storage, channel(st));
            Log.i(TAG, (band == 0 ? "AM " : "FM ") + (next + 1) + "/" + n + " : " + channel(st) + (favOnly(c) ? " (favoris)" : " (toutes)"));
            return st;
        } catch (Throwable t) {
            Log.w(TAG, "station suivante : " + t);
            return null;
        }
    }

    // ── Favoris ─────────────────────────────────────────────────────────────

    /**
     * Favori enregistré correspondant à cette station, ou null : même fréquence, ou en DAB+ même service, sinon favori
     * d'une autre ville que cette station remplace ici.
     */
    static Object favoriteOf(Object storage, Object st, int band) {
        List<Object> f = favoritesOf(storage, st, band);
        return f.isEmpty() ? null : f.get(0);
    }

    /** Tous les favoris enregistrés pour cette station (en DAB+, celui d'ici et ceux d'autres villes). */
    private static List<Object> favoritesOf(Object storage, Object st, int band) {
        List<Object> out = new ArrayList<>();
        List<?> f = storedFavorites(storage, band);
        if (f == null || st == null) return out;
        try {
            if (band != 4) {
                int ch = channel(st);
                Context fc = band == 1 ? Follow.ctx() : null;
                int[] shown = fc != null ? fmShown(fc, f) : null;
                for (int i = 0; i < f.size(); i++) {
                    Object o = f.get(i);
                    if (shown != null ? shown[i] == ch : channel(o) == ch) out.add(o);
                }
                return out;
            }
            long id = serviceId(st);
            Received here = new Received(storage, true);
            for (Object o : f) if (serviceId(o) == id) out.add(o);
            for (Object o : f) if (serviceId(o) != id && sid(here.of(o)) == id) out.add(o);
        } catch (Throwable ignored) {}
        return out;
    }

    /** Ajoute ou retire le favori, enregistré par la radio (même base que l'étoile du lecteur). */
    static void setFavorite(Object storage, Object st, int band, boolean on) {
        try {
            // Retrait : tous les favoris qui désignent cette station, sinon son étoile resterait allumée
            List<Object> targets = on ? new ArrayList<Object>() : favoritesOf(storage, st, band);
            if (targets.isEmpty()) targets.add(st);
            String name = band == 4 ? (on ? "storeDabFavorite" : "removeDabFavorite") : (on ? "storeFavorite" : "removeFavorite");
            for (Object target : targets) {
                for (Method m : storage.getClass().getMethods()) {
                    if (m.getName().equals(name) && m.getParameterTypes().length == 1 && m.getParameterTypes()[0].isInstance(target)) {
                        m.invoke(storage, target);
                        if (!on) Follow.forget(Follow.ctx(), target, band);
                        Log.i(TAG, (on ? "favori ajouté" : "favori retiré") + (band == 4 ? " (DAB)" : " : " + channel(target)));
                        break;
                    }
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "favori : " + t);
        }
    }

    // ── Scan FM / AM ─────────────────────────────────────────────────────────

    /** Station trouvée pendant un scan : ajoutée à la liste (et plus cachée). */
    static void found(Context c, int band, int ch) {
        int key = band == 0 ? 0 : 1;
        TreeSet<Integer> f = channels(c, foundKey(key)), h = channels(c, hiddenKey(key));
        boolean changed = f.add(ch) | h.remove(ch);
        if (!changed) return;
        SharedPreferences.Editor e = prefs(c).edit();
        e.putString(foundKey(key), join(f));
        e.putString(hiddenKey(key), join(h));
        e.apply();
    }

    /**
     * Scan complet : la liste devient ce qui a été trouvé. Les stations connues mais pas retrouvées sont cachées
     * (la liste de la radio les garde), sauf les favoris, toujours affichés.
     */
    static void scanComplete(Context c, Object storage, int band, Set<Integer> seen) {
        int key = band == 0 ? 0 : 1;
        TreeSet<Integer> h = channels(c, hiddenKey(key));
        h.addAll(channels(c, foundKey(key)));
        try {
            List<?> pre = (List<?>) storage.getClass().getMethod("getPreScannedStationsForBand", int.class).invoke(storage, key);
            if (pre != null) for (Object o : pre) h.add(channel(o));
        } catch (Throwable ignored) {}
        h.removeAll(seen);
        SharedPreferences.Editor e = prefs(c).edit();
        e.putString(foundKey(key), join(seen));
        e.putString(hiddenKey(key), join(h));
        e.apply();
        Log.i(TAG, "scan " + (key == 0 ? "AM" : "FM") + " : " + seen.size() + " stations, " + h.size() + " retirées");
    }

    // ── Noms ────────────────────────────────────────────────────────────────

    /** Nom RDS de la station FM, ou le dernier reçu sur cette fréquence (vide en AM sans nom). */
    static String name(Context c, Object st) {
        Object rds = callQuiet(st, "getRds");
        Object ps = rds == null ? null : callQuiet(rds, "getProgramService");
        String n = ps == null ? "" : ps.toString().trim();
        Object ch = callQuiet(st, "getChannelNumber");
        if (n.length() < 2 && c != null && ch instanceof Number) n = prefs(c).getString(NAME_KEY + ((Number) ch).intValue(), "").trim();
        // Nom d'une autre station resté sur cette fréquence : la fréquence s'affiche en attendant le vrai nom
        if (c != null && ch instanceof Number && FmLogo.misnamed(c, ((Number) ch).intValue(), n)) return "";
        return n;
    }

    static void rememberName(Context c, int ch, String ps) {
        if (ps == null || ps.trim().length() < 2) return;
        if (ps.trim().equals(prefs(c).getString(NAME_KEY + ch, ""))) return;
        prefs(c).edit().putString(NAME_KEY + ch, ps.trim()).apply();
    }

    static String dabLabel(Object st) {
        Object n = callQuiet(st, "getServiceName");
        if (n == null || n.toString().trim().isEmpty()) n = callQuiet(st, "getEnsembleName");
        return n == null ? "DAB" : n.toString().trim();
    }

    // ── Outils ──────────────────────────────────────────────────────────────

    private static String foundKey(int key) { return key == 0 ? "rd_am_found" : "rd_fm_found"; }
    private static String hiddenKey(int key) { return key == 0 ? "rd_am_hidden" : "rd_fm_hidden"; }

    private static boolean inBand(int ch, int key) {
        return key == 0 ? ch >= AM_MIN && ch <= AM_MAX : ch >= FM_MIN && ch <= FM_MAX;
    }

    /** Station FM / AM construite pour une fréquence trouvée par Radio Dash, avec son dernier nom connu. */
    static Object station(Context c, int ch, int key) throws Exception {
        Class<?> rs = Class.forName("com.android.car.radio.service.RadioStation");
        Class<?> rdsCls = Class.forName("com.android.car.radio.service.RadioRds");
        String kept = key == 1 ? prefs(c).getString(NAME_KEY + ch, "").trim() : "";
        Object rds = kept.length() >= 2 ? rdsCls.getConstructor(String.class, String.class, String.class).newInstance(kept, null, null) : null;
        return rs.getConstructor(int.class, int.class, int.class, rdsCls).newInstance(ch, 0, key, rds);
    }

    static TreeSet<Integer> channels(Context c, String key) {
        TreeSet<Integer> s = new TreeSet<>();
        for (String v : prefs(c).getString(key, "").split(",")) {
            try { if (!v.trim().isEmpty()) s.add(Integer.parseInt(v.trim())); } catch (NumberFormatException ignored) {}
        }
        return s;
    }

    private static String join(Set<Integer> s) {
        StringBuilder b = new StringBuilder();
        for (int ch : s) { if (b.length() > 0) b.append(','); b.append(ch); }
        return b.toString();
    }

    static int currentChannel(Object storage, int band) {
        try {
            return ((Number) storage.getClass().getMethod("getStoredRadioChannel", int.class).invoke(storage, band == 0 ? 0 : 1)).intValue();
        } catch (Throwable t) {
            return -1;
        }
    }

    static int channel(Object station) throws Exception {
        return ((Number) call(station, "getChannelNumber")).intValue();
    }

    /** Nom du service DAB+, vide s'il n'est pas connu (jamais celui du multiplex, commun à toutes ses stations). */
    private static String serviceName(Object st) {
        Object n = callQuiet(st, "getServiceName");
        return n == null ? "" : n.toString().trim();
    }

    /** Code du service DAB+, -1 s'il ne se lit pas. */
    private static long sid(Object station) {
        Object id = callQuiet(station, "getServiceId");
        return id instanceof Number ? ((Number) id).longValue() : -1;
    }

    static long serviceId(Object station) throws Exception {
        return ((Number) call(station, "getServiceId")).longValue();
    }

    private static Object call(Object target, String name) throws Exception {
        return target.getClass().getMethod(name).invoke(target);
    }

    private static Object callQuiet(Object target, String name) {
        try { return target == null ? null : call(target, name); } catch (Throwable t) { return null; }
    }

    private static Object callArg(Object target, String name, Object arg) {
        try {
            for (Method m : target.getClass().getMethods()) {
                if (m.getName().equals(name) && m.getParameterTypes().length == 1 && m.getParameterTypes()[0].isInstance(arg)) {
                    return m.invoke(target, arg);
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }
}
