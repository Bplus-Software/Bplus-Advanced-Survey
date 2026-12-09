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

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ShotTest {
    @Test public void shots() throws Exception {
        run("en", "dark", "en-dark-"); run("ar", "light", "ar-light-"); run("en", "light", "en-light-"); run("ar", "dark", "ar-dark-");
    }

    private static android.widget.ScrollView findScroll(View v) {
        if (v instanceof android.widget.ScrollView && v.getVisibility() == View.VISIBLE && v.isShown()) return (android.widget.ScrollView) v;
        if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) { android.widget.ScrollView r = findScroll(((android.view.ViewGroup) v).getChildAt(i)); if (r != null) return r; }
        return null;
    }
    private void run(String lang, String theme, String pre) throws Exception {
        File dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        File[] old = new File(org.robolectric.RuntimeEnvironment.getApplication().getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().putString("lang", lang).putString("theme", theme).putString("map", "street").commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        java.lang.reflect.Field f = MainActivity.class.getDeclaredField("store"); f.setAccessible(true);
        Store s = (Store) f.get(a);
        { View v = a.getWindow().getDecorView();
          v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1080, 2280);
          Bitmap b0 = Bitmap.createBitmap(1080, 2280, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b0));
          try (FileOutputStream o = new FileOutputStream(new File(dir, pre + "empty.png"))) { b0.compress(Bitmap.CompressFormat.PNG, 100, o); } }
        String[][] d = {{"1","553000","2734000"},{"2","553060","2734010"},{"3","553070","2734070"},{"4","553005","2734060"}};
        String[] codes = {"FEN", "TREE", "", "", ""};
        int ci = 0;
        for (String[] r : d) { Store.SPoint p = new Store.SPoint(); p.name = "P" + r[0]; p.e = Double.parseDouble(r[1]); p.n = Double.parseDouble(r[2]); p.z = 600; p.crs = "UTM:38"; p.code = codes[ci++ % codes.length]; s.points.add(p); }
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
        st.invoke(a, 0); shot(a, dir, pre + "1map");
        { java.lang.reflect.Field sf = MainActivity.class.getDeclaredField("styleSeg"); sf.setAccessible(true); View sv0 = (View) sf.get(a); sv0.setVisibility(View.GONE); shot(a, dir, pre + "1b_map_styles_hidden"); sv0.setVisibility(View.VISIBLE); }
        gd.invoke(a, true); shot(a, dir, pre + "2guide_compass");
        gmF.set(a, true); am.invoke(a); ug.invoke(a); shot(a, dir, pre + "3guide_map");
        gd.invoke(a, false);
        st.invoke(a, 1); shot(a, dir, pre + "4points");
        st.invoke(a, 2);; shot(a, dir, pre + "5settings");
        st.invoke(a, 3); shot(a, dir, pre + "5b_settings_tab");
        { android.widget.ScrollView ssv = findScroll(a.getWindow().getDecorView()); if (ssv != null) { ssv.scrollTo(0, ssv.getChildAt(0).getHeight()); shot(a, dir, pre + "5c_settings_bottom"); } }
        st.invoke(a, 0);
        Store sx = s; sx.save(); String firstId = sx.currentId(); sx.create("Jeddah - Al-Abhur", "UTM:37"); sx.switchTo(firstId);
        for (Method mm : MainActivity.class.getDeclaredMethods()) if (mm.getName().equals("rename")) { }
        s.rename(firstId, "Riyadh - Al-Malqa");
        Method upd = MainActivity.class.getDeclaredMethod("updateChips"); upd.setAccessible(true); upd.invoke(a);
        st.invoke(a, 1); shot(a, dir, pre + "7points_proj");
        Method ps = MainActivity.class.getDeclaredMethod("projectsSheet"); ps.setAccessible(true); ps.invoke(a);
        shotView(org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView(), dir, pre + "8projects", 1080, 1600);
        Method ns = MainActivity.class.getDeclaredMethod("newProjectSheet", String.class, String.class); ns.setAccessible(true); ns.invoke(a, "Qassim - Buraydah", "UTM:38");
        shotView(org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView(), dir, pre + "9newproject", 1080, 1600);
        for (Store.Proj pp : s.projects()) if (pp.name.startsWith("Jeddah")) { Method pm = MainActivity.class.getDeclaredMethod("projectMenu", Store.Proj.class); pm.setAccessible(true); pm.invoke(a, pp); }
        shotView(org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView(), dir, pre + "aprojmenu", 1080, 1600);
        st.invoke(a, 0);
        Class<?> cb = Class.forName("com.bplus.surveynavigator.MainActivity$CrsCb");
        cs.invoke(a, "نظام الإحداثيات", "UTM:38", null);
        android.app.Dialog dl = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        shotView(dl.getWindow().getDecorView(), dir, pre + "6crs_sheet", 1080, 1500);
    }

    private static String ui_t(MainActivity a) { return a.getSharedPreferences("sn", 0).getString("lang", "en").equals("ar") ? "لديك أحدث إصدار." : "You have the latest version."; }
    private static void shot(MainActivity a, File dir, String n) throws Exception { shotView(a.getWindow().getDecorView(), dir, n, 1080, 2280); }
    private static void shotView(View v, File dir, String n, int w, int h) throws Exception {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
        int hh = Math.max(v.getMeasuredHeight(), 100); v.layout(0, 0, w, hh);
        Bitmap b = Bitmap.createBitmap(w, hh, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File(dir, n + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}
