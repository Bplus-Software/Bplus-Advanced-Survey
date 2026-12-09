// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.util.ArrayList;
import java.util.List;

/** ACI colors: table anchors, DXF/DWG-spec round trip, import resolution rules. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class ColorTest {
    @Test public void aciTableAnchors() {
        assertEquals(0xFFFF0000, Aci.rgb(1, true));
        assertEquals(0xFF00FF00, Aci.rgb(3, true));
        assertEquals(0xFF0000FF, Aci.rgb(5, false));
        assertEquals(0xFFFF7F00, Aci.rgb(30, true));
        assertEquals(0xFFFFFFFF, Aci.rgb(7, true));    // ACI 7 follows the theme
        assertEquals(0xFF000000, Aci.rgb(7, false));
        assertEquals(0, Aci.rgb(0, true)); assertEquals(0, Aci.rgb(300, true));
    }
    @Test public void nearestAci() {
        assertEquals(30, Aci.nearest(0xFF7F00));
        assertEquals(5, Aci.nearest(0x0000FF));
        assertEquals(1, Aci.nearest(0xFE0101));
    }
    @Test public void dxfEntityColorRoundTrips() {
        List<Store.SLine> ls = new ArrayList<>();
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.layer = "B"; l.closed = false; l.color = 4;
        l.pts.add(new double[]{553000, 2734000}); l.pts.add(new double[]{553010, 2734000}); ls.add(l);
        List<Store.SText> ts = new ArrayList<>();
        Store.SText t = new Store.SText(); t.crs = "UTM:38"; t.layer = "T"; t.text = "well"; t.e = 553001; t.n = 2734001; t.h = 2; t.color = 2; ts.add(t);
        String d = Exporter.dxf(new ArrayList<>(), ls, ts, Crs.fromKey("UTM:38"));
        assertTrue(d.contains("62\n4")); assertTrue(d.contains("62\n2"));
        Importer.Result r = Importer.parseDxf(d);
        assertEquals(1, r.lines.size()); assertEquals(4, r.lines.get(0).color);
        assertEquals(1, r.texts.size()); assertEquals(2, r.texts.get(0).color);
    }
    @Test public void dxfAutoKeepsClosedRedOpenGreen() {
        List<Store.SLine> ls = new ArrayList<>();
        Store.SLine c = new Store.SLine(); c.crs = "UTM:38"; c.layer = "A"; c.closed = true; c.pts.add(new double[]{0, 0}); c.pts.add(new double[]{1, 0}); c.pts.add(new double[]{1, 1}); ls.add(c);
        Store.SLine o = new Store.SLine(); o.crs = "UTM:38"; o.layer = "B"; o.closed = false; o.pts.add(new double[]{0, 0}); o.pts.add(new double[]{1, 0}); ls.add(o);
        String d = Exporter.dxf(new ArrayList<>(), ls, new ArrayList<>(), Crs.fromKey("UTM:38"));
        assertTrue(d.contains("62\n1")); assertTrue(d.contains("62\n3"));
    }
    @Test public void dxfImportResolvesEntityLayerAndTrueColor() {
        String d = "0\nSECTION\n2\nTABLES\n0\nTABLE\n2\nLAYER\n0\nLAYER\n2\nWALLS\n62\n4\n0\nLAYER\n2\nDEF\n62\n7\n0\nLAYER\n2\nTC\n420\n16752384\n0\nENDTAB\n0\nENDSEC\n"
                 + "0\nSECTION\n2\nENTITIES\n"
                 + "0\nLWPOLYLINE\n8\nWALLS\n62\n256\n90\n2\n10\n0\n20\n0\n10\n5\n20\n5\n"          // ByLayer -> layer 4 (cyan)
                 + "0\nLWPOLYLINE\n8\nWALLS\n62\n2\n90\n2\n10\n0\n20\n0\n10\n5\n20\n5\n"            // explicit wins -> 2
                 + "0\nLWPOLYLINE\n8\nDEF\n90\n2\n10\n0\n20\n0\n10\n5\n20\n5\n"                     // ByLayer -> 7 -> Auto
                 + "0\nLWPOLYLINE\n8\nTC\n62\n256\n90\n2\n10\n0\n20\n0\n10\n5\n20\n5\n"             // ByLayer -> layer true color
                 + "0\nLWPOLYLINE\n8\nNOPE\n62\n0\n90\n2\n10\n0\n20\n0\n10\n5\n20\n5\n"             // ByBlock, unknown layer -> Auto
                 + "0\nTEXT\n8\nWALLS\n62\n7\n10\n1\n20\n1\n40\n1\n1\nwhite\n"                      // explicit 7 honored
                 + "0\nENDSEC\n0\nEOF\n";
        Importer.Result r = Importer.parseDxf(d);
        assertEquals(5, r.lines.size());
        assertEquals(4, r.lines.get(0).color);
        assertEquals(2, r.lines.get(1).color);
        assertEquals(0, r.lines.get(2).color);
        assertEquals(0xFF9F00, r.lines.get(3).colorRgb); assertEquals(Aci.nearest(0xFF9F00), r.lines.get(3).color);
        assertEquals(0, r.lines.get(4).color);
        assertEquals(1, r.texts.size()); assertEquals(7, r.texts.get(0).color);   // no points nearby -> stays a text, explicit 7 honored
    }
    @Test public void dwgSpecCarriesColors() {
        List<Store.SLine> ls = new ArrayList<>();
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.layer = "B"; l.color = 5; l.pts.add(new double[]{553000, 2734000}); l.pts.add(new double[]{553010, 2734000}); ls.add(l);
        List<Store.SText> ts = new ArrayList<>();
        Store.SText t = new Store.SText(); t.crs = "UTM:38"; t.layer = "T"; t.text = "x"; t.e = 1; t.n = 2; t.colorRgb = 0xFF9F00; ts.add(t); // true color only
        String spec = Exporter.dwgSpec(new ArrayList<>(), ls, ts, Crs.fromKey("UTM:38"), false, true);
        String[] rows = spec.split("\n");
        assertTrue(rows[0].startsWith("W\tB\t5\t0\t0\t2\t"));
        assertTrue(rows[1].startsWith("T\tT\t" + Aci.nearest(0xFF9F00) + "\t0\t")); // R2000 DWG: true color degrades to nearest ACI
    }
    @Test public void dwgReadResolvesByLayerFromYRecords() {
        String t = "V\t25\nY\tWALLS\t4\t0\nY\tTC\t7\t16752384\n"
                 + "W\tWALLS\t256\t0\t1\t2\t0\t0\t10\t10\n"
                 + "W\tTC\t256\t0\t0\t2\t0\t0\t10\t10\n"
                 + "W\tWALLS\t2\t0\t0\t2\t0\t0\t10\t10\n"
                 + "T\tWALLS\t256\t0\t1\t1\t0.5\tnote\n";
        DwgReader.Out o = DwgReader.parse(t);
        assertEquals(4, o.r.lines.get(0).color);
        assertEquals(0xFF9F00, o.r.lines.get(1).colorRgb); assertEquals(Aci.nearest(0xFF9F00), o.r.lines.get(1).color);
        assertEquals(2, o.r.lines.get(2).color);
        assertEquals(4, o.r.texts.get(0).color);
    }
    @Test public void storeJsonKeepsColors() {
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().commit();
        Store s = new Store(c);
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.layer = "B"; l.color = 4; l.colorRgb = 0; l.pts.add(new double[]{1, 2}); l.pts.add(new double[]{3, 4});
        Store.SText t = new Store.SText(); t.crs = "UTM:38"; t.layer = "T"; t.text = "n"; t.e = 1; t.n = 2; t.color = 0; t.colorRgb = 0xFF9F00;
        s.lines.add(l); s.texts.add(t); s.save();
        Store s2 = new Store(c);
        assertEquals(1, s2.lines.size()); assertEquals(4, s2.lines.get(0).color);
        assertEquals(1, s2.texts.size()); assertEquals(0xFF9F00, s2.texts.get(0).colorRgb);
    }
}
