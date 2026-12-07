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
import org.robolectric.shadows.ShadowDialog;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Renders the conversion sheet: single point, point list, all project points (emulator render, not a device). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w393dp-h851dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ConvShotTest {
    @Test public void shots() throws Exception { run("en", "light"); run("ar", "light"); run("en", "dark"); run("ar", "dark"); }

    private void run(String lang, String theme) throws Exception {
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().putString("lang", lang).putString("theme", theme).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        Field fm = ConvertUi.class.getDeclaredField("mode"); fm.setAccessible(true);
        Method mp = ConvertUi.class.getDeclaredMethod("parseList", String.class); mp.setAccessible(true);
        Method mc = ConvertUi.class.getDeclaredMethod("convert"); mc.setAccessible(true);
        Field f1 = ConvertUi.class.getDeclaredField("f1"); f1.setAccessible(true);
        Field f2 = ConvertUi.class.getDeclaredField("f2"); f2.setAccessible(true);

        // single point with a result
        ConvertUi cv = new ConvertUi(a); cv.open();
        ((android.widget.EditText) f1.get(cv)).setText("24.713600");
        ((android.widget.EditText) f2.get(cv)).setText("46.675300");
        mc.invoke(cv);
        shot(ShadowDialog.getLatestDialog().getWindow().getDecorView(), lang + "-" + theme + "-convert-single", 1080, 2400);

        // point list with pasted rows
        ConvertUi cl = new ConvertUi(a); fm.setInt(cl, 1); cl.open();
        mp.invoke(cl, "P1, 24.713600, 46.675300\nP2, 24.714150, 46.676100\nP3, 24.712800, 46.674900\n");
        shot(ShadowDialog.getLatestDialog().getWindow().getDecorView(), lang + "-" + theme + "-convert-list", 1080, 2400);

        // all project points
        ConvertUi cb = new ConvertUi(a); fm.setInt(cb, 2); cb.open();
        shot(ShadowDialog.getLatestDialog().getWindow().getDecorView(), lang + "-" + theme + "-convert-all", 1080, 1600);
    }

    private static void shot(View v, String n, int w, int maxH) throws Exception {
        File dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(maxH, View.MeasureSpec.AT_MOST));
        int hh = Math.max(v.getMeasuredHeight(), 100); v.layout(0, 0, w, hh);
        Bitmap b = Bitmap.createBitmap(w, hh, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File(dir, n + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}
