// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.Test;

/** His standing instruction since Dec 9 2:07pm (repeated Dec 9 9:53pm and 11:48pm):
    every dot/handle on a glyph sits exactly ON its stroke. Checked geometrically from the path data. */
public class IconGeoTest {
    private static final Pattern CIRCLE = Pattern.compile("M(-?[\\d.]+) ([\\d.]+) a([\\d.]+) [\\d.]+ 0 1 0");
    private static final Pattern SEG = Pattern.compile("[ML]([\\d.]+) ([\\d.]+)");

    private static List<double[]> circles(String d) {
        List<double[]> out = new ArrayList<>();
        Matcher m = CIRCLE.matcher(d);
        while (m.find()) out.add(new double[]{Double.parseDouble(m.group(1)) + Double.parseDouble(m.group(3)), Double.parseDouble(m.group(2))});
        return out;
    }
    private static double dist(double[] p, double x, double y) { return Math.hypot(p[0] - x, p[1] - y); }

    @Test public void arcDotsSitOnTheStroke() {
        String d = Icon.pathData("arc");
        // The stroke: "M4 18 A9 9 0 0 1 20 18" -> chord endpoints (4,18),(20,18); the A flags (sweep) pick the arc
        // bulging UP from the chord, so the center is BELOW the chord: cy = 18 + sqrt(9*9 - 8*8) = 18 + sqrt(17).
        double cy = 18 + Math.sqrt(17.0);
        List<double[]> cs = circles(d);
        assertEquals(3, cs.size());
        assertTrue("start dot on the chord end", dist(cs.get(0), 4, 18) < 0.01);
        assertTrue("end dot on the chord end", dist(cs.get(2), 20, 18) < 0.01);
        // The middle dot sits at the TOP of the arc: (12, cy - 9) = (12, 13.1231...)
        double topY = cy - 9;
        assertTrue("middle dot at the arc top, not above the stroke", dist(cs.get(1), 12, topY) < 0.01);
        for (double[] p : cs) assertEquals("every dot exactly on the arc (radius 9 about the arc center)", 9.0, Math.hypot(p[0] - 12, p[1] - cy), 0.01);
    }

    @Test public void measureCurveUsesTheSameOnStrokeGlyph() {
        assertEquals("draw Arc and measure Curve share the corrected glyph", "arc", CadUi.CURVE_ICON);
        assertNotNull(Icon.pathData(CadUi.CURVE_ICON));
    }

    @Test public void polylineGlyphsDotsOnVertices() {
        for (String name : new String[]{"line", "trav", "poly"}) {
            String d = Icon.pathData(name);
            String chain = d.contains(" a") ? d.substring(0, d.indexOf(" a")) : d;   // the M/L chain before the dot subpaths
            List<double[]> vs = new ArrayList<>();
            Matcher m = SEG.matcher(chain);
            while (m.find()) vs.add(new double[]{Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2))});
            assertFalse(vs.isEmpty());
            for (double[] p : circles(d)) {
                boolean on = false;
                for (double[] v : vs) if (dist(p, v[0], v[1]) < 0.01) on = true;
                assertTrue(name + ": every dot on a polyline vertex", on);
            }
        }
    }

    @Test public void rectHandlesOnCorners() {
        List<double[]> cs = circles(Icon.pathData("rect"));
        // R3 7 h13 v10: corners (3,7) (16,7) (16,17) (3,17); handles must sit on them
        double[][] corners = {{3,7},{16,7},{16,17},{3,17}};
        for (double[] p : cs) {
            boolean on = false;
            for (double[] k : corners) if (dist(p, k[0], k[1]) < 0.01) on = true;
            assertTrue("rect handle on a corner", on);
        }
    }
}
