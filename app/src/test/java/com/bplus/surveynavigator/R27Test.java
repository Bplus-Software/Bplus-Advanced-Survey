// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.graphics.Color;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/** 1.0.27 round: colon coordinate readouts, point card one-line fit + X, empty-tap dismissal,
    tool-panel grids (thin dividers, aligned last row), swatch scroll row, enlarged glyphs,
    panel transparency setting, text label tap target. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
public class R27Test {
    private MainActivity a; private Store s;
    private void setup() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        File[] old = new File(c.getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").putString("map", "street").commit();
        a = Robolectric.buildActivity(MainActivity.class).setup().get(); s = a.store;
        s.lines.clear(); s.points.clear(); s.texts.clear(); s.inserts.clear(); s.blocks.clear();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private static Store.SPoint point(Store s, String nm) {
        Store.SPoint p = new Store.SPoint(); p.name = nm; p.layer = "PTS"; p.crs = s.crsKey(); p.e = 553100; p.n = 2734100; s.points.add(p); return p;
    }
    private static MotionEvent ev(int action, long t, float x, float y) { return MotionEvent.obtain(t, t, action, x, y, 0); }
    private static View findDesc(View v, String d) {
        if (d.equals(v.getContentDescription())) return v;
        if (v instanceof ViewGroup) { ViewGroup g = (ViewGroup) v; for (int i = 0; i < g.getChildCount(); i++) { View q = findDesc(g.getChildAt(i), d); if (q != null) return q; } }
        return null;
    }
    private void selectPoint(int i) throws Exception {
        java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod("select", int.class); m.setAccessible(true); m.invoke(a, i);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }

    // ------------------------------------------------ point card readouts (one fit line each, colons)
    @Test public void pointCardCoordsOneLineWithColons() throws Exception {
        setup();
        Store.SPoint p = point(s, "2251"); p.hasZ = true; p.z = 76.68;
        selectPoint(0);
        LinearLayout sub = a.selSub;
        assertTrue("rows", sub.getChildCount() >= 1);
        TextView co = (TextView) sub.getChildAt(0);
        String got = co.getText().toString();
        assertTrue("E: " + got, got.startsWith("E:"));
        assertTrue("N: " + got, got.contains("  N:"));
        assertTrue("Z: " + got, got.contains("  Z:"));
        assertEquals(1, co.getMaxLines());   // shrink-to-fit one line, never wraps mid-value (device screenshot Dec 10)
    }

    @Test public void pointCardNoZOmitsZ() throws Exception {
        setup();
        point(s, "P1");
        selectPoint(0);
        String got = ((TextView) a.selSub.getChildAt(0)).getText().toString();
        assertFalse("no Z: " + got, got.contains("Z:"));
    }

    // ------------------------------------------------ dismissal
    @Test public void pointCardClosesWithX() throws Exception {
        setup();
        point(s, "2251");
        selectPoint(0);
        View x = findDesc(a.selCard, "Close"); assertNotNull("X button", x);
        x.performClick();
        assertEquals(-1, a.selected);
        assertEquals(View.GONE, a.selCard.getVisibility());
    }

    @Test public void emptyTapHidesPointCardKeepsSelection() throws Exception {   // updated Dec 10: the point stays selected until the card's X (R28Test covers CAD shapes)
        setup();
        point(s, "2251");
        double[] ll = Crs.fromKey(s.crsKey()).toLatLon(553100, 2734100);
        a.map.getController().setCenter(new GeoPoint(ll[0], ll[1])); a.map.getController().setZoom(18.0);
        selectPoint(0);
        assertEquals(0, a.selected);
        assertEquals(View.VISIBLE, a.selCard.getVisibility());
        long t = 1000;
        a.map.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, t, 30, 300)); t += 16;
        a.map.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, t, 30, 300));
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals("the point stays selected", 0, a.selected);
        assertEquals("only the panel is dismissed", View.GONE, a.selCard.getVisibility());
        java.lang.reflect.Field of = MainActivity.class.getDeclaredField("mapOverlay"); of.setAccessible(true);   // the overlay fills pts in draw(); Robolectric never draws, so seed the projected list
        java.lang.reflect.Field pf = of.get(a).getClass().getDeclaredField("pts"); pf.setAccessible(true);
        ((java.util.List<GeoPoint>) pf.get(of.get(a))).add(new GeoPoint(ll[0], ll[1]));
        android.graphics.Point pm = new android.graphics.Point(); a.map.getProjection().toPixels(new GeoPoint(ll[0], ll[1]), pm);
        long t2 = 2000;   // re-tapping the point reopens the card
        a.map.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, t2, pm.x, pm.y)); t2 += 16;
        a.map.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, t2, pm.x, pm.y));
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(0, a.selected);
        assertEquals("re-tapping the selected point reopens the card", View.VISIBLE, a.selCard.getVisibility());
    }

    @Test public void cadCardClosesWithX() throws Exception {
        setup();
        Store.SText x0 = new Store.SText(); x0.text = "BOUNDARY"; x0.layer = "TEXT"; x0.crs = s.crsKey(); x0.e = 553110; x0.n = 2734110; x0.h = 2; s.texts.add(x0);
        a.cad.selKind = 2; a.cad.selIdx = 0;
        a.cad.refreshCard();
        assertEquals(View.VISIBLE, a.cad.card.getVisibility());
        assertEquals(View.VISIBLE, a.cad.cardX.getVisibility());
        a.cad.closeCard();
        assertEquals(0, a.cad.selKind);
        assertEquals(View.GONE, a.cad.card.getVisibility());
        assertEquals(View.GONE, a.cad.cardX.getVisibility());
    }

    // ------------------------------------------------ text tap target (device: tapping a text selected nothing)
    @Test public void tappingTextLabelSelectsIt() {
        setup();
        Store.SText x0 = new Store.SText(); x0.text = "BOUNDARY LINE 12"; x0.layer = "TEXT"; x0.crs = s.crsKey(); x0.e = 553100; x0.n = 2734100; x0.h = 2; s.texts.add(x0);
        double[] ll = Crs.fromKey(s.crsKey()).toLatLon(553100, 2734100);
        a.map.getController().setCenter(new GeoPoint(ll[0], ll[1])); a.map.getController().setZoom(18.0);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        android.graphics.Point px = new android.graphics.Point();
        a.map.getProjection().toPixels(new GeoPoint(ll[0], ll[1]), px);
        android.graphics.Paint tp = new android.graphics.Paint(); tp.setTextSize(24);
        float cx = px.x + 6 + tp.measureText(x0.text) / 2, cy = px.y - 12;   // the drawn label's centre, far from the anchor
        assertTrue("label centre lands inside the tap target", a.cad.pick(ev(MotionEvent.ACTION_UP, 1000, cx, cy)));
        assertEquals(2, a.cad.selKind); assertEquals(0, a.cad.selIdx);
    }

    // ------------------------------------------------ block tap-pick (Basem: الضغط على البلوكات)
    private Store.SIns blockAt(double e, double n) {
        Store.SBlk bk = new Store.SBlk("TREE");
        Store.SLine m = new Store.SLine(); m.crs = s.crsKey(); m.layer = "0"; m.kind = "";
        m.pts.add(new double[]{-5, -5}); m.pts.add(new double[]{5, -5}); m.pts.add(new double[]{5, 5}); m.pts.add(new double[]{-5, 5}); m.closed = true;
        bk.members.add(m); s.blocks.add(bk);
        Store.SIns ins = new Store.SIns(); ins.name = "TREE"; ins.crs = s.crsKey(); ins.e = e; ins.n = n; ins.sx = 1; ins.sy = 1; ins.rot = 0;
        s.inserts.add(ins); return ins;
    }
    @Test public void tappingBlockSelectsIt() {
        setup();
        blockAt(553100, 2734100);
        double[] ll = Crs.fromKey(s.crsKey()).toLatLon(553100, 2734100);
        a.map.getController().setCenter(new GeoPoint(ll[0], ll[1])); a.map.getController().setZoom(18.0);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        android.graphics.Point px = new android.graphics.Point();
        a.map.getProjection().toPixels(new GeoPoint(ll[0], ll[1]), px);
        assertTrue("tap on the block", a.cad.pick(ev(MotionEvent.ACTION_UP, 1000, px.x + 4, px.y + 4)));
        assertEquals(1, a.cad.selIns.size()); assertEquals(Integer.valueOf(0), a.cad.selIns.get(0));
        assertEquals(-1, a.cad.selIdx);   // same panel state as a box-selected block
        assertEquals(View.VISIBLE, a.cad.card.getVisibility());
        StringBuilder txt = new StringBuilder(); collectText(a.cad.card, txt);
        assertTrue("panel names the block: " + txt, txt.toString().contains("block"));
    }
    @Test public void tappingBesideBlockMisses() {
        setup();
        blockAt(553100, 2734100);
        double[] ll = Crs.fromKey(s.crsKey()).toLatLon(553100, 2734100);
        a.map.getController().setCenter(new GeoPoint(ll[0], ll[1])); a.map.getController().setZoom(18.0);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        android.graphics.Point px = new android.graphics.Point();
        a.map.getProjection().toPixels(new GeoPoint(ll[0], ll[1]), px);
        a.cad.pick(ev(MotionEvent.ACTION_UP, 1000, px.x + 400, px.y + 400));   // far outside the block
        assertTrue("no block selected", a.cad.selIns.isEmpty());
    }
    @Test public void blockBoundsCoverMembers() {
        setup();
        Store.SIns ins = blockAt(553100, 2734100);
        double[] ll = Crs.fromKey(s.crsKey()).toLatLon(553100, 2734100);
        a.map.getController().setCenter(new GeoPoint(ll[0], ll[1])); a.map.getController().setZoom(18.0);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        android.graphics.Point px = new android.graphics.Point();
        a.map.getProjection().toPixels(new GeoPoint(ll[0], ll[1]), px);
        float[] bb = a.cad.insScreenBounds(ins, a.map.getProjection());
        assertNotNull(bb);
        assertTrue("left of insert", bb[0] < px.x); assertTrue("right of insert", bb[2] > px.x);
        assertTrue("above insert", bb[1] < px.y); assertTrue("below insert", bb[3] > px.y);
    }
    private static void collectText(View v, StringBuilder out) {
        if (v instanceof TextView) { out.append(((TextView) v).getText()).append('|'); }
        if (v instanceof ViewGroup) { ViewGroup g = (ViewGroup) v; for (int i = 0; i < g.getChildCount(); i++) collectText(g.getChildAt(i), out); }
    }

    // ------------------------------------------------ tool panel grids (thin dividers, aligned last row)
    @Test public void editPanelIsAnAlignedGrid() {
        setup();
        a.cad.editRowToggle();
        LinearLayout grid = a.cad.editRow; assertNotNull(grid);
        int rows = 0, divs = 0;
        for (int i = 0; i < grid.getChildCount(); i++) { View q = grid.getChildAt(i); if (q instanceof LinearLayout) rows++; else divs++; }
        assertEquals(3, rows);   // 14 ops, 5 per row
        assertEquals(2, divs);   // thin horizontal dividers between rows
        int ri = 0;
        for (int i = 0; i < grid.getChildCount(); i++) {
            View q = grid.getChildAt(i); if (!(q instanceof LinearLayout)) continue;
            ViewGroup row = (ViewGroup) q; ri++;
            int cells = 0; for (int k = 0; k < row.getChildCount(); k++) if (row.getChildAt(k) instanceof LinearLayout) cells++;
            assertEquals("row " + ri + " cells, no blank padding cells (Basem, Dec 10: شيل الزيادات)", ri < 3 ? 5 : 4, cells);
            assertEquals("row " + ri + ": cells + (cells-1) thin dividers", cells * 2 - 1, row.getChildCount());
        }
        a.cad.hideDrawRow();
    }

    @Test public void measurePanelIsOneGridRow() {
        setup();
        a.cad.measureRowToggle();
        LinearLayout grid = a.cad.measRow; assertNotNull(grid);
        assertEquals(1, grid.getChildCount());
        ViewGroup row = (ViewGroup) grid.getChildAt(0);
        int cells = 0; for (int k = 0; k < row.getChildCount(); k++) if (row.getChildAt(k) instanceof LinearLayout) cells++;
        assertEquals(5, cells);
        a.cad.hideDrawRow();
    }

    // ------------------------------------------------ settings: full swatch palette + transparency slider
    private static View findType(View v, Class<?> t) {
        if (t.isInstance(v)) return v;
        if (v instanceof ViewGroup) { ViewGroup g = (ViewGroup) v; for (int i = 0; i < g.getChildCount(); i++) { View q = findType(g.getChildAt(i), t); if (q != null) return q; } }
        return null;
    }
    @Test public void pointColorPaletteShowsAllChoices() throws Exception {
        setup();
        java.lang.reflect.Field pf = MainActivity.class.getDeclaredField("panels"); pf.setAccessible(true);
        View settings = ((View[]) pf.get(a))[3];
        View card = settings.findViewWithTag("point-marker-settings");
        assertNotNull("Auto has its own row",card.findViewWithTag("marker-auto"));
        assertNull("all fixed colors fit without scrolling",findType(card,HorizontalScrollView.class));
        for (int i=0;i<8;i++) assertNotNull("fixed color " + i,card.findViewWithTag("marker-color-"+i));
        assertNotNull("transparency slider", findType(settings, android.widget.SeekBar.class));
    }

    // ------------------------------------------------ panel transparency
    @Test public void panelAlphaAppliesToCard() {
        setup();
        android.content.SharedPreferences pr = RuntimeEnvironment.getApplication().getSharedPreferences("sn", 0);
        pr.edit().putInt("panelAlpha", 85).commit();
        assertEquals(217, Color.alpha(new Ui(RuntimeEnvironment.getApplication(), s).card));
        pr.edit().putInt("panelAlpha", 100).commit();
        assertEquals(255, Color.alpha(new Ui(RuntimeEnvironment.getApplication(), s).card));
        pr.edit().putInt("panelAlpha", 40).commit();
        assertEquals(102, Color.alpha(new Ui(RuntimeEnvironment.getApplication(), s).card));
    }

    // ------------------------------------------------ glyphs fill their chip
    @Test public void glyphScalesToChip() {
        float k = PtMarker.Glyph.glyphScale(120);   // a 40dp chip on xxhdpi
        assertTrue("glyph fills the chip, was raw px: " + k, k > 2.0f);
        assertEquals(120 * 0.31f / PtMarker.radius(1), k, 0.001f);
        assertEquals(1f, PtMarker.Glyph.glyphScale(0), 0.0001f);   // before layout: no crash, no scale
    }
}
