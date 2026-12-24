// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;

/** Renders the import sheets (emulator render, not a device). Run alone: -Dshots=/path. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ImportShotTest {
    @Test public void shots() throws Exception {
        run("en", "light"); run("ar", "light"); run("en", "dark"); run("ar", "dark");
    }
    private void run(String lang, String theme) throws Exception {
        File dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().putString("lang", lang).putString("theme", theme).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        Method cad = MainActivity.class.getDeclaredMethod("dxfDestinationSheet", Importer.Result.class, String.class, String.class, String.class); cad.setAccessible(true);
        Method dwg = MainActivity.class.getDeclaredMethod("dwgDestinationSheet", Importer.Result.class, String.class, String.class, int.class, String.class); dwg.setAccessible(true);
        Method pts = MainActivity.class.getDeclaredMethod("pointsDialog", String.class, String.class); pts.setAccessible(true);
        Importer.Result r = new Importer.Result();
        for (int i = 1; i <= 5; i++) r.points.add(new Importer.Pt("P" + i, 535700 + i, 2369800 + i, 0));
        Importer.Line l = new Importer.Line(); l.layer = "A"; l.pts.add(new double[]{0, 0}); l.pts.add(new double[]{1, 1}); r.lines.add(l);
        cad.invoke(a, r, "site_plan.dxf", lang.equals("ar") ? "1 ك.ب" : "1 KB", a.store.currentId()); shot(lang + "-" + theme + "-1-dxf");
        dwg.invoke(a, r, "survey.dwg", lang.equals("ar") ? "12 ك.ب" : "12 KB", 0, a.store.currentId()); shot(lang + "-" + theme + "-2-dwg");
        pts.invoke(a, "name,N,E\nP1,2369896.40,535710.25\nP2,2369986.10,535717.40\nP3,2370076.00,535724.90\nbad,x\n", "points.csv"); shot(lang + "-" + theme + "-3-csv");
    }
    private static void shot(String n) throws Exception {
        View v = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.AT_MOST));
        int hh = Math.max(v.getMeasuredHeight(), 100); v.layout(0, 0, 1080, hh);
        Bitmap b = Bitmap.createBitmap(1080, hh, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File(System.getProperty("shots", "/tmp/shots"), n + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}
