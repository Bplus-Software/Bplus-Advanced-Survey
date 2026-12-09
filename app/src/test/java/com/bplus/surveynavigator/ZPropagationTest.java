// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.content.Context;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** Z must survive every path that creates or moves points: import, store, midpoint insert, vertices-as-points, export. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class ZPropagationTest {

    @Test public void midVertexInterpolatesOnlyWhenBothEndsHaveZ() {
        double[] a = {0, 0, 100}, b = {10, 10, 104}, c = {10, 10};
        double[] m = CadUi.midVertex(a, b);
        assertEquals(3, m.length); assertEquals(102, m[2], 1e-9);
        assertEquals(2, CadUi.midVertex(a, c).length);
        assertEquals(2, CadUi.midVertex(c, c).length);
    }

    @Test public void csvThreeColumnsMarkZ() {
        Importer.Result r = Importer.parseCsv("P1,553000,2734000,101.25\nP2,553100,2734100\n");
        assertEquals(2, r.points.size());
        assertTrue(r.points.get(0).hz); assertEquals(101.25, r.points.get(0).z, 1e-9);
        assertFalse(r.points.get(1).hz);
    }

    @Test public void dxfLwPolylineElevationReachesVertices() {
        String dxf = "0\nSECTION\n2\nENTITIES\n0\nLWPOLYLINE\n8\n0\n38\n102.5\n90\n2\n70\n0\n10\n100.0\n20\n200.0\n10\n150.0\n20\n250.0\n0\nENDSEC\n0\nEOF\n";
        Importer.Result r = Importer.parseDxf(dxf);
        assertEquals(1, r.lines.size());
        assertEquals(3, r.lines.get(0).pts.get(0).length);
        assertEquals(102.5, r.lines.get(0).pts.get(0)[2], 1e-9);
        assertEquals(102.5, r.lines.get(0).pts.get(1)[2], 1e-9);
    }

    @Test public void dxfPolylineVertexZ() {
        String dxf = "0\nSECTION\n2\nENTITIES\n0\nPOLYLINE\n8\n0\n66\n1\n70\n0\n30\n55.0\n0\nVERTEX\n8\n0\n10\n1.0\n20\n2.0\n0\nVERTEX\n8\n0\n10\n3.0\n20\n4.0\n30\n7.5\n0\nSEQEND\n0\nENDSEC\n0\nEOF\n";
        Importer.Result r = Importer.parseDxf(dxf);
        assertEquals(1, r.lines.size());
        List<double[]> pts = r.lines.get(0).pts;
        assertEquals(55.0, pts.get(0)[2], 1e-9);
        assertEquals(7.5, pts.get(1)[2], 1e-9);
    }

    @Test public void dxfPointEntityZ() {
        String dxf = "0\nSECTION\n2\nENTITIES\n0\nPOINT\n8\n0\n10\n553000.0\n20\n2734000.0\n30\n612.5\n0\nENDSEC\n0\nEOF\n";
        Importer.Result r = Importer.parseDxf(dxf);
        assertEquals(1, r.points.size());
        assertTrue(r.points.get(0).hz);
        assertEquals(612.5, r.points.get(0).z, 1e-9);
    }

    @Test public void storeRoundTripsZ() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        Store s = new Store(c);
        int before = s.points.size();
        Store.SPoint p = new Store.SPoint(); p.name = "ZZ1"; p.e = 553000; p.n = 2734000; p.z = 612.5; p.hasZ = true; p.crs = "UTM:38";
        s.points.add(p);
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38";
        l.pts.add(new double[]{553000, 2734000, 101.25}); l.pts.add(new double[]{553100, 2734100});
        s.lines.add(l);
        s.save();
        Store s2 = new Store(c);
        Store.SPoint q = null;
        for (Store.SPoint x : s2.points) if ("ZZ1".equals(x.name)) q = x;
        assertNotNull(q); assertTrue(q.hasZ); assertEquals(612.5, q.z, 1e-9);
        boolean found = false;
        for (Store.SLine x : s2.lines) if (x.pts.size() == 2 && x.pts.get(0).length == 3) { found = true; assertEquals(101.25, x.pts.get(0)[2], 1e-9); assertEquals(2, x.pts.get(1).length); }
        assertTrue(found);
    }

    @Test public void csvExportLeavesZEmptyWhenUnknown() {
        List<Store.SPoint> pts = new ArrayList<>();
        Store.SPoint p = new Store.SPoint(); p.name = "A"; p.e = 553000; p.n = 2734000; p.crs = "UTM:38"; pts.add(p);
        Store.SPoint q = new Store.SPoint(); q.name = "B"; q.e = 553100; q.n = 2734100; q.z = 101.25; q.hasZ = true; q.crs = "UTM:38"; pts.add(q);
        String csv = Exporter.csv(pts, Crs.fromKey("UTM:38"));
        String[] rows = csv.trim().split("\n");
        assertTrue(rows[1].endsWith(","));
        assertTrue(rows[2].endsWith(",101.250"));
    }

    @Test public void dxfExportWritesLineVertexZ() {
        List<Store.SPoint> pts = new ArrayList<>();
        List<Store.SLine> lines = new ArrayList<>();
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38";
        l.pts.add(new double[]{553000, 2734000, 101.25}); l.pts.add(new double[]{553100, 2734100});
        lines.add(l);
        String dxf = Exporter.dxf(pts, lines, Crs.fromKey("UTM:38"));
        assertTrue(dxf.contains("30\n101.250"));
        assertTrue(dxf.contains("30\n0"));
    }

    @Test public void dwgW3KeepsPerVertexZAndNan() {
        String t = "V\t25\nW3\tROAD\t0\t0\t0\t3\t0\t0\t10.25\t5\t5\tnan\t10\t0\t12.75\nW\tFLAT\t0\t0\t0\t2\t0\t0\t1\t1\nS\t0\n";
        DwgReader.Out o = DwgReader.parse(t);
        assertEquals(2, o.r.lines.size());
        double[] a = o.r.lines.get(0).pts.get(0), b = o.r.lines.get(0).pts.get(1), c = o.r.lines.get(0).pts.get(2);
        assertEquals(3, a.length); assertEquals(10.25, a[2], 1e-9);
        assertEquals(2, b.length);
        assertEquals(12.75, c[2], 1e-9);
        assertEquals(2, o.r.lines.get(1).pts.get(0).length);
    }

    @Test public void dwgSpecEmitsW3OnlyWhenAVertexHasZ() {
        Store.SLine z = new Store.SLine(); z.crs = "EPSG:4326"; z.layer = "A"; z.pts.add(new double[]{46.0, 24.0, 600.5}); z.pts.add(new double[]{46.001, 24.001});
        Store.SLine f = new Store.SLine(); f.crs = "EPSG:4326"; f.layer = "B"; f.pts.add(new double[]{46.0, 24.0}); f.pts.add(new double[]{46.001, 24.001});
        List<Store.SLine> ls = new ArrayList<>(); ls.add(z); ls.add(f);
        String spec = Exporter.dwgSpec(new ArrayList<>(), ls, new ArrayList<>(), Crs.fromKey("EPSG:4326"), false, true);
        String[] rows = spec.split("\n");
        assertTrue(rows[0].startsWith("W3\tA\t0\t0\t0\t2\t")); assertTrue(rows[0].contains("600.500")); assertTrue(rows[0].endsWith("nan"));
        assertTrue(rows[1].startsWith("W\tB\t"));
    }
}
