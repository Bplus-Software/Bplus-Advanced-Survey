// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.ArrayList;
import java.util.List;

/** Geometry for the draw tools: circles, three-point arcs and revision clouds. Pure math, unit tested. */
public final class DrawGeo {
    private DrawGeo() {}

    /** AutoCAD's standard revision-cloud arc bulge (as used by ezdxf / AutoCAD REVCLOUD). */
    public static final double CLOUD_BULGE = 0.520567050552;

    /** Circle through three points: {cx, cy, r}, or null when they are collinear (or two coincide). */
    public static double[] circle3(double ax, double ay, double bx, double by, double cx, double cy) {
        double d = 2 * (ax * (by - cy) + bx * (cy - ay) + cx * (ay - by));
        if (Math.abs(d) < 1e-12) return null;
        double a2 = ax * ax + ay * ay, b2 = bx * bx + by * by, c2 = cx * cx + cy * cy;
        double ux = (a2 * (by - cy) + b2 * (cy - ay) + c2 * (ay - by)) / d;
        double uy = (a2 * (cx - bx) + b2 * (ax - cx) + c2 * (bx - ax)) / d;
        return new double[]{ux, uy, Math.hypot(ax - ux, ay - uy)};
    }

    /** DXF ARC angles for the arc start->mid->end: {cx, cy, r, startDeg, endDeg} (CCW from start to end), or null. */
    public static double[] arc3(double ax, double ay, double mx, double my, double bx, double by) {
        double[] c = circle3(ax, ay, mx, my, bx, by);
        if (c == null) return null;
        double a1 = Math.toDegrees(Math.atan2(ay - c[1], ax - c[0]));
        double am = Math.toDegrees(Math.atan2(my - c[1], mx - c[0]));
        double a2 = Math.toDegrees(Math.atan2(by - c[1], bx - c[0]));
        // CCW from a1 to a2 passes am?
        double span = ((a2 - a1) % 360 + 360) % 360, mid = ((am - a1) % 360 + 360) % 360;
        if (mid <= span) return new double[]{c[0], c[1], c[2], norm(a1), norm(a2)};
        return new double[]{c[0], c[1], c[2], norm(a2), norm(a1)};   // the arc runs the other way: swap the angles
    }
    private static double norm(double a) { return ((a % 360) + 360) % 360; }

    /** Arc segment between two points with a DXF bulge, tessellated into points (includes both ends). */
    public static List<double[]> bulgeSeg(double ax, double ay, double bx, double by, double bulge, int steps) {
        List<double[]> out = new ArrayList<>();
        double chord = Math.hypot(bx - ax, by - ay);
        if (chord < 1e-12 || Math.abs(bulge) < 1e-12) { out.add(new double[]{ax, ay}); out.add(new double[]{bx, by}); return out; }
        double theta = 4 * Math.atan(bulge);             // included angle (signed)
        double r = chord / (2 * Math.sin(theta / 2));    // signed radius
        double mx = (ax + bx) / 2, my = (ay + by) / 2;
        double h = r * Math.cos(theta / 2);              // signed distance from chord mid to center
        double ux = (bx - ax) / chord, uy = (by - ay) / chord;
        // DXF convention: bulge > 0 is a CCW arc, which lies to the LEFT of A->B.
        double cx = mx + uy * h, cy = my - ux * h;
        double a0 = Math.atan2(ay - cy, ax - cx);
        for (int i = 0; i <= steps; i++) {
            double a = a0 - theta * i / steps;
            out.add(new double[]{cx + Math.abs(r) * Math.cos(a), cy + Math.abs(r) * Math.sin(a)});
        }
        return out;
    }

    /** A revision cloud (boundary vertices + bulge) as a plain closed polyline (for R12 DXF / DWG fallback). */
    public static List<double[]> cloudTessellate(List<double[]> pts, double bulge) {
        List<double[]> out = new ArrayList<>();
        int n = pts.size();
        if (n < 2) return out;
        for (int i = 0; i < n; i++) {
            double[] A = pts.get(i), B = pts.get((i + 1) % n);
            List<double[]> seg = bulgeSeg(A[0], A[1], B[0], B[1], bulge, 6);
            for (int k = 0; k < seg.size() - 1; k++) out.add(seg.get(k));
        }
        return out;
    }

    /** Arc (start, mid, end) tessellated (for DWG fallback). Includes both ends. */
    public static List<double[]> arcTessellate(double ax, double ay, double mx, double my, double bx, double by) {
        List<double[]> out = new ArrayList<>();
        double[] g = arc3(ax, ay, mx, my, bx, by);
        if (g == null) { out.add(new double[]{ax, ay}); out.add(new double[]{bx, by}); return out; }
        double a1 = Math.toRadians(g[3]), a2 = Math.toRadians(g[4]);
        double span = ((a2 - a1) % (2 * Math.PI) + 2 * Math.PI) % (2 * Math.PI);
        if (span < 1e-9) span = 2 * Math.PI;
        int steps = Math.max(8, (int) (span / (Math.PI / 36)));
        for (int i = 0; i <= steps; i++) {
            double a = a1 + span * i / steps;
            out.add(new double[]{g[0] + g[2] * Math.cos(a), g[1] + g[2] * Math.sin(a)});
        }
        return out;
    }
}
