package app.mg4dash.radiodash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.android.car.radio.service.RadioDabStation;
import com.android.car.radio.service.RadioStation;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** Favourites that follow their station from one city to another (MG4Radio #33): FM by RDS code, DAB+ by code. */
public class FollowTest {
    private static final int NRJ = 0xF2E2, OTHER = 0xF211;
    private FakeContext c;
    private FakeStorage st;
    private final Map<Integer, Integer> codes = new HashMap<>();
    private final Map<Integer, Long> minutes = new HashMap<>();
    private final Map<Integer, Integer> live = new HashMap<>();
    private final List<Integer> tuned = new ArrayList<>();
    private int listening = -1;
    private Follow.Source savedSource;
    private Follow.Tuner savedTuner;

    @Before public void setUp() {
        c = new FakeContext();
        st = new FakeStorage();
        savedSource = Follow.source;
        savedTuner = Follow.tuner;
        Follow.context = c;
        Follow.clock = 1_000_000;
        Follow.clockMin = 30_000_000;
        Follow.inline = true;
        Follow.chase = null;
        ((Map<?, ?>) Statics.get(Follow.class, "bad")).clear();
        Follow.source = new Follow.Source() {
            @Override public Map<Integer, Integer> codes(Context x) { return new HashMap<>(codes); }
            @Override public Map<Integer, Long> minutes(Context x) { return new HashMap<>(minutes); }
            @Override public int listening(Context x) { return listening; }
            @Override public int live(int khz) { Integer p = live.get(khz); return p == null ? 0 : p; }
        };
        Follow.tuner = new Follow.Tuner() {
            @Override public void tune(Context svc, int khz) { tuned.add(khz); listening = khz; }
        };
    }

    @After public void tearDown() {
        Follow.inline = false;
        Follow.source = savedSource;
        Follow.tuner = savedTuner;
        Follow.context = null;
        Follow.clock = -1;
        Follow.clockMin = -1;
        Follow.chase = null;
    }

    private static List<Integer> channels(List<?> list) throws Exception {
        List<Integer> out = new ArrayList<>();
        for (Object o : list) out.add(Stations.channel(o));
        return out;
    }

    /** NRJ saved on 100.3 at home (code learned there); in another city, 100.3 carries another station and NRJ is on 104.1. */
    private void nrjInTwoCities() {
        st.fmFavorites.add(RadioStation.fm(100300));
        c.radioDash().values.put(Follow.PI_KEY + 100300, NRJ);
        codes.put(100300, OTHER);
        minutes.put(100300, 1000L);
        codes.put(104100, NRJ);
        minutes.put(104100, 2000L);
    }

    // ── FM: order of the frequencies ──

    @Test public void unknownCodeKeepsTheSavedFrequency() {
        assertEquals(Collections.singletonList(100300), Follow.order(100300, 0, codes, minutes, new HashSet<Integer>()));
    }

    @Test public void lastActiveFrequencyFirstThenTheOthersThenTheSavedOne() {
        codes.put(100300, OTHER);         // the saved frequency now carries another station
        minutes.put(100300, 3000L);
        codes.put(104100, NRJ); minutes.put(104100, 2000L);
        codes.put(95200, NRJ); minutes.put(95200, 1500L);
        assertEquals(Arrays.asList(104100, 95200, 100300), Follow.order(100300, NRJ, codes, minutes, new HashSet<Integer>()));
    }

    /** A frequency alone never counts: one heard recently with another code is no candidate. */
    @Test public void aFrequencyWithAnotherCodeIsNeverACandidate() {
        codes.put(100300, NRJ); minutes.put(100300, 1000L);
        codes.put(98000, OTHER); minutes.put(98000, 9000L);
        assertEquals(Collections.singletonList(100300), Follow.order(100300, NRJ, codes, minutes, new HashSet<Integer>()));
    }

    @Test public void skippedFrequenciesAreLeftOut() {
        nrjInTwoCities();
        assertEquals(Collections.singletonList(100300),
                Follow.order(100300, NRJ, codes, minutes, new HashSet<>(Collections.singletonList(104100))));
    }

    // ── FM: favourites on the frequency to play ──

    @Test public void favouriteTileGoesToTheLastActiveFrequency() throws Exception {
        nrjInTwoCities();
        assertEquals(Collections.singletonList(104100), channels(Stations.favorites(st, 1)));
        // The star stays on, and the saved favourite is the one found for it
        assertSame(st.fmFavorites.get(0), Stations.favoriteOf(st, RadioStation.fm(104100), 1));
    }

    @Test public void backHomeTheSavedFrequencyComesBack() throws Exception {
        nrjInTwoCities();
        codes.put(100300, NRJ);        // heard again at home with its code
        minutes.put(100300, 5000L);
        assertEquals(Collections.singletonList(100300), channels(Stations.favorites(st, 1)));
    }

    @Test public void codeIsLearnedOnceAndKept() throws Exception {
        st.fmFavorites.add(RadioStation.fm(100300));
        codes.put(100300, NRJ);
        assertEquals(NRJ, Follow.code(c, 100300));
        codes.put(100300, OTHER);     // later heard with another station on that frequency
        assertEquals(NRJ, Follow.code(c, 100300));
        assertEquals(1, c.radioDash().writes);
    }

    /** At home (the saved frequency still carries the code): the tile stays there, even if another was heard later. */
    @Test public void savedFrequencyWithItsCodeStaysFirst() throws Exception {
        st.fmFavorites.add(RadioStation.fm(100300));
        codes.put(100300, NRJ); minutes.put(100300, 1000L);
        codes.put(104100, NRJ); minutes.put(104100, 9000L);   // the same station on another frequency (AF)
        assertEquals(Collections.singletonList(100300), channels(Stations.favorites(st, 1)));
    }

    /** Two favourites never become one tile, and one star never stands for two favourites. */
    @Test public void aFavouriteNeverTakesTheFrequencyOfAnother() throws Exception {
        nrjInTwoCities();
        st.fmFavorites.add(RadioStation.fm(104100));            // another favourite saved on 104.1
        codes.put(104100, NRJ);
        assertEquals(Arrays.asList(100300, 104100), channels(Stations.favorites(st, 1)));
        Stations.setFavorite(st, RadioStation.fm(104100), 1, false);
        assertEquals(Collections.singletonList(100300), channels(new ArrayList<Object>(st.fmFavorites)));
    }

    @Test public void favouriteNeverHeardWithRdsStaysAsItIs() throws Exception {
        st.fmFavorites.add(RadioStation.fm(89100));
        assertEquals(Collections.singletonList(89100), channels(Stations.favorites(st, 1)));
        assertEquals(0, c.radioDash().writes);
    }

    @Test public void removingTheStarForgetsTheCode() {
        nrjInTwoCities();
        Follow.code(c, 100300);
        Stations.setFavorite(st, RadioStation.fm(104100), 1, false);
        assertTrue(st.fmFavorites.isEmpty());
        assertTrue(!c.radioDash().contains(Follow.PI_KEY + 100300));
    }

    @Test public void amFavouritesAreNotFollowed() throws Exception {
        st.amFavorites.add(new RadioStation(999, 0, 0, null));
        codes.put(999, NRJ);
        assertEquals(Collections.singletonList(999), channels(Stations.favorites(st, 0)));
    }

    // ── FM: check after a favourite is chosen ──

    @Test public void rightCodeConfirmsTheFrequency() {
        nrjInTwoCities();
        Follow.aimFm(c, st, 104100);
        assertNotNull(Follow.chase);
        Follow.heard(c, 104100, NRJ);
        assertNull(Follow.chase);
        assertTrue(tuned.isEmpty());
    }

    @Test public void anotherCodeTriesTheNextFrequencyThenTheSavedOne() {
        nrjInTwoCities();
        codes.put(95200, NRJ); minutes.put(95200, 1500L);
        Follow.aimFm(c, st, 104100);
        Follow.heard(c, 104100, OTHER);
        assertEquals(Collections.singletonList(95200), tuned);
        Follow.heard(c, 95200, OTHER);
        assertEquals(Arrays.asList(95200, 100300), tuned);
        Follow.heard(c, 100300, OTHER);   // even the saved one: nothing more is tried
        assertEquals(Arrays.asList(95200, 100300), tuned);
        assertNull(Follow.chase);
    }

    @Test public void noCodeOnAnotherFrequencyTriesTheNextOne() {
        nrjInTwoCities();
        Follow.aimFm(c, st, 104100);
        Follow.heard(c, 104100, NRJ);     // RadioService known
        Follow.aimFm(c, st, 104100);
        listening = 104100;
        Follow.timeout(Follow.chase);
        assertEquals(Collections.singletonList(100300), tuned);
        Follow.timeout(Follow.chase);     // no code on the saved frequency either: it stays there
        assertEquals(Collections.singletonList(100300), tuned);
        assertNull(Follow.chase);
    }

    /** The tuner does not always repeat the code on a frequency it already gave it for: that code decides. */
    @Test public void codeGivenEarlierDecidesWhenTheTunerSaysNothing() {
        nrjInTwoCities();
        Follow.heard(c, 104100, NRJ);
        Follow.aimFm(c, st, 104100);
        listening = 104100;
        live.put(104100, NRJ);
        Follow.timeout(Follow.chase);
        assertTrue(tuned.isEmpty());
        assertNull(Follow.chase);

        live.put(104100, OTHER);
        Follow.aimFm(c, st, 104100);
        Follow.timeout(Follow.chase);
        assertEquals(Collections.singletonList(100300), tuned);
    }

    @Test public void favouriteAlreadyPlayingWithItsCodeIsNotChecked() {
        nrjInTwoCities();
        listening = 104100;
        live.put(104100, NRJ);
        Follow.aimFm(c, st, 104100);
        assertNull(Follow.chase);
    }

    @Test public void theUserTuningElsewhereStopsTheCheck() {
        nrjInTwoCities();
        Follow.heard(c, 104100, NRJ);
        Follow.aimFm(c, st, 104100);
        listening = 91000;                 // the dial, meanwhile
        Follow.timeout(Follow.chase);
        assertTrue(tuned.isEmpty());
        assertNull(Follow.chase);
    }

    /** The user went to DAB+ or AM meanwhile (no FM frequency): nothing is tuned behind their back. */
    @Test public void leavingFmStopsTheCheck() {
        nrjInTwoCities();
        Follow.heard(c, 104100, NRJ);
        Follow.aimFm(c, st, 104100);
        listening = -1;
        Follow.timeout(Follow.chase);
        assertTrue(tuned.isEmpty());
        assertNull(Follow.chase);
    }

    @Test public void aFrequencyThatIsNoFavouriteIsNotChecked() {
        nrjInTwoCities();
        Follow.aimFm(c, st, 91000);
        assertNull(Follow.chase);
    }

    @Test public void aWrongFrequencyIsSkippedForAWhile() throws Exception {
        nrjInTwoCities();
        Follow.aimFm(c, st, 104100);
        Follow.heard(c, 104100, OTHER);
        assertEquals(Collections.singletonList(100300), channels(Stations.favorites(st, 1)));
        Follow.clock += Follow.BAD_MS;
        assertEquals(Collections.singletonList(104100), channels(Stations.favorites(st, 1)));
    }

    @Test public void triesAreBounded() {
        st.fmFavorites.add(RadioStation.fm(100300));
        c.radioDash().values.put(Follow.PI_KEY + 100300, NRJ);
        codes.put(100300, OTHER);
        for (int i = 0; i < 10; i++) { codes.put(90000 + i * 100, NRJ); minutes.put(90000 + i * 100, 100L + i); }
        Follow.aimFm(c, st, 90900);
        for (int i = 0; i < 20 && Follow.chase != null; i++) Follow.heard(c, Follow.chase.aimed, OTHER);
        assertTrue(tuned.size() <= Follow.MAX_TRIES);
        assertEquals(100300, (int) tuned.get(tuned.size() - 1));
    }

    // ── DAB+ ──

    private static RadioDabStation dab(long sid, String name, int freq) {
        return new RadioDabStation(10, name, sid, "Mux", 0x1234, 3, 1, freq);
    }

    @Test public void sameNameReceivedIsRememberedAndFoundByItsCodeLater() throws Exception {
        RadioDabStation canberra = dab(0xE1C221, "triple j", 202928), melbourne = dab(0xE1C222, "triple j", 206352);
        st.getDabFavorite();
        List<Object> favs = new ArrayList<>();
        favs.add(canberra);
        DabStorage s = new DabStorage(favs);
        s.list.add(melbourne);
        assertSame(melbourne, Stations.favorites(s, 4).get(0));
        // Renamed in the tuner's list: still found by its remembered code
        RadioDabStation renamed = dab(0xE1C222, "triple j Melb", 206352);
        s.list.clear();
        s.list.add(renamed);
        assertSame(renamed, Stations.favorites(s, 4).get(0));
    }

    @Test public void nothingReceivedPlaysTheCodeThatWorkedLast() {
        RadioDabStation canberra = dab(0xE1C221, "triple j", 202928), melbourne = dab(0xE1C222, "triple j", 206352);
        List<Object> favs = new ArrayList<>();
        favs.add(canberra);
        DabStorage s = new DabStorage(favs);
        s.list.add(melbourne);
        Stations.favorites(s, 4);
        s.list.clear();                   // the tuner's list does not have it any more
        Object got = Stations.favorites(s, 4).get(0);
        assertEquals(0xE1C222L, ((RadioDabStation) got).getServiceId());
        assertEquals(206352, ((RadioDabStation) got).getFrequencyChannel());
    }

    /** Tuning at once (automatic switch, MG4Dash): never a remembered code that the tuner does not receive. */
    @Test public void stationToTuneIsNeverAnUnreceivedCode() {
        RadioDabStation canberra = dab(0xE1C221, "triple j", 202928), melbourne = dab(0xE1C222, "triple j", 206352);
        List<Object> favs = new ArrayList<>();
        favs.add(canberra);
        DabStorage s = new DabStorage(favs);
        s.list.add(melbourne);
        assertSame(melbourne, Stations.here(s, canberra));
        s.list.clear();
        assertSame(canberra, Stations.here(s, canberra));
    }

    /** A same-day round trip: back home, the own code wins at once, without waiting for the write interval. */
    @Test public void sameDayRoundTripGoesBackToTheOwnCode() {
        RadioDabStation canberra = dab(0xE1C221, "triple j", 202928), melbourne = dab(0xE1C222, "triple j", 206352);
        List<Object> favs = new ArrayList<>();
        favs.add(canberra);
        DabStorage s = new DabStorage(favs);
        s.list.add(canberra);
        Stations.favorites(s, 4);
        s.list.clear(); s.list.add(melbourne);
        Follow.clockMin += 60;
        Stations.favorites(s, 4);
        s.list.clear(); s.list.add(canberra);
        Follow.clockMin += 60;
        Stations.favorites(s, 4);
        s.list.clear();
        assertSame(canberra, Stations.favorites(s, 4).get(0));
    }

    /** Clock not set yet (2019 at a cold start): nothing is written. */
    @Test public void unsetClockWritesNothing() {
        RadioDabStation canberra = dab(0xE1C221, "triple j", 202928), melbourne = dab(0xE1C222, "triple j", 206352);
        List<Object> favs = new ArrayList<>();
        favs.add(canberra);
        DabStorage s = new DabStorage(favs);
        s.list.add(melbourne);
        Follow.clockMin = 25_000_000;
        Stations.favorites(s, 4);
        assertEquals(0, c.radioDash().writes);
    }

    @Test public void ownCodeReceivedLaterWinsAgain() {
        RadioDabStation canberra = dab(0xE1C221, "triple j", 202928), melbourne = dab(0xE1C222, "triple j", 206352);
        List<Object> favs = new ArrayList<>();
        favs.add(canberra);
        DabStorage s = new DabStorage(favs);
        s.list.add(melbourne);
        Stations.favorites(s, 4);
        Follow.clockMin += Follow.SEEN_WRITE_MIN;
        s.list.clear();
        s.list.add(canberra);             // back home
        assertSame(canberra, Stations.favorites(s, 4).get(0));
        s.list.clear();
        assertSame(canberra, Stations.favorites(s, 4).get(0));
    }

    @Test public void removingTheDabStarForgetsItsCodes() {
        RadioDabStation canberra = dab(0xE1C221, "triple j", 202928), melbourne = dab(0xE1C222, "triple j", 206352);
        List<Object> favs = new ArrayList<>();
        favs.add(canberra);
        DabStorage s = new DabStorage(favs);
        s.list.add(melbourne);
        Stations.favorites(s, 4);
        assertTrue(c.radioDash().contains(Follow.DAB_KEY + 0xE1C221L));
        Stations.setFavorite(s, melbourne, 4, false);
        assertTrue(favs.isEmpty());
        assertTrue(!c.radioDash().contains(Follow.DAB_KEY + 0xE1C221L));
    }

    /** eMMC: a day of tile refreshes in another city writes the new code once, then once per SEEN_WRITE_MIN. */
    @Test public void refreshesWriteRarely() {
        RadioDabStation canberra = dab(0xE1C221, "triple j", 202928), melbourne = dab(0xE1C222, "triple j", 206352);
        List<Object> favs = new ArrayList<>();
        favs.add(canberra);
        DabStorage s = new DabStorage(favs);
        s.list.add(melbourne);
        long start = Follow.clockMin;
        for (int i = 0; i < 24 * 60; i++) { Follow.clockMin = start + i; Stations.favorites(s, 4); }
        assertTrue("writes: " + c.radioDash().writes, c.radioDash().writes <= 1 + 24 * 60 / Follow.SEEN_WRITE_MIN);
        nrjInTwoCities();
        int before = c.radioDash().writes;
        for (int i = 0; i < 1000; i++) Stations.favorites(st, 1);
        assertEquals(before, c.radioDash().writes);   // code already learned: nothing more
    }

    /** RadioStorage with RadioDabStation lists (FakeStorage has its own DAB+ type). */
    public static class DabStorage {
        final List<Object> favorites;
        final List<Object> list = new ArrayList<>();
        DabStorage(List<Object> favorites) { this.favorites = favorites; }
        public List<Object> getDabFavorite() { return favorites; }
        public List<Object> getDabStationList() { return list; }
        public void removeDabFavorite(RadioDabStation d) { favorites.remove(d); }
        public void storeDabFavorite(RadioDabStation d) { favorites.add(d); }
    }
}
