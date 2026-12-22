package app.mg4dash.radiodash;

import android.graphics.Bitmap;

/**
 * Ce que la carte média de MG4Dash fait d'une image de la session sans la marque « logo » (MediaHub.blank, MediaStyle.isBlank et
 * cropBars, relevés dans son code le 22/12/2026) : les mêmes calculs, pour vérifier qu'un logo publié comme une pochette
 * y est montré entier.
 */
final class DashCard {
    private DashCard() {}

    /** Écartée comme vignette vide : la même couleur à sept endroits. */
    static boolean dropped(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        if (w < 4 || h < 4) return true;
        int c0 = b.getPixel(w / 2, h / 2);
        int[][] points = {{w / 4, h / 4}, {3 * w / 4, h / 4}, {w / 4, 3 * h / 4}, {3 * w / 4, 3 * h / 4}, {w / 2, h / 4}, {w / 2, 3 * h / 4}};
        for (int[] p : points) if (!close(b.getPixel(p[0], p[1]), c0)) return false;
        return true;
    }

    private static boolean close(int a, int b) {
        return Math.abs(red(a) - red(b)) < 8 && Math.abs(green(a) - green(b)) < 8 && Math.abs(blue(a) - blue(b)) < 8;
    }

    /** Écartée comme image toute noire. */
    static boolean allBlack(Bitmap b) {
        int step = Math.max(1, b.getWidth() / 24), bright = 0, n = 0;
        for (int x = 0; x < b.getWidth(); x += step) for (int y = 0; y < b.getHeight(); y += step) {
            n++;
            if (over(b.getPixel(x, y), 24)) bright++;
        }
        return n > 0 && bright * 50 < n;
    }

    /** Lignes noires qui seraient retirées en haut et en bas, l'image agrandie d'autant. */
    static int cropped(Bitmap b) {
        int h = b.getHeight(), max = h * 35 / 100, top = 0, bottom = 0;
        if (h < 20 || b.getWidth() < 20) return 0;
        while (top < max && dark(b, top)) top++;
        while (bottom < max && dark(b, h - 1 - bottom)) bottom++;
        return top + bottom < h / 20 ? 0 : top + bottom;
    }

    private static boolean dark(Bitmap b, int y) {
        int step = Math.max(1, b.getWidth() / 60), n = 0, bright = 0;
        for (int x = 0; x < b.getWidth(); x += step) {
            n++;
            if (over(b.getPixel(x, y), 28)) bright++;
        }
        return bright * 20 <= n;
    }

    private static boolean over(int c, int limit) { return red(c) > limit || green(c) > limit || blue(c) > limit; }
    private static int red(int c) { return (c >> 16) & 0xFF; }
    private static int green(int c) { return (c >> 8) & 0xFF; }
    private static int blue(int c) { return c & 0xFF; }
}
