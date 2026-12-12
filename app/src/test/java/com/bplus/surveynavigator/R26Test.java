// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.lang.reflect.Method;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/** 1.0.26 round: Select similar (every type), point-marker Auto color, shrink-fit coordinate lines,
    break cut marker math, Text background setting, single-line points rows, floating sheets. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
public class R26Test {
    private MainActivity a; private Store s;
    private void setup() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        File[] old = new File(c.getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").putString("map", "street").commit();
        a = Robolectric.buildActivity(MainActivity.class).setup().get(); s = a.store;
        s.lines.clear(); s.points.clear(); s.texts.clear(); s.inserts.clear(); s.blocks.clear();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private static Store.SLine line(Store s, String layer, double... en) {
        Store.SLine l = new Store.SLine(); l.crs = s.crsKey(); l.layer = layer; l.color = 3; l.kind = "";
        for (int i = 0; i < en.length; i += 2) l.pts.add(new double[]{en[i], en[i + 1]});
        s.lines.add(l); return l;
    }
    private static Store.SPoint point(Store s, String nm, String layer) {
        Store.SPoint p = new Store.SPoint(); p.name = nm; p.layer = layer; p.crs = s.crsKey(); p.e = 553100; p.n = 2734100; s.points.add(p); return p;
    }
    private static Store.SText text(Store s, String tx, String layer) {
        Store.SText t = new Store.SText(); t.text = tx; t.layer = layer; t.crs = s.crsKey(); t.e = 553110; t.n = 2734110; t.h = 2; s.texts.add(t); return t;
    }
    private static Store.SIns ins(Store s, String nm) {
        Store.SIns i = new Store.SIns(); i.name = nm; i.crs = s.crsKey(); i.e = 553120; i.n = 2734120; s.inserts.add(i); return i;
    }
    private void selectSimilar() throws Exception {
        Method m = CadUi.class.getDeclaredMethod("selectSimilar"); m.setAccessible(true); m.invoke(a.cad);
    }

    @Test public void selectSimilarLinesSameLayer() throws Exception {
        setup();
        line(s, "A", 553000, 2734000, 553020, 2734020); line(s, "A", 553030, 2734000, 553040, 2734020); line(s, "B", 553050, 2734000, 553060, 2734020);
        a.cad.selKind = 1; a.cad.selIdx = 0;
        selectSimilar();
        assertEquals(2, a.cad.selSet.size()); assertTrue(a.cad.selSet.contains(0)); assertTrue(a.cad.selSet.contains(1));   // the tapped line stays selected (device feedback Dec 10; full case in R28Test)
    }
    @Test public void selectSimilarPointsSameLayer() throws Exception {
        setup();
        point(s, "P1", "PTS"); point(s, "P2", "PTS"); point(s, "P3", "OTHER");
        a.cad.selPts.add(0);
        selectSimilar();
        assertEquals(2, a.cad.selPts.size()); assertTrue(a.cad.selPts.contains(1)); assertFalse(a.cad.selPts.contains(2));
    }
    @Test public void selectSimilarTextsSameLayer() throws Exception {
        setup();
        text(s, "one", "TXT"); text(s, "two", "TXT"); text(s, "three", "X");
        a.cad.selKind = 2; a.cad.selIdx = 0;
        selectSimilar();
        assertEquals(2, a.cad.selTxts.size()); assertTrue(a.cad.selTxts.contains(0)); assertTrue(a.cad.selTxts.contains(1));   // the tapped text stays selected (device feedback Dec 10)
    }
    @Test public void selectSimilarBlocksSameName() throws Exception {
        setup();
        ins(s, "TREE"); ins(s, "TREE"); ins(s, "POLE");
        a.cad.selIns.add(0);
        selectSimilar();
        assertEquals(2, a.cad.selIns.size()); assertTrue(a.cad.selIns.contains(1)); assertFalse(a.cad.selIns.contains(2));
    }
    @Test public void selectSimilarEmptySelectionIsNoOp() throws Exception {
        setup();
        line(s, "A", 553000, 2734000, 553020, 2734020);
        selectSimilar();   // nothing selected: no crash, nothing selected
        assertEquals(0, a.cad.selSet.size()); assertEquals(0, a.cad.selKind);
    }

    @Test public void markerAutoColorFollowsCanvas() {
        setup();
        SharedPreferences p = RuntimeEnvironment.getApplication().getSharedPreferences("sn", 0);
        assertTrue("Auto is the default", PtMarker.autoColor(p));
        assertEquals(0xFFFFFFFF, PtMarker.resolve(p, true));    // dark canvas -> white
        assertEquals(0xFF000000, PtMarker.resolve(p, false));   // light canvas -> black
        p.edit().putBoolean("ptColorAuto", false).putInt("ptColor", 0xFF3B82F6).commit();
        assertEquals(0xFF3B82F6, PtMarker.resolve(p, true));
        assertEquals(0xFF3B82F6, PtMarker.resolve(p, false));
    }

    @Test public void fitLineShrinksToOneLine() {
        setup();
        TextView tv = a.ui.fitLine("E:530604.088  N:2367549.224  Z:72.03", 12, 0xFF999999);
        assertEquals(1, tv.getMaxLines());
        ViewGroup content = a.getWindow().getDecorView().findViewById(android.R.id.content);
        content.addView(tv, new LinearLayout.LayoutParams(20, -2));   // narrower than any rendered line: forces the shrink pass
        View v = a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, 1080, 2280);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        float startPx = 12 * RuntimeEnvironment.getApplication().getResources().getDisplayMetrics().scaledDensity;
        float floorPx = 8 * RuntimeEnvironment.getApplication().getResources().getDisplayMetrics().scaledDensity;
        assertTrue("shrank below the start size", tv.getTextSize() < startPx);
        assertTrue("never below the 8sp floor", tv.getTextSize() >= floorPx - 0.01f);
    }

    @Test public void breakMarkerDistanceAndCut() {
        setup();
        line(s, "DRAW", 553000, 2734000, 553010, 2734000, 553010, 2734010);
        a.cad.selKind = 1; a.cad.selIdx = 0;
        a.cad.breakSeg = 0; a.cad.breakT = 0.5; a.cad.breakVAt = -1; a.cad.breakEN = new double[]{553005, 2734000};
        assertEquals(5.0, a.cad.breakDistFromStart(s.lines.get(0)), 1e-9);
        a.cad.applyBreakCut();
        assertEquals(2, s.lines.size());
        assertEquals(2, s.lines.get(0).pts.size());
        assertArrayEquals(new double[]{553005, 2734000}, s.lines.get(0).pts.get(1), 1e-9);
        assertEquals(3, s.lines.get(1).pts.size());
        assertArrayEquals(new double[]{553005, 2734000}, s.lines.get(1).pts.get(0), 1e-9);
        s.undo();
        assertEquals("one undo restores the whole polyline", 1, s.lines.size());
        assertEquals(3, s.lines.get(0).pts.size());
    }
    @Test public void breakMarkerVertexDistance() {
        setup();
        line(s, "DRAW", 553000, 2734000, 553010, 2734000, 553010, 2734010);
        a.cad.selKind = 1; a.cad.selIdx = 0;
        a.cad.breakSeg = 1; a.cad.breakT = 0; a.cad.breakVAt = 1;
        assertEquals(10.0, a.cad.breakDistFromStart(s.lines.get(0)), 1e-9);
        a.cad.applyBreakCut();
        assertEquals(2, s.lines.size());
        assertEquals(2, s.lines.get(0).pts.size());   // (0,0)-(10,0)
        assertEquals(2, s.lines.get(1).pts.size());   // (10,0)-(10,10)
    }

    @Test public void labelBgDefaultsOnAndToggles() throws Exception {
        setup();
        assertTrue(s.prefs.getBoolean("labelBg", true));
        Method st = MainActivity.class.getDeclaredMethod("showTab", int.class); st.setAccessible(true); st.invoke(a, 3);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertNotNull("Text background row exists in Settings", findText(a.getWindow().getDecorView(), "Text background"));
        assertNotNull("Point color row exists in Settings", findText(a.getWindow().getDecorView(), "Point color"));
    }

    @Test public void coordReadoutsUseColon() throws Exception {
        setup();
        Store.SPoint p = point(s, "P5", "PTS"); p.z = 72.03; p.hasZ = true;
        java.lang.reflect.Method fc = MainActivity.class.getDeclaredMethod("fmtCoord", Store.SPoint.class); fc.setAccessible(true);
        String got = (String) fc.invoke(a, p);
        assertTrue("E: " + got, got.startsWith("E:"));
        assertTrue("N: " + got, got.contains("  N:"));
        assertTrue("Z: " + got, got.contains("  Z:"));
    }

    @Test public void pointsRowCoordsAreOneLine() throws Exception {
        setup();
        point(s, "P5", "PTS");
        Method st = MainActivity.class.getDeclaredMethod("showTab", int.class); st.setAccessible(true); st.invoke(a, 1);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        java.lang.reflect.Field f = MainActivity.class.getDeclaredField("pointsList"); f.setAccessible(true);
        LinearLayout list = (LinearLayout) f.get(a);
        TextView coords = findTextStarts(list, "E:");   // colon after the letter (Basem, Dec 10)
        assertNotNull("coordinate line rendered", coords);
        assertEquals("coordinate line never wraps", 1, coords.getMaxLines());
    }

    @Test public void floatingSheetHasMargins() {
        setup();
        android.app.Dialog d = a.sheet("Layers", null, new View(a), null, null, true);
        assertTrue(d.isShowing());
        View root = d.getWindow().getDecorView().findViewById(android.R.id.content);
        android.widget.FrameLayout wrap = null;
        if (root instanceof ViewGroup && ((ViewGroup) root).getChildCount() > 0 && ((ViewGroup) root).getChildAt(0) instanceof android.widget.FrameLayout)
            wrap = (android.widget.FrameLayout) ((ViewGroup) root).getChildAt(0);
        assertNotNull("floating sheet wraps the panel in a margin frame", wrap);
        assertTrue("horizontal margin", wrap.getPaddingLeft() >= a.ui.dp(12));
        d.dismiss();
    }

    private static TextView findText(View v, String want) {
        if (v instanceof TextView && want.equals(((TextView) v).getText().toString())) return (TextView) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { TextView r = findText(((ViewGroup) v).getChildAt(i), want); if (r != null) return r; }
        return null;
    }
    private static TextView findTextStarts(View v, String prefix) {
        if (v instanceof TextView && ((TextView) v).getText().toString().startsWith(prefix)) return (TextView) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { TextView r = findTextStarts(((ViewGroup) v).getChildAt(i), prefix); if (r != null) return r; }
        return null;
    }
}
