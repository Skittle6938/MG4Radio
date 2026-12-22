package app.mg4dash.radiodash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.os.Handler;
import android.os.SystemClock;

import com.android.car.radio.service.RadioStation;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Favoris FM qui suivent leur station d'une ville à l'autre, par son code RDS (MG4Radio #33). */
public class FollowTest {
    private static final int NRJ = 0xF220, RTL = 0xF211, FIP = 0xF204;
    /** Deux antennes régionales de la même station : seul le deuxième chiffre du code change. */
    private static final int ICI_PARIS = 0xF501, ICI_NORD = 0xF601;
    private static final long S = 1000, MIN = 60 * S;

    private FakeContext c;
    private FakeStorage st;
    private Radio radio;
    private Follow.Source real;

    /** Ce que la radio sait, comme FmLogo : dernier code reçu par fréquence, et quand. */
    private static class Radio implements Follow.Source {
        final Map<Integer, Integer> codes = new HashMap<>(), live = new HashMap<>();
        final Map<Integer, Long> minutes = new HashMap<>(), at = new HashMap<>();
        final List<Integer> tuned = new ArrayList<>();
        final Map<String, String> names = new HashMap<>();
        int listening = -1;

        @Override public String name(Context x, int pi) { String n = names.get(FmLogo.cacheKey("FR", pi)); return n == null ? "" : n; }
        @Override public boolean nameSuits(Context x, int pi, String name) { return !FmLogo.wrongName(FmLogo.cacheKey("FR", pi), name, names); }
        @Override public Map<Integer, Integer> codes(Context x) { return codes; }
        @Override public Map<Integer, Long> minutes(Context x) { return minutes; }
        @Override public int listening(Context x) { return listening; }
        @Override public int live(int khz) { Integer p = live.get(khz); return p == null ? 0 : p; }
        @Override public long liveAge(int khz) { Long t = at.get(khz); return t == null ? -1 : Follow.now() - t; }
        @Override public boolean regional(Context x) { return true; }
        @Override public void tune(int khz) { tuned.add(khz); listening = khz; }

        /** Station déjà entendue sur cette fréquence, à cette minute (avant le démarrage de la radio). */
        void known(int khz, int pi, long minute) { codes.put(khz, pi); minutes.put(khz, minute); }
    }

    @Before public void setUp() {
        c = new FakeContext();
        st = new FakeStorage();
        radio = new Radio();
        real = Follow.source;
        Follow.source = radio;
        Follow.context = c;
        SystemClock.now = 100 * MIN;
        Follow.reset();
    }

    @After public void tearDown() {
        Follow.source = real;
        Follow.context = null;
        Follow.reset();
        Handler.clear();
        SystemClock.now = -1;
    }

    /** Le tuner donne un code pour cette fréquence. */
    private void rds(int khz, int pi) {
        radio.live.put(khz, pi);
        radio.at.put(khz, SystemClock.now);
        radio.known(khz, pi, SystemClock.now / MIN);
        Follow.heard(khz, pi);
        Handler.advance(0);
    }

    private void seconds(int n) { Handler.advance(n * S); }

    /** Secondes d'écoute avec cette force de signal, donnée toutes les 2 s. */
    private void listen(int n, int strength) {
        for (int i = 0; i < n; i++) {
            if (i % 2 == 1) Follow.signal(strength);
            seconds(1);
        }
    }

    private void favourite(int khz, String name, int pi) {
        st.fmFavorites.add(name == null ? RadioStation.fm(khz) : RadioStation.fm(khz, name));
        if (pi != 0) c.radioDash().values.put(Follow.PI_KEY + khz, pi);
    }

    /** Case touchée : la fréquence du favori est accordée, sa station vérifiée. */
    private void touch(int khz) {
        radio.listening = khz;
        Follow.aimFm(c, st, khz);
    }

    private List<Integer> tiles() throws Exception {
        List<Integer> out = new ArrayList<>();
        for (Object o : Stations.favorites(st, 1)) out.add(Stations.channel(o));
        return out;
    }

    /** NRJ en favori sur 100.3 (Paris). Ici, 100.3 porte RTL et NRJ est sur 104.1. */
    private void nrjElsewhere() {
        favourite(100300, "NRJ", NRJ);
        radio.known(100300, RTL, 90);
        radio.known(104100, NRJ, 91);
    }

    // ── Ordre des fréquences ──

    @Test public void theLastThatWorkedThenTheOthersMostRecentFirst() {
        radio.known(100300, NRJ, 10);
        radio.known(104100, NRJ, 30);
        radio.known(95200, NRJ, 20);
        radio.known(88000, NRJ, 5);
        assertEquals("la dernière qui a marché, même si une autre a été entendue depuis",
                Arrays.asList(95200, 104100, 100300, 88000), Follow.order(100300, 95200, NRJ, true, radio.codes, radio.minutes));
        assertEquals("aucune autre n'a servi : celle enregistrée d'abord",
                Arrays.asList(100300, 104100, 95200, 88000), Follow.order(100300, 100300, NRJ, true, radio.codes, radio.minutes));
    }

    /** Règle du propriétaire (22/12/2026) : la même fréquence sert à d'autres radios ailleurs, elle ne suffit jamais. */
    @Test public void aFrequencyHeardWithAnotherStationIsNeverProposed() {
        radio.known(100300, RTL, 40);
        radio.known(104100, RTL, 41);
        radio.known(95200, NRJ, 20);
        assertEquals("celle enregistrée reste possible, en dernier",
                Arrays.asList(95200, 100300), Follow.order(100300, 104100, NRJ, true, radio.codes, radio.minutes));
        assertEquals("code pas encore connu : une simple fréquence",
                Collections.singletonList(100300), Follow.order(100300, 95200, 0, true, radio.codes, radio.minutes));
    }

    @Test public void backHomeTheSavedFrequencyIsFirstAgain() {
        radio.known(104100, NRJ, 1000);
        radio.known(100300, NRJ, 1005);
        assertEquals("deux émetteurs reçus en même temps : pas de va-et-vient",
                104100, (int) Follow.order(100300, 104100, NRJ, true, radio.codes, radio.minutes).get(0));
        radio.known(100300, NRJ, 1010);
        assertEquals(100300, (int) Follow.order(100300, 104100, NRJ, true, radio.codes, radio.minutes).get(0));
    }

    /** « Rester sur la version régionale (REG) », réglage d'origine : ICI Paris ne devient jamais une autre ICI. */
    @Test public void regionalStationsFollowTheRegSetting() {
        assertEquals(Follow.SAME, Follow.match(ICI_PARIS, ICI_PARIS));
        assertEquals(Follow.REGION, Follow.match(ICI_PARIS, ICI_NORD));
        assertEquals(Follow.OTHER, Follow.match(ICI_PARIS, NRJ));
        radio.known(100300, RTL, 40);
        radio.known(104100, ICI_NORD, 30);
        assertEquals(Collections.singletonList(100300), Follow.order(100300, 100300, ICI_PARIS, true, radio.codes, radio.minutes));
        assertEquals(Arrays.asList(104100, 100300), Follow.order(100300, 100300, ICI_PARIS, false, radio.codes, radio.minutes));
    }

    // ── Cases et étoile ──

    @Test public void theTileIsOnTheFrequencyOfHere() throws Exception {
        nrjElsewhere();
        assertEquals(Collections.singletonList(104100), tiles());
        assertSame("l'étoile reste allumée, pour le favori enregistré", st.fmFavorites.get(0), Stations.favoriteOf(st, RadioStation.fm(104100), 1));
        assertNull("RTL, sur la fréquence enregistrée, n'est pas un favori", Stations.favoriteOf(st, RadioStation.fm(100300), 1));
        assertEquals("favori enregistré inchangé", 100300, st.fmFavorites.get(0).getChannelNumber());
    }

    @Test public void withoutAnyFrequencyHereTheTileKeepsTheNameOfItsStation() {
        favourite(100300, "nrj", NRJ);
        radio.known(100300, RTL, 90);
        c.radioDash().values.put(Stations.NAME_KEY + 100300, "RTL");
        Follow.Fm f = Stations.fmFavorites(c, st).get(0);
        assertEquals(100300, f.khz);
        assertTrue(f.other);
        assertEquals("nom gardé avec le favori", "nrj", Stations.name(c, f));
        names();
        assertEquals("nom reçu avec son code", "NRJ", Stations.name(c, f));
    }

    /** 104.1 : enregistrée ailleurs pour RTL, elle porte ici NRJ. */
    @Test public void twoFavouritesOnOneFrequency() throws Exception {
        nrjElsewhere();
        favourite(104100, "RTL", RTL);
        assertEquals("NRJ sur 104.1, RTL sur 100.3 : chacun sa fréquence", Arrays.asList(104100, 100300), tiles());
        radio.known(100300, FIP, 92);
        List<Follow.Fm> all = Stations.fmFavorites(c, st);
        assertEquals(104100, all.get(0).khz);
        assertEquals("RTL n'est plus connue ici : sa fréquence enregistrée, celle de NRJ", 104100, all.get(1).khz);
        assertTrue(Follow.owns(all, 0));
        assertFalse(Follow.owns(all, 1));
        assertEquals("un seul arrêt pour ◀ ▶", Collections.singletonList(104100), tiles());
        assertEquals(100300, Follow.khzOf(Stations.favoriteOf(st, RadioStation.fm(104100), 1)));
        Stations.setFavorite(st, RadioStation.fm(104100), 1, false);
        assertEquals("l'étoile du lecteur retire NRJ, pas RTL", 1, st.fmFavorites.size());
        assertEquals(104100, st.fmFavorites.get(0).getChannelNumber());
        assertEquals("ce que l'autre avait appris reste", RTL, c.radioDash().getInt(Follow.PI_KEY + 104100, 0));
        assertFalse(c.radioDash().contains(Follow.PI_KEY + 100300));
    }

    @Test public void amFavouritesStayFrequencies() throws Exception {
        st.amFavorites.add(new RadioStation(999, 0, 0, null));
        radio.known(999, NRJ, 90);
        assertEquals(999, Stations.channel(Stations.favorites(st, 0).get(0)));
        assertEquals(1, Stations.favoritesAt(st, 999, 0).size());
        assertEquals(0, c.radioDash().writes);
    }

    // ── Code du favori ──

    @Test public void theCodeIsLearnedOnceThenKept() {
        favourite(100300, "NRJ", 0);
        radio.known(100300, NRJ, 90);
        assertEquals(NRJ, Stations.fmFavorites(c, st).get(0).pi);
        radio.known(100300, RTL, 95);   // une autre ville
        assertEquals(NRJ, Stations.fmFavorites(c, st).get(0).pi);
        for (int i = 0; i < 1000; i++) Stations.favorites(st, 1);
        assertEquals(1, c.radioDash().writes);
    }

    private void names() {
        radio.names.put("FR_F211", "RTL");
        radio.names.put("FR_F220", "NRJ");
    }

    /** Mise à jour installée dans une autre ville : 100.3 y a déjà été entendue avec RTL, le favori s'appelle NRJ. */
    @Test public void theCodeOfAnotherCityIsNotLearned() {
        names();
        favourite(100300, "NRJ", 0);
        radio.known(100300, RTL, 90);
        assertEquals(0, Stations.fmFavorites(c, st).get(0).pi);
        radio.known(100300, NRJ, 95);   // de retour
        assertEquals(NRJ, Stations.fmFavorites(c, st).get(0).pi);
    }

    /** En passant vite d'un favori à l'autre, la radio laisse parfois le nom du précédent sur le suivant : il ne compte pas. */
    @Test public void aNameLeftByAnotherFavouriteDoesNotMatter() {
        names();
        favourite(100300, "NRJ", NRJ);
        radio.known(100300, NRJ, 90);
        favourite(104300, "NRJ", 0);
        radio.known(104300, RTL, 91);
        assertEquals(RTL, Stations.fmFavorites(c, st).get(1).pi);
    }

    @Test public void withoutRdsAFavouriteStaysAFrequency() throws Exception {
        favourite(89100, null, 0);
        assertEquals(Collections.singletonList(89100), tiles());
        touch(89100);
        assertNull(Follow.hunt);
        assertEquals(0, c.radioDash().writes);
    }

    /** Étoile mise maintenant : jamais le code qu'une autre ville avait laissé sur cette fréquence. */
    @Test public void aNewStarWaitsForItsOwnCode() {
        radio.known(97400, RTL, 50);
        Stations.setFavorite(st, RadioStation.fm(97400), 1, true);
        assertEquals(0, Stations.fmFavorites(c, st).get(0).pi);
        rds(97400, NRJ);
        assertEquals(NRJ, Stations.fmFavorites(c, st).get(0).pi);
    }

    /** Le tuner ne redit pas le code pendant l'écoute : donné peu avant l'étoile, il est bon ; donné bien avant, non. */
    @Test public void aNewStarTakesTheCodeOfTheStationPlaying() {
        rds(97400, NRJ);
        SystemClock.now += 10 * MIN;
        Stations.setFavorite(st, RadioStation.fm(97400), 1, true);
        assertEquals(NRJ, Stations.fmFavorites(c, st).get(0).pi);
        rds(91300, RTL);
        SystemClock.now += 5 * 60 * MIN;   // 5 h de route plus tard, même fréquence
        Stations.setFavorite(st, RadioStation.fm(91300), 1, true);
        assertEquals(0, Stations.fmFavorites(c, st).get(1).pi);
    }

    @Test public void theStarOffForgetsWhatTheFavouriteLearned() {
        nrjElsewhere();
        c.radioDash().values.put(Follow.AT_KEY + 100300, 104100);
        Stations.setFavorite(st, RadioStation.fm(104100), 1, false);
        assertTrue(st.fmFavorites.isEmpty());
        assertFalse(c.radioDash().contains(Follow.PI_KEY + 100300));
        assertFalse(c.radioDash().contains(Follow.AT_KEY + 100300));
    }

    // ── Vérification de la fréquence choisie ──

    @Test public void theRightCodeConfirmsAndIsRemembered() {
        nrjElsewhere();
        touch(104100);
        assertNotNull(Follow.hunt);
        seconds(5);
        rds(104100, NRJ);
        assertNull(Follow.hunt);
        assertEquals("première de la prochaine fois, même voiture éteinte", 104100, c.radioDash().getInt(Follow.AT_KEY + 100300, 0));
        assertTrue(radio.tuned.isEmpty());
        int writes = c.radioDash().writes;
        for (int i = 0; i < 50; i++) { touch(104100); seconds(5); rds(104100, NRJ); }
        assertEquals("rien à réécrire", writes, c.radioDash().writes);
    }

    @Test public void anotherStationThereTriesTheNextFrequency() throws Exception {
        nrjElsewhere();
        radio.known(95200, NRJ, 80);
        touch(104100);
        seconds(5);
        rds(104100, FIP);
        assertTrue("d'abord confirmé", radio.tuned.isEmpty());
        seconds(2);
        assertEquals(Collections.singletonList(95200), radio.tuned);
        assertEquals("la case suit l'essai en cours", Collections.singletonList(95200), tiles());
        seconds(6);
        rds(95200, NRJ);
        assertNull(Follow.hunt);
        assertEquals(95200, c.radioDash().getInt(Follow.AT_KEY + 100300, 0));
        assertEquals(Collections.singletonList(95200), tiles());
    }

    @Test public void receivedNowhereTheRadioGoesBackToTheChosenFrequency() {
        nrjElsewhere();
        radio.known(95200, NRJ, 80);
        touch(104100);
        seconds(5); rds(104100, FIP); seconds(2);   // vers 95.2
        seconds(5); rds(95200, FIP); seconds(2);    // vers 100.3, celle enregistrée
        seconds(5); rds(100300, RTL); seconds(2);
        assertEquals(Arrays.asList(95200, 100300, 104100), radio.tuned);
        assertNull(Follow.hunt);
    }

    /** Juste après un accord, le tuner peut encore donner le code de la station d'avant. */
    @Test public void aCodeRightAfterTuningIsIgnored() {
        nrjElsewhere();
        touch(104100);
        seconds(1);
        rds(104100, RTL);
        radio.known(104100, NRJ, 100);
        seconds(5);
        assertTrue(radio.tuned.isEmpty());
        assertNotNull("toujours en attente de son code", Follow.hunt);
    }

    @Test public void aCodeDeniedAtOnceChangesNothing() {
        nrjElsewhere();
        touch(104100);
        seconds(5);
        rds(104100, RTL);
        SystemClock.now += S;
        rds(104100, NRJ);
        seconds(5);
        assertTrue(radio.tuned.isEmpty());
        assertNull(Follow.hunt);
    }

    /** Codes reçus jusqu'à 14 s après l'accord sur la voiture : une fréquence bien reçue n'est jamais quittée faute de code. */
    @Test public void aStrongFrequencyWithoutCodeIsKept() {
        nrjElsewhere();
        touch(104100);
        listen(60, 70);
        assertTrue(radio.tuned.isEmpty());
        assertNull(Follow.hunt);
    }

    @Test public void anEmptyFrequencyIsLeftFast() {
        nrjElsewhere();
        touch(104100);
        listen(6, 16);
        assertTrue(radio.tuned.isEmpty());
        listen(4, 16);
        assertEquals(Collections.singletonList(100300), radio.tuned);
    }

    @Test public void aWeakFrequencyWithoutCodeIsLeftLater() {
        nrjElsewhere();
        touch(104100);
        listen(24, 48);
        assertTrue(radio.tuned.isEmpty());
        listen(2, 48);
        assertEquals(Collections.singletonList(100300), radio.tuned);
    }

    /** Station confirmée ici il y a peu : un parking ou un tunnel ne la fait pas quitter. */
    @Test public void aFrequencyConfirmedLatelyIsNotLeftForAWeakSignal() {
        nrjElsewhere();
        rds(104100, NRJ);
        SystemClock.now += 5 * MIN;
        touch(104100);
        listen(60, 16);
        assertTrue(radio.tuned.isEmpty());
        assertNull(Follow.hunt);
        SystemClock.now += 5 * 60 * MIN;   // confirmée ce matin, 5 h de route depuis
        touch(104100);
        listen(10, 16);
        assertEquals(Collections.singletonList(100300), radio.tuned);
    }

    @Test public void anotherFrequencyWithoutCodeIsNotTheRightOne() {
        nrjElsewhere();
        radio.known(95200, NRJ, 80);
        touch(104100);
        seconds(5); rds(104100, RTL); seconds(2);
        assertEquals(Collections.singletonList(95200), radio.tuned);
        listen(14, 70);
        assertEquals(1, radio.tuned.size());
        listen(2, 70);
        assertEquals("15 s sans code", Arrays.asList(95200, 100300), radio.tuned);
    }

    /** Le tuner ne redonne pas toujours le code en revenant sur une fréquence : celui déjà donné ici compte. */
    @Test public void aCodeGivenEarlierCountsWhenTheTunerStaysSilent() {
        nrjElsewhere();
        radio.known(95200, NRJ, 80);
        radio.live.put(95200, NRJ);
        touch(104100);
        seconds(5); rds(104100, RTL); seconds(2);
        listen(16, 70);
        assertEquals(Collections.singletonList(95200), radio.tuned);
        assertNull(Follow.hunt);
        assertEquals(95200, c.radioDash().getInt(Follow.AT_KEY + 100300, 0));
    }

    /** Station régionale déjà choisie : son code change parfois dans la journée, elle n'est pas quittée pour autant. */
    @Test public void aRegionalVariantOnTheChosenFrequencyIsFine() {
        favourite(100300, "ICI", ICI_PARIS);
        radio.known(100300, ICI_PARIS, 90);
        radio.known(104100, ICI_PARIS, 80);
        touch(100300);
        seconds(5);
        rds(100300, ICI_NORD);
        assertNull(Follow.hunt);
        assertTrue(radio.tuned.isEmpty());
    }

    @Test public void triesAreBounded() {
        favourite(100300, "NRJ", NRJ);
        radio.known(100300, RTL, 95);
        for (int i = 0; i < 10; i++) radio.known(90000 + i * 200, NRJ, 50 + i);
        touch(91800);
        for (int i = 0; i < 20 && Follow.hunt != null; i++) { int khz = Follow.hunt.khz; seconds(5); rds(khz, RTL); seconds(2); }
        assertNull(Follow.hunt);
        assertEquals(Follow.MAX_TRIES + 1, radio.tuned.size());
        assertEquals("retour à la fréquence choisie", 91800, (int) radio.tuned.get(radio.tuned.size() - 1));
    }

    /** Arrivée dans une autre ville : chaque favori ne cherche qu'une fois, les fréquences ratées ne sont pas reprises. */
    @Test public void aFrequencyThatFailedIsNotTriedAgainForAnHour() {
        favourite(100300, "NRJ", NRJ);
        radio.known(100300, NRJ, 90);
        radio.known(104100, NRJ, 80);
        radio.known(95200, NRJ, 70);
        touch(100300);
        listen(10, 16);                 // 100.3 vide : 104.1
        listen(4, 16);                  // 104.1 vide : 95.2
        seconds(5); rds(95200, NRJ);
        assertEquals(Arrays.asList(104100, 95200), radio.tuned);
        radio.tuned.clear();
        SystemClock.now += 10 * MIN;
        touch(95200);
        seconds(5); rds(95200, RTL); seconds(2);
        assertTrue("les deux autres viennent de rater", radio.tuned.isEmpty());
        assertNull(Follow.hunt);
    }

    // ── L'utilisateur garde la main ──

    @Test public void tuningElsewhereStopsEverything() {
        nrjElsewhere();
        touch(104100);
        seconds(3);
        radio.listening = 91000;          // le cadran
        seconds(1);
        assertNull(Follow.hunt);
        listen(30, 16);
        assertTrue(radio.tuned.isEmpty());
    }

    @Test public void pauseOrAnotherBandStopsEverything() {
        nrjElsewhere();
        touch(104100);
        radio.listening = -1;             // la bande met quelques secondes à être notée
        seconds(4);
        assertNotNull(Follow.hunt);
        seconds(4);
        assertNull(Follow.hunt);
        assertTrue(radio.tuned.isEmpty());
    }

    @Test public void aFrequencyThatIsNoFavouriteHereIsNeverLeft() {
        nrjElsewhere();
        touch(91000);
        assertNull(Follow.hunt);
        touch(100300);                    // celle enregistrée, mais c'est RTL ici
        assertNull(Follow.hunt);
    }

    @Test public void theSameTileTouchedAgainGoesOn() {
        nrjElsewhere();
        radio.known(95200, NRJ, 80);
        touch(104100);
        seconds(5); rds(104100, RTL); seconds(2);
        Follow.Hunt h = Follow.hunt;
        touch(95200);
        assertSame(h, Follow.hunt);
        assertTrue("104.1 n'est pas reprise", h.tried.contains(104100));
    }

    @Test public void nextAndPreviousCheckTheStationToo() throws Exception {
        nrjElsewhere();
        favourite(97400, "FIP", FIP);
        st.fmChannel = 97400;
        assertEquals(104100, Stations.channel(Stations.next(c, st, 1, true)));
        assertNotNull(Follow.hunt);
        assertEquals(100300, Follow.hunt.saved);
        Stations.setFavOnly(c, false);
        Follow.hunt = null;
        Stations.next(c, st, 1, true);
        assertNull("toutes les stations : une fréquence, pas un favori", Follow.hunt);
    }

    // ── Nom du favori ──

    /** La radio enregistre le nom RDS du moment : jamais celui de la station d'une autre ville. */
    @Test public void theNameOfAnotherStationIsNotTaken() {
        nrjElsewhere();
        Object nrj = st.fmFavorites.get(0);
        assertTrue("code pas encore reçu depuis le démarrage", Follow.foreign(c, nrj));
        rds(100300, RTL);
        assertTrue(Follow.foreign(c, nrj));
        rds(100300, NRJ);
        assertFalse(Follow.foreign(c, nrj));
        favourite(89100, "x", 0);
        assertFalse("sans code connu, comme avant", Follow.foreign(c, st.fmFavorites.get(1)));
        assertFalse(Follow.foreign(null, nrj));
    }
}
