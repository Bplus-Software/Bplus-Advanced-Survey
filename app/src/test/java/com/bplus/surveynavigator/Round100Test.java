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

/** Dec 29 round 3: every action on a card must answer a tap anywhere on the button - the icon, the
    caption and the cell itself - and every cell keeps a 48dp touch height. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round100Test {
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
    private static View findDesc(View root, String desc) {
        if (root == null) return null;
        if (desc.equals(root.getContentDescription())) return root;
        if (root instanceof ViewGroup) { ViewGroup g=(ViewGroup)root; for(int i=0;i<g.getChildCount();i++){ View f=findDesc(g.getChildAt(i),desc); if(f!=null) return f; } }
        return null;
    }
    private Store.SLine drawnSquare() {
        Store.SLine l=new Store.SLine(); l.crs=CRS.key; l.layer="DRAW"; l.closed=true;
        l.pts.add(new double[]{E-8,N-8}); l.pts.add(new double[]{E+8,N-8}); l.pts.add(new double[]{E+8,N+8}); l.pts.add(new double[]{E-8,N+8});
        a.store.lines.add(l); a.afterEdit(); map(20,E,N-4); return l;
    }
    private void selectShape() {
        a.cad.clearSel(); a.cad.selKind=1; a.cad.selIdx=0; a.cad.cardExpand=-1; a.cad.refreshCard(); layout();
    }

    @Test public void everyCardCellIsATallEnoughTargetWithClickableIconAndCaption() throws Exception {
        drawnSquare(); selectShape();
        int min=Math.round(48*a.getResources().getDisplayMetrics().density);
        int checked=0;
        for (String name : new String[]{"Color","Linetype","Lineweight","Layer","Zoom to","Delete"}) {
            View cell=findDesc(a.cad.card,name);
            if (cell==null) continue;               // a card may hide a cell it does not need here
            checked++;
            assertTrue(name+" cell is at least 48dp tall: "+cell.getHeight()+" < "+min, cell.getHeight()>=min);
            assertTrue(name+" cell is clickable", cell.isClickable());
            ViewGroup g=(ViewGroup)cell;
            View icon=null, caption=null;
            for (int i=0;i<g.getChildCount();i++) {
                View c=g.getChildAt(i);
                if (c instanceof android.widget.TextView) caption=c; else icon=c;
            }
            assertNotNull(name+" has an icon slot", icon);
            assertNotNull(name+" has a caption", caption);
            assertTrue(name+" icon carries the action", icon.isClickable());
            assertTrue(name+" caption carries the action", caption.isClickable());
            // both sit inside the cell's own touch box, so neither can be drawn outside the target
            int[] cellXY=new int[2]; cell.getLocationInWindow(cellXY);
            for (View c : new View[]{icon,caption}) {
                int[] xy=new int[2]; c.getLocationInWindow(xy);
                assertTrue(name+" child inside the cell box", xy[0]>=cellXY[0] && xy[1]>=cellXY[1]
                    && xy[0]+c.getWidth()<=cellXY[0]+cell.getWidth() && xy[1]+c.getHeight()<=cellXY[1]+cell.getHeight());
            }
        }
        assertTrue("the card shows its action cells: "+checked, checked>=4);
    }

    @Test public void aTapOnTheIconOrTheCaptionOpensTheSameThingAsTheCell() throws Exception {
        drawnSquare();
        for (int part=0; part<3; part++) {
            selectShape();
            View cell=findDesc(a.cad.card,"Color");
            assertNotNull(cell);
            ViewGroup g=(ViewGroup)cell;
            View icon=null, caption=null;
            for (int i=0;i<g.getChildCount();i++) { View c=g.getChildAt(i); if (c instanceof android.widget.TextView) caption=c; else icon=c; }
            View target = part==0 ? cell : part==1 ? icon : caption;
            target.performClick(); layout();
            assertEquals("part "+part+" opens the palette", 1, a.cad.cardExpand);
        }
    }
}
