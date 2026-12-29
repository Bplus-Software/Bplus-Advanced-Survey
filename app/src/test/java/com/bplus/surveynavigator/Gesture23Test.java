// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.graphics.Point;
import android.location.Location;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import java.io.File;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/** Device bugs Dec 9: (1) a finger drag must pan the map 1:1 in Select mode - the box-select arming must not eat
    ACTION_DOWN; (2) pinch zoom must reach the deep zoom (21) on every style and come back out; (3) an in-flight
    GPS-follow recenter must die the moment a finger lands, so a pan never snaps back. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
public class Gesture23Test {
    private MainActivity a; private Store s;
    private void setup(String style) {
        android.content.Context c = RuntimeEnvironment.getApplication();
        File[] old = new File(c.getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").putString("map", style).commit();
        a = Robolectric.buildActivity(MainActivity.class).setup().get(); s = a.store;
        View v = a.getWindow().getDecorView(); v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1080, 2280);
        double[] ll = Crs.fromKey(s.crsKey()).toLatLon(553030, 2734035); a.map.getController().setCenter(new GeoPoint(ll[0], ll[1])); a.map.getController().setZoom(18.0);
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1080, 2280);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private static MotionEvent ev(int action, long t, float x, float y) { return MotionEvent.obtain(t, t, action, x, y, 0); }
    static MotionEvent pinchEv(int action, long t, float x0, float y0, float x1, float y1) {
        MotionEvent.PointerProperties[] pp = new MotionEvent.PointerProperties[2];
        MotionEvent.PointerCoords[] pc = new MotionEvent.PointerCoords[2];
        for (int i = 0; i < 2; i++) { pp[i] = new MotionEvent.PointerProperties(); pp[i].id = i; pp[i].toolType = MotionEvent.TOOL_TYPE_FINGER; pc[i] = new MotionEvent.PointerCoords(); pc[i].x = i == 0 ? x0 : x1; pc[i].y = i == 0 ? y0 : y1; }
        return MotionEvent.obtain(t, t, action, 2, pp, pc, 0, 0, 1f, 1f, 0, 0, 0, 0);
    }
    /** A full finger drag through the real dispatch path. */
    private void drag(float x0, float y0, float x1, float y1, int steps) {
        long t = SystemClock.uptimeMillis();
        a.map.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, t, x0, y0));
        for (int i = 1; i <= steps; i++) { t += 16; a.map.dispatchTouchEvent(ev(MotionEvent.ACTION_MOVE, t, x0 + (x1 - x0) * i / steps, y0 + (y1 - y0) * i / steps)); }
        a.map.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, t + 16, x1, y1));
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private double[] centerDelta(GeoPoint before, GeoPoint after) { return new double[]{after.getLatitude() - before.getLatitude(), after.getLongitude() - before.getLongitude()}; }

    @Test public void dragPansMapOneToOne() {
        setup("street");
        GeoPoint before = new GeoPoint(a.map.getProjection().getCurrentCenter());
        drag(700, 900, 300, 700, 10);   // drag left-up: the map follows the finger (content moves with it)
        GeoPoint after = new GeoPoint(a.map.getProjection().getCurrentCenter());
        double[] d = centerDelta(before, after);
        assertTrue("pan actually moved the view (lat)", Math.abs(d[0]) > 1e-6);
        assertTrue("pan actually moved the view (lon)", Math.abs(d[1]) > 1e-6);
        // 1:1 check: the expected center shift is the drag delta converted back to geo
        GeoPoint exp = (GeoPoint) a.map.getProjection().fromPixels(300, 700);
        GeoPoint start = (GeoPoint) a.map.getProjection().fromPixels(700, 900);
        double expLat = before.getLatitude() + (start.getLatitude() - exp.getLatitude());
        double expLon = before.getLongitude() + (start.getLongitude() - exp.getLongitude());
        assertEquals("pan tracks the finger 1:1 (lat)", expLat, after.getLatitude(), Math.abs(expLat - before.getLatitude()) * 0.5 + 1e-6);
        assertEquals("pan tracks the finger 1:1 (lon)", expLon, after.getLongitude(), Math.abs(expLon - before.getLongitude()) * 0.5 + 1e-6);
        assertEquals("a plain drag selects nothing", 0, a.cad.selTotal());
    }

    @Test public void panWorksRightAfterLongPressBox() {
        setup("street");
        a.cad.setMode(CadUi.SELECT);   // the window gesture lives inside Select (Box merged, approved Dec 10)
        long t = SystemClock.uptimeMillis();
        a.map.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, t, 500, 900));
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();   // long press fires, box arms
        t += 600;
        for (int i = 1; i <= 5; i++) a.map.dispatchTouchEvent(ev(MotionEvent.ACTION_MOVE, t + i * 16, 500 + i * 30, 900));
        a.map.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, t + 120, 650, 900));
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        GeoPoint before = new GeoPoint(a.map.getProjection().getCurrentCenter());
        drag(700, 1100, 300, 1100, 8);   // the very next gesture must pan normally
        GeoPoint after = new GeoPoint(a.map.getProjection().getCurrentCenter());
        assertTrue("pan works right after a long-press box", Math.abs(after.getLatitude() - before.getLatitude()) + Math.abs(after.getLongitude() - before.getLongitude()) > 1e-6);
    }

    @Test public void pinchReachesMaxAndMinZoom() {
        setup("street");
        assertEquals("max zoom is the deeper CAD zoom (24 since Dec 29; 22 from 1.0.26)", 24.0, a.map.getMaxZoomLevel(), 0.001);
        long t = SystemClock.uptimeMillis();
        for (int burst = 0; burst < 6; burst++) {   // several pinch-in bursts: must keep zooming to 21, not stall early
            a.map.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, t, 500, 900)); t += 16;
            a.map.dispatchTouchEvent(pinchEv(MotionEvent.ACTION_POINTER_DOWN, t, 500, 900, 540, 900)); t += 16;
            for (int i = 1; i <= 10; i++) { a.map.dispatchTouchEvent(pinchEv(MotionEvent.ACTION_MOVE, t, 500 - i * 18, 900, 540 + i * 18, 900)); t += 16; }
            a.map.dispatchTouchEvent(pinchEv(MotionEvent.ACTION_POINTER_UP, t, 500, 900, 540, 900)); t += 16;
            a.map.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, t, 500, 900)); t += 16;
        }
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals("pinch in reaches the full zoom", 24.0, a.map.getZoomLevelDouble(), 0.5);   // the cap is 24 since Dec 29
        for (int burst = 0; burst < 8; burst++) {   // pinch back out
            a.map.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, t, 320, 900)); t += 16;
            a.map.dispatchTouchEvent(pinchEv(MotionEvent.ACTION_POINTER_DOWN, t, 320, 900, 700, 900)); t += 16;
            for (int i = 1; i <= 10; i++) { a.map.dispatchTouchEvent(pinchEv(MotionEvent.ACTION_MOVE, t, 320 + i * 15, 900, 700 - i * 15, 900)); t += 16; }
            a.map.dispatchTouchEvent(pinchEv(MotionEvent.ACTION_POINTER_UP, t, 500, 900, 540, 900)); t += 16;
            a.map.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, t, 500, 900)); t += 16;
        }
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertTrue("pinch out zooms back out", a.map.getZoomLevelDouble() < 10);
        GeoPoint before = new GeoPoint(a.map.getProjection().getCurrentCenter());
        drag(700, 900, 400, 900, 8);
        GeoPoint after = new GeoPoint(a.map.getProjection().getCurrentCenter());
        assertTrue("pan still works after zooming", Math.abs(after.getLatitude() - before.getLatitude()) + Math.abs(after.getLongitude() - before.getLongitude()) > 1e-9);
    }

    @Test public void hybridAlsoZoomsTo22() {
        setup("hybrid");
        assertEquals("max zoom is the deeper CAD zoom on hybrid (24 since Dec 29; 22 from 1.0.26)", 24.0, a.map.getMaxZoomLevel(), 0.001);
    }

    @Test public void noSnapBackWithGpsFollow() {
        setup("street");
        double[] ll = Crs.fromKey(s.crsKey()).toLatLon(553030, 2734035);
        org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION);
        a.locFab.performClick();
        Location l = new Location("gps"); l.setLatitude(ll[0] + 0.002); l.setLongitude(ll[1] + 0.002); l.setAccuracy(5); l.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
        a.onLocationChanged(l);
        assertFalse("GPS fix does not animate the camera",a.map.isAnimating());
        GeoPoint before = new GeoPoint(a.map.getProjection().getCurrentCenter());
        drag(700, 900, 300, 700, 10);   // finger lands: the in-flight recenter must die, the drag must pan
        GeoPoint afterDrag = new GeoPoint(a.map.getProjection().getCurrentCenter());
        assertTrue("drag panned with follow on", Math.abs(afterDrag.getLatitude() - before.getLatitude()) + Math.abs(afterDrag.getLongitude() - before.getLongitude()) > 1e-6);
        assertFalse("the drag stopped normal follow", a.following());
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();   // let any leftover animation run out
        GeoPoint settled = new GeoPoint(a.map.getProjection().getCurrentCenter());
        assertEquals("no snap back after the gesture", afterDrag.getLatitude(), settled.getLatitude(), 1e-5);
        assertEquals("no snap back after the gesture", afterDrag.getLongitude(), settled.getLongitude(), 1e-5);
    }

    @Test public void selectModeLongPressArmsWindow() {
        setup("street");
        long t = SystemClock.uptimeMillis();
        a.map.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, t, 500, 900));
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();   // the long press fires: the window arms inside Select (approved Dec 10)
        assertTrue("a long press on empty space arms the window in Select", a.cad.boxArm);
        t += 600;
        for (int i = 1; i <= 5; i++) a.map.dispatchTouchEvent(ev(MotionEvent.ACTION_MOVE, t + i * 16, 500 - i * 30, 900));
        a.map.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, t + 120, 350, 900));
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals("an empty window selects nothing", 0, a.cad.selTotal());
        assertFalse("the rubber band is gone after the finger lifts", a.cad.boxArm);
        GeoPoint before2 = new GeoPoint(a.map.getProjection().getCurrentCenter());
        drag(700, 1100, 300, 1100, 8);   // a fresh drag still pans normally
        GeoPoint after2 = new GeoPoint(a.map.getProjection().getCurrentCenter());
        assertTrue("the next drag pans normally", Math.abs(after2.getLatitude() - before2.getLatitude()) + Math.abs(after2.getLongitude() - before2.getLongitude()) > 1e-6);
    }

    @Test public void selectModeQuickDragPans() {
        setup("street");
        a.cad.setMode(CadUi.SELECT);
        GeoPoint before = new GeoPoint(a.map.getProjection().getCurrentCenter());
        drag(700, 900, 300, 700, 10);   // a quick drag in Select: pan, not a window
        GeoPoint after = new GeoPoint(a.map.getProjection().getCurrentCenter());
        assertTrue("a quick drag in Select pans", Math.abs(after.getLatitude() - before.getLatitude()) + Math.abs(after.getLongitude() - before.getLongitude()) > 1e-6);
        assertEquals("a quick drag in Select selects nothing", 0, a.cad.selTotal());
    }

    @Test public void selectLongPressWindowSelects() {
        setup("street");
        Store.SLine ln = new Store.SLine(); ln.crs = s.crsKey(); ln.layer = "DRAW"; ln.pts.add(new double[]{553000, 2734000}); ln.pts.add(new double[]{553020, 2734020}); s.lines.add(ln);
        double[] ll0 = Crs.fromKey(s.crsKey()).toLatLon(553000, 2734000); double[] ll1 = Crs.fromKey(s.crsKey()).toLatLon(553020, 2734020);
        android.graphics.Point p0 = new android.graphics.Point(), p1 = new android.graphics.Point();
        a.map.getProjection().toPixels(new GeoPoint(ll0[0], ll0[1]), p0); a.map.getProjection().toPixels(new GeoPoint(ll1[0], ll1[1]), p1);
        a.cad.setMode(CadUi.SELECT);
        long t = SystemClock.uptimeMillis();
        int x0 = Math.min(p0.x, p1.x) - 160, y0 = Math.min(p0.y, p1.y) - 160, x1 = Math.max(p0.x, p1.x) + 160, y1 = Math.max(p0.y, p1.y) + 160;
        a.map.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, t, x0, y0));
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();   // the long press arms the window
        t += 600;
        for (int i = 1; i <= 5; i++) a.map.dispatchTouchEvent(ev(MotionEvent.ACTION_MOVE, t + i * 16, x0 + (x1 - x0) * i / 5, y0 + (y1 - y0) * i / 5));
        a.map.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, t + 120, x1, y1));
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals("long press + drag inside Select selects the line (a single shape keeps its card)", 1, a.cad.effLines().size());
        assertEquals("single-shape selection keeps its card (selKind 1)", 1, a.cad.selKind);
        assertEquals("Select stays on after a window", CadUi.SELECT, a.cad.mode);
    }

    @Test public void emptyTapClearsSelection() {
        setup("street");
        Store.SLine ln = new Store.SLine(); ln.crs = s.crsKey(); ln.layer = "DRAW"; ln.pts.add(new double[]{553000, 2734000}); ln.pts.add(new double[]{553020, 2734020}); s.lines.add(ln);
        double[] llm = Crs.fromKey(s.crsKey()).toLatLon(553010, 2734010);
        android.graphics.Point pm = new android.graphics.Point(); a.map.getProjection().toPixels(new GeoPoint(llm[0], llm[1]), pm);
        long t = SystemClock.uptimeMillis();
        a.cad.pick(ev(MotionEvent.ACTION_UP, t, pm.x, pm.y));   // tap the shape: selects
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(1, a.cad.selKind);
        assertEquals(View.VISIBLE, a.cad.card.getVisibility());
        a.cad.pick(ev(MotionEvent.ACTION_UP, t + 50, 540, 1200));   // an empty tap clears the selection (Basem, Dec 29)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals("an empty tap clears the selection", 0, a.cad.selKind);
        assertEquals(0, a.cad.selTotal());
        assertEquals(View.GONE, a.cad.card.getVisibility());
        assertEquals(CadUi.SELECT, a.cad.mode);
    }

    @Test public void shapeTapSelectsInPlainSelect() {
        setup("street");
        Store.SLine ln = new Store.SLine(); ln.crs = s.crsKey(); ln.layer = "DRAW"; ln.pts.add(new double[]{553000, 2734000}); ln.pts.add(new double[]{553020, 2734020}); s.lines.add(ln);
        double[] llm = Crs.fromKey(s.crsKey()).toLatLon(553010, 2734010);
        android.graphics.Point pm = new android.graphics.Point(); a.map.getProjection().toPixels(new GeoPoint(llm[0], llm[1]), pm);
        a.cad.setMode(CadUi.SELECT);
        long t = SystemClock.uptimeMillis();
        a.cad.pick(ev(MotionEvent.ACTION_UP, t, pm.x, pm.y));   // tap the shape: selects, stays in Select
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(1, a.cad.selKind);
        assertEquals("a shape tap keeps Select on", CadUi.SELECT, a.cad.mode);
    }

    @Test public void panWithPointsLoaded() {
        setup("street");
        Store.SPoint p = new Store.SPoint(); p.name = "P1"; p.crs = s.crsKey(); p.e = 553400; p.n = 2734400; s.points.add(p);
        Store.SLine ln = new Store.SLine(); ln.crs = s.crsKey(); ln.layer = "DRAW"; ln.pts.add(new double[]{553390, 2734390}); ln.pts.add(new double[]{553410, 2734410}); s.lines.add(ln);
        GeoPoint before = new GeoPoint(a.map.getProjection().getCurrentCenter());
        drag(700, 900, 300, 700, 10);   // empty space, away from the point and line
        GeoPoint after = new GeoPoint(a.map.getProjection().getCurrentCenter());
        assertTrue("pan works with points loaded", Math.abs(after.getLatitude() - before.getLatitude()) + Math.abs(after.getLongitude() - before.getLongitude()) > 1e-6);
        assertEquals("drag did not select anything", 0, a.cad.selTotal());
    }
}
