package app.mg4dash.radiodash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.content.ContextWrapper;
import android.graphics.Bitmap;
import android.util.LruCache;

import com.android.car.radio.service.RadioDabStation;
import com.saicmotor.radio.model.RadioStorage;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import javax.imageio.ImageIO;

/**
 * Image d'une station DAB+ donnée à MG4Dash (demande du propriétaire, 22/12/2026) : au changement de station, le logo tout de suite,
 * comme si c'était la pochette ; puis l'image de la station dès qu'elle arrive. Marqué « logo » comme en FM, il passait
 * en petit en haut à droite de la carte, puis en grand dès que le texte de la station arrivait (même image, sans marque).
 */
public class DabCoverTest {
    private static final int VIRGIN = 0xF835, NOVA = 0xF2B0, ORIGINAL = 0xFF12161F, RED = 0xFFE30613, WHITE = 0xFFFFFFFF, BLACK = 0xFF000000;

    @Rule public final TemporaryFolder folder = new TemporaryFolder();
    private FakeCar car;
    private Session session;
    private final RadioDabStation virgin = station("VIRGIN RADIO", VIRGIN), nova = station("NOVA", NOVA);

    private static RadioDabStation station(String name, int sid) { return new RadioDabStation(0, name, sid, "Métropolitain 1", 0xF043, 6, 0, 6); }

    /** RadioMBService : ses trois envois d'une image DAB+ (mêmes noms, mêmes appels que dans le smali), et ce qu'il publie. */
    public static final class Session extends ContextWrapper {
        RadioDabStation mRadioDabStation;
        Bitmap mBitmap;
        final List<Bitmap> published = new ArrayList<>();
        Session(FakeCar car) { super(car.app); }
        void toSetSessionMetadataDabTitle(RadioDabStation st) { mRadioDabStation = st; published.add(mBitmap = Art.current(this, st)); }
        void toSetSessionMetadataDabBitmap(RadioDabStation st, Bitmap b) { mRadioDabStation = st; published.add(mBitmap = Art.session(this, st, b)); }
        /** Texte de la station (DLS) reçu : le code d'origine republie la dernière image choisie, telle quelle. */
        void setSessionMetadataDabArtist() { published.add(mBitmap); }
        Bitmap last() { return published.get(published.size() - 1); }
    }

    @Before public void setUp() throws Exception {
        car = new FakeCar(folder.getRoot());
        session = new Session(car);
        @SuppressWarnings("unchecked") LruCache<String, Bitmap> memory = (LruCache<String, Bitmap>) Statics.get(Class.forName("app.mg4dash.radiodash.FmLogo$Run"), "memory");
        for (String k : memory.snapshot().keySet()) memory.remove(k);   // logos des autres tests
        for (String f : new String[] {"liveSid", "liveAt"}) Statics.set(Art.class, f, f.equals("liveSid") ? -1L : 0L);
        Statics.set(Art.class, "liveBitmap", null);
        Statics.set(Art.class, "logoOut", false);
    }

    @After public void tearDown() { Palette.apply(null); car.close(); }

    /** Une image du diaporama arrive du tuner pour la station écoutée. */
    private Bitmap slideshow(RadioDabStation st, int color) {
        Bitmap b = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888);
        b.eraseColor(color);
        Art.live(b);
        session.toSetSessionMetadataDabBitmap(st, b);
        return b;
    }

    private void logo(int code, Bitmap b) throws IOException {
        File d = new File(folder.getRoot(), "fm_logos");
        assertTrue(d.isDirectory() || d.mkdirs());
        Files.write(new File(d, String.format("FR_%04X.png", code)).toPath(), png(b));
    }

    private static byte[] png(Bitmap b) throws IOException {
        BufferedImage i = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_ARGB);
        i.setRGB(0, 0, b.getWidth(), b.getHeight(), b.pixels(), 0, b.getWidth());
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        ImageIO.write(i, "png", o);
        return o.toByteArray();
    }

    /** Logo large (deux mots séparés par un vide au centre) dans son carré transparent, comme la collection en donne. */
    private static Bitmap wide(int color) {
        int[] px = new int[320 * 320];
        for (int y = 110; y < 210; y++) for (int x = 10; x < 310; x++) if (Math.abs(x - 160) > 20 && (x / 12) % 2 == 0) px[y * 320 + x] = color;
        return Bitmap.of(px, 320);
    }

    private static void assertShownWhole(String what, Bitmap b) {
        assertFalse(what + " : écarté comme vignette vide", DashCard.dropped(b));
        assertFalse(what + " : écarté comme image noire", DashCard.allBlack(b));
        assertEquals(what + " : bandes retirées", 0, DashCard.cropped(b));
    }

    // ── Changement de station ──

    @Test public void theLogoComesAtOnceAsACover() throws Exception {
        logo(VIRGIN, wide(RED));
        session.toSetSessionMetadataDabTitle(virgin);
        Bitmap b = session.last();
        assertEquals(320, b.getWidth());
        assertEquals(320, b.getHeight());
        for (int c : b.pixels()) assertEquals("opaque partout", 0xFF, c >>> 24);
        assertEquals("fond du thème", ORIGINAL, b.getPixel(3, 160));
        assertEquals("le logo lui-même", RED, b.getPixel(26, 160));
        assertShownWhole("logo", b);
        // Le texte de la station arrive juste après : la même image, rien ne bouge sur la carte
        session.setSessionMetadataDabArtist();
        assertSame(b, session.last());
        // La radio renvoie la même station (image en cache, rien) : la même image, pas une copie de plus
        session.toSetSessionMetadataDabBitmap(virgin, null);
        assertSame(b, session.last());
        session.toSetSessionMetadataDabBitmap(virgin, b);
        assertSame(b, session.last());
        // Les cases et le lecteur gardent le logo d'origine, transparent
        assertNotSame(b, Art.forTile(car.app, VIRGIN));
        assertTrue(Art.isLogo(Art.forPlayer(car.app, VIRGIN)));
    }

    @Test public void theStationsPictureReplacesTheLogoThenGivesItBack() throws Exception {
        logo(VIRGIN, wide(RED));
        logo(NOVA, wide(WHITE));
        session.toSetSessionMetadataDabTitle(virgin);
        Bitmap logo = session.last();
        Bitmap picture = slideshow(virgin, 0xFF336699);
        assertSame("l'image reçue passe telle quelle", picture, session.last());
        session.setSessionMetadataDabArtist();
        assertSame(picture, session.last());
        car.run(60);
        session.toSetSessionMetadataDabBitmap(virgin, picture);   // nouveau texte : la radio renvoie son image
        assertSame(picture, session.last());
        car.run(5 * 60);
        assertSame("cinq minutes après son arrivée, le logo revient", logo, session.last());
        // Une autre station : son logo, jamais l'image d'avant
        slideshow(virgin, 0xFF336699);
        session.toSetSessionMetadataDabTitle(nova);
        assertEquals(WHITE, session.last().getPixel(26, 160));
    }

    /** Sans logo : la dernière image reçue, telle quelle, même ancienne (le propriétaire, 15/12/2026). */
    @Test public void withoutALogoTheLastPictureStays() throws Exception {
        Bitmap old = Bitmap.of(new int[] {RED, WHITE, WHITE, RED}, 2);
        File f = new File(folder.getRoot(), "dab_" + NOVA + ".jpg");
        Files.write(f.toPath(), png(old));
        assertTrue(f.setLastModified(System.currentTimeMillis() - 3_600_000L));
        session.toSetSessionMetadataDabTitle(nova);
        assertTrue(Arrays.equals(old.pixels(), session.last().pixels()));
    }

    // ── Fond ──

    /** Fond du thème choisi, calculé comme l'écran le fait (Palette) : le service, lui, le lit sans écran (Palette.panelOf). */
    private static int themeBack() { return 0xFF000000 | Palette.map(0xFF12161F); }

    /** Le logo sur son fond, sans la retouche que la carte de MG4Dash demande (Art.cover). */
    private static Bitmap bare(Bitmap logo) {
        int w = logo.getWidth(), back = LogoBack.backing(Pixels.shapeOf(logo), themeBack());
        int[] px = logo.pixels().clone();
        for (int i = 0; i < px.length; i++) if (px[i] >>> 24 == 0) px[i] = back;
        return Bitmap.of(px, w);
    }

    /** Le service lit lui-même le thème : même couleur que l'écran, et les couleurs de l'écran ne changent pas. */
    @Test public void theBackgroundIsThePlayersEvenWithTheScreenClosed() {
        String[] themes = {null, "", "abc", "0,0", "1,23,1,0,1", "99,3,1"};
        List<String> all = new ArrayList<>(Arrays.asList(themes));
        for (int i = 0; i < 24; i++) { all.add(i + ",0,0,1"); all.add(i + ",0,1,1"); }
        for (String v : all) {
            Palette.apply("7,7,0");
            int before = themeBack();
            int panel = Palette.panelOf(v);
            assertEquals(before, themeBack());
            Palette.apply(v);
            assertEquals(v, themeBack(), panel);
        }
        assertEquals(ORIGINAL, Palette.panel(car.app));   // réglage illisible : les couleurs d'origine
    }

    /** Phares allumés : le logo est publié de nouveau sur son nouveau fond ; une image de la station n'en a pas besoin. */
    @Test public void aNewThemeSendsTheLogoAgain() throws Exception {
        logo(VIRGIN, wide(RED));
        session.toSetSessionMetadataDabTitle(virgin);
        Art.themeChanged();
        car.run(1);
        assertEquals(2, session.published.size());
        slideshow(virgin, 0xFF336699);
        Art.themeChanged();
        car.run(1);
        assertEquals(3, session.published.size());
        Bitmap b = Art.forTile(car.app, VIRGIN), dark = Art.cover(b, 0xFF121214), light = Art.cover(b, WHITE);
        assertEquals(0xFF121214, dark.getPixel(3, 160));
        assertEquals(WHITE, light.getPixel(3, 160));
    }

    /** Bannière diffusée par une station (SPI, 112 × 32) : centrée dans un carré, elle ne passe pas derrière les textes. */
    @Test public void aBannerIsCentredInASquare() throws Exception {
        int[] px = new int[112 * 32];
        Arrays.fill(px, RED);
        for (int x = 20; x < 90; x++) px[16 * 112 + x] = WHITE;
        SpiStorage s = new SpiStorage();
        s.logos.add(new SpiLogo(NOVA, png(Bitmap.of(px, 112))));
        RadioStorage.instance = s;
        session.toSetSessionMetadataDabTitle(nova);
        Bitmap b = session.last();
        assertEquals(112, b.getWidth());
        assertEquals(112, b.getHeight());
        assertEquals("une plaque se prolonge dans sa couleur", RED, b.getPixel(56, 5));
        assertEquals("ligne du milieu", WHITE, b.getPixel(56, 56));
        assertShownWhole("bannière", b);
        assertEquals("4/3 : tel quel", 240, LogoBack.coverHeight(320, 240));
        assertEquals("carré : tel quel", 320, LogoBack.coverHeight(320, 320));
        assertEquals("en hauteur : tel quel", 320, LogoBack.coverHeight(200, 320));
    }

    /** Base de la radio avec les logos que les stations diffusent. */
    public static final class SpiStorage extends RadioStorage {
        final List<SpiLogo> logos = new ArrayList<>();
        public List<SpiLogo> getDabLogoInfoList() { return logos; }
    }
    public static final class SpiLogo {
        private final long sid; private final byte[] data;
        SpiLogo(long sid, byte[] data) { this.sid = sid; this.data = data; }
        public long getmLogoServiceId() { return sid; }
        public byte[] getmLogoBuffer() { return data; }
        public int getmLogoWidth() { return 112; }
    }

    // ── La carte de MG4Dash montre tout logo, entier ──

    /** Logos au hasard (taille, place, couleurs, trous) sur le fond de chaque thème : jamais écartés, jamais agrandis. */
    @Test public void mg4DashShowsEveryLogoWhole() {
        Random r = new Random(22_12_2026);
        int saved = 0;
        for (int i = 0; i < 24; i++) for (int light = 0; light < 2; light++) for (int k = 0; k < 6; k++) {
            Palette.apply(i + ",0," + light);
            Bitmap logo = random(r), bare = bare(logo);
            assertShownWhole("thème " + i + (light == 1 ? " clair" : "") + ", logo " + k, Art.cover(logo, themeBack()));
            if (DashCard.dropped(bare) || DashCard.cropped(bare) > 0) saved++;
        }
        assertTrue("sans la retouche, la carte en écarterait ou en agrandirait : " + saved, saved > 20);
    }

    private static Bitmap random(Random r) {
        int w = 320, half = 20 + r.nextInt(130), hole = r.nextInt(30), step = 6 + r.nextInt(20);
        int[] px = new int[w * w];
        int color = new int[] {RED, WHITE, BLACK, 0xFF0057B8, 0xFFFFD500, 0xFF1A2B5C, 0xFF00A651}[r.nextInt(7)];
        for (int y = 160 - half; y < 160 + half; y++) for (int x = 8; x < 312; x++)
            if (Math.abs(x - 160) > hole && (x / step) % 2 == 0) px[y * w + x] = color;
        return Bitmap.of(px, w);
    }

    /** Ce que la retouche change : un peu de bleu sur deux lignes d'un fond presque noir, et un seul autre point. */
    @Test public void theRetouchCannotBeSeen() {
        Random r = new Random(7);
        for (int k = 0; k < 200; k++) {
            Palette.apply(r.nextInt(24) + ",0," + r.nextInt(2));
            Bitmap logo = random(r);
            int[] shown = Art.cover(logo, themeBack()).pixels(), bare = bare(logo).pixels();
            int inside = 0;
            for (int i = 0; i < shown.length; i++) {
                if (shown[i] == bare[i]) continue;
                assertEquals("rouge et vert gardés", bare[i] & 0xFFFFFF00, shown[i] & 0xFFFFFF00);
                assertTrue("bleu", Math.abs((bare[i] & 0xFF) - (shown[i] & 0xFF)) <= LogoBack.NOT_BLACK);
                assertTrue("contraste", LogoBack.ratio(bare[i], shown[i]) < 1.1);
                if (i / 320 != 0 && i / 320 != 319) inside++;
            }
            assertTrue(inside <= 1);
        }
    }

    // ── La marque « logo » ──

    /** Seule la FM marque ses logos : MG4Dash les place à droite ou en filigrane, selon son réglage. */
    @Test public void onlyFmMarksItsLogos() throws Exception {
        String fm = text("helper/src/app/mg4dash/radiodash/FmLogo.java"), art = text("helper/src/app/mg4dash/radiodash/Art.java");
        assertEquals(2, fm.split("putString\\(KIND_KEY, \"logo\"\\)", -1).length - 1);
        assertFalse(art.contains("KIND_KEY"));
        String smali = text("dash/smali/com/saicmotor/radio/service/RadioMBService.smali");
        assertFalse(smali.contains("art_kind"));
        assertFalse(smali.contains("Art;->kind("));
        // Les deux méthodes DAB+ publient l'image choisie par Art
        int bitmap = smali.indexOf(".method private toSetSessionMetadataDabBitmap("), title = smali.indexOf(".method private toSetSessionMetadataDabTitle(");
        assertTrue(bitmap > 0 && title > bitmap);
        int session = smali.indexOf("Lapp/mg4dash/radiodash/Art;->session("), current = smali.indexOf("Lapp/mg4dash/radiodash/Art;->current(");
        assertTrue(session > bitmap && session < title && current > title);
        // et la gardent dans mBitmap : c'est elle que le texte de la station republie, sans marque
        String kept = ", p0, Lcom/saicmotor/radio/service/RadioMBService;->mBitmap:Landroid/graphics/Bitmap;";
        int keep = smali.indexOf("iput-object p2" + kept, session), keep2 = smali.indexOf("iput-object p1" + kept, current);
        assertTrue(keep > session && keep < smali.indexOf("putBitmap(", session));
        assertTrue(keep2 > current && keep2 < smali.indexOf("putBitmap(", current));
    }

    private static String text(String path) throws IOException { return new String(Files.readAllBytes(Repo.file(path).toPath()), "UTF-8"); }
}
