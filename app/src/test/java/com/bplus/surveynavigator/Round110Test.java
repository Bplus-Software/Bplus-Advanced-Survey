package com.bplus.surveynavigator;

// Survey Navigator - GPLv3-or-later. See LICENSE.
import static org.junit.Assert.*;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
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
import org.robolectric.shadows.ShadowLooper;

/** Dec 31: Settings > Closing gap, no limit by default. Any open line that can be a polygon reads as closed for its
    area and for Join; a straight run stays a line. A line with more than two vertices is named Polyline. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round110Test {
    private MainActivity a;
    private ActivityController<MainActivity> controller;

    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("lang","en").putString("theme","dark").putString("map","nomap").commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get();
        a.store.lines.clear(); a.store.points.clear(); a.store.texts.clear(); layout();
    }
    @After public void tearDown() { if(controller!=null) controller.pause().stop().destroy(); }
    private void layout() {
        View v=a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.EXACTLY));
        v.layout(0,0,1080,2280);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private static void collect(View v, List<TextView> out) {
        if (v instanceof TextView) out.add((TextView)v);
        if (v instanceof ViewGroup) { ViewGroup g=(ViewGroup)v; for(int i=0;i<g.getChildCount();i++) collect(g.getChildAt(i), out); }
    }
    private static String cardText(CadUi cad) {
        List<TextView> ts=new ArrayList<>(); collect(cad.card, ts);
        StringBuilder b=new StringBuilder(); for (TextView t: ts) b.append(t.getText()).append(" | ");
        return b.toString();
    }
    private Store.SLine add(Store.SLine l) { a.store.lines.add(l); a.afterEdit(); return l; }
    /** a straight run of collinear vertices: no polygon inside it */
    private Store.SLine straight(int n) {
        Store.SLine l=new Store.SLine(); l.crs="UTM:38"; l.layer="DRAW"; l.closed=false;
        for (int i=0;i<n;i++) l.pts.add(new double[]{553000+i*10, 2734000});
        return l;
    }
    private Store.SLine hisFileLine() throws Exception {
        File f=new File(System.getProperty("dxf","/tmp/private/case.dxf"));
        Assume.assumeTrue("his DXF is not on this machine", f.isFile());
        String text=IncomingCad.removeBom(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        Importer.Result r=Importer.parseDxf(text);
        Method m=MainActivity.class.getDeclaredMethod("finishImport", Importer.Result.class, String.class, java.util.Set.class, Crs.class);
        m.setAccessible(true); m.invoke(a, r, "his.dxf", null, Crs.fromKey("UTM:38"));
        layout();
        for (Store.SLine s : a.store.lines) if (s.pts.size() >= 80) return s;
        fail("his polyline imported"); return null;
    }

    @Test public void withNoLimitHisFileReadsAsAnArea() throws Exception {
        Store.SLine l=hisFileLine();
        assertTrue("no limit is the default", a.store.prefs.getFloat("closeGap", -1f) < 0);
        assertTrue("his 87-vertex line reads as closed", a.cad.closesItself(l));
        a.cad.selKind=1; a.cad.selIdx=a.store.lines.indexOf(l); a.cad.refreshCard(); layout();
        String card=cardText(a.cad);
        assertTrue("the card shows the area: " + card, card.contains("Area") && card.contains("m²"));
        assertTrue("and names it a polyline: " + card, card.contains("Polyline"));
    }

    @Test public void aStraightRunStaysALine() {
        Store.SLine l=add(straight(5));
        assertFalse("a collinear run has no polygon in it", a.cad.closesItself(l));
        a.cad.selKind=1; a.cad.selIdx=0; a.cad.refreshCard(); layout();
        String card=cardText(a.cad);
        assertFalse("no area for a straight run: " + card, card.contains("Area"));
        assertTrue("its length is shown instead: " + card, card.contains("Length"));
        assertTrue("and it is still named a polyline: " + card, card.contains("Polyline"));
        a.cad.selKind=1; a.cad.selIdx=0; a.cad.selSet.clear();
        a.cad.joinSelected(); layout();
        assertFalse("Join leaves a straight run open", a.store.lines.get(0).closed);
    }

    @Test public void twoVerticesStayALineAndMoreBecomeAPolyline() {
        Store.SLine two=new Store.SLine(); two.crs="UTM:38"; two.layer="DRAW";
        two.pts.add(new double[]{553000,2734000}); two.pts.add(new double[]{553030,2734020});
        add(two);
        a.cad.selKind=1; a.cad.selIdx=0; a.cad.refreshCard(); layout();
        String card=cardText(a.cad);
        assertTrue("two vertices stay a line: " + card, card.contains("Line") && !card.contains("Polyline"));
        Store.SLine three=new Store.SLine(); three.crs="UTM:38"; three.layer="DRAW";
        three.pts.add(new double[]{553100,2734000}); three.pts.add(new double[]{553130,2734020}); three.pts.add(new double[]{553160,2734000});
        add(three);
        a.cad.selKind=1; a.cad.selIdx=1; a.cad.refreshCard(); layout();
        card=cardText(a.cad);
        assertTrue("three vertices are a polyline: " + card, card.contains("Polyline"));
    }

    @Test public void aLimitedGapRespectsTheSetting() throws Exception {
        Store.SLine l=hisFileLine();
        a.store.prefs.edit().putFloat("closeGap", 0.25f).commit();   // under his 0.265 m gap
        assertFalse("25 cm does not cover his gap", a.cad.closesItself(l));
        a.store.prefs.edit().putFloat("closeGap", 0.5f).commit();
        assertTrue("50 cm does", a.cad.closesItself(l));
        a.store.prefs.edit().putFloat("closeGap", -1f).commit();
        assertTrue("and no limit always does", a.cad.closesItself(l));
    }
}
