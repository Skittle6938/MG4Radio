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
}
