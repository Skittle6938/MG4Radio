package app.mg4dash.radiodash;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.View;

/**
 * Recherche des stations, à la place de l'heure dans la carte du centre : la fréquence parcourue, le nombre de stations
 * trouvées et l'avancement ; à la fin, le résultat seul pendant quelques secondes.
 */
final class ScanStatus extends View {
    private final float d;
    private final TextPaint main, side;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bar = new RectF();
    private String left = "", right = "";
    /** Avancement de 0 à 1, -1 sans barre ; ou une durée connue, de [from] à [to] (uptimeMillis). */
    private float progress = -1;
    private long from, to;

    ScanStatus(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        main = Fit.digits(Fit.paint(Fit.MEDIUM, 34 * d, Skin.text));
        side = Fit.digits(Fit.paint(Fit.REGULAR, 26 * d, Skin.second));
    }

    /** @param to fin prévue ; 0 : l'avancement est [progress] */
    void show(String left, String right, float progress, long from, long to) {
        if (left.equals(this.left) && right.equals(this.right) && progress == this.progress && from == this.from && to == this.to) return;
        this.left = left;
        this.right = right;
        this.progress = progress;
        this.from = from;
        this.to = to;
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0 || left.isEmpty()) return;
        float p = progress;
        if (to > from) {
            long now = android.os.SystemClock.uptimeMillis();
            p = Math.max(0, Math.min(1, (now - from) / (float) (to - from)));
            if (now < to) postInvalidateDelayed(200);
        }
        boolean compact = h < 80 * d;
        if (p < 0) {
            // Résultat : une ligne, ou deux dans les langues longues
            main.setTextSize((compact ? 24 : 30) * d);
            StaticLayout t = Fit.block(main, left, w, 2);
            if (t.getLineCount() > 1) { main.setTextSize((compact ? 20 : 26) * d); t = Fit.block(main, left, w, 2); }
            c.save();
            c.translate(0, (h - t.getHeight()) / 2);
            t.draw(c);
            c.restore();
            return;
        }
        side.setTextSize((compact ? 22 : 26) * d);
        float rightW = right.isEmpty() ? 0 : side.measureText(right) + 16 * d;
        String s = Fit.line(main, left, (compact ? 26 : 34) * d, (compact ? 20 : 24) * d, w - rightW);
        float base = h / 2 + (compact ? 1 : 2) * d;
        c.drawText(s, 0, base, main);
        if (!right.isEmpty()) c.drawText(right, w - rightW + 16 * d, base, side);
        bar.set(0, base + (compact ? 12 : 17) * d, w, base + (compact ? 19 : 25) * d);
        fill.setColor(Skin.track);
        c.drawRoundRect(bar, 4 * d, 4 * d, fill);
        bar.right = Math.max(8 * d, w * Math.min(1, p));
        fill.setColor(Skin.accent);
        c.drawRoundRect(bar, 4 * d, 4 * d, fill);
    }
}
