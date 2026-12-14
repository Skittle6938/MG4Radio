package app.mg4dash.radiodash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.file.Files;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lisibilité en roulant de l'écran des stations (MG4Radio #16 à #19) : seuils à ne pas redescendre. */
public class ReadabilityTest {
    private static String read(String path) throws Exception {
        return new String(Files.readAllBytes(Repo.file(path).toPath()), "UTF-8");
    }

    private static int number(String src, String regex) {
        Matcher m = Pattern.compile(regex).matcher(src);
        assertTrue(regex, m.find());
        String v = m.group(1);
        return v.startsWith("0x") ? (int) Long.parseLong(v.substring(2), 16) : Integer.parseInt(v);
    }

    /**
     * #16 : le nom sous l'image d'une case fait au moins 20 sp, en gras, dans la couleur du texte principal ; plus grand
     * dans les grandes cases (#21). L'étoile grandit avec elles.
     */
    @Test public void tileNameIsLargeAndBright() throws Exception {
        String src = read("helper/src/app/mg4dash/radiodash/RadioDash.java");
        assertTrue(RadioDash.TILE_NAME_SP >= 20);
        assertTrue(RadioDash.TILE_NAME_BIG_SP > RadioDash.TILE_NAME_SP);
        assertTrue(RadioDash.STAR_BIG_DP > RadioDash.STAR_DP);
        assertTrue(src.contains("int nameSp = bigTiles ? TILE_NAME_BIG_SP : TILE_NAME_SP, starDp = bigTiles ? STAR_BIG_DP : STAR_DP;"));
        assertTrue(src.contains("TextView t = text(a, label, nameSp, TEXT);"));
        assertTrue(src.contains("COMPLEX_UNIT_SP, nameSp,"));   // la hauteur des rangées suit la taille du nom
        assertTrue(src.contains("new FrameLayout.LayoutParams(dp(a, starDp), dp(a, starDp), Gravity.TOP | Gravity.END)"));
    }

    /** #17 : la case de la station écoutée est remplie (au moins 35 % de la couleur d'action) avec un bord épais. */
    @Test public void playingTileIsFilled() throws Exception {
        String src = read("helper/src/app/mg4dash/radiodash/RadioDash.java");
        int fill = number(src, "SELECTED_FILL = (0x[0-9A-Fa-f]{8});");
        assertTrue((fill >>> 24) >= 0x59);
        assertTrue((fill & 0xFFFFFF) == 0x2979FF);   // couleur d'action, suivie par le thème (Palette.map)
        assertTrue(src.contains("if (selected) tileBg.setStroke(dp(a, 3), ACTION);"));
    }

    private static int[] grid(int cols, int rows, int... rgbOrMinus1) {
        // Grille remplie avec les couleurs données en boucle (-1 = transparent)
        int[] g = new int[cols * rows];
        for (int i = 0; i < g.length; i++) {
            int c = rgbOrMinus1[i % rgbOrMinus1.length];
            g[i] = c == -1 ? -1 : Immersive.luma(c);
        }
        return g;
    }

    private static int backing(int[] lumas, int cols, boolean lightTheme) {
        int[] s = Immersive.shades(lumas, cols);
        return Immersive.tileBacking(s[0], s[1], s[2] == 1, lightTheme);
    }

    /**
     * Cases FM et DAB+ : tout logo téléchargé est posé sur un fond uni (choix du propriétaire, 12/12/2026), celui du thème, sauf si le
     * logo s'y perdrait : un logo blanc (franceinfo) va sur fond sombre en thème clair, un logo noir sur fond blanc
     * en thème sombre.
     */
    @Test public void downloadedLogoSitsOnAPlainBackingThatShowsIt() throws Exception {
        final int T = -1, WHITE = 0xFFFFFF, RED = 0xE2001A, BLACK = 0x000000, NAVY = 0x003399, YELLOW = 0xFFDD00;
        int[] white = grid(10, 10, WHITE, T), red = grid(10, 10, RED, T), black = grid(10, 10, BLACK, T);
        int[] redAndWhite = grid(10, 10, RED, RED, WHITE, T), navy = grid(10, 10, NAVY, T), yellow = grid(10, 10, YELLOW, T);
        // Thème clair : fond blanc, sauf sous un logo clair ou en partie blanc
        assertEquals(Immersive.CARD_DARK, backing(white, 10, true));
        assertEquals(Immersive.CARD_DARK, backing(yellow, 10, true));
        assertEquals(Immersive.CARD_DARK, backing(redAndWhite, 10, true));
        assertEquals(Immersive.CARD_LIGHT, backing(red, 10, true));
        assertEquals(Immersive.CARD_LIGHT, backing(black, 10, true));
        assertEquals(Immersive.CARD_LIGHT, backing(navy, 10, true));
        // Thème sombre : fond presque noir, sauf sous un logo sombre
        assertEquals(Immersive.CARD_DARK, backing(white, 10, false));
        assertEquals(Immersive.CARD_DARK, backing(red, 10, false));
        assertEquals(Immersive.CARD_DARK, backing(redAndWhite, 10, false));
        assertEquals(Immersive.CARD_LIGHT, backing(black, 10, false));
        assertEquals(Immersive.CARD_LIGHT, backing(navy, 10, false));
        // Logo plein (aucune transparence dans son cadre) : il porte son fond, la case garde celui du thème
        int[] fullWhite = grid(10, 10, WHITE), fullBlack = grid(10, 10, BLACK);
        assertEquals(1, Immersive.shades(fullWhite, 10)[2]);
        assertEquals(0, Immersive.shades(white, 10)[2]);
        assertEquals(Immersive.CARD_LIGHT, backing(fullWhite, 10, true));
        assertEquals(Immersive.CARD_DARK, backing(fullBlack, 10, false));
        // Carré à coins arrondis transparents (Voltage, environ 5 %) : plein, comme dans MG4Dash ; 10 % et plus : transparent
        int[] rounded = grid(20, 20, WHITE);
        for (int i : new int[] {0, 1, 2, 3, 4, 20, 21, 22, 40, 41, 60, 15, 16, 17, 18, 19, 37, 38, 39, 58, 59, 79})
            rounded[i] = T;
        assertEquals(1, Immersive.shades(rounded, 20)[2]);
        assertEquals(Immersive.CARD_LIGHT, backing(rounded, 20, true));
        int[] tenPercent = grid(10, 10, WHITE);
        for (int i = 1; i <= 10; i++) tenPercent[i * 9 - 1] = T;   // 10 points sur 100, pas sur les bords du cadre
        assertEquals(0, Immersive.shades(tenPercent, 10)[2]);
        int[] ninePercent = grid(10, 10, WHITE);
        for (int i = 1; i <= 9; i++) ninePercent[i * 9 - 1] = T;
        assertEquals(1, Immersive.shades(ninePercent, 10)[2]);
        // Logo vide : pas de plantage, fond du thème
        assertEquals(Immersive.CARD_LIGHT, backing(grid(4, 4, T), 4, true));
        assertEquals(-1, Immersive.shades(grid(4, 4, T), 4)[3]);
        // Le fond contraste : presque noir et blanc
        assertTrue(Immersive.luma(Immersive.CARD_DARK) < 30 && Immersive.luma(Immersive.CARD_LIGHT) > 240);
        // Lecteur : règle inchangée (blanc sous un logo sombre, presque noir sinon)
        assertEquals(0xFFFFFFFF, Immersive.backing(Immersive.luma(0xFF000000)));
        assertEquals(0xFF0B0E14, Immersive.backing(Immersive.luma(0xFFFFFFFF)));
        // La même image dans les deux bandes, et un fond que la recoloration du thème ne touche pas
        String src = read("helper/src/app/mg4dash/radiodash/RadioDash.java");
        assertTrue(src.contains("if (b != null && FmLogo.isLogo(b)) {"));
        assertEquals(2, src.split("face = logoFace\\(a, ", -1).length - 1);
        assertTrue(src.contains("new android.graphics.drawable.PaintDrawable(fill)"));
        assertTrue(src.contains("+ \"|\" + Palette.isLight();"));   // case refaite au changement de thème
    }

    /**
     * #25 (et #18) : boutons du lecteur à l'échelle du widget média de MG4Dash (MediaStyle), choix du propriétaire du
     * 14/12/2026 : pilule de 160 x 76 dp (coins de 38) avec une icône de 36 dp, précédent / suivant dans des cases de
     * 80 x 80 dp avec une icône de 44 dp, 20 dp entre eux. L'icône de la pilule reste lisible : près de la moitié de
     * sa hauteur (#18). Dans les six lecteurs, la pilule vient d'abord (sous le texte), puis un espace, puis ◀ ▶.
     */
    @Test public void playerButtonsMatchTheDashMediaWidget() throws Exception {
        for (String n : new String[]{"radio_btn_play", "radio_btn_pause"}) {
            String xml = read("dash/res/drawable/" + n + ".xml");
            int w = number(xml, "android:width=\"(\\d+)dp\""), h = number(xml, "android:height=\"(\\d+)dp\"");
            assertEquals(n, 36, w);
            assertEquals(n, 36, h);
            assertTrue(n, h * 100 / Immersive.PILL_H_DP >= 45);
        }
        for (String n : new String[]{"rd_btn_prev", "rd_btn_next"}) {
            String xml = read("dash/res/drawable/" + n + ".xml");
            assertEquals(n, Immersive.SKIP_ICON_DP, number(xml, "android:width=\"(\\d+)dp\""));
            assertEquals(n, Immersive.SKIP_ICON_DP, number(xml, "android:height=\"(\\d+)dp\""));
        }
        assertEquals(160, Immersive.PILL_W_DP);
        assertEquals(76, Immersive.PILL_H_DP);
        assertEquals(38, Immersive.PILL_RADIUS_DP);
        assertEquals(44, Immersive.SKIP_ICON_DP);
        String bg = read("dash/res/drawable/rd_bg_play.xml");
        assertEquals(2, bg.split("android:radius=\"" + Immersive.PILL_RADIUS_DP + "dp\"", -1).length - 1);
        String[][] players = {
            {"radio_dab_fragment", "ib_dab_play_pause", "btn_dab_previous", "btn_dab_next"},
            {"radio_dab_fragment_right", "ib_dab_play_pause", "btn_dab_previous", "btn_dab_next"},
            {"radio_amfm_fragment", "btn_play_pause", "btn_previous", "btn_next"},
            {"radio_amfm_fragment_right", "btn_play_pause", "btn_previous", "btn_next"},
            {"radio_am_fragment", "btn_play_pause", "btn_previous", "btn_next"},
            {"radio_am_fragment_right", "btn_play_pause", "btn_previous", "btn_next"},
        };
        for (String[] p : players) {
            String xml = read("dash/res/layout-w1778dp/" + p[0] + ".xml");
            String pill = line(xml, "@id/" + p[1] + "\""), prev = line(xml, "@id/" + p[2] + "\""), next = line(xml, "@id/" + p[3] + "\"");
            assertTrue(p[0], pill.contains("android:layout_width=\"160.0dip\" android:layout_height=\"76.0dip\""));
            assertTrue(p[0], prev.contains("android:layout_width=\"80.0dip\" android:layout_height=\"80.0dip\""));
            assertTrue(p[0], next.contains("android:layout_width=\"80.0dip\" android:layout_height=\"80.0dip\" android:layout_marginStart=\"20.0dip\""));
            assertTrue(p[0], !pill.contains("layout_margin"));
            // Ordre de la rangée : pilule, espace extensible, précédent, suivant
            int iPill = xml.indexOf(pill), iPrev = xml.indexOf(prev), iNext = xml.indexOf(next);
            int iSpace = xml.indexOf("android:layout_weight=\"1.0\" />", iPill);
            assertTrue(p[0], iPill < iSpace && iSpace < iPrev && iPrev < iNext);
            assertEquals(p[0], -1, xml.substring(iNext).indexOf("android:layout_weight=\"1.0\" />"));
        }
        // La rangée DAB+ reste sous la colonne de texte : plus de décalage de 28 dp vers la gauche, et le décalage que
        // la radio pose sur un écran de 1920 px (144 px, 28 px) est retiré avant chaque image
        String src = read("helper/src/app/mg4dash/radiodash/RadioDash.java");
        assertTrue(!src.contains("centerControls"));
        assertTrue(src.contains("moved |= controlsRow(a);"));
        assertTrue(src.contains("lp.setMargins(0, 0, 0, 0);\n        lp.setMarginStart(0);"));
    }

    private static String line(String xml, String needle) {
        int i = xml.indexOf(needle);
        assertTrue(needle, i >= 0);
        int start = xml.lastIndexOf('\n', i) + 1, end = xml.indexOf('\n', i);
        return xml.substring(start, end < 0 ? xml.length() : end);
    }

    /** #19 : le voile sur l'image du lecteur ne descend nulle part sous 40 % de noir, et le texte a une ombre marquée. */
    @Test public void playerTextStaysReadableOverArtwork() throws Exception {
        String src = read("helper/src/app/mg4dash/radiodash/Immersive.java");
        Matcher m = Pattern.compile("Orientation\\.TOP_BOTTOM,\\s*new int\\[]\\{0x([0-9A-F]{2})000000, 0x([0-9A-F]{2})000000, 0x([0-9A-F]{2})000000}").matcher(src);
        assertTrue(m.find());
        for (int i = 1; i <= 3; i++) assertTrue(Integer.parseInt(m.group(i), 16) >= 0x66);
        assertTrue(src.contains("t.setShadowLayer(8f, 0f, 2f, 0xE6000000);"));
    }
}
