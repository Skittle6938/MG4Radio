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
 * Traductions (demande du propriétaire, 15/12/2026 : « tout bien traduit partout »). Les textes ajoutés par Radio Dash
 * existent dans toutes les langues de la radio d'origine, le dock dans celles de MG4Dash, et aucune phrase de la radio
 * d'origine n'est restée en anglais dans une langue traduite.
 */
public class TranslationsTest {
    /** Langues de MG4Dash (res/values-*) : le dock y est traduit, ailleurs il reste en anglais comme celui de MG4Dash. */
    private static final Set<String> DASH_LANGUAGES = new HashSet<>(Arrays.asList("en", "fr", "de", "es", "it", "nl", "cs", "tr", "el"));
    private static final int TEXTS = 90, DOCK = 6, PHONE = 61;
    /** Mêmes mots qu'en anglais, voulus : marque, mot de la langue, ou nom du bouton de la radio. */
    private static final Set<String> SAME_AS_ENGLISH = new HashSet<>(Arrays.asList(
            "it:0", "fr:9", "da:10", "nl:17", "cs:17", "hr:17", "hu:17", "lt:17", "lv:17", "pl:17", "sk:17", "sr:17",
            "da:53", "et:53", "nb:53", "pl:53", "ro:53", "sv:53",
            "fr:70", "fr:72", "de:70", "de:72", "de:73", "it:70", "nl:70", "da:72", "hr:72", "nb:72", "ro:70", "sl:72", "sr:72", "sv:70", "sv:72", "vi:70", "pt:70", "pt-BR:70", "cs:70", "hu:70", "sk:70", "cs:73", "ro:73", "sk:73", "sv:73",
            "fr:83", "fr:84", "fr:86", "de:81", "de:83", "es:83", "es:84", "it:83", "nl:83", "cs:83", "da:81", "da:83", "fi:83", "hu:83", "lt:83", "lv:83", "nb:83", "nb:85", "pl:83", "pt:83", "pt-BR:81", "pt-BR:83", "ro:83", "sk:83", "sr:83", "sv:81", "sv:83", "sv:85"));
    /** Phrases et titres de la radio d'origine qui ne peuvent pas rester en anglais dans une langue traduite. */
    private static final List<String> SENTENCES = Arrays.asList(
            "radio_dialog_searching", "radio_dialog_scanning", "radio_dialog_scan_hint", "radio_favorite_clear_dialog_title",
            "radio_favorite_empty_tips_text", "radio_program_appointment_reminder_content", "no_program", "radio_no_frequency",
            "radio_search_list_bar_title", "radio_favorite_list_bar_title", "radio_favorite_list_clear_title",
            "radio_favorite_list_complete_title", "radio_dab_switch_left_title", "radio_dab_switch_right_title",
            "fm_alternative_frequency", "fm_enhanced_other_networks", "fm_traffic_announcement", "fm_rds_regional",
            "dab_announcement", "dab_service_following", "dab_radio_info", "dab_traffic", "dab_weather", "dab_warning",
            "title_unknown", "radio_autostart_on", "radio_autostart_off");
    /** Traductions partielles de la radio d'origine : japonais et coréen restent en anglais, chinois et portugais prennent values-zh et values-pt. */
    private static final Set<String> PARTIAL = new HashSet<>(Arrays.asList("ja", "ko", "zh-rCN", "pt-rPT"));

    @Test public void everyLanguageHasEveryText() {
        Set<String> seen = new HashSet<>();
        for (String[] row : Texts.I18N) {
            String lang = row[0];
            assertTrue("deux lignes " + lang, seen.add(lang));
            assertEquals(lang, TEXTS + 1, row.length);
            for (int i = 0; i < TEXTS; i++) {
                String s = row[i + 1];
                if ((i < DOCK || i == PHONE) && !DASH_LANGUAGES.contains(lang)) {
                    assertEquals("dock en anglais hors des langues de MG4Dash : " + lang + " " + i, null, s);
                    continue;
                }
                assertNotNull(lang + " " + i, s);
                assertTrue(lang + " " + i + " vide", !s.trim().isEmpty());
                assertEquals(lang + " " + i + " : %d", count(Texts.I18N[0][i + 1], "%d"), count(s, "%d"));
                assertEquals(lang + " " + i + " : %", count(Texts.I18N[0][i + 1], "%"), count(s, "%"));
            }
        }
        assertTrue(seen.containsAll(DASH_LANGUAGES));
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
        assertEquals("zh-Hant", Texts.language(Locale.forLanguageTag("zh-TW")));
        assertEquals("zh-Hant", Texts.language(Locale.forLanguageTag("zh-HK")));
        assertEquals("zh-Hant", Texts.language(Locale.forLanguageTag("zh-Hant")));
        assertEquals("zh-Hans", Texts.language(Locale.forLanguageTag("zh-CN")));
        assertEquals("zh-Hans", Texts.language(new Locale("zh")));
        assertEquals("pt-BR", Texts.language(Locale.forLanguageTag("pt-BR")));
        assertEquals("pt", Texts.language(Locale.forLanguageTag("pt-PT")));
        assertEquals("iw", Texts.language(new Locale("iw")));   // Android 9 : « iw » ; JVM récente : « he »
        assertEquals("iw", Texts.language(Locale.forLanguageTag("he")));
        assertEquals("nb", Texts.language(Locale.forLanguageTag("no")));
        assertEquals("es", Texts.language(Locale.forLanguageTag("es-MX")));
        // Dock : comme MG4Dash (traduit en tchèque, anglais en polonais) ; le reste dans la langue de la radio
        assertEquals("Domů", Texts.tr(new Locale("cs"), 0));
        assertEquals("Home", Texts.tr(new Locale("pl"), 0));
        // Bouton Téléphone de la barre du bas (#34) : comme le dock de MG4Dash
        assertEquals("Téléphone", Texts.tr(Locale.FRANCE, PHONE));
        assertEquals("Telefono", Texts.tr(Locale.ITALY, PHONE));
        assertEquals("Τηλέφωνο", Texts.tr(new Locale("el"), PHONE));
        assertEquals("Αρχική", Texts.tr(new Locale("el"), 0));
        assertEquals("Phone", Texts.tr(new Locale("pl"), PHONE));
        assertEquals("Ulubione", Texts.tr(new Locale("pl"), 7));
        assertEquals("Favoris", Texts.tr(Locale.FRANCE, 7));
        // Langue sans traduction de la radio : anglais
        assertEquals("Favourites", Texts.tr(Locale.JAPANESE, 7));
    }

    @Test public void everyLanguageOfTheRadioHasRadioDashTexts() {
        Set<String> rows = new HashSet<>();
        for (String[] row : Texts.I18N) rows.add(row[0]);
        for (String locale : effectiveStrings().keySet()) {
            if (PARTIAL.contains(locale)) continue;
            String lang = Texts.language(toLocale(locale));
            assertTrue("pas de textes Radio Dash pour " + locale + " (" + lang + ")", rows.contains(lang));
        }
    }

    @Test public void noSentenceOfTheRadioLeftInEnglish() {
        Map<String, String> english = strings(Repo.file("patches/radio/res/values/strings.xml"));
        List<String> left = new ArrayList<>();
        for (Map.Entry<String, Map<String, String>> e : effectiveStrings().entrySet()) {
            if (PARTIAL.contains(e.getKey())) continue;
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
