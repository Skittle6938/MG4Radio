package app.mg4dash.radiodash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Noms de stations à l'écran : ceux annoncés tout en capitales sont écrits comme ils s'écrivent, les sigles gardés. */
public class NamesTest {
    @Test public void capitalsAreWrittenAsUsual() {
        String[] names = {
            "CHERIE FM", "Chérie FM", "VIRGIN RADIO", "Virgin Radio", "SKYROCK", "Skyrock", "NOSTALGIE", "Nostalgie",
            "FRANCE INTER", "France Inter", "FRANCE CULTURE", "France Culture", "EUROPE 1", "Europe 1", "EUROPE2", "Europe 2",
            "FUN RADIO", "Fun Radio", "RIRE ET CHANSONS", "Rire & Chansons", "AFRICA RADIO", "Africa Radio", "LATINA", "Latina",
            "RADIO CLASSIQUE", "Radio Classique", "SUD RADIO", "Sud Radio", "GENERATIONS", "Générations", "1LIVE", "1Live",
            "ANTENNE BAYERN", "Antenne Bayern", "RADIO DEEJAY", "Radio Deejay", "LOS 40", "LOS 40", "KISSFM", "KissFM",
        };
        for (int i = 0; i < names.length; i += 2) assertEquals(names[i + 1], Names.pretty(names[i]));
    }

    /** Sigles : trois lettres au plus, ou aucune voyelle. */
    @Test public void acronymsStay() {
        for (String s : new String[]{"NRJ", "RTL", "RTL2", "RMC", "OUI FM", "TSF", "BBC", "SWR3", "WDR 2", "M", "FG", "RFM"})
            assertEquals(s, Names.pretty(s));
        assertEquals("BFM Business", Names.pretty("BFM BUSINESS"));
        assertEquals("TSF Jazz", Names.pretty("TSF JAZZ"));
        assertEquals("NRJ Paris", Names.pretty("NRJ PARIS"));
        assertEquals("Radio FG", Names.pretty("RADIO FG"));
        assertEquals("BBC Radio 4", Names.pretty("BBC RADIO 4"));
    }

    /** Déjà écrit avec des minuscules, ou dans un autre alphabet : jamais touché. */
    @Test public void otherNamesAreLeftAlone() {
        for (String s : new String[]{"franceinfo", "Mouv'", "OÜI fm", "радио", "РАДИО МАЯК", "ΕΡΑ ΣΠΟΡ", "קול ישראל", "102.3", "", "- -"})
            assertEquals(s, Names.pretty(s));
        assertEquals("", Names.pretty(null));
        assertEquals("Skyrock", Names.pretty("  SKYROCK  "));
    }

    /** À l'affichage seulement : favoris, logos et MG4Dash gardent le nom reçu. */
    @Test public void onlyTheScreenUsesThem() {
        int uses = 0;
        for (java.io.File f : Repo.files("helper/src", ".java")) {
            String src = Repo.read(f);
            if (!src.contains("Names.pretty(")) continue;
            uses++;
            assertTrue(f.getName(), f.getName().equals("RadioDash.java") || f.getName().equals("ClusterOverlay.java"));
        }
        assertEquals(2, uses);
        String dash = Repo.read(Repo.file("helper/src/app/mg4dash/radiodash/RadioDash.java"));
        assertFalse(dash.contains("put(Names.pretty"));
    }

    @Test public void initials() {
        assertEquals("AR", Names.initials("Africa Radio"));
        assertEquals("FC", Names.initials("France Culture"));
        assertEquals("N", Names.initials("Nostalgie"));
        assertEquals("E1", Names.initials("Europe 1"));
        assertEquals("BFM", Names.initials("BFM Business"));
        assertEquals("RTL2", Names.initials("RTL2"));
        assertEquals("F", Names.initials("franceinfo"));
        assertEquals("RC", Names.initials("Rire & Chansons"));
        assertEquals("", Names.initials(""));
        assertEquals("", Names.initials(null));
    }

    @Test public void frequencies() {
        assertEquals("102.3", Names.frequency(102300, false));
        assertEquals("87.5", Names.frequency(87500, false));
        assertEquals("102.35", Names.frequency(102350, false));   // pas de 50 kHz de la radio : rien n'est arrondi
        assertEquals("88.0", Names.frequency(88000, false));
        assertEquals("1206", Names.frequency(1206, true));
        assertEquals("MHz", Names.unit(false));
        assertEquals("kHz", Names.unit(true));
    }

    /** Fréquence relue dans un texte de la radio, dans toutes les langues de la voiture. */
    @Test public void frequencyFromTheRadiosText() {
        assertEquals(102300, Names.khz("102.3"));
        assertEquals(102300, Names.khz("102,3"));
        assertEquals(98000, Names.khz("FM 98.0 MHz"));
        assertEquals(1206, Names.khz("1206"));
        assertEquals(102300, Names.khz("١٠٢٫٣"));
        assertEquals(-1, Names.khz(""));
        assertEquals(-1, Names.khz("NRJ"));
        assertEquals(-1, Names.khz(null));
        for (int k = 87500; k <= 108000; k += 50) assertEquals(k, Names.khz(Names.frequency(k, false)));
        for (int k = 531; k <= 1602; k += 9) assertTrue(k == Names.khz(Names.frequency(k, true)));
    }
}
