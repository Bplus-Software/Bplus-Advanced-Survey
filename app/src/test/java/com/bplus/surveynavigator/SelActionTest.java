// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.app.AlertDialog;
import android.graphics.Point;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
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
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;

/** 1.0.23 test-plan item (parent, Dec 9): after a box select, switching to one shape by tap or by Find,
    the real Delete/Copy/Move/undo act ONLY on the visible selection - never on stale box members. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
public class SelActionTest {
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
        Store.SLine l = new Store.SLine(); l.crs = s.crsKey(); l.layer = "DRAW"; l.color = 3; l.kind = "";
        l.pts.add(new double[]{553000, 2734000}); l.pts.add(new double[]{553020, 2734020}); s.lines.add(l);
        Store.SPoint p = new Store.SPoint(); p.name = "P1"; p.crs = s.crsKey(); p.e = 553100; p.n = 2734100; s.points.add(p);
        Store.SText t = new Store.SText(); t.crs = s.crsKey(); t.layer = "TEXT"; t.text = "Plot 7"; t.e = 553110; t.n = 2734110; t.h = 2; s.texts.add(t);
        Store.SBlk b1 = new Store.SBlk("B1"); Store.SLine m1 = new Store.SLine(); m1.crs = s.crsKey(); m1.layer = "0"; m1.kind = ""; m1.pts.add(new double[]{0, 0}); m1.pts.add(new double[]{1, 0}); b1.members.add(m1); s.blocks.add(b1);   // a def on a visible layer: the insert is selectable under the hidden-layer guard (Dec 10)
        Store.SIns ins = new Store.SIns(); ins.name = "B1"; ins.crs = s.crsKey(); ins.e = 553120; ins.n = 2734120; s.inserts.add(ins);
    }
    private Point px(double e, double n) { double[] ll = Crs.fromKey(s.crsKey()).toLatLon(e, n); Point p = new Point(); a.map.getProjection().toPixels(new GeoPoint(ll[0], ll[1]), p); return p; }
    private void tap(float x, float y) { long t = SystemClock.uptimeMillis(); a.cad.pick(MotionEvent.obtain(t, t, MotionEvent.ACTION_UP, x, y, 0)); ShadowLooper.runUiThreadTasksIncludingDelayedTasks(); }
    private void boxThree() {   // box around the point+text+insert only
        Point p0 = px(553095, 2734130), p1 = px(553125, 2734095);
        a.cad.applyBoxSelect(Math.min(p0.x, p1.x), Math.min(p0.y, p1.y), Math.max(p0.x, p1.x), Math.max(p0.y, p1.y), true, a.map);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(3, a.cad.selTotal());
    }
    private void tapLine() { Point m = px(553010, 2734010); tap(m.x, m.y); assertEquals(1, a.cad.selKind); assertEquals(0, a.cad.selTotal()); }
    private View findByCd(View root, String cd) {
        if (cd.equals(root.getContentDescription() == null ? "" : root.getContentDescription().toString())) return root;
        if (root instanceof ViewGroup) { ViewGroup g = (ViewGroup) root; for (int i = 0; i < g.getChildCount(); i++) { View f = findByCd(g.getChildAt(i), cd); if (f != null) return f; } }
        return null;
    }
    private void confirmLatest() {
        AlertDialog d = ShadowAlertDialog.getLatestAlertDialog(); assertNotNull(d);
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }

    @Test public void deleteAfterBoxThenTapHitsOnlyTheTappedShape() {
        setup(); boxThree(); tapLine();
        findByCd(a.cad.card, "Delete").performClick(); ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        confirmLatest();   // destructive: red + confirm, one undo
        assertEquals(0, s.lines.size());
        assertEquals(1, s.points.size()); assertEquals(1, s.texts.size()); assertEquals(1, s.inserts.size());
        assertTrue(s.undo());
        assertEquals(1, s.lines.size());
        assertEquals(1, s.points.size()); assertEquals(1, s.texts.size()); assertEquals(1, s.inserts.size());
    }

    @Test public void moveAfterBoxThenTapHitsOnlyTheTappedShape() {
        setup(); boxThree(); tapLine();
        findByCd(a.cad.card, "Move").performClick(); ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        AlertDialog d = ShadowAlertDialog.getLatestAlertDialog(); assertNotNull(d);
        List<EditText> eds = new ArrayList<>(); collectEds(d.getWindow().getDecorView(), eds);
        assertEquals(2, eds.size()); eds.get(0).setText("5"); eds.get(1).setText("0");
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(553005, s.lines.get(0).pts.get(0)[0], 0.01);
        assertEquals(553100, s.points.get(0).e, 0.01); assertEquals(553110, s.texts.get(0).e, 0.01); assertEquals(553120, s.inserts.get(0).e, 0.01);
        assertTrue(s.undo());
        assertEquals(553000, s.lines.get(0).pts.get(0)[0], 0.01);
    }
    private void collectEds(View v, List<EditText> out) {
        if (v instanceof EditText) out.add((EditText) v);
        if (v instanceof ViewGroup) { ViewGroup g = (ViewGroup) v; for (int i = 0; i < g.getChildCount(); i++) collectEds(g.getChildAt(i), out); }
    }

    @Test public void copyAfterBoxThenTapCopiesOnlyTheTappedShape() {
        setup(); boxThree(); tapLine();
        findByCd(a.cad.card, "Copy").performClick(); ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        AlertDialog d = ShadowAlertDialog.getLatestAlertDialog(); assertNotNull(d);
        List<EditText> eds = new ArrayList<>(); collectEds(d.getWindow().getDecorView(), eds);
        eds.get(0).setText("5"); eds.get(1).setText("0");
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(2, s.lines.size());
        assertEquals(1, s.points.size()); assertEquals(1, s.texts.size()); assertEquals(1, s.inserts.size());
        assertTrue(s.undo());
        assertEquals(1, s.lines.size());
    }

    @Test public void deleteAfterBoxThenFindJumpHitsOnlyTheFoundText() {
        setup(); boxThree();
        a.cad.findDialog(); ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        AlertDialog d = ShadowAlertDialog.getLatestAlertDialog(); assertNotNull(d);
        List<EditText> eds = new ArrayList<>(); collectEds(d.getWindow().getDecorView(), eds);
        assertEquals(1, eds.size()); eds.get(0).setText("Plot");
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        android.widget.ListView lv = findLv(d.getWindow().getDecorView()); assertNotNull(lv);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        lv.performItemClick(lv.getChildAt(0), 0, lv.getAdapter().getItemId(0));
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(2, a.cad.selKind); assertEquals(0, a.cad.selTotal());   // the jump owns the selection now
        findByCd(a.cad.card, "Delete").performClick(); ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        confirmLatest();
        assertEquals(0, s.texts.size());
        assertEquals(1, s.lines.size()); assertEquals(1, s.points.size()); assertEquals(1, s.inserts.size());
        assertTrue(s.undo());
        assertEquals(1, s.texts.size());
    }
    private android.widget.ListView findLv(View v) {
        if (v instanceof android.widget.ListView) return (android.widget.ListView) v;
        if (v instanceof ViewGroup) { ViewGroup g = (ViewGroup) v; for (int i = 0; i < g.getChildCount(); i++) { android.widget.ListView f = findLv(g.getChildAt(i)); if (f != null) return f; } }
        return null;
    }

    @Test public void multiDeleteStillHitsEveryBoxMember() {   // the multi path itself is unchanged
        setup(); boxThree();
        findByCd(a.cad.card, "Delete").performClick(); ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        confirmLatest();
        assertEquals(1, s.lines.size());   // the line was never in the box
        assertEquals(0, s.points.size()); assertEquals(0, s.texts.size()); assertEquals(0, s.inserts.size());
        assertTrue(s.undo());
        assertEquals(1, s.points.size()); assertEquals(1, s.texts.size()); assertEquals(1, s.inserts.size());
    }
}
