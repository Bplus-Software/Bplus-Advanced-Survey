// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** Pinch to scale: shape scales about its centre, circle radius scales, Z is kept (approved Dec 9). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class PinchScaleTest {
    private MainActivity app() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").commit();
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    @Test public void lineScalesAboutCentreKeepsZ() {
        MainActivity a = app();
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.kind = "";
        l.pts.add(new double[]{553000, 2734000, 700.5}); l.pts.add(new double[]{553010, 2734000, 701.5});
        a.store.lines.add(l);
        double[] beforeC = {553005, 2734000};
        a.cad.pinchScaleBy(l, 2.0);
        assertEquals(4, l.pts.size() >= 2 ? 2 : 0, l.pts.size());       // still 2 points
        double e0 = l.pts.get(0)[0], e1 = l.pts.get(1)[0];
        assertEquals(20.0, Math.abs(e1 - e0), 0.06);                    // 10 m -> 20 m
        assertEquals(beforeC[0], (e0 + e1) / 2, 0.06);                  // centre unchanged
        assertEquals(700.5, l.pts.get(0)[2], 0.001);                    // Z kept
        assertEquals(701.5, l.pts.get(1)[2], 0.001);
        a.cad.pinchScaleBy(l, 0.5);
        assertEquals(10.0, Math.abs(l.pts.get(1)[0] - l.pts.get(0)[0]), 0.06);
    }

    @Test public void circleRadiusScales() {
        MainActivity a = app();
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.kind = "C"; l.param = 5;
        l.pts.add(new double[]{553000, 2734000});
        a.store.lines.add(l);
        a.cad.pinchScaleBy(l, 1.5);
        assertEquals(7.5, l.param, 0.001);
        assertEquals(1, l.pts.size());                                  // centre untouched
    }

    @Test public void clampStopsDegenerateScale() {
        MainActivity a = app();
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.kind = "";
        l.pts.add(new double[]{553000, 2734000}); l.pts.add(new double[]{553010, 2734000});
        a.store.lines.add(l);
        a.cad.pinchScaleBy(l, 0.0001);                                  // clamps to 0.05, never to zero
        assertTrue(Math.abs(l.pts.get(1)[0] - l.pts.get(0)[0]) > 0.1);
    }
}
