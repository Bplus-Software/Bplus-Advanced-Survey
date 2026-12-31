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

/** Dec 31: Explode then Join must give the original shape back - his area shape went to 87 pieces and Join refused
    with «Select one continuous path without branches». */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
public class Round130Test {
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
        Assume.assumeTrue("his DXF is not on this machine", f.isFile());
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

    @Test public void anExplodedAreaShapeJoinsBackIntoOne() throws Exception {
        hisFile();
        int closedIdx = -1;
        for (int i = 0; i < a.store.lines.size(); i++) if (a.store.lines.get(i).closed) { closedIdx = i; break; }
        Assume.assumeTrue("his file has a closed shape", closedIdx >= 0);
        Store.SLine area = a.store.lines.get(closedIdx);
        int before = a.store.lines.size();
        a.cad.selKind = 1; a.cad.selIdx = closedIdx;
        a.cad.explodeSelected();
        int pieces = a.store.lines.size() - (before - 1);
        assertTrue("exploded into pieces: " + pieces, pieces > 1);
        selectAll();
        a.cad.joinSelected();
        System.out.println("PIECES=" + pieces + " AFTER=" + a.store.lines.size() + " MSG=" + a.cad.cardTextForTest());
        assertEquals("the pieces join back into one shape", 1, a.store.lines.size());
        assertTrue("and it is closed again", a.store.lines.get(0).closed);
        assertEquals("with the original vertex count", area.pts.size(), a.store.lines.get(0).pts.size());
    }
}
