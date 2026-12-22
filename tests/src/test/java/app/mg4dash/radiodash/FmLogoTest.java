package app.mg4dash.radiodash;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Logos des stations FM (MG4Dash #210) : adresses, pays, RadioDNS, cache, contrat avec MG4Dash. */
public class FmLogoTest {
    @Test public void frequencyInTensOfKhzAsOnTheCar() {
        assertEquals(103500, FmLogo.khz(10350));   // SWI69 : 10350 = 103,5 MHz
        assertEquals(87500, FmLogo.khz(8750));
        assertEquals(98200, FmLogo.khz(98200));
        assertEquals(98200, FmLogo.khz(98_200_000));
        assertEquals(-1, FmLogo.khz(0));
    }

    @Test public void invalidPiRejected() {
        assertTrue(FmLogo.validPi(62178));          // F2E2, Europe 2 vu sur la voiture
        assertTrue(FmLogo.validPi(0xF201));
        assertFalse(FmLogo.validPi(0));
        assertFalse(FmLogo.validPi(-1));
        assertFalse(FmLogo.validPi(0xFFFF));
        assertFalse(FmLogo.validPi(0x0123));         // pas de code pays
        assertFalse(FmLogo.validPi(0x1F201));
    }

    @Test public void fmdxUsesItuFolders() {
        // Vérifié le 11/12/2026 : /logos/F/F201.png et /logos/D/D3C3.png existent, /logos/FR/ et /logos/DE/ non
        assertEquals(Arrays.asList("https://tef.noobish.eu/logos/F/F201.png", "https://tef.noobish.eu/logos/F/F201.svg",
                "https://tef.noobish.eu/logos/F/F201.jpg"), FmLogo.fmdxUrls("FR", 0xF201));
        assertEquals("https://tef.noobish.eu/logos/D/D3C3.png", FmLogo.fmdxUrls("DE", 0xD3C3).get(0));
        assertEquals("https://tef.noobish.eu/logos/BEL/6201.png", FmLogo.fmdxUrls("BE", 0x6201).get(0));
        assertEquals("https://tef.noobish.eu/logos/HOL/8201.png", FmLogo.fmdxUrls("NL", 0x8201).get(0));
        for (String cc : Arrays.asList("FR", "DE", "ES", "IT", "NL", "TR", "CZ", "BE", "CH", "AT", "LU", "GB", "PT", "PL"))
            assertTrue("pays de Dash sans dossier FM-DX : " + cc, FmLogo.ITU.containsKey(cc) && FmLogo.ECC.containsKey(cc));
    }

    @Test public void radioDnsNames() {
        assertEquals("08780.f201.fe1.fm.radiodns.org", FmLogo.radioDnsName(87800, 0xF201, "FR"));
        assertEquals("fm:fe1.f201.08780", FmLogo.bearer(87800, 0xF201, "FR"));
        assertEquals("10350.d3c3.de0.fm.radiodns.org", FmLogo.radioDnsName(103500, 0xD3C3, "DE"));
        assertNull(FmLogo.radioDnsName(87800, 0xF201, "ZZ"));
    }

    @Test public void logoFromSiPicksTheSquareLogoOfTheStation() {
        String xml = "<serviceInformation><services>"
                + "<service><shortName>Autre</shortName><bearer id=\"fm:fe1.f202.09000\"/>"
                + "<mediaDescription><multimedia url=\"http://x/autre.png\" width=\"320\" height=\"320\"/></mediaDescription></service>"
                + "<service><shortName>Inter</shortName><bearer id=\"fm:fe1.f201.*\" cost=\"20\"/>"
                + "<mediaDescription><multimedia url=\"http://x/32.png\" type=\"logo_colour_square\"/></mediaDescription>"
                + "<mediaDescription><multimedia url=\"http://x/wide.png\" width=\"800\" height=\"240\"/></mediaDescription>"
                + "<mediaDescription><multimedia url=\"http://x/600.png\" width=\"600\" height=\"600\"/></mediaDescription>"
                + "<mediaDescription><multimedia url=\"http://x/320.png?a=1&amp;b=2\" width=\"320\" height=\"320\"/></mediaDescription>"
                + "<mediaDescription><multimedia url=\"http://x/logo.svg\" width=\"320\" height=\"320\"/></mediaDescription>"
                + "</service></services></serviceInformation>";
        assertEquals("http://x/320.png?a=1&b=2", FmLogo.logoFromSi(xml, "fm:fe1.f201.08780"));
        assertEquals("http://x/autre.png", FmLogo.logoFromSi(xml, "fm:fe1.f202.09000"));
        assertNull(FmLogo.logoFromSi(xml, "fm:fe1.f203.09000"));
    }

    @Test public void dnsQueryAndAnswers() {
        byte[] q = FmLogo.Dns.query(1, "08780.f201.fe1.fm.radiodns.org", 5);
        assertEquals("08780.f201.fe1.fm.radiodns.org", FmLogo.Dns.name(q, 12));
        // Réponse : la question puis un CNAME compressé vers la question (« rdns. » + pointeur sur « fm.radiodns.org »)
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(q, 0, 2); o.write(0x81); o.write(0x80); o.write(0); o.write(1); o.write(0); o.write(1);
        for (int i = 0; i < 4; i++) o.write(0);
        o.write(q, 12, q.length - 12);
        o.write(0xC0); o.write(12);                                   // nom = la question
        o.write(0); o.write(5); o.write(0); o.write(1); for (int i = 0; i < 4; i++) o.write(0);
        int fm = 12 + 1 + 5 + 1 + 4 + 1 + 3;                          // position de « fm » dans la question
        byte[] rdata = {4, 'r', 'd', 'n', 's', (byte) 0xC0, (byte) fm};
        o.write(0); o.write(rdata.length); o.write(rdata, 0, rdata.length);
        assertEquals("rdns.fm.radiodns.org", FmLogo.Dns.answer(o.toByteArray(), 5));
        assertNull(FmLogo.Dns.answer(o.toByteArray(), 33));
    }

    @Test public void srvAnswer() {
        byte[] q = FmLogo.Dns.query(2, "_radioepg._tcp.rdns.example", 33);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(q, 0, 2); o.write(0x81); o.write(0x80); o.write(0); o.write(1); o.write(0); o.write(1);
        for (int i = 0; i < 4; i++) o.write(0);
        o.write(q, 12, q.length - 12);
        o.write(0xC0); o.write(12);
        o.write(0); o.write(33); o.write(0); o.write(1); for (int i = 0; i < 4; i++) o.write(0);
        byte[] rdata = {0, 0, 0, 0, 0, 80, 3, 's', 'p', 'i', 2, 'f', 'r', 0};
        o.write(0); o.write(rdata.length); o.write(rdata, 0, rdata.length);
        assertArrayEquals(new String[]{"spi.fr", "80"}, (String[]) FmLogo.Dns.answer(o.toByteArray(), 33));
    }

    @Test public void countryFromMg4DashIsoOnly() {
        assertEquals("FR", FmLogo.iso(" fr "));
        assertNull(FmLogo.iso(""));
        assertNull(FmLogo.iso("FRA"));
        assertNull(FmLogo.iso(null));
        assertEquals("mg4dash_fm_country", FmLogo.COUNTRY_KEY);   // clé écrite par MG4Dash (plan-commun.md, section 6)
    }

    @Test public void contractWithMg4Dash() {
        assertEquals("radiodash.art_kind", FmLogo.KIND_KEY);
        assertEquals(320, FmLogo.MAX_SIDE);
    }

    @Test public void indexOfKnownStations() {
        java.util.Map<Integer, String> m = FmLogo.parseIndex("104300=FR_F211\n87800=FR_F201\nabc=FR_F201\n90000=../x\n\n");
        assertEquals(2, m.size());
        assertEquals("FR_F211", m.get(104300));
        assertEquals("FR_F201", m.get(87800));
    }

    /** Un logo déjà là n'est pas retéléchargé, sauf une fois par mois. */
    @Test public void cachedLogoRefreshedOncePerMonth() {
        long day = 24L * 3600 * 1000, now = 1_800_000_000_000L;
        assertFalse(FmLogo.stale(now - 29 * day, now));
        assertTrue(FmLogo.stale(now - 31 * day, now));
        assertFalse(FmLogo.stale(now + day, now));   // horloge revenue en arrière
        assertFalse(FmLogo.stale(0, now));
    }

    @Test public void lateAnswerIgnored() {
        assertTrue(FmLogo.fresh(3, 3));
        assertFalse(FmLogo.fresh(3, 4));
    }

    /** PNG, JPEG ou WebP (F835.png, VIRGIN RADIO, en est un) : reconnus à leurs premiers octets, jamais une page d'erreur. */
    @Test public void imagesRecognisedByTheirFirstBytes() {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0};
        byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0};
        byte[] webp = "RIFF\0\0\0\0WEBPVP8L".getBytes(StandardCharsets.ISO_8859_1);
        assertTrue(FmLogo.isPng(png));
        assertTrue(FmLogo.isImage(png));
        assertTrue(FmLogo.isImage(jpeg));
        assertTrue(FmLogo.isImage(webp));
        assertFalse(FmLogo.isPng(webp));
        assertFalse("un son est aussi un fichier RIFF", FmLogo.isImage("RIFF\0\0\0\0WAVEfmt ".getBytes(StandardCharsets.ISO_8859_1)));
        assertFalse(FmLogo.isImage("<html>404 Not Found</html>".getBytes(StandardCharsets.UTF_8)));
        assertFalse(FmLogo.isImage(new byte[0]));
        assertFalse(FmLogo.isImage("RIFF".getBytes(StandardCharsets.ISO_8859_1)));
    }

    /** Un WebP rangé sous un nom en .png est bien pris au téléchargement ; une page d'erreur ne l'est pas. */
    @Test public void logoTakenWhateverItsNameSays() throws Exception {
        final byte[] webp = "RIFF\0\0\0\0WEBPVP8L".getBytes(StandardCharsets.ISO_8859_1);
        com.sun.net.httpserver.HttpServer s = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        s.createContext("/", x -> {
            byte[] b = x.getRequestURI().getPath().equals("/F835.png") ? webp : "<html>oops</html>".getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(200, b.length);
            x.getResponseBody().write(b);
            x.close();
        });
        s.start();
        try {
            String at = "http://127.0.0.1:" + s.getAddress().getPort();
            assertArrayEquals(webp, FmLogo.fetch(at + "/F835.png"));
            assertNull(FmLogo.fetch(at + "/F208.png"));
        } finally { s.stop(0); }
    }

    /** Données 4G et mémoire : un logo de 1 Mo au plus, un SI.xml de 1 Mo au plus, cache de 10 Mo, échec gardé 14 jours. */
    @Test public void budgets() throws Exception {
        assertTrue(FmLogo.MAX_LOGO_BYTES <= 1024 * 1024);
        assertTrue("OUI FM (F21D.png, 306 259 octets) doit passer", FmLogo.MAX_LOGO_BYTES > 306_259);
        assertTrue(FmLogo.MAX_SI_BYTES <= 1024 * 1024);
        assertEquals(10L * 1024 * 1024, FmLogo.CACHE_BYTES);
        assertTrue(FmLogo.MISS_TTL >= 7L * 24 * 3600 * 1000);
        assertTrue(FmLogo.SETTLE_MS >= 1000);
        File d = Files.createTempDirectory("fmlogo").toFile();
        byte[] big = new byte[1024 * 1024];
        for (int i = 0; i < 12; i++) {
            File f = new File(d, "FR_F20" + Integer.toHexString(i).toUpperCase() + ".png");
            Files.write(f.toPath(), big);
            f.setLastModified(1_000_000L * (i + 1));
        }
        FmLogo.trim(d);
        long total = 0;
        for (File f : d.listFiles()) total += f.length();
        assertTrue(total <= FmLogo.CACHE_BYTES);
        assertFalse(new File(d, "FR_F200.png").exists());   // le plus ancien part d'abord
        assertTrue(new File(d, "FR_F20B.png").exists());
    }

    @Test public void networkFailureIsNotAMiss() {
        assertTrue(FmLogo.definitive(404));
        assertTrue(FmLogo.definitive(410));
        assertFalse(FmLogo.definitive(500));
        assertFalse(FmLogo.definitive(503));
        assertFalse(FmLogo.definitive(429));
        assertFalse(FmLogo.definitive(-1));
    }

    @Test public void traceKeepsTheLastLookupsWithoutRewriting() {
        String t = FmLogo.trace(null, 102300, 0xF226, "none");
        assertEquals("102300:F226:none", t);
        assertSame(t, FmLogo.trace(t, 102300, 0xF226, "none"));
        String u = FmLogo.trace(t, 101100, 0xF221, "ok");
        assertEquals("101100:F221:ok,102300:F226:none", u);
        assertSame(u, FmLogo.trace(u, 102300, 0xF226, "none"));
        assertEquals("102300:F226:ok,101100:F221:ok", FmLogo.trace(u, 102300, 0xF226, "ok"));
        String big = null;
        for (int i = 0; i < 40; i++) big = FmLogo.trace(big, 88000 + i * 100, 0xF200 + i, "none");
        assertEquals(FmLogo.TRACE_MAX, big.split(",").length);
        assertTrue(big.startsWith("91900:F227:none"));
    }

    @Test public void stationCodeIsKeptWithItsFrequency() {
        assertEquals(0xF21D, FmLogo.piOf("FR_F21D"));
        assertEquals(0xF221, FmLogo.piOf(FmLogo.parseIndex("101100=FR_F221\n").get(101100)));
        assertEquals(0, FmLogo.piOf(null));
        assertEquals(0, FmLogo.piOf("FR_XYZ"));
    }

    @Test public void bigImagesAreReadReduced() {
        assertEquals(1, FmLogo.sample(320, 320));
        assertEquals(2, FmLogo.sample(1324, 902));
        assertEquals(1, FmLogo.sample(1000, 700));
        assertEquals(2, FmLogo.sample(1991, 1288));
        assertEquals(4, FmLogo.sample(4000, 4000));
        assertEquals(1, FmLogo.sample(0, 0));
    }

    @Test public void monthlyCheckSendsTheFingerprintOfTheKeptLogo() {
        String line = FmLogo.tagLine("https://tef.noobish.eu/logos/F/F211.png", "\"669f7012-6512\"");
        String[] t = FmLogo.parseTag(line);
        assertEquals("https://tef.noobish.eu/logos/F/F211.png", t[0]);
        assertEquals("\"669f7012-6512\"", t[1]);
        assertNull(FmLogo.tagLine("https://x/y.png", null));
        assertNull(FmLogo.tagLine(null, "\"a\""));
        assertNull(FmLogo.tagLine("https://x/y.png", "a\nb"));
        assertNull(FmLogo.parseTag(""));
        assertNull(FmLogo.parseTag("http://x/y.png\n\"a\""));
        assertNull(FmLogo.parseTag("https://x/y.png"));
    }

    @Test public void stationCodeOfAProgramIsReadOnFmOnly() {
        assertTrue(FmLogo.fmBand(FmLogo.khz(10110)));
        assertTrue(FmLogo.fmBand(87_500));
        assertFalse(FmLogo.fmBand(FmLogo.khz(1548)));
        assertFalse(FmLogo.fmBand(-1));
        assertFalse(FmLogo.fmBand(174_928));
    }

    /** Compteur de données de MG4Dash : le fil réseau des logos est marqué, et aucune connexion ne s'ouvre ailleurs. */
    @Test public void logoTrafficIsTaggedForTheDataCounter() throws Exception {
        assertEquals(0x4D47000A, FmLogo.STATS_TAG);
        File f = new File("../helper/src/app/mg4dash/radiodash/FmLogo.java");
        String src = new String(Files.readAllBytes(f.toPath()), "UTF-8");
        assertTrue(src.contains("TrafficStats.setThreadStatsTag(STATS_TAG)"));
        // find() et fetch() ne sont appelés que depuis une tâche du fil réseau
        for (String call : new String[]{"= find(c, cc, khz, pi)", "= fetch(tag[0])"}) {
            int at = src.indexOf(call);
            assertTrue(call, at > 0);
            assertTrue(call, src.lastIndexOf("Run.net.execute", at) > src.lastIndexOf("Run.main.post", at));
        }
    }

    /** Réglages de MG4Dash (plan commun, section 9). */
    @Test public void dashSettingsContract() throws Exception {
        assertEquals("mg4dash_fm_logos", FmLogo.ENABLED_KEY);
        assertEquals("radiodash_fm_logo_cache", FmLogo.CACHE_KEY);
        assertEquals("mg4dash_fm_logo_clear", FmLogo.CLEAR_KEY);
        assertTrue(FmLogo.allowed(null));
        assertTrue(FmLogo.allowed(""));
        assertTrue(FmLogo.allowed("1"));
        assertFalse(FmLogo.allowed("0"));
        assertFalse(FmLogo.allowed(" 0 "));

        File d = Files.createTempDirectory("fmcache").toFile();
        assertEquals("0;0", FmLogo.cacheValue(d));
        Files.write(new File(d, "FR_F211.png").toPath(), new byte[1000]);
        Files.write(new File(d, "FR_F21D.png").toPath(), new byte[500]);
        Files.write(new File(d, "FR_F211.etag").toPath(), new byte[60]);
        Files.write(new File(d, "FR_F220.nologo").toPath(), new byte[0]);
        Files.write(new File(d, "index").toPath(), new byte[40]);
        assertEquals("2;1500", FmLogo.cacheValue(d));
        FmLogo.wipe(d);
        assertEquals(0, d.listFiles().length);
        assertEquals("0;0", FmLogo.cacheValue(d));

        assertFalse(FmLogo.needsClear(null, ""));
        assertFalse(FmLogo.needsClear("", ""));
        assertTrue(FmLogo.needsClear("1765495469000", ""));
        assertFalse(FmLogo.needsClear("1765495469000", "1765495469000\n"));
        assertTrue(FmLogo.needsClear("1765495470000", "1765495469000"));
    }

    /** Téléchargement coupé : les deux chemins réseau (première recherche, contrôle mensuel) passent par online(). */
    @Test public void switchOffStopsEveryConnection() throws Exception {
        String src = new String(Files.readAllBytes(new File("../helper/src/app/mg4dash/radiodash/FmLogo.java").toPath()), "UTF-8");
        int on = src.indexOf("private static boolean online(Context c)");
        assertTrue(src.indexOf("allowed(Settings.Global.getString(c.getContentResolver(), ENABLED_KEY))", on) > on);
        int from = src.indexOf("private static void lookup(");
        int to = src.indexOf("\n    }\n", src.indexOf("Run.main.post(new Runnable() { @Override public void run() { show(gen, khz, fb); } });", from));
        String lookup = src.substring(from, to);
        int n = 0, at = -1;
        while ((at = lookup.indexOf("Run.net.execute", at + 1)) >= 0) {
            n++;
            int guard = lookup.lastIndexOf("online(c)", at);
            assertTrue(guard >= 0 && lookup.indexOf("Run.net.execute", guard) == at);
        }
        assertEquals(2, n);
    }

    /** DAB+ : le code du service est celui de la station en FM, donc la même entrée du cache et le même fichier. */
    @Test public void dabStationsShareTheFmBase() {
        assertEquals(0xF201, FmLogo.sidCode(0xF201));
        assertEquals(0xF211, FmLogo.sidCode(0xE1F211L));          // ECC devant
        assertEquals(0, FmLogo.sidCode(0));
        assertEquals(0, FmLogo.sidCode(-1));
        assertEquals(0, FmLogo.sidCode(0xE0F20101L));             // service de données sur 32 bits
        assertEquals(0, FmLogo.sidCode(0x0201));                  // pas de code de pays
        assertEquals(FmLogo.cacheKey("FR", 0xF201), FmLogo.cacheKey("FR", FmLogo.sidCode(0xF201)));
        assertEquals(FmLogo.fmdxUrls("FR", 0xF201), FmLogo.fmdxUrls("FR", FmLogo.sidCode(0xE1F201L)));
    }

    @Test public void dabLogoIsAskedOnceThenAfterTenMinutes() {
        assertTrue(FmLogo.askNow(null, 5_000));
        assertFalse(FmLogo.askNow(5_000L, 6_000));
        assertFalse(FmLogo.askNow(5_000L, 5_000 + FmLogo.ASK_AGAIN_MS - 1));
        assertTrue(FmLogo.askNow(5_000L, 5_000 + FmLogo.ASK_AGAIN_MS));
        assertTrue(FmLogo.askNow(5_000L, 100));                   // horloge repartie de zéro
    }

    /**
     * Lecteur, session et liste : logo de la collection (celui de la FM) d'abord, demandé s'il manque, sinon logo
     * diffusé (SPI), sinon celui du réseau, et la marque « logo » pour MG4Dash ; l'empreinte des cases suit le même ordre.
     */
    @Test public void dabUsesTheDownloadedLogoWhenTheStationSendsNone() throws Exception {
        String art = new String(Files.readAllBytes(new File("../helper/src/app/mg4dash/radiodash/Art.java").toPath()), "UTF-8");
        int at = art.indexOf("static Bitmap stationLogo(");
        assertTrue(at > 0);
        String body = art.substring(at, art.indexOf("\n    }\n", at));
        assertOrder(body, "FmLogo.forSid(c, sid)", "= logo(c, sid)", "FmLogo.wantSid(c, sid, l == null)", "FmLogo.forNetwork(c, sid)");
        int key = art.indexOf("static String tileKey(");
        assertOrder(art.substring(key, art.indexOf("\n    }\n", key)),
                "FmLogo.hasSid(c, sid)", "logoBean(c, sid)", "FmLogo.hasNetwork(c, sid)", "file(c, sid)");
        assertEquals(2, art.split("stationLogo\\(c, sid\\)", -1).length);   // forTile (forPlayer passe par forTile)
        assertTrue(art.contains("putString(FmLogo.KIND_KEY"));
        String smali = new String(Files.readAllBytes(new File("../dash/smali/com/saicmotor/radio/service/RadioMBService.smali").toPath()), "UTF-8");
        // Les deux méthodes qui publient une image DAB+ (image, puis titre) posent la marque juste avant build()
        String call = "Lapp/mg4dash/radiodash/Art;->kind(Landroid/content/Context;Ljava/lang/Object;)V";
        int hook = smali.indexOf(call);
        assertTrue(hook > smali.indexOf(".method private toSetSessionMetadataDabBitmap(") && hook < smali.indexOf("MediaMetadata$Builder;->build()", hook));
        assertTrue(hook < smali.indexOf(".method private toSetSessionMetadataDabTitle("));
        int hook2 = smali.indexOf(call, hook + 1);
        assertTrue(hook2 > smali.indexOf("Lapp/mg4dash/radiodash/Art;->current(") && hook2 < smali.indexOf("MediaMetadata$Builder;->build()", hook2));
        assertTrue(hook2 < smali.indexOf(".method private toSetSessionMetadataTitle("));
        assertEquals(-1, smali.indexOf(call, hook2 + 1));
        // Station DAB+ : aucune recherche RadioDNS par fréquence FM
        String fm = new String(Files.readAllBytes(new File("../helper/src/app/mg4dash/radiodash/FmLogo.java").toPath()), "UTF-8");
        assertTrue(fm.indexOf("if (khz <= 0) return null;") < fm.indexOf("String host = radioDnsName(khz, pi, cc);"));
    }

    private static void assertOrder(String text, String... parts) {
        int at = -1;
        for (String p : parts) {
            int next = text.indexOf(p, at + 1);
            assertTrue(p, next > at);
            at = next;
        }
    }

    /** Nom ramené à la marque : ce qui permet de relier un service DAB+ à la station FM du même nom. */
    @Test public void brandOfAStationName() {
        assertEquals("EUROPE2", FmLogo.brand("EUROPE 2"));
        assertEquals("EUROPE2", FmLogo.brand(" Europe 2 "));
        assertEquals("RTL2", FmLogo.brand("RTL2 DAB+"));
        assertEquals("RTL2", FmLogo.brand("RTL2"));
        assertEquals("CHERIE", FmLogo.brand("CHERIE FM"));
        assertEquals("CHERIE", FmLogo.brand("CHERIEFM"));
        assertEquals("CHERIE", FmLogo.brand("Chérie FM"));
        assertEquals("NRJ", FmLogo.brand("NRJ"));
        assertEquals("NRJPARIS", FmLogo.brand("NRJ PARIS"));       // pas la même entrée que NRJ (LocalName les relie)
        assertEquals("RFM", FmLogo.brand("RFM"));                  // « FM » fait partie du nom
        assertEquals("OUI", FmLogo.brand("OUI FM"));
        assertEquals("RIREETCHANSONS", FmLogo.brand("RIRE ET CHANSONS"));
        assertEquals("", FmLogo.brand("FG"));                      // trop court pour relier sans risque
        assertEquals("", FmLogo.brand("  "));
        assertEquals("", FmLogo.brand(null));
        assertEquals("DAB", FmLogo.brand("DAB"));                  // un nom qui n'est que « DAB » n'est pas vidé
    }

    /** Même station sous un autre code en DAB+ (EUROPE 2 : F20E en DAB+, F2E2 en FM) : le logo FM, trouvé par le nom. */
    @Test public void dabStationTakesTheFmLogoOfTheSameName() {
        Map<String, String> names = new HashMap<>();
        Map<String, Long> logos = new HashMap<>();
        names.put("FR_F2E2", "EUROPE 2"); logos.put("FR_F2E2", 4000L);
        names.put("FR_F215", "RTL2"); logos.put("FR_F215", 5000L);
        names.put("FR_F211", "RTL"); logos.put("FR_F211", 6000L);
        names.put("FR_F220", "NRJ"); logos.put("FR_F220", 7000L);
        names.put("FR_F224", "CHERIEFM"); logos.put("FR_F224", 8000L);
        names.put("FR_F208", "NOSTALGI");   // pas de logo dans la collection
        assertEquals("FR_F2E2", FmLogo.linkedKey("EUROPE 2", names, logos));
        assertEquals("FR_F215", FmLogo.linkedKey("RTL2 DAB+", names, logos));
        assertEquals("FR_F224", FmLogo.linkedKey("CHERIE FM", names, logos));
        assertEquals("FR_F220", FmLogo.linkedKey("NRJ", names, logos));
        // Seulement le même nom : jamais le logo d'une autre station
        assertNull(FmLogo.linkedKey("NRJ PARIS", names, logos));
        assertNull(FmLogo.linkedKey("RTL2 DAB+", new HashMap<String, String>(), logos));
        assertNull(FmLogo.linkedKey("RT", names, logos));
        assertNull(FmLogo.linkedKey("FRANCE INTER", names, logos));
        // Station FM connue mais sans logo dans le cache : rien
        assertNull(FmLogo.linkedKey("NOSTALGIE", names, logos));
        names.put("FR_F208", "NOSTALGIE");
        assertNull(FmLogo.linkedKey("NOSTALGIE", names, logos));
        assertNull(FmLogo.linkedKey("EUROPE 2", null, logos));
        assertNull(FmLogo.linkedKey("EUROPE 2", names, null));
        // Nom perdu (valeur vide des versions d'avant) : jamais relié
        names.put("FR_F221", ""); logos.put("FR_F221", 9000L);
        assertNull(FmLogo.linkedKey("", names, logos));
    }

    /**
     * Vu sur la voiture le 12/12/2026 : EUROPE 2 en DAB+ montrait le logo NRJ, parce qu'un nom « EUROPE 2 » était
     * resté sur la station NRJ. Deux stations FM du même nom avec des logos différents : aucune n'est prise.
     */
    @Test public void twoFmStationsWithTheSameNameAndDifferentLogosGiveNoLink() {
        Map<String, String> names = new HashMap<>();
        Map<String, Long> logos = new HashMap<>();
        names.put("FR_F220", "EUROPE 2"); logos.put("FR_F220", 7000L);   // NRJ, nom resté d'EUROPE 2
        names.put("FR_F2E2", "EUROPE 2"); logos.put("FR_F2E2", 4000L);   // la vraie
        assertNull(FmLogo.linkedKey("EUROPE 2", names, logos));
        // Le vrai nom de NRJ arrive : le lien revient, vers la bonne station
        names.put("FR_F220", "NRJ");
        assertEquals("FR_F2E2", FmLogo.linkedKey("EUROPE 2", names, logos));
        // Même logo sous deux codes (antennes régionales de la même station) : pas d'ambiguïté, le premier
        names.put("FR_F221", "NRJ"); logos.put("FR_F221", 7000L);
        assertEquals("FR_F220", FmLogo.linkedKey("NRJ", names, logos));
        // Version régionale du même code (seul le deuxième chiffre change), avec son propre logo : le premier aussi
        names.remove("FR_F221");
        names.put("FR_F420", "NRJ"); logos.put("FR_F420", 7500L);
        assertEquals("FR_F220", FmLogo.linkedKey("NRJ", names, logos));
    }

    /** Le nom gardé pour une station FM : tout de suite s'il est celui d'une station DAB+, sinon quand il a duré. */
    @Test public void fmNameKeptForTheLink() {
        assertEquals(FmLogo.KEEP, FmLogo.nameAction("NRJ", null, true, false));
        assertEquals("nom abîmé ou qui défile", FmLogo.WAIT, FmLogo.nameAction("HQJ", null, false, false));
        assertEquals("le vrai nom chasse l'abîmé", FmLogo.KEEP, FmLogo.nameAction("NRJ", "HQJ", true, false));
        assertEquals("et jamais l'inverse", FmLogo.IGNORE, FmLogo.nameAction("HQJ", "NRJ", false, true));
        assertEquals(FmLogo.WAIT, FmLogo.nameAction("NOVA", "ANCIENNE", false, false));
        assertEquals("deux stations DAB+ : à confirmer", FmLogo.WAIT, FmLogo.nameAction("NRJ", "EUROPE 2", true, true));
        // Déjà gardé, trop court ou vide : rien
        assertEquals(FmLogo.IGNORE, FmLogo.nameAction("Europe 2", "EUROPE 2", true, true));
        assertEquals(FmLogo.IGNORE, FmLogo.nameAction("FG", null, false, false));
        assertEquals(FmLogo.IGNORE, FmLogo.nameAction("  ", null, false, false));
        assertTrue(FmLogo.NAME_CHANGES_MAX <= 3);   // écritures bornées par station et par démarrage
    }

    @Test public void namesFileRoundTrip() {
        Map<String, String> m = FmLogo.parseNames("FR_F2E2=EUROPE 2\nFR_F221=\nbad line\nxx_F211=RTL\nFR_F211= RTL \n");
        assertEquals(3, m.size());
        assertEquals("EUROPE 2", m.get("FR_F2E2"));
        assertEquals("", m.get("FR_F221"));
        assertEquals("RTL", m.get("FR_F211"));
        assertEquals(0, FmLogo.parseNames(null).size());
    }

    /** Le lien par le nom passe après le code propre de la station, et la liste comme le lecteur donnent le nom. */
    @Test public void nameLinkIsWiredAfterTheOwnCode() throws Exception {
        String src = new String(java.nio.file.Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/FmLogo.java").toPath()), "UTF-8");
        int own = src.indexOf("if (Run.memory.get(key) != null || onDisk(c, key)) return key;"), link = src.indexOf("return link(c, sid);");
        assertTrue(own > 0 && link > own);
        String art = new String(java.nio.file.Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/Art.java").toPath()), "UTF-8");
        assertTrue(art.contains("Stations.label(station);"));
        String rd = new String(java.nio.file.Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/RadioDash.java").toPath()), "UTF-8");
        assertTrue(rd.contains("Stations.label(st);"));
        assertTrue(rd.contains("Stations.label(o);"));
        // Le nom FM vient du message RDS qui porte le code PI, pas du nom gardé par fréquence (peut rester d'une autre station)
        assertTrue(src.contains("named(c, khz(((Number) f).intValue()), ((Number) pi).intValue(), psOf(info));"));
        int from = src.indexOf("private static String link(Context c, long sid)"), to = src.indexOf("static String brand(String name)");
        assertTrue(from > 0 && to > from);
        assertFalse(src.substring(from, to).contains("Stations.name("));
        assertFalse(src.contains("NAME_KEY"));
        assertTrue(src.contains("index = new HashMap<>(); names = new HashMap<>();"));   // « Tout effacer » oublie aussi les noms
    }

    /** Un nom RDS n'est rapproché d'un autre qu'à la casse, aux espaces et aux signes près. */
    @Test public void sameRdsName() {
        assertTrue(FmLogo.sameName("EUROPE 2", "Europe 2 "));
        assertTrue(FmLogo.sameName("FG.DANCE", "FG DANCE"));
        assertFalse(FmLogo.sameName("EUROPE 2", "EUROPE 1"));
        assertFalse(FmLogo.sameName("", ""));
        assertFalse(FmLogo.sameName(null, "NRJ"));
        assertFalse(FmLogo.sameName(" . ", "."));
    }

    /** Favori 100.3 (NRJ) resté nommé « EUROPE 2 » : le nom d'une autre station n'est pas affiché. */
    @Test public void nameOfAnotherStationIsNotShown() {
        Map<String, String> names = new HashMap<>();
        names.put("FR_F2E2", "EUROPE 2");
        names.put("FR_F211", "RTL");
        // Fréquence sans code connu (aucun RDS reçu) qui porte le nom d'une station connue ailleurs
        assertTrue(FmLogo.wrongName(null, "EUROPE 2", names));
        // Fréquence d'une autre station (code connu) qui porte ce nom
        assertTrue(FmLogo.wrongName("FR_F220", "Europe 2", names));
        // La station elle-même garde son nom
        assertFalse(FmLogo.wrongName("FR_F2E2", "EUROPE 2", names));
        // Un nom que personne d'autre ne porte n'est jamais caché
        assertFalse(FmLogo.wrongName(null, "NRJ", names));
        assertFalse(FmLogo.wrongName("FR_F220", "NRJ", names));
        assertFalse(FmLogo.wrongName("FR_F220", "", names));
        assertFalse(FmLogo.wrongName("FR_F220", "EUROPE 2", null));
        // Même réseau sur deux codes : le nom reste le sien
        names.put("FR_F2E3", "EUROPE 2");
        assertFalse(FmLogo.wrongName("FR_F2E3", "EUROPE 2", names));
    }

    /** Le nom RDS n'est posé que sur la fréquence pour laquelle le tuner l'a donné. */
    @Test public void rdsNameIsTiedToItsFrequency() throws Exception {
        String smali = new String(java.nio.file.Files.readAllBytes(Repo.file("dash/smali/com/saicmotor/radio/service/RadioService$InternalRadioCallback.smali").toPath()), "UTF-8");
        int heard = smali.indexOf("Lapp/mg4dash/radiodash/FmLogo;->heard(Landroid/content/Context;Ljava/lang/Object;)V");
        int name = smali.indexOf("Lapp/mg4dash/radiodash/RadioDash;->rdsName(");
        assertTrue(heard > 0 && name > heard);   // la fréquence du message est lue avant de poser son nom
        String rd = new String(java.nio.file.Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/RadioDash.java").toPath()), "UTF-8");
        assertTrue(rd.contains("if (from > 0 && ch > 0 && FmLogo.khz(ch) != from) {"));
        assertTrue(rd.contains("if (!FmLogo.heardFor(ch, ps)) return;"));
        String st = new String(java.nio.file.Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/Stations.java").toPath()), "UTF-8");
        assertTrue(st.contains("FmLogo.misnamed(c, ((Number) ch).intValue(), n)) return \"\";"));
        String fm = new String(java.nio.file.Files.readAllBytes(Repo.file("helper/src/app/mg4dash/radiodash/FmLogo.java").toPath()), "UTF-8");
        assertTrue(fm.contains("if (heardFor(channel, name)) return false;"));
    }

    /** Stations FM que le tuner relève en DAB+ (une quinzaine à la fois) : rangées d'un coup, et rien d'écrit si rien ne change. */
    @Test public void aBurstOfStationsIsWrittenOnce() throws Exception {
        FakeContext c = new FakeContext();
        c.files = Files.createTempDirectory("radiodash").toFile();
        FmLogo.reset();
        try {
            Map<Integer, Integer> burst = new HashMap<>();
            for (int i = 0; i < 15; i++) burst.put(88_000 + i * 700, 0xF201 + i);
            int before = FmLogo.stamp();
            FmLogo.rememberAll(c, "FR", burst, 1_000);
            assertEquals("les cases sont redessinées une fois", before + 1, FmLogo.stamp());
            assertEquals(burst, FmLogo.codes(c));
            assertEquals(Long.valueOf(1_000), FmLogo.heardMinutes(c).get(88_000));
            File index = file(c.files, "index"), seen = file(c.files, "seen");
            assertTrue(index.setLastModified(0) && seen.setLastModified(0));
            for (int m = 1; m < 60; m++) FmLogo.rememberAll(c, "FR", burst, 1_000 + m);
            assertEquals(before + 1, FmLogo.stamp());
            assertTrue("une heure de relevés identiques : rien d'écrit", index.lastModified() == 0 && seen.lastModified() == 0);
            // Une fréquence sert à une autre station dans la ville suivante
            FmLogo.rememberAll(c, "FR", java.util.Collections.singletonMap(88_000, 0xF2FF), 1_100);
            assertEquals(Integer.valueOf(0xF2FF), FmLogo.codes(c).get(88_000));
            assertTrue(index.lastModified() > 0);
            FmLogo.reset();   // voiture éteinte : tout est relu
            assertEquals(15, FmLogo.codes(c).size());
            assertEquals(Integer.valueOf(0xF2FF), FmLogo.codes(c).get(88_000));
            FmLogo.rememberAll(c, null, burst, 1_200);   // pays inconnu : le code ne dit pas quelle station c'est
            assertEquals(Integer.valueOf(0xF2FF), FmLogo.codes(c).get(88_000));
        } finally { FmLogo.reset(); }
    }

    private static File file(File root, String name) throws Exception {
        try (java.util.stream.Stream<java.nio.file.Path> all = Files.walk(root.toPath())) {
            return all.filter(p -> p.getFileName().toString().equals(name)).findFirst().get().toFile();
        }
    }

    /** Portugal (MG4Dash #210) : logos nommés « PI_NOM.png », trouvés dans la page d'index du dossier du pays. */
    @Test public void namedFilesFromTheCountryFolderListing() {
        String dir = FmLogo.fmdxDir("PT");
        assertEquals("https://tef.noobish.eu/logos/POR/", dir);
        String html = "<html><head><title>Index of /logos/POR/</title></head><body><pre><a href=\"../\">../</a>\n"
                + "<a href=\"8201_RTPANTENA1.png\">8201_RTPANTENA1.png</a>   06-May-2026 13:54   62K\n"
                + "<a href=\"8203.svg\">8203.svg</a>   06-May-2026 13:54   7116\n"
                + "<a href=\"8204_ANTENA3.png\">8204_ANTENA3.png</a>   06-May-2026 13:54   12K\n"
                + "<a href=\"8221_R%C3%81DIORENASCEN%C3%87A.png\">8221_RÁDIORENASCENÇA.png</a>   06-May-2026 13:54   21K\n"
                + "<a href=\"82010.png\">82010.png</a>\n<a href=\"FFFF.png\">FFFF.png</a>\n</pre></body></html>";
        assertEquals(java.util.Collections.singletonList(dir + "8201_RTPANTENA1.png"), FmLogo.namedFiles(dir, html, 0x8201));
        assertEquals(java.util.Collections.singletonList(dir + "8221_R%C3%81DIORENASCEN%C3%87A.png"), FmLogo.namedFiles(dir, html, 0x8221));
        assertTrue(FmLogo.namedFiles(dir, html, 0x8203).isEmpty());   // 8203.svg : déjà essayé sous son nom simple
        assertTrue(FmLogo.namedFiles(dir, html, 0x8231).isEmpty());
        assertTrue(FmLogo.namedFiles(dir, null, 0x8201).isEmpty());
    }
}
