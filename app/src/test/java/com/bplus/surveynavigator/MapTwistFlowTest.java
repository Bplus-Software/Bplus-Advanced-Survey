// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MapTwistFlowTest {
    private static final String[] FIXED={"map-locate-follow","map-fit-work","map-zoom-in","map-zoom-out","map-add"};
    @Test public void realTwistTurnsTheDrawingAndNorthControlWithoutMovingChrome() throws Exception {
        prefs("en","light");
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()) {
            var a=ctl.get(); View root=a.getWindow().getDecorView(); drawSample(a); settle(root,360,760); position(a); settle(root,360,760);
            FollowMapView map=(FollowMapView)a.map;
            NorthControl north=root.findViewWithTag("map-compass-mode"); assertTrue(north.isShown());
            Rect before=box(north); Rect[] fixed=allBoxes(root);
            assertAligned(north,fixed);
            assertEquals(0,map.getMapOrientation(),0);
            String baseline=a.store.csv();
            GeoPoint geo=new GeoPoint(24.701,46.700);
            Point p0=map.getProjection().toPixels(geo,null);
            var c0=map.getMapCenter(); double z0=map.getZoomLevelDouble();
            shot(root,"en-north-up");
            twist(map,36,1);
            settle(root,360,760);
            assertEquals(36,map.getMapOrientation(),1.0);
            assertEquals(map.getMapOrientation(),north.orientation(),0);
            assertEquals(before,box(north));assertArrayEquals(fixed,allBoxes(root));
            Point p1=map.getProjection().toPixels(geo,null);map.getProjection().rotateAndScalePoint(p1.x,p1.y,p1);
            shot(root,"en-twisted");
            var c1=map.getMapCenter();
            assertTrue("north of the center turns toward the upper right: "+p0+" -> "+p1,p1.x-p0.x>20 && p1.y>p0.y);
            assertEquals("pure twist holds zoom",z0,map.getZoomLevelDouble(),1e-6);
            assertEquals(c0.getLatitude(),c1.getLatitude(),.000004);
            assertEquals(c0.getLongitude(),c1.getLongitude(),.000004);
            double z=map.getZoomLevelDouble();var center=map.getMapCenter();
            assertTrue(root.findViewWithTag("map-north-reset").performClick()); settle(root,360,760);
            assertEquals(0,map.getMapOrientation(),0);assertEquals(0,north.orientation(),0);
            assertEquals(z,map.getZoomLevelDouble(),0);
            assertEquals(center.getLatitude(),map.getMapCenter().getLatitude(),1e-8);
            assertEquals(center.getLongitude(),map.getMapCenter().getLongitude(),1e-8);
            assertEquals(baseline,a.store.csv());assertArrayEquals(fixed,allBoxes(root));
            shot(root,"en-north-reset");
            twist(map,0,1.55);
            assertEquals(0,map.getMapOrientation(),0);
            assertTrue("straight two-finger pinch still zooms",map.getZoomLevelDouble()>z+.3);
        }
    }
    @Test public void rotatedPointCanStillBeSelectedAndArabicNorthUsesPhysicalLeftRail() throws Exception {
        prefs("ar","dark");
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()) {
            var a=ctl.get();View root=a.getWindow().getDecorView();drawSample(a);settle(root,320,760);position(a);settle(root,320,760);
            FollowMapView map=(FollowMapView)a.map;
            NorthControl north=root.findViewWithTag("map-compass-mode"); assertAligned(north,allBoxes(root));
            twist(map,-30,1);settle(root,320,760);
            assertEquals(-30,map.getMapOrientation(),1);
            assertEquals(-30,north.orientation(),1);
            shot(root,"ar-twisted-narrow");
            double[] ll=a.store.points.get(0).latLon();
            var pr=map.getProjection();Point p=pr.toPixels(new GeoPoint(ll[0],ll[1]),null);pr.rotateAndScalePoint(p.x,p.y,p);
            long t=SystemClock.uptimeMillis();
            MotionEvent down=MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,p.x,p.y,0);
            MotionEvent up=MotionEvent.obtain(t,t+40,MotionEvent.ACTION_UP,p.x,p.y,0);
            try {map.dispatchTouchEvent(down);map.dispatchTouchEvent(up);} finally {down.recycle();up.recycle();}
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(400));
            assertEquals("touch maps to the rotated survey point",0,a.selected);
            assertTrue(root.findViewWithTag("map-north-reset").performClick());assertEquals(0,map.getMapOrientation(),0);
        }
    }
    @Test public void selectedDrawingPinchStillScalesTheShapeRatherThanTheCamera() {
        prefs("en","light");
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()) {
            var a=ctl.get();View root=a.getWindow().getDecorView();
            Store.SLine line=new Store.SLine();line.crs=Crs.geo().key;line.layer="";
            line.pts.add(new double[]{46.696,24.700});line.pts.add(new double[]{46.704,24.700});
            a.store.lines.add(line);a.refreshAll();settle(root,360,760);position(a);settle(root,360,760);
            a.cad.selKind=1;a.cad.selIdx=0;
            FollowMapView map=(FollowMapView)a.map;
            double width=line.pts.get(1)[0]-line.pts.get(0)[0], zoom=map.getZoomLevelDouble();
            twist(map,0,1.35);
            assertTrue("the selected shape still owns its two-finger scale gesture",line.pts.get(1)[0]-line.pts.get(0)[0]>1.2*width);
            assertEquals(0,map.getMapOrientation(),0);assertEquals(zoom,map.getZoomLevelDouble(),1e-6);
        }
    }
    private static void prefs(String lang,String theme) {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("map","nomap").putString("lang",lang).putString("theme",theme).putBoolean("grid",true).commit();
    }
    private static void drawSample(MainActivity a) {
        double[][] v={{46.699,24.701},{46.7008,24.701},{46.70115,24.6996},{46.6998,24.699},{46.699,24.6998}};
        Store.SLine l=new Store.SLine();l.crs=Crs.geo().key;l.layer="";l.closed=true;l.colorRgb=0x4c88c8;
        for(int i=0;i<v.length;i++) {
            l.pts.add(v[i].clone());Store.SPoint p=new Store.SPoint();p.crs=Crs.geo().key;p.name=String.valueOf(i+1);p.e=v[i][0];p.n=v[i][1];a.store.points.add(p);
        }
        a.store.lines.add(l);a.refreshAll();
    }
    private static void position(MainActivity a) {
        a.map.getController().stopAnimation(false);a.map.getController().setZoom(17.35);
        a.map.getController().setCenter(new GeoPoint(24.700,46.700));
    }
    private static void assertAligned(NorthControl north,Rect[] fixed) {
        Rect n=box(north);
        for(int i=0;i<4;i++){assertEquals(fixed[i].left,n.left);assertEquals(fixed[i].right,n.right);}
        assertTrue(n.bottom<fixed[0].top);
    }
    private static Rect[] allBoxes(View root){Rect[] r=new Rect[FIXED.length];for(int i=0;i<r.length;i++){View v=root.findViewWithTag(FIXED[i]);assertNotNull(FIXED[i],v);assertTrue(FIXED[i],v.isShown());r[i]=box(v);}return r;}
    private static Rect box(View v){int[] xy=new int[2];v.getLocationInWindow(xy);return new Rect(xy[0],xy[1],xy[0]+v.getWidth(),xy[1]+v.getHeight());}
    private static void settle(View root,int w,int h){for(int i=0;i<4;i++){
        root.forceLayout();root.measure(View.MeasureSpec.makeMeasureSpec(w*3,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h*3,View.MeasureSpec.EXACTLY));
        root.layout(0,0,w*3,h*3);root.getViewTreeObserver().dispatchOnPreDraw();Shadows.shadowOf(Looper.getMainLooper()).idle();
    }}
    static void twist(FollowMapView map,double degrees,double finalScale) {
        long t=SystemClock.uptimeMillis();float x=map.getWidth()/2f,y=map.getHeight()/2f,r=120;
        dispatch(map,t,0,MotionEvent.ACTION_DOWN,x,y,r,0,1);
        dispatch(map,t,10,MotionEvent.ACTION_POINTER_DOWN|(1<<MotionEvent.ACTION_POINTER_INDEX_SHIFT),x,y,r,0,2);
        for(int i=1;i<=16;i++) {
            double fraction=Math.max(0,i-2)/14.0;
            dispatch(map,t,20+30*i,MotionEvent.ACTION_MOVE,x,y,(float)(r*(1+(finalScale-1)*fraction)),degrees*fraction,2);
        }
        float radius=(float)(r*finalScale);
        dispatch(map,t,520,MotionEvent.ACTION_POINTER_UP|(1<<MotionEvent.ACTION_POINTER_INDEX_SHIFT),x,y,radius,degrees,2);
        dispatch(map,t,550,MotionEvent.ACTION_UP,x,y,radius,degrees,1);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100));
    }
    private static void dispatch(FollowMapView map,long time,int delay,int action,float x,float y,float radius,double angle,int count){
        double theta=Math.toRadians(angle);MotionEvent.PointerProperties[] properties=new MotionEvent.PointerProperties[count];MotionEvent.PointerCoords[] coords=new MotionEvent.PointerCoords[count];
        for(int i=0;i<count;i++){int sign=2*i-1;properties[i]=new MotionEvent.PointerProperties();properties[i].id=4+2*i;properties[i].toolType=MotionEvent.TOOL_TYPE_FINGER;
            coords[i]=new MotionEvent.PointerCoords();coords[i].x=x+(float)(sign*radius*Math.cos(theta));coords[i].y=y+(float)(sign*radius*Math.sin(theta));coords[i].pressure=1;coords[i].size=1;}
        MotionEvent e=MotionEvent.obtain(time,time+delay,action,count,properties,coords,0,0,1,1,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0);
        try{map.dispatchTouchEvent(e);}finally{e.recycle();}
    }
    private static void shot(View root,String id)throws Exception{
        String dir=System.getProperty("shots","");if(dir.isEmpty())return;
        Bitmap b=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888);root.draw(new Canvas(b));
        try(FileOutputStream f=new FileOutputStream(new File(dir,id+".png"))){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,f));}b.recycle();
    }
}
