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

/** Dec 29 round 4: the pick centre must be exactly where the crosshair is drawn, in every draw mode, and the
    line card loses its Shape row (two icons beside the check) and its second magnet. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round101Test {
    static final double E=553000,N=2734000;
    static final Crs CRS=Crs.fromKey("UTM:38");
    private MainActivity a;
    private ActivityController<MainActivity> controller;

    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang","en").putString("theme","dark").putString("map","nomap").commit();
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
    private static View findDesc(View root, String desc) {
        if (root == null) return null;
        if (desc.equals(root.getContentDescription())) return root;
        if (root instanceof ViewGroup) { ViewGroup g=(ViewGroup)root; for(int i=0;i<g.getChildCount();i++){ View f=findDesc(g.getChildAt(i),desc); if(f!=null) return f; } }
        return null;
    }
    private static int countDesc(View root, String desc) {
        if (root == null) return 0;
        int n = desc.equals(root.getContentDescription()) ? 1 : 0;
        if (root instanceof ViewGroup) { ViewGroup g=(ViewGroup)root; for(int i=0;i<g.getChildCount();i++) n += countDesc(g.getChildAt(i),desc); }
        return n;
    }
    private Store.SPoint storedPoint(String name, double e, double n) {
        Store.SPoint p=new Store.SPoint(); p.name=name; p.crs=CRS.key; p.e=e; p.n=n;
        a.store.points.add(p); a.afterEdit(); return p;
    }

    /** The pick centre is the crosshair: projecting the picked lat/lon back lands on the drawn X, for every
        draft size (each one changes the card's height, and with it the free area the X sits in). */
    @Test public void thePickCentreIsTheCrosshairAtEveryCardHeight() throws Exception {
        map(19,E,N); a.cad.setMode(CadUi.LINE);
        double[][] v={{E-20,N-20},{E-10,N-5},{E+5,N+10}};
        for (int i=0;i<=v.length;i++) {
            if (i>0) { map(19,v[i-1][0],v[i-1][1]); a.cad.addVertex(); layout(); a.cad.refreshCard(); layout(); }
            float[] cp=a.cad.crossPx();
            double[] ll=a.cad.center();
            Point px=new Point(); a.map.getProjection().toPixels(new GeoPoint(ll[0],ll[1]),px);
            System.out.println("draft="+i+" cross=("+cp[0]+","+cp[1]+") picked=("+px.x+","+px.y+")");
            assertEquals("draft "+i+": pick x is the X", cp[0], px.x, 2.5);
            assertEquals("draft "+i+": pick y is the X", cp[1], px.y, 2.5);
        }
        shot("round101-crosshair");
    }

    /** A point taken with Add point lands exactly on the X, even when a stored point sits under it. */
    @Test public void aPointLandsExactlyOnTheCrosshair() throws Exception {
        map(19,E,N); a.cad.setMode(CadUi.LINE); a.cad.addVertex(); layout();
        double[] c=a.cad.center();
        double[] en=CRS.fromLatLon(c[0],c[1]);
        storedPoint("A1", en[0], en[1]);          // a point right under the X
        a.cad.moved(); layout();
        assertNotNull("the X catches the point under it", a.cad.snapTargetView());
        assertEquals("it is the point under the X, not a neighbour", "A1", a.cad.snapLabelView());
        int before=a.cad.draft.size();
        a.cad.addVertex();
        assertEquals(before+1, a.cad.draft.size());
        double[] last=a.cad.draft.get(a.cad.draft.size()-1);
        Point px=new Point(); a.map.getProjection().toPixels(new GeoPoint(last[0],last[1]),px);
        float[] cp=a.cad.crossPx();
        System.out.println("placed=("+px.x+","+px.y+") cross=("+cp[0]+","+cp[1]+")");
        assertEquals("the new vertex is on the X", cp[0], px.x, 2.5);
        assertEquals("the new vertex is on the X", cp[1], px.y, 2.5);
        // the card just grew (the readouts appeared) and with it the X moved: the snap must be read again at the new X,
        // not left pointing where the X used to be - that was his «the pick centre is away from the X» (Basem, Dec 29)
        layout();
        assertNotNull("after the card grew the snap still follows the X", a.cad.snapTargetView());
        float[] cp2=a.cad.crossPx();
        Point px2=new Point(); a.map.getProjection().toPixels(new GeoPoint(last[0],last[1]),px2);
        assertEquals("and it is the point under the new X", cp2[0], px2.x, 2.5);
        assertEquals("and it is the point under the new X", cp2[1], px2.y, 2.5);
        shot("round101-placed-on-cross");
    }

    /** Choosing «tap on points» in Settings removes the X completely. */
    @Test public void tapPickingRemovesTheCrosshair() throws Exception {
        map(19,E,N); a.cad.setMode(CadUi.LINE); layout();
        assertEquals("the X shows while drawing with the crosshair setting", View.VISIBLE, a.cad.crossView().getVisibility());
        a.store.prefs.edit().putString("connect","tap").apply();
        a.cad.reloadInteractionSettings(); layout();
        assertEquals("tap picking hides the X at once", View.GONE, a.cad.crossView().getVisibility());
        a.cad.moved(); layout();
        assertEquals("and it stays hidden while drawing", View.GONE, a.cad.crossView().getVisibility());
        a.cad.addVertex(); layout();
        assertEquals("still hidden after a point", View.GONE, a.cad.crossView().getVisibility());
        shot("round101-tap-mode-no-cross");
        a.store.prefs.edit().putString("connect","cross").apply(); a.cad.reloadInteractionSettings(); layout();
        assertEquals("back to the crosshair setting brings it back", View.VISIBLE, a.cad.crossView().getVisibility());
    }

    /** The card must not rebuild itself in a loop: a refresh that posts a re-read which refreshes again would
        spin the main thread for as long as the card is open (found Dec 30 in the 1.0.101 review). */
    @Test public void theCardDoesNotRebuildItselfInALoop() throws Exception {
        map(19,E,N); a.cad.setMode(CadUi.LINE); a.cad.addVertex(); map(19,E-15,N-15); a.cad.addVertex(); layout();
        org.robolectric.shadows.ShadowLooper sl=org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper());
        View first=a.cad.card.getChildAt(0);
        int rebuilds=0;
        for (int i=0;i<60;i++) {
            try { sl.runOneTask(); } catch (Throwable t) { break; }
            View now=a.cad.card.getChildAt(0);
            if (now!=first) { rebuilds++; first=now; }
        }
        System.out.println("card rebuilds over 60 queued tasks = "+rebuilds);
        assertTrue("the card rebuilt itself "+rebuilds+" times", rebuilds<=2);
    }

    /** A map control the card covers hides itself: nothing floats over a card (Basem, earlier request, re-checked Dec 29). */
    @Test public void mapControlsUnderTheCardHide() throws Exception {
        map(19,E,N); a.cad.setMode(CadUi.LINE); a.cad.addVertex(); map(19,E-15,N-15); a.cad.addVertex(); layout();
        android.view.ViewTreeObserver o=a.getWindow().getDecorView().getViewTreeObserver();
        o.dispatchOnPreDraw(); layout();
        View rail=a.mapRail();
        assertNotNull("the map rail exists", rail);
        assertTrue("the rail has buttons", ((ViewGroup)rail).getChildCount()>0);
        android.graphics.Rect card=new android.graphics.Rect(0,0,a.cad.cardWrap.getWidth(),a.cad.cardWrap.getHeight());
        int[] c0=new int[2], r0=new int[2];
        a.cad.cardWrap.getLocationOnScreen(c0); card.offset(c0[0],c0[1]);
        int covered=0, leaking=0;
        for (int i=0;i<((ViewGroup)rail).getChildCount();i++) {
            View v=((ViewGroup)rail).getChildAt(i);
            if (v.getVisibility()==View.GONE) continue;
            v.getLocationOnScreen(r0);
            android.graphics.Rect vr=new android.graphics.Rect(r0[0],r0[1],r0[0]+v.getWidth(),r0[1]+v.getHeight());
            boolean hit=android.graphics.Rect.intersects(card,vr);
            System.out.println("rail child "+i+" rect="+vr+" covered="+hit+" visibility="+v.getVisibility());
            if (hit) { covered++; if (v.getVisibility()!=View.INVISIBLE) leaking++; }
        }
        assertTrue("at least one rail button sits over the card in this layout", covered>0);
        assertEquals("no map button may float over the card", 0, leaking);
    }

    /** One magnet, and Straight/Curved as two icons in the action row instead of a Shape row of their own. */
    @Test public void theLineCardHasOneMagnetAndTheShapeIconsInTheActionRow() throws Exception {
        map(19,E,N); a.cad.setMode(CadUi.LINE); a.cad.addVertex(); map(19,E-15,N-15); a.cad.addVertex(); layout();
        View card=a.cad.card;
        assertNotNull(card);
        assertEquals("the card carries the magnet once", 1, countDesc(card,"Snap"));
        assertNotNull("Straight is an icon in the action row", findDesc(card,"Straight"));
        assertNotNull("Curved is an icon in the action row", findDesc(card,"Curved"));
        assertNull("the Shape row is gone", findDesc(card,"Shape"));
        int h=card.getHeight();
        System.out.println("line card height with 2 points = "+h+"px = "+(h/a.getResources().getDisplayMetrics().density)+"dp");
        shot("round101-line-card");
        assertTrue("the line card stays compact: "+h+"px", h < a.getResources().getDisplayMetrics().density*380);
        // the two shape icons flip the draft between straight and curved
        findDesc(card,"Curved").performClick(); layout();
        assertTrue("Curved selects the curved draft", a.cad.curveDraw);
        findDesc(a.cad.card,"Straight").performClick(); layout();
        assertFalse("Straight selects the straight draft", a.cad.curveDraw);
    }
}
