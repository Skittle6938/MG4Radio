package app.mg4dash.radiodash;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.lang.reflect.Field;

/**
 * Focus audio de la radio (MG4Dash #99, MG4Radio #30) : sur les anciens firmwares, une radio qui n'a pas le focus
 * (perte définitive, ou jamais lancée) ou qui a été mise en pause par l'utilisateur ignore -2 / -3 / +1 (évite que
 * CarPlay ou le focus transitoire marche arrière du SystemUI ne démute ou ne relance la radio). Une radio en lecture
 * reprend comme avant après un appel, un guidage, Siri ou la marche arrière.
 * Le firmware est fixé directement (sur la voiture : présence du lanceur com.saicmotor.hmi.launcher).
 */
public class FocusTest {
    private static final int GAIN = 1, LOSS = -1, LOSS_TRANSIENT = -2, LOSS_DUCK = -3;
    private final FakeContext c = new FakeContext();

    private static void set(String name, Object v) throws Exception {
        Field f = Focus.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(null, v);
    }

    private static void firmware(boolean old) throws Exception { set("legacy", old); }

    @Test public void newFirmwareKeepsTheOriginalBehaviour() throws Exception {
        firmware(false);
        for (boolean focus : new boolean[] {false, true}) {
            for (boolean paused : new boolean[] {false, true}) {
                assertFalse(Focus.skip(c, LOSS, focus, paused));
                assertFalse(Focus.skip(c, GAIN, focus, paused));
                assertFalse(Focus.skip(c, LOSS_TRANSIENT, focus, paused));
                assertFalse(Focus.skip(c, LOSS_DUCK, focus, paused));
            }
        }
    }

    @Test public void oldFirmwareWithoutFocusDoesNotResume() throws Exception {
        firmware(true);
        assertFalse("la perte elle-même suit le code d'origine", Focus.skip(c, LOSS, true, false));
        assertTrue("CarPlay rend le son : la radio ne repart pas", Focus.skip(c, GAIN, false, false));
        // Pas seulement la première fois : un deuxième son rendu ne la relance pas non plus
        assertTrue(Focus.skip(c, GAIN, false, false));
        assertTrue(Focus.skip(c, GAIN, false, false));
    }

    @Test public void oldFirmwareReverseGearWithoutFocusDoesNotWakeTheRadio() throws Exception {
        firmware(true);
        // Perte définitive, puis focus transitoire du SystemUI à la marche arrière : la radio reste arrêtée
        Focus.skip(c, LOSS, true, false);
        assertTrue(Focus.skip(c, LOSS_TRANSIENT, false, false));
        assertTrue(Focus.skip(c, LOSS_DUCK, false, false));
        assertTrue(Focus.skip(c, GAIN, false, false));
    }

    @Test public void oldFirmwarePausedByUserIgnoresReverseGearAndStaysMuted() throws Exception {
        firmware(true);
        // Radio mise en pause par l'utilisateur (hasFocus=true, stoppedByUser=true) :
        // -2 est ignoré (ne doit pas appeler closeRadio() -> RadioTuner.setMute(false) en marche arrière)
        assertTrue(Focus.skip(c, LOSS_TRANSIENT, true, true));
        assertTrue(Focus.skip(c, LOSS_DUCK, true, true));
        // +1 en sortie de marche arrière est aussi ignoré (la radio reste en pause)
        assertTrue(Focus.skip(c, GAIN, true, true));
        // En revanche une perte définitive (-1, ex. bascule vers CarPlay/BT) suit le code d'origine
        assertFalse(Focus.skip(c, LOSS, true, true));
    }

    @Test public void oldFirmwarePlayingResumesAfterATemporaryLoss() throws Exception {
        firmware(true);
        assertFalse(Focus.skip(c, LOSS_TRANSIENT, true, false));
        assertFalse(Focus.skip(c, GAIN, true, false));
        assertFalse(Focus.skip(c, LOSS_DUCK, true, false));
        assertFalse(Focus.skip(c, GAIN, true, false));
    }

    @Test public void oldFirmwarePlayingFollowsTheOriginalCodeForEveryChange() throws Exception {
        firmware(true);
        assertFalse(Focus.skip(c, LOSS, true, false));
        assertFalse(Focus.skip(c, LOSS_TRANSIENT, true, false));
        assertFalse(Focus.skip(c, LOSS_DUCK, true, false));
        assertFalse(Focus.skip(c, GAIN, true, false));
    }

    @Test public void otherChangesAreLeftAlone() throws Exception {
        firmware(true);
        for (boolean focus : new boolean[] {false, true}) {
            for (boolean paused : new boolean[] {false, true}) {
                assertFalse(Focus.skip(c, 0, focus, paused));
                assertFalse(Focus.skip(c, 2, focus, paused));
            }
        }
    }

    @Test public void firmwareUnknownWithoutContextKeepsTheOriginalBehaviour() throws Exception {
        set("legacy", null);
        // Pas de gestionnaire de paquets : nouveau firmware, comme d'origine
        assertFalse(Focus.skip(c, LOSS, false, false));
        assertFalse(Focus.skip(c, GAIN, false, false));
        assertFalse(Focus.skip(c, LOSS_TRANSIENT, true, true));
        set("legacy", null);
    }

    /** Le smali passe bien mHasAudioFocus et mStoppedByUser à Focus.skip, avant tout le code d'origine. */
    @Test public void smaliPassesTheRadioFocusAndPauseStateToSkip() throws Exception {
        String svc = Repo.read(Repo.file("dash/smali/com/saicmotor/radio/service/RadioService.smali"));
        int start = svc.indexOf(".method public onAudioFocusChange(I)V");
        assertTrue("onAudioFocusChange introuvable", start >= 0);
        String body = svc.substring(start, svc.indexOf(".end method", start));
        assertTrue("onAudioFocusChange doit lire mHasAudioFocus et mStoppedByUser avant Focus.skip(Context, int, boolean, boolean)",
                java.util.regex.Pattern.compile(
                        "iget-boolean v0, p0, Lcom/saicmotor/radio/service/RadioService;->mHasAudioFocus:Z\\s+"
                                + "iget-boolean v1, p0, Lcom/saicmotor/radio/service/RadioService;->mStoppedByUser:Z\\s+"
                                + "invoke-static \\{p0, p1, v0, v1\\}, Lapp/mg4dash/radiodash/Focus;->skip\\(Landroid/content/Context;IZZ\\)Z\\s+"
                                + "move-result v0\\s+if-eqz v0, :rd_focus_go\\s+return-void\\s+:rd_focus_go")
                        .matcher(body).find());
    }
}
