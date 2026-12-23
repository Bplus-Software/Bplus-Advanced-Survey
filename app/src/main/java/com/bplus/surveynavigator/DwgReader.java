// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.io.File;
import java.nio.charset.StandardCharsets;

/** Turns the native reader's text into an Importer.Result. Pure Java so it can be unit tested. */
public final class DwgReader {
    public static final class Out { public Importer.Result r = new Importer.Result(); public int version = -1, error = 0; public int pointCount, lineCount, namedCount, skippedObjects; }
    /** Minimum radius (file units) inside which a TEXT/ATTRIB names a point; the effective radius is Importer.nameRadius (this, or 6 x median label height when labels are taller). */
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

    /** Survey stores paths as vertices. Insert samples between original vertices without moving or duplicating them. */
    private static java.util.List<double[]> curvePath(java.util.List<double[]> p, double[] bulge, boolean closed) {
        int n = p.size(), segs = closed ? n : n - 1;
        java.util.List<double[]> out = new java.util.ArrayList<>();
        for (int k = 0; k < segs; k++) {
            double[] a = p.get(k), b = p.get((k + 1) % n); out.add(a);
            double d = Math.hypot(b[0] - a[0], b[1] - a[1]), bv = bulge[k], av = Math.abs(bv);
            if (av < 1e-10 || d <= 1e-10) continue;
            double sweep = 4 * Math.atan(av), radius = (d / 4) * (av + 1 / av);
            if (!Double.isFinite(radius) || radius <= 0) continue;
            // Target at most 5 degrees and 0.005 drawing-unit chord error. Limit expansion of large paths.
            double angle = Math.min(Math.PI / 36, 4 * Math.asin(Math.sqrt(Math.min(1, 0.005 / (2 * radius)))));
            int maxSteps = Math.max(2, Math.min(512, 100_000 / segs));
            int steps = Math.max(2, Math.min(maxSteps, (int)Math.ceil(sweep / angle)));
            java.util.List<double[]> seg = DrawGeo.bulgeSeg(a[0], a[1], b[0], b[1], bv, steps);
            for (int q = 1; q < seg.size() - 1; q++) {
                double[] xy = seg.get(q);
                if (Double.isFinite(xy[0]) && Double.isFinite(xy[1])) out.add(a.length == 3 ? new double[]{xy[0],xy[1],a[2]} : xy);
            }
        }
        if (!closed) out.add(p.get(n - 1));
        return out;
    }

    public static Out parse(String text) {
        Out o = new Out();
        java.util.Map<String, int[]> layerColors = new java.util.HashMap<>(); // LAYER name -> {aci, rgb}
        Importer.Block curBlock = null;   // between "B" and "b" records (approved Dec 9)
        java.util.List<Importer.Line> sink = null;   // curBlock.lines inside a block, o.r.lines outside (set per record below)
        Importer.Line curHatch = null;    // between "F" and the next non-hatch record (approved Dec 9)
        for (String ln : text.split("\n")) {
            String[] c = ln.split("\t", -1);
            if (c.length < 2 && !"b".equals(c[0])) continue;   // "b" (block close) is a single-field record
            sink = curBlock != null ? curBlock.lines : o.r.lines;
            try {
                switch (c[0]) {
                    case "V": o.version = Integer.parseInt(c[1].trim()); break;
                    case "S": o.skippedObjects = Integer.parseInt(c[1].trim()); break;
                    case "E": o.error = Integer.parseInt(c[1].trim()); break;
                    case "B": {   // block definition opens: "B name baseX baseY"
                        curBlock = new Importer.Block(); curBlock.name = c[1];
                        curBlock.bx = Double.parseDouble(c[2].trim()); curBlock.by = Double.parseDouble(c[3].trim());
                        curBlock.baseRelative = true;   // the C emitter already subtracts the base point
                        curHatch = null; break; }
                    case "b":   // block definition closes
                        if (curBlock != null) { o.r.blocks.add(curBlock); curBlock = null; }
                        curHatch = null; break;
                    case "I": {   // insert: "I layer aci rgb name x y sx sy rotDeg ncols nrows colspacing rowspacing"
                        if (c.length < 10) break;
                        Importer.Ins ins = new Importer.Ins(); ins.name = c[4]; ins.layer = c[1];
                        ins.x = Double.parseDouble(c[5]); ins.y = Double.parseDouble(c[6]);
                        ins.sx = Double.parseDouble(c[7]); ins.sy = Double.parseDouble(c[8]); ins.rot = Double.parseDouble(c[9]);
                        if (c.length >= 14) { ins.nc = Math.max(1, Integer.parseInt(c[10].trim())); ins.nr = Math.max(1, Integer.parseInt(c[11].trim()));
                            ins.cs = Double.parseDouble(c[12]); ins.rs = Double.parseDouble(c[13]); }
                        (curBlock != null ? curBlock.inserts : o.r.inserts).add(ins);
                        curHatch = null; break; }
                    case "F": {   // hatch header: "F layer aci rgb solid pattern angleDeg scale"
                        if (c.length < 8) break;
                        Importer.Line l = new Importer.Line(); l.kind = "H"; l.layer = c[1]; l.closed = true;
                        l.hatchSolid = "1".equals(c[4]); l.hatchPattern = c[5];
                        l.hatchAngle = Double.parseDouble(c[6]); l.hatchScale = Double.parseDouble(c[7]);
                        int[] cc = color(c[2], c[3], l.layer, layerColors); l.color = cc[0]; l.colorRgb = cc[1];
                        (curBlock != null ? curBlock.lines : o.r.lines).add(l);
                        curHatch = l; break; }
                    case "h": {   // hatch boundary ring: "h n x y ..."
                        if (curHatch == null || c.length < 2) break;
                        int n = Integer.parseInt(c[1].trim());
                        java.util.List<double[]> ring = new java.util.ArrayList<>();
                        for (int k = 0; k < n && 2 + 2 * k + 1 < c.length; k++) ring.add(new double[]{Double.parseDouble(c[2 + 2 * k]), Double.parseDouble(c[3 + 2 * k])});
                        if (ring.size() >= 3) { if (curHatch.pts.isEmpty()) curHatch.pts = ring; else curHatch.islands.add(ring); }
                        break; }
                    case "d": {   // hatch pattern definition line: "d angleDeg baseX baseY offX offY k dash..."
                        if (curHatch == null || c.length < 7) break;
                        int k = Integer.parseInt(c[6].trim());
                        double[] row = new double[6 + Math.max(k, 0)];
                        for (int q2 = 0; q2 < 5; q2++) row[q2] = Double.parseDouble(c[1 + q2].trim());
                        row[5] = k;
                        for (int q2 = 0; q2 < k && 7 + q2 < c.length; q2++) row[6 + q2] = Double.parseDouble(c[7 + q2]);
                        curHatch.hatchDefs.add(row); break; }
                    case "Y": if (c.length >= 4) { int aci; long rgb; try { aci = Integer.parseInt(c[2].trim()); } catch (RuntimeException e) { aci = 7; }
                        try { rgb = Long.parseLong(c[3].trim()) & 0xFFFFFF; } catch (RuntimeException e) { rgb = 0; }
                        layerColors.put(c[1], new int[]{aci, (int) rgb}); } break;
                    case "P": {
                        Importer.Pt p = new Importer.Pt(String.valueOf(o.r.points.size() + 1), Double.parseDouble(c[4]), Double.parseDouble(c[5]), Double.parseDouble(c[6])).hasZ(true);
                        p.layer = c[1]; o.r.points.add(p); break; }
                    case "L": {
                        Importer.Line l = new Importer.Line(); l.layer = c[1];
                        l.pts.add(new double[]{Double.parseDouble(c[4]), Double.parseDouble(c[5])}); l.pts.add(new double[]{Double.parseDouble(c[6]), Double.parseDouble(c[7])});
                        int[] cc = color(c[2], c[3], l.layer, layerColors); l.color = cc[0]; l.colorRgb = cc[1];
                        sink.add(l); break; }
                    case "W": {
                        Importer.Line l = new Importer.Line(); l.layer = c[1]; l.closed = "1".equals(c[4]);
                        int n = Integer.parseInt(c[5]);
                        for (int k = 0; k < n && 6 + 2 * k + 1 < c.length; k++) l.pts.add(new double[]{Double.parseDouble(c[6 + 2 * k]), Double.parseDouble(c[7 + 2 * k])});
                        int[] cc = color(c[2], c[3], l.layer, layerColors); l.color = cc[0]; l.colorRgb = cc[1];
                        if (l.pts.size() >= 2) sink.add(l); else o.r.skipped++;
                        break; }
                    case "WB": { // curve per start vertex; zero elevation follows the flat-polyline rule
                        Importer.Line l = new Importer.Line(); l.layer = c[1]; l.closed = "1".equals(c[4]);
                        int n = Integer.parseInt(c[5]); double z = Double.parseDouble(c[6]);
                        if (n < 2 || n != (c.length - 7) / 3 || (c.length - 7) % 3 != 0 || !Double.isFinite(z)) throw new IllegalArgumentException("Malformed curved polyline");
                        double[] b = new double[n];
                        for (int k = 0; k < n; k++) {
                            double x = Double.parseDouble(c[7 + 3 * k]), y = Double.parseDouble(c[8 + 3 * k]);
                            b[k] = Double.parseDouble(c[9 + 3 * k]);
                            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(b[k])) throw new IllegalArgumentException("Invalid curved vertex");
                            l.pts.add(z == 0 ? new double[]{x,y} : new double[]{x,y,z});
                        }
                        l.pts = curvePath(l.pts, b, l.closed);
                        int[] cc = color(c[2], c[3], l.layer, layerColors); l.color = cc[0]; l.colorRgb = cc[1];
                        sink.add(l); break; }
                    case "W3": { // polyline with per-vertex Z; "nan" = vertex without an elevation
                        Importer.Line l = new Importer.Line(); l.layer = c[1]; l.closed = "1".equals(c[4]);
                        int n3 = Integer.parseInt(c[5]);
                        for (int k = 0; k < n3 && 6 + 3 * k + 2 < c.length; k++) {
                            double x = Double.parseDouble(c[6 + 3 * k]), y = Double.parseDouble(c[7 + 3 * k]);
                            if ("nan".equals(c[8 + 3 * k])) l.pts.add(new double[]{x, y}); else l.pts.add(new double[]{x, y, Double.parseDouble(c[8 + 3 * k])}); }
                        int[] cc = color(c[2], c[3], l.layer, layerColors); l.color = cc[0]; l.colorRgb = cc[1];
                        if (l.pts.size() >= 2) sink.add(l); else o.r.skipped++;
                        break; }
                    case "C": {
                        Importer.Line l = new Importer.Line(); l.layer = c[1]; l.closed = true; l.kind = "C"; l.param = Double.parseDouble(c[6]);
                        l.pts.add(new double[]{Double.parseDouble(c[4]), Double.parseDouble(c[5])});
                        int[] cc = color(c[2], c[3], l.layer, layerColors); l.color = cc[0]; l.colorRgb = cc[1];
                        sink.add(l); break; }
                    case "A": {   // center, radius, CCW degrees -> start / mid / end points
                        double cx = Double.parseDouble(c[4]), cy = Double.parseDouble(c[5]), rr = Double.parseDouble(c[6]);
                        double a0 = Double.parseDouble(c[7]), a1 = Double.parseDouble(c[8]); if (a1 <= a0) a1 += 360;
                        Importer.Line l = new Importer.Line(); l.layer = c[1]; l.kind = "A";
                        l.pts.add(new double[]{cx + rr * Math.cos(Math.toRadians(a0)), cy + rr * Math.sin(Math.toRadians(a0))});
                        double am = Math.toRadians(a0 + (a1 - a0) / 2);
                        l.pts.add(new double[]{cx + rr * Math.cos(am), cy + rr * Math.sin(am)});
                        l.pts.add(new double[]{cx + rr * Math.cos(Math.toRadians(a1)), cy + rr * Math.sin(Math.toRadians(a1))});
                        int[] cc = color(c[2], c[3], l.layer, layerColors); l.color = cc[0]; l.colorRgb = cc[1];
                        sink.add(l); break; }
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
        o.namedCount = matchNames(o.r, Importer.nameRadius(o.r));   // max(1 m, 6 x median label height), approved Dec 10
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
