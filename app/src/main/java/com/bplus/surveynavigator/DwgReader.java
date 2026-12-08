// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.io.File;
import java.nio.charset.StandardCharsets;

/** Turns the native reader's text into an Importer.Result. Pure Java so it can be unit tested. */
public final class DwgReader {
    public static final class Out { public Importer.Result r = new Importer.Result(); public int version = -1, error = 0; public int pointCount, lineCount, namedCount, skippedObjects; }
    /** Radius (file units) inside which a TEXT/ATTRIB names a point. */
    public static final double NAME_RADIUS = 1.0;

    public static Out parse(String text) {
        Out o = new Out();
        for (String ln : text.split("\n")) {
            String[] c = ln.split("\t", -1);
            if (c.length < 2) continue;
            try {
                switch (c[0]) {
                    case "V": o.version = Integer.parseInt(c[1].trim()); break;
                    case "S": o.skippedObjects = Integer.parseInt(c[1].trim()); break;
                    case "E": o.error = Integer.parseInt(c[1].trim()); break;
                    case "P": {
                        Importer.Pt p = new Importer.Pt("P" + (o.r.points.size() + 1), Double.parseDouble(c[2]), Double.parseDouble(c[3]), Double.parseDouble(c[4])).hasZ(true);
                        p.layer = c[1]; o.r.points.add(p); break; }
                    case "L": {
                        Importer.Line l = new Importer.Line(); l.layer = c[1];
                        l.pts.add(new double[]{Double.parseDouble(c[2]), Double.parseDouble(c[3])}); l.pts.add(new double[]{Double.parseDouble(c[4]), Double.parseDouble(c[5])});
                        o.r.lines.add(l); break; }
                    case "W": {
                        Importer.Line l = new Importer.Line(); l.layer = c[1]; l.closed = "1".equals(c[2]);
                        int n = Integer.parseInt(c[3]);
                        for (int k = 0; k < n && 4 + 2 * k + 1 < c.length; k++) l.pts.add(new double[]{Double.parseDouble(c[4 + 2 * k]), Double.parseDouble(c[5 + 2 * k])});
                        if (l.pts.size() >= 2) o.r.lines.add(l); else o.r.skipped++;
                        break; }
                    case "W3": { // polyline with per-vertex Z; "nan" = vertex without an elevation
                        Importer.Line l = new Importer.Line(); l.layer = c[1]; l.closed = "1".equals(c[2]);
                        int n3 = Integer.parseInt(c[3]);
                        for (int k = 0; k < n3 && 4 + 3 * k + 2 < c.length; k++) {
                            double x = Double.parseDouble(c[4 + 3 * k]), y = Double.parseDouble(c[5 + 3 * k]);
                            if ("nan".equals(c[6 + 3 * k])) l.pts.add(new double[]{x, y}); else l.pts.add(new double[]{x, y, Double.parseDouble(c[6 + 3 * k])}); }
                        if (l.pts.size() >= 2) o.r.lines.add(l); else o.r.skipped++;
                        break; }
                    case "T": {
                        if (c.length < 6 || c[5].trim().isEmpty()) break;
                        Importer.Txt t = new Importer.Txt(); t.layer = c[1]; t.e = Double.parseDouble(c[2]); t.n = Double.parseDouble(c[3]); t.h = Double.parseDouble(c[4]); t.text = c[5].trim();
                        o.r.texts.add(t); break; }
                    default: break;
                }
            } catch (RuntimeException e) { o.r.skipped++; }
        }
        o.namedCount = matchNames(o.r, NAME_RADIUS);
        o.pointCount = o.r.points.size(); o.lineCount = o.r.lines.size();
        return o;
    }

    public static int matchNames(Importer.Result r, double radius) { return Importer.matchNames(r, radius); }

    /** Reads a DWG file. Throws IllegalStateException when the native library is missing (non-arm64 phone). */
    public static Out read(File f) {
        if (!DwgNative.available()) throw new IllegalStateException("native");
        byte[] b = DwgNative.read(f.getAbsolutePath());
        if (b == null) { Out o = new Out(); o.error = -1; return o; }
        return parse(new String(b, StandardCharsets.UTF_8));
    }
}
