// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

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
        int c = 0, s = 0, t = 0, sampled = 0;
        for (String raw : text.split("\\r?\\n")) {
            String line = stripBom(raw);
            if (line.trim().isEmpty() || line.trim().startsWith("#")) continue;
            boolean quoted = false;
            for (int i = 0; i < line.length(); i++) {
                char ch = line.charAt(i);
                if (ch == '"') quoted = !quoted; // Escaped double quotes toggle twice.
                else if (!quoted) {
                    if (ch == ',') c++;
                    else if (ch == ';') s++;
                    else if (ch == '\t') t++;
                }
            }
            if (++sampled >= 20) break;
        }
        if (c >= s && c >= t && c > 0) return ",";
        if (s >= t && s > 0) return ";";
        if (t > 0) return "\t";
        return " ";
    }

    public static PointsImport parse(String text, String delimiter) {
        PointsImport p = new PointsImport();
        p.delimiter = delimiter;
        for (String raw : stripBom(text).split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] c = " ".equals(delimiter) ? line.split("\\s+") : delimitedRow(raw, delimiter);
            for (int i = 0; i < c.length; i++) c[i] = " ".equals(delimiter) ? c[i].trim().replace("\"", "") : c[i].trim();
            p.rows.add(c);
            p.cols = Math.max(p.cols, c.length);
        }
        p.header = !p.rows.isEmpty() && looksLikeHeader(p.rows.get(0));
        p.roles = guessRoles(p);
        return p;
    }

    private static String stripBom(String s) { return s.startsWith("\uFEFF") ? s.substring(1) : s; }

    /** Keep empty columns, quoted separators and escaped quotes. A stray/unclosed quote stays literal. */
    private static String[] delimitedRow(String row, String delim) {
        if (row.indexOf('"') < 0 || delim.length() != 1) return row.split(Pattern.quote(delim), -1);
        char d = delim.charAt(0);
        List<String> cells = new ArrayList<>();
        int start = 0;
        while (start <= row.length()) {
            int first = start;
            while (first < row.length() && row.charAt(first) != d && Character.isWhitespace(row.charAt(first))) first++;
            if (first < row.length() && row.charAt(first) == '"') {
                StringBuilder field = new StringBuilder();
                int end = first + 1;
                for (; end < row.length(); end++) {
                    char x = row.charAt(end);
                    if (x != '"') { field.append(x); continue; }
                    if (end + 1 < row.length() && row.charAt(end+1) == '"') { field.append('"'); end++; continue; }
                    break;
                }
                if (end < row.length()) {
                    int next = end + 1;
                    while (next < row.length() && row.charAt(next) != d && Character.isWhitespace(row.charAt(next))) next++;
                    if (next == row.length() || row.charAt(next) == d) {
                        cells.add(field.toString()); start = next + 1; continue;
                    }
                }
            }
            int end = row.indexOf(d, start);
            if (end < 0) end = row.length();
            cells.add(row.substring(start, end)); start = end + 1;
        }
        return cells.toArray(new String[0]);
    }

    static boolean looksLikeHeader(String[] r) {
        int num = 0;
        for (String s : r) if (isNum(s)) num++;
        return num == 0 && r.length >= 2;
    }

    /** Default mapping: name, east, north, height (same order the app has always read). Header words decide when clear. */
    static int[] guessRoles(PointsImport p) {
        int[] r = new int[p.cols];
        int idx = 0;
        if (p.cols >= 3) { r[0] = NAME; idx = 1; }
        int[] order = {EAST, NORTH, HEIGHT};
        for (int k = 0; k < order.length && idx < p.cols; k++, idx++) r[idx] = order[k];
        if (p.header) {
            String[] h = p.rows.get(0);
            int[] g = new int[p.cols];
            for (int i = 0; i < h.length && i < p.cols; i++) {
                g[i] = headerRole(h[i]);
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

    private static final Pattern HEADER_MARKS = Pattern.compile("[\\p{M}\\p{Cf}\u0640]");
    private static final Pattern HEADER_SEPARATORS = Pattern.compile("[\\s\\p{Z}_\\-./#():]+");
    private static int headerRole(String raw) {
        String h = HEADER_MARKS.matcher(raw.toLowerCase(Locale.ROOT)).replaceAll("")
                .replace('أ','ا').replace('إ','ا').replace('آ','ا').replace('ى','ي').replace('ة','ه');
        h = HEADER_SEPARATORS.matcher(h).replaceAll("");
        switch (h) {
            case "name": case "point": case "id": case "p": case "pt": case "no": case "number": case "pointid": case "pointno":
            case "ptid": case "ptno": case "ptnumber": case "ptname": case "pointnum": case "pointnumber": case "pointname": case "رقم": case "الرقم": case "اسمالنقطه": case "رقمالنقطه": case "اسم": case "الاسم": return NAME;
            case "e": case "east": case "easting": case "x": case "شرقي": case "الشرقي": case "شرقيات": case "الشرقيات": return EAST;
            case "n": case "north": case "northing": case "y": case "شمالي": case "الشمالي": case "شماليات": case "الشماليات": return NORTH;
            case "z": case "h": case "height": case "elev": case "elevation": case "منسوب": case "المنسوب": case "ارتفاع": case "الارتفاع": return HEIGHT;
            case "code": case "codes": case "desc": case "description": case "d": case "pointcode":
            case "كود": case "الكود": case "كودالنقطه": case "رمز": case "الرمز": case "وصف": case "الوصف": return CODE;
            default: return IGNORE;
        }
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
