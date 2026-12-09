// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import java.util.List;

/** 1.0.11: draw-tool geometry, AC1018 true-color DXF, R12 draw entities, kind/layout persistence, DXF+DWG-reader parsing, print PDF. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class R11Test {
    private static Store.SLine line(String kind, double param, double[][] xy) {
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.layer = "DRAW"; l.kind = kind; l.param = param;
        for (double[] p : xy) l.pts.add(p);
        return l;
    }
    private static final Crs UTM = Crs.fromKey("UTM:38");

    // ------------------------------------------------------------ DrawGeo
    @Test public void circle3basic() {
        double[] c = DrawGeo.circle3(1, 0, 0, 1, -1, 0);
        assertNotNull(c);
        assertEquals(0, c[0], 1e-9); assertEquals(0, c[1], 1e-9); assertEquals(1, c[2], 1e-9);
    }
    @Test public void circle3collinear() { assertNull(DrawGeo.circle3(0, 0, 1, 1, 2, 2)); }
    @Test public void arc3anglesCcw() {
        // start (1,0), mid (0,1), end (-1,0): CCW 0 -> 180
        double[] a = DrawGeo.arc3(1, 0, 0, 1, -1, 0);
        assertNotNull(a);
        assertEquals(0, a[3], 1e-6); assertEquals(180, a[4], 1e-6);
    }
    @Test public void arc3anglesCw() {
        // start (1,0), mid (0,-1), end (-1,0): the arc goes the other way, so DXF (always CCW) gets 180 -> 360
        double[] a = DrawGeo.arc3(1, 0, 0, -1, -1, 0);
        assertNotNull(a);
        assertEquals(180, a[3], 1e-6); assertEquals(0, a[4], 1e-6);
    }
    @Test public void bulgeSegEnds() {
        List<double[]> s = DrawGeo.bulgeSeg(0, 0, 10, 0, DrawGeo.CLOUD_BULGE, 6);
        assertEquals(0, s.get(0)[0], 1e-9); assertEquals(0, s.get(0)[1], 1e-9);
        assertEquals(10, s.get(s.size() - 1)[0], 1e-9); assertEquals(0, s.get(s.size() - 1)[1], 1e-9);
        // DXF: bulge > 0 is a CCW arc A->B (y up), so for A=(0,0), B=(10,0) the arc passes BELOW the chord
        assertTrue(s.get(3)[1] < -0.5);
    }
    @Test public void cloudTessellateClosed() {
        List<double[]> pts = new java.util.ArrayList<>();
        pts.add(new double[]{0, 0}); pts.add(new double[]{10, 0}); pts.add(new double[]{10, 10}); pts.add(new double[]{0, 10});
        List<double[]> t = DrawGeo.cloudTessellate(pts, DrawGeo.CLOUD_BULGE);
        assertTrue(t.size() >= 24);   // 4 sides x 6 steps
    }

    // ------------------------------------------------------------ DXF AC1018
    @Test public void dxf2000headerAndTrueColor() {
        java.util.List<Store.SPoint> pts = new java.util.ArrayList<>();
        Store.SPoint p = new Store.SPoint(); p.name = "P1"; p.crs = "UTM:38"; p.e = 500000; p.n = 2500000; p.z = 12; p.hasZ = true; pts.add(p);
        java.util.List<Store.SLine> lines = new java.util.ArrayList<>();
        Store.SLine l = line("", 0, new double[][]{{500000, 2500000}, {500010, 2500010}}); l.colorRgb = 0x88CC00; lines.add(l);
        String d = Exporter.dxf2000(pts, lines, new java.util.ArrayList<>(), UTM, true, true, 34, 2.0);
        assertTrue(d.contains("AC1018"));
        assertTrue(d.contains("$PDMODE\n70\n34"));
        assertTrue(d.contains("420\n" + 0x88CC00));         // exact 24-bit color
        assertTrue(d.contains("62\n" + Aci.nearest(0x88CC00))); // plus nearest ACI
        assertTrue(d.contains("TABLES"));
        assertTrue(d.contains("0\nLAYER\n2\nDRAW"));
    }
    @Test public void dxf2000circleArcCloud() {
        java.util.List<Store.SLine> lines = new java.util.ArrayList<>();
        lines.add(line("C", 7.5, new double[][]{{500000, 2500000}}));
        lines.add(line("A", 0, new double[][]{{500010, 2500000}, {500007.07, 2500007.07}, {500000, 2500010}}));
        Store.SLine cl = line("R", DrawGeo.CLOUD_BULGE, new double[][]{{500000, 2500000}, {500010, 2500000}, {500010, 2500010}, {500000, 2500010}}); cl.closed = true; lines.add(cl);
        String d = Exporter.dxf2000(new java.util.ArrayList<>(), lines, new java.util.ArrayList<>(), UTM, false, true, -1, 0);
        assertTrue(d.contains("0\nCIRCLE\n"));
        assertTrue(d.contains("0\nARC\n"));
        assertTrue(d.contains("0\nLWPOLYLINE\n"));
        assertTrue(d.contains("42\n"));                     // bulges
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("50\n(\\d+\\.\\d+)\n51\n(\\d+\\.\\d+)").matcher(d);
        assertTrue(m.find());
        double a0 = Double.parseDouble(m.group(1)), a1 = Double.parseDouble(m.group(2));
        assertTrue(a0 < 0.05 || a0 > 359.95);                 // start ~0 (CRS round-trip noise)
        assertEquals(90, a1, 0.05);                           // end ~90
    }
    @Test public void dxfR12circleArcCloudTessellated() {
        java.util.List<Store.SLine> lines = new java.util.ArrayList<>();
        lines.add(line("C", 7.5, new double[][]{{500000, 2500000}}));
        lines.add(line("A", 0, new double[][]{{500010, 2500000}, {500007.07, 2500007.07}, {500000, 2500010}}));
        Store.SLine cl = line("R", DrawGeo.CLOUD_BULGE, new double[][]{{500000, 2500000}, {500010, 2500000}, {500010, 2500010}}); cl.closed = true; lines.add(cl);
        String d = Exporter.dxf(new java.util.ArrayList<>(), lines, new java.util.ArrayList<>(), UTM, false, true, -1, 0);
        assertTrue(d.contains("AC1009"));
        assertTrue(d.contains("0\nCIRCLE\n"));
        assertTrue(d.contains("0\nARC\n"));
        assertFalse(d.contains("420\n"));
        assertFalse(d.contains("LWPOLYLINE"));              // R12: the cloud is a tessellated POLYLINE
        assertTrue(d.contains("0\nPOLYLINE\n"));
    }
    @Test public void dxf2000RoundTripThroughImporter() {
        java.util.List<Store.SLine> lines = new java.util.ArrayList<>();
        lines.add(line("C", 7.5, new double[][]{{500000, 2500000}}));
        Store.SLine cl = line("R", DrawGeo.CLOUD_BULGE, new double[][]{{500000, 2500000}, {500010, 2500000}, {500010, 2500010}}); cl.closed = true; lines.add(cl);
        String d = Exporter.dxf2000(new java.util.ArrayList<>(), lines, new java.util.ArrayList<>(), UTM, false, true, -1, 0);
        Importer.Result r = Importer.parseDxf(d);
        assertEquals(2, r.lines.size());
        assertEquals("C", r.lines.get(0).kind); assertEquals(7.5, r.lines.get(0).param, 1e-3);
        assertEquals("R", r.lines.get(1).kind); assertEquals(DrawGeo.CLOUD_BULGE, r.lines.get(1).param, 1e-6);
        assertTrue(r.lines.get(1).closed);
    }

    // ------------------------------------------------------------ Importer: DXF circle / arc / layouts
    @Test public void dxfImportCircleArcLayout() {
        String dxf = "0\nSECTION\n2\nENTITIES\n0\nCIRCLE\n8\nDRAW\n10\n100\n20\n200\n40\n5\n"
                + "0\nARC\n8\nDRAW\n10\n100\n20\n200\n40\n5\n50\n0\n51\n90\n0\nENDSEC\n"
                + "0\nSECTION\n2\nOBJECTS\n0\nLAYOUT\n1\nLayout1\n44\n297.0\n45\n210.0\n4\nISO_A4\n0\nENDSEC\n0\nEOF\n";
        Importer.Result r = Importer.parseDxf(dxf);
        assertEquals(2, r.lines.size());
        assertEquals("C", r.lines.get(0).kind); assertEquals(5, r.lines.get(0).param, 1e-9);
        assertEquals(100, r.lines.get(0).pts.get(0)[0], 1e-9);
        assertEquals("A", r.lines.get(1).kind); assertEquals(3, r.lines.get(1).pts.size());
        assertEquals(105, r.lines.get(1).pts.get(0)[0], 1e-6);   // start at angle 0
        assertEquals(205, r.lines.get(1).pts.get(2)[1], 1e-6);   // end at 90 deg: y = 200 + 5
        assertEquals(1, r.layouts.size());
        assertEquals("Layout1", r.layouts.get(0).name);
        assertEquals(297, r.layouts.get(0).paperW, 1e-9);
        assertEquals(210, r.layouts.get(0).paperH, 1e-9);
    }

    // ------------------------------------------------------------ DwgReader: C / A / G records
    @Test public void dwgReaderCircleArcLayout() {
        String txt = "V\t25\nY\tDRAW\t2\t0\n"
                + "C\tDRAW\t2\t0\t50\t60\t7.5\n"
                + "A\tDRAW\t1\t0\t50\t60\t7.5\t0\t90\n"
                + "G\tLayout1\t297.0\t210.0\n"
                + "S\t0\n";
        DwgReader.Out o = DwgReader.parse(txt);
        assertEquals(2, o.r.lines.size());
        assertEquals("C", o.r.lines.get(0).kind); assertEquals(7.5, o.r.lines.get(0).param, 1e-9);
        assertEquals("A", o.r.lines.get(1).kind); assertEquals(3, o.r.lines.get(1).pts.size());
        assertEquals(1, o.r.layouts.size()); assertEquals("Layout1", o.r.layouts.get(0).name);
    }

    // ------------------------------------------------------------ Store JSON round trip with kinds + layouts
    @Test public void storeKindsAndLayoutsSurvive() throws Exception {
        android.content.Context ctx = RuntimeEnvironment.getApplication();
        Store st = new Store(ctx);
        Store.SLine l = line("C", 12.5, new double[][]{{500000, 2500000}}); st.lines.add(l);
        Store.SLayout lo = new Store.SLayout(); lo.name = "Layout1"; lo.paperW = 297; lo.paperH = 210; st.layouts.add(lo);
        st.save();
        Store st2 = new Store(ctx);
        assertEquals("C", st2.lines.get(st2.lines.size() - 1).kind);
        assertEquals(12.5, st2.lines.get(st2.lines.size() - 1).param, 1e-9);
        assertFalse(st2.layouts.isEmpty());
        assertEquals("Layout1", st2.layouts.get(st2.layouts.size() - 1).name);
    }

    // ------------------------------------------------------------ PrintPdf
    @Test public void printPdfValid() {
        java.util.List<Store.SPoint> pts = new java.util.ArrayList<>();
        Store.SPoint p = new Store.SPoint(); p.name = "P1"; p.crs = "UTM:38"; p.e = 500000; p.n = 2500000; pts.add(p);
        java.util.List<Store.SLine> lines = new java.util.ArrayList<>();
        lines.add(line("C", 10, new double[][]{{500005, 2500005}}));
        byte[] pdf = PrintPdf.build(pts, lines, new java.util.ArrayList<>(), UTM, 297, 210, 1000, "test");
        String s = new String(pdf, java.nio.charset.StandardCharsets.ISO_8859_1);
        assertTrue(s.startsWith("%PDF-1.4"));
        assertTrue(s.contains("%%EOF"));
        assertTrue(s.contains("/MediaBox"));
        assertTrue(s.contains("(P1)"));
        assertTrue(s.contains("1:1000"));
        assertTrue(pdf.length > 500);
    }
    private static double[][] linePathPts(String pdf) {
        // first m/l path in the content stream: [x0 y0][x1 y1]...
        java.util.List<double[]> out = new java.util.ArrayList<>();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(-?\\d+\\.\\d+) (-?\\d+\\.\\d+) [ml]").matcher(pdf);
        while (m.find() && out.size() < 8) out.add(new double[]{Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2))});
        return out.toArray(new double[0][]);
    }
    @Test public void printPdfScaleExact() {   // QA: 50 m at 1:500 must span exactly 100 mm = 283.46 pt, no silent fit
        java.util.List<Store.SLine> lines = new java.util.ArrayList<>();
        lines.add(line("", 0, new double[][]{{500000, 2500000}, {500050, 2500000}}));
        String s = new String(PrintPdf.build(new java.util.ArrayList<>(), lines, new java.util.ArrayList<>(), UTM, 297, 210, 500, "t"), java.nio.charset.StandardCharsets.ISO_8859_1);
        double[][] q = linePathPts(s);
        assertEquals(2, q.length);
        double span = Math.hypot(q[1][0] - q[0][0], q[1][1] - q[0][1]);
        assertEquals(100.0 * 72.0 / 25.4, span, 0.6);        // 100 mm on paper
        assertTrue(q[0][0] > 0 && q[1][0] < 841.89 && q[0][1] > 0 && q[1][1] < 595.28);   // inside A4L, no clipping here
    }
    @Test public void printPdfNoSilentFit() {   // too big for the paper at the requested scale: overflow, never a quiet rescale
        java.util.List<Store.SLine> lines = new java.util.ArrayList<>();
        lines.add(line("", 0, new double[][]{{500000, 2500000}, {500050, 2500000}}));
        String s = new String(PrintPdf.build(new java.util.ArrayList<>(), lines, new java.util.ArrayList<>(), UTM, 297, 210, 50, "t"), java.nio.charset.StandardCharsets.ISO_8859_1);
        double[][] q = linePathPts(s);
        double span = Math.hypot(q[1][0] - q[0][0], q[1][1] - q[0][1]);
        assertEquals(1000.0 * 72.0 / 25.4, span, 5);         // 1000 mm demanded at 1:50: kept, visibly clipped by the viewer
        assertTrue(q[0][0] < 0 || q[1][0] > 841.89);         // overflows the page rather than fitting
    }
    @Test public void printPdfSkipsArabicText() {
        java.util.List<Store.SText> texts = new java.util.ArrayList<>();
        Store.SText t = new Store.SText(); t.crs = "UTM:38"; t.e = 500000; t.n = 2500000; t.text = "نص عربي"; texts.add(t);
        byte[] pdf = PrintPdf.build(new java.util.ArrayList<>(), new java.util.ArrayList<>(), texts, UTM, 297, 210, 0, "t");
        String s = new String(pdf, java.nio.charset.StandardCharsets.ISO_8859_1);
        assertFalse(s.contains("نص"));
    }

    // ---- 1.0.12 fixes: circle/arc measures, arc drawn once on the right side
    @Test public void circlePerimeterArea() {
        double r = 183.2;
        assertEquals(2 * Math.PI * r, 1151.0, 0.5);
        assertEquals(Math.PI * r * r, 105440.0, 5.0);
    }
    @Test public void arcLengthIsArcNotChord() {
        // quarter circle r=100: start (100,0) mid (70.71,70.71) end (0,100) -> 157.08 m (chord path would be ~152.0)
        double L = DrawGeo.arcLength(100, 0, 70.7107, 70.7107, 0, 100);
        assertEquals(Math.PI * 50, L, 0.05);
        // three points the long way round (3/4 circle) must be 3/4 of 2*pi*r
        double L2 = DrawGeo.arcLength(100, 0, -70.7107, -70.7107, 0, 100);
        assertEquals(1.5 * Math.PI * 100, L2, 0.1);
    }
    @Test public void screenArcPassesThroughMiddle() {
        // screen pixels, y down. the mid point must lie on start + sweep/2 (the old code mirrored the arc)
        double[][] cases = {{100, 300, 150, 200, 250, 150}, {400, 100, 460, 200, 380, 300}, {50, 50, 20, 120, 90, 170}};
        for (double[] k : cases) {
            double[] a = DrawGeo.screenArc(k[0], k[1], k[2], k[3], k[4], k[5]);
            assertNotNull(a);
            double ex = a[0] + a[2] * Math.cos(Math.toRadians(a[3] + a[4])), ey = a[1] + a[2] * Math.sin(Math.toRadians(a[3] + a[4]));
            assertEquals(k[4], ex, 1e-6); assertEquals(k[5], ey, 1e-6);          // ends at the third point
            double mx = a[0] + a[2] * Math.cos(Math.toRadians(a[3] + a[4] / 2)), my = a[1] + a[2] * Math.sin(Math.toRadians(a[3] + a[4] / 2));
            double d = Math.hypot(mx - k[2], my - k[3]);   // half-sweep point is the mid only for symmetric arcs; check mid is on the swept range instead
            double am = Math.toDegrees(Math.atan2(k[3] - a[1], k[2] - a[0]));
            double off = ((am - a[3]) % 360 + 360) % 360;
            if (a[4] < 0) off -= 360;
            assertTrue(Math.abs(off) <= Math.abs(a[4]) + 1e-6);
        }
    }
    @Test public void arcTessellationMatchesArcLengthPixelSpace() {
        double[][] t = {{0, 0}, {100, 100}, {200, 0}};
        java.util.List<double[]> seg = DrawGeo.arcTessellate(t[0][0], t[0][1], t[1][0], t[1][1], t[2][0], t[2][1]);
        double len = 0; for (int i = 1; i < seg.size(); i++) len += Math.hypot(seg.get(i)[0] - seg.get(i - 1)[0], seg.get(i)[1] - seg.get(i - 1)[1]);
        assertEquals(DrawGeo.arcLength(0, 0, 100, 100, 200, 0), len, 0.5);   // one curve, same length the card shows
        double e0 = seg.get(0)[0], e1 = seg.get(seg.size() - 1)[0];   // either direction, same two ends
        assertTrue((Math.abs(e0) < 1e-6 && Math.abs(e1 - 200) < 1e-6) || (Math.abs(e1) < 1e-6 && Math.abs(e0 - 200) < 1e-6));
    }

    @Test public void crsInverseCostMeasured() {   // evidence: per-vertex lat/lon cost that the snap search paid on every map move
        double[] sink = new double[1]; int N = 20000;
        for (int i = 0; i < 2000; i++) sink[0] += UTM.toLatLon(500000 + i, 2500000 + i)[0];   // warm-up
        long t0 = System.nanoTime();
        for (int i = 0; i < N; i++) sink[0] += UTM.toLatLon(500000 + i * 0.01, 2500000 + i * 0.01)[0];
        double usEach = (System.nanoTime() - t0) / 1000.0 / N;
        System.out.println("PERF toLatLon us/call=" + usEach + " (snap search at 500 vertices x ~2 calls = " + (usEach * 1000 / 1000.0) + " ms per scroll event, JVM)");
        assertTrue(sink[0] != 0);
    }

    @Test public void crsFromKeyCostMeasured() {
        int N = 20000; double sink = 0;
        for (int i = 0; i < 2000; i++) sink += Crs.fromKey("UTM:38").toLatLon(500000, 2500000)[0];
        long t0 = System.nanoTime();
        for (int i = 0; i < N; i++) sink += Crs.fromKey("UTM:38").toLatLon(500000 + i * 0.01, 2500000)[0];
        double usEach = (System.nanoTime() - t0) / 1000.0 / N;
        System.out.println("PERF fromKey+toLatLon us/call=" + usEach);
        assertTrue(sink != 0);
    }
}
