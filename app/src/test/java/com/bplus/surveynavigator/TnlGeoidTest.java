// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import org.junit.Assume;
import org.junit.Test;

/** TNL GRID FILE reader (his receiver's EGMKSA_25.ggf, Dec 10): header parse, bilinear, sentinel voids.
    The durable tests use a synthetic grid; the real file locks the reported sample values when present. */
public class TnlGeoidTest {
    private static byte[] tnl(String label, double lat0, double lat1, double lon0, double lon1, double dlat, double dlon, int rows, int cols, float[] vals) {
        ByteBuffer b = ByteBuffer.allocate(162 + 4 * vals.length).order(ByteOrder.LITTLE_ENDIAN);
        b.position(0); b.putShort((short) 1); b.put("TNL GRID FILE".getBytes()); b.put((byte) 0);
        byte[] lb = new byte[32]; byte[] src = label.getBytes(); System.arraycopy(src, 0, lb, 0, Math.min(31, src.length));
        b.position(16); b.put(lb);
        b.position(0x30); b.putDouble(lat0); b.putDouble(lat1); b.putDouble(lon0); b.putDouble(lon1); b.putDouble(dlat); b.putDouble(dlon);
        b.position(0x60); b.putInt(rows); b.putInt(cols);
        b.position(162); for (float v : vals) b.putFloat(v);
        return b.array();
    }

    @Test public void headerAndNodesParse() {
        // 3x3 grid, lat 10..12, lon 20..24, step 1 x 2 (aniso path)
        float[] v = {1, 2, 3, 4, 5, 6, 7, 8, 9};
        Geoid g = Geoid.parseTnl(tnl("TEST-GRID", 10, 12, 20, 24, 1, 2, 3, 3, v));
        assertEquals("TEST-GRID", g.name);
        assertTrue(g.custom); assertTrue(g.tnl);
        assertEquals(3, g.rows); assertEquals(3, g.cols);
        // NW corner node (row 0) = 1.0 m at lat 12, lon 20
        assertEquals(1.0, g.undulation(12, 20), 0.001);
        // SE corner node = 9.0 at lat 10, lon 24
        assertEquals(9.0, g.undulation(10, 24), 0.001);
        // exact middle node = 5.0 at lat 11, lon 22
        assertEquals(5.0, g.undulation(11, 22), 0.001);
        // halfway between middle(5) and east-middle(6): bilinear at lat 11, lon 23 -> 5.5
        assertEquals(5.5, g.undulation(11, 23), 0.001);
        // halfway between middle(5) and south-middle(8): lat 10.5, lon 22 -> 6.5
        assertEquals(6.5, g.undulation(10.5, 22), 0.001);
    }

    @Test public void sentinelNodeIsVoidAndAveragedOut() {
        float[] v = {1, 2, 3, 4, 3.3e21f, 6, 7, 8, 9};   // middle node void, like his file's corner node
        Geoid g = Geoid.parseTnl(tnl("VOID", 10, 12, 20, 24, 1, 2, 3, 3, v));
        // at the void node itself: average of the 4 corners of the surrounding cells... our rule: average of the valid corners of the cell
        double at = g.undulation(11, 22);
        assertTrue("never the sentinel value", Math.abs(at) < 100);
        // cell NW of the void: corners 1,2,4,void -> average of 1,2,4 = 2.333 at the cell centre-ish
        assertEquals((1 + 2 + 4) / 3.0, g.undulation(11.5, 21), 0.01);
    }

    @Test public void rejectsNonTnl() {
        try { Geoid.parseTnl("not a grid at all, just text".getBytes()); fail(); }
        catch (IllegalArgumentException expected) { }
    }

    @Test public void realFileLocksReportedSamples() throws Exception {
        File f = new File("/downloads/file-d00c031a.bin");
        Assume.assumeTrue("receiver file present only during the analysis round", f.exists());
        Geoid g = Geoid.parseTnl(Files.readAllBytes(f.toPath()));
        assertEquals("EGM-KSA-2.5", g.name);
        assertEquals(364, g.rows); assertEquals(524, g.cols);
        assertEquals(-10.346, g.undulation(24.71, 46.68), 0.01);   // Riyadh
        assertEquals(12.644, g.undulation(21.49, 39.19), 0.01);    // Jeddah
        assertEquals(11.568, g.undulation(21.42, 39.83), 0.01);    // Makkah
        assertEquals(8.258, g.undulation(24.47, 39.61), 0.01);     // Madinah
        // the SE-corner sentinel cell stays finite
        assertTrue(Math.abs(g.undulation(16.63, 55.83)) < 100);
    }
}
