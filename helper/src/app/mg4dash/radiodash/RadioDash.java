package app.mg4dash.radiodash;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadata;
import android.media.browse.MediaBrowser;
import android.media.session.MediaController;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Habillage MG4Dash de l'appli radio SAIC (fork MG4-Radio-Dash).
 *
 * Appelé depuis RadioMainActivity (onCreate / onResume / onPause) par trois lignes smali.
 * - plein écran (barres SAIC masquées, glisser depuis le bord pour les revoir), fenêtres de la radio comprises ;
 * - dock MG4Dash en bas (heure + Accueil, Véhicule, Énergie, Clim, Téléphone, Android Auto / CarPlay, Paramètres : l'ordre de la barre verticale) ;
 * - deux volets et une rangée en bas, dans le style de l'accueil Épuré de MG4Dash (22/12/2026) : le lecteur (Player), les
 *   stations (Tile, dans le conteneur android:tag="rd_favs_grid"), et en bas les bandes, l'heure, la molette de fréquence
 *   ou le scan, puis Favoris, Toutes et Réglages (BottomRow). Places : Panes ; couleurs : Skin.
 *
 * Le code de la radio d'origine garde toutes ses vues (mêmes identifiants) : celles qui ne servent plus sont cachées, il
 * continue d'y écrire, et ce qu'il y écrit est recopié à l'écran avant chaque image (show).
 */
public final class RadioDash {
    private static final String TAG = "RadioDash";

    /** Texte i de Radio Dash dans la langue de la voiture (table dans Texts). */
    private static String tr(int i) {
        return Texts.tr(Locale.getDefault(), i);
    }

    private static final String DASH = "app.mg4dash";

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static volatile Activity current;
    /** Entre onResume et onPause (fil principal) : le rafraîchissement ne tourne qu'avec la radio devant. */
    private static boolean resumed;
    private static MediaBrowser browser;
    private static MediaController controller;
    private static Object radioManager;
    private static TextView clock, date;

    private RadioDash() {}

    // ── Cycle de vie ─────────────────────────────────────────────────────────

    private static final java.util.concurrent.atomic.AtomicBoolean bgPrewarmed = new java.util.concurrent.atomic.AtomicBoolean();
    private static volatile Runnable prewarmTask;

    /**
     * Préchargement silencieux quand la radio tourne déjà en arrière-plan (RadioMBService.onCreate / BridgeService).
     * Les métadonnées légères (index/logos/diaporamas) partent tout de suite hors fil principal ; le préchargement
     * de l'UI autonome est différé davantage au démarrage à froid de l'autoradio (< 90 s) et ignoré si MG4Dash
     * affiche sa propre page radio intégrée (#37).
     */
    static void prewarmInBackground(Context ctx) {
        if (ctx == null || current != null || !bgPrewarmed.compareAndSet(false, true)) return;
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        try { FmLogo.prewarm(app); } catch (Throwable ignored) {}
        try { Art.prewarmSlides(app); } catch (Throwable ignored) {}
        long delayMs = android.os.SystemClock.elapsedRealtime() < 90_000L ? 8_000L : 1_500L;
        Runnable task = new Runnable() {
            @Override public void run() {
                prewarmTask = null;
                if (current != null) return;
                try {
                    if (android.provider.Settings.Global.getInt(app.getContentResolver(), "mg4dash_radio_integrated", 0) == 1) return;
                } catch (Throwable ignored) {}
                try {
                    if (!Palette.isLoaded()) Palette.load(app);
                } catch (Throwable ignored) {}
                if (current != null) return;
                Art.IO.execute(new Runnable() {
                    @Override public void run() {
                        if (current != null) return;
                        try {
                            Stations.prefs(app);
                            if (current != null) return;
                            FmLogo.prewarmSync(app);
                            if (current != null) return;
                        } catch (Throwable ignored) {
                            return;
                        }
                        int prevPrio = android.os.Process.THREAD_PRIORITY_DEFAULT;
                        boolean changedPrio = false;
                        try {
                            prevPrio = android.os.Process.getThreadPriority(android.os.Process.myTid());
                            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                            changedPrio = true;
                        } catch (Throwable ignored) {}
                        try {
                            if (current != null) return;
                            // Pré-résout les classes/IDs les plus utilisés à l'ouverture
                            Reflect.cls("com.saicmotor.radio.model.RadioStorage");
                            Reflect.cls("com.android.car.radio.service.RadioStation");
                            Reflect.cls("com.android.car.radio.service.RadioRds");
                            Reflect.cls("com.android.car.radio.service.RadioDabStation");
                            for (String id : new String[]{"fragment_container", "fragment_container_card",
                                    "ll_dab_base_function", "layout_tab_dab", "layout_tab_fm", "layout_tab_am",
                                    "btn_dab_rds_setting", "tv_dab_program_name", "tv_dab_frequency_name",
                                    "tv_dab_radio_ensemble_name", "tx_radio_hz_number", "tv_radio_channel_name"}) {
                                if (current != null) return;
                                Reflect.id(app, id, "id");
                            }
                            for (String ic : new String[]{"rd_ic_home", "rd_ic_car", "rd_ic_bolt", "rd_ic_fan",
                                    "rd_ic_phone", "rd_ic_projection", "rd_ic_settings", "rd_ic_all",
                                    "rd_ic_search", "rd_ic_minus", "rd_ic_plus", "radio_btn_collection"}) {
                                if (current != null) return;
                                Reflect.id(app, ic, "drawable");
                            }
                            if (current != null) return;
                            // Pré-décode en RAM les logos déjà présents sur disque pour les favoris de la bande active (0 réseau)
                            Object st = storage(app);
                            if (st == null || current != null) return;
                            Object bObj = callQuiet(st, "getStoredRadioBand");
                            int band = bObj instanceof Number ? ((Number) bObj).intValue() : 1;
                            if (band == 4) {
                                List<?> favs = Stations.favorites(app, st, 4);
                                if (favs != null) {
                                    int limit = Math.min(favs.size(), 12);
                                    for (int i = 0; i < limit; i++) {
                                        if (current != null) return;
                                        Object f = favs.get(i);
                                        Stations.label(f);
                                        Object sidObj = callQuiet(f, "getServiceId");
                                        if (sidObj instanceof Number) {
                                            long sid = ((Number) sidObj).longValue();
                                            if (FmLogo.hasSid(app, sid)) {
                                                Bitmap bmp = FmLogo.forSid(app, sid);
                                                if (bmp != null) { Pixels.shapeOf(bmp); Pixels.shades(bmp); }
                                            }
                                        }
                                    }
                                }
                            } else if (band == 1) {
                                List<Follow.Fm> fm = Stations.fmFavorites(app, st);
                                if (fm != null) {
                                    int limit = Math.min(fm.size(), 12);
                                    for (int i = 0; i < limit; i++) {
                                        if (current != null) return;
                                        Follow.Fm f = fm.get(i);
                                        Bitmap bmp = f.other ? null : FmLogo.forChannel(app, f.khz);
                                        if (bmp == null && f.pi > 0) bmp = FmLogo.forCode(app, f.pi);
                                        if (bmp != null) { Pixels.shapeOf(bmp); Pixels.shades(bmp); }
                                    }
                                }
                            }
                        } catch (Throwable ignored) {
                        } finally {
                            if (changedPrio) {
                                try { android.os.Process.setThreadPriority(prevPrio); } catch (Throwable ignored) {}
                            }
                        }
                    }
                });
            }
        };
        prewarmTask = task;
        main.postDelayed(task, delayMs);
    }

    /**
     * Si MG4Dash héberge la page Radio intégrée (Settings.Global « mg4dash_radio_integrated » = 1) et que l'écran
     * n'a pas été demandé en mode autonome (« rd_standalone »), redirige immédiatement vers MG4Dash et ferme l'activité.
     */
    public static boolean redirectToDashIfIntegrated(Activity a) {
        if (a == null) return false;
        try {
            Intent src = a.getIntent();
            if (src != null && src.getBooleanExtra("rd_standalone", false)) return false;
            if (android.provider.Settings.Global.getInt(a.getContentResolver(), "mg4dash_radio_integrated", 0) != 1) return false;
            Intent i = new Intent("app.mg4dash.ACTION_OPEN_RADIO");
            i.setPackage(DASH);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            if (i.resolveActivity(a.getPackageManager()) == null) return false;
            a.startActivity(i);
            a.overridePendingTransition(0, 0);
            a.finish();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void onCreate(Activity a) {
        try {
            current = a;
            Runnable pt = prewarmTask;
            if (pt != null) {
                main.removeCallbacks(pt);
                prewarmTask = null;
            }
            createdAt = android.os.SystemClock.uptimeMillis();
            drawnBand = -2;
            drawnStationBand = -2;
            drawnStationId = -1;
            lastClockText = "";
            lastDateText = "";
            // Précharge SharedPreferences hors fil principal dès le début d'onCreate
            Stations.prefs(a);
            Palette.load(a);
            themePending = false;
            watchTheme(a);
            fullscreen(a);
            watchDialogs(a);
            installDock(a);
            watchSquare(a);
            watchSwipe(a);
            bindRadioService(a);
            deferStartupWork(a);
        } catch (Throwable t) {
            Log.w(TAG, "onCreate : " + t);
        }
    }

    /** Diffère les tâches hors première image (session média, préchargement logos, pont) après le premier rendu. */
    private static void deferStartupWork(final Activity a) {
        final boolean[] fastRan = {false};
        final Runnable fast = new Runnable() {
            @Override public void run() {
                if (fastRan[0]) return;
                fastRan[0] = true;
                try {
                    if (!a.isFinishing() && !a.isDestroyed()) {
                        connectSession(a);
                        FmLogo.prewarm(a);
                    }
                } catch (Throwable t) { Log.w(TAG, "démarrage différé : " + t); }
            }
        };
        final boolean[] bridgeRan = {false};
        final Runnable bridge = new Runnable() {
            @Override public void run() {
                if (bridgeRan[0]) return;
                bridgeRan[0] = true;
                try {
                    if (!a.isFinishing() && !a.isDestroyed()) BridgeInstall.check(a, "écran", null);
                } catch (Throwable t) { Log.w(TAG, "BridgeInstall : " + t); }
            }
        };
        try {
            Looper.myQueue().addIdleHandler(new android.os.MessageQueue.IdleHandler() {
                @Override public boolean queueIdle() {
                    main.post(fast);
                    main.postDelayed(bridge, 400);
                    return false;
                }
            });
        } catch (Throwable ignored) {}
        main.postDelayed(fast, 500);
        main.postDelayed(bridge, 2500);
    }

    /**
     * Thème publié par MG4Dash (Settings.Global « mg4dash_theme ») : l'écran est recréé dès le changement, et non au
     * rafraîchissement suivant (jusqu'à 2 s plus tard, pendant lesquelles le fond avait déjà changé).
     * Radio en arrière-plan : jamais recréée tout de suite. La recréation rejoue onStart de la radio d'origine, qui
     * relance la station et prend le focus audio : Android Auto perdait le son quand les phares changeaient le thème
     * (19/12, vu deux fois sur la voiture du propriétaire). Le thème est appliqué au retour à l'écran (onResume).
     */
    private static void watchTheme(Context c) {
        if (themeWatched) return;
        themeWatched = true;
        try {
            c.getApplicationContext().getContentResolver().registerContentObserver(
                    android.provider.Settings.Global.getUriFor("mg4dash_theme"), false, new android.database.ContentObserver(main) {
                        @Override public void onChange(boolean selfChange) {
                            Activity a = current;
                            Palette.invalidateCache();
                            if (a == null || a.isFinishing() || !Palette.load(a)) return;
                            if (resumed) a.recreate(); else themePending = true;
                        }
                    });
        } catch (Throwable t) {
            Log.w(TAG, "suivi du thème : " + t);
        }
    }
    private static final Runnable pendingRecreate = new Runnable() {
        @Override public void run() {
            Activity a = current;
            if (!resumed || !themePending || a == null || a.isFinishing() || a.isDestroyed()) return;
            themePending = false;
            a.recreate();
        }
    };

    /** Recrée l'écran si la radio reste visible (délai court pour laisser passer un appui sur le dock), sinon diffère à onResume. */
    static void requestRecreate(Activity a) {
        if (a == null || a != current || a.isFinishing() || a.isDestroyed() || a.isChangingConfigurations()) return;
        themePending = true;
        main.removeCallbacks(pendingRecreate);
        if (resumed) main.postDelayed(pendingRecreate, 250);
    }
    private static boolean themeWatched;
    /** Thème changé pendant que la radio était en arrière-plan : à appliquer au retour à l'écran. */
    private static boolean themePending;
    private static Locale formatLocale;
    private static SimpleDateFormat hourFormat, dayFormat;
    /** Heure affichée, mise à jour par le rafraîchissement (toutes les 2 s). */
    private static String hour = "";

    private static String lastClockText = "", lastDateText = "";

    private static void updateClock() {
        Date now = new Date();
        Locale l = Locale.getDefault();
        if (!l.equals(formatLocale)) {
            formatLocale = l;
            hourFormat = new SimpleDateFormat("HH:mm", l);
            dayFormat = new SimpleDateFormat("EEE d MMM", l);
        }
        hour = hourFormat.format(now);
        if (clock != null) {
            if (!hour.equals(lastClockText)) { lastClockText = hour; clock.setText(hour); }
            String d = dayFormat.format(now).replace(".", "");
            if (!d.equals(lastDateText)) { lastDateText = d; date.setText(d); }
        }
    }

    private static final Runnable resumeSync = new Runnable() {
        @Override public void run() {
            Activity a = current;
            if (a == null || !resumed || a.isFinishing() || a.isDestroyed()) return;
            try {
                int band = shownBand(a);
                scanUi(a);
                show(a, band);
                if (favsDirty && !draggingFav) {
                    favsDirty = false;
                    try { renderFavorites(a); } catch (Throwable ignored) {}
                }
                Reception.viewing(band == 4 && resumed);
            } catch (Throwable t) {
                Log.w(TAG, "reprise : " + t);
            }
        }
    };

    public static void onResume(Activity a) {
        if (a == null || a.isFinishing()) return;
        current = a;
        resumed = true;
        try {
            // Thème changé dans MG4Dash : on reconstruit l'écran avec les nouvelles couleurs
            boolean changed = Palette.load(a) | themePending;
            themePending = false;
            if (changed) { a.recreate(); return; }
            fullscreen(a);
            boolean cold = drawnBand < 0;
            if (cold) scrolledContext = "";
            updateClock();
            main.removeCallbacks(resumeSync);
            main.post(resumeSync);
            main.removeCallbacks(tick);
            main.postDelayed(tick, cold ? 400 : 2000);
            BridgeInstall.offerReboot(a);
        } catch (Throwable t) {
            Log.w(TAG, "onResume : " + t);
        }
    }

    public static void onPause(Activity a) {
        resumed = false;
        main.removeCallbacks(tick);
        main.removeCallbacks(resumeSync);
        main.removeCallbacks(pendingRecreate);
        draggingFav = false;
        BottomRow.cancelTuner(a);
        if (scan != null) scan.stop(true, "radio en arrière-plan");
        dabScanGen++;
        dabRefreshUntil = 0;
        Reception.viewing(false);   // plus de lecteur DAB+ à l'écran : son indicateur ne lit plus le tuner
    }

    /** Rafraîchissement : horloge, pochettes, barre de favoris (toutes les 2 s). */
    private static final Runnable tick = new Runnable() {
        @Override public void run() {
            Activity a = current;
            // Radio en arrière-plan : un rafraîchissement posté après onPause (tune, mise en page, attente de la grille)
            // ne relance pas la boucle ; onResume la relance
            if (a == null || !resumed) return;
            try {
                // Thème auto : MG4Dash republie le thème quand les feux s'allument ou s'éteignent,
                // même si la radio reste affichée ; on le relit ici et on redessine l'écran.
                if (Palette.load(a)) { a.recreate(); return; }
                updateClock();
                int band = shownBand(a);
                fixLayout(a);
                if (band == 1) rdsFavoriteName(a); else rdsChannel = -1;
                renderFavorites(a);
                scanUi(a);
                if (band == 4) dabInfo(a);
                // #1 : mémorise le texte DLS seulement quand la radio est réellement en DAB+ (hors pendingBand)
                Object realBand = callQuiet(storage(a), "getStoredRadioBand");
                if (realBand instanceof Number && ((Number) realBand).intValue() == 4) {
                    View dls = byName(a, "tv_dab_frequency_name");
                    if (dls instanceof TextView && dls.getVisibility() == View.VISIBLE && ((TextView) dls).getText() != null)
                        rememberDabDls(((TextView) dls).getText().toString());
                }
                // Lecteur DAB+ à l'écran et radio devant : le journal du tuner est lu pour l'indicateur de réception
                // (MG4Radio #22) ; sinon la lecture s'arrête, sauf relevé ou bascule allumés
                Reception.viewing(shownBand(a) == 4 && resumed);
                if (band != 4 && Stations.favOnly(a)) dialFavorites(a);
                View decor = a.getWindow().getDecorView();
                Palette.recolor(decor);
                Palette.tintStars(decor);
                artOf = null;   // image du lecteur relue (toutes les 2 s, hits cache mémoire)
                show(a, shownBand(a));
            } catch (Throwable t) {
                Log.w(TAG, "rafraîchissement : " + t);
            }
            main.removeCallbacks(this);   // une seule boucle, même si tune() ou la mise en page l'a relancée
            main.postDelayed(this, 2000);
        }
    };

    // ── Plein écran ──────────────────────────────────────────────────────────

    /**
     * Plein écran : barre latérale et bandeau SAIC cachés (glisser depuis le bord pour les revoir), et la mise en page
     * dans le repère de tout l'écran, que les barres soient là ou non. Comme Fullscreen.HIDDEN de MG4Dash.
     */
    static final int BARS_HIDDEN = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN;

    /** Étiquette posée sur une fenêtre de la radio une fois ses écouteurs des barres en place (id propre à Radio Dash). */
    private static final int BARS_KEY = 0x7f7a0030;

    @SuppressWarnings("deprecation")
    private static void fullscreen(final Activity a) {
        final View decor = a.getWindow().getDecorView();
        final int flags = BARS_HIDDEN;
        decor.setSystemUiVisibility(flags);
        if (decor.getTag(BARS_KEY) != null) return;
        decor.setTag(BARS_KEY, Boolean.TRUE);
        decor.setOnSystemUiVisibilityChangeListener(new View.OnSystemUiVisibilityChangeListener() {
            @Override public void onSystemUiVisibilityChange(int visibility) {
                if ((visibility & View.SYSTEM_UI_FLAG_FULLSCREEN) == 0) {
                    main.postDelayed(new Runnable() {
                        @Override public void run() { decor.setSystemUiVisibility(flags); }
                    }, 4000);
                }
            }
        });
    }

    /**
     * Fenêtres que la radio ouvre par-dessus son écran (réglages, liste des programmes DAB+, effacement des favoris) :
     * les drapeaux du plein écran, posés avant qu'elles s'affichent (MG4Radio #29, SWI68 R67). Sans eux, la fenêtre
     * qui prenait le focus ramenait la barre latérale et le bandeau SAIC, et la page de réglages, placée par rapport
     * à l'écran moins la barre latérale, partait à droite hors de l'écran et sous le bandeau, bouton Fermer compris :
     * on n'en sortait que par la touche Accueil. Les rappels arrivent après onActivityCreated (contenu posé) et avant
     * onStart, où DialogFragment affiche la fenêtre ; ils suivent aussi les fragments imbriqués.
     */
    @SuppressWarnings("deprecation")
    private static void watchDialogs(Activity a) {
        a.getFragmentManager().registerFragmentLifecycleCallbacks(new android.app.FragmentManager.FragmentLifecycleCallbacks() {
            @Override public void onFragmentActivityCreated(android.app.FragmentManager fm, android.app.Fragment f,
                    android.os.Bundle saved) {
                if (f instanceof android.app.DialogFragment) beforeShow(((android.app.DialogFragment) f).getDialog());
            }

            @Override public void onFragmentResumed(android.app.FragmentManager fm, android.app.Fragment f) {
                if (f instanceof android.app.DialogFragment) afterShow(((android.app.DialogFragment) f).getDialog());
            }
        }, true);
    }

    /**
     * Avant l'affichage d'une fenêtre de la radio : elle ne prend pas le focus et porte déjà les drapeaux du plein
     * écran. Une fenêtre qui prend le focus sans eux faisait apparaître la barre SAIC une fraction de seconde
     * (MG4Radio #30, beta 17). {@link #afterShow} lui rend le focus une fois affichée.
     */
    static void beforeShow(android.app.Dialog d) {
        try {
            android.view.Window w = d == null ? null : d.getWindow();
            if (w != null) w.addFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        } catch (Throwable t) {
            Log.w(TAG, "fenêtre de la radio sans focus : " + t);
        }
        hideBars(d);
    }

    /** Fenêtre affichée : drapeaux du plein écran remis, puis le focus rendu (clavier, touche retour). */
    static void afterShow(android.app.Dialog d) {
        hideBars(d);
        try {
            android.view.Window w = d == null ? null : d.getWindow();
            if (w != null && (w.getAttributes().flags & android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) != 0) {
                w.clearFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
            }
        } catch (Throwable t) {
            Log.w(TAG, "focus d'une fenêtre de la radio : " + t);
        }
    }

    /**
     * Les drapeaux du plein écran sur la fenêtre d'un dialogue de la radio, remis quand elle reprend le focus et 4 s
     * après un retour des barres (comme l'écran de la radio). Sans effet si rien n'a changé.
     */
    @SuppressWarnings("deprecation")
    static void hideBars(android.app.Dialog d) {
        try {
            android.view.Window w = d == null ? null : d.getWindow();
            if (w == null) return;
            final View decor = w.getDecorView();
            decor.setSystemUiVisibility(BARS_HIDDEN);
            if (decor.getTag(BARS_KEY) != null) return;
            decor.setTag(BARS_KEY, Boolean.TRUE);
            decor.setOnSystemUiVisibilityChangeListener(new View.OnSystemUiVisibilityChangeListener() {
                @Override public void onSystemUiVisibilityChange(int visibility) {
                    if ((visibility & View.SYSTEM_UI_FLAG_FULLSCREEN) != 0) return;
                    main.postDelayed(new Runnable() {
                        @Override public void run() { decor.setSystemUiVisibility(BARS_HIDDEN); }
                    }, 4000);
                }
            });
            decor.getViewTreeObserver().addOnWindowFocusChangeListener(new android.view.ViewTreeObserver.OnWindowFocusChangeListener() {
                @Override public void onWindowFocusChanged(boolean hasFocus) {
                    if (hasFocus) decor.setSystemUiVisibility(BARS_HIDDEN);
                }
            });
        } catch (Throwable t) {
            Log.w(TAG, "barres SAIC d'une fenêtre de la radio : " + t);
        }
    }

    // ── Dock ─────────────────────────────────────────────────────────────────

    private static void installDock(final Activity a) {
        ViewGroup content = a.findViewById(android.R.id.content);
        if (content == null || content.findViewWithTag("rd_dock") != null) return;
        View app = content.getChildAt(0);
        boolean vertical = Palette.verticalDock;
        // Le contenu d'origine laisse la place au dock : 84 dp en bas, ou la barre verticale à gauche (à droite
        // en conduite à droite), large ou non comme dans MG4Dash.
        if (app != null) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) app.getLayoutParams();
            if (vertical && Palette.rightBar) lp.rightMargin = dp(a, 12 + barDp() + 4);
            else if (vertical) lp.leftMargin = dp(a, 12 + barDp() + 4);
            else lp.bottomMargin = dp(a, 108);
            app.setLayoutParams(lp);
            app.setBackgroundColor(Color.TRANSPARENT);
        }
        // Fond uni dans le style doux de MG4Dash, le dégradé du thème sinon (coloré par Palette.recolor)
        if (Skin.flat) content.setBackgroundColor(Skin.page);
        else content.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF141B29, 0xFF0B0F17, 0xFF0E1420}));
        if (vertical) { installVerticalDock(a, content); return; }

        LinearLayout dock = new LinearLayout(a);
        dock.setTag("rd_dock");
        dock.setOrientation(LinearLayout.HORIZONTAL);
        dock.setTag(Palette.SKIP_RECOLOR_TAG, Boolean.TRUE);
        // Même fond, mêmes coins et même bordure que la barre verticale (style doux ou classique, clair ou sombre)
        dock.setBackground(panel(a, Palette.dockPanelColor(), Palette.dockBarRadiusDp(), Palette.dockBorderColor()));
        dock.setPadding(dp(a, 8), dp(a, 6), dp(a, 8), dp(a, 6));
        dock.setElevation(dp(a, 6));

        LinearLayout clockCell = new LinearLayout(a);
        clockCell.setOrientation(LinearLayout.VERTICAL);
        clockCell.setGravity(Gravity.CENTER);
        clockCell.setPadding(dp(a, 12), 0, dp(a, 20), 0);
        clock = text(a, "", 28, Palette.dockTextColor());
        clock.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        clock.setIncludeFontPadding(false);
        date = text(a, "", 16, Palette.dockSubColor());
        clockCell.addView(clock);
        clockCell.addView(date);
        dock.addView(clockCell, new LinearLayout.LayoutParams(-2, -1));

        // Les mêmes boutons que la barre verticale, dans le même ordre (de bas en haut là-bas, de gauche à droite ici), #34
        String[][] items = {
                {"rd_ic_home", tr(0), "home"},
                {"rd_ic_car", tr(1), DASH + "/.pages.VehicleActivity"},
                {"rd_ic_bolt", tr(3), DASH + "/.pages.EnergyActivity"},
                {"rd_ic_fan", tr(2), DASH + "/.pages.ClimateActivity"},
                {"rd_ic_phone", tr(61), DASH + "/.pages.PhoneActivity"},
                {"rd_ic_projection", projectionLabel(a), Palette.projectionTarget()},
                {"rd_ic_settings", tr(5), "com.saicmotor.settings/.ui.MainActivity"},
        };
        for (final String[] it : items) {
            LinearLayout cell = new LinearLayout(a);
            cell.setOrientation(LinearLayout.HORIZONTAL);
            cell.setGravity(Gravity.CENTER);
            cell.setClickable(true);
            cell.setFocusable(true);
            cell.setBackground(dockCellBg(a));
            ImageView icon = new ImageView(a);
            int res = Reflect.id(a, it[0], "drawable");
            android.graphics.drawable.Drawable own = it[0].equals("rd_ic_projection") ? projectionIcon(a) : null;
            if (own != null) icon.setImageDrawable(own);
            else {
                if (res != 0) icon.setImageResource(res);
                icon.setColorFilter(Palette.dockIconTint());
            }
            cell.addView(icon, new LinearLayout.LayoutParams(dp(a, 30), dp(a, 30)));
            TextView label = text(a, it[1], 19, Palette.dockSubColor());
            label.setMaxLines(1);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            label.setPadding(dp(a, 12), 0, 0, 0);
            cell.addView(label);
            final boolean isSettings = it[0].equals("rd_ic_settings");
            cell.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { open(a, isSettings ? DASH + "/.settings.SettingsActivity" : it[2]); }
            });
            if (isSettings) cell.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) { open(a, it[2]); return true; }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
            lp.leftMargin = dp(a, 6);
            dock.addView(cell, lp);
        }
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(-1, dp(a, 84), Gravity.BOTTOM);
        dlp.setMargins(dp(a, 16), 0, dp(a, 16), dp(a, 12));
        content.addView(dock, dlp);
    }

    /**
     * Barre verticale à gauche, comme dans MG4Dash quand l'option est choisie : icônes seules, la place
     * du bouton antibrouillards en haut. Réglages : toucher = réglages MG4Dash, appui long =
     * réglages de la voiture, double toucher = Wi-Fi.
     */
    /**
     * Largeur de la barre verticale : 72 dp comme dans MG4Dash (Dock.BAR_DP), agrandie du même facteur que MG4Dash
     * (213 / 160) avec la barre large ou en Grand affichage.
     * Même cadre que MG4Dash : 12 dp du bord de l'écran (marge de 16 dp moins 4 dp de chevauchement), 12 dp en haut et
     * en bas, et 6 dp en haut sous le bouton antibrouillards, dont la place fait 68 dp.
     */
    private static int barDp() { return Math.round(72 * Palette.barFactor()); }

    /** La place du bouton antibrouillards est gardée en haut de la barre (à gauche, bouton non masqué). */
    private static boolean fogRoom() { return !Palette.rightBar && !Palette.fogHidden; }

    private static android.graphics.drawable.StateListDrawable dockCellBg(Context c) {
        int r = Palette.dockCellRadiusDp();
        android.graphics.drawable.StateListDrawable s = new android.graphics.drawable.StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, panel(c, Palette.dockPressedColor(), r, Color.TRANSPARENT));
        s.addState(new int[0], panel(c, Color.TRANSPARENT, r, Color.TRANSPARENT));
        return s;
    }

    private static void installVerticalDock(final Activity a, ViewGroup content) {
        LinearLayout bar = new LinearLayout(a);
        bar.setTag("rd_dock");
        bar.setTag(Palette.SKIP_RECOLOR_TAG, Boolean.TRUE);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackground(panel(a, Palette.dockPanelColor(), Palette.dockBarRadiusDp(), Palette.dockBorderColor()));
        bar.setPadding(dp(a, 4), dp(a, 4), dp(a, 4), dp(a, 6));
        bar.setElevation(dp(a, 6));
        // Place du bouton antibrouillards en haut à gauche ; à droite, ou quand MG4Dash masque le bouton (menu de
        // raccourcis), la barre prend toute la hauteur (comme MG4Dash)
        if (fogRoom()) bar.addView(new View(a), new LinearLayout.LayoutParams(-1, dp(a, 68)));
        clock = null; date = null;
        String[][] items = {
                {"rd_ic_settings", "com.saicmotor.settings/.ui.MainActivity"},
                {"rd_ic_projection", Palette.projectionTarget()},
                {"rd_ic_phone", DASH + "/.pages.PhoneActivity"},
                {"rd_ic_fan", DASH + "/.pages.ClimateActivity"},
                {"rd_ic_bolt", DASH + "/.pages.EnergyActivity"},
                {"rd_ic_car", DASH + "/.pages.VehicleActivity"},
                {"rd_ic_home", "home"},
        };
        for (final String[] it : items) {
            FrameLayout cell = new FrameLayout(a);
            cell.setClickable(true);
            cell.setFocusable(true);
            cell.setBackground(dockCellBg(a));
            ImageView icon = new ImageView(a);
            int res = Reflect.id(a, it[0], "drawable");
            android.graphics.drawable.Drawable own = it[0].equals("rd_ic_projection") ? projectionIcon(a) : null;
            if (own != null) icon.setImageDrawable(own);
            else {
                if (res != 0) icon.setImageResource(res);
                icon.setColorFilter(Palette.dockIconTint());
            }
            // Comme MG4Dash (Dock.buildVertical) : voiture et maison, dessins plus plats, agrandies et recentrées
            // (voiture dessinée de y=5 à 21, maison de 3 à 20 dans leur cadre de 24), projection plus petite
            int size = Palette.barIconDp(own != null ? "app" : it[0]);   // l'icône d'une autre appli : 34, comme MG4Dash
            if (it[0].equals("rd_ic_car")) icon.setTranslationY(-dp(a, size) / 24f);
            else if (it[0].equals("rd_ic_home")) icon.setTranslationY(dp(a, size) / 48f);
            cell.addView(icon, new FrameLayout.LayoutParams(dp(a, size), dp(a, size), Gravity.CENTER));
            if (it[0].equals("rd_ic_settings")) {
                final android.view.GestureDetector gd = new android.view.GestureDetector(a, new android.view.GestureDetector.SimpleOnGestureListener() {
                    @Override public boolean onSingleTapConfirmed(android.view.MotionEvent e) { open(a, DASH + "/.settings.SettingsActivity"); return true; }
                    @Override public boolean onDoubleTap(android.view.MotionEvent e) { openAction(a, android.provider.Settings.ACTION_WIFI_SETTINGS); return true; }
                    @Override public void onLongPress(android.view.MotionEvent e) { open(a, it[1]); }
                    @Override public boolean onDown(android.view.MotionEvent e) { return true; }
                });
                cell.setOnTouchListener(new View.OnTouchListener() {
                    @Override public boolean onTouch(View v, android.view.MotionEvent ev) {
                        int act = ev.getActionMasked();
                        if (act == android.view.MotionEvent.ACTION_DOWN) v.setPressed(true);
                        else if (act == android.view.MotionEvent.ACTION_UP || act == android.view.MotionEvent.ACTION_CANCEL) v.setPressed(false);
                        return gd.onTouchEvent(ev);
                    }
                });
            } else {
                cell.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { open(a, it[1]); }
                });
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1f);
            lp.topMargin = dp(a, 4);
            bar.addView(cell, lp);
        }
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(dp(a, barDp()), -1, Palette.rightBar ? Gravity.END : Gravity.START);
        if (Palette.rightBar) blp.setMargins(0, dp(a, 12), dp(a, 12), dp(a, 12));
        else blp.setMargins(dp(a, 12), dp(a, fogRoom() ? 6 : 12), 0, dp(a, 12));
        content.addView(bar, blp);
    }

    private static final android.graphics.ColorMatrixColorFilter GRAYSCALE_FILTER;
    static {
        android.graphics.ColorMatrix m = new android.graphics.ColorMatrix();
        m.setSaturation(0f);
        GRAYSCALE_FILTER = new android.graphics.ColorMatrixColorFilter(m);
    }
    private static String cachedProjIconKey;
    private static android.graphics.drawable.Drawable cachedProjIcon;
    private static String cachedProjLabelKey;
    private static String cachedProjLabel;

    /**
     * Icon of the Android Auto button (#5, #38): as on MG4Dash's bar, Android Auto and CarPlay share the bar's neutral
     * pictogram (null); another app keeps its own icon, in greyscale like the bar's other icons.
     */
    static android.graphics.drawable.Drawable projectionIcon(Activity a) {
        if (Palette.aaChoice != 2 || Palette.aaApp == null) return null;
        String key = Palette.aaChoice + "|" + Palette.aaApp;
        if (key.equals(cachedProjIconKey)) {
            if (cachedProjIcon == null) return null;
            android.graphics.drawable.Drawable copy = cachedProjIcon.getConstantState() == null
                    ? cachedProjIcon : cachedProjIcon.getConstantState().newDrawable(a.getResources()).mutate();
            copy.setColorFilter(GRAYSCALE_FILTER);
            return copy;
        }
        ComponentName cn = ComponentName.unflattenFromString(Palette.aaApp);
        if (cn == null || cn.getPackageName().equals("com.allgo.carplay.service")
                || cn.getPackageName().startsWith("com.allgo.app.androidauto")) {
            cachedProjIconKey = key;
            cachedProjIcon = null;
            return null;
        }
        try {
            android.graphics.drawable.Drawable d = a.getPackageManager().getActivityIcon(cn).mutate();
            d.setColorFilter(GRAYSCALE_FILTER);
            cachedProjIconKey = key;
            cachedProjIcon = d;
            return d;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Name of the Android Auto button: CarPlay or the chosen app's name when MG4Dash says so (#5). */
    static String projectionLabel(Activity a) {
        if (Palette.aaChoice == 1) return "CarPlay";
        if (Palette.aaChoice == 2 && Palette.aaApp != null) {
            String key = Palette.aaChoice + "|" + Palette.aaApp;
            if (key.equals(cachedProjLabelKey) && cachedProjLabel != null) return cachedProjLabel;
            try {
                ComponentName cn = ComponentName.unflattenFromString(Palette.aaApp);
                if (cn != null) {
                    String lbl = a.getPackageManager().getApplicationLabel(a.getPackageManager().getApplicationInfo(cn.getPackageName(), 0)).toString();
                    cachedProjLabelKey = key;
                    cachedProjLabel = lbl;
                    return lbl;
                }
            } catch (Throwable ignored) {}
        }
        return "Android Auto";
    }

    private static void openAction(Activity a, String action) {
        try {
            a.startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable t) {
            open(a, "com.saicmotor.settings/.ui.MainActivity");
        }
    }

    private static void open(Activity a, String target) {
        try {
            Intent i = new Intent(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (target.equals("home")) {
                // The radio's Dash bar returns to Dash even when SAIC remains the default launcher (#153).
                try {
                    a.startActivity(i.setClassName(DASH, DASH + ".MainActivity"));
                    return;
                } catch (ActivityNotFoundException | SecurityException unavailable) {
                    i.setComponent(null).addCategory(Intent.CATEGORY_HOME);
                }
            } else {
                i.setComponent(ComponentName.unflattenFromString(target));
            }
            a.startActivity(i);
        } catch (Throwable t) {
            Log.w(TAG, "ouverture " + target + " : " + t);
        }
    }

    /**
     * Avant chaque image : les volets sont à leur place, et le lecteur, les stations et la rangée du bas montrent ce que
     * la radio vient d'écrire. Une image dont la mise en page change encore est sautée : ni l'ouverture, ni un changement
     * de bande ou de thème ne montrent un état intermédiaire.
     */
    private static void watchSquare(final Activity a) {
        final View root = a.getWindow().getDecorView();
        if (root.getTag(SQUARE_TAG) != null) return;
        android.view.ViewTreeObserver.OnPreDrawListener l = new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                // Pendant un glissement ou une inertie de la molette de fréquence, ne pas surcharger le rendu à 60 Hz
                if (BottomRow.tunerBusy(a) && pendingBand < 0 && !favsDirty) return true;
                int band = shownBand(a);
                // Changement de bande : le rafraîchissement de fond n'a lieu que toutes les 2 s, d'où un écran
                // redimensionné puis rempli bien plus tard. On le lance aussitôt.
                if (band != drawnBand) {
                    if (band != 4 && drawnBand == 4) rdsText(a, "");   // carte musique de MG4Dash : plus de texte DAB+
                    drawnBand = band; favsDirty = true; main.post(tick);
                }
                // #3 : dès que la station enregistrée change, la grille redessine la case active sans attendre le tick de 2 s
                long stId = band == 4 ? currentDabServiceId(a) : currentFmChannel(storage(a), band == 0 ? 0 : 1);
                if (band != drawnStationBand || stId != drawnStationId) {
                    drawnStationBand = band;
                    drawnStationId = stId;
                    favsDirty = true;
                }
                staleText(a, band);
                boolean moved = place(a) | controlsRow(a);
                // Nouveau lecteur ou volet (la radio change de fragment avec la bande) : boutons, couleurs et image
                // sont posés avant sa première image, pas au rafraîchissement suivant
                boolean fresh = false;
                for (String boxName : new String[]{"fragment_container", "fragment_container_card"}) {
                    View box = byName(a, boxName);
                    if (box instanceof ViewGroup) {
                        ViewGroup g = (ViewGroup) box;
                        for (int i = 0; i < g.getChildCount(); i++) {
                            View page = g.getChildAt(i);
                            if (page.getTag(STYLED_TAG) == null) { page.setTag(STYLED_TAG, Boolean.TRUE); fresh = true; }
                        }
                    }
                }
                if (fresh) {
                    Palette.recolor(root);
                    fixLayout(a);
                    show(a, band);
                    if (!moved && !draggingFav) {
                        favsDirty = false;
                        try { renderFavorites(a); } catch (Throwable t) { Log.w(TAG, "favoris : " + t); }
                    } else {
                        favsDirty = true;
                    }
                    return false;
                }
                if (band == 4) dabInfo(a);   // canal posé dès que la radio écrit le multiplex, pas au rafraîchissement suivant
                moved |= show(a, band);
                // Dimensions changées : on saute cette image, la suivante est juste. Jamais plus de 8 de suite : une
                // mise en page qui ne se stabilise pas laissait l'écran noir
                if (moved && ++skipped <= 8) return false;
                if (moved) { if (!skipLogged) { skipLogged = true; Log.w(TAG, "mise en page instable : image dessinée quand même"); } }
                else skipped = 0;
                // Carte à sa nouvelle taille : les favoris de la nouvelle bande sont posés avant cette image,
                // sans attendre le rafraîchissement de fond (sinon l'ancienne grille s'affichait étirée)
                if (favsDirty && !draggingFav) {
                    favsDirty = false;
                    try {
                        if (renderFavorites(a)) return false;
                    } catch (Throwable t) { Log.w(TAG, "favoris : " + t); }
                }
                // Case de la station écoutée amenée à l'écran une fois la mise en page stable (avant, le défilement
                // était calculé sur l'ancienne hauteur et la liste s'ouvrait décalée, première rangée coupée)
                scrollToSelected();
                return true;
            }
        };
        root.getViewTreeObserver().addOnPreDrawListener(l);
        root.setTag(SQUARE_TAG, l);
    }
    private static final int SQUARE_TAG = 0x7f7a0002;
    private static int skipped;
    private static boolean skipLogged;

    /**
     * Texte DAB+ (DLS) resté sur la page FM / AM (#35 #1) : la radio y remet parfois le dernier texte reçu en DAB+,
     * jusqu'au premier texte RDS. On mémorise les derniers textes DLS vus et on efface tout texte identique tant qu'un
     * vrai texte RDS n'a pas été confirmé pour la fréquence FM écoutée.
     */
    private static final int MAX_DLS = 12;
    private static final java.util.regex.Pattern WS = java.util.regex.Pattern.compile("\\s+");
    private static final java.util.LinkedHashSet<String> seenDabDls = new java.util.LinkedHashSet<>();
    private static volatile String confirmedFmRds = "";
    private static volatile int confirmedFmRdsCh = -1;

    static String normDls(String s) {
        return s == null ? "" : WS.matcher(s).replaceAll(" ").trim();
    }

    static boolean isStaleDabDls(String text, java.util.Collection<String> seen, String confirmedFm) {
        String t = normDls(text);
        if (t.isEmpty() || seen == null || seen.isEmpty()) return false;
        if (!t.isEmpty() && t.equals(normDls(confirmedFm))) return false;
        return seen.contains(t);
    }

    private static void rememberDabDls(String raw) {
        String t = normDls(raw);
        if (t.isEmpty() || t.equals("_")) return;
        synchronized (seenDabDls) {
            seenDabDls.remove(t);
            seenDabDls.add(t);
            while (seenDabDls.size() > MAX_DLS) {
                java.util.Iterator<String> it = seenDabDls.iterator();
                it.next();
                it.remove();
            }
        }
    }

    private static boolean isStaleDabDlsNow(String text, int khz) {
        String ok = confirmedFmRdsCh == khz ? confirmedFmRds : "";
        synchronized (seenDabDls) {
            return isStaleDabDls(text, seenDabDls, ok);
        }
    }

    private static void staleText(Activity a, int band) {
        if (band == 4) {
            Object realBand = callQuiet(storage(a), "getStoredRadioBand");
            if (realBand instanceof Number && ((Number) realBand).intValue() == 4) {
                View dls = byName(a, "tv_dab_frequency_name");
                if (dls instanceof TextView && dls.getVisibility() == View.VISIBLE) {
                    CharSequence t = ((TextView) dls).getText();
                    if (t != null) rememberDabDls(t.toString());
                }
            }
            return;
        }
        int khz = currentFmChannel(storage(a), band == 0 ? 0 : 1);
        View box = byName(a, "fragment_container");
        if (box instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) box;
            for (int i = 0; i < g.getChildCount(); i++) {
                View np = byName(g.getChildAt(i), a, "tv_radio_channel_nowplaying_text");
                if (np instanceof TextView) {
                    CharSequence t = ((TextView) np).getText();
                    if (t != null && isStaleDabDlsNow(t.toString(), khz)) ((TextView) np).setText("");
                }
            }
        }
        View np = byName(a, "tv_radio_channel_nowplaying_text");
        if (np instanceof TextView) {
            CharSequence t = ((TextView) np).getText();
            if (t != null && isStaleDabDlsNow(t.toString(), khz)) ((TextView) np).setText("");
        }
    }

    // ── DAB+ : canal (bloc de la bande III) après le nom du multiplex, s'il n'y figure pas déjà ──

    private static final String[] BLOCKS = {"5A", "5B", "5C", "5D", "6A", "6B", "6C", "6D", "7A", "7B", "7C", "7D",
            "8A", "8B", "8C", "8D", "9A", "9B", "9C", "9D", "10A", "10N", "10B", "10C", "10D", "11A", "11N", "11B", "11C", "11D",
            "12A", "12N", "12B", "12C", "12D", "13A", "13B", "13C", "13D", "13E", "13F"};
    private static final int[] BLOCK_KHZ = {174928, 176640, 178352, 180064, 181936, 183648, 185360, 187072, 188928, 190640,
            192352, 194064, 195936, 197648, 199360, 201072, 202928, 204640, 206352, 208064, 209936, 210096, 211648, 213360,
            215072, 216928, 217088, 218640, 220352, 222064, 223936, 224096, 225648, 227360, 229072, 230784, 232496, 234208,
            235776, 237488, 239200};

    /** Les mêmes blocs sans 10N, 11N et 12N (table habituelle des tuners, 5A = 0 … 13F = 37). */
    private static final String[] BLOCKS_STD;
    private static final int[] BLOCK_KHZ_STD;
    static {
        java.util.List<String> std = new ArrayList<>();
        java.util.List<Integer> khzStd = new ArrayList<>();
        for (int i = 0; i < BLOCKS.length; i++) {
            if (!BLOCKS[i].endsWith("N")) { std.add(BLOCKS[i]); khzStd.add(BLOCK_KHZ[i]); }
        }
        BLOCKS_STD = std.toArray(new String[0]);
        BLOCK_KHZ_STD = new int[khzStd.size()];
        for (int i = 0; i < khzStd.size(); i++) BLOCK_KHZ_STD[i] = khzStd.get(i);
    }
    private static final java.util.regex.Pattern BLOCK_IN_NAME = java.util.regex.Pattern.compile("\\b(5|6|7|8|9|10|11|12|13)([A-F]|N)\\b");

    /**
     * Table de getFrequencyIndex : -1 pas encore vérifiée, 0 sans les blocs N, 1 avec, -2 aucune ne colle.
     * Vérifiée sur les multiplex dont le nom contient le bloc (PARIS 6D…) ; la radio renvoie une fréquence nulle.
     */
    private static int blockTable = -1;

    private static String ensembleOf(Object st) {
        Object e = callQuiet(st, "getEnsembleName");
        if (e == null) e = callQuiet(st, "getEnsembleLabel");
        return e == null ? "" : e.toString().trim();
    }

    private static void checkBlockTable(Activity a) {
        if (blockTable != -1) return;
        List<Object> list;
        try { list = Stations.all(a, storage(a), 4); } catch (Throwable t) { return; }
        if (list == null || list.isEmpty()) return;
        int std = 0, withN = 0;
        int named = 0;
        StringBuilder log = new StringBuilder();
        for (Object st : list) {
            String ens = ensembleOf(st);
            Object i = callQuiet(st, "getFrequencyIndex");
            if (log.length() < 3000) log.append(" | ").append(Stations.dabLabel(st)).append(" / ").append(ens).append(" ").append(i);
            if (!(i instanceof Number)) continue;
            // Entrée qui porte le nom du multiplex (« PARIS 6D / PARIS 6D 1 ») : la radio lui donne un index
            // sans rapport avec le bloc, elle faisait rejeter la table
            if (ens.equalsIgnoreCase(Stations.dabLabel(st).trim())) continue;
            java.util.regex.Matcher m = BLOCK_IN_NAME.matcher(ens.toUpperCase(Locale.ROOT));
            if (!m.find()) continue;
            int idx = ((Number) i).intValue();
            String token = m.group();
            named++;
            if (idx >= 0 && idx < BLOCKS_STD.length && BLOCKS_STD[idx].equals(token)) std++;
            if (idx >= 0 && idx < BLOCKS.length && BLOCKS[idx].equals(token)) withN++;
        }
        // Majorité des multiplex nommés (au moins les deux tiers) : une entrée isolée ne fait plus tout rejeter
        blockTable = named == 0 ? 0 : std * 3 >= named * 2 && std >= withN ? 0 : withN * 3 >= named * 2 ? 1 : -2;
        Log.i(TAG, "DAB : table des blocs " + blockTable + " (" + named + " multiplex nommés)" + log);
    }

    /** Bloc DAB (11C…) d'après la fréquence (kHz, Hz ou MHz selon la radio), sinon d'après l'index ; null si inconnu. */
    static String dabBlock(Object st) {
        Object f = callQuiet(st, "getFrequencyChannel");
        if (!(f instanceof Number)) f = callQuiet(st, "getFrequency");
        if (f instanceof Number && ((Number) f).doubleValue() > 0) {
            double v = ((Number) f).doubleValue();
            double[] tries = {v, v / 1000, v * 1000};
            for (double khz : tries)
                for (int i = 0; i < BLOCK_KHZ.length; i++)
                    if (Math.abs(khz - BLOCK_KHZ[i]) < 20) return BLOCKS[i];
        }
        Object i = callQuiet(st, "getFrequencyIndex");
        if (!(i instanceof Number) || blockTable < 0) return null;
        int idx = ((Number) i).intValue();
        String[] table = blockTable == 1 ? BLOCKS : BLOCKS_STD;
        return idx >= 0 && idx < table.length ? table[idx] : null;
    }

    /** Fréquence DAB+ en kHz (174928..239200) depuis la station ou son index de bloc Band III ; 0 si inconnue. */
    static int dabKhz(Object st) {
        if (st == null) return 0;
        Object f = callQuiet(st, "getFrequencyChannel");
        if (!(f instanceof Number)) f = callQuiet(st, "getFrequency");
        if (f instanceof Number && ((Number) f).doubleValue() > 0) {
            double v = ((Number) f).doubleValue();
            if (v >= 170_000 && v <= 250_000) return (int) Math.round(v);
            if (v >= 170_000_000 && v <= 250_000_000) return (int) Math.round(v / 1000.0);
            if (v >= 170 && v <= 250) return (int) Math.round(v * 1000.0);
        }
        Object i = callQuiet(st, "getFrequencyIndex");
        if (!(i instanceof Number) || blockTable == -2) return 0;
        int idx = ((Number) i).intValue();
        int[] table = blockTable == 1 ? BLOCK_KHZ : BLOCK_KHZ_STD;
        return idx >= 0 && idx < table.length ? table[idx] : 0;
    }

    private static String dabInfoSet;
    private static long dabInfoLogged = -1;

    private static void dabInfo(Activity a) {
        if (shownBand(a) != 4) return;
        View v = byName(a, "tv_dab_radio_ensemble_name");
        if (!(v instanceof TextView)) return;
        TextView tv = (TextView) v;
        String shown = tv.getText() == null ? "" : tv.getText().toString();
        if (shown.equals(dabInfoSet)) return;   // déjà complété, la radio n'a rien réécrit
        Object st = callQuiet(storage(a), "getCurrentDabStation");
        if (st == null) return;
        String base = shown;
        int k = base.indexOf("  ·  ");   // ajout précédent encore affiché (écran recréé)
        if (k >= 0) base = base.substring(0, k);
        base = base.trim();
        if (base.isEmpty() || base.equals("_")) return;   // nom du multiplex pas encore reçu
        checkBlockTable(a);
        String block = dabBlock(st);
        Object sid = callQuiet(st, "getServiceId");
        long id = sid instanceof Number ? ((Number) sid).longValue() : 0;
        if (id != dabInfoLogged) {
            dabInfoLogged = id;
            Log.i(TAG, "DAB : " + base + " fréquence " + callQuiet(st, "getFrequencyChannel") + " index " + callQuiet(st, "getFrequencyIndex")
                    + " ensemble " + callQuiet(st, "getEnsembleId") + " service " + Long.toHexString(id) + " → " + block);
        }
        StringBuilder b = new StringBuilder(base);
        if (block != null && !base.toUpperCase(Locale.ROOT).matches(".*\\b" + block + "\\b.*")) b.append(b.length() > 0 ? "  ·  " : "").append(block);
        dabInfoSet = b.toString();
        if (!dabInfoSet.equals(shown)) tv.setText(dabInfoSet);
    }

    private static long createdAt;
    private static int drawnBand = -2;
    private static int drawnStationBand = -2;
    private static long drawnStationId = -1;
    private static boolean favsDirty;
    private static boolean draggingFav;

    /**
     * Bande affichée. La radio n'enregistre la nouvelle bande qu'une fois le tuner calé, une à deux secondes
     * après l'appui sur l'onglet : la mise en page suivait avec ce retard. L'onglet touché fait foi en attendant.
     */
    private static int shownBand(Activity a) {
        int band = -1;
        try { band = ((Number) call(storage(a), "getStoredRadioBand")).intValue(); } catch (Throwable ignored) {}
        if (pendingBand >= 0) {
            if (band != pendingBand && android.os.SystemClock.uptimeMillis() - pendingAt < 5000) return pendingBand;
            pendingBand = -1;
        }
        return band;
    }
    private static int pendingBand = -1;
    private static long pendingAt;

    /**
     * Bouton DAB+, FM ou AM : l'onglet d'origine, caché, change la bande ; la nouvelle est montrée tout de suite, sans
     * attendre que le tuner soit calé.
     */
    private static void openBand(Activity a, int band) {
        View tab = byName(a, band == 4 ? "layout_tab_dab" : band == 1 ? "layout_tab_fm" : "layout_tab_am");
        if (tab == null) return;
        // #1 : photographier le texte DLS courant avant de quitter la bande DAB+
        if (shownBand(a) == 4 && band != 4) {
            View dls = byName(a, "tv_dab_frequency_name");
            if (dls instanceof TextView && dls.getVisibility() == View.VISIBLE && ((TextView) dls).getText() != null)
                rememberDabDls(((TextView) dls).getText().toString());
        }
        pendingBand = band;
        pendingAt = android.os.SystemClock.uptimeMillis();
        if (band != 4) { dabScanGen++; dabRefreshUntil = 0; }
        a.getWindow().getDecorView().invalidate();   // l'écouteur d'image pose la mise en page
        tab.performClick();
    }
    private static final int STYLED_TAG = 0x7f7a0004;

    // ── Écran : lecteur, stations et rangée du bas ───────────────────────────

    private static Panes cachedPanes;
    private static String cachedPanesKey;

    /** Volets et rangée du bas à leur place (Panes) ; vrai si la mise en page change. */
    private static boolean place(Activity a) {
        View c = a.findViewById(android.R.id.content);
        if (!(c instanceof FrameLayout) || c.getWidth() <= 0 || c.getHeight() <= 0) return false;
        return placeAt(a, (FrameLayout) c, c.getWidth(), c.getHeight());
    }

    private static boolean placeAt(Activity a, FrameLayout content, int w, int h) {
        View app = content.getChildAt(0);
        if (app == null || !(app.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) return false;
        ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) app.getLayoutParams();
        boolean simple = Palette.simpleLayout();
        boolean dialBar = !simple && shownBand(a) != 4 && Stations.favOnly(a);
        boolean fogTopLeft = !Palette.fogHidden && (!Palette.verticalDock || Palette.rightBar);
        boolean hasGear = offered(a, "btn_dab_rds_setting");
        float dens = a.getResources().getDisplayMetrics().density;
        int bdp = Palette.verticalDock ? barDp() : 0;
        String pk = w + "x" + h + "|" + dens + "|" + bdp + "|" + Palette.rightBar + "|" + simple + "|" + dialBar + "|" + fogTopLeft + "|" + hasGear;
        Panes p = pk.equals(cachedPanesKey) ? cachedPanes : null;
        if (p == null) {
            p = Panes.of(w, h, dens, bdp, Palette.rightBar, simple, dialBar, fogTopLeft, hasGear);
            cachedPanes = p;
            cachedPanesKey = pk;
        }
        boolean moved = put(byName(a, "fragment_container"), p.player, m);
        boolean stMoved = put(byName(a, "fragment_container_card"), p.stations, m);
        if (stMoved) favsDirty = true;
        moved |= stMoved;
        moved |= stationsPane(a);
        return moved | BottomRow.of(a, content, ACTIONS).place(p);
    }

    /** Un conteneur de la page d'origine sur le rectangle [r] de l'écran ; [page] : les marges de cette page. */
    private static boolean put(View v, int[] r, ViewGroup.MarginLayoutParams page) {
        if (v == null || !(v.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) return false;
        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
        int left = r[0] - page.leftMargin, top = r[1] - page.topMargin, w = Panes.width(r), h = Panes.height(r);
        if (lp.leftMargin == left && lp.topMargin == top && lp.width == w && lp.height == h) return false;
        lp.leftMargin = left;
        lp.topMargin = top;
        lp.width = w;
        lp.height = h;
        v.setLayoutParams(lp);
        return true;
    }

    /** Volet des stations : son fond, sa barre de défilement, et sa marge sous le bouton antibrouillards de MG4Dash. */
    private static boolean stationsPane(Activity a) {
        View card = byName(a, "fragment_container_card");
        View pane = card == null ? null : card.findViewWithTag("rd_stations");
        View list = pane instanceof FrameLayout ? ((FrameLayout) pane).getChildAt(0) : null;
        if (!(list instanceof ScrollView)) return false;
        if (pane.getTag(Palette.SKIP_RECOLOR_TAG) == null) {
            pane.setTag(Palette.SKIP_RECOLOR_TAG, Boolean.TRUE);   // ses couleurs viennent de Skin
            pane.setBackground(Skin.pane(a));
            pane.setForeground(new ScrollMark(a.getResources().getDisplayMetrics().density, Skin.line));
        }
        if (pane.getForeground() instanceof ScrollMark) ((ScrollMark) pane.getForeground()).follow((ScrollView) list);
        // Barre à droite en mode Simple : MG4Dash pose son bouton antibrouillards dans le coin haut gauche de l'écran, sur ce volet
        int left = dp(a, Palette.simpleLayout() && Palette.verticalDock && Palette.rightBar && !Palette.fogHidden ? 84 : 20);
        if (list.getPaddingLeft() == left) return false;
        list.setPadding(left, list.getPaddingTop(), list.getPaddingRight(), list.getPaddingBottom());
        favsDirty = true;
        return true;
    }

    /** Contenu de la rangée du bas ; la partie recherche est tenue par scanUi. */
    private static final BottomRow.State row = new BottomRow.State();

    private static final BottomRow.Actions ACTIONS = new BottomRow.Actions() {
        @Override public void band(int band) { if (current != null) openBand(current, band); }

        @Override public void favorites(boolean only) {
            if (current != null && Stations.favOnly(current) != only) toggleMode(current);
        }

        /** Réglages de la radio (RDS, DAB+, bascule) : la roue dentée d'origine, cachée, ouvre leur page. */
        @Override public void settings() {
            View gear = current == null ? null : byName(current, "btn_dab_rds_setting");
            if (gear != null) gear.performClick();
        }

        @Override public void scan() { if (current != null) scanPressed(current); }

        @Override public void tune(int khz, boolean am) { tuneAmFm(khz, am); }

        @Override public void dabInfo() { if (current != null) showDabInfoDialog(current); }
    };

    /**
     * Lecteur et rangée du bas : ce que la radio a écrit dans ses vues cachées est recopié ici, avant chaque image et à
     * chaque rafraîchissement. Rien n'est redessiné quand rien n'a changé.
     * @return vrai si la mise en page change (l'image attend)
     */
    private static boolean show(Activity a, int band) {
        boolean all = !Stations.favOnly(a);
        int[] air = Signal.now(android.os.SystemClock.elapsedRealtime());
        View box = byName(a, "fragment_container");
        ViewGroup pages = box instanceof ViewGroup ? (ViewGroup) box : null;
        for (int i = 0; pages != null && i < pages.getChildCount(); i++) {
            View page = pages.getChildAt(i);
            Player p = Player.of(a, page);
            if (p == null) continue;
            if (byName(page, a, "ll_dab_info") != null) showDab(a, page, p, all, air);
            else showFm(a, page, p, band);
            p.buttons(a, page);
        }
        View content = a.findViewById(android.R.id.content);
        if (!(content instanceof FrameLayout) || content.getWidth() <= 0) return false;
        View fmList = byName(a, "fl_fm_am_list"), dabList = byName(a, "fl_dab_list");
        // Listes de la radio d'origine ouvertes par-dessus l'écran : la rangée ne passe pas devant
        row.shown = (fmList == null || fmList.getVisibility() != View.VISIBLE) && (dabList == null || dabList.getVisibility() != View.VISIBLE);
        row.band = band;
        row.favOnly = !all;
        row.dab = offered(a, "layout_tab_dab");
        row.fm = offered(a, "layout_tab_fm");
        row.am = offered(a, "layout_tab_am");
        row.settings = offered(a, "btn_dab_rds_setting");
        row.clock = Palette.verticalDock ? hour : "";   // la barre du bas a déjà la sienne
        row.bars = air[0] == Signal.UNKNOWN ? -1 : air[1];
        row.barsOn = air[0] == Signal.WEAK ? Signal.WEAK_COLOR : 0;
        BottomRow r = BottomRow.of(a, (FrameLayout) content, ACTIONS);
        r.show(row, tr(7), tr(59), tr(60), tr(9), tr(10));
        return r.unsettled();
    }

    /** Un bouton d'origine (caché) que la radio garde visible : elle cache ceux que la voiture n'a pas. */
    private static boolean offered(Activity a, String name) {
        View v = byName(a, name);
        return v != null && v.getVisibility() == View.VISIBLE;
    }

    private static void showDab(Activity a, View page, Player p, boolean all, int[] air) {
        // Pas encore de station DAB+ : la radio cache le groupe de ses textes, l'étoile aussi
        boolean known = byName(page, a, "ll_dab_info").getVisibility() == View.VISIBLE;
        View star = byName(page, a, "ib_dab_favorite");
        int vis = known ? View.VISIBLE : View.INVISIBLE;
        if (star != null && star.getVisibility() != vis) star.setVisibility(vis);
        readArt(a, 4, currentDabServiceId(a));
        boolean lost = known && air[0] == Signal.LOST;
        row.multiplex = known ? said(page, a, "tv_dab_radio_ensemble_name") : "";
        if (known) rememberDabDls(said(page, a, "tv_dab_frequency_name"));
        // #15 : dans « Toutes », le canal / multiplex est affiché sous le nom dans le lecteur (en Favoris, il est déjà en bas)
        String chInfo = "";
        if (all && known) {
            chInfo = row.multiplex;
            if (chInfo.isEmpty()) {
                String blk = dabBlock(callQuiet(storage(a), "getCurrentDabStation"));
                if (blk != null) chInfo = blk;
            }
        }
        // Réception à côté du nom dans « Toutes » ; dans les favoris elle est en bas, à côté de l'heure
        p.show(artKind, art, known ? Names.pretty(said(page, a, "tv_dab_program_name")) : "", "", "",
                lost ? tr(18) : known ? said(page, a, "tv_dab_frequency_name") : "", lost,
                all && known && air[0] != Signal.UNKNOWN ? air[1] : -1, air[0] == Signal.WEAK ? Signal.WEAK_COLOR : 0, chInfo);
        updateDabInfoButton(a, page, known);
    }

    private static void showFm(final Activity a, View page, Player p, int band) {
        int khz = Names.khz(said(page, a, "tx_radio_hz_number"));
        if (khz <= 0) khz = currentFmChannel(storage(a), band == 0 ? 0 : 1);
        final boolean am = khz > 0 && khz < 30000;
        readArt(a, am ? 0 : 1, khz);
        row.khz = khz;
        String np = scan != null ? tr(11) : am ? "" : said(page, a, "tv_radio_channel_nowplaying_text");
        if (!am && scan == null && isStaleDabDlsNow(np, khz)) np = "";
        String name = am ? Stations.amName(a, khz) : Names.pretty(said(page, a, "tv_radio_channel_name"));
        p.show(artKind, art, name, khz > 0 ? Names.frequency(khz, am) : "",
                Names.unit(am), np, false, -1, 0, "");
        if (p.isClickable() != am) {
            if (am) {
                p.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        int ch = currentFmChannel(storage(a), 0);
                        if (ch > 0) showRenameAmDialog(a, ch);
                    }
                });
            } else {
                p.setOnClickListener(null);
                p.setClickable(false);
            }
        }
    }

    private static final String DAB_INFO_TAG = "rd_dab_info";
    private static final int DAB_INFO_KEY_TAG = 0x7f7a0017;
    private static final String[] DAB_PTY_NAMES = {
            "dab_category_none", "dab_category_news", "dab_category_affairs", "dab_category_info",
            "dab_category_sport", "dab_category_educate", "dab_category_drama", "dab_category_culture",
            "dab_category_sclence", "dab_category_varied", "dab_category_pop_m", "dab_category_rock_m",
            "dab_category_easy_m", "dab_category_light_m", "dab_category_classics", "dab_category_other_m",
            "dab_category_weather", "dab_category_finance", "dab_category_children", "dab_category_social",
            "dab_category_religion", "dab_category_phone_in", "dab_category_travel", "dab_category_leisure",
            "dab_category_jazz", "dab_category_country", "dab_category_nation_m", "dab_category_oldies",
            "dab_category_folk_m", "dab_category_document", "dab_category_test", "dab_category_alarm"
    };

    private static void updateDabInfoButton(final Activity a, View page, boolean visible) {
        View box = page.findViewWithTag(Player.TAG);
        if (!(box instanceof FrameLayout)) return;
        FrameLayout g = (FrameLayout) box;
        View btn = g.findViewWithTag(DAB_INFO_TAG);
        if (btn == null) {
            ImageView iv = new ImageView(a);
            iv.setTag(DAB_INFO_TAG);
            iv.setScaleType(ImageView.ScaleType.CENTER);
            iv.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { showDabInfoDialog(a); }
            });
            g.addView(iv, new FrameLayout.LayoutParams(dp(a, 88), dp(a, 88), Gravity.TOP | Gravity.LEFT));
            btn = iv;
        }
        int want = visible ? View.VISIBLE : View.INVISIBLE;
        if (btn.getVisibility() != want) btn.setVisibility(want);
        int key = 31 * (artKind == Player.COVER ? 1 : 0) + Skin.button;
        if (!Integer.valueOf(key).equals(btn.getTag(DAB_INFO_KEY_TAG))) {
            btn.setTag(DAB_INFO_KEY_TAG, key);
            int back = artKind == Player.COVER ? 0x73120F16 : Skin.button;
            int ink = artKind == Player.COVER ? 0xFFFFFFFF : Skin.text;
            android.graphics.drawable.Drawable ic = Skin.icon(a, "rd_ic_info", ink);
            android.graphics.drawable.LayerDrawable ld = ic != null
                    ? new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{
                            Skin.button(a, back, Skin.down(back), 56, artKind != Player.COVER), ic})
                    : new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{
                            Skin.button(a, back, Skin.down(back), 56, artKind != Player.COVER)});
            ld.setLayerSize(0, dp(a, 56), dp(a, 56));
            ld.setLayerGravity(0, Gravity.CENTER);
            if (ic != null) {
                ld.setLayerSize(1, dp(a, 28), dp(a, 28));
                ld.setLayerGravity(1, Gravity.CENTER);
            }
            if (btn instanceof ImageView) ((ImageView) btn).setImageDrawable(ld);
        }
    }

    private static TextView dialogButton(final android.app.Dialog d, Activity a, String label, boolean primary, final Runnable action) {
        TextView b = text(a, label, 24, primary ? Skin.litInk : Skin.text);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setMinWidth(dp(a, 140));
        b.setPadding(dp(a, 24), 0, dp(a, 24), 0);
        if (primary) b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(primary ? Skin.activeButton(a, 28, 1.5f) : Skin.button(a, Skin.button, Skin.pressed, 28, true));
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (action != null) action.run();
                try { d.dismiss(); } catch (Throwable ignored) {}
            }
        });
        return b;
    }

    private static android.app.Dialog skinDialog(Activity a, String title, View body, View buttons) {
        android.app.Dialog d = new android.app.Dialog(a);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Skin.fill(a, Skin.panel, 28, true));
        box.setPadding(dp(a, 32), dp(a, 28), dp(a, 32), dp(a, 24));
        TextView t = text(a, title, 28, Skin.text);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(t, new LinearLayout.LayoutParams(-1, -2));
        if (body != null) {
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
            blp.topMargin = dp(a, 16);
            box.addView(body, blp);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(a, 24);
        box.addView(buttons, lp);
        d.setContentView(box, new ViewGroup.LayoutParams(dp(a, 660), -2));
        android.view.Window w = d.getWindow();
        if (w != null) w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        return d;
    }

    private static void showDabInfoDialog(Activity a) {
        try {
            Object st = callQuiet(storage(a), "getCurrentDabStation");
            if (st == null) return;
            StringBuilder sb = new StringBuilder();
            String block = dabBlock(st);
            if (block != null) sb.append(tr(68)).append(": ").append(block).append('\n');
            int khz = dabKhz(st);
            if (khz > 0) sb.append(tr(69)).append(": ").append(String.format(Locale.US, "%.3f MHz", khz / 1000.0)).append('\n');
            String ens = ensembleOf(st);
            Object eidObj = callQuiet(st, "getEnsembleId");
            int eid = eidObj instanceof Number ? ((Number) eidObj).intValue() : 0;
            if (!ens.isEmpty() || eid != 0) {
                sb.append(tr(70)).append(": ").append(ens);
                if (eid != 0) sb.append(ens.isEmpty() ? "" : " ").append("(0x").append(Integer.toHexString(eid).toUpperCase(Locale.ROOT)).append(')');
                sb.append('\n');
            }
            Object sidObj = callQuiet(st, "getServiceId");
            long sid = sidObj instanceof Number ? ((Number) sidObj).longValue() : 0;
            if (sid != 0) sb.append("Service ID: 0x").append(Long.toHexString(sid).toUpperCase(Locale.ROOT)).append('\n');
            Object ptyObj = callQuiet(st, "getPty");
            int pty = ptyObj instanceof Number ? ((Number) ptyObj).intValue() : 0;
            if (pty > 0 && pty < DAB_PTY_NAMES.length) {
                int resId = a.getResources().getIdentifier(DAB_PTY_NAMES[pty], "string", a.getPackageName());
                String cat = resId != 0 ? a.getString(resId) : String.valueOf(pty);
                sb.append(tr(71)).append(": ").append(cat).append('\n');
            }
            int q = Signal.quality(android.os.SystemClock.elapsedRealtime());
            if (q >= 0) sb.append(tr(72)).append(": ").append(q).append(" %\n");
            View dlsView = byName(a, "tv_dab_frequency_name");
            if (dlsView instanceof TextView && ((TextView) dlsView).getText() != null) {
                String dls = normDls(((TextView) dlsView).getText().toString());
                if (!dls.isEmpty() && !dls.equals("_")) sb.append(tr(73)).append(": ").append(dls).append('\n');
            }
            TextView msg = text(a, sb.toString().trim(), 24, Skin.second);
            msg.setLineSpacing(0, 1.2f);
            ScrollView sv = new ScrollView(a);
            sv.addView(msg, new ViewGroup.LayoutParams(-1, -2));
            LinearLayout buttons = new LinearLayout(a);
            buttons.setOrientation(LinearLayout.HORIZONTAL);
            buttons.setGravity(Gravity.END);
            android.app.Dialog d = skinDialog(a, Names.pretty(Stations.dabLabel(st)), sv, buttons);
            buttons.addView(dialogButton(d, a, tr(74), true, null), new LinearLayout.LayoutParams(-2, dp(a, 56)));
            beforeShow(d);
            d.show();
            afterShow(d);
        } catch (Throwable t) {
            Log.w(TAG, "infos DAB : " + t);
        }
    }

    private static void showRenameAmDialog(final Activity a, final int khz) {
        try {
            final android.widget.EditText input = new android.widget.EditText(a);
            input.setSingleLine(true);
            input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(32)});
            input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
            input.setTextColor(Skin.text);
            input.setHintTextColor(Skin.second);
            input.setBackground(Skin.fill(a, Skin.button, 14, true));
            input.setPadding(dp(a, 18), dp(a, 12), dp(a, 18), dp(a, 12));
            input.setText(Stations.amName(a, khz));
            input.setSelection(input.getText().length());
            LinearLayout buttons = new LinearLayout(a);
            buttons.setOrientation(LinearLayout.HORIZONTAL);
            buttons.setGravity(Gravity.END);
            android.app.Dialog d = skinDialog(a, tr(67) + " (" + Names.frequency(khz, true) + " kHz)", input, buttons);
            TextView reset = dialogButton(d, a, tr(65), false, new Runnable() {
                @Override public void run() {
                    Stations.setAmName(a, khz, "");
                    favsDirty = true;
                    refreshGrid(a);
                    a.getWindow().getDecorView().invalidate();
                }
            });
            TextView cancel = dialogButton(d, a, tr(66), false, null);
            TextView save = dialogButton(d, a, tr(64), true, new Runnable() {
                @Override public void run() {
                    Stations.setAmName(a, khz, input.getText().toString());
                    favsDirty = true;
                    refreshGrid(a);
                    a.getWindow().getDecorView().invalidate();
                }
            });
            buttons.addView(reset, new LinearLayout.LayoutParams(-2, dp(a, 56)));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, dp(a, 56));
            clp.setMarginStart(dp(a, 12));
            buttons.addView(cancel, clp);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, dp(a, 56));
            slp.setMarginStart(dp(a, 12));
            buttons.addView(save, slp);
            beforeShow(d);
            d.show();
            afterShow(d);
        } catch (Throwable t) {
            Log.w(TAG, "renommer AM : " + t);
        }
    }

    /** Texte que la radio a écrit dans une de ses vues ; vide si elle la cache, ou pas encore écrit (« _ »). */
    private static String said(View page, Activity a, String name) {
        View v = byName(page, a, name);
        CharSequence t = v instanceof TextView && v.getVisibility() == View.VISIBLE ? ((TextView) v).getText() : null;
        if (t == null || t.length() == 0) return "";
        String s = t.toString().trim();
        if (s.equals("_")) return "";
        return s.indexOf('\n') < 0 ? s : s.replaceAll("\\s+", " ");
    }

    private static Bitmap art;
    private static int artKind = Player.NONE;
    /** Bande et station de l'image lue ; null : à relire (rafraîchissement, ou session média qui a changé). */
    private static String artOf;

    /**
     * Image du lecteur. DAB+ : la même que la session média (Art.forPlayer : diaporama de moins de 5 min, sinon l'image de
     * la case de la liste, logo téléchargé ou diffusé, puis dernière image même ancienne). FM : le logo de la station.
     */
    private static void readArt(Activity a, int band, long station) {
        String of = band + ":" + station + ":" + (band == 4 ? Art.slideStamp() + ":" + FmLogo.stamp() : FmLogo.stamp());
        if (of.equals(artOf)) return;
        artOf = of;
        Bitmap b = band == 4 ? Art.forPlayer(a, station) : band == 1 ? FmLogo.shown(a) : null;
        if (b != null && b.isRecycled()) b = null;
        if (b != null && b == art) return;
        artKind = b == null ? Player.NONE : band != 4 || Art.isLogo(b) ? Player.LOGO : Pixels.isBlank(b) ? Player.NONE : Player.COVER;
        art = artKind == Player.NONE ? null : b;
    }

    /** Points des favoris sur la molette de fréquence : en FM, là où leur station est reçue ici. */
    private static void dialFavorites(Activity a) {
        Object storage = storage(a);
        int band = shownBand(a);
        if (storage == null || band != 0 && band != 1) return;
        List<Integer> chans = new ArrayList<>();
        List<?> favs = Stations.favorites(storage, band);
        if (favs != null) for (Object f : favs) {
            Object ch = callQuiet(f, "getChannelNumber");
            if (ch instanceof Number) chans.add(((Number) ch).intValue());
        }
        row.favorites = chans;
    }

    /**
     * Texte RDS de la station FM : envoyé à MG4Dash, la session média de la radio ne le contient pas.
     * Le tuner renvoie parfois le dernier texte reçu après un aller-retour avec le DAB ou un changement de station :
     * MG4Dash affichait alors le texte de la station précédente sur une station sans RDS (MG4Dash #80). Un texte
     * identique au dernier envoyé pour une autre fréquence est donc ignoré, comme tout texte reçu en DAB.
     */
    public static void rdsText(Context c, String text) {
        String t = text == null ? "" : text.trim();
        int rdsCh = -1;
        try {
            if (t.length() > 0) {
                Object storage = Class.forName("com.saicmotor.radio.model.RadioStorage")
                        .getMethod("getInstance", Context.class).invoke(null, c.getApplicationContext());
                Object band = callQuiet(storage, "getStoredRadioBand");
                int ch = currentFmChannel(storage, band instanceof Number && ((Number) band).intValue() == 0 ? 0 : 1);
                if (band instanceof Number && ((Number) band).intValue() == 4) {
                    Log.i(TAG, "texte RDS reçu en DAB : ignoré");
                    ClusterOverlay.onRdsText(-1, "");
                    return;
                }
                if (ch > 0 && t.equals(lastRds) && ch != lastRdsCh) {
                    Log.i(TAG, "texte RDS de " + lastRdsCh + " renvoyé sur " + ch + " : ignoré");
                    ClusterOverlay.onRdsText(-1, "");
                    return;
                }
                rdsCh = ch;
                lastRds = t;
                lastRdsCh = ch;
                if (band instanceof Number && ((Number) band).intValue() == 1) {
                    confirmedFmRds = normDls(t);
                    confirmedFmRdsCh = ch;
                } else {
                    confirmedFmRds = "";
                    confirmedFmRdsCh = -1;
                }
            } else {
                confirmedFmRds = "";
                confirmedFmRdsCh = -1;
            }
        } catch (Throwable e) { Log.w(TAG, "texte RDS, station : " + e); }
        try {
            c.sendBroadcast(new android.content.Intent("app.mg4dash.RDS_TEXT").setPackage("app.mg4dash").putExtra("text", t));
        } catch (Throwable e) { Log.w(TAG, "texte RDS : " + e); }
        ClusterOverlay.onRdsText(rdsCh, t);
    }
    private static String lastRds;
    private static int lastRdsCh = -1;

    /**
     * Nom de station RDS (PS) de la station FM : envoyé à MG4Dash avec la fréquence en cours (kHz). La radio ne met
     * dans sa session média que le nom connu au moment de l'accord, presque toujours vide puisque le PS arrive quelques
     * secondes après : la carte musique de MG4Dash gardait la fréquence comme nom de station. Comme pour le texte RDS,
     * un nom reçu en DAB+, ou identique au dernier envoyé pour une autre fréquence (reste de la station d'avant), est
     * ignoré.
     */
    public static void rdsName(Context c, char[] ps) {
        try {
            String n = ps == null ? "" : Rds.decode(new String(ps)).replace('\0', ' ').trim();
            if (n.length() < 2) return;
            Object storage = storage(c);
            Object band = storage == null ? null : callQuiet(storage, "getStoredRadioBand");
            if (!(band instanceof Number) || ((Number) band).intValue() != 1) return;
            int ch = currentFmChannel(storage, 1);
            // Le tuner dit pour quelle fréquence vaut ce nom : s'il n'est plus celui de la station écoutée, il est ignoré
            int from = FmLogo.heardKhz();
            if (from > 0 && ch > 0 && FmLogo.khz(ch) != from) {
                Log.i(TAG, "nom RDS de " + from + " reçu sur " + ch + " : ignoré");
                return;
            }
            if (ch <= 0 || n.equals(lastPs) && ch == lastPsCh) return;
            if (n.equals(lastPs) && ch != lastPsCh && android.os.SystemClock.uptimeMillis() - lastPsAt < PS_STALE_MS) {
                Log.i(TAG, "nom RDS de " + lastPsCh + " renvoyé sur " + ch + " : ignoré");
                return;
            }
            lastPs = n; lastPsCh = ch; lastPsAt = android.os.SystemClock.uptimeMillis();
            Log.i(TAG, "nom RDS " + ch + " : " + n);
            c.sendBroadcast(new android.content.Intent("app.mg4dash.RDS_NAME").setPackage("app.mg4dash")
                    .putExtra("name", n).putExtra("frequency", ch));
            ClusterOverlay.onRdsName(ch, n);
        } catch (Throwable e) { Log.w(TAG, "nom RDS : " + e); }
    }
    private static String lastPs;
    private static int lastPsCh = -1;
    private static long lastPsAt;
    /** Un même nom sur une autre fréquence moins de 5 s après : reste de la station d'avant, pas un émetteur voisin. */
    private static final long PS_STALE_MS = 5000;

    private static boolean leftAm;
    private static final int AM_HIDDEN_TAG = 0x7f7a000a;

    private static void fixLayout(Activity a) {
        int band = shownBand(a);
        boolean amOn = Bands.amAllowed(a);
        String[][] tabs = amOn ? new String[][]{{"layout_tab_dab", "4"}, {"layout_tab_fm", "1"}, {"layout_tab_am", "0"}}
                : new String[][]{{"layout_tab_dab", "4"}, {"layout_tab_fm", "1"}};
        // AM seulement avec l'option « bande AM » de MG4Dash : sinon son onglet est caché (la configuration de certaines
        // voitures le montre), et une radio restée sur l'AM repasse en FM. Avec l'option, la radio montre l'onglet
        // elle-même si la voiture a l'AM
        View am = byName(a, "layout_tab_am");
        if (!amOn && am != null && am.getVisibility() != View.GONE) { am.setTag(AM_HIDDEN_TAG, Boolean.TRUE); am.setVisibility(View.GONE); }
        if (amOn && am != null && am.getTag(AM_HIDDEN_TAG) != null && am.getVisibility() == View.GONE) { am.setTag(AM_HIDDEN_TAG, null); am.setVisibility(View.VISIBLE); }
        if (band != 0 || amOn) leftAm = false;
        else if (!leftAm) {
            View fm = byName(a, "layout_tab_fm");
            if (fm != null) { leftAm = true; Log.i(TAG, "AM retirée : passage en FM"); fm.performClick(); }
        }
        for (String[] t : tabs) {
            View tab = byName(a, t[0]);
            boolean sel = String.valueOf(band).equals(t[1]);
            if (tab != null && tab.isSelected() != sel) tab.setSelected(sel);
        }
        // Le volet des stations remplace la liste d'origine : on garde ses vues cachées
        String[] hidden = {"layout_icon", "btn_dab_favorite_list", "btn_favorite_list"};
        for (String n : hidden) {
            View h = byName(a, n);
            if (h != null && h.getVisibility() != View.GONE) h.setVisibility(View.GONE);
        }
        hookSkipButtons(a);
        controlsRow(a);
    }

    /**
     * Rangée des commandes du DAB+ : sur un écran de 1920 px, la radio la cale à gauche et la décale de 144 px et de
     * 28 px vers le bas (DabFragment, à chaque écran créé). Elle reste en bas du lecteur, sur toute sa largeur, comme en
     * FM. Appelé avant chaque image.
     * @return true si la mise en page a changé
     */
    private static boolean controlsRow(Activity a) {
        View v = byName(a, "ll_dab_base_function");
        if (v == null || !(v.getLayoutParams() instanceof LinearLayout.LayoutParams)) return false;
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) v.getLayoutParams();
        if (lp.leftMargin == 0 && lp.topMargin == 0 && lp.rightMargin == 0 && lp.bottomMargin == 0
                && lp.gravity == Gravity.NO_GRAVITY && lp.width == ViewGroup.LayoutParams.MATCH_PARENT) return false;
        lp.setMargins(0, 0, 0, 0);
        lp.setMarginStart(0);
        lp.setMarginEnd(0);
        lp.gravity = Gravity.NO_GRAVITY;
        lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
        v.setLayoutParams(lp);
        return true;
    }

    // ── Pochette : session média de la radio ────────────────────────────────

    private static void connectSession(final Activity a) {
        if (browser != null) return;
        browser = new MediaBrowser(a.getApplicationContext(),
                new ComponentName(a.getPackageName(), "com.saicmotor.radio.service.RadioMBService"),
                new MediaBrowser.ConnectionCallback() {
                    @Override public void onConnected() {
                        controller = new MediaController(a.getApplicationContext(), browser.getSessionToken());
                        controller.registerCallback(new MediaController.Callback() {
                            @Override public void onMetadataChanged(MediaMetadata md) { updateArt(md); }
                        }, main);
                        updateArt(controller.getMetadata());
                    }
                    @Override public void onConnectionSuspended() { controller = null; }
                }, null);
        browser.connect();
    }

    /** La session média a changé (image du diaporama, station, logo arrivé) : le lecteur se remet à jour tout de suite. */
    private static void updateArt(MediaMetadata md) {
        if (md == null || current == null) return;
        artOf = null;
        if (resumed) show(current, shownBand(current));
    }

    // ── Mode Favoris / toutes les stations, scan ─────────────────────────────

    // La bascule DAB+ → FM (DabFallback) s'allume dans la page de réglages de la radio (RdsPage, bouton Réglages) depuis la
    // 1.6.5 bêta 15, et plus dans l'en-tête des stations (demande du propriétaire, 15/12/2026).

    private static void toggleMode(Activity a) {
        boolean on = !Stations.favOnly(a);
        Stations.setFavOnly(a, on);
        if (on && scan != null) scan.stop(true, "mode favoris");
        refreshGrid(a);
        scanUi(a);
    }

    /** Redessine le volet des stations tout de suite (favori ajouté ou retiré, mode changé, station trouvée). */
    private static void refreshGrid(Activity a) {
        View g = a.getWindow().getDecorView().findViewWithTag("rd_favs_grid");
        if (g != null) g.setContentDescription(null);
        try { renderFavorites(a); } catch (Throwable t) { Log.w(TAG, "stations : " + t); }
    }

    private static void scanPressed(final Activity a) {
        if (scan != null) { scan.stop(true, "bouton Arrêter"); return; }
        scanResultUntil = 0;
        int band = shownBand(a);
        if (band == 4) { dabRefresh(a); return; }
        if (band != 0 && band != 1) return;
        dabScanGen++;
        dabRefreshUntil = 0;
        scan = new FmAmScan(a, band);
        scan.start();
    }

    /**
     * DAB+ : lance un vrai scan matériel (dabScan(1), comme SWI68 RadioTunerDabExt.scan()), puis relit la liste
     * du tuner toutes les 3 s jusqu'à 30 s (ou stabilisation après 15 s). Repli sûr sur queryDabStationList() si
     * dabScan est absent ou échoue.
     */
    private static final long DAB_SCAN_MAX_MS = 30_000, DAB_SCAN_POLL_MS = 3_000, DAB_SCAN_MIN_MS = 15_000;
    private static final int DAB_SCAN_STABLE = 3;

    private static void dabRefresh(final Activity a) {
        if (android.os.SystemClock.uptimeMillis() < dabRefreshUntil) return;
        final int gen = ++dabScanGen;
        boolean scanned = false;
        Object rm = radioManager;
        if (rm != null) {
            try {
                try { rm.getClass().getMethod("dabSwitchSource", int.class).invoke(rm, 4); } catch (Throwable ignored) {}
                rm.getClass().getMethod("dabScan", int.class).invoke(rm, 1);
                scanned = true;
                Log.i(TAG, "scan DAB lancé (dabScan)");
            } catch (Throwable t) {
                Log.w(TAG, "dabScan : " + t);
            }
            if (!scanned) queryDabStations();
        }
        if (!scanned) {
            dabRefreshUntil = android.os.SystemClock.uptimeMillis() + 4_000;
            scanUi(a);
            main.postDelayed(new Runnable() {
                @Override public void run() {
                    if (gen != dabScanGen || !resumed || shownBand(a) != 4) return;
                    showScanResult(a, 4, 0);
                    refreshGrid(a);
                }
            }, 4_100);
            return;
        }
        final long start = android.os.SystemClock.uptimeMillis();
        dabRefreshUntil = start + DAB_SCAN_MAX_MS;
        scanUi(a);
        final int[] state = {0, 0};   // [lastCount, stablePolls]
        final Runnable pollDab = new Runnable() {
            @Override public void run() {
                if (gen != dabScanGen || !resumed || shownBand(a) != 4) return;
                queryDabStations();
                refreshGrid(a);
                int n = 0;
                try { n = Stations.all(a, storage(a), 4).size(); } catch (Throwable ignored) {}
                if (n != state[0]) { state[0] = n; state[1] = 0; }
                else if (n > 0) state[1]++;
                long elapsed = android.os.SystemClock.uptimeMillis() - start;
                if (elapsed >= DAB_SCAN_MAX_MS || (elapsed >= DAB_SCAN_MIN_MS && n > 0 && state[1] >= DAB_SCAN_STABLE)) {
                    dabRefreshUntil = 0;
                    Log.i(TAG, "scan DAB terminé : " + n + " stations");
                    showScanResult(a, 4, n);
                    refreshGrid(a);
                } else {
                    main.postDelayed(this, DAB_SCAN_POLL_MS);
                }
            }
        };
        main.postDelayed(pollDab, DAB_SCAN_POLL_MS);
    }

    private static void queryDabStations() {
        try {
            Object rm = radioManager;
            if (rm != null) rm.getClass().getMethod("queryDabStationList").invoke(rm);
        } catch (Throwable t) { Log.w(TAG, "liste DAB : " + t); }
    }
    private static long dabRefreshUntil;
    private static int dabScanGen;

    /** Résultat affiché quelques secondes en bas après un scan (DAB+ : compté en direct, la liste se remplit encore). */
    private static String scanResult = "";
    private static int scanResultBand = -1;
    private static long scanResultUntil;
    private static final long SCAN_RESULT_MS = 10000;

    private static void showScanResult(final Activity a, int band, int count) {
        scanResultBand = band;
        scanResult = String.format(Locale.getDefault(), tr(16), count);
        scanResultUntil = android.os.SystemClock.uptimeMillis() + SCAN_RESULT_MS;
        scanUi(a);
        main.postDelayed(new Runnable() {
            @Override public void run() { scanUi(a); }
        }, SCAN_RESULT_MS + 100);
    }

    private static String scanResultText(Activity a) {
        if (android.os.SystemClock.uptimeMillis() >= scanResultUntil || shownBand(a) != scanResultBand) return "";
        if (scanResultBand != 4) return scanResult;
        try {
            return String.format(Locale.getDefault(), tr(16), Stations.all(a, storage(a), 4).size());
        } catch (Throwable t) { return scanResult; }
    }

    /**
     * Recherche en cours, ou son résultat, pour la carte du centre (BottomRow) : la fréquence, le nombre de stations
     * trouvées et l'avancement, qu'un scan matériel (AM, DAB+) ne donne pas et qui suit alors sa durée.
     */
    private static void scanUi(Activity a) {
        long now = android.os.SystemClock.uptimeMillis();
        boolean dabBusy = shownBand(a) == 4 && now < dabRefreshUntil;
        BottomRow.State s = row;
        s.scanning = scan != null || dabBusy;
        s.stop = scan != null;
        s.scanRight = "";
        s.progress = -1;
        s.from = s.to = 0;
        if (scan != null) {
            int cut = scan.status.indexOf("  ·  ");
            s.scanLeft = cut < 0 ? scan.status : scan.status.substring(0, cut);
            s.scanRight = cut < 0 ? "" : scan.status.substring(cut + 5);
            if (scan.band == 0) { s.from = scan.started; s.to = scan.started + FmAmScan.AM_SCAN_MS; }
            else s.progress = cut < 0 ? 0 : Math.max(0, Math.min(1, (scan.last - FmAmScan.FM_MIN) / (float) (FmAmScan.FM_MAX - FmAmScan.FM_MIN)));
        } else if (dabBusy) {
            if (dabScanEnd != dabRefreshUntil) { dabScanEnd = dabRefreshUntil; dabScanStart = now; }
            s.scanLeft = tr(11);
            s.from = dabScanStart;
            s.to = dabScanEnd;
        } else s.scanLeft = scanResultText(a);
        String key = s.scanning + "|" + s.scanLeft + "|" + s.scanRight + "|" + s.progress + "|" + s.to;
        if (key.equals(scanShown)) return;
        scanShown = key;
        a.getWindow().getDecorView().invalidate();
    }
    private static String scanShown;
    private static long dabScanStart, dabScanEnd;

    /** Scan en cours (FM / AM), ou null. */
    private static FmAmScan scan;

    /** Fréquences AM reçues du tuner pendant le scan matériel en cours (processus partagé avec RadioService). */
    private static final java.util.concurrent.ConcurrentSkipListSet<Integer> amLiveScanned = new java.util.concurrent.ConcurrentSkipListSet<>();
    private static volatile int amLastCh = -1;

    /** Appelé depuis RadioStationManager$4 (smali) au lancement du scan matériel AM. */
    public static void logAmScanStart(int ret) {
        Log.i(TAG, "scan AM tuner scan(0, false) ret=" + ret);
    }

    /** Appelé depuis RadioService$InternalRadioCallback (smali) sur chaque callback AM (visible dans les logs MG4Dash). */
    public static void logAmProgram(int programType, int channel, boolean tuned, boolean scanStatus, boolean searchStatus) {
        Log.i(TAG, "AM onProgramInfoChanged type=" + programType + " ch=" + channel
                + " tuned=" + tuned + " scan=" + scanStatus + " search=" + searchStatus);
    }

    /** Appelé depuis RadioService$InternalRadioCallback (smali) lorsqu'une station AM valide arrive en cours de scan. */
    public static void onAmStationScanned(int channel) {
        if (channel >= Stations.AM_MIN && channel <= Stations.AM_MAX) {
            amLiveScanned.add(channel);
            amLastCh = channel;
        }
    }

    /**
     * Scan de la bande FM / AM.
     * - En FM (band == 1) : enchaînement de seekForward() depuis le bas de la bande, avec écoute jusqu'à 5 s (ou dès
     *   réception du nom RDS) ; inchangé par rapport à beta.22.
     * - En AM (band == 0) : scan matériel RadioTuner.scan(0, false) sur une fenêtre de 20 s (comme SWI68), suivi en
     *   direct via les callbacks AM + RadioStorage.getPreScannedStationsForBand(0) + currentFmChannel.
     */
    private static final class FmAmScan {
        private static final int FM_MIN = 87500, FM_MAX = 108000, AM_MIN = 522, AM_MAX = 1701;
        private static final int STILL_MS = 10_000, MAX_MS = 900_000, POLL_MS = 500, MIN_LISTEN_MS = 1_000;
        private static final int AM_SCAN_MS = 20_000;
        private final Activity a; final int band;
        private boolean running; private int origin, last, highest, otherBand; private long lastMove, lastSeek, started;
        private final java.util.TreeSet<Integer> seen = new java.util.TreeSet<>();
        private final java.util.HashSet<Integer> amPreBefore = new java.util.HashSet<>();
        String status = "";

        FmAmScan(Activity a, int band) { this.a = a; this.band = band; }

        private final Runnable amPoll = new Runnable() {
            @Override public void run() {
                if (!running) return;
                if (pendingBand >= 0 && pendingBand != band) { stop(false, "onglet " + pendingBand); return; }
                otherBand = shownBand(a) != band ? otherBand + 1 : 0;
                if (otherBand >= 3) { stop(false, "bande " + shownBand(a)); return; }
                long now = android.os.SystemClock.uptimeMillis();
                Object storage = storage(a);
                boolean added = false;
                for (Integer ch : amLiveScanned) {
                    if (ch >= AM_MIN && ch <= AM_MAX && seen.add(ch)) {
                        Stations.found(a, 0, ch);
                        added = true;
                    }
                }
                List<?> pre = preScannedAm(storage);
                if (pre != null) {
                    for (Object o : pre) {
                        Object c = callQuiet(o, "getChannelNumber");
                        if (!(c instanceof Number)) continue;
                        int ch = ((Number) c).intValue();
                        if (ch >= AM_MIN && ch <= AM_MAX && !amPreBefore.contains(ch) && seen.add(ch)) {
                            Stations.found(a, 0, ch);
                            added = true;
                        }
                    }
                }
                int ch = currentFmChannel(storage, 0);
                if (ch != last && ch >= AM_MIN && ch <= AM_MAX) {
                    last = ch;
                    if (ch != origin && seen.add(ch)) {
                        Stations.found(a, 0, ch);
                        added = true;
                    }
                }
                if (added) refreshGrid(a);
                int shownCh = amLastCh >= AM_MIN ? amLastCh : ch;
                String f = shownCh >= AM_MIN ? shownCh + " kHz" : tr(11);
                status = f + "  ·  " + String.format(Locale.getDefault(), tr(12), seen.size());
                if (now - started >= AM_SCAN_MS) {
                    command("cancelSeekingOrScanning");
                    finish(true, true);
                    return;
                }
                scanUi(a);
                main.postDelayed(this, POLL_MS);
            }
        };

        private List<?> preScannedAm(Object storage) {
            if (storage == null) return null;
            try {
                return (List<?>) storage.getClass().getMethod("getPreScannedStationsForBand", int.class).invoke(storage, 0);
            } catch (Throwable ignored) {
                return null;
            }
        }

        private final Runnable poll = new Runnable() {
            @Override public void run() {
                if (!running) return;
                // Autre bande choisie : onglet touché, ou bande enregistrée différente pendant 1,5 s (pendant une
                // recherche, la radio peut la donner autre un instant)
                if (pendingBand >= 0 && pendingBand != band) { stop(false, "onglet " + pendingBand); return; }
                otherBand = shownBand(a) != band ? otherBand + 1 : 0;
                if (otherBand >= 3) { stop(false, "bande " + shownBand(a)); return; }
                long now = android.os.SystemClock.uptimeMillis();
                Object storage = storage(a);
                int ch = currentFmChannel(storage);
                if (ch != last) { last = ch; lastMove = now; }
                int min = band == 0 ? AM_MIN : FM_MIN, max = band == 0 ? AM_MAX : FM_MAX;
                String f = ch < 0 ? tr(11) : Names.frequency(ch, band == 0) + " " + Names.unit(band == 0);
                status = f + "  ·  " + String.format(Locale.getDefault(), tr(12), seen.size());
                // Revenu en bas de bande après être monté : tout est parcouru
                boolean wrapped = band == 0 ? highest > AM_MIN + 100 && ch >= 0 && ch < highest - 100
                        : highest > FM_MIN + 1000 && ch >= 0 && ch < highest - 1000;
                if (ch > highest) highest = ch;
                int waitMs = band == 0 ? 2_000 : 5_000;
                // Départ : bas de bande accordé, la recherche part tout de suite (pas d'écoute sur la butée)
                if (lastSeek == started) { seek(); lastSeek = now; scanUi(a); main.postDelayed(this, POLL_MS); return; }
                if (wrapped) { finish(true, true); return; }
                if (now - lastMove > STILL_MS + waitMs || now - started > MAX_MS) { finish(false, true); return; }
                // FM : 5 s max pour capter le nom RDS : une fois le nom connu, station suivante ; AM : 2 s
                String ps = band == 0 ? null : rdsName(storage, ch);
                boolean named = lastMove > lastSeek && ps != null && now - lastMove > MIN_LISTEN_MS && now - lastSeek > MIN_LISTEN_MS;
                long need = lastMove > lastSeek ? waitMs : Math.max(waitMs, 9_500);
                if (named || now - lastMove > need && now - lastSeek > need) {
                    // La recherche s'est arrêtée ici (pas le point de départ) : une station
                    if (lastMove > lastSeek && lastSeek > started && ch >= min && ch <= max && seen.add(ch)) {
                        Stations.found(a, band, ch);
                        if (ps != null) Stations.rememberName(a, ch, ps);
                        refreshGrid(a);
                    }
                    seek(); lastSeek = now;
                }
                scanUi(a);
                main.postDelayed(this, POLL_MS);
            }
        };

        /** Nom RDS que la radio a enregistré pour cette fréquence, ou null. */
        private String rdsName(Object storage, int ch) {
            try {
                List<?> l = (List<?>) storage.getClass().getMethod("getPreScannedStationsForBand", int.class).invoke(storage, 1);
                if (l != null) for (Object o : l) {
                    if (((Number) call(o, "getChannelNumber")).intValue() != ch) continue;
                    Object rds = callQuiet(o, "getRds");
                    Object ps = rds == null ? null : callQuiet(rds, "getProgramService");
                    return ps != null && ps.toString().trim().length() >= 2 ? ps.toString().trim() : null;
                }
            } catch (Throwable ignored) {}
            return null;
        }

        private boolean command(String name) {
            Object rm = radioManager;
            if (rm == null) { Log.w(TAG, "service radio non lié"); return false; }
            try { rm.getClass().getMethod(name).invoke(rm); return true; }
            catch (Throwable t) { Log.w(TAG, name + " : " + t); return false; }
        }

        private void seek() { command("seekForward"); }

        void start() {
            if (band == 0) {
                Object storage = storage(a);
                origin = currentFmChannel(storage, 0);
                amLiveScanned.clear();
                amLastCh = -1;
                amPreBefore.clear();
                List<?> pre = preScannedAm(storage);
                if (pre != null) for (Object o : pre) {
                    Object c = callQuiet(o, "getChannelNumber");
                    if (c instanceof Number) amPreBefore.add(((Number) c).intValue());
                }
                command("cancelSeekingOrScanning");
                try {
                    Object rm = radioManager;
                    if (rm != null) rm.getClass().getMethod("openRadioBand", int.class).invoke(rm, 0);
                } catch (Throwable t) { Log.w(TAG, "openRadioBand(0) : " + t); }
                running = true;
                started = lastMove = lastSeek = android.os.SystemClock.uptimeMillis();
                last = origin;
                highest = -1;
                status = tr(11);
                Log.i(TAG, "scan AM lancé (hardware scan 20s)");
                command("scan");
                scanUi(a);
                main.postDelayed(amPoll, POLL_MS);
                return;
            }
            origin = currentFmChannel(storage(a));
            tuneAmFm(FM_MIN, false);
            running = true;
            started = lastMove = lastSeek = android.os.SystemClock.uptimeMillis();
            last = origin;
            highest = -1;
            status = tr(11);
            Log.i(TAG, "scan FM lancé");
            scanUi(a);
            main.postDelayed(poll, POLL_MS);
        }

        /** @param restore revenir à la station d'avant le scan */
        void stop(boolean restore, String why) {
            if (!running) return;
            Log.i(TAG, "scan arrêté : " + why);
            command("cancelSeekingOrScanning");
            finish(false, restore);
        }

        private void finish(boolean complete, boolean restore) {
            running = false;
            main.removeCallbacks(poll);
            main.removeCallbacks(amPoll);
            if (scan == this) scan = null;
            if (complete && (!seen.isEmpty() || band == 0)) Stations.scanComplete(a, storage(a), band, seen);
            if (restore && origin > 0) tuneAmFm(origin, band == 0);
            Log.i(TAG, "scan " + (band == 0 ? "AM" : "FM") + (complete ? " terminé : " : " arrêté : ") + seen.size() + " stations");
            if (complete) {
                int n = seen.size();
                try { n = Stations.all(a, storage(a), band).size(); } catch (Throwable ignored) {}
                showScanResult(a, band, n);
            } else scanUi(a);
            refreshGrid(a);
        }
    }

    // ── Changement de station dans l'appli : ◀ ▶ et glissé sur le lecteur ────

    /**
     * ◀ ▶ du lecteur : même liste que le volant (favoris ou toutes les stations). Appui long : recherche de la
     * station reçue suivante, comme les boutons d'origine. Remplace l'écouteur de la radio (recherche à l'appui court).
     */
    private static void hookSkipButtons(final Activity a) {
        String[][] names = {{"btn_previous", "0"}, {"btn_next", "1"}, {"btn_dab_previous", "0"}, {"btn_dab_next", "1"}};
        for (String[] n : names) {
            final View v = byName(a, n[0]);
            if (v == null || v.getTag(SKIP_TAG) != null) continue;
            v.setTag(SKIP_TAG, Boolean.TRUE);
            final boolean forward = n[1].equals("1");
            final boolean[] held = {false};
            final Runnable longPress = new Runnable() {
                @Override public void run() { held[0] = true; seekNext(a, shownBand(a), forward); }
            };
            v.setOnTouchListener(new View.OnTouchListener() {
                @Override public boolean onTouch(View view, android.view.MotionEvent e) {
                    switch (e.getActionMasked()) {
                        case android.view.MotionEvent.ACTION_DOWN:
                            held[0] = false;
                            view.setPressed(true);
                            main.postDelayed(longPress, 600);
                            break;
                        case android.view.MotionEvent.ACTION_UP:
                            view.setPressed(false);
                            main.removeCallbacks(longPress);
                            if (!held[0] && e.getX() >= 0 && e.getY() >= 0 && e.getX() <= view.getWidth() && e.getY() <= view.getHeight())
                                skip(a, forward);
                            break;
                        case android.view.MotionEvent.ACTION_CANCEL:
                            view.setPressed(false);
                            main.removeCallbacks(longPress);
                            break;
                        default:
                            break;
                    }
                    return true;
                }
            });
        }
    }
    private static final int SKIP_TAG = 0x7f7a0006;

    /** Station suivante de la liste (favoris ou toutes) ; liste vide : recherche d'origine. */
    private static void skip(Activity a, boolean forward) {
        if (scan != null) scan.stop(false, "station suivante");
        Object storage = storage(a);
        int band = shownBand(a);
        if (storage == null || band < 0) return;
        Object st = Stations.next(a, storage, band, forward);
        if (st != null) tune(st, band == 4);
        else seekNext(a, band, forward);
    }

    /** Recherche d'origine : station reçue suivante (FM / AM), station DAB+ valide suivante. */
    private static void seekNext(Activity a, int band, boolean forward) {
        if (scan != null) scan.stop(false, "recherche");
        try {
            if (band == 4) {
                Object st = call(storage(a), forward ? "getDabNextValidStation" : "getDabPreValidStation");
                if (st != null) tune(st, true);
                return;
            }
            Object rm = radioManager;
            if (rm != null) rm.getClass().getMethod(forward ? "seekForward" : "seekBackward").invoke(rm);
            main.postDelayed(tick, 1500);
        } catch (Throwable t) {
            Log.w(TAG, "recherche : " + t);
        }
    }

    /**
     * Glissé horizontal sur le lecteur : vers la gauche, station suivante ; vers la
     * droite, précédente. Les touchers passent par la fenêtre : on les observe sans gêner les vues, et un glissé
     * reconnu est annulé pour elles (pas de clic sur un bouton où le doigt s'est posé).
     */
    private static void watchSwipe(final Activity a) {
        final android.view.Window w = a.getWindow();
        final android.view.Window.Callback orig = w.getCallback();
        if (orig == null || orig instanceof SwipeWindowCallback) return;
        w.setCallback(new SwipeWindowCallback(a, orig));
    }

    /** Wrapper direct de Window.Callback (évite java.lang.reflect.Proxy sur chaque événement tactile). */
    private static final class SwipeWindowCallback implements android.view.Window.Callback {
        private final Activity a;
        private final android.view.Window.Callback orig;
        private final float[] down = new float[2];
        private final long[] downAt = {0};
        private final boolean[] tracking = {false};

        SwipeWindowCallback(Activity a, android.view.Window.Callback orig) {
            this.a = a;
            this.orig = orig;
        }

        @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) {
            boolean swiped = false;
            try { swiped = swipe(a, e, down, downAt, tracking); } catch (Throwable t) { Log.w(TAG, "glissé : " + t); }
            if (swiped) {
                android.view.MotionEvent c = android.view.MotionEvent.obtain(e);
                c.setAction(android.view.MotionEvent.ACTION_CANCEL);
                try { orig.dispatchTouchEvent(c); } finally { c.recycle(); }
                return true;
            }
            return orig.dispatchTouchEvent(e);
        }

        @Override public boolean dispatchKeyEvent(android.view.KeyEvent e) { return orig.dispatchKeyEvent(e); }
        @Override public boolean dispatchKeyShortcutEvent(android.view.KeyEvent e) { return orig.dispatchKeyShortcutEvent(e); }
        @Override public boolean dispatchTrackballEvent(android.view.MotionEvent e) { return orig.dispatchTrackballEvent(e); }
        @Override public boolean dispatchGenericMotionEvent(android.view.MotionEvent e) { return orig.dispatchGenericMotionEvent(e); }
        @Override public boolean dispatchPopulateAccessibilityEvent(android.view.accessibility.AccessibilityEvent e) { return orig.dispatchPopulateAccessibilityEvent(e); }
        @Override public View onCreatePanelView(int f) { return orig.onCreatePanelView(f); }
        @Override public boolean onCreatePanelMenu(int f, android.view.Menu m) { return orig.onCreatePanelMenu(f, m); }
        @Override public boolean onPreparePanel(int f, View v, android.view.Menu m) { return orig.onPreparePanel(f, v, m); }
        @Override public boolean onMenuOpened(int f, android.view.Menu m) { return orig.onMenuOpened(f, m); }
        @Override public boolean onMenuItemSelected(int f, android.view.MenuItem i) { return orig.onMenuItemSelected(f, i); }
        @Override public void onWindowAttributesChanged(android.view.WindowManager.LayoutParams a) { orig.onWindowAttributesChanged(a); }
        @Override public void onContentChanged() { orig.onContentChanged(); }
        @Override public void onWindowFocusChanged(boolean h) { orig.onWindowFocusChanged(h); }
        @Override public void onAttachedToWindow() { orig.onAttachedToWindow(); }
        @Override public void onDetachedFromWindow() { orig.onDetachedFromWindow(); }
        @Override public void onPanelClosed(int f, android.view.Menu m) { orig.onPanelClosed(f, m); }
        @Override public boolean onSearchRequested() { return orig.onSearchRequested(); }
        @Override public boolean onSearchRequested(android.view.SearchEvent e) { return orig.onSearchRequested(e); }
        @Override public android.view.ActionMode onWindowStartingActionMode(android.view.ActionMode.Callback c) { return orig.onWindowStartingActionMode(c); }
        @Override public android.view.ActionMode onWindowStartingActionMode(android.view.ActionMode.Callback c, int t) { return orig.onWindowStartingActionMode(c, t); }
        @Override public void onActionModeStarted(android.view.ActionMode m) { orig.onActionModeStarted(m); }
        @Override public void onActionModeFinished(android.view.ActionMode m) { orig.onActionModeFinished(m); }
        @Override public void onProvideKeyboardShortcuts(java.util.List<android.view.KeyboardShortcutGroup> data, android.view.Menu menu, int deviceId) {
            orig.onProvideKeyboardShortcuts(data, menu, deviceId);
        }
        @Override public void onPointerCaptureChanged(boolean hasCapture) { orig.onPointerCaptureChanged(hasCapture); }
    }

    private static final int[] insidePos = new int[2];

    private static boolean swipe(Activity a, android.view.MotionEvent e, float[] down, long[] downAt, boolean[] tracking) {
        switch (e.getActionMasked()) {
            case android.view.MotionEvent.ACTION_DOWN:
                lastTouch = android.os.SystemClock.uptimeMillis();
                tracking[0] = inside(byName(a, "fragment_container"), e);
                down[0] = e.getRawX(); down[1] = e.getRawY();
                downAt[0] = e.getEventTime();
                return false;
            case android.view.MotionEvent.ACTION_POINTER_DOWN:
            case android.view.MotionEvent.ACTION_CANCEL:
                tracking[0] = false;
                return false;
            case android.view.MotionEvent.ACTION_UP:
                if (!tracking[0]) return false;
                tracking[0] = false;
                float dx = e.getRawX() - down[0], dy = e.getRawY() - down[1];
                if (Math.abs(dx) < dp(a, 120) || Math.abs(dx) < 2 * Math.abs(dy) || e.getEventTime() - downAt[0] > 1200) return false;
                Log.i(TAG, "glissé : station " + (dx < 0 ? "suivante" : "précédente"));
                skip(a, dx < 0);
                return true;
            default:
                return false;
        }
    }

    private static boolean inside(View v, android.view.MotionEvent e) {
        if (v == null || !v.isShown() || v.getWidth() == 0) return false;
        v.getLocationOnScreen(insidePos);
        float x = e.getRawX(), y = e.getRawY();
        return x >= insidePos[0] && y >= insidePos[1] && x < insidePos[0] + v.getWidth() && y < insidePos[1] + v.getHeight();
    }

    // ── Volet des stations : favoris ou toutes les stations ──────────────────

    private static String scrolledFor = "";
    private static boolean scrollPending;
    private static java.lang.ref.WeakReference<View> selectedRowRef = new java.lang.ref.WeakReference<>(null);
    private static java.lang.ref.WeakReference<ScrollView> scrollRef = new java.lang.ref.WeakReference<>(null);
    /** Bande et mode affichés au dernier placement « depuis le haut » ; vidé au retour dans l'appli. */
    private static String scrolledContext = "";
    /** Jusqu'à cette heure, la liste est replacée depuis le haut à chaque image stable (mise en page qui bouge encore). */
    private static long followUntil;
    private static long lastTouch;

    /**
     * Case de la station écoutée amenée à l'écran. À l'ouverture et au changement de bande ou de mode : position
     * calculée depuis le haut et reprise à chaque image stable pendant 2,5 s (hauteurs, images DAB+ et défilement
     * de la ScrollView elle-même pouvaient laisser la liste à moitié défilée), sauf si le doigt touche l'écran.
     * Changement de station : défilement minimal, en douceur.
     */
    private static int scrollSettled;

    private static void scrollToSelected() {
        ScrollView sv = scrollRef.get();
        if (sv == null || !sv.isAttachedToWindow() || sv.getHeight() <= 0) return;
        View sel = selectedRowRef.get();
        if (sel != null && (sel.getParent() == null || ((View) sel.getParent()).getParent() != sv)) sel = null;
        int h = sv.getHeight() - sv.getPaddingTop() - sv.getPaddingBottom();
        long now = android.os.SystemClock.uptimeMillis();
        if (now < followUntil && lastTouch < followUntil - 1000) {
            scrollPending = false;
            int target = sel != null && sel.getHeight() > 0 && sel.getBottom() > h ? sel.getBottom() - h : 0;
            if (Math.abs(sv.getScrollY() - target) > 1) {
                sv.scrollTo(0, target);
                scrollSettled = 0;
                sv.postInvalidateDelayed(120);
            } else if (++scrollSettled < 2) {
                sv.postInvalidateDelayed(250);
            } else {
                followUntil = 0;
            }
            return;
        }
        if (!scrollPending || sel == null || sel.getHeight() <= 0) return;
        scrollPending = false;
        int y = sv.getScrollY();
        if (sel.getTop() < y) sv.smoothScrollTo(0, sel.getTop());
        else if (sel.getBottom() > y + h) sv.smoothScrollTo(0, sel.getBottom() - h);
    }

    private static final int GRID_STRUCT_TAG = 0x7f7a0031;
    private static final int TILE_ID_TAG = 0x7f7a0032;
    private static final int TILE_OWNS_TAG = 0x7f7a0033;
    private static final int[] dragPos = new int[2], dragScrollPos = new int[2];
    private static int dragGen;

    /**
     * Volet des stations (conteneur android:tag="rd_favs_grid") : les favoris de la bande en cours, ou toutes ses stations,
     * chacune avec son logo et son nom (Tile). Toucher une case accorde la station. Dans « Toutes », le coin de l'étoile, et
     * lui seul, ajoute ou retire le favori ; les cases des favoris n'ont pas d'étoile (elle est sur le lecteur).
     * @return true si la grille a été reconstruite (l'image attend la nouvelle mise en page)
     */
    private static boolean renderFavorites(final Activity a) throws Exception {
        if (draggingFav) { favsDirty = true; return false; }
        View root = a.getWindow().getDecorView().findViewWithTag("rd_favs_grid");
        if (!(root instanceof LinearLayout)) return false;
        LinearLayout grid = (LinearLayout) root;
        if (grid.getWidth() <= 0) { favsDirty = true; main.postDelayed(tick, 250); return false; }   // pas encore mis en page
        // Volet pas encore à sa place (Panes) : on attend sa largeur finale, sinon les colonnes changeraient aussitôt
        View favCard = byName(a, "fragment_container_card");
        if (favCard != null && favCard.getLayoutParams() != null
                && ((favCard.getLayoutParams().width > 0 && favCard.getWidth() != favCard.getLayoutParams().width)
                || (favCard.getLayoutParams().height > 0 && favCard.getHeight() != favCard.getLayoutParams().height))) {
            favsDirty = true;
            main.postDelayed(tick, 50);
            return false;
        }
        final Object storage = storage(a);
        if (storage == null) return false;
        int shown = shownBand(a);
        final int band = shown < 0 ? 1 : shown;
        final boolean dab = band == 4;
        final boolean favOnly = Stations.favOnly(a);
        // Favoris FM : une case par favori, avec la fréquence, le nom et le logo de sa station ici (Follow, MG4Radio #33)
        final List<Follow.Fm> own = band == 1 && favOnly ? Stations.fmFavorites(a, storage) : null;
        List<?> favs = own != null ? null : Stations.favorites(a, storage, band);
        List<Object> list;
        if (own != null) {
            list = new ArrayList<>(own.size());
            for (Follow.Fm f : own) list.add(Stations.station(a, f));
        } else list = favOnly ? (favs == null ? new ArrayList<Object>() : new ArrayList<Object>(favs)) : Stations.all(a, storage, band);
        // Colonnes et rangées visibles : jusqu'à 8 stations, 2 rangées de 4 grandes cases (MG4Radio #21)
        int[] shape = Grid.shape(grid.getWidth(), dp(a, Grid.TILE_DP), list.size());
        View scroll = (View) grid.getParent();
        int visible = scroll.getHeight() - scroll.getPaddingTop() - scroll.getPaddingBottom();
        long curDab = dab ? currentDabServiceId(a) : -1;
        if (dab && !hasService(list, curDab)) curDab = Stations.tileSid(storage, callQuiet(storage, "getCurrentDabStation"));
        int curFm = dab ? -1 : currentFmChannel(storage, band == 0 ? 0 : 1);
        boolean noStations = list.isEmpty() && (!favOnly || Stations.all(a, storage, band).isEmpty());
        String favSig = own != null ? "-" : signature(favs, dab);
        String structKey = band + "|" + favOnly + "|" + noStations + "|" + signature(list, dab) + "|" + favSig
                + "|" + grid.getWidth() + "x" + visible + (dab ? "|" + artStamp(a, list) : "|" + rdsStamp(a, list, own))
                + "|" + Stations.favoriteOrderStamp(a, band) + "|" + Palette.isLight();   // ordre des favoris et fond des logos
        String key = structKey + "|" + curDab + "|" + curFm;
        if (key.equals(grid.getContentDescription())) return false;   // rien n'a changé
        // Voie rapide : seule la station sélectionnée a changé (appui sur une case ou molette) → mise à jour sur place sans removeAllViews
        if (!list.isEmpty() && structKey.equals(grid.getTag(GRID_STRUCT_TAG)) && grid.getChildCount() > 0 && favOnly) {
            grid.setContentDescription(key);
            long wanted = dab ? curDab : curFm;
            View selectedRow = null;
            for (int r = 0; r < grid.getChildCount(); r++) {
                View rowView = grid.getChildAt(r);
                if (!(rowView instanceof ViewGroup)) continue;
                ViewGroup rowGroup = (ViewGroup) rowView;
                for (int c = 0; c < rowGroup.getChildCount(); c++) {
                    View cell = rowGroup.getChildAt(c);
                    if (!(cell instanceof ViewGroup) || ((ViewGroup) cell).getChildCount() == 0) continue;
                    View tv = ((ViewGroup) cell).getChildAt(0);
                    if (!(tv instanceof Tile)) continue;
                    Object tid = tv.getTag(TILE_ID_TAG);
                    boolean ownsTile = !Boolean.FALSE.equals(tv.getTag(TILE_OWNS_TAG));
                    boolean sel = tid instanceof Long && ((Long) tid).longValue() == wanted && ownsTile;
                    ((Tile) tv).setPlaying(sel);
                    if (sel) selectedRow = rowView;
                }
            }
            String now = band + ":" + curDab + ":" + curFm + ":" + favOnly;
            selectedRowRef = new java.lang.ref.WeakReference<>(selectedRow);
            if (scroll instanceof ScrollView && selectedRow != null && !now.equals(scrolledFor)) {
                scrolledFor = now;
                scrollPending = true;
                grid.invalidate();
            }
            return false;
        }
        grid.setContentDescription(key);
        grid.setTag(GRID_STRUCT_TAG, structKey);
        grid.removeAllViews();
        if (list.isEmpty()) {
            // Premier démarrage : la radio ne connaît encore aucune station, on dit où les chercher
            TextView empty = text(a, favOnly ? tr(noStations ? 15 : 6) : tr(14), 28, Skin.second);
            empty.setGravity(Gravity.CENTER);
            empty.setLineSpacing(0, 1.15f);
            empty.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_BALANCED);   // deux lignes de même longueur, pas un mot seul
            empty.setPadding(dp(a, 120), 0, dp(a, 120), 0);
            grid.addView(empty, new LinearLayout.LayoutParams(-1, Math.max(dp(a, 120), visible)));
            return true;
        }
        java.util.Set<String> favKeys = new java.util.HashSet<>();
        if (favs != null) for (Object f : favs) favKeys.add(String.valueOf(callQuiet(f, dab ? "getServiceId" : "getChannelNumber")));
        // 3 rangées visibles (min 136 dp) ou 2 grandes cases (min 150 dp) ; elles remplissent la hauteur du volet
        int gap = dp(a, 12), columns = shape[0], rows = shape[1];
        int tileH = Math.max(dp(a, rows == 2 ? 150 : 136), (visible - (rows - 1) * gap) / rows);
        Tile.Look look = rows == 2 ? Tile.Look.BIG : Tile.Look.SMALL;
        LinearLayout line = null;
        View selectedRow = null;
        final List<Long> orderKeys = new ArrayList<>(list.size());
        if (favOnly && list.size() > 1) {
            for (int i = 0; i < list.size(); i++) {
                Object o = list.get(i);
                long k = dab ? Stations.dabFavoriteOrderKey(storage, o)
                        : own != null ? (long) own.get(i).saved
                        : (long) Follow.khzOf(o);
                orderKeys.add(k);
            }
        }
        final LinearLayout gridRef = grid;
        final View scrollRefLocal = scroll;
        for (int i = 0; i < list.size(); i++) {
            final int idx = i;
            int col = i % columns;
            if (col == 0) {
                line = new LinearLayout(a);
                line.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, tileH);
                if (i > 0) rlp.topMargin = gap;
                grid.addView(line, rlp);
            }
            final Object st = list.get(i);
            final Follow.Fm mine = own == null ? null : own.get(i);
            boolean selected, logo;
            String label, freq = "", unit = "";
            Bitmap image;
            final int amCh;
            final long tileId;
            final boolean ownsTile;
            final Tile[] tileHolder = new Tile[1];
            boolean needFmAsync = false;
            int fmAsyncCh = 0, fmAsyncPi = 0;
            boolean fmAsyncOther = false;
            if (dab) {
                long id = ((Number) call(st, "getServiceId")).longValue();
                tileId = id;
                ownsTile = true;
                selected = id == curDab;
                label = Stations.dabLabel(st);
                // Logo (celui de la FM, sinon celui que la station diffuse), sinon la dernière image du diaporama, sinon ses initiales
                Stations.label(st);   // le nom relie la station à son logo FM quand son code DAB+ diffère
                Art.setAsyncTileCallback(new Art.TileReady() {
                    @Override public void onReady(Bitmap b, boolean isLogo) {
                        Tile t = tileHolder[0];
                        if (t != null && t.isAttachedToWindow() && b != null && !b.isRecycled()) {
                            t.setImage(b, isLogo);
                        }
                    }
                });
                try {
                    image = Art.forTile(a, id);
                } finally {
                    Art.setAsyncTileCallback(null);
                }
                logo = image != null && Art.isLogo(image);
                if (label.trim().isEmpty()) label = "DAB+";
                amCh = -1;
            } else {
                int ch = ((Number) call(st, "getChannelNumber")).intValue();
                tileId = ch;
                ownsTile = mine == null || Follow.owns(own, i);
                selected = ch == curFm && ownsTile;
                label = mine != null ? Stations.name(a, mine) : Stations.name(a, st);
                image = mine != null && mine.other ? null : FmLogo.forChannelCached(a, ch);
                if (image == null && mine != null && mine.pi > 0) image = FmLogo.forCodeCached(a, mine.pi);
                if (image == null && FmLogo.hasFmLogo(a, ch, mine != null ? mine.pi : 0, mine != null && mine.other)) {
                    needFmAsync = true;
                    fmAsyncCh = ch;
                    fmAsyncPi = mine != null ? mine.pi : 0;
                    fmAsyncOther = mine != null && mine.other;
                }
                logo = true;
                freq = Names.frequency(ch, ch < 30000);
                unit = Names.unit(ch < 30000);
                amCh = band == 0 ? ch : -1;
            }
            final boolean on = mine != null || favKeys.contains(String.valueOf(callQuiet(st, dab ? "getServiceId" : "getChannelNumber")));
            FrameLayout cell = new FrameLayout(a);
            String shownLabel = !dab && band == 0 && amCh > 0 && !Stations.amName(a, amCh).isEmpty() ? label : Names.pretty(label);
            final Tile tile = new Tile(a, look, image, logo, shownLabel, freq, unit, selected, !favOnly, on);
            tile.setTag(TILE_ID_TAG, tileId);
            tile.setTag(TILE_OWNS_TAG, ownsTile);
            tileHolder[0] = tile;
            if (needFmAsync) {
                FmLogo.decodeFmAsync(a, fmAsyncCh, fmAsyncPi, fmAsyncOther, new FmLogo.Ready() {
                    @Override public void onReady(Bitmap b) {
                        if (tile.isAttachedToWindow() && b != null && !b.isRecycled()) tile.setImage(b, true);
                    }
                });
            }
            tile.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (scan != null) scan.stop(false, "station choisie");
                    tune(st, dab);
                    // Favori FM : sa station est vérifiée sur cette fréquence, à l'arrivée de son code RDS (Follow)
                    Object ch = dab || band != 1 ? null : callQuiet(st, "getChannelNumber");
                    if (ch instanceof Number) Follow.aimFm(a, storage, ((Number) ch).intValue());
                }
            });
            if (favOnly && list.size() > 1) {
                tile.setOnLongClickListener(new View.OnLongClickListener() {
                    @Override public boolean onLongClick(View v) {
                        android.content.ClipData cd = android.content.ClipData.newPlainText("rd_fav", String.valueOf(idx));
                        boolean started = v.startDragAndDrop(cd, new View.DragShadowBuilder(v), Integer.valueOf(idx), 0);
                        if (started) {
                            draggingFav = true;
                            dragGen++;
                            v.setAlpha(0.35f);
                        }
                        return started;
                    }
                });
                tile.setOnDragListener(new View.OnDragListener() {
                    @Override public boolean onDrag(View v, android.view.DragEvent e) {
                        switch (e.getAction()) {
                            case android.view.DragEvent.ACTION_DRAG_STARTED:
                                return e.getLocalState() instanceof Integer;
                            case android.view.DragEvent.ACTION_DRAG_ENTERED:
                                v.setScaleX(1.04f);
                                v.setScaleY(1.04f);
                                return true;
                            case android.view.DragEvent.ACTION_DRAG_EXITED:
                                v.setScaleX(1f);
                                v.setScaleY(1f);
                                return true;
                            case android.view.DragEvent.ACTION_DRAG_LOCATION:
                                if (scrollRefLocal instanceof ScrollView) {
                                    v.getLocationOnScreen(dragPos);
                                    scrollRefLocal.getLocationOnScreen(dragScrollPos);
                                    float y = dragPos[1] + e.getY() - dragScrollPos[1];
                                    int edge = dp(a, 72);
                                    if (y < edge) ((ScrollView) scrollRefLocal).scrollBy(0, -dp(a, 12));
                                    else if (y > scrollRefLocal.getHeight() - edge) ((ScrollView) scrollRefLocal).scrollBy(0, dp(a, 12));
                                }
                                return true;
                            case android.view.DragEvent.ACTION_DROP:
                                v.setScaleX(1f);
                                v.setScaleY(1f);
                                int from = (Integer) e.getLocalState();
                                if (from != idx) {
                                    Stations.moveFavorite(a, band, orderKeys, from, idx);
                                    gridRef.setContentDescription(null);
                                    favsDirty = true;
                                }
                                return true;
                            case android.view.DragEvent.ACTION_DRAG_ENDED:
                                draggingFav = false;
                                v.setAlpha(1f);
                                v.setScaleX(1f);
                                v.setScaleY(1f);
                                if (favsDirty) {
                                    favsDirty = false;
                                    final int gen = dragGen;
                                    main.post(new Runnable() {
                                        @Override public void run() {
                                            if (gen != dragGen) return;
                                            try { renderFavorites(a); } catch (Throwable ignored) {}
                                        }
                                    });
                                }
                                return true;
                            default:
                                return false;
                        }
                    }
                });
            } else if (amCh > 0 && !favOnly) {
                tile.setOnLongClickListener(new View.OnLongClickListener() {
                    @Override public boolean onLongClick(View v) {
                        showRenameAmDialog(a, amCh);
                        return true;
                    }
                });
            }
            cell.addView(tile, new FrameLayout.LayoutParams(-1, -1));
            if (!favOnly) cell.addView(Tile.starZone(a, look, selected, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Stations.setFavorite(storage, st, band, !on);
                    refreshGrid(a);
                    main.postDelayed(tick, 600);   // la radio enregistre le favori en tâche de fond
                }
            }), Tile.starPlace(a, look));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Panes.cellWidth(grid.getWidth(), gap, columns, col), -1);
            if (col > 0) lp.leftMargin = gap;
            line.addView(cell, lp);
            if (selected) selectedRow = line;
        }
        // Station changée (◀ ▶, volant, glissé) : la case de la station écoutée vient à l'écran
        String now = band + ":" + curDab + ":" + curFm + ":" + favOnly;
        // (fait par scrollToSelected à l'image suivante, une fois la hauteur de la case posée)
        selectedRowRef = new java.lang.ref.WeakReference<>(selectedRow);
        if (scroll instanceof ScrollView) {
            scrollRef = new java.lang.ref.WeakReference<>((ScrollView) scroll);
            String context = band + ":" + favOnly;
            if (!context.equals(scrolledContext)) {
                scrolledContext = context;
                scrolledFor = now;
                scrollSettled = 0;
                followUntil = android.os.SystemClock.uptimeMillis() + 1000;
                grid.invalidate();
            } else if (selectedRow != null && !now.equals(scrolledFor)) {
                scrolledFor = now;
                scrollPending = true;
                grid.invalidate();
            }
        }
        return true;
    }

    /** Empreinte des images DAB+ des cases : redessine quand un logo arrive, qu'une image arrive ou qu'elle a 5 minutes. */
    private static String artStamp(Context c, List<?> favs) {
        StringBuilder sb = new StringBuilder();
        if (favs != null) for (Object o : favs) {
            Object id = callQuiet(o, "getServiceId");
            if (!(id instanceof Number)) continue;
            Stations.label(o);   // avant l'empreinte : le nom peut donner le logo
            sb.append(Art.tileKey(c, ((Number) id).longValue())).append(',');
        }
        return sb.toString();
    }

    /** Empreinte des noms RDS : redessine les tuiles FM quand un nom est reçu, ou quand la station d'un favori est reconnue. */
    private static String rdsStamp(Context c, List<?> list, List<Follow.Fm> own) {
        StringBuilder sb = new StringBuilder();
        if (own != null) for (Follow.Fm f : own) sb.append(Stations.name(c, f)).append(':').append(f.pi).append(f.other ? "!," : ",");
        else if (list != null) for (Object o : list) sb.append(Stations.name(c, o)).append(',');
        return sb.append(FmLogo.stamp()).toString();   // et quand un logo FM arrive
    }

    private static boolean hasService(List<?> list, long sid) {
        for (Object o : list) if (Long.valueOf(sid).equals(callQuiet(o, "getServiceId"))) return true;
        return false;
    }

    // ── Nom RDS des favoris FM ────────────────────────────────────────────────
    // La radio SAIC enregistre le nom RDS d'un favori à chaque métadonnée reçue, mais juste après un
    // changement de fréquence elle peut recevoir le nom de la station d'avant et le garder (le 104,3
    // nommé comme le 101,9). Ici, un nom RDS apparu après l'accord, sur une fréquence écoutée depuis au
    // moins 6 s, remplace le nom enregistré du favori s'il est différent.
    private static int rdsChannel = -1;
    private static long rdsTunedAt, rdsSeenAt;
    private static String rdsLastPs = "";
    private static final long RDS_SETTLE_MS = 6000;

    private static void rdsFavoriteName(Activity a) {
        try {
            Object storage = storage(a);
            if (storage == null) return;
            keepFavoriteNames(a, storage);
            if (((Number) call(storage, "getStoredRadioBand")).intValue() != 1) { rdsChannel = -1; return; }
            long now = android.os.SystemClock.uptimeMillis();
            int ch = currentFmChannel(storage);
            Object rds = callQuiet(storage, "getRadioRds");
            Object psObj = rds == null ? null : callQuiet(rds, "getProgramService");
            String ps = psObj == null ? "" : psObj.toString().trim();
            if (ch != rdsChannel) {
                // Un nom déjà différent de celui de la station d'avant compte comme reçu après l'accord
                rdsSeenAt = ps.equals(rdsLastPs) ? 0 : now;
                rdsChannel = ch; rdsTunedAt = now; rdsLastPs = ps;
                return;
            }
            if (!ps.equals(rdsLastPs)) { rdsLastPs = ps; rdsSeenAt = now; }
            // Nom reçu après l'accord (pas un reste de la station d'avant), fréquence écoutée assez longtemps
            if (ps.length() < 2 || rdsSeenAt < rdsTunedAt || rdsSeenAt == 0 || now - rdsTunedAt < RDS_SETTLE_MS) return;
            // Seulement un nom que le tuner a donné pour cette fréquence : celui de la station d'avant, arrivé en
            // retard, restait sinon sur le favori (100.3, NRJ, nommé « EUROPE 2 »)
            if (!FmLogo.heardFor(ch, ps)) return;
            Method forBand = storage.getClass().getMethod("getFavoriteForBand", int.class);
            List<?> favs = (List<?>) forBand.invoke(storage, 1);
            if (favs == null) return;
            Object mine = null;
            for (Object f : favs) {
                Object c = callQuiet(f, "getChannelNumber");
                if (!(c instanceof Number)) continue;
                if (((Number) c).intValue() == ch) { mine = f; continue; }
                // Nom déjà porté par un autre favori : sans doute un reste de cette station, on n'y touche pas
                Object r = callQuiet(f, "getRds");
                Object p = r == null ? null : callQuiet(r, "getProgramService");
                if (p != null && ps.equalsIgnoreCase(p.toString().trim())) return;
            }
            // Dans une autre ville, cette fréquence peut porter une autre station : le favori garde le nom de la sienne
            if (mine != null && Follow.foreign(a, mine)) return;
            for (Object f : mine == null ? java.util.Collections.emptyList() : java.util.Collections.singletonList(mine)) {
                Object old = callQuiet(f, "getRds");
                Object oldPs = old == null ? null : callQuiet(old, "getProgramService");
                if (oldPs != null && ps.equals(oldPs.toString().trim())) return;
                // Nom effacé par la radio, et déjà gardé : affiché tel quel, rien à réécrire
                if ((oldPs == null || oldPs.toString().trim().isEmpty())
                        && ps.equals(a.getSharedPreferences("radio_dash", Context.MODE_PRIVATE).getString(NAME_KEY + ch, ""))) return;
                Class<?> rs = Class.forName("com.android.car.radio.service.RadioStation");
                Class<?> rdsCls = Class.forName("com.android.car.radio.service.RadioRds");
                // Objet RDS à nous : celui de la radio change pendant l'écriture en tâche de fond
                Object own = rdsCls.getConstructor(String.class, String.class, String.class).newInstance(ps, null, null);
                Object station = rs.getConstructor(int.class, int.class, int.class, rdsCls).newInstance(ch, 0, 1, own);
                storage.getClass().getMethod("storeFavorite", rs).invoke(storage, station);
                a.getSharedPreferences("radio_dash", Context.MODE_PRIVATE).edit().putString(NAME_KEY + ch, ps).apply();
                Log.i(TAG, "favori " + ch + " : nom RDS « " + oldPs + " » remplacé par « " + ps + " »");
                return;
            }
        } catch (Throwable t) {
            Log.w(TAG, "nom RDS du favori : " + t);
        }
    }

    /**
     * À chaque nouvelle liste de stations (balayage de fond), la radio SAIC réécrit le nom de tous les favoris FM
     * d'après cette liste (RadioStorage.updateFavoriteStationNameForFM) : un favori absent de la liste, ou listé sans
     * RDS, perd son nom. On garde ici le dernier nom connu de chaque fréquence, et les cases l'affichent quand la
     * radio n'en a plus (Stations.name). On ne le réécrit plus dans la base : la radio l'effaçait aussitôt, soit une
     * écriture toutes les 40 s environ.
     */
    private static void keepFavoriteNames(Activity a, Object storage) {
        try {
            List<?> favs = (List<?>) storage.getClass().getMethod("getFavoriteForBand", int.class).invoke(storage, 1);
            if (favs == null || favs.isEmpty()) return;
            for (Object f : favs) {
                Object c = callQuiet(f, "getChannelNumber");
                if (!(c instanceof Number)) continue;
                Object r = callQuiet(f, "getRds");
                Object p = r == null ? null : callQuiet(r, "getProgramService");
                if (p != null) Stations.rememberName(a, ((Number) c).intValue(), p.toString());
            }
        } catch (Throwable t) {
            Log.w(TAG, "noms des favoris : " + t);
        }
    }
    private static final String NAME_KEY = "rd_fm_name_";

    /** Accord direct depuis la molette de fréquence : bande 0 = AM, 1 = FM. */
    private static void tuneAmFm(int khz, boolean am) {
        try {
            Class<?> rs = Class.forName("com.android.car.radio.service.RadioStation");
            Class<?> rds = Class.forName("com.android.car.radio.service.RadioRds");
            Object station = rs.getConstructor(int.class, int.class, int.class, rds).newInstance(khz, 0, am ? 0 : 1, null);
            tune(station, false);
        } catch (Throwable t) {
            Log.w(TAG, "accord " + (am ? "AM " : "FM ") + khz + " : " + t);
        }
    }

    private static String signature(List<?> favs, boolean dab) {
        if (favs == null) return "-";
        StringBuilder sb = new StringBuilder();
        for (Object o : favs) {
            Object id = callQuiet(o, dab ? "getServiceId" : "getChannelNumber");
            sb.append(id).append(',');
        }
        return sb.toString();
    }

    private static volatile Method cachedDabTune, cachedFmTune;

    private static void tune(Object station, boolean dab) {
        try {
            if (current != null) BottomRow.cancelTuner(current);
            Object rm = radioManager;
            if (rm == null) { Log.w(TAG, "service radio non lié"); return; }
            Method tm = dab ? cachedDabTune : cachedFmTune;
            if (tm == null || !tm.getDeclaringClass().isInstance(rm)) {
                for (Method m : rm.getClass().getMethods()) {
                    if (m.getName().equals(dab ? "dabTune" : "tune") && m.getParameterTypes().length == 1) {
                        tm = m;
                        if (dab) cachedDabTune = m; else cachedFmTune = m;
                        break;
                    }
                }
            }
            if (tm != null) {
                tm.invoke(rm, station);
                Log.i(TAG, "favori accordé (" + (dab ? "DAB" : "FM") + ")");
            }
            if (current != null) {
                favsDirty = true;
                main.postDelayed(new Runnable() {
                    @Override public void run() {
                        if (current != null && resumed) {
                            favsDirty = true;
                            current.getWindow().getDecorView().invalidate();
                        }
                    }
                }, 150);
            }
        } catch (Throwable t) {
            Log.w(TAG, "accord favori : " + t);
        }
    }

    /** Liaison au service radio (IRadioManager) pour accorder une station depuis une tuile. */
    private static void bindRadioService(Activity a) {
        if (radioManager != null) return;
        Intent i = new Intent("com.saicmotor.IRadioService").setPackage(a.getPackageName());
        a.getApplicationContext().bindService(i, new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName name, IBinder binder) {
                try {
                    Class<?> stub = Class.forName("com.android.car.radio.service.IRadioManager$Stub");
                    radioManager = stub.getMethod("asInterface", IBinder.class).invoke(null, binder);
                } catch (Throwable t) {
                    Log.w(TAG, "IRadioManager : " + t);
                }
            }
            @Override public void onServiceDisconnected(ComponentName name) { radioManager = null; }
        }, Context.BIND_AUTO_CREATE);
    }

    // ── Données radio ────────────────────────────────────────────────────────

    private static Object storage(Context c) {
        try {
            Class<?> cls = Reflect.cls("com.saicmotor.radio.model.RadioStorage");
            Method m = Reflect.method(cls, "getInstance", Context.class);
            return m == null ? null : m.invoke(null, c.getApplicationContext());
        } catch (Throwable t) {
            return null;
        }
    }

    private static long currentDabServiceId(Context c) {
        try {
            Object st = call(storage(c), "getCurrentDabStation");
            return st == null ? -1 : ((Number) call(st, "getServiceId")).longValue();
        } catch (Throwable t) {
            return -1;
        }
    }

    /** Fréquence en cours de la bande FM ou AM affichée (kHz). La radio la garde par bande : 0 = AM, 1 = FM. */
    private static int currentFmChannel(Object storage, int band) {
        if (storage == null) return -1;
        try {
            Method m = storedChannelMethod;
            if (m == null || !m.getDeclaringClass().isInstance(storage)) {
                m = storage.getClass().getMethod("getStoredRadioChannel", int.class);
                storedChannelMethod = m;
            }
            return ((Number) m.invoke(storage, band)).intValue();
        } catch (Throwable t) {
            return -1;
        }
    }
    private static volatile Method storedChannelMethod;
    private static int currentFmChannel(Object storage) {
        Object ch = callQuiet(storage, "getStoredRadioChannel");
        if (ch instanceof Number) return ((Number) ch).intValue();
        try {
            int band = 1;
            try { band = ((Number) call(storage, "getStoredRadioBand")).intValue() == 0 ? 0 : 1; } catch (Throwable ignored) {}
            Method m = storage.getClass().getMethod("getStoredRadioChannel", int.class);
            return ((Number) m.invoke(storage, band)).intValue();
        } catch (Throwable t) {
            return -1;
        }
    }

    // ── Outils ───────────────────────────────────────────────────────────────

    /**
     * Vue de la radio par le nom de son id. getIdentifier cherche le nom dans la table des ressources à chaque appel ;
     * il est appelé une vingtaine de fois par image dans watchSquare, d'où l'id gardé en cache (il ne change pas).
     */
    private static View byName(Activity a, String name) {
        int id = idOf(a, name);
        return id == 0 ? null : a.findViewById(id);
    }

    /** Même chose sous root seulement (le lecteur, sans la liste DAB+ d'origine posée à côté). */
    static View byName(View root, Activity a, String name) {
        int id = idOf(a, name);
        return id == 0 ? null : root.findViewById(id);
    }

    /** Id de la radio par son nom (0 si la radio ne l'a pas), gardé en cache. */
    private static int idOf(Activity a, String name) {
        return Reflect.id(a, name, "id");
    }

    /** Méthode sans argument de la radio, par réflexion ; la recherche (getMethod) est gardée en cache, appelée à chaque image. */
    private static Object call(Object target, String name) throws Exception {
        Method m = Reflect.method(target.getClass(), name);
        if (m == null) throw new NoSuchMethodException(name);
        return m.invoke(target);
    }

    private static Object callQuiet(Object target, String name) {
        return Reflect.call(target, name);
    }

    private static GradientDrawable panel(Context c, int fill, int radiusDp, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        if (stroke != Color.TRANSPARENT) g.setStroke(1, stroke);
        return g;
    }

    private static TextView text(Context c, String s, int sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        return t;
    }

    private static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }
}
