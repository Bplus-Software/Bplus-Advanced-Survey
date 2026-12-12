// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/** Basem's Dec 10 23:17 Compass screenshot: ring + N only, no arrow, no distance, "GPS: waiting for a fix".
    Reproduces that state (point selected, no GPS fix) and the transition once the first fix arrives.
    Guide/location code is byte-identical between shipped 1.0.30 and 1.0.31 (git diff ad74fb2..4fdc1ea),
    so this is the designed pre-fix display, not a regression. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
public class GuideNoFixTest {
    private MainActivity a; private Store s;
    private void setup() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        File[] old = new File(c.getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").putString("map", "street").commit();
        a = Robolectric.buildActivity(MainActivity.class).setup().get(); s = a.store;
        s.lines.clear(); s.points.clear(); s.texts.clear(); s.inserts.clear(); s.blocks.clear();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private static Store.SPoint point(Store s, String nm) {
        Store.SPoint p = new Store.SPoint(); p.name = nm; p.layer = "PTS"; p.crs = s.crsKey(); p.e = 553100; p.n = 2734100; p.hasZ = true; p.z = 612.40; s.points.add(p); return p;
    }
    private void invoke(String name, Class<?>... sig) throws Exception {
        Method m = MainActivity.class.getDeclaredMethod(name, sig); m.setAccessible(true);
        Object[] args = new Object[sig.length]; for (int i = 0; i < sig.length; i++) args[i] = sig[i] == boolean.class ? Boolean.TRUE : null;
        m.invoke(a, args); ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private void guideNoFix() throws Exception {
        Method m = MainActivity.class.getDeclaredMethod("select", int.class); m.setAccessible(true); m.invoke(a, 0);
        Method g = MainActivity.class.getDeclaredMethod("setGuiding", boolean.class); g.setAccessible(true); g.invoke(a, true);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    @SuppressWarnings("unchecked") private static <T> T f(Object o, String cls, String name) throws Exception {
        Field f = Class.forName(cls).getDeclaredField(name); f.setAccessible(true); return (T) f.get(o);
    }
    private static TextView tv(MainActivity a, String name) throws Exception { return f(a, "com.bplus.surveynavigator.MainActivity", name); }
    private static StakeView sv(MainActivity a) throws Exception { return f(a, "com.bplus.surveynavigator.MainActivity", "stakeView"); }
    private static boolean stakeHasTarget(MainActivity a) throws Exception {
        Field f = StakeView.class.getDeclaredField("hasTarget"); f.setAccessible(true); return f.getBoolean(sv(a));
    }
    private static void render(MainActivity a, String path) throws Exception {
        View v = a.getWindow().getDecorView();
        int w = v.getWidth(), h = v.getHeight(); assertTrue(w > 0 && h > 0);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        File dst = new File(System.getProperty("shots", System.getProperty("java.io.tmpdir")), path);
        dst.getParentFile().mkdirs();
        try (FileOutputStream out = new FileOutputStream(dst)) { b.compress(Bitmap.CompressFormat.PNG, 90, out); }
    }

    @Test public void compassWithoutFixShowsRingOnlyThenArrowOnFirstFix() throws Exception {
        setup(); point(s, "2279");
        guideNoFix();
        // exactly Basem's screenshot state: point title, ring without a target arrow, "--" distance, waiting message
        assertEquals("2279  ·  1/1", tv(a, "stakeName").getText().toString());
        assertEquals("--", tv(a, "stakeDist").getText().toString());
        assertTrue(tv(a, "stakeNE").getText().toString().contains("E:"));
        assertEquals("GPS: waiting for a fix", tv(a, "stakeAcc").getText().toString());
        assertFalse("no target arrow without a fix", stakeHasTarget(a));
        render(a, "guide-nofix.png");

        // first GPS fix arrives: arrow appears, real distance replaces "--"
        double[] ll = Crs.fromKey(s.crsKey()).toLatLon(553200, 2734200);
        android.location.Location fix = new android.location.Location("gps");
        fix.setLatitude(ll[0]); fix.setLongitude(ll[1]); fix.setAccuracy(3f);
        Field lf = MainActivity.class.getDeclaredField("loc"); lf.setAccessible(true); lf.set(a, fix);
        invoke("updateGuide");
        assertTrue("target arrow once the fix arrives", stakeHasTarget(a));
        assertNotEquals("--", tv(a, "stakeDist").getText().toString());
        assertTrue(tv(a, "stakeAcc").getText().toString().contains("GPS accuracy"));
        render(a, "guide-withfix.png");
    }
}
