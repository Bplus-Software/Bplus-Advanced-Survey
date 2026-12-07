// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.List;
import java.util.Locale;

/** Writes points (and lines) converted to a chosen coordinate system. */
public final class Exporter {
    private static String num(double v, boolean geo) { return String.format(Locale.US, geo ? "%.9f" : "%.3f", v); }
    private static String csvName(String n) { return n.replace(',', ' ').replace('\n', ' '); }

    public static String csv(List<Store.SPoint> pts, Crs target) {
        StringBuilder sb = new StringBuilder(target.geographic ? "name,longitude,latitude,elevation\n" : "name,easting,northing,elevation\n");
        for (Store.SPoint p : pts) {
            double[] ll = p.latLon(); double[] en = target.fromLatLon(ll[0], ll[1]);
            sb.append(csvName(p.name)).append(',').append(num(en[0], target.geographic)).append(',').append(num(en[1], target.geographic)).append(',')
              .append(String.format(Locale.US, "%.3f", p.z)).append('\n');
        }
        return sb.toString();
    }

    public static String dxf(List<Store.SPoint> pts, List<Store.SLine> lines, Crs target) { return dxf(pts, lines, new java.util.ArrayList<>(), target); }

    public static String dxf(List<Store.SPoint> pts, List<Store.SLine> lines, List<Store.SText> texts, Crs target) {
        boolean g = target.geographic;
        double h = g ? 0.00002 : 1.0, off = g ? 0.00001 : 0.5;
        StringBuilder sb = new StringBuilder("0\nSECTION\n2\nHEADER\n9\n$ACADVER\n1\nAC1009\n0\nENDSEC\n0\nSECTION\n2\nENTITIES\n");
        for (Store.SPoint p : pts) {
            double[] ll = p.latLon(); double[] en = target.fromLatLon(ll[0], ll[1]);
            sb.append("0\nPOINT\n8\n").append(p.layer == null || p.layer.isEmpty() ? "POINTS" : p.layer).append("\n10\n").append(num(en[0], g)).append("\n20\n").append(num(en[1], g)).append("\n30\n").append(String.format(Locale.US, "%.3f", p.z)).append('\n');
            sb.append("0\nTEXT\n8\nNAMES\n10\n").append(num(en[0] + off, g)).append("\n20\n").append(num(en[1] + off, g)).append("\n30\n0\n40\n").append(String.format(Locale.US, g ? "%.6f" : "%.2f", h))
              .append("\n1\n").append(p.name.replace('\n', ' ')).append('\n');
        }
        for (Store.SLine l : lines) {
            Crs c = Crs.fromKey(l.crs);
            sb.append("0\nPOLYLINE\n8\n").append(l.layer == null || l.layer.isEmpty() ? "LINES" : l.layer).append("\n66\n1\n70\n").append(l.closed ? 1 : 0).append('\n');
            for (double[] d : l.pts) {
                double[] ll = c.toLatLon(d[0], d[1]); double[] en = target.fromLatLon(ll[0], ll[1]);
                sb.append("0\nVERTEX\n8\n").append(l.layer == null || l.layer.isEmpty() ? "LINES" : l.layer).append("\n10\n").append(num(en[0], g)).append("\n20\n").append(num(en[1], g)).append("\n30\n0\n");
            }
            sb.append("0\nSEQEND\n");
        }
        for (Store.SText t : texts) {
            double[] ll = t.latLon(); double[] en = target.fromLatLon(ll[0], ll[1]);
            sb.append("0\nTEXT\n8\n").append(t.layer == null || t.layer.isEmpty() ? "TEXT" : t.layer).append("\n10\n").append(num(en[0], g)).append("\n20\n").append(num(en[1], g)).append("\n30\n0\n40\n")
              .append(String.format(Locale.US, g ? "%.6f" : "%.2f", t.h > 0 ? t.h : h)).append("\n1\n").append(t.text.replace('\n', ' ')).append('\n');
        }
        sb.append("0\nENDSEC\n0\nEOF\n");
        return sb.toString();
    }

    private static String tx(String s) { return s == null ? "" : s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' '); }

    /** Text spec for the native DWG writer (see native/dwg/dwgwrite.c). pointsOnly writes only the points (no name texts, lines or texts). */
    public static String dwgSpec(List<Store.SPoint> pts, List<Store.SLine> lines, List<Store.SText> texts, Crs target, boolean pointsOnly) {
        boolean g = target.geographic;
        double h = g ? 0.00002 : 1.0, off = g ? 0.00001 : 0.5;
        StringBuilder sb = new StringBuilder();
        for (Store.SPoint p : pts) {
            double[] ll = p.latLon(); double[] en = target.fromLatLon(ll[0], ll[1]);
            sb.append("P\t").append(tx(p.layer == null || p.layer.isEmpty() ? "POINTS" : p.layer)).append('\t').append(num(en[0], g)).append('\t').append(num(en[1], g)).append('\t').append(String.format(Locale.US, "%.3f", p.z)).append('\n');
            if (!pointsOnly) sb.append("T\tNAMES\t").append(num(en[0] + off, g)).append('\t').append(num(en[1] + off, g)).append('\t').append(String.format(Locale.US, g ? "%.6f" : "%.2f", h)).append('\t').append(tx(p.name)).append('\n');
        }
        if (pointsOnly) return sb.toString();
        for (Store.SLine l : lines) {
            Crs c = Crs.fromKey(l.crs);
            if (l.pts.size() < 2) continue;
            sb.append("W\t").append(tx(l.layer == null || l.layer.isEmpty() ? "LINES" : l.layer)).append('\t').append(l.closed ? 1 : 0).append('\t').append(l.pts.size());
            for (double[] d : l.pts) { double[] ll = c.toLatLon(d[0], d[1]); double[] en = target.fromLatLon(ll[0], ll[1]); sb.append('\t').append(num(en[0], g)).append('\t').append(num(en[1], g)); }
            sb.append('\n');
        }
        for (Store.SText t : texts) {
            double[] ll = t.latLon(); double[] en = target.fromLatLon(ll[0], ll[1]);
            sb.append("T\t").append(tx(t.layer == null || t.layer.isEmpty() ? "TEXT" : t.layer)).append('\t').append(num(en[0], g)).append('\t').append(num(en[1], g)).append('\t')
              .append(String.format(Locale.US, g ? "%.6f" : "%.2f", t.h > 0 ? t.h : h)).append('\t').append(tx(t.text)).append('\n');
        }
        return sb.toString();
    }
}
