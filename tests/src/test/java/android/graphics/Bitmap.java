package android.graphics;

import java.util.Arrays;

/**
 * Remplace le Bitmap d'Android pendant les tests (le vrai n'est que du code natif) : des points ARGB rangés ligne par ligne.
 * Avec BitmapFactory et Canvas : lire un vrai PNG et poser une image sur une autre.
 */
public final class Bitmap {
    public enum Config { ALPHA_8, RGB_565, ARGB_8888 }

    final int width, height;
    final int[] px;

    private Bitmap(int width, int height, int[] px) { this.width = width; this.height = height; this.px = px; }

    public static Bitmap createBitmap(int width, int height, Config config) {
        if (width <= 0 || height <= 0) throw new IllegalArgumentException("width and height must be > 0");
        return new Bitmap(width, height, new int[width * height]);
    }

    /** Pour les tests : une image faite de ces points. */
    public static Bitmap of(int[] px, int width) { return new Bitmap(width, px.length / width, px.clone()); }

    /** Pour les tests : tous les points. */
    public int[] pixels() { return px.clone(); }

    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public int getByteCount() { return px.length * 4; }
    public boolean isRecycled() { return false; }
    public int getPixel(int x, int y) { return px[at(x, y)]; }
    public void eraseColor(int c) { Arrays.fill(px, c); }

    public void getPixels(int[] out, int offset, int stride, int x, int y, int w, int h) {
        for (int j = 0; j < h; j++) System.arraycopy(px, at(x, y + j), out, offset + j * stride, w);
    }

    public void setPixels(int[] in, int offset, int stride, int x, int y, int w, int h) {
        for (int j = 0; j < h; j++) System.arraycopy(in, offset + j * stride, px, at(x, y + j), w);
    }

    private int at(int x, int y) {
        if (x < 0 || y < 0 || x >= width || y >= height) throw new IllegalArgumentException("hors de l'image : " + x + ", " + y);
        return y * width + x;
    }
}
