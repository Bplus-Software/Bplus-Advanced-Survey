// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.app.AlertDialog;
import android.graphics.Point;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.overlay.Overlay;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;

/** Device feedback Dec 9: box select arms with a LONG PRESS then drag, catches points/texts/blocks too,
    and ANY selection (even one point or one shape) shows the bottom action bar with Delete. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
public class BoxSelect2Test {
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
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private Store.SLine line(double e, double n) {
        Store.SLine l = new Store.SLine(); l.crs = s.crsKey(); l.layer = "DRAW"; l.color = 3; l.kind = "";
        l.pts.add(new double[]{e, n}); l.pts.add(new double[]{e + 20, n + 20});
        return l;
    }
    private void addAll() {
        s.lines.add(line(553000, 2734000));
        Store.SPoint p = new Store.SPoint(); p.name = "P1"; p.crs = s.crsKey(); p.e = 553100; p.n = 2734100; s.points.add(p);
        Store.SText t = new Store.SText(); t.crs = s.crsKey(); t.layer = "TEXT"; t.text = "Plot 7"; t.e = 553060; t.n = 2734060; t.h = 2; s.texts.add(t);
        Store.SBlk b = new Store.SBlk("B1"); Store.SLine m = new Store.SLine(); m.crs = s.crsKey(); m.pts.add(new double[]{0, 0}); m.pts.add(new double[]{1, 0}); b.members.add(m); s.blocks.add(b);
        Store.SIns ins = new Store.SIns(); ins.name = "B1"; ins.crs = s.crsKey(); ins.e = 553130; ins.n = 2734130; s.inserts.add(ins);
    }
    private Point px(double e, double n) { double[] ll = Crs.fromKey(s.crsKey()).toLatLon(e, n); Point p = new Point(); a.map.getProjection().toPixels(new GeoPoint(ll[0], ll[1]), p); return p; }
    private void touch(int action, float x, float y) { long t = SystemClock.uptimeMillis(); ov.onTouchEvent(MotionEvent.obtain(t, t, action, x, y, 0), a.map); }
    private Button findBtn(View root, String text) {
        List<Button> out = new ArrayList<>(); collect(root, out);
        for (Button b : out) if (text.contentEquals(b.getText())) return b;
        return null;
    }
    private View findCell(View root, String caption) {   // the approved Dec 9 icon bars are clickable cells with the caption as content description
        List<View> stack = new ArrayList<>(); stack.add(root);
        while (!stack.isEmpty()) {
            View v = stack.remove(0);
            if (caption.contentEquals(v.getContentDescription() == null ? "" : v.getContentDescription())) return v;
            if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) stack.add(((ViewGroup) v).getChildAt(i));
        }
        return null;
    }
    private void collect(View v, List<Button> out) {
        if (v instanceof Button) out.add((Button) v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) collect(((ViewGroup) v).getChildAt(i), out);
    }

    @Test public void longPressThenDragSelects() {
        setup(); s.lines.add(line(553000, 2734000)); s.lines.add(line(553060, 2734060));
        a.cad.setMode(CadUi.SELECT);   // the window gesture lives inside Select (Box merged, approved Dec 10)
        Point p0 = px(553000, 2734000), p1 = px(553080, 2734080);
        touch(MotionEvent.ACTION_DOWN, p0.x - 150, p0.y + 150);
        ShadowLooper.shadowMainLooper().idleFor(600, TimeUnit.MILLISECONDS);   // the long press fires
        touch(MotionEvent.ACTION_MOVE, p1.x + 150, p1.y - 150);
        touch(MotionEvent.ACTION_UP, p1.x + 150, p1.y - 150);
        assertEquals("long press then drag must box-select both lines", 2, a.cad.selSet.size());
    }

    @Test public void quickDragDoesNotSelect() {
        setup(); s.lines.add(line(553000, 2734000));
        Point p0 = px(553000, 2734000);
        touch(MotionEvent.ACTION_DOWN, p0.x - 150, p0.y + 150);
        touch(MotionEvent.ACTION_MOVE, p0.x - 60, p0.y + 60);   // a fast drag before the long press: pan, not a box
        touch(MotionEvent.ACTION_MOVE, p0.x + 100, p0.y - 100);
        touch(MotionEvent.ACTION_UP, p0.x + 100, p0.y - 100);
        assertEquals("no long press: nothing selected", 0, a.cad.selTotal());
        assertTrue(a.cad.selSet.isEmpty());
    }

    @Test public void boxIncludesPointsTextsInserts() {
        setup(); addAll();
        Point lo = px(552900, 2733900), hi = px(553200, 2734200);
        a.cad.applyBoxSelect(Math.min(lo.x, hi.x), Math.min(lo.y, hi.y), Math.max(lo.x, hi.x), Math.max(lo.y, hi.y), true, a.map);
        assertEquals(1, a.cad.selSet.size());
        assertEquals("box must catch survey points", 1, a.cad.selPts.size());
        assertEquals("box must catch texts", 1, a.cad.selTxts.size());
        assertEquals("box must catch block inserts", 1, a.cad.selIns.size());
        assertEquals(View.VISIBLE, a.cad.card.getVisibility());
        assertNotNull("the action bar must offer Delete", findCell(a.cad.card, "Delete"));
    }

    @Test public void singlePointBoxShowsActionBar() {
        setup();
        Store.SPoint p = new Store.SPoint(); p.name = "P1"; p.crs = s.crsKey(); p.e = 553100; p.n = 2734100; s.points.add(p);
        Point c = px(553100, 2734100);
        a.cad.applyBoxSelect(c.x - 20, c.y - 20, c.x + 20, c.y + 20, true, a.map);
        assertEquals(1, a.cad.selPts.size());
        assertEquals(View.VISIBLE, a.cad.card.getVisibility());
        View del = findCell(a.cad.card, "Delete");
        assertNotNull("even a single point must show the action bar with Delete", del);
    }

    @Test public void singleShapeShowsActionBar() {
        setup(); s.lines.add(line(553000, 2734000));
        Point p0 = px(553000, 2734000), p1 = px(553020, 2734020);
        a.cad.applyBoxSelect(Math.min(p0.x, p1.x) - 10, Math.min(p0.y, p1.y) - 10, Math.max(p0.x, p1.x) + 10, Math.max(p0.y, p1.y) + 10, true, a.map);
        assertEquals(1, a.cad.selKind); assertTrue(a.cad.selSet.isEmpty());   // single shape keeps its card
        assertEquals(View.VISIBLE, a.cad.card.getVisibility());
        assertNotNull("a single shape must show a Delete cell", findCell(a.cad.card, "Delete"));
    }

    @Test public void deleteViaBarRemovesAllTypesOneUndo() {
        setup(); addAll();
        Point lo = px(552900, 2733900), hi = px(553200, 2734200);
        a.cad.applyBoxSelect(Math.min(lo.x, hi.x), Math.min(lo.y, hi.y), Math.max(lo.x, hi.x), Math.max(lo.y, hi.y), true, a.map);
        View del = findCell(a.cad.card, "Delete"); assertNotNull("the action bar must offer Delete", del); del.performClick();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        AlertDialog d = ShadowAlertDialog.getLatestAlertDialog(); assertNotNull("delete asks for confirmation", d);
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertTrue(s.lines.isEmpty()); assertTrue(s.points.isEmpty()); assertTrue(s.texts.isEmpty()); assertTrue(s.inserts.isEmpty());
        s.undo();
        assertEquals("one undo restores the line", 1, s.lines.size());
        assertEquals("one undo restores the point", 1, s.points.size());
        assertEquals("one undo restores the text", 1, s.texts.size());
        assertEquals("one undo restores the insert", 1, s.inserts.size());
    }

    @Test public void singlePointCardHasDelete() throws Exception {
        setup();
        Store.SPoint p = new Store.SPoint(); p.name = "P9"; p.crs = s.crsKey(); p.e = 553100; p.n = 2734100; s.points.add(p);
        a.selected = 0;
        java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod("updateSelCard"); m.setAccessible(true); m.invoke(a);
        java.lang.reflect.Field f = MainActivity.class.getDeclaredField("selCard"); f.setAccessible(true);
        View card = (View) f.get(a);
        assertEquals(View.VISIBLE, card.getVisibility());
        Button del = findBtn(card, "Delete");
        assertNotNull("a tapped survey point must show Delete", del);
        del.performClick();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        AlertDialog d = ShadowAlertDialog.getLatestAlertDialog(); assertNotNull(d);
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertTrue(s.points.isEmpty());
        s.undo();
        assertEquals("one undo restores the point", 1, s.points.size());
    }
}
