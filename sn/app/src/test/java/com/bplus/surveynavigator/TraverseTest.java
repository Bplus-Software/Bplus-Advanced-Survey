package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import java.util.*;
import org.junit.Test;

public class TraverseTest {
    private static List<Traverse.Obs> mockObs() {
        List<Traverse.Obs> o = new ArrayList<>();
        o.add(new Traverse.Obs("A", Traverse.dmsToSec(90, 0, 12), 102.351));
        o.add(new Traverse.Obs("B", Traverse.dmsToSec(89, 59, 48), 75.208));
        o.add(new Traverse.Obs("C", Traverse.dmsToSec(90, 0, 20), 102.340));
        o.add(new Traverse.Obs("D", Traverse.dmsToSec(90, 0, 0), 75.190));
        return o;
    }

    @Test public void closedLoopCompass() {
        Traverse.Result r = Traverse.closed(mockObs(), 535710.250, 2369896.400, 0.0, Traverse.COMPASS);
        assertTrue(r.ok);
        assertEquals(20.0, r.angMisSec, 0.5);            // +20" angular misclosure
        assertEquals(60.0, r.angAllowSec, 0.01);         // 30" * sqrt(4)
        assertEquals(355.089, r.sumLen, 0.001);
        assertTrue(r.linMis > 0.001 && r.linMis < 0.2);   // small residual for these near-square inputs
        assertTrue(r.precision > 1000);
        // adjusted angles close the horizon sum exactly
        double s = 0; for (double a : r.adjAngleSec) s += a;
        assertEquals(360.0 * 3600.0, s, 1e-6);
        // adjusted legs close the loop exactly (compass distributes the full misclosure)
        double e = r.points.get(0).e, n = r.points.get(0).n;
        for (int i = 0; i < r.points.size(); i++) {
            Traverse.AdjPoint p = r.points.get(i);
            double e2 = i + 1 < r.points.size() ? r.points.get(i + 1).e : r.points.get(0).e;
            double n2 = i + 1 < r.points.size() ? r.points.get(i + 1).n : r.points.get(0).n;
            assertEquals(r.adjDist[i], Math.hypot(e2 - p.e, n2 - p.n), 1e-9);
        }
        // start point fixed, others moved
        assertEquals(0, r.points.get(0).corr, 1e-12);
        assertTrue(r.points.get(1).corr > 0);
        // compass: corrections grow proportionally to distance along the loop
        assertTrue(r.points.get(3).corr > r.points.get(1).corr);
    }

    @Test public void closedLoopTransitAndAnglesOnly() {
        Traverse.Result t = Traverse.closed(mockObs(), 535710.250, 2369896.400, 0.0, Traverse.TRANSIT);
        assertTrue(t.ok); assertEquals(20.0, t.angMisSec, 0.5);
        double se = 0, sn = 0;   // transit closes exactly too
        for (int i = 0; i < t.points.size(); i++) {
            Traverse.AdjPoint p = t.points.get(i);
            double e2 = i + 1 < t.points.size() ? t.points.get(i + 1).e : t.points.get(0).e;
            double n2 = i + 1 < t.points.size() ? t.points.get(i + 1).n : t.points.get(0).n;
            se += e2 - p.e; sn += n2 - p.n;
        }
        assertEquals(0, se, 1e-9); assertEquals(0, sn, 1e-9);
        Traverse.Result ao = Traverse.closed(mockObs(), 535710.250, 2369896.400, 0.0, Traverse.ANGLES_ONLY);
        assertTrue(ao.ok);
        assertEquals(0, ao.points.get(1).corr, 1e-12);   // no linear distribution
        assertEquals(ao.linMis, Math.hypot(ao.eE, ao.eN), 1e-12);
    }

    @Test public void linkedExact() {
        List<Traverse.Obs> o = new ArrayList<>();
        o.add(new Traverse.Obs("S", 0, 100));                              // known start, first leg 100 m north
        o.add(new Traverse.Obs("A", Traverse.dmsToSec(90, 0, 0), 100));    // turn 90 deg at A, leg 100 m east
        o.add(new Traverse.Obs("E", Traverse.dmsToSec(180, 0, 0), 0));     // closing angle at the known end
        Traverse.Result r = Traverse.linked(o, 0, 0, 0.0, 100, 100, 90.0, Traverse.COMPASS);
        assertTrue(r.ok);
        assertEquals(0, r.angMisSec, 1e-9);
        assertEquals(0, r.linMis, 1e-9);
        assertEquals(0, r.points.get(1).e, 1e-9); assertEquals(100, r.points.get(1).n, 1e-9);   // A is 100 m north of S
        assertEquals(3, r.points.size());   // S, A, known end
        assertEquals(100, r.points.get(2).e, 1e-9); assertEquals(100, r.points.get(2).n, 1e-9);
    }

    @Test public void dmsFormatting() {
        assertEquals("+00°00'20\"", Traverse.fmtDms(20, true));
        assertEquals("-01°00'00\"", Traverse.fmtDms(-3600, true));
        assertEquals("90°00'00\"", Traverse.fmtDms(90 * 3600, false));
        assertEquals("00°01'00\"", Traverse.fmtDms(59.6, false));   // rounds up into minutes
        assertEquals("270°00'00\"", Traverse.fmtAz(270));
        assertEquals("00°00'00\"", Traverse.fmtAz(360));
    }

    @Test public void rejectsBadInput() {
        List<Traverse.Obs> o = new ArrayList<>();
        o.add(new Traverse.Obs("A", 90, 100)); o.add(new Traverse.Obs("B", 90, 100));
        assertFalse(Traverse.closed(o, 0, 0, 0, Traverse.COMPASS).ok);   // too few stations
        o.add(new Traverse.Obs("C", 90, 0));
        assertFalse(Traverse.closed(o, 0, 0, 0, Traverse.COMPASS).ok);   // zero distance
    }

    @Test public void mirrorAngle() {
        assertEquals(0.0, Traverse.mirrorAngle(0.0), 1e-9);
        assertEquals(270.0 * 3600.0, Traverse.mirrorAngle(90.0 * 3600.0), 1e-6);
        assertEquals(90.0 * 3600.0, Traverse.mirrorAngle(270.0 * 3600.0), 1e-6);
        assertEquals(180.0 * 3600.0, Traverse.mirrorAngle(180.0 * 3600.0), 1e-6);
    }

    @Test public void closedCounterclockwise() {
        // Walking a 100 m square counterclockwise, interior angles read on the left are 90 deg;
        // with ccw=true the loop must close on the same square (north of the first east leg).
        List<Traverse.Obs> o = new ArrayList<>();
        double a = 90.0 * 3600.0;
        o.add(new Traverse.Obs("1", a, 100)); o.add(new Traverse.Obs("2", a, 100));
        o.add(new Traverse.Obs("3", a, 100)); o.add(new Traverse.Obs("4", a, 100));
        Traverse.Result r = Traverse.closed(o, 535000, 2734000, 90.0, Traverse.COMPASS, true);   // start azimuth 90 deg (east)
        assertTrue(r.ok);
        assertEquals(0.0, r.linMis, 1e-6);
        assertEquals(535100.0, r.points.get(1).e, 0.001); assertEquals(2734000.0, r.points.get(1).n, 0.001);
        assertEquals(535100.0, r.points.get(2).e, 0.001); assertEquals(2734100.0, r.points.get(2).n, 0.001);
        assertEquals(535000.0, r.points.get(3).e, 0.001); assertEquals(2734100.0, r.points.get(3).n, 0.001);
    }

    @Test public void linkedCounterclockwise() {
        // Linked traverse with a 90 deg left turn: (0,0) az 90 east 100 m, left 90, 100 m north to known (100,100), closing azimuth 0.
        List<Traverse.Obs> o = new ArrayList<>();
        o.add(new Traverse.Obs("A", 0, 100));
        o.add(new Traverse.Obs("B", 90.0 * 3600.0, 100));
        o.add(new Traverse.Obs("C", 180.0 * 3600.0, 0));
        Traverse.Result r = Traverse.linked(o, 0, 0, 90.0, 100, 100, 0.0, Traverse.COMPASS, true);
        assertTrue(r.ok);
        assertEquals(0.0, r.angMisSec, 0.5);
        assertEquals(100.0, r.points.get(1).e, 0.001); assertEquals(0.0, r.points.get(1).n, 0.001);
        assertEquals(0.0, r.linMis, 1e-6);
    }

    @Test public void ringAreaOrientation() {
        List<double[]> cw = new ArrayList<>();   // (0,0)->(0,100)->(100,100)->(100,0): clockwise in E/N
        cw.add(new double[]{0, 0}); cw.add(new double[]{0, 100}); cw.add(new double[]{100, 100}); cw.add(new double[]{100, 0});
        assertTrue(Traverse.ringArea(cw) < 0);
        List<double[]> ccw = new ArrayList<>(cw);
        java.util.Collections.reverse(ccw);
        assertTrue(Traverse.ringArea(ccw) > 0);
        assertEquals(Math.abs(Traverse.ringArea(cw)), Math.abs(Traverse.ringArea(ccw)), 1e-9);
    }
}
