package app.mg4dash.radiodash;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/**
 * Les 4 barres de l'indicateur de réception DAB+ (Signal), dessinées dans la place de l'antenne : de 40 % à 100 % de
 * la hauteur, les premières allumées dans une couleur, les autres dans une autre (le même blanc, en transparence).
 */
final class SignalBars extends Drawable {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int lit, on, off, alpha = 255;

    /** Change les barres ; vrai si quelque chose a changé (redessinées alors). */
    boolean set(int lit, int on, int off) {
        if (lit == this.lit && on == this.on && off == this.off) return false;
        this.lit = lit;
        this.on = on;
        this.off = off;
        invalidateSelf();
        return true;
    }

    @Override public void draw(Canvas c) {
        Rect b = getBounds();
        float w = b.width(), h = b.height();
        if (w <= 0 || h <= 0) return;
        // 4 barres et 3 écarts de 0,6 barre : 5 et 3 sur la maquette
        float bar = w / 5.8f, gap = bar * 0.6f, r = Math.min(bar / 3f, h / 14f);
        for (int i = 0; i < 4; i++) {
            float top = b.bottom - h * (0.4f + 0.2f * i), left = b.left + i * (bar + gap);
            paint.setColor(i < lit ? on : off);
            if (alpha != 255) paint.setAlpha(paint.getAlpha() * alpha / 255);
            c.drawRoundRect(left, top, left + bar, b.bottom, r, r, paint);
        }
    }

    @Override public void setAlpha(int alpha) {
        if (alpha == this.alpha) return;
        this.alpha = alpha;
        invalidateSelf();
    }

    @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
