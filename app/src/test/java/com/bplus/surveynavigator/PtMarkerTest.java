// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.graphics.Canvas;
import android.graphics.Paint;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

/** 1.0.25: point marker shapes (approved Dec 10) - transparent strokes with a faint shadow; circle default unchanged. */
@RunWith(RobolectricTestRunner.class)
public class PtMarkerTest {
    static class Rec extends Canvas {
        List<float[]> circles = new ArrayList<>(); List<float[]> lines = new ArrayList<>(); List<Integer> colors = new ArrayList<>(); List<Float> widths = new ArrayList<>();
        @Override public void drawCircle(float x, float y, float r, Paint p) { circles.add(new float[]{x, y, r}); colors.add(p.getColor()); widths.add(p.getStrokeWidth()); }
        @Override public void drawLine(float a, float b, float c2, float d, Paint p) { lines.add(new float[]{a, b, c2, d}); colors.add(p.getColor()); widths.add(p.getStrokeWidth()); }
    }
    Paint f = new Paint(Paint.ANTI_ALIAS_FLAG), s = new Paint(Paint.ANTI_ALIAS_FLAG), sh = new Paint(Paint.ANTI_ALIAS_FLAG);

    @Test public void circleDefaultIsUnchanged() {
        Rec c = new Rec();
        PtMarker.draw(c, f, s, sh, "circle", 1, 50, 50, 0xFF14532D, false);
        assertEquals(2, c.circles.size()); assertEquals(0, c.lines.size());
        assertEquals(13f, c.circles.get(0)[2], 0.01f);            // white ring, today's size
        assertEquals(0xFFFFFFFF, c.colors.get(0).intValue());
        assertEquals(13f * 0.69f, c.circles.get(1)[2], 0.01f);   // filled centre, today's ratio
        assertEquals(0xFF14532D, c.colors.get(1).intValue());    // today's dark green
    }

    @Test public void plusDrawsTwoStrokesWithShadowAndNoFill() {
        Rec c = new Rec();
        PtMarker.draw(c, f, s, sh, "plus", 1, 50, 50, PtMarker.NORMAL_GREEN, false);
        assertEquals(0, c.circles.size());                        // transparent: no white circle, no fill
        assertEquals(4, c.lines.size());                          // shadow + bright stroke, per arm pair
        assertEquals(0x59000000, c.colors.get(0).intValue());     // faint dark shadow first
        assertEquals(7f, c.widths.get(0), 0.01f);                 // shadow one step wider (4 + 3)
        assertEquals(PtMarker.NORMAL_GREEN, c.colors.get(2).intValue());
        assertEquals(4f, c.widths.get(2), 0.01f);
    }

    @Test public void circlePlusAddsRing() {
        Rec c = new Rec();
        PtMarker.draw(c, f, s, sh, "circleplus", 1, 50, 50, PtMarker.NORMAL_GREEN, false);
        assertEquals(2, c.circles.size());                        // shadow ring + bright ring, no fill
        assertEquals(4, c.lines.size());
        for (int col : c.colors) assertTrue(col == 0x59000000 || col == PtMarker.NORMAL_GREEN);   // no white anywhere
    }

    @Test public void xAndCircleXDraw() {
        Rec cx = new Rec();
        PtMarker.draw(cx, f, s, sh, "x", 1, 50, 50, PtMarker.NORMAL_GREEN, false);
        assertEquals(0, cx.circles.size()); assertEquals(4, cx.lines.size());
        Rec ccx = new Rec();
        PtMarker.draw(ccx, f, s, sh, "circlex", 1, 50, 50, PtMarker.NORMAL_GREEN, false);
        assertEquals(2, ccx.circles.size()); assertEquals(4, ccx.lines.size());
    }

    @Test public void pairedMarkersHaveLongerStrokesAndSmallerRingsAtEverySize() {
        for (int size = 0; size < 3; size++) for (boolean selected : new boolean[]{false, true}) {
            float base = PtMarker.radius(size) + (selected ? 2 : 0);
            int ink = selected ? 0xFFD9480F : PtMarker.NORMAL_GREEN;
            for (String plain : new String[]{"plus", "x"}) {
                Rec before = new Rec(), paired = new Rec();
                PtMarker.draw(before, f, s, sh, plain, size, 50, 50, ink, selected);
                PtMarker.draw(paired, f, s, sh, "circle" + plain, size, 50, 50, ink, selected);
                assertEquals(base * 0.58f, paired.circles.get(0)[2], 0.01f);
                assertEquals(paired.circles.get(0)[2], paired.circles.get(1)[2], 0.01f);
                for (int i = 0; i < 4; i++) {
                    float[] a = before.lines.get(i), b = paired.lines.get(i);
                    double oldSpan = Math.hypot(a[2] - a[0], a[3] - a[1]);
                    double expectedPlain = 2 * base * ("plus".equals(plain) ? 1 : 0.72 * Math.sqrt(2));
                    assertEquals(expectedPlain, oldSpan, 0.01);
                    assertEquals(oldSpan * 1.24, Math.hypot(b[2] - b[0], b[3] - b[1]), 0.01);
                    assertTrue(Math.hypot(b[0] - 50, b[1] - 50) > paired.circles.get(0)[2]);
                }
                assertTrue(paired.colors.contains(ink));
            }
        }
    }

    @Test public void sizeChangesRadius() {
        assertTrue(PtMarker.radius(0) < PtMarker.radius(1));
        assertTrue(PtMarker.radius(1) < PtMarker.radius(2));
        Rec c = new Rec();
        PtMarker.draw(c, f, s, sh, "plus", 2, 50, 50, PtMarker.NORMAL_GREEN, false);
        float half = (c.lines.get(0)[2] - c.lines.get(0)[0]) / 2f;
        assertEquals(PtMarker.radius(2), half, 0.01f);
    }

    @Test public void selectedKeepsOrange() {
        Rec c = new Rec();
        PtMarker.draw(c, f, s, sh, "plus", 1, 50, 50, 0xFFD9480F, true);
        assertEquals(0xFFD9480F, c.colors.get(2).intValue());   // the GPS-selected orange survives on stroke shapes
    }
}
