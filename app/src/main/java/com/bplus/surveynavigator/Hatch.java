// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.*;

/** Hatch pattern geometry (approved Dec 9): clips each pattern definition line's infinite line family
    to the boundary rings (first ring is the outer boundary, the rest are islands; even-odd fill rule)
    and applies the dash pattern. Pure Java so it can be unit tested. */
public final class Hatch {
    private Hatch() {}

    /** One pattern definition line: angle degrees, base point, offset vector, dash lengths
        (positive = drawn, negative = gap, 0 = dot; empty = continuous). Caller pre-scales base,
        offset and dashes by the hatch scale and pre-adds the hatch angle to the defline angle. */
    public static final class Def {
        public double angle, bx, by, dx, dy; public double[] dashes = new double[0];
    }

    private static final int MAX_LINES = 20000;   // per definition family: degenerate-spacing guard
    private static final int MAX_SEGS = 20000;    // per hatch: emitted segment cap

    /** Clipped, dashed pattern segments in file coordinates, rows {x1,y1,x2,y2}. */
    public static List<double[]> segments(List<List<double[]>> rings, List<Def> defs) {
        List<double[]> out = new ArrayList<>();
        if (rings.isEmpty() || rings.get(0).size() < 3) return out;
        for (Def def : defs) {
            if (out.size() >= MAX_SEGS) break;
            double th = Math.toRadians(def.angle);
            double ux = Math.cos(th), uy = Math.sin(th);          // line direction
            double nx = -uy, ny = ux;                             // line normal
            double det = def.dx * nx + def.dy * ny;               // offset component along the normal
            if (Math.abs(det) < 1e-12) continue;                  // offset parallel to the lines: invalid
            double kmin = Double.MAX_VALUE, kmax = -Double.MAX_VALUE;
            for (List<double[]> ring : rings) for (double[] v : ring) {
                double kv = ((v[0] - def.bx) * nx + (v[1] - def.by) * ny) / det;
                if (kv < kmin) kmin = kv; if (kv > kmax) kmax = kv;
            }
            int k0 = (int) Math.ceil(kmin - 1e-9), k1 = (int) Math.floor(kmax + 1e-9);
            if (k1 - k0 > MAX_LINES) continue;
            for (int k = k0; k <= k1; k++) {
                double ox = def.bx + k * def.dx, oy = def.by + k * def.dy;   // a point on this line
                List<Double> ts = new ArrayList<>();
                for (List<double[]> ring : rings) {
                    int n = ring.size();
                    for (int i = 0; i < n; i++) {
                        double[] a = ring.get(i), b = ring.get((i + 1) % n);
                        double ex = b[0] - a[0], ey = b[1] - a[1];
                        // Solve L0 + t*u = a + s*edge for t (along the pattern line) and s (along the edge)
                        double denom = ux * ey - uy * ex;
                        if (Math.abs(denom) < 1e-12) continue;               // parallel
                        double wx = a[0] - ox, wy = a[1] - oy;
                        double t = (wx * ey - wy * ex) / denom;
                        double s = (uy * wx - ux * wy) / denom;
                        if (s >= 0 && s < 1) ts.add(t);                      // half-open: vertices counted once
                    }
                }
                if (ts.size() < 2) continue;
                Collections.sort(ts);
                for (int i = 0; i + 1 < ts.size(); i += 2) {                 // even-odd pairs
                    dashSpan(out, ox, oy, ux, uy, ts.get(i), ts.get(i + 1), def.dashes);
                    if (out.size() >= MAX_SEGS) break;
                }
            }
        }
        return out;
    }

    /** Emit the span [t0,t1] of the line L0 + t*u, dashed per the pattern (anchored at t = 0). */
    private static void dashSpan(List<double[]> out, double ox, double oy, double ux, double uy,
                                 double t0, double t1, double[] dashes) {
        if (t1 - t0 < 1e-9) return;
        if (dashes.length == 0) { out.add(new double[]{ox + t0 * ux, oy + t0 * uy, ox + t1 * ux, oy + t1 * uy}); return; }
        double cycle = 0; for (double d : dashes) cycle += Math.abs(d);
        if (cycle < 1e-9) { out.add(new double[]{ox + t0 * ux, oy + t0 * uy, ox + t1 * ux, oy + t1 * uy}); return; }
        // index/phase of the dash pattern at t0 (pattern anchored at t = 0)
        double m = t0 % cycle; if (m < 0) m += cycle;
        int idx = 0; double acc = 0;
        while (idx < dashes.length) { double len = Math.abs(dashes[idx]); if (m < acc + len - 1e-12) break; acc += len; idx = (idx + 1) % dashes.length; }
        double t = t0; double pos = acc;   // pos = cycle position at t
        while (t < t1 - 1e-12 && out.size() < MAX_SEGS) {
            double len = Math.abs(dashes[idx]);
            double segEnd = Math.min(t + (pos + len - m), t1);   // end of this dash element within the span
            if (dashes[idx] > 0 && segEnd - t > 1e-9)
                out.add(new double[]{ox + t * ux, oy + t * uy, ox + segEnd * ux, oy + segEnd * uy});
            else if (dashes[idx] == 0)
                out.add(new double[]{ox + t * ux, oy + t * uy, ox + t * ux + 1e-6, oy + t * uy + 1e-6});   // dot
            m = pos + len; pos = m; idx = (idx + 1) % dashes.length;
            t = segEnd;
            if (segEnd <= t0 && len <= 0) break;   // safety
        }
    }

    /** Cheap change key over the rings so the render cache rebuilds after a boundary edit. */
    public static long key(List<double[]> outer, List<List<double[]>> islands) {
        long h = outer.size();
        for (double[] v : outer) h = h * 31 + Double.doubleToLongBits(v[0] + v[1]);
        h = h * 31 + islands.size();
        for (List<double[]> r : islands) for (double[] v : r) h = h * 31 + Double.doubleToLongBits(v[0] + v[1]);
        return h;
    }
}
