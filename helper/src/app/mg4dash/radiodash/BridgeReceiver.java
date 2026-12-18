package app.mg4dash.radiodash;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Allumage de l'écran et mise à jour de Radio Dash : vérifie le pont radio (BridgeInstall). Android ne prévient pas une
 * appli jamais ouverte depuis son installation : la session média et l'écran de Radio Dash vérifient aussi. La
 * diffusion reste ouverte jusqu'à la fin de la vérification, pour que le processus ne soit pas arrêté en route.
 */
public final class BridgeReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)) BridgeInstall.booted(c);
        final PendingResult pending = goAsync();
        BridgeInstall.check(c, Intent.ACTION_BOOT_COMPLETED.equals(action) ? "allumage" : "mise à jour de Radio Dash", new Runnable() {
            @Override public void run() {
                try { pending.finish(); } catch (Throwable ignored) { }
            }
        });
    }
}
