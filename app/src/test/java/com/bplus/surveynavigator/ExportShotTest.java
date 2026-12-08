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

/** Renders today's export dialogs (emulator render, not a device). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ExportShotTest {
    @Test public void shots() throws Exception { run("en", "light"); run("ar", "light"); run("en", "dark"); run("ar", "dark"); }
    private void run(String lang, String theme) throws Exception {
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().putString("lang", lang).putString("theme", theme).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        Store.SPoint p = new Store.SPoint(); p.name = "P1"; p.e = 553000; p.n = 2734000; p.crs = "UTM:38"; p.layer = ""; a.store.points.add(p);
        Method m = MainActivity.class.getDeclaredMethod("cadExportChoice"); m.setAccessible(true); m.invoke(a); shot(lang + "-" + theme + "-cad");
        Method f = MainActivity.class.getDeclaredMethod("exportFlow"); f.setAccessible(true); f.invoke(a); shot(lang + "-" + theme + "-points");
        org.robolectric.shadows.ShadowDialog.getLatestDialog().dismiss();
        UpdateRules.Offer o = new UpdateRules.Offer("1.0.2", "https://example.invalid/a.apk", "https://example.invalid/s.txt", "");
        Method u = MainActivity.class.getDeclaredMethod("updateSheet", UpdateRules.Offer.class); u.setAccessible(true); u.invoke(a, o); shot(lang + "-" + theme + "-update");
    }
    private static void shot(String n) throws Exception {
        File dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        View v = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.AT_MOST));
        int hh = Math.max(v.getMeasuredHeight(), 100); v.layout(0, 0, 1000, hh);
        Bitmap b = Bitmap.createBitmap(1000, hh, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File(dir, n + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}
