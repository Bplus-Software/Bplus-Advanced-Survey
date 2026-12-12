// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.graphics.*;
import android.location.Location;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

/** Basem's approved Guide > Map indicator (اعتمد Dec 10 23:27): thin unfilled ring on the guidance line
    with bare N/E/S/W letters on its perimeter (map-relative), a blue arrow lying on the line toward the
    point, the distance on a dark chip below the ring, Done alone full-width, top-right chip retained. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
public class GuideArrowTest {
    private MainActivity a; private Store s;
    private void setup() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        File[] old = new File(c.getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "dark").putString("map", "satellite").commit();
        a = Robolectric.buildActivity(MainActivity.class).setup().get(); s = a.store;
        s.lines.clear(); s.points.clear(); s.texts.clear(); s.inserts.clear(); s.blocks.clear();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private Store.SPoint guideSetup() throws Exception {
        Store.SPoint p = new Store.SPoint(); p.name = "1329"; p.e = 553000; p.n = 2734000; p.z = 71.3; p.hasZ = true; p.crs = s.crsKey(); s.points.add(p);
        Method ra = MainActivity.class.getDeclaredMethod("refreshAll"); ra.setAccessible(true); ra.invoke(a);
        Method sel = MainActivity.class.getDeclaredMethod("select", int.class); sel.setAccessible(true); sel.invoke(a, 0);
        double[] ll = p.latLon();
        Location loc = new Location("gps"); loc.setLatitude(ll[0] - 0.002); loc.setLongitude(ll[1] - 0.0012); loc.setAccuracy(3.8f);
        a.onLocationChanged(loc);
        Method gd = MainActivity.class.getDeclaredMethod("setGuiding", boolean.class); gd.setAccessible(true); gd.invoke(a, true);
        Field gm = MainActivity.class.getDeclaredField("guideMap"); gm.setAccessible(true); gm.setBoolean(a, true);
        Method am = MainActivity.class.getDeclaredMethod("applyMode"); am.setAccessible(true); am.invoke(a);
        Method ug = MainActivity.class.getDeclaredMethod("updateGuide"); ug.setAccessible(true); ug.invoke(a);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        return p;
    }

    // ------------------------------------------------ math helpers
    @Test public void arrowVectorIsBearingRelativeToMapRotation() {
        double[] v = MainActivity.guideArrowVec(0, 0);
        assertEquals(0, v[0], 1e-9); assertEquals(-1, v[1], 1e-9);   // no rotation: north is up-screen
        v = MainActivity.guideArrowVec(90, 0);
        assertEquals(1, v[0], 1e-9); assertEquals(0, v[1], 1e-9);    // east is right
        v = MainActivity.guideArrowVec(0, 90);
        assertEquals(-1, v[0], 1e-9); assertEquals(0, v[1], 1e-9);   // map rotated 90 clockwise: north goes left
        v = MainActivity.guideArrowVec(179, 179);
        assertEquals(0, v[0], 1e-9); assertEquals(-1, v[1], 1e-9);   // bearing equal to rotation: straight up (his screenshot: target due south, map rotated ~179)
        v = MainActivity.guideArrowVec(137.4, 42.9f);
        assertEquals(1, Math.hypot(v[0], v[1]), 1e-9);               // always a unit vector
    }

    @Test public void ringOffsetStaysOnTheVisibleLine() {
        assertEquals(220f, MainActivity.guideRingOffset(400f, 210f, 450f), 0.01);   // near target: ~midway
        assertEquals(450f, MainActivity.guideRingOffset(5000f, 210f, 450f), 0.01);  // far/off-screen target: fixed step ahead
        assertEquals(80f, MainActivity.guideRingOffset(100f, 210f, 450f), 0.01);    // very close target: never past it
    }

    // ------------------------------------------------ screen structure + native render
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test public void guideMapRendersRingArrowChipAndDoneAlone() throws Exception {
        setup();
        Store.SPoint p = guideSetup();
        // Done alone, full width (Stake removed), top-right distance chip retained
        LinearLayout gb = (LinearLayout) f("mapGuideBottom");
        LinearLayout grow = (LinearLayout) gb.getChildAt(gb.getChildCount() - 1);
        assertEquals("Done alone on the buttons row", 1, grow.getChildCount());
        LinearLayout.LayoutParams dlp = (LinearLayout.LayoutParams) grow.getChildAt(0).getLayoutParams();
        assertEquals("Done fills the row by weight", 0, dlp.width); assertEquals(1f, dlp.weight, 0.001);
        String chip = ((TextView) f("mapDistChip")).getText().toString();
        assertTrue("top-right chip shows the distance: " + chip, chip.endsWith(" m") || chip.endsWith("km"));
        assertFalse("chip text also served under the ring", ((String) a.guideMapDistText()).isEmpty());

        // zoom in like a real stakeout so the line has screen length, then layout + native render
        double[] ll0 = p.latLon();
        a.map.getController().setZoom(18.0);
        a.map.getController().setCenter(new GeoPoint(ll0[0] - 0.001, ll0[1] - 0.0006));
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        View decor = a.getWindow().getDecorView();
        for (int k = 0; k < 3; k++) {
            decor.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY));
            decor.layout(0, 0, 1080, 2280);
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        }
        Bitmap shot = Bitmap.createBitmap(1080, 2280, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(shot); decor.draw(cv);

        // expected geometry: user -> target through the real projection
        Point pu = new Point(), pt = new Point();
        Field lf = MainActivity.class.getDeclaredField("loc"); lf.setAccessible(true);
        Location loc = (Location) lf.get(a);
        a.map.getProjection().toPixels(new GeoPoint(loc.getLatitude(), loc.getLongitude()), pu);
        double[] ll = p.latLon();
        a.map.getProjection().toPixels(new GeoPoint(ll[0], ll[1]), pt);
        int[] mo = new int[2]; a.map.getLocationOnScreen(mo);
        pu.offset(mo[0], mo[1]); pt.offset(mo[0], mo[1]);
        float dx = pt.x - pu.x, dy = pt.y - pu.y, len = (float) Math.hypot(dx, dy);
        assertTrue("guidance line has real length in the render", len > 100);
        float ux = dx / len, uy = dy / len;
        float r = 46 * 3f, off = MainActivity.guideRingOffset(len, 70 * 3f, 150 * 3f);   // xxhdpi: dp = 3px
        int cx = Math.round(pu.x + ux * off), cy = Math.round(pu.y + uy * off);
        assertTrue("ring on screen: " + cx + "," + cy, cx > 0 && cx < 1080 && cy > 0 && cy < 2280);

        java.io.File dir = new java.io.File(System.getProperty("shots", System.getProperty("java.io.tmpdir")));
        dir.mkdirs();
        FileOutputStream o = new FileOutputStream(new java.io.File(dir, "render-guide-map.png"));
        shot.compress(Bitmap.CompressFormat.PNG, 90, o); o.close();
        // blue pixels on the ring circumference and along the arrow shaft
        int ringHits = 0;
        for (int k = 0; k < 72; k++) {
            double an = k * Math.PI / 36;
            int x = Math.round(cx + (float) (r * Math.cos(an))), y = Math.round(cy + (float) (r * Math.sin(an)));
            if (blue(shot, x, y)) ringHits++;
        }
        assertTrue("thin blue ring drawn on the line (hits=" + ringHits + ")", ringHits >= 20);
        int shaftHits = 0;
        for (float k = -0.4f; k <= 0.3f; k += 0.05f)
            if (blue(shot, Math.round(cx + ux * r * k), Math.round(cy + uy * r * k))) shaftHits++;
        assertTrue("blue arrow shaft on the line (hits=" + shaftHits + ")", shaftHits >= 8);

    }

    // ------------------------------------------------ right-side guide controls (approved v5, Dec 10)
    @Test public void guideFabsShowOnMapHideOnCompass() throws Exception {
        setup(); guideSetup();
        android.widget.LinearLayout gz = (android.widget.LinearLayout) f("mapGuideFabs");
        assertEquals(View.VISIBLE, gz.getVisibility());
        assertEquals("locate + fit", 2, gz.getChildCount());
        Method gm2 = MainActivity.class.getDeclaredMethod("setGuiding", boolean.class); gm2.setAccessible(true); gm2.invoke(a, true);   // re-enter on Compass
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals("hidden on the compass screen", View.GONE, gz.getVisibility());
    }

    @Test public void guideFitFramesFixAndTarget() throws Exception {
        setup();
        Store.SPoint p = guideSetup();
        a.map.getController().setZoom(21.0);   // start too close, fit must zoom out to include both
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        a.guideFitForTest();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        org.osmdroid.util.BoundingBox bb = a.map.getBoundingBox();
        Field lf = MainActivity.class.getDeclaredField("loc"); lf.setAccessible(true);
        Location loc = (Location) lf.get(a);
        double[] ll = p.latLon();
        assertTrue("fix inside", bb.contains(loc.getLatitude(), loc.getLongitude()));
        assertTrue("target inside", bb.contains(ll[0], ll[1]));
    }

    // ------------------------------------------------ compass untouched
    @Test public void compassScreenUnchangedByTheMapOverlay() throws Exception {
        setup(); guideSetup();
        // compass mode: stake view still drives the ring + arrow, overlay only adds to the map
        Field svF = MainActivity.class.getDeclaredField("stakeView"); svF.setAccessible(true);
        StakeView sv = (StakeView) svF.get(a);
        Field ht = StakeView.class.getDeclaredField("hasTarget"); ht.setAccessible(true);
        assertTrue("compass still gets the target arrow with a fix", ht.getBoolean(sv));
    }

    private Object f(String name) throws Exception {
        Field fld = MainActivity.class.getDeclaredField(name); fld.setAccessible(true); return fld.get(a);
    }
    private static boolean blue(Bitmap b, int x, int y) {
        if (x < 0 || y < 0 || x >= b.getWidth() || y >= b.getHeight()) return false;
        int px = b.getPixel(x, y);
        return Color.blue(px) > 180 && Color.red(px) < 130 && Color.green(px) > 80;
    }
}
