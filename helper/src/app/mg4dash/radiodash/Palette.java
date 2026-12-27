package app.mg4dash.radiodash;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableContainer;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Thème de MG4Dash appliqué à la radio : MG4Dash publie son choix dans Settings.Global
 * ("mg4dash_theme" = "fond,boutons"). Les couleurs de Radio Dash sont celles du thème d'origine
 * (bleu nuit + bleu) ; on remplace chacune par son équivalent du thème choisi, en parcourant les
 * vues (fonds, contours, textes, teintes). Mêmes tables que i18n/theme_gen.py de MG4Dash.
 */
public final class Palette {
    private static final String TAG = "RadioDash";

    /** Couleurs d'origine de Radio Dash (l'ancien fond Nuit de MG4Dash) : celles qu'on remplace par le thème choisi. */
    private static final int[] ORIG = {0x0B0F17, 0x141B29, 0x0E1420, 0x12161F, 0x2A3142, 0x1C2231, 0x283048, 0x262D3D};

    // Fonds : haut, bas, fin du dégradé, panneau, bordure, bouton au repos, bouton appuyé, jauge éteinte.
    // 24 couleurs dans l'ordre de MG4Dash (fonds v2, 24/11 : tous teintés sauf Noir), tirées de ses themes_palette.xml
    // et themes_colors.xml ; en clair, le panneau teinté est gardé opaque
    private static final int[][] BG = {
            {0x070C1B, 0x0C1531, 0x090F23, 0x0A1229, 0x142452, 0x0E1939, 0x13224E, 0x111D43},   // 0 Night
            {0x050506, 0x0E0E10, 0x08080A, 0x121214, 0x2A2A2F, 0x1B1B1F, 0x2A2A31, 0x26262B},   // 1 Black (inchangé)
            {0x0C1015, 0x171D26, 0x10151B, 0x131820, 0x263040, 0x1B222D, 0x242E3C, 0x202835},   // 2 Charcoal
            {0x081914, 0x0E2F24, 0x0A211A, 0x0C271E, 0x184E3C, 0x11372A, 0x164A39, 0x144132},   // 3 Forest
            {0x1B060B, 0x320B15, 0x23080F, 0x2A0911, 0x531323, 0x3A0D18, 0x4F1221, 0x450F1D},   // 4 Burgundy
            {0x0A1217, 0x12212B, 0x0D171F, 0x0F1B24, 0x1E3648, 0x152632, 0x1D3444, 0x192D3B},   // 5 Slate
            {0x04171D, 0x072A36, 0x051E26, 0x06232D, 0x0C465A, 0x09313F, 0x0C4355, 0x0A3A4A},   // 6 Petrol
            {0x051C1A, 0x0A3330, 0x072422, 0x082B28, 0x105650, 0x0B3C38, 0x10514C, 0x0D4742},   // 7 Teal
            {0x051D0D, 0x083517, 0x062510, 0x072C13, 0x0E5827, 0x0A3E1B, 0x0D5425, 0x0B4920},   // 8 Emerald
            {0x0E1809, 0x1A2C11, 0x121F0C, 0x16250E, 0x2C491D, 0x1E3314, 0x29461B, 0x243D18},   // 9 Moss
            {0x161908, 0x292F0F, 0x1D210A, 0x22270C, 0x454E18, 0x303611, 0x414A17, 0x394014},   // 10 Olive
            {0x17130B, 0x2A2214, 0x1D180E, 0x231D10, 0x453921, 0x312817, 0x42361F, 0x392F1B},   // 11 Sand
            {0x1C1205, 0x33220A, 0x241807, 0x2B1C08, 0x563910, 0x3C280B, 0x513610, 0x472F0D},   // 12 Bronze
            {0x1B0F07, 0x311C0C, 0x231409, 0x29170A, 0x522E14, 0x39200E, 0x4E2C13, 0x432611},   // 13 Brown
            {0x1D0A04, 0x361307, 0x260D05, 0x2D1006, 0x5A200C, 0x3F1609, 0x551E0C, 0x4A1A0A},   // 14 Rust
            {0x1D0404, 0x360707, 0x260505, 0x2D0606, 0x5A0C0C, 0x3F0909, 0x550C0C, 0x4A0A0A},   // 15 DeepRed
            {0x1B0713, 0x310C23, 0x230919, 0x290A1E, 0x52143B, 0x390E29, 0x4E1338, 0x431131},   // 16 Wine
            {0x190819, 0x2F0F2F, 0x210A21, 0x270C27, 0x4E184E, 0x361136, 0x4A174A, 0x401440},   // 17 Plum
            {0x12071B, 0x220C31, 0x180923, 0x1C0A29, 0x381452, 0x270E39, 0x35134E, 0x2E1143},   // 18 Purple
            {0x07051C, 0x0D0A33, 0x090724, 0x0B082B, 0x161056, 0x0F0B3C, 0x151051, 0x120D47},   // 19 Indigo
            {0x03071E, 0x050D38, 0x030A28, 0x040B2F, 0x08165E, 0x061042, 0x081559, 0x07134D},   // 20 Midnight
            {0x091318, 0x10232D, 0x0B1920, 0x0D1E26, 0x1B3B4B, 0x132935, 0x1A3847, 0x16313E},   // 21 Steel
            {0x111111, 0x1F1F1F, 0x161616, 0x1A1A1A, 0x333333, 0x242424, 0x303030, 0x2A2A2A},   // 22 Graphite
            {0x15110C, 0x261F17, 0x1B1610, 0x201A13, 0x403326, 0x2D241B, 0x3C3024, 0x352A20},   // 23 WarmGrey
    };
    // Boutons : action, sélection
    private static final int[][] ACC = {
            {0x2979FF, 0x00D2FF}, {0x8E99A8, 0xCFD6DF}, {0xE53935, 0xFF8A80}, {0x00C853, 0x69F0AE}, {0xFF8F00, 0xFFC46B},
            {0x00B8D4, 0x73D8E7}, {0x00BFA5, 0x73DCCE}, {0x1DE9B6, 0x83F3D7}, {0x64DD17, 0xAAEC7F}, {0xAEEA00, 0xD2F373},
            {0xFFD600, 0xFFE873}, {0xFFC400, 0xFFDF73}, {0xFFAB00, 0xFFD173}, {0xFF6D00, 0xFFAF73}, {0xFF6E40, 0xFFAF96},
            {0xFF4081, 0xFF96BA}, {0xF50057, 0xFA73A3}, {0xD500F9, 0xE873FC}, {0xAA00FF, 0xD073FF}, {0x7C4DFF, 0xB79DFF},
            {0xB388FF, 0xD5BEFF}, {0x536DFE, 0xA0AFFE}, {0x00B0FF, 0x73D4FF}, {0x40C4FF, 0x96DFFF},
    };

    // Mode clair (mêmes tables que MG4Dash) : fonds clairs, boutons plus soutenus, textes foncés
    private static final int[][] BG_LIGHT = {
            {0xD0D9F3, 0xE7EBF9, 0xDAE1F6, 0xF5F7FC, 0x9DAFE7, 0xC8D2F1, 0xB1C0EC, 0xBAC7EE},   // 0 Night
            {0xEDEDED, 0xF8F8F8, 0xF1F1F1, 0xFFFFFF, 0xCFCFD4, 0xE6E6EA, 0xD6D6DC, 0xD9D9DE},   // 1 Black (inchangé)
            {0xDAE0EA, 0xECEFF4, 0xE2E7EE, 0xF7F8FA, 0xB1BED2, 0xD3DBE6, 0xC1CCDC, 0xC8D1DF},   // 2 Charcoal
            {0xD2F2E7, 0xE7F8F2, 0xDCF4EC, 0xF5FCFA, 0xA1E3CD, 0xCAEFE3, 0xB4E9D7, 0xBCEBDB},   // 3 Forest
            {0xF3D0D9, 0xF9E7EB, 0xF6DAE1, 0xFCF5F7, 0xE79DAF, 0xF1C8D2, 0xECB1C0, 0xEEBAC7},   // 4 Burgundy
            {0xD5E4EE, 0xE9F1F6, 0xDEEAF2, 0xF6F9FB, 0xA8C6DC, 0xCEDFEB, 0xBAD2E3, 0xC1D7E6},   // 5 Slate
            {0xD0EAF3, 0xE7F4F9, 0xDAEFF6, 0xF5FBFC, 0x9DD4E7, 0xC8E7F1, 0xB1DDEC, 0xBAE1EE},   // 6 Petrol
            {0xD0F3F0, 0xE7F9F7, 0xDAF6F4, 0xF5FCFC, 0x9DE7E0, 0xC8F1EE, 0xB1ECE7, 0xBAEEE9},   // 7 Teal
            {0xD0F3DC, 0xE7F9ED, 0xDAF6E3, 0xF5FCF7, 0x9DE7B6, 0xC8F1D6, 0xB1ECC5, 0xBAEECB},   // 8 Emerald
            {0xDDEFD4, 0xEDF7E9, 0xE5F2DE, 0xF8FBF6, 0xB9DDA6, 0xD7ECCD, 0xC7E4B9, 0xCDE7C0},   // 9 Moss
            {0xECF1D2, 0xF5F8E8, 0xF0F4DC, 0xFBFCF5, 0xD7E2A2, 0xE9EFCB, 0xE0E8B5, 0xE3EABD},   // 10 Olive
            {0xEDE5D7, 0xF5F2EA, 0xF1EBDF, 0xFBF9F6, 0xD9C9AB, 0xE9E1D0, 0xE1D5BC, 0xE4D9C3},   // 11 Sand
            {0xF3E5D0, 0xF9F1E7, 0xF6EADA, 0xFCF9F5, 0xE7C89D, 0xF1E0C8, 0xECD3B1, 0xEED8BA},   // 12 Bronze
            {0xF3DFD0, 0xF9EEE7, 0xF6E6DA, 0xFCF8F5, 0xE7BC9D, 0xF1D9C8, 0xECCAB1, 0xEECFBA},   // 13 Brown
            {0xF3D9D0, 0xF9EBE7, 0xF6E1DA, 0xFCF7F5, 0xE7AF9D, 0xF1D2C8, 0xECC0B1, 0xEEC7BA},   // 14 Rust
            {0xF3D0D0, 0xF9E7E7, 0xF6DADA, 0xFCF5F5, 0xE79D9D, 0xF1C8C8, 0xECB1B1, 0xEEBABA},   // 15 DeepRed
            {0xF3D0E6, 0xF9E7F2, 0xF6DAEC, 0xFCF5FA, 0xE79DCC, 0xF1C8E2, 0xECB1D6, 0xEEBADB},   // 16 Wine
            {0xF1D2F1, 0xF8E8F8, 0xF4DCF4, 0xFCF5FC, 0xE2A2E2, 0xEFCBEF, 0xE8B5E8, 0xEABDEA},   // 17 Plum
            {0xE5D0F3, 0xF1E7F9, 0xEADAF6, 0xF9F5FC, 0xC89DE7, 0xE0C8F1, 0xD3B1EC, 0xD8BAEE},   // 18 Purple
            {0xD3D0F3, 0xE8E7F9, 0xDDDAF6, 0xF5F5FC, 0xA39DE7, 0xCBC8F1, 0xB6B1EC, 0xBEBAEE},   // 19 Indigo
            {0xD0D6F3, 0xE7EAF9, 0xDADFF6, 0xF5F6FC, 0x9DA9E7, 0xC8CFF1, 0xB1BBEC, 0xBAC2EE},   // 20 Midnight
            {0xD4E6F0, 0xE8F2F7, 0xDDECF3, 0xF6FAFC, 0xA4CCDF, 0xCCE2ED, 0xB7D6E6, 0xBFDBE8},   // 21 Steel
            {0xE2E2E2, 0xF0F0F0, 0xE8E8E8, 0xF9F9F9, 0xC2C2C2, 0xDDDDDD, 0xCFCFCF, 0xD4D4D4},   // 22 Graphite
            {0xEAE2DA, 0xF4F0EC, 0xEEE8E2, 0xFAF9F7, 0xD2C2B1, 0xE6DDD3, 0xDCCFC1, 0xDFD4C8},   // 23 WarmGrey
    };
    private static final int[][] ACC_LIGHT = {
            {0x1E63D6, 0x0088AD}, {0x5E6878, 0x46505E}, {0xD32F2F, 0xB71C1C}, {0x00A142, 0x007F35}, {0xE67E00, 0xB86200},
            {0x00869B, 0x006676}, {0x008A77, 0x00695B}, {0x118669, 0x0D6650}, {0x3B830E, 0x2D640A}, {0x5B7B00, 0x455D00},
            {0x846F00, 0x645400}, {0x8C6C00, 0x6B5200}, {0x9B6800, 0x764F00}, {0xCF5800, 0x9D4300}, {0xC75632, 0x974126},
            {0xD6366C, 0xB22D5A}, {0xCE0049, 0xAC003D}, {0xB300D1, 0x9500AE}, {0x8F00D6, 0x7700B2}, {0x6841D6, 0x5736B2},
            {0x7D5FB2, 0x5F4887}, {0x465CD5, 0x3A4CB2}, {0x0083BD, 0x006490}, {0x287A9F, 0x1E5D79},
    };
    private static final int TEXT_DARK = 0x141922;

    private static final Map<Integer, Integer> MAP = new HashMap<>();
    private static int bgIndex = 0;
    private static boolean lightMode = false;
    /** Thème clair publié par MG4Dash. */
    public static boolean isLight() { return lightMode; }
    /** Barre verticale à gauche choisie dans MG4Dash (4e champ de mg4dash_theme). */
    public static boolean verticalDock = false;
    /** Lecteur choisi dans MG4Dash (5e champ) : 0 = Immersif (défaut), 1 = Classique. */
    public static int mediaStyle = 0;
    /** Barre verticale large (réglage « barre large » de MG4Dash, 6e champ) : agrandie comme en Grand affichage. */
    public static boolean wideBar = false;
    /** Grand affichage de MG4Dash (12e champ) : la barre y est agrandie, réglage « barre large » ou non. */
    public static boolean bigDisplay = false;
    /** Style doux (« Soft ») de MG4Dash (13e champ) : barre opaque sans bordure et coins très arrondis. */
    public static boolean softStyle = false;
    /** Accueil simple de MG4Dash (14e champ) : coins de la barre et de ses boutons alignés sur les cartes. */
    public static boolean simpleHome = false;
    /** Disposition de la radio choisie dans MG4Dash (15e champ, comme Clim/Téléphone/Énergie/Véhicule) : 0 suit l'accueil, 1 simple, 2 complet. */
    public static int radioLayout = 0;
    static final String LAYOUT_KEY = "radiodash_layout", STYLE_KEY = "radiodash_style";
    static final String LIGHT_KEY = "radiodash_light", BG_KEY = "radiodash_bg", ACC_KEY = "radiodash_acc";
    /** Bande AM autorisée par MG4Dash (8e champ de mg4dash_theme). */
    public static volatile boolean amAllowed = false;
    /** Réglage local de disposition dans Radio Dash : 0 auto (suit MG4Dash), 1 simple, 2 complet. */
    public static int layoutOverride = 0;
    /** Réglage local de style dans Radio Dash : 0 auto (suit MG4Dash), 1 doux (Soft), 2 classique. */
    public static int styleOverride = 0;
    /** Réglage local jour/nuit dans Radio Dash : 0 auto (suit MG4Dash), 1 sombre, 2 clair. */
    public static int lightOverride = 0;
    /** Réglage local de fond dans Radio Dash : -1 auto (suit MG4Dash), 0..23 index BG. */
    public static int bgOverride = -1;
    /** Réglage local de boutons dans Radio Dash : -1 auto (suit MG4Dash), 0..23 index ACC. */
    public static int accOverride = -1;

    private static final java.util.concurrent.atomic.AtomicInteger settingsGen = new java.util.concurrent.atomic.AtomicInteger();
    private static volatile boolean settingsDirty = true;
    private static volatile boolean overridesLoaded = false;
    private static volatile boolean observerRegistered = false;
    private static volatile int cachedLayoutOv = 0, cachedStyleOv = 0, cachedLightOv = 0, cachedBgOv = -1, cachedAccOv = -1;

    static boolean isLoaded() { return loaded != null && !settingsDirty && observerRegistered; }

    static void invalidateCache() {
        settingsGen.incrementAndGet();
        settingsDirty = true;
        overridesLoaded = false;
    }

    private static synchronized void ensureObserver(Context c) {
        if (observerRegistered || c == null) return;
        try {
            android.content.ContentResolver cr = c.getApplicationContext().getContentResolver();
            android.database.ContentObserver obs = new android.database.ContentObserver(new android.os.Handler(android.os.Looper.getMainLooper())) {
                @Override public void onChange(boolean selfChange) {
                    settingsGen.incrementAndGet();
                    settingsDirty = true;
                    overridesLoaded = false;
                }
            };
            for (String k : new String[]{"mg4dash_theme", LAYOUT_KEY, STYLE_KEY, LIGHT_KEY, BG_KEY, ACC_KEY}) {
                cr.registerContentObserver(Settings.Global.getUriFor(k), false, obs);
            }
            observerRegistered = true;
        } catch (Throwable ignored) {
            observerRegistered = false;
        }
    }

    private static void ensureOverrides(Context c) {
        if ((overridesLoaded && observerRegistered) || c == null) return;
        ensureObserver(c);
        boolean canCache = observerRegistered;
        int gen = settingsGen.get();
        try {
            android.content.ContentResolver cr = c.getContentResolver();
            int lo = overrideChoice(Settings.Global.getString(cr, LAYOUT_KEY));
            int so = overrideChoice(Settings.Global.getString(cr, STYLE_KEY));
            int lio = overrideChoice(Settings.Global.getString(cr, LIGHT_KEY));
            int bgo = colorOverrideChoice(Settings.Global.getString(cr, BG_KEY), BG.length);
            int aco = colorOverrideChoice(Settings.Global.getString(cr, ACC_KEY), ACC.length);
            cachedLayoutOv = lo;
            cachedStyleOv = so;
            cachedLightOv = lio;
            cachedBgOv = bgo;
            cachedAccOv = aco;
            overridesLoaded = canCache && settingsGen.get() == gen;
        } catch (Throwable ignored) {
            overridesLoaded = false;
        }
    }

    static int overrideChoice(String v) {
        if (v == null) return 0;
        try {
            int n = Integer.parseInt(v.trim());
            return n >= 0 && n <= 2 ? n : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    static int colorOverrideChoice(String v, int count) {
        if (v == null) return -1;
        try {
            int n = Integer.parseInt(v.trim());
            return n >= 0 && n < count ? n : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    public static int layoutOverride(Context c) {
        ensureOverrides(c);
        return cachedLayoutOv;
    }

    public static void setLayoutOverride(Context c, int v) {
        int clamped = v >= 0 && v <= 2 ? v : 0;
        try {
            Settings.Global.putString(c.getContentResolver(), LAYOUT_KEY, String.valueOf(clamped));
            cachedLayoutOv = clamped;
            settingsGen.incrementAndGet();
            settingsDirty = true;
        } catch (Throwable t) {
            overridesLoaded = false;
            Log.w(TAG, "setLayoutOverride : " + t);
        }
    }

    public static int styleOverride(Context c) {
        ensureOverrides(c);
        return cachedStyleOv;
    }

    public static void setStyleOverride(Context c, int v) {
        int clamped = v >= 0 && v <= 2 ? v : 0;
        try {
            Settings.Global.putString(c.getContentResolver(), STYLE_KEY, String.valueOf(clamped));
            cachedStyleOv = clamped;
            settingsGen.incrementAndGet();
            settingsDirty = true;
        } catch (Throwable t) {
            overridesLoaded = false;
            Log.w(TAG, "setStyleOverride : " + t);
        }
    }

    public static int lightOverride(Context c) {
        ensureOverrides(c);
        return cachedLightOv;
    }

    public static void setLightOverride(Context c, int v) {
        int clamped = v >= 0 && v <= 2 ? v : 0;
        try {
            Settings.Global.putString(c.getContentResolver(), LIGHT_KEY, String.valueOf(clamped));
            cachedLightOv = clamped;
            settingsGen.incrementAndGet();
            settingsDirty = true;
        } catch (Throwable t) {
            overridesLoaded = false;
            Log.w(TAG, "setLightOverride : " + t);
        }
    }

    public static int bgOverride(Context c) {
        ensureOverrides(c);
        return cachedBgOv;
    }

    public static void setBgOverride(Context c, int v) {
        int clamped = v >= 0 && v < BG.length ? v : -1;
        try {
            Settings.Global.putString(c.getContentResolver(), BG_KEY, String.valueOf(clamped));
            cachedBgOv = clamped;
            settingsGen.incrementAndGet();
            settingsDirty = true;
        } catch (Throwable t) {
            overridesLoaded = false;
            Log.w(TAG, "setBgOverride : " + t);
        }
    }

    public static int accOverride(Context c) {
        ensureOverrides(c);
        return cachedAccOv;
    }

    public static void setAccOverride(Context c, int v) {
        int clamped = v >= 0 && v < ACC.length ? v : -1;
        try {
            Settings.Global.putString(c.getContentResolver(), ACC_KEY, String.valueOf(clamped));
            cachedAccOv = clamped;
            settingsGen.incrementAndGet();
            settingsDirty = true;
        } catch (Throwable t) {
            overridesLoaded = false;
            Log.w(TAG, "setAccOverride : " + t);
        }
    }

    /** 24 pastilles de fond (identiques à Themes.backgroundDots de MG4Dash : couleur de bouton au repos, sombre ou clair). */
    static int[] backgroundSwatches() {
        int[][] tbl = lightMode ? BG_LIGHT : BG;
        int[] out = new int[tbl.length];
        for (int i = 0; i < tbl.length; i++) out[i] = 0xFF000000 | tbl[i][5];
        return out;
    }

    /** 24 pastilles de boutons (identiques à Themes.accentDots de MG4Dash : couleur d'action, sombre ou clair). */
    static int[] accentSwatches() {
        int[][] tbl = lightMode ? ACC_LIGHT : ACC;
        int[] out = new int[tbl.length];
        for (int i = 0; i < tbl.length; i++) out[i] = 0xFF000000 | tbl[i][0];
        return out;
    }

    /** Vrai pour la disposition Simple (bêta 4+), faux pour la disposition Complet (pré-bêta 4). */
    public static boolean simpleLayout() {
        if (layoutOverride == 1) return true;
        if (layoutOverride == 2) return false;
        if (radioLayout == 1) return true;
        if (radioLayout == 2) return false;
        return dashAbsent || simpleHome;
    }

    /** Fond de la barre verticale (opaque en style doux, translucide en classique). */
    public static int dockPanelColor() {
        if (softStyle) return 0xFF000000 | (lightMode ? Skin.SOFT_LIGHT : Skin.SOFT)[bgIndex][1];
        int rgb = origBackground ? ORIG[3] : (lightMode ? BG_LIGHT : BG)[bgIndex][3];
        return (lightMode ? 0xE6000000 : 0xD9000000) | rgb;
    }

    /** Bordure de la barre verticale (transparente en style doux, 1 px en classique). */
    public static int dockBorderColor() {
        if (softStyle) return 0;
        return 0xFF000000 | (origBackground ? ORIG[4] : (lightMode ? BG_LIGHT : BG)[bgIndex][4]);
    }

    /** Fond d'un bouton de la barre verticale au toucher (mgButtonPressed). */
    public static int dockPressedColor() {
        if (softStyle) return 0xFF000000 | (lightMode ? Skin.SOFT_LIGHT : Skin.SOFT)[bgIndex][3];
        return 0xFF000000 | (origBackground ? ORIG[6] : (lightMode ? BG_LIGHT : BG)[bgIndex][6]);
    }

    /** Teinte des icônes au repos de la barre verticale. */
    public static int dockIconTint() {
        if (softStyle) return lightMode ? 0xFF3A424D : 0xFFCFD4DB;
        if (lightMode) return bigDisplay ? 0xFF262E3B : 0xFF4A5466;
        return bigDisplay ? 0xFFD3DAE4 : 0xFFA0AEC0;
    }

    /** Texte principal de la barre du bas (heure) : celui du style doux de MG4Dash, ou la couleur du thème classique. */
    public static int dockTextColor() {
        return softStyle ? Skin.text : map(0xFFFFFFFF);
    }

    /** Texte secondaire de la barre du bas (date, noms des boutons) : celui du style doux de MG4Dash, ou du thème classique. */
    public static int dockSubColor() {
        return softStyle ? Skin.second : map(0xFFA0AEC0);
    }

    /** Rayon des coins de la barre verticale, en dp. */
    public static int dockBarRadiusDp() {
        boolean simpleDock = layoutOverride == 1 || (layoutOverride == 0 && (dashAbsent || simpleHome || radioLayout == 1));
        if (softStyle) return simpleDock ? 36 : 48;
        return simpleDock ? 14 : 20;
    }

    /** Rayon des coins des boutons de la barre verticale, en dp. */
    public static int dockCellRadiusDp() {
        boolean simpleDock = layoutOverride == 1 || (layoutOverride == 0 && (dashAbsent || simpleHome || radioLayout == 1));
        if (softStyle) return simpleDock ? 36 : 32;
        return simpleDock ? 14 : 16;
    }

    /**
     * Agrandissement de la barre verticale, comme Dock.wideFactor de MG4Dash : 213 / 160 en Grand affichage ou avec la
     * barre large, 1 sinon (barre normale de 72 dp).
     */
    public static float barFactor() { return wideBar || bigDisplay ? 213f / 160f : 1f; }

    /** Taille des icônes de la barre verticale, en dp, comme MG4Dash : voiture 38, maison 37, projection 32, autres 34. */
    public static int barIconDp(String icon) {
        int base = icon.equals("rd_ic_car") ? 38 : icon.equals("rd_ic_home") ? 37 : icon.equals("rd_ic_projection") ? 32 : 34;
        return Math.round(base * barFactor());
    }
    /** Barre verticale à droite (conduite à droite ou côté forcé dans MG4Dash, 7e champ). */
    public static boolean rightBar = false;
    /** Bouton antibrouillards masqué par MG4Dash (menu de raccourcis, 9e champ) : la barre gauche prend toute la hauteur. */
    public static boolean fogHidden = false;
    /**
     * Android Auto button chosen in MG4Dash (10th field, #5): 0 Android Auto, 1 CarPlay, 2 another app ([aaApp]);
     * -1 when MG4Dash does not publish it (older version): the button keeps opening Android Auto.
     */
    public static int aaChoice = -1;
    /** The other app of the Android Auto button (11th field, a component), null otherwise. */
    public static String aaApp = null;

    /**
     * What the Android Auto button opens (#5): through MG4Dash, which opens what its own button does (Android Auto,
     * CarPlay, the chosen app or the phone's projection); Android Auto itself with a MG4Dash that does not say.
     */
    public static String projectionTarget() {
        return aaChoice >= 0 ? "app.mg4dash/.ui.OpenProjectionActivity" : "com.allgo.app.androidauto/.ProjectionActivity";
    }
    private static volatile String loaded = null;
    private static boolean identity = true;
    private static boolean dashAbsent = true;
    private static boolean origBackground = true;
    private static final Map<TextView, ColorStateList> textDone = new WeakHashMap<>();
    private static final Set<Object> done = Collections.newSetFromMap(new WeakHashMap<Object, Boolean>());
    /** Icônes déjà vues en mode clair, avec l'image vue (une nouvelle image dans la même vue est revue). */
    private static final Map<View, Drawable> iconDone = new WeakHashMap<>();
    /** Noms des id de vues : getResourceEntryName coûte cher et lève une exception pour les id générés. */
    private static final Map<Integer, String> names = new HashMap<>();

    /** Nom de l'id de la vue ("" sans id ou pour un id généré), mis en cache. */
    static String name(View v) {
        int id = v.getId();
        if (id == View.NO_ID) return "";
        synchronized (names) {
            String n = names.get(id);
            if (n == null) {
                try { n = v.getResources().getResourceEntryName(id); } catch (Throwable t) { n = ""; }
                names.put(id, n);
            }
            return n;
        }
    }

    private Palette() {}

    /**
     * Fond et boutons : index de 0 à 23 (24 couleurs de MG4Dash, contrat theme-24-colours). Un index absent, illisible ou
     * hors plage donne le défaut de MG4Dash, sans empêcher la lecture des autres champs : fond Noir (theme_bg 1) et
     * boutons Bleu ciel (Themes.DEFAULT_ACCENT, 23 depuis le 05/12/2026, à la place du bleu roi).
     */
    static final int DEFAULT_BG = 1, DEFAULT_ACC = 23;

    static int id(String[] p, int i, int count, int fallback) {
        if (p.length <= i) return fallback;
        try {
            int n = Integer.parseInt(p[i].trim());
            return n >= 0 && n < count ? n : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** Relit le thème choisi dans MG4Dash ; renvoie true s'il a changé (0 IPC si aucun changement observé). */
    public static boolean load(Context c) {
        ensureObserver(c);
        if (loaded != null && !settingsDirty && observerRegistered) return false;
        int gen = settingsGen.get();
        String v = null;
        boolean readOk = false;
        try {
            v = Settings.Global.getString(c.getContentResolver(), "mg4dash_theme");
            readOk = true;
        } catch (Throwable ignored) {}
        boolean changed = apply(v, layoutOverride(c), styleOverride(c), lightOverride(c), bgOverride(c), accOverride(c));
        if (readOk && observerRegistered && settingsGen.get() == gen) settingsDirty = false;
        return changed;
    }

    /**
     * Couleur de panneau du thème publié par MG4Dash en ce moment (celle que map donne à 0xFF12161F), pour le service de
     * la radio : il en a besoin même quand l'écran n'a jamais été ouvert. Ne change rien aux couleurs de l'écran : c'est
     * load qui doit voir la nouvelle valeur, pour le faire redessiner.
     */
    static int panel(Context c) {
        String v = null;
        try { v = Settings.Global.getString(c.getContentResolver(), "mg4dash_theme"); } catch (Throwable ignored) {}
        return panelOf(v, lightOverride(c), bgOverride(c));
    }

    static int panelOf(String v) {
        return panelOf(v, 0, -1);
    }

    static int panelOf(String v, int lightOv, int bgOv) {
        boolean none = v == null;
        lightOv = lightOv >= 0 && lightOv <= 2 ? lightOv : 0;
        bgOv = bgOv >= 0 && bgOv < BG.length ? bgOv : -1;
        boolean custom = lightOv != 0 || bgOv >= 0;
        if (none && !custom) return 0xFF000000 | ORIG[3];
        String[] p = (none ? "0,0" : v).split(",");
        boolean dashLight = !none && p.length > 2 && "1".equals(p[2].trim());
        boolean light = lightOv == 1 ? false : lightOv == 2 ? true : dashLight;
        int bg = bgOv >= 0 ? bgOv : (none ? 0 : id(p, 0, BG.length, DEFAULT_BG));
        return 0xFF000000 | (light ? BG_LIGHT : BG)[bg][3];
    }

    /** Applique la valeur de mg4dash_theme ("fond,boutons,clair,…", null = thème d'origine) ; true si elle a changé. */
    static boolean apply(String v) {
        return apply(v, 0, 0, 0, -1, -1);
    }

    static boolean apply(String v, int layoutOv, int styleOv) {
        return apply(v, layoutOv, styleOv, 0, -1, -1);
    }

    static boolean apply(String v, int layoutOv, int styleOv, int lightOv, int bgOv, int accOv) {
        // Sans MG4Dash (réglage absent) : les couleurs d'origine de Radio Dash, sauf si l'utilisateur force une couleur/jour-nuit
        boolean none = v == null;
        layoutOv = layoutOv >= 0 && layoutOv <= 2 ? layoutOv : 0;
        styleOv = styleOv >= 0 && styleOv <= 2 ? styleOv : 0;
        lightOv = lightOv >= 0 && lightOv <= 2 ? lightOv : 0;
        bgOv = bgOv >= 0 && bgOv < BG.length ? bgOv : -1;
        accOv = accOv >= 0 && accOv < ACC.length ? accOv : -1;
        String key = (none ? "<null>" : v) + "|" + layoutOv + "|" + styleOv + "|" + lightOv + "|" + bgOv + "|" + accOv;
        if (key.equals(loaded)) return false;
        int b = 0, a = 0;
        boolean dashLight = false, dashSoft = false;
        softStyle = false;
        simpleHome = false;
        radioLayout = 0;
        layoutOverride = layoutOv;
        styleOverride = styleOv;
        lightOverride = lightOv;
        bgOverride = bgOv;
        accOverride = accOv;
        try {
            String[] p = (none ? "0,0" : v).split(",");
            b = id(p, 0, BG.length, DEFAULT_BG);
            a = id(p, 1, ACC.length, DEFAULT_ACC);
            if (p.length > 2) dashLight = "1".equals(p[2].trim());
            verticalDock = p.length > 3 && "1".equals(p[3].trim());
            mediaStyle = p.length > 4 && "1".equals(p[4].trim()) ? 1 : 0;
            wideBar = p.length > 5 && "1".equals(p[5].trim());
            rightBar = p.length > 6 && "1".equals(p[6].trim());
            amAllowed = p.length > 7 && "1".equals(p[7].trim());
            bigDisplay = p.length > 11 && "1".equals(p[11].trim());
            dashSoft = p.length > 12 && "1".equals(p[12].trim());
            simpleHome = p.length > 13 && "1".equals(p[13].trim());
            radioLayout = id(p, 14, 3, 0);
            fogHidden = p.length > 8 && "1".equals(p[8].trim());
            aaChoice = -1; aaApp = null;
            if (p.length > 9) aaChoice = Math.max(0, Math.min(2, Integer.parseInt(p[9].trim())));
            if (aaChoice == 2 && p.length > 10 && !p[10].trim().isEmpty()) aaApp = p[10].trim();
        } catch (Throwable ignored) {}
        boolean lm = lightOv == 1 ? false : lightOv == 2 ? true : dashLight;
        int finalBg = bgOv >= 0 ? bgOv : b;
        int finalAcc = accOv >= 0 ? accOv : a;
        boolean origBg = none && lightOv == 0 && bgOv < 0;
        boolean customColor = lightOv != 0 || bgOv >= 0 || accOv >= 0;
        boolean origTheme = none && !customColor;
        boolean effectiveSoft = styleOv == 1 ? true : styleOv == 2 ? false : (dashSoft && !none);
        bgIndex = finalBg;
        lightMode = lm;
        dashAbsent = none;
        origBackground = origBg;
        identity = origTheme;
        softStyle = effectiveSoft;
        MAP.clear();
        done.clear();
        iconDone.clear();
        textDone.clear();
        int[] o = ORIG, n = origBg ? ORIG : (lm ? BG_LIGHT : BG)[finalBg];
        for (int i = 0; i < o.length; i++) MAP.put(o[i], n[i]);
        if (!origBg) {
            MAP.put(0x141925, n[1]);                       // fond propre à la radio
            MAP.put(0x3A4356, light(n[4], 0.10f));          // graduations du cadran FM
        }
        int act = (lm ? ACC_LIGHT : ACC)[finalAcc][0], sel = (lm ? ACC_LIGHT : ACC)[finalAcc][1];
        if (lm) {
            // Textes : blanc → foncé, gris → gris foncé
            MAP.put(0xFFFFFF, TEXT_DARK);
            MAP.put(0xE6EAF0, TEXT_DARK);
            MAP.put(0xA0AEC0, 0x4A5466);
            MAP.put(0x8A94A6, 0x5A6475);
        }
        MAP.put(0x2979FF, act);
        MAP.put(0x00D2FF, sel);
        MAP.put(0x1A5CCC, shade(act, 0.70f));
        MAP.put(0x1A4FB0, shade(act, 0.70f));
        MAP.put(0x123A8C, shade(act, 0.45f));
        MAP.put(0x0D2A66, shade(act, 0.32f));
        MAP.put(0x4A8CFF, light(act, 0.18f));
        Skin.apply(origTheme, effectiveSoft, lm, finalBg, finalAcc, origBg ? ORIG : n, act, origTheme ? 0x00D2FF : sel);
        // Publié en dernier (volatile) pour garantir que amAllowed et tous les champs sont visibles avant loaded != null
        loaded = key;
        Log.i(TAG, "thème " + key);
        return true;
    }

    /** Couleur du thème choisi correspondant à une couleur d'origine (alpha conservé). */
    public static int map(int color) {
        if (identity) return color;
        Integer n = MAP.get(color & 0xFFFFFF);
        return n == null ? color : (color & 0xFF000000) | n;
    }

    /** Couleur d'action du thème (bouton lecture), quand l'image n'en donne pas. */
    public static int accent() { return map(0xFF2979FF); }

    /** Vue (et ses enfants) déjà colorée aux couleurs exactes du thème (ex. barre verticale) : ignorée par recolor(). */
    public static final int SKIP_RECOLOR_TAG = 0x7f7a0012;

    /** Étoile des listes de stations d'origine (img_radio_list_item_favorite) à la couleur du thème ; ignore SKIP_RECOLOR_TAG et les vues cachées. */
    public static void tintStars(View v) {
        if (v == null || v.getVisibility() == View.GONE) return;
        if (Boolean.TRUE.equals(v.getTag(SKIP_RECOLOR_TAG))) return;
        try {
            if (v instanceof ImageView && v.getId() != View.NO_ID) {
                String name = name(v);
                if (name.equals("img_radio_list_item_favorite")) {
                    int want = accent();
                    ImageView iv = (ImageView) v;
                    ColorStateList cur = iv.getImageTintList();
                    if (cur == null || cur.getDefaultColor() != want) {
                        ColorStateList tint = ColorStateList.valueOf(want);
                        v.setBackgroundTintList(tint);
                        iv.setImageTintList(tint);
                    }
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) tintStars(g.getChildAt(i));
            }
        } catch (Throwable t) {
            Log.w(TAG, "tintStars : " + t);
        }
    }

    /** Recolore une vue et ses enfants (déjà traités : ignorés). */
    public static void recolor(View v) {
        if (identity || v == null) return;
        if (Boolean.TRUE.equals(v.getTag(SKIP_RECOLOR_TAG))) return;
        try {
            Drawable bg = v.getBackground();
            if (bg != null && !done.contains(bg)) {
                Drawable m = bg.mutate();
                recolor(m);
                done.add(m);
                if (m != bg) v.setBackground(m);
            }
            if (v instanceof TextView) {
                TextView t = (TextView) v;
                // L'appli rebranche la couleur d'origine quand la station change : on la recolore alors aussi.
                if (textDone.get(t) != t.getTextColors()) {
                    ColorStateList mapped = map(t.getTextColors());
                    t.setTextColor(mapped);
                    textDone.put(t, t.getTextColors());
                }
            }
            if (lightMode && v instanceof ImageView && ((ImageView) v).getDrawable() != null
                    && iconDone.get(v) != ((ImageView) v).getDrawable()) {
                ImageView iv = (ImageView) v;
                Drawable d = iv.getDrawable();
                String name = name(v);
                boolean vector = d instanceof android.graphics.drawable.VectorDrawable
                        || (d instanceof DrawableContainer && !(d.getCurrent() instanceof android.graphics.drawable.BitmapDrawable));
                // Icônes blanches sur fond clair → foncées ; pas le bouton lecture (sur fond coloré) ni le cœur des favoris
                if (vector && iv.getColorFilter() == null && iv.getImageTintList() == null
                        && !name.equals("btn_play_pause") && !name.equals("ib_favorite") && !name.equals("ib_dab_favorite") && !"rd_art".equals(v.getTag())) {
                    iv.setColorFilter(0xFF000000 | TEXT_DARK, android.graphics.PorterDuff.Mode.SRC_IN);
                }
                iconDone.put(v, d);
            }
            if (v instanceof ImageView) {
                ImageView iv = (ImageView) v;
                ColorStateList tint = iv.getImageTintList();
                if (tint != null && !done.contains(v)) { iv.setImageTintList(map(tint)); done.add(v); }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) recolor(g.getChildAt(i));
            }
        } catch (Throwable t) {
            Log.w(TAG, "recolor : " + t);
        }
    }

    private static void recolor(Drawable d) throws Exception {
        if (d instanceof GradientDrawable) {
            GradientDrawable g = (GradientDrawable) d;
            int[] colors = g.getColors();
            if (colors != null) {
                int[] c2 = new int[colors.length];
                for (int i = 0; i < colors.length; i++) c2[i] = map(colors[i]);
                g.setColors(c2);
            } else if (g.getColor() != null) {
                g.setColor(map(g.getColor()));
            }
            Object st = field(g, "mGradientState");
            if (st != null) {
                Object w = field(st, "mStrokeWidth");
                Object sc = field(st, "mStrokeColors");
                if (w instanceof Integer && (Integer) w > 0 && sc instanceof ColorStateList) {
                    g.setStroke((Integer) w, map((ColorStateList) sc));
                }
            }
        } else if (d instanceof DrawableContainer) {
            Drawable.ConstantState cs = d.getConstantState();
            if (cs instanceof DrawableContainer.DrawableContainerState) {
                for (Drawable child : ((DrawableContainer.DrawableContainerState) cs).getChildren()) {
                    if (child != null) recolor(child);
                }
            }
        } else if (d instanceof LayerDrawable) {
            LayerDrawable l = (LayerDrawable) d;
            for (int i = 0; i < l.getNumberOfLayers(); i++) recolor(l.getDrawable(i));
        } else if (d instanceof ColorDrawable) {
            ColorDrawable c = (ColorDrawable) d;
            c.setColor(map(c.getColor()));
        }
    }

    private static ColorStateList map(ColorStateList csl) {
        if (csl == null) return null;
        try {
            int[][] states = (int[][]) field(csl, "mStateSpecs");
            int[] colors = (int[]) field(csl, "mColors");
            if (states != null && colors != null) {
                int[] c2 = new int[colors.length];
                for (int i = 0; i < colors.length; i++) c2[i] = map(colors[i]);
                return new ColorStateList(states, c2);
            }
        } catch (Throwable ignored) {}
        return ColorStateList.valueOf(map(csl.getDefaultColor()));
    }

    private static Object field(Object o, String name) {
        return Reflect.fieldValue(o, name);
    }

    private static int shade(int rgb, float f) {
        int r = (int) (((rgb >> 16) & 0xFF) * f), g = (int) (((rgb >> 8) & 0xFF) * f), b = (int) ((rgb & 0xFF) * f);
        return (r << 16) | (g << 8) | b;
    }

    private static int light(int rgb, float f) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        r = (int) (r + (255 - r) * f); g = (int) (g + (255 - g) * f); b = (int) (b + (255 - b) * f);
        return (r << 16) | (g << 8) | b;
    }
}
