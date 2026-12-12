// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import org.junit.Test;
import java.util.*;

public class CoreTest {
    @Test public void utmCentralMeridian45N() {
        double[] r = Crs.utm(38, true, "x").fromLatLon(45, 45);
        assertEquals(500000, r[0], 0.001);
        assertEquals(4982950.400, r[1], 0.01);   // 0.9996 * meridian arc 4984944.378
    }
    @Test public void utmEquatorCentral() {
        double[] r = Crs.utm(38, true, "x").fromLatLon(0, 45);
        assertEquals(500000, r[0], 1e-6); assertEquals(0, r[1], 1e-6);
    }
    @Test public void utmRoundTripRiyadhAndEdges() {
        double[][] pts = {{24.7136, 46.6753}, {21.4858, 39.1925}, {26.4207, 50.0888}, {-33.9, 18.4}, {60, 47.9}};
        for (double[] p : pts) {
            Crs c = Crs.utm((int) Math.floor((p[1] + 180) / 6) + 1, p[0] >= 0, "x");
            double[] en = c.fromLatLon(p[0], p[1]); double[] ll = c.toLatLon(en[0], en[1]);
            assertEquals(p[0], ll[0], 1e-9); assertEquals(p[1], ll[1], 1e-9);
        }
    }
    @Test public void knownUtmValue() {
        // Reference: 24.7136N 46.6753E, zone 38 -> E ~ 553,6xx; central-meridian offset check via symmetry
        Crs c = Crs.utm(38, true, "x");
        double[] a = c.fromLatLon(24.7136, 44.0), b = c.fromLatLon(24.7136, 46.0);
        assertEquals(500000 - a[0], b[0] - 500000, 0.001);
    }
    @Test public void keyRoundTrip() {
        assertEquals("UTM:38", Crs.fromKey("UTM:38").key);
        assertEquals("UTM:37S", Crs.fromKey("UTM:37S").key);
        assertTrue(Crs.fromKey("GEO").geographic);
        Crs t = Crs.custom(46.5, 1.0, 100, 200);
        Crs t2 = Crs.fromKey(t.key);
        assertEquals(46.5, t2.lon0, 0); assertEquals(200, t2.fn, 0);
        double[] en = t2.fromLatLon(24.7, 46.7); double[] ll = t2.toLatLon(en[0], en[1]);
        assertEquals(24.7, ll[0], 1e-9);
    }
    @Test public void offsetAndBearing() {
        double[] o = Crs.offsetMeters(24.0, 46.0, 24.0 + 0.0001, 46.0);
        assertEquals(11.07, o[1], 0.05); assertEquals(0, o[0], 1e-9);
        assertEquals(0, Crs.bearing(0, 10), 1e-9); assertEquals(90, Crs.bearing(10, 0), 1e-9);
        assertEquals(270, Crs.bearing(-10, 0), 1e-9); assertEquals(180, Crs.bearing(0, -10), 1e-9);
        // matches projected distance for a short leg
        Crs c = Crs.utm(38, true, "x");
        double[] p1 = c.fromLatLon(24.70, 46.70), p2 = c.fromLatLon(24.7003, 46.7004);
        double[] off = Crs.offsetMeters(24.70, 46.70, 24.7003, 46.7004);
        assertEquals(Math.hypot(p2[0] - p1[0], p2[1] - p1[1]), Crs.distance(off[0], off[1]), 0.05);
    }
    @Test public void csvVariants() {
        Importer.Result r = Importer.parseCsv("name,easting,northing,z\nP1,100.5,200.5,10\nP2;101;201;11\n");
        assertEquals(2, r.points.size());
        r = Importer.parseCsv("P1,100.5,200.5,10\nP2,101,201\n300,400\n1 2 3\n");
        assertEquals(4, r.points.size());
        assertEquals("P2", r.points.get(1).name); assertEquals("3", r.points.get(2).name);   // unnamed: bare file-order number, no invented P prefix (Dec 10)
        assertEquals(10, r.points.get(0).z, 0);
        r = Importer.parseCsv("A;1;2;3\nB;4;5;6");
        assertEquals(2, r.points.size()); assertEquals(5, r.points.get(1).n, 0);
        r = Importer.parseCsv("\uFEFFA\t1\t2\t3");
        assertEquals(1, r.points.size());
    }
    @Test public void kmlPointsAndLines() {
        String k = "<kml><Document><Placemark><name>Gate</name><Point><coordinates>46.7,24.7,600</coordinates></Point></Placemark>"
                + "<Placemark><LineString><coordinates>46.7,24.7,0 46.71,24.71,0</coordinates></LineString></Placemark></Document></kml>";
        Importer.Result r = Importer.parseKml(k);
        assertTrue(r.geographic); assertEquals(1, r.points.size()); assertEquals("Gate", r.points.get(0).name);
        assertEquals(46.7, r.points.get(0).e, 0); assertEquals(24.7, r.points.get(0).n, 0); assertEquals(600, r.points.get(0).z, 0);
        assertEquals(1, r.lines.size());
    }
    @Test public void dxfPointsTextLines() {
        String d = "0\nSECTION\n2\nENTITIES\n"
                + "0\nPOINT\n8\nPTS\n10\n100.0\n20\n200.0\n30\n5.5\n"
                + "0\nTEXT\n8\nTXT\n10\n100.5\n20\n200.5\n40\n1\n1\nCOL1\n"
                + "0\nPOINT\n8\nPTS\n10\n500\n20\n600\n30\n0\n"
                + "0\nLINE\n8\nAXES\n10\n0\n20\n0\n30\n0\n11\n10\n21\n10\n31\n0\n"
                + "0\nLWPOLYLINE\n8\nBND\n90\n3\n70\n1\n10\n0\n20\n0\n10\n10\n20\n0\n10\n10\n20\n10\n"
                + "0\nPOLYLINE\n8\nOLD\n66\n1\n70\n0\n0\nVERTEX\n8\nOLD\n10\n1\n20\n1\n0\nVERTEX\n8\nOLD\n10\n2\n20\n2\n0\nSEQEND\n8\nOLD\n"
                + "0\nENDSEC\n0\nEOF\n";
        Importer.Result r = Importer.parseDxf(d);
        assertEquals(2, r.points.size());
        assertEquals("COL1", r.points.get(0).name); assertEquals(5.5, r.points.get(0).z, 0);
        assertEquals("2", r.points.get(1).name); assertEquals("PTS", r.points.get(1).layer);   // unnamed: bare file-order number (Dec 10)
        assertEquals(3, r.lines.size());
        boolean closed = false, old = false;
        for (Importer.Line l : r.lines) { if (l.layer.equals("BND")) { closed = l.closed && l.pts.size() == 3; } if (l.layer.equals("OLD")) old = l.pts.size() == 2; }
        assertTrue(closed); assertTrue(old);
    }
    @Test public void dwgAndBinaryDetected() {
        assertTrue(Importer.looksLikeDwg("AC1027xxxx".getBytes()));
        assertTrue(Importer.looksBinaryDxf("AutoCAD Binary DXF\r\n".getBytes()));
        assertFalse(Importer.looksBinaryDxf("0\nSECTION\n".getBytes()));
    }

    private static String rel(String tag, boolean pre, String... assets) {
        StringBuilder a = new StringBuilder("[");
        for (int i = 0; i < assets.length; i++) { if (i > 0) a.append(","); a.append("{\"name\":\"").append(assets[i]).append("\",\"browser_download_url\":\"https://github.com/Bplus-Software/Bplus-Advanced-Survey/releases/download/").append(tag).append("/").append(assets[i]).append("\"}"); }
        a.append("]");
        return "{\"tag_name\":\"" + tag + "\",\"prerelease\":" + pre + ",\"draft\":false,\"body\":\"n\",\"assets\":" + a + "}";
    }
    @Test public void updateFilterMixedFeed() {
        String feed = "[" + rel("advanced-v1.0.9-test", true, "bplus-advanced-survey-1.0.9-test.apk", "SHA256SUMS-1.0.9-test.txt") + ","
                + rel("advanced-v2.0.0", false, "other-app-2.0.0.apk", "SHA256SUMS-2.0.0.txt") + ","
                + rel("advanced-v1.1.0", true, "bplus-advanced-survey-1.1.0.apk") + ","
                + rel("advanced-v1.0.2", true, "bplus-advanced-survey-1.0.2.apk", "SHA256SUMS-1.0.2.txt") + ","
                + rel("advanced-v1.0.1", true, "bplus-advanced-survey-1.0.1.apk", "SHA256SUMS-1.0.1.txt") + ","
                + rel("advanced-v1.0.0", true, "bplus-advanced-survey-1.0.0.apk", "SHA256SUMS-1.0.0.txt") + "]";
        UpdateRules.Offer o = UpdateRules.pick(feed, "1.0.0");
        assertNotNull(o); assertEquals("1.0.2", o.version);
        assertTrue(o.apkUrl.endsWith("bplus-advanced-survey-1.0.2.apk"));
        assertNull(UpdateRules.pick(feed, "1.0.2"));
        assertNull(UpdateRules.pick("garbage", "1.0.0")); assertNull(UpdateRules.pick("[]", "1.0.0"));
    }
    @Test public void oldAppReleasesAreIgnored() {
        String feed = "[" + rel("v1.0.9", true, "bplus-survey-navigator-1.0.9.apk", "SHA256SUMS-1.0.9.txt") + ","
                + rel("v1.0.9", true, "bplus-advanced-survey-1.0.9.apk", "SHA256SUMS-1.0.9.txt") + ","
                + rel("advanced-v1.0.1", true, "bplus-survey-navigator-1.0.1.apk", "SHA256SUMS-1.0.1.txt") + "]";
        assertNull(UpdateRules.pick(feed, "1.0.0"));
    }
    @Test public void updateWindowOf20() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < 12; i++) sb.append(rel("advanced-v9.0." + i + "-test", true, "bplus-advanced-survey-9.0." + i + "-test.apk")).append(",");
        sb.append(rel("advanced-v1.0.1", true, "bplus-advanced-survey-1.0.1.apk", "SHA256SUMS-1.0.1.txt")).append("]");
        assertEquals("1.0.1", UpdateRules.pick(sb.toString(), "1.0.0").version);
    }
    @Test public void tagsAndVersions() {
        assertTrue(UpdateRules.plainTag("advanced-v1.0.27")); assertFalse(UpdateRules.plainTag("v1.0.9")); assertFalse(UpdateRules.plainTag("1.0.9")); assertEquals("1.0.0", UpdateRules.strip("advanced-v1.0.0"));
        assertFalse(UpdateRules.plainTag("advanced-v1.0.28-test")); assertFalse(UpdateRules.plainTag("")); assertFalse(UpdateRules.plainTag(null)); assertFalse(UpdateRules.plainTag("../x"));
        assertTrue(UpdateRules.compare("1.0.10", "1.0.9") > 0); assertEquals(0, UpdateRules.compare("1.0", "1.0.0"));
    }
    @Test public void checksumParsing() {
        String h = "a".repeat(64);
        String sums = h + "  bplus-advanced-survey-1.0.1.apk\n" + "b".repeat(64) + " *other.apk\n";
        assertEquals(h, UpdateRules.hashFor(sums, "bplus-advanced-survey-1.0.1.apk"));
        assertEquals("b".repeat(64), UpdateRules.hashFor(sums, "other.apk"));
        assertNull(UpdateRules.hashFor(sums, "missing.apk")); assertNull(UpdateRules.hashFor("short  x.apk", "x.apk"));
    }

    private static Store.SPoint sp(String n, double e, double nn, double z, String crs) { Store.SPoint p = new Store.SPoint(); p.name = n; p.e = e; p.n = nn; p.z = z; p.hasZ = true; p.crs = crs; return p; }
    @Test public void exportConvertsBetweenSystems() {
        Crs u38 = Crs.utm(38, true, "x"), u37 = Crs.utm(37, true, "x");
        double[] en = u38.fromLatLon(24.7136, 46.6753);
        List<Store.SPoint> pts = new ArrayList<>(); pts.add(sp("A,1", en[0], en[1], 600.123, "UTM:38"));
        // same system: unchanged to the millimetre
        String[] row = Exporter.csv(pts, u38).split("\n")[1].split(",");
        assertEquals("A 1", row[0]); assertEquals(en[0], Double.parseDouble(row[1]), 0.001); assertEquals(en[1], Double.parseDouble(row[2]), 0.001); assertEquals(600.123, Double.parseDouble(row[3]), 1e-9);
        // other zone: re-import back gives the same ground position
        String[] r37 = Exporter.csv(pts, u37).split("\n")[1].split(",");
        double[] back = u37.toLatLon(Double.parseDouble(r37[1]), Double.parseDouble(r37[2]));
        assertEquals(24.7136, back[0], 1e-7); assertEquals(46.6753, back[1], 1e-7);
        // geographic
        assertTrue(Exporter.csv(pts, Crs.geo()).startsWith("name,longitude,latitude"));
        String[] g = Exporter.csv(pts, Crs.geo()).split("\n")[1].split(",");
        assertEquals(46.6753, Double.parseDouble(g[1]), 1e-8); assertEquals(24.7136, Double.parseDouble(g[2]), 1e-8);
        // custom TM
        Crs tm = Crs.custom(46.5, 1.0, 100, 200);
        String[] t = Exporter.csv(pts, tm).split("\n")[1].split(",");
        double[] tb = tm.toLatLon(Double.parseDouble(t[1]), Double.parseDouble(t[2]));
        assertEquals(24.7136, tb[0], 1e-7);
    }
    @Test public void csvRoundTripThroughImporter() {
        Crs u37 = Crs.utm(37, true, "x");
        List<Store.SPoint> pts = new ArrayList<>(); pts.add(sp("P1", 553000, 2734000, 5, "UTM:38")); pts.add(sp("P2", 553100, 2734100, 6, "UTM:38"));
        Importer.Result r = Importer.parseCsv(Exporter.csv(pts, u37));
        assertEquals(2, r.points.size()); assertEquals("P2", r.points.get(1).name);
        double[] a = u37.toLatLon(r.points.get(0).e, r.points.get(0).n), b = pts.get(0).latLon();
        assertEquals(b[0], a[0], 1e-8); assertEquals(b[1], a[1], 1e-8);
    }
    @Test public void dxfExportRoundTrip() {
        Crs u37 = Crs.utm(37, true, "x");
        List<Store.SPoint> pts = new ArrayList<>(); pts.add(sp("Gate 1", 553000, 2734000, 5, "UTM:38")); pts.add(sp("P2", 553100, 2734100, 6, "UTM:38"));
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.layer = "BND"; l.closed = true; l.pts.add(new double[]{553000, 2734000}); l.pts.add(new double[]{553100, 2734000}); l.pts.add(new double[]{553100, 2734100});
        List<Store.SLine> ls = new ArrayList<>(); ls.add(l);
        Importer.Result r = Importer.parseDxf(Exporter.dxf(pts, ls, u37));
        assertEquals(2, r.points.size()); assertEquals("Gate 1", r.points.get(0).name); assertEquals(5, r.points.get(0).z, 1e-9);
        assertEquals(1, r.lines.size()); assertTrue(r.lines.get(0).closed); assertEquals(3, r.lines.get(0).pts.size()); assertEquals("BND", r.lines.get(0).layer);
        double[] a = u37.toLatLon(r.points.get(1).e, r.points.get(1).n), b = pts.get(1).latLon();
        assertEquals(b[0], a[0], 1e-8); assertEquals(b[1], a[1], 1e-8);
        // geographic DXF also parses
        Importer.Result g = Importer.parseDxf(Exporter.dxf(pts, ls, Crs.geo()));
        assertEquals(2, g.points.size()); assertEquals(b[1], g.points.get(1).e, 1e-8);
    }
    @Test public void updaterSkipsWrongAssetSourceAndKeepsValidOffer() {
        String valid = rel("advanced-v1.0.2", true, "bplus-advanced-survey-1.0.2.apk", "SHA256SUMS-1.0.2.txt");
        String wrong = rel("advanced-v1.0.9", true, "bplus-advanced-survey-1.0.9.apk", "SHA256SUMS-1.0.9.txt")
            .replace("Bplus-Advanced-Survey/", "Different-Repository/");
        assertEquals("1.0.2", UpdateRules.pick("[null," + wrong + "," + valid + "]", "1.0.0").version);
        assertTrue(UpdateRules.compare("01.0000000000000000000000002", "1.1") > 0);
    }
}
