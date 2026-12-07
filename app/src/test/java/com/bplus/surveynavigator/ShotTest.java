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

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ShotTest {
    @Test public void shots() throws Exception {
        File dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().putString("lang", "ar").putString("map", "street").commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        java.lang.reflect.Field f = MainActivity.class.getDeclaredField("store"); f.setAccessible(true);
        Store s = (Store) f.get(a);
        { View v = a.getWindow().getDecorView();
          v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1080, 2280);
          Bitmap b0 = Bitmap.createBitmap(1080, 2280, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b0));
          try (FileOutputStream o = new FileOutputStream(new File(dir, "empty.png"))) { b0.compress(Bitmap.CompressFormat.PNG, 100, o); } }
        String[][] d = {{"1","553000","2734000"},{"2","553060","2734010"},{"3","553070","2734070"},{"4","553005","2734060"}};
        for (String[] r : d) { Store.SPoint p = new Store.SPoint(); p.name = "P" + r[0]; p.e = Double.parseDouble(r[1]); p.n = Double.parseDouble(r[2]); p.z = 600; p.crs = "UTM:38"; s.points.add(p); }
        Method m = MainActivity.class.getDeclaredMethod("refreshAll"); m.setAccessible(true); m.invoke(a);
        Method st = MainActivity.class.getDeclaredMethod("showTab", int.class); st.setAccessible(true);
        Method sel = MainActivity.class.getDeclaredMethod("select", int.class); sel.setAccessible(true); sel.invoke(a, 2);
        android.location.Location loc = new android.location.Location("gps");
        double[] ll = s.points.get(2).latLon(); loc.setLatitude(ll[0] - 0.0002); loc.setLongitude(ll[1] - 0.0002); loc.setAccuracy(3.8f);
        a.onLocationChanged(loc);
        Method gd = MainActivity.class.getDeclaredMethod("setGuiding", boolean.class); gd.setAccessible(true);
        Method cs = null; for (Method mm : MainActivity.class.getDeclaredMethods()) if (mm.getName().equals("crsSheet")) { cs = mm; cs.setAccessible(true); }
        java.lang.reflect.Field gmF = MainActivity.class.getDeclaredField("guideMap"); gmF.setAccessible(true);
        Method am = MainActivity.class.getDeclaredMethod("applyMode"); am.setAccessible(true);
        Method ug = MainActivity.class.getDeclaredMethod("updateGuide"); ug.setAccessible(true);
        st.invoke(a, 0); shot(a, dir, "1map");
        gd.invoke(a, true); shot(a, dir, "2guide_compass");
        gmF.set(a, true); am.invoke(a); ug.invoke(a); shot(a, dir, "3guide_map");
        gd.invoke(a, false);
        st.invoke(a, 1); shot(a, dir, "4points");
        st.invoke(a, 2); shot(a, dir, "5settings");
        st.invoke(a, 0);
        Class<?> cb = Class.forName("com.bplus.surveynavigator.MainActivity$CrsCb");
        cs.invoke(a, "نظام الإحداثيات", "UTM:38", null);
        android.app.Dialog dl = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        shotView(dl.getWindow().getDecorView(), dir, "6crs_sheet", 1080, 1500);
    }

    private static void shot(MainActivity a, File dir, String n) throws Exception { shotView(a.getWindow().getDecorView(), dir, n, 1080, 2280); }
    private static void shotView(View v, File dir, String n, int w, int h) throws Exception {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
        int hh = Math.max(v.getMeasuredHeight(), 100); v.layout(0, 0, w, hh);
        Bitmap b = Bitmap.createBitmap(w, hh, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File(dir, n + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}
