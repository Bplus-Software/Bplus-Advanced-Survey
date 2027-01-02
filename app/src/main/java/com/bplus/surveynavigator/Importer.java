// B+ GeoCAD Studio - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.*;

/** Parsers for CSV/TXT, KML and DXF. Pure Java so they can be unit tested. */
public final class Importer {
    public static final class Pt {
        public String name; public double e, n, z; public boolean hz; public String layer = ""; public String code = "";
        /** Row id in a SurPad .PD file this point came from, 0 otherwise (Jan 2). */
        public long pdId;
        boolean cadNameFromDrawingText;
        public Pt(String name, double e, double n, double z) { this.name = name; this.e = e; this.n = n; this.z = z; }
        public Pt hasZ(boolean v) { hz = v; return this; }
    }
    public static final class Line {
        public String layer; public List<double[]> pts = new ArrayList<>(); public boolean closed;
        /** Row id in a SurPad .PD file this shape came from, 0 otherwise (Jan 2). */
        public long pdId;
        // Source Placemark name; not a layer, CAD annotation, or generated ID.
        public String sourceName = "";
        // 1: outer of split polygon, 2: inner ring. Project stores these as separate outlines.
        public int sourceBoundary;
        public int color;    // ACI 1-255, 0 = Auto
        public int colorRgb; // 0xRRGGBB true color, 0 = none
        /** "" plain polyline; "C" circle (pts[0] center, param radius); "A" arc (start, on-arc, end); "R" revision cloud (param bulge). */
        public String kind = "";
        public double param;
        /** Entity linetype name (group 6); "" = ByLayer (approved Dec 9). */
        public String ltype = "";
        /** Entity lineweight mm*100 (group 370); 0 = ByLayer (approved Dec 9). */
        public int weight;
        /** Hatch (kind "H"; approved Dec 9): pts = the closed outer ring; islands = hole rings;
            defs = pattern definition lines, rows {angleDeg, baseX, baseY, offX, offY, ndash, dash...}
            in file units before the hatch scale. */
        public boolean hatchSolid; public String hatchPattern = ""; public double hatchAngle, hatchScale = 1;
        public List<List<double[]>> islands = new ArrayList<>();
        public List<double[]> hatchDefs = new ArrayList<>();
    }
    /** A block definition from the BLOCKS section (approved Dec 9): member lines relative to the base point. */
    public static final class Block {
        public String name; public double bx, by;
        public List<Line> lines = new ArrayList<>();
        public List<Ins> inserts = new ArrayList<>();   // nested inserts (approved Dec 9)
        /** true when member/insert coordinates are already relative to (bx,by) - DWG reader; DXF stores absolute. */
        public boolean baseRelative;
    }
    /** An INSERT: place block `name` at (x,y) with scale and CCW rotation in degrees (approved Dec 9). */
    public static final class Ins {
        public String name, layer; public double x, y, sx = 1, sy = 1, rot;
        /** MINSERT grid (approved Dec 9): columns/rows and spacings; a plain INSERT is 1x1 at 0 spacing. */
        public int nc = 1, nr = 1; public double cs, rs;
    }

    /** Layer style from the LAYER table (approved Dec 9): linetype name and lineweight. */
    public static final class LayerSt {
        public String ltype = "";
        public int weight;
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
        public Map<String, LayerSt> layerStyles = new HashMap<>();   // LAYER table linetypes and weights (approved Dec 9)
        public List<Block> blocks = new ArrayList<>();   // BLOCKS section definitions (approved Dec 9)
        public List<Ins> inserts = new ArrayList<>();    // INSERT placements (approved Dec 9)
        public boolean geographic;   // KML: values are lon/lat
        public int skipped;
        // Original-document association belongs to this parsed drawing, not to a global picker field.
        String originalUri = "";
        final List<KmzFeature> kmzFeatures = new ArrayList<>();
    }

    private static boolean isNum(String s) {
        try { return Double.isFinite(Double.parseDouble(s.trim())); } catch (Exception e) { return false; }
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
                    r.points.add(new Pt(String.valueOf(r.points.size() + 1), Double.parseDouble(c[0]), Double.parseDouble(c[1]), 0));
                } else if (c.length >= 3 && isNum(c[0]) && isNum(c[1]) && isNum(c[2])) {
                    r.points.add(new Pt(String.valueOf(r.points.size() + 1), Double.parseDouble(c[0]), Double.parseDouble(c[1]), Double.parseDouble(c[2])).hasZ(true));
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
                    r.points.add(new Pt(name == null || name.isEmpty() ? String.valueOf(idx) : name.trim(),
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
        boolean inEntities = false, inTables = false, inObjects = false, inBlocks = false;
        Block curBlock = null; boolean inBlkEnt = false;   // inside a BLOCK's entity list
        String layName = null, layMedia = ""; double layW = 0, layH = 0;   // OBJECTS > LAYOUT being read
        String type = null, layer = "0";
        Map<String, Double> g = new HashMap<>();
        Map<String, double[]> layerColors = new HashMap<>(); // LAYER name -> {aci or -1, rgb or -1}
        String lName = null; double l62 = -1, l420 = -1, l370 = -1; String l6 = null;
        String entLt = null; int entWt = 0; String polyLt = null; int polyWt = 0;
        String blkName = null; double blkX = 0, blkY = 0; String insName = null;
        List<String[]> hPairs = new ArrayList<>();   // raw group codes of the HATCH being read (approved Dec 9)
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
            if ("HATCH".equals(type) && !code.equals("0") && (inEntities || inBlkEnt)) hPairs.add(new String[]{code, val});
            if (code.equals("0")) {
                // flush previous entity
                if (inBlocks) {
                    if (type == null) { /* between records */ }
                    else if (type.equals("BLOCK")) {
                        if (curBlock != null) r.blocks.add(curBlock);
                        curBlock = new Block(); curBlock.name = blkName == null ? "" : blkName; curBlock.bx = blkX; curBlock.by = blkY; inBlkEnt = true;
                    } else if (type.equals("ENDBLK")) {
                        if (curBlock != null) { r.blocks.add(curBlock); curBlock = null; }
                        inBlkEnt = false;
                    }
                }
                if (!"HATCH".equals(type)) hPairs = new ArrayList<>();
                if ((inEntities || inBlkEnt) && type != null && !type.equals("BLOCK") && !type.equals("ENDBLK")) {
                    List<Line> sink = curBlock != null ? curBlock.lines : r.lines;
                    switch (type) {
                        case "POINT":
                            if (g.containsKey("10") && g.containsKey("20")) {
                                Pt p = new Pt("", g.get("10"), g.get("20"), g.getOrDefault("30", 0.0)); p.hz = g.containsKey("30"); p.layer = layer; pts.add(p);
                            }
                            break;
                        case "LINE":
                            if (g.containsKey("10") && g.containsKey("11")) {
                                Line l = new Line(); l.layer = layer; l.ltype = entLt == null ? "" : entLt; l.weight = entWt;
                                l.pts.add(g.containsKey("30") ? new double[]{g.get("10"), g.get("20"), g.get("30")} : new double[]{g.get("10"), g.get("20")});
                                l.pts.add(g.containsKey("31") ? new double[]{g.get("11"), g.get("21"), g.get("31")} : new double[]{g.get("11"), g.get("21")});
                                int[] cc = resolveColor(g, layer, layerColors); l.color = cc[0]; l.colorRgb = cc[1];
                                sink.add(l);
                            }
                            break;
                        case "LWPOLYLINE":
                            if (lw.size() >= 2) {
                                Line l = new Line(); l.layer = layer; l.closed = (flags & 1) == 1; l.ltype = entLt == null ? "" : entLt; l.weight = entWt;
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
                                sink.add(l);
                                lwb = new ArrayList<>();
                            }
                            break;
                        case "VERTEX":
                            if (poly != null && g.containsKey("10") && g.containsKey("20")) poly.pts.add(g.containsKey("30") ? new double[]{g.get("10"), g.get("20"), g.get("30")} : new double[]{g.get("10"), g.get("20")});
                            break;
                        case "SEQEND":
                            if (poly != null) {
                                if (!Double.isNaN(polyZ)) for (int k2 = 0; k2 < poly.pts.size(); k2++) { double[] v = poly.pts.get(k2); if (v.length < 3) poly.pts.set(k2, new double[]{v[0], v[1], polyZ}); }
                                if (poly62 != null) g.put("62", poly62); if (poly420 != null) g.put("420", poly420);
                                int[] cc = resolveColor(g, poly.layer, layerColors); poly.color = cc[0]; poly.colorRgb = cc[1];
                                poly.ltype = polyLt == null ? "" : polyLt; poly.weight = polyWt;
                                if (poly.pts.size() >= 2) sink.add(poly);
                            }
                            poly = null; poly62 = null; poly420 = null; polyLt = null; polyWt = 0;
                            break;
                        case "TEXT": case "MTEXT": case "ATTRIB":
                            if (textStr != null && g.containsKey("10")) { int[] cc = resolveColor(g, layer, layerColors); texts.add(new Object[]{g.get("10"), g.get("20"), textStr, layer, g.getOrDefault("40", 0.0), cc[0], cc[1]}); }
                            break;
                        case "CIRCLE":
                            if (g.containsKey("10") && g.containsKey("20") && g.containsKey("40") && g.get("40") > 0) {
                                Line l = new Line(); l.layer = layer; l.closed = true; l.kind = "C"; l.param = g.get("40"); l.ltype = entLt == null ? "" : entLt; l.weight = entWt;
                                l.pts.add(new double[]{g.get("10"), g.get("20")});
                                int[] cc = resolveColor(g, layer, layerColors); l.color = cc[0]; l.colorRgb = cc[1];
                                sink.add(l);
                            }
                            break;
                        case "ARC":
                            if (g.containsKey("10") && g.containsKey("20") && g.containsKey("40") && g.get("40") > 0 && g.containsKey("50") && g.containsKey("51")) {
                                double a0 = g.get("50"), a1 = g.get("51"); if (a1 <= a0) a1 += 360;
                                double cx2 = g.get("10"), cy2 = g.get("20"), rr = g.get("40");
                                Line l = new Line(); l.layer = layer; l.kind = "A"; l.ltype = entLt == null ? "" : entLt; l.weight = entWt;
                                l.pts.add(new double[]{cx2 + rr * Math.cos(Math.toRadians(a0)), cy2 + rr * Math.sin(Math.toRadians(a0))});
                                double am = Math.toRadians(a0 + (a1 - a0) / 2);
                                l.pts.add(new double[]{cx2 + rr * Math.cos(am), cy2 + rr * Math.sin(am)});
                                l.pts.add(new double[]{cx2 + rr * Math.cos(Math.toRadians(a1)), cy2 + rr * Math.sin(Math.toRadians(a1))});
                                int[] cc = resolveColor(g, layer, layerColors); l.color = cc[0]; l.colorRgb = cc[1];
                                sink.add(l);
                            }
                            break;
                        case "INSERT":
                            if (insName != null && g.containsKey("10")) {
                                Ins ins = new Ins(); ins.name = insName; ins.layer = layer;
                                ins.x = g.get("10"); ins.y = g.getOrDefault("20", 0.0);
                                ins.sx = g.getOrDefault("41", 1.0); ins.sy = g.getOrDefault("42", 1.0); ins.rot = g.getOrDefault("50", 0.0);
                                ins.nc = g.containsKey("70") ? Math.max(1, (int) (double) g.get("70")) : 1;
                                ins.nr = g.containsKey("71") ? Math.max(1, (int) (double) g.get("71")) : 1;
                                ins.cs = g.getOrDefault("44", 0.0); ins.rs = g.getOrDefault("45", 0.0);
                                (curBlock != null ? curBlock.inserts : r.inserts).add(ins);   // nested inserts resolve at render (approved Dec 9)
                            }
                            break;
                        case "HATCH":
                            parseHatch(hPairs, layer, layerColors, sink, r);
                            hPairs = new ArrayList<>();
                            break;
                        default: break;
                    }
                }
                if (inTables && "LAYER".equals(type) && lName != null) {
                    layerColors.put(lName, new double[]{l62, l420});
                    LayerSt ls = new LayerSt(); if (l6 != null) ls.ltype = l6; if (l370 > 0) ls.weight = (int) l370; r.layerStyles.put(lName, ls);
                    lName = null; l62 = l420 = l370 = -1; l6 = null;
                }
                if (inObjects && "LAYOUT".equals(type) && layName != null) {
                    Layout lo = new Layout(layName, layW, layH); lo.paperName = layMedia;
                    if (!lo.name.equalsIgnoreCase("Model")) r.layouts.add(lo);
                    layName = null; layMedia = ""; layW = layH = 0;
                }
                if (val.equals("SECTION")) { type = null; }
                else if (val.equals("ENDSEC")) { inEntities = false; inTables = false; inObjects = false; inBlocks = false; type = null; }
                else {
                    type = val;
                    if (type.equals("POLYLINE")) { poly = new Line(); poly.layer = "0"; }
                }
                g.clear(); lw = type != null && type.equals("LWPOLYLINE") ? new ArrayList<>() : lw; textStr = null; flags = 0; lwElev = Double.NaN; entLt = null; entWt = 0;
                if (!"BLOCK".equals(type)) { }   // BLOCK name/base persist for the record; others reset below
                if (!"BLOCK".equals(type) || !inBlocks) insName = null;
                if (type != null && type.equals("POLYLINE")) polyZ = Double.NaN;
                if (type != null && type.equals("LWPOLYLINE")) { lw = new ArrayList<>(); lwb = new ArrayList<>(); }
                if (type != null && type.equals("POLYLINE")) layer = "0";
                else if (!"VERTEX".equals(type) && !"SEQEND".equals(type)) layer = "0";
                continue;
            }
            if (code.equals("2") && val.equals("ENTITIES")) { inEntities = true; inObjects = false; inBlocks = false; continue; }
            if (code.equals("2") && val.equals("BLOCKS")) { inBlocks = true; inEntities = false; inObjects = false; continue; }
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
                else if (code.equals("6")) l6 = val;
                else if (code.equals("370")) { try { l370 = Double.parseDouble(val); } catch (Exception ignored) {} }
                continue;
            }
            if (inBlocks && "BLOCK".equals(type)) {
                if (code.equals("2")) blkName = val;
                else if (code.equals("10")) { try { blkX = Double.parseDouble(val); } catch (Exception ignored) {} }
                else if (code.equals("20")) { try { blkY = Double.parseDouble(val); } catch (Exception ignored) {} }
            }
            if ((!inEntities && !inBlkEnt) || type == null) continue;
            switch (code) {
                case "2": if ("INSERT".equals(type)) insName = val; break;
                case "8": layer = val; if (poly != null && "POLYLINE".equals(type)) poly.layer = val; break;
                case "6": if (poly != null && "POLYLINE".equals(type)) polyLt = val; else entLt = val; break;
                case "370": try { if (poly != null && "POLYLINE".equals(type)) polyWt = Integer.parseInt(val); else entWt = Integer.parseInt(val); } catch (Exception ignored) {} break;
                case "62": case "420":
                    try { double cv = Double.parseDouble(val); g.put(code, cv); if ("POLYLINE".equals(type)) { if (code.equals("62")) poly62 = cv; else poly420 = cv; } } catch (NumberFormatException ignored) {}
                    break;
                case "1": textStr = val; break;
                case "70": try { flags = Integer.parseInt(val); if (poly != null && "POLYLINE".equals(type)) poly.closed = (flags & 1) == 1; } catch (Exception ignored) {} break;
                case "42":
                    try { double v42 = Double.parseDouble(val); g.put("42", v42); if ("LWPOLYLINE".equals(type) && !lw.isEmpty()) { while (lwb.size() < lw.size() - 1) lwb.add(0.0); lwb.add(v42); } } catch (NumberFormatException ignored) {}
                    break;
                case "10": case "11": case "20": case "21": case "30": case "31": case "38": case "40": case "41": case "50": case "51":
                    try {
                        double d = Double.parseDouble(val);
                        if (!Double.isFinite(d)) { r.skipped++; break; }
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
        for (Pt p : pts) { idx++; p.name = String.valueOf(idx); r.points.add(p); }   // numeric fallback, no invented prefix (approved Dec 10)
        for (Object[] t : texts) {
            String c = clean((String) t[2]); if (c.isEmpty()) continue;
            Txt x = new Txt(); x.e = (Double) t[0]; x.n = (Double) t[1]; x.text = c; x.layer = (String) t[3]; x.h = (Double) t[4]; x.color = (Integer) t[5]; x.colorRgb = (Integer) t[6]; r.texts.add(x);
        }
        matchNames(r, nameRadius(r));
        return r;
    }

    /** Names points from nearby texts. Each text names at most one point and each point takes at most one text. Same layer first, then any layer; nearest wins; farther than radius never matches. Matched texts leave r.texts. Returns the number of named points. */

    /** DXF HATCH (approved Dec 9): boundary rings (first = outer, rest = islands) + pattern definition lines.
        Polyline paths use their vertices/bulges; edge paths tessellate line/arc/ellipse edges exactly and
        approximate splines by their control points. Pattern "double" flag adds the 90-degree copy. */
    static void parseHatch(List<String[]> hp, String layer, Map<String, double[]> layerColors, List<Line> sink, Result r) {
        Map<String, Double> g = new HashMap<>();
        for (String[] p : hp) if (p[0].matches("-?\\d+") && isNum(p[1])) g.put(p[0], Double.parseDouble(p[1]));   // last wins: fine for header codes
        String pattern = "SOLID"; boolean solid = false;
        for (String[] p : hp) if (p[0].equals("2")) { pattern = p[1]; break; }
        if (g.containsKey("70")) solid = g.get("70") != 0;
        Line l = new Line(); l.kind = "H"; l.layer = layer; l.closed = true;
        l.hatchSolid = solid; l.hatchPattern = pattern;
        l.hatchAngle = g.getOrDefault("52", 0.0); l.hatchScale = g.containsKey("41") && g.get("41") > 0 ? g.get("41") : 1.0;
        int[] cc = resolveColor(g, layer, layerColors); l.color = cc[0]; l.colorRgb = cc[1];
        List<List<double[]>> rings = new ArrayList<>();
        // Walk the boundary-path region (between the 91 count and the 75 style code).
        int i = 0, loops = -1;
        while (i < hp.size()) { if (hp.get(i)[0].equals("91")) { loops = (int) num(hp.get(i)[1]); i++; break; } i++; }
        for (int loop = 0; loop < Math.max(loops, 0) && i < hp.size(); loop++) {
            int flags = 0;
            while (i < hp.size() && !hp.get(i)[0].equals("92")) i++;
            if (i < hp.size()) { flags = (int) num(hp.get(i)[1]); i++; }
            List<double[]> ring = new ArrayList<>();
            if ((flags & 2) != 0) {   // polyline boundary
                int nv = -1; List<Double> bl = new ArrayList<>();
                while (i < hp.size() && !hp.get(i)[0].equals("93")) i++;
                if (i < hp.size()) { nv = (int) num(hp.get(i)[1]); i++; }
                for (int v = 0; v < nv && i + 1 < hp.size(); v++) {
                    double x = 0, y = 0; boolean ok = false;
                    while (i + 1 < hp.size() && !hp.get(i)[0].equals("10")) { if (hp.get(i)[0].equals("92") || hp.get(i)[0].equals("93") || hp.get(i)[0].equals("75")) break; i++; }
                    if (i + 1 < hp.size() && hp.get(i)[0].equals("10") && hp.get(i + 1)[0].equals("20")) { x = num(hp.get(i)[1]); y = num(hp.get(i + 1)[1]); i += 2; ok = true; }
                    if (!ok) break;
                    ring.add(new double[]{x, y});
                    if (i < hp.size() && hp.get(i)[0].equals("42")) { bl.add(num(hp.get(i)[1])); i++; } else bl.add(0.0);
                }
                // bulges: tessellate like LWPOLYLINE
                boolean anyB = false; for (double b : bl) if (b != 0) anyB = true;
                if (anyB && ring.size() >= 2) {
                    List<double[]> tess = new ArrayList<>();
                    int n2 = ring.size();
                    for (int k = 0; k < n2; k++) {
                        double bv = k < bl.size() ? bl.get(k) : 0;
                        if (bv == 0) { tess.add(ring.get(k)); continue; }
                        double[] nxt = ring.get((k + 1) % n2);
                        List<double[]> seg = DrawGeo.bulgeSeg(ring.get(k)[0], ring.get(k)[1], nxt[0], nxt[1], bv, 8);
                        for (int q = 0; q < seg.size(); q++) tess.add(seg.get(q));
                    }
                    ring = tess;
                }
            } else {   // edge boundary
                int ne = -1;
                while (i < hp.size() && !hp.get(i)[0].equals("93")) i++;
                if (i < hp.size()) { ne = (int) num(hp.get(i)[1]); i++; }
                for (int e = 0; e < ne && i < hp.size(); e++) {
                    while (i < hp.size() && !hp.get(i)[0].equals("72")) i++;
                    if (i >= hp.size()) break;
                    int et = (int) num(hp.get(i)[1]); i++;
                    Map<String, List<Double>> eg = new HashMap<>();
                    while (i < hp.size() && !hp.get(i)[0].equals("72") && !hp.get(i)[0].equals("92") && !hp.get(i)[0].equals("93") && !hp.get(i)[0].equals("97") && !hp.get(i)[0].equals("75")) {
                        if (isNum(hp.get(i)[1])) eg.computeIfAbsent(hp.get(i)[0], k -> new ArrayList<>()).add(num(hp.get(i)[1]));
                        i++;
                    }
                    if (et == 1 && eg.containsKey("10") && eg.containsKey("11")) {   // line edge
                        if (ring.isEmpty()) ring.add(new double[]{eg.get("10").get(0), eg.get("20").get(0)});
                        ring.add(new double[]{eg.get("11").get(0), eg.get("21").get(0)});
                    } else if (et == 2 && eg.containsKey("40") && eg.containsKey("50") && eg.containsKey("51")) {   // arc edge
                        double cx = eg.get("10").get(0), cy = eg.get("20").get(0), rr = eg.get("40").get(0);
                        double a0 = eg.get("50").get(0), a1 = eg.get("51").get(0); boolean ccw = !eg.containsKey("73") || eg.get("73").get(0) != 0;
                        if (ccw) { while (a1 <= a0) a1 += 360; } else { while (a1 >= a0) a1 -= 360; }
                        int steps = Math.max(2, (int) (Math.abs(a1 - a0) / 15) + 1);
                        for (int k = ring.isEmpty() ? 0 : 1; k <= steps; k++) { double a = Math.toRadians(a0 + (a1 - a0) * k / steps); ring.add(new double[]{cx + rr * Math.cos(a), cy + rr * Math.sin(a)}); }
                    } else if (et == 3 && eg.containsKey("11") && eg.containsKey("40")) {   // ellipse edge
                        double cx = eg.get("10").get(0), cy = eg.get("20").get(0), mx = eg.get("11").get(0), my = eg.get("21").get(0);
                        double mj = Math.hypot(mx, my), ratio = eg.get("40").get(0), rot = Math.atan2(my, mx);
                        double a0 = Math.toRadians(eg.getOrDefault("50", java.util.Collections.singletonList(0.0)).get(0)), a1 = Math.toRadians(eg.getOrDefault("51", java.util.Collections.singletonList(360.0)).get(0));
                        boolean ccw = !eg.containsKey("73") || eg.get("73").get(0) != 0;
                        if (ccw) { while (a1 <= a0) a1 += 2 * Math.PI; } else { while (a1 >= a0) a1 -= 2 * Math.PI; }
                        int steps = Math.max(2, (int) (Math.abs(a1 - a0) / (Math.PI / 12)) + 1);
                        for (int k = ring.isEmpty() ? 0 : 1; k <= steps; k++) { double a = a0 + (a1 - a0) * k / steps;
                            double ex2 = mj * Math.cos(a), ey2 = mj * ratio * Math.sin(a);
                            ring.add(new double[]{cx + ex2 * Math.cos(rot) - ey2 * Math.sin(rot), cy + ex2 * Math.sin(rot) + ey2 * Math.cos(rot)}); }
                    } else if (et == 4 && eg.containsKey("10")) {   // spline edge: control-point polyline (approximation, flagged)
                        List<Double> xs = eg.get("10"), ys = eg.get("20");
                        for (int k = 0; k < xs.size() && k < ys.size(); k++) ring.add(new double[]{xs.get(k), ys.get(k)});
                    }
                }
            }
            if (ring.size() >= 3) rings.add(ring);
        }
        if (rings.isEmpty()) { r.skipped++; return; }
        l.pts = rings.get(0);
        for (int k = 1; k < rings.size(); k++) l.islands.add(rings.get(k));
        // Pattern definition lines: 78 count after the style codes; each: 53 angle, 43/44 base, 45/46 offset, 79 dash count, 49 dashes.
        i = 0; int ndef = -1;
        while (i < hp.size()) { if (hp.get(i)[0].equals("78")) { ndef = (int) num(hp.get(i)[1]); i++; break; } i++; }
        for (int d = 0; d < ndef && i < hp.size(); d++) {
            Map<String, List<Double>> dg = new HashMap<>();
            while (i < hp.size() && !hp.get(i)[0].equals("53")) i++;
            if (i >= hp.size()) break;
            while (i < hp.size() && (d + 1 == ndef ? true : !hp.get(i)[0].equals("53") || dg.isEmpty())) {
                if (isNum(hp.get(i)[1])) dg.computeIfAbsent(hp.get(i)[0], k -> new ArrayList<>()).add(num(hp.get(i)[1]));
                i++;
                if (i < hp.size() && hp.get(i)[0].equals("53") && !dg.isEmpty()) break;
            }
            if (!dg.containsKey("53") || !dg.containsKey("45") || !dg.containsKey("46")) continue;
            double ang = dg.get("53").get(0), bx = dg.containsKey("43") ? dg.get("43").get(0) : 0, by = dg.containsKey("44") ? dg.get("44").get(0) : 0;
            double ox = dg.get("45").get(0), oy = dg.get("46").get(0);
            List<Double> dashes = dg.getOrDefault("49", new ArrayList<>());
            double[] row = new double[6 + dashes.size()];
            row[0] = ang; row[1] = bx; row[2] = by; row[3] = ox; row[4] = oy; row[5] = dashes.size();
            for (int q = 0; q < dashes.size(); q++) row[6 + q] = dashes.get(q);
            l.hatchDefs.add(row);
            if (g.containsKey("77") && g.get("77") != 0) {   // "double": same family rotated 90 degrees
                double[] r2 = row.clone(); r2[0] = ang + 90; l.hatchDefs.add(r2);
            }
        }
        sink.add(l);
    }

    private static double num(String s) { try { return Double.parseDouble(s.trim()); } catch (Exception e) { return 0; } }

    public static int matchNames(Result r, double radius) {
        java.util.List<double[]> pairs = new java.util.ArrayList<>(); // {layerRank, dist, pi, ti}
        for (int pi = 0; pi < r.points.size(); pi++) for (int ti = 0; ti < r.texts.size(); ti++) {
            Pt p = r.points.get(pi); Txt t = r.texts.get(ti);
            double d = Math.hypot(p.e - t.e, p.n - t.n);
            if (d <= radius) pairs.add(new double[]{(p.layer != null && p.layer.equals(t.layer)) ? 0 : 1, d, pi, ti});
        }
        pairs.sort((a, b) -> a[0] != b[0] ? Double.compare(a[0], b[0]) : Double.compare(a[1], b[1]));
        boolean[] pu = new boolean[r.points.size()], tu = new boolean[r.texts.size()]; int named = 0;
        for (double[] q : pairs) { int pi = (int) q[2], ti = (int) q[3]; if (pu[pi] || tu[ti]) continue; pu[pi] = tu[ti] = true; Pt point=r.points.get(pi); point.name=r.texts.get(ti).text; point.cadNameFromDrawingText=true; named++; }
        java.util.List<Txt> rest = new java.util.ArrayList<>();
        for (int ti = 0; ti < r.texts.size(); ti++) if (!tu[ti]) rest.add(r.texts.get(ti));
        r.texts = rest;
        return named;
    }

    /** max(1 m, 6 x median label height) in file units for projected files - the name label of a point can sit well off the mark (approved Dec 10); about 2 m in degrees when the numbers look like longitude/latitude. */
    public static double nameRadius(Result r) {
        double mx = 0; for (Pt p : r.points) mx = Math.max(mx, Math.max(Math.abs(p.e), Math.abs(p.n)));
        if (!r.points.isEmpty() && mx <= 360) return 0.00002;
        double base = 1.0;
        if (!r.texts.isEmpty()) {
            double[] h = new double[r.texts.size()]; int n = 0;
            for (Txt t : r.texts) if (t.h > 0) h[n++] = t.h;
            if (n > 0) { java.util.Arrays.sort(h, 0, n); base = Math.max(1.0, 6.0 * h[n / 2]); }
        }
        return base;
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
            r.points.add(new Pt(name == null ? String.valueOf(r.points.size() + 1) : name, e, n, hz ? z : 0).hasZ(hz));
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
