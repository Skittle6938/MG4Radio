package android.graphics;

/** Remplace le Canvas d'Android pendant les tests : pose une image sur une autre, à la même échelle. */
public class Canvas {
    private final Bitmap to;

    public Canvas(Bitmap to) { this.to = to; }

    public void drawBitmap(Bitmap b, float left, float top, Paint paint) {
        for (int y = 0; y < b.height; y++) for (int x = 0; x < b.width; x++) {
            int tx = x + (int) left, ty = y + (int) top;
            if (tx < 0 || ty < 0 || tx >= to.width || ty >= to.height) continue;
            to.px[ty * to.width + tx] = over(b.px[y * b.width + x], to.px[ty * to.width + tx]);
        }
    }

    /** c posé sur une couleur opaque ou transparente. */
    private static int over(int c, int under) {
        int a = c >>> 24, ua = (under >>> 24) * (255 - a) / 255, oa = a + ua;
        if (oa == 0) return 0;
        int out = oa << 24;
        for (int s = 16; s >= 0; s -= 8) out |= Math.round((((c >> s) & 0xFF) * a + ((under >> s) & 0xFF) * ua) / (float) oa) << s;
        return out;
    }
}
