// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import org.junit.Test;
import java.util.List;

/** Cloud picking: the visible bulges are the pickable edge; the raw chords sit well off them (Dec 9 fix). */
public class CloudPickTest {
    private static double distToPath(List<double[]> path, double x, double y, boolean closed) {
        double best = Double.MAX_VALUE; int n = path.size(), segs = closed ? n : n - 1;
        for (int k = 0; k < segs; k++) {
            double[] A = path.get(k), B = path.get((k + 1) % n);
            double dx = B[0] - A[0], dy = B[1] - A[1], l2 = dx * dx + dy * dy;
            double t = l2 == 0 ? 0 : Math.max(0, Math.min(1, ((x - A[0]) * dx + (y - A[1]) * dy) / l2));
            best = Math.min(best, Math.hypot(x - (A[0] + t * dx), y - (A[1] + t * dy)));
        }
        return best;
    }

    @Test public void bulgeApexIsOnTessellationNotChord() {
        List<double[]> sq = java.util.Arrays.asList(new double[]{0, 0}, new double[]{100, 0}, new double[]{100, 100}, new double[]{0, 100});
        List<double[]> boundary = DrawGeo.cloudBoundary(sq, 0, true);
        List<double[]> tes = DrawGeo.cloudTessellate(boundary, DrawGeo.CLOUD_BULGE);
        assertFalse(tes.isEmpty());
        // take the tessellation point furthest from the chord path: that is a bulge apex, a visible edge point
        double worst = -1, wx = 0, wy = 0;
        for (double[] p : tes) { double d = distToPath(boundary, p[0], p[1], true); if (d > worst) { worst = d; wx = p[0]; wy = p[1]; } }
        assertTrue("bulges push the visible edge off the chords", worst > 1.0);
        // the fix: hit-testing against the tessellation hits that visible point; the old chord test missed it
        assertTrue(distToPath(tes, wx, wy, true) < 1e-6);
        assertTrue(distToPath(boundary, wx, wy, true) > 1.0);
    }

    @Test public void editRegenKeepsCornerZ() {
        List<double[]> sq = java.util.Arrays.asList(new double[]{0, 0, 11}, new double[]{100, 0, 22}, new double[]{100, 100, 33}, new double[]{0, 100, 44});
        List<double[]> boundary = DrawGeo.cloudBoundary(sq, 1, true);
        boolean foundZ = false;
        for (double[] p : boundary) if (p.length > 2) foundZ = true;
        assertTrue("original corners keep their Z through regeneration", foundZ);
    }
}
