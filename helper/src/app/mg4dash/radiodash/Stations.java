package app.mg4dash.radiodash;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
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
 * Favori d'une autre ville (MG4Radio #33) : la même station peut y avoir une autre fréquence FM (Follow), ou un autre code
 * DAB+ (triple j à Canberra et à Melbourne, DabCodes). Le favori désigne alors la station d'ici, partout (cases, étoile,
 * volant, pont) : en DAB+, celle de ses codes que le tuner capte, sinon celle du même nom, sinon sa version de la ville
 * (« NRJ PARIS » pour « NRJ », LocalName) ; en FM, la fréquence où son code RDS a été reçu. Le favori enregistré n'est pas
 * modifié : de retour chez soi, il reprend sa station.
 *
 * Appelé depuis l'activité et depuis le service radio (même processus) : accès par réflexion aux classes de l'appli.
 * Bandes : 4 = DAB+, 1 = FM, 0 = AM.
 */
final class Stations {
    private static final String TAG = "RadioDash";
    static final String PREFS = "radio_dash";
    private static final String FAV_ONLY = "rd_fav_only";
    static final String NAME_KEY = "rd_fm_name_";
    static final String AM_NAME_KEY = "rd_am_name_";
    static final int FM_MIN = 87500, FM_MAX = 108000, AM_MIN = 522, AM_MAX = 1710;

    private Stations() {}

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    /** Contexte de l'appli quand l'appelant n'en a pas (service : seulement RadioStorage sous la main). */
    static Context app() {
        try {
            Class<?> at = Reflect.cls("android.app.ActivityThread");
            Method m = Reflect.method(at, "currentApplication");
            return m == null ? null : (Context) m.invoke(null);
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

    /** Favoris de la bande, chacun sur la station qu'il désigne ici ; une seule entrée par station. */
    static List<?> favorites(Object storage, int band) {
        return favorites(Follow.ctx(), storage, band);
    }

    /** Favoris de la bande, avec un contexte explicite pour lire l'ordre personnalisé même hors activité. */
    static List<?> favorites(Context c, Object storage, int band) {
        Context ctx = c != null ? c : Follow.ctx();
        if (band == 1) {
            List<Follow.Fm> fm = fmFavorites(ctx, storage);
            if (fm == null) return null;
            List<Object> out = new ArrayList<>();
            Set<Integer> seen = new HashSet<>();
            for (int i = 0; i < fm.size(); i++)
                if (Follow.owns(fm, i) && seen.add(fm.get(i).khz)) out.add(station(ctx, fm.get(i)));
            return out;
        }
        List<?> stored = storedFavorites(storage, band);
        if (stored == null || stored.isEmpty()) return stored;
        if (band == 0) {
            List<Object> items = new ArrayList<>(stored);
            List<Long> keys = new ArrayList<>(items.size());
            for (Object f : items) keys.add((long) Follow.khzOf(f));
            return applyOrder(items, favoriteOrder(ctx, 0), keys);
        }
        if (band != 4) return stored;
        List<Object> ordered = new ArrayList<>(stored);
        List<Long> storedKeys = new ArrayList<>(ordered.size());
        for (Object f : ordered) storedKeys.add(sid(f));
        ordered = applyOrder(ordered, favoriteOrder(ctx, 4), storedKeys);
        Received here = new Received(storage, ordered);
        List<Object> out = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (Object f : ordered) {
            Object st = here.of(f);
            if (seen.add(sid(st))) out.add(st);
        }
        return out;
    }

    /** Tous les favoris FM, dans leur ordre, avec la fréquence et la station de chacun ici ; null si la radio n'en donne pas. */
    static List<Follow.Fm> fmFavorites(Context c, Object storage) {
        List<?> stored = storedFavorites(storage, 1);
        if (stored == null) return null;
        List<Follow.Fm> list = Follow.here(c, stored);
        List<Long> keys = new ArrayList<>(list.size());
        for (Follow.Fm f : list) keys.add((long) f.saved);
        return applyOrder(list, favoriteOrder(c, 1), keys);
    }

    /** Station à montrer et à accorder pour un favori FM : lui-même, ou celle de sa fréquence d'ici. */
    static Object station(Context c, Follow.Fm f) {
        if (f.khz == f.saved || c == null) return f.stored;
        try { return station(c, f.khz, 1); } catch (Throwable t) { return f.stored; }
    }

    /**
     * Nom d'un favori FM : celui de sa station, jamais celui d'une autre station entendue sur sa fréquence. Vide si aucun
     * n'est connu (la case montre alors la fréquence).
     */
    static String name(Context c, Follow.Fm f) {
        String n = f.other ? "" : name(c, station(c, f));
        if (n.isEmpty() && f.pi > 0) n = Follow.source.name(c, f.pi);
        if (n.isEmpty() && f.pi > 0 && Follow.source.nameSuits(c, f.pi, Follow.savedName(f.stored))) n = Follow.savedName(f.stored);
        return n;
    }

    /** Favoris enregistrés par la radio, tels quels. */
    static List<?> storedFavorites(Object storage, int band) {
        if (storage == null) return null;
        try {
            if (band == 4) return (List<?>) call(storage, "getDabFavorite");
            Method m = Reflect.method(storage.getClass(), "getFavoriteForBand", int.class);
            return m == null ? null : (List<?>) m.invoke(storage, band == 0 ? 0 : 1);
        } catch (Throwable t) {
            return null;
        }
    }

    // ── Liste DAB+ du tuner ─────────────────────────────────────────────────

    /** Une liste du tuner, avec de quoi y retrouver une station sans la relire à chaque affichage ; jamais modifiée. */
    private static final class DabList {
        final List<Object> stations;
        /** Donnée par le tuner depuis le démarrage ; faux pour celle que la radio a gardée : elle ne dit rien d'ici. */
        final boolean live;
        private final Map<String, Object> byKey = new HashMap<>();
        private final Map<Long, List<Object>> bySid = new HashMap<>();
        private final String[] names, brands, cores;
        /** Marques de ces stations, et de leurs réseaux. */
        final Set<String> known = new HashSet<>();

        DabList(List<Object> stations, boolean live) {
            this.stations = stations;
            this.live = live;
            names = new String[stations.size()];
            brands = new String[stations.size()];
            cores = new String[stations.size()];
            for (int i = 0; i < names.length; i++) {
                Object o = stations.get(i);
                names[i] = serviceName(o);
                brands[i] = FmLogo.brand(names[i]);
                cores[i] = LocalName.core(names[i], multiplex(o));
                known.add(brands[i]);
                known.add(LocalName.network(names[i], multiplex(o)));
                if (!byKey.containsKey(DabCodes.keyOf(o))) byKey.put(DabCodes.keyOf(o), o);
                List<Object> same = bySid.get(sid(o));
                if (same == null) bySid.put(sid(o), same = new ArrayList<>());
                same.add(o);
            }
        }

        /** La station exacte (service, multiplex, fréquence) ; null si le tuner ne la capte pas, ou si elle est restée sans son. */
        Object at(String key) {
            Object o = byKey.get(key);
            return o == null || DabCodes.isSilent(o) ? null : o;
        }

        /** Le même service sous n'importe quel multiplex. */
        Object at(long sid) {
            List<Object> same = bySid.get(sid);
            if (same != null) for (Object o : same) if (!DabCodes.isSilent(o)) return o;
            return null;
        }

        /** Le premier service du même nom (à la casse près, ou même marque) ; jamais pour un service sans nom. */
        Object named(String name) {
            String brand = FmLogo.brand(name);
            for (int i = 0; i < names.length; i++) if (named(i, name, brand) && !DabCodes.isSilent(stations.get(i))) return stations.get(i);
            return null;
        }

        private boolean named(int i, String name, String brand) {
            return !name.isEmpty() && (names[i].equalsIgnoreCase(name) || !brand.isEmpty() && brand.equals(brands[i]));
        }

        /** Tous les codes de cette station dans la liste : ceux de ces services, et ceux du même nom. */
        List<Object> all(String name, List<DabCodes.Code> codes) {
            String brand = FmLogo.brand(name);
            List<Object> out = new ArrayList<>();
            for (int i = 0; i < names.length; i++)
                if (named(i, name, brand) || DabCodes.has(codes, sid(stations.get(i)))) out.add(stations.get(i));
            return out;
        }

        /** Les stations du même réseau sous un autre nom (LocalName.core) : « NRJ PARIS » pour « NRJ », et l'inverse. */
        List<Object> sisters(String name, String core) {
            String brand = FmLogo.brand(name);
            List<Object> out = new ArrayList<>();
            if (!core.isEmpty()) for (int i = 0; i < names.length; i++)
                if (core.equals(cores[i]) && !named(i, name, brand)) out.add(stations.get(i));
            return out;
        }
    }

    private static boolean sameName(String a, String b) {
        if (a.isEmpty() || a.equalsIgnoreCase(b)) return !a.isEmpty();
        String brand = FmLogo.brand(a);
        return !brand.isEmpty() && brand.equals(FmLogo.brand(b));
    }

    /**
     * Dernière liste donnée par le tuner (DabFollow.list). La radio vide la sienne un instant à chaque renouvellement (toutes
     * les 21 à 24 s en DAB+) : la relire à ce moment ferait croire que plus rien n'est capté.
     */
    private static volatile DabList given;
    /** Avant la première liste du tuner : celle que la radio a gardée du trajet d'avant. */
    private static volatile DabList kept;

    static void given(List<Object> stations) { given = new DabList(stations, true); }

    /** Tests : listes oubliées, comme au démarrage de la radio. */
    static void reset() { given = kept = null; }

    private static DabList dabList(Object storage) {
        DabList l = given;
        if (l != null) return l;
        List<Object> now = new ArrayList<>();
        try {
            List<?> r = (List<?>) call(storage, "getDabStationList");
            if (r != null) now.addAll(r);
        } catch (Throwable ignored) { }   // pas de liste : chaque station reste elle-même
        l = kept;
        if (l == null || !l.stations.equals(now)) kept = l = new DabList(now, false);
        return l;
    }

    /**
     * Ce que le tuner capte, pour retrouver une station sous son autre code, ou sous le nom d'une autre ville : cette dernière
     * n'est pas tout à fait la même station, elle ne sert que faute de mieux, et jamais si elle a sa propre étoile.
     */
    private static final class Received {
        private final DabList list;
        private final List<?> stored;
        private final Context c = Follow.ctx();

        Received(Object storage) {
            this(storage, storedFavorites(storage, 4));
        }

        Received(Object storage, List<?> stored) {
            list = dabList(storage);
            this.stored = stored;
        }

        /** Codes d'un favori, du plus récent au plus ancien, sans ceux des stations qui ont leur propre étoile. */
        List<DabCodes.Code> codes(Object favourite) {
            List<DabCodes.Code> all = DabCodes.of(c, favourite), own = own(favourite, all), out = new ArrayList<>();
            for (DabCodes.Code k : all) if (own.contains(k) || !starred(k.sid, k.name)) out.add(k);
            return out;
        }

        /** Parmi ces codes, ceux de la station elle-même : même nom, ou même service que l'un de ceux-là. */
        List<DabCodes.Code> own(Object favourite, List<DabCodes.Code> codes) {
            Set<Long> sids = new HashSet<>(Collections.singleton(sid(favourite)));
            for (DabCodes.Code k : codes) if (sameName(serviceName(favourite), k.name)) sids.add(k.sid);
            List<DabCodes.Code> out = new ArrayList<>();
            for (DabCodes.Code k : codes) if (sids.contains(k.sid)) out.add(k);
            return out;
        }

        private boolean starred(long sid, String name) {
            if (stored != null) for (Object f : stored) if (sid(f) == sid || sameName(serviceName(f), name)) return true;
            return false;
        }

        /** Stations captées qui peuvent remplacer celle-ci : ses versions d'autres villes, sans celles qui ont leur propre étoile. */
        List<Object> sisters(Object station) {
            List<Object> out = new ArrayList<>();
            for (Object o : list.sisters(serviceName(station), LocalName.core(serviceName(station), multiplex(station))))
                if (!starred(sid(o), serviceName(o))) out.add(o);
            return out;
        }

        /**
         * Station du favori captée ici : celle qu'on écoute déjà pour lui, sinon l'un de ses codes, le dernier qui a marché
         * d'abord, sinon le même service ailleurs, puis le même nom, et enfin sa version d'une autre ville.
         */
        Object received(Object favourite, List<DabCodes.Code> codes) {
            if (list.stations.isEmpty() || !list.live && codes.size() > 1) return null;   // liste d'avant : le dernier code qui a marché vaut mieux
            Object o = list.at(DabFollow.aimed(sid(favourite)));
            if (o != null) return o;
            List<DabCodes.Code> own = own(favourite, codes);
            for (DabCodes.Code k : own) if ((o = list.at(k.key)) != null) return o;
            for (DabCodes.Code k : own) if ((o = list.at(k.sid)) != null) return o;
            if ((o = list.named(serviceName(favourite))) != null) return o;
            List<DabCodes.Code> others = announced(favourite, codes);
            if (!others.isEmpty()) return list.at(others.get(0).key);
            for (Object s : sisters(favourite)) if (!DabCodes.isSilent(s)) return s;
            return null;
        }

        /** Codes du favori que le tuner capte, sans ceux restés sans son : d'abord ceux de la station elle-même. */
        List<DabCodes.Code> announced(Object favourite, List<DabCodes.Code> codes) {
            List<DabCodes.Code> own = own(favourite, codes), out = new ArrayList<>(), others = new ArrayList<>();
            for (DabCodes.Code k : codes) if (list.at(k.key) != null) (own.contains(k) ? out : others).add(k);
            out.addAll(others);
            return out;
        }

        /**
         * Station qu'un favori désigne ici : celle que le tuner capte, notée en passant comme son dernier code ; rien de capté :
         * le dernier code qui a marché.
         */
        Object of(Object favourite) {
            List<DabCodes.Code> codes = codes(favourite);
            Object o = received(favourite, codes);
            if (o != null) {
                DabCodes.received(c, favourite, o);
                return o;
            }
            DabCodes.Code last = codes.get(0);
            Object st = last.is(favourite) ? null : last.station();
            return st != null ? st : favourite;
        }

        /** Vrai si le favori est cette station : l'un de ses codes à elle, ou celle qu'il désigne ici. */
        boolean is(Object favourite, long sid) {
            return DabCodes.has(own(favourite, DabCodes.of(c, favourite)), sid) || sid(of(favourite)) == sid;
        }

        /** Favori qui est cette station : d'abord celui enregistré sous ce service ; null si aucun. */
        Object favourite(Object st) {
            if (stored == null || st == null) return null;
            long id = sid(st);
            for (Object f : stored) if (sid(f) == id) return f;
            for (Object f : stored) if (is(f, id)) return f;
            return null;
        }
    }

    /**
     * Station DAB+ à écouter pour celle-ci : elle-même si le tuner la capte, sinon celle qui la remplace ici (Received) ; rien
     * de capté : elle-même.
     */
    static Object here(Object storage, Object st) {
        if (storage == null || st == null) return st;
        Received r = new Received(storage);
        Object o = r.list.at(DabCodes.keyOf(st));
        if (o != null) return o;
        Object f = r.favourite(st);
        List<DabCodes.Code> codes = f != null ? r.codes(f) : Collections.singletonList(DabCodes.Code.of(st));
        o = r.received(f != null ? f : st, codes);
        return o != null ? o : st;
    }

    /** Service (SId) de la case qui représente cette station DAB+ : celle de son favori s'il en désigne une autre ici. */
    static long tileSid(Object storage, Object st) {
        if (storage == null || st == null) return -1;
        Received r = new Received(storage);
        Object f = r.favourite(st);
        return sid(f != null ? r.of(f) : st);
    }

    /** Index réutilisable des favoris DAB+ pour une passe de liste (O(F) une fois au lieu de O(N × F)). */
    static final class DabFavIndex {
        private final Map<Long, Object> bySid = new HashMap<>();

        DabFavIndex(Object storage) {
            if (storage == null) return;
            List<?> raw = storedFavorites(storage, 4);
            if (raw == null || raw.isEmpty()) return;
            List<Object> favs = new ArrayList<Object>(raw);
            Received here = new Received(storage, favs);
            for (Object f : favs) {
                if (f == null) continue;
                long fsid = sid(f);
                if (!bySid.containsKey(fsid)) bySid.put(fsid, f);
            }
            for (Object f : favs) {
                if (f == null) continue;
                List<DabCodes.Code> codes = DabCodes.of(here.c, f);
                for (DabCodes.Code k : here.own(f, codes)) {
                    if (!bySid.containsKey(k.sid)) bySid.put(k.sid, f);
                }
                long localSid = sid(here.of(f));
                if (!bySid.containsKey(localSid)) bySid.put(localSid, f);
            }
        }

        Object favourite(Object st) {
            return st == null || bySid.isEmpty() ? null : bySid.get(sid(st));
        }

        boolean isFavorite(Object st) { return favourite(st) != null; }

        long orderKey(Object st) {
            Object f = favourite(st);
            return sid(f != null ? f : st);
        }
    }

    static DabFavIndex dabFavIndex(Object storage) { return new DabFavIndex(storage); }

    /** Favori enregistré qui est cette station DAB+, null si aucun. */
    static Object dabFavourite(Object storage, Object st) { return storage == null ? null : new Received(storage).favourite(st); }

    /** Codes sous lesquels écouter un favori DAB+, le dernier qui a marché d'abord. */
    static List<DabCodes.Code> codes(Object storage, Object favourite) { return new Received(storage).codes(favourite); }

    /** Ceux que le tuner capte. */
    static List<DabCodes.Code> captured(Object storage, Object favourite) {
        Received r = new Received(storage);
        return r.list.live ? r.announced(favourite, r.codes(favourite)) : new ArrayList<DabCodes.Code>();
    }

    /** Un autre code du favori de cette station, chacun son tour (n) ; null si elle n'en a pas d'autre. */
    static Object otherCode(Object storage, Object st, int n) {
        Object f = dabFavourite(storage, st);
        if (f == null) return null;
        List<DabCodes.Code> others = new ArrayList<>();
        for (DabCodes.Code k : codes(storage, f)) if (!k.is(st)) others.add(k);
        return others.isEmpty() ? null : others.get(n % others.size()).station();
    }

    /**
     * Nouvelle liste du tuner : chaque favori DAB+ retient les codes sous lesquels sa station est captée. Entre deux villes elle
     * l'est souvent sous les deux : l'autre code est ainsi prêt quand celui qu'on écoute se perd.
     */
    static void learn(Object storage) {
        List<?> stored = storedFavorites(storage, 4);
        if (stored == null || stored.isEmpty()) return;
        List<Object> favs = new ArrayList<Object>(stored);
        Received r = new Received(storage, favs);
        for (Object f : favs) {
            r.of(f);
            for (Object o : r.list.all(serviceName(f), r.own(f, DabCodes.of(r.c, f)))) DabCodes.also(r.c, f, o);
            for (Object o : r.sisters(f)) DabCodes.also(r.c, f, o);
        }
    }

    /**
     * Vrai si une station DAB+ (liste du tuner, favoris) porte ce nom, ou si c'est celui de son réseau. Le DAB+ n'abîme pas les
     * noms : reçu en FM, un tel nom est sûr (FmLogo.nameAction).
     */
    static boolean dabNamed(String name) {
        String brand = FmLogo.brand(name);
        if (brand.isEmpty()) return false;
        Object storage = DabFallback.storage();
        if (dabList(storage).known.contains(brand)) return true;
        List<?> stored = storedFavorites(storage, 4);
        if (stored != null) for (Object f : stored)
            if (brand.equals(FmLogo.brand(serviceName(f))) || brand.equals(LocalName.network(serviceName(f), multiplex(f)))) return true;
        return false;
    }

    // ── Parcours ────────────────────────────────────────────────────────────

    /** Liste parcourue par les commandes : les favoris en mode Favoris, sinon toutes les stations. */
    static List<Object> cycle(Context c, Object storage, int band) {
        if (!favOnly(c)) return all(c, storage, band);
        List<?> f = favorites(c, storage, band);
        return f == null ? new ArrayList<Object>() : new ArrayList<Object>(f);
    }

    /** Toutes les stations connues de la bande, favoris compris. */
    static List<Object> all(Context c, Object storage, int band) {
        List<Object> out = new ArrayList<>();
        if (storage == null) return out;
        try {
            if (band == 4) {
                Set<Long> seen = new HashSet<>();
                for (Object o : dabList(storage).stations) if (seen.add(serviceId(o))) out.add(o);
                List<?> f = favorites(c, storage, 4);
                if (f != null) for (Object o : f) if (seen.add(serviceId(o))) out.add(o);
                // Pré-extrait le libellé une fois par station (transformée de Schwartz : évite O(N log N) appels de réflexion)
                final Map<Object, String> labels = new java.util.IdentityHashMap<>(out.size());
                for (Object o : out) labels.put(o, dabLabel(o));
                Collections.sort(out, new Comparator<Object>() {
                    @Override public int compare(Object x, Object y) { return labels.get(x).compareToIgnoreCase(labels.get(y)); }
                });
                return out;
            }
            int key = band == 0 ? 0 : 1;
            Set<Integer> hidden = c == null ? Collections.<Integer>emptySet() : channels(c, hiddenKey(key));
            TreeMap<Integer, Object> map = new TreeMap<>();
            Method preM = Reflect.method(storage.getClass(), "getPreScannedStationsForBand", int.class);
            List<?> pre = preM == null ? null : (List<?>) preM.invoke(storage, key);
            if (pre != null) for (Object o : pre) {
                int ch = channel(o);
                if (inBand(ch, key) && !hidden.contains(ch)) map.put(ch, o);
            }
            if (c != null) for (int ch : channels(c, foundKey(key))) {
                if (!map.containsKey(ch) && !hidden.contains(ch)) map.put(ch, station(c, ch, key));
            }
            List<?> f = favorites(c, storage, key);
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
                    // Station en cours sous un autre code que celui d'ici : sa place est celle de la case de son favori
                    long local = tileSid(storage, cur);
                    if (local == id) local = sid(here(storage, cur));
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
     * Favori enregistré correspondant à cette station, ou null : celui qui désigne ici cette fréquence FM, ou en DAB+ même
     * service, sinon favori dont c'est un autre code.
     */
    static Object favoriteOf(Object storage, Object st, int band) {
        List<Object> f = favoritesOf(storage, st, band);
        return f.isEmpty() ? null : f.get(0);
    }

    /** Tous les favoris enregistrés pour cette station (en DAB+, celui d'ici et ceux d'autres villes). */
    private static List<Object> favoritesOf(Object storage, Object st, int band) {
        if (band != 4) return favoritesAt(storage, Follow.khzOf(st), band);
        List<Object> out = new ArrayList<>();
        List<?> f = storedFavorites(storage, band);
        if (f == null || st == null) return out;
        try {
            long id = serviceId(st);
            List<Object> favs = new ArrayList<Object>(f);
            Received here = new Received(storage, favs);
            for (Object o : favs) if (serviceId(o) == id) out.add(o);
            for (Object o : favs) if (serviceId(o) != id && here.is(o, id)) out.add(o);
        } catch (Throwable ignored) {}
        return out;
    }

    /** Favoris FM ou AM enregistrés qui désignent ici cette fréquence. */
    static List<Object> favoritesAt(Object storage, int ch, int band) {
        List<Object> out = new ArrayList<>();
        List<?> f = storedFavorites(storage, band);
        if (f == null || ch <= 0) return out;
        if (band == 1) {
            List<Follow.Fm> fm = Follow.here(Follow.ctx(), f);
            for (int i = 0; i < fm.size(); i++) if (fm.get(i).khz == ch && Follow.owns(fm, i)) out.add(fm.get(i).stored);
        } else for (Object o : f) if (Follow.khzOf(o) == ch) out.add(o);
        return out;
    }

    /** Ajoute ou retire le favori, enregistré par la radio (même base que l'étoile du lecteur) ; ce qu'il avait appris repart de zéro. */
    static void setFavorite(Object storage, Object st, int band, boolean on) {
        try {
            // Retrait : tous les favoris qui désignent cette station, sinon son étoile resterait allumée
            List<Object> targets = on ? new ArrayList<Object>() : favoritesOf(storage, st, band);
            if (targets.isEmpty()) targets.add(st);
            for (Object target : targets) store(storage, target, band, on);
        } catch (Throwable t) {
            Log.w(TAG, "favori : " + t);
        }
    }

    /** Ajoute ou retire ce favori-là, tel que la radio l'enregistre. */
    static void store(Object storage, Object target, int band, boolean on) {
        String name = band == 4 ? (on ? "storeDabFavorite" : "removeDabFavorite") : (on ? "storeFavorite" : "removeFavorite");
        try {
            for (Method m : storage.getClass().getMethods()) {
                if (!m.getName().equals(name) || m.getParameterTypes().length != 1 || !m.getParameterTypes()[0].isInstance(target)) continue;
                m.invoke(storage, target);
                if (band == 4) {
                    DabFollow.stop();
                    DabCodes.forget(Follow.ctx(), target);
                } else if (band == 1) Follow.starred(Follow.ctx(), target, on);
                Log.i(TAG, (on ? "favori ajouté" : "favori retiré") + (band == 4 ? " (DAB)" : " : " + channel(target)));
                return;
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

    /** Clé d'ordre d'une station DAB+ affichée dans les favoris (SId du favori enregistré, sinon son propre SId). */
    static long dabFavoriteOrderKey(Object storage, Object displayedSt) {
        Object f = dabFavourite(storage, displayedSt);
        return sid(f != null ? f : displayedSt);
    }

    private static String orderKey(int band) { return "rd_fav_order_" + band; }

    static String favoriteOrderStamp(Context c, int band) {
        return c == null ? "" : prefs(c).getString(orderKey(band), "");
    }

    static List<Long> favoriteOrder(Context c, int band) {
        List<Long> out = new ArrayList<>();
        if (c == null) return out;
        String raw = prefs(c).getString(orderKey(band), "");
        if (raw == null || raw.trim().isEmpty()) return out;
        for (String v : raw.split(",")) {
            try { if (!v.trim().isEmpty()) out.add(Long.parseLong(v.trim())); } catch (NumberFormatException ignored) {}
        }
        return out;
    }

    static void saveFavoriteOrder(Context c, int band, List<Long> keys) {
        if (c == null || keys == null) return;
        StringBuilder b = new StringBuilder();
        for (Long k : keys) {
            if (k == null) continue;
            if (b.length() > 0) b.append(',');
            b.append(k);
        }
        prefs(c).edit().putString(orderKey(band), b.toString()).apply();
    }

    static <T> List<T> applyOrder(List<T> items, List<Long> order, List<Long> keys) {
        if (items == null || items.size() <= 1 || order == null || order.isEmpty() || keys == null || keys.size() != items.size()) {
            return items;
        }
        List<T> out = new ArrayList<>(items.size());
        boolean[] used = new boolean[items.size()];
        for (Long wanted : order) {
            if (wanted == null) continue;
            for (int i = 0; i < items.size(); i++) {
                if (!used[i] && wanted.equals(keys.get(i))) {
                    used[i] = true;
                    out.add(items.get(i));
                    break;
                }
            }
        }
        for (int i = 0; i < items.size(); i++) {
            if (!used[i]) out.add(items.get(i));
        }
        return out;
    }

    static void moveFavorite(Context c, int band, List<Long> currentKeys, int from, int to) {
        if (c == null || currentKeys == null || from < 0 || to < 0 || from >= currentKeys.size() || to >= currentKeys.size() || from == to) return;
        List<Long> next = new ArrayList<>(currentKeys);
        Long moved = next.remove(from);
        next.add(to, moved);
        saveFavoriteOrder(c, band, next);
    }

    /** Nom personnalisé d'une station AM (#35 #12), vide si aucun. */
    static String amName(Context c, int khz) {
        if (c == null || khz <= 0) return "";
        String n = prefs(c).getString(AM_NAME_KEY + khz, "");
        return n == null ? "" : n.trim();
    }

    static void setAmName(Context c, int khz, String name) {
        if (c == null || khz <= 0) return;
        String clean = name == null ? "" : name.trim();
        SharedPreferences.Editor e = prefs(c).edit();
        if (clean.isEmpty()) e.remove(AM_NAME_KEY + khz);
        else e.putString(AM_NAME_KEY + khz, clean);
        e.apply();
    }

    /** Nom RDS de la station FM, ou nom personnalisé AM (#35 #12). */
    static String name(Context c, Object st) {
        Object ch = callQuiet(st, "getChannelNumber");
        Object band = callQuiet(st, "getRadioBand");
        if (ch instanceof Number) {
            int khz = ((Number) ch).intValue();
            boolean isAm = band instanceof Number ? ((Number) band).intValue() == 0 : (khz >= AM_MIN && khz <= AM_MAX);
            if (isAm && khz > 0) return amName(c, khz);
        }
        Object rds = callQuiet(st, "getRds");
        Object ps = rds == null ? null : callQuiet(rds, "getProgramService");
        String n = ps == null ? "" : ps.toString().trim();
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
        Class<?> rs = Reflect.cls("com.android.car.radio.service.RadioStation");
        Class<?> rdsCls = Reflect.cls("com.android.car.radio.service.RadioRds");
        String kept = key == 1 ? prefs(c).getString(NAME_KEY + ch, "").trim() : "";
        Object rds = kept.length() >= 2 ? Reflect.ctor(rdsCls, String.class, String.class, String.class).newInstance(kept, null, null) : null;
        return Reflect.ctor(rs, int.class, int.class, int.class, rdsCls).newInstance(ch, 0, key, rds);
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
            Method m = Reflect.method(storage.getClass(), "getStoredRadioChannel", int.class);
            return m == null ? -1 : ((Number) m.invoke(storage, band == 0 ? 0 : 1)).intValue();
        } catch (Throwable t) {
            return -1;
        }
    }

    static int channel(Object station) throws Exception {
        return ((Number) call(station, "getChannelNumber")).intValue();
    }

    /** Nom du service DAB+, vide s'il n'est pas connu (jamais celui du multiplex, commun à toutes ses stations). */
    static String serviceName(Object st) { return text(callQuiet(st, "getServiceName")); }

    /** Nom du multiplex d'une station DAB+, vide s'il n'est pas connu. */
    static String multiplex(Object st) { return text(callQuiet(st, "getEnsembleName")); }

    private static String text(Object s) { return s == null ? "" : s.toString().trim(); }

    /** Le nom d'une station DAB+ affichée : c'est lui qui relie à la FM quand le code diffère. */
    static void label(Object st) {
        String name = serviceName(st);
        if (!name.isEmpty()) FmLogo.label(sid(st), name, multiplex(st));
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
        java.lang.reflect.Method m = Reflect.method(target.getClass(), name);
        if (m == null) throw new NoSuchMethodException(name);
        return m.invoke(target);
    }

    private static Object callQuiet(Object target, String name) {
        return Reflect.call(target, name);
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
