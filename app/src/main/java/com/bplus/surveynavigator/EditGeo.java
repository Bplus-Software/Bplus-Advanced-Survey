// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.*;

/** Geometry for the Edit operations (join, chamfer, fillet) and measure kinds, in a local metre frame. Pure math, unit-tested. */
final class EditGeo {
    static double[] sub(double[] a, double[] b) { return new double[]{a[0] - b[0], a[1] - b[1]}; }
    static double len(double[] v) { return Math.hypot(v[0], v[1]); }
    static double[] norm(double[] v) { double l = len(v); return l == 0 ? new double[]{0, 0} : new double[]{v[0] / l, v[1] / l}; }

    /** Angle at V between A-V and B-V, in degrees (0..180). */
    static double angleDeg(double[] A, double[] V, double[] B) {
        double[] u = norm(sub(A, V)), w = norm(sub(B, V));
        double d = u[0] * w[0] + u[1] * w[1];
        return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, d))));
    }

    /** How a line chain and another open line touch: 0 none, 1 append, 2 append reversed, 3 prepend, 4 prepend reversed. */
    static int joinHow(List<double[]> chain, List<double[]> o, double tol) {
        double[] cf = chain.get(0), cl = chain.get(chain.size() - 1), of = o.get(0), ol = o.get(o.size() - 1);
        if (len(sub(cl, of)) <= tol) return 1;
        if (len(sub(cl, ol)) <= tol) return 2;
        if (len(sub(cf, ol)) <= tol) return 3;
        if (len(sub(cf, of)) <= tol) return 4;
        return 0;
    }

    /** Merge o into chain as joinHow says, dropping the shared end point. */
    static void applyJoin(List<double[]> chain, List<double[]> o, int how) {
        if (how == 1) chain.addAll(o.subList(1, o.size()));
        else if (how == 2) { for (int i = o.size() - 2; i >= 0; i--) chain.add(o.get(i)); }
        else if (how == 3) chain.addAll(0, o.subList(0, o.size() - 1));
        else if (how == 4) { for (int i = 1; i < o.size(); i++) chain.add(0, o.get(i)); }
    }

    /** Intersection of the infinite lines through (A1,B1) and (A2,B2): {x, y, t on the first segment, u on the second}; null when parallel. */
    static double[] lineX(double[] A1, double[] B1, double[] A2, double[] B2) {
        double d = (B1[0] - A1[0]) * (B2[1] - A2[1]) - (B1[1] - A1[1]) * (B2[0] - A2[0]);
        if (Math.abs(d) < 1e-12) return null;
        double t = ((A2[0] - A1[0]) * (B2[1] - A2[1]) - (A2[1] - A1[1]) * (B2[0] - A2[0])) / d;
        double u = ((A2[0] - A1[0]) * (B1[1] - A1[1]) - (A2[1] - A1[1]) * (B1[0] - A1[0])) / d;
        return new double[]{A1[0] + t * (B1[0] - A1[0]), A1[1] + t * (B1[1] - A1[1]), t, u};
    }

    /** Parameter of point P along segment A-B (0 at A, 1 at B; outside that range when P is off the segment). */
    static double param(double[] A, double[] B, double[] P) {
        double dx = B[0] - A[0], dy = B[1] - A[1], l2 = dx * dx + dy * dy;
        return l2 == 0 ? 0 : ((P[0] - A[0]) * dx + (P[1] - A[1]) * dy) / l2;
    }

    /** Point on segment A-B at parameter t, with Z interpolated when both ends carry it (2-element otherwise). Source Zs are never altered. */
    static double[] at(double[] A, double[] B, double t) {
        double x = A[0] + (B[0] - A[0]) * t, y = A[1] + (B[1] - A[1]) * t;
        if (A.length > 2 && B.length > 2) return new double[]{x, y, A[2] + (B[2] - A[2]) * t};
        return new double[]{x, y};
    }

    /** Chamfer cut points {c1 on V-P side, c2 on V-N side} at distance d from the corner; null when the corner is too short. */
    static double[][] cutPoints(double[] P, double[] V, double[] N, double d) {
        double[] w1 = norm(sub(P, V)), w2 = norm(sub(N, V));
        if (w1[0] * w2[0] + w1[1] * w2[1] < -0.9999) return null;   // spike, no corner to cut
        if (len(sub(P, V)) <= d || len(sub(N, V)) <= d) return null;
        return new double[][]{{V[0] + w1[0] * d, V[1] + w1[1] * d}, {V[0] + w2[0] * d, V[1] + w2[1] * d}};
    }

    /** Fillet arc points c1..c2 (seg+1 points) rounding corner V with radius r; null when the corner cannot take it. */
    static List<double[]> fillet(double[] P, double[] V, double[] N, double r, int seg) {
        double[] w1 = norm(sub(P, V)), w2 = norm(sub(N, V));
        double lp = len(sub(P, V)), ln = len(sub(N, V));
        double d01 = w1[0] * w2[0] + w1[1] * w2[1];
        if (d01 > 0.9999 || d01 < -0.9999) return null;   // straight or spike
        double half = Math.acos(d01) / 2;
        double t = r / Math.tan(half);
        if (!(t > 0) || t >= Math.min(lp, ln)) return null;
        double[] bs = norm(new double[]{w1[0] + w2[0], w1[1] + w2[1]});
        double[] C = {V[0] + bs[0] * r / Math.sin(half), V[1] + bs[1] * r / Math.sin(half)};
        double a1 = Math.atan2(w1[1] * t - bs[1] * r / Math.sin(half), w1[0] * t - bs[0] * r / Math.sin(half));
        double a2 = Math.atan2(w2[1] * t - bs[1] * r / Math.sin(half), w2[0] * t - bs[0] * r / Math.sin(half));
        double am = Math.atan2(V[1] - C[1], V[0] - C[0]);
        double TAU = 2 * Math.PI;
        double fwd = ((a2 - a1) % TAU + TAU) % TAU, relm = ((am - a1) % TAU + TAU) % TAU;
        double sweep = relm <= fwd ? fwd : fwd - TAU;   // sweep from c1 to c2 passing on the V side of the centre
        List<double[]> out = new ArrayList<>();
        for (int i = 0; i <= seg; i++) { double an = a1 + sweep * i / seg; out.add(new double[]{C[0] + r * Math.cos(an), C[1] + r * Math.sin(an)}); }
        return out;
    }
}
