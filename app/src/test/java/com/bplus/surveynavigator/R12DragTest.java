// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.graphics.Point;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import java.io.File;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.overlay.Overlay;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class R12DragTest {
    private MainActivity a; private Store s; private Overlay ov;
    private void setup() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        File[] old = new File(c.getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").putString("map", "street").commit();
        a = Robolectric.buildActivity(MainActivity.class).setup().get(); s = a.store;
        View v = a.getWindow().getDecorView(); v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1080, 2280);
        for (Overlay o : a.map.getOverlays()) if (o.getClass().getSimpleName().equals("DraftOverlay")) ov = o;
        assertNotNull(ov);
        double[] ll = Crs.fromKey(s.crsKey()).toLatLon(553030, 2734035); a.map.getController().setCenter(new GeoPoint(ll[0], ll[1])); a.map.getController().setZoom(18.0);
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1080, 2280);
    }
    private Point px(double e, double n) { double[] ll = Crs.fromKey(s.crsKey()).toLatLon(e, n); Point p = new Point(); a.map.getProjection().toPixels(new GeoPoint(ll[0], ll[1]), p); return p; }
    private void drag(float x0, float y0, float x1, float y1) {
        long t = SystemClock.uptimeMillis();
        MotionEvent d = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x0, y0, 0); assertTrue("touch must hit the handle", ov.onTouchEvent(d, a.map));
        for (int i = 1; i <= 5; i++) ov.onTouchEvent(MotionEvent.obtain(t, t + i * 10, MotionEvent.ACTION_MOVE, x0 + (x1 - x0) * i / 5f, y0 + (y1 - y0) * i / 5f, 0), a.map);
        ov.onTouchEvent(MotionEvent.obtain(t, t + 80, MotionEvent.ACTION_UP, x1, y1, 0), a.map);
    }

    @Test public void textMovesWithItsHandle() throws Exception {
        setup();
        Store.SText x = new Store.SText(); x.crs = s.crsKey(); x.e = 553030; x.n = 2734035; x.text = "Plot 7"; x.layer = "TEXT"; s.texts.add(x);
        a.cad.selKind = 2; a.cad.selIdx = 0; a.map.invalidate();
        java.lang.reflect.Method m = ov.getClass().getDeclaredMethod("textHandle", Store.SText.class, org.osmdroid.views.Projection.class); m.setAccessible(true);
        float[] h = (float[]) m.invoke(ov, x, a.map.getProjection());
        double e0 = x.e, n0 = x.n;
        drag(h[0], h[1], h[0] + 100, h[1] + 60);
        assertTrue("text must move east", x.e > e0 + 1); assertTrue("text must move south (down on screen)", x.n < n0 - 0.5);
        assertTrue(s.canUndo());
    }
    @Test public void circleRadiusAndCenterDrag() throws Exception {
        setup();
        Store.SLine l = new Store.SLine(); l.crs = s.crsKey(); l.layer = "DRAW"; l.closed = true; l.kind = "C"; l.pts.add(new double[]{553030, 2734035}); l.param = 20; s.lines.add(l);
        a.cad.selKind = 1; a.cad.selIdx = 0;
        Point c = px(553030, 2734035); float rp = a.map.getProjection().metersToPixels(20f);
        drag(c.x + rp, c.y, c.x + rp * 2, c.y);
        assertTrue("radius should be about 40 m, was " + l.param, Math.abs(l.param - 40) < 3);
        double e0 = l.pts.get(0)[0];
        drag(c.x, c.y, c.x + 80, c.y);
        assertTrue("centre must move east", l.pts.get(0)[0] > e0 + 1);
    }
    @Test public void arcAnchorDrag() throws Exception {
        setup();
        Store.SLine l = new Store.SLine(); l.crs = s.crsKey(); l.layer = "DRAW"; l.kind = "A"; l.pts.add(new double[]{553010, 2734035}); l.pts.add(new double[]{553030, 2734055}); l.pts.add(new double[]{553050, 2734035}); s.lines.add(l);
        a.cad.selKind = 1; a.cad.selIdx = 0;
        Point m = px(553030, 2734055); double n0 = l.pts.get(1)[1], e2 = l.pts.get(2)[0];
        drag(m.x, m.y, m.x, m.y - 60);
        assertTrue("middle anchor must move north", l.pts.get(1)[1] > n0 + 1); assertEquals(e2, l.pts.get(2)[0], 1e-9);
    }
}
