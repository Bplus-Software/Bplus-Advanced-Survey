// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import java.io.File;
import java.io.FileOutputStream;

/** Elevation profile axes + grid (approved Dec 11): adaptive elevation step, 50 m distance lines, render proof. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ElevGridTest {
    private MainActivity app() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").commit();
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    @Test public void adaptiveStep() {
        assertEquals(0.5, CadUi.gridStep(2.21), 1e-9);    // the approved preview case: 71/71.5/72/72.5/73
        assertEquals(0.1, CadUi.gridStep(0.5), 1e-9);
        assertEquals(0.2, CadUi.gridStep(1.1), 1e-9);
        assertEquals(1.0, CadUi.gridStep(5.4), 1e-9);
        assertEquals(2.0, CadUi.gridStep(8.0), 1e-9);
        assertEquals(10.0, CadUi.gridStep(45.0), 1e-9);
        assertEquals(100.0, CadUi.gridStep(600.0), 1e-9);
    }

    @Test public void labels() {
        assertEquals("71", CadUi.gridLbl(71.0, 0.5));
        assertEquals("71.5", CadUi.gridLbl(71.5, 0.5));
        assertEquals("72", CadUi.gridLbl(72.0, 1.0));
        assertEquals("95", CadUi.gridLbl(95.0, 5.0));
    }

    @Test public void rendersAxesAndGrid() throws Exception { render("light"); render("dark"); }

    private void render(String theme) throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", theme).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.kind = "";
        l.pts.add(new double[]{553000, 2734000}); l.pts.add(new double[]{553295.51, 2734000});   // 295.51 m east, like the approved preview
        for (int i = 0; i < 66; i++) {   // 66 Z points, 70.90..73.11 bell, like his screenshot
            double t = i / 65.0;
            Store.SPoint p = new Store.SPoint(); p.name = "Z" + i; p.crs = "UTM:38"; p.layer = "";
            p.e = 553000 + t * 295.51; p.n = 2734001; p.hasZ = true;
            p.z = 70.90 + 2.21 * Math.pow(Math.sin(Math.PI * t), 1.2);
            a.store.points.add(p);
        }
        a.cad.elevSheet(l);
        View v = ShadowDialog.getLatestDialog().getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.AT_MOST));
        int w = v.getMeasuredWidth(), h = v.getMeasuredHeight();
        v.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));

        int line = a.ui.sub, card = a.ui.card, prim = a.ui.primary;
        int gridR = blend(line, card, 90, 16), gridG = blend(line, card, 90, 8), gridB = blend(line, card, 90, 0);
        int gridHits = 0, axisHits = 0, curveHits = 0, textHits = 0;
        for (int y = 0; y < h; y += 2) for (int x = 0; x < w; x += 2) {
            int px = b.getPixel(x, y);
            if (near(px, gridR, gridG, gridB, 14)) gridHits++;
            if (near(px, (line >> 16) & 255, (line >> 8) & 255, line & 255, 20)) axisHits++;
            if (near(px, (prim >> 16) & 255, (prim >> 8) & 255, prim & 255, 26)) curveHits++;
        }
        // dim label pixels in the left gutter (Y labels) and under the baseline (X labels)
        for (int y = 0; y < h; y++) for (int x = 0; x < a.ui.dp(70); x++) { int px = b.getPixel(x, y); if (px != card && near(px, (a.ui.sub >> 16) & 255, (a.ui.sub >> 8) & 255, a.ui.sub & 255, 30)) textHits++; }
        assertTrue("grid drawn, hits=" + gridHits, gridHits > 150);
        assertTrue("axes drawn, hits=" + axisHits, axisHits > 60);
        assertTrue("curve drawn, hits=" + curveHits, curveHits > 100);
        assertTrue("labels drawn, hits=" + textHits, textHits > 20);
        try (FileOutputStream o = new FileOutputStream(new File("render-elev-grid-" + theme + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
    private static int blend(int fg, int bg, int alpha, int shift) {
        int f = (fg >> shift) & 255, g = (bg >> shift) & 255;
        return (f * alpha + g * (255 - alpha)) / 255;
    }
    private static boolean near(int px, int r, int g, int bl, int tol) {
        return Math.abs(((px >> 16) & 255) - r) <= tol && Math.abs(((px >> 8) & 255) - g) <= tol && Math.abs((px & 255) - bl) <= tol;
    }
}
