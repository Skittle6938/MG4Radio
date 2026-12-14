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
     * Branchements : le fil du tuner nourrit l'indicateur ; le lecteur DAB+ à l'écran fait lire le tuner, sans rien
     * écrire (pas même l'état d'une panne de lecture) ; la mise en arrière-plan arrête la lecture qu'il demandait.
     */
    @Test public void wiring() throws Exception {
        String rec = read("helper/src/app/mg4dash/radiodash/Reception.java");
        assertTrue(rec.contains("DabFallback.frame(f, now);\n                        if (!replay) Signal.frame(f, now);"));
        // la ligne rejouée par logcat -T 1 au (re)démarrage de la lecture n'est pas montrée comme mesure du moment
        assertTrue(rec.contains("boolean replay = true;"));
        assertTrue(rec.contains("if (j != null) j.tick(now);\n                    replay = false;"));
        assertTrue(rec.contains("if (restarts > RESTARTS_MAX && (logOn || fallbackOn)) { failed = true; state(c, \"error;logcat\"); }"));
        int viewing = rec.indexOf("static synchronized void viewing(boolean on) {");
        assertTrue(viewing > 0);
        String body = rec.substring(viewing, rec.indexOf("\n    }", viewing));
        assertFalse(body.contains("state("));
        assertFalse(body.contains("Settings"));
        String dash = read("helper/src/app/mg4dash/radiodash/RadioDash.java");
        assertTrue(dash.contains("boolean dab = shownBand(a) == 4;\n        Reception.viewing(dab);"));
        assertTrue(dash.contains("Reception.viewing(false);"));
        assertTrue(dash.contains("dabInfo(a);\n                signal(a);"));
        // « Non reçue » dans les six langues de Radio Dash
        int i18n = dash.indexOf("{\"Not received\", \"Non reçue\", \"Kein Empfang\", \"Sin recepción\", \"Non ricevuta\", \"Geen ontvangst\"}");
        assertTrue(i18n > 0);
        assertTrue(dash.contains("tr(18)"));
        // Dans les deux lecteurs DAB+ : le texte « Non reçue » après le multiplex, qui ne le pousse pas hors de l'écran
        for (String f : new String[]{"radio_dab_fragment", "radio_dab_fragment_right"}) {
            String xml = read("dash/res/layout-w1778dp/" + f + ".xml");
            int name = xml.indexOf("@id/tv_dab_radio_ensemble_name"), lost = xml.indexOf("android:tag=\"rd_signal_lost\"");
            assertTrue(f, name > 0 && lost > name);
            String line = xml.substring(xml.lastIndexOf('\n', name), xml.indexOf('\n', name));
            assertTrue(f, line.contains("android:layout_width=\"0.0dip\" android:layout_weight=\"1.0\""));
            assertTrue(f, line.contains("android:ellipsize=\"end\""));
            String row = xml.substring(xml.lastIndexOf("<LinearLayout", name), name);
            assertTrue(f, row.contains("android:layout_width=\"wrap_content\""));
        }
        // Le blanc posé sur l'image (Immersive) laisse « Non reçue » en rouge
        String imm = read("helper/src/app/mg4dash/radiodash/Immersive.java");
        assertTrue(imm.contains("!\"rd_signal_lost\".equals(t.getTag())"));
    }
}
