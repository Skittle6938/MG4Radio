package app.mg4dash.radiodash;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Étoile des favoris (le propriétaire, 22/12/2026) : une zone plus grande, facile à toucher en roulant, mais « pas trop
 * large non plus » : choisir une station ne doit jamais changer ses favoris.
 */
public class StarZoneTest {
    private static String read(String type) { return Repo.read(Repo.file("helper/src/app/mg4dash/radiodash/" + type + ".java")); }

    /** Toutes les grilles possibles de l'écran de la voiture : barre en bas, fine ou large, à gauche ou à droite, 1 à 40 stations. */
    @Test public void theZoneStaysInTheCornerOfTheTile() {
        int grids = 0;
        for (int bar : new int[]{0, 72, 96}) for (int side = 0; side < 2; side++) for (int left : new int[]{20, 84}) {
            int[] pane = Panes.of(1920, 720, 1, bar, side == 1).stations;
            int width = Panes.width(pane) - left - 20, height = Panes.height(pane) - 2 * 20;
            for (int n = 1; n <= 40; n++) {
                int[] shape = Grid.shape(width, Grid.TILE_DP, n);
                Tile.Look look = shape[1] == 2 ? Tile.Look.BIG : Tile.Look.SMALL;
                int h = Math.max(100, (height - (shape[1] - 1) * 12) / shape[1]);
                for (int i = 0; i < shape[0]; i++) {
                    int w = Panes.cellWidth(width, 12, shape[0], i);
                    String tile = "case de " + w + " x " + h;
                    assertTrue(tile, look.starW * 2 < w);
                    assertTrue(tile, look.starH * 2 < h);
                    // au plus un sixième de la case : les cinq autres choisissent la station
                    assertTrue(tile, look.starW * look.starH * 6 <= w * h);
                }
                grids++;
            }
        }
        assertTrue(grids == 480);
    }

    /** Presque deux fois la zone d'avant (carrés de 48 et 54 dp), au moins 20 dp autour de l'étoile vers l'intérieur de la case. */
    @Test public void theZoneIsMuchLargerThanTheStar() {
        Tile.Look small = Tile.Look.SMALL, big = Tile.Look.BIG;
        assertTrue(small.starW * small.starH * 10 >= 48 * 48 * 17);
        assertTrue(big.starW * big.starH * 10 >= 54 * 54 * 17);
        for (Tile.Look l : new Tile.Look[]{small, big}) {
            int right = l.pad + 2 + l.star, top = l.row / 2 + l.star / 2;   // bords de l'étoile dessinée, depuis le coin (Tile)
            assertTrue(l.starW - right >= 20);
            assertTrue(l.starH - top >= 20);
            // elle déborde à peine sur l'image : le logo choisit la station
            assertTrue(l.starH - l.row <= 20);
        }
    }

    /** La zone est posée où l'étoile est dessinée, et n'existe pas dans « Favoris » : aucun appui n'y retire une station. */
    @Test public void theZoneIsWhereTheStarIsDrawn() {
        String tile = read("Tile"), dash = read("RadioDash");
        assertTrue(tile.contains("Math.round(look.starW * d), Math.round(look.starH * d), Gravity.BOTTOM | Gravity.RIGHT);"));
        assertTrue(tile.contains("int l = Math.round(w - pad - 2 * d - size), t = Math.round(mid - size / 2);"));
        assertTrue(tile.contains("mid = h - row / 2;"));
        int at = dash.indexOf("if (!favOnly) cell.addView(Tile.starZone(a, look, ");
        assertTrue(at > 0);
        assertTrue(dash.substring(at, at + 600).contains("Tile.starPlace(a, look));"));
        assertFalse(dash.substring(at + 30).contains("Tile.starZone("));
    }

    /** L'étoile est neutre partout, pleine quand la station est en favori (le propriétaire, 19/12/2026). */
    @Test public void theStarIsNeutral() {
        assertTrue(read("Tile").contains("star = Skin.icon(getContext(), favorite ? \"radio_btn_collection\" : \"radio_btn_uncollection\", "
                + "playing ? Skin.litInk : Skin.second);"));
        String player = read("Player");
        int at = player.indexOf("for (String n : new String[]{\"ib_dab_favorite\", \"ib_favorite\"}) {");
        String star = player.substring(at, player.indexOf("\n        }\n", at));
        assertTrue(at > 0 && star.contains("setImageTintList(ColorStateList.valueOf(ink));"));
        assertFalse(star.contains("accent"));
        assertFalse(star.contains("vivid"));
    }
}
