package app.mg4dash.radiodash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.view.View;

import org.junit.Test;

/**
 * Barres SAIC sur les fenêtres de la radio (MG4Radio #29, SWI68 R67) : la page de réglages prenait le focus sans les
 * drapeaux du plein écran. La barre latérale et le bandeau revenaient, la page partait à droite hors de l'écran et
 * sous le bandeau avec son bouton Fermer, et on n'en sortait que par la touche Accueil.
 */
public class SaicBarsTest {
    private static final String DASH = "helper/src/app/mg4dash/radiodash/RadioDash.java";
    private static final String PAGE = "helper/src/app/mg4dash/radiodash/RdsPage.java";

    /** Barres cachées (glisser depuis le bord pour les revoir) et mise en page dans le repère de tout l'écran. */
    @Test public void barsHiddenAndLaidOutOnTheWholeScreen() {
        int f = RadioDash.BARS_HIDDEN;
        for (int bit : new int[]{View.SYSTEM_UI_FLAG_FULLSCREEN, View.SYSTEM_UI_FLAG_HIDE_NAVIGATION,
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY, View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN,
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION, View.SYSTEM_UI_FLAG_LAYOUT_STABLE}) {
            assertEquals(Integer.toHexString(bit), bit, f & bit);
        }
        // Les mêmes que Fullscreen.HIDDEN de MG4Dash, rien de plus
        assertEquals(0x1706, f);
    }

    /** L'écran de la radio et chacune de ses fenêtres prennent ces drapeaux, posés avant que la fenêtre s'affiche. */
    @Test public void everyRadioDialogGetsThemBeforeItShows() {
        String s = Repo.read(Repo.file(DASH));
        String create = method(s, "public static void onCreate(Activity a) {");
        int full = create.indexOf("fullscreen(a);"), watch = create.indexOf("watchDialogs(a);");
        assertTrue(create, full >= 0 && watch > full);
        assertTrue(method(s, "private static void fullscreen(final Activity a) {").contains("final int flags = BARS_HIDDEN;"));

        String w = method(s, "private static void watchDialogs(Activity a) {");
        assertTrue(w.contains("a.getFragmentManager().registerFragmentLifecycleCallbacks("));
        assertTrue("fragments imbriqués compris", w.contains("}, true);"));
        // Après onActivityCreated (contenu posé), avant onStart où DialogFragment affiche la fenêtre ; puis à chaque reprise
        assertTrue(w.contains("public void onFragmentActivityCreated("));
        assertTrue(w.contains("public void onFragmentResumed("));
        assertFalse("onStart a déjà affiché la fenêtre", w.contains("onFragmentStarted"));
        // Sans focus avant l'affichage, focus rendu une fois affichée : la barre SAIC ne clignote plus (MG4Radio #30)
        assertEquals(1, count(w, "if (f instanceof android.app.DialogFragment) beforeShow(((android.app.DialogFragment) f).getDialog());"));
        assertEquals(1, count(w, "if (f instanceof android.app.DialogFragment) afterShow(((android.app.DialogFragment) f).getDialog());"));
        String before = method(s, "static void beforeShow(android.app.Dialog d) {");
        assertTrue(before.contains("addFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)"));
        assertTrue(before.contains("hideBars(d);"));
        String after = method(s, "static void afterShow(android.app.Dialog d) {");
        int hb = after.indexOf("hideBars(d);"), cf = after.indexOf("clearFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)");
        assertTrue("drapeaux posés avant de rendre le focus", hb >= 0 && cf > hb);
        // Les fenêtres de Radio Dash elles-mêmes (soft reset à faire) font pareil
        String ask = Repo.read(Repo.file(PAGE));
        int bs = ask.indexOf("RadioDash.beforeShow(d);"), sh = ask.indexOf("d.show();", bs), as = ask.indexOf("RadioDash.afterShow(d);", sh);
        assertTrue(bs > 0 && sh > bs && as > sh);

        String h = method(s, "static void hideBars(android.app.Dialog d) {");
        assertTrue(h.contains("decor.setSystemUiVisibility(BARS_HIDDEN);"));
        assertTrue("remis quand la fenêtre reprend le focus", h.contains("addOnWindowFocusChangeListener("));
        assertTrue("remis après un retour des barres", h.contains("setOnSystemUiVisibilityChangeListener("));
        assertTrue("écouteurs posés une seule fois", h.contains("if (decor.getTag(BARS_KEY) != null) return;"));
        assertTrue("jamais d'exception vers la radio", h.contains("} catch (Throwable t) {"));

        // La page de réglages les remet en se posant, avant de placer sa fenêtre
        String r = method(Repo.read(Repo.file(PAGE)), "public static void onResume(android.app.DialogFragment f) {");
        int hide = r.indexOf("RadioDash.hideBars(d);"), place = r.indexOf("place(a, d.getWindow(), true);");
        assertTrue(r, hide > 0 && place > hide);
    }

    // ── Outils ───────────────────────────────────────────────────────────────

    /** Corps d'une méthode, de sa signature à l'accolade fermante de même retrait (4 espaces). */
    private static String method(String src, String signature) {
        String s = src.replace("\r\n", "\n");
        int start = s.indexOf(signature);
        assertTrue(signature + " absente", start >= 0);
        int end = s.indexOf("\n    }\n", start);
        assertTrue(signature + " sans fin", end > start);
        return s.substring(start, end);
    }

    private static int count(String s, String part) {
        int n = 0;
        for (int i = s.indexOf(part); i >= 0; i = s.indexOf(part, i + part.length())) n++;
        return n;
    }
}
