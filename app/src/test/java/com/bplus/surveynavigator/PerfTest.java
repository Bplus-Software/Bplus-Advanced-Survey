// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import java.io.File;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/** Perf harness (device feedback Dec 10: التطبيق بطىء with ~3400 points). Times the Java-side frame cost
    of the map overlay's draw loop with 3400 dense on-screen points at label zoom. HOST-SIDE numbers:
    Robolectric fakes Canvas rasterization and text shaping, so this measures projection math, declutter,
    string building and loop overhead only - real device frames cost more. Used as a before/after gauge. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
public class PerfTest {
    @Test public void draw3400DensePoints() throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        File[] old = new File(c.getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "dark").putString("map", "street").commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); Store s = a.store;
        s.lines.clear(); s.points.clear(); s.texts.clear(); s.inserts.clear(); s.blocks.clear();
        // 3400 dense points across ~220 m: at zoom 17 most of them are on screen at once (worst case)
        int n = 3400;
        for (int i = 0; i < n; i++) {
            Store.SPoint p = new Store.SPoint();
            p.name = String.valueOf(1000 + i); p.layer = "PTS"; p.crs = s.crsKey();
            p.e = 553000 + (i % 58) * 3.8; p.n = 2734000 + (i / 58) * 3.8;
            p.hasZ = true; p.z = 600 + i % 50;
            s.points.add(p);
        }
        java.lang.reflect.Field of = MainActivity.class.getDeclaredField("mapOverlay"); of.setAccessible(true);
        org.osmdroid.views.overlay.Overlay ov = (org.osmdroid.views.overlay.Overlay) of.get(a);
        ov.getClass().getDeclaredMethod("rebuild").invoke(ov);   // fill the cached GeoPoint lists from the store
        // force a real layout so osmdroid's Projection is meaningful (Robolectric never lays views out)
        a.map.measure(android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
                      android.view.View.MeasureSpec.makeMeasureSpec(1920, android.view.View.MeasureSpec.EXACTLY));
        a.map.layout(0, 0, 1080, 1920);
        double[] ll = Crs.fromKey(s.crsKey()).toLatLon(553110, 2734111);
        a.map.getController().setCenter(new GeoPoint(ll[0], ll[1])); a.map.getController().setZoom(17.0);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(1080, 1920, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas cv = new android.graphics.Canvas(bmp);
        for (int i = 0; i < 3; i++) ov.draw(cv, a.map, false);   // warm-up
        int frames = 20;
        long t0 = System.nanoTime();
        for (int i = 0; i < frames; i++) ov.draw(cv, a.map, false);
        double ms = (System.nanoTime() - t0) / 1e6 / frames;
        System.out.println("PERF3400 msPerFrameHost=" + String.format(java.util.Locale.US, "%.1f", ms));
        assertTrue("harness ran", ms > 0);
    }
}
