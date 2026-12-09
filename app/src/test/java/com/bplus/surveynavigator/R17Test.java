// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.BoundingBox;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** 1.0.17: zoom-to-work button (fit points + shapes + texts) and locate-button follow mode. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class R17Test {
    private MainActivity app(String lang) {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", lang).putString("theme", "light").putString("map", "street").commit();
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }
    private static Store.SPoint pt(String name, double e, double n) { Store.SPoint p = new Store.SPoint(); p.crs = "UTM:38"; p.name = name; p.e = e; p.n = n; p.layer = ""; return p; }

    @Test public void workBoundsCoversPointsLinesAndTexts() {
        MainActivity a = app("en"); Store s = a.store;
        assertNull(a.workBounds()); assertEquals(0, a.workItems);   // empty project
        s.points.add(pt("P1", 553000, 2734000));
        BoundingBox one = a.workBounds(); assertNotNull(one); assertEquals(1, a.workItems);
        double[] ll = s.points.get(0).latLon();
        assertEquals(ll[0], one.getLatNorth(), 1e-9); assertEquals(ll[1], one.getLonEast(), 1e-9);
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.layer = "DRAW";
        l.pts.add(new double[]{552900, 2734100}); l.pts.add(new double[]{553100, 2733900}); s.lines.add(l);
        Store.SText t = new Store.SText(); t.crs = "UTM:38"; t.text = "x"; t.e = 553050; t.n = 2734200; s.texts.add(t);
        BoundingBox bb = a.workBounds(); assertNotNull(bb); assertEquals(4, a.workItems);   // 1 point + 2 vertices + 1 text
        Crs c = Crs.fromKey("UTM:38");
        double[] c1 = c.toLatLon(552900, 2734100), c2 = c.toLatLon(553100, 2733900), c3 = c.toLatLon(553050, 2734200);
        for (double[] q : new double[][]{ll, c1, c2, c3}) {
            assertTrue(bb.getLatNorth() >= q[0] - 1e-9 && bb.getLatSouth() <= q[0] + 1e-9);
            assertTrue(bb.getLonEast() >= q[1] - 1e-9 && bb.getLonWest() <= q[1] + 1e-9);
        }
        assertEquals(c2[0], bb.getLatSouth(), 1e-9);   // the line vertex at N 2733900 is the southernmost
        s.points.clear(); s.lines.clear(); s.texts.clear();
        assertNull(a.workBounds());
    }
    @Test public void followTogglePauseResumeAndGuards() {
        MainActivity a = app("en");
        assertFalse(a.following()); assertFalse(a.followWantsRecenter());
        assertTrue(a.locFab.performLongClick());   // long-press toggles follow on
        assertTrue(a.following()); assertTrue(a.followWantsRecenter());
        a.pauseFollow();                            // dragging the map pauses it
        assertFalse(a.following()); assertFalse(a.followWantsRecenter());
        a.pauseFollow();                            // pausing twice is a no-op
        assertFalse(a.following());
        android.widget.LinearLayout fabs = (android.widget.LinearLayout) a.locFab.getParent();
        android.view.View plus = fabs.getChildAt(2);
        plus.performLongClick();                    // long-press on other rail buttons still starts the rail drag, not follow
        assertFalse(a.following());
        assertTrue(a.locFab.performLongClick());    // long-press again while paused -> follow off then on? No: toggles off
        assertFalse(a.following());
        assertTrue(a.locFab.performLongClick());    // on again
        assertTrue(a.following());
        a.cad.setMode(CadUi.LINE);                  // mid-drawing: no recentering even though follow is on
        assertFalse(a.followWantsRecenter()); assertTrue(a.following());
        a.cad.setMode(CadUi.SELECT);
        assertTrue(a.followWantsRecenter());
        a.pauseFollow();
        a.locateMeForTest();                        // a tap on the button resumes a paused follow
        assertTrue(a.following());
    }
    @Test public void mapMaxZoomIsDeepOnEveryStyle() throws Exception {
        MainActivity a = app("en");
        java.lang.reflect.Field mf = MainActivity.class.getDeclaredField("map"); mf.setAccessible(true);
        org.osmdroid.views.MapView m = (org.osmdroid.views.MapView) mf.get(a);
        java.lang.reflect.Method st = MainActivity.class.getDeclaredMethod("applyStyle"); st.setAccessible(true);
        for (String k : new String[]{"street", "sat", "hybrid"}) {
            a.store.prefs.edit().putString("map", k).commit(); st.invoke(a);
            assertEquals(k, 22.0, m.getMaxZoomLevel(), 0.001);   // deep zoom on every style (device feedback Dec 9): the tile chain approximates past the source max instead of going gray
        }
    }
}
