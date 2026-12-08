// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** Points/CAD export formats: column orders, GSI, SDR, DXF colours and point style, DWG spec switches. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class ExportFormatsTest {
    private static Store.SPoint pt(String name, double e, double n, double z) {
        Store.SPoint p = new Store.SPoint(); p.name = name; p.crs = "UTM:38"; p.e = e; p.n = n; p.z = z; p.hasZ = true; return p;
    }
    private static List<Store.SPoint> pts() { List<Store.SPoint> l = new ArrayList<>(); l.add(pt("P1", 553000.5, 2734000.25, 612.5)); l.add(pt("B2", 553100, 2734100, 0)); return l; }
    private static List<Store.SLine> lines() {
        List<Store.SLine> l = new ArrayList<>();
        Store.SLine open = new Store.SLine(); open.crs = "UTM:38"; open.layer = "LINES"; open.closed = false; open.pts.add(new double[]{553000, 2734000}); open.pts.add(new double[]{553100, 2734100}); l.add(open);
        Store.SLine closed = new Store.SLine(); closed.crs = "UTM:38"; closed.layer = "LINES"; closed.closed = true;
        closed.pts.add(new double[]{553000, 2734000}); closed.pts.add(new double[]{553100, 2734000}); closed.pts.add(new double[]{553100, 2734100}); l.add(closed);
        return l;
    }
    private static Crs utm() { return Crs.fromKey("UTM:38"); }

    @Test public void csvColumnOrders() {
        String csv = Exporter.csv(pts(), utm(), "PNEZ");
        String[] lines = csv.split("\n");
        assertEquals("name,northing,easting,elevation", lines[0]);
        String[] c = lines[1].split(",");
        assertEquals("P1", c[0]); assertEquals("2734000.250", c[1]); assertEquals("553000.500", c[2]); assertEquals("612.500", c[3]);
        String d = Exporter.csv(pts(), utm(), "PENZD");
        assertEquals(5, d.split("\n")[1].split(",", -1).length);   // D column present, empty when the point has no code
        assertTrue(d.split("\n")[1].endsWith(","));
        java.util.List<Store.SPoint> coded = pts(); coded.get(0).code = "MH";
        assertTrue(Exporter.csv(coded, utm(), "PENZD").split("\n")[1].endsWith(",MH"));
        coded.get(0).code = "FEN A";
        assertTrue(Exporter.txt(coded, utm(), "PENZD").split("\n")[0].endsWith(" FEN_A"));
        String t = Exporter.txt(pts(), utm(), "PENZ");
        assertFalse(t.contains("name")); assertTrue(t.split("\n")[0].contains(" "));
    }

    @Test public void gsiRoundTrip() {
        String gsi = Exporter.gsi(pts(), utm(), true);
        for (String ln : gsi.split("\r\n")) assertTrue(ln.startsWith("11000+") || ln.startsWith("11"));
        assertTrue(gsi.contains("81") && gsi.contains("82") && gsi.contains("83"));
        Importer.Result r = Importer.parseGsi(gsi);
        assertEquals(2, r.points.size()); assertEquals(0, r.skipped);
        assertEquals(553000.5, r.points.get(0).e, 0.001); assertEquals(2734000.25, r.points.get(0).n, 0.001); assertEquals(612.5, r.points.get(0).z, 0.001);
        assertEquals("1", r.points.get(0).name); assertEquals("2", r.points.get(1).name);
        Importer.Result r8 = Importer.parseGsi(Exporter.gsi(pts(), utm(), false));
        assertEquals(2, r8.points.size());
        assertTrue(Importer.looksLikeGsi(gsi));
        assertFalse(Importer.looksLikeGsi("P1,553000,2734000,612.5"));
    }

    @Test public void sdrCodeRoundTrip() {
        java.util.List<Store.SPoint> coded = pts(); coded.get(0).code = "FEN"; coded.get(1).code = "TREE";
        Importer.Result r = Importer.parseSdr(Exporter.sdr(coded, utm()));
        assertEquals(2, r.points.size());
        assertEquals("FEN", r.points.get(0).code); assertEquals("TREE", r.points.get(1).code);
    }

    @Test public void sdrRoundTrip() {
        String sdr = Exporter.sdr(pts(), utm());
        assertTrue(sdr.startsWith("00NM"));
        assertTrue(sdr.contains("08NM"));
        Importer.Result r = Importer.parseSdr(sdr);
        assertEquals(2, r.points.size()); assertEquals(0, r.skipped);
        assertEquals("P1", r.points.get(0).name);
        assertEquals(553000.5, r.points.get(0).e, 0.001); assertEquals(2734000.25, r.points.get(0).n, 0.001); assertEquals(612.5, r.points.get(0).z, 0.001);
        assertTrue(Importer.looksLikeSdr(sdr));
    }

    @Test public void dxfColoursAndPointStyle() {
        String d = Exporter.dxf(pts(), lines(), new ArrayList<>(), utm(), true, true, 34, 2.0);
        assertTrue(d.contains("$PDMODE\n70\n34")); assertTrue(d.contains("$PDSIZE\n40\n2.0"));
        // closed shape red (1), open green (3), on POLYLINE and its VERTEXes
        String[] toks = d.split("\n");
        int red = 0, green = 0;
        for (int i = 0; i + 1 < toks.length; i++) if (toks[i].equals("62")) { if (toks[i + 1].equals("1")) red++; if (toks[i + 1].equals("3")) green++; }
        assertEquals(4, red);    // closed POLYLINE + 3 VERTEX
        assertEquals(3, green);  // open POLYLINE + 2 VERTEX
    }

    @Test public void dxfSwitches() {
        String noLines = Exporter.dxf(pts(), lines(), new ArrayList<>(), utm(), true, false, -1, 0);
        assertFalse(noLines.contains("POLYLINE")); assertTrue(noLines.contains("POINT"));
        String noPts = Exporter.dxf(pts(), lines(), new ArrayList<>(), utm(), false, true, -1, 0);
        assertFalse(noPts.contains("\nPOINT\n")); assertTrue(noPts.contains("POLYLINE"));
    }

    @Test public void dwgSpecSwitches() {
        String both = Exporter.dwgSpec(pts(), lines(), new ArrayList<>(), utm(), true, true);
        assertTrue(both.contains("P\t") && both.contains("W\t") && both.contains("T\tNAMES"));
        String ptsOnly = Exporter.dwgSpec(pts(), lines(), new ArrayList<>(), utm(), true, false);
        assertTrue(ptsOnly.contains("P\t")); assertFalse(ptsOnly.contains("W\t"));
        String linesOnly = Exporter.dwgSpec(pts(), lines(), new ArrayList<>(), utm(), false, true);
        assertFalse(linesOnly.contains("P\t")); assertFalse(linesOnly.contains("T\tNAMES")); assertTrue(linesOnly.contains("W\t"));
        // legacy pointsOnly flag maps to withLines=false
        assertEquals(ptsOnly, Exporter.dwgSpec(pts(), lines(), new ArrayList<>(), utm(), true));
    }
}
