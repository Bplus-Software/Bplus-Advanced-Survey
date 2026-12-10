// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.graphics.Point;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.overlay.Overlay;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/** 1.0.22 (approved Dec 9): 6-cell bar with shrink-to-fit labels, Line/Area inside the Draw grid, Edit icon grid,
    function icons (trim/extend/array/move/break/block), Break-at-point, centred text handle, cloud drag disc, rail 12dp inset. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
public class Ui22Test {
    private MainActivity a; private Store s; private Overlay ov;
    private void setup(String lang) {
        android.content.Context c = RuntimeEnvironment.getApplication();
        File[] old = new File(c.getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", lang).putString("theme", "light").putString("map", "street").commit();
        a = Robolectric.buildActivity(MainActivity.class).setup().get(); s = a.store;
        View v = a.getWindow().getDecorView(); v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1080, 2280);
        for (Overlay o : a.map.getOverlays()) if (o.getClass().getSimpleName().equals("DraftOverlay")) ov = o;
        double[] ll = Crs.fromKey(s.crsKey()).toLatLon(553030, 2734035); a.map.getController().setCenter(new GeoPoint(ll[0], ll[1])); a.map.getController().setZoom(18.0);
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1080, 2280);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private void layoutW(int px) { View v = a.getWindow().getDecorView(); v.measure(View.MeasureSpec.makeMeasureSpec(px, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, px, 2280); }
    private Point px(double e, double n) { double[] ll = Crs.fromKey(s.crsKey()).toLatLon(e, n); Point p = new Point(); a.map.getProjection().toPixels(new GeoPoint(ll[0], ll[1]), p); return p; }

    @Test public void barIsSixCellsAndLabelsFit() {
        for (String lang : new String[]{"en", "ar"}) {
            setup(lang);
            assertEquals("bar cells: Select, Box, Draw, Edit, Measure, Layers - point is the first chip in the Draw grid, box select is its own tool (approved Dec 9)", 6, a.cad.bar.getChildCount());
            for (int i = 0; i < a.cad.bar.getChildCount(); i++) {
                LinearLayout cell = (LinearLayout) a.cad.bar.getChildAt(i);
                TextView tv = (TextView) cell.getChildAt(1);
                assertTrue("cell " + i + " has width", cell.getWidth() > 0);
                float tw = tv.getPaint().measureText(tv.getText().toString());
                assertTrue(lang + " label '" + tv.getText() + "' paints " + tw + " wider than cell " + cell.getWidth(), tw <= cell.getWidth() + 0.5f);
            }
            a.finish();
        }
    }

    @Test public void narrowScreenShrinksLabels() {
        setup("en");
        layoutW(640);   // 320dp at xhdpi-equivalent density: labels must shrink, never clip
        for (int i = 0; i < a.cad.bar.getChildCount(); i++) {
            LinearLayout cell = (LinearLayout) a.cad.bar.getChildAt(i);
            TextView tv = (TextView) cell.getChildAt(1);
            if (cell.getWidth() <= 0) continue;
            float tw = tv.getPaint().measureText(tv.getText().toString());
            assertTrue("label '" + tv.getText() + "' fits narrow cell", tw <= cell.getWidth() + 0.5f);
        }
    }

    @Test public void drawGridHasLineAndArea() {
        setup("en");
        a.cad.drawSheet();
        assertNotNull(a.cad.drawRow);
        StringBuilder chips = new StringBuilder();
        collectDesc(a.cad.drawRow, chips);
        assertTrue(chips.toString(), chips.toString().contains("Line"));
        assertTrue(chips.toString(), chips.toString().contains("Area"));
        assertTrue(chips.toString(), chips.toString().contains("Cloud"));
        assertEquals("grid rows with a thin divider (Dec 10)", 3, a.cad.drawRow.getChildCount());
    }

    @Test public void editGridFivePerRowWithBreak() {
        setup("en");
        a.cad.editRowToggle();
        assertNotNull(a.cad.editRow);
        // Dec 10: the grid is one card with thin dividers (Basem: خطوط رفيعة) - row, divider, row, divider, row; each row is 5 columns + 4 dividers
        assertEquals("5+5+4 grid rows with dividers", 5, a.cad.editRow.getChildCount());
        assertEquals(9, ((ViewGroup) a.cad.editRow.getChildAt(0)).getChildCount());
        assertEquals(9, ((ViewGroup) a.cad.editRow.getChildAt(2)).getChildCount());
        assertEquals(7, ((ViewGroup) a.cad.editRow.getChildAt(4)).getChildCount());   // last row: 4 real cells + 3 dividers, NO blank padding cells (Basem, Dec 10: شيل الزيادات)
        StringBuilder chips = new StringBuilder(); collectDesc(a.cad.editRow, chips);
        assertTrue("Break chip present", chips.toString().contains("Break"));
    }

    private void collectDesc(View v, StringBuilder out) {
        if (v.getContentDescription() != null) out.append(v.getContentDescription()).append('|');
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) collectDesc(((ViewGroup) v).getChildAt(i), out);
    }

    @Test public void functionIconsExist() throws Exception {
        Field f = Class.forName("com.bplus.surveynavigator.Icon").getDeclaredField("P"); f.setAccessible(true);
        @SuppressWarnings("unchecked") Map<String, String> p = (Map<String, String>) f.get(null);
        for (String k : new String[]{"trim", "extend", "array", "move", "break", "block"})
            assertTrue("icon shows its function: " + k, p.containsKey(k) && p.get(k).length() > 5);
    }

    private MotionEvent tap(float x, float y) { long t = SystemClock.uptimeMillis(); return MotionEvent.obtain(t, t, MotionEvent.ACTION_UP, x, y, 0); }

    @Test public void breakSplitsOpenPolyline() {
        setup("en");
        Store.SLine l = new Store.SLine(); l.crs = s.crsKey(); l.layer = "DRAW"; l.color = 3; l.kind = "";
        l.pts.add(new double[]{553000, 2734000}); l.pts.add(new double[]{553100, 2734000}); l.pts.add(new double[]{553100, 2734100}); s.lines.add(l);
        a.cad.startBreak();
        Point on = px(553020, 2734000), mid = px(553050, 2734000);   // step 1 picks the line, step 2 picks the split point
        assertTrue(a.cad.pick(tap(on.x, on.y)));
        assertTrue("step 1 selects the polyline", a.cad.breakOp && a.cad.breakStage == 1);
        assertEquals(1, a.cad.selKind); assertEquals(0, a.cad.selIdx);
        assertEquals("nothing split yet", 1, s.lines.size());
        assertTrue(a.cad.pick(tap(mid.x, mid.y)));
        assertTrue("marker dropped, the flow waits for Cut here (breakfix25, Dec 10)", a.cad.breakOp && a.cad.breakSeg >= 0);
        assertEquals("nothing split before confirm", 1, s.lines.size());
        a.cad.applyBreakCut();
        assertFalse("flow ends after Cut here", a.cad.breakOp);
        assertEquals("split into two", 2, s.lines.size());
        assertEquals(2, s.lines.get(0).pts.size());
        assertEquals(3, s.lines.get(1).pts.size());   // break point + the two remaining vertices
        assertEquals("break point shared", s.lines.get(0).pts.get(1)[0], s.lines.get(1).pts.get(0)[0], 1e-6);
        assertEquals("layer kept", "DRAW", s.lines.get(1).layer);
        assertTrue(Math.abs(s.lines.get(0).pts.get(1)[0] - 553050) < 0.5);
        s.undo();
        assertEquals("one undo restores one line", 1, s.lines.size());
        assertEquals(3, s.lines.get(0).pts.size());
    }

    @Test public void breakOpensClosedRing() {
        setup("en");
        Store.SLine l = new Store.SLine(); l.crs = s.crsKey(); l.layer = "DRAW"; l.closed = true; l.kind = "";
        l.pts.add(new double[]{553000, 2734000}); l.pts.add(new double[]{553100, 2734000}); l.pts.add(new double[]{553100, 2734100}); s.lines.add(l);
        a.cad.startBreak();
        Point on = px(553020, 2734000), mid = px(553050, 2734000);
        assertTrue(a.cad.pick(tap(on.x, on.y)));
        assertTrue(a.cad.pick(tap(mid.x, mid.y)));
        assertTrue("marker dropped, still one closed ring", s.lines.get(0).closed);
        a.cad.applyBreakCut();
        assertEquals("closed ring becomes one open polyline", 1, s.lines.size());
        assertFalse(s.lines.get(0).closed);
        assertEquals(5, s.lines.get(0).pts.size());   // 3 vertices + break point twice
        s.undo(); assertTrue(s.lines.get(0).closed);
    }

    @Test public void textHandleIsCentredOnTheText() throws Exception {
        setup("en");
        Store.SText x = new Store.SText(); x.crs = s.crsKey(); x.e = 553030; x.n = 2734035; x.text = "Plot 7"; x.layer = "TEXT"; s.texts.add(x);
        Method m = ov.getClass().getDeclaredMethod("textHandle", Store.SText.class, org.osmdroid.views.Projection.class); m.setAccessible(true);
        float[] h = (float[]) m.invoke(ov, x, a.map.getProjection());
        Field txf = ov.getClass().getDeclaredField("tx"); txf.setAccessible(true);
        float w = ((android.graphics.Paint) txf.get(ov)).measureText(x.text);
        double[] ll = x.latLon(); Point t = new Point(); a.map.getProjection().toPixels(new GeoPoint(ll[0], ll[1]), t);
        assertEquals("handle x centred on the text", t.x + 6 + w / 2, h[0], 0.5f);
        assertTrue("handle sits on the text line, not beside it", Math.abs(h[1] - t.y) < ((android.graphics.Paint) txf.get(ov)).getTextSize());
    }

    @Test public void cloudMovesWithItsDisc() {
        setup("en");
        Store.SLine l = new Store.SLine(); l.crs = s.crsKey(); l.layer = "DRAW"; l.kind = "R"; l.closed = true; l.param = 1.5;
        l.pts.add(new double[]{553010, 2734010}); l.pts.add(new double[]{553050, 2734010}); l.pts.add(new double[]{553050, 2734050}); l.pts.add(new double[]{553010, 2734050}); s.lines.add(l);
        a.cad.selKind = 1; a.cad.selIdx = 0;
        Point c = px(553030, 2734030);   // vertex average = centreOf for a plain ring
        long t = SystemClock.uptimeMillis();
        MotionEvent d = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, c.x, c.y, 0);
        assertTrue("disc drag must grab the cloud", ov.onTouchEvent(d, a.map));
        double e0 = l.pts.get(0)[0];
        ov.onTouchEvent(MotionEvent.obtain(t, t + 10, MotionEvent.ACTION_MOVE, c.x + 80, c.y, 0), a.map);
        ov.onTouchEvent(MotionEvent.obtain(t, t + 20, MotionEvent.ACTION_UP, c.x + 80, c.y, 0), a.map);
        assertTrue("cloud moved east", l.pts.get(0)[0] > e0 + 1);
        assertTrue(s.canUndo());
        s.undo();
        assertEquals(e0, s.lines.get(0).pts.get(0)[0], 1e-9);   // re-read from the store: undo restores copies
    }

    @Test public void breakOwnsTapsNearSurveyPoints() {
        setup("en");
        Store.SPoint p = new Store.SPoint(); p.name = "P1"; p.crs = s.crsKey(); p.e = 553020; p.n = 2734000; s.points.add(p);   // sits ON the line
        Store.SLine l = new Store.SLine(); l.crs = s.crsKey(); l.layer = "DRAW"; l.kind = "";
        l.pts.add(new double[]{553000, 2734000}); l.pts.add(new double[]{553100, 2734000}); s.lines.add(l);
        a.cad.startBreak();
        Point on = px(553020, 2734000);   // the tap is exactly on the survey point too
        long t = SystemClock.uptimeMillis();
        MotionEvent ev = MotionEvent.obtain(t, t, MotionEvent.ACTION_UP, on.x, on.y, 0);
        boolean consumed = false;
        for (Overlay o : a.map.getOverlays()) if (o.onSingleTapConfirmed(ev, a.map)) { consumed = true; break; }
        assertTrue(consumed);
        assertEquals("the pending Break op owns the tap, not point selection", -1, a.selected);
        assertTrue("step 1 selected the polyline", a.cad.breakStage == 1 && a.cad.selIdx == 0);
    }

    @Test public void railKeepsEdgeInset() throws Exception {
        setup("en");
        s.prefs.edit().putFloat("railX", 0.999f).putFloat("railY", 0.4f).apply();   // saved flush at the right edge (his device state)
        Field ff = MainActivity.class.getDeclaredField("mapNormalFabs"); ff.setAccessible(true);
        View fabs = (View) ff.get(a);
        Method m = MainActivity.class.getDeclaredMethod("applyRailPos", android.widget.FrameLayout.class, LinearLayout.class); m.setAccessible(true);
        android.widget.FrameLayout root = (android.widget.FrameLayout) fabs.getParent();
        m.invoke(a, root, fabs);
        android.widget.FrameLayout.LayoutParams p = (android.widget.FrameLayout.LayoutParams) fabs.getLayoutParams();
        int rightEdge = p.leftMargin + fabs.getWidth();
        assertTrue("rail keeps a 12dp inset from the right edge", rightEdge <= root.getWidth() - a.ui.dp(12) + 1);
    }
}
