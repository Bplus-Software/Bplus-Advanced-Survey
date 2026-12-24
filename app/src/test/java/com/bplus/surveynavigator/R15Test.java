// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** 1.0.15: cloud drawn by points, typed circle radius/diameter, typed rectangle width/length, edit rectangle dimensions. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class R15Test {
    private MainActivity app(String lang) {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", lang).putString("theme", "light").putString("map", "street").commit();
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }
    private static double[] ll(double e, double n) { return Crs.fromKey("UTM:38").toLatLon(e, n); }
    private static void layout(MainActivity a) { View v = a.getWindow().getDecorView(); v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1080, 2280); }
    private static TextView find(View v, String text) {
        if (v instanceof TextView && ((TextView) v).getText().toString().equals(text)) return (TextView) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { TextView t = find(((ViewGroup) v).getChildAt(i), text); if (t != null) return t; }
        return null;
    }
    private static int edits(View v) { int n = v instanceof EditText ? 1 : 0; if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) n += edits(((ViewGroup) v).getChildAt(i)); return n; }
    private void tap(MainActivity a, double e, double n) { double[] p = ll(e, n); a.cad.tapFree(p[0], p[1]); }

    @Test public void cloudByPointsSavesOnlyTheCloud() {
        MainActivity a = app("en"); Store s = a.store;
        a.cad.setMode(CadUi.CLOUD); a.cad.startCloudDraw(); assertEquals(CadUi.AREA, a.cad.mode); assertTrue(a.cad.cloudDraw);
        tap(a, 553000, 2734000); tap(a, 553030, 2734000);
        a.cad.done(); assertEquals(0, s.lines.size()); assertTrue(a.cad.cloudDraw);   // two points: still drawing, nothing saved
        tap(a, 553030, 2734020); tap(a, 553000, 2734020);
        a.cad.done(); assertEquals(0, s.lines.size());   // options sheet is open; nothing saved until Create cloud
        Store.SLine tmp = new Store.SLine(); tmp.crs = "UTM:38"; tmp.closed = true;
        for (double[] p : a.cad.draft) { double[] en = Crs.fromKey("UTM:38").fromLatLon(p[0], p[1]); tmp.pts.add(new double[]{en[0], en[1]}); }
        a.cad.cloudFrom(tmp, 1, true, 0, null, true);
        assertEquals(1, s.lines.size()); Store.SLine c = s.lines.get(0); assertTrue(c.isCloud()); assertTrue(c.closed); assertTrue(c.pts.size() > 8);
        assertEquals(CadUi.SELECT, a.cad.mode); assertFalse(a.cad.cloudDraw); assertTrue(a.cad.draft.isEmpty());
        assertTrue(s.undo()); assertEquals(0, s.lines.size());
    }
    @Test public void cloudModeStillTakesASavedShape() {
        MainActivity a = app("ar"); Store s = a.store;
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.closed = true; l.layer = "DRAW";
        l.pts.add(new double[]{553000, 2734000}); l.pts.add(new double[]{553030, 2734000}); l.pts.add(new double[]{553030, 2734020}); s.lines.add(l);
        a.cad.cloudFrom(l, 1, true, 0, null, false);
        assertEquals(1, s.lines.size()); assertTrue(s.lines.get(0).isCloud());
    }
    @Test public void typedCircleRadiusAndDiameter() {
        MainActivity a = app("en"); Store s = a.store;
        a.cad.setMode(CadUi.CIRCLE); tap(a, 553000, 2734000);
        a.cad.dimA = "abc"; a.cad.createCircleTyped(); assertEquals(0, s.lines.size()); assertEquals(CadUi.CIRCLE, a.cad.mode);
        a.cad.dimA = "0"; a.cad.createCircleTyped(); assertEquals(0, s.lines.size());
        a.cad.dimDiam = false; a.cad.dimA = "5.1"; a.cad.createCircleTyped();
        assertEquals(1, s.lines.size()); Store.SLine c = s.lines.get(0); assertTrue(c.isCircle()); assertEquals(5.1, c.param, 1e-6); assertEquals(553000, c.pts.get(0)[0], 1e-3);
        a.cad.setMode(CadUi.CIRCLE); tap(a, 553100, 2734100); a.cad.dimDiam = true; a.cad.dimA = "10,5"; a.cad.createCircleTyped();
        assertEquals(2, s.lines.size()); assertEquals(5.25, s.lines.get(1).param, 1e-6);
        assertTrue(s.undo()); assertEquals(1, s.lines.size());
    }
    @Test public void typedRectangleWidthLengthDirection() {
        MainActivity a = app("ar"); Store s = a.store;
        a.cad.setMode(CadUi.RECT); tap(a, 553000, 2734000);
        a.cad.dimA = "12"; a.cad.dimB = ""; a.cad.createRectTyped(); assertEquals(0, s.lines.size());
        a.cad.dimA = "12"; a.cad.dimB = "8"; a.cad.dimDir = 3; a.cad.createRectTyped();   // south-west
        assertEquals(1, s.lines.size()); Store.SLine r = s.lines.get(0); assertTrue(r.closed); assertTrue(r.isPlain()); assertEquals(4, r.pts.size());
        double minE = 1e18, maxE = -1e18, minN = 1e18, maxN = -1e18; for (double[] p : r.pts) { minE = Math.min(minE, p[0]); maxE = Math.max(maxE, p[0]); minN = Math.min(minN, p[1]); maxN = Math.max(maxN, p[1]); }
        assertEquals(12, maxE - minE, 1e-3); assertEquals(8, maxN - minN, 1e-3); assertEquals(553000, maxE, 1e-3); assertEquals(2734000, maxN, 1e-3);
        assertTrue(CadUi.isRectShape(r));
        a.cad.setMode(CadUi.RECT); tap(a, 553000, 2734000); a.cad.dimA = "3"; a.cad.dimB = "4"; a.cad.dimDir = 0; a.cad.createRectTyped();   // north-east
        r = s.lines.get(1); assertEquals(553003, Math.max(Math.max(r.pts.get(0)[0], r.pts.get(1)[0]), r.pts.get(2)[0]), 1e-3); assertEquals(2734004, Math.max(Math.max(r.pts.get(0)[1], r.pts.get(1)[1]), r.pts.get(2)[1]), 1e-3);
    }
    @Test public void editRectangleDimensionsKeepsFirstCornerAndDirections() {
        MainActivity a = app("en"); Store s = a.store;
        Store.SLine r = new Store.SLine(); r.crs = "UTM:38"; r.closed = true; r.layer = "DRAW";
        double[][] c = {{100, 200}, {112, 200}, {112, 208}, {100, 208}}; for (double[] p : c) r.pts.add(p); s.lines.add(r);
        assertTrue(CadUi.isRectShape(r)); CadUi.resizeRect(r, 20, 5);
        assertArrayEquals(new double[]{100, 200}, r.pts.get(0), 1e-9); assertArrayEquals(new double[]{120, 200}, r.pts.get(1), 1e-9); assertArrayEquals(new double[]{120, 205}, r.pts.get(2), 1e-9); assertArrayEquals(new double[]{100, 205}, r.pts.get(3), 1e-9);
        // a rotated rectangle keeps its angle
        Store.SLine q = new Store.SLine(); q.crs = "UTM:38"; q.closed = true; q.pts.add(new double[]{0, 0}); q.pts.add(new double[]{3, 4}); q.pts.add(new double[]{-1, 7}); q.pts.add(new double[]{-4, 3});
        assertTrue(CadUi.isRectShape(q)); CadUi.resizeRect(q, 10, 2); assertEquals(10, Math.hypot(q.pts.get(1)[0], q.pts.get(1)[1]), 1e-9); assertEquals(2, Math.hypot(q.pts.get(3)[0], q.pts.get(3)[1]), 1e-9); assertTrue(CadUi.isRectShape(q));
        // not rectangles
        Store.SLine t = new Store.SLine(); t.crs = "UTM:38"; t.closed = true; t.pts.add(new double[]{0, 0}); t.pts.add(new double[]{4, 0}); t.pts.add(new double[]{4, 3}); t.pts.add(new double[]{0, 4}); assertFalse(CadUi.isRectShape(t));
        t.pts.remove(3); assertFalse(CadUi.isRectShape(t));
        a.cad.selKind = 1; a.cad.selIdx = 0; a.cad.editAction("dims", r);   // dialog opens
    }
    @Test public void typedRowsAppearInTheCardAndKeepTouchPlacement() throws Exception {
        File dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        for (String lang : new String[]{"ar", "en"}) {
            MainActivity a = app(lang); layout(a); boolean ar = lang.equals("ar");
            a.cad.setMode(CadUi.CIRCLE); assertEquals(0, edits(a.cad.card)); tap(a, 553000, 2734000);
            assertEquals("typing is optional until the user picks it",0,edits(a.cad.card));
            assertNotNull(find(a.cad.card, ar ? "استخدم نصف القطر من الخريطة" : "Use map radius"));
            View type=find(a.cad.card,ar ? "اكتب المقاس" : "Type a size");assertNotNull(type);assertTrue(type.performClick());
            assertEquals(1, edits(a.cad.card));
            assertNotNull(find(a.cad.card, ar ? "إنشاء" : "Create")); assertNotNull(find(a.cad.card, ar ? "القطر" : "Diameter"));
            layout(a); shot(a, dir, "r15-circle-" + lang);
            a.cad.setMode(CadUi.SELECT); a.cad.setMode(CadUi.RECT); assertEquals(0, edits(a.cad.card)); tap(a, 553000, 2734000); assertEquals(2, edits(a.cad.card));
            assertNotNull(find(a.cad.card, ar ? "إنشاء المستطيل" : "Create rectangle")); assertNotNull(find(a.cad.card, ar ? "الركن المقابل" : "Opposite corner"));
            layout(a); shot(a, dir, "r15-rect-" + lang);
            a.cad.setMode(CadUi.SELECT); a.cad.setMode(CadUi.CLOUD); layout(a); assertNotNull(find(a.cad.card, ar ? "ارسم سحابة" : "Draw cloud")); shot(a, dir, "r15-cloud-" + lang);
            a.cad.startCloudDraw(); tap(a, 553000, 2734000); tap(a, 553030, 2734000); layout(a); assertNotNull(find(a.cad.card, ar ? "مخطط السحابة" : "Cloud outline")); shot(a, dir, "r15-clouddraw-" + lang);
        }
    }
    @Test public void staleMultiSelectBarClearsWhenPointsChange() {
        MainActivity a = app("en"); Store s = a.store;
        for (int i = 0; i < 5; i++) { Store.SPoint p = new Store.SPoint(); p.crs = "UTM:38"; p.name = "P" + (i + 1); p.e = 553000 + i; p.n = 2734000; p.layer = ""; s.points.add(p); }
        a.afterEdit();
        a.enterMultiSelect(2); assertTrue(a.multiSelectActive());
        a.afterEdit(); assertTrue(a.multiSelectActive());   // nothing changed: stays
        s.pushUndo(); s.points.clear(); a.afterEdit(); assertFalse(a.multiSelectActive());   // deleted by any other route
        assertTrue(s.undo()); a.afterEdit(); assertFalse(a.multiSelectActive()); assertEquals(5, s.points.size());
        a.enterMultiSelect(1); assertTrue(a.multiSelectActive());
        assertTrue(s.redo()); a.afterEdit(); assertFalse(a.multiSelectActive());   // undo/redo replaces the points: selection by position would be wrong
        assertTrue(s.undo()); a.enterMultiSelect(0);
        Store.SPoint extra = new Store.SPoint(); extra.crs = "UTM:38"; extra.name = "X"; extra.layer = ""; s.points.add(extra); a.afterEdit(); assertFalse(a.multiSelectActive());   // list changed (import, add)
    }
    private void shot(MainActivity a, File dir, String name) throws Exception {
        View root = a.getWindow().getDecorView(); Bitmap b = Bitmap.createBitmap(1080, 2280, Bitmap.Config.ARGB_8888); root.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File(dir, name + ".png"))) { Bitmap.createBitmap(b, 0, 900, 1080, 1380).compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}
