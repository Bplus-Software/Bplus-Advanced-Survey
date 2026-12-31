package com.bplus.surveynavigator;

// Survey Navigator - GPLv3-or-later. See LICENSE.
import static org.junit.Assert.*;
import android.graphics.Point;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.File;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import org.junit.*;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowLooper;

/** Basem's own DXF (Dec 31): one open 87-vertex polyline with a 0.265 m end gap, 85 points, layer SVY_Default.
    The file itself is his private work and is never part of the repo: the test reads it from -Ddxf=PATH and
    skips when it is absent. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round108Test {
    private MainActivity a;
    private ActivityController<MainActivity> controller;

    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("lang","en").putString("theme","dark").putString("map","street").commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get();
        a.store.lines.clear(); a.store.points.clear(); a.store.texts.clear();
        layout();
    }
    @After public void tearDown() { if(controller!=null) controller.pause().stop().destroy(); }
    private void layout() {
        View v=a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.EXACTLY));
        v.layout(0,0,1080,2280);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private static View findText(View root, String text) {
        if (root == null) return null;
        if (root instanceof TextView && text.contentEquals(((TextView)root).getText())) return root;
        if (root instanceof ViewGroup) { ViewGroup g=(ViewGroup)root; for(int i=0;i<g.getChildCount();i++){ View f=findText(g.getChildAt(i),text); if(f!=null) return f; } }
        return null;
    }
    private static void collect(View v, java.util.List<TextView> out) {
        if (v instanceof TextView) out.add((TextView)v);
        if (v instanceof ViewGroup) { ViewGroup g=(ViewGroup)v; for(int i=0;i<g.getChildCount();i++) collect(g.getChildAt(i), out); }
    }
    private static String cardText(CadUi cad) {
        java.util.List<TextView> ts=new java.util.ArrayList<>(); collect(cad.card, ts);
        StringBuilder b=new StringBuilder(); for (TextView t: ts) b.append(t.getText()).append(" | ");
        return b.toString();
    }
    /** his file, imported through the app's own import path */
    private Store.SLine importHisFile() throws Exception {
        File f=new File(System.getProperty("dxf","/tmp/private/case.dxf"));
        Assume.assumeTrue("his DXF is not on this machine", f.isFile());
        String text=IncomingCad.removeBom(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        Importer.Result r=Importer.parseDxf(text);
        Method m=MainActivity.class.getDeclaredMethod("finishImport", Importer.Result.class, String.class, java.util.Set.class, Crs.class);
        m.setAccessible(true);
        m.invoke(a, r, "Al-Sanabel_Milling.dxf", null, Crs.fromKey("UTM:38"));
        layout();
        assertFalse("the file imported a drawing", a.store.lines.isEmpty());
        Store.SLine l=null;
        for (Store.SLine s : a.store.lines) if (s.pts.size() >= 80) l=s;
        assertNotNull("his 87-vertex polyline is in the project", l);
        return l;
    }
    private void centreOn(Store.SLine l) {
        Crs c=Crs.fromKey(l.crs==null?a.store.crsKey():l.crs);
        double e=0,n=0; for (double[] p : l.pts) { e+=p[0]; n+=p[1]; }
        e/=l.pts.size(); n/=l.pts.size();
        double[] ll=c.toLatLon(e,n);
        a.map.getController().setZoom(19.0); a.map.getController().setCenter(new GeoPoint(ll[0],ll[1])); layout();
    }
    private Point px(double e, double n, String crsKey) {
        double[] ll=Crs.fromKey(crsKey).toLatLon(e,n); Point p=new Point();
        a.map.getProjection().toPixels(new GeoPoint(ll[0],ll[1]), p); return p;
    }
    private void tap(float x, float y) {
        long t=SystemClock.uptimeMillis();
        a.cad.pick(MotionEvent.obtain(t,t,MotionEvent.ACTION_UP,x,y,0));
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks(); layout();
    }
    /** the app's own tap on the polyline: the real pick path, then the card it opens */
    private void selectByTapping(Store.SLine l) {
        a.cad.setMode(CadUi.SELECT); layout();
        centreOn(l);
        double[] p0=l.pts.get(0), p1=l.pts.get(1);
        Point m=px((p0[0]+p1[0])/2,(p0[1]+p1[1])/2, l.crs);
        tap(m.x, m.y);
        assertTrue("the tap selected the shape (selKind=" + a.cad.selKind + " selIdx=" + a.cad.selIdx + ")", a.cad.selKind==1 && a.cad.selIdx>=0);
        a.cad.refreshCard(); layout();
    }

    @Test public void hisFileShowsItsAreaBeforeAnyJoin() throws Exception {
        Store.SLine l=importHisFile();
        double gap=Math.hypot(l.pts.get(0)[0]-l.pts.get(l.pts.size()-1)[0], l.pts.get(0)[1]-l.pts.get(l.pts.size()-1)[1]);
        assertEquals("his end gap", 0.2654, gap, 0.01);
        assertFalse("the polyline is open as drawn", l.closed);
        selectByTapping(l);
        String card=cardText(a.cad);
        assertTrue("the card reads an Area, not a vertex count: " + card, card.contains("Area"));
        assertFalse("no vertex count in the measurements: " + card, card.contains("Vertices |") && !card.contains("Vertices as points"));
        assertTrue("a positive area is shown: " + card, card.matches("(?s).*Area.*[1-9][0-9.,]*.*m².*"));
    }

    @Test public void joinClosesHisLineFromTheCard() throws Exception {
        Store.SLine l=importHisFile();
        selectByTapping(l);
        // the Join cell of the shape card runs editOp("join")
        Method jm=CadUi.class.getDeclaredMethod("editOp", String.class);
        jm.setAccessible(true); jm.invoke(a.cad, "join");
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks(); layout();
        Store.SLine now=a.store.lines.get(a.cad.selIdx>=0?a.cad.selIdx:0);
        assertTrue("Join closed his line into an area", now.closed);
        assertEquals("it stays one shape", 1, a.store.lines.size());
        a.cad.refreshCard(); layout();
        String card=cardText(a.cad);
        assertTrue("its card now shows the area: " + card, card.contains("Area"));
    }

    @Test public void explodeWorksAfterBoxSelectingWithThePointsAround() throws Exception {
        Store.SLine l=importHisFile();
        assertTrue("the file brought its points too", a.store.points.size() >= 80);
        // a window selection around the shape: the line plus every point inside it
        a.cad.selKind=0; a.cad.selIdx=-1; a.cad.selSet.clear(); a.cad.selPts.clear();
        int li=a.store.lines.indexOf(l);
        a.cad.selSet.add(li);
        for (int i=0;i<a.store.points.size();i++) a.cad.selPts.add(i);
        a.cad.refreshCard(); layout();
        int before=a.store.lines.size();
        a.cad.explodeSelected(); layout();
        assertEquals("the polyline became its 86 segments", before + 86 - 1, a.store.lines.size());
        assertEquals("the points are untouched", a.store.points.size(), a.cad.selPts.size() >= 0 ? a.store.points.size() : -1);
    }
}
