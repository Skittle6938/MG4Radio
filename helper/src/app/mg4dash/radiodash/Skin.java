package app.mg4dash.radiodash;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;

/**
 * Couleurs de l'écran de la radio (22/12, dessin « deux volets » choisi par le propriétaire), dans le style de l'accueil
 * Épuré de MG4Dash : un fond, des volets, des boutons, et ce qui est allumé est rempli, sans contour. Les valeurs sont
 * celles du thème publié par MG4Dash (mg4dash_theme), posées par Palette.apply : style doux, ce sont exactement les siennes
 * (themes_soft.xml) ; style classique, les tons de ses 24 fonds ; sans MG4Dash, les couleurs d'origine de Radio Dash.
 *
 * Un changement de thème recrée l'écran (RadioDash.tick) : ces couleurs ne changent donc jamais sous une vue déjà posée.
 */
final class Skin {
    private Skin() {}

    /** Style doux de MG4Dash, 24 fonds, sombre puis clair : {fond, volet, bouton, bouton appuyé, piste d'une jauge}. */
    static final int[][] SOFT = {
            {0x040609, 0x131725, 0x222943, 0x2B3758, 0x252E4C},   // 0 Night
            {0x050607, 0x15181C, 0x262B32, 0x323943, 0x2B3038},   // 1 Black
            {0x050606, 0x12181F, 0x212B38, 0x2C394A, 0x25303F},   // 2 Charcoal
            {0x020705, 0x0D1A16, 0x162F25, 0x1E3E32, 0x1B342C},   // 3 Forest
            {0x080507, 0x251216, 0x422027, 0x572A36, 0x49242D},   // 4 Burgundy
            {0x040609, 0x0E191E, 0x1C2C38, 0x233B49, 0x203140},   // 5 Slate
            {0x040609, 0x0E191E, 0x1A2D33, 0x233B46, 0x1E323B},   // 6 Petrol
            {0x020705, 0x0C1A18, 0x172E2E, 0x1F3D3B, 0x183431},   // 7 Teal
            {0x020705, 0x0E1A12, 0x182F20, 0x203E2A, 0x193522},   // 8 Emerald
            {0x030702, 0x111A0C, 0x1D2F16, 0x273E1D, 0x22341A},   // 9 Moss
            {0x060603, 0x15190D, 0x292C17, 0x373A1E, 0x2C3217},   // 10 Olive
            {0x060603, 0x1B170F, 0x322919, 0x433622, 0x382E1A},   // 11 Sand
            {0x060603, 0x1B170F, 0x322919, 0x433622, 0x3A2D1D},   // 12 Bronze
            {0x090504, 0x1E160F, 0x37271A, 0x4A3324, 0x3F2B1D},   // 13 Brown
            {0x090504, 0x201511, 0x3B251C, 0x4E3126, 0x442822},   // 14 Rust
            {0x090504, 0x261211, 0x432021, 0x562C2A, 0x492524},   // 15 DeepRed
            {0x080507, 0x25111D, 0x3F2034, 0x552945, 0x46243A},   // 16 Wine
            {0x0A040A, 0x231124, 0x3F1E3E, 0x532851, 0x472146},   // 17 Plum
            {0x07050A, 0x1E1326, 0x362243, 0x472D5A, 0x3C264C},   // 18 Purple
            {0x07050A, 0x16152B, 0x2A254C, 0x373165, 0x2D2A55},   // 19 Indigo
            {0x040609, 0x121726, 0x212945, 0x2D365B, 0x272D4F},   // 20 Midnight
            {0x040609, 0x0E191E, 0x1C2C37, 0x233B48, 0x1D323C},   // 21 Steel
            {0x050607, 0x15181C, 0x262B32, 0x323943, 0x2B3038},   // 22 Graphite
            {0x060603, 0x1B1710, 0x31291E, 0x423628, 0x392D23},   // 23 WarmGrey
    };
    static final int[][] SOFT_LIGHT = {
            {0xE2E5F0, 0xF8F8FB, 0xE6E9F3, 0xD0D6E7, 0xDBDFEB},   // 0 Night
            {0xE4E7EC, 0xF9FAFB, 0xE8EBEF, 0xD3D8DF, 0xDDE1E6},   // 1 Black
            {0xE0E6EC, 0xF8F8FB, 0xE4EAEF, 0xCED7E3, 0xD8E0E9},   // 2 Charcoal
            {0xD8E9E5, 0xF6F9F7, 0xDCEDE7, 0xBEDDD2, 0xCEE4DD},   // 3 Forest
            {0xF0E2E4, 0xFCF7F9, 0xF3E6EA, 0xE6D1D6, 0xECDBDF},   // 4 Burgundy
            {0xDCE7ED, 0xF5F9FA, 0xE4EAEF, 0xCAD8E4, 0xD5E1E8},   // 5 Slate
            {0xDCE7ED, 0xF5F9FA, 0xE0EBF0, 0xC7D9E1, 0xD2E2E6},   // 6 Petrol
            {0xD7E9E7, 0xF5F9FA, 0xDEECEC, 0xBFDCD9, 0xCCE4E2},   // 7 Teal
            {0xD7EADD, 0xF6F9F7, 0xDDEDE4, 0xC1DDC9, 0xCDE5D5},   // 8 Emerald
            {0xDDE9D6, 0xF7F9F4, 0xE3ECDD, 0xC8DCC0, 0xD4E4CB},   // 9 Moss
            {0xE5E7D3, 0xF7F9F4, 0xE8EBD9, 0xD5D9B9, 0xDCE2C9},   // 10 Olive
            {0xEAE5D8, 0xFAF8F5, 0xEDE9DE, 0xDFD5C4, 0xE7DED1},   // 11 Sand
            {0xECE4DC, 0xFAF8F5, 0xEDE9DF, 0xDFD5C4, 0xE7DED1},   // 12 Bronze
            {0xECE4DC, 0xFAF8F5, 0xEFE8E2, 0xE1D4C8, 0xE9DDD4},   // 13 Brown
            {0xEEE3E0, 0xF9F8F8, 0xF2E7E3, 0xE3D3CC, 0xEBDCD8},   // 14 Rust
            {0xF1E2E1, 0xFCF7F9, 0xF1E7E6, 0xE7D1D2, 0xEDDBDC},   // 15 DeepRed
            {0xEEE2EA, 0xFCF7F9, 0xF2E6ED, 0xE6D0DF, 0xEADBE5},   // 16 Wine
            {0xEFE1F0, 0xFBF7FC, 0xF1E6F0, 0xE4D0E5, 0xEBDAEB},   // 17 Plum
            {0xE9E3EF, 0xFBF7FC, 0xEDE7F2, 0xDED2E5, 0xE4DCED},   // 18 Purple
            {0xE5E4F1, 0xF8F8FB, 0xE9E8F4, 0xD6D4E9, 0xDEDEEC},   // 19 Indigo
            {0xE2E5F0, 0xF8F8FB, 0xE6E9F3, 0xD3D5E8, 0xDBDFEB},   // 20 Midnight
            {0xDDE7EB, 0xF5F9FA, 0xE0EBF0, 0xC7D9E2, 0xD5E1E8},   // 21 Steel
            {0xE4E7EC, 0xF9FAFB, 0xE8EBEF, 0xD3D8DF, 0xDDE1E6},   // 22 Graphite
            {0xECE4DC, 0xFAF8F5, 0xEFE8E2, 0xE1D4C8, 0xE6DED4},   // 23 WarmGrey
    };
    /** Bouton allumé (mgLit) des 24 couleurs de boutons, sombre puis clair : texte blanc lisible dessus. */
    static final int[] LIT = {
            0x4273C0, 0x667585, 0xC44B48, 0x2A834E, 0x986A32, 0x2C7E89, 0x2A8075, 0x29816A,
            0x4D802B, 0x677B2A, 0x82732C, 0x85722D, 0x8F6E30, 0xA26535, 0xB35A3B, 0xC34672,
            0xC24773, 0xB044C1, 0x9E51C6, 0x7D61CB, 0x855EC9, 0x5B6CCA, 0x327B9B, 0x327B9B,
    };
    static final int[] LIT_LIGHT = {
            0x4074CF, 0x6B7788, 0xCF4647, 0x22874B, 0xA06B28, 0x26818F, 0x218475, 0x21856B,
            0x498423, 0x667F20, 0x867621, 0x8B7423, 0x957025, 0xAE632C, 0xC05633, 0xCE4171,
            0xCE4172, 0xB83FCC, 0xA54ED2, 0x7F62D6, 0x8368B6, 0x5A6ED4, 0x2A7EA4, 0x2A7EA4,
    };

    /** Thème clair ; fond uni (style doux) ou dégradé (style classique, sans MG4Dash). */
    static boolean light, flat;
    /** Fond de l'écran (haut, bas et fin du dégradé : trois fois la même en style doux). */
    static int page, pageBottom, pageEnd;
    /** Volets, leur bordure (0 : aucune), boutons au repos et appuyés, piste d'une jauge. */
    static int panel, border, button, pressed, track;
    /** Textes, textes secondaires, icônes ; bouton allumé, ce qui est écrit dessus, traits d'accent (réception, aiguille). */
    static int text, second, icon, lit, onLit, accent;
    /** Bouton/case allumé selon le style : plein en Doux, teinté #26 + contour coloré en Classique (MG4Dash styles.xml). */
    static int litFill, litFillDown, litLine, litInk;
    /** Graduations et barre de défilement ; fonds clair et sombre d'un logo ; station perdue. */
    static int line, lightBack, darkBack, lost;

    static { apply(true, false, false, 0, 0, new int[] {
            0x0B0F17, 0x141B29, 0x0E1420, 0x12161F, 0x2A3142, 0x1C2231, 0x283048, 0x262D3D }, 0x2979FF, 0x00D2FF); }

    /**
     * Pose les couleurs du thème. [none] : MG4Dash absent ; [classic] : les 8 tons du fond choisi (Palette.BG, BG_LIGHT ou
     * ORIG : haut, bas, fin, panneau, bordure, bouton, appuyé, jauge éteinte) ; [action] : la couleur de boutons choisie.
     */
    static void apply(boolean none, boolean soft, boolean lightTheme, int bg, int acc, int[] classic, int action) {
        apply(none, soft, lightTheme, bg, acc, classic, action, action);
    }

    static void apply(boolean none, boolean soft, boolean lightTheme, int bg, int acc, int[] classic, int action, int selectRgb) {
        light = lightTheme;
        flat = soft;
        if (flat) {
            int[] s = (light ? SOFT_LIGHT : SOFT)[bg];
            page = pageBottom = pageEnd = 0xFF000000 | s[0];
            panel = 0xFF000000 | s[1];
            border = 0;
            button = 0xFF000000 | s[2];
            pressed = 0xFF000000 | s[3];
            track = 0xFF000000 | s[4];
        } else {
            // Même dégradé qu'avant : le fond de la radio d'origine reprend le bas du thème en haut (RadioDash.installDock)
            page = 0xFF000000 | classic[1];
            pageBottom = 0xFF000000 | classic[0];
            pageEnd = 0xFF000000 | classic[2];
            panel = 0xFF000000 | classic[3];
            border = 0xFF000000 | classic[4];
            button = 0xFF000000 | classic[5];
            pressed = 0xFF000000 | classic[6];
            track = 0xFF000000 | classic[7];
        }
        text = light ? 0xFF1D2229 : 0xFFE9ECEF;
        second = light ? 0xFF4D5663 : 0xFFB4BBC5;
        icon = light ? 0xFF3A424D : 0xFFCFD4DB;
        lit = 0xFF000000 | (light ? LIT_LIGHT : LIT)[acc];
        onLit = light ? 0xFFFFFFFF : 0xFFF4FBFF;
        accent = 0xFF000000 | action;
        line = light ? 0xFF98A1AD : 0xFF5B636E;
        lightBack = light ? 0xFFFFFFFF : 0xFFECEEF1;
        darkBack = light ? 0xFF15181C : 0xFF0C0E11;
        lost = light ? 0xFFC62828 : 0xFFFF6B6B;
        if (flat) {
            litFill = lit;
            litFillDown = down(lit);
            litLine = 0;
            litInk = onLit;
        } else {
            int sel = 0xFF000000 | (selectRgb & 0xFFFFFF);
            litLine = sel;
            litFill = 0x26000000 | (selectRgb & 0xFFFFFF);
            litFillDown = 0x40000000 | (selectRgb & 0xFFFFFF);
            int overPanel = over(litFill, panel);
            int overPage = over(litFill, page);
            int overBottom = over(litFill, pageBottom);
            litInk = LogoBack.ratio(sel, overPanel) >= 4.5
                    && LogoBack.ratio(sel, overPage) >= 4.5
                    && LogoBack.ratio(sel, overBottom) >= 4.5 ? sel : text;
        }
    }

    /** Superpose une couleur translucide [fg] sur un fond opaque [bg]. */
    static int over(int fg, int bg) {
        int a = (fg >>> 24) & 0xFF;
        if (a >= 255) return fg;
        if (a <= 0) return bg | 0xFF000000;
        int inv = 255 - a;
        int r = (((fg >> 16) & 0xFF) * a + ((bg >> 16) & 0xFF) * inv + 127) / 255;
        int g = (((fg >> 8) & 0xFF) * a + ((bg >> 8) & 0xFF) * inv + 127) / 255;
        int b = ((fg & 0xFF) * a + (bg & 0xFF) * inv + 127) / 255;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** Rayon des coins en dp : arrondis doux (Soft), coins exacts MG4Dash en Classique (disques/pilules >= 40 dp intacts). */
    static float corner(float softDp) {
        if (flat || softDp >= 40f) return softDp;
        if (softDp >= 34f) return 20f;
        if (softDp >= 26f) return 16f;
        if (softDp >= 22f) return 14f;
        if (softDp >= 19f) return 12f;
        return Math.max(8f, Math.round(softDp * 0.6f));
    }

    /** Fond uni aux coins arrondis, avec contour explicite. */
    static GradientDrawable outlined(Context c, int color, float radiusDp, int strokeColor, float strokeDp) {
        float d = c.getResources().getDisplayMetrics().density;
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(corner(radiusDp) * d);
        if (strokeColor != 0) g.setStroke(Math.max(1, Math.round(strokeDp * d)), strokeColor);
        return g;
    }

    /** Bouton actif : plein sans contour en Doux, teinté #26 + contour coloré en Classique (MG4Dash bg_chip.xml). */
    static Drawable activeButton(Context c, float radiusDp, float strokeDp) {
        if (flat) return button(c, lit, down(lit), radiusDp);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[] { android.R.attr.state_pressed }, outlined(c, litFillDown, radiusDp, litLine, strokeDp));
        s.addState(new int[0], outlined(c, litFill, radiusDp, litLine, strokeDp));
        s.setExitFadeDuration(120);
        return s;
    }

    /** Fond d'une tuile station : active (plein en Doux, teinté+contour en Classique) ou inactive (bordée en Classique). */
    static Drawable tileButton(Context c, boolean playing, float radiusDp) {
        return playing ? activeButton(c, radiusDp, 2f) : button(c, button, pressed, radiusDp, true);
    }

    /** Fond uni aux coins arrondis, avec la bordure des volets en style classique ([edge]). */
    static GradientDrawable fill(Context c, int color, float radiusDp, boolean edge) {
        float d = c.getResources().getDisplayMetrics().density;
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(corner(radiusDp) * d);
        if (edge && border != 0) g.setStroke(Math.max(1, Math.round(d)), border);
        return g;
    }

    /** Volet : fond des grands blocs de l'écran. */
    static GradientDrawable pane(Context c) { return fill(c, panel, 36, true); }

    /** Fond d'un bouton : [color] au repos, [down] sous le doigt. */
    static Drawable button(Context c, int color, int down, float radiusDp) { return button(c, color, down, radiusDp, false); }

    /** Le même, avec la bordure des volets en style classique ([edge]) : les boutons de la rangée du bas. */
    static Drawable button(Context c, int color, int down, float radiusDp, boolean edge) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[] { android.R.attr.state_pressed }, edge && litLine != 0 ? outlined(c, down, radiusDp, litLine, 1f) : fill(c, down, radiusDp, edge));
        s.addState(new int[0], fill(c, color, radiusDp, edge));
        s.setExitFadeDuration(120);
        return s;
    }

    /** Un peu plus clair (thème sombre) ou plus foncé (thème clair) : un bouton allumé ou coloré sous le doigt. */
    static int down(int color) {
        int to = luma(color) > 128 ? 0 : 255, r = 0;
        for (int s = 0; s <= 16; s += 8) {
            int v = (color >> s) & 0xFF;
            r |= Math.round(v + (to - v) * 0.16f) << s;
        }
        return (color & 0xFF000000) | r;
    }

    /** Luminosité d'une couleur, de 0 à 255. */
    static int luma(int c) {
        return (299 * ((c >> 16) & 0xFF) + 587 * ((c >> 8) & 0xFF) + 114 * (c & 0xFF)) / 1000;
    }

    /** Icône rd_… teintée. */
    static Drawable icon(Context c, String res, int color) {
        int id = c.getResources().getIdentifier(res, "drawable", c.getPackageName());
        if (id == 0) return null;
        Drawable d = c.getDrawable(id);
        if (d == null) return null;
        d = d.mutate();
        d.setTintList(ColorStateList.valueOf(color));
        return d;
    }
}
