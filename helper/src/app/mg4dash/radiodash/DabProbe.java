package app.mg4dash.radiodash;

import android.content.Context;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;

/**
 * Test build only (not on main): the key radiodash_dab_probe sends the DAB tuner its switchSource command
 * while FM plays, to see whether the module then reports DAB status without cutting the FM sound.
 * "src:N" sends switchSource(N); "fm" tunes the stored FM frequency again; "probe:MS" sends src:4 then fm after MS ms.
 * Anything after "@" is ignored, so the same command can be written again.
 */
final class DabProbe {
    static final String KEY = "radiodash_dab_probe";
    private static final String TAG = "RadioDashProbe";
    private static boolean watching;

    private DabProbe() {}

    static synchronized void watch(Context service) {
        if (watching) return;
        watching = true;
        final Context app = service.getApplicationContext();
        final Handler main = new Handler(Looper.getMainLooper());
        app.getContentResolver().registerContentObserver(Settings.Global.getUriFor(KEY), false, new ContentObserver(main) {
            @Override public void onChange(boolean self) { run(app, main); }
        });
        Log.i(TAG, "ready");
    }

    static void run(final Context c, Handler main) {
        String v = Settings.Global.getString(c.getContentResolver(), KEY);
        if (v == null || v.isEmpty()) return;
        String cmd = v.split("@")[0].trim();
        Log.i(TAG, "command " + v);
        try {
            if (cmd.startsWith("src:")) {
                source(Integer.parseInt(cmd.substring(4)));
            } else if (cmd.equals("fm")) {
                fm(c);
            } else if (cmd.startsWith("probe:")) {
                long ms = Math.max(500L, Math.min(Long.parseLong(cmd.substring(6)), 20000L));
                source(4);
                main.postDelayed(new Runnable() {
                    @Override public void run() {
                        try { fm(c); } catch (Throwable t) { Log.w(TAG, "fm: " + t); }
                    }
                }, ms);
            } else {
                Log.w(TAG, "unknown command " + cmd);
            }
        } catch (Throwable t) {
            Log.w(TAG, "command " + cmd + ": " + t);
        }
    }

    private static void source(int n) throws Exception {
        Object dab = Class.forName("com.saicmotor.radio.manager.DabRadioStationManager").getMethod("getInstance").invoke(null);
        Object tuner = dab.getClass().getMethod("getDabTuner").invoke(dab);
        dab.getClass().getMethod("dabSwitchSource", int.class).invoke(dab, n);
        Log.i(TAG, "switchSource(" + n + ") sent, dab tuner " + (tuner != null ? "open" : "null"));
    }

    private static void fm(Context c) throws Exception {
        Object storage = Class.forName("com.saicmotor.radio.model.RadioStorage")
                .getMethod("getInstance", Context.class).invoke(null, c);
        int ch = ((Number) storage.getClass().getMethod("getStoredRadioChannel", int.class).invoke(storage, 1)).intValue();
        Object rsm = Class.forName("com.saicmotor.radio.manager.RadioStationManager").getMethod("getInstance").invoke(null);
        Object r = rsm.getClass().getMethod("tune", int.class, int.class, int.class).invoke(rsm, ch, 0, 1);
        Log.i(TAG, "fm tune " + ch + " -> " + r);
    }
}
