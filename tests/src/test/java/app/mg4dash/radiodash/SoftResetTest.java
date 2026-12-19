package app.mg4dash.radiodash;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** MG4Radio #30 : après pm.reboot, l'écran d'une voiture est resté noir ; Radio Dash dit de faire un soft reset. */
public class SoftResetTest {
    @Test public void radioDashNeverRestartsTheScreenItself() {
        String b = Repo.read(Repo.file("helper/src/app/mg4dash/radiodash/BridgeInstall.java"));
        assertFalse(b.contains(".reboot("));
        assertFalse(b.contains("PowerManager"));
        assertTrue(b.contains("RdsPage.tell(a, tr(T_RESTART_TITLE), tr(T_RESTART));"));
        String r = Repo.read(Repo.file("helper/src/app/mg4dash/radiodash/RdsPage.java"));
        assertFalse(r.contains("BridgeInstall.reboot("));
        assertTrue(r.contains("new Row(tr(BridgeInstall.T_RESTART_TITLE), tr(BridgeInstall.T_RESTART), null)"));
    }

    @Test public void everyLanguageSaysSoftReset() {
        for (String[] row : Texts.I18N) {
            String s = row[BridgeInstall.T_RESTART + 1];
            assertTrue(row[0] + " : " + s, s != null && s.contains("soft reset") || "de".equals(row[0]) && s.contains("Soft-Reset"));
        }
    }
}
