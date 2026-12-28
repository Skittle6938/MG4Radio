package app.mg4dash.radiodash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

/**
 * Règles d'affichage de la carte média sur le combiné d'instrumentation (#35 #11), alignées sur MG4Link.
 */
public class ClusterPolicyTest {

    @Before public void reset() {
        ClusterPolicy.resetYield();
    }

    @Test public void defaultsMatchUserRequirements() {
        // Artwork activé par défaut
        assertTrue(ClusterPolicy.enabled(null));
        assertTrue(ClusterPolicy.enabled(""));
        assertTrue(ClusterPolicy.enabled("1"));
        assertFalse(ClusterPolicy.enabled("0"));
        assertFalse(ClusterPolicy.enabled(" 0 "));

        // Bords fondus désactivés par défaut
        assertFalse(ClusterPolicy.fadeEnabled(null));
        assertFalse(ClusterPolicy.fadeEnabled(""));
        assertFalse(ClusterPolicy.fadeEnabled("0"));
        assertTrue(ClusterPolicy.fadeEnabled("1"));
        assertTrue(ClusterPolicy.fadeEnabled(" 1 "));
    }

    @Test public void radioFocusGates() {
        // Playing (3), paused (2), or buffering (6) while Radio holds focus and no other app/source is active
        assertTrue(ClusterPolicy.hasRadioFocus(true, 3, false, null));
        assertTrue(ClusterPolicy.hasRadioFocus(true, 2, false, 1));
        assertTrue(ClusterPolicy.hasRadioFocus(true, 6, false, 4));
        // Lost radio focus
        assertFalse(ClusterPolicy.hasRadioFocus(false, 3, false, 1));
        // Another media session playing
        assertFalse(ClusterPolicy.hasRadioFocus(true, 3, true, 1));
        // Another car source active (BT, USB, CarPlay, AA) even if radio focus wasn't cleared
        assertFalse(ClusterPolicy.hasRadioFocus(true, 2, false, 5));
        assertFalse(ClusterPolicy.hasRadioFocus(true, 2, false, 6));
        assertFalse(ClusterPolicy.hasRadioFocus(true, 2, false, 7));
        assertFalse(ClusterPolicy.hasRadioFocus(true, 2, false, 50));
        assertFalse(ClusterPolicy.hasRadioFocus(true, 2, false, 70));
        // Unknown / stopped / none / error
        assertFalse(ClusterPolicy.hasRadioFocus(true, -1, false, null));
        assertFalse(ClusterPolicy.hasRadioFocus(true, ClusterPolicy.STATE_NONE, false, null));
        assertFalse(ClusterPolicy.hasRadioFocus(true, ClusterPolicy.STATE_STOPPED, false, null));
        assertFalse(ClusterPolicy.hasRadioFocus(true, ClusterPolicy.STATE_ERROR, false, null));
    }

    @Test public void carSourceClassificationMatchesSaic() {
        assertFalse(ClusterPolicy.isOtherCarSource(null));
        assertFalse(ClusterPolicy.isOtherCarSource(0));
        assertFalse(ClusterPolicy.isOtherCarSource(-1));
        assertFalse(ClusterPolicy.isOtherCarSource(1));
        assertFalse(ClusterPolicy.isOtherCarSource(2));
        assertFalse(ClusterPolicy.isOtherCarSource(4));
        assertTrue(ClusterPolicy.isOtherCarSource(5));   // BT
        assertTrue(ClusterPolicy.isOtherCarSource(6));   // USB1
        assertTrue(ClusterPolicy.isOtherCarSource(7));   // USB2
        assertTrue(ClusterPolicy.isOtherCarSource(50));  // CarPlay
        assertTrue(ClusterPolicy.isOtherCarSource(70));  // Android Auto
    }

    @Test public void otherPlayingSessionMatchesMg4Link() {
        assertFalse(ClusterPolicy.isOtherPlayingSession("com.saicmotor.radio", true, "com.saicmotor.radio"));
        assertFalse(ClusterPolicy.isOtherPlayingSession("com.allgo.app.androidauto", false, "com.saicmotor.radio"));
        assertFalse(ClusterPolicy.isOtherPlayingSession(null, true, "com.saicmotor.radio"));
        assertFalse(ClusterPolicy.isOtherPlayingSession("   ", true, "com.saicmotor.radio"));
        assertTrue(ClusterPolicy.isOtherPlayingSession("com.allgo.app.androidauto", true, "com.saicmotor.radio"));
        assertTrue(ClusterPolicy.isOtherPlayingSession("com.android.bluetooth", true, "com.saicmotor.radio"));
        assertTrue(ClusterPolicy.isOtherPlayingSession("com.spotify.music", true, "com.saicmotor.radio"));
    }

    @Test public void yieldArbitrationMatchesMg4Link() {
        long t0 = 10_000L;
        assertFalse(ClusterPolicy.yielded(t0));

        // Demande "navigation" seule : la page média reste libre
        assertFalse(ClusterPolicy.requestYield(true, "navigation", t0));
        assertFalse(ClusterPolicy.yielded(t0));

        // Demande "media" : cède la place pendant 60 s
        assertTrue(ClusterPolicy.requestYield(true, "media", t0));
        assertTrue(ClusterPolicy.yielded(t0));
        assertTrue(ClusterPolicy.yielded(t0 + ClusterPolicy.YIELD_HOLD_MS - 1));
        assertFalse(ClusterPolicy.yielded(t0 + ClusterPolicy.YIELD_HOLD_MS));

        // Heartbeat prolonge le délai
        assertFalse(ClusterPolicy.requestYield(true, null, t0 + 30_000L));
        assertTrue(ClusterPolicy.yielded(t0 + 89_999L));

        // hidden=false rend la place tout de suite
        assertTrue(ClusterPolicy.requestYield(false, "media", t0 + 40_000L));
        assertFalse(ClusterPolicy.yielded(t0 + 40_000L));

        // Valeur inconnue ou nulle : cède aussi la page média
        assertTrue(ClusterPolicy.requestYield(true, "other", t0 + 50_000L));
        assertTrue(ClusterPolicy.yielded(t0 + 50_000L));
    }

    @Test public void visibilityChecksAllGates() {
        assertTrue(ClusterPolicy.visible(true, true, true, false, 2, 0, 4, true));
        assertTrue(ClusterPolicy.visible(true, true, true, false, 2, 1000, null, true));
        assertFalse(ClusterPolicy.visible(false, true, true, false, 2, 0, 4, true));
        assertFalse(ClusterPolicy.visible(true, false, true, false, 2, 0, 4, true));
        assertFalse(ClusterPolicy.visible(true, true, false, false, 2, 0, 4, true));
        assertFalse(ClusterPolicy.visible(true, true, true, true, 2, 0, 4, true));
        assertFalse(ClusterPolicy.visible(true, true, true, false, null, 0, 4, true));
        assertFalse(ClusterPolicy.visible(true, true, true, false, 1, 0, 4, true));
        assertFalse(ClusterPolicy.visible(true, true, true, false, 2, 1001, 4, true));
        assertFalse(ClusterPolicy.visible(true, true, true, false, 2, 0, 2, true));
        assertFalse(ClusterPolicy.visible(true, true, true, false, 2, 0, 4, false));
    }

    @Test public void boundsMatchMg4Link() {
        int[] b = ClusterPolicy.bounds(1280, 480);
        assertEquals(722, b[0]);
        assertEquals(126, b[1]);
        assertEquals(260, b[2]);

        int[] small = ClusterPolicy.bounds(200, 200);
        assertEquals(0, small[0]);
        assertEquals(0, small[1]);
        assertEquals(200, small[2]);
    }

    @Test public void fadeAlphaIsSymmetricAndSmooth() {
        assertEquals(14f, ClusterPolicy.CORNER_RADIUS, 0.001f);
        assertEquals(12f, ClusterPolicy.FADE_CORNER_RADIUS, 0.001f);
        int side = 260;
        float r = ClusterPolicy.FADE_CORNER_RADIUS;
        float f = ClusterPolicy.EDGE_FADE;

        assertEquals(0, ClusterPolicy.fadeAlpha(0, 0, side, r, f));
        assertEquals(0, ClusterPolicy.fadeAlpha(side - 1, 0, side, r, f));
        assertEquals(0, ClusterPolicy.fadeAlpha(0, side - 1, side, r, f));
        assertEquals(0, ClusterPolicy.fadeAlpha(side - 1, side - 1, side, r, f));
        assertEquals(255, ClusterPolicy.fadeAlpha(130, 130, side, r, f));

        int prev = -1;
        for (int x = 0; x <= 16; x++) {
            int a = ClusterPolicy.fadeAlpha(x, 130, side, r, f);
            assertTrue("non-monotonic at x=" + x + ": " + a + " < " + prev, a >= prev);
            assertEquals("left/right symmetry at x=" + x, a, ClusterPolicy.fadeAlpha(side - 1 - x, 130, side, r, f));
            assertEquals("top/bottom symmetry at y=" + x, a, ClusterPolicy.fadeAlpha(130, x, side, r, f));
            prev = a;
        }
        assertEquals(255, prev);
    }

    @Test public void dimChannelAndMultiplyColorAreSmoothAndClamped() {
        assertEquals(255, ClusterPolicy.dimChannel(-20));
        assertEquals(255, ClusterPolicy.dimChannel(0));
        assertEquals(255, ClusterPolicy.dimChannel(ClusterPolicy.DIM_LUMA_START));
        assertEquals(ClusterPolicy.DIM_MIN_CHANNEL, ClusterPolicy.dimChannel(255));
        assertEquals(ClusterPolicy.DIM_MIN_CHANNEL, ClusterPolicy.dimChannel(300));

        assertEquals(0, ClusterPolicy.dimMultiplyColor(-10));
        assertEquals(0, ClusterPolicy.dimMultiplyColor(ClusterPolicy.DIM_LUMA_START));
        assertEquals(0xFFA8A8A8, ClusterPolicy.dimMultiplyColor(255));
        assertEquals(0xFFA8A8A8, ClusterPolicy.dimMultiplyColor(400));

        assertEquals(0xFFFFFFFF, ClusterPolicy.dimColor(0xFFFFFFFF, 0));
        assertEquals(0xFFFFFFFF, ClusterPolicy.dimColor(0xFFFFFFFF, ClusterPolicy.DIM_LUMA_START));
        assertEquals(0xFFA8A8A8, ClusterPolicy.dimColor(0xFFFFFFFF, 255));
        assertEquals(0xFF000000, ClusterPolicy.dimColor(0xFF000000, 255));
        assertEquals(0x80A8A8A8, ClusterPolicy.dimColor(0x80FFFFFF, 255));

        int prev = 255;
        for (int luma = 0; luma <= 255; luma++) {
            int c = ClusterPolicy.dimChannel(luma);
            assertTrue("non-monotonic at luma=" + luma + ": " + c + " > " + prev, c <= prev);
            assertTrue("out of range at luma=" + luma + ": " + c,
                    c >= ClusterPolicy.DIM_MIN_CHANNEL && c <= 255);
            prev = c;
        }
    }

    @Test public void wiringInBandsAndRdsPage() {
        String bands = Repo.read(Repo.file("helper/src/app/mg4dash/radiodash/Bands.java"));
        assertTrue(bands.contains("ClusterOverlay.attach(service, session);"));

        String rds = Repo.read(Repo.file("helper/src/app/mg4dash/radiodash/RdsPage.java"));
        assertTrue(rds.contains("if (ClusterOverlay.hasClusterDisplay(a)) {"));
        assertTrue(rds.contains("ClusterOverlay.isOn(a)"));
        assertTrue(rds.contains("ClusterOverlay.isFadeOn(a)"));
        assertTrue(rds.contains("@Override public boolean enabled() { return ClusterOverlay.isOn(a); }"));

        String dash = Repo.read(Repo.file("helper/src/app/mg4dash/radiodash/RadioDash.java"));
        assertTrue(dash.contains("ClusterOverlay.onRdsText(rdsCh, t);"));
        assertTrue(dash.contains("ClusterOverlay.onRdsName(ch, n);"));
        assertTrue(dash.contains("if (favsDirty && !draggingFav)"));
    }
}
