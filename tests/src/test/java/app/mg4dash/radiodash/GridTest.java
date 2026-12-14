package app.mg4dash.radiodash;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.file.Files;

/** Grille des stations de la case de droite (MG4Radio #21) : 2 rangées de 4 grandes cases jusqu'à 8 stations. */
public class GridTest {
    /** Écran de la voiture (densité 1) : la carte élargie fait environ 1 120 dp, soit 5 colonnes de cases ordinaires. */
    private static final int WIDE = 1120, NARROW = 640, TILE = Grid.TILE_DP;

    @Test public void upToEightStationsFillTwoRowsOfFour() {
        for (int n = 1; n <= 8; n++) assertArrayEquals("stations " + n, new int[]{4, 2}, Grid.shape(WIDE, TILE, n));
    }

    @Test public void moreStationsKeepFiveColumnsAndThreeRows() {
        for (int n : new int[]{9, 10, 15, 16, 40}) assertArrayEquals("stations " + n, new int[]{5, 3}, Grid.shape(WIDE, TILE, n));
    }

    /** Aucune station : le message d'aide, la grille garde sa forme ordinaire (le réglage « Écoute » aussi). */
    @Test public void noStationKeepsTheUsualShape() {
        assertArrayEquals(new int[]{5, 3}, Grid.shape(WIDE, TILE, 0));
    }

    /** Carte de 640 dp (lecteur DAB+ non immersif) : 3 colonnes ; 4 y feraient des cases plus petites. */
    @Test public void narrowCardKeepsThreeColumns() {
        for (int n : new int[]{0, 1, 4, 8, 9, 20}) assertArrayEquals("stations " + n, new int[]{3, 3}, Grid.shape(NARROW, TILE, n));
    }

    /** Les grandes cases sont plus grandes que les ordinaires, à toute densité. */
    @Test public void bigTilesAreBigger() {
        for (int density = 1; density <= 3; density++) {
            int w = WIDE * density, tile = TILE * density, gap = 5 * density;
            int[] big = Grid.shape(w, tile, 8), usual = Grid.shape(w, tile, 9);
            int bigW = (w - 2 * gap * big[0]) / big[0], usualW = (w - 2 * gap * usual[0]) / usual[0];
            assertTrue(bigW > usualW * 5 / 4);
        }
    }

    /** Une largeur nulle (pas encore mise en page) ne divise pas par zéro. */
    @Test public void zeroWidthIsSafe() {
        assertArrayEquals(new int[]{3, 3}, Grid.shape(0, TILE, 4));
        assertTrue(Grid.shape(WIDE, 0, 4)[0] > 0);
    }

    /** RadioDash place les cases et le réglage « Écoute » d'après la même forme, et remplit 2 ou 3 rangées. */
    @Test public void renderUsesTheShape() throws Exception {
        String src = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/RadioDash.java").toPath()), "UTF-8");
        assertTrue(src.contains("int[] shape = Grid.shape(grid.getWidth(), dp(a, Grid.TILE_DP), list.size());"));
        assertTrue(src.contains("int w = (grid.getWidth() - 2 * dp(a, 5) * shape[0]) / shape[0];"));
        assertTrue(src.contains("COLUMNS = shape[0];"));
        assertTrue(src.contains("int fit = (visible - 2) / rows - 2 * gap - dp(a, 14) - labelH;"));
        assertTrue(!src.contains("dp(a, 215)"));
    }
}
