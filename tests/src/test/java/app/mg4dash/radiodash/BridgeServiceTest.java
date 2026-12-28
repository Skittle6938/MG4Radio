package app.mg4dash.radiodash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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

    /** Issue #33 : le combiné ne montrait l'image d'une station qu'à sa diffusion suivante. Elle part après la station. */
    @Test public void thePictureIsSentAgainAfterEveryStationChange() {
        String s = Repo.read(Repo.file("helper/src/app/mg4dash/radiodash/BridgeService.java"));
        String refresh = s.substring(s.indexOf("private final Runnable refresh ="), s.indexOf("private void refreshSoon()"));
        int station = refresh.indexOf("send(BridgeProtocol.EV_STATION"), again = refresh.indexOf("logo = true;"),
                logo = refresh.indexOf("if (logo) send(BridgeProtocol.EV_LOGO");
        assertTrue(station > 0 && again > station && logo > again);
        assertEquals("un seul envoi de l'image", logo, refresh.lastIndexOf("if (logo) send(BridgeProtocol.EV_LOGO"));
    }

    /**
     * SWI68 / SWI133 (issue #30) : au passage en marche arrière, le SystemUI SAIC appelle radioDabStopAnnouncement().
     * Sans annonce DAB active, DabRadioStationManager.stopDabAnnouncement() ré-accorde la station stockée (et rallume
     * une radio en pause). BridgeService doit donc ignorer CMD_STOP_ANNOUNCEMENT tant qu'aucune annonce DAB n'est active.
     */
    @Test public void stopAnnouncementIsIgnoredUnlessADabAnnouncementIsActive() {
        BridgeService.onDabAnnouncement(false);
        assertFalse("sans annonce DAB active, rien à couper", BridgeService.consumeDabAnnouncement());

        BridgeService.onDabAnnouncement(true);
        assertTrue("annonce DAB active : un seul arrêt est transmis", BridgeService.consumeDabAnnouncement());
        assertFalse("un second arrêt sans nouvelle annonce est ignoré", BridgeService.consumeDabAnnouncement());

        BridgeService.onDabAnnouncement(true);
        BridgeService.onDabAnnouncement(false);
        assertFalse("fin d'annonce DAB : plus rien à couper", BridgeService.consumeDabAnnouncement());

        String svc = Repo.read(Repo.file("helper/src/app/mg4dash/radiodash/BridgeService.java"));
        assertTrue("CMD_STOP_ANNOUNCEMENT doit être gardé par consumeDabAnnouncement()",
                svc.contains("case BridgeProtocol.CMD_STOP_ANNOUNCEMENT:")
                        && svc.contains("if (!consumeDabAnnouncement())"));

        String cb = Repo.read(Repo.file("dash/smali/com/saicmotor/radio/service/RadioService$DabTunerCallback.smali"));
        assertTrue("DabTunerCallback doit notifier BridgeService.onDabAnnouncement(Z)V juste après :cond_9",
                java.util.regex.Pattern.compile(
                        ":cond_9\\s+(?:#[^\\n]*\\n\\s*)?invoke-static \\{v1\\}, Lapp/mg4dash/radiodash/BridgeService;->onDabAnnouncement\\(Z\\)V\\s+const/4 v2, 0x0\\s+if-eqz v1, :cond_a")
                        .matcher(cb).find());
    }

    /** Issue #37 : le démarrage à froid ne bloque pas le fil UI derrière checkLists ni derrière le redimensionnement du logo. */
    @Test public void coldBootDefersListsAndScalesLogoOffMain() {
        String s = Repo.read(Repo.file("helper/src/app/mg4dash/radiodash/BridgeService.java"));
        String baseline = s.substring(s.indexOf("private void baseline("), s.indexOf("private void send("));
        assertFalse("baseline() ne doit pas lancer checkLists() de façon synchrone", baseline.contains("checkLists("));
        assertTrue("baseline() doit différer listCheck", baseline.contains("postDelayed(listCheck, INITIAL_LIST_CHECK_MS)"));

        String logoCase = s.substring(s.indexOf("case BridgeProtocol.LOGO:"), s.indexOf("case BridgeProtocol.TILE_LOGO:"));
        int onMain = logoCase.indexOf("onMain(");
        int scale = logoCase.indexOf("scaleLogo(");
        assertTrue("LOGO doit redimensionner l'image hors onMain()", scale > 0 && onMain > 0 && scale > logoCase.indexOf("});", onMain));

        String listCase = s.substring(s.indexOf("case BridgeProtocol.LIST:"), s.indexOf("case BridgeProtocol.LOGO:"));
        assertTrue("LIST doit enregistrer la signature initiale si absente", listCase.contains("!listSigs.containsKey(type)"));

        String listen = s.substring(s.indexOf("private void listen("));
        assertTrue("watchStorage() doit passer par scheduleStorageLists()", listen.contains("scheduleStorageLists()"));
        assertFalse("watchStorage() ne doit pas appeler checkLists() directement", listen.contains("checkLists("));

        String slides = s.substring(s.indexOf("private final Runnable slidesReady ="), s.indexOf("private final Runnable stopScanFlag ="));
        assertTrue("slidesReady doit passer par scheduleSlideLists() (isolation Pont SAIC)", slides.contains("scheduleSlideLists()"));
        assertTrue("slidesReady doit aussi rafraîchir STATE.LOGO_KEY", slides.contains("refreshSoon()"));
        assertFalse("baseline() ne doit pas vider timedOutLists", baseline.contains("timedOutLists.clear()"));
    }
}
