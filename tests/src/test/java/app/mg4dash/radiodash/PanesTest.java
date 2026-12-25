package app.mg4dash.radiodash;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Place des volets : lecteur du côté de la barre, stations sur le reste, rangée du bas aux places de l'accueil Épuré. */
public class PanesTest {
    private static int[] r(int left, int top, int right, int bottom) { return new int[]{left, top, right, bottom}; }

    /** Écran de la voiture (1920 x 720, densité 1) avec la barre large à gauche : le réglage par défaut de MG4Dash. */
    @Test public void wideBarOnTheLeft() {
        Panes p = Panes.of(1920, 720, 1, 96, false);
        assertArrayEquals(r(121, 12, 708, 599), p.player);
        assertArrayEquals(r(721, 12, 1908, 599), p.stations);
        assertArrayEquals(r(121, 612, 708, 708), p.bands);
        assertArrayEquals(r(721, 612, 1308, 708), p.centre);
        assertArrayEquals(r(1321, 612, 1908, 708), p.modes);
        assertEquals("lecteur carré", Panes.width(p.player), Panes.height(p.player));
    }

    @Test public void thinBar() {
        Panes p = Panes.of(1920, 720, 1, 72, false);
        assertArrayEquals(r(97, 12, 692, 599), p.player);
        assertArrayEquals(r(705, 12, 1908, 599), p.stations);
        assertArrayEquals(r(1313, 612, 1908, 708), p.modes);
    }

    /** Barre à droite : tout est retourné, le lecteur et les bandes restent près de la barre. */
    @Test public void barOnTheRight() {
        Panes p = Panes.of(1920, 720, 1, 96, true);
        assertArrayEquals(r(1212, 12, 1799, 599), p.player);
        assertArrayEquals(r(12, 12, 1199, 599), p.stations);
        assertArrayEquals(r(1212, 612, 1799, 708), p.bands);
        assertArrayEquals(r(612, 612, 1199, 708), p.centre);
        assertArrayEquals(r(12, 612, 599, 708), p.modes);
    }

    /** Barre de MG4Dash en bas : les volets s'arrêtent au-dessus d'elle ; le côté de la barre verticale ne compte plus. */
    @Test public void barAtTheBottom() {
        Panes p = Panes.of(1920, 720, 1, 0, false);
        assertArrayEquals(r(16, 12, 636, 502), p.player);
        assertArrayEquals(r(649, 12, 1904, 502), p.stations);
        assertArrayEquals(r(16, 515, 636, 611), p.bands);
        assertArrayEquals(r(1282, 515, 1904, 611), p.modes);
        assertEquals(p, Panes.of(1920, 720, 1, 0, true));
    }

    /** Autres écrans et densités : rien ne se chevauche, rien ne sort, les blocs du bas suivent ceux du haut. */
    @Test public void nothingOverlapsOnAnyScreen() {
        for (int[] s : new int[][]{{1920, 720}, {1920, 1080}, {1778, 720}, {2560, 960}, {1280, 720}, {1280, 480}})
            for (float d : new float[]{1, 1.5f, 2}) for (int bar : new int[]{0, 72, 96}) for (int side = 0; side < 2; side++) {
                Panes p = Panes.of(s[0], s[1], d, bar, side == 1);
                String what = s[0] + " x " + s[1] + ", densité " + d + ", barre " + bar;
                int[][] all = {p.player, p.stations, p.bands, p.centre, p.modes};
                int gap = Math.round(Panes.GAP * d);
                for (int[] a : all) {
                    assertTrue(what, a[0] >= 0 && a[1] >= 0 && a[2] <= s[0] && a[3] <= s[1] && a[0] < a[2]);
                    for (int[] b : all) if (a != b)
                        assertTrue(what, a[2] + gap <= b[0] || b[2] + gap <= a[0] || a[3] + gap <= b[1] || b[3] + gap <= a[1]);
                }
                assertEquals(what, p.player[0], p.bands[0]);
                assertEquals(what, p.player[2], p.bands[2]);
                assertEquals(what, Math.min(p.stations[0], p.player[0]), Math.min(p.modes[0], p.bands[0]));
                assertEquals(what, Math.max(p.stations[2], p.player[2]), Math.max(p.modes[2], p.bands[2]));
            }
    }

    /** Cases d'un bloc : à un pixel près de la même largeur, séparées du même espace, sans rien perdre au bout. */
    @Test public void cellsFillTheirBlock() {
        for (int width : new int[]{587, 595, 620, 622, 1147, 1215}) for (int n = 1; n <= 6; n++) {
            int min = Integer.MAX_VALUE, max = 0;
            for (int i = 0; i < n; i++) {
                int w = Panes.cellWidth(width, 13, n, i);
                min = Math.min(min, w);
                max = Math.max(max, w);
                if (i > 0) assertEquals(13, Panes.cell(width, 13, n, i) - Panes.cell(width, 13, n, i - 1) - Panes.cellWidth(width, 13, n, i - 1));
            }
            assertTrue(max - min <= 1);
            assertEquals(0, Panes.cell(width, 13, n, 0));
            assertEquals(width, Panes.cell(width, 13, n, n - 1) + Panes.cellWidth(width, 13, n, n - 1));
        }
    }

    @Test public void sameLayoutIsEqual() {
        assertEquals(Panes.of(1920, 720, 1, 96, false), Panes.of(1920, 720, 1, 96, false));
        assertEquals(Panes.of(1920, 720, 1, 96, false).hashCode(), Panes.of(1920, 720, 1, 96, false).hashCode());
        assertNotEquals(Panes.of(1920, 720, 1, 96, false), Panes.of(1920, 720, 1, 96, true));
        assertNotEquals(Panes.of(1920, 720, 1, 96, false), Panes.of(1920, 720, 1, 72, false));
        assertNotEquals(Panes.of(1920, 720, 1, 96, false, true, false), Panes.of(1920, 720, 1, 96, false, false, false));
        assertNotEquals(Panes.of(1920, 720, 1, 96, false, false, false), Panes.of(1920, 720, 1, 96, false, false, true));
    }

    @Test public void completLayoutMatchesPreBeta4StructureAndNeverOverlaps() {
        for (int[] s : new int[][]{{1920, 720}, {1920, 1080}, {1778, 720}, {2560, 960}, {1280, 720}, {1280, 480}})
            for (float d : new float[]{1, 1.5f, 2}) for (int bar : new int[]{0, 72, 96})
                for (int side = 0; side < 2; side++) for (int dial = 0; dial < 2; dial++) for (int fog = 0; fog < 2; fog++) {
                    Panes p = Panes.of(s[0], s[1], d, bar, side == 1, false, dial == 1, fog == 1);
                    String what = s[0] + "x" + s[1] + " d=" + d + " bar=" + bar + " r=" + side + " dial=" + dial + " fog=" + fog;
                    assertTrue(what, !p.simple && p.gear != null);
                    assertEquals(what, dial == 1, p.dial != null);
                    java.util.List<int[]> rects = new java.util.ArrayList<>();
                    rects.add(p.player); rects.add(p.stations); rects.add(p.bands);
                    rects.add(p.gear); rects.add(p.modes); rects.add(p.centre);
                    if (p.dial != null) rects.add(p.dial);
                    int gap = Math.round(Panes.GAP * d);
                    for (int[] a : rects) {
                        assertTrue(what, a[0] >= 0 && a[1] >= 0 && a[2] <= s[0] && a[3] <= s[1] && a[0] < a[2] && a[1] < a[3]);
                        for (int[] b : rects) if (a != b)
                            assertTrue(what, a[2] + gap <= b[0] || b[2] + gap <= a[0] || a[3] + gap <= b[1] || b[3] + gap <= a[1]);
                    }
                    // Bandes + roue dentée au-dessus du lecteur
                    assertTrue(what, p.bands[3] < p.player[1] && p.gear[3] < p.player[1]);
                    // Modes + centre au-dessus des stations
                    assertTrue(what, p.modes[3] < p.stations[1] && p.centre[3] < p.stations[1]);
                    // Barre molette sous les stations
                    if (p.dial != null) {
                        assertEquals(what, p.stations[0], p.dial[0]);
                        assertEquals(what, p.stations[2], p.dial[2]);
                        assertTrue(what, p.stations[3] + gap == p.dial[1]);
                    }
                }
        // RHD + bouton antibrouillards : les modes s'écartent du coin haut gauche
        Panes noFog = Panes.of(1920, 720, 1, 96, true, false, false, false);
        Panes withFog = Panes.of(1920, 720, 1, 96, true, false, false, true);
        assertEquals(noFog.modes[0] + 84, withFog.modes[0]);
        // Dock horizontal en bas + bouton antibrouillards : les bandes s'écartent du coin haut gauche
        Panes botNoFog = Panes.of(1920, 720, 1, 0, false, false, false, false);
        Panes botWithFog = Panes.of(1920, 720, 1, 0, false, false, false, true);
        assertEquals(botNoFog.bands[0] + 72, botWithFog.bands[0]);
        assertEquals(88, botWithFog.bands[0]);
        assertTrue("hauteur volet stations Complet+dock+FM >= 420dp", Panes.height(Panes.of(1920, 720, 1, 0, false, false, true, true).stations) >= 420);
        // Sans bouton Réglages : pas de trou vide, les bandes prennent toute la largeur du lecteur
        Panes noGear = Panes.of(1920, 720, 1, 96, false, false, false, false, false);
        assertTrue(noGear.gear == null);
        assertEquals(noGear.player[0], noGear.bands[0]);
        assertEquals(noGear.player[2], noGear.bands[2]);
    }
}
