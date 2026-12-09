package com.bplus.surveynavigator;
import static org.junit.Assert.*;
import org.junit.Test;
public class R12ImportTest {
    private static String dxf(String ents) { return "0\nSECTION\n2\nENTITIES\n" + ents + "0\nENDSEC\n0\nEOF\n"; }
    @Test public void linesOnlyDxfIsImportable() {
        Importer.Result r = Importer.parseDxf(dxf("0\nLINE\n8\nL1\n10\n0\n20\n0\n11\n10\n21\n5\n"));
        assertTrue(r.points.isEmpty()); assertFalse(r.lines.isEmpty());
        assertFalse(PointsImport.nothingToImport(r));
    }
    @Test public void circleOnlyDxfIsImportable() {
        Importer.Result r = Importer.parseDxf(dxf("0\nCIRCLE\n8\nC\n10\n5\n20\n5\n40\n2\n"));
        assertTrue(r.points.isEmpty()); assertFalse(PointsImport.nothingToImport(r));
    }
    @Test public void textOnlyDxfIsImportable() {
        Importer.Result r = Importer.parseDxf(dxf("0\nTEXT\n8\nT\n10\n1\n20\n1\n40\n1\n1\nhello\n"));
        assertTrue(r.points.isEmpty()); assertFalse(PointsImport.nothingToImport(r));
    }
    @Test public void emptyDxfIsNothing() { assertTrue(PointsImport.nothingToImport(Importer.parseDxf(dxf("")))); }
    @Test public void collinearArcHasNoCircle() { assertNull(DrawGeo.arc3(0, 0, 5, 0, 10, 0)); assertNotNull(DrawGeo.arc3(0, 0, 5, 5, 10, 0)); }
    @Test public void pdfOfEmptyProjectDoesNotCrash() {
        byte[] b = PrintPdf.build(new java.util.ArrayList<Store.SPoint>(), new java.util.ArrayList<Store.SLine>(), new java.util.ArrayList<Store.SText>(), Crs.fromKey("EPSG:4326"), PrintPdf.PAPERS[0][0], PrintPdf.PAPERS[0][1], 0, "x");
        assertTrue(b.length > 100); assertEquals("%PDF", new String(b, 0, 4));
    }
    @Test public void verticesKeepZAndNeverInventZero() {
        Store.SLine l = new Store.SLine(); l.crs = "EPSG:4326"; l.layer = "RD";
        l.pts.add(new double[]{1, 2, 10.5}); l.pts.add(new double[]{3, 4}); l.pts.add(new double[]{5, 6, 0.0}); l.pts.add(new double[]{7, 8, Double.NaN});
        java.util.List<Store.SPoint> o = PointsImport.verticesToPoints(l, new java.util.HashSet<>(java.util.Arrays.asList("RD-1")));
        assertEquals(4, o.size()); assertEquals("RD-2", o.get(0).name);
        assertTrue(o.get(0).hasZ); assertEquals(10.5, o.get(0).z, 1e-9);
        assertFalse(o.get(1).hasZ); assertTrue(o.get(2).hasZ); assertEquals(0.0, o.get(2).z, 0); assertFalse(o.get(3).hasZ);
    }
    @Test public void dxfZRules() {
        String lw = dxf("0\nLWPOLYLINE\n8\nA\n90\n2\n70\n0\n38\n12.5\n10\n0\n20\n0\n10\n5\n20\n5\n");
        Importer.Line a = Importer.parseDxf(lw).lines.get(0); assertEquals(3, a.pts.get(0).length); assertEquals(12.5, a.pts.get(1)[2], 1e-9);
        String lw0 = dxf("0\nLWPOLYLINE\n8\nA\n90\n2\n70\n0\n38\n0\n10\n0\n20\n0\n10\n5\n20\n5\n");
        assertEquals(2, Importer.parseDxf(lw0).lines.get(0).pts.get(0).length);
        String p3 = dxf("0\nPOLYLINE\n8\nA\n66\n1\n70\n8\n0\nVERTEX\n8\nA\n10\n0\n20\n0\n30\n3.5\n0\nVERTEX\n8\nA\n10\n5\n20\n5\n30\n4.5\n0\nSEQEND\n");
        Importer.Line b = Importer.parseDxf(p3).lines.get(0); assertEquals(3.5, b.pts.get(0)[2], 1e-9); assertEquals(4.5, b.pts.get(1)[2], 1e-9);
        String p2 = dxf("0\nPOLYLINE\n8\nA\n66\n1\n70\n0\n10\n0\n20\n0\n30\n0\n0\nVERTEX\n8\nA\n10\n0\n20\n0\n0\nVERTEX\n8\nA\n10\n5\n20\n5\n0\nSEQEND\n");
        assertEquals(2, Importer.parseDxf(p2).lines.get(0).pts.get(0).length);
    }
    private static java.util.List<double[]> square(boolean ccw) {
        java.util.List<double[]> q = new java.util.ArrayList<>();
        q.add(new double[]{0, 0}); q.add(new double[]{10, 0}); q.add(new double[]{10, 10}); q.add(new double[]{0, 10});
        if (!ccw) java.util.Collections.reverse(q); return q;
    }
    private static boolean midsOutside(java.util.List<double[]> b) {
        int n = b.size();
        for (int i = 0; i < n; i++) {
            double[] u = b.get(i), v = b.get((i + 1) % n);
            java.util.List<double[]> seg = DrawGeo.bulgeSeg(u[0], u[1], v[0], v[1], DrawGeo.CLOUD_BULGE, 2);
            double[] m = seg.get(1); boolean inside = m[0] > 0 && m[0] < 10 && m[1] > 0 && m[1] < 10;
            if (inside) return false;
        }
        return true;
    }
    @Test public void cloudOutwardWhateverTheDrawingDirection() {
        for (boolean ccw : new boolean[]{true, false}) {
            assertTrue(midsOutside(DrawGeo.cloudBoundary(square(ccw), 1, true)));
            assertFalse(midsOutside(DrawGeo.cloudBoundary(square(ccw), 1, false)));
        }
    }
    @Test public void cloudSizeChangesArcCountAndKeepsCorners() {
        int s = DrawGeo.cloudBoundary(square(true), 0, true).size(), m = DrawGeo.cloudBoundary(square(true), 1, true).size(), l = DrawGeo.cloudBoundary(square(true), 2, true).size();
        assertTrue(s > m && m > l); assertTrue(l >= 4);
        java.util.List<double[]> b = DrawGeo.cloudBoundary(square(true), 1, true);
        for (double[] c : square(true)) { boolean f = false; for (double[] x : b) if (Math.abs(x[0] - c[0]) < 1e-9 && Math.abs(x[1] - c[1]) < 1e-9) f = true; assertTrue(f); }
    }
    @Test public void importedBulgeFollowsDxfSign() {
        String t = dxf("0\nLWPOLYLINE\n8\nA\n90\n3\n70\n0\n10\n0\n20\n0\n42\n1\n10\n10\n20\n0\n42\n0\n10\n10\n20\n10\n");
        Importer.Line l = Importer.parseDxf(t).lines.get(0); double miny = 0;
        for (double[] q : l.pts) miny = Math.min(miny, q[1]);
        assertTrue("semicircle must bulge below the chord (y < 0), min y = " + miny, miny < -4);
    }
}
