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

/** Emulator renders for the 1.0.6 map labels: horizontal and vertical combos, tap card with Z and Code, settings card. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class LabelShotTest {
    @Test public void shots() throws Exception { run("en", "light", false); run("ar", "light", false); run("en", "light", true); run("ar", "light", true); }

    private static android.widget.ScrollView findScroll(View v) {
        if (v instanceof android.widget.ScrollView && v.isShown()) return (android.widget.ScrollView) v;
        if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) { android.widget.ScrollView r = findScroll(((android.view.ViewGroup) v).getChildAt(i)); if (r != null) return r; }
        return null;
    }
    private void run(String lang, String theme, boolean vertical) throws Exception {
        File dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        String pre = lang + "-" + (vertical ? "vertical-" : "horizontal-");
        File[] old = new File(org.robolectric.RuntimeEnvironment.getApplication().getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", lang).putString("theme", theme).putString("map", "street")
            .putBoolean("labNum", true).putBoolean("labZ", !lang.equals("ar") || vertical).putBoolean("labCode", vertical).putBoolean("labVertical", vertical).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        java.lang.reflect.Field f = MainActivity.class.getDeclaredField("store"); f.setAccessible(true);
        Store s = (Store) f.get(a);
        String[][] d = {{"12","553000","2734000","613.05","TREE"},{"13","553014","2734010","612.40","FENCE"},{"14","553030","2734030","","BM"},{"15","553006","2734024","611.90",""},{"16","553040","2734008","",""}};
        for (String[] r : d) { Store.SPoint p = new Store.SPoint(); p.name = r[0]; p.e = Double.parseDouble(r[1]); p.n = Double.parseDouble(r[2]); p.crs = "UTM:38"; p.hasZ = !r[3].isEmpty(); p.z = p.hasZ ? Double.parseDouble(r[3]) : 0; p.code = r[4]; s.points.add(p); }
        Method m = MainActivity.class.getDeclaredMethod("refreshAll"); m.setAccessible(true); m.invoke(a);
        Method sel = MainActivity.class.getDeclaredMethod("select", int.class); sel.setAccessible(true); sel.invoke(a, 0);
        Method st = MainActivity.class.getDeclaredMethod("showTab", int.class); st.setAccessible(true);
        st.invoke(a, 0);
        double[] ll = s.points.get(1).latLon(); a.map.getController().setZoom(20.0); a.map.getController().setCenter(new org.osmdroid.util.GeoPoint(ll[0], ll[1]));
        shot(a, dir, pre + "map_card");
        st.invoke(a, 3);
        android.widget.ScrollView ssv = findScroll(a.getWindow().getDecorView());
        if (ssv != null) { ssv.scrollTo(0, 0); shot(a, dir, pre + "settings_top"); ssv.scrollTo(0, ssv.getChildAt(0).getHeight() / 2); shot(a, dir, pre + "settings_mid"); }
    }
    private static void shot(MainActivity a, File dir, String n) throws Exception {
        View v = a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1080, 2280);
        Bitmap b = Bitmap.createBitmap(1080, 2280, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File(dir, n + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}
