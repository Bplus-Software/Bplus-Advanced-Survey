// GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Point;
import android.view.View;
import org.junit.*;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.android.controller.ActivityController;
import java.io.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class CornerSide39Test {
    private static final double E=553000, N=2734000;
    private final Crs crs=Crs.fromKey("UTM:38");
    private ActivityController<MainActivity> controller;
    private MainActivity a;
    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("lang","en").putString("theme","light").putString("map","nomap").commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get();
        a.store.lines.clear();
        layout();
        a.map.getController().setZoom(19.0);
        center();
    }
    @After public void tearDown() { if(controller!=null) controller.pause().stop().destroy(); }
    private void center() {
        double[] ll=crs.toLatLon(E,N); a.map.getController().setCenter(new GeoPoint(ll[0],ll[1]));
        layout();
    }
    private void layout() {
        View v=a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.EXACTLY));
        v.layout(0,0,1080,2280);
    }
    private Store.SLine line(int color, double[]... points) {
        Store.SLine l=new Store.SLine(); l.crs=crs.key; l.layer="DRAW";
        l.colorRgb=color;
        for(double[] p:points) l.pts.add(p.length==3?new double[]{E+p[0],N+p[1],p[2]}:new double[]{E+p[0],N+p[1]});
        a.store.lines.add(l); return l;
    }
    private void tap(double e,double n) {
        double[] ll=crs.toLatLon(E+e,N+n);
        Point p=a.map.getProjection().toPixels(new GeoPoint(ll[0],ll[1]),null);
        a.cad.cornerTap(p.x,p.y);
    }
    private void fixture(boolean reverse) {
        double[] A={-72,59,10}, B={72,-59,30};
        double[] C={-55,-76,15}, D={55,76,35};
        line(0xFFDB5B23,reverse?B:A,reverse?A:B);
        line(0xFF2E8D48,reverse?D:C,reverse?C:D);
        a.afterEdit(); center();
    }
    private void selectLower(int op) { a.cad.startCornerOp(op,24); tap(42,-34.4167); tap(-35,-48.3636); assertEquals(2,a.cad.cornerStage); }
    @Test public void renderFillet() throws Exception { fixture(false); selectLower(2); shot("fillet"); }
    @Test public void renderChamfer() throws Exception { fixture(false); selectLower(1); shot("chamfer"); }
    @Test public void filletRetainsTappedArmsAndUndoRestoresEndpointsAndZ() {
        fixture(false); selectLower(2);
        assertTrue(a.cad.cornerPrev.size() > 2);
        assertTrue(a.cad.cornerPrev.stream().allMatch(p -> p[1] < N));
        assertEquals(2, a.store.lines.size());
        tap(42, -34.4167); // a tap during review cannot change it
        assertEquals(2, a.cad.cornerStage);
        a.cad.applyCorner2();
        Store.SLine arc=a.store.lines.get(2);
        assertTrue(arc.isArc()); assertEquals(3,arc.pts.size());
        double[] p=arc.pts.get(0), m=arc.pts.get(1), q=arc.pts.get(2);
        assertTrue(p[2]>20 && p[2]<30); assertTrue(q[2]>15 && q[2]<25);
        assertEquals(24,DrawGeo.arc3(p[0],p[1],m[0],m[1],q[0],q[1])[2],1e-4);
        a.store.undo(); assertEquals(2,a.store.lines.size());
        assertArrayEquals(new double[]{E-72,N+59,10},a.store.lines.get(0).pts.get(0),0);
        assertArrayEquals(new double[]{E+55,N+76,35},a.store.lines.get(1).pts.get(1),0);
    }
    @Test public void chamferIsStraightAndEndpointOrderDoesNotChangeTheChosenSide() {
        fixture(true); selectLower(1);
        assertEquals(2,a.cad.cornerPrev.size());
        for(double[] p:a.cad.cornerPrev) { assertTrue(p[1]<N); assertEquals(24,Math.hypot(p[0]-E,p[1]-N),1e-6); }
        a.cad.applyCorner2();
        Store.SLine line=a.store.lines.get(2); assertTrue(line.isPlain()); assertEquals(2,line.pts.size());
        assertEquals(N-59,a.store.lines.get(0).pts.get(0)[1],0);
        assertEquals(N-76,a.store.lines.get(1).pts.get(1)[1],0);
    }
    @Test public void nearSideCanDifferFromCloserEndpointForTrim() {
        Store.SLine target=line(0,new double[]{-80,0,5},new double[]{20,0,25});
        Store.SLine edge=line(0,new double[]{-65,-40},new double[]{-65,40});
        a.cad.startCornerOp(3,0); tap(-55,0); tap(-65,30);
        assertEquals(2,a.cad.cornerStage); a.cad.applyCorner2();
        assertEquals(E-80,target.pts.get(0)[0],0); // small left ray survives
        assertArrayEquals(new double[]{E-65,N,8},target.pts.get(1),1e-6);
        assertEquals(2, edge.pts.size()); assertEquals(E-65,edge.pts.get(0)[0],0);
    }
    @Test public void extendUsesPickedEndAndKeepsBoundary() {
        Store.SLine target=line(0,new double[]{-60,0},new double[]{-20,0});
        Store.SLine edge=line(0,new double[]{0,-30},new double[]{0,30});
        a.cad.startCornerOp(4,0); tap(-25,0); tap(0,24);
        assertEquals(2,a.cad.cornerStage); a.cad.applyCorner2();
        assertEquals(E-60,target.pts.get(0)[0],0);
        assertEquals(E,target.pts.get(1)[0],1e-6); assertEquals(N-30,edge.pts.get(0)[1],0);
    }
    @Test public void tapsAwayFromGapStillExtendBothEnds() {
        line(0,new double[]{-75,0},new double[]{-15,0});
        line(0,new double[]{0,15},new double[]{0,75});
        a.cad.startCornerOp(2,24); tap(-58,0); tap(0,56);
        assertEquals(2,a.cad.cornerStage);
        assertArrayEquals(new double[]{E-24,N},a.cad.cornerCut1,1e-6);
        assertArrayEquals(new double[]{E,N+24},a.cad.cornerCut2,1e-6);
    }
    private void shot(String name) throws Exception {
        center(); View v=a.getWindow().getDecorView();
        double[] ll = crs.toLatLon(E,N);
        Point center = a.map.getProjection().toPixels(new GeoPoint(ll[0],ll[1]),null);
        assertTrue("crossing rendered in viewport, got " + center, center.x>0 && center.x<a.map.getWidth() && center.y>0 && center.y<a.map.getHeight());
        Bitmap bmp=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(bmp)); new File("/tmp/corner-shots").mkdirs();
        File dir=new File(System.getProperty("shots",System.getProperty("java.io.tmpdir")),"corner-shots");dir.mkdirs();
        try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))) { bmp.compress(Bitmap.CompressFormat.PNG,100,out); }
        bmp.recycle();
    }
}
