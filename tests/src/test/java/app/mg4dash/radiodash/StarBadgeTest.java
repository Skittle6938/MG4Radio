package app.mg4dash.radiodash;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Étoile de favori (19/12) : le même carré neutre dans les cases et dans le lecteur, seule l'étoile change. */
public class StarBadgeTest {
    @Test public void badgeIsNeutralWhateverTheFavourite() {
        String p = Repo.read(Repo.file("helper/src/app/mg4dash/radiodash/Palette.java"));
        int i = p.indexOf("GradientDrawable starBadge(");
        String body = p.substring(i, p.indexOf("\n    }", i));
        assertFalse(body.contains("starColor()"));
        assertTrue(body.contains("g.setColor(STAR_OFF_FILL);"));
        // Badge du lecteur reposé quand son fond a été remplacé (FM, thème clair, première ouverture)
        assertTrue(p.contains("iv.getBackground() != badge"));
        String r = Repo.read(Repo.file("helper/src/app/mg4dash/radiodash/RadioDash.java"));
        assertTrue(r.contains("on ? \"★\" : \"☆\""));
    }
}
