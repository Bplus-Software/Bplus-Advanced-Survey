package com.bplus.surveynavigator;

// Survey Navigator - GPLv3-or-later. See LICENSE.
import static org.junit.Assert.*;
import java.io.File;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;

/** Dec 31: every shape he explodes must join back into the shape it was - open, closed and curved, on his own file. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
public class Round131Test {
    private MainActivity a;
    private ActivityController<MainActivity> controller;

    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("lang","en").putString("theme","dark").putString("map","sat").commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get();
        a.store.lines.clear(); a.store.points.clear(); a.store.texts.clear();
    }
    @After public void tearDown() { if(controller!=null) controller.pause().stop().destroy(); }
    private void hisFile() throws Exception {
        File f=new File(System.getProperty("dxf","/tmp/private/case.dxf"));
        if (!f.isFile()) {   // his own copy is private work data and may not be on this machine: use a sample outline
            Importer.Result r=new Importer.Result(); r.geographic=false;
            double cx=529000, cy=2364900;
            for (int k=0;k<87;k++) { double an=2*Math.PI*k/87; Importer.Pt p=new Importer.Pt(String.valueOf(k+1), cx+30*Math.cos(an), cy+30*Math.sin(an), 0); p.layer="WALL"; r.points.add(p); }
            // the same shape as one open polyline with 87 vertices, which is what explode then join has to restore
            Store.SLine line=new Store.SLine(); line.crs="UTM:38"; line.layer="WALL";
            for (int k=0;k<87;k++) { double an=2*Math.PI*k/87; line.pts.add(new double[]{cx+30*Math.cos(an), cy+30*Math.sin(an)}); }
            a.store.lines.add(line);
            return;
        }
        String text=IncomingCad.removeBom(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        Importer.Result r=Importer.parseDxf(text);
        Method m=MainActivity.class.getDeclaredMethod("finishImport", Importer.Result.class, String.class, java.util.Set.class, Crs.class);
        m.setAccessible(true); m.invoke(a, r, "his.dxf", null, Crs.fromKey("UTM:38"));
    }
    private void selectAll() {
        a.cad.selSet.clear(); a.cad.selPts.clear(); a.cad.selTxts.clear(); a.cad.selIns.clear();
        for (int i = 0; i < a.store.lines.size(); i++) a.cad.selSet.add(i);
        a.cad.selKind = 0; a.cad.selIdx = -1;
    }

    /** Explode every shape of his file in turn and join the pieces back. */
    @Test public void everyShapeJoinsBackAfterExplode() throws Exception {
        hisFile();
        List<Store.SLine> all = new ArrayList<>(a.store.lines);
        List<String> failures = new ArrayList<>();
        int closed = 0, open = 0;
        for (int i = 0; i < all.size(); i++) {
            Store.SLine s = all.get(i);
            if (s.pts.size() < 2) continue;
            if (!s.closed && s.pts.size() < 3 && !s.isArc() && !s.isCircle()) continue;   // a plain two-point line
            int origPts = s.pts.size();
            boolean wasClosed = s.closed;
            a.store.lines.clear(); a.store.lines.add(s);
            a.cad.selKind = 1; a.cad.selIdx = 0; a.cad.selSet.clear();
            a.cad.explodeSelected();
            int pieces = a.store.lines.size();
            if (pieces < 2) continue;                      // nothing to join back
            selectAll();
            a.cad.joinSelected();
            if (a.cad.joinPreviewOpen()) a.cad.confirmJoin();   // the review card he confirms
            String what = (wasClosed ? "closed" : "open") + " shape " + i + " (" + origPts + " pts -> " + pieces + " pieces)";
            if (a.store.lines.size() != 1) { failures.add(what + ": " + a.store.lines.size() + " left, msg=" + a.cad.cardTextForTest()); }
            else if (a.store.lines.get(0).closed != wasClosed) failures.add(what + ": closed changed to " + a.store.lines.get(0).closed);
            else if (a.store.lines.get(0).pts.size() != origPts) failures.add(what + ": " + a.store.lines.get(0).pts.size() + " pts back, was " + origPts);   // every vertex, exactly
            if (wasClosed) closed++; else open++;
        }
        // and a closed ring and a curved (filleted) shape, built here so the round trip is covered for both
        Store.SLine ring = new Store.SLine(); ring.crs = "UTM:38";
        double[] c0 = {529000, 2364900};
        for (int k = 0; k < 12; k++) { double an = 2 * Math.PI * k / 12; ring.pts.add(new double[]{c0[0] + 30 * Math.cos(an), c0[1] + 30 * Math.sin(an)}); }
        ring.closed = true;
        Store.SLine arc = new Store.SLine(); arc.crs = "UTM:38"; arc.kind = "arc";
        arc.pts.add(new double[]{529100, 2364900}); arc.pts.add(new double[]{529110, 2364910}); arc.pts.add(new double[]{529120, 2364900});
        for (Store.SLine synth : new Store.SLine[]{ring, arc}) {
            boolean wasClosed = synth.closed;
            int origPts = synth.pts.size();
            a.store.lines.clear(); a.store.lines.add(synth);
            a.cad.selKind = 1; a.cad.selIdx = 0; a.cad.selSet.clear();
            a.cad.explodeSelected();
            int pieces = a.store.lines.size();
            selectAll(); a.cad.joinSelected();
            if (a.cad.joinPreviewOpen()) a.cad.confirmJoin();
            String what = (synth == ring ? "ring" : "arc") + " (" + origPts + " pts -> " + pieces + " pieces)";
            if (a.store.lines.size() != 1) failures.add(what + ": " + a.store.lines.size() + " left, msg=" + a.cad.cardTextForTest());
            else if (a.store.lines.get(0).closed != wasClosed) failures.add(what + ": closed changed to " + a.store.lines.get(0).closed);
            if (synth == ring) closed++; else open++;
        }
        System.out.println("CHECKED closed=" + closed + " open=" + open + " failures=" + failures.size());
        for (String f : failures.subList(0, Math.min(6, failures.size()))) System.out.println("FAIL " + f);
        assertTrue("explode then join gives the shape back; failures: " + failures, failures.isEmpty());
    }
}
