package com.bplus.surveynavigator;

// Survey Navigator - GPLv3-or-later. See LICENSE.
import static org.junit.Assert.*;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowLooper;

/** Dec 31: a self-crossing open line must not report a parcel area and Join must not build an invalid shape from it;
    and the unlimited closing gap must not loosen the 25 cm join tolerance between separate shapes. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round112Test {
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
    private Store.SLine line(double[][] pts) {
        Store.SLine l=new Store.SLine(); l.crs="UTM:38"; l.layer="DRAW"; l.closed=false;
        for (double[] p : pts) l.pts.add(new double[]{553000+p[0], 2734000+p[1]});
        a.store.lines.add(l); a.afterEdit(); return l;
    }

    @Test public void aSelfCrossingLineGetsNoAreaAndNoJoin() {
        Store.SLine l=line(new double[][]{{0,0},{4,0},{0,3},{4,3}});   // closing edge crosses the middle segment
        assertTrue("no limit is the default", a.store.prefs.getFloat("closeGap", -1f) < 0);
        assertTrue("the ring really does cross itself", CadUi.selfCrossing(l.pts));
        assertFalse("so it does not read as closed", a.cad.closesItself(l));
        a.cad.selKind=1; a.cad.selIdx=0; a.cad.refreshCard(); layout();
        String card=cardText(a.cad);
        assertFalse("no parcel area for a crossing line: " + card, card.contains("Area"));
        assertTrue("its length is shown instead: " + card, card.contains("Length"));
        a.cad.selSet.clear();
        a.cad.joinSelected(); a.cad.confirmJoin(); layout();
        Store.SLine after=a.store.lines.get(0);
        assertFalse("Join does not close it", after.closed);
        assertEquals("the line is intact, all four vertices", 4, after.pts.size());
        assertEquals("and it is still the one line", 1, a.store.lines.size());
    }

    @Test public void aPlainRingStillReadsAsAnArea() {
        Store.SLine l=line(new double[][]{{0,0},{10,0},{10,10},{0,10},{0,0.2}});   // closed except a 20 cm gap
        assertFalse("no crossing in a plain ring", CadUi.selfCrossing(l.pts));
        assertTrue("it reads as closed", a.cad.closesItself(l));
    }

    @Test public void unlimitedClosingGapDoesNotLoosenTheJoinTolerance() {
        assertEquals("the join tolerance is still its own setting", 0.25f, (float)a.cad.joinLimit(), 1e-6f);
        line(new double[][]{{0,0},{10,0}});           // ends at (10,0)
        line(new double[][]{{10.5,0},{20,0}});        // half a metre away: beyond 25 cm
        a.cad.selKind=0; a.cad.selIdx=-1; a.cad.selSet.clear(); a.cad.selPts.clear();
        a.cad.selSet.add(0); a.cad.selSet.add(1);
        a.cad.joinSelected(); a.cad.confirmJoin(); layout();
        assertEquals("a 50 cm gap is not welded", 2, a.store.lines.size());
        // now a 20 cm gap: inside the tolerance, so it welds
        a.store.lines.clear();
        line(new double[][]{{0,0},{10,0}});
        line(new double[][]{{10.2,0},{20,0}});
        a.cad.selKind=0; a.cad.selIdx=-1; a.cad.selSet.clear(); a.cad.selPts.clear();
        a.cad.selSet.add(0); a.cad.selSet.add(1);
        a.cad.joinSelected(); a.cad.confirmJoin(); layout();
        assertEquals("a 20 cm gap welds into one shape", 1, a.store.lines.size());
    }
}
