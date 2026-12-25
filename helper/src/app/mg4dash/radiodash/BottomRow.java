package app.mg4dash.radiodash;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * Rangée du bas, aux mêmes places que celle de l'accueil Épuré de MG4Dash (choix du propriétaire, 22/12/2026) :
 *  - les bandes DAB+ / FM / AM (celles que la voiture a, l'AM avec l'option de MG4Dash) ;
 *  - la carte du centre : l'heure et la réception en DAB+, la molette de fréquence en FM et AM ; dans « Toutes », l'heure
 *    et le bouton Scan, puis l'avancement de la recherche à la place de l'heure ;
 *  - Favoris, Toutes et Réglages.
 * Les vues sont posées sur le contenu de l'écran, dans le repère de {@link Panes}. Tout se met à jour avant chaque image :
 * une vue n'est touchée que si sa valeur change, sinon l'écran se redessinerait sans fin.
 */
final class BottomRow {
    /** Ce que font les boutons (RadioDash). */
    interface Actions {
        void band(int band);
        void favorites(boolean only);
        void settings();
        void scan();
        void tune(int khz, boolean am);
        void dabInfo();
    }

    /** Ce qu'il faut montrer. */
    static final class State {
        int band;
        boolean favOnly, dab, fm, am, settings, shown;
        String clock = "";
        /** Barres de réception DAB+ allumées (-1 : inconnues), leur couleur (0 : celle du thème), nom du multiplex. */
        int bars = -1, barsOn;
        String multiplex = "";
        /** Recherche en cours : bouton « Arrêter » ([stop]), ou bouton grisé quand elle ne s'arrête pas ; textes, avancement. */
        boolean scanning, stop;
        String scanLeft = "", scanRight = "";
        float progress = -1;
        long from, to;
        int khz = -1;
        List<Integer> favorites;
    }

    static final String TAG_BANDS = "rd_bands", TAG_CENTRE = "rd_centre", TAG_MODES = "rd_modes";

    private final Activity a;
    private final float d;
    private final Row bands, modes;
    private final FrameLayout centre;
    private final TextView dab, fm, am;
    private final Mode favorites, all, settings;
    private final TextView clock, multiplex;
    private final LinearLayout reception, dial, scan;
    private final ImageView barsView, scanIcon;
    private final TextView scanText;
    private final SignalBars bars = new SignalBars();
    private final ScanStatus status;
    private final Tuner tuner;
    private boolean tunerAm;

    /** Rangée de l'écran ; créée au premier appel. */
    static BottomRow of(Activity a, FrameLayout content, Actions actions) {
        for (int i = content.getChildCount() - 1; i >= 0; i--) {
            Object known = content.getChildAt(i).getTag(ROW_TAG);
            if (known instanceof BottomRow) return (BottomRow) known;
        }
        return new BottomRow(a, content, actions);
    }
    private static final int ROW_TAG = 0x7f7a0015, ON_TAG = 0x7f7a0016;

    private BottomRow(Activity a, FrameLayout content, final Actions act) {
        this.a = a;
        d = a.getResources().getDisplayMetrics().density;
        bands = new Row(a, dp(Panes.GAP));
        dab = band("DAB+", 4, act);
        fm = band("FM", 1, act);
        am = band("AM", 0, act);

        centre = new FrameLayout(a);
        centre.setBackground(Skin.pane(a));
        centre.setClickable(true);   // un appui à côté des boutons ne traverse pas
        clock = label(72, Fit.LIGHT, Skin.text);
        clock.setLetterSpacing(-1 / 72f);
        clock.setFontFeatureSettings("tnum");
        place(clock, -2, -1, Gravity.LEFT, 24, 0);
        clock.setGravity(Gravity.CENTER_VERTICAL);

        // Réception DAB+ : les barres, puis le nom du multiplex ; à droite de l'heure, ou au milieu sans elle
        reception = new LinearLayout(a);
        reception.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        reception.setClickable(true);
        reception.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { act.dabInfo(); }
        });
        barsView = new ImageView(a);
        barsView.setBackground(bars);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(42), dp(36));
        blp.rightMargin = dp(16);
        reception.addView(barsView, blp);
        multiplex = label(28, Fit.MEDIUM, Skin.second);
        multiplex.setEllipsize(TextUtils.TruncateAt.END);
        reception.addView(multiplex, new LinearLayout.LayoutParams(-2, -2));
        place(reception, -1, -1, Gravity.RIGHT, 0, 28);

        // Molette de fréquence entre − et +
        dial = new LinearLayout(a);
        dial.setGravity(Gravity.CENTER_VERTICAL);
        tuner = new Tuner(a);
        tuner.setOnTune(new Tuner.OnTune() {
            @Override public void tune(int khz) { act.tune(khz, tunerAm); }
        });
        dial.addView(nudge("rd_ic_minus", -1), new LinearLayout.LayoutParams(dp(104), dp(74)));
        dial.addView(tuner, new LinearLayout.LayoutParams(0, dp(96), 1f));
        dial.addView(nudge("rd_ic_plus", 1), new LinearLayout.LayoutParams(dp(104), dp(74)));
        place(dial, -1, -1, Gravity.LEFT, 12, 12);

        // Scan : à côté de l'heure ; pendant une recherche, son avancement prend la place de l'heure
        status = new ScanStatus(a);
        centre.addView(status, new FrameLayout.LayoutParams(-1, -1));
        scan = new LinearLayout(a);
        scan.setGravity(Gravity.CENTER);
        scan.setPadding(dp(28), 0, dp(28), 0);
        scan.setBackground(Skin.button(a, Skin.button, Skin.pressed, 28));
        scanIcon = new ImageView(a);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(38), dp(38));
        ilp.rightMargin = dp(14);
        scan.addView(scanIcon, ilp);
        scanText = label(28, Fit.MEDIUM, Skin.text);
        scan.addView(scanText, new LinearLayout.LayoutParams(-2, -2));
        scan.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { act.scan(); }
        });
        place(scan, -2, dp(74), Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 12);

        modes = new Row(a, dp(Panes.GAP));
        favorites = new Mode("radio_btn_collection", new View.OnClickListener() {
            @Override public void onClick(View v) { act.favorites(true); }
        });
        all = new Mode("rd_ic_all", new View.OnClickListener() {
            @Override public void onClick(View v) { act.favorites(false); }
        });
        settings = new Mode("rd_ic_settings", new View.OnClickListener() {
            @Override public void onClick(View v) { act.settings(); }
        });

        bands.setTag(TAG_BANDS);
        centre.setTag(TAG_CENTRE);
        modes.setTag(TAG_MODES);
        centre.setTag(ROW_TAG, this);
        for (View v : new View[]{bands, centre, modes}) {
            v.setTag(Palette.SKIP_RECOLOR_TAG, Boolean.TRUE);
            content.addView(v, new FrameLayout.LayoutParams(1, 1));
        }
    }

    // ── Construction ─────────────────────────────────────────────────────────

    private TextView band(String name, final int band, final Actions act) {
        TextView t = label(34, Fit.MEDIUM, Skin.text);
        t.setText(name);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { act.band(band); }
        });
        bands.addView(t);
        return t;
    }

    private TextView label(int size, android.graphics.Typeface face, int color) {
        TextView t = new TextView(a);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, size * d);
        t.setTypeface(face);
        t.setTextColor(color);
        t.setSingleLine(true);
        t.setIncludeFontPadding(false);
        return t;
    }

    private void place(View v, int w, int h, int gravity, int left, int right) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h, gravity);
        lp.leftMargin = dp(left);
        lp.rightMargin = dp(right);
        centre.addView(v, lp);
    }

    /** Bouton − ou + de la molette : un pas par appui, et de plus en plus loin tant que le doigt reste posé. */
    private View nudge(String icon, final int dir) {
        final ImageView v = new ImageView(a);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setPadding(dp(32), dp(17), dp(32), dp(17));
        v.setImageDrawable(Skin.icon(a, icon, Skin.text));
        v.setBackground(Skin.button(a, Skin.button, Skin.pressed, 28));
        final Runnable repeat = new Runnable() {
            @Override public void run() {
                tuner.step(dir);
                tuner.hold();
                v.postDelayed(this, 90);
            }
        };
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View view, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        v.setPressed(true);
                        tuner.step(dir);
                        tuner.hold();
                        v.postDelayed(repeat, 450);
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        v.setPressed(false);
                        v.removeCallbacks(repeat);
                        tuner.release();
                        break;
                    default:
                        break;
                }
                return true;
            }
        });
        return v;
    }

    /** Favoris, Toutes, Réglages : l'icône au-dessus du mot. */
    private final class Mode {
        final LinearLayout box = new LinearLayout(a);
        final TextView text = label(28, Fit.MEDIUM, Skin.text);
        private final ImageView image = new ImageView(a);
        private final String icon;

        Mode(String icon, View.OnClickListener click) {
            this.icon = icon;
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER);
            box.addView(image, new LinearLayout.LayoutParams(dp(38), dp(38)));
            text.setGravity(Gravity.CENTER);
            text.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(3);
            box.addView(text, lp);
            box.setOnClickListener(click);
            modes.addView(box);
        }

        void paint(boolean on) {
            if (!select(box, on)) return;
            image.setImageDrawable(Skin.icon(a, icon, on ? Skin.onLit : Skin.icon));
            text.setTextColor(on ? Skin.onLit : Skin.text);
        }

        /** Mot à la plus grande taille qui tient dans la largeur du bouton, de 28 à 20 dp. */
        void name(String s) {
            float room = box.getWidth() - 16 * d;
            if (room <= 0) room = 160 * d;
            String key = s + "|" + Math.round(room);
            if (key.equals(text.getTag())) return;
            text.setTag(key);
            android.text.TextPaint p = new android.text.TextPaint(text.getPaint());
            text.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Fit.size(p, s, 28 * d, 20 * d, room));
            text.setText(s);
        }
    }

    /** Fond d'un bouton de la rangée, allumé ou non ; vrai si l'état change. */
    private boolean select(View v, boolean on) {
        if (Boolean.valueOf(on).equals(v.getTag(ON_TAG))) return false;
        v.setTag(ON_TAG, on);
        v.setBackground(on ? Skin.button(a, Skin.lit, Skin.down(Skin.lit), 36) : Skin.button(a, Skin.panel, Skin.pressed, 36, true));
        return true;
    }

    private static void visible(View v, boolean on) {
        int want = on ? View.VISIBLE : View.GONE;
        if (v.getVisibility() != want) v.setVisibility(want);
    }

    private static void text(TextView v, String s) {
        if (!s.contentEquals(v.getText())) v.setText(s);
    }

    private int dp(float v) { return Math.round(v * d); }

    // ── Mise à jour ──────────────────────────────────────────────────────────

    /** Place des trois blocs ; vrai si la mise en page change. */
    boolean place(Panes p) {
        boolean moved = put(bands, p.bands);
        moved |= put(centre, p.centre);
        moved |= put(modes, p.modes);
        return moved;
    }

    private static boolean put(View v, int[] r) {
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) v.getLayoutParams();
        if (lp.leftMargin == r[0] && lp.topMargin == r[1] && lp.width == Panes.width(r) && lp.height == Panes.height(r)) return false;
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.leftMargin = r[0];
        lp.topMargin = r[1];
        lp.width = Panes.width(r);
        lp.height = Panes.height(r);
        v.setLayoutParams(lp);
        return true;
    }

    void show(State s, String favorite, String every, String options, String scanWord, String stopWord) {
        visible(bands, s.shown);
        visible(centre, s.shown);
        visible(modes, s.shown);
        if (!s.shown) return;
        visible(dab, s.dab);
        visible(fm, s.fm);
        visible(am, s.am);
        band(dab, s.band == 4);
        band(fm, s.band == 1);
        band(am, s.band == 0);

        favorites.paint(s.favOnly);
        all.paint(!s.favOnly);
        settings.paint(false);
        favorites.name(favorite);
        all.name(every);
        settings.name(options);
        visible(settings.box, s.settings);

        boolean isDab = s.band == 4, wheel = !isDab && s.favOnly, message = !s.scanLeft.isEmpty();
        visible(dial, wheel);
        if (wheel) {
            tunerAm = s.band == 0;
            tuner.setAm(tunerAm);
            tuner.setValue(s.khz);
            if (s.favorites != null) tuner.setFavorites(s.favorites);
        }
        visible(scan, !s.favOnly);
        if (!s.favOnly) {
            String word = s.stop ? stopWord : scanWord;
            if (!word.contentEquals(scanText.getText())) {
                scanText.setText(word);
                scanIcon.setImageDrawable(Skin.icon(a, s.stop ? "rd_ic_stop" : "rd_ic_search", Skin.icon));
            }
            // Sans l'heure à côté, le bouton est au milieu de la carte
            boolean alone = s.clock.isEmpty() && !message;
            FrameLayout.LayoutParams at = (FrameLayout.LayoutParams) scan.getLayoutParams();
            int side = Gravity.CENTER_VERTICAL | (alone ? Gravity.CENTER_HORIZONTAL : Gravity.RIGHT);
            if (at.gravity != side) {
                at.gravity = side;
                at.rightMargin = alone ? 0 : dp(12);
                scan.setLayoutParams(at);
            }
            float alpha = s.scanning && !s.stop ? 0.45f : 1;
            if (scan.getAlpha() != alpha) scan.setAlpha(alpha);
            if (scan.isEnabled() != (alpha == 1)) scan.setEnabled(alpha == 1);
        }
        visible(status, !s.favOnly && message);
        if (!s.favOnly && message) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) status.getLayoutParams();
            int right = scan.getWidth() + dp(12 + 24);
            if (lp.leftMargin != dp(24) || lp.rightMargin != right) {
                lp.leftMargin = dp(24);
                lp.rightMargin = right;
                status.setLayoutParams(lp);
            }
            status.show(s.scanLeft, s.scanRight, s.progress, s.from, s.to);
        }
        visible(clock, !wheel && !(message && !s.favOnly) && !s.clock.isEmpty());
        text(clock, s.clock);

        // Réception : seulement dans les favoris DAB+, sinon le lecteur la montre à côté du nom
        boolean air = isDab && s.favOnly && (s.bars >= 0 || !s.multiplex.isEmpty());
        visible(reception, air);
        if (!air) return;
        visible(barsView, s.bars >= 0);
        if (s.bars >= 0) {
            int on = s.barsOn != 0 ? s.barsOn : Skin.accent;
            bars.set(s.bars, on, (on & 0x00FFFFFF) | 0x47000000);
        }
        // Le multiplex rapetisse un peu, puis se coupe, plutôt que de passer sous l'heure
        int start = s.clock.isEmpty() ? dp(24) : dp(24) + clock.getWidth() + dp(20);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) reception.getLayoutParams();
        if (lp.leftMargin != start) { lp.leftMargin = start; reception.setLayoutParams(lp); }
        int side = Gravity.CENTER_VERTICAL | (s.clock.isEmpty() ? Gravity.CENTER_HORIZONTAL : Gravity.RIGHT);
        if (reception.getGravity() != side) reception.setGravity(side);
        float room = centre.getWidth() - start - dp(28) - (s.bars >= 0 ? dp(58) : 0);
        String key = s.multiplex + "|" + Math.round(room);
        if (room > 0 && !key.equals(multiplex.getTag())) {
            multiplex.setTag(key);
            android.text.TextPaint p = new android.text.TextPaint(multiplex.getPaint());
            multiplex.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Fit.size(p, s.multiplex, 28 * d, 21 * d, room));
            multiplex.setText(s.multiplex);
        }
    }

    /** Un texte ou un bouton vient de changer de taille ou de place : l'image attend la mise en page. */
    boolean unsettled() {
        return centre.getVisibility() == View.VISIBLE
                && (centre.isLayoutRequested() || bands.isLayoutRequested() || modes.isLayoutRequested());
    }

    private void band(TextView t, boolean on) {
        if (select(t, on)) t.setTextColor(on ? Skin.onLit : Skin.text);
    }

    /** Boutons de même largeur séparés du même écart ; un bouton caché laisse sa place aux autres. */
    private static final class Row extends ViewGroup {
        private final int gap;

        Row(Context c, int gap) {
            super(c);
            this.gap = gap;
        }

        private int count() {
            int n = 0;
            for (int i = 0; i < getChildCount(); i++) if (getChildAt(i).getVisibility() != GONE) n++;
            return n;
        }

        @Override protected void onMeasure(int ws, int hs) {
            int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs), n = count(), k = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                if (v.getVisibility() == GONE) continue;
                v.measure(MeasureSpec.makeMeasureSpec(Math.max(0, Panes.cellWidth(w, gap, n, k++)), MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
            }
            setMeasuredDimension(w, h);
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int n = count(), k = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                if (v.getVisibility() == GONE) continue;
                int x = Panes.cell(r - l, gap, n, k++);
                v.layout(x, 0, x + v.getMeasuredWidth(), b - t);
            }
        }
    }
}
