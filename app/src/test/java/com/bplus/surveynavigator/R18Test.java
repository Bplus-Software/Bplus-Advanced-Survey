// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import java.util.*;

/** 1.0.18: Edit row (join, explode, chamfer, fillet, delete) and Measure kinds (length, area, angle, curve). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class R18Test {
    private MainActivity app(String lang) {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", lang).putString("theme", "light").putString("map", "street").commit();
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }
    private static Store.SLine line(String crs, boolean closed, double... xy) {
        Store.SLine l = new Store.SLine(); l.crs = crs; l.layer = "DRAW"; l.closed = closed;
        for (int i = 0; i < xy.length; i += 2) l.pts.add(new double[]{xy[i], xy[i + 1]});
        return l;
    }

    @Test public void joinHowAndApplyOrder() {
        List<double[]> chain = new ArrayList<>(Arrays.asList(new double[]{0, 0}, new double[]{10, 0}));
        List<double[]> tail = new ArrayList<>(Arrays.asList(new double[]{10.1, 0}, new double[]{20, 0}));
        assertEquals(1, EditGeo.joinHow(chain, tail, 0.25));
        EditGeo.applyJoin(chain, tail, 1);
        assertEquals(3, chain.size()); assertEquals(20, chain.get(2)[0], 1e-9);
        List<double[]> head = new ArrayList<>(Arrays.asList(new double[]{-10, 0}, new double[]{-0.1, 0}));
        assertEquals(3, EditGeo.joinHow(chain, head, 0.25));
        EditGeo.applyJoin(chain, head, 3);
        assertEquals(4, chain.size()); assertEquals(-10, chain.get(0)[0], 1e-9);
        List<double[]> rev = new ArrayList<>(Arrays.asList(new double[]{30, 0}, new double[]{20.1, 0}));
        assertEquals(2, EditGeo.joinHow(chain, rev, 0.25));
        EditGeo.applyJoin(chain, rev, 2);
        assertEquals(5, chain.size()); assertEquals(30, chain.get(4)[0], 1e-9);
        List<double[]> revHead = new ArrayList<>(Arrays.asList(new double[]{-10.1, 0}, new double[]{-20, 0}));
        assertEquals(4, EditGeo.joinHow(chain, revHead, 0.25));
        EditGeo.applyJoin(chain, revHead, 4);
        assertEquals(6, chain.size()); assertEquals(-20, chain.get(0)[0], 1e-9);
        List<double[]> far = new ArrayList<>(Arrays.asList(new double[]{0, 5}, new double[]{10, 5}));
        assertEquals(0, EditGeo.joinHow(chain, far, 0.25));
    }

    @Test public void chamferFilletAngleMath() {
        double[] V = {0, 0}, P = {10, 0}, N = {0, 10};
        double[][] c = EditGeo.cutPoints(P, V, N, 3);
        assertArrayEquals(new double[]{3, 0}, c[0], 1e-9); assertArrayEquals(new double[]{0, 3}, c[1], 1e-9);
        assertNull(EditGeo.cutPoints(P, V, N, 20));          // longer than the sides
        assertNull(EditGeo.cutPoints(P, V, new double[]{-10, 0}, 3));   // spike
        List<double[]> f = EditGeo.fillet(P, V, N, 2, 8);
        assertNotNull(f); assertEquals(9, f.size());
        assertArrayEquals(new double[]{2, 0}, f.get(0), 1e-6); assertArrayEquals(new double[]{0, 2}, f.get(8), 1e-6);
        for (double[] q : f) assertEquals(2, Math.hypot(q[0] - 2, q[1] - 2), 1e-6);   // all on the circle around (2,2)
        assertEquals(0.586, f.get(4)[0], 0.01); assertEquals(0.586, f.get(4)[1], 0.01);   // arc midpoint hugs the corner
        assertNull(EditGeo.fillet(P, V, N, 20, 8));         // radius too large
        assertEquals(90, EditGeo.angleDeg(P, V, N), 1e-9);
        assertEquals(45, EditGeo.angleDeg(new double[]{1, 1}, V, new double[]{0, 5}), 1e-9);
    }

    @Test public void barHasFiveToolsAndRows() {
        MainActivity a = app("en");
        assertEquals(5, a.cad.bar.getChildCount());   // Select + Draw + Edit + Measure + Layers (approved Dec 10): Box merged into Select as long-press-drag, point lives in the Draw grid
        assertFalse(a.cad.hasFloatRow());
        a.cad.editRowToggle(); assertTrue(a.cad.hasFloatRow());
        a.cad.editRowToggle(); assertFalse(a.cad.hasFloatRow());
        a.cad.measureRowToggle(); assertTrue(a.cad.hasFloatRow());
        a.cad.hideDrawRow(); assertFalse(a.cad.hasFloatRow());
        a.cad.setMeasureKind(2);
        assertEquals(CadUi.MEASURE, a.cad.mode); assertEquals(2, a.cad.mKind);
        a.cad.setMeasureKind(1); assertEquals(CadUi.MEASURE, a.cad.mode); assertEquals(1, a.cad.mKind);
        a.cad.setMode(CadUi.SELECT);
    }

    @Test public void joinSelectedChainsTouchingLines() {
        MainActivity a = app("en"); Store s = a.store; String crs = s.crsKey();
        s.lines.add(line(crs, false, 553000, 2734000, 553010, 2734000));
        s.lines.add(line(crs, false, 553010.1, 2734000, 553020, 2734000));
        s.lines.add(line(crs, false, 552990, 2734000, 552999.9, 2734000));
        s.lines.add(line(crs, false, 553000, 2734100, 553010, 2734100));   // separate, untouched
        a.cad.selKind = 1; a.cad.selIdx = 1;
        a.cad.joinSelected();
        assertEquals(4, s.lines.size());
        a.cad.confirmJoin();
        assertEquals(2, s.lines.size());
        Store.SLine j = s.lines.get(0);
        assertEquals(6, j.pts.size()); // bridge small gaps; neither original endpoint moves
        assertEquals(552990, Math.min(j.pts.get(0)[0],j.pts.get(5)[0]), 0.01);
        assertEquals(553020, Math.max(j.pts.get(0)[0],j.pts.get(5)[0]), 0.01);
        assertTrue(s.undo());   // one undo restores all four lines
        assertEquals(4, s.lines.size());
    }

    @Test public void explodeSquareIntoSegments() {
        MainActivity a = app("en"); Store s = a.store; String crs = s.crsKey();
        s.lines.add(line(crs, true, 553000, 2734000, 553010, 2734000, 553010, 2734010, 553000, 2734010));
        a.cad.selKind = 1; a.cad.selIdx = 0;
        a.cad.explodeSelected();
        assertEquals(4, s.lines.size());
        for (Store.SLine l : s.lines) { assertFalse(l.closed); assertTrue(l.isPlain()); assertEquals(2, l.pts.size()); assertEquals("DRAW", l.layer); }
        assertEquals(0, a.cad.selKind);   // selection cleared after exploding its shape
    }

    @Test public void chamferAndFilletTwoObjects() {   // AutoCAD two-pick flow (approved Dec 9), replacing the same-shape corner tap
        MainActivity a = app("en"); Store s = a.store; String crs = s.crsKey();
        s.lines.add(line(crs, false, 553000, 2734000, 553010, 2734000));
        s.lines.add(line(crs, false, 553010, 2734000, 553010, 2734010));
        a.cad.startCornerOp(1, 2);
        a.cad.cornerPick(0, true); a.cad.cornerPick(1, false);
        assertEquals(2, a.cad.cornerStage);
        a.cad.applyCorner2();
        assertArrayEquals(new double[]{553008, 2734000}, s.lines.get(0).pts.get(1), 1e-6);
        assertArrayEquals(new double[]{553010, 2734002}, s.lines.get(1).pts.get(0), 1e-6);
        assertEquals(3, s.lines.size());   // the chamfer connector
        assertTrue(s.undo()); assertEquals(2, s.lines.size());
        assertArrayEquals(new double[]{553010, 2734000}, s.lines.get(0).pts.get(1), 1e-9);
        a.cad.startCornerOp(2, 2);   // fillet: a native arc between the cuts
        a.cad.cornerPick(0, true); a.cad.cornerPick(1, false);
        a.cad.applyCorner2();
        assertTrue(s.lines.get(2).isArc());
        assertArrayEquals(new double[]{553008, 2734000}, s.lines.get(0).pts.get(1), 1e-6);
        a.cad.startCornerOp(2, 500);   // too large: preview rejected, still waiting for a valid pick, shapes untouched
        a.cad.cornerPick(0, true); a.cad.cornerPick(1, false);
        assertEquals(1, a.cad.cornerStage);
        assertArrayEquals(new double[]{553008, 2734000}, s.lines.get(0).pts.get(1), 1e-9);
    }

    @Test public void measureKindsNeverEditTheDrawing() {
        MainActivity a = app("en"); Store s = a.store; String crs = s.crsKey();
        s.lines.add(line(crs, false, 553000, 2734000, 553010, 2734000));
        int before = s.lines.size();
        a.cad.setMeasureKind(2);
        Crs c = Crs.fromKey(crs);
        a.cad.draft.add(c.toLatLon(553010, 2734000));
        a.cad.draft.add(c.toLatLon(553000, 2734000));
        a.cad.done(); assertFalse(a.cad.measured);   // angle needs 3 points: done() refuses
        a.cad.draft.add(c.toLatLon(553000, 2734010));
        a.cad.done(); assertTrue(a.cad.measured);
        assertEquals(before, s.lines.size());   // measuring added nothing to the project
        a.cad.setMeasureKind(1); assertEquals(0, a.cad.draft.size());
        assertEquals(before, s.lines.size());
    }
}
