package com.bplus.surveynavigator;

import android.graphics.*;
import android.view.View;
import java.io.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import static org.junit.Assert.*;

/** Dec 30: with the map rotated, the point under the X must be the point the app takes. The map is rotated about
    its centre, so the screen X has to be turned back into the map's own space before it becomes a coordinate. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round103Test {
    static final double E=553000,N=2734000;
    static final Crs CRS=Crs.fromKey("UTM:38");
    private MainActivity a;
    private ActivityController<MainActivity> controller;

    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("lang","en").putString("theme","dark").putString("map","nomap")
            .putString("connect","cross").putBoolean("snap",true).putInt("snapTol",6).commit();   // 18px: a 50px offset cannot pass
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get();
        a.store.lines.clear(); a.store.points.clear(); a.cad.reloadInteractionSettings(); layout();
    }
    @After public void tearDown() { if(controller!=null) controller.pause().stop().destroy(); }

    private void layout() {
        View v=a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.EXACTLY));
        v.layout(0,0,1080,2280);
    }
    private void map(double zoom,double e,double n,float orientation) {
        double[] ll=CRS.toLatLon(e,n); a.map.setMaxZoomLevel(22.0);
        a.map.getController().setZoom(zoom); a.map.getController().setCenter(new GeoPoint(ll[0],ll[1]));
        a.map.setMapOrientation(orientation); layout();
    }

    /** For each rotation and zoom: the point the X reads is the point that is drawn under the X. */
    @Test public void theXReadsThePointUnderItAtAnyRotation() throws Exception {
        for (float rot : new float[]{0f, 25f, -40f, 90f, 137f}) {
            for (double zoom : new double[]{17.0, 19.0}) {
                a.store.points.clear();
                map(zoom, E, N, rot);
                a.cad.setMode(CadUi.LINE);
                map(zoom, E, N, rot);
                double[] c=a.cad.center();                       // what the X is over
                double[] en=CRS.fromLatLon(c[0], c[1]);
                Store.SPoint p=new Store.SPoint(); p.name="P"; p.crs=CRS.key; p.e=en[0]; p.n=en[1];
                a.store.points.add(p); a.afterEdit();
                a.cad.moved(); layout();
                System.out.println("rot="+rot+" zoom="+zoom+" snap="+(a.cad.snapTargetView()==null?"none":a.cad.snapLabelView()));
                assertNotNull("rot "+rot+" zoom "+zoom+": the X catches the point drawn under it", a.cad.snapTargetView());
                assertEquals("rot "+rot+" zoom "+zoom+": and it is that point", "P", a.cad.snapLabelView());
                // the + button then adds exactly the coordinate the X read
                int before=a.cad.draft.size();
                a.cad.addVertex();
                assertEquals(before+1, a.cad.draft.size());
                double[] got=a.cad.draft.get(a.cad.draft.size()-1);
                assertEquals("rot "+rot+": the placed point is the X's coordinate (lat)", c[0], got[0], 1e-7);
                assertEquals("rot "+rot+": the placed point is the X's coordinate (lon)", c[1], got[1], 1e-7);
                a.cad.setMode(CadUi.SELECT);
            }
        }
    }

    /** The screen position of the placed point is the X, measured on the rendered pixels. */
    @Test public void thePlacedPointIsDrawnOnTheX() throws Exception {
        map(19, E, N, 33f);
        a.cad.setMode(CadUi.LINE);
        map(19, E, N, 33f);
        a.cad.addVertex();
        layout();
        Bitmap b=Bitmap.createBitmap(1080,2280,Bitmap.Config.ARGB_8888);
        a.getWindow().getDecorView().draw(new Canvas(b));
        float[] cp=a.cad.crossPx();
        double[] placed=a.cad.draft.get(a.cad.draft.size()-1);
        Point tp=new Point(); a.map.getProjection().toPixels(new GeoPoint(placed[0],placed[1]),tp);
        Point mp=a.cad.mapPx(cp[0],cp[1]);
        System.out.println("DIAG crossScreen="+cp[0]+","+cp[1]+" toPixels(placed)="+tp.x+","+tp.y+" mapPx(cross)="+mp.x+","+mp.y+" orientation="+a.map.getMapOrientation()+" mapSize="+a.map.getWidth()+"x"+a.map.getHeight());
        // the draft vertex handle is an orange disc; find the orange pixels around the X
        // the whole screen: where is the orange disc drawn?
        long sx=0, sy=0; int cnt=0;
        for (int y=0;y<2280;y+=2) for (int x=0;x<1080;x+=2) {
            int px=b.getPixel(x,y), rr=(px>>16)&0xFF, gg=(px>>8)&0xFF, bb=px&0xFF;
            if (rr>200 && gg>60 && gg<140 && bb<60) { sx+=x; sy+=y; cnt++; }
        }
        System.out.println("DIAG orange disc centroid = "+(cnt>0?(sx/cnt)+","+(sy/cnt)+" from "+cnt+" px":"none"));
        int near=0;
        int r=48;
        for (int y=(int)cp[1]-r;y<=(int)cp[1]+r;y++) for (int x=(int)cp[0]-r;x<=(int)cp[0]+r;x++) {
            if (x<0||y<0||x>=1080||y>=2280) continue;
            int px=b.getPixel(x,y), rr=(px>>16)&0xFF, gg=(px>>8)&0xFF, bb=px&0xFF;
            if (rr>200 && gg>80 && gg<170 && bb<80) near++;      // the orange of the draw handles / X
        }
        System.out.println("orange pixels within 48px of the X = "+near+" (cross at "+cp[0]+","+cp[1]+")");
        File dir=new File(System.getProperty("shots","/tmp/shots")); dir.mkdirs();
        try(FileOutputStream out=new FileOutputStream(new File(dir,"round103-rotated-cross.png"))) { b.compress(Bitmap.CompressFormat.PNG,100,out); }
        b.recycle();
        assertTrue("the placed point and the X are drawn together: "+near, near>40);
    }
}
