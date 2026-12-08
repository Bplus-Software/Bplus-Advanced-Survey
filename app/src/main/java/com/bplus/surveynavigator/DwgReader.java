// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.io.File;
import java.nio.charset.StandardCharsets;

/** Turns the native reader's text into an Importer.Result. Pure Java so it can be unit tested. */
public final class DwgReader {
    public static final class Out { public Importer.Result r = new Importer.Result(); public int version = -1, error = 0; public int pointCount, lineCount, namedCount, skippedObjects; }
    /** Radius (file units) inside which a TEXT/ATTRIB names a point. */
    public static final double NAME_RADIUS = 1.0;

    /** Entity color resolution, same rules as Importer.resolveColor: true color wins; explicit ACI (not 0 ByBlock / 256 ByLayer) next; the LAYER table (Y records) last, with a ByLayer chain landing on ACI 7 staying Auto. */
    private static int[] color(String as, String rs, String layer, java.util.Map<String, int[]> layers) {
        int[] out = new int[2];
        int aci; long rgb;
        try { aci = Integer.parseInt(as.trim()); } catch (RuntimeException e) { aci = 256; }
        try { rgb = Long.parseLong(rs.trim()) & 0xFFFFFF; } catch (RuntimeException e) { rgb = 0; }
        if (rgb != 0) { out[1] = (int) rgb; out[0] = Aci.nearest((int) rgb); return out; }
        if (aci > 0 && aci != 256) { out[0] = aci; return out; }
        int[] lc = layer == null ? null : layers.get(layer);
        if (lc != null) {
            if (lc[1] != 0) { out[1] = lc[1]; out[0] = Aci.nearest(lc[1]); }
            else { int v = Math.abs(lc[0]); if (v != 0 && v != 7 && v != 256) out[0] = v; }
        }
        return out;
    }

    public static Out parse(String text) {
        Out o = new Out();
        java.util.Map<String, int[]> layerColors = new java.util.HashMap<>(); // LAYER name -> {aci, rgb}
        for (String ln : text.split("\n")) {
            String[] c = ln.split("\t", -1);
            if (c.length < 2) continue;
            try {
                switch (c[0]) {
                    case "V": o.version = Integer.parseInt(c[1].trim()); break;
                    case "S": o.skippedObjects = Integer.parseInt(c[1].trim()); break;
                    case "E": o.error = Integer.parseInt(c[1].trim()); break;
                    case "Y": if (c.length >= 4) { int aci; long rgb; try { aci = Integer.parseInt(c[2].trim()); } catch (RuntimeException e) { aci = 7; }
                        try { rgb = Long.parseLong(c[3].trim()) & 0xFFFFFF; } catch (RuntimeException e) { rgb = 0; }
                        layerColors.put(c[1], new int[]{aci, (int) rgb}); } break;
                    case "P": {
                        Importer.Pt p = new Importer.Pt("P" + (o.r.points.size() + 1), Double.parseDouble(c[4]), Double.parseDouble(c[5]), Double.parseDouble(c[6])).hasZ(true);
                        p.layer = c[1]; o.r.points.add(p); break; }
                    case "L": {
                        Importer.Line l = new Importer.Line(); l.layer = c[1];
                        l.pts.add(new double[]{Double.parseDouble(c[4]), Double.parseDouble(c[5])}); l.pts.add(new double[]{Double.parseDouble(c[6]), Double.parseDouble(c[7])});
                        int[] cc = color(c[2], c[3], l.layer, layerColors); l.color = cc[0]; l.colorRgb = cc[1];
                        o.r.lines.add(l); break; }
                    case "W": {
                        Importer.Line l = new Importer.Line(); l.layer = c[1]; l.closed = "1".equals(c[4]);
                        int n = Integer.parseInt(c[5]);
                        for (int k = 0; k < n && 6 + 2 * k + 1 < c.length; k++) l.pts.add(new double[]{Double.parseDouble(c[6 + 2 * k]), Double.parseDouble(c[7 + 2 * k])});
                        int[] cc = color(c[2], c[3], l.layer, layerColors); l.color = cc[0]; l.colorRgb = cc[1];
                        if (l.pts.size() >= 2) o.r.lines.add(l); else o.r.skipped++;
                        break; }
                    case "W3": { // polyline with per-vertex Z; "nan" = vertex without an elevation
                        Importer.Line l = new Importer.Line(); l.layer = c[1]; l.closed = "1".equals(c[4]);
                        int n3 = Integer.parseInt(c[5]);
                        for (int k = 0; k < n3 && 6 + 3 * k + 2 < c.length; k++) {
                            double x = Double.parseDouble(c[6 + 3 * k]), y = Double.parseDouble(c[7 + 3 * k]);
                            if ("nan".equals(c[8 + 3 * k])) l.pts.add(new double[]{x, y}); else l.pts.add(new double[]{x, y, Double.parseDouble(c[8 + 3 * k])}); }
                        int[] cc = color(c[2], c[3], l.layer, layerColors); l.color = cc[0]; l.colorRgb = cc[1];
                        if (l.pts.size() >= 2) o.r.lines.add(l); else o.r.skipped++;
                        break; }
                    case "C": {
                        Importer.Line l = new Importer.Line(); l.layer = c[1]; l.closed = true; l.kind = "C"; l.param = Double.parseDouble(c[6]);
                        l.pts.add(new double[]{Double.parseDouble(c[4]), Double.parseDouble(c[5])});
                        int[] cc = color(c[2], c[3], l.layer, layerColors); l.color = cc[0]; l.colorRgb = cc[1];
                        o.r.lines.add(l); break; }
                    case "A": {   // center, radius, CCW degrees -> start / mid / end points
                        double cx = Double.parseDouble(c[4]), cy = Double.parseDouble(c[5]), rr = Double.parseDouble(c[6]);
                        double a0 = Double.parseDouble(c[7]), a1 = Double.parseDouble(c[8]); if (a1 <= a0) a1 += 360;
                        Importer.Line l = new Importer.Line(); l.layer = c[1]; l.kind = "A";
                        l.pts.add(new double[]{cx + rr * Math.cos(Math.toRadians(a0)), cy + rr * Math.sin(Math.toRadians(a0))});
                        double am = Math.toRadians(a0 + (a1 - a0) / 2);
                        l.pts.add(new double[]{cx + rr * Math.cos(am), cy + rr * Math.sin(am)});
                        l.pts.add(new double[]{cx + rr * Math.cos(Math.toRadians(a1)), cy + rr * Math.sin(Math.toRadians(a1))});
                        int[] cc = color(c[2], c[3], l.layer, layerColors); l.color = cc[0]; l.colorRgb = cc[1];
                        o.r.lines.add(l); break; }
                    case "G": {   // paper-space layout: name, paper width mm, paper height mm
                        if (c.length >= 4 && !c[1].equalsIgnoreCase("Model")) {
                            double w = 0, h = 0; try { w = Double.parseDouble(c[2].trim()); } catch (RuntimeException ignored) {}
                            try { h = Double.parseDouble(c[3].trim()); } catch (RuntimeException ignored) {}
                            o.r.layouts.add(new Importer.Layout(c[1], w, h)); }
                        break; }
                    case "T": {
                        if (c.length < 8 || c[7].trim().isEmpty()) break;
                        Importer.Txt t = new Importer.Txt(); t.layer = c[1]; t.e = Double.parseDouble(c[4]); t.n = Double.parseDouble(c[5]); t.h = Double.parseDouble(c[6]); t.text = c[7].trim();
                        int[] cc = color(c[2], c[3], t.layer, layerColors); t.color = cc[0]; t.colorRgb = cc[1];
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
