// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.util.*;

/** Hatches + DWG blocks (approved Dec 9): native B/I/F/h/d records, DXF HATCH, pattern clipping, JSON round trip. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class HatchTest {

    @Test public void dwgRecordsBlocksInsertsHatches() {
        String t = "V\t25\n"
            + "B\tTREE\t5.0\t5.0\nL\t0\t256\t0\t-1.0\t0.0\t1.0\t0.0\nI\t0\t256\t0\tSUB\t0.5\t0.5\t1.0\t1.0\t0.0\t1\t1\t0.0\t0.0\nb\n"
            + "B\tSUB\t0.0\t0.0\nL\t0\t256\t0\t0.0\t0.0\t2.0\t0.0\nb\n"
            + "I\tPLANTS\t256\t0\tTREE\t100.0\t200.0\t2.0\t3.0\t30.0\t2\t2\t10.0\t20.0\n"
            + "F\tHLYR\t1\t0\t0\tANSI31\t0.0\t2.0\nh\t4\t0.0\t0.0\t10.0\t0.0\t10.0\t10.0\t0.0\t10.0\nh\t4\t4.0\t4.0\t6.0\t4.0\t6.0\t6.0\t4.0\t6.0\nd\t45.0\t0.0\t0.0\t0.0\t0.5\t2\t0.8\t-0.2\n";
        DwgReader.Out o = DwgReader.parse(t);
        assertEquals(2, o.r.blocks.size());
        Importer.Block tree = o.r.blocks.get(0);
        assertEquals("TREE", tree.name); assertTrue(tree.baseRelative);
        assertEquals(1, tree.lines.size());
        assertEquals(1, tree.inserts.size());   // nested insert
        assertEquals("SUB", tree.inserts.get(0).name);
        assertEquals(1, o.r.inserts.size());
        Importer.Ins i = o.r.inserts.get(0);
        assertEquals("TREE", i.name); assertEquals(2, i.nc); assertEquals(2, i.nr);
        assertEquals(10.0, i.cs, 1e-9); assertEquals(20.0, i.rs, 1e-9);
        assertEquals(1, o.r.lines.size());
        Importer.Line h = o.r.lines.get(0);
        assertEquals("H", h.kind); assertFalse(h.hatchSolid); assertEquals("ANSI31", h.hatchPattern);
        assertEquals(2.0, h.hatchScale, 1e-9);
        assertEquals(4, h.pts.size());
        assertEquals(1, h.islands.size()); assertEquals(4, h.islands.get(0).size());
        assertEquals(1, h.hatchDefs.size());
        double[] d = h.hatchDefs.get(0);
        assertEquals(45.0, d[0], 1e-9); assertEquals(0.5, d[4], 1e-9); assertEquals(2, (int) d[5]);
        assertEquals(0.8, d[6], 1e-9); assertEquals(-0.2, d[7], 1e-9);
    }

    static final String DXF_HATCH =
        "0\nSECTION\n2\nENTITIES\n" +
        "0\nHATCH\n8\nSITE\n100\nAcDbHatch\n10\n0.0\n20\n0.0\n30\n0.0\n210\n0.0\n220\n0.0\n230\n1.0\n" +
        "2\nANSI31\n70\n0\n71\n0\n91\n1\n92\n7\n72\n0\n73\n1\n93\n4\n" +
        "10\n0.0\n20\n0.0\n10\n40.0\n20\n0.0\n10\n40.0\n20\n40.0\n10\n0.0\n20\n40.0\n" +
        "97\n0\n75\n0\n76\n1\n52\n0.0\n41\n1.0\n77\n0\n78\n1\n53\n45.0\n43\n0.0\n44\n0.0\n45\n0.0\n46\n1.0\n79\n0\n47\n0.0\n98\n0\n" +
        "0\nENDSEC\n0\nEOF\n";

    @Test public void dxfHatch() {
        Importer.Result r = Importer.parseDxf(DXF_HATCH);
        assertEquals(1, r.lines.size());
        Importer.Line h = r.lines.get(0);
        assertEquals("H", h.kind); assertEquals("SITE", h.layer);
        assertFalse(h.hatchSolid); assertEquals("ANSI31", h.hatchPattern);
        assertEquals(1.0, h.hatchScale, 1e-9);
        assertEquals(4, h.pts.size());
        assertEquals(1, h.hatchDefs.size());
        double[] d = h.hatchDefs.get(0);
        assertEquals(45.0, d[0], 1e-9); assertEquals(0.0, d[3], 1e-9); assertEquals(1.0, d[4], 1e-9); assertEquals(0, (int) d[5]);
    }

    static final String DXF_SOLID_ARC =
        "0\nSECTION\n2\nENTITIES\n" +
        "0\nHATCH\n8\n0\n2\nSOLID\n70\n1\n71\n0\n91\n1\n92\n0\n93\n2\n" +
        "72\n1\n10\n0.0\n20\n0.0\n11\n20.0\n21\n0.0\n" +
        "72\n2\n10\n10.0\n20\n0.0\n40\n10.0\n50\n0.0\n51\n180.0\n73\n1\n" +
        "97\n0\n75\n0\n76\n1\n52\n0.0\n41\n1.0\n77\n0\n78\n0\n98\n0\n" +
        "0\nENDSEC\n0\nEOF\n";

    @Test public void dxfSolidHatchArcEdge() {
        Importer.Result r = Importer.parseDxf(DXF_SOLID_ARC);
        assertEquals(1, r.lines.size());
        Importer.Line h = r.lines.get(0);
        assertTrue(h.hatchSolid);
        assertTrue("arc tessellated to more than the two edge endpoints", h.pts.size() > 5);
        double[] p0 = h.pts.get(0), pl = h.pts.get(h.pts.size() - 1);
        assertEquals(0.0, p0[0], 1e-9); assertEquals(20.0, h.pts.get(1)[0], 1e-9);
        assertEquals(0.0, pl[0], 1e-6);   // arc ends back at x=0
        assertTrue(h.hatchDefs.isEmpty());
    }

    @Test public void patternClipAndDashes() {
        List<List<double[]>> rings = new ArrayList<>();
        rings.add(Arrays.asList(new double[]{0,0}, new double[]{10,0}, new double[]{10,10}, new double[]{0,10}));
        Hatch.Def d = new Hatch.Def(); d.angle = 0; d.dx = 0; d.dy = 2.0;   // horizontal lines, 2 units apart
        List<double[]> segs = Hatch.segments(rings, Arrays.asList(d));
        assertEquals(4, segs.size());   // y = 2,4,6,8; lines exactly on the boundary are dropped (half-open vertex rule)
        for (double[] s : segs) { assertEquals(0.0, s[0], 1e-9); assertEquals(10.0, s[2], 1e-9); assertEquals(s[1], s[3], 1e-9); }
        // with an island: the middle band splits each crossing line in two
        rings.add(Arrays.asList(new double[]{4,0}, new double[]{6,0}, new double[]{6,10}, new double[]{4,10}));
        segs = Hatch.segments(rings, Arrays.asList(d));
        assertEquals(10, segs.size());   // 4 interior lines x2, plus the two boundary-exact lines drawn only where they border the filled region
        for (double[] s : segs) assertTrue("segments stop at the island", (s[2] <= 4 + 1e-9 && s[0] >= -1e-9) || s[0] >= 6 - 1e-9);
        // dashes: 2 on, 1 off over a 10-wide ring -> segments within each line
        rings.remove(1);
        d.dashes = new double[]{2, -1};
        segs = Hatch.segments(rings, Arrays.asList(d));
        assertTrue(segs.size() >= 12);   // 4 lines x 3+ dash pieces
        for (double[] s : segs) assertTrue(s[2] - s[0] <= 2 + 1e-9);
    }

    @Test public void storeJsonRoundTrip() {
        android.content.Context c0 = org.robolectric.RuntimeEnvironment.getApplication();
        c0.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").commit();
        MainActivity a = org.robolectric.Robolectric.buildActivity(MainActivity.class).setup().get();
        Store st = a.store;
        Store.SLine h = new Store.SLine(); h.crs = "GEO"; h.layer = "SITE"; h.closed = true; h.kind = "H";
        h.hatchSolid = false; h.hatchPattern = "ANSI31"; h.hatchAngle = 30; h.hatchScale = 2;
        h.pts.add(new double[]{0,0}); h.pts.add(new double[]{10,0}); h.pts.add(new double[]{10,10});
        h.islands.add(Arrays.asList(new double[]{4,4}, new double[]{6,4}, new double[]{6,6}));
        h.hatchDefs.add(new double[]{45, 0, 0, 0, 0.5, 2, 0.8, -0.2});
        st.lines.add(h);
        Store.SBlk bk = new Store.SBlk("TREE");
        Store.SIns ni = new Store.SIns(); ni.name = "SUB"; ni.e = 1; ni.n = 2; ni.sx = 2; ni.rot = 15;
        bk.inserts.add(ni);
        st.blocks.add(bk);
        st.edited(); st.saveView();
        Store st2 = new Store(a);
        Store.SLine h2 = st2.lines.get(0);
        assertTrue(h2.isHatch()); assertEquals("ANSI31", h2.hatchPattern);
        assertEquals(30, h2.hatchAngle, 1e-9); assertEquals(2, h2.hatchScale, 1e-9);
        assertEquals(1, h2.islands.size()); assertEquals(3, h2.islands.get(0).size());
        assertEquals(1, h2.hatchDefs.size()); assertEquals(-0.2, h2.hatchDefs.get(0)[7], 1e-9);
        assertEquals(1, st2.blocks.get(0).inserts.size());
        assertEquals(15, st2.blocks.get(0).inserts.get(0).rot, 1e-9);
    }
}
