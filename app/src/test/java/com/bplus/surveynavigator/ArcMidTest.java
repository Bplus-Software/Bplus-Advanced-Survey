// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import org.junit.Test;
import java.util.List;

/** The arc midpoint mark lies ON the arc curve at exactly half its sweep (Dec 9 fix). */
public class ArcMidTest {
    private static final double E = 1e-6;

    private static void onCircle(double ax, double ay, double mx, double my, double bx, double by) {
        double[] g = DrawGeo.arc3(ax, ay, mx, my, bx, by); assertNotNull(g);
        double[] m = DrawGeo.arcMid(ax, ay, mx, my, bx, by); assertNotNull(m);
        assertEquals(g[2], Math.hypot(m[0] - g[0], m[1] - g[1]), E);   // on the circle
        // half sweep: angular distance from start to mid equals mid to end
        double a1 = Math.toDegrees(Math.atan2(ay - g[1], ax - g[0]));
        double am = Math.toDegrees(Math.atan2(m[1] - g[1], m[0] - g[0]));
        double a2 = g[4], a0 = g[3];
        double span = ((a2 - a0) % 360 + 360) % 360; if (span < 1e-9) span = 360;
        double rel = ((am - a0) % 360 + 360) % 360;
        assertEquals(span / 2, rel, 1e-4);
    }

    @Test public void smallSweep() {   // 60-degree arc
        double r = 10, cx = 500, cy = 600;
        double ax = cx + r, ay = cy, mx = cx + r * Math.cos(Math.toRadians(30)), my = cy + r * Math.sin(Math.toRadians(30));
        double bx = cx + r * Math.cos(Math.toRadians(60)), by = cy + r * Math.sin(Math.toRadians(60));
        onCircle(ax, ay, mx, my, bx, by);
        double[] m = DrawGeo.arcMid(ax, ay, mx, my, bx, by);
        double ang = Math.toDegrees(Math.atan2(m[1] - cy, m[0] - cx));
        assertEquals(30.0, ang, 1e-4);
    }

    @Test public void wideSweep() {   // 270-degree arc: half sweep is 135 degrees in, not the short way round
        double r = 5, cx = 0, cy = 0;
        double ax = cx + r, ay = cy;                                   // angle 0
        double mx = cx + r * Math.cos(Math.toRadians(135)), my = cy + r * Math.sin(Math.toRadians(135));
        double bx = cx, by = cy + r;                                   // angle 90
        onCircle(ax, ay, mx, my, bx, by);
        double[] m = DrawGeo.arcMid(ax, ay, mx, my, bx, by);
        double[] g = DrawGeo.arc3(ax, ay, mx, my, bx, by);
        double span = ((g[4] - g[3]) % 360 + 360) % 360; if (span < 1e-9) span = 360;
        assertTrue(span > 180);                                        // this arc really is the long way
        double ang = ((Math.toDegrees(Math.atan2(m[1] - cy, m[0] - cx)) - g[3]) % 360 + 360) % 360;
        assertEquals(span / 2, ang, 1e-4);
    }

    @Test public void notAverageCentreOrChord() {
        double r = 10, cx = 500, cy = 600;
        double ax = cx + r, ay = cy, mx = cx, my = cy + r, bx = cx - r, by = cy;   // semicircle, upper half
        double[] m = DrawGeo.arcMid(ax, ay, mx, my, bx, by); assertNotNull(m);
        double[] avg = {(ax + mx + bx) / 3, (ay + my + by) / 3};
        assertTrue(Math.hypot(m[0] - avg[0], m[1] - avg[1]) > 0.5);     // not the vertex average
        assertTrue(Math.hypot(m[0] - cx, m[1] - cy) > 0.5);             // not the centre
        assertTrue(Math.hypot(m[0] - (ax + bx) / 2, m[1] - (ay + by) / 2) > 0.5);   // not the chord midpoint
        assertEquals(my, m[1], 1e-4);                                   // semicircle: the on-arc middle IS the mark
    }

    @Test public void collinearReturnsNull() {
        assertNull(DrawGeo.arcMid(0, 0, 5, 0, 10, 0));
    }
}
