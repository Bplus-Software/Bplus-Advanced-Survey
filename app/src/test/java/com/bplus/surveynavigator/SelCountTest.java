// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.graphics.Point;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/** Device bug Dec 9: one tapped polyline showed "3 selected". Root cause: the tap pick cleared
    selSet only; box-selected points/texts/blocks survived into the next selection and multiCard
    counted the stale members (Delete would have removed entities the user could not see selected). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
public class SelCountTest {
    private MainActivity a; private Store s;
    private void setup() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        File[] old = new File(c.getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").putString("map", "street").commit();
        a = Robolectric.buildActivity(MainActivity.class).setup().get(); s = a.store;
        s.lines.clear(); s.points.clear(); s.texts.clear(); s.inserts.clear(); s.blocks.clear();
        View v = a.getWindow().getDecorView(); v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1080, 2280);
        double[] ll = Crs.fromKey(s.crsKey()).toLatLon(553030, 2734035); a.map.getController().setCenter(new GeoPoint(ll[0], ll[1])); a.map.getController().setZoom(18.0);
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1080, 2280);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private Store.SLine poly3(double e, double n) {   // one plain polyline, 3 vertices, 2 segments
        Store.SLine l = new Store.SLine(); l.crs = s.crsKey(); l.layer = "DRAW"; l.color = 3; l.kind = "";
        l.pts.add(new double[]{e, n}); l.pts.add(new double[]{e + 15, n + 12}); l.pts.add(new double[]{e + 30, n});
        return l;
    }
    private Point px(double e, double n) { double[] ll = Crs.fromKey(s.crsKey()).toLatLon(e, n); Point p = new Point(); a.map.getProjection().toPixels(new GeoPoint(ll[0], ll[1]), p); return p; }
    private void tap(float x, float y) { long t = SystemClock.uptimeMillis(); a.cad.pick(MotionEvent.obtain(t, t, MotionEvent.ACTION_UP, x, y, 0)); ShadowLooper.runUiThreadTasksIncludingDelayedTasks(); }
    private boolean countShown() {
        List<TextView> out = new ArrayList<>(); collect(a.getWindow().getDecorView(), out);
        for (TextView t : out) { String x = t.getText().toString(); if (x.contains("shapes selected") || x.contains("points selected") || x.contains("texts selected") || x.contains("blocks selected")) return true; }
        return false;
    }
    private void collect(View v, List<TextView> out) {
        if (v instanceof TextView) out.add((TextView) v);
        if (v instanceof android.view.ViewGroup) { android.view.ViewGroup g = (android.view.ViewGroup) v; for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), out); }
    }

    @Test public void singlePolylineTapCountsOne() {   // parent ask: single 3-vertex polyline by tap
        setup();
        s.lines.add(poly3(553000, 2734000));
        Point m = px(553015, 2734012); tap(m.x, m.y);   // midpoint of the first segment
        assertEquals(1, a.cad.selKind); assertEquals(0, a.cad.selIdx);
        assertEquals(0, a.cad.selTotal());               // no stale members, no count panel
        assertFalse(countShown());
    }

    @Test public void singlePolylineBoxCountsOne() {   // parent ask: single 3-vertex polyline by box
        setup();
        s.lines.add(poly3(553000, 2734000));
        Point p0 = px(552995, 2734025), p1 = px(553035, 2733995);
        a.cad.applyBoxSelect(Math.min(p0.x, p1.x), Math.min(p0.y, p1.y), Math.max(p0.x, p1.x), Math.max(p0.y, p1.y), true, a.map);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(1, a.cad.selKind); assertEquals(0, a.cad.selIdx);   // collapsed to the single-shape card
        assertEquals(0, a.cad.selTotal());
        assertFalse(countShown());
    }

    @Test public void tapAfterBoxLeavesNoStaleMembers() {   // the device scenario: box first, then tap the line
        setup();
        s.lines.add(poly3(553000, 2734000));
        Store.SPoint p = new Store.SPoint(); p.name = "P1"; p.crs = s.crsKey(); p.e = 553100; p.n = 2734100; s.points.add(p);
        Store.SText tx = new Store.SText(); tx.crs = s.crsKey(); tx.layer = "TEXT"; tx.text = "Plot 7"; tx.e = 553110; tx.n = 2734110; tx.h = 2; s.texts.add(tx);
        Store.SBlk b1 = new Store.SBlk("B1"); Store.SLine m1 = new Store.SLine(); m1.crs = s.crsKey(); m1.layer = "0"; m1.kind = ""; m1.pts.add(new double[]{0, 0}); m1.pts.add(new double[]{1, 0}); b1.members.add(m1); s.blocks.add(b1);   // a def on a visible layer: the insert is selectable under the hidden-layer guard (Dec 10)
        Store.SIns ins = new Store.SIns(); ins.name = "B1"; ins.crs = s.crsKey(); ins.e = 553120; ins.n = 2734120; s.inserts.add(ins);
        Point p0 = px(553095, 2734130), p1 = px(553125, 2734095);   // box around the point+text+insert only: 3 members
        a.cad.applyBoxSelect(Math.min(p0.x, p1.x), Math.min(p0.y, p1.y), Math.max(p0.x, p1.x), Math.max(p0.y, p1.y), true, a.map);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(3, a.cad.selTotal());                           // box set shows "3 ... selected"
        assertTrue(countShown());
        Point m = px(553015, 2734012); tap(m.x, m.y);                // now tap the polyline alone
        assertEquals(1, a.cad.selKind); assertEquals(0, a.cad.selIdx);
        assertEquals(0, a.cad.selTotal());                           // stale point/text/insert must be gone
        assertFalse(countShown());
    }
}
