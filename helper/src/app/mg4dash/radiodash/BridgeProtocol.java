package app.mg4dash.radiodash;

/**
 * Contrat entre Radio Dash et le pont radio (bridge/service : appli au nom du service radio d'origine des SWI68 et SWI133,
 * com.saicmotor.service.radio, qui répond à l'accueil, à la barre système et au combiné d'origine en passant tout à
 * Radio Dash). Les deux côtés compilent ce même fichier : un changement ici change les deux.
 *
 * Transport : Binder à la main (pas d'AIDL), arguments en Bundle pour que les deux côtés puissent évoluer sans casser
 * l'autre (une clé inconnue est ignorée, une clé absente prend sa valeur par défaut). Le pont relie le service
 * {@link #SERVICE_CLASS} de Radio Dash ; Radio Dash n'accepte que les appelants signés de la même clé.
 *
 * Valeurs reprises du SDK radio SAIC (com.saicmotor.sdk.radio.bean) : type AM 1, FM 2, favoris 3, DAB 4 ;
 * état chargement 0, lecture 1, arrêt 2.
 */
public final class BridgeProtocol {
    private BridgeProtocol() {}

    public static final String DASH_PACKAGE = "com.saicmotor.radio";
    /** Écran de Radio Dash, ouvert par le pont (startRadioActivity) et par le raccourci. */
    public static final String MAIN_ACTIVITY = "com.saicmotor.radio.view.RadioMainActivity";
    public static final String SERVICE_CLASS = "app.mg4dash.radiodash.BridgeService";
    public static final String DESCRIPTOR = "app.mg4dash.radiodash.Bridge";
    public static final String EVENTS_DESCRIPTOR = "app.mg4dash.radiodash.BridgeEvents";
    /** Monte quand un appel ou un événement change de sens ; un ajout de clé ne le change pas. */
    public static final int VERSION = 1;

    // Appels du pont vers Radio Dash (codes de transaction)
    /** Entrée : int version du pont, IBinder des événements (peut être nul). Sortie : int version de Radio Dash. */
    public static final int HELLO = 1;
    /** Sortie : Bundle de la station en cours (clés ci-dessous), avec {@link #SOURCE} et {@link #ANNOUNCEMENT}. */
    public static final int STATE = 2;
    /** Sortie : Bundle de la dernière station écoutée, jamais vide (la première de la liste FM au pire). */
    public static final int LAST = 3;
    /** Entrée : int type. Sortie : liste typée de Bundle (une station chacun), vide si rien. */
    public static final int LIST = 4;
    /** Sortie : int 1 puis le Bitmap du logo affiché par Radio Dash, ou int 0. */
    public static final int LOGO = 5;
    /** Entrée : String nom de commande, Bundle arguments. Sortie : Bundle résultat (clé {@link #OK}). */
    public static final int COMMAND = 6;
    /**
     * Logo d'une case (MG4Dash radio intégrée) : entrée int band (0 AM, 1 FM, 4 DAB), int khz (passer 0 si otherCity=true),
     * long sid, int pi ; sortie int 1, int isLogo (1 logo / 0 pochette), Bitmap (≤ 256 px), ou int 0 si absent.
     */
    public static final int TILE_LOGO = 7;

    /** Événement de Radio Dash vers le pont (sens unique) : String nom, Bundle arguments. */
    public static final int EVENT = 1;

    // Types et états (SDK SAIC + listes complètes/favoris pour MG4Dash intégré)
    public static final int TYPE_AM = 1, TYPE_FM = 2, TYPE_COLLECTION = 3, TYPE_DAB = 4;
    public static final int TYPE_AM_ALL = 11, TYPE_FM_ALL = 12, TYPE_DAB_ALL = 14;
    public static final int TYPE_AM_FAVS = 21, TYPE_FM_FAVS = 22, TYPE_DAB_FAVS = 24;
    public static final int STATE_LOADING = 0, STATE_PLAYING = 1, STATE_STOPPED = 2;

    // Clés d'une station
    public static final String TYPE = "type";
    public static final String BAND = "band";
    public static final String KHZ = "khz";
    public static final String NAME = "name";
    public static final String RT = "rt";
    public static final String STATE_KEY = "state";
    /** DAB : SId (long), EId, SCIdS, index de fréquence, nom de l'ensemble. */
    public static final String SID = "sid";
    public static final String EID = "eid";
    public static final String SCIDS = "scids";
    public static final String INDEX = "index";
    public static final String ENSEMBLE = "ensemble";
    public static final String FAVORITE = "favorite";
    public static final String PI = "pi";
    public static final String LOGO_KEY = "logoKey";
    public static final String ORDER_KEY = "orderKey";
    public static final String OTHER_CITY = "otherCity";
    public static final String ART_IS_LOGO = "artIsLogo";
    public static final String FAV_ONLY = "favOnly";
    public static final String SCANNING = "scanning";
    public static final String SIGNAL_STATE = "signalState";
    public static final String SIGNAL_BARS = "signalBars";
    public static final String BANDS = "bands";
    /** Radio Dash est la source audio de la voiture (elle a le focus, ou l'avait avant une coupure passagère). */
    public static final String SOURCE = "source";
    /** Une annonce (trafic FM ou DAB) passe dans Radio Dash. */
    public static final String ANNOUNCEMENT = "announcement";
    /** La voiture a un tuner DAB (hasDabModule du SDK SWI133) ; vrai si la clé manque. */
    public static final String DAB_MODULE = "dabModule";

    // Commandes
    public static final String CMD_NEXT = "next";
    public static final String CMD_PREVIOUS = "previous";
    /** Arguments : {@link #TYPE}, {@link #KHZ}. */
    public static final String CMD_TUNE = "tune";
    /** Arguments : {@link #INDEX}, {@link #SID}, {@link #EID}, {@link #SCIDS}. */
    public static final String CMD_TUNE_DAB = "tuneDab";
    public static final String CMD_PLAY = "play";
    public static final String CMD_PAUSE = "pause";
    /** Lecture si arrêtée, pause sinon (touche OK du volant). */
    public static final String CMD_TOGGLE = "toggle";
    /** Recherche de la station suivante (argument {@link #FORWARD}), appui long du volant. */
    public static final String CMD_SEEK = "seek";
    public static final String CMD_STOP_ANNOUNCEMENT = "stopAnnouncement";
    /**
     * Le pont passe en mode neutre (argument {@link #TEXT} : la raison). Radio Dash retire alors sa mise à jour (retour
     * au service d'origine) et propose de redémarrer l'écran.
     */
    public static final String CMD_NEUTRAL = "neutral";
    /** Commandes étendues pour la page Radio intégrée dans MG4Dash. */
    public static final String CMD_SET_BAND = "setBand";
    public static final String CMD_TOGGLE_FAVORITE = "toggleFavorite";
    public static final String CMD_SET_FAV_ONLY = "setFavOnly";
    public static final String CMD_REORDER_FAVORITES = "reorderFavorites";
    public static final String CMD_SCAN = "scan";
    public static final String CMD_STEP = "step";
    public static final String CMD_SET_AM_NAME = "setAmName";
    public static final String CMD_VIEWING = "viewing";
    public static final String CMD_RDS_GET = "rdsGet";
    public static final String CMD_RDS_SET = "rdsSet";
    public static final String FORWARD = "forward";
    public static final String TEXT = "text";
    public static final String OK = "ok";
    public static final String ORDER_KEYS = "orderKeys";
    public static final String STOP = "stop";
    public static final String ACTIVE = "active";
    public static final String KEY = "key";
    public static final String VALUE = "value";

    // Événements
    /** Arguments : la station en cours (mêmes clés que {@link #STATE}). */
    public static final String EV_STATION = "station";
    /** Argument : {@link #TYPE} de la liste qui a changé. */
    public static final String EV_LIST = "list";
    /** Le logo a changé : le pont le relit par {@link #LOGO}. */
    public static final String EV_LOGO = "logo";
}
