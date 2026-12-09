// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Point;
import android.os.Build;
import android.view.View;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.overlay.Overlay;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/** Device feedback Dec 9: selected survey points must LOOK selected (halo ring in the selection color + a kept label),
    and off-screen points cost nothing (no marker, no label drawn). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
public class SelLookTest {
    private MainActivity a; private Store s;

    static final class Rec { final float x, y, r; final int color; final Paint.Style style;
        Rec(float x, float y, float r, Paint p) { this.x = x; this.y = y; this.r = r; this.color = p.getColor(); this.style = p.getStyle(); } }
    static final class RecCanvas extends Canvas {
        final List<Rec> circles = new ArrayList<>();
        int texts, pills;
        @Override public void drawCircle(float cx, float cy, float radius, Paint paint) { circles.add(new Rec(cx, cy, radius, paint)); }
        @Override public void drawText(String text, float x, float y, Paint paint) { texts++; }
        @Override public void drawRoundRect(android.graphics.RectF rect, float rx, float ry, Paint paint) { pills++; }
    }

    private void setup() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        File[] old = new File(c.getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").putString("map", "street").commit();
        a = Robolectric.buildActivity(MainActivity.class).setup().get(); s = a.store;
        s.lines.clear(); s.points.clear(); s.texts.clear(); s.inserts.clear(); s.blocks.clear();
        View v = a.getWindow().getDecorView(); v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1080, 2280);
        Store.SPoint p1 = new Store.SPoint(); p1.name = "1"; p1.crs = s.crsKey(); p1.e = 553000; p1.n = 2734000; s.points.add(p1);
        Store.SPoint p2 = new Store.SPoint(); p2.name = "2"; p2.crs = s.crsKey(); p2.e = 553060; p2.n = 2734060; s.points.add(p2);
        Store.SPoint far = new Store.SPoint(); far.name = "99"; far.crs = s.crsKey(); far.e = 599000; far.n = 3234000; s.points.add(far);   // ~500 km off-screen even at Robolectric's unscaled zoom
        a.refreshAll(); v.layout(0, 0, 1080, 2280);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();   // flush the posted points-fit first, or it overrides the zoom below
        double[] ll = Crs.fromKey(s.crsKey()).toLatLon(553030, 2734035); a.map.getController().setCenter(new GeoPoint(ll[0], ll[1])); a.map.getController().setZoom(18.0);
    }
    private Overlay overlay() {
        for (Overlay o : a.map.getOverlays()) if (o.getClass().getSimpleName().equals("MapOverlay")) return o;
        fail("MapOverlay not found"); return null;
    }
    private Point px(int i) { Point p = new Point(); double[] ll = s.points.get(i).latLon(); a.map.getProjection().toPixels(new GeoPoint(ll[0], ll[1]), p); return p; }

    @Test public void selectedPointDrawsAHaloRing() {
        setup();
        a.cad.selPts.add(1);
        RecCanvas rec = new RecCanvas();
        overlay().draw(rec, a.map, false);
        Point p2 = px(1);
        int rings = 0; boolean haloAtSel = false;
        for (Rec r : rec.circles) {
            if (r.style == Paint.Style.STROKE && r.color == 0xFFD9480F) { rings++; if (Math.hypot(r.x - p2.x, r.y - p2.y) < 4) haloAtSel = true; }
        }
        assertTrue("the selected point carries the orange halo ring", haloAtSel);
        assertEquals("exactly one ring: only the selected point looks selected", 1, rings);
        // the off-screen point drew nothing at all: 2 on-screen markers x 2 circles + 1 ring = 5, never 7
        assertEquals("off-screen points cost nothing (no marker, no label)", 5, rec.circles.size());
    }

    @Test public void allLabelFieldsOffDrawsNoLabelAndNoPill() {
        setup();
        a.store.prefs.edit().putBoolean("labNum", false).putBoolean("labZ", false).putBoolean("labCode", false).commit();
        RecCanvas rec = new RecCanvas();   // horizontal layout
        overlay().draw(rec, a.map, false);
        assertEquals("no label text when every field is off (device feedback Dec 10)", 0, rec.texts);
        assertEquals("no empty pill either", 0, rec.pills);
        assertEquals("markers still draw", 4, rec.circles.size());
        a.store.prefs.edit().putBoolean("labVertical", true).commit();   // vertical layout: same rule
        RecCanvas rec2 = new RecCanvas();
        overlay().draw(rec2, a.map, false);
        assertEquals(0, rec2.texts); assertEquals(0, rec2.pills);
    }

    @Test public void labelsOnDrawTextAndPills() {
        setup();   // defaults: Number on
        RecCanvas rec = new RecCanvas();
        overlay().draw(rec, a.map, false);
        assertTrue("labels draw when a field is on", rec.texts >= 2);
        assertTrue("each label on its pill", rec.pills >= 2);
    }

    @Test public void unselectedDrawsNoRing() {
        setup();
        RecCanvas rec = new RecCanvas();
        overlay().draw(rec, a.map, false);
        for (Rec r : rec.circles) assertFalse("no halo without a selection", r.style == Paint.Style.STROKE && r.color == 0xFFD9480F);
    }
}
