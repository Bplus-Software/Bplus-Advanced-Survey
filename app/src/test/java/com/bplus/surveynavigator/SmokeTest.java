// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.app.Activity;
import android.location.Location;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;
import java.lang.reflect.Method;
import java.lang.reflect.Field;
import java.util.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class SmokeTest {
    private static void texts(View v, List<String> out) {
        if (v instanceof TextView) out.add(((TextView) v).getText().toString());
        if (v instanceof ViewGroup) { ViewGroup g = (ViewGroup) v; for (int i = 0; i < g.getChildCount(); i++) texts(g.getChildAt(i), out); }
    }

    private void drive(String lang) throws Exception {
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().putString("lang", lang).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        View root = a.findViewById(android.R.id.content);
        // add points via the store and re-render
        Store s = (Store) field(a, "store");
        Store.SPoint p = new Store.SPoint(); p.name = "P1"; p.e = 553000; p.n = 2734000; p.z = 600; p.crs = "UTM:38"; s.points.add(p);
        Store.SPoint q = new Store.SPoint(); q.name = "P2"; q.e = 553050; q.n = 2734040; q.crs = "UTM:38"; s.points.add(q);
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.layer = "L"; l.pts.add(new double[]{553000, 2734000}); l.pts.add(new double[]{553050, 2734040}); s.lines.add(l);
        call(a, "refreshAll");
        for (int tab = 0; tab < 3; tab++) { call(a, "showTab", tab); ShadowLooper.idleMainLooper(); }
        // select + fake GPS fix 10 m from P1
        double[] ll = p.latLon();
        Location loc = new Location("gps"); loc.setLatitude(ll[0] + 0.00009); loc.setLongitude(ll[1]); loc.setAccuracy(4f); loc.setTime(System.currentTimeMillis());
        call(a, "select", 0);
        a.onLocationChanged(loc);
        call(a, "setGuiding", true);
        TextView dist = (TextView) field(a, "stakeDist");
        call(a, "updateGuide");
        assertTrue("distance shown: " + dist.getText(), dist.getText().toString().matches(".*\\d.* (m|\u0645)"));
        // arrival
        Location at = new Location("gps"); at.setLatitude(ll[0]); at.setLongitude(ll[1]); at.setAccuracy(2f); at.setTime(System.currentTimeMillis());
        a.onLocationChanged(at);
        assertTrue(s.points.get(0).reached);
        call(a, "donePoint");
        call(a, "setGuiding", false);
        call(a, "select", 0); call(a, "setGuiding", true);
        Field gm = MainActivity.class.getDeclaredField("guideMap"); gm.setAccessible(true); gm.set(a, true); call(a, "applyMode"); call(a, "updateGuide");
        a.onBackPressed();
        assertFalse((Boolean) field(a, "guiding"));
        // style switching and tab text
        for (String st : new String[]{"sat", "hybrid", "street"}) { s.prefs.edit().putString("map", st).commit(); call(a, "applyStyle"); }
        List<String> t = new ArrayList<>(); texts(a.getWindow().getDecorView(), t);
        assertFalse(t.isEmpty());
        // import path
        Importer.Result r = Importer.parseCsv("A,553100,2734100,1\nB,553110,2734110,2");
        Method m = MainActivity.class.getDeclaredMethod("finishImport", Importer.Result.class, String.class, Set.class, Crs.class);
        m.setAccessible(true); m.invoke(a, r, "t.csv", null, Crs.utm(38, true, "x"));
        assertEquals(4, s.points.size());
        call(a, "showTab", 1);
        call(a, "step", 1);
        call(a, "projectsSheet"); call(a, "newProjectSheet", "N", "UTM:38"); call(a, "addMenu", a.getWindow().getDecorView()); call(a, "styleDialog"); call(a, "pickPoint");
        String firstId = s.currentId(); s.create("Second", "UTM:37"); call(a, "afterProjectChange");
        assertEquals(0, s.points.size()); call(a, "showTab", 1); call(a, "showTab", 2); call(a, "showTab", 0);
        s.switchTo(firstId); call(a, "afterProjectChange"); assertTrue(s.points.size() > 0);
        Method cs = MainActivity.class.getDeclaredMethod("crsSheet", String.class, String.class, Class.forName("com.bplus.surveynavigator.MainActivity$CrsCb")); cs.setAccessible(true); cs.invoke(a, "x", "UTM:38", null);
    }

    private static Object field(Object o, String n) throws Exception { java.lang.reflect.Field f = MainActivity.class.getDeclaredField(n); f.setAccessible(true); return f.get(o); }
    private static void call(Object o, String n, Object... args) throws Exception {
        for (Method m : MainActivity.class.getDeclaredMethods()) if (m.getName().equals(n) && m.getParameterCount() == args.length) { m.setAccessible(true); m.invoke(o, args); return; }
        throw new NoSuchMethodException(n);
    }

    @Test public void englishFlow() throws Exception { drive("en"); }
    @Test public void arabicFlow() throws Exception { drive("ar"); }
}
