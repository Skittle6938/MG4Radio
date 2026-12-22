package app.mg4dash.radiodash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.os.SystemClock;

import com.android.car.radio.service.RadioDabStation;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Codes DAB+ gardés avec un favori : ordre, texte écrit, écritures (MG4Radio #33). */
public class DabCodesTest {
    private static final long MIN = 60_000L;
    /** triple j à Canberra, à Melbourne et à Sydney : trois services. */
    private static final RadioDabStation CANBERRA = dab("triple j", 0x1301, 0x1001, 5), MELBOURNE = dab("triple j", 0x1302, 0x1002, 8),
            SYDNEY = dab("triple j", 0x1303, 0x1003, 11);

    private final FakeContext c = new FakeContext();

    private static RadioDabStation dab(String name, long sid, int eid, int index) { return new RadioDabStation(3, name, sid, "Mux " + eid, eid, index, 1, 7); }

    @Before public void setUp() { SystemClock.now = 100 * MIN; DabCodes.reset(); }
    @After public void tearDown() { DabCodes.reset(); SystemClock.now = -1; }

    private List<Integer> eids() {
        List<Integer> out = new ArrayList<>();
        for (DabCodes.Code k : DabCodes.of(c, CANBERRA)) out.add(k.ensembleId);
        return out;
    }

    private String written() { return c.radioDash().getString(DabCodes.KEY + 0x1301, null); }

    /** Voiture éteinte puis rallumée : seul ce qui est écrit reste. */
    private void restart() { DabCodes.reset(); }

    @Test public void theLastThatWorkedIsFirstEvenAfterARestart() {
        assertEquals("un seul code : le sien", Arrays.asList(0x1001), eids());
        DabCodes.received(c, CANBERRA, MELBOURNE);
        assertEquals(Arrays.asList(0x1002, 0x1001), eids());
        restart();
        assertEquals(Arrays.asList(0x1002, 0x1001), eids());
        SystemClock.now += 20 * MIN;
        DabCodes.received(c, CANBERRA, SYDNEY);
        DabCodes.received(c, CANBERRA, MELBOURNE);
        assertEquals(Arrays.asList(0x1002, 0x1003, 0x1001), eids());
    }

    /** Entre deux villes, la station est captée sous les deux codes : celui qu'on écoute reste devant. */
    @Test public void anotherCodeHeardAtTheSameTimeWaitsBehind() {
        DabCodes.also(c, CANBERRA, MELBOURNE);
        assertEquals(Arrays.asList(0x1001, 0x1002), eids());
        DabCodes.also(c, CANBERRA, SYDNEY);
        assertEquals(Arrays.asList(0x1001, 0x1003, 0x1002), eids());
        int writes = c.radioDash().writes;
        SystemClock.now += 20 * MIN;
        DabCodes.also(c, CANBERRA, MELBOURNE);
        DabCodes.also(c, CANBERRA, CANBERRA);
        assertEquals("déjà connu : l'ordre ne change pas", Arrays.asList(0x1001, 0x1003, 0x1002), eids());
        SystemClock.now += 20 * MIN;
        DabCodes.also(c, CANBERRA, MELBOURNE);
        assertTrue(c.radioDash().writes <= writes + 1);
    }

    /** Tout ce qu'il faut au tuner pour accorder la station sans la liste ni un nouveau scan. */
    @Test public void aKeptCodeGivesBackTheWholeStation() {
        DabCodes.Code k = DabCodes.Code.parse(DabCodes.Code.of(MELBOURNE).line());
        RadioDabStation st = (RadioDabStation) k.station();
        assertEquals("triple j", st.getServiceName());
        assertEquals(0x1302, st.getServiceId());
        assertEquals("Mux 4098", st.getEnsembleName());
        assertEquals(0x1002, st.getEnsembleId());
        assertEquals(8, st.getFrequencyIndex());
        assertEquals(3, st.getPty());
        assertEquals(1, st.getType());
        assertEquals(7, st.getFrequencyChannel());
        assertTrue(DabCodes.same(st, MELBOURNE));
    }

    /** Station nationale : même service partout, sur un autre multiplex et une autre fréquence. */
    @Test public void theSameServiceOnAnotherMultiplexIsAnotherCode() {
        RadioDabStation paris = dab("NRJ", 0xF220, 0xF01D, 21), lille = dab("NRJ", 0xF220, 0xF02A, 3);
        assertFalse(DabCodes.same(paris, lille));
        DabCodes.received(c, paris, lille);
        assertEquals(2, DabCodes.of(c, paris).size());
        assertTrue(DabCodes.of(c, paris).get(0).is(lille));
    }

    @Test public void unreadableTextIsIgnored() {
        assertTrue(DabCodes.parse(null).isEmpty());
        assertTrue(DabCodes.parse("").isEmpty());
        assertEquals(1, DabCodes.parse("n'importe quoi\n0;0;1;1;0;0;zéro;x\n" + DabCodes.Code.of(SYDNEY).line() + "\n12;a;1;1;0;0;n;e").size());
        RadioDabStation odd = dab("a;b\nc", 0x1305, 0x1005, 1);
        List<DabCodes.Code> back = DabCodes.parse(DabCodes.text(Arrays.asList(DabCodes.Code.of(odd), DabCodes.Code.of(SYDNEY))));
        assertEquals(2, back.size());
        assertEquals("a b c", back.get(0).name);
        assertEquals("Mux 4101", back.get(0).ensemble);
    }

    @Test public void onlyTheTwelveMostRecentAreKept() {
        for (int i = 0; i < 30; i++) DabCodes.received(c, CANBERRA, dab("triple j", 0x1301, 0x2000 + i, i));
        assertEquals(DabCodes.MAX, DabCodes.of(c, CANBERRA).size());
        assertEquals(0x2000 + 29, DabCodes.of(c, CANBERRA).get(0).ensembleId);
        assertEquals(0x2000 + 19, DabCodes.of(c, CANBERRA).get(DabCodes.MAX - 2).ensembleId);
        assertTrue("celui du favori enregistré reste, même ancien", DabCodes.of(c, CANBERRA).get(DabCodes.MAX - 1).is(CANBERRA));
    }

    // ── Écritures ──

    @Test public void aFavouriteWithOneCodeNeverWrites() {
        for (int i = 0; i < 500; i++) { SystemClock.now += MIN; DabCodes.received(c, CANBERRA, CANBERRA); }
        assertEquals(0, c.radioDash().writes);
        assertNull(written());
    }

    /** Limite entre deux villes, une journée : l'ordre change à chaque liste, l'écriture attend. */
    @Test public void changingOrderIsWrittenAtMostEveryTenMinutes() {
        for (int i = 0; i < 24 * 60; i++) {
            SystemClock.now += MIN;
            DabCodes.received(c, CANBERRA, i % 2 == 0 ? MELBOURNE : SYDNEY);
        }
        assertTrue("écritures : " + c.radioDash().writes, c.radioDash().writes <= 24 * 6 + 1);
        assertTrue(c.radioDash().writes > 0);
    }

    @Test public void theOrderNotYetWrittenIsWrittenLater() {
        DabCodes.received(c, CANBERRA, MELBOURNE);
        SystemClock.now += MIN;
        DabCodes.received(c, CANBERRA, SYDNEY);
        assertTrue("l'ordre en mémoire est à jour", DabCodes.of(c, CANBERRA).get(0).is(SYDNEY));
        assertTrue(written().startsWith(String.valueOf(0x1302)));
        SystemClock.now += 10 * MIN;
        DabCodes.received(c, CANBERRA, SYDNEY);
        assertTrue("écrit dès que le délai est passé, même sans changement", written().startsWith(String.valueOf(0x1303)));
    }

    @Test public void removingTheStarForgetsTheCodes() {
        DabCodes.received(c, CANBERRA, MELBOURNE);
        DabCodes.forget(c, CANBERRA);
        assertNull(written());
        assertEquals(Arrays.asList(0x1001), eids());
        int writes = c.radioDash().writes;
        DabCodes.forget(c, SYDNEY);
        assertEquals("rien à oublier : rien n'est écrit", writes, c.radioDash().writes);
    }

    /** Station annoncée par le tuner mais restée muette : plus proposée jusqu'à sa prochaine liste. */
    @Test public void aSilentCodeIsSkippedUntilTheNextList() {
        DabCodes.silent(DabCodes.keyOf(MELBOURNE));
        assertTrue(DabCodes.isSilent(MELBOURNE));
        assertFalse(DabCodes.isSilent(SYDNEY));
        DabCodes.newList();
        assertFalse(DabCodes.isSilent(MELBOURNE));
    }
}
