// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.*;

/** Parsers for CSV/TXT, KML and DXF. Pure Java so they can be unit tested. */
public final class Importer {
    public static final class Pt {
        public String name; public double e, n, z; public boolean hz; public String layer = ""; public String code = "";
        public Pt(String name, double e, double n, double z) { this.name = name; this.e = e; this.n = n; this.z = z; }
        public Pt hasZ(boolean v) { hz = v; return this; }
    }
    public static final class Line {
        public String layer; public List<double[]> pts = new ArrayList<>(); public boolean closed;
        public int color;    // ACI 1-255, 0 = Auto
        public int colorRgb; // 0xRRGGBB true color, 0 = none
        /** "" plain polyline; "C" circle (pts[0] center, param radius); "A" arc (start, on-arc, end); "R" revision cloud (param bulge). */
        public String kind = "";
        public double param;
    }
    /** Paper-space layout of an imported CAD file (name + paper size in mm). */
    public static final class Layout {
        public String name; public double paperW, paperH; public String paperName = "";
        public Layout(String name, double w, double h) { this.name = name; this.paperW = w; this.paperH = h; }
    }
    public static final class Txt {
        public String text, layer; public double e, n, h;
        public int color;    // ACI 1-255, 0 = Auto
        public int colorRgb; // 0xRRGGBB true color, 0 = none
    }
    public static final class Result {
        public List<Txt> texts = new ArrayList<>();
        public List<Pt> points = new ArrayList<>();
        public List<Line> lines = new ArrayList<>();
        public List<Layout> layouts = new ArrayList<>();   // paper-space layouts (Model excluded)
        public boolean geographic;   // KML: values are lon/lat
        public int skipped;
    }

    private static boolean isNum(String s) {
        try { Double.parseDouble(s.trim()); return true; } catch (Exception e) { return false; }
    }

    public static Result parseCsv(String text) {
        Result r = new Result();
        int idx = 0;
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (line.charAt(0) == '\uFEFF') line = line.substring(1);
            String[] c;
            if (line.contains(",")) c = line.split(",");
            else if (line.contains(";")) c = line.split(";");
            else if (line.contains("\t")) c = line.split("\t");
            else c = line.split("\\s+");
            for (int i = 0; i < c.length; i++) c[i] = c[i].trim().replace("\"", "");
            try {
                if (c.length >= 4 && isNum(c[1]) && isNum(c[2])) {
                    r.points.add(new Pt(c[0], Double.parseDouble(c[1]), Double.parseDouble(c[2]), isNum(c[3]) ? Double.parseDouble(c[3]) : 0).hasZ(isNum(c[3])));
                } else if (c.length == 3 && isNum(c[1]) && isNum(c[2])) {
                    r.points.add(new Pt(c[0], Double.parseDouble(c[1]), Double.parseDouble(c[2]), 0));
                } else if (c.length == 2 && isNum(c[0]) && isNum(c[1])) {
                    r.points.add(new Pt("P" + (r.points.size() + 1), Double.parseDouble(c[0]), Double.parseDouble(c[1]), 0));
                } else if (c.length >= 3 && isNum(c[0]) && isNum(c[1]) && isNum(c[2])) {
                    r.points.add(new Pt("P" + (r.points.size() + 1), Double.parseDouble(c[0]), Double.parseDouble(c[1]), Double.parseDouble(c[2])).hasZ(true));
                } else if (!r.points.isEmpty()) r.skipped++;   // header lines before data are not counted
            } catch (NumberFormatException ex) { r.skipped++; }
        }
        return r;
    }

    public static Result parseKml(String text) {
        Result r = new Result(); r.geographic = true;
        int pos = 0, idx = 0;
        while (true) {
            int pm = text.indexOf("<Placemark", pos);
            if (pm < 0) break;
            int end = text.indexOf("</Placemark>", pm);
            if (end < 0) break;
            String block = text.substring(pm, end);
            pos = end + 12;
            String name = tag(block, "name");
            String coords = tag(block, "coordinates");
            if (coords == null) continue;
            boolean isLine = block.contains("<LineString") || block.contains("<LinearRing") || block.contains("<Polygon");
            String[] toks = coords.trim().split("\\s+");
            if (isLine) {
                Line l = new Line(); l.layer = "KML"; l.closed = block.contains("<LinearRing") || block.contains("<Polygon");
                for (String t : toks) {
                    String[] p = t.split(",");
                    if (p.length >= 3 && isNum(p[0]) && isNum(p[1]) && isNum(p[2])) l.pts.add(new double[]{Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2])});
                    else if (p.length >= 2 && isNum(p[0]) && isNum(p[1])) l.pts.add(new double[]{Double.parseDouble(p[0]), Double.parseDouble(p[1])});
                }
                if (l.pts.size() >= 2) r.lines.add(l);
            } else {
                String[] p = toks[0].split(",");
                if (p.length >= 2 && isNum(p[0]) && isNum(p[1])) {
                    idx++; boolean hz = p.length > 2 && isNum(p[2]);
                    r.points.add(new Pt(name == null || name.isEmpty() ? "P" + idx : name.trim(),
                            Double.parseDouble(p[0]), Double.parseDouble(p[1]), hz ? Double.parseDouble(p[2]) : 0).hasZ(hz));
                }
            }
        }
        return r;
    }

    private static String tag(String s, String t) {
        int a = s.indexOf("<" + t + ">");
        if (a < 0) return null;
        int b = s.indexOf("</" + t + ">", a);
        if (b < 0) return null;
        String v = s.substring(a + t.length() + 2, b).trim();
        if (v.startsWith("<![CDATA[")) v = v.substring(9, v.length() - (v.endsWith("]]>") ? 3 : 0));
        return v;
    }

    /** Entity color resolution: explicit 62/420 wins; 62 = 0 (ByBlock) or 256 (ByLayer) falls to the LAYER table; a ByLayer chain landing on ACI 7 (the universal default) or an unknown layer stays Auto. */
    static int[] resolveColor(Map<String, Double> g, String layer, Map<String, double[]> layers) {
        int[] out = new int[2];
        if (g.containsKey("420")) { out[1] = ((int) (double) g.get("420")) & 0xFFFFFF; out[0] = Aci.nearest(out[1]); return out; }
        if (g.containsKey("62")) {
            int v = Math.abs((int) (double) g.get("62"));
            if (v != 0 && v != 256) { out[0] = v; return out; }
        }
        double[] lc = layer == null ? null : layers.get(layer);
        if (lc != null) {
            if (lc[1] >= 0) { out[1] = ((int) lc[1]) & 0xFFFFFF; out[0] = Aci.nearest(out[1]); }
            else if (lc[0] >= 0) { int v = Math.abs((int) lc[0]); if (v != 0 && v != 7 && v != 256) out[0] = v; }
        }
        return out;
    }

    /** ASCII DXF: POINT, LINE, LWPOLYLINE, POLYLINE/VERTEX and TEXT (to name nearby points). */
    public static Result parseDxf(String text) {
        Result r = new Result();
        String[] ln = text.split("\\r?\\n");
        if (ln.length < 4) return r;
        List<String[]> pairs = new ArrayList<>();
        for (int i = 0; i + 1 < ln.length; i += 2) pairs.add(new String[]{ln[i].trim(), ln[i + 1].trim()});
        boolean inEntities = false, inTables = false, inObjects = false;
        String layName = null, layMedia = ""; double layW = 0, layH = 0;   // OBJECTS > LAYOUT being read
        String type = null, layer = "0";
        Map<String, Double> g = new HashMap<>();
        Map<String, double[]> layerColors = new HashMap<>(); // LAYER name -> {aci or -1, rgb or -1}
        String lName = null; double l62 = -1, l420 = -1;
        List<double[]> lw = new ArrayList<>();
        List<Double> lwb = new ArrayList<>();   // LWPOLYLINE per-vertex bulges (group 42)
        String textStr = null; int flags = 0;
        Line poly = null; Double poly62 = null, poly420 = null;
        double lwElev = Double.NaN, polyZ = Double.NaN;   // LWPOLYLINE group 38 / POLYLINE group 30 elevation
        List<Object[]> texts = new ArrayList<>(); // {x,y,str}
        List<Pt> pts = new ArrayList<>();
        for (int i = 0; i <= pairs.size(); i++) {
            String code = i < pairs.size() ? pairs.get(i)[0] : "0";
            String val = i < pairs.size() ? pairs.get(i)[1] : "EOF";
            if (code.equals("0")) {
                // flush previous entity
                if (inEntities && type != null) {
                    switch (type) {
                        case "POINT":
                            if (g.containsKey("10") && g.containsKey("20")) {
                                Pt p = new Pt("", g.get("10"), g.get("20"), g.getOrDefault("30", 0.0)); p.hz = g.containsKey("30"); p.layer = layer; pts.add(p);
                            }
                            break;
                        case "LINE":
                            if (g.containsKey("10") && g.containsKey("11")) {
                                Line l = new Line(); l.layer = layer;
                                l.pts.add(g.containsKey("30") ? new double[]{g.get("10"), g.get("20"), g.get("30")} : new double[]{g.get("10"), g.get("20")});
                                l.pts.add(g.containsKey("31") ? new double[]{g.get("11"), g.get("21"), g.get("31")} : new double[]{g.get("11"), g.get("21")});
                                int[] cc = resolveColor(g, layer, layerColors); l.color = cc[0]; l.colorRgb = cc[1];
                                r.lines.add(l);
                            }
                            break;
                        case "LWPOLYLINE":
                            if (lw.size() >= 2) {
                                Line l = new Line(); l.layer = layer; l.closed = (flags & 1) == 1;
                                boolean anyB = false, allSameB = true; double b0 = 0;
                                for (int k = 0; k < lw.size(); k++) { double bv = k < lwb.size() ? lwb.get(k) : 0; if (bv != 0) anyB = true; if (k == 0) b0 = bv; else if (bv != b0) allSameB = false; }
                                if (anyB && allSameB && b0 > 0 && (flags & 1) == 1) { l.kind = "R"; l.param = b0; }   // equal outward bulges on a closed loop: a revision cloud
                                for (double[] v : lw) l.pts.add(Double.isNaN(lwElev) ? v : new double[]{v[0], v[1], lwElev});
                                if (anyB && !l.kind.equals("R")) {   // mixed bulges: tessellate the arcs into a plain polyline
                                    List<double[]> tess = new ArrayList<>();
                                    int n2 = l.pts.size(); int segs = l.closed ? n2 : n2 - 1;
                                    for (int k = 0; k < segs; k++) {
                                        double bv = k < lwb.size() ? lwb.get(k) : 0;
                                        List<double[]> seg = DrawGeo.bulgeSeg(l.pts.get(k)[0], l.pts.get(k)[1], l.pts.get((k + 1) % n2)[0], l.pts.get((k + 1) % n2)[1], bv, bv == 0 ? 1 : 6);
                                        for (int q = 0; q < seg.size() - 1; q++) tess.add(seg.get(q));
                                    }
                                    if (!l.closed) tess.add(l.pts.get(n2 - 1));
                                    l.pts = tess;
                                }
                                int[] cc = resolveColor(g, layer, layerColors); l.color = cc[0]; l.colorRgb = cc[1];
                                r.lines.add(l);
                                lwb = new ArrayList<>();
                            }
                            break;
                        case "VERTEX":
                            if (poly != null && g.containsKey("10")) poly.pts.add(g.containsKey("30") ? new double[]{g.get("10"), g.get("20"), g.get("30")} : new double[]{g.get("10"), g.get("20")});
                            break;
                        case "SEQEND":
                            if (poly != null) {
                                if (!Double.isNaN(polyZ)) for (int k2 = 0; k2 < poly.pts.size(); k2++) { double[] v = poly.pts.get(k2); if (v.length < 3) poly.pts.set(k2, new double[]{v[0], v[1], polyZ}); }
                                if (poly62 != null) g.put("62", poly62); if (poly420 != null) g.put("420", poly420);
                                int[] cc = resolveColor(g, poly.layer, layerColors); poly.color = cc[0]; poly.colorRgb = cc[1];
                                if (poly.pts.size() >= 2) r.lines.add(poly);
                            }
                            poly = null; poly62 = null; poly420 = null;
                            break;
                        case "TEXT": case "MTEXT":
                            if (textStr != null && g.containsKey("10")) { int[] cc = resolveColor(g, layer, layerColors); texts.add(new Object[]{g.get("10"), g.get("20"), textStr, layer, g.getOrDefault("40", 0.0), cc[0], cc[1]}); }
                            break;
                        case "CIRCLE":
                            if (g.containsKey("10") && g.containsKey("20") && g.containsKey("40") && g.get("40") > 0) {
                                Line l = new Line(); l.layer = layer; l.closed = true; l.kind = "C"; l.param = g.get("40");
                                l.pts.add(new double[]{g.get("10"), g.get("20")});
                                int[] cc = resolveColor(g, layer, layerColors); l.color = cc[0]; l.colorRgb = cc[1];
                                r.lines.add(l);
                            }
                            break;
                        case "ARC":
                            if (g.containsKey("10") && g.containsKey("20") && g.containsKey("40") && g.get("40") > 0 && g.containsKey("50") && g.containsKey("51")) {
                                double a0 = g.get("50"), a1 = g.get("51"); if (a1 <= a0) a1 += 360;
                                double cx2 = g.get("10"), cy2 = g.get("20"), rr = g.get("40");
                                Line l = new Line(); l.layer = layer; l.kind = "A";
                                l.pts.add(new double[]{cx2 + rr * Math.cos(Math.toRadians(a0)), cy2 + rr * Math.sin(Math.toRadians(a0))});
                                double am = Math.toRadians(a0 + (a1 - a0) / 2);
                                l.pts.add(new double[]{cx2 + rr * Math.cos(am), cy2 + rr * Math.sin(am)});
                                l.pts.add(new double[]{cx2 + rr * Math.cos(Math.toRadians(a1)), cy2 + rr * Math.sin(Math.toRadians(a1))});
                                int[] cc = resolveColor(g, layer, layerColors); l.color = cc[0]; l.colorRgb = cc[1];
                                r.lines.add(l);
                            }
                            break;
                        default: break;
                    }
                }
                if (inTables && "LAYER".equals(type) && lName != null) { layerColors.put(lName, new double[]{l62, l420}); lName = null; l62 = l420 = -1; }
                if (inObjects && "LAYOUT".equals(type) && layName != null) {
                    Layout lo = new Layout(layName, layW, layH); lo.paperName = layMedia;
                    if (!lo.name.equalsIgnoreCase("Model")) r.layouts.add(lo);
                    layName = null; layMedia = ""; layW = layH = 0;
                }
                if (val.equals("SECTION")) { type = null; }
                else if (val.equals("ENDSEC")) { inEntities = false; inTables = false; inObjects = false; type = null; }
                else {
                    type = val;
                    if (type.equals("POLYLINE")) { poly = new Line(); poly.layer = "0"; }
                }
                g.clear(); lw = type != null && type.equals("LWPOLYLINE") ? new ArrayList<>() : lw; textStr = null; flags = 0; lwElev = Double.NaN;
                if (type != null && type.equals("POLYLINE")) polyZ = Double.NaN;
                if (type != null && type.equals("LWPOLYLINE")) { lw = new ArrayList<>(); lwb = new ArrayList<>(); }
                if (type != null && type.equals("POLYLINE")) layer = "0";
                else if (!"VERTEX".equals(type) && !"SEQEND".equals(type)) layer = "0";
                continue;
            }
            if (code.equals("2") && val.equals("ENTITIES")) { inEntities = true; inObjects = false; continue; }
            if (code.equals("2") && val.equals("TABLES")) { inTables = true; continue; }
            if (code.equals("2") && val.equals("OBJECTS")) { inObjects = true; inEntities = false; continue; }
            if (inObjects) {
                if ("LAYOUT".equals(type)) {
                    if (code.equals("1")) layName = val;
                    else if (code.equals("4")) layMedia = val;
                    else if (code.equals("44")) { try { layW = Double.parseDouble(val); } catch (NumberFormatException ignored) {} }
                    else if (code.equals("45")) { try { layH = Double.parseDouble(val); } catch (NumberFormatException ignored) {} }
                }
                continue;
            }
            if (inTables && "LAYER".equals(type)) {
                if (code.equals("2")) lName = val;
                else if (code.equals("62")) { try { l62 = Double.parseDouble(val); } catch (Exception ignored) {} }
                else if (code.equals("420")) { try { l420 = Double.parseDouble(val); } catch (Exception ignored) {} }
                continue;
            }
            if (!inEntities || type == null) continue;
            switch (code) {
                case "8": layer = val; if (poly != null && "POLYLINE".equals(type)) poly.layer = val; break;
                case "62": case "420":
                    try { double cv = Double.parseDouble(val); g.put(code, cv); if ("POLYLINE".equals(type)) { if (code.equals("62")) poly62 = cv; else poly420 = cv; } } catch (NumberFormatException ignored) {}
                    break;
                case "1": textStr = val; break;
                case "70": try { flags = Integer.parseInt(val); if (poly != null && "POLYLINE".equals(type)) poly.closed = (flags & 1) == 1; } catch (Exception ignored) {} break;
                case "42":
                    try { if ("LWPOLYLINE".equals(type) && !lw.isEmpty()) { while (lwb.size() < lw.size() - 1) lwb.add(0.0); lwb.add(Double.parseDouble(val)); } } catch (NumberFormatException ignored) {}
                    break;
                case "10": case "11": case "20": case "21": case "30": case "31": case "38": case "40": case "50": case "51":
                    try {
                        double d = Double.parseDouble(val);
                        if ("LWPOLYLINE".equals(type)) {
                            if (code.equals("40") || code.equals("50") || code.equals("51")) { }
                            else if (code.equals("38")) lwElev = d == 0 ? Double.NaN : d;   // 0 is the "no elevation" default, not a surveyed Z
                            else if (code.equals("10")) lw.add(new double[]{d, 0});
                            else if (code.equals("20") && !lw.isEmpty()) lw.get(lw.size() - 1)[1] = d;
                        } else if ("POLYLINE".equals(type) && code.equals("30")) polyZ = d == 0 ? Double.NaN : d;   // header elevation 0 = default, not a real Z
                        else g.put(code, d);
                    } catch (NumberFormatException ex) { r.skipped++; }
                    break;
                default: break;
            }
        }
        int idx = 0;
        for (Pt p : pts) { idx++; p.name = "P" + idx; r.points.add(p); }
        for (Object[] t : texts) {
            String c = clean((String) t[2]); if (c.isEmpty()) continue;
            Txt x = new Txt(); x.e = (Double) t[0]; x.n = (Double) t[1]; x.text = c; x.layer = (String) t[3]; x.h = (Double) t[4]; x.color = (Integer) t[5]; x.colorRgb = (Integer) t[6]; r.texts.add(x);
        }
        matchNames(r, nameRadius(r));
        return r;
    }

    /** Names points from nearby texts. Each text names at most one point and each point takes at most one text. Same layer first, then any layer; nearest wins; farther than radius never matches. Matched texts leave r.texts. Returns the number of named points. */
    public static int matchNames(Result r, double radius) {
        java.util.List<double[]> pairs = new java.util.ArrayList<>(); // {layerRank, dist, pi, ti}
        for (int pi = 0; pi < r.points.size(); pi++) for (int ti = 0; ti < r.texts.size(); ti++) {
            Pt p = r.points.get(pi); Txt t = r.texts.get(ti);
            double d = Math.hypot(p.e - t.e, p.n - t.n);
            if (d <= radius) pairs.add(new double[]{(p.layer != null && p.layer.equals(t.layer)) ? 0 : 1, d, pi, ti});
        }
        pairs.sort((a, b) -> a[0] != b[0] ? Double.compare(a[0], b[0]) : Double.compare(a[1], b[1]));
        boolean[] pu = new boolean[r.points.size()], tu = new boolean[r.texts.size()]; int named = 0;
        for (double[] q : pairs) { int pi = (int) q[2], ti = (int) q[3]; if (pu[pi] || tu[ti]) continue; pu[pi] = tu[ti] = true; r.points.get(pi).name = r.texts.get(ti).text; named++; }
        java.util.List<Txt> rest = new java.util.ArrayList<>();
        for (int ti = 0; ti < r.texts.size(); ti++) if (!tu[ti]) rest.add(r.texts.get(ti));
        r.texts = rest;
        return named;
    }

    /** 1 m (file unit) for projected files; about 1 m in degrees when the numbers look like longitude/latitude. */
    public static double nameRadius(Result r) {
        double mx = 0; for (Pt p : r.points) mx = Math.max(mx, Math.max(Math.abs(p.e), Math.abs(p.n)));
        return (!r.points.isEmpty() && mx <= 360) ? 0.00002 : 1.0;
    }

    /** Multiplies all coordinates (and heights, text sizes) by f. Used for the feet to metres choice. */
    public static void scale(Result r, double f) {
        if (f == 1.0) return;
        for (Pt p : r.points) { p.e *= f; p.n *= f; p.z *= f; }
        for (Line l : r.lines) { for (double[] d : l.pts) { d[0] *= f; d[1] *= f; if (d.length > 2) d[2] *= f; } if ("C".equals(l.kind)) l.param *= f; }
        for (Txt t : r.texts) { t.e *= f; t.n *= f; t.h *= f; }
    }

    private static String clean(String s) { return s.replaceAll("\\\\P|\\\\[A-Za-z0-9.]+;", " ").trim(); }

    public static boolean looksBinaryDxf(byte[] head) {
        String s = new String(head, 0, Math.min(head.length, 22), java.nio.charset.StandardCharsets.ISO_8859_1);
        return s.startsWith("AutoCAD Binary DXF");
    }


    /** True when the text looks like Leica GSI (words like 11000+00000001 or *11000+...). */
    public static boolean looksLikeGsi(String text) {
        for (String raw : text.split("\\r?\\n")) {
            String l = raw.trim();
            if (l.isEmpty()) continue;
            String[] w = l.split("\\s+");
            if (w.length < 2) return false;
            String f = w[0].startsWith("*") ? w[0].substring(1) : w[0];
            return f.matches("[0-9]{4}[-+][0-9.]+") || f.matches("[0-9]{2}[0-9A-Za-z]{2}[-+][0-9.]+");
        }
        return false;
    }

    /** True when the text looks like SDR (00NM / 08NM records). */
    public static boolean looksLikeSdr(String text) {
        for (String raw : text.split("\\r?\\n")) {
            String l = raw.trim();
            if (l.isEmpty()) continue;
            return l.startsWith("00NM") || l.startsWith("08NM") || l.startsWith("06NM") || l.startsWith("01NM");
        }
        return false;
    }

    private static double gsiVal(String w) {
        try {
            int i = w.indexOf('+'); if (i < 0) i = w.indexOf('-');
            if (i < 0) return Double.NaN;
            String d = w.substring(i + 1);
            double v = Double.parseDouble(d) * (w.charAt(i) == '-' ? -1 : 1);
            // GSI distances are usually integer millimetres (or 0.1 mm); a decimal point means metres
            if (d.indexOf('.') < 0 && Math.abs(v) >= 100000) v /= 1000.0;
            return v;
        } catch (Exception e) { return Double.NaN; }
    }

    /** Leica GSI (8 or 16): word index 11 point number, 81 easting, 82 northing, 83 height. */
    public static Result parseGsi(String text) {
        Result r = new Result();
        for (String raw : text.split("\\r?\\n")) {
            String l = raw.trim();
            if (l.isEmpty()) continue;
            String name = null; double e = Double.NaN, n = Double.NaN, z = 0; boolean hz = false;
            for (String w0 : l.split("\\s+")) {
                String w = w0.startsWith("*") ? w0.substring(1) : w0;
                if (w.length() < 6) continue;
                String wi = w.substring(0, 2);
                if (wi.equals("11")) { double v = gsiVal(w); if (!Double.isNaN(v)) name = String.valueOf((long) v); }
                else if (wi.equals("81")) e = gsiVal(w);
                else if (wi.equals("82")) n = gsiVal(w);
                else if (wi.equals("83")) { z = gsiVal(w); hz = true; }
            }
            if (Double.isNaN(e) || Double.isNaN(n)) { r.skipped++; continue; }
            r.points.add(new Pt(name == null ? "P" + (r.points.size() + 1) : name, e, n, hz ? z : 0).hasZ(hz));
        }
        return r;
    }

    /** SDR33: 08NM point records, 16-character fields in N, E, Z order (whitespace-separated files also work). */
    public static Result parseSdr(String text) {
        Result r = new Result();
        for (String raw : text.split("\\r?\\n")) {
            String l = raw.replace("\\r", "");
            if (l.trim().isEmpty()) continue;
            if (!l.startsWith("08")) continue;
            String name = null; double n = Double.NaN, e = Double.NaN, z = 0;
            String code = "";
            if (l.length() >= 68 && l.startsWith("08NM")) {
                name = l.substring(4, 20).trim();
                try { n = Double.parseDouble(l.substring(20, 36).trim()); } catch (Exception ex) { }
                try { e = Double.parseDouble(l.substring(36, 52).trim()); } catch (Exception ex) { }
                try { z = Double.parseDouble(l.substring(52, 68).trim()); } catch (Exception ex) { }
                if (l.length() > 68) code = l.substring(68).trim();
            } else {
                String[] c = l.trim().split("\\s+");
                // 08NM id N E Z [code]  (id may be stuck to the record code)
                if (c.length >= 5) {
                    name = c[1];
                    try { n = Double.parseDouble(c[2]); e = Double.parseDouble(c[3]); z = Double.parseDouble(c[4]); } catch (Exception ex) { }
                    if (c.length >= 6) code = c[5];
                }
            }
            if (name == null || name.isEmpty() || Double.isNaN(e) || Double.isNaN(n)) { if (l.startsWith("08")) r.skipped++; continue; }
            Pt pt = new Pt(name, e, n, z); pt.hz = true; pt.code = code; r.points.add(pt);
        }
        return r;
    }

    public static boolean looksLikeDwg(byte[] head) {
        return head.length > 6 && head[0] == 'A' && head[1] == 'C' && head[2] == '1';
    }
}
