package app.mg4dash.radiodash;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextPaint;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;

/**
 * Case d'une station (favoris ou toutes les stations), dessinée d'un bloc : l'image d'abord, le nom dessous (choix du
 * propriétaire). L'image est le logo entier sur son fond, sinon la dernière image reçue, sinon les initiales ; une station
 * sans nom montre sa fréquence en grand. La station écoutée a sa case remplie.
 */
final class Tile extends View {
    /**
     * Mesures d'une grille, en dp : 2 rangées de 4 grandes cases, ou 3 rangées de 5. La zone de l'étoile est plus grande
     * que son dessin mais reste dans le coin de la case, à côté du nom : choisir une station ne doit jamais changer ses
     * favoris (le propriétaire, 22/12/2026). Avant : 48 et 54 dp de côté.
     */
    static final class Look {
        static final Look BIG = new Look(30, 12, 20, 58, 26, 21, 92, 32, 84, 74);
        static final Look SMALL = new Look(26, 10, 17, 46, 23, 21, 76, 28, 66, 62);

        /** Coins de la case, marge autour de l'image, coins de l'image, hauteur du nom. */
        final int radius, pad, imageRadius, row;
        /** Nom : taille, plus petite taille. Rond des initiales. Étoile dessinée, et zone qui réagit dans son coin. */
        final int name, nameMin, circle, star, starW, starH;

        Look(int radius, int pad, int imageRadius, int row, int name, int nameMin, int circle, int star, int starW, int starH) {
            this.radius = radius;
            this.pad = pad;
            this.imageRadius = imageRadius;
            this.row = row;
            this.name = name;
            this.nameMin = nameMin;
            this.circle = circle;
            this.star = star;
            this.starW = starW;
            this.starH = starH;
        }
    }

    private final Look look;
    private final float d;
    private Bitmap image;
    private boolean logo, playing;
    private final boolean starred, favorite;
    private final String name, freq, unit;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF frame = new RectF(), at = new RectF();
    private final Rect from = new Rect();
    private Paint picture;
    private int back;
    private TextPaint text, big;
    private String line = "", bigLine = "";
    private float lineX, lineY;
    private Drawable star;

    /**
     * @param image logo de la station ([logo]) ou dernière image reçue ; null sans image
     * @param name nom à montrer, "" s'il n'est pas connu : [freq] et [unit] prennent la place
     * @param starred montrer l'étoile (Toutes les stations), pleine si [favorite]
     */
    Tile(Context c, Look look, Bitmap image, boolean logo, String name, String freq, String unit, boolean playing,
            boolean starred, boolean favorite) {
        super(c);
        this.look = look;
        this.image = image;
        this.logo = logo;
        this.name = name;
        this.freq = freq;
        this.unit = unit;
        this.playing = playing;
        this.starred = starred;
        this.favorite = favorite;
        d = c.getResources().getDisplayMetrics().density;
        setBackground(Skin.tileButton(c, playing, look.radius));
        setContentDescription(name.isEmpty() ? freq + " " + unit : name);
        setClickable(true);
    }

    /** Met à jour l'état « en lecture » en place sans détruire la grille. */
    void setPlaying(boolean playing) {
        if (this.playing == playing) return;
        this.playing = playing;
        setBackground(Skin.tileButton(getContext(), playing, look.radius));
        if (getWidth() > 0 && getHeight() > 0) {
            onSizeChanged(getWidth(), getHeight(), getWidth(), getHeight());
            invalidate();
        }
    }

    /** Pose l'image décodée en arrière-plan sur cette case en place. */
    void setImage(Bitmap image, boolean logo) {
        if (this.image == image && this.logo == logo) return;
        this.image = image;
        this.logo = logo;
        if (getWidth() > 0 && getHeight() > 0) {
            onSizeChanged(getWidth(), getHeight(), getWidth(), getHeight());
            invalidate();
        }
    }

    boolean isPlayingTile() { return playing; }

    /**
     * Zone de l'étoile, posée sur la case dans son coin bas, à côté du nom. Rien n'y est dessiné au repos ; sous le doigt,
     * un rond autour de l'étoile montre que c'est elle qui est touchée, pas la station.
     */
    static View starZone(Context c, Look look, boolean playing, OnClickListener toggle) {
        float d = c.getResources().getDisplayMetrics().density;
        View v = new View(c);
        StateListDrawable s = new StateListDrawable();
        int size = Math.round((look.star + 18) * d), inset = Math.round((look.pad + 2 - 9) * d);
        LayerDrawable ring = new LayerDrawable(new Drawable[]{Skin.fill(c, (playing && Skin.flat) || !Skin.light ? 0x40FFFFFF : 0x26000000, 100, false)});
        ring.setLayerSize(0, size, size);
        ring.setLayerGravity(0, Gravity.BOTTOM | Gravity.RIGHT);
        ring.setLayerInset(0, 0, 0, inset, Math.round(look.row * d / 2) - size / 2);
        s.addState(new int[]{android.R.attr.state_pressed}, ring);
        v.setBackground(s);
        v.setOnClickListener(toggle);
        return v;
    }

    /** Place de la zone de l'étoile dans la case. */
    static FrameLayout.LayoutParams starPlace(Context c, Look look) {
        float d = c.getResources().getDisplayMetrics().density;
        return new FrameLayout.LayoutParams(Math.round(look.starW * d), Math.round(look.starH * d), Gravity.BOTTOM | Gravity.RIGHT);
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (w <= 0 || h <= 0) return;
        float pad = look.pad * d, row = look.row * d, mid = h - row / 2;
        frame.set(pad, pad, w - pad, h - row);
        picture = null;
        if (image != null && logo) {
            LogoBack.Shape s = Pixels.shapeOf(image);
            boolean dark = Pixels.tileBacking(image, Skin.light) == Pixels.CARD_DARK;
            back = s.plate != null ? s.plate : dark ? Skin.darkBack : Skin.lightBack;
            if (s.box != null) from.set(s.box[0], s.box[1], s.box[2] + 1, s.box[3] + 1);
            else from.set(0, 0, image.getWidth(), image.getHeight());
            // Logo entier, dans 80 % de la largeur et 74 % de la hauteur ; agrandi quatre fois au plus
            float k = Math.min(4 * d, Math.min(frame.width() * 0.8f / from.width(), frame.height() * 0.74f / from.height()));
            float hw = from.width() * k / 2, hh = from.height() * k / 2;
            at.set(frame.centerX() - hw, frame.centerY() - hh, frame.centerX() + hw, frame.centerY() + hh);
            picture = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        } else if (image != null) {
            // Dernière image de la station (pas de logo) : elle remplit la place
            back = Skin.darkBack;
            float k = Math.max(frame.width() / image.getWidth(), frame.height() / image.getHeight());
            Matrix m = new Matrix();
            m.setScale(k, k);
            m.postTranslate(frame.centerX() - image.getWidth() * k / 2, frame.centerY() - image.getHeight() * k / 2);
            BitmapShader shader = new BitmapShader(image, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            shader.setLocalMatrix(m);
            picture = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            picture.setShader(shader);
        } else back = Skin.light ? Skin.lightBack : Skin.darkBack;

        // Nom : au milieu dans les favoris, à gauche avec l'étoile à droite dans toutes les stations
        boolean unnamed = name.isEmpty();
        int ink = playing ? Skin.litInk : unnamed ? Skin.second : Skin.text;
        text = Fit.paint(Fit.MEDIUM, look.name * d, ink);
        float left = pad + 4 * d, right = w - pad - 4 * d, size = look.star * d;
        if (starred) {
            right -= size + 6 * d;
            star = Skin.icon(getContext(), favorite ? "radio_btn_collection" : "radio_btn_uncollection", playing ? Skin.litInk : Skin.second);
            int l = Math.round(w - pad - 2 * d - size), t = Math.round(mid - size / 2);
            if (star != null) star.setBounds(l, t, l + Math.round(size), t + Math.round(size));
        }
        float waves = playing && !starred ? look.name * d + 12 * d : 0;
        String under = !unnamed ? name : image == null ? unit : freq + " " + unit;
        line = Fit.line(text, under, look.name * d, look.nameMin * d, right - left - waves);
        float lineW = text.measureText(line);
        lineX = starred ? left : left + (right - left - waves - lineW) / 2 + waves;
        lineY = Fit.middle(text, mid);
        // Dans le cadre, sans image : la fréquence d'une station sans nom, sinon les initiales
        big = null;
        if (image == null) {
            String s = unnamed ? freq : Names.initials(name);
            big = unnamed ? Fit.digits(Fit.paint(Fit.LIGHT, 1, Skin.text)) : Fit.paint(Fit.MEDIUM, 1, Skin.onLit);
            float max = unnamed ? Math.min(64 * d, frame.height() * 0.6f) : look.circle * d * 0.39f;
            bigLine = Fit.line(big, s, max, 20 * d, unnamed ? frame.width() - 16 * d : look.circle * d * 0.84f);
            big.setTextAlign(Paint.Align.CENTER);
        }
    }

    @Override protected void onDraw(Canvas c) {
        if (text == null) return;
        fill.setColor(back);
        float r = Skin.corner(look.imageRadius) * d;
        c.drawRoundRect(frame, r, r, fill);
        if (picture != null && logo) c.drawBitmap(image, from, at, picture);
        else if (picture != null) c.drawRoundRect(frame, r, r, picture);
        else if (big != null) {
            if (!name.isEmpty()) {
                fill.setColor(Skin.lit);
                c.drawCircle(frame.centerX(), frame.centerY(), Math.min(look.circle * d, frame.height() * 0.86f) / 2, fill);
            }
            c.drawText(bigLine, frame.centerX(), Fit.middle(big, frame.centerY()), big);
        }
        if (playing && !starred) waves(c, lineX - look.name * d - 12 * d, getHeight() - look.row * d / 2);
        c.drawText(line, lineX, lineY, text);
        if (star != null) star.draw(c);
    }

    /** Barres d'un égaliseur devant le nom de la station écoutée. */
    private void waves(Canvas c, float x, float mid) {
        float k = look.name * d / 26f, bar = 5 * k, r = 2.5f * k;
        int[] top = {9, 1, 6, 13};
        fill.setColor(Skin.litInk);
        for (int i = 0; i < 4; i++) c.drawRoundRect(x + i * 7 * k, mid + (top[i] - 12) * k, x + i * 7 * k + bar, mid + 12 * k, r, r, fill);
    }
}
