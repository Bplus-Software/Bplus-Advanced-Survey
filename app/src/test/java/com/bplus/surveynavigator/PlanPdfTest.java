// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/** PlanPdf (approved Dec 12): the production draw() core rendered to a Bitmap - Arabic labels,
    mixed names, fit-geometry, markers and title. The PdfDocument emission wrapper is device-only
    (no pdfium in the local sandbox) and stays on the device checklist. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PlanPdfTest {
    private static List<Store.SPoint> pts() {
        List<Store.SPoint> ps = new ArrayList<>();
        Store.SPoint p1 = new Store.SPoint(); p1.name = "نقطة 1"; p1.e = 553000.5; p1.n = 2734000.25; p1.z = 612.5; p1.hasZ = true; p1.crs = "UTM:38"; ps.add(p1);
        Store.SPoint p2 = new Store.SPoint(); p2.name = "BM-East"; p2.e = 553120.75; p2.n = 2734080.5; p2.crs = "UTM:38"; ps.add(p2);
        Store.SPoint p3 = new Store.SPoint(); p3.name = "بوابة 3"; p3.e = 553060.0; p3.n = 2734160.0; p3.crs = "UTM:38"; ps.add(p3);
        return ps;
    }
    private static List<Store.SLine> lines() {
        List<Store.SLine> ls = new ArrayList<>();
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.closed = true;
        l.pts.add(new double[]{552980, 2733980}); l.pts.add(new double[]{553140, 2733980}); l.pts.add(new double[]{553140, 2734180}); l.pts.add(new double[]{552980, 2734180});
        ls.add(l);
        return ls;
    }
    private static List<Store.SText> texts() {
        List<Store.SText> ts = new ArrayList<>();
        Store.SText t1 = new Store.SText(); t1.crs = "UTM:38"; t1.text = "شارع الملك فهد King Fahd Rd"; t1.e = 553040; t1.n = 2734040; t1.h = 3; ts.add(t1);
        Store.SText t2 = new Store.SText(); t2.crs = "UTM:38"; t2.text = "قطعة 12-B مساحة ٨٥٠ م٢"; t2.e = 553020; t2.n = 2734120; t2.h = 2.5; ts.add(t2);
        return ts;
    }

    @Test public void rendersArabicPlan() throws Exception {
        render("render-planpdf-ar");
    }
    @Test public void rendersLatinPlan() throws Exception {
        List<Store.SText> ts = new ArrayList<>();
        Store.SText t1 = new Store.SText(); t1.crs = "UTM:38"; t1.text = "Boundary survey - plot 12-B"; t1.e = 553040; t1.n = 2734040; t1.h = 3; ts.add(t1);
        renderWith(textsOverride(ts), "render-planpdf-en");
    }
    private static List<Store.SText> textsOverride(List<Store.SText> t) { return t; }

    private void render(String name) throws Exception { renderWith(texts(), name); }
    private void renderWith(List<Store.SText> ts, String name) throws Exception {
        int pw = 842, ph = 595;   // A4L
        Bitmap b = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888);
        PlanPdf.draw(new Canvas(b), pts(), lines(), ts, Crs.fromKey("UTM:38"), 297, 210, 0, "موقع العليا - Al Olaya site");
        int nonWhite = 0;
        for (int y = 0; y < ph; y += 3) for (int x = 0; x < pw; x += 3) if (b.getPixel(x, y) != 0xFFFFFFFF) nonWhite++;
        assertTrue("page has ink", nonWhite > 500);
        try (FileOutputStream o = new FileOutputStream(new File(name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    @Test public void fixedScaleAnnotates() throws Exception {
        int pw = 842, ph = 595;
        Bitmap b = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888);
        PlanPdf.draw(new Canvas(b), pts(), lines(), texts(), Crs.fromKey("UTM:38"), 297, 210, 500, "Scale check");
        // bottom-left corner carries the 1:500 note: expect ink in that region
        int ink = 0;
        for (int y = ph - 40; y < ph; y++) for (int x = 20; x < 200; x++) if (b.getPixel(x, y) != 0xFFFFFFFF) ink++;
        assertTrue("1:500 annotation drawn", ink > 20);
    }

    @Test public void emptyDrawingDoesNotCrash() {
        int pw = 842, ph = 595;
        Bitmap b = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888);
        PlanPdf.draw(new Canvas(b), new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), Crs.fromKey("UTM:38"), 297, 210, 0, "Empty");
    }
}
