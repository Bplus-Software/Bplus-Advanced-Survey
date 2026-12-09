// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.ArrayList;
import java.util.List;

/** Delimited text (txt, csv) to points with a user-chosen column mapping. Pure Java. */
public final class PointsImport {
    public static final int IGNORE = 0, NAME = 1, EAST = 2, NORTH = 3, HEIGHT = 4, CODE = 5;
    public static final double FOOT = 0.3048;   // international foot, metres

    public final List<String[]> rows = new ArrayList<>();
    public String delimiter = ",";   // "," ";" "\t" " "
    public boolean header;
    public int[] roles = new int[0];
    public int cols;

    public static String detectDelimiter(String text) {
        int c = 0, s = 0, t = 0;
        int lines = 0;
        for (String l : text.split("\\r?\\n")) {
            if (l.trim().isEmpty() || l.startsWith("#")) continue;
            if (l.indexOf(',') >= 0) c++;
            if (l.indexOf(';') >= 0) s++;
            if (l.indexOf('\t') >= 0) t++;
            if (++lines >= 20) break;
        }
        if (c >= s && c >= t && c > 0) return ",";
        if (s >= t && s > 0) return ";";
        if (t > 0) return "\t";
        return " ";
    }

    public static PointsImport parse(String text, String delimiter) {
        PointsImport p = new PointsImport();
        p.delimiter = delimiter;
        if (text.length() > 0 && text.charAt(0) == '\uFEFF') text = text.substring(1);
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] c = " ".equals(delimiter) ? line.split("\\s+") : line.split(java.util.regex.Pattern.quote(delimiter), -1);
            for (int i = 0; i < c.length; i++) c[i] = c[i].trim().replace("\"", "");
            p.rows.add(c);
            p.cols = Math.max(p.cols, c.length);
        }
        p.header = !p.rows.isEmpty() && looksLikeHeader(p.rows.get(0));
        p.roles = guessRoles(p);
        return p;
    }

    private static boolean looksLikeHeader(String[] r) {
        int num = 0;
        for (String s : r) if (isNum(s)) num++;
        return num == 0 && r.length >= 2;
    }

    /** Default mapping: name, east, north, height (same order the app has always read). Header words decide when clear. */
    private static int[] guessRoles(PointsImport p) {
        int[] r = new int[p.cols];
        int idx = 0;
        if (p.cols >= 3) { r[0] = NAME; idx = 1; }
        int[] order = {EAST, NORTH, HEIGHT};
        for (int k = 0; k < order.length && idx < p.cols; k++, idx++) r[idx] = order[k];
        if (p.header) {
            String[] h = p.rows.get(0);
            int[] g = new int[p.cols];
            for (int i = 0; i < h.length && i < p.cols; i++) {
                String s = h[i].toLowerCase(java.util.Locale.ROOT);
                if (s.equals("name") || s.equals("point") || s.equals("id") || s.equals("pt") || s.equals("no")) g[i] = NAME;
                else if (s.equals("e") || s.equals("east") || s.equals("easting") || s.equals("x")) g[i] = EAST;
                else if (s.equals("n") || s.equals("north") || s.equals("northing") || s.equals("y")) g[i] = NORTH;
                else if (s.equals("z") || s.equals("h") || s.equals("height") || s.equals("elev") || s.equals("elevation")) g[i] = HEIGHT;
                else if (s.equals("code") || s.equals("codes") || s.equals("desc") || s.equals("description") || s.equals("d")) g[i] = CODE;
            }
            int known = 0; for (int v : g) if (v != IGNORE) known++;
            if (known >= 2) r = g;
        } else {
            // No header: a trailing column beyond N/E/Z/H that is mostly text is a code column (PENZC files). The dialog still lets the user change it.
            for (int i = p.cols - 1; i >= 0; i--) {
                if (r[i] != IGNORE) continue;
                int n = 0, txt = 0;
                for (String[] row : p.rows) if (i < row.length && !row[i].isEmpty()) { n++; if (!isNum(row[i])) txt++; }
                if (n > 0 && txt * 2 > n) r[i] = CODE;
                break;
            }
        }
        return r;
    }

    public static final class Result { public final List<Importer.Pt> points = new ArrayList<>(); public int skipped; }

    /** unitFactor converts the file's unit to metres (1 for metres, FOOT for feet). Height is scaled the same way. */
    public Result build(double unitFactor) {
        Result out = new Result();
        int ci = -1, ni = -1, ei = -1, hi = -1, ki = -1;
        for (int i = 0; i < roles.length; i++) {
            if (roles[i] == NAME) ci = i; else if (roles[i] == EAST) ei = i; else if (roles[i] == NORTH) ni = i; else if (roles[i] == HEIGHT) hi = i; else if (roles[i] == CODE) ki = i;
        }
        if (ei < 0 || ni < 0) return out;
        for (int r = header ? 1 : 0; r < rows.size(); r++) {
            String[] c = rows.get(r);
            if (c.length <= Math.max(ei, ni) || !isNum(c[ei]) || !isNum(c[ni])) { out.skipped++; continue; }
            String name = ci >= 0 && ci < c.length && !c[ci].isEmpty() ? c[ci] : String.valueOf(out.points.size() + 1);
            boolean hasH = hi >= 0 && hi < c.length && isNum(c[hi]);
            double h = hasH ? Double.parseDouble(c[hi]) * unitFactor : 0;
            Importer.Pt pt = new Importer.Pt(name, Double.parseDouble(c[ei]) * unitFactor, Double.parseDouble(c[ni]) * unitFactor, h).hasZ(hasH);
            if (ki >= 0 && ki < c.length) pt.code = c[ki];
            out.points.add(pt);
        }
        return out;
    }

    static boolean isNum(String s) {
        if (s == null || s.trim().isEmpty()) return false;
        try { double d = Double.parseDouble(s.trim()); return !Double.isNaN(d) && !Double.isInfinite(d); } catch (Exception e) { return false; }
    }

    /** For DXF/DWG "points only": keep points, drop lines and texts. */
    public static Importer.Result pointsOnly(Importer.Result r) {
        Importer.Result o = new Importer.Result();
        o.points.addAll(r.points); o.skipped = r.skipped;
        return o;
    }

    /** True only when the file holds nothing importable: no points, no lines/polylines/circles/arcs and no texts. A drawing without points is still a valid drawing. */
    public static boolean nothingToImport(Importer.Result r) { return r.points.isEmpty() && r.lines.isEmpty() && r.texts.isEmpty(); }

    /** One new point per vertex. Z is copied only when the vertex has one; a vertex without Z gets no elevation (hasZ false), never 0. Names do not clash with existing ones. */
    public static java.util.List<Store.SPoint> verticesToPoints(Store.SLine l, java.util.Set<String> existingNames) {
        java.util.Set<String> names = new java.util.HashSet<>(existingNames);
        String base = l.layer == null || l.layer.isEmpty() ? "V" : l.layer + "-"; int n = 0;
        java.util.List<Store.SPoint> out = new java.util.ArrayList<>();
        for (double[] d : l.pts) {
            String nm; do { n++; nm = base + n; } while (names.contains(nm)); names.add(nm);
            Store.SPoint p = new Store.SPoint(); p.name = nm; p.e = d[0]; p.n = d[1]; p.crs = l.crs; p.layer = "";
            if (d.length > 2 && !Double.isNaN(d[2])) { p.z = d[2]; p.hasZ = true; }
            out.add(p);
        }
        return out;
    }
}
