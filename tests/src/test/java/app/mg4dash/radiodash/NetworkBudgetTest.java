package app.mg4dash.radiodash;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Données 4G : seule FmLogo (logos des stations FM, MG4Dash #210) va sur le réseau, avec ses plafonds testés dans
 * FmLogoTest. Le reste du code (module d'aide et smali ajouté à la radio) ne doit utiliser aucune API réseau. L'APK
 * construit est vérifié de même par scripts/check_network.sh dans la CI.
 */
public class NetworkBudgetTest {
    static final Pattern NETWORK = Pattern.compile(
            "java[./]net[./]|javax[./]net[./]|okhttp|android[./]net[./]http|DownloadManager|WebView|Glide|glide[./]"
                    + "|android\\.permission\\.INTERNET");

    @Test public void onlyFmLogoUsesTheNetwork() { assertClean(Repo.files("helper/src", ".java")); }

    @Test public void radioSmaliUsesNoNetwork() { assertClean(Repo.files("dash/smali", ".smali")); }

    private static void assertClean(List<File> files) {
        List<String> hits = new ArrayList<>();
        for (File f : files) {
            if (f.getName().equals("FmLogo.java")) continue;
            String[] lines = Repo.read(f).split("\n");
            for (int i = 0; i < lines.length; i++)
                if (NETWORK.matcher(lines[i]).find()) hits.add(Repo.relative(f) + ":" + (i + 1) + " " + lines[i].trim());
        }
        assertTrue("API réseau dans le code de Radio Dash :\n" + String.join("\n", hits), hits.isEmpty());
    }
}
