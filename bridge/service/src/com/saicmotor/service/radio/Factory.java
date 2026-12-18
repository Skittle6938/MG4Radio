package com.saicmotor.service.radio;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.Map;

import dalvik.system.PathClassLoader;

/**
 * Contrôle de la table du service radio d'usine (l'APK du système que le pont remplace) : ses numéros de fonctions et
 * de messages doivent être ceux du pont. Après une mise à jour SAIC, le pont reste en place (même numéro de version) ;
 * si la nouvelle table diffère, il passe en mode neutre. Les numéros se lisent dans les constantes TRANSACTION_ des
 * classes Stub du SDK radio de cet APK, chargées à part (jamais exécutées au-delà de leurs constantes).
 */
final class Factory {
    private Factory() {}

    static final String APP_STUB = "com.saicmotor.sdk.radio.IRadioAppService$Stub";
    static final String LISTENER_STUB = "com.saicmotor.sdk.radio.IRadioListener$Stub";
    /** Tailles de table connues : SWI68 (R46, R69, R73) et SWI133 (R36, R42). */
    static final int[] SIZES = {Saic.SWI68_FUNCTIONS, 58};
    /**
     * PackageManager.MATCH_FACTORY_ONLY (API système d'Android 9, sans permission) : l'APK du système sous une mise à
     * jour.
     */
    private static final int MATCH_FACTORY_ONLY = 0x00200000;

    /**
     * Nul si la table d'usine est celle du pont, ou s'il n'y a pas d'APK d'usine (banc d'essai : le pont y est une appli
     * à part) ; sinon, ce qui diffère.
     */
    static String check(Context app, Journal journal) {
        String apk = factoryApk(app);
        if (apk == null) {
            journal.line("pas de service radio d'usine sous le pont : contrôle de table sauté");
            return null;
        }
        try {
            ClassLoader loader = new PathClassLoader(apk, ClassLoader.getSystemClassLoader().getParent());
            String diff = compare(transactions(loader.loadClass(APP_STUB)), transactions(loader.loadClass(LISTENER_STUB)));
            journal.line(diff == null ? "table du service d'usine identique (" + apk + ")" : "table d'usine : " + diff);
            return diff;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return "illisible (" + e + ")";
        }
    }

    /** Écart entre les tables lues et celle du pont, ou nul. Séparé pour les tests. */
    static String compare(Map<String, Integer> app, Map<String, Integer> listener) {
        int n = app.size();
        boolean known = false;
        for (int s : SIZES) known |= s == n;
        if (!known) return n + " fonctions";
        for (int i = 0; i < n; i++) {
            Integer code = app.get(Saic.FUNCTIONS[i]);
            if (code == null || code != i + 1) return Saic.FUNCTIONS[i] + " = " + code + " au lieu de " + (i + 1);
        }
        String[] sent = {"onProgramListChanged", "onCurrentProgramChanged", "onDabServiceLogoChanged"};
        int[] codes = {Saic.ON_PROGRAM_LIST_CHANGED, Saic.ON_CURRENT_PROGRAM_CHANGED, Saic.ON_DAB_SERVICE_LOGO_CHANGED};
        for (int i = 0; i < sent.length; i++) {
            Integer code = listener.get(sent[i]);
            if (code == null || code != codes[i]) return "message " + sent[i] + " = " + code + " au lieu de " + codes[i];
        }
        return null;
    }

    private static Map<String, Integer> transactions(Class<?> stub) throws IllegalAccessException {
        Map<String, Integer> m = new HashMap<>();
        for (Field f : stub.getDeclaredFields()) {
            if (!f.getName().startsWith("TRANSACTION_") || f.getType() != int.class) continue;
            if (!Modifier.isStatic(f.getModifiers())) continue;
            f.setAccessible(true);
            m.put(f.getName().substring("TRANSACTION_".length()), f.getInt(null));
        }
        return m;
    }

    /** L'APK du système sous la mise à jour (le pont), ou nul s'il n'y en a pas. */
    private static String factoryApk(Context app) {
        try {
            PackageInfo p = app.getPackageManager().getPackageInfo(app.getPackageName(), MATCH_FACTORY_ONLY);
            if (p == null || p.applicationInfo == null) return null;
            String apk = p.applicationInfo.sourceDir;
            return apk == null || apk.equals(app.getApplicationInfo().sourceDir) ? null : apk;
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }
}
