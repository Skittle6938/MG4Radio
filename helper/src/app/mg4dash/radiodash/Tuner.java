package app.mg4dash.radiodash;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.Scroller;

import java.util.ArrayList;
import java.util.List;

/**
 * Molette de fréquence FM / AM, dans la carte du centre (remplace le cadran sur toute la largeur) : l'aiguille reste au
 * milieu, la règle glisse sous le doigt et continue sur sa lancée. La radio s'accorde quand la règle s'arrête ; la fréquence
 * visée est dans une bulle au-dessus de la carte. Les boutons − et + avancent d'un pas ({@link #step}).
 */
final class Tuner extends View {
    interface OnTune { void tune(int khz); }

    /** Après un accord, la radio donne encore l'ancienne fréquence un instant : elle est ignorée pendant ce temps. */
    private static final long HOLD_MS = 1500;
    /** Accord après le dernier appui sur − ou +. */
    private static final long STEP_MS = 350;

    private final float d;
    private boolean am;
    private int min = 87500, max = 108000, step = 100;
    /** Fréquence sous l'aiguille, en kHz (entre deux pas pendant un glissement) ; -1 : pas encore connue. */
    private float at = -1;
    /** Fréquence visée par le doigt ou par − et +, -1 sinon. */
    private int aim = -1;
    private long heldUntil;
    private List<Integer> favorites = new ArrayList<>();
    private OnTune onTune;

    private final Paint mark = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint label;
    private final Scroller scroller;
    private final int slop;
    private VelocityTracker speed;
    private float downX, downAt;
    private boolean dragging, flung;

    Tuner(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        scroller = new Scroller(c);
        label = Fit.digits(Fit.paint(Fit.MEDIUM, 25 * d, Skin.second));
        label.setTextAlign(Paint.Align.CENTER);
        bubble = new Bubble();
    }

    void setOnTune(OnTune t) { onTune = t; }

    void setAm(boolean on) {
        if (on == am) return;
        am = on;
        min = am ? 522 : 87500;
        max = am ? 1620 : 108000;
        step = am ? 9 : 100;
        at = aim = -1;
        heldUntil = 0;
        scroller.forceFinished(true);
        flung = dragging = false;
        removeCallbacks(settle);
        hideBubble();
        invalidate();
    }

    void setFavorites(List<Integer> f) {
        if (f.equals(favorites)) return;
        favorites = f;
        invalidate();
    }

    /** Fréquence de la radio : la règle glisse jusqu'à elle si elle est proche, sinon s'y place. */
    void setValue(int khz) {
        if (khz <= 0 || am != khz < 30000 || busy()) return;   // pas encore connue, ou encore celle de l'autre bande
        khz = Math.max(min, Math.min(max, khz));   // au-delà de la règle (AM, 1701 kHz) : elle s'arrête à son bout
        if (khz == Math.round(at) && scroller.isFinished()) return;
        if (android.os.SystemClock.uptimeMillis() < heldUntil) return;
        if (at >= 0 && isShown() && Math.abs(khz - at) * px() < 3 * getWidth()) {
            if (!scroller.isFinished() && scroller.getFinalX() == x(khz)) return;
            scroller.startScroll(x(at), 0, x(khz) - x(at), 0, 300);
        } else {
            scroller.forceFinished(true);
            at = khz;
        }
        invalidate();
    }

    boolean isBusy() { return dragging || flung || aim >= 0; }

    private boolean busy() { return isBusy(); }

    /** Un pas vers le haut (1) ou vers le bas (-1) ; la radio s'accorde peu après le dernier. */
    void step(int dir) {
        if (at < 0) return;
        int from = aim >= 0 ? aim : snap(at);
        dragging = flung = false;
        aim = Math.max(min, Math.min(max, from + dir * step));
        scroller.forceFinished(true);
        scroller.startScroll(x(at), 0, x(aim) - x(at), 0, 120);
        showBubble();
        removeCallbacks(settle);
        postDelayed(settle, STEP_MS);
        invalidate();
    }

    /** Maintien de − ou + : l'accord attend la fin. */
    void hold() { removeCallbacks(settle); }

    void release() {
        if (aim < 0) return;
        removeCallbacks(settle);
        postDelayed(settle, STEP_MS);
    }

    /** Règle arrêtée : la radio s'accorde sur la fréquence visée. */
    private final Runnable settle = new Runnable() {
        @Override public void run() {
            int khz = aim;
            aim = -1;
            flung = dragging = false;
            hideBubble();
            if (khz < 0) return;
            scroller.forceFinished(true);
            at = khz;
            heldUntil = android.os.SystemClock.uptimeMillis() + HOLD_MS;
            invalidate();
            if (onTune != null) onTune.tune(khz);
        }
    };

    // ── Échelle ──────────────────────────────────────────────────────────────

    /** Pixels par kHz : 100 dp par MHz en FM, un pas de 9 kHz sur 10 dp en AM. */
    private float px() { return (am ? 1.1f : 0.1f) * d; }

    private int x(float khz) { return Math.round((khz - min) * px()); }

    private int snap(float khz) { return Math.max(min, Math.min(max, min + Math.round((khz - min) / step) * step)); }

    @Override public void computeScroll() {
        if (!scroller.computeScrollOffset()) return;
        at = Math.max(min, Math.min(max, min + scroller.getCurrX() / px()));
        if (flung) {
            aim = snap(at);
            showBubble();
            if (scroller.isFinished()) { aim = snap(min + scroller.getFinalX() / px()); post(settle); }
        } else if (scroller.isFinished()) at = snap(at);
        postInvalidateOnAnimation();
    }

    // ── Dessin ───────────────────────────────────────────────────────────────

    private static final String[] FM_MHZ = new String[22];
    static { for (int i = 0; i < FM_MHZ.length; i++) FM_MHZ[i] = String.valueOf(87 + i); }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth();
        if (at < 0 || w <= 0) return;
        float k = px(), mid = w / 2f, y0 = getHeight() / 2f - 49.5f * d;
        float labelY = Fit.middle(label, y0 + 25 * d);
        // FM : un trait tous les 100 kHz, plus haut à 500 kHz et au MHz ; AM : tous les 20 kHz, plus haut à 100 kHz
        int small = am ? 20 : 100, medium = am ? 100 : 500, big = am ? 100 : 1000;
        int first = (int) Math.floor((at - mid / k) / small) * small, last = (int) Math.ceil((at + mid / k) / small) * small;
        for (int f = Math.max(first, am ? 520 : 87500); f <= Math.min(last, am ? 1620 : 108000); f += small) {
            float x = mid + (f - at) * k;
            boolean top = f % big == 0;
            mark.setColor(edge(top ? Skin.icon : Skin.line, x, w));
            float h = top ? 26 * d : f % medium == 0 ? 19 * d : 11 * d;
            c.drawRect(x - d, y0 + 46 * d, x + d, y0 + 46 * d + h, mark);
            if (!top) continue;
            // Un nombre est effacé avant de toucher le bord, jamais coupé (« 10 » pour 102), et avant de passer sous l'aiguille
            int mhz = f / 1000;
            String s = am ? String.valueOf(f) : (mhz >= 87 && mhz <= 108 ? FM_MHZ[mhz - 87] : String.valueOf(mhz));
            float half = label.measureText(s) / 2, clear = (Math.abs(x - mid) - half) / (8 * d);
            label.setColor(faded(edge(Skin.second, x < mid ? x - half : x + half, w), clear));
            c.drawText(s, x, labelY, label);
        }
        for (Integer f : favorites) {
            float x = mid + (f - at) * k;
            if (f < min || f > max || x < 0 || x > w) continue;
            mark.setColor(edge(Skin.accent, x, w));
            c.drawCircle(x, y0 + 82.5f * d, 4.5f * d, mark);
        }
        mark.setColor(Skin.accent);
        c.drawRoundRect(mid - 2 * d, y0 + 12 * d, mid + 2 * d, y0 + 84 * d, 2 * d, 2 * d, mark);
    }

    /** Couleur qui s'efface près des bords : la règle continue au-delà. */
    private static int edge(int color, float x, int w) { return faded(color, Math.min(x, w - x) / (0.16f * w)); }

    /** [color] à cette opacité (de 0 à 1, au-delà : telle quelle). */
    private static int faded(int color, float share) {
        if (share >= 1) return color;
        return (color & 0x00FFFFFF) | Math.round((color >>> 24) * Math.max(0, share)) << 24;
    }

    // ── Doigt ────────────────────────────────────────────────────────────────

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (at < 0) return false;
        if (speed == null) speed = VelocityTracker.obtain();
        speed.addMovement(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                removeCallbacks(settle);
                scroller.forceFinished(true);
                flung = false;
                downX = e.getX();
                downAt = at;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && Math.abs(e.getX() - downX) < slop) return true;
                if (!dragging) { dragging = true; downX = e.getX(); }
                at = Math.max(min, Math.min(max, downAt - (e.getX() - downX) / px()));
                aim = snap(at);
                showBubble();
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
                speed.computeCurrentVelocity(1000);
                float v = dragging ? speed.getXVelocity() : 0;
                endSpeed();
                flung = true;
                if (dragging && Math.abs(v) > 300 * d) {
                    // Lancée : la règle s'arrête pile sur une fréquence
                    scroller.fling(x(at), 0, Math.round(-v), 0, 0, x(max), 0, 0);
                    scroller.setFinalX(x(snap(min + scroller.getFinalX() / px())));
                } else {
                    // Lâchée sans élan, ou touchée à un endroit : la fréquence la plus proche
                    float to = dragging ? at : at + (e.getX() - getWidth() / 2f) / px();
                    scroller.startScroll(x(at), 0, x(snap(to)) - x(at), 0, dragging ? 120 : 300);
                }
                dragging = false;
                aim = snap(min + scroller.getFinalX() / px());
                showBubble();
                postInvalidateOnAnimation();
                return true;
            case MotionEvent.ACTION_CANCEL:
                endSpeed();
                dragging = false;
                aim = -1;
                hideBubble();
                invalidate();
                return true;
            default:
                return true;
        }
    }

    private void endSpeed() {
        if (speed != null) speed.recycle();
        speed = null;
    }

    // ── Bulle au-dessus de la carte ──────────────────────────────────────────

    private final Bubble bubble;
    private ViewGroup host;
    private final int[] meLoc = new int[2], hostLoc = new int[2];
    private int bubbleAim = -1;
    private boolean bubbleAm;

    /** Fréquence visée, sur le calque du contenu de l'écran : elle passe par-dessus les stations, hors du doigt. */
    private void showBubble() {
        if (aim < 0) return;
        if (host != null && aim == bubbleAim && am == bubbleAm) return;
        if (host == null) {
            View root = getRootView().findViewById(android.R.id.content);
            if (!(root instanceof ViewGroup)) return;
            host = (ViewGroup) root;
            host.getOverlay().add(bubble);
        }
        bubbleAim = aim;
        bubbleAm = am;
        getLocationInWindow(meLoc);
        host.getLocationInWindow(hostLoc);
        bubble.text = Names.frequency(aim, am) + " " + Names.unit(am);
        float w = bubble.ink.measureText(bubble.text) + 56 * d, cx = meLoc[0] - hostLoc[0] + getWidth() / 2f, bottom = meLoc[1] - hostLoc[1] - 4 * d;
        bubble.setBounds(Math.round(cx - w / 2), Math.round(bottom - 84 * d), Math.round(cx + w / 2), Math.round(bottom));
        bubble.invalidateSelf();
    }

    private void hideBubble() {
        if (host != null) host.getOverlay().remove(bubble);
        host = null;
        bubbleAim = -1;
    }

    void cancel() {
        removeCallbacks(settle);
        scroller.forceFinished(true);
        endSpeed();
        aim = -1;
        dragging = flung = false;
        hideBubble();
        invalidate();
    }

    @Override protected void onDetachedFromWindow() {
        cancel();
        super.onDetachedFromWindow();
    }

    /** Carte ou écran caché pendant un geste : plus de bulle, rien n'est accordé. */
    @Override protected void onVisibilityChanged(View changed, int visibility) {
        super.onVisibilityChanged(changed, visibility);
        if (visibility == VISIBLE || bubble == null) return;
        removeCallbacks(settle);
        aim = -1;
        dragging = flung = false;
        hideBubble();
    }

    private final class Bubble extends Drawable {
        String text = "";
        final TextPaint ink = Fit.digits(Fit.paint(Fit.MEDIUM, 40 * d, Skin.onLit));
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private final Path tip = new Path();

        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            float t = 12 * d, x = b.exactCenterX();
            box.set(b.left, b.top, b.right, b.bottom - t);
            fill.setColor(Skin.lit);
            float br = Skin.corner(28) * d;
            c.drawRoundRect(box, br, br, fill);
            tip.reset();
            tip.moveTo(x - t, b.bottom - t - 1);
            tip.lineTo(x, b.bottom);
            tip.lineTo(x + t, b.bottom - t - 1);
            tip.close();
            c.drawPath(tip, fill);
            ink.setTextAlign(Paint.Align.CENTER);
            c.drawText(text, x, Fit.middle(ink, box.centerY()), ink);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
