package com.bplus.surveynavigator;

import android.graphics.*;
import android.view.View;
import android.view.ViewGroup;
import java.io.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import static org.junit.Assert.*;

/** Dec 29 round 2: a polygon's card settings (colour first) must really change what is on screen,
    for every way a polygon arises. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round99Test {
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
    private Bitmap screen() {
        layout(); View v=a.getWindow().getDecorView();
        Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b)); return b;
    }
    private void shot(String name) throws Exception {
        Bitmap b=screen();
        File dir=new File(System.getProperty("shots","/tmp/shots")); dir.mkdirs();
        try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))) { b.compress(Bitmap.CompressFormat.PNG,100,out); } b.recycle();
    }
    /** how many pixels of the screen sit within a small distance of the given colour */
    private static int countNear(Bitmap b, int rgb, int tol) {
        int r=(rgb>>16)&0xFF, g=(rgb>>8)&0xFF, bl=rgb&0xFF, n=0;
        for (int y=0;y<b.getHeight();y+=2) for (int x=0;x<b.getWidth();x+=2) {
            int p=b.getPixel(x,y);
            if (Math.abs(((p>>16)&0xFF)-r)<=tol && Math.abs(((p>>8)&0xFF)-g)<=tol && Math.abs((p&0xFF)-bl)<=tol) n++;
        }
        return n;
    }
    private static View findDesc(View root, String desc) {
        if (root == null) return null;
        if (desc.equals(root.getContentDescription())) return root;
        if (root instanceof ViewGroup) { ViewGroup g=(ViewGroup)root; for(int i=0;i<g.getChildCount();i++){ View f=findDesc(g.getChildAt(i),desc); if(f!=null) return f; } }
        return null;
    }
    /** a closed square drawn the way the area tool leaves it */
    private Store.SLine drawnSquare() {
        Store.SLine l=new Store.SLine(); l.crs=CRS.key; l.layer="DRAW"; l.closed=true;
        l.pts.add(new double[]{E-8,N-8}); l.pts.add(new double[]{E+8,N-8}); l.pts.add(new double[]{E+8,N+8}); l.pts.add(new double[]{E-8,N+8});
        a.store.lines.add(l); a.afterEdit(); map(20,E,N-4); return l;
    }
    private void openColour() {
        a.cad.clearSel(); a.cad.selKind=1; a.cad.selIdx=0; a.cad.cardExpand=0; a.cad.refreshCard(); layout();
        View cell=findDesc(a.cad.card,"Color");
        assertNotNull("the polygon card carries a Colour cell", cell);
        cell.performClick(); layout();
        assertEquals("the colour cell opens the inline palette", 1, a.cad.cardExpand);
    }

    /** three lines that meet end to end, joined into one area shape */
    private Store.SLine joinedSquare() {
        for (double[][] seg : new double[][][]{{{0,0},{16,0}},{{16,0},{16,16}},{{16,16},{0,0}}}) {
            Store.SLine l=new Store.SLine(); l.crs=CRS.key; l.layer="DRAW";
            for (double[] p : seg) l.pts.add(new double[]{E-8+p[0],N-8+p[1]});
            a.store.lines.add(l);
        }
        a.afterEdit(); map(20,E,N-4);
        a.cad.clearSel(); a.cad.selKind=1; for (int i=0;i<3;i++) a.cad.selSet.add(i); a.cad.selIdx=0;
        a.cad.joinSelected(); a.cad.confirmJoin(); layout();
        assertEquals(1, a.store.lines.size());
        return a.store.lines.get(0);
    }

    @Test public void aJoinedPolygonColourShowsOnScreen() throws Exception {
        Store.SLine l=joinedSquare();
        assertTrue("the three lines closed into one area shape", l.closed);
        Bitmap before=screen();
        int greenBefore=countNear(before, 0xFF00FF00, 40);
        openColour();
        View grid=findDesc(a.cad.card,"inlineColor");
        assertNotNull("the palette is on the card", grid);
        View sw=findDesc(grid,"ACI 5");
        assertNotNull("the palette has the blue swatch", sw);
        sw.performClick(); layout();
        Bitmap after=screen();
        int greenAfter=countNear(after, 0xFF00FF00, 40);
        int blueAfter=countNear(after, Aci.rgb(5,false), 40);
        System.out.println("JOINED colour: greenBefore="+greenBefore+" greenAfter="+greenAfter+" blueAfter="+blueAfter);
        assertEquals("the shape stores the blue", 5, l.color);
        assertTrue("the joined polygon turns blue on screen: "+blueAfter, blueAfter>50);
        shot("joined-polygon-colour-after");
    }

    @Test public void theOtherPolygonSettingsApplyToo() throws Exception {
        Store.SLine l=drawnSquare();
        a.cad.clearSel(); a.cad.selKind=1; a.cad.selIdx=0; a.cad.cardExpand=0; a.cad.refreshCard(); layout();
        // linetype
        View lt=findDesc(a.cad.card,"Linetype");
        assertNotNull("the polygon card carries a Linetype cell", lt);
        lt.performClick(); layout();
        View ltGrid=findDesc(a.cad.card,"inlineLtype");
        System.out.println("LINETYPE grid present: "+(ltGrid!=null)+" ltype="+l.ltype);
        assertNotNull("the linetype picker opens", ltGrid);
        // lineweight
        View wt=findDesc(a.cad.card,"Lineweight");
        assertNotNull("the polygon card carries a Lineweight cell", wt);
        wt.performClick(); layout();
        View wtGrid=findDesc(a.cad.card,"inlineWeight");
        System.out.println("WEIGHT grid present: "+(wtGrid!=null)+" weight="+l.weight);
        assertNotNull("the weight picker opens", wtGrid);
        // layer
        View ly=findDesc(a.cad.card,"Layer");
        assertNotNull("the polygon card carries a Layer cell", ly);
        ly.performClick(); layout();
        View lyGrid=findDesc(a.cad.card,"inlineLayer");
        System.out.println("LAYER picker present: "+(lyGrid!=null)+" layer="+l.layer);
        assertNotNull("the layer picker opens", lyGrid);
        shot("polygon-settings");
    }

    @Test public void aHatchedPolygonFollowsItsColour() throws Exception {
        Store.SLine l=drawnSquare();
        l.hatchSolid=true;
        map(20,E,N-4);
        Bitmap before=screen();
        int redBefore=countNear(before, 0xFFFF0000, 60);
        openColour();
        View sw=findDesc(findDesc(a.cad.card,"inlineColor"),"ACI 5");
        assertNotNull(sw);
        sw.performClick(); layout();
        Bitmap after=screen();
        int blueAfter=countNear(after, Aci.rgb(5,false), 60);
        System.out.println("HATCHED colour: redBefore="+redBefore+" blueAfter="+blueAfter);
        assertTrue("the hatched polygon turns blue: "+blueAfter, blueAfter>50);
        shot("hatched-polygon-colour-after");
    }

    /** a block definition with one closed square member, placed once */
    private Store.SIns placedBlock() {
        Store.SBlk bk = new Store.SBlk("PARCEL");
        Store.SLine m = new Store.SLine(); m.crs = CRS.key; m.layer = "0"; m.closed = true;
        m.pts.add(new double[]{-8,-8}); m.pts.add(new double[]{8,-8}); m.pts.add(new double[]{8,8}); m.pts.add(new double[]{-8,8});
        bk.members.add(m);
        a.store.blocks.add(bk);
        Store.SIns ins = new Store.SIns(); ins.name = "PARCEL"; ins.crs = CRS.key; ins.e = E; ins.n = N;
        a.store.inserts.add(ins);
        a.afterEdit(); map(20, E, N-4);
        return ins;
    }

    @Test public void aSelectedBlockGetsItsOwnSettingsCard() throws Exception {
        Store.SIns ins = placedBlock();
        a.cad.clearSel(); a.cad.selKind = 1; a.cad.selIdx = -1; a.cad.selIns.add(0); a.cad.refreshCard(); layout();
        for (String cell : new String[]{"Color", "Linetype", "Lineweight", "Layer"}) {
            assertNotNull("a single selected block shows its " + cell + " cell", findDesc(a.cad.card, cell));
        }
        shot("block-card");
        Bitmap before = screen();
        int greenBefore = countNear(before, 0xFF00FF00, 40);
        findDesc(a.cad.card, "Color").performClick(); layout();
        assertEquals("the colour cell opens the palette", 1, a.cad.cardExpand);
        View grid = findDesc(a.cad.card, "inlineColor");
        assertNotNull("the palette is on the block card", grid);
        View sw = findDesc(grid, "ACI 5");
        assertNotNull("the palette has the blue swatch", sw);
        sw.performClick(); layout();
        assertEquals("the placement stores the blue", 5, ins.color);
        Bitmap after = screen();
        int blueAfter = countNear(after, Aci.rgb(5, false), 40);
        System.out.println("BLOCK colour: greenBefore=" + greenBefore + " blueAfter=" + blueAfter);
        assertTrue("the block's members turn blue on screen: " + blueAfter, blueAfter > 50);
        shot("block-colour-after");
    }

    @Test public void blockSettingsSurviveSaveAndReload() throws Exception {
        Store.SIns ins = placedBlock();
        ins.color = 5; ins.ltype = "DASHED"; ins.weight = 50; ins.layer = "ROAD";
        java.lang.reflect.Method toJson = Store.class.getDeclaredMethod("toJson"); toJson.setAccessible(true);
        org.json.JSONObject o = (org.json.JSONObject) toJson.invoke(a.store);
        java.lang.reflect.Method apply = Store.class.getDeclaredMethod("apply", org.json.JSONObject.class); apply.setAccessible(true);
        a.store.inserts.clear();
        apply.invoke(a.store, o);
        assertEquals(1, a.store.inserts.size());
        Store.SIns back = a.store.inserts.get(0);
        assertEquals("colour", 5, back.color);
        assertEquals("linetype", "DASHED", back.ltype);
        assertEquals("weight", 50, back.weight);
        assertEquals("layer", "ROAD", back.layer);
    }

    /** exactly his case: two arcs and two polylines that meet end to end, joined into one area */
    private Store.SLine arcsAndPolylinesJoined() {
        // polyline 1: (0,0) -> (10,0)
        Store.SLine p1=new Store.SLine(); p1.crs=CRS.key; p1.layer="DRAW"; p1.kind="";
        p1.pts.add(new double[]{E, N}); p1.pts.add(new double[]{E+10, N});
        // arc 1: (10,0) -> (20,0) bulging north, 3-point arc
        Store.SLine a1=new Store.SLine(); a1.crs=CRS.key; a1.layer="DRAW"; a1.kind="A";
        a1.pts.add(new double[]{E+10, N}); a1.pts.add(new double[]{E+15, N+5}); a1.pts.add(new double[]{E+20, N});
        // polyline 2: (20,0) -> (20,10)
        Store.SLine p2=new Store.SLine(); p2.crs=CRS.key; p2.layer="DRAW"; p2.kind="";
        p2.pts.add(new double[]{E+20, N}); p2.pts.add(new double[]{E+20, N+10});
        // arc 2: (20,10) -> (0,0) closing the ring
        Store.SLine a2=new Store.SLine(); a2.crs=CRS.key; a2.layer="DRAW"; a2.kind="A";
        a2.pts.add(new double[]{E+20, N+10}); a2.pts.add(new double[]{E+10, N+14}); a2.pts.add(new double[]{E, N});
        a.store.lines.add(p1); a.store.lines.add(a1); a.store.lines.add(p2); a.store.lines.add(a2);
        a.afterEdit(); map(19, E+10, N+5);
        a.cad.clearSel(); a.cad.selKind=1; a.cad.selIdx=0; for (int i=0;i<4;i++) a.cad.selSet.add(i);
        a.cad.joinSelected(); a.cad.confirmJoin(); layout();
        assertEquals("the four pieces joined into one", 1, a.store.lines.size());
        return a.store.lines.get(0);
    }

    @Test public void joiningTwoArcsAndTwoPolylinesKeepsTheColourAndLetsItChange() throws Exception {
        Store.SLine r = arcsAndPolylinesJoined();
        System.out.println("JOIN arcs+polylines: closed="+r.closed+" color="+r.color+" colorRgb="+Integer.toHexString(r.colorRgb)+" drawn="+Integer.toHexString(Aci.lineColor(r,false))+" kind="+r.kind);
        assertNotEquals("the joined area did not turn itself red", 0xFFFF0000, Aci.lineColor(r, false));
        Bitmap before = screen();
        int redBefore = countNear(before, 0xFFFF0000, 40);
        // the card he sees after the join
        a.cad.clearSel(); a.cad.selKind=1; a.cad.selIdx=0; a.cad.selSet.clear(); a.cad.selIns.clear(); a.cad.cardExpand=0; a.cad.refreshCard(); layout();
        View cell = findDesc(a.cad.card, "Color");
        if (cell == null) System.out.println("CARD AFTER JOIN: " + tree(a.cad.card));
        assertNotNull("the joined area's card carries a Colour cell", cell);
        cell.performClick(); layout();
        View grid = findDesc(a.cad.card, "inlineColor");
        assertNotNull("the palette opens on the joined area", grid);
        View sw = findDesc(grid, "ACI 5");
        assertNotNull("the palette has the blue swatch", sw);
        sw.performClick(); layout();
        System.out.println("AFTER PICK: color="+r.color+" colorRgb="+Integer.toHexString(r.colorRgb)+" drawn="+Integer.toHexString(Aci.lineColor(r,false)));
        assertEquals("the joined area takes the picked colour", 5, r.color);
        Bitmap after = screen();
        int blueAfter = countNear(after, Aci.rgb(5,false), 40);
        int redAfter = countNear(after, 0xFFFF0000, 40);
        System.out.println("JOIN colour on screen: redBefore="+redBefore+" redAfter="+redAfter+" blueAfter="+blueAfter);
        assertTrue("the joined area is blue on screen: "+blueAfter, blueAfter > 50);
        shot("arcs-join-colour");
    }

    private static String tree(View root) {
        StringBuilder sb=new StringBuilder();
        if (root instanceof android.widget.TextView) sb.append("[").append(((android.widget.TextView)root).getText()).append("]");
        if (root.getContentDescription()!=null) sb.append("{").append(root.getContentDescription()).append("}");
        if (root instanceof ViewGroup) { ViewGroup g=(ViewGroup)root; for(int i=0;i<g.getChildCount();i++) sb.append(tree(g.getChildAt(i))); }
        return sb.toString();
    }

    /** the same four pieces but carrying the colours an imported DWG gives them */
    private Store.SLine arcsAndPolylinesJoined(int aci, int rgb) {
        Store.SLine p1=new Store.SLine(); p1.crs=CRS.key; p1.layer="DRAW"; p1.kind=""; p1.color=aci; p1.colorRgb=rgb;
        p1.pts.add(new double[]{E, N}); p1.pts.add(new double[]{E+10, N});
        Store.SLine a1=new Store.SLine(); a1.crs=CRS.key; a1.layer="DRAW"; a1.kind="A"; a1.color=aci; a1.colorRgb=rgb;
        a1.pts.add(new double[]{E+10, N}); a1.pts.add(new double[]{E+15, N+5}); a1.pts.add(new double[]{E+20, N});
        Store.SLine p2=new Store.SLine(); p2.crs=CRS.key; p2.layer="DRAW"; p2.kind=""; p2.color=aci; p2.colorRgb=rgb;
        p2.pts.add(new double[]{E+20, N}); p2.pts.add(new double[]{E+20, N+10});
        Store.SLine a2=new Store.SLine(); a2.crs=CRS.key; a2.layer="DRAW"; a2.kind="A"; a2.color=aci; a2.colorRgb=rgb;
        a2.pts.add(new double[]{E+20, N+10}); a2.pts.add(new double[]{E+10, N+14}); a2.pts.add(new double[]{E, N});
        a.store.lines.add(a1); a.store.lines.add(p1); a.store.lines.add(a2); a.store.lines.add(p2);   // his order: arcs first
        a.afterEdit(); map(19, E+10, N+5);
        a.cad.clearSel(); a.cad.selKind=1; a.cad.selIdx=0; for (int i=0;i<4;i++) a.cad.selSet.add(i);
        a.cad.joinSelected(); a.cad.confirmJoin(); layout();
        assertEquals("the four pieces joined into one", 1, a.store.lines.size());
        return a.store.lines.get(0);
    }

    @Test public void aJoinOfByLayerPiecesDoesNotBakeInAColour() throws Exception {
        Store.SLine r = arcsAndPolylinesJoined(256, 0);   // 256 = ByLayer, as an imported DWG leaves it
        System.out.println("BYLAYER JOIN: color="+r.color+" colorRgb="+Integer.toHexString(r.colorRgb)+" drawn="+Integer.toHexString(Aci.lineColor(r,false)));
        Bitmap before = screen();
        int redBefore = countNear(before, 0xFFFF0000, 40);
        a.cad.clearSel(); a.cad.selKind=1; a.cad.selIdx=0; a.cad.selSet.clear(); a.cad.cardExpand=0; a.cad.refreshCard(); layout();
        View cell=findDesc(a.cad.card,"Color");
        assertNotNull("the joined area has a Colour cell", cell);
        cell.performClick(); layout();
        View grid=findDesc(a.cad.card,"inlineColor");
        assertNotNull("the palette opens", grid);
        View sw=findDesc(grid,"ACI 5");
        assertNotNull(sw); sw.performClick(); layout();
        System.out.println("BYLAYER AFTER PICK: color="+r.color+" colorRgb="+Integer.toHexString(r.colorRgb)+" drawn="+Integer.toHexString(Aci.lineColor(r,false)));
        Bitmap after=screen();
        int blueAfter=countNear(after, Aci.rgb(5,false), 40);
        int redAfter=countNear(after, 0xFFFF0000, 40);
        System.out.println("BYLAYER colour on screen: redBefore="+redBefore+" redAfter="+redAfter+" blueAfter="+blueAfter);
        shot("bylayer-join");
        assertNotEquals("a joined area of ByLayer pieces must not turn itself red", 0xFFFF0000, Aci.lineColor(r, false));
        assertTrue("and it takes the picked colour on screen: "+blueAfter, blueAfter > 50);
    }

    @Test public void aJoinOfRedPiecesCanStillBeRecoloured() throws Exception {
        Store.SLine r = arcsAndPolylinesJoined(0, 0xFF0000);
        System.out.println("RED JOIN: color="+r.color+" colorRgb="+Integer.toHexString(r.colorRgb)+" drawn="+Integer.toHexString(Aci.lineColor(r,false)));
        a.cad.clearSel(); a.cad.selKind=1; a.cad.selIdx=0; a.cad.selSet.clear(); a.cad.cardExpand=0; a.cad.refreshCard(); layout();
        View cell=findDesc(a.cad.card,"Color");
        if (cell==null) System.out.println("CARD: "+tree(a.cad.card));
        assertNotNull("the joined area has a Colour cell", cell);
        cell.performClick(); layout();
        View sw=findDesc(findDesc(a.cad.card,"inlineColor"),"ACI 5");
        assertNotNull(sw); sw.performClick(); layout();
        System.out.println("AFTER PICK: color="+r.color+" colorRgb="+Integer.toHexString(r.colorRgb)+" drawn="+Integer.toHexString(Aci.lineColor(r,false)));
        assertEquals(5, r.color);
        Bitmap after=screen();
        assertTrue("the shape is blue on screen", countNear(after, Aci.rgb(5,false), 40) > 50);
        shot("red-join-recoloured");
    }

    @Test public void theJoinedAreaOpensItsOwnCard() throws Exception {
        Store.SLine r = arcsAndPolylinesJoined(256, 0);
        layout();
        assertNotNull("the joined area's card is already open with its settings", findDesc(a.cad.card, "Color"));
        shot("joined-area-card");
    }

    @Test public void tappingInsideAnAreaShapeSelectsIt() throws Exception {
        Store.SLine l = drawnSquare();
        a.cad.setMode(CadUi.SELECT);
        a.cad.clearSel(); a.cad.selKind=0; a.cad.selIdx=-1; a.cad.refreshCard(); layout();
        double[] ll = CRS.toLatLon(E, N);
        android.graphics.Point sp = new android.graphics.Point();
        a.map.getProjection().toPixels(new GeoPoint(ll[0], ll[1]), sp);
        android.view.MotionEvent ev = android.view.MotionEvent.obtain(0, 0, android.view.MotionEvent.ACTION_UP, sp.x, sp.y, 0);
        boolean hit = a.cad.pick(ev); ev.recycle(); layout();
        System.out.println("TAP INSIDE: hit="+hit+" selKind="+a.cad.selKind+" selIdx="+a.cad.selIdx);
        assertTrue("a tap in the middle of the polygon selects it", hit);
        assertEquals("the polygon is the selection", 0, a.cad.selIdx);
        assertNotNull("its card carries the Colour cell", findDesc(a.cad.card, "Color"));
        shot("tap-inside-polygon");
    }

    @Test public void aDrawnPolygonColourShowsOnScreen() throws Exception {
        Store.SLine l=drawnSquare();
        Bitmap before=screen();
        int redBefore=countNear(before, 0xFFFF0000, 40);
        openColour();
        View grid=findDesc(a.cad.card,"inlineColor");
        assertNotNull("the palette is on the card", grid);
        View sw=findDesc(grid,"ACI 5");
        assertNotNull("the palette has the blue swatch", sw);
        sw.performClick(); layout();
        assertEquals("the shape stores the blue", 5, l.color);
        Bitmap after=screen();
        int blueAfter=countNear(after, Aci.rgb(5,false), 40);
        int redAfter=countNear(after, 0xFFFF0000, 40);
        System.out.println("POLYGON colour: redBefore="+redBefore+" redAfter="+redAfter+" blueAfter="+blueAfter);
        assertTrue("the polygon turns blue on screen: "+blueAfter, blueAfter>50);
        shot("polygon-colour-after");
    }
}
