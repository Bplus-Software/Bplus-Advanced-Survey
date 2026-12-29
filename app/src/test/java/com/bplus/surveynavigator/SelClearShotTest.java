// B+ GeoCAD Studio - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Point;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

/** Dec 29: a tap on empty map space clears the selection instead of leaving the shape marked.
    Renders the before/after so the change can be seen, not only asserted. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SelClearShotTest {
    private MainActivity a; private Store s;

    private void setup() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        File[] old = new File(c.getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "ar").putString("theme", "light").putString("map", "street").commit();
        a = Robolectric.buildActivity(MainActivity.class).setup().get(); s = a.store;
        s.lines.clear(); s.points.clear(); s.texts.clear(); s.inserts.clear(); s.blocks.clear();
        View v = a.getWindow().getDecorView(); v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1080, 2280);
        double[] ll = Crs.fromKey(s.crsKey()).toLatLon(553030, 2734035); a.map.getController().setCenter(new GeoPoint(ll[0], ll[1])); a.map.getController().setZoom(18.0);
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1080, 2280);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        s.lines.add(line(553000, 2734000, 553020, 2734020));
        s.lines.add(line(553055, 2734050, 553090, 2734085));
        a.cad.setMode(CadUi.SELECT);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private Store.SLine line(double e1, double n1, double e2, double n2) {
        Store.SLine l = new Store.SLine(); l.crs = s.crsKey(); l.layer = "DRAW"; l.color = 3; l.kind = "";
        l.pts.add(new double[]{e1, n1}); l.pts.add(new double[]{e2, n2}); return l;
    }
    private Point px(double e, double n) { double[] ll = Crs.fromKey(s.crsKey()).toLatLon(e, n); Point p = new Point(); a.map.getProjection().toPixels(new GeoPoint(ll[0], ll[1]), p); return p; }
    private void tap(float x, float y) {
        long t = SystemClock.uptimeMillis();
        a.cad.pick(MotionEvent.obtain(t, t, MotionEvent.ACTION_UP, x, y, 0));
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private void shot(String name) throws Exception {
        File dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        View v = a.getWindow().getDecorView();
        Bitmap b = Bitmap.createBitmap(1080, 2280, Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File(dir, name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    @Test public void emptyTapClearsTheSelection() throws Exception {
        setup();
        Point mid = px(553010, 2734010);
        tap(mid.x, mid.y);
        assertEquals("the tap selects the line", 1, a.cad.selKind);
        assertEquals(View.VISIBLE, a.cad.card.getVisibility());
        shot("selclear-1-selected");

        tap(120, 1900);   // empty map space, far from both lines
        assertEquals("an empty tap clears the selection", 0, a.cad.selKind);
        assertEquals(0, a.cad.selTotal());
        assertEquals(View.GONE, a.cad.card.getVisibility());
        assertEquals(View.GONE, a.cad.cardX.getVisibility());
        assertEquals("Select stays on after clearing", CadUi.SELECT, a.cad.mode);
        shot("selclear-2-cleared");
    }
}
