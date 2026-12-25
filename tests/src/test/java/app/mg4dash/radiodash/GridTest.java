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

    /** Aucune station : le message d'aide, la grille garde sa forme ordinaire. */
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

    /** Volet des stations de l'écran de la voiture : 5 colonnes avec la barre verticale, 6 avec la barre en bas (volet plus large). */
    @Test public void theStationsPaneOfTheCar() {
        int side = Panes.width(Panes.of(1920, 720, 1, 96, false).stations) - 2 * 20;
        assertArrayEquals(new int[]{4, 2}, Grid.shape(side, TILE, 8));
        assertArrayEquals(new int[]{5, 3}, Grid.shape(side, TILE, 9));
        int wide = Panes.width(Panes.of(1920, 720, 1, 0, false).stations) - 2 * 20;
        assertArrayEquals(new int[]{4, 2}, Grid.shape(wide, TILE, 8));
        assertArrayEquals(new int[]{6, 3}, Grid.shape(wide, TILE, 20));
    }

    /** RadioDash place les cases d'après la même forme, et remplit 2 ou 3 rangées. */
    @Test public void renderUsesTheShape() throws Exception {
        String src = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/RadioDash.java").toPath()), "UTF-8");
        assertTrue(src.contains("int[] shape = Grid.shape(grid.getWidth(), dp(a, Grid.TILE_DP), list.size());"));
        assertTrue(src.contains("int gap = dp(a, 12), columns = shape[0], rows = shape[1];"));
        assertTrue(src.contains("int tileH = Math.max(dp(a, rows == 2 ? 150 : 136), (visible - (rows - 1) * gap) / rows);"));
        assertTrue(src.contains("Tile.Look look = rows == 2 ? Tile.Look.BIG : Tile.Look.SMALL;"));
        assertTrue(!src.contains("dp(a, 215)"));
    }
}
