// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** 1.0.13: Copy (drag the copy) and Offset (typed distance) split, icons row under Draw, offset geometry. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class R13Test {
    private static List<double[]> sq() { return new ArrayList<>(Arrays.asList(new double[]{0, 0}, new double[]{10, 0}, new double[]{10, 10}, new double[]{0, 10})); }

    @Test public void polygonOffsetOutwardAndInward() {
        List<double[]> p = sq();   // counter-clockwise
        List<double[]> out = OffsetGeo.offsetClosed(p, 1, true), in = OffsetGeo.offsetClosed(p, 1, false);
        assertEquals(144, OffsetGeo.signedArea(out), 1e-9); assertEquals(64, OffsetGeo.signedArea(in), 1e-9);
        Collections_reverse(p);   // clockwise gives the same outward/inward meaning
        assertEquals(144, Math.abs(OffsetGeo.signedArea(OffsetGeo.offsetClosed(p, 1, true))), 1e-9);
        assertEquals(64, Math.abs(OffsetGeo.signedArea(OffsetGeo.offsetClosed(p, 1, false))), 1e-9);
    }
    private static void Collections_reverse(List<double[]> p) { java.util.Collections.reverse(p); }

    @Test public void inwardTooLargeIsRefused() { assertNull(OffsetGeo.offsetClosed(sq(), 6, false)); assertNotNull(OffsetGeo.offsetClosed(sq(), 4.9, false)); }

    @Test public void openLineLeftRight() {
        List<double[]> l = new ArrayList<>(Arrays.asList(new double[]{0, 0}, new double[]{10, 0}, new double[]{10, 10}));   // east, then north
        List<double[]> left = OffsetGeo.offsetPoly(l, 2, false), right = OffsetGeo.offsetPoly(l, -2, false);
        assertEquals(2, left.get(0)[1], 1e-9); assertEquals(0, left.get(0)[0], 1e-9);     // left of east = north
        assertEquals(8, left.get(1)[0], 1e-9); assertEquals(2, left.get(1)[1], 1e-9);     // mitered corner, inside the turn
        assertEquals(8, left.get(2)[0], 1e-9); assertEquals(10, left.get(2)[1], 1e-9);
        assertEquals(-2, right.get(0)[1], 1e-9); assertEquals(12, right.get(1)[0], 1e-9); assertEquals(-2, right.get(1)[1], 1e-9);
        assertNull(OffsetGeo.offsetPoly(new ArrayList<>(Arrays.asList(new double[]{1, 1}, new double[]{1, 1})), 1, false));
    }

    @Test public void sharpCornerIsCapped() {
        List<double[]> l = new ArrayList<>(Arrays.asList(new double[]{0, 0}, new double[]{10, 0}, new double[]{0, 0.5}));
        double[] c = OffsetGeo.offsetPoly(l, 1, false).get(1); assertTrue(Math.hypot(c[0] - 10, c[1]) <= 4 + 1e-9);
    }

    @Test public void arcAndCircleOffset() {
        double[] a = {10, 0}, m = {10 * Math.cos(Math.PI / 4), 10 * Math.sin(Math.PI / 4)}, b = {0, 10};   // CCW quarter arc
        List<double[]> left = OffsetGeo.offsetArc(a, m, b, 2, true), right = OffsetGeo.offsetArc(a, m, b, 2, false);
        assertEquals(8, Math.hypot(left.get(0)[0], left.get(0)[1]), 1e-9);    // left of CCW travel is toward the centre
        assertEquals(12, Math.hypot(right.get(1)[0], right.get(1)[1]), 1e-9);
        assertNull(OffsetGeo.offsetArc(a, m, b, 10, true));
        List<double[]> cw = OffsetGeo.offsetArc(b, m, a, 2, true); assertEquals(12, Math.hypot(cw.get(0)[0], cw.get(0)[1]), 1e-9);   // CW: left is away from the centre
        assertEquals(15, OffsetGeo.offsetRadius(10, 5, true), 0); assertEquals(5, OffsetGeo.offsetRadius(10, 5, false), 0); assertEquals(-1, OffsetGeo.offsetRadius(10, 10, false), 0);
    }

    private MainActivity app(String lang) {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", lang).putString("theme", "light").putString("map", "street").commit();
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }
    private static Store.SLine line(Store s, boolean closed, String kind, double[]... pts) {
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.layer = "BOUNDARY"; l.closed = closed; l.kind = kind; l.color = 3; for (double[] p : pts) l.pts.add(p); s.lines.add(l); return l;
    }

    @Test public void copyIsIndependentAndCancelUndoes() {
        MainActivity a = app("ar"); Store s = a.store;
        Store.SLine l = line(s, true, "", new double[]{553000, 2734000}, new double[]{553010, 2734000}, new double[]{553010, 2734010});
        a.cad.selKind = 1; a.cad.selIdx = 0; a.cad.startCopy(l);
        assertEquals(2, s.lines.size()); assertTrue(a.cad.copyActive());
        Store.SLine c = s.lines.get(1); assertEquals("BOUNDARY", c.layer); assertEquals(3, c.color); assertNotSame(l.pts.get(0), c.pts.get(0));
        c.pts.get(0)[0] += 5; assertEquals(553000, l.pts.get(0)[0], 0);   // dragging the copy never moves the original
        a.cad.confirmCopy();
        assertTrue(s.undo()); assertEquals(1, s.lines.size()); assertEquals(553000, s.lines.get(0).pts.get(0)[0], 0);
    }

    @Test public void offsetKeepAndReplace() {
        MainActivity a = app("ar"); Store s = a.store;
        Store.SLine sqr = line(s, true, "", new double[]{553000, 2734000}, new double[]{553010, 2734000}, new double[]{553010, 2734010}, new double[]{553000, 2734010});
        assertNull(a.cad.doOffset(sqr, 1, true, true));
        assertEquals(2, s.lines.size()); Store.SLine o = s.lines.get(1); assertEquals("BOUNDARY", o.layer);
        double[] p0 = o.pts.get(0); assertEquals(552999, p0[0], 0.05); assertEquals(2733999, p0[1], 0.05);   // outward corner
        assertEquals(553000, sqr.pts.get(0)[0], 0);   // original untouched
        assertNull(a.cad.doOffset(sqr, 1, false, false));   // inward, replace the original
        assertEquals(2, s.lines.size()); assertEquals(553001, sqr.pts.get(0)[0], 0.05);
        assertNotNull(a.cad.doOffset(sqr, 50, false, true));   // too large
        assertNotNull(a.cad.doOffset(sqr, 0, true, true)); assertNotNull(a.cad.doOffset(sqr, Double.NaN, true, true));
        assertTrue(s.undo());
    }

    @Test public void offsetCircleArcOpenLineAndCloud() {
        MainActivity a = app("en"); Store s = a.store;
        Store.SLine ci = line(s, true, "C", new double[]{553000, 2734000}); ci.param = 10;
        assertNull(a.cad.doOffset(ci, 3, true, true)); assertEquals(13, s.lines.get(1).param, 1e-9); assertEquals(10, ci.param, 0);
        assertNull(a.cad.doOffset(ci, 3, false, true)); assertEquals(7, s.lines.get(2).param, 1e-9);
        assertNotNull(a.cad.doOffset(ci, 10, false, true));
        Store.SLine ar = line(s, false, "A", new double[]{553010, 2734000}, new double[]{553000 + 10 * Math.cos(Math.PI / 4), 2734000 + 10 * Math.sin(Math.PI / 4)}, new double[]{553000, 2734010});
        assertNull(a.cad.doOffset(ar, 2, true, true)); double[] q = s.lines.get(s.lines.size() - 1).pts.get(0); assertEquals(8, Math.hypot(q[0] - 553000, q[1] - 2734000), 0.05);
        Store.SLine ol = line(s, false, "", new double[]{553000, 2734000, 7}, new double[]{553010, 2734000, 8});
        assertNull(a.cad.doOffset(ol, 2, true, true)); Store.SLine r = s.lines.get(s.lines.size() - 1);
        assertEquals(2734002, r.pts.get(0)[1], 0.05); assertEquals(7, r.pts.get(0)[2], 0); assertEquals(8, r.pts.get(1)[2], 0);   // left of east = north, Z kept
        Store.SLine cl = line(s, true, "R", new double[]{553000, 2734000}, new double[]{553010, 2734000}, new double[]{553010, 2734010}); cl.param = 0.52;
        assertNotNull(a.cad.doOffset(cl, 1, true, true));
    }

    private TextView find(View v, String text) {
        if (v instanceof TextView && ((TextView) v).getText().toString().equals(text)) return (TextView) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { TextView t = find(((ViewGroup) v).getChildAt(i), text); if (t != null) return t; }
        return null;
    }
    private void layout(MainActivity a) { View v = a.getWindow().getDecorView(); v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1080, 2280); }

    @Test public void drawRowShowsFourNamedIconsAndToggles() throws Exception {
        for (String lang : new String[]{"ar", "en"}) {
            MainActivity a = app(lang); layout(a);
            String[] names = lang.equals("ar") ? new String[]{"نص", "دائرة", "منحنى", "سحابة", "مستطيل", "خط إشارة"} : new String[]{"Text", "Circle", "Arc", "Cloud", "Rectangle", "Leader"};
            assertFalse(a.cad.hasDrawRow());
            a.cad.drawSheet(); layout(a); assertTrue(a.cad.hasDrawRow());
            assertNotNull("draw dropdown popup", a.cad.toolPopup);   // anchored dropdown with caret (approved Dec 9)
            View content = a.cad.toolPopup.getContentView();
            for (String n : names) assertNotNull(n, find(content, n));
            File dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
            content.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            content.layout(0, 0, content.getMeasuredWidth(), content.getMeasuredHeight());
            Bitmap b = Bitmap.createBitmap(Math.max(1, content.getMeasuredWidth()), Math.max(1, content.getMeasuredHeight()), Bitmap.Config.ARGB_8888); content.draw(new Canvas(b));
            try (FileOutputStream o = new FileOutputStream(new File(dir, "r13-drawrow-" + lang + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
            a.cad.drawSheet(); assertFalse(a.cad.hasDrawRow());   // second tap closes it
            a.cad.drawSheet(); a.cad.setMode(CadUi.POINT); assertFalse(a.cad.hasDrawRow());   // picking a tool closes it
            a.cad.setMode(CadUi.SELECT); a.cad.drawSheet(); layout(a);
            ((View) find(a.cad.toolPopup.getContentView(), names[1]).getParent()).performClick();
            assertFalse(a.cad.hasDrawRow()); assertEquals(CadUi.CIRCLE, a.cad.mode);
        }
    }
}
