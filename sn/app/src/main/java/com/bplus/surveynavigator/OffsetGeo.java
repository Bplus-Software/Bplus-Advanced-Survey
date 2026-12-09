// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.ArrayList;
import java.util.List;

/** Offset (parallel copy) geometry in flat local metres {x=east, y=north}. Positive distance = LEFT of the drawing direction. Pure math, unit tested. */
public final class OffsetGeo {
    private OffsetGeo() {}

    /** Longest allowed corner reach, in multiples of the offset distance (sharp corners are cut back to this). */
    public static final double MITER_LIMIT = 4;

    /** Signed area (positive = counter-clockwise, y up). */
    public static double signedArea(List<double[]> p) {
        double a = 0;
        for (int i = 0; i < p.size(); i++) { double[] u = p.get(i), v = p.get((i + 1) % p.size()); a += u[0] * v[1] - v[0] * u[1]; }
        return a / 2;
    }

    /** Offsets a polyline / polygon by d metres to the left of its direction (negative d = right). Corners are mitered. Returns null when fewer than 2 distinct points. */
    public static List<double[]> offsetPoly(List<double[]> p, double d, boolean closed) {
        List<double[]> q = new ArrayList<>();
        for (double[] v : p) if (q.isEmpty() || Math.hypot(v[0] - q.get(q.size() - 1)[0], v[1] - q.get(q.size() - 1)[1]) > 1e-9) q.add(v);
        if (closed && q.size() > 1 && Math.hypot(q.get(0)[0] - q.get(q.size() - 1)[0], q.get(0)[1] - q.get(q.size() - 1)[1]) <= 1e-9) q.remove(q.size() - 1);
        int n = q.size(); if (n < 2 || (closed && n < 3)) return null;
        int segs = closed ? n : n - 1; double[][] nm = new double[segs][2];
        for (int i = 0; i < segs; i++) {
            double[] a = q.get(i), b = q.get((i + 1) % n); double l = Math.hypot(b[0] - a[0], b[1] - a[1]);
            nm[i][0] = -(b[1] - a[1]) / l; nm[i][1] = (b[0] - a[0]) / l;   // unit left normal
        }
        List<double[]> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            double[] n1, n2;
            if (!closed && i == 0) { n1 = nm[0]; n2 = nm[0]; }
            else if (!closed && i == n - 1) { n1 = nm[segs - 1]; n2 = nm[segs - 1]; }
            else { n1 = nm[(i - 1 + segs) % segs]; n2 = nm[i % segs]; }
            double dot = n1[0] * n2[0] + n1[1] * n2[1], vx, vy;
            if (1 + dot < 1e-9) { vx = n1[0] * d; vy = n1[1] * d; }   // the line turns back on itself
            else { vx = d * (n1[0] + n2[0]) / (1 + dot); vy = d * (n1[1] + n2[1]) / (1 + dot); }
            double len = Math.hypot(vx, vy), cap = Math.abs(d) * MITER_LIMIT;
            if (len > cap && len > 0) { vx *= cap / len; vy *= cap / len; }
            double[] s = q.get(i); out.add(new double[]{s[0] + vx, s[1] + vy});
        }
        return out;
    }

    /** True when an inward offset of a closed polygon collapsed or flipped (distance too large for the shape). */
    public static boolean collapsed(List<double[]> orig, List<double[]> off) {
        double a0 = signedArea(orig), a1 = signedArea(off);
        if (a0 * a1 <= 0) return true;
        for (int i = 0; i < orig.size(); i++) {   // an edge that reversed direction means the shape turned inside out
            double[] p = orig.get(i), q = orig.get((i + 1) % orig.size()), u = off.get(i), v = off.get((i + 1) % off.size());
            if ((v[0] - u[0]) * (q[0] - p[0]) + (v[1] - u[1]) * (q[1] - p[1]) <= 0) return true;
        }
        return false;
    }

    /** Offset of a polygon: outward when {@code outward}, else inward. Returns null if it cannot be made (collapsed). */
    public static List<double[]> offsetClosed(List<double[]> p, double dist, boolean outward) {
        boolean ccw = signedArea(p) > 0;
        double d = (outward == ccw) ? -dist : dist;   // CCW: interior is on the left, so outward = right (negative)
        List<double[]> o = offsetPoly(p, d, true); if (o == null) return null;
        if (!outward) { if (collapsed(p, o) || Math.abs(signedArea(o)) >= Math.abs(signedArea(p))) return null; }
        return o;
    }

    /** Concentric arc through start, mid, end (flat metres). Left of travel start->mid->end when {@code left}. Returns three points or null if collinear or the radius would reach zero. */
    public static List<double[]> offsetArc(double[] a, double[] m, double[] b, double dist, boolean left) {
        double[] c = DrawGeo.circle3(a[0], a[1], m[0], m[1], b[0], b[1]); if (c == null) return null;
        double cross = (m[0] - a[0]) * (b[1] - m[1]) - (m[1] - a[1]) * (b[0] - m[0]);   // >0: counter-clockwise travel
        boolean ccw = cross > 0;
        // CCW travel: centre is on the left, so the left side is nearer the centre.
        double r2 = (left == ccw) ? c[2] - dist : c[2] + dist;
        if (r2 <= 1e-9) return null;
        double k = r2 / c[2]; List<double[]> o = new ArrayList<>();
        for (double[] p : new double[][]{a, m, b}) o.add(new double[]{c[0] + (p[0] - c[0]) * k, c[1] + (p[1] - c[1]) * k});
        return o;
    }

    /** New radius for a circle offset, or -1 when it would vanish. */
    public static double offsetRadius(double r, double dist, boolean outward) { double r2 = outward ? r + dist : r - dist; return r2 > 1e-9 ? r2 : -1; }
}
