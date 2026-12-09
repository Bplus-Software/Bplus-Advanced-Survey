// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** Layers (approved Dec 9): add / rename / delete with entity migration, JSON round trip, ByLayer style resolution. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class LayerTest {
    private MainActivity app() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").commit();
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }
    private Store.SLine line(String layer) {
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.layer = layer; l.kind = "";
        l.pts.add(new double[]{553000, 2734000}); l.pts.add(new double[]{553010, 2734000});
        return l;
    }

    @Test public void addRenameDelete() {
        MainActivity a = app();
        assertTrue(a.cad.addLayer("Walls"));
        assertFalse("duplicate refused", a.cad.addLayer("Walls"));
        assertFalse("empty refused", a.cad.addLayer("  "));
        a.store.lines.add(line("Walls"));
        assertTrue(a.cad.renameLayer("Walls", "WALLS2"));
        assertEquals("WALLS2", a.store.lines.get(0).layer);
        assertNotNull(a.store.layerDef("WALLS2"));
        assertFalse("rename onto an entity layer refused", a.cad.renameLayer("WALLS2", "WALLS2"));
        a.cad.deleteLayer("WALLS2");
        assertNull(a.store.layerDef("WALLS2"));
        assertEquals("entities fall back to the default layer", "", a.store.lines.get(0).layer);
        a.store.undo();
        assertEquals("one undo restores the layer", "WALLS2", a.store.lines.get(0).layer);
        assertNotNull(a.store.layerDef("WALLS2"));
    }

    @Test public void jsonRoundTrip() {
        MainActivity a = app();
        a.cad.addLayer("Road");
        a.cad.setLayerProp("Road", 3, "DASHED", 50);
        Store.SLine l = line("Road"); l.ltype = "DOTTED"; l.weight = 35; a.store.lines.add(l);
        a.store.edited(); a.store.saveView();                       // persist the project file
        Store fresh = new Store(a);                                 // a new store over the same files sees the saved state
        Store.SLayer d = fresh.layerDef("Road");
        assertNotNull(d); assertEquals(3, d.color); assertEquals("DASHED", d.ltype); assertEquals(50, d.weight);
        assertEquals(1, fresh.lines.size());
        assertEquals("DOTTED", fresh.lines.get(0).ltype);
        assertEquals(35, fresh.lines.get(0).weight);
    }

    @Test public void dashPatterns() {
        assertNull(Store.dashFor("CONTINUOUS", 2));
        assertNull(Store.dashFor("", 2));
        assertNotNull(Store.dashFor("DASHED", 2));
        assertNotNull(Store.dashFor("DOTTED", 2));
        assertNotNull(Store.dashFor("DASHDOT", 2));
        assertNotNull(Store.dashFor("CENTER", 2));
    }
}
