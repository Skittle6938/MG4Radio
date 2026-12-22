package app.mg4dash.radiodash;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

/**
 * Bascule DAB+ → FM et retour : décisions rejouées sur les mesures du trajet du 12/12/2026 (MG4 SWI69).
 * Une mesure 0c toutes les 2 s : qualité en %, état 0 bon, 1 dégradé, 2 perdu.
 */
public class DabFallbackTest {
    private static final long S = 1000;

    private static DabFallback.Machine machine() { return new DabFallback.Machine(DabFallback.RETRY_MS); }

    /** Route en DAB+ : 100 % partout, et 0 % avec l'état 0 pendant 2 à 4 s après chaque accord. Aucune bascule. */
    @Test public void stationChangesOnTheRoadDoNotSwitch() {
        DabFallback.Machine m = machine();
        long t = 0;
        for (int station = 0; station < 10; station++) {
            m.tuned(t);
            assertEquals(DabFallback.NONE, m.frame(0, 0, t + 1 * S, true));
            assertEquals(DabFallback.NONE, m.frame(0, 0, t + 3 * S, true));
            assertEquals(DabFallback.NONE, m.frame(0, 2, t + 5 * S, true));   // station pas encore calée
            for (long s = 7; s < 20; s += 2) assertEquals(DabFallback.NONE, m.frame(100, 0, t + s * S, true));
            t += 20 * S;
        }
        assertEquals(DabFallback.NORMAL, m.state);
    }

    /** Entrée d'un parking couvert, EUROPE 2 : 69, 93, 92, 76 % (état 1) puis 0 (état 2) ; bascule à la troisième mesure perdue. */
    @Test public void lossAtACarParkEntrySwitches() {
        DabFallback.Machine m = machine();
        m.tuned(0);
        long t = 100 * S;
        for (int q : new int[] {100, 100, 69, 93, 92, 76}) { assertEquals(DabFallback.NONE, m.frame(q, q == 100 ? 0 : 1, t, true)); t += 2 * S; }
        assertEquals(DabFallback.NONE, m.frame(0, 2, t, true));
        assertEquals(DabFallback.NONE, m.frame(0, 2, t + 2 * S, true));
        assertEquals(DabFallback.TO_FM, m.frame(0, 2, t + 4 * S, true));
    }

    /** Même station sous un autre code (#33) : accordée une fois ; toujours perdue ensuite, la bascule passe en FM. */
    @Test public void theStationOfTheSameNameIsTriedOnceBeforeFm() {
        assertTrue(DabFallback.tryHere(0x1002, 0, 500_000));
        assertFalse(DabFallback.tryHere(0x1002, 0x1002, 13 * S));
        assertTrue(DabFallback.tryHere(0x1002, 0x1002, DabFallback.HERE_AGAIN_MS));
        assertTrue(DabFallback.tryHere(0x1003, 0x1002, 13 * S));

        DabFallback.Machine m = machine();
        m.tuned(0);
        long t = 100 * S;
        for (int i = 0; i < 2; i++) assertEquals(DabFallback.NONE, m.frame(0, 2, t + i * 2 * S, true));
        assertEquals(DabFallback.TO_FM, m.frame(0, 2, t + 4 * S, true));
        m.tuned(t + 4 * S);   // l'autre code est accordé : le temps de calage recommence
        assertEquals(DabFallback.NORMAL, m.state);
        for (long s = 6; s < 12; s += 2) assertEquals(DabFallback.NONE, m.frame(0, 0, t + s * S, true));
        assertEquals(DabFallback.NONE, m.frame(100, 0, t + 12 * S, true));
        // Avant la FM, et avant de chercher sa fréquence
        String src = Repo.read(Repo.file("helper/src/app/mg4dash/radiodash/DabFallback.java"));
        int jump = src.indexOf("if (DabFollow.jump(now))"), here = src.indexOf("tuneHere(c, storage, dab, now)) return;");
        assertTrue(jump > 0 && here > jump && here < src.indexOf("fallBack(c, storage, dab, now);"));
    }

    /** Une coupure de 2 s (pont) ne fait pas basculer. */
    @Test public void shortDropDoesNotSwitch() {
        DabFallback.Machine m = machine();
        m.tuned(0);
        long t = 100 * S;
        assertEquals(DabFallback.NONE, m.frame(0, 2, t, true));
        assertEquals(DabFallback.NONE, m.frame(0, 2, t + 2 * S, true));
        assertEquals(DabFallback.NONE, m.frame(100, 0, t + 4 * S, true));
        assertEquals(DabFallback.NONE, m.frame(0, 2, t + 6 * S, true));
        assertEquals(DabFallback.NONE, m.frame(0, 2, t + 8 * S, true));
        assertEquals(DabFallback.TO_FM, m.frame(0, 2, t + 10 * S, true));
    }

    /** Station choisie mais pas reçue (parking couvert) : bascule après le temps de calage puis 4 s. */
    @Test public void stationNotReceivedAfterTuningSwitchesOnceSettled() {
        DabFallback.Machine m = machine();
        m.tuned(0);
        int toFm = -1;
        for (long s = 1; s <= 20; s += 2) if (m.frame(0, 2, s * S, true) == DabFallback.TO_FM) { toFm = (int) s; break; }
        assertEquals(13, toFm);
    }

    /** Radio en pause, ou pas de fréquence FM connue : rien. */
    @Test public void pausedOrNoFmDoesNothing() {
        DabFallback.Machine m = machine();
        m.tuned(0);
        for (long s = 10; s < 40; s += 2) assertEquals(DabFallback.NONE, m.frame(0, 2, s * S, false));
        for (long s = 40; s < 50; s += 2) if (m.frame(0, 2, s * S, true) == DabFallback.TO_FM) { m.noFmAt(s * S); break; }
        for (long s = 50; s < 90; s += 2) assertEquals(DabFallback.NONE, m.frame(0, 2, s * S, true));
        m.tuned(90 * S);   // autre station : de nouveau surveillée
        int seen = 0;
        for (long s = 92; s < 120; s += 2) if (m.frame(0, 2, s * S, true) == DabFallback.TO_FM) seen++;
        assertTrue(seen > 0);
    }

    /** Sans fréquence FM connue, elle est cherchée de nouveau une minute après : le tuner a pu en relever une en route. */
    @Test public void withoutFmFrequencyItAsksAgainAMinuteLater() {
        DabFallback.Machine m = machine();
        m.tuned(0);
        m.noFmAt(20 * S);
        assertTrue(m.noFm(79 * S));
        assertFalse(m.noFm(80 * S));
        long at = 0;
        for (long s = 22; s < 200 && at == 0; s += 2) if (m.frame(0, 2, s * S, true) == DabFallback.TO_FM) at = s;
        assertEquals(84, at);
    }

    /** Essais de retour sous un autre code du favori : un sur deux, à partir du troisième. */
    @Test public void laterTriesAlternateWithTheOtherCodes() {
        boolean[] other = {false, false, true, false, true, false, true};
        for (int i = 0; i < other.length; i++) assertEquals("essai " + i, other[i], DabFallback.elsewhere(i));
    }

    /** Retour : essais après 1, 2, 4, 8 puis 8 min ; un essai rate sur deux mesures perdues, ou après 6 s. */
    @Test public void retriesAreSpacedAndFailFast() {
        DabFallback.Machine m = machine();
        long t = 0;
        m.fellBack(t);
        long[] waits = new long[6];
        for (int i = 0; i < waits.length; i++) {
            long from = t;
            while (m.tick(t, true) != DabFallback.TRY_DAB) t += 2 * S;
            waits[i] = t - from;
            assertEquals(DabFallback.TRYING, m.state);
            if (i % 2 == 0) {
                assertEquals(DabFallback.NONE, m.frame(0, 0, t + 1 * S, true));     // calage
                assertEquals(DabFallback.NONE, m.frame(0, 2, t + 2 * S, true));
                assertEquals(DabFallback.BACK_TO_FM, m.frame(0, 2, t + 3 * S, true));
                t += 3 * S;
            } else {
                assertEquals(DabFallback.NONE, m.tick(t + 4 * S, true));
                assertEquals(DabFallback.BACK_TO_FM, m.tick(t + 6 * S, true));       // trop long
                t += 6 * S;
            }
            assertEquals(DabFallback.ON_FM, m.state);
        }
        long[] expected = {60 * S, 120 * S, 240 * S, 480 * S, 480 * S, 480 * S};
        for (int i = 0; i < waits.length; i++) assertTrue("essai " + i + " : " + waits[i], waits[i] >= expected[i] && waits[i] < expected[i] + 2 * S);
    }

    /** Essai réussi dès une mesure à 90 % : la radio reste en DAB+, et la prochaine perte repart de 1 min. */
    @Test public void successfulTryStaysOnDab() {
        DabFallback.Machine m = machine();
        m.fellBack(0);
        assertEquals(DabFallback.TRY_DAB, m.tick(60 * S, true));
        assertEquals(DabFallback.NONE, m.frame(0, 0, 61 * S, true));
        assertEquals(DabFallback.BACK_ON_DAB, m.frame(100, 0, 63 * S, true));
        assertEquals(DabFallback.NORMAL, m.state);
        assertEquals(0, m.tries);
        // juste après le retour, la qualité à 0 d'un nouveau calage n'est pas une perte
        assertEquals(DabFallback.NONE, m.frame(0, 0, 65 * S, true));
        long t = 80 * S;
        while (m.frame(0, 2, t, true) != DabFallback.TO_FM) t += 2 * S;
        m.fellBack(t);
        assertEquals(DabFallback.NONE, m.tick(t + 58 * S, true));
        assertEquals(DabFallback.TRY_DAB, m.tick(t + 60 * S, true));
        // 69 % (état 1) ne suffit pas pour revenir
        assertEquals(DabFallback.NONE, m.frame(69, 1, t + 62 * S, true));
    }

    /** Pas d'essai radio en pause ; une action de l'utilisateur arrête tout. */
    @Test public void pauseDelaysTriesAndUserStopsEverything() {
        DabFallback.Machine m = machine();
        m.fellBack(0);
        for (long s = 60; s < 300; s += 2) assertEquals(DabFallback.NONE, m.tick(s * S, false));
        assertEquals(DabFallback.TRY_DAB, m.tick(300 * S, true));
        m.userTook();
        assertEquals(DabFallback.NORMAL, m.state);
        for (long s = 302; s < 400; s += 2) assertEquals(DabFallback.NONE, m.tick(s * S, true));
        // Sans essai (retour à la main), la radio reste en FM
        DabFallback.Machine manual = new DabFallback.Machine(new long[0]);
        manual.fellBack(0);
        for (long s = 0; s < 3600; s += 2) assertEquals(DabFallback.NONE, manual.tick(s * S, true));
    }

    /** Fréquence FM de la station : même code, sinon même nom ; la dernière écoutée d'abord, sinon la plus basse. */
    @Test public void fmFrequencyOfTheSameStation() {
        Map<Integer, String> index = new HashMap<>();
        index.put(104300, "FR_F211");   // RTL
        index.put(103500, "FR_F2E2");   // EUROPE 2
        index.put(102300, "FR_F21D");   // OUI FM
        index.put(105900, "FR_F215");   // RTL2
        index.put(100300, "FR_F220");   // NRJ
        Map<String, String> names = new HashMap<>();
        names.put("FR_F211", "RTL");
        names.put("FR_F2E2", "EUROPE 2");
        names.put("FR_F215", "RTL2");
        names.put("FR_F21D", "OUI FM");
        // RTL : même code en DAB+ et en FM
        assertEquals(104300, DabFallback.fallbackKhz("FR_F211", FmLogo.brand("RTL"), index, names, null, 0));
        // EUROPE 2 : code DAB+ F20E inconnu en FM, même nom
        assertEquals(103500, DabFallback.fallbackKhz("FR_F20E", FmLogo.brand("EUROPE 2"), index, names, null, 0));
        // RTL2 DAB+ (F2F6) : « RTL2 DAB+ » a la marque RTL2
        assertEquals(105900, DabFallback.fallbackKhz("FR_F2F6", FmLogo.brand("RTL2 DAB+"), index, names, null, 0));
        // NRJ PARIS (FEEA) : aucun nom FM « NRJ PARIS » entendu avec son code : rien
        assertEquals(0, DabFallback.fallbackKhz("FR_FEEA", FmLogo.brand("NRJ PARIS"), index, names, null, 0));
        assertEquals(0, DabFallback.fallbackKhz(null, "", index, names, null, 0));
        assertEquals(0, DabFallback.fallbackKhz("FR_F211", "RTL", new HashMap<Integer, String>(), names, null, 0));
        // Deux fréquences pour le même code : celle écoutée en dernier, sinon la plus basse
        index.put(87800, "FR_F211");
        assertEquals(87800, DabFallback.fallbackKhz("FR_F211", "RTL", index, names, null, 0));
        assertEquals(104300, DabFallback.fallbackKhz("FR_F211", "RTL", index, names, null, 104300));
        assertEquals(87800, DabFallback.fallbackKhz("FR_F211", "RTL", index, names, null, 103500));
        // Hors bande FM : ignoré
        index.put(1611, "FR_F2E2");
        assertEquals(103500, DabFallback.fallbackKhz("FR_F20E", FmLogo.brand("EUROPE 2"), index, names, null, 1611));
    }

    /** Station nationale entendue sur plusieurs fréquences : celle de la région où l'on roule, entendue en dernier. */
    @Test public void nationalStationTakesTheFrequencyHeardLast() {
        Map<Integer, String> index = new HashMap<>();
        index.put(87800, "FR_F211");    // RTL, autre région, entendue il y a longtemps
        index.put(104300, "FR_F211");   // RTL ici
        index.put(105900, "FR_F215");   // RTL2
        Map<Integer, Long> seen = new HashMap<>();
        seen.put(87800, 1_000L);
        seen.put(104300, 50_000L);
        seen.put(105900, 60_000L);
        assertEquals(104300, DabFallback.fallbackKhz("FR_F211", "RTL", index, null, seen, 0));
        // La FM écoutée en dernier reste prioritaire si c'est la même station
        assertEquals(87800, DabFallback.fallbackKhz("FR_F211", "RTL", index, null, seen, 87800));
        // Une autre station écoutée en dernier ne compte pas
        assertEquals(104300, DabFallback.fallbackKhz("FR_F211", "RTL", index, null, seen, 105900));
        // Date inconnue pour l'une : celle qui a une date
        seen.remove(104300);
        assertEquals(87800, DabFallback.fallbackKhz("FR_F211", "RTL", index, null, seen, 0));
        // Aucune date : la plus basse
        assertEquals(87800, DabFallback.fallbackKhz("FR_F211", "RTL", index, null, new HashMap<Integer, Long>(), 0));
    }

    /** Fichier des écoutes : lu ligne à ligne, et réécrit au plus toutes les 6 h par fréquence. */
    @Test public void seenFileAndWriteBudget() {
        Map<Integer, Long> m = FmLogo.parseSeen("104300=29000000\nbad\n87800=x\n105900=29000100\n");
        assertEquals(2, m.size());
        assertEquals(Long.valueOf(29_000_000L), m.get(104300));
        long t = 29_000_000L, none = Long.MIN_VALUE;
        assertTrue(FmLogo.seenWorthWriting(null, none, t));
        assertFalse(FmLogo.seenWorthWriting(t, none, t + 6 * 60 - 1));
        assertTrue(FmLogo.seenWorthWriting(t, none, t + 6 * 60));
        // Aller-retour A → B → A en moins de 6 h : le retour sur A est noté (B ne reste pas la plus récente)
        assertTrue(FmLogo.seenWorthWriting(t, t + 30, t + 90));
        // Va-et-vient rapide entre deux stations : pas d'écriture à chaque fois
        assertFalse(FmLogo.seenWorthWriting(t, t + 3, t + 9));
        // Aucune autre fréquence notée depuis : on attend les 6 h
        assertFalse(FmLogo.seenWorthWriting(t, t - 5, t + 90));
        assertTrue(FmLogo.KEPT.contains("seen"));
        assertTrue(FmLogo.KEPT.contains("names"));
        assertTrue(FmLogo.KEPT.contains("index"));
    }

    /** Reprise de la main : une autre station DAB+ choisie pendant un essai de retour est vue tout de suite. */
    @Test public void userChoosingAnotherDabStationDuringATryIsSeen() {
        long lost = 0xF20EL, other = 0xF211L;
        // Pendant l'essai, juste après l'action de Radio Dash : même station = l'essai, autre station = l'utilisateur
        assertFalse(DabFallback.userTookOver(DabFallback.TRYING, 4, 103500, 103500, lost, lost, true));
        assertTrue(DabFallback.userTookOver(DabFallback.TRYING, 4, 103500, 103500, other, lost, true));
        // Pendant l'essai, bande pas encore enregistrée (FM, même fréquence) : rien
        assertFalse(DabFallback.userTookOver(DabFallback.TRYING, 1, 103500, 103500, lost, lost, true));
        assertFalse(DabFallback.userTookOver(DabFallback.TRYING, 1, 103500, 103500, lost, lost, false));
        // Autre fréquence FM pendant l'essai, après les 6 s ou pendant (l'échec de l'essai ne doit pas la remplacer)
        assertTrue(DabFallback.userTookOver(DabFallback.TRYING, 1, 105900, 103500, lost, lost, false));
        assertTrue(DabFallback.userTookOver(DabFallback.TRYING, 1, 105900, 103500, lost, lost, true));
        // En FM après la bascule : autre bande ou autre fréquence
        assertTrue(DabFallback.userTookOver(DabFallback.ON_FM, 4, 103500, 103500, lost, lost, false));
        assertTrue(DabFallback.userTookOver(DabFallback.ON_FM, 1, 105900, 103500, lost, lost, false));
        assertFalse(DabFallback.userTookOver(DabFallback.ON_FM, 1, 103500, 103500, lost, lost, false));
        assertFalse(DabFallback.userTookOver(DabFallback.ON_FM, 1, 105900, 103500, lost, lost, true));
        // État normal : jamais
        assertFalse(DabFallback.userTookOver(DabFallback.NORMAL, 4, 0, 0, other, lost, false));
    }

    /** La station FM choisie à la main avant la bascule est remise quand le DAB+ reprend (retour réussi ou choix DAB+). */
    @Test public void manualFmStationIsRestored() throws Exception {
        String src = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/DabFallback.java").toPath()), "UTF-8");
        int save = src.indexOf("userFmChannel = channel(storage, 1);");
        int to = src.indexOf("toFm(c, storage, now);", save);
        assertTrue(save > 0 && to > save);
        assertTrue(src.contains("case BACK_ON_DAB:\n                lostDab = null;\n                restoreFm(storage);"));
        assertTrue(src.contains("if (band == 4) {\n            restoreFm(storage);"));
    }

    /** Station FM d'avant : gardée hors du processus (redémarrage de la radio), remise si l'interrupteur s'éteint en DAB+. */
    @Test public void earlierFmStationSurvivesRestartAndSwitchOff() throws Exception {
        assertEquals("10350;104300;F211", DabFallback.pendingValue(10350, 104300, 0xF211L));
        assertEquals("0;104300;F211", DabFallback.pendingValue(-1, 104300, 0xF211L));
        assertArrayEquals(new long[] {10350, 104300, 0xF211L}, DabFallback.parsePending("10350;104300;F211"));
        assertArrayEquals(new long[] {0, 104300, 0xF211L}, DabFallback.parsePending("0;104300;F211"));
        assertNull(DabFallback.parsePending(null));
        assertNull(DabFallback.parsePending(""));
        assertNull(DabFallback.parsePending("10350;104300"));
        assertNull(DabFallback.parsePending("x;104300;F211"));
        assertNull(DabFallback.parsePending("10350;0;F211"));
        String src = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/DabFallback.java").toPath()), "UTF-8");
        assertTrue(src.contains("savePending(c, pendingValue(userFmChannel, khz, sid));"));
        assertTrue(src.contains("loadPending(mbService);"));
        // Radio redémarrée pendant la bascule, toujours en FM sur la station de la bascule : les essais reprennent
        assertTrue(src.contains("machine.fellBack(now);\n                    Reception.note(\"B;resume;\""));
        assertTrue(src.contains("if (band(storage) == 4) restoreFm(storage);"));
        assertTrue(src.contains("if (machine.state == NORMAL && userFmChannel > 0) settlePending(storage, band);"));
    }

    /** Suivi RDS (AF) : la radio garde la station sur une autre fréquence ; ce n'est pas un choix de l'utilisateur. */
    @Test public void automaticFrequencyChangeIsNotAManualChoice() throws Exception {
        assertEquals(1, FmLogo.sameStation("F211", "f211"));
        assertEquals(0, FmLogo.sameStation("F211", "F201"));
        assertEquals(-1, FmLogo.sameStation(null, "F211"));
        assertEquals("F211", FmLogo.piOfKey("FR_F211"));
        assertNull(FmLogo.piOfKey(null));
        assertEquals(DabFallback.AF, DabFallback.fmChange(1, 0));
        assertEquals(DabFallback.USER, DabFallback.fmChange(0, 0));
        assertEquals(DabFallback.WAIT, DabFallback.fmChange(-1, 9_999));
        assertEquals(DabFallback.USER, DabFallback.fmChange(-1, 10_000));
        // Pas d'essai de retour pendant l'attente du code : il perdrait un choix de l'utilisateur
        String src = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/DabFallback.java").toPath()), "UTF-8");
        assertTrue(src.contains("if (watchUser(storage, band(storage), now)) return;\n                act(c, storage, machine.tick("));
    }

    /** Après une panne de lecture réparée, l'état « error;logcat » est remplacé. */
    @Test public void errorStateClearedWhenReadingWorksAgain() throws Exception {
        assertEquals("off", Reception.recoveredState(null));
        String src = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/Reception.java").toPath()), "UTF-8");
        assertTrue(src.contains("state(c, recoveredState(journal));"));
    }

    /** La lecture du tuner ne s'arrête jamais d'elle-même : sinon la bascule resterait allumée sans rien surveiller. */
    @Test public void tunerReaderNeverGivesUp() throws Exception {
        assertEquals(10_000, Reception.restartDelayMs(0));
        assertEquals(10_000, Reception.restartDelayMs(5));
        assertEquals(300_000, Reception.restartDelayMs(6));
        String src = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/Reception.java").toPath()), "UTF-8");
        assertTrue(src.contains("while (reader == r) {"));
        assertFalse(src.contains("restarts <= RESTARTS_MAX"));
    }

    /** Éteinte par défaut (choix du propriétaire, 12/12/2026) : seul l'interrupteur « Bascule FM » (clé à 1) l'allume. */
    @Test public void offByDefault() {
        assertFalse(DabFallback.enabled(null));
        assertFalse(DabFallback.enabled(""));
        assertFalse(DabFallback.enabled("0"));
        assertFalse(DabFallback.enabled(" 0 "));
        assertFalse(DabFallback.enabled("true"));
        assertTrue(DabFallback.enabled("1"));
        assertTrue(DabFallback.enabled(" 1 "));
    }

    /** L'interrupteur écrit 1 ou 0 dans la clé, et l'état se lit par enabled (éteint si elle manque). */
    @Test public void switchWritesTheKey() throws Exception {
        String src = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/DabFallback.java").toPath()), "UTF-8");
        assertTrue(src.contains("Settings.Global.putString(c.getContentResolver(), KEY, value ? \"1\" : \"0\");"));
        assertTrue(src.contains("return enabled(Settings.Global.getString(c.getContentResolver(), KEY)); } catch (Throwable t) { return false; }"));
        assertTrue(src.contains("private static volatile boolean on;"));
    }

    /**
     * L'interrupteur est dans la page de réglages de la radio (roue dentée, onglet DAB+), plus dans l'en-tête des
     * stations (demande du propriétaire, 15/12/2026 : « au lieu de sur la page principale »).
     */
    @Test public void switchInTheSettingsPage() throws Exception {
        String dash = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/RadioDash.java").toPath()), "UTF-8");
        assertFalse(dash.contains("fallbackSwitch"));
        assertFalse(dash.contains("DabFallback.setOn"));
        assertTrue(dash.contains("box.addView(row, new FrameLayout.LayoutParams(-1, -1));"));
        String page = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/RdsPage.java").toPath()), "UTF-8");
        assertTrue(page.contains("@Override public boolean on() { return DabFallback.isOn(a); }"));
        assertTrue(page.contains("@Override public void flip() { DabFallback.setOn(a, !DabFallback.isOn(a)); }"));
    }

    /** Branché sur la session de la radio, et la fréquence FM est enregistrée avant le changement de bande. */
    @Test public void wiring() throws Exception {
        String bands = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/Bands.java").toPath()), "UTF-8");
        assertTrue(bands.contains("DabFallback.attach(service, session);"));
        String src = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/DabFallback.java").toPath()), "UTF-8");
        int store = src.indexOf("getMethod(\"storeRadioChannel\", int.class, int.class).invoke(storage, 1, fmKhz)");
        int band = src.indexOf("Bands.setBand(c, \"FM\");");
        assertTrue(store > 0 && band > store);
        // Les mesures arrivent du fil de lecture : tout le reste se fait sur le fil principal
        assertTrue(src.contains("h.post(new Runnable() { @Override public void run() { onFrame(f, now); } });"));
        String rec = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/Reception.java").toPath()), "UTF-8");
        assertTrue(rec.contains("DabFallback.frame(f, now);"));
    }
}
