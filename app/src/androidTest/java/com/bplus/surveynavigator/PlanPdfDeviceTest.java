// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.content.Context;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;

/** On-device checks (CI emulator, Dec 12): real pdfium emits the Arabic plan PDF, and the seeded
    legacy 1.0.32 project survives the upgrade with Z and unknown provenance intact. */
@RunWith(AndroidJUnit4.class)
public class PlanPdfDeviceTest {
    @Test public void arabicPdfEmitsOnDevice() throws Exception {
        List<Store.SPoint> ps = new ArrayList<>();
        Store.SPoint p1 = new Store.SPoint(); p1.name = "نقطة 1"; p1.e = 553000.5; p1.n = 2734000.25; p1.z = 612.5; p1.hasZ = true; p1.crs = "UTM:38"; ps.add(p1);
        Store.SPoint p2 = new Store.SPoint(); p2.name = "BM-East"; p2.e = 553120.75; p2.n = 2734080.5; p2.crs = "UTM:38"; ps.add(p2);
        List<Store.SLine> ls = new ArrayList<>();
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.closed = true;
        l.pts.add(new double[]{552980, 2733980}); l.pts.add(new double[]{553140, 2733980}); l.pts.add(new double[]{553140, 2734180}); l.pts.add(new double[]{552980, 2734180});
        ls.add(l);
        List<Store.SText> ts = new ArrayList<>();
        Store.SText t1 = new Store.SText(); t1.crs = "UTM:38"; t1.text = "شارع الملك فهد King Fahd Rd"; t1.e = 553040; t1.n = 2734040; t1.h = 3; ts.add(t1);
        Store.SText t2 = new Store.SText(); t2.crs = "UTM:38"; t2.text = "قطعة 12-B مساحة ٨٥٠ م٢"; t2.e = 553020; t2.n = 2734120; t2.h = 2.5; ts.add(t2);

        byte[] pdf = PlanPdf.build(ps, ls, ts, Crs.fromKey("UTM:38"), 297, 210, 0, "موقع العليا - Al Olaya site");
        assertTrue("pdf has real size", pdf.length > 8000);
        assertEquals("%PDF-1.", new String(new byte[]{pdf[0], pdf[1], pdf[2], pdf[3], pdf[4], pdf[5], pdf[6]}, "ISO-8859-1"));   // pdfium writes %PDF-1.x
        Context c = ApplicationProvider.getApplicationContext();
        File out = new File(c.getExternalFilesDir(null), "device-arabic-plan.pdf");
        try (FileOutputStream o = new FileOutputStream(out)) { o.write(pdf); }
        assertTrue(out.length() == pdf.length);
    }

    @Test public void legacyProjectSurvivesUpgrade() {
        Context c = ApplicationProvider.getApplicationContext();
        Store s = new Store(c);
        assertFalse(s.badProject);
        assertEquals("Riyadh Site", s.projectName());
        assertEquals(3, s.points.size());
        assertTrue(s.points.get(0).hasZ); assertEquals(612.5, s.points.get(0).z, 1e-9);
        assertTrue(s.points.get(1).hasZ); assertEquals(0.0, s.points.get(1).z, 1e-9);   // valid Z=0
        assertFalse(s.points.get(2).hasZ);
        for (Store.SPoint p : s.points) { assertEquals("", p.zs); assertEquals("", p.zg); }
    }
}
