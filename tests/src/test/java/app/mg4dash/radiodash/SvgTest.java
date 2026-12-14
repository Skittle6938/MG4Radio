package app.mg4dash.radiodash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/** Lecteur SVG des logos FM : vrais fichiers de la collection FM-DX, formes simples, refus de ce qui n'est pas compris. */
public class SvgTest {
    private static String res(String name) throws Exception {
        try (InputStream in = SvgTest.class.getResourceAsStream("/svg/" + name)) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
            return o.toString("UTF-8");
        }
    }

    @Test public void europe1() throws Exception {
        Svg s = Svg.parse(res("F213.svg"));
        assertNotNull(s);
        assertEquals(110f, s.width, 0.01f);     // viewBox, pas width="1100"
        assertEquals(40f, s.height, 0.01f);
        assertEquals(8, s.shapes.size());
        assertEquals(0xFF185DA8, s.shapes.get(0).color);   // le fond bleu
        for (Svg.Shape sh : s.shapes) for (float[] o : sh.ops) for (int i = 1; i < o.length; i += 2)
            assertTrue(o[i] >= -1 && o[i] <= 111 && o[i + 1] >= -1 && o[i + 1] <= 41);
    }

    @Test public void clipPathAndDefsAreNotDrawn() throws Exception {
        Svg s = Svg.parse(res("F220.svg"));   // NRJ : <g clip-path> et un <rect> dans <defs><clipPath>
        assertNotNull(s);
        assertEquals(4, s.shapes.size());
        assertNotNull(Svg.parse(res("F211.svg")));
    }

    @Test public void shapesTransformsAndColours() {
        Svg s = Svg.parse("<svg width='100' height='50'><g transform='translate(10,5) scale(2)' fill='#f00'>"
                + "<rect x='1' y='2' width='3' height='4'/><circle cx='0' cy='0' r='1' style='fill:rgb(0,128,255);fill-opacity:0.5'/>"
                + "<path d='M0 0h10v10H0z' fill='none'/></g></svg>");
        assertNotNull(s);
        assertEquals(2, s.shapes.size());
        float[] m = s.shapes.get(0).ops.get(0);
        assertEquals(12f, m[1], 0.001f);   // (1,2) × 2 + (10,5)
        assertEquals(9f, m[2], 0.001f);
        assertEquals(0xFFFF0000, s.shapes.get(0).color);
        assertEquals(0x800080FF, s.shapes.get(1).color);
    }

    @Test public void relativeAndSmoothCommands() {
        Svg s = Svg.parse("<svg viewBox='0 0 10 10'><path d='m1 1 2 0 0 2zM5 5c1 0 1 1 2 1s1 1 2 1q1 0 1 1t1 1a1 1 0 0 1 2 0'/></svg>");
        assertNotNull(s);
        float[] l = s.shapes.get(0).ops.get(1);   // « m1 1 2 0 » : le second couple est un trait relatif
        assertEquals(1f, l[0], 0f);
        assertEquals(3f, l[1], 0.001f);
        assertEquals(1f, l[2], 0.001f);
        float[] smooth = s.shapes.get(0).ops.get(6);   // S : premier point de contrôle = reflet du précédent (8,6)
        assertEquals(8f, smooth[1], 0.001f);
        assertEquals(6f, smooth[2], 0.001f);
    }

    /** Pas de logo plutôt qu'un logo faux. */
    @Test public void refusesWhatItDoesNotUnderstand() {
        assertNull(Svg.parse("<svg width='10' height='10'><defs><linearGradient id='g'/></defs><rect width='5' height='5' fill='url(#g)'/></svg>"));
        assertNull(Svg.parse("<svg width='10' height='10'><text>NRJ</text></svg>"));
        assertNull(Svg.parse("<svg width='10' height='10'><style>.a rect{fill:red}</style><rect class='a' width='5' height='5'/></svg>"));   // sélecteur composé
        assertNull(Svg.parse("<svg width='10' height='10'><image href='x.png'/></svg>"));
        assertNull(Svg.parse("<svg><rect width='5' height='5'/></svg>"));   // ni taille ni viewBox
        assertNull(Svg.parse("<html>404</html>"));
        assertNull(Svg.parse("<svg width='10' height='10'><path d='M0 0L1'/></svg>"));
        assertFalse(Svg.parse("<svg width='10' height='10'><rect width='5' height='5'/></svg>").shapes.isEmpty());
    }

    /** Feuille de style interne à règles de classe (Rádio Comercial, Portugal, 8203.svg) : couleurs de la classe. */
    @Test public void internalStylesheetWithClasses() {
        Svg s = Svg.parse("<svg viewBox='0 0 10 10'><defs><style>.st0{fill:#D3462D;}.st1,.st2{fill:#FFFFFF}</style></defs>"
                + "<rect class='st0' width='10' height='10'/><circle class='st1' cx='5' cy='5' r='2'/>"
                + "<rect class='st0' fill='#000' style='fill:#00f' x='1' y='1' width='1' height='1'/></svg>");
        assertNotNull(s);
        assertEquals(3, s.shapes.size());
        assertEquals(0xFFD3462D, s.shapes.get(0).color);
        assertEquals(0xFFFFFFFF, s.shapes.get(1).color);
        assertEquals(0xFF0000FF, s.shapes.get(2).color);   // style en ligne > classe > attribut
        // CDATA et commentaires, élément comme sélecteur
        assertNotNull(Svg.parse("<svg viewBox='0 0 4 4'><style type='text/css'><![CDATA[ /* x */ path{fill:red} ]]></style><path d='M0 0h4v4z'/></svg>"));
        // Ce qui n'est pas compris fait refuser le fichier
        assertNull(Svg.parse("<svg viewBox='0 0 4 4'><style>#a{fill:red}</style><path id='a' d='M0 0h4v4z'/></svg>"));
        assertNull(Svg.parse("<svg viewBox='0 0 4 4'><style>g .x{fill:red}</style><path class='x' d='M0 0h4v4z'/></svg>"));
        assertNull(Svg.parse("<svg viewBox='0 0 4 4'><style>@media print{.x{fill:red}}</style><path class='x' d='M0 0h4v4z'/></svg>"));
    }
}
