package com.bplus.surveynavigator;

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
import static org.junit.Assert.*;

/** Dec 31: a polyline that closes on itself apart from a small gap must show its area, and Join must close it;
    Explode must accept that one shape. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round107Test {
    static final double E=553000,N=2734000;
    static final Crs CRS=Crs.fromKey("UTM:38");
    private MainActivity a;
    private ActivityController<MainActivity> controller;

    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("lang","en").putString("theme","dark").putString("map","nomap").commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get();
        a.store.lines.clear(); a.store.points.clear(); layout();
    }
    @After public void tearDown() { if(controller!=null) controller.pause().stop().destroy(); }
    private void layout() {
        View v=a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.EXACTLY));
        v.layout(0,0,1080,2280);
    }
    private static View findText(View root, String text) {
        if (root == null) return null;
        if (root instanceof TextView && text.contentEquals(((TextView)root).getText())) return root;
        if (root instanceof ViewGroup) { ViewGroup g=(ViewGroup)root; for(int i=0;i<g.getChildCount();i++){ View f=findText(g.getChildAt(i),text); if(f!=null) return f; } }
        return null;
    }
    /** his shape: a many-vertex polyline whose last vertex stops a little short of the first */
    private Store.SLine nearlyClosedLine(int n, double gap) {
        Store.SLine l=new Store.SLine(); l.crs=CRS.key; l.layer="DRAW"; l.closed=false;
        double r=15, cx=E, cy=N;
        for (int i=0;i<n;i++) {
            double t=2*Math.PI*i/n;
            l.pts.add(new double[]{cx+r*Math.cos(t), cy+r*Math.sin(t)});
        }
        // the ring stops just short of its first vertex: the only opening is that small gap
        double t=-gap/r;
        l.pts.set(n-1, new double[]{cx+r*Math.cos(t), cy+r*Math.sin(t)});
        a.store.lines.add(l); a.afterEdit();
        return l;
    }

    @Test public void anAlmostClosedLineShowsItsAreaWithoutJoining() throws Exception {
        Store.SLine l=nearlyClosedLine(84, 0.30);   // a 30 cm gap, inside the 0.25 m default? use the tolerance below
        a.store.prefs.edit().putFloat("joinTol", 0.5f).apply();
        assertTrue("gap="+Weld.gap(Crs.fromKey(l.crs), l.pts.get(0), l.pts.get(l.pts.size()-1))+" limit="+a.cad.joinLimit()+" pts="+l.pts.size()+" crsGeo="+Crs.fromKey(l.crs).geographic, a.cad.closesItself(l));
        a.cad.selKind=1; a.cad.selIdx=0; a.cad.cardExpand=0; a.cad.refreshCard(); layout();
        assertNotNull("the card shows an Area", findText(a.cad.card,"Area"));
        assertNull("and not just a vertex count", findText(a.cad.card,"Vertices"));
    }

    @Test public void joinClosesThatOneShape() throws Exception {
        Store.SLine l=nearlyClosedLine(84, 0.30);
        a.store.prefs.edit().putFloat("joinTol", 0.5f).apply();
        a.cad.selKind=1; a.cad.selIdx=0; a.cad.selSet.clear(); a.cad.refreshCard(); layout();
        a.cad.joinSelected(); layout();
        assertTrue("Join closes the shape into an area", a.store.lines.get(0).closed);
        assertEquals("and it stays the one shape", 1, a.store.lines.size());
        a.cad.refreshCard(); layout();
        assertNotNull("its card now shows the area", findText(a.cad.card,"Area"));
    }

    @Test public void explodeAcceptsASingleSelectedShape() throws Exception {
        Store.SLine l=nearlyClosedLine(6, 1.0);
        a.cad.selKind=0; a.cad.selIdx=-1; a.cad.selSet.clear(); a.cad.selSet.add(0);   // a one-shape selection set
        a.cad.explodeSelected(); layout();
        assertEquals("the shape became its segments", 5, a.store.lines.size());
        for (Store.SLine seg : a.store.lines) assertEquals("each piece is an open segment", 2, seg.pts.size());
    }
}
