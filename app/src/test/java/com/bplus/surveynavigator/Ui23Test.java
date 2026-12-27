// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.Point;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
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
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

/** 1.0.23 (approved mockups Dec 9): 5-cell bar with Point inside Draw, one (i) in the map-options bar,
    selection panels as function-icon rows with INLINE pickers (no dialog over a card), compact multi-select bar,
    and the layer sheet with function icons + inline dropdowns. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
public class Ui23Test {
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
    private Store.SLine line(double e, double n, String layer) {
        Store.SLine l = new Store.SLine(); l.crs = s.crsKey(); l.layer = layer; l.color = 3; l.kind = "";
        l.pts.add(new double[]{e, n}); l.pts.add(new double[]{e + 20, n + 20});
        return l;
    }
    private Point px(double e, double n) { double[] ll = Crs.fromKey(s.crsKey()).toLatLon(e, n); Point p = new Point(); a.map.getProjection().toPixels(new GeoPoint(ll[0], ll[1]), p); return p; }
    private void tap(float x, float y) { long t = SystemClock.uptimeMillis(); a.cad.pick(MotionEvent.obtain(t, t, MotionEvent.ACTION_UP, x, y, 0)); ShadowLooper.runUiThreadTasksIncludingDelayedTasks(); }
    private View findByCd(View root, String cd) {
        if (cd.equals(root.getContentDescription() == null ? "" : root.getContentDescription().toString())) return root;
        if (root instanceof ViewGroup) { ViewGroup g = (ViewGroup) root; for (int i = 0; i < g.getChildCount(); i++) { View f = findByCd(g.getChildAt(i), cd); if (f != null) return f; } }
        return null;
    }
    private TextView findText(View root, String txt) {
        if (root instanceof TextView && txt.equals(((TextView) root).getText().toString())) return (TextView) root;
        if (root instanceof ViewGroup) { ViewGroup g = (ViewGroup) root; for (int i = 0; i < g.getChildCount(); i++) { TextView f = findText(g.getChildAt(i), txt); if (f != null) return f; } }
        return null;
    }

    @Test public void barHasFiveCellsNoBox() {
        setup();
        assertEquals("Box merged into Select (approved Dec 10)", 5, a.cad.bar.getChildCount());
        List<String> labels = new ArrayList<>();
        collect(a.cad.bar, labels);
        assertEquals("[Select, Draw, Edit, Measure, Layers]", labels.toString());
    }
    private void collect(View v, List<String> out) {
        if (v instanceof TextView) out.add(((TextView) v).getText().toString());
        if (v instanceof ViewGroup) { ViewGroup g = (ViewGroup) v; for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), out); }
    }

    @Test public void pointChipLivesInDrawGrid() {
        setup();
        a.cad.bar.getChildAt(1).performClick();   // Draw (after Select; Box merged into Select, approved Dec 10)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertNotNull(a.cad.drawRow);
        ViewGroup grid = (ViewGroup) a.cad.drawRow; ViewGroup row0 = (ViewGroup) grid.getChildAt(0);
        View first = row0.getChildAt(0);
        assertEquals("Point", first.getContentDescription().toString());
        first.performClick();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(CadUi.POINT, a.cad.mode);
        assertNull(a.cad.drawRow);
    }

    @Test public void singleInfoButtonStaysVisibleOnNoMap() {
        setup();
        a.store.prefs.edit().putString("map", "nomap").apply(); a.applyStyle();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(View.VISIBLE, a.attrSegBtn.getVisibility());   // one (i), always visible (approved Dec 9)
        a.attrCard();   // opens anchored to the style-bar button, no floating FAB left
        assertNotNull(a.attrPopup); assertTrue(a.attrPopup.isShowing());
    }

    @Test public void shapeCardColorExpandsInline() {
        setup();
        s.lines.add(line(553000, 2734000, "DRAW"));
        Point m = px(553010, 2734010); tap(m.x, m.y);
        assertEquals(1, a.cad.selKind);
        View color = findByCd(a.cad.card, "Color"); assertNotNull(color);
        color.performClick(); ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        View inline = findByCd(a.cad.card, "inlineColor"); assertNotNull(inline);   // expands INSIDE the card, no dialog
        ViewGroup row = (ViewGroup) ((ViewGroup) inline).getChildAt(0);
        row.getChildAt(2).performClick();   // Auto + first swatch = ACI 1 -> child 2 is ACI 2? children: auto, sw1.. ; pick ACI 2 (index 2)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(2, s.lines.get(0).color);
        assertNull(findByCd(a.cad.card, "inlineColor"));   // collapses after the pick
    }

    @Test public void shapeCardLinetypeExpandsInline() {
        setup();
        s.lines.add(line(553000, 2734000, "DRAW"));
        Point m = px(553010, 2734010); tap(m.x, m.y);
        View lt = findByCd(a.cad.card, "Linetype"); assertNotNull(lt);
        lt.performClick(); ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        View inline = findByCd(a.cad.card, "inlineLtype"); assertNotNull(inline);
        TextView dashed = findText(inline, "Dashed"); assertNotNull(dashed);
        dashed.performClick(); ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals("DASHED", s.lines.get(0).ltype);
    }

    @Test public void multiCardIsACompactIconBar() {
        setup();
        s.lines.add(line(553000, 2734000, "DRAW"));
        s.lines.add(line(553040, 2734040, "DRAW"));
        Point p0 = px(552995, 2734075), p1 = px(553075, 2733995);
        a.cad.applyBoxSelect(Math.min(p0.x, p1.x), Math.min(p0.y, p1.y), Math.max(p0.x, p1.x), Math.max(p0.y, p1.y), true, a.map);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(2, a.cad.selTotal());
        for (String cd : new String[]{"Measure", "Copy", "Move", "Layer", "Delete", "Clear"})
            assertNotNull(cd, findByCd(a.cad.card, cd));
    }

    @Test public void singleShapeActionRowHasNoDuplicateLayerOrDelete() {
        setup();
        s.lines.add(line(553000, 2734000, "DRAW"));
        Point m = px(553010, 2734010); tap(m.x, m.y);
        assertEquals(1, a.cad.selKind); assertEquals(0, a.cad.selTotal());
        // the Layer button is back beside Zoom and Delete (Basem, Dec 28), so the card carries one Layer cell
        assertEquals(1, countCd(a.cad.card, "Layer"));
        assertEquals(1, countCd(a.cad.card, "Delete"));
        assertNull("Measure dropped from the single-shape card (approved Dec 10)", findByCd(a.cad.card, "Measure"));
        assertNotNull("Offset added to the single-shape card (approved Dec 10)", findByCd(a.cad.card, "Offset"));
        assertNotNull(findByCd(a.cad.card, "Zoom"));
    }
    private int countCd(View v, String cd) {
        int n = cd.equals(v.getContentDescription() == null ? "" : v.getContentDescription().toString()) ? 1 : 0;
        if (v instanceof ViewGroup) { ViewGroup g = (ViewGroup) v; for (int i = 0; i < g.getChildCount(); i++) n += countCd(g.getChildAt(i), cd); }
        return n;
    }

    @Test public void layerSheetColorExpandsInline() {
        setup();
        s.lines.add(line(553000, 2734000, "WALL"));
        a.cad.layersSheet(); ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        Dialog sheet = ShadowDialog.getLatestDialog(); assertNotNull(sheet);
        TextView wall = findText(sheet.getWindow().getDecorView(), "WALL"); assertNotNull(wall);
        // tap the layer row (the text's clickable ancestor)
        View row = wall; while (row.getParent() instanceof View && !((View) row.getParent()).hasOnClickListeners()) row = (View) row.getParent();
        ((View) row.getParent()).performClick(); ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        Dialog detail = ShadowDialog.getLatestDialog(); assertNotNull(detail);
        View color = findByCd(detail.getWindow().getDecorView(), "Color"); assertNotNull(color);
        color.performClick(); ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        Dialog expanded = ShadowDialog.getLatestDialog();
        View inline = findByCd(expanded.getWindow().getDecorView(), "inlineColor"); assertNotNull(inline);   // same sheet, expanded in place
        View aci3 = findByCd(inline, "ACI 3"); assertNotNull("a swatch tile, not a text chip (device feedback Dec 9)", aci3);
        assertNull("no ACI text chips in the color row", findText(inline, "ACI 3"));
        aci3.performClick(); ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(3, s.layerDef("WALL").color);
    }
}
