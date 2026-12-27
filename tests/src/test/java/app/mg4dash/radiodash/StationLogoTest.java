package app.mg4dash.radiodash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.android.car.radio.service.RadioDabStation;
import com.android.car.radio.service.RadioStation;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;

/**
 * Logo d'une station DAB+ dont le code n'est pas celui de la FM : trouvé par le nom. Signalé par le propriétaire le 22/12/2026 :
 * pas de logo pour NRJ, dont le nom FM arrivait abîmé (relevé du 12/12/2026).
 */
public class StationLogoTest {
    private static final int NRJ = 0xF220, CHERIE = 0xF224, NOVA = 0xF2B0, ICI = 0xF20A, EUROPE2 = 0xF2E2;
    /** Codes DAB+ : le vrai pour NRJ PARIS, inventés pour les autres. */
    private static final int NRJ_DAB = 0xF2A1, NRJ_PARIS = 0xFEEA, NOVA_DAB = 0xF2A2, CHERIE_DAB = 0xF2A6, ICI_PARIS = 0xF2A3, EUROPE1_DAB = 0xF2A4;

    @Rule public final TemporaryFolder folder = new TemporaryFolder();
    private FakeCar car;
    private final FakeCar.City paris = new FakeCar.City().fm(100300, NRJ).fm(91300, NOVA).fm(107100, ICI).fm(103500, EUROPE2)
            .dab("NRJ", NRJ_DAB, 0xF043, 6, "Métropolitain 1").dab("NOVA", NOVA_DAB, 0xF043, 6, "Métropolitain 1")
            .dab("CHERIE FM", CHERIE_DAB, 0xF043, 6, "Métropolitain 1")
            .dab("EUROPE 1", EUROPE1_DAB, 0xF043, 6, "Métropolitain 1")
            .dab("NRJ PARIS", NRJ_PARIS, 0xF00E, 4, "PARIS 6A").dab("ICI PARIS", ICI_PARIS, 0xF00E, 4, "PARIS 6A");

    @Before public void setUp() {
        car = new FakeCar(folder.getRoot());
        car.here = paris;
        for (RadioDabStation st : paris.dab) Stations.label(st);
    }

    @After public void tearDown() { car.close(); }

    private File file(String name) {
        File d = new File(folder.getRoot(), "fm_logos");
        assertTrue(d.isDirectory() || d.mkdirs());
        return new File(d, name);
    }

    /** Ce logo est arrivé de la collection. */
    private void logo(int code) throws Exception {
        assertTrue(file(String.format("FR_%04X.png", code)).createNewFile());
        ((java.util.concurrent.atomic.AtomicInteger) Statics.get(FmLogo.class, "stamp")).incrementAndGet();
    }

    private String tile(int sid) { return Art.tileKey(car.app, sid); }

    /** Écoute en FM : le tuner donne ce nom, une seule fois, et rien d'autre pendant ce temps. */
    private void fm(int khz, int code, String name, int seconds) {
        car.names.put(code, name);
        car.rds(khz, code);
        car.run(seconds);
    }

    // ── Noms FM ──

    /** NRJ le 12/12/2026 : son nom, puis « HQJ » 7 s et « J J » 72 s quand la réception faiblit. */
    @Test public void aGarbledNameNeverReplacesTheRightOne() {
        car.list();   // liste du tuner : NRJ y est
        car.names.put(NRJ, "NRJ");
        car.radio.tune(RadioStation.fm(100300));
        car.run(10);
        assertEquals("celui d'une station DAB+ est pris tout de suite", "NRJ", FmLogo.nameOf(car.app, NRJ));
        fm(100300, NRJ, "HQJ", 7);
        fm(100300, NRJ, "J J", 72);
        fm(100300, NRJ, "HQJ X", 600);
        fm(100300, NRJ, ".bJ", 5);
        assertEquals("NRJ", FmLogo.nameOf(car.app, NRJ));
        car.off(60);
        assertEquals("gardé voiture éteinte", "NRJ", FmLogo.nameOf(car.app, NRJ));
    }

    /** Réception faible dès le début : le nom abîmé est gardé faute de mieux, le vrai prend sa place dès qu'il arrive. */
    @Test public void theRightNameTakesThePlaceOfAGarbledOne() {
        car.list();
        car.names.put(NOVA, "NJVA");
        car.radio.tune(RadioStation.fm(91300));
        car.run(20);
        assertEquals("", FmLogo.nameOf(car.app, NOVA));
        car.run(40);
        assertEquals("NJVA", FmLogo.nameOf(car.app, NOVA));
        fm(91300, NOVA, "NOVA", 3);
        assertEquals("NOVA", FmLogo.nameOf(car.app, NOVA));
    }

    /** Nom qui défile (Radio Classique) : aucun de ses mots ne dure, aucun n'est pris pour le nom de la station. */
    @Test public void aScrollingNameIsNotKept() {
        car.radio.tune(RadioStation.fm(91300));
        car.run(5);
        for (int i = 0; i < 40; i++) fm(91300, NOVA, Arrays.asList("ICI", "NRJ MIX", "MOZART", "CONCERTO").get(i % 4), 8);
        assertEquals("", FmLogo.nameOf(car.app, NOVA));
    }

    /** Nom d'une station DAB+ gardé à tort : un autre doit être reçu deux fois pour le remplacer. */
    @Test public void aWrongStationNameIsCorrected() throws Exception {
        Files.write(file("names").toPath(), "FR_F2B0=NRJ\n".getBytes(StandardCharsets.UTF_8));
        car.list();
        car.radio.tune(RadioStation.fm(91300));
        car.run(5);
        fm(91300, NOVA, "NOVA", 40);
        assertEquals("NRJ", FmLogo.nameOf(car.app, NOVA));
        fm(91300, NOVA, "NOVA", 1);
        assertEquals("NOVA", FmLogo.nameOf(car.app, NOVA));
    }

    /** Changement de fréquence : le nom de la station d'avant revient avec le code de la nouvelle. */
    @Test public void theNameOfThePreviousStationIsALeftover() {
        car.list();
        car.names.put(NRJ, "NRJ");
        car.names.put(NOVA, "NRJ");
        car.radio.tune(RadioStation.fm(100300));
        car.run(20);
        car.radio.tune(RadioStation.fm(91300));
        car.run(60);
        assertEquals("", FmLogo.nameOf(car.app, NOVA));
        fm(91300, NOVA, "NOVA", 1);
        assertEquals("NOVA", FmLogo.nameOf(car.app, NOVA));
    }

    /** En DAB+, le tuner relève les stations FM avec leur nom : les liens se font sans rien écouter en FM. */
    @Test public void namesAreLearnedWhileListeningToTheDab() throws Exception {
        car.names.put(NOVA, "NOVA");
        car.names.put(ICI, "ICI");
        car.storage.channel = 100300;
        car.radio.dabTune(paris.dab.get(5));   // ICI PARIS
        car.run(120);
        assertEquals("NOVA", FmLogo.nameOf(car.app, NOVA));
        assertEquals("ICI", FmLogo.nameOf(car.app, ICI));
        assertEquals("la dernière fréquence FM porte alors le code et le nom de la station DAB+", "", FmLogo.nameOf(car.app, ICI_PARIS));
        long written = file("names").lastModified();
        assertTrue(written > 0 && file("names").setLastModified(1_000));
        car.run(60 * 60);
        assertEquals("rien de nouveau : rien d'écrit", 1_000, file("names").lastModified());
    }

    // ── Logos ──

    @Test public void theLogoOfTheFmStationOfTheSameName() throws Exception {
        car.names.put(NOVA, "NOVA");
        car.list();
        logo(NRJ);
        logo(CHERIE);
        assertEquals("jamais écoutée en FM", "F", tile(NRJ_DAB));
        assertEquals("jamais écoutée en FM", "F", tile(CHERIE_DAB));
        assertEquals("code FM de NOVA pas encore connu", Arrays.asList("FR_F2A2"), FmLogo.wanted(car.app, "FR", NOVA_DAB, true));
        car.radio.tune(RadioStation.fm(91300));
        car.run(10);
        assertEquals(Arrays.asList("FR_F2A2", "FR_F2B0"), FmLogo.wanted(car.app, "FR", NOVA_DAB, true));
        logo(NOVA);
        assertEquals("F", tile(NOVA_DAB));
        assertEquals("-", tile(EUROPE1_DAB));
    }

    /** Fichier d'une version d'avant : NRJ y a perdu son nom, ou porte celui d'une autre. */
    @Test public void namesLostByOlderVersionsDoNotMatter() throws Exception {
        for (String had : new String[] {"", "HQJ", "EUROPE 1"}) {
            Files.write(file("names").toPath(), ("FR_F220=" + had + "\nFR_F2E2=EUROPE 2\n").getBytes(StandardCharsets.UTF_8));
            FmLogo.reset();
            for (RadioDabStation st : paris.dab) Stations.label(st);
            file("FR_F220.png").delete();
            logo(NRJ);
            assertEquals(had, "F", tile(NRJ_DAB));
            assertEquals(had, "-", tile(EUROPE1_DAB));
        }
    }

    /** Demande du propriétaire (22/12/2026) : le logo régional s'il y en a un, sinon celui du réseau. */
    @Test public void aCityVersionTakesTheLogoOfItsNetwork() throws Exception {
        assertEquals("-", tile(NRJ_PARIS));
        logo(NRJ);
        assertEquals("celui de NRJ", "N", tile(NRJ_PARIS));
        logo(NRJ_PARIS);
        assertEquals("le sien", "F", tile(NRJ_PARIS));
        car.names.put(ICI, "ICI");
        car.list();
        car.radio.tune(RadioStation.fm(107100));
        car.run(40);
        logo(ICI);
        assertEquals("N", tile(ICI_PARIS));
    }

    @Test public void logosAreAskedInTheSameOrder() {
        assertEquals("jamais celui du réseau tant que la station en diffuse un", Arrays.asList("FR_FEEA"), FmLogo.wanted(car.app, "FR", NRJ_PARIS, false));
        assertEquals(Arrays.asList("FR_FEEA", "FR_F220"), FmLogo.wanted(car.app, "FR", NRJ_PARIS, true));
        assertEquals(Arrays.asList("FR_F2A1", "FR_F220"), FmLogo.wanted(car.app, "FR", NRJ_DAB, true));
        assertEquals("station jamais vue", Arrays.asList("FR_F2A9"), FmLogo.wanted(car.app, "FR", 0xF2A9, true));
    }

    /** Les codes relevés ne valent qu'en France. */
    @Test public void measuredCodesAreFrench() throws Exception {
        car.app.country = "de";
        logo(NRJ);
        assertEquals("-", tile(NRJ_DAB));
        assertEquals(Arrays.asList("DE_F2A1"), FmLogo.wanted(car.app, "DE", NRJ_DAB, true));
    }

    // ── Bascule vers la FM ──

    @Test public void theFmFrequencyOfACityVersion() {
        car.names.put(ICI, "ICI");
        car.list();
        car.scanFm();
        assertEquals("ICI", FmLogo.nameOf(car.app, ICI));
        assertEquals(100300, FmLogo.fmKhz(car.app, NRJ_PARIS, "NRJ PARIS", "PARIS 6A", 0));
        assertEquals(100300, FmLogo.fmKhz(car.app, NRJ_DAB, "NRJ", "Métropolitain 1", 0));
        assertEquals("une ville que rien ne confirme", 0, FmLogo.fmKhz(car.app, 0xF2A8, "NRJ LYON", "Mux 12", 0));
        assertEquals("ICI Paris n'est pas n'importe quelle ICI", 0, FmLogo.fmKhz(car.app, ICI_PARIS, "ICI PARIS", "PARIS 6A", 0));
    }
}
