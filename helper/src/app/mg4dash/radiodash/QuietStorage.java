package app.mg4dash.radiodash;

import android.content.SharedPreferences;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lectures de RadioStorage (la base de la radio d'origine) sans sa trace. getStoredRadioBand, getFavoriteForBand et
 * getPreScannedStationsForBand écrivent une ligne de journal à chaque appel, et Radio Dash les appelle souvent : la
 * boucle de l'écran toutes les 2 s, des rafales de 14 en touchant la grille, 4 par demi-seconde pendant un scan. Ces
 * lignes parlent de « Band » : elles remplissaient les 120 lignes radio du journal exporté par MG4Dash, qui ne gardait
 * plus qu'une minute (MG4Radio #33, 21/12/2026). Ici, mêmes valeurs lues dans les mêmes champs que ces méthodes
 * (préférence « radio_band », listes des favoris et des stations trouvées) ; la méthode d'origine reste le secours si
 * un champ manque (autre version de la radio, simulations des tests).
 */
final class QuietStorage {
    private QuietStorage() {}

    /** Préférence lue par getStoredRadioBand, avec la même valeur par défaut (FM). */
    static final String BAND_KEY = "radio_band";
    static final int BAND_DEFAULT = 1;

    /** Champ trouvé, ou ce repère pour un champ absent (pas de nouvelle recherche à chaque appel). */
    private static final Object MISSING = new Object();
    private static final Map<String, Object> fields = new ConcurrentHashMap<>();

    /** Bande enregistrée par la radio (AM 0, FM 1, DAB 4), comme getStoredRadioBand. */
    static int band(Object storage) throws Exception {
        Object prefs = value(storage, "sSharedPref", true);
        if (prefs instanceof SharedPreferences) return ((SharedPreferences) prefs).getInt(BAND_KEY, BAND_DEFAULT);
        return ((Number) storage.getClass().getMethod("getStoredRadioBand").invoke(storage)).intValue();
    }

    /** Bande enregistrée, ou {@code otherwise} si la base ne répond pas. */
    static int band(Object storage, int otherwise) {
        try { return storage == null ? otherwise : band(storage); } catch (Throwable t) { return otherwise; }
    }

    /** Favoris d'une bande, comme getFavoriteForBand : AM 0, FM 1, toute autre bande la liste commune. */
    static List<?> favorites(Object storage, int band) throws Exception {
        String name = band == 0 ? "mFavoriteForAM" : band == 1 ? "mFavoriteForFM" : "mFavorite";
        Object v = value(storage, name, false);
        if (v != MISSING) return (List<?>) v;
        return (List<?>) storage.getClass().getMethod("getFavoriteForBand", int.class).invoke(storage, band);
    }

    /** Stations trouvées d'une bande, comme getPreScannedStationsForBand : AM 0, FM 1, rien pour les autres. */
    static List<?> preScanned(Object storage, int band) throws Exception {
        if (band == 0 || band == 1) {
            Object v = value(storage, band == 0 ? "mPreScannedForAM" : "mPreScannedForFM", false);
            if (v != MISSING) return (List<?>) v;
        }
        return (List<?>) storage.getClass().getMethod("getPreScannedStationsForBand", int.class).invoke(storage, band);
    }

    /**
     * Valeur d'un champ de la base (statique ou de l'objet), ou {@link #MISSING} si cette classe ne l'a pas. Un
     * champ statique pas encore rempli rend null : l'appelant passe alors par la méthode d'origine.
     */
    private static Object value(Object storage, String name, boolean isStatic) throws IllegalAccessException {
        Class<?> c = storage.getClass();
        String key = c.getName() + '#' + name;
        Object f = fields.get(key);
        if (f == null) {
            f = MISSING;
            try {
                Field found = c.getDeclaredField(name);
                if (java.lang.reflect.Modifier.isStatic(found.getModifiers()) == isStatic) {
                    found.setAccessible(true);
                    f = found;
                }
            } catch (NoSuchFieldException | SecurityException ignored) {}
            fields.put(key, f);
        }
        if (f == MISSING) return MISSING;
        return ((Field) f).get(isStatic ? null : storage);
    }
}
