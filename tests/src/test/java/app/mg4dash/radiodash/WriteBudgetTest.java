package app.mg4dash.radiodash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.android.car.radio.service.RadioStation;

import org.junit.Before;
import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

/**
 * Budgets d'écriture en mémoire (eMMC de l'autoradio) : chaque écriture des réglages réécrit tout le fichier.
 * Une mise à jour qui se met à écrire en boucle (à chaque nom RDS, à chaque changement de station…) fait échouer
 * ces tests, donc la CI et la publication.
 */
public class WriteBudgetTest {
    private FakeContext c;
    private FakeStorage st;

    @Before public void setUp() {
        c = new FakeContext();
        st = new FakeStorage();
    }

    /** Une heure d'écoute FM, le nom RDS reçu chaque seconde : une seule écriture, à la première réception. */
    @Test public void oneHourOfRdsWritesTheNameOnce() {
        for (int s = 0; s < 3600; s++) Stations.rememberName(c, 97300, s % 2 == 0 ? "FIP" : " FIP ");
        assertEquals(1, c.radioDash().writes);
    }

    /** Nom RDS trop court ou vide (réception faible) : rien d'écrit. */
    @Test public void emptyRdsNamesWriteNothing() {
        for (int s = 0; s < 3600; s++) Stations.rememberName(c, 97300, s % 2 == 0 ? "" : "F");
        assertEquals(0, c.radioDash().writes);
    }

    /** Scan FM complet de 30 stations : au plus une écriture par station trouvée, plus la fin du scan. */
    @Test public void fullScanStaysWithinBudget() {
        Set<Integer> seen = scan(30, 0);
        // La recherche repasse plusieurs fois sur les mêmes stations : rien de plus d'écrit
        for (int ch : seen) Stations.found(c, 1, ch);
        Stations.scanComplete(c, st, 1, seen);
        assertTrue("écritures : " + c.radioDash().writes, c.radioDash().writes <= 32);
    }

    /** Cent changements de station et de bande (volant, ◀ ▶, MG4Dash) : aucune écriture de Radio Dash. */
    @Test public void stationAndBandChangesWriteNothing() throws Exception {
        for (int i = 0; i < 10; i++) st.fmFavorites.add(RadioStation.fm(88000 + i * 1000));
        st.dabFavorites.add(new FakeStorage.Dab(1, "FIP"));
        st.dabFavorites.add(new FakeStorage.Dab(2, "Inter"));
        for (int i = 0; i < 100; i++) {
            int band = i % 3 == 0 ? 4 : 1;
            Stations.next(c, st, band, i % 2 == 0);
            Stations.cycle(c, st, band);
            Stations.all(c, st, band);
        }
        assertEquals(0, c.radioDash().writes);
    }

    /** Dix scans complets sur des stations qui changent : les listes ne grossissent pas sans fin. */
    @Test public void settingsStaySmallAfterTenScans() {
        for (int round = 0; round < 10; round++) {
            Set<Integer> seen = scan(30, round * 2);
            Stations.scanComplete(c, st, 1, seen);
            for (int ch : seen) Stations.rememberName(c, ch, "STATION" + round);
        }
        int bytes = c.radioDash().bytes();
        assertTrue("réglages : " + bytes + " octets", bytes < 16 * 1024);
    }

    /** Stations trouvées par un scan : n stations à partir de 87,6 MHz, décalées de offset pas de 100 kHz. */
    private Set<Integer> scan(int n, int offset) {
        Set<Integer> seen = new HashSet<>();
        for (int i = 0; i < n; i++) {
            int ch = 87600 + (offset + i * 6) * 100;
            seen.add(ch);
            Stations.found(c, 1, ch);
        }
        return seen;
    }
}
