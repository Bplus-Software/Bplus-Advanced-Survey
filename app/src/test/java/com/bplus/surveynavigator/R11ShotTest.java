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

/** Renders the 1.0.11 sheets: snap settings, draw tools, layouts+print (emulator render, not a device). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class R11ShotTest {
    @Test public void shots() throws Exception { run("en", "light"); run("ar", "light"); run("en", "dark"); run("ar", "dark"); }
    private void run(String lang, String theme) throws Exception {
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().putString("lang", lang).putString("theme", theme).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        invoke(a.cad, "snapSheet");
        shot(org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView(), lang + "-" + theme + "-r11-snap", 1080, 2000);
        invoke(a.cad, "drawSheet");
        shot(org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView(), lang + "-" + theme + "-r11-draw", 1080, 1600);
        Method m = MainActivity.class.getDeclaredMethod("layoutsSheet"); m.setAccessible(true); m.invoke(a);
        shot(org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView(), lang + "-" + theme + "-r11-layouts", 1080, 1800);
    }
    private static void invoke(Object o, String name) throws Exception { Method m = o.getClass().getDeclaredMethod(name); m.setAccessible(true); m.invoke(o); }
    private static void shot(View v, String n, int w, int maxH) throws Exception {
        File dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(maxH, View.MeasureSpec.AT_MOST));
        int hh = Math.max(v.getMeasuredHeight(), 100); v.layout(0, 0, w, hh);
        Bitmap b = Bitmap.createBitmap(w, hh, Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        FileOutputStream f = new FileOutputStream(new File(dir, n + ".png"));
        b.compress(Bitmap.CompressFormat.PNG, 100, f); f.close();
    }
}
