package app.mg4dash.radiodash;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Page de réglages de la radio, ouverte par la roue dentée du lecteur, au style des réglages de MG4Dash (demande du
 * propriétaire, 15/12/2026 : « la passer dans le style de MG4 Dash et Radio Dash », maquette validée le même soir).
 *
 * La fenêtre d'origine (RadioRDSSettingsDialog, 1046 × 575) reste celle de la radio : elle garde ses interrupteurs et
 * tout ce qu'ils font (annonces, suivi de service, RDS). Le smali de dash/ appelle onResume à la fin de son onResume :
 * la fenêtre prend alors toute la place de la radio (le dock reste visible ; un appui dessus ferme la page, comme un
 * appui hors de la fenêtre d'origine, et fait ce qu'il fait), sa page d'origine est cachée et cette page est posée
 * par-dessus. Chaque interrupteur de la page fait ce que fait un appui sur celui de la
 * radio (CustomSwitchView : setChecked, puis onSwitchViewClicked de la fenêtre), les boutons Distant / Local et
 * Fermer sont ceux de la radio (performClick). Les libellés des réglages de la radio sont les siens, déjà traduits.
 *
 * Onglets : DAB+ (si la voiture a le DAB+, comme l'onglet d'origine), FM, et Radio d'origine sur les anciens
 * firmwares (Focus.legacy). DAB+ : la bascule automatique en FM de Radio Dash (DabFallback, avant un bouton
 * « Bascule FM » dans l'en-tête des stations) avec le suivi de service, et les annonces DAB+. Radio d'origine :
 * sur les SWI68 et SWI133, l'interrupteur « Remplacer la radio d'origine » du pont radio (BridgeInstall), avec ce
 * qui se passe et le redémarrage de l'écran tant qu'il attend, seul réglage de la radio d'origine depuis la 1.6.5
 * bêta 20 (la reprise de la main, StockRadio, est retirée : choix du propriétaire du 20/12/2026) ; et le rappel que
 * Radio Dash est faite pour MG4Dash (choix du propriétaire, 15/12/2026 : « on ne va pas imposer Dash, mais
 * prévenir »). Sans pont possible (radio d'origine absente ou pas encore lue), pas d'onglet.
 *
 * En cas d'échec, la page d'origine reste affichée telle quelle.
 */
@SuppressWarnings("deprecation")
public final class RdsPage {
    private RdsPage() {}

    private static final String TAG = "RadioDash";
    static final String PAGE_TAG = "rd_rds_page";

    // Couleurs d'origine de Radio Dash, passées au thème de MG4Dash par Palette.map
    static final int BG = 0xFF0B0F17, BUTTON = 0xFF1C2231, KNOB_ON = 0xFF12161F;
    static final int TEXT = 0xFFFFFFFF, SUB = 0xFFA0AEC0, TITLE = 0xFF8A94A6, SELECT = 0xFF00D2FF;
    /** Fond des panneaux et traits, comme la maquette (#0A0A0B et #16171A sur le fond Noir de MG4Dash). */
    static final int PANEL_FILL = 0x6612161F, LINE = 0x662A3142;

    /** Onglets, dans l'ordre. */
    static final int TAB_DAB = 0, TAB_FM = 1, TAB_STOCK = 2, TAB_CLUSTER = 3, TAB_APPEARANCE = 4;

    /** Un réglage à interrupteur : son état, s'il peut changer, et ce que fait un appui. */
    interface Toggle {
        boolean on();
        boolean enabled();
        void flip();
    }

    /** Un choix entre plusieurs boutons (Distant / Local) : celui qui est choisi (-1 : aucun), et un appui sur l'un. */
    interface Choice {
        int selected();
        void choose(int i);
    }

    /** Palette de 24 pastilles (fond / boutons) avec option Auto (-1 = lié à MG4Dash). */
    interface Swatches {
        int[] colors();
        int selected();
        void pick(int i);
    }

    static final class Row {
        final CharSequence label, detail;
        final Toggle toggle;
        final Choice choice;
        final CharSequence[] options;
        final Swatches swatches;
        /** Explication ouverte par le bouton i à côté du libellé (MG4Radio #32), ou rien. */
        CharSequence info;

        Row(CharSequence label, CharSequence detail, Toggle toggle) {
            this.label = label; this.detail = detail; this.toggle = toggle; this.choice = null; this.options = null; this.swatches = null;
        }

        Row(CharSequence label, Choice choice, CharSequence[] options) {
            this.label = label; this.detail = null; this.toggle = null; this.choice = choice; this.options = options; this.swatches = null;
        }

        Row(Swatches swatches) {
            this.label = null; this.detail = null; this.toggle = null; this.choice = null; this.options = null; this.swatches = swatches;
        }

        Row info(CharSequence text) { info = text; return this; }
    }

    static final class Panel {
        final CharSequence title;
        final boolean grid;
        final List<Row> rows = new ArrayList<>();
        /** Phrase sous le titre, rappel en bas du panneau (Radio d'origine), explication du bouton i du titre. */
        CharSequence intro, note, info;

        Panel(CharSequence title, boolean grid) { this.title = title; this.grid = grid; }
    }

    static final class Tab {
        final int kind;
        final CharSequence title;
        final List<Panel> left = new ArrayList<>(), right = new ArrayList<>();

        Tab(int kind, CharSequence title) { this.kind = kind; this.title = title; }
    }

    // ── Appel du smali ───────────────────────────────────────────────────────

    /** Fin de RadioRDSSettingsDialog.onResume : fenêtre à la place de la radio, et la page posée (ou remise à jour). */
    public static void onResume(android.app.DialogFragment f) {
        View stock = null;
        try {
            final Activity a = f.getActivity();
            Dialog d = f.getDialog();
            stock = f.getView();
            if (a == null || d == null || stock == null || d.getWindow() == null) return;
            // Barres SAIC cachées comme sur l'écran de la radio (MG4Radio #29), déjà fait avant l'affichage par
            // RadioDash.watchDialogs ; sans effet si rien n'a changé
            RadioDash.hideBars(d);
            // Posée sur toute la fenêtre (le cadre, pas seulement le contenu) : une barre de titre vide, selon le thème
            // de la fenêtre, ne la décale pas
            View decor = d.getWindow().getDecorView();
            View content = d.findViewById(android.R.id.content);
            final FrameLayout host = decor instanceof FrameLayout ? (FrameLayout) decor
                    : content instanceof FrameLayout ? (FrameLayout) content : null;
            if (host == null) return;
            if (!Boolean.TRUE.equals(host.getTag(DETACH_HOOK_KEY))) {
                host.setTag(DETACH_HOOK_KEY, Boolean.TRUE);
                host.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                    @Override public void onViewAttachedToWindow(View v) {}
                    @Override public void onViewDetachedFromWindow(View v) {
                        if (Boolean.TRUE.equals(host.getTag(DIRTY_KEY))) {
                            host.setTag(DIRTY_KEY, Boolean.FALSE);
                            if (!a.isFinishing() && !a.isDestroyed() && !a.isChangingConfigurations()) {
                                RadioDash.requestRecreate(a);
                            }
                        }
                    }
                });
            }
            // Un appui hors de la page (le dock) la ferme, comme la fenêtre d'origine, et fait aussi ce qu'il fait
            d.setCanceledOnTouchOutside(true);
            View old = host.findViewWithTag(PAGE_TAG);
            if (old == null) place(a, d.getWindow(), true);
            String theme = themeKey();
            if (old != null && theme.equals(old.getTag(THEME_KEY))) {
                refresh(old);
            } else {
                int tab = old != null && old.getTag(TAB_KEY) instanceof Integer ? (Integer) old.getTag(TAB_KEY)
                        : (visible(a, stock, "ll_fm_rds") ? TAB_FM : TAB_DAB);
                final int prevY = old != null && old.getTag(SCROLL_KEY) instanceof ScrollView
                        ? ((ScrollView) old.getTag(SCROLL_KEY)).getScrollY() : 0;
                final int prevX = old != null && old.getTag(TAB_SCROLL_KEY) instanceof android.widget.HorizontalScrollView
                        ? ((android.widget.HorizontalScrollView) old.getTag(TAB_SCROLL_KEY)).getScrollX() : 0;
                if (old != null) host.removeView(old);
                List<Tab> tabs = tabs(a, f, stock);
                View page = page(a, tabs, tab, version(a), closer(a, f, stock));
                page.setTag(THEME_KEY, theme);
                host.addView(page, new FrameLayout.LayoutParams(-1, -1));
                if (prevY > 0 && page.getTag(SCROLL_KEY) instanceof ScrollView) {
                    final ScrollView sv = (ScrollView) page.getTag(SCROLL_KEY);
                    sv.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
                        @Override public boolean onPreDraw() {
                            sv.getViewTreeObserver().removeOnPreDrawListener(this);
                            sv.scrollTo(0, prevY);
                            return true;
                        }
                    });
                }
                if (prevX > 0 && page.getTag(TAB_SCROLL_KEY) instanceof android.widget.HorizontalScrollView) {
                    final android.widget.HorizontalScrollView hsv = (android.widget.HorizontalScrollView) page.getTag(TAB_SCROLL_KEY);
                    hsv.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
                        @Override public boolean onPreDraw() {
                            hsv.getViewTreeObserver().removeOnPreDrawListener(this);
                            hsv.scrollTo(prevX, 0);
                            return true;
                        }
                    });
                }
            }
            if (stock.getVisibility() != View.INVISIBLE) stock.setVisibility(View.INVISIBLE);
        } catch (Throwable t) {
            Log.w(TAG, "réglages de la radio : " + t);
            if (stock != null) stock.setVisibility(View.VISIBLE);
        }
    }

    // ── Fenêtre ──────────────────────────────────────────────────────────────

    /**
     * La fenêtre prend la place de la radio : celle de sa vue (premier enfant du contenu, qui laisse la place au dock
     * de Radio Dash, voir RadioDash.installDock). Sans voile derrière, et les appuis hors de la fenêtre vont à
     * l'activité : le dock reste utilisable (et l'appui ferme la page, FLAG_WATCH_OUTSIDE_TOUCH). Coordonnées de
     * l'écran (FLAG_LAYOUT_IN_SCREEN, et les drapeaux du plein écran de RadioDash.hideBars : le repère reste tout
     * l'écran même si la barre latérale SAIC revient, MG4Radio #29), recalées une fois posée. Si la radio n'est pas
     * encore mesurée (fenêtre rouverte avec l'activité, après un passage jour / nuit), on recommence une fois qu'elle
     * l'est.
     */
    private static void place(final Activity a, final Window w, boolean retry) {
        final ViewGroup content = a.findViewById(android.R.id.content);
        View area = content != null && content.getChildCount() > 0 && content.getChildAt(0).getWidth() > 0
                ? content.getChildAt(0) : content;
        if (area == null || area.getWidth() <= 0 || area.getHeight() <= 0) {
            if (retry && content != null) {
                content.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                    @Override public void onGlobalLayout() {
                        if (content.getWidth() <= 0) return;
                        content.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                        try { place(a, w, false); } catch (Throwable t) { Log.w(TAG, "réglages de la radio : " + t); }
                    }
                });
            }
            return;
        }
        final int[] at = new int[2];
        area.getLocationOnScreen(at);
        WindowManager.LayoutParams lp = w.getAttributes();
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.x = at[0];
        lp.y = at[1];
        lp.width = area.getWidth();
        lp.height = area.getHeight();
        lp.dimAmount = 0f;
        lp.flags = (lp.flags & ~WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH;
        w.setAttributes(lp);
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        final View decor = w.getDecorView();
        decor.setPadding(0, 0, 0, 0);
        // Recalage : si la fenêtre n'est pas tombée où il faut (cadre du système), on corrige l'écart une fois
        decor.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                v.removeOnLayoutChangeListener(this);
                int[] got = new int[2];
                v.getLocationOnScreen(got);
                int dx = got[0] - at[0], dy = got[1] - at[1];
                if (Math.abs(dx) <= 1 && Math.abs(dy) <= 1) return;
                WindowManager.LayoutParams p = w.getAttributes();
                p.x -= dx;
                p.y -= dy;
                w.setAttributes(p);
            }
        });
    }

    // ── Contenu, tiré de la page d'origine ───────────────────────────────────

    /** Les onglets et leurs panneaux, avec les réglages de la page d'origine qui existent sur cette voiture. */
    static List<Tab> tabs(final Activity a, final Object dialog, View stock) {
        List<Tab> tabs = new ArrayList<>();
        if (visible(a, stock, "ll_dab_btn_layout")) {
            // Comme la maquette validée : Bascule automatique et Suivi de service à gauche, Annonces DAB+ à droite
            Tab dab = new Tab(TAB_DAB, "DAB+");
            // Libellés clairs et bouton i (MG4Radio #32) ; ce que fait chaque réglage, lu dans RadioRDSSettingsDialog
            Panel lost = new Panel(tr(20), false);
            lost.rows.add(new Row(tr(21), null, new Toggle() {
                @Override public boolean on() { return DabFallback.isOn(a); }
                @Override public boolean enabled() { return true; }
                @Override public void flip() { DabFallback.setOn(a, !DabFallback.isOn(a)); }
            }).info(tr(22)));
            dab.left.add(lost);
            // Suivi de service : bit 0x10 de la configuration RDS du tuner (même service sur un autre émetteur ou en FM)
            Panel follow = new Panel(tr(38), false);
            addSwitch(a, dialog, stock, follow, "tv_dab_service_following", "dab_service_following_swich", tr(39), tr(40));
            if (!follow.rows.isEmpty()) dab.left.add(follow);
            Panel ann = new Panel(tr(28), true);
            ann.info = tr(29);
            // Noms de la radio d'origine, sauf ceux qui ne disaient pas ce qu'ils font (types d'annonces de la norme DAB)
            String[][] names = {{"news", null}, {"weather", null}, {"sports", null}, {"finance", null}, {"travel", tr(53)},
                    {"event", null}, {"special", tr(54)}, {"radio_info", tr(55)}, {"warning", null}, {"traffic", tr(56)},
                    {"alarm", tr(57)}};
            for (String[] n : names) {
                addSwitch(a, dialog, stock, ann, "tv_dab_" + n[0], "dab_" + n[0] + "_swich", n[1], null);
            }
            if (!ann.rows.isEmpty()) dab.right.add(ann);
            tabs.add(dab);
        }
        // FM sur toute la largeur : Infos trafic à gauche, Réception FM à droite
        Tab fm = new Tab(TAB_FM, "FM");
        Panel traffic = new Panel(tr(41), false);
        addSwitch(a, dialog, stock, traffic, "tv_fm_traffic_announcement", "fm_traffic_announcement_swich", tr(42), tr(43));
        if (!traffic.rows.isEmpty()) fm.left.add(traffic);
        Panel rds = new Panel(tr(44), false);
        addSwitch(a, dialog, stock, rds, "tv_fm_alternative_frequency", "fm_alternative_frequency_swich", tr(45), tr(46));
        addSwitch(a, dialog, stock, rds, "tv_fm_rds_regional", "fm_rds_regional_swich", tr(47), tr(48));
        // « Autres réseaux améliorés » n'est pas l'EON : c'est le libellé des boutons Local / Distant (bit 0x2, DX), la
        // sensibilité du tuner à la recherche (onClick de RadioRDSSettingsDialog, btn_rds_dist_lo / btn_rds_dist_dx)
        final View lo = find(a, stock, "btn_rds_dist_lo"), dx = find(a, stock, "btn_rds_dist_dx");
        View eon = find(a, stock, "tv_fm_enhanced_other_networks");
        if (lo instanceof TextView && dx instanceof TextView) {
            CharSequence was = eon instanceof TextView ? ((TextView) eon).getText() : "Local / DX";
            rds.rows.add(new Row(tr(49), new Choice() {
                @Override public int selected() { return lo.isSelected() ? 0 : dx.isSelected() ? 1 : -1; }
                @Override public void choose(int i) { (i == 0 ? lo : dx).performClick(); }
            }, new CharSequence[]{tr(51), tr(52)}).info(String.format(tr(50), was)));
        }
        if (!rds.rows.isEmpty()) {
            if (fm.left.isEmpty()) fm.left.add(rds);
            else fm.right.add(rds);
        }
        tabs.add(fm);
        Tab appearance = new Tab(TAB_APPEARANCE, tr(80));
        Panel layoutPanel = new Panel(tr(81), false);
        layoutPanel.intro = tr(96);
        layoutPanel.info = tr(82);
        layoutPanel.rows.add(new Row(null, new Choice() {
            @Override public int selected() { return Palette.layoutOverride(a); }
            @Override public void choose(final int i) {
                applyAppearance(a, dialog, new Runnable() {
                    @Override public void run() { Palette.setLayoutOverride(a, i); }
                });
            }
        }, new CharSequence[]{tr(83), tr(84), tr(85)}));
        appearance.left.add(layoutPanel);
        Panel stylePanel = new Panel(tr(86), false);
        stylePanel.info = tr(89);
        stylePanel.rows.add(new Row(null, new Choice() {
            @Override public int selected() { return Palette.styleOverride(a); }
            @Override public void choose(final int i) {
                applyAppearance(a, dialog, new Runnable() {
                    @Override public void run() { Palette.setStyleOverride(a, i); }
                });
            }
        }, new CharSequence[]{tr(83), tr(87), tr(88)}));
        appearance.left.add(stylePanel);
        Panel themePanel = new Panel(tr(90), false);
        themePanel.info = tr(93);
        themePanel.rows.add(new Row(null, new Choice() {
            @Override public int selected() { return Palette.lightOverride(a); }
            @Override public void choose(final int i) {
                applyAppearance(a, dialog, new Runnable() {
                    @Override public void run() { Palette.setLightOverride(a, i); }
                });
            }
        }, new CharSequence[]{tr(83), tr(91), tr(92)}));
        appearance.left.add(themePanel);
        Panel bgPanel = new Panel(tr(94), false);
        bgPanel.info = tr(97);
        bgPanel.rows.add(new Row(new Swatches() {
            @Override public int[] colors() { return Palette.backgroundSwatches(); }
            @Override public int selected() { return Palette.bgOverride(a); }
            @Override public void pick(final int i) {
                applyAppearance(a, dialog, new Runnable() {
                    @Override public void run() { Palette.setBgOverride(a, i); }
                });
            }
        }));
        appearance.right.add(bgPanel);
        Panel accPanel = new Panel(tr(95), false);
        accPanel.info = tr(97);
        accPanel.rows.add(new Row(new Swatches() {
            @Override public int[] colors() { return Palette.accentSwatches(); }
            @Override public int selected() { return Palette.accOverride(a); }
            @Override public void pick(final int i) {
                applyAppearance(a, dialog, new Runnable() {
                    @Override public void run() { Palette.setAccOverride(a, i); }
                });
            }
        }));
        appearance.right.add(accPanel);
        tabs.add(appearance);
        if (ClusterOverlay.hasClusterDisplay(a)) {
            Tab cluster = new Tab(TAB_CLUSTER, tr(75));
            Panel art = new Panel(tr(75), false);
            art.rows.add(new Row(tr(76), null, new Toggle() {
                @Override public boolean on() { return ClusterOverlay.isOn(a); }
                @Override public boolean enabled() { return true; }
                @Override public void flip() { ClusterOverlay.setOn(a, !ClusterOverlay.isOn(a)); }
            }).info(tr(77)));
            art.rows.add(new Row(tr(78), null, new Toggle() {
                @Override public boolean on() { return ClusterOverlay.isFadeOn(a); }
                @Override public boolean enabled() { return ClusterOverlay.isOn(a); }
                @Override public void flip() { ClusterOverlay.setFadeOn(a, !ClusterOverlay.isFadeOn(a)); }
            }).info(tr(79)));
            cluster.left.add(art);
            tabs.add(cluster);
        }
        if (Focus.legacy(a)) {
            Tab orig = new Tab(TAB_STOCK, tr(23));
            Panel take = new Panel(tr(23), false);
            int bridge = BridgeInstall.state(a);
            if (bridge != BridgeInstall.ST_NONE) addBridge(a, take, bridge);
            take.note = tr(26);
            orig.left.add(take);
            if (!take.rows.isEmpty()) tabs.add(orig);
        }
        return tabs;
    }

    private static void applyAppearance(Activity a, Object dialog, Runnable save) {
        save.run();
        boolean changed = Palette.load(a);
        if (dialog instanceof android.app.DialogFragment) {
            android.app.DialogFragment df = (android.app.DialogFragment) dialog;
            FrameLayout host = null;
            Dialog d = df.getDialog();
            if (d != null && d.getWindow() != null) {
                View decor = d.getWindow().getDecorView();
                View content = d.findViewById(android.R.id.content);
                host = decor instanceof FrameLayout ? (FrameLayout) decor
                        : content instanceof FrameLayout ? (FrameLayout) content : null;
            }
            if (changed && host != null) host.setTag(DIRTY_KEY, Boolean.TRUE);
            View old = host == null ? null : host.findViewWithTag(PAGE_TAG);
            // Ne reconstruit la page que si ses couleurs de thème changent ; sinon after.run() rafraîchit déjà l'onglet actif
            if (old == null || !themeKey().equals(old.getTag(THEME_KEY))) onResume(df);
        }
    }

    /**
     * Pont radio (SWI68, SWI133, BridgeInstall) : « Remplacer la radio d'origine », avec ce qui se passe (inconnue, en
     * attente de la lecture, échec, radio d'origine coupée par MG4Dash), et le redémarrage de l'écran tant qu'il
     * attend. Après un appui, le redémarrage est proposé dès que le pont est installé ou retiré.
     */
    private static void addBridge(final Activity a, Panel p, int state) {
        String note = BridgeInstall.note(a);
        final boolean known = state != BridgeInstall.ST_UNKNOWN;
        String detail = !known ? String.format(tr(BridgeInstall.T_UNKNOWN), note)
                : state == BridgeInstall.ST_WAITING ? tr(BridgeInstall.T_WAITING)
                : state == BridgeInstall.ST_BLOCKED ? tr(BridgeInstall.T_BLOCKED)
                : state == BridgeInstall.ST_FAILED ? String.format(tr(BridgeInstall.T_FAILED), note)
                : tr(BridgeInstall.T_DETAIL);
        p.rows.add(new Row(tr(BridgeInstall.T_SWITCH), detail, new Toggle() {
            @Override public boolean on() { return known && BridgeInstall.isOn(a); }
            @Override public boolean enabled() { return known; }
            @Override public void flip() {
                BridgeInstall.setOn(a, !BridgeInstall.isOn(a), new Runnable() {
                    @Override public void run() { if (!a.isFinishing()) BridgeInstall.offerReboot(a); }
                });
            }
        }));
        if (BridgeInstall.rebootPending(a)) {
            // Rappel seulement : c'est l'utilisateur qui fait le soft reset (l'écran restait noir après pm.reboot, #30)
            p.rows.add(new Row(tr(BridgeInstall.T_RESTART_TITLE), tr(BridgeInstall.T_RESTART), null));
        }
    }

    /**
     * Question posée sur l'écran de Radio Dash, au style de cette page : panneau, titre, bouton d'action à la couleur
     * de sélection et bouton « plus tard ». Sert au redémarrage proposé par le pont radio (BridgeInstall).
     */
    /** Information au style de cette page : titre, phrase et un seul bouton OK. */
    static void tell(final Activity a, String title, String message) {
        ask(a, title, message, "OK", null, null);
    }

    static void ask(final Activity a, String title, String yes, String no, final Runnable onYes) {
        ask(a, title, null, yes, no, onYes);
    }

    private static void ask(final Activity a, String title, String message, String yes, String no, final Runnable onYes) {
        final Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(rounded(a, Palette.map(BG), 14, Palette.map(LINE)));
        box.setPadding(dp(a, 32), dp(a, 28), dp(a, 32), dp(a, 24));
        TextView t = text(a, title, 28, TEXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(t, new LinearLayout.LayoutParams(-1, -2));
        if (message != null) {
            TextView m = text(a, message, 24, SUB);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
            mlp.topMargin = dp(a, 12);
            box.addView(m, mlp);
        }
        LinearLayout buttons = new LinearLayout(a);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.END);
        String[] labels = no == null ? new String[]{yes} : new String[]{no, yes};
        for (int i = 0; i < labels.length; i++) {
            final boolean action = i == labels.length - 1;
            TextView b = text(a, labels[i], 24, action ? KNOB_ON : TEXT);
            b.setGravity(Gravity.CENTER);
            b.setSingleLine(true);
            b.setMinWidth(dp(a, 150));
            b.setPadding(dp(a, 24), 0, dp(a, 24), 0);
            if (action) b.setTypeface(Typeface.DEFAULT_BOLD);
            b.setBackground(rounded(a, Palette.map(action ? SELECT : BUTTON), 12, 0));
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    try { d.dismiss(); } catch (Throwable ignored) { }
                    if (action && onYes != null) onYes.run();
                }
            });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, dp(a, 56));
            if (i > 0) blp.setMarginStart(dp(a, 16));
            buttons.addView(b, blp);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(a, 28);
        box.addView(buttons, lp);
        d.setContentView(box, new ViewGroup.LayoutParams(dp(a, 620), -2));
        Window w = d.getWindow();
        if (w != null) w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        RadioDash.beforeShow(d);
        d.show();
        RadioDash.afterShow(d);
    }

    /** Ligne d'un interrupteur de la page d'origine : son libellé, et un appui qui fait celui de la radio. */
    private static void addSwitch(Activity a, final Object dialog, View stock, Panel p, String label, String id,
            CharSequence name, CharSequence info) {
        View t = find(a, stock, label), s = find(a, stock, id);
        if (!(t instanceof TextView) || !(s instanceof CompoundButton) || s.getVisibility() == View.GONE) return;
        final CompoundButton sw = (CompoundButton) s;
        p.rows.add(new Row(name != null ? name : ((TextView) t).getText(), null, new Toggle() {
            @Override public boolean on() { return sw.isChecked(); }
            @Override public boolean enabled() { return sw.isEnabled(); }
            @Override public void flip() {
                boolean next = !sw.isChecked();
                sw.setChecked(next);
                try { clicked(dialog, sw, next); }
                catch (Throwable e) { Log.w(TAG, "réglage de la radio : " + e); sw.setChecked(!next); }
            }
        }).info(info));
    }

    private static volatile Method cachedSwitchClicked;

    /** Ce que fait un appui sur un interrupteur de la radio (CustomSwitchView → onSwitchViewClicked de la fenêtre). */
    static void clicked(Object dialog, Object sw, boolean on) throws Exception {
        Method cached = cachedSwitchClicked;
        if (cached != null && cached.getDeclaringClass().isInstance(dialog) && cached.getParameterTypes()[0].isInstance(sw)) {
            cached.invoke(dialog, sw, on);
            return;
        }
        for (Method m : dialog.getClass().getMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (m.getName().equals("onSwitchViewClicked") && p.length == 2 && p[1] == boolean.class && p[0].isInstance(sw)) {
                cachedSwitchClicked = m;
                m.invoke(dialog, sw, on);
                return;
            }
        }
        throw new NoSuchMethodException("onSwitchViewClicked");
    }

    /** Fermer : le bouton d'origine (même chemin que la radio), sinon la fenêtre directement. */
    private static Runnable closer(final Activity a, final android.app.DialogFragment f, final View stock) {
        return new Runnable() {
            @Override public void run() {
                View cancel = find(a, stock, "btn_cancel");
                if (cancel != null && cancel.performClick()) return;
                try { f.dismissAllowingStateLoss(); } catch (Throwable t) { Log.w(TAG, "fermeture des réglages : " + t); }
            }
        };
    }

    private static View find(Activity a, View root, String name) {
        int id = Reflect.id(a, name, "id");
        return id == 0 ? null : root.findViewById(id);
    }

    private static boolean visible(Activity a, View root, String name) {
        View v = find(a, root, name);
        return v != null && v.getVisibility() == View.VISIBLE;
    }

    private static volatile String cachedVersion;

    /** Version de Radio Dash, posée dans le manifeste par la construction (méta-donnée « radiodash.version »). */
    static String version(Context c) {
        String v = cachedVersion;
        if (v != null) return v;
        try {
            ApplicationInfo ai = c.getPackageManager().getApplicationInfo(c.getPackageName(), PackageManager.GET_META_DATA);
            Object raw = ai.metaData != null ? ai.metaData.get("radiodash.version") : null;
            v = raw != null ? "Radio Dash " + raw : "Radio Dash";
            cachedVersion = v;
            return v;
        } catch (Throwable t) {
            return "Radio Dash";
        }
    }

    private static String tr(int i) { return Texts.tr(Locale.getDefault(), i); }

    /** Les couleurs du thème : la page est refaite quand il change (MG4Dash passé en clair pendant qu'elle est ouverte). */
    private static String themeKey() {
        return Palette.isLight() + "|" + Integer.toHexString(Palette.map(BG)) + "|" + Integer.toHexString(Palette.map(SELECT));
    }

    // ── Page ─────────────────────────────────────────────────────────────────

    /** Clés des étiquettes de la page (ids propres à Radio Dash, comme RadioDash et Palette ; 0x7f7a0010 est pris). */
    private static final int TAB_KEY = 0x7f7a0020, REFRESH_KEY = 0x7f7a0021, THEME_KEY = 0x7f7a0022,
            TAB_SCROLL_KEY = 0x7f7a0023, DIRTY_KEY = 0x7f7a0024, DETACH_HOOK_KEY = 0x7f7a0025, SCROLL_KEY = 0x7f7a0026;

    /**
     * La page, comme la maquette validée le 15/12 : en-tête de 95 dp (titre et version, onglets, fermer), un trait,
     * puis les panneaux de l'onglet choisi en deux colonnes. Couleurs du thème de MG4Dash (Palette.map).
     */
    static View page(final Context c, final List<Tab> tabs, int selected, CharSequence version, final Runnable close) {
        final FrameLayout page = new FrameLayout(c);
        page.setTag(PAGE_TAG);
        page.setBackgroundColor(Palette.map(BG));
        page.setClickable(true);
        final List<List<Runnable>> tabRefreshes = new ArrayList<>();
        for (int i = 0; i < tabs.size(); i++) tabRefreshes.add(new ArrayList<Runnable>());
        final int[] activeIdx = {0};
        final Runnable refreshActive = new Runnable() {
            @Override public void run() {
                int idx = activeIdx[0];
                if (idx >= 0 && idx < tabRefreshes.size()) {
                    for (Runnable r : tabRefreshes.get(idx)) r.run();
                }
            }
        };
        page.setTag(REFRESH_KEY, refreshActive);
        final Runnable after = new Runnable() {
            @Override public void run() {
                if (page.getParent() == null) return;
                refreshActive.run();
            }
        };

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(c, 16), 0, dp(c, 20), 0);
        page.addView(col, new FrameLayout.LayoutParams(-1, -1));

        // En-tête : titre et version, onglets, fermer
        LinearLayout head = new LinearLayout(c);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(c);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setMinimumWidth(dp(c, 220));
        TextView title = text(c, tr(19), 32, TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setSingleLine(true);
        titles.addView(title, new LinearLayout.LayoutParams(-2, -2));
        TextView ver = text(c, String.valueOf(version), 24, TITLE);
        ver.setSingleLine(true);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(-2, -2);
        vlp.topMargin = dp(c, 2);
        titles.addView(ver, vlp);
        head.addView(titles, new LinearLayout.LayoutParams(-2, -2));

        final LinearLayout tabRow = new LinearLayout(c);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        android.widget.HorizontalScrollView tabScroll = new android.widget.HorizontalScrollView(c);
        tabScroll.setHorizontalScrollBarEnabled(false);
        tabScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        tabScroll.setFillViewport(true);
        tabScroll.addView(tabRow, new FrameLayout.LayoutParams(-2, -1));
        page.setTag(TAB_SCROLL_KEY, tabScroll);
        LinearLayout.LayoutParams trp = new LinearLayout.LayoutParams(0, -1, 1f);
        trp.setMarginStart(dp(c, 18));
        trp.setMarginEnd(dp(c, 16));
        head.addView(tabScroll, trp);
        FrameLayout closeB = new FrameLayout(c);
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(Palette.map(BUTTON));
        closeB.setBackground(ring);
        closeB.addView(new Cross(c), new FrameLayout.LayoutParams(-1, -1));
        closeB.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try { close.run(); } catch (Throwable t) { Log.w(TAG, "fermeture des réglages : " + t); }
            }
        });
        head.addView(closeB, new LinearLayout.LayoutParams(dp(c, 56), dp(c, 56)));
        col.addView(head, new LinearLayout.LayoutParams(-1, dp(c, 95)));

        View line = new View(c);
        line.setBackgroundColor(Palette.map(LINE));
        col.addView(line, new LinearLayout.LayoutParams(-1, Math.max(1, dp(c, 1))));

        // Panneaux de chaque onglet, un seul visible ; seule la barre de défilement, sans fondu en bas
        final ScrollView scroll = new ScrollView(c);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setScrollbarFadingEnabled(false);
        scroll.setVerticalFadingEdgeEnabled(false);
        page.setTag(SCROLL_KEY, scroll);
        final FrameLayout bodies = new FrameLayout(c);
        bodies.setPadding(0, dp(c, 14), 0, dp(c, 16));
        scroll.addView(bodies, new FrameLayout.LayoutParams(-1, -2));
        col.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        final List<LinearLayout> bodyViews = new ArrayList<>();
        final boolean[] built = new boolean[tabs.size()];
        final List<TextView> tabTexts = new ArrayList<>();
        final List<View> marks = new ArrayList<>();
        int sel = 0;
        for (int i = 0; i < tabs.size(); i++) if (tabs.get(i).kind == selected) sel = i;
        for (int i = 0; i < tabs.size(); i++) {
            LinearLayout body = new LinearLayout(c);
            body.setOrientation(LinearLayout.HORIZONTAL);
            bodies.addView(body, new FrameLayout.LayoutParams(-1, -2));
            bodyViews.add(body);

            // Onglet : texte un peu sous le milieu de l'en-tête, souligné de 3 dp à 6 dp du bas quand il est choisi ;
            // large comme son texte (TabBox), le trait suit
            Tab t = tabs.get(i);
            FrameLayout tab = new TabBox(c);
            int tabSp = tabs.size() >= 5 ? 24 : 26;
            TextView tt = text(c, String.valueOf(t.title), tabSp, TEXT);
            tt.setSingleLine(true);
            tt.setGravity(Gravity.CENTER);
            tt.setPadding(dp(c, 8), 0, dp(c, 8), 0);
            FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
            tlp.topMargin = dp(c, 10);
            tab.addView(tt, tlp);
            View mark = new View(c);
            mark.setBackgroundColor(Palette.map(SELECT));
            FrameLayout.LayoutParams mlp = new FrameLayout.LayoutParams(-1, dp(c, 3), Gravity.BOTTOM);
            mlp.bottomMargin = dp(c, 6);
            tab.addView(mark, mlp);
            LinearLayout.LayoutParams tabLp = new LinearLayout.LayoutParams(-2, -1);
            if (i > 0) tabLp.setMarginStart(dp(c, 16));
            tabRow.addView(tab, tabLp);
            tabTexts.add(tt);
            marks.add(mark);
            final int index = i;
            tab.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    ensureTabBuilt(c, tabs, index, built, bodyViews, tabRefreshes, after);
                    activeIdx[0] = index;
                    show(page, tabs, index, bodyViews, tabTexts, marks);
                    refreshActive.run();
                    scroll.scrollTo(0, 0);
                }
            });
        }
        ensureTabBuilt(c, tabs, sel, built, bodyViews, tabRefreshes, after);
        activeIdx[0] = sel;
        show(page, tabs, sel, bodyViews, tabTexts, marks);
        refresh(page);
        return page;
    }

    private static void ensureTabBuilt(Context c, List<Tab> tabs, int index, boolean[] built,
            List<LinearLayout> bodyViews, List<List<Runnable>> tabRefreshes, Runnable after) {
        if (index < 0 || index >= tabs.size() || built[index]) return;
        built[index] = true;
        Tab t = tabs.get(index);
        LinearLayout body = bodyViews.get(index);
        List<Runnable> list = tabRefreshes.get(index);
        body.addView(column(c, t.left, list, after), new LinearLayout.LayoutParams(0, -2, 1f));
        body.addView(new View(c), new LinearLayout.LayoutParams(dp(c, 18), 1));
        body.addView(column(c, t.right, list, after), new LinearLayout.LayoutParams(0, -2, 1f));
    }

    private static void show(View page, List<Tab> tabs, int index, List<LinearLayout> bodies, List<TextView> texts, List<View> marks) {
        for (int i = 0; i < bodies.size(); i++) {
            boolean on = i == index;
            bodies.get(i).setVisibility(on ? View.VISIBLE : View.GONE);
            texts.get(i).setTextColor(Palette.map(on ? TEXT : SUB));
            texts.get(i).setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            marks.get(i).setVisibility(on ? View.VISIBLE : View.INVISIBLE);
        }
        if (index >= 0 && index < tabs.size()) page.setTag(TAB_KEY, tabs.get(index).kind);
    }

    /** Remet chaque interrupteur et chaque choix de l'onglet actif à l'état des réglages (retour sur la page). */
    private static void refresh(View page) {
        Object r = page.getTag(REFRESH_KEY);
        if (r instanceof Runnable) ((Runnable) r).run();
    }

    private static View column(Context c, List<Panel> panels, List<Runnable> refresh, Runnable after) {
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < panels.size(); i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            if (i > 0) lp.topMargin = dp(c, 14);
            col.addView(panel(c, panels.get(i), refresh, after), lp);
        }
        return col;
    }

    /**
     * Panneau de MG4Dash : fond à peine plus clair que la page, contour fin estompé vers le bas, coins de 14 dp ; titre
     * en capitales grises espacées. En grille (annonces), deux réglages par ligne, chacun sous un trait.
     */
    private static View panel(Context c, Panel p, List<Runnable> refresh, Runnable after) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(new PanelBack(dp(c, 14), 1.5f * c.getResources().getDisplayMetrics().density,
                Palette.map(PANEL_FILL), Palette.map(SUB)));
        box.setPadding(dp(c, 20), dp(c, 18), dp(c, 20), dp(c, 16));
        if (p.title != null) {
            TextView t = text(c, String.valueOf(p.title), 28, TITLE);
            t.setAllCaps(true);
            t.setLetterSpacing(0.09f);
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(p.info != null ? -2 : -1, -2);
            lp.bottomMargin = dp(c, 6);
            box.addView(withInfo(c, t, p.title, p.info), lp);
        }
        if (p.intro != null) {
            TextView t = text(c, String.valueOf(p.intro), 24, SUB);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(c, 2);
            lp.bottomMargin = dp(c, 6);
            box.addView(t, lp);
        }
        int n = p.rows.size();
        if (!p.grid) {
            for (int i = 0; i < n; i++) {
                if (i > 0) box.addView(divider(c), new LinearLayout.LayoutParams(-1, Math.max(1, dp(c, 1))));
                box.addView(row(c, p.rows.get(i), 64, refresh, after), new LinearLayout.LayoutParams(-1, -2));
            }
        } else {
            for (int i = 0; i < n; i += 2) {
                LinearLayout pair = new LinearLayout(c);
                pair.setOrientation(LinearLayout.HORIZONTAL);
                pair.addView(cell(c, p.rows.get(i), refresh, after), new LinearLayout.LayoutParams(0, -2, 1f));
                pair.addView(new View(c), new LinearLayout.LayoutParams(dp(c, 40), 1));
                View second = i + 1 < n ? cell(c, p.rows.get(i + 1), refresh, after) : new View(c);
                pair.addView(second, new LinearLayout.LayoutParams(0, -2, 1f));
                box.addView(pair, new LinearLayout.LayoutParams(-1, -2));
            }
        }
        if (p.note != null) {
            TextView note = text(c, String.valueOf(p.note), 24, SUB);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(c, 6);
            box.addView(note, lp);
        }
        return box;
    }

    /** Case de la grille : un trait au-dessus, puis le réglage. */
    private static View cell(Context c, Row r, List<Runnable> refresh, Runnable after) {
        LinearLayout v = new LinearLayout(c);
        v.setOrientation(LinearLayout.VERTICAL);
        v.addView(divider(c), new LinearLayout.LayoutParams(-1, Math.max(1, dp(c, 1))));
        v.addView(row(c, r, 62, refresh, after), new LinearLayout.LayoutParams(-1, -2));
        return v;
    }

    private static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(Palette.map(LINE));
        return v;
    }

    /** Ligne : libellé (et explication) à gauche, interrupteur ou choix à droite ; toute la ligne se touche. */
    private static View row(final Context c, final Row row, int minDp, List<Runnable> refresh, final Runnable after) {
        boolean wideChoice = row.choice != null && row.options != null && (row.label == null || row.options.length > 2);
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(wideChoice && row.label != null ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        l.setGravity(wideChoice && row.label != null ? Gravity.START : Gravity.CENTER_VERTICAL);
        l.setMinimumHeight(dp(c, minDp));
        l.setPadding(0, dp(c, 6), 0, dp(c, 6));
        if (row.label != null || row.detail != null) {
            LinearLayout texts = new LinearLayout(c);
            texts.setOrientation(LinearLayout.VERTICAL);
            if (row.label != null) {
                texts.addView(withInfo(c, text(c, String.valueOf(row.label), 26, TEXT), row.label, row.info),
                        new LinearLayout.LayoutParams(-2, -2));
            }
            if (row.detail != null) {
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
                dlp.topMargin = dp(c, 2);
                texts.addView(text(c, String.valueOf(row.detail), 24, SUB), dlp);
            }
            l.addView(texts, wideChoice ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(0, -2, 1f));
        }
        if (row.toggle != null) {
            final SwitchView sw = new SwitchView(c);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(c, 84), dp(c, 48));
            slp.setMarginStart(dp(c, 24));
            l.addView(sw, slp);
            refresh.add(new Runnable() {
                @Override public void run() { sw.set(row.toggle.on(), row.toggle.enabled()); }
            });
            l.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    try {
                        if (!row.toggle.enabled()) return;
                        row.toggle.flip();
                    } catch (Throwable t) {
                        Log.w(TAG, "réglage : " + t);
                    }
                    after.run();
                }
            });
        } else if (row.choice != null && row.options != null) {
            LinearLayout seg = new LinearLayout(c);
            seg.setOrientation(LinearLayout.HORIZONTAL);
            seg.setPadding(dp(c, 3), dp(c, 3), dp(c, 3), dp(c, 3));
            seg.setBackground(rounded(c, Palette.map(BUTTON), 12, 0));
            final List<TextView> opts = new ArrayList<>();
            for (int i = 0; i < row.options.length; i++) {
                TextView o = text(c, String.valueOf(row.options[i]), 24, TEXT);
                o.setGravity(Gravity.CENTER);
                o.setSingleLine(true);
                if (wideChoice) {
                    o.setMinWidth(0);
                    o.setPadding(dp(c, 10), 0, dp(c, 10), 0);
                    o.setEllipsize(android.text.TextUtils.TruncateAt.END);
                } else {
                    o.setMinWidth(dp(c, 110));
                    o.setPadding(dp(c, 18), 0, dp(c, 18), 0);
                }
                final int index = i;
                o.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        try { row.choice.choose(index); } catch (Throwable t) { Log.w(TAG, "réglage : " + t); }
                        after.run();
                    }
                });
                seg.addView(o, wideChoice ? new LinearLayout.LayoutParams(0, -1, 1f) : new LinearLayout.LayoutParams(-2, -1));
                opts.add(o);
            }
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(wideChoice ? -1 : -2, dp(c, 52));
            if (wideChoice) {
                if (row.label != null) slp.topMargin = dp(c, 10);
            } else {
                slp.setMarginStart(dp(c, 24));
            }
            l.addView(seg, slp);
            refresh.add(new Runnable() {
                @Override public void run() {
                    int s = row.choice.selected();
                    for (int i = 0; i < opts.size(); i++) {
                        boolean on = i == s;
                        opts.get(i).setTextColor(Palette.map(on ? KNOB_ON : SUB));
                        opts.get(i).setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                        opts.get(i).setBackground(on ? rounded(c, Palette.map(SELECT), 10, 0) : null);
                    }
                }
            });
        } else if (row.swatches != null) {
            final int[] colors = row.swatches.colors();
            LinearLayout box = new LinearLayout(c);
            box.setOrientation(LinearLayout.VERTICAL);
            final TextView autoBtn = text(c, tr(83) + " (MG4Dash)", 24, TEXT);
            autoBtn.setGravity(Gravity.CENTER);
            autoBtn.setSingleLine(true);
            autoBtn.setPadding(dp(c, 12), 0, dp(c, 12), 0);
            autoBtn.setEllipsize(android.text.TextUtils.TruncateAt.END);
            autoBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    try { row.swatches.pick(-1); } catch (Throwable t) { Log.w(TAG, "réglage : " + t); }
                    after.run();
                }
            });
            box.addView(autoBtn, new LinearLayout.LayoutParams(-1, dp(c, 48)));
            final List<View> dots = new ArrayList<>();
            int cols = 8;
            for (int r = 0; r < colors.length; r += cols) {
                LinearLayout gridRow = new LinearLayout(c);
                gridRow.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, dp(c, 50));
                rlp.topMargin = r == 0 ? dp(c, 8) : dp(c, 2);
                for (int k = 0; k < cols && r + k < colors.length; k++) {
                    final int idx = r + k;
                    FrameLayout cell = new FrameLayout(c);
                    View dot = new View(c);
                    cell.addView(dot, new FrameLayout.LayoutParams(dp(c, 48), dp(c, 48), Gravity.CENTER));
                    cell.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            try { row.swatches.pick(idx); } catch (Throwable t) { Log.w(TAG, "réglage : " + t); }
                            after.run();
                        }
                    });
                    gridRow.addView(cell, new LinearLayout.LayoutParams(0, -1, 1f));
                    dots.add(dot);
                }
                box.addView(gridRow, rlp);
            }
            l.addView(box, new LinearLayout.LayoutParams(-1, -2));
            final int[] prevSel = {Integer.MIN_VALUE};
            refresh.add(new Runnable() {
                @Override public void run() {
                    int s = row.swatches.selected();
                    int old = prevSel[0];
                    if (s == old) return;
                    prevSel[0] = s;
                    boolean isAuto = s < 0;
                    autoBtn.setTextColor(Palette.map(isAuto ? KNOB_ON : SUB));
                    autoBtn.setTypeface(isAuto ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                    autoBtn.setBackground(rounded(c, Palette.map(isAuto ? SELECT : BUTTON), 12, 0));
                    int idleStroke = Palette.isLight() ? 0x55141922 : 0x55FFFFFF;
                    int ringColor = Palette.isLight() ? 0xFF141922 : 0xFFFFFFFF;
                    int insOn = dp(c, 5), insOff = dp(c, 4);
                    if (old == Integer.MIN_VALUE) {
                        for (int i = 0; i < dots.size(); i++) paintDot(c, dots.get(i), colors[i], i == s, idleStroke, ringColor, insOn, insOff);
                    } else {
                        if (old >= 0 && old < dots.size()) paintDot(c, dots.get(old), colors[old], false, idleStroke, ringColor, insOn, insOff);
                        if (s >= 0 && s < dots.size()) paintDot(c, dots.get(s), colors[s], true, idleStroke, ringColor, insOn, insOff);
                    }
                }
            });
        }
        return l;
    }

    /**
     * Un libellé suivi du bouton i qui ouvre son explication (MG4Radio #32) : rond de 48 dp, dans une zone d'appui de
     * 64 dp pour qu'il soit facile à toucher en voiture. Sans explication, le libellé seul.
     */
    static View withInfo(final Context c, TextView label, final CharSequence title, final CharSequence info) {
        if (info == null) return label;
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        // Poids 1 dans une ligne à sa taille : un libellé trop long se replie au lieu de pousser le i hors de la ligne
        l.addView(label, new LinearLayout.LayoutParams(-2, -2, 1f));
        FrameLayout hit = new FrameLayout(c);
        TextView dot = text(c, "i", 26, SUB);
        dot.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC));
        dot.setGravity(Gravity.CENTER);
        dot.setIncludeFontPadding(false);
        dot.setBackground(rounded(c, 0, 24, Palette.map(SUB), 2));
        hit.addView(dot, new FrameLayout.LayoutParams(dp(c, 48), dp(c, 48), Gravity.CENTER));
        hit.setContentDescription(String.valueOf(title));
        hit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    if (c instanceof Activity) tell((Activity) c, String.valueOf(title), String.valueOf(info));
                } catch (Throwable t) {
                    Log.w(TAG, "explication : " + t);
                }
            }
        });
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(c, 64), dp(c, 64));
        hlp.setMarginStart(dp(c, 2));
        hlp.topMargin = hlp.bottomMargin = -dp(c, 8);
        l.addView(hit, hlp);
        return l;
    }

    private static void paintDot(Context c, View dot, int color, boolean on, int idleStroke, int ringColor, int insOn, int insOff) {
        GradientDrawable fill = new GradientDrawable();
        fill.setShape(GradientDrawable.OVAL);
        fill.setColor(color);
        fill.setStroke(Math.max(1, dp(c, 1)), idleStroke);
        if (on) {
            GradientDrawable ring = new GradientDrawable();
            ring.setShape(GradientDrawable.OVAL);
            ring.setColor(Color.TRANSPARENT);
            ring.setStroke(dp(c, 3), ringColor);
            android.graphics.drawable.LayerDrawable ld = new android.graphics.drawable.LayerDrawable(
                    new android.graphics.drawable.Drawable[]{ring, fill});
            ld.setLayerInset(1, insOn, insOn, insOn, insOn);
            dot.setBackground(ld);
        } else {
            android.graphics.drawable.LayerDrawable ld = new android.graphics.drawable.LayerDrawable(
                    new android.graphics.drawable.Drawable[]{fill});
            ld.setLayerInset(0, insOff, insOff, insOff, insOff);
            dot.setBackground(ld);
        }
    }

    private static GradientDrawable rounded(Context c, int fill, int radiusDp, int stroke, int strokeDp) {
        GradientDrawable g = rounded(c, fill, radiusDp, 0);
        g.setStroke(dp(c, strokeDp), stroke);
        return g;
    }

    private static GradientDrawable rounded(Context c, int fill, int radiusDp, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        if (stroke != 0) g.setStroke(Math.max(1, dp(c, 1)), stroke);
        return g;
    }

    private static TextView text(Context c, String s, int sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextColor(Palette.map(color));
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setIncludeFontPadding(true);
        return t;
    }

    private static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /**
     * Fond d'un panneau : rectangle arrondi plein, et contour fin de la couleur des textes secondaires, estompé vers le
     * bas comme le contour « Estompé » des panneaux de MG4Dash (opacité 0x8C en haut, 0x40 au milieu, rien en bas).
     */
    static final class PanelBack extends android.graphics.drawable.Drawable {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private final float radius, stroke;
        private final int edgeColor;
        private int shaderTop = Integer.MIN_VALUE, shaderBottom = Integer.MIN_VALUE;

        PanelBack(float radius, float stroke, int fillColor, int edgeColor) {
            this.radius = radius;
            this.stroke = stroke;
            this.edgeColor = edgeColor;
            fill.setColor(fillColor);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(stroke);
        }

        @Override public void draw(Canvas cv) {
            android.graphics.Rect b = getBounds();
            if (b.isEmpty()) return;
            if (b.top != shaderTop || b.bottom != shaderBottom) {
                shaderTop = b.top;
                shaderBottom = b.bottom;
                int rgb = edgeColor & 0xFFFFFF;
                edge.setShader(new android.graphics.LinearGradient(0, b.top, 0, b.bottom,
                        new int[]{0x8C000000 | rgb, 0x40000000 | rgb, rgb}, new float[]{0f, 0.45f, 0.9f},
                        android.graphics.Shader.TileMode.CLAMP));
            }
            float h = stroke / 2f;
            box.set(b.left + h, b.top + h, b.right - h, b.bottom - h);
            cv.drawRoundRect(box, radius, radius, fill);
            cv.drawRoundRect(box, radius - h, radius - h, edge);
        }

        @Override public void setAlpha(int alpha) {}

        @Override public void setColorFilter(android.graphics.ColorFilter cf) {}

        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /**
     * Interrupteur de MG4Dash (84 × 48) : piste arrondie et rond de 36 ; allumé, piste à la couleur de sélection du
     * thème et rond foncé à droite ; éteint, piste du bouton au repos et rond gris à gauche ; grisé quand la radio le
     * bloque.
     */
    static final class SwitchView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        boolean on, enabled = true;

        SwitchView(Context c) { super(c); }

        void set(boolean on, boolean enabled) {
            if (this.on == on && this.enabled == enabled) return;
            this.on = on;
            this.enabled = enabled;
            invalidate();
        }

        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight();
            int alpha = enabled ? 255 : 90;
            paint.setColor(Palette.map(on ? SELECT : BUTTON));
            paint.setAlpha(alpha);
            box.set(0, 0, w, h);
            cv.drawRoundRect(box, h / 2f, h / 2f, paint);
            float pad = h * 0.125f, r = h / 2f - pad;
            paint.setColor(Palette.map(on ? KNOB_ON : TITLE));
            paint.setAlpha(alpha);
            cv.drawCircle(on ? w - pad - r : pad + r, h / 2f, r, paint);
        }
    }

    /**
     * Onglet de l'en-tête, aussi large que son texte (premier enfant) ; le trait de sélection (MATCH_PARENT) prend
     * cette largeur. Dans un simple FrameLayout à la taille de son contenu, ce trait, mesuré avec toute la place
     * restante, élargissait l'onglet à tout l'en-tête : l'onglet DAB+ s'étalait jusqu'au bord droit et poussait
     * l'onglet FM et le bouton Fermer hors de l'écran (voiture du propriétaire, 18/12, depuis la bêta 15).
     */
    static final class TabBox extends FrameLayout {
        TabBox(Context c) { super(c); }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            View label = getChildAt(0);
            if (label == null || MeasureSpec.getMode(widthSpec) == MeasureSpec.EXACTLY) {
                super.onMeasure(widthSpec, heightSpec);
                return;
            }
            measureChildWithMargins(label, widthSpec, 0, heightSpec, 0);
            MarginLayoutParams lp = (MarginLayoutParams) label.getLayoutParams();
            int w = label.getMeasuredWidth() + lp.leftMargin + lp.rightMargin + getPaddingLeft() + getPaddingRight();
            if (MeasureSpec.getMode(widthSpec) == MeasureSpec.AT_MOST) w = Math.min(w, MeasureSpec.getSize(widthSpec));
            super.onMeasure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), heightSpec);
        }
    }

    /** Croix du bouton fermer : deux traits de 24 dp sur 56, épaisseur 3 dp. */
    static final class Cross extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Cross(Context c) { super(c); }

        @Override protected void onDraw(Canvas cv) {
            float s = Math.min(getWidth(), getHeight()) * 0.152f, cx = getWidth() / 2f, cy = getHeight() / 2f;
            paint.setColor(Palette.map(TEXT));
            paint.setStrokeWidth(Math.max(2f, getHeight() * 3f / 56f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            cv.drawLine(cx - s, cy - s, cx + s, cy + s, paint);
            cv.drawLine(cx - s, cy + s, cx + s, cy - s, paint);
        }
    }
}
