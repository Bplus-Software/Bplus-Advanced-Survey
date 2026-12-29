// B+ GeoCAD Studio - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.ArrayList;
import java.util.List;

/** Geometry for the draw tools: circles, three-point arcs and revision clouds. Pure math, unit tested. */
public final class DrawGeo {
    private DrawGeo() {}

    /** AutoCAD's standard revision-cloud arc bulge (as used by ezdxf / AutoCAD REVCLOUD). */
    public static final double CLOUD_BULGE = 0.520567050552;

    /** Four corners of the rectangle with opposite corners a and b, axis-aligned in the coordinates given (E/N). Null when it has no width or height. */
    public static List<double[]> rectCorners(double[] a, double[] b) {
        if (Math.abs(a[0] - b[0]) < 1e-6 || Math.abs(a[1] - b[1]) < 1e-6) return null;
        List<double[]> o = new ArrayList<>();
        o.add(new double[]{a[0], a[1]}); o.add(new double[]{b[0], a[1]}); o.add(new double[]{b[0], b[1]}); o.add(new double[]{a[0], b[1]});
        return o;
    }

    /** Arrowhead triangle for a leader: tip, and two base corners {x,y} set back len along the line to the bend, half-width hw. Null if tip and bend coincide. */
    public static double[][] arrowHead(double[] tip, double[] bend, double len, double hw) {
        double dx = bend[0] - tip[0], dy = bend[1] - tip[1], d = Math.hypot(dx, dy); if (d < 1e-9) return null;
        double ux = dx / d, uy = dy / d; len = Math.min(len, d * 0.9);
        double bx = tip[0] + ux * len, by = tip[1] + uy * len;
        return new double[][]{{tip[0], tip[1]}, {bx - uy * hw, by + ux * hw}, {bx + uy * hw, by - ux * hw}};
    }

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
        double sweep = sweepThrough(a1, am, a2, c[2], ax, ay, mx, my, bx, by);
        double mag = Math.abs(sweep);
        // One positive span from start to end, whichever way the arc runs: every caller reads (end - start) mod 360.
        if (sweep > 0) return new double[]{c[0], c[1], c[2], norm(a1), norm(a1 + mag)};
        return new double[]{c[0], c[1], c[2], norm(a2), norm(a2 + mag)};
    }
    /** Signed sweep in degrees from A to B along the arc that passes M. Read from the chord and the radius, never from
        comparing two near-opposite angles: at a radius close to half the chord that comparison flipped and the map drew
        the complementary arc, a near-full circle that missed both picked points (Basem, Dec 29, 1.999 m chord, r = 1). */
    private static double sweepThrough(double a0, double am, double a2, double r, double ax, double ay, double mx, double my, double bx, double by) {
        double chord = Math.hypot(bx - ax, by - ay);
        double ar = Math.abs(r);
        double minor = ar > 0 ? 2 * Math.toDegrees(Math.asin(Math.min(1, chord / 2 / ar))) : 180;
        double midX = (ax + bx) / 2, midY = (ay + by) / 2;
        boolean major = Math.hypot(mx - midX, my - midY) > ar;   // the mid anchor outside the radius: the long way round
        double mag = major ? 360 - minor : minor;
        double rel = ((am - a0) % 360 + 360) % 360;
        return rel <= mag ? mag : -mag;
    }
    private static double norm(double a) { return ((a % 360) + 360) % 360; }

    /** Mid point of the arc from A to B with radius r, so the arc can be stored as start/mid/end (Basem, Dec 29: قوس بنقطتين ونصف قطر).
        large=false is the minor arc, true the major one. Null when r is shorter than half the chord or the points coincide. */
    /** True when a path turns by more than 10 degrees at vertex i: the handles of a joined arc sit on its real corners only. */
    public static boolean turnsAt(java.util.List<double[]> p, int i) {
        int n = p.size(); if (n < 3) return true;
        double[] b = p.get(i);
        double[] a = null, d = null;
        for (int s = 1; s < n && a == null; s++) {   // the nearest distinct neighbours: a join can repeat a corner point
            double[] q = p.get((i - s + n) % n);
            if (Math.hypot(b[0] - q[0], b[1] - q[1]) > 1e-9) a = q;
        }
        for (int s = 1; s < n && d == null; s++) {
            double[] q = p.get((i + s) % n);
            if (Math.hypot(b[0] - q[0], b[1] - q[1]) > 1e-9) d = q;
        }
        if (a == null || d == null) return false;
        double ux = b[0] - a[0], uy = b[1] - a[1], vx = d[0] - b[0], vy = d[1] - b[1];
        double lu = Math.hypot(ux, uy), lv = Math.hypot(vx, vy);
        if (lu < 1e-12 || lv < 1e-12) return false;
        return (ux * vx + uy * vy) / (lu * lv) < Math.cos(Math.toRadians(10));   // a bend of more than 10 degrees
    }
    public static double[] arcMidFromChord(double ax, double ay, double bx, double by, double r, boolean large) {
        return arcMidFromChord(ax, ay, bx, by, r, large, 1);
    }

    /** The same, but side -1 puts the bulge on the other side of A->B (Basem, Dec 29: القوس على الجهة التانية). */
    public static double[] arcMidFromChord(double ax, double ay, double bx, double by, double r, boolean large, int side) {
        // The other side means the centre sits on the other side of the chord: solve the same chord reversed.
        // (Mirroring the mid point instead put it off the circle, which made the arc sweep most of a circle - Basem, Dec 29.)
        if (side < 0) return arcMidFromChord1(bx, by, ax, ay, r, large);
        return arcMidFromChord1(ax, ay, bx, by, r, large);
    }

    private static double[] arcMidFromChord1(double ax, double ay, double bx, double by, double r, boolean large) {
        double dx = bx - ax, dy = by - ay, chord = Math.hypot(dx, dy);
        if (chord < 1e-9 || !(r > 0)) return null;
        double half = chord / 2;
        if (r < half - 1e-9) return null;
        double h = Math.sqrt(Math.max(0, r * r - half * half));
        double mx = (ax + bx) / 2, my = (ay + by) / 2;
        double nx = -dy / chord, ny = dx / chord;           // unit normal to the chord
        double cx = mx + h * nx, cy = my + h * ny;          // centre on the left of A->B
        double ux = mx - cx, uy = my - cy, ul = Math.hypot(ux, uy);
        if (ul < 1e-9) {                                     // exactly a semicircle: the centre is the chord midpoint
            double s = large ? -1 : 1;
            return new double[]{mx + s * r * nx, my + s * r * ny};
        }
        double s = large ? -1 : 1;                           // the far side of the centre gives the major arc
        return new double[]{cx + s * r * ux / ul, cy + s * r * uy / ul};
    }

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
        // DXF convention (y up): bulge > 0 is a CCW arc from A to B; its centre is on the LEFT of A->B, so the arc bulges to the RIGHT.
        double cx = mx - uy * h, cy = my + ux * h;
        double a0 = Math.atan2(ay - cy, ax - cx);
        for (int i = 0; i <= steps; i++) {
            double a = a0 + theta * i / steps;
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

    /** Point on the 3-point arc at exactly half its sweep (the true midpoint of the curve), in the units of the inputs.
        Works for sweeps over 180 degrees. Null when the points are collinear (no arc). */
    public static double[] arcMid(double ax, double ay, double mx, double my, double bx, double by) {
        double[] g = arc3(ax, ay, mx, my, bx, by);
        if (g == null) return null;
        double span = ((g[4] - g[3]) % 360 + 360) % 360;
        if (span < 1e-9) span = 360;
        double a = Math.toRadians(g[3] + span / 2);
        return new double[]{g[0] + g[2] * Math.cos(a), g[1] + g[2] * Math.sin(a)};
    }

    /** Length of the 3-point arc (start, on-arc, end) in the units of the inputs; 0 when collinear. */
    public static double arcLength(double ax, double ay, double mx, double my, double bx, double by) {
        double[] g = arc3(ax, ay, mx, my, bx, by);
        if (g == null) return Math.hypot(bx - ax, by - ay);
        double span = ((g[4] - g[3]) % 360 + 360) % 360;
        if (span < 1e-9) span = 360;
        return g[2] * Math.toRadians(span);
    }

    /** Canvas.drawArc parameters for the 3-point arc in screen pixels (y down, angles clockwise from +x):
        {cx, cy, r, startDeg, sweepDeg}. The sweep passes through the middle point. null when collinear. */
    public static double[] screenArc(double ax, double ay, double mx, double my, double bx, double by) {
        double[] cc = circle3(ax, ay, mx, my, bx, by);
        if (cc == null) return null;
        double a0 = Math.toDegrees(Math.atan2(ay - cc[1], ax - cc[0]));
        double am = Math.toDegrees(Math.atan2(my - cc[1], mx - cc[0]));
        double a2 = Math.toDegrees(Math.atan2(by - cc[1], bx - cc[0]));
        // Same rule as arc3, so the map and the selection highlight can never draw two different arcs (Basem, Dec 29).
        double sweep = sweepThrough(a0, am, a2, cc[2], ax, ay, mx, my, bx, by);
        return new double[]{cc[0], cc[1], cc[2], a0, sweep};
    }

    /** Signed area of a polygon (E/N): positive = counter-clockwise. */
    public static double signedArea(List<double[]> p) {
        double a = 0; int n = p.size();
        for (int i = 0; i < n; i++) { double[] u = p.get(i), v = p.get((i + 1) % n); a += u[0] * v[1] - v[0] * u[1]; }
        return a / 2;
    }

    /** Arc count targets for the cloud size choices (0 small, 1 medium, 2 large): the boundary is cut into about this many arcs. */
    public static final int[] CLOUD_ARCS = {40, 24, 14};

    /**
     * Boundary vertices for a revision cloud. Every original corner is kept and each edge is cut into equal parts of about perimeter/arcs.
     * Vertex order is normalised so that the positive bulge (DXF: arc on the right of A to B for a CCW loop) points OUTWARD (outward = true)
     * or INWARD, whatever order the source shape was drawn in. Z is carried over on original corners only.
     */
    public static List<double[]> cloudBoundary(List<double[]> src, int sizeIdx, boolean outward) {
        List<double[]> p = new ArrayList<>(src);
        boolean ccw = signedArea(p) >= 0;
        if (ccw != outward) java.util.Collections.reverse(p);   // outward needs CCW, inward needs CW (with a positive bulge)
        int n = p.size(); double per = 0;
        for (int i = 0; i < n; i++) { double[] u = p.get(i), v = p.get((i + 1) % n); per += Math.hypot(v[0] - u[0], v[1] - u[1]); }
        double target = per / CLOUD_ARCS[Math.max(0, Math.min(2, sizeIdx))];
        List<double[]> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            double[] u = p.get(i), v = p.get((i + 1) % n); double len = Math.hypot(v[0] - u[0], v[1] - u[1]);
            int parts = target <= 0 ? 1 : Math.max(1, (int) Math.round(len / target));
            out.add(u.clone());
            for (int k = 1; k < parts; k++) { double t = k / (double) parts; out.add(new double[]{u[0] + (v[0] - u[0]) * t, u[1] + (v[1] - u[1]) * t}); }
        }
        return out;
    }
}
