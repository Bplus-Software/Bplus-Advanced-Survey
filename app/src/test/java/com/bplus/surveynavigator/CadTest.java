// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.content.Context;
import java.io.File;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class CadTest {
    private static List<double[]> square(Crs c, double e0, double n0, double s) {
        List<double[]> o = new ArrayList<>();
        double[][] d = {{0, 0}, {s, 0}, {s, s}, {0, s}};
        for (double[] q : d) o.add(c.toLatLon(e0 + q[0], n0 + q[1]));
        return o;
    }

    @Test public void measureSquare() {
        Crs c = Crs.fromKey("UTM:38"); List<double[]> sq = square(c, 553000, 2734000, 100);
        assertEquals(10000, Geo.area(sq), 15);          // 100 x 100 m (UTM scale factor 0.9996 -> within 0.2%)
        assertEquals(400, Geo.length(sq, true), 1);
        assertEquals(300, Geo.length(sq, false), 1);
        assertEquals(1.0, Geo.toUnit(Geo.area(sq), 1), 0.002);
    }

    @Test public void moveRotateScale() {
        Crs c = Crs.fromKey("UTM:38"); List<double[]> sq = square(c, 553000, 2734000, 100);
        List<double[]> mv = Geo.move(sq, 30, -20);
        double[] o = Geo.local(sq.get(0), mv.get(0)); assertEquals(30, o[0], 0.01); assertEquals(-20, o[1], 0.01);
        assertEquals(Geo.area(sq), Geo.area(mv), 0.5);
        List<double[]> r = Geo.rotate(sq, 90); assertEquals(Geo.area(sq), Geo.area(r), 0.5);
        // rotating 360 returns to start
        List<double[]> r4 = Geo.rotate(Geo.rotate(Geo.rotate(Geo.rotate(sq, 90), 90), 90), 90);
        assertEquals(0, Geo.local(sq.get(1), r4.get(1))[0], 0.01); assertEquals(0, Geo.local(sq.get(1), r4.get(1))[1], 0.01);
        assertEquals(Geo.area(sq) * 4, Geo.area(Geo.scale(sq, 2)), 3);
        assertEquals(5, Geo.distToSegment(sq.get(0), sq.get(1), Geo.move(Arrays.asList(sq.get(0)), 50, 5).get(0)), 0.4); // grid vs true north differ by convergence
    }

    @Test public void draftDiscardAndSave() throws Exception {
        Context c = RuntimeEnvironment.getApplication(); c.getSharedPreferences("sn", 0).edit().putString("lang", "en").commit();
        Store s = new Store(c); assertFalse(s.dirty);
        s.pushUndo(); Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.layer = "DRAW"; l.pts.add(new double[]{553000, 2734000}); l.pts.add(new double[]{553050, 2734000}); s.lines.add(l); s.edited();
        assertTrue(s.dirty);
        // crash and restart: draft is restored, still unsaved
        Store s2 = new Store(c); assertEquals(1, s2.lines.size()); assertTrue(s2.dirty);
        // Don't save -> gone, and gone after another restart
        s2.discard(); assertEquals(0, s2.lines.size()); assertFalse(s2.dirty);
        assertEquals(0, new Store(c).lines.size());
        // edit then Save -> stays after restart
        s2.pushUndo(); s2.lines.add(l); s2.edited(); s2.save(); assertFalse(s2.dirty);
        Store s3 = new Store(c); assertEquals(1, s3.lines.size()); assertFalse(s3.dirty);
        // undo / redo
        s3.pushUndo(); s3.lines.clear(); s3.edited(); assertEquals(0, s3.lines.size());
        assertTrue(s3.undo()); assertEquals(1, s3.lines.size()); assertTrue(s3.redo()); assertEquals(0, s3.lines.size());
        // edits on one project do not touch another
        s3.discard();
        String first = s3.currentId(); s3.create("Second", "UTM:37"); s3.pushUndo(); Store.SText tx = new Store.SText(); tx.crs = "UTM:37"; tx.e = 500000; tx.n = 2700000; tx.text = "hi"; tx.layer = "TEXT"; s3.texts.add(tx); s3.hidden.add("X"); s3.save();
        s3.switchTo(first); assertEquals(0, s3.texts.size()); assertTrue(s3.hidden.isEmpty());
        s3.switchTo(s3.projects().get(0).id.equals(first) ? s3.projects().get(1).id : s3.projects().get(0).id);
        assertEquals(1, s3.texts.size()); assertTrue(s3.hidden.contains("X"));
    }

    @Test public void dxfRoundTripKeepsEditsAndTexts() {
        Crs crs = Crs.fromKey("UTM:38");
        List<Store.SPoint> pts = new ArrayList<>(); Store.SPoint p = new Store.SPoint(); p.name = "P1"; p.e = 553000; p.n = 2734000; p.crs = "UTM:38"; p.layer = "CTRL"; pts.add(p);
        List<Store.SLine> ls = new ArrayList<>(); Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.layer = "DRAW"; l.closed = true;
        l.pts.add(new double[]{553000, 2734000}); l.pts.add(new double[]{553100, 2734000}); l.pts.add(new double[]{553100, 2734100}); ls.add(l);
        List<Store.SText> ts = new ArrayList<>(); Store.SText t = new Store.SText(); t.crs = "UTM:38"; t.e = 553050; t.n = 2734050; t.text = "Plot 7"; t.layer = "TEXT"; ts.add(t);
        String dxf = Exporter.dxf(pts, ls, ts, crs);
        Importer.Result r = Importer.parseDxf(dxf);
        assertEquals(1, r.points.size()); assertEquals("CTRL", r.points.get(0).layer);
        assertEquals(1, r.lines.size()); assertTrue(r.lines.get(0).closed); assertEquals(3, r.lines.get(0).pts.size()); assertEquals("DRAW", r.lines.get(0).layer);
        assertEquals(1, r.texts.size()); assertEquals("Plot 7", r.texts.get(0).text);
    }

    @Test public void dxfCircleAndArc() {
        String d = "0\nSECTION\n2\nENTITIES\n0\nCIRCLE\n8\nC\n10\n100\n20\n200\n40\n10\n0\nARC\n8\nA\n10\n0\n20\n0\n40\n5\n50\n0\n51\n90\n0\nTEXT\n8\nT\n10\n5\n20\n5\n40\n2\n1\nHello\n0\nENDSEC\n0\nEOF\n";
        Importer.Result r = Importer.parseDxf(d);
        assertEquals(2, r.lines.size());
        assertTrue(r.lines.get(0).closed); assertEquals("C", r.lines.get(0).kind); assertEquals(10, r.lines.get(0).param, 1e-9);   // native circle (1.0.11)
        assertEquals("A", r.lines.get(1).kind); assertEquals(3, r.lines.get(1).pts.size());                                     // native arc: start, on-arc, end
        double[] last = r.lines.get(1).pts.get(2); assertEquals(0, last[0], 1e-6); assertEquals(5, last[1], 1e-6);
        assertEquals(1, r.texts.size()); assertEquals("Hello", r.texts.get(0).text);
    }
    @Test public void dwgSpecShape() {
        List<Store.SPoint> pts = new ArrayList<>(); Store.SPoint p = new Store.SPoint(); p.name = "P\t1"; p.e = 553000; p.n = 2734000; p.z = 12.5; p.crs = "UTM:38"; p.layer = "CTRL"; pts.add(p);
        List<Store.SLine> ls = new ArrayList<>(); Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.layer = "B"; l.closed = true; l.pts.add(new double[]{553000, 2734000}); l.pts.add(new double[]{553010, 2734000}); l.pts.add(new double[]{553010, 2734010}); ls.add(l);
        Crs crs = Crs.fromKey("UTM:38");
        String all = Exporter.dwgSpec(pts, ls, new ArrayList<>(), crs, false), only = Exporter.dwgSpec(pts, ls, new ArrayList<>(), crs, true);
        String[] rows = all.split("\n");
        assertEquals("P\tCTRL\t0\t0\t553000.000\t2734000.000\t12.500", rows[0]);
        assertTrue(rows[1].startsWith("T\tNAMES\t0\t0\t") && rows[1].endsWith("\tP 1"));
        assertTrue(rows[2].startsWith("W\tB\t0\t0\t1\t3\t553000.000\t2734000.000\t553010.000"));
        assertEquals("P\tCTRL\t0\t0\t553000.000\t2734000.000\t12.500\nT\tNAMES\t0\t0\t553000.500\t2734000.500\t1.00\tP 1\n", only);   // name labels travel with points (approved 1.0.2 design)
    }
    @Test public void dxfTextNamesUseSameRuleAsDwg() {
        String dxf = "0\nSECTION\n2\nENTITIES\n"
            + "0\nPOINT\n8\nPTS\n10\n100\n20\n200\n30\n5\n"
            + "0\nPOINT\n8\nPTS\n10\n102\n20\n200\n30\n6\n"
            + "0\nPOINT\n8\nPTS\n10\n500\n20\n500\n30\n7\n"
            + "0\nTEXT\n8\nNAMES\n10\n100.4\n20\n200.3\n30\n0\n40\n0.5\n1\nA1\n"
            + "0\nTEXT\n8\nNAMES\n10\n100.5\n20\n200.5\n30\n0\n40\n0.5\n1\nsecond-near-first\n"
            + "0\nTEXT\n8\nNAMES\n10\n102.4\n20\n200.4\n30\n0\n40\n0.5\n1\nB2\n"
            + "0\nTEXT\n8\nNAMES\n10\n505\n20\n500\n30\n0\n40\n0.5\n1\ntoo-far\n"
            + "0\nENDSEC\n0\nEOF\n";
        Importer.Result r = Importer.parseDxf(dxf);
        assertEquals("A1", r.points.get(0).name);        // 0.5 m, nearer than the second text
        assertEquals("B2", r.points.get(1).name);
        assertEquals("3", r.points.get(2).name);        // 5 m away, outside the 1.0.26 radius (6 x the 0.5 label height): no name, bare file-order number (no invented P prefix, Dec 10)
        assertEquals(2, r.texts.size());                 // unused texts stay as drawing texts
    }
}
