package com.bplus.surveynavigator;

import android.graphics.*;
import android.view.View;
import java.io.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Join40Test {
    static final double E=553000,N=2734000;
    static final Crs CRS=Crs.fromKey("UTM:38");
    private MainActivity a;
    private ActivityController<MainActivity> controller;
    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang","en").putString("theme","light").putString("map","nomap").commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get(); a.store.lines.clear(); layout();
    }
    @After public void tearDown() { if(controller!=null) controller.pause().stop().destroy(); }
    private void layout() {
        View v=a.getWindow().getDecorView(); v.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.EXACTLY)); v.layout(0,0,1080,2280);
    }
    private void mapAt(double zoom,double e,double n) {
        double[] ll=CRS.toLatLon(e,n); a.map.setMaxZoomLevel(22.0);
        a.map.getController().setZoom(zoom); a.map.getController().setCenter(new GeoPoint(ll[0],ll[1])); layout();
    }
    private void map(double zoom) {
        double[] ll=CRS.toLatLon(E,N); a.map.setMaxZoomLevel(22.0);
        a.map.getController().setZoom(zoom); a.map.getController().setCenter(new GeoPoint(ll[0],ll[1])); layout();
    }
    private Store.SLine line(double[]... pts) {
        Store.SLine l=new Store.SLine(); l.crs=CRS.key; l.layer="DRAW";
        for(double[] p:pts) l.pts.add(p.length>2?new double[]{E+p[0],N+p[1],p[2]}:new double[]{E+p[0],N+p[1]});
        a.store.lines.add(l); return l;
    }
    private double[] p(double x,double y,double z) { return new double[]{x,y,z}; }
    private void select(int... ids) { a.cad.clearSel(); a.cad.selKind=1; a.cad.selIdx=ids[0]; for(int i:ids) a.cad.selSet.add(i); a.cad.refreshCard(); }
    private void all() { select(java.util.stream.IntStream.range(0,a.store.lines.size()).toArray()); }
    private boolean vertex(double e,double n,double z) { return a.store.lines.get(0).pts.stream().anyMatch(q->q.length==3&&Math.abs(q[0]-E-e)<1e-7&&Math.abs(q[1]-N-n)<1e-7&&q[2]==z); }
    private void shot(String name) throws Exception {
        layout(); View v=a.getWindow().getDecorView(); Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        File dir=new File("/tmp/join40-shots"); dir.mkdirs(); try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))) { b.compress(Bitmap.CompressFormat.PNG,100,out); } b.recycle();
    }
    @Test public void gapAndLevelsPreservedOnlyOnSelectedParts() throws Exception {
        line(p(-8,0,10),p(0,0,12)); line(p(.18,0,15),p(8,2,17)); Store.SLine unselected=line(p(8,2,17),p(9,3,18));
        select(0,1); a.afterEdit(); map(22); a.cad.joinSelected(); assertEquals(3,a.store.lines.size()); assertFalse(a.store.canUndo());
        shot("gap-preview"); a.cad.confirmJoin(); assertEquals(2,a.store.lines.size()); assertTrue(a.store.lines.contains(unselected));
        assertTrue(vertex(0,0,12)); assertTrue(vertex(.18,0,15)); assertEquals(0,a.cad.selTotal()); assertEquals(0,a.cad.selIdx);   // the result is selected on its own, so its card opens (Basem, Dec 29)
        shot("gap-joined"); assertTrue(a.store.undo()); assertEquals(3,a.store.lines.size()); assertFalse(a.store.canUndo()); assertTrue(a.store.redo()); assertEquals(2,a.store.lines.size());
    }
    @Test public void realFilletExplodeJoinPreservesCurvatureAndKnownElevations() throws Exception {
        line(p(-66,0,100),p(0,0,130)); line(p(0,-66,190),p(0,0,150));
        all(); a.cad.startCornerOp(2,18); a.cad.cornerPick(0,true); a.cad.cornerPick(1,true); a.cad.applyCorner2();
        assertEquals(0,a.cad.selTotal()); assertEquals(-1,a.cad.selIdx); assertTrue(a.store.lines.get(2).isArc());
        double[] anchor=a.store.lines.get(2).pts.get(1).clone(); a.afterEdit(); map(19.25); shot("fillet-finished");
        a.cad.selKind=1; a.cad.selIdx=2; a.cad.explodeSelected(); assertTrue(a.store.lines.size()>8);
        all(); shot("exploded-selected"); int pieces=a.store.lines.size(); a.cad.joinSelected(); assertEquals(pieces,a.store.lines.size()); shot("exploded-review");
        a.cad.confirmJoin(); assertEquals(1,a.store.lines.size()); assertEquals(0,a.cad.selTotal()); assertEquals(0,a.cad.selIdx);   // the result is selected on its own, so its card opens (Basem, Dec 29)
        assertTrue(vertex(-66,0,100)); assertTrue(vertex(0,-66,190)); assertTrue(a.store.lines.get(0).pts.stream().anyMatch(p->Arrays.equals(anchor,p)));
        assertTrue(a.store.lines.get(0).pts.size()>8); shot("exploded-rejoined"); assertTrue(a.store.undo()); assertEquals(pieces,a.store.lines.size());
    }
    @Test public void cancelKeepsSelectionAndDoesNotConsumeUndo() {
        line(p(-8,0,10),p(0,0,12)); line(p(0,0,15),p(8,2,17)); select(0,1);
        a.cad.joinSelected(); a.onBackPressed(); a.cad.confirmJoin(); assertEquals(2,a.store.lines.size()); assertFalse(a.store.canUndo()); assertEquals(2,a.cad.selTotal());
    }
    @Test public void touchingZDiffAndUnknownStaySeparate() {
        line(p(-8,0,10),p(0,0,12)); line(p(0,0,15),new double[]{8,0}); select(0,1); a.cad.joinSelected(); a.cad.confirmJoin();
        assertEquals(1,a.store.lines.size()); assertTrue(vertex(0,0,12)); assertTrue(vertex(0,0,15));
        assertTrue(a.store.lines.get(0).pts.stream().anyMatch(q->q[0]==E+8 && q.length==2));
    }
    @Test public void rejectBranchOrLargeGapWithoutChangingAnything() {
        line(p(-8,0,10),p(0,0,12)); line(p(0,0,15),p(8,0,17)); line(p(0,0,9),p(0,8,1)); all();
        a.cad.joinSelected(); a.cad.confirmJoin(); assertFalse(a.store.canUndo()); assertEquals(3,a.store.lines.size());
        a.store.lines.get(1).pts.get(0)[0]=E+.251; select(0,1); a.cad.joinSelected(); a.cad.confirmJoin(); assertEquals(3,a.store.lines.size());
    }
    @Test public void farShapeIsLeftOutAndTheTouchingOnesJoin() throws Exception {
        line(p(-8,0,10),p(0,0,12)); line(p(0,0,15),p(8,0,17)); Store.SLine far=line(p(25,25,1),p(35,35,2));
        select(0,1,2); a.afterEdit(); map(20); a.cad.joinSelected();
        assertEquals(3,a.store.lines.size()); assertFalse(a.store.canUndo());
        shot("far-left-out"); a.cad.confirmJoin();
        assertEquals(2,a.store.lines.size()); assertTrue(a.store.lines.contains(far));
        assertEquals(2,far.pts.size()); assertEquals(4,a.store.lines.get(0).pts.size());
        shot("far-joined"); assertTrue(a.store.undo()); assertEquals(3,a.store.lines.size());
    }
    @Test public void farShapeSelectedFirstDoesNotBlockTheTouchingPair() {
        Store.SLine far=line(p(25,25,1),p(35,35,2)); line(p(-8,0,10),p(0,0,12)); line(p(0,0,15),p(8,0,17));
        select(0,1,2); a.cad.joinSelected(); a.cad.confirmJoin();
        assertEquals(2,a.store.lines.size()); assertTrue(a.store.lines.contains(far)); assertEquals(2,far.pts.size());
        assertTrue(a.store.lines.stream().anyMatch(l -> l!=far && l.pts.size()==4));
    }
    @Test public void joinToleranceComesFromSettings() {
        line(p(-8,0,10),p(0,0,12)); line(p(.10,0,12),p(8,0,12)); select(0,1);
        a.store.prefs.edit().putFloat("joinTol",0.05f).apply();
        a.cad.joinSelected(); a.cad.confirmJoin();
        assertEquals(2,a.store.lines.size()); assertFalse(a.store.canUndo());
        a.store.prefs.edit().putFloat("joinTol",0.25f).apply();
        a.cad.joinSelected(); a.cad.confirmJoin(); assertEquals(1,a.store.lines.size());
        a.store.prefs.edit().remove("joinTol").apply(); assertEquals(0.25,a.cad.joinLimit(),0.0001);
    }
    @Test public void ignoreElevationsJoinsTheLineOnOneLevel() throws Exception {
        line(p(-8,0,10),p(0,0,12)); line(p(0,0,15),p(8,0,17)); select(0,1);
        a.cad.joinSelected(); a.cad.confirmJoin(); assertEquals(1,a.store.lines.size());
        assertTrue(vertex(0,0,12)); assertTrue(vertex(0,0,15)); assertTrue(a.store.undo());
        select(0,1); a.afterEdit(); map(20); a.cad.joinSelected(); a.cad.joinIgnoreElevation(); shot("ignore-levels-review");
        a.cad.confirmJoin(); assertEquals(1,a.store.lines.size());
        assertEquals(3,a.store.lines.get(0).pts.size());
        assertEquals(1,a.store.lines.get(0).pts.stream().filter(q -> q[0]==E && q[1]==N).count());   // one point, one level at the joint
        assertTrue(a.store.lines.get(0).pts.stream().anyMatch(q -> q[0]==E-8 && q[2]==10));
        assertTrue(a.store.lines.get(0).pts.stream().anyMatch(q -> q[0]==E+8 && q[2]==17));
    }
    @Test public void defaultToleranceJoins24cmAndRejects26cm() {
        line(p(-8,0,10),p(0,0,12)); line(p(.24,0,12),p(8,0,12)); select(0,1);
        a.cad.joinSelected(); a.cad.confirmJoin(); assertEquals(1,a.store.lines.size());
        assertTrue(a.store.undo()); assertEquals(2,a.store.lines.size());
        a.store.lines.get(1).pts.get(0)[0]=E+.26; select(0,1);
        a.cad.joinSelected(); a.cad.confirmJoin(); assertEquals(2,a.store.lines.size()); assertFalse(a.store.canUndo());
    }
    @Test public void ignoreElevationsKeepsTheHorizontalTolerance() {
        line(p(-8,0,10),p(0,0,12)); line(p(.30,0,15),p(8,0,17)); select(0,1);
        a.cad.joinSelected(); a.cad.joinIgnoreElevation(); a.cad.confirmJoin();
        assertEquals(2,a.store.lines.size()); assertFalse(a.store.canUndo());
        a.store.lines.get(1).pts.get(0)[0]=E+.10; select(0,1);
        a.cad.joinSelected(); a.cad.joinIgnoreElevation(); a.cad.confirmJoin();
        assertEquals(1,a.store.lines.size());
        assertTrue(a.store.undo()); assertEquals(2,a.store.lines.size());
        assertTrue(a.store.lines.get(0).pts.stream().anyMatch(q -> q.length==3 && q[2]==12));
        assertTrue(a.store.lines.get(1).pts.stream().anyMatch(q -> q.length==3 && q[2]==15));
    }
    @Test public void rejoinClosedLoopDropsOnlyExactDuplicate() {
        line(p(0,0,3),p(8,0,4)); line(p(8,8,5),p(8,0,4)); line(p(0,8,6),p(8,8,5)); line(p(0,0,3),p(0,8,6)); all();
        a.cad.joinSelected(); a.cad.confirmJoin(); assertEquals(1,a.store.lines.size()); assertTrue(a.store.lines.get(0).closed); assertEquals(4,a.store.lines.get(0).pts.size());
    }
    @Test public void copyBackCancelsDraftAndRestoresOriginal() throws Exception {
        Store.SLine l=line(p(-15,0,10),p(15,0,12)); a.cad.startCopy(l); assertEquals(2,a.store.lines.size());
        for(double[] q:a.store.lines.get(1).pts) q[1]+=8;
        a.afterEdit(); map(21); shot("copy-preview");
        a.onBackPressed(); assertEquals(1,a.store.lines.size()); assertEquals(-1,a.cad.selIdx); assertFalse(a.cad.copyActive());
        shot("copy-cancel-after");
    }
    @Test public void cancelingFilletReviewPreservesSelectionGeometryAndUndo() {
        Store.SLine l=line(p(-66,0,100),p(0,0,130)); line(p(0,-66,190),p(0,0,150)); all();
        a.cad.startCornerOp(2,18); a.cad.cornerPick(0,true); a.cad.cornerPick(1,true);
        assertEquals(2,a.cad.cornerStage); a.onBackPressed();
        assertEquals(0,a.cad.cornerOp); assertEquals(2,a.cad.selTotal()); assertEquals(2,a.store.lines.size());
        assertArrayEquals(p(E,N,130),l.pts.get(1),0); assertFalse(a.store.canUndo());
    }
    @Test public void copyCancelDoesNotCreateRedoOrUndo() {
        Store.SLine l=line(p(-8,0,10),p(0,0,12)); a.cad.startCopy(l); assertEquals(2,a.store.lines.size());
        assertFalse(a.store.dirty); a.cad.closeCard(); assertEquals(1,a.store.lines.size());
        assertFalse(a.store.canUndo()); assertFalse(a.store.canRedo()); assertFalse(a.store.dirty);
    }
    @Test public void copyPreviewCannotLeakIntoViewSaveOrUndo() {
        Store.SLine l=line(p(-8,0,10),p(0,0,12)); a.store.save(); a.cad.startCopy(l);
        a.store.hidden.add("OTHER"); a.store.saveView();
        Store disk=new Store(a); assertEquals(1,disk.lines.size()); assertTrue(disk.hidden.contains("OTHER"));
        a.cad.confirmCopy(); assertEquals(2,new Store(a).lines.size()); assertTrue(a.store.undo());
        assertEquals(1,a.store.lines.size()); assertFalse(a.store.canUndo());
    }
    @Test public void rejectsNonFiniteArrayInputsBeforeAnyMutation() {
        Store.SLine l=line(p(-8,0,10),p(0,0,12));
        assertTrue(a.cad.arrayCopies(l,true,3,Double.NaN,0,0).isEmpty());
        assertTrue(a.cad.arrayCopies(l,false,3,3,Double.POSITIVE_INFINITY,0).isEmpty());
        assertTrue(a.cad.arrayCopies(l,false,3,2.5,1,1).isEmpty());
        assertEquals(1,a.store.lines.size()); assertFalse(a.store.canUndo());
    }
}
