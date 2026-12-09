package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import org.junit.Test;
import java.io.File;
import java.io.FileInputStream;

/** Bundled EGM2008 Saudi subset + Gravsoft .gra import parsing. */
public class GeoidTest {

    private static byte[] read(java.io.InputStream in) throws Exception {
        java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
        byte[] b = new byte[8192]; int n; while ((n = in.read(b)) > 0) buf.write(b, 0, n);
        return buf.toByteArray();
    }

    @Test
    public void bundledGridMatchesNgaEgm2008() throws Exception {
        File f = new File("src/main/assets/geoid_egm2008_ksa.bin");
        byte[] b;
        try (FileInputStream in = new FileInputStream(f)) { b = read(in); }
        Geoid g = Geoid.parseBin(b, "EGM2008", false);
        assertNotNull(g);
        // Verified against the official NGA EGM2008 grid (via PROJ us_nga_egm08_25.tif):
        assertEquals(-7.3, g.undulation(24.71, 46.68), 0.2);   // Riyadh
        assertEquals(4.7, g.undulation(21.49, 39.19), 0.3);     // Jeddah
        assertEquals(-2.0, g.undulation(32.0, 53.0), 0.2);      // NE corner (Iraq border area)
    }

    @Test
    public void clampsOutsideGrid() throws Exception {
        File f = new File("src/main/assets/geoid_egm2008_ksa.bin");
        byte[] b;
        try (FileInputStream in = new FileInputStream(f)) { b = read(in); }
        Geoid g = Geoid.parseBin(b, "EGM2008", false);
        // Far outside must not throw and returns an edge value (documented clamp).
        double v = g.undulation(0, 0);
        assertTrue(Math.abs(v) < 200);
    }

    @Test
    public void parsesGravsoftGra() {
        // lat 16..17, lon 34..36, step 1deg; value = (lat-16)*10 + (lon-34), rows N->S, cols W->E
        StringBuilder sb = new StringBuilder("TEST GRID\n16.0 17.0 34.0 36.0\n1.0 1.0\n");
        for (int r = 0; r < 2; r++) for (int c = 0; c < 3; c++) sb.append(((1 - r) * 10 + c)).append(' ');
        Geoid g = Geoid.parseGra(sb.toString().getBytes(), "test.gra");
        assertNotNull(g);
        assertEquals(0.0, g.undulation(16.0, 34.0), 1e-9);
        assertEquals(11.0, g.undulation(17.0, 35.0), 1e-9);
        assertEquals(6.0, g.undulation(16.5, 35.0), 1e-9);      // bilinear midpoint
        assertEquals(11.0, g.undulation(20.0, 35.0), 1e-9);     // clamped to edge
    }
}
