// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.List;
import java.util.Locale;

/** Writes points (and lines) converted to a chosen coordinate system. */
public final class Exporter {
    private static String num(double v, boolean geo) { return String.format(Locale.US, geo ? "%.9f" : "%.3f", v); }
    private static String csvName(String n) { return n.replace(',', ' ').replace('\n', ' '); }

    /** Column orders for text exports: P name, E easting, N northing, Z height, D point code (empty when the point has none). */
    public static final String[] ORDERS = {"PENZ", "PNEZ", "PENZD", "PNEZD"};

    private static String[] cols(Store.SPoint p, double[] en, boolean geo, String order, String sep) {
        String name = csvName(p.name), e = num(en[0], geo), n = num(en[1], geo), z = p.hasZ ? String.format(Locale.US, "%.3f", p.z) : "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < order.length(); i++) {
            if (i > 0) sb.append(sep);
            switch (order.charAt(i)) {
                case 'P': sb.append(sep.equals(",") ? name : name.replace(' ', '_')); break;
                case 'E': sb.append(e); break;
                case 'N': sb.append(n); break;
                case 'Z': sb.append(z); break;
                default: sb.append(p.code == null || p.code.isEmpty() ? "" : (sep.equals(",") ? csvName(p.code) : p.code.replace(' ', '_'))); break;   // D: point code
            }
        }
        return new String[]{sb.toString()};
    }

    private static String header(boolean geo, String order, String sep) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < order.length(); i++) {
            if (i > 0) sb.append(sep);
            switch (order.charAt(i)) {
                case 'P': sb.append("name"); break;
                case 'E': sb.append(geo ? "longitude" : "easting"); break;
                case 'N': sb.append(geo ? "latitude" : "northing"); break;
                case 'Z': sb.append("elevation"); break;
                case 'D': sb.append("description"); break;
                default: break;
            }
        }
        return sb.toString();
    }

    public static String csv(List<Store.SPoint> pts, Crs target) { return csv(pts, target, "PENZ"); }

    public static String csv(List<Store.SPoint> pts, Crs target, String order) {
        StringBuilder sb = new StringBuilder(header(target.geographic, order, ",")).append('\n');
        for (Store.SPoint p : pts) {
            double[] ll = p.latLon(); double[] en = target.fromLatLon(ll[0], ll[1]);
            sb.append(cols(p, en, target.geographic, order, ",")[0]).append('\n');
        }
        return sb.toString();
    }

    /** Same columns as CSV but space separated and without a header row. */
    public static String txt(List<Store.SPoint> pts, Crs target, String order) {
        StringBuilder sb = new StringBuilder();
        for (Store.SPoint p : pts) {
            double[] ll = p.latLon(); double[] en = target.fromLatLon(ll[0], ll[1]);
            sb.append(cols(p, en, target.geographic, order, " ")[0]).append('\n');
        }
        return sb.toString();
    }

    // ------------------------------------------------------------ Leica GSI
    /** GSI word indices we write: 11 point number, 81 easting, 82 northing, 83 height. Values in millimetres. */
    private static String gsiWord(int wi, long mm, boolean wide) {
        return String.format(Locale.US, wide ? "%02d00+%016d" : "%02d00+%08d", wi, mm);
    }

    private static long gsiPtNo(String name, int idx) {
        String d = name.replaceAll("[^0-9]", "");
        if (d.isEmpty()) return idx;
        try { long v = Long.parseLong(d); return v > 0 ? v : idx; } catch (Exception e) { return idx; }
    }

    /** GSI16 (wide) or GSI8. Geographic targets are written in 1e-7 degrees, projected in millimetres. */
    public static String gsi(List<Store.SPoint> pts, Crs target, boolean wide) {
        StringBuilder sb = new StringBuilder();
        int idx = 0;
        for (Store.SPoint p : pts) {
            idx++;
            double[] ll = p.latLon(); double[] en = target.fromLatLon(ll[0], ll[1]);
            long e = Math.round(en[0] * (target.geographic ? 1e7 : 1000)), n = Math.round(en[1] * (target.geographic ? 1e7 : 1000)), z = Math.round(p.z * 1000);
            sb.append(gsiWord(11, gsiPtNo(p.name, idx), wide)).append(' ')
              .append(gsiWord(81, e, wide)).append(' ')
              .append(gsiWord(82, n, wide)).append(' ')
              .append(gsiWord(83, z, wide)).append("\r\n");
        }
        return sb.toString();
    }

    // ------------------------------------------------------------ SDR33
    /** SDR33 point records (08NM): point id, northing, easting, elevation, code; 16-character fields. */
    public static String sdr(List<Store.SPoint> pts, Crs target) {
        StringBuilder sb = new StringBuilder("00NMSDR33 V04-04.27     B+ Advanced Survey\r\n");
        for (Store.SPoint p : pts) {
            double[] ll = p.latLon(); double[] en = target.fromLatLon(ll[0], ll[1]);
            sb.append("08NM").append(String.format(Locale.US, "%-16.16s", p.name.isEmpty() ? "P" : p.name));
            if (target.geographic) sb.append(String.format(Locale.US, "%16.9f%16.9f%16.3f", en[1], en[0], p.z));
            else sb.append(String.format(Locale.US, "%16.3f%16.3f%16.3f", en[1], en[0], p.z));
            sb.append(String.format(Locale.US, "%-16.16s", p.code == null ? "" : p.code)).append("\r\n");
        }
        return sb.toString();
    }

    // ------------------------------------------------------------ DXF / DWG
    public static String dxf(List<Store.SPoint> pts, List<Store.SLine> lines, Crs target) { return dxf(pts, lines, new java.util.ArrayList<>(), target); }

    public static String dxf(List<Store.SPoint> pts, List<Store.SLine> lines, List<Store.SText> texts, Crs target) {
        return dxf(pts, lines, texts, target, true, true, -1, 0);
    }

    /** Minimal AC1009 (R12) DXF. Closed shapes are ACI 1 (red), open ones ACI 3 (green). pdmode/pdsize set the point style (-1/0 skips them). */
    public static String dxf(List<Store.SPoint> pts, List<Store.SLine> lines, List<Store.SText> texts, Crs target, boolean withPoints, boolean withLines, int pdmode, double pdsize) {
        boolean g = target.geographic;
        double h = g ? 0.00002 : 1.0, off = g ? 0.00001 : 0.5;
        StringBuilder sb = new StringBuilder("0\nSECTION\n2\nHEADER\n9\n$ACADVER\n1\nAC1009\n");
        if (pdmode >= 0) sb.append("9\n$PDMODE\n70\n").append(pdmode).append("\n9\n$PDSIZE\n40\n").append(pdsize).append('\n');
        sb.append("0\nENDSEC\n0\nSECTION\n2\nENTITIES\n");
        if (withPoints) for (Store.SPoint p : pts) {
            double[] ll = p.latLon(); double[] en = target.fromLatLon(ll[0], ll[1]);
            sb.append("0\nPOINT\n8\n").append(p.layer == null || p.layer.isEmpty() ? "POINTS" : p.layer).append("\n10\n").append(num(en[0], g)).append("\n20\n").append(num(en[1], g)).append("\n30\n").append(String.format(Locale.US, "%.3f", p.z)).append('\n');
            sb.append("0\nTEXT\n8\nNAMES\n10\n").append(num(en[0] + off, g)).append("\n20\n").append(num(en[1] + off, g)).append("\n30\n0\n40\n").append(String.format(Locale.US, g ? "%.6f" : "%.2f", h))
              .append("\n1\n").append(p.name.replace('\n', ' ')).append('\n');
        }
        if (withLines) {
            for (Store.SLine l : lines) {
                Crs c = Crs.fromKey(l.crs); int col = l.color != 0 ? l.color : (l.colorRgb != 0 ? Aci.nearest(l.colorRgb) : (l.closed ? 1 : 3));
                sb.append("0\nPOLYLINE\n8\n").append(l.layer == null || l.layer.isEmpty() ? "LINES" : l.layer).append("\n62\n").append(col).append("\n66\n1\n70\n").append(l.closed ? 1 : 0).append('\n');
                for (double[] d : l.pts) {
                    double[] ll = c.toLatLon(d[0], d[1]); double[] en = target.fromLatLon(ll[0], ll[1]);
                    sb.append("0\nVERTEX\n8\n").append(l.layer == null || l.layer.isEmpty() ? "LINES" : l.layer).append("\n62\n").append(col).append("\n10\n").append(num(en[0], g)).append("\n20\n").append(num(en[1], g)).append("\n30\n").append(d.length > 2 ? String.format(Locale.US, "%.3f", d[2]) : "0").append("\n");
                }
                sb.append("0\nSEQEND\n");
            }
            for (Store.SText t : texts) {
                double[] ll = t.latLon(); double[] en = target.fromLatLon(ll[0], ll[1]);
                sb.append("0\nTEXT\n8\n").append(t.layer == null || t.layer.isEmpty() ? "TEXT" : t.layer);
                int tcol = t.color != 0 ? t.color : (t.colorRgb != 0 ? Aci.nearest(t.colorRgb) : 0);
                if (tcol != 0) sb.append("\n62\n").append(tcol);
                sb.append("\n10\n").append(num(en[0], g)).append("\n20\n").append(num(en[1], g)).append("\n30\n0\n40\n")
                  .append(String.format(Locale.US, g ? "%.6f" : "%.2f", t.h > 0 ? t.h : h)).append("\n1\n").append(t.text.replace('\n', ' ')).append('\n');
            }
        }
        sb.append("0\nENDSEC\n0\nEOF\n");
        return sb.toString();
    }

    private static String tx(String s) { return s == null ? "" : s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' '); }

    public static String dwgSpec(List<Store.SPoint> pts, List<Store.SLine> lines, List<Store.SText> texts, Crs target, boolean pointsOnly) {
        return dwgSpec(pts, lines, texts, target, true, !pointsOnly);
    }

    /** Text spec for the native DWG/DXF writer (see native/dwg/dwgwrite.c). withLines covers lines, shapes and drawing texts; name labels travel with points.
     *  Every record carries ACI after the layer (true color is degraded to its nearest ACI first, rgb stays 0: the writer targets R2000, which predates true color): "P\tlayer\taci\trgb\tx\ty\tz", "T\tlayer\taci\trgb\tx\ty\th\ttext",
     *  "W\tlayer\taci\trgb\tclosed\tn\tx\ty ...", "W3\tlayer\taci\trgb\tclosed\tn\tx\ty\tz ...". */
    public static String dwgSpec(List<Store.SPoint> pts, List<Store.SLine> lines, List<Store.SText> texts, Crs target, boolean withPoints, boolean withLines) {
        boolean g = target.geographic;
        double h = g ? 0.00002 : 1.0, off = g ? 0.00001 : 0.5;
        StringBuilder sb = new StringBuilder();
        if (withPoints) for (Store.SPoint p : pts) {
            double[] ll = p.latLon(); double[] en = target.fromLatLon(ll[0], ll[1]);
            sb.append("P\t").append(tx(p.layer == null || p.layer.isEmpty() ? "POINTS" : p.layer)).append("\t0\t0\t").append(num(en[0], g)).append('\t').append(num(en[1], g)).append('\t').append(String.format(Locale.US, "%.3f", p.z)).append('\n');
            sb.append("T\tNAMES\t0\t0\t").append(num(en[0] + off, g)).append('\t').append(num(en[1] + off, g)).append('\t').append(String.format(Locale.US, g ? "%.6f" : "%.2f", h)).append('\t').append(tx(p.name)).append('\n');
        }
        if (!withLines) return sb.toString();
        for (Store.SLine l : lines) {
            Crs c = Crs.fromKey(l.crs);
            if (l.pts.size() < 2) continue;
            boolean anyZ = false;
            for (double[] d : l.pts) if (d.length >= 3) { anyZ = true; break; }
            sb.append(anyZ ? "W3\t" : "W\t").append(tx(l.layer == null || l.layer.isEmpty() ? "LINES" : l.layer)).append('\t').append(dwgAci(l.color, l.colorRgb)).append("\t0\t").append(l.closed ? 1 : 0).append('\t').append(l.pts.size());
            for (double[] d : l.pts) { double[] ll = c.toLatLon(d[0], d[1]); double[] en = target.fromLatLon(ll[0], ll[1]); sb.append('\t').append(num(en[0], g)).append('\t').append(num(en[1], g));
                if (anyZ) sb.append('\t').append(d.length >= 3 ? String.format(Locale.US, "%.3f", d[2]) : "nan"); }
            sb.append('\n');
        }
        for (Store.SText t : texts) {
            double[] ll = t.latLon(); double[] en = target.fromLatLon(ll[0], ll[1]);
            sb.append("T\t").append(tx(t.layer == null || t.layer.isEmpty() ? "TEXT" : t.layer)).append('\t').append(dwgAci(t.color, t.colorRgb)).append("\t0\t").append(num(en[0], g)).append('\t').append(num(en[1], g)).append('\t')
              .append(String.format(Locale.US, g ? "%.6f" : "%.2f", t.h > 0 ? t.h : h)).append('\t').append(tx(t.text)).append('\n');
        }
        return sb.toString();
    }
    /** DWG export writes R2000, which predates true color: a 24-bit color degrades to its nearest ACI here (DXF keeps the true color). */
    private static int dwgAci(int color, int colorRgb) { return color != 0 ? color : (colorRgb != 0 ? Aci.nearest(colorRgb) : 0); }
}
