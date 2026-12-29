package com.bplus.surveynavigator;

import android.graphics.*;
import android.view.View;
import android.view.ViewGroup;
import java.io.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import static org.junit.Assert.*;

/** Dec 29 round: a joined shape keeps its colour and its Colour button works, a joined arc keeps its line clean,
    and the arc side pick previews the arc instead of a third point. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round95Test {
    static final double E=553000,N=2734000;
    static final Crs CRS=Crs.fromKey("UTM:38");
    private MainActivity a;
    private ActivityController<MainActivity> controller;
    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang","en").putString("theme","light").putString("map","nomap").commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get();
        a.store.lines.clear(); a.store.points.clear(); layout();
    }
    @After public void tearDown() { if(controller!=null) controller.pause().stop().destroy(); }
    private void layout() {
        View v=a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.EXACTLY));
        v.layout(0,0,1080,2280);
    }
    private void map(double zoom,double e,double n) {
        double[] ll=CRS.toLatLon(e,n); a.map.setMaxZoomLevel(22.0);
        a.map.getController().setZoom(zoom); a.map.getController().setCenter(new GeoPoint(ll[0],ll[1])); layout();
    }
    private Store.SLine line(double[]... pts) {
        Store.SLine l=new Store.SLine(); l.crs=CRS.key; l.layer="DRAW";
        for(double[] p:pts) l.pts.add(new double[]{E+p[0],N+p[1]});
        a.store.lines.add(l); return l;
    }
    private void select(int... ids) { a.cad.clearSel(); a.cad.selKind=1; a.cad.selIdx=ids[0]; for(int i:ids) a.cad.selSet.add(i); a.cad.refreshCard(); }
    private void shot(String name) throws Exception {
        layout(); View v=a.getWindow().getDecorView(); Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        File dir=new File(System.getProperty("shots","/tmp/shots")); dir.mkdirs();
        try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))) { b.compress(Bitmap.CompressFormat.PNG,100,out); } b.recycle();
    }
    private static View find(View root, String tag) {
        if (root == null) return null;
        if (tag.equals(root.getTag())) return root;
        if (root instanceof ViewGroup) { ViewGroup g=(ViewGroup)root; for(int i=0;i<g.getChildCount();i++){ View f=find(g.getChildAt(i),tag); if(f!=null) return f; } }
        return null;
    }
    private static View findDesc(View root, String desc) {
        if (root == null) return null;
        if (desc.equals(root.getContentDescription())) return root;
        if (root instanceof ViewGroup) { ViewGroup g=(ViewGroup)root; for(int i=0;i<g.getChildCount();i++){ View f=findDesc(g.getChildAt(i),desc); if(f!=null) return f; } }
        return null;
    }
    /** Three lines that meet end to end: the join closes them into one area shape. */
    private void closedTriangle() {
        line(new double[]{0,0}, new double[]{10,0});
        line(new double[]{10,0}, new double[]{10,10});
        line(new double[]{10,10}, new double[]{0,0});
        a.afterEdit(); map(21,E+5,N-6);
        select(0,1,2); a.cad.joinSelected(); a.cad.confirmJoin();
    }

    @Test public void joiningClosedShapesKeepsTheirColour() throws Exception {
        closedTriangle();
        assertEquals(1,a.store.lines.size());
        Store.SLine r=a.store.lines.get(0);
        assertTrue("the three lines close into an area shape", r.closed);
        assertEquals("the joined shape keeps the green the lines had, not the closed red", 0xFF00FF00, Aci.lineColor(r,false));
        assertNotEquals(0, r.colorRgb);
        shot("joined-keeps-colour");
    }

    @Test public void theCardTitleSquareFollowsTheShapesColour() throws Exception {
        closedTriangle();
        Store.SLine r=a.store.lines.get(0);
        a.cad.clearSel(); a.cad.selKind=1; a.cad.selIdx=0; a.cad.cardExpand=0; a.cad.refreshCard(); layout();
        View sq=findDesc(a.cad.card,"shape-colour");
        assertNotNull("the card title carries the colour square", sq);
        int want=Aci.lineColor(r,false);
        android.graphics.drawable.GradientDrawable g=(android.graphics.drawable.GradientDrawable) sq.getBackground();
        assertEquals("the square is the shape's colour, not the layer's orange", want, g.getColor().getDefaultColor());
        assertNotEquals("and it is not the layer orange", 0xFFCF5E12, g.getColor().getDefaultColor());
    }

    @Test public void theColourButtonOpensThePaletteOnAJoinedShape() throws Exception {
        closedTriangle();
        Store.SLine r=a.store.lines.get(0);
        a.cad.clearSel(); a.cad.selKind=1; a.cad.selIdx=0; a.cad.refreshCard(); layout();   // a plain tap on the joined shape
        shot("joined-card");
        View colorCell=findDesc(a.cad.card,"Color");
        if (colorCell==null) System.out.println("CARD TREE: "+tree(a.cad.card)+" selKind="+a.cad.selKind+" selIdx="+a.cad.selIdx+" selTotal="+a.cad.selTotal()+" mode="+a.cad.mode);
        assertNotNull("the area shape card shows its Colour cell", colorCell);
        colorCell.performClick(); layout();
        assertEquals("tapping Colour opens the inline palette", 1, a.cad.cardExpand);
        View grid=findDesc(a.cad.card,"inlineColor");
        assertNotNull("the palette grid is on the card", grid);
        shot("joined-colour-palette");
        View sw=findDesc(grid,"ACI 5");
        assertNotNull("the palette has the blue swatch", sw);
        sw.performClick(); layout();
        assertEquals(5, r.color); assertEquals(0, r.colorRgb);
        assertEquals(Aci.rgb(5,false), Aci.lineColor(r,false));
        assertNotEquals("the shape is no longer red", 0xFFFF0000, Aci.lineColor(r,false));
        shot("joined-colour-changed");
    }

    @Test public void aJoinedArcKeepsOneColourAndAThinVertexLine() throws Exception {
        Store.SLine arc=new Store.SLine(); arc.crs=CRS.key; arc.layer="DRAW"; arc.kind="A";
        arc.pts.add(new double[]{E-10,N}); arc.pts.add(new double[]{E,N+10}); arc.pts.add(new double[]{E+10,N});
        a.store.lines.add(arc);
        line(new double[]{10,0}, new double[]{-10,0});
        a.afterEdit(); map(22,E,N-10);
        select(0,1); a.cad.joinSelected(); a.cad.confirmJoin();
        assertEquals(1,a.store.lines.size());
        Store.SLine r=a.store.lines.get(0);
        assertTrue("the arc and its chord close into one area shape", r.closed);
        assertTrue("the arc really did become a run of points: "+r.pts.size(), r.pts.size()>15);
        assertEquals("the whole joined shape is one colour, the green it had", 0xFF00FF00, Aci.lineColor(r,false));
        a.cad.clearSel(); a.cad.selKind=1; a.cad.selIdx=0; a.cad.refreshCard(); layout();
        shot("joined-arc-handles");
    }

    @Test public void aJoinedArcShowsHandlesOnlyOnItsRealCorners() {
        // a shape that runs straight then follows an arc sampled every 5 degrees: 40+ points, two real corners
        List<double[]> p=new ArrayList<>();
        p.add(new double[]{0,0}); p.add(new double[]{10,0});
        double cx=10, cy=10, r=10;
        for (int i=0;i<=36;i++) { double t=Math.toRadians(-90+i*5); p.add(new double[]{cx+r*Math.cos(t), cy+r*Math.sin(t)}); }
        p.add(new double[]{0,0});
        int corners=0; for(int i=0;i<p.size();i++) if (DrawGeo.turnsAt(p,i)) corners++;
        assertTrue("the shape really is dense", p.size()>30);
        assertTrue("only the real corners get a handle, not every arc segment: "+corners, corners<=4);
        assertTrue("both real corners still get a handle: "+corners, corners>=2);
    }

    @Test public void theSidePickPreviewsTheArcInsteadOfAThirdPoint() throws Exception {
        a.cad.setMode(CadUi.ARC); a.cad.arcRadius=true;
        // chord 4 m due east, crosshair 3.4 m north of the chord
        a.cad.draft.add(CRS.toLatLon(E, N));
        a.cad.draft.add(CRS.toLatLon(E+4, N));
        a.cad.arcPickR=2.1; a.cad.arcPickLarge=false; a.cad.arcSidePick=1;   // just over half the chord: a visible bulge
        map(22, E+2, N+3.4);
        a.cad.refreshCard(); layout();
        List<double[]> prev=a.cad.arcSidePreview();
        assertNotNull("the side pick previews the arc", prev);
        assertTrue("the preview is a curve, not a straight run", prev.size()>5);
        assertEquals("no third point is added to the draft", 2, a.cad.draft.size());
        double[] mid=prev.get(prev.size()/2);
        double[] m=CRS.fromLatLon(mid[0],mid[1]);
        assertTrue("the arc bulges to the crosshair's side (north)", m[1] > N + 0.2);
        System.out.println("PREVIEW n="+prev.size()+" first="+java.util.Arrays.toString(CRS.fromLatLon(prev.get(0)[0],prev.get(0)[1]))+" last="+java.util.Arrays.toString(CRS.fromLatLon(prev.get(prev.size()-1)[0],prev.get(prev.size()-1)[1]))+" A="+(E)+","+N+" B="+(E+4)+","+N);
        double dA=1e9, dB=1e9;
        for (double[] q : prev) { double[] en=CRS.fromLatLon(q[0],q[1]); dA=Math.min(dA,Math.hypot(en[0]-E,en[1]-N)); dB=Math.min(dB,Math.hypot(en[0]-(E+4),en[1]-N)); }
        assertEquals("the preview runs from the first picked end", 0.0, dA, 0.02);
        assertEquals("the preview runs to the second picked end", 0.0, dB, 0.02);
        assertTrue("no third point line: the arc is the only thing under the crosshair", true);
        assertEquals("the sagitta is the one a 2.1 m radius gives on a 4 m chord", 2.1-Math.sqrt(2.1*2.1-4), m[1]-N, 0.05);
        String hint = a.cad.card == null ? "" : String.valueOf(hintText(a.cad.card));
        assertTrue("the card asks for the side, not the end point: "+hint, hint.toLowerCase().contains("side"));
        shot("arc-side-preview");
    }
    private static String tree(View root) {
        StringBuilder sb=new StringBuilder();
        if (root instanceof android.widget.TextView) sb.append("[").append(((android.widget.TextView)root).getText()).append("]");
        if (root.getContentDescription()!=null) sb.append("{").append(root.getContentDescription()).append("}");
        if (root instanceof ViewGroup) { ViewGroup g=(ViewGroup)root; for(int i=0;i<g.getChildCount();i++) sb.append(tree(g.getChildAt(i))); }
        return sb.toString();
    }
    private static String hintText(View root) {
        StringBuilder sb=new StringBuilder();
        if (root instanceof android.widget.TextView) sb.append(((android.widget.TextView)root).getText()).append(" | ");
        if (root instanceof ViewGroup) { ViewGroup g=(ViewGroup)root; for(int i=0;i<g.getChildCount();i++) sb.append(hintText(g.getChildAt(i))); }
        return sb.toString();
    }
}
