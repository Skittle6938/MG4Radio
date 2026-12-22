package app.mg4dash.radiodash;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.file.Files;

/**
 * Relevé de réception (essai pour la bascule DAB+ → FM) : lecture des trames du tuner sur les lignes réelles relevées
 * sur une MG4 SWI69 le 12/12/2026, lignes du fichier, et budget d'écriture (éteint par défaut, par paquets, plafonné).
 */
public class ReceptionTest {
    private static final String RECEIVED_09 = "12-12 13:44:01.232 I/radio_hw_resp( 2338): Respond#86: 0d 0a 86 00 04 09 b2 0a 66 ";
    private static final String RECEIVED_0C = "12-12 13:44:01.242 I/radio_hw_resp( 2338): Respond#86: 0d 0a 86 00 06 0c 64 00 00 00 13 ";
    private static final String LOST_09 = "12-12 13:46:00.555 I/radio_hw_resp( 2338): Respond#86: 0d 0a 86 00 04 09 b1 02 5d ";
    private static final String LOST_0C = "12-12 13:46:00.565 I/radio_hw_resp( 2338): Respond#86: 0d 0a 86 00 06 0c 00 02 00 00 b1 ";
    private static final String STATE_0E = "12-12 13:44:01.252 I/radio_hw_resp( 2338): Respond#86: 0d 0a 86 00 03 0e 00 ae ";
    private static final String FOLLOWING = "12-12 13:43:59.082 I/radio_hw_resp( 2338): Respond#86: 0d 0a 86 00 03 0b 02 ad ";
    private static final String TUNE = "12-12 13:43:49.361 I/radio_hw_resp( 2338): Respond#86: 0d 0a 86 00 0f 01 00 02 c6 b0 f0 0e 00 00 fe 10 00 00 00 31 ";
    private static final String TUNE_RTL = "12-12 13:45:26.515 I/radio_hw_resp( 2338): Respond#86: 0d 0a 86 00 0f 01 00 02 d4 10 f0 43 00 00 f2 11 00 00 00 c9 ";
    private static final String STATE_0D = "12-12 13:44:19.536 I/radio_hw_resp( 2338): Respond#86: 0d 0a 86 00 03 0d 01 ae ";
    private static final String LIST = "12-12 13:46:18.229 I/radio_hw_resp( 2338): Respond#86: 0d 0a 86 00 06 05 06 05 1a 00 cd ";

    @Test public void realFramesAreRead() {
        assertArrayEquals(new int[] {0x09, 0xb2, 0x0a}, Reception.frame(RECEIVED_09));
        assertArrayEquals(new int[] {0x0c, 0x64, 0, 0, 0}, Reception.frame(RECEIVED_0C));
        assertArrayEquals(new int[] {0x09, 0xb1, 0x02}, Reception.frame(LOST_09));
        assertArrayEquals(new int[] {0x0c, 0, 2, 0, 0}, Reception.frame(LOST_0C));
        assertArrayEquals(new int[] {0x0e, 0}, Reception.frame(STATE_0E));
        assertArrayEquals(new int[] {0x0b, 2}, Reception.frame(FOLLOWING));
        assertArrayEquals(new int[] {0x0d, 1}, Reception.frame(STATE_0D));
        assertEquals(14, Reception.frame(TUNE).length);
        assertEquals(0x05, Reception.frame(LIST)[0]);
        assertEquals("13:44:01", Reception.time(RECEIVED_09));
    }

    /** Autre ligne du tuner, trame coupée par le journal ou somme de contrôle fausse : rien n'est relevé. */
    @Test public void otherLinesAreIgnored() {
        assertNull(Reception.frame(null));
        assertNull(Reception.frame("12-12 13:44:01.272 I/radio_hw_resp( 2338): soc can communicate with dab"));
        assertNull(Reception.frame("12-12 13:44:01.342 I/radio_hw_resp( 2338): Respond#80: 0d 0a 80 00 02 01 9a "));
        assertNull(Reception.frame("12-12 13:44:01.232 I/radio_hw_resp( 2338): Respond#86: 0d 0a 86 00 04 09 b2 0a 67 "));
        assertNull(Reception.frame("12-12 13:44:01.232 I/radio_hw_resp( 2338): Respond#86: 0d 0a 86 00 04 09 b2 "));
        assertNull(Reception.frame("12-12 13:44:01.232 I/radio_hw_resp( 2338): Respond#86: 0d 0a 86 00 04 09 zz 0a 66 "));
        assertNull(Reception.frame("12-12 13:44:01.232 I/radio_hw_resp( 2338): Respond#86: 0d 0a 86 00 "));
        assertNull(Reception.time("--------- beginning of main"));
        assertNull(Reception.time(""));
    }

    @Test public void rowsOfATrip() {
        Reception.Frames f = new Reception.Frames();
        assertEquals("13:43:49;T;181936;F00E;FE10", row(f, TUNE));
        assertEquals("13:43:59;F;02", row(f, FOLLOWING));
        assertNull(row(f, FOLLOWING));                        // suivi de service inchangé : rien
        assertNull(row(f, RECEIVED_09));                      // la trame 09 attend la trame 0c
        assertEquals("13:44:01;D;FE10;b20a;64000000;02", row(f, RECEIVED_0C));
        assertEquals("13:44:01;X;0e;00", row(f, STATE_0E));
        assertNull(row(f, STATE_0E));                         // autre trame d'état inchangée : rien
        assertEquals("13:44:19;X;0d;01", row(f, STATE_0D));
        assertNull(row(f, LIST));                             // liste des stations : rien
        assertEquals("13:45:26;T;185360;F043;F211", row(f, TUNE_RTL));
        assertNull(row(f, LOST_09));
        assertEquals("13:46:00;D;F211;b102;00020000;02", row(f, LOST_0C));
        // Trame 0c sans trame 09 juste avant : la mesure d'avant n'est pas recopiée
        assertEquals("13:46:00;D;F211;;00020000;02", row(f, LOST_0C));
        assertEquals("13:44:01;X;0e;00", row(f, STATE_0E));  // après un accord, l'état est redonné une fois
    }

    @Test public void fmRow() {
        assertEquals("14:03:36;M;105900;62;7;13", Reception.fmRow("14:03:36", "105900", "RadioSignal [signalStrength=62, usn=7, wam=13]"));
        assertEquals("14:03:36;M;;-3;0;24", Reception.fmRow("14:03:36", null, "RadioSignal [agc=1, signalStrength=-3, quality=5, usn=0, wam=24]"));
        assertNull(Reception.fmRow("14:03:36", "105900", "RadioSignal []"));
        assertNull(Reception.fmRow("14:03:36", "105900", null));
    }

    /** Chaque démarrage du relevé dit si c'est l'autoradio entier ou la radio seule qui a redémarré. */
    @Test public void startLineTellsARebootFromARestart() throws Exception {
        assertEquals("# 2026-12-12 14:45:47 start uptime=35s pid=3559", Reception.startLine("2026-12-12 14:45:47", 35_400, 3559));
        assertTrue(Reception.startLine("d", 0, 1).startsWith("# "));   // ligne de commentaire, ignorée par l'analyse
        String src = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/Reception.java").toPath()), "UTF-8");
        assertTrue(src.contains("j.add(startLine(stamp(\"yyyy-MM-dd HH:mm:ss\"), SystemClock.elapsedRealtime(), android.os.Process.myPid()),"));
    }

    /** Règle du projet : aucun journal sans demande. Seule la valeur 1 allume le relevé. */
    @Test public void offByDefault() throws Exception {
        assertFalse(Reception.enabled(null));
        assertFalse(Reception.enabled(""));
        assertFalse(Reception.enabled("0"));
        assertFalse(Reception.enabled("true"));
        assertTrue(Reception.enabled("1"));
        assertTrue(Reception.enabled(" 1 "));
        String src = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/Reception.java").toPath()), "UTF-8");
        // Le fichier n'existe (et la mesure FM n'écrit) que si la clé est à 1 ; la bascule, l'indicateur du lecteur DAB+
        // (MG4Radio #22) et un favori suivi (#33) lisent le tuner sans écrire
        assertTrue(src.contains("if (log && journal == null) {"));
        assertTrue(src.contains("boolean read = logOn || fallbackOn || viewing || following;"));
        assertTrue(src.contains("if (signal == null || j == null && Follow.hunt == null) return;"));
        // La mesure FM n'écrit jamais elle-même le fichier (elle arrive sur le fil du tuner)
        int fm = src.indexOf("public static void fm(Object signal)"), end = src.indexOf("private static Method storageInstance;");
        assertTrue(fm > 0 && end > fm);
        assertFalse(src.substring(fm, end).contains("tick("));
        assertFalse(src.substring(fm, end).contains("flush("));
    }

    /** Une heure de DAB+ (une mesure toutes les 2 s) : une écriture toutes les 30 s, moins de 100 Ko. */
    @Test public void oneHourOfDabStaysWithinTheWriteBudget() throws Exception {
        File dir = Files.createTempDirectory("reception").toFile();
        Reception.Journal j = new Reception.Journal(dir);
        Reception.Frames f = new Reception.Frames();
        long now = 1_000;
        j.add(row(f, TUNE), now);
        for (int s = 0; s < 3600; s += 2, now += 2_000) {
            for (String line : new String[] {s % 60 < 40 ? RECEIVED_09 : LOST_09, s % 60 < 40 ? RECEIVED_0C : LOST_0C, STATE_0E}) {
                j.add(row(f, line), now);
                j.tick(now);
            }
        }
        j.flush();
        assertTrue("écritures : " + j.writes, j.writes <= 121);
        assertEquals(0, j.failures);
        long bytes = new File(dir, Reception.FILE).length();
        assertTrue("taille : " + bytes, bytes > 1800 * 20 && bytes < 100 * 1024);
        String text = new String(Files.readAllBytes(new File(dir, Reception.FILE).toPath()), "UTF-8");
        assertTrue(text.startsWith(Reception.HEADER));
        assertEquals(1 + 1 + 1800 + 1, text.split("\n").length);   // en-tête, accord, 1 800 mesures, une trame d'état
    }

    /** Relevé laissé allumé des semaines : le fichier tourne à 2 Mo, un seul ancien fichier est gardé. */
    @Test public void fileIsCapped() throws Exception {
        File dir = Files.createTempDirectory("reception").toFile();
        Reception.Journal j = new Reception.Journal(dir);
        StringBuilder big = new StringBuilder();
        for (int i = 0; i < 200; i++) big.append("13:44:01;D;FE10;b20a;64000000;02\n");
        String block = big.substring(0, big.length() - 1);
        long now = 0;
        for (int i = 0; i < 1500; i++, now += Reception.FLUSH_MS) {   // 1 500 paquets de 6,6 Ko : près de 10 Mo
            j.add(block, now);
            j.tick(now);
        }
        j.flush();
        long live = new File(dir, Reception.FILE).length(), old = new File(dir, Reception.OLD).length();
        assertTrue("fichier : " + live, live <= Reception.MAX_BYTES);
        assertTrue("ancien : " + old, old > 0 && old <= Reception.MAX_BYTES);
        assertEquals(2, dir.list().length);
    }

    /** Dossier refusé (carte absente, droit manquant) : le suivant est pris ; si tout est refusé, rien ne s'accumule. */
    @Test public void unwritableFolderFallsBack() throws Exception {
        File blocked = Files.createTempFile("reception", "file").toFile();   // un fichier : aucun dossier possible dessous
        File dir = Files.createTempDirectory("reception").toFile();
        Reception.Journal j = new Reception.Journal(new File(blocked, "a"), dir);
        j.add("# start", 0);
        assertTrue(j.flush());
        assertEquals(new File(dir, Reception.FILE), j.file());
        assertEquals(1, j.writes);

        Reception.Journal none = new Reception.Journal(new File(blocked, "a"));
        none.add("# start", 0);
        assertFalse(none.flush());
        assertTrue(none.error != null && none.failures == 1);
        for (int i = 0; i < 100_000; i++) none.add("13:44:01;D;FE10;b20a;64000000;02", i);
        none.tick(Reception.FLUSH_MS * 10);
        assertEquals(0, none.writes);
    }

    /** Démarrage de la voiture, carte pas encore prête : le relevé réessaie, et prend le dossier quand il existe. */
    @Test public void storageNotReadyAtStartIsRetried() throws Exception {
        File blocked = Files.createTempFile("reception", "file").toFile();
        File dir = Files.createTempDirectory("reception").toFile();
        Reception.Journal j = new Reception.Journal();
        j.add("# start", 0);
        assertFalse(j.flush());                       // aucun dossier : rien d'écrit, pas d'exception
        assertNull(j.file());
        j.dirs(new File(blocked, "a"));
        j.add("# start", 0);
        assertFalse(j.flush());
        j.dirs(dir);                                  // la carte est prête
        j.add("# start", 0);
        assertTrue(j.flush());
        assertEquals(new File(dir, Reception.FILE), j.file());
        j.dirs(new File(blocked, "a"));               // une fois le fichier commencé, il ne change plus de dossier
        j.add("13:44:01;D;FE10;b20a;64000000;02", 0);
        assertTrue(j.flush());
        assertEquals(new File(dir, Reception.FILE), j.file());
        String src = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/Reception.java").toPath()), "UTF-8");
        assertTrue(src.contains("for (int tries = 0; journal == j && !ok && tries < OPEN_TRIES; tries++) {"));
        assertTrue(Reception.OPEN_TRIES * Reception.OPEN_RETRY_MS >= 5 * 60_000);
        // Jamais dans le dossier privé de l'appli : adb ne pourrait pas le lire après le trajet
        assertFalse(src.contains("getFilesDir()"));
    }

    /** Le relevé est suivi dès le démarrage du service, et la mesure FM passe par le rappel du tuner. */
    @Test public void wiring() throws Exception {
        String bands = new String(Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/Bands.java").toPath()), "UTF-8");
        assertTrue(bands.contains("try { DabFallback.attach(service, session); Reception.watch(service); } catch (Throwable ignored) {}"));
        String smali = new String(Files.readAllBytes(Repo.file("dash/smali/com/saicmotor/radio/service/RadioService$InternalRadioCallback.smali").toPath()), "UTF-8");
        int method = smali.indexOf(".method public onSignalInfoChanged(Landroid/hardware/radio/RadioSignal;)V");
        int hook = smali.indexOf("invoke-static {p1}, Lapp/mg4dash/radiodash/Reception;->fm(Ljava/lang/Object;)V");
        int reuse = smali.indexOf("Landroid/hardware/radio/RadioSignal;->toString()", method);
        assertTrue(method > 0 && hook > method && hook < reuse);   // avant que p1 ne soit réutilisé pour le texte
    }

    private static String row(Reception.Frames f, String line) { return f.row(Reception.time(line), Reception.frame(line)); }
}
