// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import java.util.List;

/** Two-object fillet/chamfer/trim/extend QA fixture (approved Dec 9): separated lines with distinct known Z,
    first/second pick, cancel leaves both unchanged, confirm applies, undo restores geometry including Z. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class Corner2Test {
    private MainActivity app() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").commit();
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }
    private static Store.SLine line(String crs, double[][] pts) {
        Store.SLine l = new Store.SLine(); l.crs = crs;
        for (double[] p : pts) l.pts.add(p);
        return l;
    }
    private static List<double[]> clonePts(Store.SLine l) {
        java.util.List<double[]> o = new java.util.ArrayList<>(); for (double[] p : l.pts) o.add(p.clone()); return o;
    }
    private static void assertPts(List<double[]> exp, List<double[]> got) {
        assertEquals(exp.size(), got.size());
        for (int i = 0; i < exp.size(); i++) { assertArrayEquals(exp.get(i), got.get(i), 1e-9); }
    }

    @Test public void filletAcrossGapWithZ() {
        MainActivity a = app();
        Store.SLine l1 = line("UTM:38", new double[][]{{0, 0, 10}, {10, 0, 20}});      // Z 10 -> 20
        Store.SLine l2 = line("UTM:38", new double[][]{{10, 10, 30}, {10, 5, 40}});     // free end (10,5), gap down to y=0
        a.store.lines.add(l1); a.store.lines.add(l2);
        List<double[]> o1 = clonePts(l1), o2 = clonePts(l2); int count = a.store.lines.size();

        a.cad.startCornerOp(2, 2);                       // fillet, radius 2
        a.cad.cornerPick(0, true);                       // first object, worked end = last vertex (10,0)
        a.cad.cornerPick(1, true);                       // second object, worked end = last vertex (10,5)
        assertEquals(2, a.cad.cornerStage);              // preview ready
        assertNotNull(a.cad.cornerPrev);
        assertPts(o1, l1.pts); assertPts(o2, l2.pts);    // nothing mutated before confirm

        a.cad.applyCorner2();                            // confirm
        assertArrayEquals(new double[]{8, 0, 18}, l1.pts.get(1), 1e-6);    // cut 2 m before the meet, Z interpolated on line 1
        assertArrayEquals(new double[]{10, 2, 46}, l2.pts.get(1), 1e-6);   // extended across the gap, Z interpolated on line 2
        assertEquals(count + 1, a.store.lines.size());
        Store.SLine arc = a.store.lines.get(a.store.lines.size() - 1);
        assertTrue(arc.isArc()); assertEquals(3, arc.pts.size());
        assertArrayEquals(new double[]{8, 0, 18}, arc.pts.get(0), 1e-6);
        assertArrayEquals(new double[]{10, 2, 46}, arc.pts.get(2), 1e-6);
        assertEquals(3, arc.pts.get(1).length);          // mid carries the interpolated Z
        assertEquals(32, arc.pts.get(1)[2], 1e-6);
        // the mark lies on the arc curve
        double[] g = DrawGeo.arc3(arc.pts.get(0)[0], arc.pts.get(0)[1], arc.pts.get(1)[0], arc.pts.get(1)[1], arc.pts.get(2)[0], arc.pts.get(2)[1]);
        assertNotNull(g); assertEquals(2.0, g[2], 1e-6);

        a.store.undo();                                  // undo restores geometry including Z (as restored copies in the store)
        assertEquals(count, a.store.lines.size());
        assertPts(o1, a.store.lines.get(0).pts); assertPts(o2, a.store.lines.get(1).pts);
    }

    @Test public void chamferAcrossGap() {
        MainActivity a = app();
        Store.SLine l1 = line("UTM:38", new double[][]{{0, 0}, {10, 0}});
        Store.SLine l2 = line("UTM:38", new double[][]{{10, 10}, {10, 5}});
        a.store.lines.add(l1); a.store.lines.add(l2); int count = a.store.lines.size();
        a.cad.startCornerOp(1, 2);                       // chamfer, distance 2
        a.cad.cornerPick(0, true); a.cad.cornerPick(1, true);
        assertEquals(2, a.cad.cornerStage);
        a.cad.applyCorner2();
        assertArrayEquals(new double[]{8, 0}, l1.pts.get(1), 1e-9);
        assertArrayEquals(new double[]{10, 2}, l2.pts.get(1), 1e-9);
        Store.SLine conn = a.store.lines.get(a.store.lines.size() - 1);
        assertTrue(conn.isPlain()); assertEquals(2, conn.pts.size());    // the chamfer connector AutoCAD adds
        a.store.undo();
        assertEquals(count, a.store.lines.size());
        assertArrayEquals(new double[]{10, 0}, a.store.lines.get(0).pts.get(1), 1e-9);
    }

    @Test public void cancelLeavesBothUnchanged() {
        MainActivity a = app();
        Store.SLine l1 = line("UTM:38", new double[][]{{0, 0, 10}, {10, 0, 20}});
        Store.SLine l2 = line("UTM:38", new double[][]{{10, 10, 30}, {10, 5, 40}});
        a.store.lines.add(l1); a.store.lines.add(l2);
        List<double[]> o1 = clonePts(l1), o2 = clonePts(l2); int count = a.store.lines.size();
        a.cad.startCornerOp(2, 2);
        a.cad.cornerPick(0, true); a.cad.cornerPick(1, true);
        assertEquals(2, a.cad.cornerStage);
        a.cad.cornerReset();                             // the Cancel button's reset
        assertEquals(0, a.cad.cornerOp); assertNull(a.cad.cornerPrev);
        assertPts(o1, l1.pts); assertPts(o2, l2.pts); assertEquals(count, a.store.lines.size());
    }

    @Test public void trimAndExtend() {
        MainActivity a = app();
        Store.SLine target = line("UTM:38", new double[][]{{0, 0, 5}, {10, 0, 15}});
        Store.SLine edge = line("UTM:38", new double[][]{{5, -5}, {5, 5}});
        a.store.lines.add(target); a.store.lines.add(edge);
        a.cad.startCornerOp(3, 0);                       // trim
        a.cad.cornerPick(0, true); a.cad.cornerPick(1, true);
        assertEquals(2, a.cad.cornerStage);
        a.cad.applyCorner2();
        assertEquals(2, target.pts.size());
        assertArrayEquals(new double[]{5, 0, 10}, target.pts.get(1), 1e-6);   // cut at the crossing, Z interpolated
        a.store.undo();
        assertArrayEquals(new double[]{10, 0, 15}, a.store.lines.get(0).pts.get(1), 1e-9);

        a.store.lines.clear();
        Store.SLine t2 = line("UTM:38", new double[][]{{0, 0}, {3, 0}});
        a.store.lines.add(t2); a.store.lines.add(edge);
        a.cad.startCornerOp(4, 0);                       // extend
        a.cad.cornerPick(0, true); a.cad.cornerPick(1, true);
        assertEquals(2, a.cad.cornerStage);
        a.cad.applyCorner2();
        assertArrayEquals(new double[]{5, 0}, t2.pts.get(1), 1e-9);
    }

    @Test public void parallelRejected() {
        MainActivity a = app();
        a.store.lines.add(line("UTM:38", new double[][]{{0, 0}, {10, 0}}));
        a.store.lines.add(line("UTM:38", new double[][]{{0, 5}, {10, 5}}));
        a.cad.startCornerOp(2, 2);
        a.cad.cornerPick(0, true); a.cad.cornerPick(1, true);
        assertEquals(1, a.cad.cornerStage);              // rejected, still waiting for a valid second pick
        assertNull(a.cad.cornerPrev);
    }
}
