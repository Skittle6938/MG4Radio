package app.mg4dash.radiodash;

import static app.mg4dash.radiodash.BridgeInstall.BRIDGE_PREFIX;
import static app.mg4dash.radiodash.BridgeInstall.CAR_NONE;
import static app.mg4dash.radiodash.BridgeInstall.CAR_SWI133;
import static app.mg4dash.radiodash.BridgeInstall.CAR_SWI68;
import static app.mg4dash.radiodash.BridgeInstall.CAR_UNKNOWN;
import static app.mg4dash.radiodash.BridgeInstall.CAR_UNREADABLE;
import static app.mg4dash.radiodash.BridgeInstall.DO_FORGET;
import static app.mg4dash.radiodash.BridgeInstall.DO_INSTALL;
import static app.mg4dash.radiodash.BridgeInstall.DO_NOTHING;
import static app.mg4dash.radiodash.BridgeInstall.DO_REMOVE;
import static app.mg4dash.radiodash.BridgeInstall.DO_WAIT;
import static app.mg4dash.radiodash.BridgeInstall.MAX_FAILURES;
import static app.mg4dash.radiodash.BridgeInstall.SHORTCUT_PREFIX;
import static app.mg4dash.radiodash.BridgeInstall.carOf;
import static app.mg4dash.radiodash.BridgeInstall.decide;
import static app.mg4dash.radiodash.BridgeInstall.number;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

/**
 * Installation automatique du pont radio (BridgeInstall) : la voiture reconnue à la table de son service radio d'usine,
 * ce qui est fait dans chaque situation, les numéros des APK, et ce que les deux scripts de construction posent dans
 * Radio Dash (APK du pont, numéro, récepteur, droits), vérifié dans l'APK construite.
 */
public class BridgeInstallTest {
    /** Numéro du pont embarqué dans les cas ci-dessous. */
    private static final int N = 3;

    /**
     * Depuis la 1.6.5 bêta 20, le pont est le seul réglage de la radio d'origine (choix du propriétaire, 20/12/2026) :
     * allumé par défaut sur SWI68 et SWI133. Seul un interrupteur éteint à la main reste éteint.
     */
    @Test public void theSwitchIsOnByDefaultOnSwi68AndSwi133() {
        assertTrue(BridgeInstall.DEFAULT_ON);
        for (int car : new int[] {CAR_SWI68, CAR_SWI133}) {
            // Jamais touché : à la prochaine lecture de Radio Dash, puis gardé à jour
            assertEquals(DO_WAIT, decide(car, BridgeInstall.DEFAULT_ON, false, -1, -1, N, 0, false, 0, false));
            assertEquals(DO_INSTALL, decide(car, BridgeInstall.DEFAULT_ON, false, -1, -1, N, 0, true, 0, false));
            assertEquals(DO_NOTHING, decide(car, BridgeInstall.DEFAULT_ON, false, N, N, N, N, true, 0, false));
        }
        // Ailleurs (radio A9, firmware inconnu) : rien
        assertEquals(DO_NOTHING, decide(CAR_NONE, BridgeInstall.DEFAULT_ON, false, -1, -1, N, 0, true, 0, false));
        assertEquals(DO_NOTHING, decide(CAR_UNKNOWN, BridgeInstall.DEFAULT_ON, false, -1, -1, N, 0, true, 0, false));
        // L'interrupteur lu avec le défaut du firmware, et écrit à chaque appui : éteint à la main, il le reste
        String s = Repo.read(Repo.file("helper/src/app/mg4dash/radiodash/BridgeInstall.java"));
        assertTrue(s.contains("getBoolean(ON, defaultOn())"));
        assertFalse("tout défaut doit passer par le firmware", s.contains("getBoolean(ON, DEFAULT_ON)"));
        assertTrue(s.contains("p.edit().putBoolean(ON, on);"));
    }

    /**
     * SWI165 (1.6.5 bêta 23) : son service radio a la même table que celui de SWI68, le pont s'y installait donc tout seul
     * alors que le propriétaire voulait attendre un essai ; chez le seul testeur, le DAB+ ne trouve rien (MG4Radio #33).
     * Jamais touché, l'interrupteur y est éteint : un pont posé par Radio Dash est retiré. Allumé à la main, il marche
     * comme sur SWI68.
     */
    @Test public void theSwitchIsOffByDefaultOnSwi165() {
        assertFalse(BridgeInstall.defaultOn("SWI165-29176-1100R11"));
        assertFalse(BridgeInstall.defaultOn(" swi165-29176-1100R11 "));
        assertTrue(BridgeInstall.defaultOn("SWI68-29958-1300R59"));
        assertTrue(BridgeInstall.defaultOn("SWI68-29958-1300R46"));
        assertTrue(BridgeInstall.defaultOn("SWI133-30001-1100R42"));
        // Firmware illisible : la table du service décide seule, comme avant
        assertTrue(BridgeInstall.defaultOn(""));
        assertTrue(BridgeInstall.defaultOn(null));
        boolean swi165 = BridgeInstall.defaultOn("SWI165-29176-1100R11");
        // Reconnue comme une SWI68 par sa table : rien n'est installé, un pont déjà posé est retiré
        assertEquals(DO_NOTHING, decide(CAR_SWI68, swi165, false, -1, -1, N, 0, true, 0, false));
        assertEquals(DO_REMOVE, decide(CAR_SWI68, swi165, false, N, N, N, N, true, 0, false));
        // Allumé à la main : installé et gardé à jour comme sur SWI68
        assertEquals(DO_INSTALL, decide(CAR_SWI68, true, false, -1, -1, N, 0, true, 0, false));
        assertEquals(DO_NOTHING, decide(CAR_SWI68, true, false, N, N, N, N, true, 0, false));
    }

    /** Hors voiture, le firmware se lit sans planter (méthode native absente) et reste le même ensuite. */
    @Test public void theFirmwareIsReadOnceWithoutCrashing() {
        String f = BridgeInstall.firmware();
        assertNotNull(f);
        assertEquals(f, BridgeInstall.firmware());
    }

    @Test public void theCarIsKnownByItsFactoryTableAndUid() {
        assertEquals(CAR_SWI68, carOf(true, BridgeTable.SWI68_FUNCTIONS, null, null));
        assertEquals(CAR_SWI133, carOf(true, BridgeTable.SWI133_FUNCTIONS, null, "android.uid.system"));
        // Table différente, uid inattendu, ou pas d'écran radio d'origine (SWI196) : inconnue, rien n'est installé
        assertEquals(CAR_UNKNOWN, carOf(true, 52, "tune = 9 au lieu de 8", null));
        assertEquals(CAR_UNKNOWN, carOf(true, 52, null, "android.uid.system"));
        assertEquals(CAR_UNKNOWN, carOf(true, 58, null, null));
        assertEquals(CAR_UNKNOWN, carOf(true, 60, "60 fonctions", null));
        assertEquals(CAR_UNKNOWN, carOf(false, 52, null, null));
        // Table illisible cette fois : rien ne change avant un nouvel essai
        assertEquals(CAR_UNREADABLE, carOf(true, -1, "illisible", null));
    }

    @Test public void firstInstallOnlyWhenTheStockRadioCannotPlay() {
        assertEquals(DO_INSTALL, decide(CAR_SWI68, true, false, -1, -1, N, 0, true, 0, false));
        assertEquals(DO_INSTALL, decide(CAR_SWI133, true, false, -1, -1, N, 0, true, 0, false));
        // La radio d'origine peut jouer : à la prochaine lecture de Radio Dash
        assertEquals(DO_WAIT, decide(CAR_SWI68, true, false, -1, -1, N, 0, false, 0, false));
        // Pont déjà là, plus ancien : la radio d'origine ne joue plus, mise à jour tout de suite
        assertEquals(DO_INSTALL, decide(CAR_SWI68, true, false, N - 1, N - 1, N, N - 1, false, 0, false));
        // Raccourci pas installé après un échec, pont en place : on finit
        assertEquals(DO_INSTALL, decide(CAR_SWI68, true, false, N, -1, N, 0, false, 1, false));
        // À jour, ou Radio Dash construite sans pont : rien
        assertEquals(DO_NOTHING, decide(CAR_SWI68, true, false, N, N, N, N, true, 0, false));
        assertEquals(DO_NOTHING, decide(CAR_SWI68, true, false, -1, -1, 0, 0, true, 0, false));
    }

    @Test public void removedWhenOffNeutralOrNotRecognised() {
        assertEquals(DO_REMOVE, decide(CAR_SWI68, false, false, N, N, N, N, true, 0, false));
        assertEquals(DO_REMOVE, decide(CAR_SWI133, true, true, N, N, N, N, true, 0, false));
        assertEquals(DO_REMOVE, decide(CAR_UNKNOWN, true, false, N, -1, N, N, true, 0, false));
        assertEquals(DO_REMOVE, decide(CAR_NONE, true, false, -1, N, N, N, true, 0, false));
        // Rien de Radio Dash en place : rien à retirer
        assertEquals(DO_NOTHING, decide(CAR_SWI68, false, false, -1, -1, N, 0, true, 0, false));
        assertEquals(DO_NOTHING, decide(CAR_UNKNOWN, true, false, -1, -1, N, 0, true, 0, false));
    }

    @Test public void neverPutBackWhatWasRemovedWithoutRadioDash() {
        assertEquals(DO_FORGET, decide(CAR_SWI68, true, false, -1, N, N, N, true, 0, false));
        assertEquals(DO_FORGET, decide(CAR_SWI68, true, false, N, -1, N, N, true, 0, false));
        assertEquals(DO_FORGET, decide(CAR_SWI133, true, false, -1, -1, N, N - 1, true, 0, false));
    }

    @Test public void anUnreadableTableChangesNothing() {
        assertEquals(DO_NOTHING, decide(CAR_UNREADABLE, true, false, N - 1, N - 1, N, N - 1, true, 0, false));
        assertEquals(DO_NOTHING, decide(CAR_UNREADABLE, false, true, N, N, N, N, true, 0, false));
    }

    @Test public void stopsAfterThreeFailuresOfTheSameBridge() {
        assertEquals(DO_INSTALL, decide(CAR_SWI68, true, false, -1, -1, N, 0, true, MAX_FAILURES - 1, false));
        assertEquals(DO_NOTHING, decide(CAR_SWI68, true, false, -1, -1, N, 0, true, MAX_FAILURES, false));
        assertEquals(3, MAX_FAILURES);
    }

    @Test public void versionNumbers() {
        assertEquals(1, number("radiodash-bridge-1", BRIDGE_PREFIX));
        assertEquals(12, number("radiodash-shortcut-12", SHORTCUT_PREFIX));
        assertEquals(-1, number("radiodash-bridge-1", SHORTCUT_PREFIX));
        assertEquals(-1, number("1.0.0", BRIDGE_PREFIX));
        assertEquals(-1, number(null, BRIDGE_PREFIX));
        assertEquals(-1, number("radiodash-bridge-0", BRIDGE_PREFIX));
        assertEquals(-1, number("radiodash-bridge-x", BRIDGE_PREFIX));
    }

    /** La table partagée par le pont et Radio Dash : 52 fonctions sur SWI68, 58 sur SWI133, les autres refusées. */
    @Test public void sharedTableAcceptsBothKnownSizesOnly() {
        assertEquals(BridgeTable.SWI133_FUNCTIONS, BridgeTable.FUNCTIONS.length);
        Map<String, Integer> listener = new HashMap<>();
        listener.put("onProgramListChanged", BridgeTable.ON_PROGRAM_LIST_CHANGED);
        listener.put("onCurrentProgramChanged", BridgeTable.ON_CURRENT_PROGRAM_CHANGED);
        listener.put("onDabServiceLogoChanged", BridgeTable.ON_DAB_SERVICE_LOGO_CHANGED);
        for (int size : new int[] {BridgeTable.SWI68_FUNCTIONS, BridgeTable.SWI133_FUNCTIONS}) {
            Map<String, Integer> app = new HashMap<>();
            for (int i = 0; i < size; i++) app.put(BridgeTable.FUNCTIONS[i], i + 1);
            assertNull(size + " fonctions", BridgeTable.compare(app, listener));
            app.remove(BridgeTable.FUNCTIONS[size - 1]);
            assertNotNull(size - 1 + " fonctions", BridgeTable.compare(app, listener));
        }
        Map<String, Integer> app = new HashMap<>();
        for (int i = 0; i < BridgeTable.SWI68_FUNCTIONS; i++) app.put(BridgeTable.FUNCTIONS[i], i + 1);
        Map<String, Integer> moved = new HashMap<>(listener);
        moved.put("onDabServiceLogoChanged", 15);
        assertNotNull(BridgeTable.compare(app, moved));
    }

    /** Les deux scripts (Linux et Windows) construisent le pont et le posent dans Radio Dash de la même façon. */
    @Test public void bothBuildScriptsCarryTheBridge() {
        String[] needed = {
            "<meta-data android:name=\"radiodash.bridge\" android:value=\"",
            "<receiver android:name=\"app.mg4dash.radiodash.BridgeReceiver\" android:exported=\"false\"><intent-filter>",
            "<action android:name=\"android.intent.action.BOOT_COMPLETED\"/>",
            "<action android:name=\"android.intent.action.MY_PACKAGE_REPLACED\"/></intent-filter></receiver>",
            "android.permission.INSTALL_PACKAGES", "android.permission.DELETE_PACKAGES", "android.permission.REBOOT",
            "radiodash-bridge-swi68", "radiodash-bridge-swi133", "radiodash-shortcut",
        };
        String sh = Repo.read(Repo.file("scripts/build.sh")), ps = Repo.read(Repo.file("build.ps1"));
        for (String n : needed) {
            assertTrue("build.sh : " + n, sh.contains(n));
            assertTrue("build.ps1 : " + n, ps.contains(n));
        }
        assertTrue(sh.contains("scripts/build_bridge.sh") && sh.contains("$app/assets/bridge"));
        assertTrue(ps.contains("scripts\\build_bridge.ps1") && ps.contains("$app\\assets\\bridge"));
        for (String script : new String[] {"scripts/build_bridge.sh", "scripts/build_bridge.ps1"}) {
            String s = Repo.read(Repo.file(script));
            for (String apk : new String[] {BridgeInstall.SWI68_APK, BridgeInstall.SWI133_APK, BridgeInstall.SHORTCUT_APK}) {
                assertTrue(script + " : " + apk, s.contains(apk.replace(".apk", "")));
            }
            assertTrue(script, s.contains(BRIDGE_PREFIX) && s.contains(SHORTCUT_PREFIX));
            assertTrue(script, s.contains("BridgeTable.java") && s.contains("android.uid.system"));
        }
        assertEquals("app.mg4dash.radiodash.BridgeReceiver", BridgeReceiver.class.getName());
        assertEquals("radiodash.bridge", BridgeInstall.META);
        assertEquals("bridge/", BridgeInstall.ASSETS);
    }

    @Test public void theBuiltApkIsChecked() {
        String verify = Repo.read(Repo.file("scripts/verify_apk.sh"));
        for (String f : new String[] {"radiodash.bridge is not", "BridgeReceiver is not declared", "is not declared\"",
                "assets/bridge/$name.apk missing", "do not pass verify_bridge.sh"}) {
            assertTrue(f, verify.contains(f));
        }
    }

    /**
     * Radio d'origine désactivée (l'ancien « Couper la radio d'origine » de MG4Dash) : rien n'est installé, ce serait
     * désactivé aussi. Rallumée, un pont déjà là redemande le soft reset.
     */
    @Test public void nothingInstalledWhileTheStockRadioIsSwitchedOff() {
        assertEquals(BridgeInstall.DO_BLOCKED, decide(CAR_SWI68, true, false, -1, -1, N, 0, true, 0, true));
        assertEquals(BridgeInstall.DO_BLOCKED, decide(CAR_SWI133, true, false, N - 1, N - 1, N, N - 1, true, 0, true));
        assertEquals(BridgeInstall.DO_BLOCKED, decide(CAR_SWI68, true, false, N, N, N, N, true, 0, true));
        // Éteint : retiré quand même ; firmware inconnu : rien
        assertEquals(DO_REMOVE, decide(CAR_SWI68, false, false, N, N, N, N, true, 0, true));
        assertEquals(DO_NOTHING, decide(CAR_UNKNOWN, true, false, -1, -1, N, 0, true, 0, true));
        String s = Repo.read(Repo.file("helper/src/app/mg4dash/radiodash/BridgeInstall.java"));
        assertTrue(s.contains("boolean off = disabled(pm, SERVICE) || disabled(pm, SCREEN);"));
        assertTrue(s.contains("boolean safe = bridge >= 0 || playing(c);"));
        assertTrue(s.contains("if (!off && p.getBoolean(BLOCKED, false)) {"));
        assertTrue(s.contains("if (bridge >= 0) e.putBoolean(REBOOT, true).putBoolean(REBOOT_SHOWN, false);"));
        assertTrue(s.contains("if (bridge >= 0 && !p.getBoolean(BLOCKED, false)) p.edit().putBoolean(BLOCKED, true).apply();"));
        assertEquals("rd_bridge_blocked", BridgeInstall.BLOCKED);
        assertTrue(Texts.tr(java.util.Locale.FRENCH, BridgeInstall.T_BLOCKED).startsWith("En attente : MG4Dash a coupé"));
    }

    /** Le pont est le seul réglage de la radio d'origine : plus de reprise de la main (retirée en 1.6.5 bêta 20). */
    @Test public void noTakeoverAnyMore() {
        assertFalse(Repo.file("helper/src/app/mg4dash/radiodash/StockRadio.java").exists());
        java.io.File[] files = Repo.file("helper/src/app/mg4dash/radiodash").listFiles();
        assertNotNull(files);
        for (java.io.File f : files) {
            String s = Repo.read(f);
            assertFalse(f.getName(), s.contains("radiodash_stock_takeover"));
            assertFalse(f.getName(), s.contains("StockRadio."));
        }
    }
}
