package app.mg4dash.radiodash;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.telephony.TelephonyManager;

import java.io.File;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Contexte avec des préférences en mémoire. */
public class FakeContext extends ContextWrapper {
    private final Map<String, FakePrefs> prefs = new HashMap<>();

    public FakeContext() { super(null); }

    @Override public SharedPreferences getSharedPreferences(String name, int mode) {
        FakePrefs p = prefs.get(name);
        if (p == null) { p = new FakePrefs(); prefs.put(name, p); }
        return p;
    }

    @Override public Context getApplicationContext() { return this; }

    /** Dossier des fichiers de Radio Dash (codes des stations, noms, logos) ; null : aucun, ses lectures échouent. */
    public File files;

    /** Pays du réseau mobile (« fr ») : les codes RDS reçus sont alors gardés ; null : aucun service système. */
    public String country;

    @Override public File getFilesDir() { return files != null ? files : super.getFilesDir(); }

    @Override public Object getSystemService(String name) {
        if (country == null) return super.getSystemService(name);
        return TELEPHONY_SERVICE.equals(name) ? new TelephonyManager(country) : null;
    }

    /** Réglages de Radio Dash, pour compter les écritures. */
    public FakePrefs radioDash() { return (FakePrefs) getSharedPreferences(Stations.PREFS, MODE_PRIVATE); }

    /** SharedPreferences en mémoire, apply() immédiat. */
    public static class FakePrefs implements SharedPreferences {
        final Map<String, Object> values = new HashMap<>();
        /** Écritures demandées (commit ou apply), comme Android : chacune réécrit tout le fichier XML. */
        public int writes;

        /** Taille approchée du fichier XML des réglages, en octets. */
        public int bytes() {
            int n = 0;
            for (Map.Entry<String, Object> e : values.entrySet()) n += e.getKey().length() + String.valueOf(e.getValue()).length() + 32;
            return n;
        }

        @Override public Map<String, ?> getAll() { return new HashMap<>(values); }
        @Override public String getString(String k, String d) { Object v = values.get(k); return v == null ? d : (String) v; }
        @SuppressWarnings("unchecked")
        @Override public Set<String> getStringSet(String k, Set<String> d) { Object v = values.get(k); return v == null ? d : (Set<String>) v; }
        @Override public int getInt(String k, int d) { Object v = values.get(k); return v == null ? d : (Integer) v; }
        @Override public long getLong(String k, long d) { Object v = values.get(k); return v == null ? d : (Long) v; }
        @Override public float getFloat(String k, float d) { Object v = values.get(k); return v == null ? d : (Float) v; }
        @Override public boolean getBoolean(String k, boolean d) { Object v = values.get(k); return v == null ? d : (Boolean) v; }
        @Override public boolean contains(String k) { return values.containsKey(k); }
        @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}
        @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}

        @Override public Editor edit() {
            return new Editor() {
                final Map<String, Object> put = new HashMap<>();
                final Set<String> removed = new HashSet<>();
                boolean clear;
                @Override public Editor putString(String k, String v) { put.put(k, v); return this; }
                @Override public Editor putStringSet(String k, Set<String> v) { put.put(k, v); return this; }
                @Override public Editor putInt(String k, int v) { put.put(k, v); return this; }
                @Override public Editor putLong(String k, long v) { put.put(k, v); return this; }
                @Override public Editor putFloat(String k, float v) { put.put(k, v); return this; }
                @Override public Editor putBoolean(String k, boolean v) { put.put(k, v); return this; }
                @Override public Editor remove(String k) { removed.add(k); return this; }
                @Override public Editor clear() { clear = true; return this; }
                @Override public boolean commit() {
                    writes++;
                    if (clear) values.clear();
                    for (String k : removed) values.remove(k);
                    values.putAll(put);
                    return true;
                }
                @Override public void apply() { commit(); }
            };
        }
    }
}
