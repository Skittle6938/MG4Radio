package app.mg4dash.radiodash;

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
        assertTrue(descriptor(Focus.class.getMethod("skip", android.content.Context.class, int.class)).equals("(Landroid/content/Context;I)Z"));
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
}
