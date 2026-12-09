// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import java.util.List;

/** Array (مصفوفة): rectangular spacing and polar rotation around the shape centre, copies keep layer/colour (approved Dec 9). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class ArrayTest {
    private MainActivity app() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").commit();
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    @Test public void rectangularArray() {
        MainActivity a = app(); String crs = "UTM:38";
        Store.SLine l = new Store.SLine(); l.crs = crs; l.layer = "DRAW"; l.color = 3;
        l.pts.add(new double[]{553000, 2734000}); l.pts.add(new double[]{553010, 2734000});
        a.store.lines.add(l);
        List<Store.SLine> made = a.cad.arrayCopies(l, false, 2, 3, 5, 7);   // 2 rows x 3 cols, 5 m between columns, 7 m between rows
        assertEquals(5, made.size());                                       // 6 cells minus the original
        boolean seenCol = false, seenRow = false;
        for (Store.SLine cp : made) {
            assertEquals("DRAW", cp.layer); assertEquals(3, cp.color);      // copies keep the original's layer and colour
            double dx = cp.pts.get(0)[0] - 553000, dy = cp.pts.get(0)[1] - 2734000;
            if (Math.abs(dx - 5) < 0.06 && Math.abs(dy) < 0.06) seenCol = true;
            if (Math.abs(dx) < 0.06 && Math.abs(dy - 7) < 0.06) seenRow = true;
        }
        StringBuilder dbg = new StringBuilder();
        for (Store.SLine cp : made) dbg.append("[").append(cp.pts.get(0)[0] - 553000).append(",").append(cp.pts.get(0)[1] - 2734000).append("] ");
        assertTrue(dbg.toString(), seenCol); assertTrue(dbg.toString(), seenRow);
        assertEquals(1, a.store.lines.size());                              // no store change until the dialog confirms
    }

    @Test public void polarArray() {
        MainActivity a = app(); String crs = "UTM:38";
        Store.SLine l = new Store.SLine(); l.crs = crs;
        l.pts.add(new double[]{553000, 2734000}); l.pts.add(new double[]{553010, 2734000});
        a.store.lines.add(l);
        List<Store.SLine> made = a.cad.arrayCopies(l, true, 4, 360, 0, 0);  // 4 items filling 360 degrees
        assertEquals(3, made.size());
        for (Store.SLine cp : made) {   // every copy is the same shape rotated about its centre: same length, centre unchanged
            double len0 = Math.hypot(10, 0), len = Math.hypot(cp.pts.get(1)[0] - cp.pts.get(0)[0], cp.pts.get(1)[1] - cp.pts.get(0)[1]);
            assertEquals(len0, len, 0.01);
            double cx = (cp.pts.get(0)[0] + cp.pts.get(1)[0]) / 2, cy = (cp.pts.get(0)[1] + cp.pts.get(1)[1]) / 2;
            assertEquals(553005, cx, 0.01); assertEquals(2734000, cy, 0.01);
        }
        assertTrue(a.cad.arrayCopies(l, true, 1, 360, 0, 0).isEmpty());     // invalid counts make no array
        assertTrue(a.cad.arrayCopies(l, false, 0, 2, 5, 5).isEmpty());
    }
}
