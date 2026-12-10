// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.location.Location;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/** Basem Dec 10: Done marks the point reached and CLOSES the guidance window (he ✅ the proposal 23:48) -
    no auto-advance to the next point, same at the last point ("All points done" toast kept). Applies wherever
    Done appears (map bar and compass screen share donePoint). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
public class GuideDoneTest {
    private MainActivity a; private Store s;
    private void setup(int n) throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        File[] old = new File(c.getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "dark").putString("map", "satellite").commit();
        a = Robolectric.buildActivity(MainActivity.class).setup().get(); s = a.store;
        s.lines.clear(); s.points.clear(); s.texts.clear(); s.inserts.clear(); s.blocks.clear();
        for (int i = 0; i < n; i++) {
            Store.SPoint p = new Store.SPoint(); p.name = "P" + (i + 1); p.e = 553000 + i * 50; p.n = 2734000; p.crs = s.crsKey(); s.points.add(p);
        }
        Method ra = MainActivity.class.getDeclaredMethod("refreshAll"); ra.setAccessible(true); ra.invoke(a);
        Method sel = MainActivity.class.getDeclaredMethod("select", int.class); sel.setAccessible(true); sel.invoke(a, 0);
        double[] ll = s.points.get(0).latLon();
        Location loc = new Location("gps"); loc.setLatitude(ll[0] - 0.001); loc.setLongitude(ll[1] - 0.0006); loc.setAccuracy(3f);
        a.onLocationChanged(loc);
        Method gd = MainActivity.class.getDeclaredMethod("setGuiding", boolean.class); gd.setAccessible(true); gd.invoke(a, true);
        Field gm = MainActivity.class.getDeclaredField("guideMap"); gm.setAccessible(true); gm.setBoolean(a, true);
        Method am = MainActivity.class.getDeclaredMethod("applyMode"); am.setAccessible(true); am.invoke(a);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private boolean guiding() throws Exception { Field f = MainActivity.class.getDeclaredField("guiding"); f.setAccessible(true); return f.getBoolean(a); }
    private int selected() throws Exception { Field f = MainActivity.class.getDeclaredField("selected"); f.setAccessible(true); return f.getInt(a); }
    private void clickDone() throws Exception {
        Method f = MainActivity.class.getDeclaredMethod("donePoint"); f.setAccessible(true); f.invoke(a);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }

    @Test public void doneMarksReachedAndClosesGuidance() throws Exception {
        setup(3);
        clickDone();
        assertTrue("P1 marked reached", s.points.get(0).reached);
        assertFalse("guidance window CLOSES after Done (approved Dec 10)", guiding());
        assertEquals("no auto-advance: selection stays on the finished point", 0, selected());
        assertFalse("other points untouched", s.points.get(1).reached || s.points.get(2).reached);
    }

    @Test public void compassPointDoneStillAdvances() throws Exception {
        setup(3);
        Field gm = MainActivity.class.getDeclaredField("guideMap"); gm.setAccessible(true); gm.setBoolean(a, false);   // Compass screen
        clickDone();
        assertTrue("P1 marked reached", s.points.get(0).reached);
        assertEquals("compass Done advances to the next unreached point (unchanged)", 1, selected());
        assertTrue("compass guidance stays open", guiding());
        clickDone();
        assertEquals(2, selected());
        assertTrue(guiding());
    }

    @Test public void compassPointDoneAtLastKeepsGuidance() throws Exception {
        setup(2);
        Field gm = MainActivity.class.getDeclaredField("guideMap"); gm.setAccessible(true); gm.setBoolean(a, false);
        clickDone();
        clickDone();   // last unreached point
        assertTrue(s.points.get(1).reached);
        assertTrue("compass guidance stays open when all points are done (unchanged)", guiding());
    }

    @Test public void doneAtLastPointAlsoCloses() throws Exception {
        setup(2);
        clickDone();
        assertFalse(guiding());
        // re-enter guidance on the last unreached point, finish it too: still closes
        Method sel = MainActivity.class.getDeclaredMethod("select", int.class); sel.setAccessible(true); sel.invoke(a, 1);
        Method gd = MainActivity.class.getDeclaredMethod("setGuiding", boolean.class); gd.setAccessible(true); gd.invoke(a, true);
        Field gm2 = MainActivity.class.getDeclaredField("guideMap"); gm2.setAccessible(true); gm2.setBoolean(a, true);   // setGuiding(true) starts on Compass; switch to Map
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertTrue(guiding());
        clickDone();
        assertTrue("P2 marked reached", s.points.get(1).reached);
        assertFalse("guidance closes at the last point too", guiding());
    }
}
