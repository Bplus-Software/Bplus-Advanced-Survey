// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Traverse adjustment (approved design, Dec 7-8): closed loop or between two known points,
 * from interior angles + horizontal distances. Compass (Bowditch, default), Transit, or
 * angles-only distribution. Not a least-squares adjustment; no standard errors.
 */
public final class Traverse {
    public static final int COMPASS = 0, TRANSIT = 1, ANGLES_ONLY = 2;

    /** One observed station: interior angle (seconds of arc) and horizontal distance of the leg leaving it (metres). */
    public static final class Obs {
        public String name;
        public double angleSec;   // interior angle at this station, seconds of arc
        public double dist;       // horizontal distance to the next station, metres
        public Obs(String name, double angleSec, double dist) { this.name = name; this.angleSec = angleSec; this.dist = dist; }
    }

    public static final class AdjPoint {
        public String name; public double e, n; public double corr;   // corr: distance the point moved, metres (0 for fixed points)
    }
    public static final class Result {
        public boolean ok; public String error;
        public double angMisSec;          // angular misclosure, signed seconds of arc
        public double angAllowSec;        // allowed: 30" * sqrt(number of adjusted angles)
        public double sumLen;             // perimeter, metres
        public double eE, eN;             // linear misclosure components, metres
        public double linMis;             // linear misclosure length, metres
        public double linMisBrg;          // direction of the misclosure vector, degrees from north
        public long precision;            // 1 : precision (rounded)
        public double[] adjAngleSec;      // per-station adjusted angles (obs order)
        public double[] adjDist;          // per-leg adjusted lengths (from adjusted coordinates)
        public List<AdjPoint> points = new ArrayList<>();   // adjusted coordinates, obs order (+ known end for linked)
        public List<double[]> raw = new ArrayList<>();      // unadjusted coordinates in the same order as points (for the report drawing)
    }

    // ------------------------------------------------------------ DMS helpers
    public static double dmsToSec(int d, int m, double s) { return d * 3600.0 + m * 60.0 + s; }

    /** Signed ring area in square metres for {E,N} pairs; positive means the points run counterclockwise. */
    public static double ringArea(List<double[]> en) {
        double s = 0;
        for (int i = 0; i < en.size(); i++) { double[] a = en.get(i), b = en.get((i + 1) % en.size()); s += a[0] * b[1] - b[0] * a[1]; }
        return s / 2;
    }

    /** Mirrors a right-hand angle to its left-hand complement (counterclockwise walking direction). */
    public static double mirrorAngle(double sec) { return (360.0 * 3600.0 - sec) % (360.0 * 3600.0); }

    /** Seconds of arc to "+dd°mm'ss\"" (sign when negative, or always when sign=true). Degrees padded to 2. */
    public static String fmtDms(double sec, boolean sign) {
        String sgn = sec < 0 ? "-" : (sign ? "+" : "");
        double a = Math.abs(sec);
        long d = (long) (a / 3600); double rem = a - d * 3600;
        long m = (long) (rem / 60); long sr = Math.round(rem - m * 60);
        if (sr == 60) { sr = 0; m++; if (m == 60) { m = 0; d++; } }
        return String.format(Locale.US, "%s%02d°%02d'%02d\"", sgn, d, m, sr);
    }

    /** Azimuth in degrees (wrapped to 0..360) as DMS. */
    public static String fmtAz(double deg) { double d = ((deg % 360) + 360) % 360; return fmtDms(d * 3600, false); }

    // ------------------------------------------------------------ closed loop
    /** n stations with interior angles; the leg leaving station i ends at station i+1 (n-1 -> 0). Start point and first-leg azimuth known. */
    public static Result closed(List<Obs> obs, double startE, double startN, double startAzDeg, int method) { return closed(obs, startE, startN, startAzDeg, method, false); }
    /** ccw: angles were read on the LEFT of the walking direction (counterclockwise loop); otherwise right-hand. */
    public static Result closed(List<Obs> obs, double startE, double startN, double startAzDeg, int method, boolean ccw) {
        Result r = new Result();
        int n = obs.size();
        if (n < 3) { r.error = "stations"; return r; }
        for (Obs o : obs) if (o.dist <= 0) { r.error = "dist"; return r; }

        double sumObs = 0; for (Obs o : obs) sumObs += o.angleSec;
        r.angMisSec = sumObs - (n - 2) * 180.0 * 3600.0;   // interior angles sum the same on either side
        r.angAllowSec = 30.0 * Math.sqrt(n);
        r.adjAngleSec = distribute(obs, r.angMisSec, 0, n - 1);

        double[] az = new double[n];   // azimuth of the leg leaving station i; angle at station i turns leg i-1 into leg i
        az[0] = startAzDeg * 3600.0;
        for (int i = 1; i < n; i++) az[i] = ccw ? az[i - 1] - 180.0 * 3600.0 + r.adjAngleSec[i] : az[i - 1] + 180.0 * 3600.0 - r.adjAngleSec[i];
        Legs L = legs(obs, az, n);
        finish(obs, r, L, n, startE, startN, true, 0, 0, method, 0, n - 1);
        r.ok = true;
        return r;
    }

    // ------------------------------------------------------------ between two known points
    /**
     * obs[0]: known start station (angle unused, dist = first leg). obs[1..m-1]: intermediate stations
     * (angle + dist of the leaving leg). obs[m]: known end station (closing angle, dist unused).
     * Start first-leg azimuth and end closing azimuth known.
     */
    public static Result linked(List<Obs> obs, double startE, double startN, double startAzDeg, double endE, double endN, double endAzDeg, int method) { return linked(obs, startE, startN, startAzDeg, endE, endN, endAzDeg, method, false); }
    /** ccw: angles were read on the LEFT of the walking direction; otherwise right-hand. */
    public static Result linked(List<Obs> obs, double startE, double startN, double startAzDeg, double endE, double endN, double endAzDeg, int method, boolean ccw) {
        Result r = new Result();
        int m = obs.size() - 1;   // legs
        if (m < 1) { r.error = "stations"; return r; }
        for (int i = 0; i < m; i++) if (obs.get(i).dist <= 0) { r.error = "dist"; return r; }

        double sumUsed = 0; for (int i = 1; i <= m; i++) sumUsed += obs.get(i).angleSec;
        double diff = (ccw ? endAzDeg - startAzDeg : startAzDeg - endAzDeg) * 3600.0 + m * 180.0 * 3600.0;
        double theoretical = diff + Math.round((sumUsed - diff) / (360.0 * 3600.0)) * 360.0 * 3600.0;
        r.angMisSec = sumUsed - theoretical;
        r.angAllowSec = 30.0 * Math.sqrt(m);
        r.adjAngleSec = distribute(obs, r.angMisSec, 1, m);
        r.adjAngleSec[0] = obs.get(0).angleSec;   // unused, kept for display

        double[] az = new double[m];
        az[0] = startAzDeg * 3600.0;
        for (int i = 1; i < m; i++) az[i] = az[i - 1] + (ccw ? r.adjAngleSec[i] - 180.0 * 3600.0 : 180.0 * 3600.0 - r.adjAngleSec[i]);
        Legs L = legs(obs, az, m);
        finish(obs, r, L, m, startE, startN, false, endE, endN, method, 0, m - 1);
        // the known end point, fixed, with the distance the computed position missed it by
        AdjPoint p = new AdjPoint(); p.name = obs.get(m).name; p.e = endE; p.n = endN;
        double ue = startE, un = startN; for (int i = 0; i < m; i++) { ue += L.dE[i]; un += L.dN[i]; }
        p.corr = Math.hypot(endE - ue, endN - un);
        r.points.add(p); r.raw.add(new double[]{ue, un});
        r.ok = true;
        return r;
    }

    // ------------------------------------------------------------ internals
    private static final class Legs { double[] dE, dN; }

    private static Legs legs(List<Obs> obs, double[] az, int m) {
        Legs L = new Legs(); L.dE = new double[m]; L.dN = new double[m];
        for (int i = 0; i < m; i++) {
            double rad = Math.toRadians(az[i] / 3600.0);
            L.dE[i] = obs.get(i).dist * Math.sin(rad);
            L.dN[i] = obs.get(i).dist * Math.cos(rad);
        }
        return L;
    }

    /** Equal distribution of the angular misclosure over obs angles lo..hi, whole seconds, exact total. */
    private static double[] distribute(List<Obs> obs, double misSec, int lo, int hi) {
        double[] adj = new double[obs.size()];
        for (int i = 0; i < obs.size(); i++) adj[i] = obs.get(i).angleSec;
        int cnt = hi - lo + 1;
        for (int i = lo; i <= hi; i++) {
            double corr = Math.round(-misSec * (i - lo + 1) / (double) cnt) - Math.round(-misSec * (i - lo) / (double) cnt);
            adj[i] = obs.get(i).angleSec + corr;
        }
        return adj;
    }

    /** Linear misclosure, its distribution, adjusted coordinates and adjusted lengths. */
    private static void finish(List<Obs> obs, Result r, Legs L, int m, double startE, double startN, boolean isClosed, double endE, double endN, int method, int lo, int hi) {
        double sE = 0, sN = 0, sD = 0;
        for (int i = 0; i < m; i++) { sE += L.dE[i]; sN += L.dN[i]; sD += obs.get(i).dist; }
        r.sumLen = sD;
        r.eE = isClosed ? sE : (startE + sE) - endE;
        r.eN = isClosed ? sN : (startN + sN) - endN;
        r.linMis = Math.hypot(r.eE, r.eN);
        r.linMisBrg = (Math.toDegrees(Math.atan2(r.eE, r.eN)) + 360) % 360;
        r.precision = r.linMis > 0 ? Math.round(sD / r.linMis) : Long.MAX_VALUE;

        double[] cE = new double[m], cN = new double[m];
        if (method != ANGLES_ONLY && r.linMis > 0) {
            if (method == TRANSIT) {
                double aE = 0, aN = 0; for (int i = 0; i < m; i++) { aE += Math.abs(L.dE[i]); aN += Math.abs(L.dN[i]); }
                for (int i = 0; i < m; i++) { cE[i] = aE > 0 ? -r.eE * Math.abs(L.dE[i]) / aE : 0; cN[i] = aN > 0 ? -r.eN * Math.abs(L.dN[i]) / aN : 0; }
            } else {   // COMPASS (Bowditch)
                for (int i = 0; i < m; i++) { cE[i] = -r.eE * obs.get(i).dist / sD; cN[i] = -r.eN * obs.get(i).dist / sD; }
            }
        }

        r.adjDist = new double[m];
        double e = startE, nn = startN;
        for (int i = lo; i <= hi; i++) {
            AdjPoint p = new AdjPoint(); p.name = obs.get(i).name; p.e = e; p.n = nn;
            double ue = startE, un = startN; for (int k = 0; k < i; k++) { ue += L.dE[k]; un += L.dN[k]; }
            p.corr = Math.hypot(e - ue, nn - un);
            r.points.add(p); r.raw.add(new double[]{ue, un});
            r.adjDist[i] = Math.hypot(L.dE[i] + cE[i], L.dN[i] + cN[i]);
            e += L.dE[i] + cE[i]; nn += L.dN[i] + cN[i];
        }
    }
}
