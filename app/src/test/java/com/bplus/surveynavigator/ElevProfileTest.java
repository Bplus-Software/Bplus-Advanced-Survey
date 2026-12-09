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

/** Elevation profile v1 (approved Dec 9): surveyed Z points within the corridor, projected to chainage; vertex Z included. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class ElevProfileTest {
    private MainActivity app() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").commit();
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }
    private Store.SPoint pt(String name, double e, double n, double z) {
        Store.SPoint p = new Store.SPoint(); p.name = name; p.crs = "UTM:38"; p.e = e; p.n = n; p.z = z; p.hasZ = true; p.layer = "";
        return p;
    }

    @Test public void projectsPointsOntoPath() {
        MainActivity a = app();
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.kind = "";
        l.pts.add(new double[]{553000, 2734000}); l.pts.add(new double[]{553020, 2734000});   // 20 m east
        a.store.points.add(pt("P1", 553005, 2734001, 100));    // 1 m off the path -> in
        a.store.points.add(pt("P2", 553015, 2734002, 102));    // 2 m off -> in
        a.store.points.add(pt("P3", 553005, 2734010, 105));    // 10 m off -> out
        Store.SPoint noZ = pt("P4", 553007, 2734000, 0); noZ.hasZ = false; a.store.points.add(noZ);   // no Z -> out
        List<double[]> pr = a.cad.elevProfile(l);
        assertEquals(2, pr.size());
        assertEquals(5.0, pr.get(0)[0], 0.06); assertEquals(100.0, pr.get(0)[1], 0.001);
        assertEquals(15.0, pr.get(1)[0], 0.06); assertEquals(102.0, pr.get(1)[1], 0.001);
    }

    @Test public void vertexZIncludedAndSorted() {
        MainActivity a = app();
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.kind = "";
        l.pts.add(new double[]{553000, 2734000, 99.0}); l.pts.add(new double[]{553020, 2734000, 101.0});
        a.store.points.add(pt("P1", 553010, 2734000, 100));
        List<double[]> pr = a.cad.elevProfile(l);
        assertEquals(3, pr.size());
        assertEquals(0.0, pr.get(0)[0], 0.001); assertEquals(99.0, pr.get(0)[1], 0.001);
        assertEquals(10.0, pr.get(1)[0], 0.06); assertEquals(100.0, pr.get(1)[1], 0.001);
        assertEquals(20.0, pr.get(2)[0], 0.06); assertEquals(101.0, pr.get(2)[1], 0.001);
    }

    @Test public void emptyWhenNoZ() {
        MainActivity a = app();
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.kind = "";
        l.pts.add(new double[]{553000, 2734000}); l.pts.add(new double[]{553020, 2734000});
        assertTrue(a.cad.elevProfile(l).isEmpty());
    }
}
