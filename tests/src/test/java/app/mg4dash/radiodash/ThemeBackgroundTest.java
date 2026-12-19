package app.mg4dash.radiodash;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * 19/12 : un changement de thème par les phares recréait la radio restée en arrière-plan, qui relançait la station
 * et prenait le focus audio (Android Auto perdait le son). La radio n'est recréée que quand elle est à l'écran.
 */
public class ThemeBackgroundTest {
    @Test public void themeChangeNeverRecreatesTheRadioInBackground() {
        String r = Repo.read(Repo.file("helper/src/app/mg4dash/radiodash/RadioDash.java"));
        int i = r.indexOf("private static void watchTheme(");
        String watch = r.substring(i, r.indexOf("\n    }\n", i));
        assertTrue(watch.contains("if (resumed) a.recreate(); else themePending = true;"));
        assertFalse(watch.contains("Palette.load(a)) a.recreate()"));
        int j = r.indexOf("public static void onResume(Activity a)");
        String resume = r.substring(j, r.indexOf("\n    }\n", j));
        assertTrue(resume.contains("Palette.load(a) | themePending"));
        assertTrue(resume.contains("themePending = false;"));
        // Le rafraîchissement ne tourne qu'à l'écran : il peut recréer
        assertTrue(r.contains("if (a == null || !resumed) return;"));
    }
}
