package app.mg4dash.radiodash;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import java.util.ArrayList;
import java.util.List;

/**
 * Lecteur : le volet de gauche, dessiné d'un bloc derrière les boutons de la radio (choix du propriétaire, 22/12/2026).
 *  - image reçue de la station (pochette du titre) : elle remplit le volet, prolongée par sa version floue et assombrie
 *    pour que les textes blancs se lisent ;
 *  - logo : entier sur une carte, dans la couleur de son bord si c'est une plaque (LogoBack), jamais assombri ;
 *  - ni l'un ni l'autre : les initiales de la station.
 * Le nom, la fréquence et les textes viennent des vues cachées que le code SAIC remplit (RadioDash.player). Les boutons
 * précédent, lecture, suivant et l'étoile sont ceux de la radio : seuls leurs fonds et leurs couleurs sont posés ici.
 */
final class Player extends View {
    /** Rien à montrer, logo de la station, image de la station. */
    static final int NONE = 0, LOGO = 1, COVER = 2;
    /** Volet de la page (mise en page des six lecteurs) où cette vue est posée. */
    static final String TAG = "rd_player";

    /** Blanc des textes et des icônes posés sur une image. */
    private static final int WHITE = 0xFFFFFFFF, WHITE_SOFT = 0xD6FFFFFF, SHADOW = 0x73000000;
    /** Icône posée sur un bouton clair (logo jaune, blanc…). */
    private static final int INK = 0xFF1A1A1A;

    private final float d;
    private int kind = -1;
    private Bitmap art;
    private String name = "", freq = "", unit = "", said = "", extra = "";
    private boolean lost;
    /** Barres de réception à droite du nom : nombre allumé, ou -1 sans barres. */
    private int bars = -1, barsOn;
    /** Couleur vive du logo, pour le bouton lecture ; null pour un logo noir et blanc. */
    private Integer vivid;

    // Mise en place, refaite quand le contenu ou la taille change
    private boolean dirty = true;
    private int laidW, laidH;
    private final List<Para> paras = new ArrayList<>();
    private TextPaint namePaint, freqPaint, unitPaint;
    private String shownName = "";
    private float nameX, nameY, freqX, unitX;
    private final RectF card = new RectF(), logoAt = new RectF();
    private final Rect logoFrom = new Rect();
    private int cardColor;
    private Paint coverPaint;
    private Bitmap coverOf;
    private int coverW, coverH;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pic = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final RectF pane = new RectF();
    private final SignalBars signal = new SignalBars();

    private static final class Para {
        final StaticLayout text;
        final float y;
        Para(StaticLayout text, float y) { this.text = text; this.y = y; }
    }

    Player(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        setBackground(Skin.pane(c));
    }

    /** Lecteur d'une page de la radio, créé au premier passage ; null si la page n'en a pas. */
    static Player of(Activity a, View page) {
        View box = page.findViewWithTag(TAG);
        if (!(box instanceof ViewGroup)) return null;
        ViewGroup g = (ViewGroup) box;
        if (g.getChildCount() > 0 && g.getChildAt(0) instanceof Player) return (Player) g.getChildAt(0);
        // Ses couleurs viennent de Skin : la recoloration du thème laisse toute la page tranquille
        page.setTag(Palette.SKIP_RECOLOR_TAG, Boolean.TRUE);
        Player p = new Player(a);
        g.addView(p, new ViewGroup.LayoutParams(-1, -1));
        return p;
    }

    /**
     * Ce qu'il faut montrer ; appelé avant chaque image de l'écran, ne redessine que si quelque chose a changé.
     * @param name nom de la station, "" s'il n'est pas connu (la fréquence prend alors sa place)
     * @param freq fréquence en FM et en AM, sinon ""
     * @param said texte de la station (titre en cours, texte RDS), recherche en cours, ou « Non reçue » ([lost])
     * @param bars barres de réception à côté du nom, -1 pour aucune ; [barsOn] leur couleur, 0 pour celle du lecteur
     * @return vrai si quelque chose a changé
     */
    boolean show(int kind, Bitmap art, String name, String freq, String unit, String said, boolean lost, int bars, int barsOn) {
        return show(kind, art, name, freq, unit, said, lost, bars, barsOn, "");
    }

    boolean show(int kind, Bitmap art, String name, String freq, String unit, String said, boolean lost, int bars, int barsOn, String extra) {
        if (extra == null) extra = "";
        if (kind == NONE) art = null;
        if (kind == this.kind && art == this.art && lost == this.lost && bars == this.bars && barsOn == this.barsOn
                && name.equals(this.name) && freq.equals(this.freq) && unit.equals(this.unit) && said.equals(this.said)
                && extra.equals(this.extra)) return false;
        if (art != this.art || kind != this.kind) vivid = kind == LOGO && art != null ? Pixels.vividColor(art) : null;
        this.kind = kind;
        this.art = art;
        this.name = name;
        this.freq = freq;
        this.unit = unit;
        this.said = said;
        this.extra = extra;
        this.lost = lost;
        this.bars = bars;
        this.barsOn = barsOn;
        dirty = true;
        invalidate();
        return true;
    }

    // ── Dessin ───────────────────────────────────────────────────────────────

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (kind < 0 || w <= 0 || h <= 0) return;
        if (dirty || laidW != w || laidH != h) layOut(w, h);
        if (kind == COVER) {
            pane.set(0, 0, w, h);
            c.drawRoundRect(pane, Skin.corner(36) * d, Skin.corner(36) * d, coverPaint);
        } else {
            fill.setColor(cardColor);
            c.drawRoundRect(card, Skin.corner(28) * d, Skin.corner(28) * d, fill);
            if (kind == LOGO) c.drawBitmap(art, logoFrom, logoAt, pic);
            else drawInitials(c);
        }
        if (namePaint == null) return;
        c.drawText(shownName, nameX, nameY, namePaint);
        if (freqPaint != null) c.drawText(freq, freqX, nameY, freqPaint);
        if (unitPaint != null) c.drawText(unit, unitX, nameY, unitPaint);
        if (bars >= 0) signal.draw(c);
        for (Para p : paras) {
            c.save();
            c.translate(28 * d, p.y);
            p.text.draw(c);
            c.restore();
        }
    }

    /** Station sans image : ses initiales dans un rond, ou l'icône radio si son nom n'est pas connu. */
    private Drawable radioIcon;
    private int radioIconColor;
    private TextPaint initialsPaint;
    private float initialsSize;
    private int initialsColor;

    private void drawInitials(Canvas c) {
        float r = Math.min(74 * d, card.height() * 0.36f), x = card.centerX(), y = card.centerY();
        fill.setColor(Skin.lit);
        c.drawCircle(x, y, r, fill);
        String s = Names.initials(name);
        if (s.isEmpty()) {
            if (radioIcon == null || radioIconColor != Skin.onLit) {
                radioIcon = Skin.icon(getContext(), "rd_ic_radio", Skin.onLit);
                radioIconColor = Skin.onLit;
            }
            if (radioIcon == null) return;
            int half = Math.round(r * 0.56f);
            radioIcon.setBounds(Math.round(x) - half, Math.round(y) - half, Math.round(x) + half, Math.round(y) + half);
            radioIcon.draw(c);
            return;
        }
        float sz = r * 0.76f;
        if (initialsPaint == null || initialsSize != sz || initialsColor != Skin.onLit) {
            initialsPaint = Fit.paint(Fit.MEDIUM, sz, Skin.onLit);
            initialsPaint.setTextAlign(Paint.Align.CENTER);
            initialsSize = sz;
            initialsColor = Skin.onLit;
        }
        c.drawText(s, x, Fit.middle(initialsPaint, y), initialsPaint);
    }

    // ── Mise en place ────────────────────────────────────────────────────────

    private void layOut(int w, int h) {
        dirty = false;
        laidW = w;
        laidH = h;
        // Carte du logo : 246 dp de haut dans un volet de 587, moins haute quand la barre de MG4Dash est en bas
        card.set(16 * d, 16 * d, w - 16 * d, Math.max(100 * d, h - 325 * d));
        if (kind == COVER) cover(w, h);
        else if (kind == LOGO) logo(w);
        else cardColor = Skin.light ? Skin.lightBack : Skin.darkBack;
        texts(w, h);
    }

    /** Logo entier sur sa carte : 40 dp de marge de côté, un dixième en haut et en bas, sans passer sous l'étoile. */
    private void logo(int w) {
        LogoBack.Shape s = Pixels.shapeOf(art);
        int dark = Pixels.tileBacking(art, Skin.light);
        cardColor = LogoBack.backing(s, dark == Pixels.CARD_DARK ? Skin.darkBack : Skin.lightBack);
        if (s.box != null) logoFrom.set(s.box[0], s.box[1], s.box[2] + 1, s.box[3] + 1);
        else logoFrom.set(0, 0, art.getWidth(), art.getHeight());
        float bw = logoFrom.width(), bh = logoFrom.height(), cx = card.centerX(), cy = card.centerY();
        float k = Math.min(4 * d, Math.min((card.width() - 80 * d) / bw, card.height() * 0.84f / bh));
        float starLeft = w - 112 * d, starBottom = 112 * d;
        if (cx + bw * k / 2 > starLeft && cy - bh * k / 2 < starBottom) k = Math.min(k, 2 * (starLeft - cx) / bw);
        logoAt.set(cx - bw * k / 2, cy - bh * k / 2, cx + bw * k / 2, cy + bh * k / 2);
    }

    /** Nom, fréquence ou réception à sa droite, textes dessous. */
    private void texts(int w, int h) {
        paras.clear();
        freqPaint = unitPaint = null;
        boolean cover = kind == COVER;
        int main = cover ? WHITE : Skin.text, soft = cover ? WHITE_SOFT : Skin.second;
        float left = 28 * d, full = w - 2 * left, gap = 16 * d;
        boolean alone = name.isEmpty() && !freq.isEmpty(), beside = !name.isEmpty() && !freq.isEmpty();
        String title = alone ? freq : name, under = "";

        // Nom : à côté de la fréquence ou des barres, sinon sur toute la largeur
        namePaint = shadow(Fit.paint(Fit.LIGHT, 68 * d, main), cover);
        if (alone) Fit.digits(namePaint);
        unitPaint = freq.isEmpty() ? null : shadow(Fit.paint(Fit.REGULAR, 30 * d, soft), cover);
        float unitW = unitPaint == null ? 0 : unitPaint.measureText(unit), taken = 0;
        if (beside) {
            freqPaint = shadow(Fit.digits(Fit.paint(Fit.LIGHT, 60 * d, main)), cover);
            taken = freqPaint.measureText(freq) + 9 * d + unitW + gap;
            if (Fit.size(namePaint, title, 68 * d, 34 * d, full - taken) < 48 * d) {
                // Nom trop long pour rester grand à côté : il prend toute la largeur, la fréquence passe dessous
                under = freq + " " + unit;
                freqPaint = unitPaint = null;
                taken = 0;
            }
        } else if (alone) taken = 10 * d + unitW;
        else if (bars >= 0) taken = 49 * d + gap;

        // Textes de la station, du plus grand au plus petit : une ligne, deux, puis trois
        List<StaticLayout> lines = new ArrayList<>();
        float biggest = 68 * d;
        if (!under.isEmpty()) lines.add(Fit.block(shadow(Fit.digits(Fit.paint(Fit.REGULAR, 30 * d, soft)), cover), under, full, 1));
        else if (!extra.isEmpty()) lines.add(Fit.block(shadow(Fit.paint(Fit.REGULAR, 24 * d, soft), cover), extra, full, 1));
        int cut = cover && !lost ? said.indexOf(" - ") : -1;
        if (cut > 0 && !said.substring(cut + 3).trim().isEmpty()) {
            lines.add(sized(said.substring(0, cut).trim(), main, full, cover, 36, 30));
            lines.add(sized(said.substring(cut + 3).trim(), soft, full, cover, 28, 26));
        } else if (!said.isEmpty()) {
            int color = !lost ? soft : cover ? 0xFFFF6B6B : Skin.lost;
            StaticLayout t = under.isEmpty() && extra.isEmpty() ? sized(said, color, full, cover, 30, 28, 24) : sized(said, color, full, cover, 28, 24);
            if (t.getLineCount() > 2) biggest = 56 * d;
            lines.add(t);
        }

        shownName = title.isEmpty() ? "" : Fit.line(namePaint, title, biggest, 34 * d, full - taken);
        // Nom pas encore connu : les textes sont au milieu, sans ligne vide au-dessus
        boolean unnamed = title.isEmpty() && bars < 0;
        float nameH = unnamed ? 0 : Fit.height(namePaint), total = nameH, between = unnamed ? 0 : 8 * d;
        for (StaticLayout t : lines) total += t.getHeight() + (t == lines.get(0) ? between : 2 * d);
        // Sur une image, les textes sont posés au-dessus des boutons ; sous un logo, au milieu de la place qui reste
        float top = cover ? h - 158 * d - total : (card.bottom + 9 * d + h - 126 * d - total) / 2;
        if (!cover) top = Math.max(card.bottom + 6 * d, Math.min(top, h - 138 * d - total));
        nameX = left;
        nameY = top - namePaint.getFontMetrics().ascent;
        if (alone) unitX = left + namePaint.measureText(shownName) + 10 * d;
        else if (freqPaint != null) {
            unitX = w - left - unitW;
            freqX = unitX - 9 * d - freqPaint.measureText(freq);
        }
        if (bars >= 0) {
            float right = w - left, mid = top + nameH / 2;
            signal.setBounds(Math.round(right - 49 * d), Math.round(mid - 21 * d), Math.round(right), Math.round(mid + 21 * d));
            int on = barsOn != 0 ? barsOn : cover ? WHITE : Skin.accent;
            signal.set(bars, on, (on & 0x00FFFFFF) | 0x47000000);
        }
        float y = top + nameH + between;
        for (StaticLayout t : lines) {
            paras.add(new Para(t, y));
            y += t.getHeight() + 2 * d;
        }
        setContentDescription(title);
    }

    /** [s] à la première des tailles [sizes] où il tient (une ligne à la première, deux à la deuxième…) ; coupé à la dernière. */
    private StaticLayout sized(String s, int color, float width, boolean cover, int... sizes) {
        for (int i = 0; ; i++) {
            TextPaint p = shadow(Fit.paint(Fit.REGULAR, sizes[i] * d, color), cover);
            if (i == sizes.length - 1) return Fit.block(p, s, width, i + 1);
            StaticLayout t = Fit.block(p, s, width, i + 2);
            if (t.getLineCount() <= i + 1) return t;
        }
    }

    private TextPaint shadow(TextPaint p, boolean on) {
        if (on) p.setShadowLayer(8 * d, 0, 2 * d, SHADOW);
        return p;
    }

    // ── Image de la station ──────────────────────────────────────────────────

    private static final java.util.concurrent.ExecutorService COVER_IO = java.util.concurrent.Executors.newSingleThreadExecutor();
    private volatile int coverGen;

    /** Image du volet entier, préparée une fois par image reçue (flou calculé hors thread UI). */
    private void cover(int w, int h) {
        if (coverPaint != null && coverOf == art && coverW == w && coverH == h) return;
        coverOf = art;
        coverW = w;
        coverH = h;
        final int gen = ++coverGen;
        final Bitmap art = this.art;
        final int fw = w, fh = h;
        final float fd = d;
        // Aperçu immédiat sans flou logiciel sur le thread UI, remplacé dès que render() termine en tâche de fond
        coverPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (art != null && !art.isRecycled()) {
            float k = Math.max(fw / (float) Math.max(1, art.getWidth()), fh / (float) Math.max(1, art.getHeight()));
            android.graphics.Matrix m = new android.graphics.Matrix();
            m.setScale(k, k);
            m.postTranslate((fw - art.getWidth() * k) / 2f, (fh - art.getHeight() * k) / 2f);
            BitmapShader fast = new BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            fast.setLocalMatrix(m);
            coverPaint.setShader(fast);
        }
        COVER_IO.execute(new Runnable() {
            @Override public void run() {
                if (gen != coverGen || art == null || art.isRecycled()) return;
                final Bitmap rendered;
                try {
                    rendered = render(art, fw, fh, fd);
                } catch (Throwable ignored) {
                    return;
                }
                if (rendered == null) return;
                post(new Runnable() {
                    @Override public void run() {
                        if (gen != coverGen || coverOf != art || coverW != fw || coverH != fh) {
                            rendered.recycle();
                            return;
                        }
                        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                        p.setShader(new BitmapShader(rendered, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
                        coverPaint = p;
                        invalidate();
                    }
                });
            }
        });
    }

    /**
     * Voile posé sur une image, de plus en plus foncé vers le bas : du texte blanc s'y lit même sur une image blanche
     * (contraste de 3 au moins, sans compter l'ombre des textes). Les textes sont posés à partir du bas : la place de
     * chaque couleur aussi, en dp au-dessus du bas du volet.
     */
    private static final int[] VEIL = {0x4D120F16, 0x6B120F16, 0x99120F16, 0xC7120F16}, VEIL_AT = {587, 376, 223, 0};

    /**
     * Image sur toute la largeur, en haut, jamais rognée sur les côtés (bandes noires retirées) ; sous elle, la même en
     * flou, puis le voile.
     */
    private static Bitmap render(Bitmap art, int w, int h, float d) {
        Bitmap src = Pixels.cropBars(art, w, 1);
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        // Flou bon marché : l'image réduite à quelques points, puis étirée en deux fois
        Bitmap soft = blur(src);
        float k = Math.max(w / (float) soft.getWidth(), h / (float) soft.getHeight());
        float sw = soft.getWidth() * k, sh = soft.getHeight() * k;
        c.drawBitmap(soft, null, new RectF((w - sw) / 2, (h - sh) / 2, (w + sw) / 2, (h + sh) / 2), p);
        float ih = src.getHeight() * w / (float) src.getWidth();
        if (ih >= h) c.drawBitmap(src, null, new RectF(0, (h - ih) / 2, w, (h + ih) / 2), p);
        else {
            int s = c.saveLayer(0, 0, w, ih, null);
            c.drawBitmap(src, null, new RectF(0, 0, w, ih), p);
            Paint edge = new Paint();
            float fade = ih * 0.35f;
            edge.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
            edge.setShader(new LinearGradient(0, ih - fade, 0, ih, 0xFF000000, 0, Shader.TileMode.CLAMP));
            c.drawRect(0, ih - fade, w, ih, edge);
            c.restoreToCount(s);
        }
        Paint veil = new Paint(Paint.DITHER_FLAG);
        float[] at = new float[VEIL.length];
        for (int i = 0; i < at.length; i++) at[i] = 1 - VEIL_AT[i] / (float) VEIL_AT[0];
        veil.setShader(new LinearGradient(0, h - VEIL_AT[0] * d, 0, h, VEIL, at, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, veil);
        return out;
    }

    private static Bitmap blur(Bitmap b) {
        Bitmap s = b;
        while (s.getWidth() > 24 && s.getHeight() > 24) {
            Bitmap next = Bitmap.createScaledBitmap(s, Math.max(1, s.getWidth() / 2), Math.max(1, s.getHeight() / 2), true);
            if (s != b) s.recycle();
            s = next;
        }
        Bitmap out = Bitmap.createScaledBitmap(s, s.getWidth() * 6, s.getHeight() * 6, true);
        if (s != b) s.recycle();
        return out;
    }

    // ── Boutons de la radio ──────────────────────────────────────────────────

    private static final int KEY_TAG = 0x7f7a0013, BACK_TAG = 0x7f7a0014;
    private static final int STAR_BACK = 0x73120F16;

    /** Icône posée sur la couleur d'un logo : blanche, ou foncée sur les couleurs vives et claires (jaune, orange, cyan). */
    static int glyphOn(int color) { return LogoBack.ratio(WHITE, color) >= 3 ? WHITE : INK; }

    /**
     * Fonds et couleurs des boutons d'origine : disques précédent, suivant et étoile, pilule de lecture à la couleur du
     * logo (voilée sur une image). Appelé avant chaque image : refait seulement si les couleurs changent ou si la radio a
     * remis son fond (son chargeur de thèmes le fait au démarrage).
     */
    void buttons(Activity a, View page) {
        if (kind < 0) return;
        int disc = Skin.button, discDown = Skin.pressed, ink = Skin.text, pill = Skin.lit, glyph = Skin.onLit;
        if (kind == COVER) {
            disc = 0x1AFFFFFF;
            discDown = 0x40FFFFFF;
            ink = glyph = WHITE;
            pill = 0x3DFFFFFF;
        } else if (vivid != null) {
            pill = vivid;
            glyph = glyphOn(pill);
        }
        int pillDown = kind == COVER ? 0x59FFFFFF : Skin.down(pill);
        for (String n : new String[]{"btn_dab_previous", "btn_previous"}) skip(a, page, n, "rd_ic_prev", disc, discDown, ink, kind != COVER);
        for (String n : new String[]{"btn_dab_next", "btn_next"}) skip(a, page, n, "rd_ic_next", disc, discDown, ink, kind != COVER);
        for (String n : new String[]{"ib_dab_play_pause", "btn_play_pause"}) {
            View v = RadioDash.byName(page, a, n);
            int key = 31 * pill + glyph;
            if (!(v instanceof ImageView) || dressed(v, key)) continue;
            dress(v, key, Skin.button(a, pill, pillDown, 59));
            ((ImageView) v).setImageTintList(ColorStateList.valueOf(glyph));
        }
        // En haut d'une image, là où le voile est le plus léger : disque foncé, l'étoile blanche se lit même sur du blanc
        if (kind == COVER) disc = STAR_BACK;
        for (String n : new String[]{"ib_dab_favorite", "ib_favorite"}) {
            View v = RadioDash.byName(page, a, n);
            int key = 31 * disc + ink;
            if (!(v instanceof ImageView) || dressed(v, key)) continue;
            // Disque de 84 dp au milieu de la zone de 124 dp qui réagit
            LayerDrawable back = new LayerDrawable(new Drawable[]{Skin.button(a, disc, discDown, 42, kind != COVER)});
            back.setLayerSize(0, Math.round(84 * d), Math.round(84 * d));
            back.setLayerGravity(0, Gravity.CENTER);
            int pad = v.getPaddingLeft();
            dress(v, key, back);
            v.setPadding(pad, pad, pad, pad);
            ((ImageView) v).setImageTintList(ColorStateList.valueOf(ink));
        }
    }

    private void skip(Activity a, View page, String button, String icon, int disc, int down, int ink, boolean edge) {
        View v = RadioDash.byName(page, a, button);
        int key = 31 * (31 * disc + ink) + (edge ? 1 : 0);
        if (v == null || dressed(v, key)) return;
        Drawable ic = Skin.icon(a, icon, ink);
        if (ic == null) return;
        LayerDrawable back = new LayerDrawable(new Drawable[]{Skin.button(a, disc, down, 59, edge), ic});
        back.setLayerSize(1, Math.round(52 * d), Math.round(52 * d));
        back.setLayerGravity(1, Gravity.CENTER);
        dress(v, key, back);
    }

    private static boolean dressed(View v, int key) {
        return Integer.valueOf(key).equals(v.getTag(KEY_TAG)) && v.getBackground() == v.getTag(BACK_TAG);
    }

    private static void dress(View v, int key, Drawable back) {
        v.setBackground(back);
        v.setTag(BACK_TAG, back);
        v.setTag(KEY_TAG, key);
    }
}
