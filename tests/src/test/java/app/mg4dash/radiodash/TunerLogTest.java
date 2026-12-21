package app.mg4dash.radiodash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.util.Log;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Journal des tuners (TunerLog, MG4Radio #33) : une ligne courte de Radio Dash pour chaque événement du tuner, gardée
 * par l'export de MG4Dash ; les répétitions sans changement ne remplissent pas le journal ; les rappels de la radio
 * appellent TunerLog avant tout le reste (le paramètre n'est pas encore réutilisé).
 */
public class TunerLogTest {
    /** Comme RadioManager.BandConfig. */
    public static class Band {
        final int type, lower, upper, spacing;
        Band(int type, int lower, int upper, int spacing) { this.type = type; this.lower = lower; this.upper = upper; this.spacing = spacing; }
        public int getType() { return type; }
        public int getLowerLimit() { return lower; }
        public int getUpperLimit() { return upper; }
        public int getSpacing() { return spacing; }
    }

    /** Comme RadioDabInfo.MainInfo. */
    public static class Main {
        final long sid; final int eid, freq;
        Main(long sid, int eid, int freq) { this.sid = sid; this.eid = eid; this.freq = freq; }
        public long getServiceId() { return sid; }
        public int getEnsembleId() { return eid; }
        public int getFrequency() { return freq; }
    }

    @Before public void clear() {
        TunerLog.reset();
        Log.lines.clear();
    }

    private static List<String> lines() {
        List<String> out = new ArrayList<>();
        synchronized (Log.lines) { for (String l : Log.lines) if (l.contains("/RadioDash: ")) out.add(l.substring(l.indexOf(": ") + 2)); }
        return out;
    }

    @Test public void eachTunerEventGivesOneShortLine() {
        TunerLog.control(false);
        TunerLog.control(true);
        TunerLog.error(3);
        TunerLog.tuneFailed(-110, "ProgramSelector(AM 531)");
        TunerLog.antenna(false);
        TunerLog.dabError(2);
        List<String> l = lines();
        assertEquals(6, l.size());
        assertEquals("tuner : contrôle perdu, pris par une autre appli", l.get(0));
        assertEquals("tuner : contrôle repris", l.get(1));
        assertEquals("tuner : erreur 3 (recherche trop longue)", l.get(2));
        assertEquals("tuner : accord raté -110 (délai dépassé) (ProgramSelector(AM 531))", l.get(3));
        assertEquals("tuner : antenne absente", l.get(4));
        assertEquals("tuner DAB+ : erreur 2", l.get(5));
    }

    @Test public void repeatsDoNotFillTheLog() {
        TunerLog.config(new Band(0, 522, 1620, 9));
        TunerLog.config(new Band(0, 522, 1620, 9));
        TunerLog.config(new Band(1, 87500, 108000, 100));
        TunerLog.dabMain(new Main(0xf201, 0xf001, 225648));
        TunerLog.dabMain(new Main(0xf201, 0xf001, 225648));
        TunerLog.dabListAt(0, 1_000);
        TunerLog.dabListAt(0, 30_000);
        TunerLog.dabListAt(0, 1_000 + TunerLog.DAB_LIST_REPEAT_MS);
        TunerLog.dabListAt(12, 62_000);
        TunerLog.config(null);
        TunerLog.dabMain(null);
        List<String> l = lines();
        assertEquals("tuner : bande AM 522-1620 pas 9", l.get(0));
        assertEquals("tuner : bande FM 87500-108000 pas 100", l.get(1));
        assertEquals("tuner DAB+ : service 0xf201 multiplex 0xf001 fréquence 225648", l.get(2));
        assertEquals("tuner DAB+ : liste de 0 stations", l.get(3));
        assertEquals("même nombre redit après une minute", "tuner DAB+ : liste de 0 stations", l.get(4));
        assertEquals("tuner DAB+ : liste de 12 stations", l.get(5));
        assertEquals("tuner : bande inconnue", l.get(6));
        assertEquals("tuner DAB+ : service aucun", l.get(7));
        assertEquals(8, l.size());
    }

    /** Chaque rappel appelle TunerLog en premier : la radio réutilise ensuite le registre du paramètre (p1, p2). */
    @Test public void theRadioCallbacksCallTunerLogFirst() {
        String internal = "dash/smali/com/saicmotor/radio/service/RadioService$InternalRadioCallback.smali";
        String dab = "dash/smali/com/saicmotor/radio/service/RadioService$DabTunerCallback.smali";
        first(internal, "onAntennaState(Z)V", "invoke-static {p1}, Lapp/mg4dash/radiodash/TunerLog;->antenna(Z)V");
        first(internal, "onConfigurationChanged(Landroid/hardware/radio/RadioManager$BandConfig;)V",
                "invoke-static {p1}, Lapp/mg4dash/radiodash/TunerLog;->config(Ljava/lang/Object;)V");
        first(internal, "onControlChanged(Z)V", "invoke-static {p1}, Lapp/mg4dash/radiodash/TunerLog;->control(Z)V");
        first(internal, "onError(I)V", "invoke-static {p1}, Lapp/mg4dash/radiodash/TunerLog;->error(I)V");
        first(internal, "onTuneFailed(ILandroid/hardware/radio/ProgramSelector;)V",
                "invoke-static {p1, p2}, Lapp/mg4dash/radiodash/TunerLog;->tuneFailed(ILjava/lang/Object;)V");
        first(dab, "onError(I)V", "invoke-static {p1}, Lapp/mg4dash/radiodash/TunerLog;->dabError(I)V");
        first(dab, "onDabStationListInfoChanged(Landroid/hardware/radio/RadioDabInfo$StationListInfo;)V",
                "invoke-static {p1}, Lapp/mg4dash/radiodash/TunerLog;->dabList(Ljava/lang/Object;)V");
        first(dab, "onDabMainInfoChanged(Landroid/hardware/radio/RadioDabInfo$MainInfo;)V",
                "invoke-static {p1}, Lapp/mg4dash/radiodash/TunerLog;->dabMain(Ljava/lang/Object;)V");
    }

    private static void first(String path, String method, String call) {
        String s = Repo.read(Repo.file(path));
        int start = s.indexOf(".method public " + method + "\n");
        assertTrue(method + " introuvable dans " + path, start >= 0);
        String body = s.substring(start, s.indexOf(".end method", start));
        Matcher m = Pattern.compile("^\\s+([^.#\\s][^\\n]*)$", Pattern.MULTILINE).matcher(body);
        assertTrue(method + " : aucune instruction", m.find());
        assertEquals(method + " : TunerLog doit être la première instruction", call, m.group(1).trim());
    }
}
