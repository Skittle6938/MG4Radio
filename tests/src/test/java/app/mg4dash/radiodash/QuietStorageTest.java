package app.mg4dash.radiodash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.fail;

import android.content.SharedPreferences;

import org.junit.Test;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Lectures de la base de la radio sans sa trace (QuietStorage, MG4Radio #33) : mêmes valeurs que les méthodes
 * d'origine, lues dans leurs champs ; la méthode d'origine en secours quand un champ manque ; et plus aucun appel direct
 * à ces méthodes ailleurs dans Radio Dash.
 */
public class QuietStorageTest {
    /** Comme RadioStorage de la radio : mêmes champs, et des méthodes qui écrivent une ligne de journal à chaque appel. */
    public static class StockLike {
        private static SharedPreferences sSharedPref;
        private final List<String> mFavoriteForAM = list("am"), mFavoriteForFM = list("fm"), mFavorite = list("dab");
        private final List<String> mPreScannedForAM = list("am trouvée"), mPreScannedForFM = list("fm trouvée");
        int calls;

        public int getStoredRadioBand() { calls++; return sSharedPref.getInt("radio_band", 1); }
        public List<String> getFavoriteForBand(int b) { calls++; return b == 0 ? mFavoriteForAM : b == 1 ? mFavoriteForFM : mFavorite; }
        public List<String> getPreScannedStationsForBand(int b) { calls++; return b == 0 ? mPreScannedForAM : b == 1 ? mPreScannedForFM : null; }
    }

    private static List<String> list(String s) { return new ArrayList<>(Arrays.asList(s)); }

    @Test public void sameValuesAsTheStockGettersWithoutCallingThem() throws Exception {
        StockLike s = new StockLike();
        FakeContext.FakePrefs prefs = new FakeContext.FakePrefs();
        StockLike.sSharedPref = prefs;
        assertEquals("FM par défaut, comme la radio", 1, QuietStorage.band(s));
        prefs.edit().putInt("radio_band", 4).apply();
        assertEquals(4, QuietStorage.band(s));
        prefs.edit().putInt("radio_band", 0).apply();
        assertEquals(0, QuietStorage.band(s));
        assertSame(s.mFavoriteForAM, QuietStorage.favorites(s, 0));
        assertSame(s.mFavoriteForFM, QuietStorage.favorites(s, 1));
        assertSame(s.mFavorite, QuietStorage.favorites(s, 4));
        assertSame(s.mPreScannedForAM, QuietStorage.preScanned(s, 0));
        assertSame(s.mPreScannedForFM, QuietStorage.preScanned(s, 1));
        assertEquals("aucune méthode d'origine appelée, donc aucune ligne de journal", 0, s.calls);
        // DAB : pas de liste de stations trouvées dans ces champs, la méthode d'origine répond (null)
        assertNull(QuietStorage.preScanned(s, 4));
        assertEquals(1, s.calls);
    }

    @Test public void theStockGetterIsTheFallback() throws Exception {
        // Préférences pas encore prêtes : la méthode d'origine, qui échoue comme avant
        StockLike s = new StockLike();
        StockLike.sSharedPref = null;
        assertEquals(-1, QuietStorage.band(s, -1));
        assertEquals(1, s.calls);
        try {
            QuietStorage.band(s);
            fail("la méthode d'origine échoue sans préférences");
        } catch (Exception expected) {}
        StockLike.sSharedPref = new FakeContext.FakePrefs();
        // Simulations sans ces champs (et autre version de la radio) : les méthodes, comme avant
        FakeStorage f = new FakeStorage();
        f.fmFavorites.add(null);
        assertSame(f.fmFavorites, QuietStorage.favorites(f, 1));
        assertSame(f.amPreScanned, QuietStorage.preScanned(f, 0));
        com.saicmotor.radio.model.RadioStorage.band = 4;
        try {
            assertEquals(4, QuietStorage.band(com.saicmotor.radio.model.RadioStorage.getInstance(null)));
        } finally {
            com.saicmotor.radio.model.RadioStorage.band = 1;
        }
        assertEquals(7, QuietStorage.band(null, 7));
    }

    /** Ces trois méthodes écrivent une ligne « …Band… » à chaque appel : plus aucun appel direct dans Radio Dash. */
    @Test public void noOtherCodeCallsTheLoggingGetters() {
        for (File f : Repo.files("helper/src", ".java")) {
            if (f.getName().equals("QuietStorage.java")) continue;
            String src = Repo.read(f);
            for (String m : new String[] {"\"getStoredRadioBand\"", "\"getFavoriteForBand\"", "\"getPreScannedStationsForBand\""})
                assertFalse(Repo.relative(f) + " appelle " + m + " : passer par QuietStorage", src.contains(m));
        }
    }
}
