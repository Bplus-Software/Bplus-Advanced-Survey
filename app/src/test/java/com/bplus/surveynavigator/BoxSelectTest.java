// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.Projection;
import android.graphics.Point;

/** Box select: window (fully inside) vs crossing (touched), multi-selection state, one-undo delete (approved Dec 9). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class BoxSelectTest {
    private MainActivity app() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        return a;
    }
    private MainActivity zoomed() {
        MainActivity a = app();
        double[] c = Crs.fromKey("UTM:38").toLatLon(554500, 2736500);   // between the two test lines
        a.map.getController().setZoom(19.0);
        a.map.getController().setCenter(new GeoPoint(c[0], c[1]));
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        return a;
    }
    private Store.SLine line(double e, double n) {
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.layer = "DRAW"; l.color = 3; l.kind = "";
        l.pts.add(new double[]{e, n}); l.pts.add(new double[]{e + 20, n + 20});
        return l;
    }
    private Point px(MainActivity a, double e, double n) {
        double[] ll = Crs.fromKey("UTM:38").toLatLon(e, n);
        Point p = new Point();
        a.map.getProjection().toPixels(new GeoPoint(ll[0], ll[1]), p);
        return p;
    }

    @Test public void windowNeedsFullyInside() {
        MainActivity a = zoomed();
        a.store.lines.clear();
        a.store.lines.add(line(553000, 2734000));
        a.store.lines.add(line(558000, 2739000));
        Point p0 = px(a, 553000, 2734000), p1 = px(a, 553020, 2734020);
        a.cad.applyBoxSelect(p0.x - 5, p0.y - 5, p0.x + 5, p0.y + 5, true, a.map);
        assertTrue("partial coverage: window must not select", a.cad.selSet.isEmpty());
        a.cad.applyBoxSelect(Math.min(p0.x, p1.x) - 5, Math.min(p0.y, p1.y) - 5, Math.max(p0.x, p1.x) + 5, Math.max(p0.y, p1.y) + 5, true, a.map);
        assertEquals(0, a.cad.selSet.size());        // single hit degrades to normal selection (selSet cleared)
        assertEquals(1, a.cad.selKind);
        assertEquals(0, a.cad.selIdx);
    }

    @Test public void crossingTouchesPartial() {
        MainActivity a = zoomed();
        a.store.lines.clear();
        a.store.lines.add(line(553000, 2734000));
        a.store.lines.add(line(558000, 2739000));
        Point mid = px(a, 553010, 2734010);          // midpoint of line 0's segment
        a.cad.applyBoxSelect(mid.x - 2, mid.y - 2, mid.x + 2, mid.y + 2, false, a.map);
        assertEquals(1, a.cad.selKind);
        assertEquals(0, a.cad.selIdx);
    }

    @Test public void twoInsideGiveMultiAndDeleteUndo() {
        MainActivity a = zoomed();
        a.store.lines.clear();
        a.store.lines.add(line(553000, 2734000));
        a.store.lines.add(line(553100, 2734100));   // near the first so both project on screen
        Point p0 = px(a, 553000, 2734000), p1 = px(a, 553020, 2734020);
        Point q0 = px(a, 553100, 2734100), q1 = px(a, 553120, 2734120);
        int x0 = Math.min(Math.min(p0.x, p1.x), Math.min(q0.x, q1.x)) - 5, x1 = Math.max(Math.max(p0.x, p1.x), Math.max(q0.x, q1.x)) + 5;
        int y0 = Math.min(Math.min(p0.y, p1.y), Math.min(q0.y, q1.y)) - 5, y1 = Math.max(Math.max(p0.y, p1.y), Math.max(q0.y, q1.y)) + 5;
        a.cad.applyBoxSelect(x0, y0, x1, y1, true, a.map);
        assertEquals("both fully inside -> multi-selection", 2, a.cad.selSet.size());
        int before = a.store.lines.size();
        a.store.pushUndo();
        a.store.lines.remove(1); a.store.lines.remove(0);
        assertEquals(before - 2, a.store.lines.size());
        a.store.undo();
        assertEquals("one undo restores both", before, a.store.lines.size());
    }
}
