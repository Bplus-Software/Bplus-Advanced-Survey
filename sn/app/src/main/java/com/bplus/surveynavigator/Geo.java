// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.ArrayList;
import java.util.List;

/** Measuring and editing helpers. Points are {lat, lon}; math runs in local metres around a base point. */
public final class Geo {
    private static final double R = 6371008.8;

    public static double[] local(double[] base, double[] p) { return Crs.offsetMeters(base[0], base[1], p[0], p[1]); }

    public static double[] unlocal(double[] base, double de, double dn) {
        double lat = base[0] + Math.toDegrees(dn / R), lon = base[1] + Math.toDegrees(de / (R * Math.cos(Math.toRadians(base[0]))));
        for (int i = 0; i < 4; i++) {
            double[] o = Crs.offsetMeters(base[0], base[1], lat, lon);
            lat += Math.toDegrees((dn - o[1]) / R); lon += Math.toDegrees((de - o[0]) / (R * Math.cos(Math.toRadians((base[0] + lat) / 2))));
        }
        return new double[]{lat, lon};
    }

    private static List<double[]> loc(List<double[]> ll) {
        List<double[]> o = new ArrayList<>(); if (ll.isEmpty()) return o;
        for (double[] p : ll) o.add(local(ll.get(0), p)); return o;
    }

    public static double length(List<double[]> ll, boolean closed) {
        List<double[]> m = loc(ll); double s = 0;
        for (int i = 1; i < m.size(); i++) s += Math.hypot(m.get(i)[0] - m.get(i - 1)[0], m.get(i)[1] - m.get(i - 1)[1]);
        if (closed && m.size() > 2) s += Math.hypot(m.get(0)[0] - m.get(m.size() - 1)[0], m.get(0)[1] - m.get(m.size() - 1)[1]);
        return s;
    }

    public static double segment(List<double[]> ll, int i) {
        double[] a = ll.get(i), b = ll.get((i + 1) % ll.size()); double[] o = local(a, b); return Math.hypot(o[0], o[1]);
    }

    /** Polygon area in m2 (flat, local metres). */
    public static double area(List<double[]> ll) {
        List<double[]> m = loc(ll); if (m.size() < 3) return 0; double a = 0;
        for (int i = 0; i < m.size(); i++) { double[] p = m.get(i), q = m.get((i + 1) % m.size()); a += p[0] * q[1] - q[0] * p[1]; }
        return Math.abs(a) / 2;
    }

    public static double[] centroid(List<double[]> ll) {
        double lat = 0, lon = 0; for (double[] p : ll) { lat += p[0]; lon += p[1]; } return new double[]{lat / ll.size(), lon / ll.size()};
    }

    public static List<double[]> move(List<double[]> ll, double de, double dn) {
        List<double[]> o = new ArrayList<>(); if (ll.isEmpty()) return o;
        double[] base = ll.get(0);
        for (double[] p : ll) { double[] m = local(base, p); o.add(unlocal(base, m[0] + de, m[1] + dn)); }
        return o;
    }

    /** Rotates clockwise by deg around the centroid. */
    public static List<double[]> rotate(List<double[]> ll, double deg) {
        double[] c = centroid(ll); double a = Math.toRadians(deg), cs = Math.cos(a), sn = Math.sin(a); List<double[]> o = new ArrayList<>();
        for (double[] p : ll) { double[] m = local(c, p); o.add(unlocal(c, m[0] * cs + m[1] * sn, -m[0] * sn + m[1] * cs)); }
        return o;
    }

    public static List<double[]> scale(List<double[]> ll, double f) {
        double[] c = centroid(ll); List<double[]> o = new ArrayList<>();
        for (double[] p : ll) { double[] m = local(c, p); o.add(unlocal(c, m[0] * f, m[1] * f)); }
        return o;
    }

    /** Distance in metres from point p to segment a-b, plus the closest point's fraction (0..1). */
    public static double distToSegment(double[] a, double[] b, double[] p) {
        double[] pb = local(a, b), pp = local(a, p); double l2 = pb[0] * pb[0] + pb[1] * pb[1];
        double t = l2 == 0 ? 0 : Math.max(0, Math.min(1, (pp[0] * pb[0] + pp[1] * pb[1]) / l2));
        return Math.hypot(pp[0] - t * pb[0], pp[1] - t * pb[1]);
    }

    public static double toUnit(double m2, int unit) { return unit == 1 ? m2 / 10000.0 : unit == 2 ? m2 / 1e6 : m2; }

    public static String fmt(double v) {
        if (v >= 1000) return String.format(java.util.Locale.US, "%,.1f", v);
        return String.format(java.util.Locale.US, v >= 100 ? "%.1f" : "%.2f", v);
    }
}
