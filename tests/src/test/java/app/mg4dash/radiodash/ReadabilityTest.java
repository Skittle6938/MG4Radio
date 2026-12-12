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

    /** #16 : le nom sous l'image d'une case fait au moins 20 sp, en gras, dans la couleur du texte principal. */
    @Test public void tileNameIsLargeAndBright() throws Exception {
        String src = read("helper/src/app/mg4dash/radiodash/RadioDash.java");
        assertTrue(number(src, "TILE_NAME_SP = (\\d+);") >= 20);
        assertTrue(src.contains("TextView t = text(a, label, TILE_NAME_SP, TEXT);"));
        assertTrue(src.contains("COMPLEX_UNIT_SP, TILE_NAME_SP,"));   // la hauteur des rangées suit la taille du nom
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

    /** #18 : l'icône lecture / pause occupe plus de la moitié de la hauteur du bouton (100 dp). */
    @Test public void playPauseIconIsLarge() throws Exception {
        for (String n : new String[]{"radio_btn_play", "radio_btn_pause"}) {
            String xml = read("dash/res/drawable/" + n + ".xml");
            int w = number(xml, "android:width=\"(\\d+)dp\""), h = number(xml, "android:height=\"(\\d+)dp\"");
            assertTrue(n, w >= 56 && h >= 56 && h <= 80);
        }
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
