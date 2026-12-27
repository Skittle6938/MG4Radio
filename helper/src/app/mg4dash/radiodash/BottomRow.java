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
 * Barre de commandes de la radio, aux places de {@link Panes} :
 *  - Mode Simple (bêta 4+) : rangée du bas en trois blocs égaux (bandes, heure/réception/molette/scan, modes/réglages).
 *  - Mode Complet (pré-bêta 4) : bandes + roue dentée au-dessus du lecteur, modes + horloge/réception/scan au-dessus
 *    des stations, et molette pleine largeur sous les stations en FM/AM Favoris.
 * Tout se met à jour avant chaque image : une vue n'est touchée que si sa valeur change, sinon l'écran se redessinerait sans fin.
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

    static final String TAG_BANDS = "rd_bands", TAG_CENTRE = "rd_centre", TAG_MODES = "rd_modes",
            TAG_GEAR = "rd_gear", TAG_DIAL = "rd_dial";

    private final Activity a;
    private final float d;
    private final boolean simple = Palette.simpleLayout();
    private final float btnRadius = simple ? 36f : 24f;
    private final Row bands, modes;
    private final FrameLayout centre, gearBtn, dialPane;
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

    private static java.lang.ref.WeakReference<BottomRow> lastRow = new java.lang.ref.WeakReference<>(null);

    /** Vrai si la molette de fréquence de cette activité est en cours de glissement ou d'inertie. */
    static boolean tunerBusy(Activity a) {
        BottomRow r = lastRow.get();
        return r != null && r.a == a && r.tuner.isAttachedToWindow() && r.tuner.isShown() && r.tuner.isBusy();
    }

    /** Annule un glissement ou une attente d'accord en cours sur la molette (changement de bande/mode). */
    static void cancelTuner(Activity a) {
        BottomRow r = lastRow.get();
        if (r != null && r.a == a) r.tuner.cancel();
    }

    /** Rangée de l'écran ; créée au premier appel. */
    static BottomRow of(Activity a, FrameLayout content, Actions actions) {
        for (int i = content.getChildCount() - 1; i >= 0; i--) {
            Object known = content.getChildAt(i).getTag(ROW_TAG);
            if (known instanceof BottomRow) {
                lastRow = new java.lang.ref.WeakReference<>((BottomRow) known);
                return (BottomRow) known;
            }
        }
        BottomRow created = new BottomRow(a, content, actions);
        lastRow = new java.lang.ref.WeakReference<>(created);
        return created;
    }
    private static final int ROW_TAG = 0x7f7a0015, ON_TAG = 0x7f7a0016;

    private BottomRow(Activity a, FrameLayout content, final Actions act) {
        this.a = a;
        d = a.getResources().getDisplayMetrics().density;
        bands = new Row(a, dp(Panes.GAP));
        dab = band("DAB+", 4, act);
        fm = band("FM", 1, act);
        am = band("AM", 0, act);

        // Bouton Réglages séparé (en mode Complet, à côté des bandes au-dessus du lecteur)
        gearBtn = new FrameLayout(a);
        gearBtn.setBackground(Skin.button(a, Skin.panel, Skin.pressed, 24, true));
        ImageView gearIcon = new ImageView(a);
        gearIcon.setImageDrawable(Skin.icon(a, "rd_ic_settings", Skin.icon));
        gearBtn.addView(gearIcon, new FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER));
        gearBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { tuner.cancel(); act.settings(); }
        });
        gearBtn.setVisibility(View.GONE);

        centre = new FrameLayout(a);
        centre.setBackground(simple ? Skin.pane(a) : Skin.fill(a, Skin.panel, 24, true));
        centre.setClickable(true);   // un appui à côté des boutons ne traverse pas
        clock = label(simple ? 72 : 40, Fit.LIGHT, Skin.text);
        clock.setLetterSpacing(-1 / (simple ? 72f : 40f));
        clock.setFontFeatureSettings("tnum");
        place(clock, -2, -1, Gravity.LEFT, simple ? 24 : 20, 0);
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
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(simple ? 42 : 36), dp(simple ? 36 : 30));
        blp.rightMargin = dp(simple ? 16 : 12);
        reception.addView(barsView, blp);
        multiplex = label(simple ? 28 : 24, Fit.MEDIUM, Skin.second);
        multiplex.setEllipsize(TextUtils.TruncateAt.END);
        reception.addView(multiplex, new LinearLayout.LayoutParams(-2, -2));
        place(reception, -1, -1, Gravity.RIGHT, 0, simple ? 28 : 20);

        // Molette de fréquence entre − et + (dans centre en mode Simple, dans dialPane en mode Complet)
        dialPane = new FrameLayout(a);
        dialPane.setBackground(Skin.pane(a));
        dialPane.setClickable(true);
        dialPane.setVisibility(View.GONE);
        dial = new LinearLayout(a);
        dial.setGravity(Gravity.CENTER_VERTICAL);
        tuner = new Tuner(a);
        tuner.setOnTune(new Tuner.OnTune() {
            @Override public void tune(int khz) { act.tune(khz, tunerAm); }
        });
        int nudgeW = dp(simple ? 104 : 92), nudgeH = dp(simple ? 74 : 64);
        dial.addView(nudge("rd_ic_minus", -1), new LinearLayout.LayoutParams(nudgeW, nudgeH));
        dial.addView(tuner, new LinearLayout.LayoutParams(0, -1, 1f));
        dial.addView(nudge("rd_ic_plus", 1), new LinearLayout.LayoutParams(nudgeW, nudgeH));
        if (simple) {
            place(dial, -1, -1, Gravity.LEFT, 12, 12);
        } else {
            FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER_VERTICAL);
            dlp.leftMargin = dp(12);
            dlp.rightMargin = dp(12);
            dialPane.addView(dial, dlp);
        }

        // Scan : à côté de l'heure ; pendant une recherche, son avancement prend la place de l'heure
        status = new ScanStatus(a);
        centre.addView(status, new FrameLayout.LayoutParams(-1, -1));
        scan = new LinearLayout(a);
        scan.setGravity(Gravity.CENTER);
        scan.setPadding(dp(simple ? 28 : 22), 0, dp(simple ? 28 : 22), 0);
        scan.setBackground(Skin.button(a, Skin.button, Skin.pressed, simple ? 28 : 20, true));
        scanIcon = new ImageView(a);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(simple ? 38 : 30), dp(simple ? 38 : 30));
        ilp.rightMargin = dp(simple ? 14 : 10);
        scan.addView(scanIcon, ilp);
        scanText = label(simple ? 28 : 24, Fit.MEDIUM, Skin.text);
        scan.addView(scanText, new LinearLayout.LayoutParams(-2, -2));
        scan.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { act.scan(); }
        });
        place(scan, -2, dp(simple ? 74 : 56), Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, simple ? 12 : 8);

        modes = new Row(a, dp(Panes.GAP));
        favorites = new Mode("radio_btn_collection", new View.OnClickListener() {
            @Override public void onClick(View v) { tuner.cancel(); act.favorites(true); }
        });
        all = new Mode("rd_ic_all", new View.OnClickListener() {
            @Override public void onClick(View v) { tuner.cancel(); act.favorites(false); }
        });
        settings = new Mode("rd_ic_settings", new View.OnClickListener() {
            @Override public void onClick(View v) { tuner.cancel(); act.settings(); }
        });

        bands.setTag(TAG_BANDS);
        centre.setTag(TAG_CENTRE);
        modes.setTag(TAG_MODES);
        gearBtn.setTag(TAG_GEAR);
        dialPane.setTag(TAG_DIAL);
        centre.setTag(ROW_TAG, this);
        for (View v : new View[]{bands, centre, modes, gearBtn, dialPane}) {
            v.setTag(Palette.SKIP_RECOLOR_TAG, Boolean.TRUE);
            content.addView(v, new FrameLayout.LayoutParams(1, 1));
        }
    }

    // ── Construction ─────────────────────────────────────────────────────────

    private TextView band(String name, final int band, final Actions act) {
        TextView t = label(simple ? 34 : 28, Fit.MEDIUM, Skin.text);
        t.setText(name);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { tuner.cancel(); act.band(band); }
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
        v.setPadding(dp(simple ? 32 : 26), dp(simple ? 17 : 14), dp(simple ? 32 : 26), dp(simple ? 17 : 14));
        v.setImageDrawable(Skin.icon(a, icon, Skin.text));
        v.setBackground(Skin.button(a, Skin.button, Skin.pressed, simple ? 28 : 24, true));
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

    /** Favoris, Toutes, Réglages : icône au-dessus du mot en mode Simple, côte à côte en mode Complet. */
    private final class Mode {
        final LinearLayout box = new LinearLayout(a);
        final TextView text = label(simple ? 28 : 24, Fit.MEDIUM, Skin.text);
        private final ImageView image = new ImageView(a);
        private final String icon;

        Mode(String icon, View.OnClickListener click) {
            this.icon = icon;
            box.setOrientation(simple ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
            box.setGravity(Gravity.CENTER);
            if (!simple) box.setPadding(dp(8), 0, dp(8), 0);
            int iconDp = simple ? 38 : 30;
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(iconDp), dp(iconDp));
            if (!simple) ilp.rightMargin = dp(10);
            box.addView(image, ilp);
            text.setGravity(Gravity.CENTER);
            text.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(simple ? -1 : -2, -2);
            if (simple) lp.topMargin = dp(3);
            box.addView(text, lp);
            box.setOnClickListener(click);
            modes.addView(box);
        }

        void paint(boolean on) {
            if (!select(box, on)) return;
            image.setImageDrawable(Skin.icon(a, icon, on ? Skin.litInk : Skin.icon));
            text.setTextColor(on ? Skin.litInk : Skin.text);
        }

        /** Mot à la plus grande taille qui tient dans la largeur du bouton, jusqu'à 20 dp. */
        void name(String s) {
            float maxSp = simple ? 28 : 24;
            float room = box.getWidth() - dp(simple ? 16 : 56);
            if (room <= 0) room = (simple ? 160 : 120) * d;
            String key = s + "|" + Math.round(room);
            if (key.equals(text.getTag())) return;
            text.setTag(key);
            android.text.TextPaint p = new android.text.TextPaint(text.getPaint());
            text.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Fit.size(p, s, maxSp * d, 20 * d, room));
            text.setText(s);
        }
    }

    /** Fond d'un bouton de la rangée, allumé ou non ; vrai si l'état change. */
    private boolean select(View v, boolean on) {
        if (Boolean.valueOf(on).equals(v.getTag(ON_TAG))) return false;
        v.setTag(ON_TAG, on);
        v.setBackground(on ? Skin.activeButton(a, btnRadius, 1.5f)
                : Skin.button(a, Skin.panel, Skin.pressed, btnRadius, true));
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

    /** Place des blocs ; vrai si la mise en page change. */
    boolean place(Panes p) {
        boolean moved = put(bands, p.bands);
        moved |= put(centre, p.centre);
        moved |= put(modes, p.modes);
        if (p.gear != null) moved |= put(gearBtn, p.gear);
        if (p.dial != null) moved |= put(dialPane, p.dial);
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
        visible(modes, s.shown);
        visible(gearBtn, s.shown && !simple && s.settings);
        if (!s.shown) {
            visible(centre, false);
            visible(dialPane, false);
            return;
        }
        boolean isDab = s.band == 4, wheel = !isDab && s.favOnly, message = !s.scanLeft.isEmpty();
        boolean air = isDab && s.favOnly && (s.bars >= 0 || !s.multiplex.isEmpty());
        boolean showCentre = simple || !s.favOnly || air || !s.clock.isEmpty();
        visible(centre, showCentre);
        visible(dialPane, !simple && wheel);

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
        visible(settings.box, simple && s.settings);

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
                at.rightMargin = alone ? 0 : dp(simple ? 12 : 8);
                scan.setLayoutParams(at);
            }
            float alpha = s.scanning && !s.stop ? 0.45f : 1;
            if (scan.getAlpha() != alpha) scan.setAlpha(alpha);
            if (scan.isEnabled() != (alpha == 1)) scan.setEnabled(alpha == 1);
        }
        visible(status, !s.favOnly && message);
        if (!s.favOnly && message) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) status.getLayoutParams();
            int right = scan.getWidth() + dp(simple ? 36 : 28);
            if (lp.leftMargin != dp(simple ? 24 : 20) || lp.rightMargin != right) {
                lp.leftMargin = dp(simple ? 24 : 20);
                lp.rightMargin = right;
                status.setLayoutParams(lp);
            }
            status.show(s.scanLeft, s.scanRight, s.progress, s.from, s.to);
        }
        boolean showClock = (simple ? !wheel : true) && !(message && !s.favOnly) && !s.clock.isEmpty();
        visible(clock, showClock);
        text(clock, s.clock);

        // Réception : seulement dans les favoris DAB+, sinon le lecteur la montre à côté du nom
        visible(reception, air);
        if (!air) return;
        visible(barsView, s.bars >= 0);
        if (s.bars >= 0) {
            int on = s.barsOn != 0 ? s.barsOn : Skin.accent;
            bars.set(s.bars, on, (on & 0x00FFFFFF) | 0x47000000);
        }
        // Le multiplex rapetisse un peu, puis se coupe, plutôt que de passer sous l'heure
        int start = s.clock.isEmpty() ? dp(simple ? 24 : 20) : dp(simple ? 24 : 20) + clock.getWidth() + dp(simple ? 20 : 16);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) reception.getLayoutParams();
        if (lp.leftMargin != start) { lp.leftMargin = start; reception.setLayoutParams(lp); }
        int side = Gravity.CENTER_VERTICAL | (s.clock.isEmpty() ? Gravity.CENTER_HORIZONTAL : Gravity.RIGHT);
        if (reception.getGravity() != side) reception.setGravity(side);
        float room = centre.getWidth() - start - dp(simple ? 28 : 20) - (s.bars >= 0 ? dp(simple ? 58 : 48) : 0);
        String key = s.multiplex + "|" + Math.round(room);
        if (room > 0 && !key.equals(multiplex.getTag())) {
            multiplex.setTag(key);
            android.text.TextPaint p = new android.text.TextPaint(multiplex.getPaint());
            float maxSp = simple ? 28 : 24;
            multiplex.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Fit.size(p, s.multiplex, maxSp * d, 20 * d, room));
            multiplex.setText(s.multiplex);
        }
    }

    /** Un texte ou un bouton vient de changer de taille ou de place : l'image attend la mise en page. */
    boolean unsettled() {
        return (centre.getVisibility() == View.VISIBLE && centre.isLayoutRequested())
                || (bands.getVisibility() == View.VISIBLE && bands.isLayoutRequested())
                || (modes.getVisibility() == View.VISIBLE && modes.isLayoutRequested())
                || (gearBtn.getVisibility() == View.VISIBLE && gearBtn.isLayoutRequested())
                || (dialPane.getVisibility() == View.VISIBLE && dialPane.isLayoutRequested());
    }

    private void band(TextView t, boolean on) {
        if (select(t, on)) t.setTextColor(on ? Skin.litInk : Skin.text);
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
