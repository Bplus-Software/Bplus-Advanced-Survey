// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import java.lang.reflect.Method;
import java.util.HashSet;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** finishImport must carry the importer's Z flag onto the stored point. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class ImportZTest {
    @Test public void finishImportKeepsHasZ() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        java.lang.reflect.Field f = MainActivity.class.getDeclaredField("store"); f.setAccessible(true);
        Store s = (Store) f.get(a);
        Importer.Result r = new Importer.Result();
        Importer.Pt p = new Importer.Pt("12", 553000, 2734000, 613.05).hasZ(true);
        p.layer = "0"; r.points.add(p);
        Importer.Pt q = new Importer.Pt("13", 553010, 2734010, 0); q.layer = "0"; r.points.add(q);
        Method m = MainActivity.class.getDeclaredMethod("finishImport", Importer.Result.class, String.class, java.util.Set.class, Crs.class);
        m.setAccessible(true); m.invoke(a, r, "t.csv", new HashSet<String>() {{ add("0"); }}, Crs.fromKey("UTM:38"));
        assertEquals(2, s.points.size());
        assertTrue("imported point keeps its Z flag", s.points.get(0).hasZ);
        assertEquals(613.05, s.points.get(0).z, 1e-9);
        assertFalse("point without Z stays without", s.points.get(1).hasZ);
    }
}
