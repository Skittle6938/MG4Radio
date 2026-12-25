package com.saicmotor.service.radio;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.os.Bundle;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.mg4dash.radiodash.BridgeProtocol;

/**
 * Le pont parle exactement comme le service radio d'origine : numéros et noms des fonctions, lecture des arguments,
 * forme des réponses, numéros des messages et des rappels, ordre des champs d'un RadioBean. La référence est
 * bridge/iface/saic-radio.txt, relevé par scripts/saic_iface.py dans les APK d'origine SWI68 (R46, R73) et SWI133
 * (R36, R42). Un écart casse l'accueil, la barre système ou le combiné sans bruit : il doit casser la compilation.
 */
public class BridgeFormatTest {
    private static final String IFACE = "bridge/iface/saic-radio.txt";
    private static final String APP_SERVICE = "bridge/service/src/com/saicmotor/service/radio/AppService.java";

    /** Toutes les fonctions de chaque firmware : même nom au même numéro, même forme de réponse. */
    @Test public void functionsMatchEveryFirmware() {
        Map<String, List<String[]>> byFirmware = rows("function");
        assertEquals(byFirmware.keySet().toString(), 4, byFirmware.size());
        for (Map.Entry<String, List<String[]>> e : byFirmware.entrySet()) {
            String fw = e.getKey();
            List<String[]> f = e.getValue();
            assertEquals(fw, fw.startsWith("SWI68") ? Saic.SWI68_FUNCTIONS : Saic.FUNCTIONS.length, f.size());
            for (String[] r : f) {
                int code = Integer.parseInt(r[2]);
                String name = r[3].substring(0, r[3].indexOf('('));
                assertEquals(fw + " " + code, name, Saic.FUNCTIONS[code - 1]);
                assertEquals(fw + " " + name, r[4].charAt(0), Saic.returns(code));
                assertEquals(name, code, Saic.code(name));
            }
        }
        assertEquals(Saic.FUNCTIONS.length, Saic.RETURNS.length());
    }

    /** Les trois messages envoyés et les deux rappels gardent leur numéro sur SWI68 comme sur SWI133. */
    @Test public void messagesAndCallbacksKeepTheirCodes() {
        for (Map.Entry<String, List<String[]>> e : rows("listener").entrySet()) {
            Map<String, Integer> codes = new HashMap<>();
            for (String[] r : e.getValue()) codes.put(r[3], Integer.parseInt(r[2]));
            assertEquals(e.getKey(), (Integer) Saic.ON_PROGRAM_LIST_CHANGED, codes.get("onProgramListChanged"));
            assertEquals(e.getKey(), (Integer) Saic.ON_CURRENT_PROGRAM_CHANGED, codes.get("onCurrentProgramChanged"));
            assertEquals(e.getKey(), (Integer) Saic.ON_DAB_SERVICE_LOGO_CHANGED, codes.get("onDabServiceLogoChanged"));
        }
        int search = 0;
        for (Map.Entry<String, List<String[]>> e : rows("callback").entrySet()) {
            for (String[] r : e.getValue()) {
                if (r[2].equals("ITuneCallback")) assertEquals(r[4], Saic.ON_FINISHED, Integer.parseInt(r[3]));
                if (r[2].equals("ISearchCallback")) {
                    assertEquals(r[4], Saic.ON_SEARCH_STATE_CHANGE, Integer.parseInt(r[3]));
                    search++;
                }
            }
        }
        assertEquals("ISearchCallback sur les deux SWI133", 2, search);
    }

    /** Un RadioBean du pont s'écrit champ pour champ comme celui de l'origine, en FM comme en DAB et vierge. */
    @Test public void radioBeanFieldOrder() {
        Map<String, List<String[]>> parcels = rows("parcel");
        assertEquals(4, parcels.size());
        Bundle fm = new Bundle();
        fm.putInt(BridgeProtocol.TYPE, BridgeProtocol.TYPE_FM);
        fm.putInt(BridgeProtocol.KHZ, 95_100);
        fm.putString(BridgeProtocol.NAME, "FIP");
        Bundle dab = new Bundle();
        dab.putInt(BridgeProtocol.TYPE, BridgeProtocol.TYPE_DAB);
        dab.putString(BridgeProtocol.NAME, "FIP");
        dab.putLong(BridgeProtocol.SID, 0xF204L);
        dab.putInt(BridgeProtocol.EID, 0xF00D);
        for (Map.Entry<String, List<String[]>> e : parcels.entrySet()) {
            List<String> expected = new ArrayList<>();
            String[] r = e.getValue().get(0);
            for (int i = 3; i < r.length; i++) expected.add(asWritten(r[i]));
            for (Bundle s : new Bundle[]{fm, dab, Saic.empty()}) {
                Recorder rec = new Recorder();
                Saic.writeRadioBean(rec, s);
                assertEquals(e.getKey(), expected, rec.types);
            }
        }
    }

    /** Les valeurs que l'accueil et la barre lisent sans vérifier : jamais de texte nul, ensemble DAB jamais vide. */
    @Test public void radioBeanValuesTheCallersNeed() {
        Bundle dab = new Bundle();
        dab.putInt(BridgeProtocol.TYPE, BridgeProtocol.TYPE_DAB);
        dab.putString(BridgeProtocol.NAME, "FIP");
        dab.putInt(BridgeProtocol.STATE_KEY, BridgeProtocol.STATE_PLAYING);
        Recorder rec = new Recorder();
        Saic.writeRadioBean(rec, dab);
        assertEquals((byte) 1, rec.values.get(0));                       // mRadioEnable
        assertEquals("FIP", rec.values.get(1));                          // mRadioName
        assertEquals(BridgeProtocol.TYPE_DAB, rec.values.get(5));        // mRadioType
        assertTrue("mFrequencyKhz non nul en DAB (combiné SWI68)", ((Integer) rec.values.get(4)) > 0);
        assertEquals(BridgeProtocol.STATE_PLAYING, rec.values.get(6));   // mRadioState
        assertEquals("FIP", new String((char[]) rec.values.get(15)));    // mServiceName
        assertTrue(((char[]) rec.values.get(16)).length > 0);            // mEnsembleName : la barre cache sinon
        for (Object v : rec.values.subList(15, 19)) assertNotNull(v);    // tableaux de caractères jamais nuls

        Recorder empty = new Recorder();
        Saic.writeRadioBean(empty, Saic.empty());
        assertEquals((byte) 0, empty.values.get(0));
        assertEquals("", empty.values.get(1));
        assertEquals(BridgeProtocol.STATE_STOPPED, empty.values.get(6));
    }

    /** Le contrôle d'usine accepte les quatre tables relevées et refuse une table décalée ou d'une autre taille. */
    @Test public void factoryCheckAcceptsKnownTablesOnly() {
        Map<String, List<String[]>> functions = rows("function");
        Map<String, List<String[]>> listeners = rows("listener");
        for (String fw : functions.keySet()) {
            Map<String, Integer> app = new HashMap<>();
            for (String[] r : functions.get(fw)) app.put(r[3].substring(0, r[3].indexOf('(')), Integer.parseInt(r[2]));
            Map<String, Integer> lis = new HashMap<>();
            for (String[] r : listeners.get(fw)) lis.put(r[3], Integer.parseInt(r[2]));
            assertNull(fw, Factory.compare(app, lis));

            Map<String, Integer> shifted = new HashMap<>(app);
            shifted.put("tune", app.get("tuneDab"));
            shifted.put("tuneDab", app.get("tune"));
            assertNotNull(fw, Factory.compare(shifted, lis));
            Map<String, Integer> moved = new HashMap<>(lis);
            moved.put("onCurrentProgramChanged", 5);
            assertNotNull(fw, Factory.compare(app, moved));
        }
        Map<String, Integer> small = new HashMap<>();
        for (int i = 0; i < 50; i++) small.put(Saic.FUNCTIONS[i], i + 1);
        assertNotNull(Factory.compare(small, new HashMap<String, Integer>()));
    }

    /**
     * AppService lit les arguments de chaque fonction qu'il tient dans l'ordre de l'origine (int et booléen par
     * readInt, long par readLong, écouteur ou rappel par readStrongBinder) ; une fonction qui ne lit pas tout répond
     * quand même juste, mais une lecture en trop ou dans le désordre donnerait de fausses valeurs.
     */
    @Test public void appServiceReadsArgumentsInOrder() {
        String src = read(APP_SERVICE);
        Map<String, List<String>> expected = new HashMap<>();
        for (String[] r : rows("function").get("SWI133_R42")) {
            String sig = r[3];
            String name = sig.substring(0, sig.indexOf('('));
            String args = sig.substring(sig.indexOf('(') + 1, sig.length() - 1);
            List<String> reads = new ArrayList<>();
            for (String a : args.isEmpty() ? new String[0] : args.split(",")) {
                reads.add(a.equals("long") ? "readLong" : a.equals("binder") ? "readStrongBinder"
                        : a.equals("int") || a.equals("bool") ? "readInt" : "parcelable " + a);
            }
            expected.put(name, reads);
        }
        Pattern label = Pattern.compile("case \"(\\w+)\":");
        Matcher m = label.matcher(src);
        int checked = 0;
        while (m.find()) {
            String name = m.group(1);
            int end = firstOf(src, m.end(), "return true;", "break;");
            List<String> reads = new ArrayList<>();
            Matcher r = Pattern.compile("data\\.(read\\w+)\\(").matcher(src.substring(m.end(), end));
            while (r.find()) reads.add(r.group(1));
            assertTrue(name, expected.containsKey(name));
            assertEquals(name, expected.get(name), reads);
            checked++;
        }
        assertTrue("fonctions vérifiées : " + checked, checked >= 25);
    }

    /** Les réponses neutres ont une forme connue pour chaque fonction. */
    /** Le pont répond avec la table que Radio Dash lit dans le service d'usine avant de l'installer. */
    @Test public void thePontAndRadioDashShareOneTable() {
        assertTrue(Saic.FUNCTIONS == app.mg4dash.radiodash.BridgeTable.FUNCTIONS);
        assertEquals(app.mg4dash.radiodash.BridgeTable.SWI68_FUNCTIONS, Saic.SWI68_FUNCTIONS);
    }

    @Test public void everyFunctionHasAKnownReply() {
        for (char c : Saic.RETURNS.toCharArray()) assertTrue(String.valueOf(c), "VZILBMP".indexOf(c) >= 0);
        assertEquals(Saic.FUNCTIONS.length, new java.util.HashSet<>(Arrays.asList(Saic.FUNCTIONS)).size());
        assertFalse(Saic.name(99).isEmpty());
    }

    // Lecture de bridge/iface/saic-radio.txt : lignes d'un type, rangées par firmware

    private static Map<String, List<String[]>> rows(String kind) {
        Map<String, List<String[]>> out = new LinkedHashMap<>();
        for (String line : read(IFACE).split("\n")) {
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] r = line.trim().split(" +");
            if (!r[0].equals(kind)) continue;
            List<String[]> l = out.get(r[1]);
            if (l == null) out.put(r[1], l = new ArrayList<>());
            l.add(r);
        }
        assertFalse(kind, out.isEmpty());
        return out;
    }

    /** Ce que le pont écrit pour un champ de l'origine : une liste vide est sa taille, un objet nul une chaîne nulle. */
    private static String asWritten(String field) {
        switch (field) {
            case "list": return "int";
            case "parcelable": return "string";
            default: return field;
        }
    }

    private static int firstOf(String s, int from, String... marks) {
        int best = s.length();
        for (String mark : marks) {
            int i = s.indexOf(mark, from);
            if (i >= 0 && i < best) best = i;
        }
        return best;
    }

    static String read(String path) {
        File d = new File("").getAbsoluteFile();
        while (d != null && !new File(d, "bridge").isDirectory()) d = d.getParentFile();
        if (d == null) throw new AssertionError("dossier bridge/ introuvable");
        try {
            return new String(Files.readAllBytes(new File(d, path).toPath()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new AssertionError(path, e);
        }
    }

    /** Saic.Out qui note le type et la valeur de chaque écriture. */
    static final class Recorder implements Saic.Out {
        final List<String> types = new ArrayList<>();
        final List<Object> values = new ArrayList<>();
        private void add(String t, Object v) { types.add(t); values.add(v); }
        @Override public void writeInt(int v) { add("int", v); }
        @Override public void writeLong(long v) { add("long", v); }
        @Override public void writeByte(byte v) { add("byte", v); }
        @Override public void writeString(String v) { add("string", v); }
        @Override public void writeCharArray(char[] v) { add("chars", v); }
    }
}
