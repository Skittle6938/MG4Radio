package app.mg4dash.radiodash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.os.Bundle;

import com.android.car.radio.service.RadioStation;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Ce que Radio Dash donne au pont radio (accueil, barre système et combiné des SWI68 / SWI133) : la station en cours,
 * les listes et le service DAB+ à accorder, au format de BridgeProtocol, lus dans la base de la radio (simulée).
 */
public class BridgeModelTest {
    /** Base de la radio avec sa bande en cours (0 AM, 1 FM, 4 DAB+). */
    public static class Storage extends FakeStorage {
        public int band = 1;
        public int getStoredRadioBand() { return band; }
    }

    /** Service DAB+ avec son ensemble (EId) et l'index de sa fréquence. */
    public static class Dab extends FakeStorage.Dab {
        final int eid, index;
        public Dab(long sid, String name, String ensemble, int eid, int index) {
            super(sid, name, ensemble);
            this.eid = eid;
            this.index = index;
        }
        public int getEnsembleId() { return eid; }
        public int getFrequencyIndex() { return index; }
    }

    private FakeContext c;
    private Storage st;

    @Before public void setUp() {
        c = new FakeContext();
        st = new Storage();
    }

    private static List<Integer> khz(List<Bundle> list) {
        List<Integer> out = new ArrayList<>();
        for (Bundle b : list) out.add(b.getInt(BridgeProtocol.KHZ));
        return out;
    }

    private static List<Integer> types(List<Bundle> list) {
        List<Integer> out = new ArrayList<>();
        for (Bundle b : list) out.add(b.getInt(BridgeProtocol.TYPE));
        return out;
    }

    private static RadioStation am(int khz) { return new RadioStation(khz, 0, 0, null); }

    // ── Station en cours ──

    @Test public void bandsGiveTheSaicTypes() {
        assertEquals(BridgeProtocol.TYPE_AM, BridgeModel.type(0));
        assertEquals(BridgeProtocol.TYPE_FM, BridgeModel.type(1));
        assertEquals(BridgeProtocol.TYPE_DAB, BridgeModel.type(4));
    }

    @Test public void fmStationWithItsRdsName() {
        st.fmChannel = 105500;
        st.fmFavorites.add(RadioStation.fm(105500));
        Bundle b = BridgeModel.station(c, st, RadioStation.fm(105500, "NRJ"), true, true);
        assertEquals(BridgeProtocol.TYPE_FM, b.getInt(BridgeProtocol.TYPE));
        assertEquals(105500, b.getInt(BridgeProtocol.KHZ));
        assertEquals("NRJ", b.getString(BridgeProtocol.NAME));
        assertTrue(b.getBoolean(BridgeProtocol.FAVORITE));
        assertEquals(BridgeProtocol.STATE_PLAYING, b.getInt(BridgeProtocol.STATE_KEY));
        assertTrue(b.getBoolean(BridgeProtocol.SOURCE));
    }

    /** Le service radio est sur une autre fréquence (accord en cours) : son RDS n'est pas celui de la station enregistrée. */
    @Test public void theRdsOfAnotherFrequencyIsNotUsed() {
        st.fmChannel = 89100;
        Stations.prefs(c).edit().putString(Stations.NAME_KEY + 89100, "FIP").apply();
        Bundle b = BridgeModel.station(c, st, RadioStation.fm(105500, "NRJ"), false, false);
        assertEquals(89100, b.getInt(BridgeProtocol.KHZ));
        assertEquals("FIP", b.getString(BridgeProtocol.NAME));
        assertFalse(b.getBoolean(BridgeProtocol.FAVORITE));
        assertEquals(BridgeProtocol.STATE_STOPPED, b.getInt(BridgeProtocol.STATE_KEY));
        assertFalse(b.getBoolean(BridgeProtocol.SOURCE));
    }

    /** Sans nom connu, pas de nom : l'accueil et le combiné affichent alors la fréquence, comme l'origine. */
    @Test public void noNameWithoutRds() {
        st.fmChannel = 97300;
        Bundle b = BridgeModel.station(c, st, null, true, true);
        assertEquals(97300, b.getInt(BridgeProtocol.KHZ));
        assertFalse(b.containsKey(BridgeProtocol.NAME));
    }

    @Test public void amStation() {
        st.band = 0;
        st.amChannel = 1404;
        st.amFavorites.add(am(1404));
        Bundle b = BridgeModel.station(c, st, null, true, true);
        assertEquals(BridgeProtocol.TYPE_AM, b.getInt(BridgeProtocol.TYPE));
        assertEquals(1404, b.getInt(BridgeProtocol.KHZ));
        assertTrue(b.getBoolean(BridgeProtocol.FAVORITE));
    }

    @Test public void dabServiceCarriesItsIdentifiers() {
        st.band = 4;
        st.currentDab = new Dab(0xF201, "FIP", "Paris", 0xF00C, 5);
        st.dabFavorites.add(new Dab(0xF201, "FIP", "Paris", 0xF00C, 5));
        Bundle b = BridgeModel.station(c, st, null, true, true);
        assertEquals(BridgeProtocol.TYPE_DAB, b.getInt(BridgeProtocol.TYPE));
        assertEquals(0xF201L, b.getLong(BridgeProtocol.SID));
        assertEquals(0xF00C, b.getInt(BridgeProtocol.EID));
        assertEquals(5, b.getInt(BridgeProtocol.INDEX));
        assertEquals("Paris", b.getString(BridgeProtocol.ENSEMBLE));
        assertEquals("FIP", b.getString(BridgeProtocol.NAME));
        assertTrue(b.getBoolean(BridgeProtocol.FAVORITE));
        assertTrue("fréquence DAB non nulle pour le combiné SWI68 (#35)", b.getInt(BridgeProtocol.KHZ) > 0);
    }

    @Test public void amCustomNameIsSentToBridge() {
        st.band = 0;
        st.amChannel = 1404;
        Stations.setAmName(c, 1404, "France Info");
        Bundle b = BridgeModel.station(c, st, null, true, true);
        assertEquals("France Info", b.getString(BridgeProtocol.NAME));
    }

    /** Rien de connu : pas de type, le pont garde la dernière station qu'il a vue. */
    @Test public void nothingKnownGivesNoType() {
        Bundle none = BridgeModel.station(c, null, null, false, false);
        assertFalse(none.containsKey(BridgeProtocol.TYPE));
        assertEquals(BridgeProtocol.STATE_STOPPED, none.getInt(BridgeProtocol.STATE_KEY));
        assertFalse(BridgeModel.station(c, st, null, true, true).containsKey(BridgeProtocol.TYPE));   // fréquence -1
        st.band = 4;
        assertFalse(BridgeModel.station(c, st, null, true, true).containsKey(BridgeProtocol.TYPE));   // aucun service
    }

    // ── Dernière station (accueil au démarrage) ──

    @Test public void lastIsTheCurrentStationCopied() {
        st.fmChannel = 105500;
        Bundle now = BridgeModel.station(c, st, null, true, true);
        Bundle last = BridgeModel.last(c, st, now);
        assertEquals(105500, last.getInt(BridgeProtocol.KHZ));
        last.putInt(BridgeProtocol.KHZ, 1);
        assertEquals(105500, now.getInt(BridgeProtocol.KHZ));
    }

    @Test public void lastIsNeverEmpty() {
        st.fmFavorites.addAll(Arrays.asList(RadioStation.fm(89100), RadioStation.fm(105500)));
        Bundle last = BridgeModel.last(c, st, BridgeModel.station(c, st, null, false, false));
        assertEquals(89100, last.getInt(BridgeProtocol.KHZ));
        assertEquals(BridgeProtocol.STATE_STOPPED, last.getInt(BridgeProtocol.STATE_KEY));

        Bundle bare = BridgeModel.last(c, null, null);
        assertEquals(BridgeProtocol.TYPE_FM, bare.getInt(BridgeProtocol.TYPE));
        assertEquals(Stations.FM_MIN, bare.getInt(BridgeProtocol.KHZ));
        assertEquals(BridgeProtocol.STATE_STOPPED, bare.getInt(BridgeProtocol.STATE_KEY));
    }

    // ── Listes ──

    /** Favoris (type 3) : ceux de la FM, puis du DAB+, puis de l'AM, tous marqués favoris. */
    @Test public void collectionListsFmThenDabThenAm() {
        st.fmFavorites.add(RadioStation.fm(105500));
        st.dabFavorites.add(new Dab(0xF201, "FIP", "Paris", 0xF00C, 5));
        st.amFavorites.add(am(1404));
        List<Bundle> l = BridgeModel.list(c, st, BridgeProtocol.TYPE_COLLECTION);
        assertEquals(Arrays.asList(BridgeProtocol.TYPE_FM, BridgeProtocol.TYPE_DAB, BridgeProtocol.TYPE_AM), types(l));
        for (Bundle b : l) assertTrue(b.toString(), b.getBoolean(BridgeProtocol.FAVORITE));
    }

    /** Les listes sont celles que parcourent le volant et le lecteur (mode ★ Favoris ou toutes les stations). */
    @Test public void listsFollowTheFavouritesMode() throws Exception {
        st.fmFavorites.add(RadioStation.fm(105500));
        st.fmPreScanned.addAll(Arrays.asList(RadioStation.fm(97300), RadioStation.fm(105500)));
        assertEquals(Arrays.asList(105500), khz(BridgeModel.list(c, st, BridgeProtocol.TYPE_FM)));
        Stations.setFavOnly(c, false);
        List<Integer> all = new ArrayList<>();
        for (Object o : Stations.all(c, st, 1)) all.add(Stations.channel(o));
        assertEquals(all, khz(BridgeModel.list(c, st, BridgeProtocol.TYPE_FM)));
        assertEquals(Arrays.asList(97300, 105500), all);
    }

    @Test public void unknownTypeOrNoStorageGivesAnEmptyList() {
        st.fmFavorites.add(RadioStation.fm(105500));
        assertTrue(BridgeModel.list(c, st, 9).isEmpty());
        assertTrue(BridgeModel.list(c, null, BridgeProtocol.TYPE_FM).isEmpty());
    }

    // ── Service DAB+ demandé par le pont ──

    /** Un service passe par deux ensembles : celui que demande le pont, sinon le premier connu. */
    @Test public void findDabPrefersTheRequestedEnsemble() {
        Dab paris = new Dab(0xF201, "FIP", "Paris", 0xF00C, 5), lille = new Dab(0xF201, "FIP", "Lille", 0xF00D, 7);
        st.dabStations.addAll(Arrays.asList(paris, lille));
        assertSame(lille, BridgeModel.findDab(st, 0xF201, 0xF00D));
        assertSame(paris, BridgeModel.findDab(st, 0xF201, 0));
        assertSame(paris, BridgeModel.findDab(st, 0xF201, 0xF0FF));
    }

    @Test public void findDabLooksInTheFavouritesToo() {
        Dab fav = new Dab(0xF202, "France Inter", "Paris", 0xF00C, 5);
        st.dabFavorites.add(fav);
        assertSame(fav, BridgeModel.findDab(st, 0xF202, 0xF00C));
        assertNull(BridgeModel.findDab(st, 0xF203, 0));
        assertNull(BridgeModel.findDab(st, 0, 0));
        assertNull(BridgeModel.findDab(null, 0xF202, 0));
    }

    /** Favori d'une autre ville demandé par la voiture : la station du même nom captée ici, marquée comme favori (#33). */
    @Test public void aFavouriteFromAnotherCityBecomesTheLocalStation() {
        Dab home = new Dab(0x1002, "triple j", "ABC Canberra", 0x1101, 5), local = new Dab(0x3002, "triple j", "ABC Melbourne", 0x3101, 7),
                other = new Dab(0x3003, "Double J", "ABC Melbourne", 0x3101, 7);
        st.dabFavorites.add(home);
        st.dabStations.addAll(Arrays.asList(other, local));
        assertSame(local, BridgeModel.findDab(st, 0x1002, 0x1101));
        assertSame(other, BridgeModel.findDab(st, 0x3003, 0));
        assertTrue(BridgeModel.dab(st, local).getBoolean(BridgeProtocol.FAVORITE));
        assertFalse(BridgeModel.dab(st, other).getBoolean(BridgeProtocol.FAVORITE));
    }

    /** Favori que Radio Dash montre sous un code gardé d'une autre ville : la voiture peut le demander, même si rien n'est capté. */
    @Test public void aCodeKeptInAnotherCityCanBeAskedFor() {
        Follow.context = c;
        DabCodes.reset();
        try {
            Dab home = new Dab(0x1002, "triple j", "ABC Canberra", 0x1101, 5);
            st.dabFavorites.add(home);
            DabCodes.received(c, home, new Dab(0x3002, "triple j", "ABC Melbourne", 0x3101, 7));
            Object local = BridgeModel.findDab(st, 0x3002, 0x3101);
            assertEquals(0x3002L, BridgeModel.dab(st, local).getLong(BridgeProtocol.SID));
            assertTrue(BridgeModel.dab(st, local).getBoolean(BridgeProtocol.FAVORITE));
            assertSame("son propre code reste le sien", home, BridgeModel.findDab(st, 0x1002, 0x1101));
        } finally {
            Follow.context = null;
            DabCodes.reset();
        }
    }

    // ── Outils ──

    @Test public void newStationBuildsTheRadioClass() {
        Object s = BridgeModel.newStation(98500, 1);
        assertTrue(s instanceof RadioStation);
        assertEquals(98500, ((RadioStation) s).getChannelNumber());
        assertEquals(1, ((RadioStation) s).getRadioBand());
    }

    /** L'empreinte ne dépend pas de l'ordre des clés et change dès qu'une valeur change (événement au pont). */
    @Test public void signatureFollowsTheValuesOnly() {
        Bundle a = new Bundle(), b = new Bundle();
        a.putInt(BridgeProtocol.TYPE, BridgeProtocol.TYPE_FM);
        a.putInt(BridgeProtocol.KHZ, 105500);
        b.putInt(BridgeProtocol.KHZ, 105500);
        b.putInt(BridgeProtocol.TYPE, BridgeProtocol.TYPE_FM);
        assertEquals(BridgeModel.signature(a), BridgeModel.signature(b));
        b.putInt(BridgeProtocol.KHZ, 89100);
        assertNotEquals(BridgeModel.signature(a), BridgeModel.signature(b));
        assertNotEquals(BridgeModel.signature(Arrays.asList(a, b)), BridgeModel.signature(Arrays.asList(b, a)));
    }

    /** #37 : une passe complète de checkLists avec ListCache relit RadioStorage en O(1) et donne exactement les mêmes listes. */
    @Test public void listCacheMatchesUncachedAndLimitsStorageReads() {
        class CountingStorage extends Storage {
            int fmFavCalls, amFavCalls, dabFavCalls;
            @Override public List<RadioStation> getFavoriteForBand(int band) {
                if (band == 0) amFavCalls++; else fmFavCalls++;
                return super.getFavoriteForBand(band);
            }
            @Override public List<Dab> getDabFavorite() {
                dabFavCalls++;
                return super.getDabFavorite();
            }
        }
        CountingStorage cs = new CountingStorage();
        Stations.setFavOnly(c, false);
        for (int i = 0; i < 12; i++) {
            int freq = 88000 + i * 1000;
            cs.fmPreScanned.add(RadioStation.fm(freq, "FM" + i));
            if (i % 3 == 0) cs.fmFavorites.add(RadioStation.fm(freq, "FM" + i));
        }
        for (int i = 0; i < 4; i++) {
            int freq = 600 + i * 100;
            cs.amPreScanned.add(am(freq));
            if (i < 2) cs.amFavorites.add(am(freq));
        }
        for (int i = 0; i < 8; i++) {
            Dab d = new Dab(0xF100 + i, "DAB" + i, "Mux", 0xE001, i);
            cs.dabStations.add(d);
            if (i < 3) cs.dabFavorites.add(d);
        }
        int[] types = {
                BridgeProtocol.TYPE_FM, BridgeProtocol.TYPE_DAB, BridgeProtocol.TYPE_AM, BridgeProtocol.TYPE_COLLECTION,
                BridgeProtocol.TYPE_FM_ALL, BridgeProtocol.TYPE_DAB_ALL, BridgeProtocol.TYPE_AM_ALL,
                BridgeProtocol.TYPE_FM_FAVS, BridgeProtocol.TYPE_DAB_FAVS, BridgeProtocol.TYPE_AM_FAVS
        };
        List<String> expected = new ArrayList<>();
        for (int t : types) expected.add(BridgeModel.signature(BridgeModel.list(c, cs, t)));

        cs.fmFavCalls = cs.amFavCalls = cs.dabFavCalls = 0;
        BridgeModel.ListCache cache = new BridgeModel.ListCache();
        for (int i = 0; i < types.length; i++) {
            assertEquals("type " + types[i], expected.get(i),
                    BridgeModel.signature(BridgeModel.list(c, cs, types[i], cache)));
        }
        assertTrue("trop d'appels FM getFavoriteForBand : " + cs.fmFavCalls, cs.fmFavCalls <= 2);
        assertTrue("trop d'appels AM getFavoriteForBand : " + cs.amFavCalls, cs.amFavCalls <= 2);
        assertTrue("trop d'appels DAB getDabFavorite : " + cs.dabFavCalls, cs.dabFavCalls <= 3);

        // Même équivalence en mode ★ Favoris (favOnly = true)
        Stations.setFavOnly(c, true);
        List<String> expectedFav = new ArrayList<>();
        for (int t : types) expectedFav.add(BridgeModel.signature(BridgeModel.list(c, cs, t)));
        cs.fmFavCalls = cs.amFavCalls = cs.dabFavCalls = 0;
        BridgeModel.ListCache favCache = new BridgeModel.ListCache();
        for (int i = 0; i < types.length; i++) {
            assertEquals("favOnly type " + types[i], expectedFav.get(i),
                    BridgeModel.signature(BridgeModel.list(c, cs, types[i], favCache)));
        }
        assertTrue("favOnly FM : " + cs.fmFavCalls, cs.fmFavCalls <= 2);
        assertTrue("favOnly AM : " + cs.amFavCalls, cs.amFavCalls <= 2);
        assertTrue("favOnly DAB : " + cs.dabFavCalls, cs.dabFavCalls <= 3);
    }

    /** #37 : DabFavIndex reproduit exactement Stations.favoriteOf et Stations.dabFavoriteOrderKey (y compris autre ville). */
    @Test public void dabFavIndexMatchesFavoriteOfAndOrderKey() {
        Follow.context = c;
        DabCodes.reset();
        Stations.reset();
        try {
            Dab direct = new Dab(0xF201, "FIP", "Paris", 0xF00C, 5);
            Dab home = new Dab(0x1002, "triple j", "ABC Canberra", 0x1101, 5);
            Dab local = new Dab(0x3002, "triple j", "ABC Melbourne", 0x3101, 7);
            Dab remembered = new Dab(0x4002, "triple j", "ABC Sydney", 0x4101, 8);
            Dab other = new Dab(0x3003, "Double J", "ABC Melbourne", 0x3101, 7);
            st.dabFavorites.addAll(Arrays.asList(direct, home));
            st.dabStations.addAll(Arrays.asList(direct, local, other));
            DabCodes.received(c, home, remembered);

            // Avant la première liste du tuner (!live) : DabFavIndex suit strictement Stations.favoriteOf
            Stations.DabFavIndex coldIdx = Stations.dabFavIndex(st);
            for (Dab d : Arrays.asList(direct, home, local, remembered, other)) {
                assertEquals("cold fav " + d, Stations.favoriteOf(st, d, 4) != null, coldIdx.isFavorite(d));
                assertEquals("cold orderKey " + d, Stations.dabFavoriteOrderKey(st, d), coldIdx.orderKey(d));
            }

            // Après liste live du tuner : le favori d'une autre ville pointe sur la station locale
            Stations.given(new ArrayList<Object>(st.dabStations));
            Stations.DabFavIndex idx = Stations.dabFavIndex(st);
            for (Dab d : Arrays.asList(direct, home, local, remembered, other)) {
                assertEquals("fav " + d, Stations.favoriteOf(st, d, 4) != null, idx.isFavorite(d));
                assertEquals("orderKey " + d, Stations.dabFavoriteOrderKey(st, d), idx.orderKey(d));
            }
            assertTrue(idx.isFavorite(direct));
            assertTrue(idx.isFavorite(local));
            assertTrue(idx.isFavorite(remembered));
            assertFalse(idx.isFavorite(other));
            assertEquals(0x1002L, idx.orderKey(local));
        } finally {
            Follow.context = null;
            DabCodes.reset();
            Stations.reset();
        }
    }
}
