package app.mg4dash.radiodash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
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

    /** Branchements : le lecteur pose ses logos avec LogoBack et le thème de Dash, et ne garde plus de vieille pochette. */
    @Test public void playerUsesTheRule() throws Exception {
        String imm = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/Immersive.java").toPath()), "UTF-8");
        assertTrue(imm.contains("int bg = LogoBack.backing(shapeOf(logo), theme);"));
        assertTrue(imm.contains("return 0xFF000000 | Palette.map(0xFF12161F);"));
        assertEquals(2, imm.split("edgeOf\\(art, ", -1).length - 1);   // image posée et prolongement recalculé
        assertFalse(imm.contains("DARK_LOGO"));
        String art = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/Art.java").toPath()), "UTF-8");
        int at = art.indexOf("static Bitmap forPlayer(");
        String player = art.substring(at, art.indexOf("\n    }\n", at));
        // Image du diaporama de moins de 5 min (pas toute noire), sinon l'image de la case (15/12/2026)
        assertTrue(player.indexOf("Bitmap s = slide(c, sid);") < player.indexOf("if (s != null && !Immersive.isBlank(s)) return s;"));
        assertTrue(player.indexOf("if (s != null && !Immersive.isBlank(s)) return s;") < player.indexOf("return forTile(c, sid);"));
    }

    /**
     * Un logo continue à gauche dans la couleur de son fond : aucun fondu ne voile sa gauche (15/12/2026, bande sombre
     * qui partait du bord du logo sur les logos qui ne sont pas des plaques). Une pochette plus étroite que le panneau
     * garde son fondu.
     */
    @Test public void noFadeOverALogo() throws Exception {
        assertFalse(Immersive.fadeShown(true, 400, 1000));
        assertFalse(Immersive.fadeShown(true, 1000, 1000));
        assertTrue(Immersive.fadeShown(false, 400, 1000));
        assertFalse(Immersive.fadeShown(false, 1000, 1000));
        String imm = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/Immersive.java").toPath()), "UTF-8");
        assertTrue(imm.contains("fade.setVisibility(fadeShown(onBacking(art), imgW, w) ? View.VISIBLE : View.GONE);"));
        assertFalse(imm.contains("fade.setVisibility(View.VISIBLE"));   // aucun autre endroit n'allume le fondu
        assertFalse(imm.contains("fade.setVisibility(imgW"));
        assertTrue(imm.contains("return backOf.containsKey(art);"));
    }

    /**
     * Thème clair avec le fond Noir (panneau blanc) : la recoloration du thème passe le blanc pur en foncé. Elle ne touche
     * plus l'image du lecteur (fond et fondu de la couleur du fond du logo : bande sombre sur la gauche des logos qui ne
     * sont pas des plaques, 15/12/2026), ni le bord des boutons en verre.
     */
    @Test public void themePassLeavesThePlayerImage() throws Exception {
        String pal = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/Palette.java").toPath()), "UTF-8");
        int at = pal.indexOf("public static void recolor(View v) {");
        assertTrue(at >= 0);
        String head = pal.substring(at, pal.indexOf("try {", at));
        assertTrue(head.contains("if (Immersive.TAG_HOLDER.equals(v.getTag())) return;"));
        String imm = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/Immersive.java").toPath()), "UTF-8");
        assertTrue(imm.contains("holder.setTag(TAG_HOLDER);"));
        assertTrue(imm.contains("container.findViewWithTag(TAG_HOLDER)"));
        assertEquals(0x33, Immersive.GLASS_EDGE >>> 24);
        assertNotEquals(0xFFFFFF, Immersive.GLASS_EDGE & 0xFFFFFF);
        assertFalse(imm.contains("setStroke(1, 0x33FFFFFF)"));
        assertFalse(imm.contains("star : 0x33FFFFFF"));
    }

    /**
     * Le propriétaire, 15/12/2026 : « soit l'image DAB, soit l'icône de la liste », « tout traité comme ce qui est fait
     * par la FM », et sans logo FM garder l'image DAB même de plus de 5 minutes. Le lecteur prend la même image que la
     * session (forPlayer, puis l'ordre de la case : logo FM, logo diffusé, dernière image même ancienne) ; un logo, qu'il
     * vienne de la collection ou de la station, est posé sur son fond dans le lecteur, sur son fond uni dans les cases, et
     * marqué « logo » pour MG4Dash.
     */
    @Test public void dabLogosAreTreatedAsFmLogos() throws Exception {
        String rd = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/RadioDash.java").toPath()), "UTF-8");
        int at = rd.indexOf("private static Bitmap playerArt(Activity a) {");
        assertTrue(at > 0);
        String body = rd.substring(at, rd.indexOf("\n    }\n", at));
        assertTrue(body.contains("Bitmap b = Art.forPlayer(a, currentDabServiceId(a));"));
        assertTrue(body.contains("return b != null && Art.isLogo(b) ? Immersive.opaque(b) : b;"));
        assertFalse(rd.contains("private static Bitmap art;"));
        assertTrue(rd.contains("if (b != null && Art.isLogo(b)) {"));   // case DAB+ : logo sur son fond uni, comme en FM
        assertFalse(rd.contains("FmLogo.isLogo("));
        String art = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/Art.java").toPath()), "UTF-8");
        int t = art.indexOf("static Bitmap forTile(");
        String tile = art.substring(t, art.indexOf("\n    }\n", t));
        assertTrue(tile.contains("Bitmap l = stationLogo(c, sid);"));
        assertTrue(tile.contains("return l != null ? l : lastSlide(c, sid);"));
        int g = art.indexOf("static boolean isLogo(Bitmap b) {");
        String isLogo = art.substring(g, art.indexOf("\n    }\n", g));
        assertTrue(isLogo.contains("if (FmLogo.isLogo(b)) return true;"));
        assertTrue(isLogo.contains("logos.snapshot().values()"));   // logo diffusé (SPI), gardé par Art.logo
        assertTrue(art.contains("b instanceof Bitmap && isLogo((Bitmap) b) ? \"logo\" : null);"));
        String imm = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/Immersive.java").toPath()), "UTF-8");
        assertTrue(imm.contains("if (art != null && !fm && !onBacking(art) && isBlank(art)) art = null;"));
    }
}
