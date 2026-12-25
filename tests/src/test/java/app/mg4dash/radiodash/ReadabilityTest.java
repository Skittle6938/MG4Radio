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
     * #16 : le nom sous l'image d'une case fait au moins 20 sp, en demi-gras, dans la couleur du texte principal ; plus
     * grand dans les grandes cases (#21). L'étoile grandit avec elles.
     */
    @Test public void tileNameIsLargeAndBright() throws Exception {
        Tile.Look big = Tile.Look.BIG, small = Tile.Look.SMALL;
        for (Tile.Look l : new Tile.Look[]{big, small}) {
            assertTrue(l.nameMin >= 20);
            assertTrue(l.name > l.nameMin);
        }
        assertTrue(big.name > small.name);
        assertTrue(big.star > small.star);
        String src = read("helper/src/app/mg4dash/radiodash/Tile.java");
        assertTrue(src.contains("int ink = playing ? Skin.litInk : unnamed ? Skin.second : Skin.text;"));
        assertTrue(src.contains("text = Fit.paint(Fit.MEDIUM, look.name * d, ink);"));
        assertTrue(src.contains("line = Fit.line(text, under, look.name * d, look.nameMin * d, right - left - waves);"));
    }

    /** Aucun texte sous 20 sp, même réduit pour tenir : cases, lecteur, rangée du bas, molette, scan. */
    @Test public void noTextUnderTwentySp() throws Exception {
        int seen = 0;
        for (String f : new String[]{"Tile", "Player", "BottomRow", "Tuner", "ScanStatus"}) {
            String src = read("helper/src/app/mg4dash/radiodash/" + f + ".java");
            for (String regex : new String[]{"Fit\\.(?:paint|line|size)\\([^;]*?(\\d+) \\* d", "Fit\\.(?:line|size)\\([^;]*?\\d+ \\* d, (\\d+) \\* d",
                    "setTextSize\\((\\d+) \\* d", "setTextSize\\((\\d+)\\)", "COMPLEX_UNIT_[A-Z]+, (\\d+)", "sized\\([^;]*?, cover, ([\\d, ]+)\\)"}) {
                Matcher m = Pattern.compile(regex).matcher(src);
                while (m.find()) for (String n : m.group(1).split(", ")) {
                    seen++;
                    assertTrue(f + " : " + m.group(), Integer.parseInt(n) >= 20);
                }
            }
        }
        assertTrue("tailles trouvées : " + seen, seen >= 20);
    }

    /** #17 : la case de la station écoutée est remplie de la couleur allumée du thème (contrastes : SkinTest). */
    @Test public void playingTileIsFilled() throws Exception {
        String src = read("helper/src/app/mg4dash/radiodash/Tile.java");
        assertTrue(src.contains("setBackground(Skin.tileButton(c, playing, look.radius));"));
        String skin = read("helper/src/app/mg4dash/radiodash/Skin.java");
        assertTrue(skin.contains("if (flat) return button(c, lit, down(lit), radiusDp);"));
        assertTrue(skin.contains("outlined(c, litFill, radiusDp, litLine, strokeDp)"));
    }

    private static int[] grid(int cols, int rows, int... rgbOrMinus1) {
        // Grille remplie avec les couleurs données en boucle (-1 = transparent)
        int[] g = new int[cols * rows];
        for (int i = 0; i < g.length; i++) {
            int c = rgbOrMinus1[i % rgbOrMinus1.length];
            g[i] = c == -1 ? -1 : Pixels.luma(c);
        }
        return g;
    }

    private static int backing(int[] lumas, int cols, boolean lightTheme) {
        int[] s = Pixels.shades(lumas, cols);
        return Pixels.tileBacking(s[0], s[1], s[2] == 1, lightTheme);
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
        assertEquals(Pixels.CARD_DARK, backing(white, 10, true));
        assertEquals(Pixels.CARD_DARK, backing(yellow, 10, true));
        assertEquals(Pixels.CARD_DARK, backing(redAndWhite, 10, true));
        assertEquals(Pixels.CARD_LIGHT, backing(red, 10, true));
        assertEquals(Pixels.CARD_LIGHT, backing(black, 10, true));
        assertEquals(Pixels.CARD_LIGHT, backing(navy, 10, true));
        // Thème sombre : fond presque noir, sauf sous un logo sombre
        assertEquals(Pixels.CARD_DARK, backing(white, 10, false));
        assertEquals(Pixels.CARD_DARK, backing(red, 10, false));
        assertEquals(Pixels.CARD_DARK, backing(redAndWhite, 10, false));
        assertEquals(Pixels.CARD_LIGHT, backing(black, 10, false));
        assertEquals(Pixels.CARD_LIGHT, backing(navy, 10, false));
        // Logo plein (aucune transparence dans son cadre) : il porte son fond, la case garde celui du thème
        int[] fullWhite = grid(10, 10, WHITE), fullBlack = grid(10, 10, BLACK);
        assertEquals(1, Pixels.shades(fullWhite, 10)[2]);
        assertEquals(0, Pixels.shades(white, 10)[2]);
        assertEquals(Pixels.CARD_LIGHT, backing(fullWhite, 10, true));
        assertEquals(Pixels.CARD_DARK, backing(fullBlack, 10, false));
        // Carré à coins arrondis transparents (Voltage, environ 5 %) : plein, comme dans MG4Dash ; 10 % et plus : transparent
        int[] rounded = grid(20, 20, WHITE);
        for (int i : new int[] {0, 1, 2, 3, 4, 20, 21, 22, 40, 41, 60, 15, 16, 17, 18, 19, 37, 38, 39, 58, 59, 79})
            rounded[i] = T;
        assertEquals(1, Pixels.shades(rounded, 20)[2]);
        assertEquals(Pixels.CARD_LIGHT, backing(rounded, 20, true));
        int[] tenPercent = grid(10, 10, WHITE);
        for (int i = 1; i <= 10; i++) tenPercent[i * 9 - 1] = T;   // 10 points sur 100, pas sur les bords du cadre
        assertEquals(0, Pixels.shades(tenPercent, 10)[2]);
        int[] ninePercent = grid(10, 10, WHITE);
        for (int i = 1; i <= 9; i++) ninePercent[i * 9 - 1] = T;
        assertEquals(1, Pixels.shades(ninePercent, 10)[2]);
        // Logo vide : pas de plantage, fond du thème
        assertEquals(Pixels.CARD_LIGHT, backing(grid(4, 4, T), 4, true));
        assertEquals(-1, Pixels.shades(grid(4, 4, T), 4)[3]);
        // Le fond contraste : presque noir et blanc
        assertTrue(Pixels.luma(Pixels.CARD_DARK) < 30 && Pixels.luma(Pixels.CARD_LIGHT) > 240);
        // Lecteur : sa propre règle (LogoBackTest), mêmes blanc et presque noir que les cases
        assertEquals(Pixels.CARD_LIGHT, LogoBack.WHITE);
        assertEquals(Pixels.CARD_DARK, LogoBack.BLACK);
        // La même règle dans les deux bandes, et une case refaite au changement de thème
        String src = read("helper/src/app/mg4dash/radiodash/RadioDash.java"), tile = read("helper/src/app/mg4dash/radiodash/Tile.java");
        assertTrue(src.contains("logo = image != null && Art.isLogo(image);"));
        assertTrue(src.contains("+ \"|\" + Palette.isLight();"));
        assertTrue(tile.contains("boolean dark = Pixels.tileBacking(image, Skin.light) == Pixels.CARD_DARK;"));
        assertTrue(tile.contains("back = s.plate != null ? s.plate : dark ? Skin.darkBack : Skin.lightBack;"));
    }

    /**
     * Boutons du lecteur (dessin choisi par le propriétaire, 22/12/2026) : précédent, lecture, suivant sur toute la
     * largeur, à toucher sans viser. Disques de 118 dp, pilule de 214 x 118 dp ; l'icône de la pilule reste lisible,
     * près de la moitié de sa hauteur (#18). Mêmes mesures dans les six lecteurs, étoile comprise.
     */
    @Test public void playerButtonsAreLargeAndInOrder() throws Exception {
        for (String n : new String[]{"radio_btn_play", "radio_btn_pause"}) {
            String xml = read("dash/res/drawable/" + n + ".xml");
            int w = number(xml, "android:width=\"(\\d+)dp\""), h = number(xml, "android:height=\"(\\d+)dp\"");
            assertEquals(n, w, h);
            assertTrue(n, h * 100 / 118 >= 45);
        }
        String player = read("helper/src/app/mg4dash/radiodash/Player.java");
        int skip = number(player, "setLayerSize\\(1, Math\\.round\\((\\d+) \\* d\\)");
        for (String n : new String[]{"rd_btn_prev", "rd_btn_next"}) {
            String xml = read("dash/res/drawable/" + n + ".xml");
            assertEquals(n, skip, number(xml, "android:width=\"(\\d+)dp\""));
            assertEquals(n, skip, number(xml, "android:height=\"(\\d+)dp\""));
        }
        assertTrue(skip * 100 / 118 >= 40);
        assertEquals(2, read("dash/res/drawable/rd_bg_play.xml").split("android:radius=\"59dp\"", -1).length - 1);
        String[][] players = {
            {"radio_dab_fragment", "ib_dab_play_pause", "btn_dab_previous", "btn_dab_next", "ib_dab_favorite"},
            {"radio_dab_fragment_right", "ib_dab_play_pause", "btn_dab_previous", "btn_dab_next", "ib_dab_favorite"},
            {"radio_amfm_fragment", "btn_play_pause", "btn_previous", "btn_next", "ib_favorite"},
            {"radio_amfm_fragment_right", "btn_play_pause", "btn_previous", "btn_next", "ib_favorite"},
            {"radio_am_fragment", "btn_play_pause", "btn_previous", "btn_next", "ib_favorite"},
            {"radio_am_fragment_right", "btn_play_pause", "btn_previous", "btn_next", "ib_favorite"},
        };
        String disc = "android:layout_width=\"118.0dip\" android:layout_height=\"118.0dip\"", space = "<Space android:layout_width=\"0.0dip\"";
        for (String[] p : players) {
            String xml = read("dash/res/layout-w1778dp/" + p[0] + ".xml");
            String pill = line(xml, "@id/" + p[1] + "\""), prev = line(xml, "@id/" + p[2] + "\""), next = line(xml, "@id/" + p[3] + "\"");
            assertTrue(p[0], pill.contains("android:layout_width=\"214.0dip\" android:layout_height=\"118.0dip\" android:scaleType=\"center\""));
            assertTrue(p[0], prev.contains(disc));
            assertTrue(p[0], next.contains(disc));
            for (String l : new String[]{pill, prev, next}) assertTrue(p[0], !l.contains("layout_margin"));
            // Ordre de la rangée : précédent, espace, pilule, espace, suivant
            int iPrev = xml.indexOf(prev), iPill = xml.indexOf(pill), iNext = xml.indexOf(next);
            int before = xml.indexOf(space, iPrev), after = xml.indexOf(space, iPill);
            assertTrue(p[0], iPrev >= 0 && iPrev < before && before < iPill && iPill < after && after < iNext);
            // Étoile : dessin de 44 dp dans un disque de 84, zone de 124 dp au coin du lecteur (StarZoneTest)
            String star = line(xml, "@id/" + p[4] + "\"");
            assertTrue(p[0], star.contains("android:padding=\"40.0dip\" android:layout_width=\"124.0dip\" android:layout_height=\"124.0dip\""));
            assertTrue(p[0], star.contains("android:layout_alignParentTop=\"true\" android:layout_alignParentRight=\"true\""));
        }
        // La marge que la radio pose sur sa rangée DAB+ sur un écran de 1920 px (144 px, 28 px) est retirée avant chaque image
        String src = read("helper/src/app/mg4dash/radiodash/RadioDash.java");
        assertTrue(!src.contains("centerControls"));
        assertTrue(src.contains("boolean moved = place(a) | controlsRow(a);"));
        assertTrue(src.contains("lp.setMargins(0, 0, 0, 0);\n        lp.setMarginStart(0);"));
    }

    /** L'icône du bouton lecture se lit sur la couleur de tout logo : blanche, foncée sur le jaune, l'orange, le cyan. */
    @Test public void playIconReadsOnEveryLogoColour() throws Exception {
        String player = read("helper/src/app/mg4dash/radiodash/Player.java");
        assertTrue(player.contains("glyph = glyphOn(pill);"));
        assertTrue(player.contains("static int glyphOn(int color) { return LogoBack.ratio(WHITE, color) >= 3 ? WHITE : INK; }"));
        int ink = number(player, "INK = (0x[0-9A-F]{8});");
        for (int c = 0; c < 1 << 12; c++) {   // toutes les teintes, 16 niveaux par couleur
            int color = 0xFF000000 | ((c >> 8) * 0x11) << 16 | ((c >> 4 & 0xF) * 0x11) << 8 | (c & 0xF) * 0x11;
            double white = LogoBack.ratio(0xFFFFFFFF, color);
            assertTrue(Integer.toHexString(color), (white >= 3 ? white : LogoBack.ratio(ink, color)) >= 3);
        }
    }

    private static String line(String xml, String needle) {
        int i = xml.indexOf(needle);
        assertTrue(needle, i >= 0);
        int start = xml.lastIndexOf('\n', i) + 1, end = xml.indexOf('\n', i);
        return xml.substring(start, end < 0 ? xml.length() : end);
    }

    /**
     * #19 : le nom et les textes se lisent sur une image de la station, même blanche : voile de plus en plus foncé vers le
     * bas, contraste de 3 au moins du nom (330 dp au-dessus du bas du volet, au plus haut) aux boutons, et une ombre en plus.
     */
    /** #35 #9 : la bulle de fréquence de la molette est créée après d, sinon sa police fait 0 px. */
    @Test public void tunerBubbleIsCreatedAfterDensity() throws Exception {
        String src = read("helper/src/app/mg4dash/radiodash/Tuner.java");
        int dInit = src.indexOf("d = c.getResources().getDisplayMetrics().density;");
        int bInit = src.indexOf("bubble = new Bubble();");
        assertTrue(dInit > 0 && bInit > dInit);
        assertTrue(!src.contains("private final Bubble bubble = new Bubble();"));
    }

    @Test public void playerTextStaysReadableOverArtwork() throws Exception {
        String src = read("helper/src/app/mg4dash/radiodash/Player.java");
        int soft = number(src, "WHITE_SOFT = (0x[0-9A-F]{8})");
        double last = Double.MAX_VALUE;
        for (int dp = 330; dp >= 158; dp--) {
            int back = veiledWhite(src, dp);
            double name = LogoBack.ratio(0xFFFFFFFF, back), text = LogoBack.ratio(over(0xFFFFFFFF, (soft >>> 24) / 255.0, back), back);
            assertTrue(dp + " dp : " + name, name >= 3);
            // Textes sous le nom : 245 dp au plus haut (trois lignes)
            if (dp <= 245) assertTrue(dp + " dp : " + text, text >= 3);
            double seen = LogoBack.luminance(back);
            assertTrue("de plus en plus foncé", seen <= last);
            last = seen;
        }
        assertTrue(src.contains("float top = cover ? h - 158 * d - total"));
        assertTrue(src.contains("if (on) p.setShadowLayer(8 * d, 0, 2 * d, SHADOW);"));
    }

    /** L'étoile est en haut de l'image, là où le voile est le plus léger : son disque foncé la rend lisible sur du blanc. */
    @Test public void playerStarStaysReadableOverArtwork() throws Exception {
        String src = read("helper/src/app/mg4dash/radiodash/Player.java");
        int disc = number(src, "STAR_BACK = (0x[0-9A-F]{8})");
        // Disque de 84 dp, à 20 dp du haut d'un volet de 587 dp (barre verticale) ou 490 dp (dock en bas)
        for (int dp = 386; dp <= 567; dp++) {
            double seen = LogoBack.ratio(0xFFFFFFFF, over(disc | 0xFF000000, (disc >>> 24) / 255.0, veiledWhite(src, dp)));
            assertTrue(dp + " dp : " + seen, seen >= 4.5);
        }
        assertTrue(src.contains("if (kind == COVER) disc = STAR_BACK;\n        for (String n : new String[]{\"ib_dab_favorite\", \"ib_favorite\"}) {"));
    }

    /** Image blanche sous le voile du lecteur, [dp] au-dessus du bas du volet. */
    private static int veiledWhite(String src, int dp) {
        Matcher m = Pattern.compile("VEIL = \\{([^}]*)}, VEIL_AT = \\{([^}]*)}").matcher(src);
        assertTrue(m.find());
        String[] veil = m.group(1).split(", "), at = m.group(2).split(", ");
        assertEquals(veil.length, at.length);
        int k = 1;
        while (Integer.parseInt(at[k]) > dp) k++;
        double from = Integer.parseInt(at[k - 1]), to = Integer.parseInt(at[k]), t = (from - dp) / (from - to);
        int a = number(veil[k - 1], "(0x[0-9A-F]{8})"), b = number(veil[k], "(0x[0-9A-F]{8})");
        double alpha = ((a >>> 24) + ((b >>> 24) - (a >>> 24)) * t) / 255;
        return over(b | 0xFF000000, alpha, 0xFFFFFFFF);
    }

    /** [color] à [alpha] sur [back]. */
    private static int over(int color, double alpha, int back) {
        int out = 0xFF000000;
        for (int s = 0; s <= 16; s += 8) out |= (int) Math.round((color >> s & 0xFF) * alpha + (back >> s & 0xFF) * (1 - alpha)) << s;
        return out;
    }
}
