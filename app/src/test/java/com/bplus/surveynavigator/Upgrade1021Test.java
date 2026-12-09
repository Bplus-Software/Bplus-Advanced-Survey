// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.content.Context;
import java.io.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** 1.0.21 upgrade review: a 1.0.20 project file (no blocks/inserts/hatch keys) loads clean, and the new hatch/block/insert fields round trip. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class Upgrade1021Test {
    /** A 1.0.20-format project: points, plain/circle/leader lines, texts, layers, layouts, hidden. No "blocks", no "inserts", no hatch keys. */
    private static final String OLD20 = "{\"name\":\"Site A\",\"crs\":\"UTM:38\",\"modified\":1700000000000,"
        + "\"points\":[{\"name\":\"P1\",\"e\":553000,\"n\":2734000,\"z\":5,\"hz\":true,\"crs\":\"UTM:38\",\"reached\":true,\"layer\":\"\",\"code\":\"BM\"}],"
        + "\"lines\":["
        + "{\"crs\":\"UTM:38\",\"layer\":\"DRAW\",\"closed\":false,\"p\":[[553000,2734000],[553100,2734100]]},"
        + "{\"crs\":\"UTM:38\",\"layer\":\"DRAW\",\"closed\":false,\"lt\":\"DASHED\",\"w\":25,\"k\":\"C\",\"pr\":12.5,\"p\":[[553050,2734050]]},"
        + "{\"crs\":\"UTM:38\",\"layer\":\"DRAW\",\"closed\":false,\"k\":\"L\",\"tx\":\"Pole 7\",\"p\":[[553000,2734000],[553010,2734010],[553020,2734010]]}],"
        + "\"texts\":[{\"crs\":\"UTM:38\",\"layer\":\"\",\"text\":\"gate\",\"e\":553001,\"n\":2734001,\"h\":2.5,\"c\":7}],"
        + "\"layouts\":[{\"n\":\"A3\",\"w\":420,\"h\":297,\"p\":\"ISO A3\"}],"
        + "\"layers\":[{\"name\":\"DRAW\",\"c\":2,\"crgb\":0,\"lt\":\"\",\"w\":0}],"
        + "\"hidden\":[\"old-ref\"]}";

    private Context oldInstall() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        File pd = new File(c.getFilesDir(), "projects"); pd.mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(pd, "old20.json"))) { o.write(OLD20.getBytes("UTF-8")); }
        c.getSharedPreferences("sn", 0).edit().clear().putString("cur", "old20").putString("crs", "UTM:38").commit();
        return c;
    }

    @Test public void upgradeFrom1020LoadsAndDefaultsHatches() throws Exception {
        Context c = oldInstall();
        Store s = new Store(c);
        assertFalse(s.badProject);
        assertEquals("Site A", s.projectName()); assertEquals("UTM:38", s.crsKey());
        assertEquals(1, s.points.size()); assertTrue(s.points.get(0).hasZ); assertEquals("BM", s.points.get(0).code);
        assertEquals(3, s.lines.size()); assertEquals(1, s.texts.size()); assertEquals(1, s.layers.size()); assertEquals(1, s.layouts.size()); assertEquals(1, s.hidden.size());
        Store.SLine circle = s.lines.get(1);
        assertTrue(circle.isCircle()); assertEquals(12.5, circle.param, 1e-9); assertEquals("DASHED", circle.ltype); assertEquals(25, circle.weight);
        assertTrue(s.lines.get(2).isLeader()); assertEquals("Pole 7", s.lines.get(2).text);
        for (Store.SLine l : s.lines) {   // no hatch keys in a 1.0.20 file: every default must be the empty hatch
            assertFalse(l.hatchSolid); assertEquals("", l.hatchPattern); assertEquals(0, l.hatchAngle, 1e-9); assertEquals(1, l.hatchScale, 1e-9);
            assertTrue(l.islands.isEmpty()); assertTrue(l.hatchDefs.isEmpty());
        }
        assertTrue(s.blocks.isEmpty()); assertTrue(s.inserts.isEmpty());
        s.save();   // saving from 1.0.21 must not lose the old data
        Store r = new Store(c);
        assertEquals(3, r.lines.size()); assertEquals(1, r.points.size()); assertEquals("Site A", r.projectName());
    }

    @Test public void hatchBlocksAndInsertsRoundTrip() {
        Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("crs", "UTM:38").commit();
        Store s = new Store(c);
        Store.SLine h = new Store.SLine(); h.crs = "UTM:38"; h.layer = "DRAW"; h.closed = true; h.kind = "H";
        h.pts.add(new double[]{0, 0}); h.pts.add(new double[]{10, 0}); h.pts.add(new double[]{10, 8}); h.pts.add(new double[]{0, 8});
        h.hatchPattern = "ANSI31"; h.hatchAngle = 45; h.hatchScale = 2.5;
        java.util.List<double[]> hole = new java.util.ArrayList<>(); hole.add(new double[]{2, 2}); hole.add(new double[]{4, 2}); hole.add(new double[]{4, 4});
        h.islands.add(hole); h.hatchDefs.add(new double[]{45, 0, 0, 0, 3.2, 0}); s.lines.add(h);
        Store.SLine solid = new Store.SLine(); solid.crs = "UTM:38"; solid.layer = "DRAW"; solid.closed = true; solid.kind = "H"; solid.hatchSolid = true;
        solid.pts.add(new double[]{20, 0}); solid.pts.add(new double[]{30, 0}); solid.pts.add(new double[]{30, 8}); s.lines.add(solid);
        Store.SBlk bk = new Store.SBlk("TREE"); Store.SLine m = new Store.SLine(); m.crs = "UTM:38"; m.layer = "0"; m.kind = "C"; m.param = 1.5; m.pts.add(new double[]{0, 0}); bk.members.add(m);
        Store.SIns nested = new Store.SIns(); nested.name = "SHRUB"; nested.e = 3; nested.n = 4; nested.sx = 2; nested.rot = 90; bk.inserts.add(nested);
        s.blocks.add(bk);
        Store.SIns top = new Store.SIns(); top.name = "TREE"; top.crs = "UTM:38"; top.e = 553000; top.n = 2734000; top.sx = 1; top.sy = 2; top.rot = 30; s.inserts.add(top);
        s.save();
        Store r = new Store(c);
        assertEquals(2, r.lines.size());
        Store.SLine rh = r.lines.get(0);
        assertTrue(rh.isHatch()); assertFalse(rh.hatchSolid); assertEquals("ANSI31", rh.hatchPattern); assertEquals(45, rh.hatchAngle, 1e-9); assertEquals(2.5, rh.hatchScale, 1e-9);
        assertEquals(1, rh.islands.size()); assertEquals(3, rh.islands.get(0).size());
        assertEquals(1, rh.hatchDefs.size()); assertEquals(6, rh.hatchDefs.get(0).length); assertEquals(3.2, rh.hatchDefs.get(0)[4], 1e-9);
        assertTrue(r.lines.get(1).hatchSolid);
        assertEquals(1, r.blocks.size()); assertEquals("TREE", r.blocks.get(0).name); assertEquals(1, r.blocks.get(0).members.size());
        assertEquals(1, r.blocks.get(0).inserts.size());
        Store.SIns rn = r.blocks.get(0).inserts.get(0);
        assertEquals("SHRUB", rn.name); assertEquals(3, rn.e, 1e-9); assertEquals(4, rn.n, 1e-9); assertEquals(2, rn.sx, 1e-9); assertEquals(90, rn.rot, 1e-9);
        assertEquals(1, r.inserts.size()); Store.SIns rt = r.inserts.get(0);
        assertEquals("TREE", rt.name); assertEquals(553000, rt.e, 1e-9); assertEquals(2, rt.sy, 1e-9); assertEquals(30, rt.rot, 1e-9);
    }
}
