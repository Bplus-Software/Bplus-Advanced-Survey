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
import java.util.HashSet;

/** Emulator render: points imported (through finishImport, the fixed path) with Z and code show elevation on the map. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ImportZShotTest {
    @Test public void shots() throws Exception { run("en"); run("ar"); }

    private void run(String lang) throws Exception {
        File dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        File[] old = new File(org.robolectric.RuntimeEnvironment.getApplication().getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", lang).putString("theme", "light").putString("map", "street")
            .putBoolean("labNum", true).putBoolean("labZ", true).putBoolean("labCode", true).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        java.lang.reflect.Field f = MainActivity.class.getDeclaredField("store"); f.setAccessible(true);
        Store s = (Store) f.get(a);
        Importer.Result r = new Importer.Result();
        String[][] d = {{"12","553000","2734000","613.05","TREE"},{"13","553014","2734010","612.40","FENCE"},{"14","553030","2734030","","BM"}};
        for (String[] x : d) { boolean hz = !x[3].isEmpty();
            Importer.Pt p = new Importer.Pt(x[0], Double.parseDouble(x[1]), Double.parseDouble(x[2]), hz ? Double.parseDouble(x[3]) : 0).hasZ(hz);
            p.layer = "0"; p.code = x[4]; r.points.add(p); }
        Method m = MainActivity.class.getDeclaredMethod("finishImport", Importer.Result.class, String.class, java.util.Set.class, Crs.class);
        m.setAccessible(true); m.invoke(a, r, "survey.csv", new HashSet<String>() {{ add("0"); }}, Crs.fromKey("UTM:38"));
        Method sel = MainActivity.class.getDeclaredMethod("select", int.class); sel.setAccessible(true); sel.invoke(a, 0);
        Method st = MainActivity.class.getDeclaredMethod("showTab", int.class); st.setAccessible(true); st.invoke(a, 0);
        double[] ll = s.points.get(1).latLon(); a.map.getController().setZoom(20.0); a.map.getController().setCenter(new org.osmdroid.util.GeoPoint(ll[0], ll[1]));
        View v = a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1080, 2280);
        Bitmap b = Bitmap.createBitmap(1080, 2280, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File(dir, lang + "-importz-map.png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}
