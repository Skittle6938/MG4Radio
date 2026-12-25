package app.mg4dash.radiodash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.junit.Test;

/**
 * Page de réglages de la radio au style de MG4Dash (RdsPage, beta 15) : posée sur la fenêtre de réglages d'origine
 * (RadioRDSSettingsDialog) par le smali de dash/, elle reprend ses interrupteurs et ses boutons par leur nom.
 */
public class RdsPageTest {
    private static final String OVERLAY = "dash/smali/com/saicmotor/radio/view/dialog/RadioRDSSettingsDialog.smali";
    private static final String HOOK =
            "invoke-static {p0}, Lapp/mg4dash/radiodash/RdsPage;->onResume(Landroid/app/DialogFragment;)V";
    private static final String PAGE = "helper/src/app/mg4dash/radiodash/RdsPage.java";

    /**
     * L'en-tête tient dans la page : chaque onglet est aussi large que son texte (TabBox), et son trait de sélection
     * en prend la largeur. Dans un simple FrameLayout, ce trait en MATCH_PARENT élargissait le premier onglet à toute
     * la place restante : l'onglet FM et le bouton Fermer sortaient de l'écran (18/12, voiture du propriétaire).
     */
    @Test public void eachTabIsAsWideAsItsNameSoTheCloseButtonStaysOnScreen() {
        String s = Repo.read(Repo.file(PAGE)).replace("\r\n", "\n");
        assertTrue(s.contains("FrameLayout tab = new TabBox(c);"));
        assertFalse("onglet en simple FrameLayout", s.contains("FrameLayout tab = new FrameLayout(c);"));
        int box = s.indexOf("static final class TabBox extends FrameLayout {");
        assertTrue("TabBox absente", box >= 0);
        String m = s.substring(box, s.indexOf("\n    }\n", box));
        // Largeur mesurée sur le texte seul, puis imposée à l'onglet (le trait la suit)
        assertTrue(m, m.contains("measureChildWithMargins(label, widthSpec, 0, heightSpec, 0);"));
        assertTrue(m, m.contains("super.onMeasure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), heightSpec);"));
        // Le texte est bien le premier enfant de l'onglet, le trait le second
        int tab = s.indexOf("FrameLayout tab = new TabBox(c);");
        int text = s.indexOf("tab.addView(tt, tlp);", tab), mark = s.indexOf("tab.addView(mark, mlp);", tab);
        assertTrue(text > tab && mark > text);
        // Le bouton Fermer garde sa place fixe au bout de l'en-tête, après le bandeau d'onglets défilant (weight 1)
        int scroll = s.indexOf("android.widget.HorizontalScrollView tabScroll = new android.widget.HorizontalScrollView(c);");
        int close = s.indexOf("head.addView(closeB, new LinearLayout.LayoutParams(dp(c, 56), dp(c, 56)));");
        assertTrue(scroll > 0 && s.contains("new LinearLayout.LayoutParams(0, -1, 1f);") && close > scroll);
    }

    /** L'appel vient après le placement de la fenêtre par la radio (setDialogWindow), à chaque retour sur la fenêtre. */
    @Test public void hookRunsAtTheEndOfTheStockOnResume() {
        String s = Repo.read(Repo.file(OVERLAY)).replace("\r\n", "\n");
        assertTrue(s.startsWith(".class public Lcom/saicmotor/radio/view/dialog/RadioRDSSettingsDialog;\n"
                + ".super Landroid/app/DialogFragment;\n"));
        int start = s.indexOf(".method public onResume()V");
        assertTrue("onResume absent", start >= 0);
        String m = s.substring(start, s.indexOf(".end method", start));
        int bg = m.indexOf("->setDialogBackground()V"), win = m.indexOf("->setDialogWindow()V");
        int hook = m.indexOf(HOOK), ret = m.indexOf("return-void");
        assertTrue(m, bg > 0 && win > bg && hook > win && ret > hook);
        // Le reste de la fenêtre d'origine est là : ses interrupteurs, ses boutons, sa page
        for (String kept : new String[]{".method public onSwitchViewClicked(Lcom/saicmotor/radio/view/widget/CustomSwitchView;Z)V",
                ".method public onClick(Landroid/view/View;)V", ".method private initView()V", ".method private initData()V",
                ".method public disMissDialog()V", "const p3, 0x7f0b0055"}) {
            assertTrue(kept, s.contains(kept));
        }
        int calls = 0;
        for (File f : Repo.files("dash/smali", ".smali")) calls += count(Repo.read(f), "Lapp/mg4dash/radiodash/RdsPage;");
        assertEquals("un seul appel à RdsPage dans le smali", 1, calls);
    }

    /** Chaque vue et chaque texte de la radio que la page prend par son nom existe dans la radio d'origine. */
    @Test public void everyRadioViewNamedByThePageExistsInTheStockRadio() throws Exception {
        String src = Repo.read(Repo.file(PAGE));
        Set<String> names = new TreeSet<>();
        Matcher m = Pattern.compile("\"((?:tv|ll|btn|dab|fm)_[a-z_]*[a-z])\"").matcher(src);
        while (m.find()) names.add(m.group(1));
        Matcher arr = Pattern.compile("String\\[\\]\\[\\] names = \\{(.*?)\\};", Pattern.DOTALL).matcher(src);
        assertTrue("liste des annonces DAB+ introuvable", arr.find());
        Matcher q = Pattern.compile("\\{\"([a-z_]+)\", ").matcher(arr.group(1));
        int announcements = 0;
        while (q.find()) {
            names.add("tv_dab_" + q.group(1));
            names.add("dab_" + q.group(1) + "_swich");
            announcements++;
        }
        assertEquals("les 11 annonces DAB+ de la radio", 11, announcements);
        for (String n : new String[]{"ll_dab_btn_layout", "ll_fm_rds", "btn_cancel", "btn_rds_dist_lo", "btn_rds_dist_dx",
                "dab_service_following_swich", "fm_traffic_announcement_swich",
                "fm_alternative_frequency_swich", "fm_rds_regional_swich"}) {
            assertTrue(n, names.contains(n));
        }
        byte[] arsc = stockResources();
        for (String n : names) assertTrue(n + " absent de la radio d'origine", inKeyPool(arsc, n));
        assertFalse(inKeyPool(arsc, "dab_news_switch"));
    }

    /** MG4Radio #32 : libellés clairs, bouton i assez grand, FM sur toute la largeur, Local / Distant bien nommé. */
    @Test public void settingsAreExplained() {
        String src = Repo.read(Repo.file(PAGE));
        String w = src.substring(src.indexOf("static View withInfo("));
        assertTrue("rond de 48 dp", w.contains("new FrameLayout.LayoutParams(dp(c, 48), dp(c, 48), Gravity.CENTER)"));
        assertTrue("zone d'appui de 64 dp", w.contains("new LinearLayout.LayoutParams(dp(c, 64), dp(c, 64))"));
        assertTrue("l'explication s'ouvre dans la fenêtre de la page", w.contains("tell((Activity) c, String.valueOf(title), String.valueOf(info))"));
        for (int i : new int[]{22, 29, 40, 43, 46, 48, 50}) assertTrue("explication " + i, src.contains("tr(" + i + ")"));
        assertTrue("Local / Distant n'est pas l'EON", src.contains("new CharSequence[]{tr(51), tr(52)}).info(String.format(tr(50), was))"));
        assertTrue("FM en deux panneaux", src.contains("else fm.right.add(rds);"));
        for (String[] row : Texts.I18N) assertTrue(row[0], row[50 + 1].contains("%s"));
    }

    /** Un appui fait ce que fait celui de la radio : onSwitchViewClicked de la fenêtre, avec l'interrupteur et son état. */
    @Test public void aTapGoesThroughTheRadiosOwnHandler() throws Exception {
        FakeDialog d = new FakeDialog();
        FakeSwitch sw = new FakeSwitch();
        RdsPage.clicked(d, sw, true);
        assertSame(sw, d.sw);
        assertTrue(d.on);
        RdsPage.clicked(d, sw, false);
        assertFalse(d.on);
        assertEquals(2, d.calls);
    }

    @Test public void noHandlerIsReportedNotIgnored() throws Exception {
        try {
            RdsPage.clicked(new Object(), new FakeSwitch(), true);
            fail("sans onSwitchViewClicked, l'appui doit échouer (l'interrupteur est remis)");
        } catch (NoSuchMethodException expected) {
            // l'interrupteur de la radio est remis dans son état (RdsPage.addSwitch)
        }
        OtherDialog o = new OtherDialog();
        try {
            RdsPage.clicked(o, new FakeSwitch(), true);
            fail("un onSwitchViewClicked pour une autre sorte de vue ne convient pas");
        } catch (NoSuchMethodException expected) {
            assertEquals(0, o.calls);
        }
    }

    /** Le dock reste utilisable : pas de voile, les appuis hors de la page vont à la radio et ferment la page. */
    @Test public void theDockStaysUsableAndClosesThePage() {
        String src = Repo.read(Repo.file(PAGE));
        assertTrue(src.contains("lp.dimAmount = 0f;"));
        assertTrue(src.contains("& ~WindowManager.LayoutParams.FLAG_DIM_BEHIND"));
        assertTrue(src.contains("WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL"));
        assertTrue(src.contains("WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH"));
        assertTrue(src.contains("d.setCanceledOnTouchOutside(true);"));
        // Si quoi que ce soit échoue, la page d'origine est remise
        assertTrue(src.contains("if (stock != null) stock.setVisibility(View.VISIBLE);"));
    }

    /**
     * Radio d'origine : sur les anciens firmwares seulement, avec le pont pour seul réglage (la reprise de la main est
     * retirée en 1.6.5 bêta 20), et pas d'onglet vide.
     */
    @Test public void stockRadioTabOnlyOnOldFirmwaresWithTheBridgeOnly() {
        String src = Repo.read(Repo.file(PAGE));
        assertTrue(src.contains("if (Focus.legacy(a)) {"));
        assertTrue(src.contains("if (bridge != BridgeInstall.ST_NONE) addBridge(a, take, bridge);"));
        assertTrue(src.contains("if (!take.rows.isEmpty()) tabs.add(orig);"));
        assertTrue(src.contains("state == BridgeInstall.ST_BLOCKED ? tr(BridgeInstall.T_BLOCKED)"));
        assertFalse(src.contains("radiodash_stock_takeover"));
        assertFalse(src.contains("tr(24)"));
        assertFalse(src.contains("tr(25)"));
    }

    /** Textes de la maquette validée le 15/12, dans toutes les langues. */
    @Test public void pageTextsAreTheMockupsAndTranslated() {
        String[] fr = {"Réglages de la radio", "Bascule automatique", "Passer en FM quand le DAB+ ne passe plus",
                "Même station en FM après 4 s sans son, retour en DAB+ dès qu'il repasse."};
        for (int i = 0; i < fr.length; i++) assertEquals(fr[i], Texts.tr(Locale.FRENCH, 19 + i));
        assertEquals("Suivi de service", Texts.tr(Locale.FRENCH, 27));
        assertEquals("Annonces DAB+", Texts.tr(Locale.FRENCH, 28));
        assertEquals("La radio passe sur ces annonces quand la station en diffuse.", Texts.tr(Locale.FRENCH, 29));
        assertEquals("Radio settings", Texts.tr(Locale.ENGLISH, 19));
        assertEquals("Radio Dash is designed to run with MG4Dash.", Texts.tr(Locale.ENGLISH, 26));
        for (int i = 19; i <= 29; i++) {
            assertNotNull(Texts.tr(Locale.GERMAN, i));
            assertNotEquals("texte " + i, Texts.tr(Locale.ENGLISH, i), Texts.tr(Locale.FRENCH, i));
        }
    }

    /** #36 : onglet Apparence avec choix Auto / Simple / Complet, Auto / Doux / Classique, Thème et 24 pastilles. */
    @Test public void appearanceTabControlsLayoutAndStyleOverrides() {
        String src = Repo.read(Repo.file(PAGE));
        assertTrue(src.contains("static final int TAB_DAB = 0, TAB_FM = 1, TAB_STOCK = 2, TAB_CLUSTER = 3, TAB_APPEARANCE = 4;"));
        assertTrue(src.contains("Palette.layoutOverride(a)"));
        assertTrue(src.contains("Palette.setLayoutOverride(a, i)"));
        assertTrue(src.contains("Palette.styleOverride(a)"));
        assertTrue(src.contains("Palette.setStyleOverride(a, i)"));
        assertTrue(src.contains("Palette.lightOverride(a)"));
        assertTrue(src.contains("Palette.setLightOverride(a, i)"));
        assertTrue(src.contains("Palette.bgOverride(a)"));
        assertTrue(src.contains("Palette.setBgOverride(a, i)"));
        assertTrue(src.contains("Palette.accOverride(a)"));
        assertTrue(src.contains("Palette.setAccOverride(a, i)"));
        assertTrue(src.contains("Palette.backgroundSwatches()"));
        assertTrue(src.contains("Palette.accentSwatches()"));
        assertTrue(src.contains("applyAppearance(a, dialog,"));
        assertTrue(src.contains("RadioDash.requestRecreate(a);"));
        assertTrue(src.contains("layoutPanel.intro = tr(96);"));
        assertTrue(src.contains("layoutPanel.info = tr(82);"));
        assertTrue(src.contains("stylePanel.info = tr(89);"));
        assertTrue(src.contains("themePanel.info = tr(93);"));
        assertTrue(src.contains("bgPanel.info = tr(97);"));
        assertTrue(src.contains("accPanel.info = tr(97);"));
        assertTrue(src.contains("scroll.setScrollbarFadingEnabled(false);"));
        assertTrue(src.contains("isChangingConfigurations()"));
        assertTrue(src.contains("refresh(page);"));
        assertFalse("after.run() ignoré avant addView", src.replace("\r\n", "\n").contains("show(page, tabs, sel, bodyViews, tabTexts, marks);\n        after.run();"));
        assertTrue(src.contains("titles.addView(title, new LinearLayout.LayoutParams(-2, -2));"));
        assertFalse(src.contains("pendingTab"));
        assertEquals("Apparence", Texts.tr(Locale.FRENCH, 80));
        assertEquals("Appearance", Texts.tr(Locale.ENGLISH, 80));
        assertEquals("Thème", Texts.tr(Locale.FRENCH, 90));
        assertEquals("Theme", Texts.tr(Locale.ENGLISH, 90));
        assertEquals("Fond", Texts.tr(Locale.FRENCH, 94));
        assertEquals("Background", Texts.tr(Locale.ENGLISH, 94));
        assertEquals("Boutons", Texts.tr(Locale.FRENCH, 95));
        assertEquals("Buttons", Texts.tr(Locale.ENGLISH, 95));
        assertEquals("Auto = lié à MG4Dash", Texts.tr(Locale.FRENCH, 96));
        assertEquals("Auto = follows MG4Dash", Texts.tr(Locale.ENGLISH, 96));
        assertTrue(Texts.tr(Locale.FRENCH, 97).contains("MG4Dash"));
        assertTrue(Texts.tr(Locale.ENGLISH, 97).contains("MG4Dash"));
    }

    // ── Outils ───────────────────────────────────────────────────────────────

    public static final class FakeSwitch {}

    public static final class FakeDialog {
        Object sw;
        boolean on;
        int calls;

        public void onSwitchViewClicked(FakeSwitch s, boolean on) { this.sw = s; this.on = on; calls++; }
    }

    public static final class OtherDialog {
        int calls;

        public void onSwitchViewClicked(String s, boolean on) { calls++; }
    }

    private static int count(String s, String part) {
        int n = 0;
        for (int i = s.indexOf(part); i >= 0; i = s.indexOf(part, i + part.length())) n++;
        return n;
    }

    /** resources.arsc de la radio d'origine (celle que la construction décode et complète). */
    private static byte[] stockResources() throws Exception {
        try (ZipFile z = new ZipFile(Repo.file("apk/Radio_patched_signed.apk"))) {
            ZipEntry e = z.getEntry("resources.arsc");
            assertNotNull(e);
            try (InputStream in = z.getInputStream(e)) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[65536];
                for (int r; (r = in.read(buf)) > 0; ) out.write(buf, 0, r);
                return out.toByteArray();
            }
        }
    }

    /** Un nom de ressource de la table des clés (UTF-8 : longueur en caractères, longueur en octets, octets, 0). */
    private static boolean inKeyPool(byte[] arsc, String name) {
        byte[] b = name.getBytes(StandardCharsets.UTF_8);
        if (b.length >= 128) throw new IllegalArgumentException(name);
        byte[] pat = new byte[b.length + 3];
        pat[0] = (byte) name.length();
        pat[1] = (byte) b.length;
        System.arraycopy(b, 0, pat, 2, b.length);
        outer:
        for (int i = 0; i + pat.length <= arsc.length; i++) {
            for (int j = 0; j < pat.length; j++) if (arsc[i + j] != pat[j]) continue outer;
            return true;
        }
        return false;
    }
}
