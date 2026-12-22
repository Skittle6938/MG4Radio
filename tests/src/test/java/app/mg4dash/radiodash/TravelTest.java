package app.mg4dash.radiodash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.android.car.radio.service.RadioDabStation;
import com.android.car.radio.service.RadioStation;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.util.Arrays;
import java.util.Collections;

/** Trajets entre deux villes, sur une voiture simulée : les favoris suivent leur station (MG4Radio #33). */
public class TravelTest {
    private static final int NRJ = 0xF220, RTL = 0xF211, FIP = 0xF204;

    @Rule public final TemporaryFolder folder = new TemporaryFolder();
    private FakeCar car;

    /** 100.3 est NRJ à Paris et RTL à Lille ; FIP n'a pas la même fréquence, son service DAB+ pas le même code. */
    private final FakeCar.City paris = new FakeCar.City().fm(100300, NRJ).fm(104300, RTL).fm(105100, FIP)
            .dab("FIP", FIP, 0xF001, 5).dab("NRJ", NRJ, 0xF001, 5).dab("Locale", 0xF901, 0xF002, 9).dab("RTL", RTL, 0xF002, 9);
    private final FakeCar.City lille = new FakeCar.City().fm(100300, RTL).fm(104100, NRJ).fm(91000, FIP)
            .dab("FIP", 0xF2A4, 0xF003, 12).dab("NRJ", NRJ, 0xF003, 12).dab("RTL", RTL, 0xF003, 12);

    @Before public void setUp() {
        car = new FakeCar(folder.getRoot());
        car.names.put(NRJ, "NRJ");
        car.names.put(RTL, "RTL");
        car.names.put(FIP, "FIP");
        car.here = paris;
    }

    @After public void tearDown() { car.close(); }

    private RadioDabStation dab(FakeCar.City city, String name) {
        for (RadioDabStation st : city.dab) if (st.getServiceName().equals(name)) return st;
        throw new AssertionError(name);
    }

    /** Entre les deux villes, là où les émetteurs des deux se captent. */
    private static FakeCar.City between(FakeCar.City a, FakeCar.City b) {
        FakeCar.City c = new FakeCar.City();
        for (FakeCar.City x : Arrays.asList(a, b)) { c.fm.putAll(x.fm); c.dab.addAll(x.dab); }
        return c;
    }

    /** Favori DAB+ mis à Paris, écouté depuis une minute. */
    private void dabFavourite(String name) {
        car.radio.dabTune(dab(paris, name));
        car.star();
        car.run(60);
        car.tuned.clear();
    }

    // ── DAB+ ──

    @Test public void aDabFavouriteFollowsItsStationAndComesBack() {
        dabFavourite("FIP");
        car.here = FakeCar.NOWHERE;
        car.run(20 * 60);
        assertTrue("un seul code connu : rien n'est essayé", car.tuned.isEmpty());
        car.here = lille;
        car.run(35);
        assertEquals("DAB FIP", car.hears());
        assertEquals("un accord, sans scan", Collections.singletonList("DAB FIP@f003"), car.tuned);
        assertEquals("la case est sur celle d'ici", Collections.singletonList("FIP@f003"), car.shown());

        car.here = paris;
        car.run(35);
        assertEquals("DAB FIP", car.hears());
        assertEquals(Arrays.asList("DAB FIP@f003", "DAB FIP@f001"), car.tuned);
    }

    /** Station nationale : même service partout, sur un autre multiplex et une autre fréquence. */
    @Test public void aNationalStationChangesMultiplex() {
        dabFavourite("NRJ");
        car.here = lille;
        car.run(35);
        assertEquals("DAB NRJ", car.hears());
        assertEquals(Collections.singletonList("DAB NRJ@f003"), car.tuned);
    }

    /** Voiture éteinte à Paris, rallumée à Lille : la liste du tuner n'est pas encore là, les codes gardés servent. */
    @Test public void keptCodesServeAfterTheCarWasOff() {
        dabFavourite("FIP");
        car.here = lille;
        car.run(35);
        car.here = paris;
        car.off(600);
        car.run(10);
        assertEquals("DAB FIP", car.hears());
        assertEquals("celui de Lille d'abord, le dernier qui a marché", "DAB FIP@f001", car.tuned.get(car.tuned.size() - 1));
        car.off(600);
        car.tuned.clear();
        car.tapDab(0);
        car.run(30);
        assertEquals("chaque favori ne cherche qu'une fois", Collections.singletonList("DAB FIP@f001"), car.tuned);
    }

    /** Les favoris qu'on n'écoute pas apprennent aussi leur code d'ici, de la liste du tuner. */
    @Test public void otherFavouritesAreReadyToo() {
        for (String n : new String[] {"FIP", "NRJ", "RTL"}) dabFavourite(n);
        car.here = lille;
        car.run(35);
        assertEquals("DAB RTL", car.hears());
        assertEquals(Arrays.asList("FIP@f003", "NRJ@f003", "RTL@f003"), car.shown());
        car.tuned.clear();
        car.tapDab(0);
        car.run(5);
        assertEquals("DAB FIP", car.hears());
        assertEquals(1, car.tuned.size());
        Stations.setFavOnly(car.app, true);
        for (String n : new String[] {"NRJ", "RTL", "FIP"}) {
            car.radio.dabTune((RadioDabStation) Stations.next(car.app, car.storage, FakeCar.DAB, true));
            car.run(3);
            assertEquals("DAB " + n, car.hears());
        }
    }

    @Test public void theUserKeepsTheHand() {
        dabFavourite("FIP");
        car.here = lille;
        car.run(35);
        car.here = FakeCar.NOWHERE;
        car.off(60);
        car.run(3);
        car.tuned.clear();
        car.playing = false;
        car.run(300);
        assertTrue("en pause : rien n'est essayé", car.tuned.isEmpty());
        car.playing = true;
        car.radio.dabTune(dab(paris, "Locale"));
        car.run(600);
        assertEquals("station sans étoile choisie : les essais s'arrêtent", Collections.singletonList("DAB Locale@f002"), car.tuned);
    }

    // ── Stations qui portent le nom d'une ville : « NRJ PARIS » est NRJ ──

    private final FakeCar.City onlyParis = new FakeCar.City().fm(100300, NRJ)
            .dab("NRJ PARIS", 0xFEEA, 0xF00E, 4, "PARIS 6A").dab("ICI PARIS", 0xF2A3, 0xF00E, 4, "PARIS 6A");
    private final FakeCar.City grandParis = between(new FakeCar.City()
            .dab("NRJ", 0xF2A1, 0xF043, 6, "Métropolitain 1").dab("RTL", RTL, 0xF043, 6, "Métropolitain 1"), onlyParis);
    private final FakeCar.City lyon = new FakeCar.City().fm(107100, 0xF20A)
            .dab("NRJ LYON", 0xFEEB, 0xF00F, 8, "LYON 8C").dab("ICI LYON", 0xF2A5, 0xF00F, 8, "LYON 8C");

    private void favouriteIn(FakeCar.City city, String... names) {
        car.here = city;
        for (String n : names) {
            car.radio.dabTune(dab(city, n));
            car.star();
            car.run(60);
        }
        car.tuned.clear();
    }

    private boolean starred(FakeCar.City city, String name) { return Favorites.isDab(car.storage, dab(city, name)); }

    @Test public void aCityVersionFollowsItsNetwork() {
        favouriteIn(grandParis, "NRJ PARIS");
        assertTrue("reçue : rien ne change", car.tuned.isEmpty());
        car.here = lyon;
        car.run(35);
        assertEquals("DAB NRJ LYON", car.hears());
        assertEquals(Collections.singletonList("NRJ LYON@f00f"), car.shown());
        assertTrue(starred(lyon, "NRJ LYON"));
        assertEquals("la nationale, encore annoncée au départ de Paris, a été essayée",
                Arrays.asList("DAB NRJ@f043", "DAB NRJ LYON@f00f"), car.tuned);
        car.tuned.clear();
        car.here = grandParis;
        car.run(35);
        assertEquals("de retour : la sienne avant la nationale", Collections.singletonList("DAB NRJ PARIS@f00e"), car.tuned);
    }

    /** Nationale perdue entre deux villes : la station du favori d'abord, même si celle de l'autre ville a marché plus récemment. */
    @Test public void itsOwnCodesComeBeforeThoseOfAnotherCity() {
        FakeCar.City national = new FakeCar.City().dab("NRJ", 0xF2A1, 0xF043, 6, "Métropolitain 1"), both = between(lyon, onlyParis);
        favouriteIn(grandParis, "NRJ PARIS");
        for (FakeCar.City c : new FakeCar.City[] {lyon, national, between(national, both)}) { car.here = c; car.run(35); }
        assertEquals("DAB NRJ", car.hears());
        car.tuned.clear();
        car.here = both;
        car.run(35);
        assertEquals(Collections.singletonList("DAB NRJ PARIS@f00e"), car.tuned);
    }

    /** Favori sur la nationale : la version de la ville ne sert que là où la nationale n'est pas reçue. */
    @Test public void theFavouriteItselfComesFirst() {
        favouriteIn(grandParis, "RTL", "NRJ");
        assertEquals(Arrays.asList("RTL@f043", "NRJ@f043"), car.shown());
        assertFalse("à Paris, NRJ PARIS est une autre station", starred(grandParis, "NRJ PARIS"));
        car.here = onlyParis;
        car.run(35);
        assertEquals("DAB NRJ PARIS", car.hears());
        assertTrue(starred(grandParis, "NRJ PARIS"));
        car.here = grandParis;
        car.run(10 * 60);
        assertEquals("pas de changement tant qu'elle est reçue", Collections.singletonList("DAB NRJ PARIS@f00e"), car.tuned);
        assertEquals("la case est celle qu'on écoute", Arrays.asList("RTL@f043", "NRJ PARIS@f00e"), car.shown());
        assertTrue(starred(grandParis, "NRJ PARIS"));
        car.tapDab(0);
        car.run(30);
        assertEquals(Arrays.asList("RTL@f043", "NRJ@f043"), car.shown());
        car.tapDab(1);
        car.run(30);
        assertEquals("DAB NRJ", car.hears());
        assertFalse(starred(grandParis, "NRJ PARIS"));
    }

    /** Les deux ont leur étoile : chacune reste elle-même, l'une ne remplace jamais l'autre. */
    @Test public void aStationWithItsOwnStarReplacesNoOther() {
        favouriteIn(grandParis, "NRJ", "NRJ PARIS", "RTL");
        assertEquals(Arrays.asList("NRJ@f043", "NRJ PARIS@f00e", "RTL@f043"), car.shown());
        car.tapDab(0);
        car.run(30);
        car.tuned.clear();
        car.here = onlyParis;
        car.run(60);
        car.here = FakeCar.NOWHERE;
        car.run(10 * 60);
        assertTrue("essais : " + car.tuned, car.tuned.isEmpty());
        assertEquals(Arrays.asList("NRJ@f043", "NRJ PARIS@f00e", "RTL@f043"), car.shown());
        car.here = grandParis;
        car.run(60);
        Stations.setFavorite(car.storage, dab(grandParis, "NRJ PARIS"), FakeCar.DAB, false);
        assertEquals(Arrays.asList("NRJ@f043", "RTL@f043"), car.shown());
    }

    /** Promis au propriétaire : une station ICI ne devient jamais celle d'une autre ville, ni en DAB+ ni en FM. */
    @Test public void iciNeverBecomesAnotherIci() {
        car.names.put(0xF20A, "ICI");
        car.here = between(grandParis, lyon);
        car.run(5);
        car.scanFm();
        car.autoFm(true);
        favouriteIn(grandParis, "ICI PARIS");
        car.here = lyon;
        car.run(20 * 60);
        assertTrue("essais : " + car.tuned, car.tuned.isEmpty());
        assertEquals(Collections.singletonList("ICI PARIS@f00e"), car.shown());
        assertFalse(starred(lyon, "ICI LYON"));
    }

    @Test public void autoFmTakesTheNetworkOfACityVersion() {
        car.autoFm(true);
        favouriteIn(grandParis, "NRJ PARIS");
        car.here = new FakeCar.City().fm(100300, NRJ);
        car.run(30);
        assertEquals("FM NRJ", car.hears());
        car.here = lyon;
        car.run(10 * 60);
        assertEquals("la version de Lyon est captée", "DAB NRJ LYON", car.hears());
    }

    // ── Bascule automatique DAB+ vers FM ──

    @Test public void autoFmTakesOverWhereNoCodeIsReceived() {
        car.autoFm(true);
        dabFavourite("FIP");
        FakeCar.City country = new FakeCar.City().fm(91000, FIP).fm(88000, NRJ);
        car.here = between(paris, country);
        car.run(90);
        car.here = country;
        car.run(20);
        assertEquals("FM FIP", car.hears());
        assertEquals("la fréquence relevée par le tuner en DAB+", "FM 91000", car.tuned.get(car.tuned.size() - 1));
        car.here = paris;
        car.run(10 * 60);
        assertEquals("retour en DAB+", "DAB FIP", car.hears());
    }

    /** Un autre code du favori est capté : il passe avant la FM. */
    @Test public void autoFmPrefersTheOtherCode() {
        car.autoFm(true);
        dabFavourite("FIP");
        car.here = between(paris, lille);
        car.run(30);
        assertTrue("reçu sous les deux codes : rien ne change", car.tuned.isEmpty());
        car.here = lille;
        car.run(20);
        assertEquals("DAB FIP", car.hears());
        assertEquals(Collections.singletonList("DAB FIP@f003"), car.tuned);
    }

    /** En FM depuis la perte du DAB+, arrivée dans une ville déjà visitée : les essais de retour prennent aussi son code. */
    @Test public void autoFmComesBackUnderAnotherCode() {
        dabFavourite("FIP");
        car.here = lille;
        car.run(60);
        car.here = paris;
        car.run(60);
        car.autoFm(true);
        FakeCar.City country = new FakeCar.City().fm(91000, FIP);
        car.here = between(paris, country);
        car.run(90);
        car.here = country;
        car.run(60);
        assertEquals("FM FIP", car.hears());
        car.here = new FakeCar.City().fm(91000, FIP).dab("FIP", 0xF2A4, 0xF003, 12);
        car.run(20 * 60);
        assertEquals("DAB FIP", car.hears());
        assertEquals("DAB FIP@f003", car.tuned.get(car.tuned.size() - 1));
    }

    // ── FM ──

    /** Favori FM mis à Paris, écouté depuis une minute. */
    private void fmFavourite(int khz) {
        car.radio.tune(RadioStation.fm(khz));
        car.run(10);
        car.star();
        car.run(60);
        car.tuned.clear();
    }

    /** Une minute de DAB+ à Lille suffit : le tuner y donne les stations FM d'ici. */
    @Test public void anFmFavouriteIsFoundThanksToTheDab() {
        fmFavourite(100300);
        assertEquals(Collections.singletonList("100300 NRJ"), car.shown());
        car.radio.tune(RadioStation.fm(104300));
        car.run(20);
        car.radio.dabTune(dab(paris, "FIP"));
        car.run(20);
        car.here = lille;
        car.run(100);
        assertEquals(Collections.singletonList("104100 NRJ"), car.shown());
        car.tuned.clear();
        car.tapFm(0);
        car.run(30);
        assertEquals("FM NRJ", car.hears());
        assertEquals(Collections.singletonList("FM 104100"), car.tuned);
        assertEquals("le favori enregistré ne change pas", 100300, car.storage.fmFavorites.get(0).getChannelNumber());
    }

    /** Dernière fréquence FM écoutée : en DAB+, le tuner n'en dit rien de sûr. Elle est donc essayée, puis quittée, une fois. */
    @Test public void theLastFrequencyIsCheckedWhenListening() {
        fmFavourite(100300);
        car.radio.dabTune(dab(paris, "RTL"));
        car.run(20);
        car.here = lille;
        car.run(100);
        car.tuned.clear();
        car.tapFm(0);
        car.run(8);
        assertEquals(Arrays.asList("FM 100300", "FM 104100"), car.tuned);
        assertEquals("FM NRJ", car.hears());
        car.run(30);
        car.tapFm(0);
        car.run(30);
        assertEquals(Arrays.asList("FM 100300", "FM 104100", "FM 104100"), car.tuned);
        assertEquals(Collections.singletonList("104100 NRJ"), car.shown());
    }

    @Test public void anFmFavouriteNeverTakesTheStationOfItsFrequency() {
        fmFavourite(100300);
        car.here = lille;
        car.tapFm(0);
        car.run(30);
        assertEquals("aucune fréquence connue ici : elle reste où elle est", Collections.singletonList("FM 100300"), car.tuned);
        assertEquals("la case garde le nom de sa station, pas celui de RTL", Collections.singletonList("100300 NRJ"), car.shown());
        car.scanFm();
        assertEquals("trouvée par la recherche des stations", Collections.singletonList("104100 NRJ"), car.shown());
        car.tapFm(0);
        car.run(30);
        assertEquals("FM NRJ", car.hears());
    }

    /** Retour à Paris, voiture éteinte entre-temps : 104.1 n'y donne rien, 100.3 est reprise, puis gardée. */
    @Test public void backHomeTheFmFavouriteSearchesOnce() {
        fmFavourite(100300);
        car.here = lille;
        car.scanFm();
        car.tapFm(0);
        car.run(30);
        assertEquals("FM NRJ", car.hears());
        car.here = paris;
        car.off(600);
        car.tuned.clear();
        car.tapFm(0);
        car.run(30);
        assertEquals("FM NRJ", car.hears());
        assertEquals(Arrays.asList("FM 104100", "FM 100300"), car.tuned);
        car.tuned.clear();
        car.tapFm(0);
        car.run(30);
        assertEquals(Collections.singletonList("FM 100300"), car.tuned);
        car.off(600);
        car.tuned.clear();
        car.tapFm(0);
        car.run(30);
        assertEquals("gardé voiture éteinte", Collections.singletonList("FM 100300"), car.tuned);
    }

    /** Relevé du 12/12/2026 : en DAB+, le tuner donne pour la dernière fréquence FM le code du service DAB+ écouté. */
    @Test public void theCodeOfTheDabStationIsNotTakenForAnFmStation() {
        fmFavourite(105100);
        fmFavourite(104300);
        car.radio.dabTune(dab(paris, "FIP"));
        car.run(200);
        assertEquals("F211", FmLogo.stationOf(car.app, 104300));
        assertEquals(Arrays.asList("105100 FIP", "104300 RTL"), car.shown());
    }

    // ── Écritures sur la mémoire ──

    /** Trois heures dans la même ville, en DAB+ puis en FM : une fois tout appris, plus rien n'est écrit dans les réglages. */
    @Test public void nothingIsWrittenOnceEverythingIsKnown() {
        for (String n : new String[] {"FIP", "NRJ", "RTL"}) dabFavourite(n);
        fmFavourite(100300);
        car.here = between(paris, onlyParis);
        car.radio.dabTune(dab(paris, "FIP"));
        car.run(300);
        int writes = car.app.radioDash().writes;
        car.run(90 * 60);
        car.tapFm(0);
        car.run(90 * 60);
        assertEquals(writes, car.app.radioDash().writes);
    }

    /** Quatre heures à la limite de deux villes : les codes changent sans arrêt, les écritures restent rares. */
    @Test public void atTheEdgeOfTwoCitiesWritesStayRare() {
        for (String n : new String[] {"FIP", "NRJ", "RTL"}) dabFavourite(n);
        int writes = car.app.radioDash().writes;
        for (int i = 0; i < 4 * 60; i++) {
            car.here = i % 2 == 0 ? lille : paris;
            car.run(60);
        }
        int n = car.app.radioDash().writes - writes;
        assertTrue("écritures : " + n, n <= 3 * 4 * 6 + 3);
    }
}
