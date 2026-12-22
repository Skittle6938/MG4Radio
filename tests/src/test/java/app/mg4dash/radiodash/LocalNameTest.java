package app.mg4dash.radiodash;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/** Stations DAB+ qui portent le nom de leur ville : « NRJ PARIS » est NRJ. */
public class LocalNameTest {
    private static final String NATIONAL = "Métropolitain 1", PARIS = "PARIS 6A";

    @Test public void theCityIsTheOneOfTheMultiplex() {
        assertEquals("NRJ", LocalName.network("NRJ PARIS", PARIS));
        assertEquals("NRJ", LocalName.network("NRJ Orléans", "ORLEANS 9A"));
        assertEquals("NRJ", LocalName.network("NRJ LE HAVRE", "LE HAVRE 5C"));
        assertEquals("NRJ", LocalName.core("NRJ PARIS", PARIS));
        assertEquals("la nationale et ses versions ont le même réseau", "NRJ", LocalName.core("NRJ", NATIONAL));
    }

    @Test public void otherNamesAreLeftWhole() {
        assertEquals("", LocalName.network("NRJ", NATIONAL));
        assertEquals("rien ne dit que c'est une ville", "", LocalName.network("NRJ LYON", "Mux 12"));
        assertEquals("NRJLYON", LocalName.core("NRJ LYON", "Mux 12"));
        assertEquals("SKYROCKKLASSIKS", LocalName.core("SKYROCK KLASSIKS", PARIS));
        assertEquals("un numéro n'est pas une ville", "EUROPE1", LocalName.core("EUROPE 1", NATIONAL));
        assertEquals("il ne resterait que « RADIO »", "RADIOPARIS", LocalName.core("RADIO PARIS", PARIS));
        assertEquals("", LocalName.core("PARIS", null).replace("PARIS", ""));
        assertEquals("", LocalName.core("", PARIS));
        assertEquals("", LocalName.core(null, null));
    }

    /** Une station ICI ne devient jamais celle d'une autre ville : chacune a son programme (promis au propriétaire, 22/12/2026). */
    @Test public void localPublicStationsAreNeverSwapped() {
        assertEquals("ICI", LocalName.network("ICI PARIS", PARIS));
        for (String name : new String[] {"ICI PARIS", "ICI", "FRANCE BLEU PARIS", "BBC RADIO PARIS", "ABC PARIS"})
            assertEquals(name, "", LocalName.core(name, PARIS));
    }

    /** Pour le logo seulement : le début du nom suffit. */
    @Test public void beginningsOfAName() {
        assertEquals(Arrays.asList("NRJCOTED", "NRJCOTE", "NRJ"), LocalName.prefixes("NRJ Côte d'Azur"));
        assertEquals(Collections.singletonList("FUN"), LocalName.prefixes("FUN RADIO"));
        for (String name : new String[] {"NRJ", "EUROPE 1", "RTL2 DAB+", "RADIO CLASSIQUE", "FRANCE INTER", "M RADIO", "", null})
            assertEquals(name, Collections.emptyList(), LocalName.prefixes(name));
    }
}
