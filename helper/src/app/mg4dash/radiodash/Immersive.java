package app.mg4dash.radiodash;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

/**
 * Lecteur « Immersif » (réglage « Lecteur de l'accueil » de MG4Dash, partagé avec l'accueil) : comme
 * le lecteur d'Android Auto, l'image de la station couvre tout le panneau, prolongée par la couleur de
 * son bord ; textes en blanc par-dessus, bouton lecture en pilule à la couleur vive de l'image et icônes
 * précédent / suivant blanches, placés et dimensionnés comme sur le widget média de MG4Dash (MG4Radio #25).
 * Les vues d'origine (et leurs identifiants) restent en place : on pose seulement l'image derrière le panneau
 * et on change leurs fonds.
 */
final class Immersive {
    /** Image du lecteur posée derrière le panneau : Palette.recolor ne la touche pas (ses couleurs viennent de l'image). */
    static final String TAG_HOLDER = "rd_imm";
    private static Bitmap lastArt;
    private static boolean painted;
    private static int accent = 0xFF2979FF, artAccent = 0xFF2979FF, edge = 0xFF1C2230;

    private Immersive() {}

    /**
     * Lecteur FM (MG4Dash #210) : avec un logo de station, la même présentation que le DAB+ (le logo derrière tout
     * le panneau, textes blancs, boutons à sa couleur) ; sans logo, l'écran FM habituel est remis.
     */
    static void applyFm(Activity a, View artView, Bitmap logo) {
        if (artView == null) return;
        View frame = (View) artView.getParent();
        if (!(frame.getParent() instanceof ViewGroup) || !(frame.getParent().getParent() instanceof ViewGroup)) return;
        ViewGroup panel = (ViewGroup) frame.getParent().getParent();
        if (!(panel.getParent() instanceof RelativeLayout)) return;
        RelativeLayout container = (RelativeLayout) panel.getParent();
        View holder = container.findViewWithTag(TAG_HOLDER);
        if (logo == null) {
            if (holder == null) return;
            container.removeView(holder);
            lastArt = null; painted = false;
            int bg = a.getResources().getIdentifier("rd_bg_panel", "drawable", a.getPackageName());
            if (bg != 0) panel.setBackgroundResource(bg);
            fmTexts(panel);
            int btn = a.getResources().getIdentifier("rd_bg_button", "drawable", a.getPackageName());
            for (String n : new String[]{"btn_radio_autostart", "btn_dab_rds_setting"}) {
                View v = find(panel, n);
                if (v == null || v.getTag(GLASS) == null) continue;
                v.setTag(GLASS, null);
                if (btn != 0) v.setBackgroundResource(btn);
            }
            styleFmButtons(a, panel);
            return;
        }
        apply(a, artView, opaque(logo), true);
    }

    /** Couleurs d'origine des textes du lecteur FM (radio_amfm_fragment), que le thème recolore ensuite. */
    private static void fmTexts(View v) {
        if (v instanceof TextView && !(v instanceof android.widget.Button)) {
            TextView t = (TextView) v;
            String n = name(t);
            t.setShadowLayer(0f, 0f, 0f, 0);
            t.setTextColor(n.equals("tv_radio_channel_name") ? 0xFFFFFFFF
                    : n.equals("tv_radio_type") || n.equals("tv_radio_channel_nowplaying_text") ? 0xFF00D2FF
                    : n.isEmpty() ? 0xFF8A94A6 : 0xFFA0AEC0);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) fmTexts(g.getChildAt(i));
        }
    }

    /**
     * Logo téléchargé posé sur son fond (LogoBack, règle du propriétaire du 14/12/2026) : la couleur de son bord si
     * c'est une plaque (carré ou rectangle plein, de couleur uniforme tout le tour), sinon le fond du thème de Dash,
     * blanc ou presque noir si son bord s'y perd. Refait quand le thème change.
     */
    static Bitmap opaque(Bitmap logo) {
        int theme = themeBack();
        synchronized (opaqued) {
            Object[] known = opaqued.get(logo);
            if (known != null && (Integer) known[0] == theme && !((Bitmap) known[1]).isRecycled()) return (Bitmap) known[1];
        }
        int bg = LogoBack.backing(shapeOf(logo), theme);
        Bitmap out = Bitmap.createBitmap(logo.getWidth(), logo.getHeight(), Bitmap.Config.ARGB_8888);
        out.eraseColor(bg);
        new android.graphics.Canvas(out).drawBitmap(logo, 0, 0, null);
        synchronized (opaqued) {
            opaqued.put(logo, new Object[]{theme, out});
            backOf.put(out, bg);
        }
        return out;
    }
    /**
     * Une version opaque par logo en mémoire (clé faible : elle part avec le logo), avec le fond du thème pour lequel
     * elle a été faite. Le lecteur FM et le lecteur DAB+ en demandent chacun une à chaque rafraîchissement : une seule
     * place les ferait recréer l'image toutes les 2 s.
     */
    private static final java.util.Map<Bitmap, Object[]> opaqued = new java.util.WeakHashMap<>();
    /** Fond de chaque version opaque : c'est aussi la couleur du prolongement à gauche dans le lecteur. */
    private static final java.util.Map<Bitmap, Integer> backOf = new java.util.WeakHashMap<>();
    /** Forme de chaque logo (plaque, points du bord), calculée une fois. */
    private static final java.util.Map<Bitmap, LogoBack.Shape> shapes = new java.util.WeakHashMap<>();

    private static LogoBack.Shape shapeOf(Bitmap logo) {
        synchronized (shapes) {
            LogoBack.Shape s = shapes.get(logo);
            if (s != null) return s;
        }
        int w = logo.getWidth(), h = logo.getHeight();
        int[] px = new int[w * h];
        logo.getPixels(px, 0, w, 0, 0, w, h);
        LogoBack.Shape s = LogoBack.shape(px, w, h);
        synchronized (shapes) { shapes.put(logo, s); }
        return s;
    }

    /** Fond du thème de Dash sous un logo : la couleur de panneau du thème choisi (clair ou sombre). */
    static int themeBack() { return 0xFF000000 | Palette.map(0xFF12161F); }

    /** Couleur du prolongement à gauche : le fond d'un logo, sinon la couleur moyenne du bord gauche de l'image. */
    private static int edgeOf(Bitmap art, Bitmap shown) {
        synchronized (opaqued) {
            Integer bg = backOf.get(art);
            if (bg != null) return bg;
        }
        return edgeColor(shown);
    }

    /** Luminosité (0 à 255) d'une couleur. */
    static int luma(int color) {
        return (((color >> 16) & 0xFF) * 30 + ((color >> 8) & 0xFF) * 59 + (color & 0xFF) * 11) / 100;
    }

    /** Au-dessus de LIGHT_POINT un point est clair (blanc, jaune vif), sous DARK_POINT il est sombre (noir, bleu nuit). */
    static final int LIGHT_POINT = 200, DARK_POINT = 60;

    /**
     * Ce qu'il faut savoir d'un logo pour lui choisir un fond, gardé avec lui : part des points opaques clairs et
     * part des points sombres (en millièmes), 1 si le logo est plein (moins de CLEAR_SHARE % de transparence dans
     * son cadre : il porte déjà son fond), et sa luminosité moyenne (-1 s'il n'a aucun point opaque).
     */
    static int[] shades(Bitmap logo) {
        synchronized (shadesOf) {
            int[] known = shadesOf.get(logo);
            if (known != null) return known;
        }
        int w = logo.getWidth(), h = logo.getHeight(), step = Math.max(1, Math.max(w, h) / 40);
        int[] lumas = new int[((w + step - 1) / step) * ((h + step - 1) / step)];
        int cols = (w + step - 1) / step, k = 0;
        for (int y = 0; y < h; y += step) for (int x = 0; x < w; x += step) {
            int c = logo.getPixel(x, y);
            lumas[k++] = (c >>> 24) < 128 ? -1 : luma(c);
        }
        int[] out = shades(lumas, cols);
        synchronized (shadesOf) { shadesOf.put(logo, out); }
        return out;
    }
    private static final java.util.Map<Bitmap, int[]> shadesOf = new java.util.WeakHashMap<>();

    /**
     * Sous cette part (en %) de points transparents dans son cadre, un logo est plein : des coins arrondis
     * transparents (Voltage, environ 5 %) n'en font pas un logo transparent. Même règle que MG4Dash (12/12/2026) ;
     * les vrais logos transparents en ont 20 % et plus.
     */
    static final int CLEAR_SHARE = 10;

    /** Même calcul sur une grille de luminosités (-1 = point transparent), rangée ligne par ligne. */
    static int[] shades(int[] lumas, int cols) {
        int n = 0, light = 0, dark = 0, x0 = Integer.MAX_VALUE, x1 = -1, y0 = Integer.MAX_VALUE, y1 = -1;
        long sum = 0;
        for (int i = 0; i < lumas.length; i++) {
            int l = lumas[i];
            if (l < 0) continue;
            n++; sum += l;
            if (l >= LIGHT_POINT) light++; else if (l < DARK_POINT) dark++;
            int x = i % cols, y = i / cols;
            x0 = Math.min(x0, x); x1 = Math.max(x1, x); y0 = Math.min(y0, y); y1 = Math.max(y1, y);
        }
        if (n == 0) return new int[]{0, 0, 0, -1};
        int box = (x1 - x0 + 1) * (y1 - y0 + 1);
        return new int[]{light * 1000 / n, dark * 1000 / n, (box - n) * 100 < box * CLEAR_SHARE ? 1 : 0, (int) (sum / n)};
    }

    /** Fonds unis d'une case : celui du thème sombre et celui du thème clair. */
    static final int CARD_DARK = 0xFF0B0E14, CARD_LIGHT = 0xFFFFFFFF;
    /** À partir de cette part (en millièmes) de points clairs, ou sombres, un logo se perdrait sur un fond du même ton. */
    static final int LOST_SHARE = 150;

    /**
     * Fond uni posé sous un logo téléchargé dans une case (FM comme DAB+) : celui du thème, blanc en clair et presque
     * noir en sombre, sauf si le logo s'y perdrait. Un logo blanc (franceinfo) reste donc sur fond sombre en thème
     * clair, un logo noir sur fond blanc en thème sombre. Un logo plein porte déjà son fond : celui du thème.
     */
    static int tileBacking(int lightShare, int darkShare, boolean filled, boolean lightTheme) {
        if (filled) return lightTheme ? CARD_LIGHT : CARD_DARK;
        if (lightTheme) return lightShare >= LOST_SHARE && lightShare >= darkShare ? CARD_DARK : CARD_LIGHT;
        return darkShare >= LOST_SHARE && darkShare > lightShare ? CARD_LIGHT : CARD_DARK;
    }

    static int tileBacking(Bitmap logo, boolean lightTheme) {
        int[] s = shades(logo);
        return tileBacking(s[0], s[1], s[2] == 1, lightTheme);
    }

    /** Appelé à chaque rafraîchissement, après la recoloration du thème. */
    static void apply(Activity a, View artView, Bitmap art) { apply(a, artView, art, false); }

    private static void apply(Activity a, View artView, Bitmap art, boolean fm) {
        if (!Palette.immersiveDab() || artView == null) return;
        if (art != null && !fm && !onBacking(art) && isBlank(art)) art = null;   // image toute noire : comme sans image (jamais un logo)
        View frame = (View) artView.getParent();
        if (!(frame.getParent() instanceof ViewGroup)) return;
        ViewGroup row = (ViewGroup) frame.getParent();
        if (!(row.getParent() instanceof ViewGroup)) return;
        ViewGroup panel = (ViewGroup) row.getParent();
        if (!(panel.getParent() instanceof RelativeLayout)) return;
        RelativeLayout container = (RelativeLayout) panel.getParent();
        // DAB+ : toujours ; FM : seulement avec le logo de la station (applyFm), sinon cadran et fréquence habituels
        if (!fm && find(panel, "ll_dab_info") == null) return;
        frame.setVisibility(View.GONE);
        panel.setBackground(null);
        // Panneau (boutons compris) remonté comme l'image : même bas que la barre de gauche
        if (!fm && panel.getLayoutParams() instanceof RelativeLayout.LayoutParams) {
            RelativeLayout.LayoutParams pl = (RelativeLayout.LayoutParams) panel.getLayoutParams();
            // Barre MG4Dash en bas : le contenu s'arrête déjà 12 dp au-dessus d'elle, pas de marge en plus
            int bottom = Palette.verticalDock ? dp(a, 12) : 0;
            if (pl.bottomMargin != bottom) { pl.bottomMargin = bottom; panel.setLayoutParams(pl); }
        }
        FrameLayout holder = (FrameLayout) container.findViewWithTag(TAG_HOLDER);
        if (holder == null) {
            holder = new FrameLayout(a);
            holder.setTag(TAG_HOLDER);
            final int r = dp(a, 20);
            holder.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), r); }
            });
            holder.setClipToOutline(true);
            ImageView pic = new ImageView(a);
            pic.setScaleType(ImageView.ScaleType.FIT_END);
            holder.addView(pic, new FrameLayout.LayoutParams(-1, -1));
            View fade = new View(a);
            holder.addView(fade, new FrameLayout.LayoutParams(0, -1, Gravity.START));
            View shade = new View(a);
            shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0x73000000, 0x73000000, 0xD0000000}));   // assez sombre pour lire le texte sur toute image (MG4Radio #19)
            holder.addView(shade, new FrameLayout.LayoutParams(-1, -1));
            final FrameLayout h = holder;
            holder.addOnLayoutChangeListener((v, l, t, rr, b, ol, ot, orr, ob) -> placeFade(h));
            RelativeLayout.LayoutParams hl = new RelativeLayout.LayoutParams(-1, -1);
            hl.bottomMargin = Palette.verticalDock ? dp(a, 12) : 0;   // bas aligné sur la barre de gauche (ou 12 dp au-dessus de celle du bas)
            if (fm && panel.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)   // FM : exactement sous le panneau
                hl.bottomMargin = ((ViewGroup.MarginLayoutParams) panel.getLayoutParams()).bottomMargin;
            container.addView(holder, 0, hl);
            lastArt = null; painted = false;
        }
        if (art != lastArt || !painted) {
            lastArt = art; painted = true;
            ImageView pic = (ImageView) holder.getChildAt(0);
            if (art != null) {
                // Image recadrée à la taille du panneau dans placeFade (rappelé à chaque mise en page)
                pic.setScaleType(ImageView.ScaleType.FIT_END);
                shownFor = 0;
                edge = edgeOf(art, art);
                Integer v = vividColor(art);
                accent = v != null ? v : Palette.accent();
                artAccent = accent;
            } else {
                // Pas d'image pour cette station : fond blanc ou noir selon le thème, icône radio discrète
                int res = a.getResources().getIdentifier("rd_ic_radio", "drawable", a.getPackageName());
                if (res != 0) {
                    Drawable ic = a.getDrawable(res).mutate();
                    ic.setTint(Palette.isLight() ? 0x33000000 : 0x33FFFFFF);
                    pic.setImageDrawable(ic);
                    pic.setScaleType(ImageView.ScaleType.CENTER);
                } else pic.setImageDrawable(null);
                edge = Palette.isLight() ? 0xFFF2F4F8 : 0xFF0B0E14;
                accent = Palette.accent();
                artAccent = accent;
            }
            // Prolongement à gauche : couleur moyenne de la bande de gauche, avec un fondu sur le bord
            holder.setBackgroundColor(edge);
            holder.getChildAt(1).setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{edge, edge & 0x00FFFFFF}));
            placeFade(holder);
        }
        whiteTexts(panel);
        hideBandLabel(panel);
        accent = artAccent;   // la mise en page FM (styleFmButtons) a pu remettre la couleur du thème
        styleButtons(a, panel);
        glassButtons(a, panel);
    }

    /**
     * Boutons posés sur l'image (reprise auto, réglage, liste, étoile) : verre sombre et
     * contenu blanc, en mode clair comme en sombre. Le thème clair les passait en gris clair, illisibles.
     */
    private static void glassButtons(Activity a, View root) {
        // Not the star button: it has its own badge (Palette.tintStars)
        for (String n : new String[]{"btn_radio_autostart", "btn_dab_rds_setting", "btn_dab_search_list", "btn_dab_program"}) {
            View v = find(root, n);
            if (v != null) glass(a, v, n.equals("btn_dab_search_list") ? "radio_btn_search_list" : null);
        }
    }

    /** « ★ Favoris » sur l'image : verre sombre, teinté de la couleur du thème quand le mode Favoris est allumé. */
    static void glass(Activity a, View v, boolean on) {
        if (v.getTag(GLASS) != null && v.getBackground() == v.getTag(GLASS) && Boolean.valueOf(on).equals(v.getTag(GLASS_ON))) {
            if (v instanceof TextView && ((TextView) v).getCurrentTextColor() != IMG_WHITE) ((TextView) v).setTextColor(IMG_WHITE);
            return;
        }
        if (v instanceof TextView) ((TextView) v).setTextColor(IMG_WHITE);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(a, 14));
        int star = Palette.starColor();
        g.setColor(on ? (star & 0x00FFFFFF) | 0x59000000 : 0x73000000);
        g.setStroke(on ? dp(a, 2) : 1, on ? star : GLASS_EDGE);
        v.setBackground(g);
        v.setTag(GLASS, g);
        v.setTag(GLASS_ON, on);
    }
    private static final int GLASS_ON = 0x7f7a0007, ICON_COLOR = 0x7f7a0008;
    /**
     * Blanc des textes et icônes posés sur l'image : presque blanc, pour que la recoloration du thème clair (qui
     * passe le blanc pur en foncé) le laisse tel quel, même quand elle passe juste après.
     */
    static final int IMG_WHITE = 0xFFFEFEFE;

    private static void glass(Activity a, View v, String iconRes) {
        // Contenu blanc à chaque passage : le thème clair le remet en sombre
        if (v instanceof TextView && ((TextView) v).getCurrentTextColor() != IMG_WHITE) ((TextView) v).setTextColor(IMG_WHITE);
        if (v instanceof ImageView && !"ib_dab_favorite".equals(name(v))) ((ImageView) v).setImageTintList(ColorStateList.valueOf(IMG_WHITE));
        if (v.getTag(GLASS) != null && v.getBackground() == v.getTag(GLASS)) return;
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(a, 14));
        g.setColor(0x73000000);
        g.setStroke(1, GLASS_EDGE);
        Drawable bg = g;
        if (iconRes != null) {
            int res = a.getResources().getIdentifier(iconRes, "drawable", a.getPackageName());
            if (res != 0) {
                Drawable ic = a.getDrawable(res).mutate();
                ic.setTint(Color.WHITE);
                LayerDrawable ld = new LayerDrawable(new Drawable[]{g, ic});
                ld.setLayerGravity(1, Gravity.CENTER);
                ld.setLayerSize(1, dp(a, 48), dp(a, 48));
                bg = ld;
            }
        }
        v.setBackground(bg);
        v.setTag(GLASS, bg);
    }

    private static final int GLASS = 0x7f7a0001;
    /**
     * Bord des boutons en verre : blanc à 20 %, presque blanc pour que la recoloration du thème clair (qui passe le blanc
     * pur en foncé) le laisse tel quel.
     */
    static final int GLASS_EDGE = 0x33FEFEFE;

    /**
     * Image calée à droite à la hauteur du panneau, jamais rognée sur les côtés : ses bandes noires du haut
     * et du bas ne sont retirées que tant que l'image agrandie tient dans la largeur du panneau. Le fondu
     * se pose sur son bord gauche, jamais sur un logo (fadeShown).
     */
    private static void placeFade(FrameLayout holder) {
        View fade = holder.getChildAt(1);
        ImageView pic = (ImageView) holder.getChildAt(0);
        int w = holder.getWidth(), h = holder.getHeight();
        Bitmap art = lastArt;
        if (art == null || w == 0 || h == 0) { fade.setVisibility(View.GONE); return; }
        if (shownFor != w * 10000 + h) {
            shownFor = w * 10000 + h;
            Bitmap img = cropBars(art, w, h);
            pic.setImageBitmap(img);
            int edge = edgeOf(art, img);
            holder.setBackgroundColor(edge);
            fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{edge, edge & 0x00FFFFFF}));
        }
        android.graphics.drawable.Drawable d = pic.getDrawable();
        if (d == null || d.getIntrinsicHeight() <= 0) return;
        if (pic.getScaleType() != ImageView.ScaleType.FIT_END) pic.setScaleType(ImageView.ScaleType.FIT_END);
        int imgW = (int) Math.min(w, (long) h * d.getIntrinsicWidth() / d.getIntrinsicHeight());
        final FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) fade.getLayoutParams();
        int fw = imgW * 2 / 5;
        fade.setVisibility(fadeShown(onBacking(art), imgW, w) ? View.VISIBLE : View.GONE);
        if (lp.leftMargin != w - imgW || lp.width != fw) {
            lp.leftMargin = w - imgW; lp.width = fw;
            fade.post(() -> fade.setLayoutParams(lp));
        }
    }
    private static int shownFor = 0;

    /**
     * Fondu sur le bord gauche de l'image : seulement pour une pochette ou une image du diaporama plus étroite que le
     * panneau, pour la fondre dans la couleur de son bord. Un logo est posé sur son fond, qui continue à gauche dans la
     * même couleur : un fondu ne ferait que voiler la gauche du logo lui-même (bande sombre qui partait du bord du logo
     * au lieu du bord de l'image, vue le 15/12/2026 sur les logos qui ne sont pas des plaques).
     */
    static boolean fadeShown(boolean logo, int imgW, int panelW) { return !logo && imgW < panelW; }

    /** Logo posé sur son fond par opaque(), et non pochette ni image du diaporama. */
    private static boolean onBacking(Bitmap art) {
        synchronized (opaqued) { return backOf.containsKey(art); }
    }

    /** « RADIO DAB+ » en haut du panneau : l'onglet DAB le dit déjà, et le panneau carré n'a pas la place. */
    private static void hideBandLabel(View v) {
        if (v instanceof TextView && !(v instanceof android.widget.Button) && v.getId() == View.NO_ID
                && "RADIO DAB+".contentEquals(((TextView) v).getText())) {
            ((TextView) v).setText("");
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) hideBandLabel(g.getChildAt(i));
        }
    }

    private static void whiteTexts(View v) {
        if (v instanceof TextView && !(v instanceof android.widget.Button)) {
            TextView t = (TextView) v;
            // « Non reçue » (indicateur de réception, MG4Radio #22) garde son rouge
            if (t.getCurrentTextColor() != IMG_WHITE && !isAccentText(t) && !"rd_signal_lost".equals(t.getTag())) t.setTextColor(0xFFF2F2F2);
            t.setShadowLayer(8f, 0f, 2f, 0xE6000000);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) whiteTexts(g.getChildAt(i));
        }
    }

    /** Texte « en cours de diffusion » : en blanc, la couleur de l'image le rendait illisible sur elle-même. */
    private static boolean isAccentText(TextView t) {
        String n = name(t);
        if (n.equals("tv_dab_frequency_name") || n.equals("tv_radio_channel_nowplaying_text")) { t.setTextColor(IMG_WHITE); return true; }
        return false;
    }

    /** FM / AM : mêmes boutons de lecture que le DAB, dans la couleur du thème (pas d'image à laquelle l'accorder). */
    static void styleFmButtons(Activity a, View root) {
        // Logo de la station derrière le panneau (applyFm) : les boutons gardent sa couleur, comme en DAB+
        if (root.findViewWithTag(TAG_HOLDER) != null) return;
        accent = Palette.starColor();
        // Pas d'image derrière : ◀ ▶ à la couleur du texte du thème (foncés en mode clair, sinon blancs sur blanc)
        int color = Palette.map(0xFFFFFFFF);
        styleButtons(a, root, color);
        // Roue dentée (réglages RDS) : grise sur fond clair, presque invisible en mode clair
        View gear = find(root, "btn_dab_rds_setting");
        if (gear instanceof ImageView && !Integer.valueOf(color).equals(gear.getTag(ICON_COLOR))) {
            ((ImageView) gear).setImageTintList(ColorStateList.valueOf(color));
            gear.setTag(ICON_COLOR, color);
        }
    }

    private static void styleButtons(Activity a, View root) { styleButtons(a, root, Color.WHITE); }

    /**
     * Mêmes mesures que le widget média de MG4Dash (MediaStyle) : pilule de 160 x 76 dp aux coins de 38 dp, icône
     * de 36 dp en #1A1A1A ; précédent / suivant dans des cases de 80 x 80 dp, icône de 44 dp (MG4Radio #25).
     */
    static final int PILL_W_DP = 160, PILL_H_DP = 76, PILL_RADIUS_DP = 38, SKIP_ICON_DP = 44;

    private static void styleButtons(Activity a, View root, int iconColor) {
        for (String n : new String[]{"btn_dab_previous", "btn_previous"}) icon(a, root, n, "rd_ic_prev", iconColor);
        for (String n : new String[]{"btn_dab_next", "btn_next"}) icon(a, root, n, "rd_ic_next", iconColor);
        for (String n : new String[]{"ib_dab_play_pause", "btn_play_pause"}) {
            View p = find(root, n);
            if (!(p instanceof ImageView)) continue;
            GradientDrawable pill = new GradientDrawable();
            pill.setCornerRadius(dp(a, PILL_RADIUS_DP));
            pill.setColor(accent);
            p.setBackground(pill);
            ((ImageView) p).setImageTintList(ColorStateList.valueOf(0xFF1A1A1A));
            ViewGroup.LayoutParams lp = p.getLayoutParams();
            if (lp.width != dp(a, PILL_W_DP) || lp.height != dp(a, PILL_H_DP)) {
                lp.width = dp(a, PILL_W_DP); lp.height = dp(a, PILL_H_DP); p.setLayoutParams(lp);
            }
        }
    }

    /** Précédent / suivant : l'icône seule, en blanc, sans pavé. */
    private static void icon(Activity a, View root, String name, String iconRes, int color) {
        View b = find(root, name);
        // Le code SAIC remet parfois son fond : on repose l'icône dès qu'elle n'est plus la nôtre
        if (b == null || (b.getTag() instanceof Drawable && b.getBackground() == b.getTag()
                && Integer.valueOf(color).equals(b.getTag(ICON_COLOR)))) return;
        int res = a.getResources().getIdentifier(iconRes, "drawable", a.getPackageName());
        if (res == 0) return;
        Drawable ic = a.getDrawable(res).mutate();
        ic.setTint(color);
        b.setTag(ICON_COLOR, color);
        LayerDrawable ld = new LayerDrawable(new Drawable[]{ic});
        ld.setLayerGravity(0, Gravity.CENTER);
        ld.setLayerSize(0, dp(a, SKIP_ICON_DP), dp(a, SKIP_ICON_DP));
        b.setBackground(ld);
        b.setTag(ld);
    }

    private static View find(View v, String n) {
        if (n.equals(name(v))) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) { View r = find(g.getChildAt(i), n); if (r != null) return r; }
        }
        return null;
    }

    private static String name(View v) {
        return Palette.name(v);
    }

    /** Image presque uniformément noire. */
    static boolean isBlank(Bitmap b) {
        int step = Math.max(1, b.getWidth() / 24), bright = 0, n = 0;
        for (int x = 0; x < b.getWidth(); x += step) for (int y = 0; y < b.getHeight(); y += step) {
            int c = b.getPixel(x, y); n++;
            if (Color.red(c) > 24 || Color.green(c) > 24 || Color.blue(c) > 24) bright++;
        }
        return n > 0 && bright * 50 < n;
    }

    /** Image sans ses bandes noires en haut et en bas (au plus 35 % retirés de chaque côté). */
    static Bitmap cropBars(Bitmap b, int frameW, int frameH) {
        int h = b.getHeight(), w = b.getWidth();
        if (h < 20 || w < 20) return b;
        int max = h * 35 / 100, top = 0, bottom = 0;
        while (top < max && darkRow(b, top)) top++;
        while (bottom < max && darkRow(b, h - 1 - bottom)) bottom++;
        if (top + bottom < h / 20) return b;
        // Pas plus que ce qui garde l'image agrandie dans la largeur du panneau (jamais rognée sur les côtés)
        int minH = (int) (((long) w * frameH + frameW - 1) / frameW);
        int newH = Math.max(h - top - bottom, minH);
        if (newH >= h) return b;
        int cut = h - newH;
        int cutTop = Math.min(top, Math.round(cut * top / (float) (top + bottom)));
        return Bitmap.createBitmap(b, 0, cutTop, w, newH);
    }

    private static boolean darkRow(Bitmap b, int y) {
        int step = Math.max(1, b.getWidth() / 60), n = 0, bright = 0;
        for (int x = 0; x < b.getWidth(); x += step) {
            int c = b.getPixel(x, y); n++;
            if (Color.red(c) > 28 || Color.green(c) > 28 || Color.blue(c) > 28) bright++;
        }
        return bright * 20 <= n;   // au plus 5 % de pixels clairs
    }

    /** Couleur moyenne de la bande gauche de l'image (prolongement quand elle n'a pas le format du panneau). */
    static int edgeColor(Bitmap b) {
        long r = 0, g = 0, bl = 0, n = 0;
        int w = Math.max(1, b.getWidth() / 12);
        for (int x = 0; x < w; x += 2) for (int y = 0; y < b.getHeight(); y += 3) {
            int c = b.getPixel(x, y); r += Color.red(c); g += Color.green(c); bl += Color.blue(c); n++;
        }
        if (n == 0) return 0xFF1C2230;
        return Color.rgb((int) (r / n), (int) (g / n), (int) (bl / n));
    }

    /** Couleur vive dominante : la teinte (par tranches de 30°) qui pèse le plus en saturation × luminosité. */
    static Integer vividColor(Bitmap b) {
        float[] w = new float[12], hsv = new float[3];
        float[][] sum = new float[12][3];
        int step = Math.max(1, b.getWidth() / 80);
        for (int x = 0; x < b.getWidth(); x += step) for (int y = 0; y < b.getHeight(); y += step) {
            Color.colorToHSV(b.getPixel(x, y), hsv);
            if (hsv[1] < 0.35f || hsv[2] < 0.45f) continue;
            int k = ((int) (hsv[0] / 30f)) % 12; float wt = hsv[1] * hsv[2];
            w[k] += wt; sum[k][0] += hsv[0] * wt; sum[k][1] += hsv[1] * wt; sum[k][2] += hsv[2] * wt;
        }
        int best = 0;
        for (int k = 1; k < 12; k++) if (w[k] > w[best]) best = k;
        if (w[best] == 0f) return null;
        return Color.HSVToColor(new float[]{sum[best][0] / w[best], Math.max(0.65f, sum[best][1] / w[best]), Math.max(0.85f, sum[best][2] / w[best])});
    }

    private static int dp(Activity a, int v) { return (int) (v * a.getResources().getDisplayMetrics().density); }
}
