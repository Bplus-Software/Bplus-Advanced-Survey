// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import org.junit.Test;
import java.util.ArrayList;
import java.util.List;

/** DXF layer round trip (approved Dec 9): LAYER table writes colour + linetype + weight, entities write 6/370, import reads them back. */
public class DxfLayerTest {
    private Store.SLine line(String layer) {
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.layer = layer; l.kind = "";
        l.pts.add(new double[]{553000, 2734000}); l.pts.add(new double[]{553010, 2734000});
        return l;
    }

    @Test public void layerTableWritesStyle() {
        List<Store.SLine> lines = new ArrayList<>(); lines.add(line("ROAD"));
        List<Store.SLayer> defs = new ArrayList<>();
        Store.SLayer d = new Store.SLayer("ROAD"); d.color = 3; d.ltype = "DASHED"; d.weight = 50; defs.add(d);
        String dxf = Exporter.dxf2000(new ArrayList<>(), lines, new ArrayList<>(), Crs.fromKey("UTM:38"), false, true, -1, 0, defs);
        int li = dxf.indexOf("LAYER\n2\nROAD");
        assertTrue(li > 0);
        String rec = dxf.substring(li, dxf.indexOf("0\nLAYER", li + 5) > 0 ? dxf.indexOf("0\nLAYER", li + 5) : dxf.indexOf("0\nENDTAB", li));
        assertTrue("layer colour 3", rec.contains("62\n3\n"));
        assertTrue("layer linetype DASHED", rec.contains("6\nDASHED\n"));
        assertTrue("layer weight 50", rec.contains("370\n50\n"));
    }

    @Test public void entityWritesLtypeWeight() {
        List<Store.SLine> lines = new ArrayList<>();
        Store.SLine l = line("ROAD"); l.ltype = "DOTTED"; l.weight = 70; lines.add(l);
        String dxf = Exporter.dxf2000(new ArrayList<>(), lines, new ArrayList<>(), Crs.fromKey("UTM:38"), false, true, -1, 0);
        assertTrue(dxf.contains("6\nDOTTED\n"));
        assertTrue(dxf.contains("370\n70\n"));
        // ByLayer entity writes neither
        lines.set(0, line("ROAD"));
        String dxf2 = Exporter.dxf2000(new ArrayList<>(), lines, new ArrayList<>(), Crs.fromKey("UTM:38"), false, true, -1, 0);
        assertFalse(dxf2.contains("370\n"));
        assertFalse(dxf2.substring(dxf2.indexOf("2\nENTITIES")).contains("\n6\nDOTTED"));
    }

    @Test public void importReadsThemBack() {
        List<Store.SLine> lines = new ArrayList<>();
        Store.SLine l = line("ROAD"); l.ltype = "DASHDOT"; l.weight = 25; lines.add(l);
        List<Store.SLayer> defs = new ArrayList<>();
        Store.SLayer d = new Store.SLayer("ROAD"); d.color = 5; d.ltype = "CENTER"; d.weight = 100; defs.add(d);
        String dxf = Exporter.dxf2000(new ArrayList<>(), lines, new ArrayList<>(), Crs.fromKey("UTM:38"), false, true, -1, 0, defs);
        Importer.Result r = Importer.parseDxf(dxf);
        assertEquals(1, r.lines.size());
        assertEquals("DASHDOT", r.lines.get(0).ltype);
        assertEquals(25, r.lines.get(0).weight);
        Importer.LayerSt ls = r.layerStyles.get("ROAD");
        assertNotNull(ls);
        assertEquals("CENTER", ls.ltype);
        assertEquals(100, ls.weight);
    }
}
