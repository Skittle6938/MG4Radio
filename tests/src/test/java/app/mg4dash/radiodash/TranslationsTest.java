package app.mg4dash.radiodash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Traductions : alignées sur les 9 langues supportées par MG4Dash (en par défaut + fr, de, es, it, nl, tr, cs, el).
 * Tous les textes de Radio Dash et du dock y sont traduits, et aucune phrase de la radio d'origine n'est restée en anglais.
 */
public class TranslationsTest {
    /** Les 9 langues supportées par MG4Dash (alignées sur MG4Dash/i18n/strings.psv et app/src/main/res/values-*). */
    private static final Set<String> DASH_LANGUAGES = new HashSet<>(Arrays.asList("en", "fr", "de", "es", "it", "nl", "cs", "tr", "el"));
    private static final int TEXTS = 98, PHONE = 61;
    /** Mêmes mots qu'en anglais, voulus : marque, mot de la langue, ou nom du bouton de la radio. */
    private static final Set<String> SAME_AS_ENGLISH = new HashSet<>(Arrays.asList(
            "it:0", "fr:9", "nl:17", "cs:17",
            "fr:70", "fr:72", "de:70", "de:72", "de:73", "it:70", "nl:70", "cs:70", "cs:73",
            "fr:83", "fr:84", "fr:86", "de:81", "de:83", "es:83", "es:84", "it:83", "nl:83", "cs:83"));
    /** Phrases et titres de la radio d'origine qui ne peuvent pas rester en anglais dans une langue traduite. */
    private static final List<String> SENTENCES = Arrays.asList(
            "radio_dialog_searching", "radio_dialog_scanning", "radio_dialog_scan_hint", "radio_favorite_clear_dialog_title",
            "radio_favorite_empty_tips_text", "radio_program_appointment_reminder_content", "no_program", "radio_no_frequency",
            "radio_search_list_bar_title", "radio_favorite_list_bar_title", "radio_favorite_list_clear_title",
            "radio_favorite_list_complete_title", "radio_dab_switch_left_title", "radio_dab_switch_right_title",
            "fm_alternative_frequency", "fm_enhanced_other_networks", "fm_traffic_announcement", "fm_rds_regional",
            "dab_announcement", "dab_service_following", "dab_radio_info", "dab_traffic", "dab_weather", "dab_warning",
            "title_unknown", "radio_autostart_on", "radio_autostart_off");

    @Test public void everyLanguageHasEveryText() {
        Set<String> seen = new HashSet<>();
        for (String[] row : Texts.I18N) {
            String lang = row[0];
            assertTrue("deux lignes " + lang, seen.add(lang));
            assertEquals(lang, TEXTS + 1, row.length);
            for (int i = 0; i < TEXTS; i++) {
                String s = row[i + 1];
                assertNotNull(lang + " " + i, s);
                assertTrue(lang + " " + i + " vide", !s.trim().isEmpty());
                assertEquals(lang + " " + i + " : %d", count(Texts.I18N[0][i + 1], "%d"), count(s, "%d"));
                assertEquals(lang + " " + i + " : %", count(Texts.I18N[0][i + 1], "%"), count(s, "%"));
            }
        }
        assertEquals("exactement les 9 langues de MG4Dash", DASH_LANGUAGES, seen);
    }

    @Test public void nothingLeftInEnglish() {
        List<String> left = new ArrayList<>();
        for (String[] row : Texts.I18N) {
            if (row[0].equals("en")) continue;
            for (int i = 0; i < TEXTS; i++) {
                if (i == 4) continue;   // Android Auto
                if (row[i + 1] != null && row[i + 1].equals(Texts.I18N[0][i + 1]) && !SAME_AS_ENGLISH.contains(row[0] + ":" + i))
                    left.add(row[0] + " " + i + " = " + row[i + 1]);
            }
        }
        if (!left.isEmpty()) fail("encore en anglais : " + left);
    }

    @Test public void theWordsOfTheHintsAreTheWordsOfTheButtons() {
        // Les aides citent « Toutes » (59) et « Scan » (9) : mêmes mots que les boutons, dans chaque langue
        for (String[] row : Texts.I18N) {
            String all = row[59 + 1], scan = row[9 + 1];
            assertTrue(row[0] + " aide 6", row[6 + 1].contains(all));
            assertTrue(row[0] + " aide 14", row[14 + 1].contains(scan));
            assertTrue(row[0] + " aide 15", row[15 + 1].contains(all) && row[15 + 1].contains(scan));
        }
    }

    @Test public void theCarLanguagePicksTheRow() {
        assertEquals("es", Texts.language(Locale.forLanguageTag("es-MX")));
        assertEquals("fr", Texts.language(Locale.CANADA_FRENCH));
        assertEquals("en", Texts.language(null));
        // Langues supportées par MG4Dash : dock et textes Radio Dash traduits
        assertEquals("Domů", Texts.tr(new Locale("cs"), 0));
        assertEquals("Téléphone", Texts.tr(Locale.FRANCE, PHONE));
        assertEquals("Telefono", Texts.tr(Locale.ITALY, PHONE));
        assertEquals("Τηλέφωνο", Texts.tr(new Locale("el"), PHONE));
        assertEquals("Αρχική", Texts.tr(new Locale("el"), 0));
        assertEquals("Favoris", Texts.tr(Locale.FRANCE, 7));
        assertEquals("Favoriler", Texts.tr(new Locale("tr"), 7));
        // Langues non supportées par MG4Dash : repli complet en anglais
        assertEquals("Home", Texts.tr(new Locale("pl"), 0));
        assertEquals("Phone", Texts.tr(new Locale("pl"), PHONE));
        assertEquals("Favourites", Texts.tr(new Locale("pl"), 7));
        assertEquals("Favourites", Texts.tr(Locale.forLanguageTag("pt-BR"), 7));
        assertEquals("Favourites", Texts.tr(Locale.SIMPLIFIED_CHINESE, 7));
        assertEquals("Favourites", Texts.tr(Locale.JAPANESE, 7));
    }

    @Test public void everyLanguageOfTheRadioHasRadioDashTexts() {
        Set<String> rows = new HashSet<>();
        for (String[] row : Texts.I18N) rows.add(row[0]);
        Set<String> nonEnglishDash = new HashSet<>(DASH_LANGUAGES);
        nonEnglishDash.remove("en");
        assertEquals("dash/res doit couvrir exactement les 8 langues non anglaises de MG4Dash",
                nonEnglishDash, effectiveStrings().keySet());
        for (String locale : effectiveStrings().keySet()) {
            String lang = Texts.language(toLocale(locale));
            assertTrue("pas de textes Radio Dash pour " + locale + " (" + lang + ")", rows.contains(lang));
        }
        for (String dir : new String[] {"dash/res", "patches/radio/res", "bridge/shortcut/res"}) {
            for (File f : Repo.files(dir, "strings.xml")) {
                String parent = f.getParentFile().getName();
                if (!parent.startsWith("values-")) continue;
                String locale = parent.substring(7);
                assertTrue("langue non supportée dans " + dir + "/" + parent, nonEnglishDash.contains(locale));
            }
        }
    }

    @Test public void buildScriptsPruneUnsupportedLanguages() {
        String sh = Repo.read(Repo.file("scripts/build.sh"));
        String ps = Repo.read(Repo.file("build.ps1"));
        for (String lang : new String[] {"values-fr", "values-de", "values-es", "values-it", "values-nl", "values-tr", "values-cs", "values-el"}) {
            assertTrue("build.sh garde " + lang, sh.contains(lang));
            assertTrue("build.ps1 garde " + lang, ps.contains(lang));
        }
        assertTrue("build.sh retire les autres values-*", sh.contains("rm -rf \"$d\""));
        assertTrue("build.ps1 retire les autres values-*", ps.contains("Remove-Item -Recurse -Force"));
    }

    @Test public void noSentenceOfTheRadioLeftInEnglish() {
        Map<String, String> english = strings(Repo.file("patches/radio/res/values/strings.xml"));
        List<String> left = new ArrayList<>();
        for (Map.Entry<String, Map<String, String>> e : effectiveStrings().entrySet()) {
            for (String k : SENTENCES) {
                String v = e.getValue().get(k);
                if (v == null) left.add(e.getKey() + " " + k + " absent");
                else if (v.equals(english.get(k))) left.add(e.getKey() + " " + k + " = " + v);
            }
        }
        if (!left.isEmpty()) fail("radio d'origine encore en anglais : " + left);
    }

    @Test public void overridesAreWholeFiles() {
        // dash/res remplace le fichier entier de la radio : il doit garder tous ses textes
        Map<String, String> english = strings(Repo.file("patches/radio/res/values/strings.xml"));
        Map<String, Map<String, String>> effective = effectiveStrings();
        for (File f : Repo.files("dash/res", "strings.xml")) {
            String locale = f.getParentFile().getName().replace("values-", "");
            Map<String, String> s = effective.get(locale);   // es-rMX : avec ce qu'elle prend de es
            for (String k : english.keySet()) {
                if (k.startsWith("abc_") || k.startsWith("path_") || k.startsWith("mtrl_") || k.contains("behavior")
                        || k.startsWith("character_counter") || k.equals("app_name") || k.equals("password_toggle_content_description")
                        || k.equals("status_bar_notification_info_overflow") || k.equals("search_menu_title")
                        || k.equals("spinner")) continue;   // étiquettes techniques, sans texte à traduire
                assertTrue(locale + " : " + k + " manquant", s.containsKey(k));
            }
            File old = Repo.file("patches/radio/res/" + f.getParentFile().getName() + "/strings.xml");
            if (old.isFile()) assertTrue(locale + " perd des textes", strings(f).keySet().containsAll(strings(old).keySet()));
        }
    }

    /**
     * Textes de chaque langue dans l'APK : fichier de dash/res s'il existe, sinon celui de la radio (patches/radio/res).
     * Comme Android, une variante régionale (es-rMX) prend dans la langue (es) les textes qu'elle n'a pas.
     */
    private static Map<String, Map<String, String>> effectiveStrings() {
        Map<String, Map<String, String>> files = new TreeMap<>();
        for (File f : Repo.files("patches/radio/res", "strings.xml")) {
            String dir = f.getParentFile().getName();
            if (dir.startsWith("values-")) files.put(dir.substring(7), strings(f));
        }
        for (File f : Repo.files("dash/res", "strings.xml"))
            files.put(f.getParentFile().getName().substring(7), strings(f));
        Map<String, Map<String, String>> out = new TreeMap<>();
        for (Map.Entry<String, Map<String, String>> e : files.entrySet()) {
            Map<String, String> m = new LinkedHashMap<>();
            int r = e.getKey().indexOf("-r");
            if (r > 0 && files.containsKey(e.getKey().substring(0, r))) m.putAll(files.get(e.getKey().substring(0, r)));
            m.putAll(e.getValue());
            out.put(e.getKey(), m);
        }
        return out;
    }

    private static Locale toLocale(String folder) {
        String[] p = folder.split("-r");
        return p.length > 1 ? new Locale(p[0], p[1]) : new Locale(p[0]);
    }

    private static Map<String, String> strings(File f) {
        Map<String, String> m = new LinkedHashMap<>();
        Matcher x = Pattern.compile("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", Pattern.DOTALL).matcher(Repo.read(f));
        while (x.find()) m.put(x.group(1), x.group(2));
        return m;
    }

    private static int count(String s, String part) {
        int n = 0;
        for (int i = s.indexOf(part); i >= 0; i = s.indexOf(part, i + part.length())) n++;
        return n;
    }
}
