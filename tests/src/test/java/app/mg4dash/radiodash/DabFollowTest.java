package app.mg4dash.radiodash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.android.car.radio.service.RadioDabStation;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Favori DAB+ à plusieurs codes : essais, attentes et retours, avec les délais relevés sur le tuner (MG4Radio #33). */
public class DabFollowTest {
    private static final long S = 1000, MIN = 60 * S;

    /** Codes d'un favori, un par ville ; A est le dernier qui a marché. */
    private static final DabCodes.Code A = code(1), B = code(2), C = code(3), D = code(4), E = code(5), F = code(6), G = code(7);

    private static DabCodes.Code code(int n) {
        return DabCodes.Code.of(new RadioDabStation(0, "triple j", 0x1300 + n, "ABC " + n, 0x1000 + n, n, 0, n));
    }

    private final Car car = new Car();
    private final DabFollow.Round round = new DabFollow.Round(car);
    private long now = 10 * MIN;

    /** La radio et le tuner : mesures toutes les 2 s, battement chaque seconde pendant un essai, toutes les 5 s sinon. */
    private final class Car implements DabFollow.Radio {
        boolean playing = true, autoFm, fm, measures = true, sayLost;
        List<DabCodes.Code> codes = new ArrayList<>(Arrays.asList(A, B));
        final List<DabCodes.Code> captured = new ArrayList<>(), tuned = new ArrayList<>(), worked = new ArrayList<>(), silent = new ArrayList<>();
        /** Codes que l'on peut recevoir ici. */
        final Set<DabCodes.Code> here = new HashSet<>();
        DabCodes.Code on;
        long listAt = -1, tunedAt;
        int fmAsked;

        @Override public boolean playing() { return playing; }
        @Override public List<DabCodes.Code> codes() { return codes; }
        @Override public List<DabCodes.Code> captured() {
            List<DabCodes.Code> out = new ArrayList<>(captured);
            out.removeAll(silent);
            return out;
        }
        @Override public long listAge(long t) { return listAt < 0 ? Long.MAX_VALUE : t - listAt; }
        @Override public boolean autoFm() { return autoFm; }
        @Override public boolean tune(DabCodes.Code k) { tuned.add(k); on = k; tunedAt = now; return true; }
        @Override public void worked(DabCodes.Code k) {
            worked.add(k);
            codes = new ArrayList<>(codes);
            codes.remove(k);
            codes.add(0, k);
        }
        @Override public void silent(DabCodes.Code k) { silent.add(k); }
        @Override public boolean toFm(DabCodes.Code last) { fmAsked++; return fm; }

        /** Nouvelle liste du tuner : les codes qu'il capte. */
        void list(DabCodes.Code... k) {
            captured.clear();
            captured.addAll(Arrays.asList(k));
            silent.clear();
            listAt = now;
            round.list(now);
        }
    }

    /** Station du favori choisie. */
    private void choose(DabCodes.Code k) { car.on = k; car.tunedAt = now; round.start(k, now); }

    private void seconds(int n) {
        for (int i = 0; i < n; i++) {
            now += S;
            long t = now - car.tunedAt;
            if (car.measures && t % (2 * S) == 0) {
                boolean good = car.here.contains(car.on);
                round.frame(good ? 100 : 0, good || !car.sayLost ? 0 : 2, now);
            }
            if (round.state == DabFollow.TRYING || now % (5 * S) == 0) round.tick(now);
        }
    }

    private void onAir(DabCodes.Code... k) { car.here.clear(); car.here.addAll(Arrays.asList(k)); }

    // ── La station vient d'être choisie ──

    @Test public void aReceivedStationIsKept() {
        onAir(A);
        choose(A);
        seconds(30);
        assertTrue(car.tuned.isEmpty());
        assertEquals("dit une seule fois", Collections.singletonList(A), car.worked);
        assertEquals(DabFollow.PLAYING, round.state);
    }

    @Test public void aSilentCodeGivesWayToTheNextOne() {
        onAir(B);
        choose(A);
        seconds(4);
        assertTrue("deux mesures à 0 % : pas encore sûr", car.tuned.isEmpty());
        seconds(1);
        assertEquals(Collections.singletonList(B), car.tuned);
        seconds(5);
        assertEquals("le code qui marche passe en tête", Arrays.asList(B, A), car.codes);
        seconds(60);
        assertEquals("plus rien n'est essayé", Collections.singletonList(B), car.tuned);
    }

    @Test public void aCodeSaidLostGivesWayFaster() {
        car.sayLost = true;
        onAir(B);
        choose(A);
        round.frame(0, 2, now + 1_000);
        round.frame(0, 2, now + 1_700);
        assertTrue("mesures de la station d'avant", car.tuned.isEmpty());
        round.frame(0, 2, now + 3_000);
        assertTrue(car.tuned.isEmpty());
        now += 5_000;
        round.frame(0, 2, now);
        assertEquals(Collections.singletonList(B), car.tuned);
    }

    /** Relevé du 12/12/2026 : 1,7 s après l'accord, le tuner donnait encore les 100 % de la station précédente. */
    @Test public void theMeasureOfThePreviousStationIsIgnored() {
        choose(A);
        round.frame(100, 0, now + 1_700);
        assertTrue(car.worked.isEmpty());
        assertEquals(DabFollow.TRYING, round.state);
    }

    @Test public void aDegradedStationIsKeptButNotRankedFirst() {
        choose(B);
        round.frame(40, 1, now + 4_000);
        assertEquals(DabFollow.PLAYING, round.state);
        assertTrue(car.worked.isEmpty());
        round.frame(100, 0, now + 6_000);
        assertEquals(Collections.singletonList(B), car.worked);
    }

    /** Liste récente : une station qui n'y est pas n'est pas reçue, les autres codes ne sont pas essayés pour rien. */
    @Test public void aFreshListAvoidsUselessTries() {
        car.codes = new ArrayList<>(Arrays.asList(A, B, C));
        car.listAt = now;
        choose(A);
        seconds(20);
        assertTrue(car.tuned.isEmpty());
        assertEquals(DabFollow.WAITING, round.state);
        onAir(C);
        car.list(C);
        assertEquals("annoncé par le tuner : pris tout de suite", Collections.singletonList(C), car.tuned);
        seconds(5);
        assertEquals(DabFollow.PLAYING, round.state);
    }

    @Test public void anAnnouncedCodeIsTriedFirstAndGetsMoreTime() {
        car.codes = new ArrayList<>(Arrays.asList(A, B, C));
        car.captured.add(C);
        car.listAt = now;
        choose(A);
        seconds(5);
        assertEquals(Collections.singletonList(C), car.tuned);
        seconds(7);
        assertEquals(Collections.singletonList(C), car.tuned);
        seconds(1);
        assertEquals("annoncé mais muet : plus proposé avant la prochaine liste", Collections.singletonList(C), car.silent);
        assertEquals("retour au dernier code qui a marché", Arrays.asList(C, A), car.tuned);
        assertEquals(DabFollow.WAITING, round.state);
    }

    /** Sans mesure du tuner (journal illisible), rien ne dit que la station est muette : elle reste. */
    @Test public void withoutMeasuresNothingIsTried() {
        car.measures = false;
        choose(A);
        seconds(120);
        assertTrue(car.tuned.isEmpty());
    }

    @Test public void nothingIsTriedWhilePaused() {
        onAir(B);
        choose(A);
        seconds(3);
        car.playing = false;
        seconds(300);
        assertTrue(car.tuned.isEmpty());
        car.playing = true;
        seconds(4);
        assertTrue("le délai repart à la reprise", car.tuned.isEmpty());
        seconds(3);
        assertEquals(Collections.singletonList(B), car.tuned);
    }

    // ── Aucun code reçu ──

    @Test public void backToTheLastThatWorkedThenLaterAndLater() {
        car.codes = new ArrayList<>(Arrays.asList(A, B, C));
        choose(A);
        seconds(15);
        assertEquals("tous essayés, puis retour au dernier qui a marché", Arrays.asList(B, C, A), car.tuned);
        assertEquals(DabFollow.WAITING, round.state);
        car.tuned.clear();
        List<Long> rounds = new ArrayList<>();
        long from = now;
        for (int i = 0; i < 39 * 60; i++) {
            int n = car.tuned.size();
            seconds(1);
            if (car.tuned.size() > n && car.tuned.get(n) == B) { rounds.add((now - from) / MIN); from = now; }
        }
        assertEquals("1, 2, 4 puis 8 min entre les tours", Arrays.asList(1L, 2L, 4L, 8L, 8L, 8L), rounds);
        onAir(A);
        car.tuned.clear();
        seconds(60);
        assertEquals("station revenue : elle reste", DabFollow.PLAYING, round.state);
        seconds(600);
        assertTrue(car.tuned.isEmpty());
    }

    /** Beaucoup de codes : quatre par tour, et les tours suivants prennent les autres. */
    @Test public void aRoundTriesFourCodesThenTheNextOnesFollow() {
        car.codes = new ArrayList<>(Arrays.asList(A, B, C, D, E, F, G));
        choose(A);
        seconds(30);
        assertEquals(Arrays.asList(B, C, D, E, A), car.tuned);
        car.tuned.clear();
        seconds(90);
        assertEquals(Arrays.asList(F, G, A), car.tuned);
        car.tuned.clear();
        seconds(180);
        assertEquals("tous essayés : on reprend du début", Arrays.asList(B, C, D, E, A), car.tuned);
    }

    @Test public void theFmTakesOverWhenAutoFmIsOn() {
        car.fm = car.autoFm = true;
        choose(A);
        seconds(5);
        assertEquals(Collections.singletonList(B), car.tuned);
        assertEquals(0, car.fmAsked);
        seconds(5);
        assertEquals(1, car.fmAsked);
        assertEquals(DabFollow.IDLE, round.state);
        assertEquals("pas de retour en DAB+ d'ici : la bascule s'en charge", Collections.singletonList(B), car.tuned);
    }

    // ── La station est perdue en route ──

    @Test public void aStationLostOnTheRoadJumpsToTheAnnouncedCode() {
        onAir(A);
        round.play(A, now);
        car.on = A;
        car.tunedAt = now;
        seconds(20);
        car.list(A);
        onAir();
        seconds(10);
        assertTrue(car.tuned.isEmpty());
        onAir(B);
        car.list(B);
        assertEquals(Collections.singletonList(B), car.tuned);
        seconds(6);
        assertEquals(DabFollow.PLAYING, round.state);
        assertEquals(B, car.codes.get(0));
    }

    /** Une coupure courte (tunnel, pont) ne change rien. */
    @Test public void aShortCutChangesNothing() {
        onAir(A);
        car.captured.add(B);
        car.listAt = now;
        choose(A);
        seconds(20);
        onAir();
        seconds(3);
        onAir(A);
        seconds(30);
        assertTrue(car.tuned.isEmpty());
    }

    @Test public void blindTriesOnTheRoadWaitThirtySecondsAndAnOldList() {
        onAir(A);
        choose(A);
        seconds(20);
        car.listAt = now;
        onAir();
        seconds(40);
        assertTrue("liste récente : B n'est pas reçu", car.tuned.isEmpty());
        assertEquals(DabFollow.WAITING, round.state);

        car.listAt = -1;
        onAir(A);
        choose(A);
        seconds(20);
        onAir(B);
        seconds(28);
        assertTrue(car.tuned.isEmpty());
        seconds(8);
        assertEquals("sans liste récente, B est essayé", Collections.singletonList(B), car.tuned);
        seconds(5);
        assertEquals(DabFollow.PLAYING, round.state);
    }

    /** Bascule DAB+ vers FM allumée : c'est elle qui compte le temps perdu et demande un autre code (jump). */
    @Test public void autoFmDecidesWhenAStationIsLost() {
        onAir(A);
        car.autoFm = true;
        choose(A);
        seconds(20);
        onAir();
        car.list(B);
        seconds(120);
        assertTrue(car.tuned.isEmpty());
        assertTrue(round.jump(now));
        assertEquals(Collections.singletonList(B), car.tuned);
    }

    /** Limite entre deux villes : le même code annoncé n'est pas repris plus d'une fois par minute. */
    @Test public void noPingPongBetweenTwoCities() {
        car.captured.addAll(Arrays.asList(A, B));
        car.listAt = now;
        round.play(A, now);
        assertTrue(round.jump(now));
        assertFalse("pendant un essai", round.jump(now));
        round.play(B, now + 5 * S);
        assertTrue(round.jump(now + 10 * S));
        round.play(A, now + 15 * S);
        assertFalse(round.jump(now + 20 * S));
        assertTrue(round.jump(now + 61 * S));
        assertEquals(Arrays.asList(B, A, B), car.tuned);
    }

    @Test public void choosingAnotherStationStopsEverything() {
        choose(A);
        seconds(3);
        round.stop();
        seconds(60);
        round.list(now);
        assertFalse(round.jump(now));
        assertTrue(car.tuned.isEmpty());
        assertEquals(DabFollow.IDLE, round.state);
    }
}
