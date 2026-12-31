package com.bplus.surveynavigator;

// Survey Navigator - GPLv3-or-later. See LICENSE.
import java.io.File;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;

/** Why does the chain of pieces refuse to weld? Prints the endpoint picture. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
public class Probe131Test {
    private MainActivity a; private ActivityController<MainActivity> controller;
    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang","en").commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get();
        a.store.lines.clear(); a.store.points.clear(); a.store.texts.clear();
    }
    @After public void tearDown() { if(controller!=null) controller.pause().stop().destroy(); }

    @Test public void probe() throws Exception {
        File f=new File(System.getProperty("dxf","/tmp/private/case.dxf"));
        Assume.assumeTrue(f.isFile());
        String text=IncomingCad.removeBom(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        Importer.Result r=Importer.parseDxf(text);
        Method m=MainActivity.class.getDeclaredMethod("finishImport", Importer.Result.class, String.class, java.util.Set.class, Crs.class);
        m.setAccessible(true); m.invoke(a, r, "his.dxf", null, Crs.fromKey("UTM:38"));
        System.out.println("LINES=" + a.store.lines.size());
        Store.SLine s = a.store.lines.get(0);
        System.out.println("pts=" + s.pts.size() + " closed=" + s.closed + " kind=" + s.kind);
        // count coincident vertices inside the source polyline
        int dup = 0, near = 0;
        for (int i = 0; i < s.pts.size(); i++) for (int j = i + 1; j < s.pts.size(); j++) {
            double[] p = s.pts.get(i), q = s.pts.get(j);
            double d = Math.hypot(p[0]-q[0], p[1]-q[1]);
            if (d <= 1e-7) dup++;
            else if (d <= 0.25) near++;
        }
        System.out.println("exact duplicate vertex pairs=" + dup + " pairs closer than 0.25 m=" + near);
        a.store.lines.clear(); a.store.lines.add(s);
        a.cad.selKind = 1; a.cad.selIdx = 0;
        a.cad.explodeSelected();
        List<List<double[]>> parts = new ArrayList<>();
        for (Store.SLine l : a.store.lines) parts.add(new ArrayList<>(l.pts));
        Crs crs = Crs.fromKey("UTM:38");
        System.out.println("pieces=" + parts.size() + " planExact=" + (Weld.plan(parts, crs, Weld.SAME, false) != null) + " plan25=" + (Weld.plan(parts, crs, 0.25, false) != null));
        // endpoint degree histogram at exact coincidence
        int n = parts.size() * 2;
        int[] deg = new int[n];
        for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) {
            if (i == j || i / 2 == j / 2) continue;
            double[] pi = parts.get(i/2).get(i%2==0?0:parts.get(i/2).size()-1);
            double[] pj = parts.get(j/2).get(j%2==0?0:parts.get(j/2).size()-1);
            if (Math.hypot(pi[0]-pj[0], pi[1]-pj[1]) <= 1e-7) deg[i]++;
        }
        int d0=0,d1=0,d2=0,d3=0;
        for (int x : deg) { if (x==0) d0++; else if (x==1) d1++; else if (x==2) d2++; else d3++; }
        System.out.println("endpoint degrees exact: 0=" + d0 + " 1=" + d1 + " 2=" + d2 + " 3+=" + d3);
    }
}
