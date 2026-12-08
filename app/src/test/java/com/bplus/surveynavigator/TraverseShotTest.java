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
import java.util.List;

/** Renders the traverse input and results sheets (emulator render, not a device). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TraverseShotTest {
    @Test public void shots() throws Exception { run("en", "light"); run("ar", "light"); run("en", "dark"); run("ar", "dark"); }

    @SuppressWarnings("unchecked")
    private void run(String lang, String theme) throws Exception {
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().putString("lang", lang).putString("theme", theme).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        TraverseUi t = new TraverseUi(a);
        t.open();
        shot(ShadowDialog.getLatestDialog().getWindow().getDecorView(), lang + "-" + theme + "-traverse-input", 1080, 2400);

        // mockup example: closed loop, four ~90 deg angles, 100 m legs, small misclosure
        Field fo = TraverseUi.class.getDeclaredField("obs"); fo.setAccessible(true);
        List<Traverse.Obs> obs = (List<Traverse.Obs>) fo.get(t);
        obs.clear();
        obs.add(new Traverse.Obs("A", Traverse.dmsToSec(89, 59, 50), 100.24));
        obs.add(new Traverse.Obs("B", Traverse.dmsToSec(90, 0, 12), 99.87));
        obs.add(new Traverse.Obs("C", Traverse.dmsToSec(90, 0, 5), 100.11));
        obs.add(new Traverse.Obs("D", Traverse.dmsToSec(89, 59, 58), 100.03));
        setD(t, "startE", 535710.250); setD(t, "startN", 2369896.400); setD(t, "startAz", 45.0);
        Method m = TraverseUi.class.getDeclaredMethod("compute"); m.setAccessible(true); m.invoke(t);
        shot(ShadowDialog.getLatestDialog().getWindow().getDecorView(), lang + "-" + theme + "-traverse-result", 1080, 2600);
    }

    private static void setD(Object o, String f, double v) throws Exception { Field fd = o.getClass().getDeclaredField(f); fd.setAccessible(true); fd.setDouble(o, v); }

    private static void shot(View v, String n, int w, int maxH) throws Exception {
        File dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(maxH, View.MeasureSpec.AT_MOST));
        int hh = Math.max(v.getMeasuredHeight(), 100); v.layout(0, 0, w, hh);
        Bitmap b = Bitmap.createBitmap(w, hh, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File(dir, n + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}
