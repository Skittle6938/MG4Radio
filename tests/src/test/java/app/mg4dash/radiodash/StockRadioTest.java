package app.mg4dash.radiodash;

import static app.mg4dash.radiodash.StockRadio.NONE;
import static app.mg4dash.radiodash.StockRadio.OPEN_AND_PLAY;
import static app.mg4dash.radiodash.StockRadio.PLAY;
import static app.mg4dash.radiodash.StockRadio.WINDOW_MS;
import static app.mg4dash.radiodash.StockRadio.decide;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.lang.reflect.Field;
import java.nio.file.Files;

/**
 * Radio d'origine des anciens firmwares (SWI68) : MG4Radio reprend la main une fois quand la radio d'origine la prend,
 * jamais en boucle, et rien sur SWI69.
 */
public class StockRadioTest {
    private static final long T = 1_000_000;

    @Test public void stockScreenInFrontOpensMg4RadioAndPlays() {
        assertEquals(OPEN_AND_PLAY, decide(true, false, true, false, T, 0));
        assertEquals(OPEN_AND_PLAY, decide(true, true, true, false, T, 0));
    }

    @Test public void stockSourceWithoutItsScreenOnlyTakesTheSoundBack() {
        assertEquals(PLAY, decide(true, true, false, false, T, 0));
    }

    /** Perte de focus pour une autre appli (Spotify, CarPlay, BT…) : aucun signe de la radio d'origine, rien. */
    @Test public void noSignOfTheStockRadioDoesNothing() {
        assertEquals(NONE, decide(true, false, false, false, T, 0));
    }

    @Test public void alreadyPlayingDoesNothing() {
        assertEquals(NONE, decide(true, true, true, true, T, 0));
    }

    @Test public void settingOffDoesNothing() {
        assertEquals(NONE, decide(false, true, true, false, T, 0));
    }

    /** Une reprise par fenêtre : revenir à la radio d'origine juste après la laisse jouer, sans ping-pong. */
    @Test public void oneTakeoverPerWindow() {
        long last = T;
        assertEquals(NONE, decide(true, true, true, false, T + 1, last));
        assertEquals(NONE, decide(true, true, true, false, T + WINDOW_MS - 1, last));
        assertEquals(OPEN_AND_PLAY, decide(true, true, true, false, T + WINDOW_MS, last));
    }

    /** Des retours répétés à la radio d'origine, toutes les secondes pendant une minute : au plus 6 reprises. */
    @Test public void repeatedReturnsNeverLoop() {
        long last = 0;
        int takeovers = 0;
        for (long now = T; now < T + 60_000; now += 1_000) {
            if (decide(true, true, true, false, now, last) != NONE) { takeovers++; last = now; }
        }
        assertEquals(6, takeovers);
    }

    /** Éteinte par défaut tant qu'elle n'a pas été essayée sur SWI68 : seul « 1 » (posé par MG4Dash) l'allume. */
    @Test public void onlyOneTurnsItOn() {
        assertFalse(StockRadio.enabled(null));
        assertFalse(StockRadio.enabled(""));
        assertFalse(StockRadio.enabled("0"));
        assertFalse(StockRadio.enabled("true"));
        assertTrue(StockRadio.enabled("1"));
        assertTrue(StockRadio.enabled(" 1 "));
    }

    /** Ancien firmware, clé absente (réglage par défaut) : une perte de focus ou une annonce ne crée aucun fil. */
    @Test public void offByDefaultSchedulesNothing() throws Exception {
        Field legacy = Focus.class.getDeclaredField("legacy");
        legacy.setAccessible(true);
        Field app = StockRadio.class.getDeclaredField("app");
        app.setAccessible(true);
        Field handler = StockRadio.class.getDeclaredField("handler");
        handler.setAccessible(true);
        java.lang.reflect.Method schedule = StockRadio.class.getDeclaredMethod("schedule", boolean.class);
        schedule.setAccessible(true);
        legacy.set(null, true);
        app.set(null, new FakeContext());
        try {
            schedule.invoke(null, true);
            schedule.invoke(null, false);
            assertEquals("aucun fil créé", null, handler.get(null));
            Field announced = StockRadio.class.getDeclaredField("ANNOUNCED");
            announced.setAccessible(true);
            assertFalse("annonce non retenue", ((java.util.concurrent.atomic.AtomicBoolean) announced.get(null)).get());
        } finally {
            app.set(null, null);
            legacy.set(null, null);
        }
    }

    /** L'écouteur des sources n'est inscrit qu'une fois, même si le service de la radio est recréé. */
    @Test public void sourceListenerRegisteredOnce() throws Exception {
        String src = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/StockRadio.java").toPath()), "UTF-8");
        assertTrue(src.contains("private static synchronized void listenSources(Context c) {\n        if (listening) return;"));
    }

    /**
     * Éteint (par défaut, avec ou sans MG4Dash) : aucune inscription auprès du gestionnaire de sources du firmware
     * (PR 28). L'écouteur n'est inscrit qu'avec la clé à 1 : au démarrage du service, dès que la clé passe à 1 (suivi
     * de la clé), ou à la première perte du son.
     */
    @Test public void sourceListenerOnlyWhenOn() throws Exception {
        String src = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/StockRadio.java").toPath()), "UTF-8");
        assertTrue(src.contains("if (on) listenSources(service);"));
        int gate = src.indexOf("if (c == null || !enabled(setting(c))) return;");
        int listen = src.indexOf("if (!stockAnnounced) listenSources(c);");
        assertTrue(gate > 0 && listen > gate);
        assertTrue(src.contains("if (enabled(setting(c))) listenSources(c);"));
        assertEquals("trois appels seulement, tous derrière la clé", 5, src.split("listenSources\\(").length);
    }

    /** Inscription comme la radio d'origine : avec un vrai Handler, jamais null (relecture de la PR 28, M3). */
    @Test public void sourceListenerGetsARealHandler() throws Exception {
        String src = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/StockRadio.java").toPath()), "UTF-8");
        assertTrue(src.contains("register.invoke(am, sourceListener, new Handler(Looper.getMainLooper()));"));
        assertFalse(src.contains("register.invoke(am, sourceListener, null)"));
    }

    /** SWI69 (pas de lanceur hmi.launcher) : attach ne retient rien, donc la perte de focus ne déclenche rien. */
    @Test public void newFirmwareNeverArms() throws Exception {
        Field legacy = Focus.class.getDeclaredField("legacy");
        legacy.setAccessible(true);
        legacy.set(null, false);
        try {
            StockRadio.attach(new FakeContext(), null);
            Field app = StockRadio.class.getDeclaredField("app");
            app.setAccessible(true);
            assertEquals(null, app.get(null));
            StockRadio.lost();
            Field handler = StockRadio.class.getDeclaredField("handler");
            handler.setAccessible(true);
            assertEquals("aucun fil créé", null, handler.get(null));
        } finally {
            legacy.set(null, null);
        }
    }

    /** Branchements : la session (Bands.session) et la perte définitive du focus (Focus.skip), sur l'ancien firmware. */
    @Test public void wiring() throws Exception {
        String bands = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/Bands.java").toPath()), "UTF-8");
        assertTrue(bands.contains("try { StockRadio.attach(service, session); } catch (Throwable ignored) {}"));
        String focus = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/Focus.java").toPath()), "UTF-8");
        int gate = focus.indexOf("if (!legacy(c)) return false;");
        int lost = focus.indexOf("StockRadio.lost();");
        assertTrue(gate > 0 && lost > gate);
        String src = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/StockRadio.java").toPath()), "UTF-8");
        assertTrue("même test de firmware que Focus", src.contains("if (!Focus.legacy(service)) return;"));
        // Aucune désactivation de composant d'origine, aucune attente active
        assertFalse(src.contains("setComponentEnabledSetting"));
        assertFalse(src.contains("setApplicationEnabledSetting"));
        assertFalse(src.contains("Thread.sleep"));
    }
}
