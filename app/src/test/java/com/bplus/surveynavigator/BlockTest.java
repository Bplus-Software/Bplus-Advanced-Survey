// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** Blocks (approved Dec 9): DXF BLOCKS + INSERT read, relative members, store JSON round trip, place with undo. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class BlockTest {
    static final String DXF =
        "0\nSECTION\n2\nBLOCKS\n" +
        "0\nBLOCK\n8\n0\n2\nTREE\n70\n0\n10\n5.0\n20\n5.0\n" +
        "0\nLINE\n8\n0\n10\n4.0\n20\n5.0\n11\n6.0\n21\n5.0\n" +
        "0\nCIRCLE\n8\n0\n10\n5.0\n20\n6.0\n40\n1.0\n" +
        "0\nENDBLK\n8\n0\n" +
        "0\nENDSEC\n0\nSECTION\n2\nENTITIES\n" +
        "0\nINSERT\n8\nPLANTS\n2\nTREE\n10\n100.0\n20\n200.0\n41\n2.0\n42\n2.0\n50\n30.0\n" +
        "0\nENDSEC\n0\nEOF\n";

    @Test public void readsBlocksAndInserts() {
        Importer.Result r = Importer.parseDxf(DXF);
        assertEquals(1, r.blocks.size());
        Importer.Block b = r.blocks.get(0);
        assertEquals("TREE", b.name);
        assertEquals(5.0, b.bx, 1e-9); assertEquals(5.0, b.by, 1e-9);
        assertEquals(2, b.lines.size());
        assertEquals(1, r.inserts.size());
        Importer.Ins i = r.inserts.get(0);
        assertEquals("TREE", i.name); assertEquals("PLANTS", i.layer);
        assertEquals(100.0, i.x, 1e-9); assertEquals(2.0, i.sx, 1e-9); assertEquals(30.0, i.rot, 1e-9);
        assertTrue("block members are not loose entities", r.lines.isEmpty());
    }

    private MainActivity app() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").commit();
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    @Test public void jsonRoundTripAndPlace() {
        MainActivity a = app();
        Store.SBlk bk = new Store.SBlk("TREE");
        Store.SLine m = new Store.SLine(); m.crs = "UTM:38"; m.layer = ""; m.kind = "";
        m.pts.add(new double[]{-1, 0}); m.pts.add(new double[]{1, 0});
        bk.members.add(m);
        a.store.blocks.add(bk);
        a.cad.placeBlock("TREE");
        assertEquals(1, a.store.inserts.size());
        assertEquals("TREE", a.store.inserts.get(0).name);
        assertEquals(1.0, a.store.inserts.get(0).sx, 1e-9);
        a.store.edited(); a.store.saveView();
        Store fresh = new Store(a);
        assertEquals(1, fresh.blocks.size());
        assertEquals("TREE", fresh.blocks.get(0).name);
        assertEquals(2, fresh.blocks.get(0).members.get(0).pts.size());
        assertEquals(1, fresh.inserts.size());
        a.store.undo();
        assertTrue("one undo removes the placed insert", a.store.inserts.isEmpty());
    }
}
