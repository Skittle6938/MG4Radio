package app.mg4dash.radiodash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.File;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Contrat entre le smali modifié de la radio (dash/smali) et le module d'aide (helper/src) : chaque appel
 * {@code invoke-static … Lapp/mg4dash/radiodash/…} doit viser une méthode publique et statique qui existe avec
 * exactement cette signature. apktool ne le vérifie pas : une méthode renommée ou un paramètre changé ne se voit
 * qu'en voiture, par un NoSuchMethodError qui fait planter la radio.
 */
public class SmaliContractTest {
    private static final Pattern CALL = Pattern.compile(
            "^\\s*(invoke-[a-z/]+)\\s+\\{[^}]*\\},\\s*Lapp/mg4dash/radiodash/([A-Za-z0-9_$]+);->([A-Za-z0-9_$<>]+)(\\([^)]*\\)\\S+)",
            Pattern.MULTILINE);

    @Test public void everyHelperCallFromTheSmaliExists() throws Exception {
        List<String> problems = new ArrayList<>();
        int calls = 0;
        for (File f : Repo.files("dash/smali", ".smali")) {
            Matcher m = CALL.matcher(Repo.read(f));
            while (m.find()) {
                calls++;
                String where = Repo.relative(f) + " : " + m.group(2) + "." + m.group(3) + m.group(4);
                if (!m.group(1).startsWith("invoke-static")) { problems.add(where + " appelé par " + m.group(1) + " au lieu de invoke-static"); continue; }
                Class<?> c;
                try {
                    c = Class.forName("app.mg4dash.radiodash." + m.group(2), false, getClass().getClassLoader());
                } catch (ClassNotFoundException e) {
                    problems.add(where + " : classe absente du module");
                    continue;
                }
                Method found = null;
                for (Method x : c.getDeclaredMethods()) {
                    if (x.getName().equals(m.group(3)) && descriptor(x).equals(m.group(4))) found = x;
                }
                if (found == null) problems.add(where + " : aucune méthode avec cette signature");
                else if (!Modifier.isStatic(found.getModifiers()) || !Modifier.isPublic(found.getModifiers())
                        || !Modifier.isPublic(c.getModifiers()))
                    problems.add(where + " : doit être public static dans une classe publique");
            }
        }
        assertTrue("aucun appel au module trouvé dans dash/smali : expression à revoir", calls > 0);
        if (!problems.isEmpty()) fail("Appels smali cassés :\n" + String.join("\n", problems));
    }

    /** Étoile du lecteur DAB+ : partout la règle de Radio Dash (favori d'une autre ville compris, #33), jamais celle d'origine. */
    @Test public void thePlayersDabStarFollowsTheTiles() {
        String s = Repo.read(Repo.file("dash/smali/com/saicmotor/radio/presenter/CarRadioDabPresenter.smali"));
        assertTrue(!s.contains("RadioStorage;->isDabFavorite(") && !s.contains("RadioStorage;->removeDabFavorite("));
        assertTrue(s.split("Favorites;->isDab\\(", -1).length == 6 && s.split("Favorites;->removeDab\\(", -1).length == 3);
    }

    /** Étoile du lecteur FM / AM : la même règle que les cases (favori qui suit sa station d'une ville à l'autre, #33). */
    @Test public void thePlayersFmStarFollowsTheTiles() {
        String s = Repo.read(Repo.file("dash/smali/com/saicmotor/radio/presenter/CarRadioBandPresenter.smali"));
        for (String m : new String[] {"isFavorite", "removeFavorite", "storeFavorite"}) assertEquals(m, 0, count(s, "RadioStorage;->" + m + "("));
        assertEquals(3, count(s, "Favorites;->isBand("));
        assertEquals(3, count(s, "Favorites;->isBandStation("));
        assertEquals(3, count(s, "Favorites;->removeBand("));
        assertEquals(2, count(s, "Favorites;->storeBand("));
    }

    /** Favoris DAB+ (DabFollow, #33) : toute station est annoncée avant de partir au tuner, et chaque liste du tuner est lue. */
    @Test public void dabFollowSeesEveryTuneAndEveryList() {
        String service = Repo.read(Repo.file("dash/smali/com/saicmotor/radio/service/RadioService.smali"));
        assertEquals("un seul chemin vers le tuner", 1, count(service, "DabRadioStationManager;->dabTune("));
        String tune = method(service, "public tuneRadioDab(");
        int stored = tune.indexOf("RadioStorage;->storeCurrentDabStation("), seen = tune.indexOf("DabFollow;->tuned("), sent = tune.indexOf("DabRadioStationManager;->dabTune(");
        assertTrue(stored + " " + seen + " " + sent, stored > 0 && stored < seen && seen < sent);
        // Entre l'étiquette « :cond_2 » (base absente) et l'accord : vu dans tous les cas
        assertTrue(tune.lastIndexOf(":cond_2\n", seen) > stored);

        String list = method(Repo.read(Repo.file("dash/smali/com/saicmotor/radio/service/RadioService$DabTunerCallback.smali")), "public onDabStationListInfoChanged(");
        int kept = list.indexOf("RadioStorage;->storeDabStationList(Ljava/util/List;)V"), read = list.indexOf("DabFollow;->list(Ljava/util/List;)V");
        assertTrue(kept + " " + read, kept > 0 && kept < read);
    }

    private static int count(String s, String part) { return s.split(Pattern.quote(part), -1).length - 1; }

    private static String method(String smali, String start) {
        int from = smali.indexOf(".method " + start);
        assertTrue(start + " introuvable", from >= 0);
        return smali.substring(from, smali.indexOf(".end method", from));
    }

    static String descriptor(Method m) {
        StringBuilder b = new StringBuilder("(");
        for (Class<?> p : m.getParameterTypes()) b.append(type(p));
        return b.append(')').append(type(m.getReturnType())).toString();
    }

    private static String type(Class<?> c) {
        if (c.isArray()) return "[" + type(c.getComponentType());
        if (c == void.class) return "V";
        if (c == boolean.class) return "Z";
        if (c == byte.class) return "B";
        if (c == char.class) return "C";
        if (c == short.class) return "S";
        if (c == int.class) return "I";
        if (c == long.class) return "J";
        if (c == float.class) return "F";
        if (c == double.class) return "D";
        return "L" + c.getName().replace('.', '/') + ";";
    }

    @Test public void descriptorMatchesTheSmaliNotation() throws Exception {
        Method m = Bands.class.getMethod("session", android.content.Context.class, android.media.session.MediaSession.class,
                android.media.session.MediaSession.Callback.class);
        assertTrue(descriptor(m).equals(
                "(Landroid/content/Context;Landroid/media/session/MediaSession;Landroid/media/session/MediaSession$Callback;)V"));
        assertTrue(descriptor(Focus.class.getMethod("skip", android.content.Context.class, int.class, boolean.class, boolean.class)).equals("(Landroid/content/Context;IZZ)Z"));
        assertTrue(descriptor(BridgeService.class.getMethod("onDabAnnouncement", boolean.class)).equals("(Z)V"));
    }

    /**
     * SWI68 / SWI133 (issue #30) : sans CarAdapterService, RadioApp.mDabConfig reste à 0 alors que le tuner
     * renvoie déjà les fréquences FM en kHz (ex. 98500). La multiplication par 10 ne doit s'appliquer que sous
     * 20000 (0x4e20), et un seek matériel FM doit passer par la branche recherche (:cond_6).
     */
    @Test public void fmCallbackGuardsTenXScalingAndRoutesSeekBeforeScan() throws Exception {
        String smali = Repo.read(Repo.file("dash/smali/com/saicmotor/radio/service/RadioService$InternalRadioCallback.smali"));
        assertTrue("la multiplication x10 FM doit être gardée par un seuil < 20000 (0x4e20)",
                Pattern.compile("const/16 v3, 0x4e20\\s+if-ge v0, v3, :cond_4\\s+mul-int/lit8 v0, v0, 0xa").matcher(smali).find());
        assertTrue("getSearchStatus doit être testé avant la branche scan FM (:goto_3)",
                Pattern.compile("getScanStatus\\(\\)Z\\s+move-result v7\\s+const/16 v8, 0x3e8\\s+if-nez v7, :cond_8.*?getSearchStatus\\(\\)Z\\s+move-result v7\\s+if-nez v7, :cond_6",
                        Pattern.DOTALL).matcher(smali).find());
    }

    /**
     * SWI68 (issue #30) : quand la liste FM pré-scannée est vide, seekForward et seekBackward doivent retomber
     * sur le seek matériel pour la bande FM (1) comme pour AM (0), sans ouvrir le seek matériel sur DAB (4).
     */
    @Test public void fmSeekFallsBackToHardwareSeekWhenPreScannedListIsEmpty() throws Exception {
        String smali = Repo.read(Repo.file("dash/smali/com/saicmotor/radio/service/RadioService$6.smali"));
        for (String method : new String[]{"seekBackward", "seekForward"}) {
            int start = smali.indexOf(".method public " + method + "()V");
            assertTrue(method + " introuvable", start >= 0);
            int end = smali.indexOf(".end method", start);
            String body = smali.substring(start, end);
            assertTrue(method + " doit autoriser la bande FM (1) en plus de AM (0)",
                    Pattern.compile("if-eqz v0, :cond_5.*?const/4 v1, 0x1\\s+if-eq v0, v1, :cond_5",
                            Pattern.DOTALL).matcher(body).find());
        }
    }

    /**
     * SWI68 R59 / SWI165 (issues #30, #33) :
     * 1. RadioStationManager.seek(Z) doit armer onTunerSearchStarted() avant de lancer RadioStationManager$3,
     *    et RadioStationManager$3.onPostExecute() ne doit plus le rappeler tardivement ;
     * 2. RadioService.notifyTunerSearchStarted() doit retirer msg 4 avant de le poster à 8000 ms (0x1f40),
     *    et notifyTunerSearchFinished() doit aussi retirer msg 4 ;
     * 3. InternalRadioCallback.onProgramInfoChanged() ne doit PAS retirer msg 4 dans :cond_1 (sinon un
     *    callback hors bande comme 0 kHz laisse mSearching=true sans timeout), mais doit filtrer la
     *    fréquence via checkAvailableChannel (access$3500) dans :cond_6 puis retirer msg 4 juste après ;
     * 4. FmAmScan.poll (RadioDash.java) doit attendre au moins 9500 ms tant que la recherche en cours n'a
     *    pas déplacé la fréquence (lastMove <= lastSeek).
     */
    @Test public void seekArmsBeforeTunerCallClearsMsg4AndFiltersInvalidChannel() throws Exception {
        String mgr = Repo.read(Repo.file("dash/smali/com/saicmotor/radio/manager/RadioStationManager.smali"));
        int seekStart = mgr.indexOf(".method public seek(Z)V");
        assertTrue("RadioStationManager.seek(Z) introuvable", seekStart >= 0);
        String seekBody = mgr.substring(seekStart, mgr.indexOf(".end method", seekStart));
        assertTrue("seek(Z) doit appeler mRadioStationManagerListener.onTunerSearchStarted() avant RadioStationManager$3",
                Pattern.compile("checkStatusNormal\\(\\)Z\\s+move-result v0\\s+if-eqz v0, :cond_1.*?"
                                + "mRadioStationManagerListener:Lcom/saicmotor/radio/manager/RadioStationManager\\$RadioStationManagerListener;\\s+"
                                + "if-eqz v0, :cond_2\\s+"
                                + "invoke-interface \\{v0\\}, Lcom/saicmotor/radio/manager/RadioStationManager\\$RadioStationManagerListener;->onTunerSearchStarted\\(\\)V\\s+"
                                + ":cond_2.*?new-instance v0, Lcom/saicmotor/radio/manager/RadioStationManager\\$3;",
                        Pattern.DOTALL).matcher(seekBody).find());

        String task = Repo.read(Repo.file("dash/smali/com/saicmotor/radio/manager/RadioStationManager$3.smali"));
        int postStart = task.indexOf(".method protected onPostExecute(Ljava/lang/Void;)V");
        assertTrue("RadioStationManager$3.onPostExecute introuvable", postStart >= 0);
        String postBody = task.substring(postStart, task.indexOf(".end method", postStart));
        assertTrue("RadioStationManager$3.onPostExecute ne doit plus appeler onTunerSearchStarted()",
                !Pattern.compile("^\\s*invoke-.*onTunerSearchStarted", Pattern.MULTILINE).matcher(postBody).find());

        String svc = Repo.read(Repo.file("dash/smali/com/saicmotor/radio/service/RadioService.smali"));
        int startedIdx = svc.indexOf(".method private notifyTunerSearchStarted()V");
        assertTrue("notifyTunerSearchStarted introuvable", startedIdx >= 0);
        String startedBody = svc.substring(startedIdx, svc.indexOf(".end method", startedIdx));
        assertTrue("notifyTunerSearchStarted doit retirer msg 4 et poster avec délai 8000 ms (0x1f40)",
                Pattern.compile("const/4 v0, 0x4.*?mHandler:Landroid/os/Handler;\\s+"
                                + "invoke-virtual \\{v1, v0\\}, Landroid/os/Handler;->removeMessages\\(I\\)V\\s+"
                                + "const/4 v1, 0x0\\s+const/16 v2, 0x1f40\\s+.*?"
                                + "sendMessage\\(ILjava/lang/Object;I\\)V",
                        Pattern.DOTALL).matcher(startedBody).find());

        int finishedIdx = svc.indexOf(".method private notifyTunerSearchFinished()V");
        assertTrue("notifyTunerSearchFinished introuvable", finishedIdx >= 0);
        String finishedBody = svc.substring(finishedIdx, svc.indexOf(".end method", finishedIdx));
        assertTrue("notifyTunerSearchFinished doit retirer msg 2 et msg 4",
                Pattern.compile("const/4 v1, 0x2.*?removeMessages\\(I\\)V.*?const/4 v1, 0x4\\s+invoke-virtual \\{v0, v1\\}, Landroid/os/Handler;->removeMessages\\(I\\)V",
                        Pattern.DOTALL).matcher(finishedBody).find());

        String cb = Repo.read(Repo.file("dash/smali/com/saicmotor/radio/service/RadioService$InternalRadioCallback.smali"));
        int onProgStart = cb.indexOf(".method public onProgramInfoChanged(");
        assertTrue("onProgramInfoChanged introuvable", onProgStart >= 0);
        String onProg = cb.substring(onProgStart, cb.indexOf(".end method", onProgStart));
        int cond1Idx = onProg.indexOf(":cond_1");
        int cond2Idx = onProg.indexOf(":cond_2", cond1Idx);
        assertTrue(":cond_1/:cond_2 introuvables dans onProgramInfoChanged", cond1Idx >= 0 && cond2Idx > cond1Idx);
        String cond1Body = onProg.substring(cond1Idx, cond2Idx);
        assertTrue("onProgramInfoChanged (:cond_1) ne doit plus retirer msg 4 avant checkAvailableChannel",
                !Pattern.compile("^\\s*invoke-.*removeMessages", Pattern.MULTILINE).matcher(cond1Body).find());
        assertTrue("onProgramInfoChanged (:cond_6) doit filtrer via checkAvailableChannel (access$3500) puis retirer msg 4",
                Pattern.compile(":cond_6.*?getSearchStatus\\(\\)Z\\s+move-result p1\\s+if-eqz p1, :cond_11.*?"
                                + "access\\$300\\(Lcom/saicmotor/radio/service/RadioService;\\)I\\s+move-result v7\\s+"
                                + "invoke-static \\{p1, v7, v0\\}, Lcom/saicmotor/radio/service/RadioService;->access\\$3500\\(Lcom/saicmotor/radio/service/RadioService;II\\)Z\\s+"
                                + "move-result p1\\s+if-eqz p1, :cond_11.*?"
                                + "access\\$2000\\(Lcom/saicmotor/radio/service/RadioService;\\)Landroid/os/Handler;\\s+move-result-object p1\\s+"
                                + "const/4 v7, 0x4\\s+invoke-virtual \\{p1, v7\\}, Landroid/os/Handler;->removeMessages\\(I\\)V.*?"
                                + "access\\$2302",
                        Pattern.DOTALL).matcher(onProg).find());

        String dash = Repo.read(Repo.file("helper/src/app/mg4dash/radiodash/RadioDash.java"));
        assertTrue("FmAmScan.poll doit utiliser des délais fixes (2s AM / 5s FM), attendre 9_500 ms pendant un seek en cours et garder named sur lastMove > lastSeek",
                dash.contains("int waitMs = band == 0 ? 2_000 : 5_000;")
                        && dash.contains("boolean named = lastMove > lastSeek && ps != null && now - lastMove > MIN_LISTEN_MS && now - lastSeek > MIN_LISTEN_MS;")
                        && dash.contains("long need = lastMove > lastSeek ? waitMs : Math.max(waitMs, 9_500);")
                        && dash.contains("if (named || now - lastMove > need && now - lastSeek > need)")
                        && !dash.contains("seekWaitControl")
                        && !dash.contains("rd_scan_wait"));
    }

    /**
     * Scan DAB+ réel (dabScan(1), aligné sur SWI68 RadioTunerDabExt.scan()) :
     * dabRefresh appelle dabScan(1), journalise "scan DAB lancé (dabScan)", rafraîchit via queryDabStationList()
     * à +4 s et +10 s, et retombe sur queryDabStationList() si dabScan échoue ou est absent.
     */
    @Test public void dabRefreshInvokesDabScanWithFallbackToQuery() throws Exception {
        String dash = Repo.read(Repo.file("helper/src/app/mg4dash/radiodash/RadioDash.java"));
        int start = dash.indexOf("private static void dabRefresh(");
        assertTrue("dabRefresh introuvable", start >= 0);
        String body = dash.substring(start, dash.indexOf("private static long dabRefreshUntil;", start));
        assertTrue("dabRefresh doit appeler dabScan(1)", body.contains("getMethod(\"dabScan\", int.class).invoke(rm, 1)"));
        assertTrue("dabRefresh doit journaliser le lancement", body.contains("Log.i(TAG, \"scan DAB lancé (dabScan)\")"));
        assertTrue("dabRefresh doit prévoir un repli vers queryDabStationList", body.contains("if (!scanned) queryDabStations();") && body.contains("queryDabStationList"));
        assertTrue("dabRefresh doit ignorer un double appui pendant un scan DAB actif",
                body.contains("if (android.os.SystemClock.uptimeMillis() < dabRefreshUntil) return;"));
        assertTrue("dabRefresh doit garder ses callbacks sur gen, resumed et bande 4",
                body.contains("if (gen != dabScanGen || !resumed || shownBand(a) != 4) return;"));
        assertTrue("dabRefresh doit rafraîchir toutes les 3 s jusqu'à 30 s",
                body.contains("DAB_SCAN_POLL_MS") && body.contains("DAB_SCAN_MAX_MS") && body.contains("DAB_SCAN_MIN_MS"));
    }

    /**
     * Scan AM aligné sur SWI68 (RadioTunerExt.scan(1, true) + SCAN_FINIS_AM_TIME = 20 s) :
     * 1. RadioStationManager.scan(0) arme onTunerScanStarted() avant RadioStationManager$4 ;
     * 2. RadioStationManager$4 applique setConfiguration(mAmConfig), cancel(), scan(0, false) pour AM,
     *    laisse startBackgroundScan() intact pour FM, et onPostExecute() ne rappelle plus onTunerScanStarted() ;
     * 3. RadioService.checkAvailableChannel autorise jusqu'à 1701 kHz (0x6a5) en AM ;
     * 4. RadioService.notifyTunerScanStarted poste msg 3 à 20 000 ms (0x4e20) et notifyTunerScanFinished retire msg 1 & 3 ;
     * 5. InternalRadioCallback.onProgramInfoChanged journalise les callbacks AM (RadioDash.logAmProgram),
     *    n'interrompt pas le scan sur canal hors bande (ex. 0 kHz), stocke AM sans exiger isTuned(),
     *    notifie RadioDash.onAmStationScanned(I) et ne poste pas msg 1 à 1 s pour AM ;
     * 6. RadioDash.FmAmScan lance le scan matériel AM 20 s pour band == 0 tout en gardant FM intact.
     */
    @Test public void amScanMatchesSwi68HardwareSequenceAnd20sWindow() throws Exception {
        String mgr = Repo.read(Repo.file("dash/smali/com/saicmotor/radio/manager/RadioStationManager.smali"));
        int scanStart = mgr.indexOf(".method public scan(I)V");
        assertTrue("RadioStationManager.scan(I) introuvable", scanStart >= 0);
        String scanBody = mgr.substring(scanStart, mgr.indexOf(".end method", scanStart));
        assertTrue("scan(0) doit armer onTunerScanStarted() avant RadioStationManager$4",
                Pattern.compile("if-nez p1, :cond_scan_task.*?onTunerScanStarted\\(\\)V.*?:cond_scan_task.*?new-instance v0, Lcom/saicmotor/radio/manager/RadioStationManager\\$4;",
                        Pattern.DOTALL).matcher(scanBody).find());

        String task = Repo.read(Repo.file("dash/smali/com/saicmotor/radio/manager/RadioStationManager$4.smali"));
        assertTrue("RadioStationManager$4 doit appeler getRadioConfig(0), setConfiguration, cancel() et scan(0, false)",
                Pattern.compile("getRadioConfig\\(I\\)Landroid/hardware/radio/RadioManager\\$BandConfig;.*?"
                                + "setConfiguration\\(Landroid/hardware/radio/RadioManager\\$BandConfig;\\)I.*?"
                                + "RadioTuner;->cancel\\(\\)I.*?"
                                + "invoke-virtual \\{v0, v2, v2\\}, Landroid/hardware/radio/RadioTuner;->scan\\(IZ\\)I.*?"
                                + "RadioDash;->logAmScanStart\\(I\\)V",
                        Pattern.DOTALL).matcher(task).find());
        assertTrue("RadioStationManager$4 doit garder startBackgroundScan() pour FM",
                task.contains("RadioTuner;->startBackgroundScan()Z"));
        int postStart = task.indexOf(".method protected onPostExecute(Ljava/lang/Void;)V");
        assertTrue("RadioStationManager$4.onPostExecute introuvable", postStart >= 0);
        String postBody = task.substring(postStart, task.indexOf(".end method", postStart));
        assertTrue("RadioStationManager$4.onPostExecute ne doit plus rappeler onTunerScanStarted()",
                !Pattern.compile("^\\s*invoke-.*onTunerScanStarted", Pattern.MULTILINE).matcher(postBody).find());

        String svc = Repo.read(Repo.file("dash/smali/com/saicmotor/radio/service/RadioService.smali"));
        int chkStart = svc.indexOf(".method private checkAvailableChannel(II)Z");
        String chkBody = svc.substring(chkStart, svc.indexOf(".end method", chkStart));
        assertTrue("checkAvailableChannel doit accepter jusqu'à 1701 kHz (0x6a5) en AM",
                chkBody.contains("const/16 v0, 0x6a5") && chkBody.contains("AM_FREQ_MIN"));

        int scanStartedIdx = svc.indexOf(".method private notifyTunerScanStarted()V");
        String scanStartedBody = svc.substring(scanStartedIdx, svc.indexOf(".end method", scanStartedIdx));
        assertTrue("notifyTunerScanStarted doit poster msg 3 à 20 000 ms (0x4e20) après retrait de msg 1/3",
                Pattern.compile("removeMessages\\(I\\)V.*?removeMessages\\(I\\)V.*?const/16 v2, 0x4e20.*?sendMessage\\(ILjava/lang/Object;I\\)V",
                        Pattern.DOTALL).matcher(scanStartedBody).find());
        assertTrue("notifyTunerScanStarted doit persister la liste AM vidée dans RadioStorage",
                Pattern.compile("mScannedStationsAm:Ljava/util/List;.*?clear\\(\\)V.*?storePreScannedStations\\(ILjava/util/List;\\)V",
                        Pattern.DOTALL).matcher(scanStartedBody).find());

        String cb = Repo.read(Repo.file("dash/smali/com/saicmotor/radio/service/RadioService$InternalRadioCallback.smali"));
        int onProgStart = cb.indexOf(".method public onProgramInfoChanged(");
        String onProg = cb.substring(onProgStart, cb.indexOf(".end method", onProgStart));
        assertTrue("onProgramInfoChanged doit journaliser les callbacks AM via RadioDash.logAmProgram",
                onProg.contains("RadioDash;->logAmProgram(IIZZZ)V"));
        assertTrue("onProgramInfoChanged ne doit plus appeler access$600 (notifyTunerScanFinished) sur canal AM hors bande",
                !onProg.contains("RadioService;->access$600("));
        assertTrue("onProgramInfoChanged doit exiger isTuned() avant de router AM vers :cond_e, notifier RadioDash.onAmStationScanned et ne pas poster msg 1 en AM",
                Pattern.compile(":cond_b\\s+(?:#[^\\n]*\\n\\s*)?if-eqz p1, :cond_f\\s+if-ne v3, v2, :cond_e.*?"
                                + ":cond_e.*?storePreScannedStations\\(ILjava/util/List;\\)V.*?"
                                + "RadioDash;->onAmStationScanned\\(I\\)V.*?"
                                + ":goto_4\\s+(?:#[^\\n]*\\n\\s*)?if-nez v3, :cond_post_msg1\\s+return-void",
                        Pattern.DOTALL).matcher(onProg).find());

        String dash = Repo.read(Repo.file("helper/src/app/mg4dash/radiodash/RadioDash.java"));
        assertTrue("FmAmScan doit gérer le scan matériel AM sur 20 s jusqu'à 1701 kHz sans réimporter amPreBefore",
                dash.contains("AM_MAX = 1701")
                        && dash.contains("AM_SCAN_MS = 20_000")
                        && dash.contains("command(\"scan\");")
                        && dash.contains("Stations.found(a, 0, ch);")
                        && dash.contains("if (ch >= AM_MIN && ch <= AM_MAX && !amPreBefore.contains(ch) && seen.add(ch))")
                        && !dash.contains("boolean liveActive"));
    }
}
