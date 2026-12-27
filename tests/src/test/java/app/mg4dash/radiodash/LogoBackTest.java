package app.mg4dash.radiodash;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.file.Files;

/**
 * Fond des logos téléchargés dans le lecteur (règle du propriétaire, 14/12/2026) : la couleur du logo seulement pour
 * une plaque (bords droits, couleur uniforme tout le tour), sinon le fond du thème, blanc ou presque noir si le bord
 * du logo s'y perd.
 */
public class LogoBackTest {
    private static final int DARK = 0xFF121214, LIGHT = 0xFFFFFFFF;
    private static final int RED = 0xFFE30613, BLUE = 0xFF0057B8, WHITE = 0xFFFFFFFF, NAVY = 0xFF1A2B5C, YELLOW = 0xFFFFD500;
    private static final int W = 120;

    private static int[] canvas() { return new int[W * W]; }

    private static void rect(int[] px, int x0, int y0, int x1, int y1, int c) {
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) px[y * W + x] = c;
    }

    /** Rectangle aux coins arrondis de rayon r. */
    private static void rounded(int[] px, int x0, int y0, int x1, int y1, int r, int c) {
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) {
            int cx = Math.min(Math.max(x, x0 + r), x1 - r), cy = Math.min(Math.max(y, y0 + r), y1 - r);
            int dx = x - cx, dy = y - cy;
            if (dx * dx + dy * dy <= r * r) px[y * W + x] = c;
        }
    }

    private static void disc(int[] px, int cx, int cy, int r, int c) {
        for (int y = 0; y < W; y++) for (int x = 0; x < W; x++)
            if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= r * r) px[y * W + x] = c;
    }

    private static LogoBack.Shape shape(int[] px) { return LogoBack.shape(px, W, W); }

    @Test public void aSquareOrRectanglePlateKeepsItsColour() {
        int[] px = canvas();
        rect(px, 10, 30, 109, 89, RED);
        rect(px, 40, 50, 80, 70, WHITE);   // le nom de la station dans la plaque
        LogoBack.Shape s = shape(px);
        assertEquals(Integer.valueOf(RED), s.plate);
        assertEquals(RED, LogoBack.backing(s, DARK));
        assertEquals(RED, LogoBack.backing(s, LIGHT));
        // Un carré plein aussi, et des coins à peine arrondis (rayon 3 sur 100 points) restent droits
        int[] square = canvas();
        rect(square, 10, 10, 109, 109, BLUE);
        assertEquals(Integer.valueOf(BLUE), shape(square).plate);
        int[] soft = canvas();
        rounded(soft, 10, 10, 109, 109, 3, BLUE);
        assertEquals(Integer.valueOf(BLUE), shape(soft).plate);
    }

    @Test public void roundedOrRoundLogosAreNotPlates() {
        int[] rounded = canvas();
        rounded(rounded, 10, 10, 109, 109, 20, RED);
        assertNull(shape(rounded).plate);
        int[] round = canvas();
        disc(round, 60, 60, 50, RED);
        assertNull(shape(round).plate);
        // Trop petit pour juger : pas une plaque
        int[] tiny = canvas();
        rect(tiny, 0, 0, 9, 9, RED);
        assertNull(shape(tiny).plate);
    }

    @Test public void aPlateNeedsOneColourAllAround() {
        int[] halves = canvas();
        rect(halves, 10, 10, 59, 109, RED);
        rect(halves, 60, 10, 109, 109, BLUE);
        assertNull(shape(halves).plate);
        // Un filet d'un point d'une autre couleur tout autour : il se verrait sur un fond blanc
        int[] framed = canvas();
        rect(framed, 10, 10, 109, 109, RED);
        rect(framed, 11, 11, 108, 108, WHITE);
        assertNull(shape(framed).plate);
        // Un anticrénelage presque transparent sur le premier rang ne compte pas
        int[] faint = canvas();
        rect(faint, 9, 9, 110, 110, 0x10E30613);
        rect(faint, 10, 10, 109, 109, RED);
        assertEquals(Integer.valueOf(RED), shape(faint).plate);
    }

    @Test public void otherShapesSitOnTheThemeUnlessTheirEdgeIsLost() {
        int[] red = canvas();
        disc(red, 60, 60, 50, RED);
        assertEquals(DARK, LogoBack.backing(shape(red), DARK));
        assertEquals(LIGHT, LogoBack.backing(shape(red), LIGHT));
        // Bleu nuit sur le thème sombre : perdu, fond blanc ; sur le thème clair, le fond du thème
        int[] navy = canvas();
        disc(navy, 60, 60, 50, NAVY);
        assertEquals(LogoBack.WHITE, LogoBack.backing(shape(navy), DARK));
        assertEquals(LIGHT, LogoBack.backing(shape(navy), LIGHT));
        // Jaune ou blanc sur le thème clair : perdus, fond presque noir
        int[] yellow = canvas();
        disc(yellow, 60, 60, 50, YELLOW);
        assertEquals(LogoBack.BLACK, LogoBack.backing(shape(yellow), LIGHT));
        assertEquals(DARK, LogoBack.backing(shape(yellow), DARK));
        int[] white = canvas();
        disc(white, 60, 60, 50, WHITE);
        assertEquals(LogoBack.BLACK, LogoBack.backing(shape(white), LIGHT));
        assertEquals(DARK, LogoBack.backing(shape(white), DARK));
        // Un tiers du bord perdu seulement (rouge, bout droit bleu nuit) : le fond du thème reste
        int[] mixed = canvas();
        disc(mixed, 60, 60, 50, RED);
        for (int y = 0; y < W; y++) for (int x = 85; x < W; x++) if (mixed[y * W + x] != 0) mixed[y * W + x] = NAVY;
        LogoBack.Shape m = shape(mixed);
        int lost = LogoBack.lost(m.edge, DARK);
        assertTrue(lost > 0 && lost * 2 < m.edge.length);
        assertEquals(DARK, LogoBack.backing(m, DARK));
    }

    @Test public void emptyLogoKeepsTheTheme() {
        LogoBack.Shape s = shape(canvas());
        assertNull(s.plate);
        assertEquals(0, s.edge.length);
        assertEquals(DARK, LogoBack.backing(s, DARK));
    }

    @Test public void contrastIsTheWcagRatio() {
        assertEquals(21.0, LogoBack.ratio(0xFFFFFFFF, 0xFF000000), 0.01);
        assertEquals(1.0, LogoBack.ratio(RED, RED), 1e-9);
        assertTrue(LogoBack.ratio(NAVY, DARK) < LogoBack.LOST_RATIO);
        assertTrue(LogoBack.ratio(RED, DARK) > LogoBack.LOST_RATIO);
        assertEquals(LogoBack.ratio(RED, WHITE), LogoBack.ratio(WHITE, RED), 1e-12);
    }

    @Test public void alongCoversBothEndsOfASide() {
        int[] t = LogoBack.along(100, 2);
        assertEquals(2, t[0]);
        assertEquals(97, t[t.length - 1]);
        assertEquals(0, LogoBack.along(3, 2).length);
    }

    /** Cadre des points visibles : un logo entouré de vide se dessine aussi grand que les autres, dans les cases et le lecteur. */
    @Test public void theVisibleFrameIsKept() throws Exception {
        int[] px = canvas();
        rect(px, 30, 45, 89, 70, RED);
        assertArrayEquals(new int[]{30, 45, 89, 70}, shape(px).box);
        assertNull(shape(canvas()).box);
        assertTrue(read("Tile").contains("if (s.box != null) from.set(s.box[0], s.box[1], s.box[2] + 1, s.box[3] + 1);"));
        assertTrue(read("Player").contains("if (s.box != null) logoFrom.set(s.box[0], s.box[1], s.box[2] + 1, s.box[3] + 1);"));
    }

    private static String read(String type) throws Exception {
        return new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/" + type + ".java").toPath()), "UTF-8");
    }

    /** Corps d'une méthode, de sa signature à son accolade fermante. */
    private static String body(String src, String signature) {
        int at = src.indexOf(signature);
        assertTrue(signature, at >= 0);
        return src.substring(at, src.indexOf("\n    }\n", at));
    }

    /** Branchements : le lecteur pose ses logos avec LogoBack et le thème de Dash, et ne garde plus de vieille pochette. */
    @Test public void playerUsesTheRule() throws Exception {
        String logo = body(read("Player"), "private void logo(int w) {");
        assertTrue(logo.contains("LogoBack.Shape s = Pixels.shapeOf(art);"));
        assertTrue(logo.contains("cardColor = LogoBack.backing(s, dark == Pixels.CARD_DARK ? Skin.darkBack : Skin.lightBack);"));
        // Image du diaporama de moins de 5 min (pas toute noire), sinon l'image de la case (15/12/2026)
        String player = body(read("Art"), "static Bitmap forPlayer(");
        int slide = player.indexOf("Bitmap s = slide(c, sid);"), fresh = player.indexOf("if (s != null && !Pixels.isBlank(s)) return s;");
        assertTrue(slide >= 0 && slide < fresh && fresh < player.indexOf("return forTile(c, sid);"));
    }

    /**
     * Un logo n'est jamais voilé ni fondu (15/12/2026, bande sombre qui partait du bord du logo) : il est dessiné tel quel
     * sur sa carte. Le voile et le fondu ne servent que dans l'image de la station.
     */
    @Test public void noFadeOverALogo() throws Exception {
        String player = read("Player");
        assertTrue(player.contains("if (kind == LOGO) c.drawBitmap(art, logoFrom, logoAt, pic);"));
        String render = body(player, "private static Bitmap render(");
        assertEquals(player.split("new LinearGradient\\(", -1).length, render.split("new LinearGradient\\(", -1).length);
        assertEquals(player.split("render\\(art, ", -1).length, body(player, "private void cover(").split("render\\(art, ", -1).length);
        assertTrue(player.contains("if (kind == COVER) cover(w, h);\n        else if (kind == LOGO) logo(w);"));
        assertFalse(read("Tile").contains("Gradient("));
    }

    /**
     * Les couleurs du nouvel écran sont celles du thème : la recoloration de la radio d'origine n'y touche pas. Elle passait
     * le blanc du fond d'un logo en foncé dans le thème clair (bande sombre à gauche des logos, 15/12/2026).
     */
    @Test public void themePassLeavesThePlayerImage() throws Exception {
        String pal = read("Palette");
        String head = pal.substring(pal.indexOf("public static void recolor(View v) {"), pal.indexOf("try {", pal.indexOf("public static void recolor(View v) {")));
        assertTrue(head.contains("if (Boolean.TRUE.equals(v.getTag(SKIP_RECOLOR_TAG))) return;"));
        assertTrue(read("Player").contains("page.setTag(Palette.SKIP_RECOLOR_TAG, Boolean.TRUE);"));
        assertTrue(read("BottomRow").contains("setTag(Palette.SKIP_RECOLOR_TAG, Boolean.TRUE);"));
        assertTrue(body(read("RadioDash"), "private static boolean stationsPane(Activity a) {").contains("setTag(Palette.SKIP_RECOLOR_TAG, Boolean.TRUE);"));
    }

    /**
     * Le propriétaire, 15/12/2026 : « soit l'image DAB, soit l'icône de la liste », « tout traité comme ce qui est fait
     * par la FM », et sans logo FM garder l'image DAB même de plus de 5 minutes. Le lecteur prend la même image que la
     * session (forPlayer, puis l'ordre de la case : logo FM, logo diffusé, dernière image même ancienne) ; un logo, qu'il
     * vienne de la collection ou de la station, est posé sur son fond dans le lecteur et dans les cases ; pour MG4Dash,
     * voir DabCoverTest.
     */
    @Test public void dabLogosAreTreatedAsFmLogos() throws Exception {
        String rd = read("RadioDash"), art = body(rd, "private static void readArt(Activity a, int band, long station) {");
        assertTrue(art.contains("Bitmap b = band == 4 ? Art.forPlayer(a, station) : band == 1 ? FmLogo.shown(a) : null;"));
        assertTrue(art.contains("band != 4 || Art.isLogo(b) ? Player.LOGO : Pixels.isBlank(b) ? Player.NONE : Player.COVER;"));
        assertTrue(rd.contains("image = Art.forTile(a, id);"));
        assertTrue(rd.contains("logo = image != null && Art.isLogo(image);"));   // case DAB+ : logo sur son fond uni, comme en FM
        assertFalse(rd.contains("FmLogo.isLogo("));
        String src = read("Art"), tile = body(src, "static Bitmap forTile(");
        assertTrue(tile.contains("Bitmap l = stationLogo(c, sid);"));
        assertTrue(tile.contains("return l != null ? l : lastSlide(c, sid);"));
        String isLogo = body(src, "static boolean isLogo(Bitmap b) {");
        assertTrue(isLogo.contains("if (FmLogo.isLogo(b)) return true;"));
        assertTrue(isLogo.contains("spiLogoBitmaps.contains(b)"));   // logo diffusé (SPI), gardé par Art.logo (O(1))
    }
}
