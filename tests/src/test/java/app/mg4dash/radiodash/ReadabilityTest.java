package app.mg4dash.radiodash;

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
