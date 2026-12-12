// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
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

/** 1.0.14: Rectangle (two opposite corners) and Leader (arrow, bend, text) tools, leader export as polyline + SOLID + TEXT. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class R14Test {
    private MainActivity app(String lang) {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", lang).putString("theme", "light").putString("map", "street").commit();
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }
    private static double[] ll(double e, double n) { return Crs.fromKey("UTM:38").toLatLon(e, n); }
    private static Store.SLine leader(Store s) {
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.layer = "DRAW"; l.kind = "L"; l.text = "Pole 7"; l.color = 0;
        l.pts.add(new double[]{553000, 2734000}); l.pts.add(new double[]{553010, 2734010}); l.pts.add(new double[]{553020, 2734010}); s.lines.add(l); return l;
    }

    @Test public void rectCornersAndArrowHead() {
        List<double[]> k = DrawGeo.rectCorners(new double[]{10, 20}, new double[]{4, 28});
        assertEquals(4, k.size()); assertEquals(48, Math.abs(OffsetGeo.signedArea(k)), 1e-9);
        for (double[] d : k) assertTrue((d[0] == 10 || d[0] == 4) && (d[1] == 20 || d[1] == 28));
        assertNull(DrawGeo.rectCorners(new double[]{1, 1}, new double[]{1, 5})); assertNull(DrawGeo.rectCorners(new double[]{1, 1}, new double[]{9, 1}));
        double[][] ar = DrawGeo.arrowHead(new double[]{0, 0}, new double[]{10, 0}, 1.5, 0.4);   // pointing at the tip (origin) from the east
        assertArrayEquals(new double[]{0, 0}, ar[0], 1e-12); assertEquals(1.5, ar[1][0], 1e-12); assertEquals(1.5, ar[2][0], 1e-12); assertEquals(0.4, Math.abs(ar[1][1]), 1e-12); assertEquals(0, ar[1][1] + ar[2][1], 1e-12);
        assertNull(DrawGeo.arrowHead(new double[]{3, 3}, new double[]{3, 3}, 1, 1));
        assertEquals(0.9, DrawGeo.arrowHead(new double[]{0, 0}, new double[]{1, 0}, 5, 1)[1][0], 1e-12);   // never longer than 90% of a short line
    }

    @Test public void rectangleToolMakesPlainClosedFourVertexShape() {
        MainActivity a = app("ar"); Store s = a.store;
        a.cad.setMode(CadUi.RECT); assertTrue(a.cad.drawing());
        double[] p1 = ll(553000, 2734000), p2 = ll(553030, 2734020);
        a.cad.tapFree(p1[0], p1[1]); assertEquals(0, s.lines.size());
        a.cad.tapFree(p2[0], p2[1]);
        assertEquals(1, s.lines.size()); Store.SLine l = s.lines.get(0);
        assertTrue(l.closed); assertTrue(l.isPlain()); assertEquals(4, l.pts.size()); assertEquals("DRAW", l.layer);
        assertEquals(600, OffsetGeo.signedArea(l.pts) < 0 ? -OffsetGeo.signedArea(l.pts) : OffsetGeo.signedArea(l.pts), 0.1);
        assertEquals(CadUi.SELECT, a.cad.mode); assertEquals(1, a.cad.selKind);
        a.cad.setMode(CadUi.RECT); a.cad.tapFree(p1[0], p1[1]); a.cad.tapFree(ll(553030, 2734000)[0], ll(553030, 2734000)[1]);   // same northing: no rectangle
        assertEquals(1, s.lines.size()); assertEquals(CadUi.RECT, a.cad.mode);
    }

    @Test public void leaderToolNeedsThreePointsAndText() {
        MainActivity a = app("en"); Store s = a.store;
        a.cad.setMode(CadUi.LEADER);
        double[] p1 = ll(553000, 2734000), p2 = ll(553010, 2734010), p3 = ll(553020, 2734010);
        a.cad.tapFree(p1[0], p1[1]); a.cad.tapFree(p2[0], p2[1]); assertEquals(0, s.lines.size());
        a.cad.tapFree(p3[0], p3[1]);   // third point opens the text dialog; nothing is saved until the text is given
        assertEquals(0, s.lines.size()); assertEquals(CadUi.LEADER, a.cad.mode);
        a.cad.finishLeader("Pole 7");
        assertEquals(1, s.lines.size()); Store.SLine l = s.lines.get(0);
        assertTrue(l.isLeader()); assertFalse(l.isPlain()); assertEquals("Pole 7", l.text); assertEquals(3, l.pts.size()); assertFalse(l.closed);
        assertEquals(CadUi.SELECT, a.cad.mode);
    }

    @Test public void leaderSurvivesUndoCopyAndEdit() {
        MainActivity a = app("ar"); Store s = a.store; Store.SLine l = leader(s);
        a.cad.selKind = 1; a.cad.selIdx = 0; a.cad.startCopy(l);
        assertEquals(2, s.lines.size()); assertEquals("Pole 7", s.lines.get(1).text); assertTrue(s.lines.get(1).isLeader());
        a.cad.confirmCopy();
        assertTrue(s.undo()); assertEquals(1, s.lines.size()); assertEquals("Pole 7", s.lines.get(0).text); assertTrue(s.lines.get(0).isLeader());   // text and kind come back from the saved JSON
        assertNotNull(a.cad.doOffset(s.lines.get(0), 2, true, true));   // no offset for a leader
        a.cad.leaderText(s.lines.get(0));   // dialog opens; the edit path itself is plain field assignment
    }

    @Test public void leaderExportsAsPolylineSolidAndText() {
        Store s = app("en").store; Store.SLine l = leader(s); Crs t = Crs.fromKey("UTM:38");
        for (String dxf : new String[]{Exporter.dxf(new ArrayList<>(), s.lines, new ArrayList<>(), t, false, true, -1, 0), Exporter.dxf2000(new ArrayList<>(), s.lines, new ArrayList<>(), t, false, true, -1, 0)}) {
            assertEquals(1, count(dxf, "\nSOLID\n")); assertEquals(1, count(dxf, "\nTEXT\n")); assertTrue(dxf.contains("\n1\nPole 7\n"));
            assertEquals(1, count(dxf, "\nPOLYLINE\n")); assertEquals(3, count(dxf, "\nVERTEX\n")); assertEquals(1, count(dxf, "\nSEQEND\n"));
            assertTrue(dxf.contains("\n13\n")); assertTrue(dxf.contains("\n33\n"));
        }
        String spec = Exporter.dwgSpec(new ArrayList<>(), s.lines, new ArrayList<>(), t, false, true);
        assertEquals(2, count("\n" + spec, "\nW\t")); assertEquals(1, count("\n" + spec, "\nT\t")); assertTrue(spec.contains("\tPole 7"));
        // the arrowhead is a closed 3-vertex shape in the DWG spec
        String[] rows = spec.split("\n"); assertEquals("1", rows[1].split("\t")[4]); assertEquals("3", rows[1].split("\t")[5]);
        // the SOLID corners sit on the arrow: 10/20 is exactly the tip
        double[] tip = t.toLatLon(553000, 2734000); double[] tv = t.fromLatLon(tip[0], tip[1]);
        String dxf = Exporter.dxf2000(new ArrayList<>(), s.lines, new ArrayList<>(), t, false, true, -1, 0); int i = dxf.indexOf("\nSOLID\n"); String sol = dxf.substring(i);
        assertTrue(sol.contains("\n10\n" + Exporter.num(tv[0], false) + "\n20\n" + Exporter.num(tv[1], false) + "\n"));
    }
    private static int count(String s, String sub) { int n = 0, i = 0; while ((i = s.indexOf(sub, i)) >= 0) { n++; i += sub.length(); } return n; }

    @Test public void leaderPrintsWithItsText() throws Exception {
        Store s = app("en").store; leader(s);
        byte[] pdf = PrintPdf.build(new ArrayList<>(), s.lines, new ArrayList<>(), Crs.fromKey("UTM:38"), 297, 210, 0, "t");
        assertTrue(new String(pdf, "ISO-8859-1").contains("Pole 7"));
    }

    private TextView find(View v, String text) {
        if (v instanceof TextView && ((TextView) v).getText().toString().equals(text)) return (TextView) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { TextView t = find(((ViewGroup) v).getChildAt(i), text); if (t != null) return t; }
        return null;
    }

    @Test public void sixToolRowFitsThePhoneWidthWithoutClippedNames() {
        for (String lang : new String[]{"ar", "en"}) {
            MainActivity a = app(lang); View root = a.getWindow().getDecorView();
            root.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); root.layout(0, 0, 1080, 2280);
            a.cad.drawSheet();
            root.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); root.layout(0, 0, 1080, 2280);
            String[] names = lang.equals("ar") ? new String[]{"نص", "دائرة", "منحنى", "سحابة", "مستطيل", "خط إشارة"} : new String[]{"Text", "Circle", "Arc", "Cloud", "Rectangle", "Leader"};
            assertNotNull("draw dropdown popup", a.cad.toolPopup);   // anchored dropdown (approved Dec 9); the row lives in the popup, not the decor view
            View content = a.cad.toolPopup.getContentView();
            content.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)); content.layout(0, 0, content.getMeasuredWidth(), content.getMeasuredHeight());
            View row = null;
            for (String n : names) { TextView t = find(content, n); assertNotNull(n, t); assertNotNull(t.getLayout()); assertEquals(n + " is cut off", 0, t.getLayout().getEllipsisCount(0)); View item = (View) t.getParent(); row = (View) item.getParent();
                assertTrue(n + " wider than its slot", t.getWidth() <= item.getWidth()); }
            int left = Integer.MAX_VALUE, right = 0;   // the row view is match_parent inside the popup; measure the items' real extent
            for (int i = 0; i < ((android.view.ViewGroup) row).getChildCount(); i++) { View it = ((android.view.ViewGroup) row).getChildAt(i); left = Math.min(left, it.getLeft()); right = Math.max(right, it.getRight()); }
            assertTrue("row wider than the phone", right - left <= 1080 - 2 * (int) (4 * 3));
            a.cad.setMode(CadUi.LEADER); a.cad.drawSheet();
        }
    }
}
