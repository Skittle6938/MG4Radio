package app.mg4dash.radiodash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Le service que relie le pont radio : déclaré dans le manifeste de Radio Dash par les deux scripts de construction
 * (Windows et Linux), vérifié dans l'APK construite, au nom attendu par le pont, et fermé aux appelants qui ne sont pas
 * signés de la même clé que Radio Dash.
 */
public class BridgeServiceTest {
    private static final String DECLARATION =
            "<service android:name=\"app.mg4dash.radiodash.BridgeService\" android:exported=\"true\"/>";

    @Test public void thePontFindsTheServiceUnderItsName() {
        assertEquals(BridgeProtocol.SERVICE_CLASS, BridgeService.class.getName());
        assertEquals("com.saicmotor.radio", BridgeProtocol.DASH_PACKAGE);
    }

    @Test public void bothBuildScriptsDeclareTheService() {
        for (String script : new String[] {"scripts/build.sh", "build.ps1"}) {
            assertTrue(script, Repo.read(Repo.file(script)).contains(DECLARATION));
        }
        String verify = Repo.read(Repo.file("scripts/verify_apk.sh"));
        assertTrue(verify.contains("BridgeService is not declared and exported"));
        assertTrue(verify.contains("Lapp/mg4dash/radiodash/BridgeService;"));
    }

    /** Le contrôle de la clé passe avant toute lecture ou commande : un autre appelant reçoit une SecurityException. */
    @Test public void onlyCallersSignedWithTheSameKeyGetIn() {
        String s = Repo.read(Repo.file("helper/src/app/mg4dash/radiodash/BridgeService.java"));
        int check = s.indexOf("if (!trusted(Binder.getCallingUid())) throw new SecurityException(");
        assertTrue("contrôle de l'appelant absent", check > 0);
        assertTrue(check < s.indexOf("switch (code)"));
        assertTrue(s.contains("checkSignatures(uid, Process.myUid()) == PackageManager.SIGNATURE_MATCH"));
    }
}
