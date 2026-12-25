package app.mg4dash.radiodash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Couleurs du nouvel écran : lisibles avec les 24 fonds et les 24 couleurs de boutons de MG4Dash, de jour comme de nuit. */
public class SkinTest {
    @Before public void setUp() { Statics.set(Palette.class, "loaded", null); }

    @After public void tearDown() { Statics.set(Palette.class, "loaded", null); Palette.apply(null); }

    private static void theme(int bg, int acc, int light, int soft) {
        Palette.apply(bg + "," + acc + "," + light + ",1,0,1,0,0,0,0,,0," + soft);
    }

    private static void atLeast(double min, int ink, int back, String what) {
        double r = LogoBack.ratio(ink, back);
        assertTrue(what + " : " + r, r >= min);
    }

    @Test public void everythingReadsInEveryTheme() {
        for (int soft = 0; soft < 2; soft++) for (int light = 0; light < 2; light++) for (int bg = 0; bg < 24; bg++) for (int acc = 0; acc < 24; acc++) {
            theme(bg, acc, light, soft);
            assertEquals(light == 1, Skin.light);
            readable((soft == 1 ? "doux" : "classique") + (light == 1 ? " clair" : " sombre") + ", fond " + bg + ", boutons " + acc);
        }
    }

    /** Sans MG4Dash : les couleurs d'origine de Radio Dash. */
    @Test public void everythingReadsWithoutMg4Dash() {
        theme(3, 5, 1, 1);
        Palette.apply(null);
        assertFalse(Skin.light);
        assertFalse(Skin.flat);
        assertEquals(0xFF12161F, Skin.panel);
        assertEquals(0xFF2979FF, Skin.accent);
        readable("sans MG4Dash");
    }

    private static void readable(String what) {
        for (int back : new int[]{Skin.panel, Skin.button}) {
            atLeast(7, Skin.text, back, what + ", texte");
            atLeast(4.5, Skin.second, back, what + ", texte secondaire et étoile");
        }
        atLeast(4.5, Skin.icon, Skin.panel, what + ", icône");
        atLeast(4.5, Skin.onLit, Skin.lit, what + ", texte d'un bouton allumé");
        atLeast(4.5, Skin.litInk, Skin.over(Skin.litFill, Skin.panel), what + ", texte bouton actif (panneau)");
        atLeast(4.5, Skin.litInk, Skin.over(Skin.litFill, Skin.page), what + ", texte bouton actif (fond)");
        atLeast(4.5, Skin.litInk, Skin.over(Skin.litFill, Skin.pageBottom), what + ", texte bouton actif (bas)");
        atLeast(4.5, Skin.lost, Skin.panel, what + ", « Non reçue »");
        // Ce qui est allumé se voit : la bande choisie parmi les volets, la station écoutée parmi les cases
        atLeast(3, Skin.lit, Skin.panel, what + ", bouton allumé");
        atLeast(2.5, Skin.lit, Skin.button, what + ", case de la station écoutée");
        // Fonds d'un logo : presque blanc et presque noir
        assertTrue(what, Pixels.luma(Skin.lightBack) > 230 && Pixels.luma(Skin.darkBack) < 30);
        assertEquals(what, 0xFF, Skin.page >>> 24 & Skin.panel >>> 24 & Skin.button >>> 24 & Skin.lit >>> 24 & Skin.accent >>> 24);
    }

    /** Style doux avec les réglages par défaut de MG4Dash (Noir, bleu ciel) : ses valeurs exactes (themes_soft.xml). */
    @Test public void softStyleIsTheOneOfMg4Dash() {
        theme(1, 23, 0, 1);
        assertTrue(Skin.flat);
        assertEquals(0, Skin.border);
        assertEquals(0, Skin.litLine);
        assertEquals(Skin.lit, Skin.litFill);
        assertEquals(Skin.onLit, Skin.litInk);
        int[] dark = {0xFF050607, 0xFF15181C, 0xFF262B32, 0xFF323943, 0xFF2B3038, 0xFF327B9B};
        assertEquals(dark[0], Skin.page);
        assertEquals("fond uni", Skin.page, Skin.pageBottom);
        assertEquals("fond uni", Skin.page, Skin.pageEnd);
        assertEquals(dark[1], Skin.panel);
        assertEquals(dark[2], Skin.button);
        assertEquals(dark[3], Skin.pressed);
        assertEquals(dark[4], Skin.track);
        assertEquals(dark[5], Skin.lit);
        theme(1, 23, 1, 1);
        int[] light = {0xFFE4E7EC, 0xFFF9FAFB, 0xFFE8EBEF, 0xFFD3D8DF, 0xFFDDE1E6, 0xFF2A7EA4};
        assertEquals(light[0], Skin.page);
        assertEquals(light[1], Skin.panel);
        assertEquals(light[2], Skin.button);
        assertEquals(light[3], Skin.pressed);
        assertEquals(light[4], Skin.track);
        assertEquals(light[5], Skin.lit);
        // La barre verticale prend les mêmes tableaux
        assertEquals(Skin.panel, Palette.dockPanelColor());
        assertEquals(Skin.pressed, Palette.dockPressedColor());
    }

    /** Style classique : volets bordés, dans les tons du fond choisi. */
    @Test public void classicStyleKeepsItsBorders() {
        theme(1, 23, 0, 0);
        assertFalse(Skin.flat);
        assertTrue(Skin.border != 0);
        assertTrue(Skin.litLine != 0);
        assertEquals(0x26, Skin.litFill >>> 24);
        assertEquals(Palette.map(0xFF12161F), Skin.panel);
        assertEquals(Palette.map(0xFF2A3142), Skin.border);
        assertEquals(Palette.map(0xFF1C2231), Skin.button);
    }

    /** Sous le doigt : la couleur bouge d'un sixième vers le blanc, ou vers le noir pour une couleur claire. */
    @Test public void aPressIsSeen() {
        assertEquals(0xFF292929, Skin.down(0xFF000000));
        assertEquals(0xFFD6D6D6, Skin.down(0xFFFFFFFF));
        assertEquals(0x80, Skin.down(0x80327B9B) >>> 24);
        for (int c : Skin.LIT) assertTrue(Skin.luma(Skin.down(c)) > Skin.luma(c) + 10);
    }

    @Test public void tablesAreComplete() {
        for (int[][] t : new int[][][]{Skin.SOFT, Skin.SOFT_LIGHT}) {
            assertEquals(24, t.length);
            for (int[] row : t) assertEquals(5, row.length);
        }
        assertEquals(24, Skin.LIT.length);
        assertEquals(24, Skin.LIT_LIGHT.length);
    }

    @Test public void cornersFollowSoftVsClassicStyle() {
        theme(1, 23, 0, 1);
        assertEquals(36f, Skin.corner(36f), 0f);
        assertEquals(30f, Skin.corner(30f), 0f);
        assertEquals(20f, Skin.corner(20f), 0f);
        assertEquals(59f, Skin.corner(59f), 0f);

        theme(1, 23, 0, 0);
        assertEquals(20f, Skin.corner(36f), 0f);
        assertEquals(16f, Skin.corner(30f), 0f);
        assertEquals(16f, Skin.corner(26f), 0f);
        assertEquals(14f, Skin.corner(24f), 0f);
        assertEquals(12f, Skin.corner(20f), 0f);
        assertEquals(10f, Skin.corner(17f), 0f);
        assertEquals(59f, Skin.corner(59f), 0f);
        assertEquals(42f, Skin.corner(42f), 0f);
    }
}
