package app.mg4dash.radiodash;

/**
 * Place de chaque volet de l'écran de la radio, en pixels (calcul pur, sans vue) : le lecteur du côté de la barre, les
 * stations sur le reste, et en bas une rangée de trois blocs égaux aux mêmes places que sur l'accueil Épuré de MG4Dash
 * (bandes, heure ou fréquence, Favoris / Toutes / Réglages). Barre à droite : tout est retourné, le lecteur reste près
 * du conducteur. Un rectangle : {gauche, haut, droite, bas}.
 */
final class Panes {
    /** Marge de l'écran, espace entre deux volets, hauteur de la rangée du bas (dp). */
    static final int EDGE = 12, GAP = 13, ROW = 96;
    /** Barre horizontale de MG4Dash en bas : marge de côté et place prise en hauteur (84 dp + marge du bas). */
    static final int DOCK_SIDE = 16, DOCK_ROOM = 96;

    final int[] player, stations, bands, centre, modes;

    private Panes(int[] player, int[] stations, int[] bands, int[] centre, int[] modes) {
        this.player = player;
        this.stations = stations;
        this.bands = bands;
        this.centre = centre;
        this.modes = modes;
    }

    /**
     * @param barDp largeur de la barre verticale, 0 avec la barre horizontale en bas
     * @param right barre verticale à droite
     */
    static Panes of(int w, int h, float density, int barDp, boolean right) {
        int edge = px(EDGE, density), gap = px(GAP, density), row = px(ROW, density);
        boolean bottom = barDp <= 0;
        int bar = bottom ? 0 : edge + px(barDp, density) + gap, side = bottom ? px(DOCK_SIDE, density) : edge;
        int x0 = bottom ? side : right ? side : bar, x1 = w - (bottom ? side : right ? bar : side);
        int y1 = bottom ? h - px(DOCK_ROOM, density) - gap : h - edge;
        int block = Math.max(1, (x1 - x0 - 2 * gap) / 3), rowTop = y1 - row, paneBottom = rowTop - gap;
        boolean mirrored = right && !bottom;
        // De la barre vers le bord : un bloc, un bloc, puis le reste (l'arrondi va au dernier)
        return new Panes(at(x0, x1, 0, block, edge, paneBottom, mirrored),
                at(x0, x1, block + gap, x1 - x0 - block - gap, edge, paneBottom, mirrored),
                at(x0, x1, 0, block, rowTop, y1, mirrored),
                at(x0, x1, block + gap, block, rowTop, y1, mirrored),
                at(x0, x1, 2 * (block + gap), x1 - x0 - 2 * (block + gap), rowTop, y1, mirrored));
    }

    private static int[] at(int x0, int x1, int from, int width, int top, int bottom, boolean mirrored) {
        int left = mirrored ? x1 - from - width : x0 + from;
        return new int[] { left, top, left + width, bottom };
    }

    private static int px(int dp, float density) { return Math.round(dp * density); }

    static int width(int[] r) { return r[2] - r[0]; }

    static int height(int[] r) { return r[3] - r[1]; }

    /** Largeurs de [n] cases séparées de [gap] dans [width] pixels, sans perdre l'arrondi : bord gauche de la case [i]. */
    static int cell(int width, int gap, int n, int i) {
        return Math.round(i * (width + gap) / (float) n);
    }

    /** Largeur de la case [i] (voir cell). */
    static int cellWidth(int width, int gap, int n, int i) {
        return cell(width, gap, n, i + 1) - cell(width, gap, n, i) - gap;
    }

    @Override public boolean equals(Object o) {
        if (!(o instanceof Panes)) return false;
        Panes p = (Panes) o;
        return java.util.Arrays.equals(player, p.player) && java.util.Arrays.equals(stations, p.stations)
                && java.util.Arrays.equals(bands, p.bands) && java.util.Arrays.equals(centre, p.centre)
                && java.util.Arrays.equals(modes, p.modes);
    }

    @Override public int hashCode() {
        return 31 * java.util.Arrays.hashCode(player) + java.util.Arrays.hashCode(modes);
    }
}
