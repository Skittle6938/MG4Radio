package app.mg4dash.radiodash;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.file.Files;

/** Indicateur de réception DAB+ du lecteur (MG4Radio #22) : barres d'après la trame 0c du tuner. */
public class SignalTest {
    private static String read(String path) throws Exception {
        return new String(Files.readAllBytes(Repo.file(path).toPath()), "UTF-8");
    }

    /** 4 barres dès 90 %, 3 dès 70 %, 2 dès 40 %, 1 au-dessous, aucune si le son est coupé. */
    @Test public void barsFollowTheQuality() {
        assertEquals(4, Signal.bars(100));
        assertEquals(4, Signal.bars(90));
        assertEquals(3, Signal.bars(89));
        assertEquals(3, Signal.bars(70));
        assertEquals(2, Signal.bars(69));
        assertEquals(2, Signal.bars(40));
        assertEquals(1, Signal.bars(39));
        assertEquals(1, Signal.bars(1));
        assertEquals(0, Signal.bars(0));
        assertEquals(0, Signal.bars(-5));
    }

    /** État 2 ou qualité 0 : perdue ; état 1 : dégradée (barres orange) ; sinon bonne. */
    @Test public void stateFollowsTheTuner() {
        assertEquals(Signal.GOOD, Signal.state(100, 0));
        assertEquals(Signal.WEAK, Signal.state(93, 1));
        assertEquals(Signal.WEAK, Signal.state(69, 1));
        assertEquals(Signal.LOST, Signal.state(76, 2));
        assertEquals(Signal.LOST, Signal.state(0, 0));
        assertEquals(Signal.LOST, Signal.state(0, 2));
    }

    /** Relevés du trajet du 12/12/2026 : route à 100 %, parking couvert 69 à 93 % (état 1) puis 0 (état 2). */
    @Test public void tripReadings() {
        long tuned = 1_000, now = 60_000;
        assertArrayEquals(new int[]{Signal.GOOD, 4}, Signal.shown(now, now - 500, 100, 0, tuned));
        assertArrayEquals(new int[]{Signal.WEAK, 4}, Signal.shown(now, now - 500, 93, 1, tuned));
        assertArrayEquals(new int[]{Signal.WEAK, 3}, Signal.shown(now, now - 500, 76, 1, tuned));
        assertArrayEquals(new int[]{Signal.WEAK, 2}, Signal.shown(now, now - 500, 69, 1, tuned));
        assertArrayEquals(new int[]{Signal.LOST, 0}, Signal.shown(now, now - 500, 0, 2, tuned));
        assertArrayEquals(new int[]{Signal.LOST, 0}, Signal.shown(now, now - 500, 92, 2, tuned));
    }

    /** Après un accord, la qualité reste à 0 de 2 à 4 s : l'antenne, pas « Non reçue », pendant 8 s au plus. */
    @Test public void antennaWhileTheTunerSettles() {
        long tuned = 100_000;
        assertArrayEquals(new int[]{Signal.UNKNOWN, 0}, Signal.shown(tuned + 2_000, tuned + 2_000, 0, 0, tuned));
        assertArrayEquals(new int[]{Signal.UNKNOWN, 0}, Signal.shown(tuned + 4_000, tuned + 4_000, 0, 2, tuned));
        // Mesure d'avant l'accord : l'ancienne station, pas celle-ci
        assertArrayEquals(new int[]{Signal.UNKNOWN, 0}, Signal.shown(tuned + 1_000, tuned - 1_000, 100, 0, tuned));
        // Une vraie mesure arrive avant les 8 s : les barres tout de suite
        assertArrayEquals(new int[]{Signal.GOOD, 4}, Signal.shown(tuned + 3_000, tuned + 3_000, 100, 0, tuned));
        // Toujours rien après 8 s : la station n'est pas reçue
        assertArrayEquals(new int[]{Signal.LOST, 0}, Signal.shown(tuned + DabFallback.SETTLE_MS, tuned + DabFallback.SETTLE_MS, 0, 2, tuned));
    }

    /** Sans mesure depuis plus de 6 s (lecture du tuner arrêtée, pas encore lancée) : l'antenne. */
    @Test public void antennaWithoutRecentReading() {
        assertArrayEquals(new int[]{Signal.UNKNOWN, 0}, Signal.shown(50_000, 0, 100, 0, 0));
        assertArrayEquals(new int[]{Signal.GOOD, 4}, Signal.shown(50_000, 50_000 - Signal.STALE_MS, 100, 0, 0));
        assertArrayEquals(new int[]{Signal.UNKNOWN, 0}, Signal.shown(50_000, 50_000 - Signal.STALE_MS - 1, 100, 0, 0));
    }

    /** Le fil du tuner garde la dernière trame 0c et l'heure du dernier accord (01) ; les autres trames ne changent rien. */
    @Test public void framesFromTheTunerReader() {
        long t = 7_000_000;
        Signal.frame(new int[]{0x01, 0, 0, 0}, t);
        Signal.frame(new int[]{0x0c, 0, 0, 0, 0}, t + 2_000);
        assertArrayEquals(new int[]{Signal.UNKNOWN, 0}, Signal.now(t + 2_000));
        Signal.frame(new int[]{0x0c, 0x64, 0, 0, 0}, t + 4_000);
        Signal.frame(new int[]{0x09, 0xb2, 0x0a}, t + 4_100);
        Signal.frame(null, t + 4_200);
        Signal.frame(new int[0], t + 4_300);
        assertArrayEquals(new int[]{Signal.GOOD, 4}, Signal.now(t + 4_500));
        Signal.frame(new int[]{0x0c, 0x45, 1, 0, 0}, t + 20_000);
        assertArrayEquals(new int[]{Signal.WEAK, 2}, Signal.now(t + 20_500));
        Signal.frame(new int[]{0x0c, 0, 2, 0, 0}, t + 22_000);
        assertArrayEquals(new int[]{Signal.LOST, 0}, Signal.now(t + 22_500));
        assertArrayEquals(new int[]{Signal.UNKNOWN, 0}, Signal.now(t + 40_000));
    }

    /**
     * Début d'une lecture du tuner (reset, à chaque logcat lancé) : un accord a pu passer sans être vu (FM vers DAB+,
     * station changée au volant radio fermée). La qualité 0 du calage donne l'antenne, pas « Non reçue », et la mesure
     * d'avant n'est plus montrée (relecture MG4Radio beta 10, M2).
     */
    @Test public void readingStartWaitsForARealReading() {
        long t = 9_000_000;
        Signal.reset(t - 60_000);
        // Dernière mesure avant de quitter le lecteur : station perdue
        Signal.frame(new int[]{0x0c, 0, 2, 0, 0}, t);
        assertArrayEquals(new int[]{Signal.LOST, 0}, Signal.now(t + 500));
        // Retour 3 s plus tard, lecture relancée : l'ancienne mesure est oubliée
        Signal.reset(t + 3_000);
        assertArrayEquals(new int[]{Signal.UNKNOWN, 0}, Signal.now(t + 3_000));
        // Accord fait avant, la station cale : qualité 0, toujours l'antenne
        Signal.frame(new int[]{0x0c, 0, 0, 0, 0}, t + 4_000);
        assertArrayEquals(new int[]{Signal.UNKNOWN, 0}, Signal.now(t + 4_000));
        // Première vraie mesure : les barres tout de suite
        Signal.frame(new int[]{0x0c, 0x64, 0, 0, 0}, t + 6_000);
        assertArrayEquals(new int[]{Signal.GOOD, 4}, Signal.now(t + 6_000));
        // Station vraiment perdue : « Non reçue » seulement une fois le délai passé
        Signal.reset(t + 20_000);
        Signal.frame(new int[]{0x0c, 0, 2, 0, 0}, t + 22_000);
        assertArrayEquals(new int[]{Signal.UNKNOWN, 0}, Signal.now(t + 22_000));
        Signal.frame(new int[]{0x0c, 0, 2, 0, 0}, t + 20_000 + DabFallback.SETTLE_MS);
        assertArrayEquals(new int[]{Signal.LOST, 0}, Signal.now(t + 20_000 + DabFallback.SETTLE_MS));
    }

    /**
     * Branchements : le fil du tuner nourrit l'indicateur ; le lecteur DAB+ à l'écran fait lire le tuner, sans rien
     * écrire (pas même l'état d'une panne de lecture) ; la mise en arrière-plan arrête la lecture qu'il demandait.
     */
    @Test public void wiring() throws Exception {
        String rec = read("helper/src/app/mg4dash/radiodash/Reception.java");
        // Le tuner se recale tout seul sur une station absente (6, 12 et 21 s) : « Non reçue » reste affiché
        assertTrue(rec.contains("if (!DabFollow.again(f, now)) {\n                            DabFallback.frame(f, now);\n"
                + "                            if (!replay) Signal.frame(f, now);\n                        }"));
        // la ligne rejouée par logcat -T 1 au (re)démarrage de la lecture n'est pas montrée comme mesure du moment
        assertTrue(rec.contains("boolean replay = true;"));
        assertTrue(rec.contains("if (j != null) j.tick(now);\n                    replay = false;"));
        // chaque logcat lancé ouvre le délai d'un accord : ce qui a précédé la lecture n'a pas été vu
        assertTrue(rec.contains("logcat = p;\n                }\n                Signal.reset(began);"));
        assertTrue(rec.contains("if (restarts > RESTARTS_MAX && (logOn || fallbackOn)) { failed = true; state(c, \"error;logcat\"); }"));
        int viewing = rec.indexOf("static synchronized void viewing(boolean on) {");
        assertTrue(viewing > 0);
        String body = rec.substring(viewing, rec.indexOf("\n    }", viewing));
        assertFalse(body.contains("state("));
        assertFalse(body.contains("Settings"));
        String dash = read("helper/src/app/mg4dash/radiodash/RadioDash.java");
        assertTrue(dash.contains("Reception.viewing(shownBand(a) == 4 && resumed);"));
        assertTrue(dash.contains("Reception.viewing(false);"));
        // radio en arrière-plan : un rafraîchissement posté après onPause ne relance ni la boucle ni la lecture (m3)
        assertTrue(dash.contains("current = a;\n        resumed = true;"));
        assertTrue(dash.contains("resumed = false;\n        main.removeCallbacks(tick);"));
        assertTrue(dash.contains("if (a == null || !resumed) return;"));
        // le multiplex est écrit avant que le lecteur et la rangée du bas soient mis à jour
        String tick = dash.substring(dash.indexOf("private static final Runnable tick"), dash.indexOf("main.postDelayed(this, 2000);"));
        int multiplex = tick.indexOf("dabInfo(a);"), reading = tick.indexOf("Reception.viewing("), shown = tick.indexOf("show(a, shownBand(a));");
        assertTrue(multiplex > 0 && reading > multiplex && shown > reading);
        // station perdue : « Non reçue » (Texts, texte 18) remplace son texte, en rouge, sur un volet comme sur une image
        assertEquals("Not received", Texts.tr(java.util.Locale.ENGLISH, 18));
        assertEquals("Non reçue", Texts.tr(java.util.Locale.FRENCH, 18));
        assertEquals("Kein Empfang", Texts.tr(java.util.Locale.GERMAN, 18));
        assertTrue(dash.contains("boolean lost = known && air[0] == Signal.LOST;"));
        assertTrue(dash.contains("lost ? tr(18) : known ? said(page, a, \"tv_dab_frequency_name\") : \"\", lost,"));
        String player = read("helper/src/app/mg4dash/radiodash/Player.java");
        assertTrue(player.contains("int color = !lost ? soft : cover ? 0xFFFF6B6B : Skin.lost;"));
        // barres : dans la rangée du bas (« Favoris »), à côté du nom dans « Toutes » ; orange quand la réception faiblit,
        // aucune barre tant que rien n'est mesuré
        assertTrue(dash.contains("all && known && air[0] != Signal.UNKNOWN ? air[1] : -1, air[0] == Signal.WEAK ? Signal.WEAK_COLOR : 0"));
        assertTrue(dash.contains("row.bars = air[0] == Signal.UNKNOWN ? -1 : air[1];"));
        assertTrue(dash.contains("row.barsOn = air[0] == Signal.WEAK ? Signal.WEAK_COLOR : 0;"));
    }

    @Test public void qualityMatchesSettlingBehavior() {
        long t = 100_000L;
        Signal.reset(t);
        assertEquals(-1, Signal.quality(t + 1_000));
        Signal.frame(new int[]{0x0c, 0, 0}, t + 2_000);
        assertEquals(-1, Signal.quality(t + 2_500));
        Signal.frame(new int[]{0x0c, 95, 0}, t + 4_000);
        assertEquals(95, Signal.quality(t + 4_500));
        assertEquals(-1, Signal.quality(t + 4_000 + Signal.STALE_MS + 1));
    }
}
