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

/** Renders the Tools tab and the Layers sheet (emulator render, not a device). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ToolsShotTest {
    @Test public void shots() throws Exception { run("en", "light"); run("ar", "light"); run("en", "dark"); run("ar", "dark"); }
    private void run(String lang, String theme) throws Exception {
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().putString("lang", lang).putString("theme", theme).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        Method st = MainActivity.class.getDeclaredMethod("showTab", int.class); st.setAccessible(true); st.invoke(a, 2);
        shot(a.getWindow().getDecorView(), lang + "-" + theme + "-tools", 1080, 2200);
        Method cl = MainActivity.class.getDeclaredMethod("chooseLayers", Importer.Result.class, String.class); cl.setAccessible(true);
        Importer.Result r = new Importer.Result();
        String[] L = {"0", "PTS", "BOUNDARY", "TEXT"};
        for (String n : L) { Importer.Pt p = new Importer.Pt("P", 1, 2, 0); p.layer = n; r.points.add(p); }
        Importer.Line l = new Importer.Line(); l.layer = "BOUNDARY"; l.pts.add(new double[]{0, 0}); l.pts.add(new double[]{1, 1}); r.lines.add(l);
        cl.invoke(a, r, "site_plan.dxf");
        shot(org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView(), lang + "-" + theme + "-layers", 1080, 2000);
    }
    private static void shot(View v, String n, int w, int maxH) throws Exception {
        File dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(maxH, View.MeasureSpec.AT_MOST));
        int hh = Math.max(v.getMeasuredHeight(), 100); v.layout(0, 0, w, hh);
        Bitmap b = Bitmap.createBitmap(w, hh, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File(dir, n + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}
