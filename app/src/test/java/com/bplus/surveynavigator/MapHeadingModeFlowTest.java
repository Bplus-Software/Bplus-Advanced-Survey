// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.hardware.*;
import android.location.Location;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import java.io.File;
import java.io.FileOutputStream;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MapHeadingModeFlowTest {
    static final GeoPoint CENTER=new GeoPoint(24.7,46.7);
    @Test public void lockAndPhoneModesAreSeparateFromResetAndPositionFollow() throws Exception {
        prefs("en","light");
        var app=RuntimeEnvironment.getApplication();
        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION);
        SensorManager sensor=app.getSystemService(SensorManager.class);
        var shadow=Shadows.shadowOf(sensor);
        shadow.addSensor(ShadowSensor.newInstance(Sensor.TYPE_ROTATION_VECTOR));
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()) {
            var a=ctl.get(); View root=a.getWindow().getDecorView(); prepare(a,root,360,760);
            FollowMapView map=(FollowMapView)a.map; NorthControl dial=root.findViewWithTag("map-compass-mode");View reset=root.findViewWithTag("map-north-reset");
            assertTrue(Shadows.shadowOf(a.getSystemService(SensorManager.class)).hasListener(a));
            assertTrue(dial.isShown());assertTrue(reset.isShown());Rect dialBounds=bounds(dial), resetBounds=bounds(reset);
            assertEquals(dialBounds.left,resetBounds.left);assertEquals(dialBounds.right,resetBounds.right);assertTrue(resetBounds.top>dialBounds.bottom);
            MapTwistFlowTest.twist(map,30,1);assertEquals(30,map.getMapOrientation(),1);
            assertTrue(dial.performClick());assertEquals(MapHeading.Mode.LOCK_NORTH,dial.mode());assertEquals(0,map.getMapOrientation(),0);
            var lockedCenter=map.getMapCenter();double lockedZoom=map.getZoomLevelDouble();
            shot(root,"077-heading-locked");
            // No sensor angle is allowed to override a north lock; ordinary pinch zoom still works.
            a.applyPhoneHeading(90);assertEquals(0,map.getMapOrientation(),0);
            MapTwistFlowTest.twist(map,28,1);assertEquals(0,map.getMapOrientation(),0);
            MapTwistFlowTest.twist(map,0,1.4);assertTrue(map.getZoomLevelDouble()>lockedZoom+.2);
            map.getController().setZoom(lockedZoom);map.getController().setCenter(lockedCenter);settle(root,360,760);
            assertTrue(dial.performClick());assertEquals(MapHeading.Mode.FOLLOW_PHONE,dial.mode());
            var loc=new Location("gps");loc.setLatitude(24.7);loc.setLongitude(46.7);loc.setAccuracy(3);loc.setTime(System.currentTimeMillis());loc.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());a.onLocationChanged(loc);
            var before=map.getMapCenter();double zoom=map.getZoomLevelDouble();
            SensorEvent event=ShadowSensorManager.createSensorEvent(4,Sensor.TYPE_ROTATION_VECTOR);event.accuracy=SensorManager.SENSOR_STATUS_ACCURACY_HIGH;
            double half=Math.toRadians(32)/2;event.values[2]=(float)Math.sin(half);event.values[3]=(float)Math.cos(half);
            a.onSensorChanged(event);
            assertTrue("synthetic sensor moved the map clockwise for a westward turn: "+map.getMapOrientation(),map.getMapOrientation()>20&&map.getMapOrientation()<37);
            assertEquals(map.getMapOrientation(),dial.orientation(),0); assertFalse(a.following());
            assertEquals(before.getLatitude(),map.getMapCenter().getLatitude(),1e-7);assertEquals(before.getLongitude(),map.getMapCenter().getLongitude(),1e-7);assertEquals(zoom,map.getZoomLevelDouble(),0);
            settle(root,360,760);shot(root,"077-heading-phone");
            float followed=map.getMapOrientation();MapTwistFlowTest.twist(map,35,1);assertEquals(followed,map.getMapOrientation(),0);
            assertTrue(dial.performClick());assertEquals(MapHeading.Mode.LOCK_NORTH,dial.mode());assertEquals(0,map.getMapOrientation(),0);
            assertTrue(dial.performClick());var prev=map.getMapCenter();double prevZoom=map.getZoomLevelDouble();
            assertTrue(reset.performClick());assertEquals(MapHeading.Mode.FREE,dial.mode());assertEquals(0,map.getMapOrientation(),0);
            assertEquals(prev.getLatitude(),map.getMapCenter().getLatitude(),1e-7);assertEquals(prev.getLongitude(),map.getMapCenter().getLongitude(),1e-7);assertEquals(prevZoom,map.getZoomLevelDouble(),0);
            a.applyPhoneHeading(90);assertEquals(0,map.getMapOrientation(),0);settle(root,360,760);shot(root,"077-heading-reset");
            MapTwistFlowTest.twist(map,22,1);assertEquals(22,map.getMapOrientation(),1);
            assertEquals(dialBounds,bounds(dial));assertEquals(resetBounds,bounds(reset));
        }
    }
    @Test public void nameOnlyLabelsRestoreAndNameLengthKeepsTheLengthAtFarZoom() throws Exception {
        prefs("en","light");
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            var a=ctl.get();View root=a.getWindow().getDecorView();prepare(a,root,360,760);
            ((FollowMapView)a.map).setMapOrientation(27);
            a.map.getController().setZoom(17.35);a.map.getController().setCenter(CENTER);settle(root,360,760);shot(root,"077-lines-near");
            assertTrue(a.displayedElementLabels().containsAll(List.of("Access road","Ditch line")));
            a.map.getController().setZoom(15.4);a.map.getController().setCenter(CENTER);settle(root,360,760);shot(root,"077-lines-far");
            assertTrue(a.displayedElementLabels().toString(),a.displayedElementLabels().isEmpty());
            assertEquals(ElementLabelMode.NAME,ElementLabelChoices.read(a.store.prefs,ElementLabelMode.PROJECT).lines);
            ElementLabelChoices.save(a.store.prefs,ElementLabelMode.PROJECT,ElementLabelChoices.Group.LINES,ElementLabelMode.NAME_LENGTH);
            shot(root,null);assertFalse(a.displayedElementLabels().isEmpty());assertTrue(a.displayedElementLabels().stream().allMatch(x->x.endsWith(" m")&&!x.contains("\n")));
            a.map.getController().setZoom(16);a.map.getController().setCenter(CENTER);settle(root,360,760);shot(root,null);
            assertTrue(a.displayedElementLabels().stream().allMatch(x->!x.contains("\n")));
            // From far zoom, only restore the name after crossing the upper edge of the band.
            a.map.getController().setZoom(16.15);a.map.getController().setCenter(CENTER);settle(root,360,760);shot(root,null);
            assertTrue(a.displayedElementLabels().stream().anyMatch(x->x.startsWith("Access road\n")));
            assertEquals("Access road",a.store.lines.get(0).sourceName);
        }
    }
    @Test public void noSensorKeepsNorthLockAndResetWorksInNarrowArabicDarkMode() throws Exception {
        prefs("ar","dark");
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()) {
            var a=ctl.get();View root=a.getWindow().getDecorView();prepare(a,root,320,580);
            NorthControl dial=root.findViewWithTag("map-compass-mode");View reset=root.findViewWithTag("map-north-reset");
            assertTrue(dial.isShown());assertTrue(reset.isShown());assertTrue(dial.performClick());
            assertEquals(MapHeading.Mode.LOCK_NORTH,dial.mode());assertTrue(dial.performClick());
            assertEquals(MapHeading.Mode.LOCK_NORTH,dial.mode());shot(root,"077-heading-ar-compact");
            assertTrue(reset.performClick());assertEquals(MapHeading.Mode.FREE,dial.mode());
        }
    }
    private static void prefs(String language,String theme){RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
        .putString("lang",language).putString("theme",theme).putString("map","nomap").putBoolean("grid",true).commit();}
    private static void prepare(MainActivity a,View root,int w,int h){
        sample(a,"Access road",0x4084C5,new double[][]{{46.6979,24.7009},{46.6996,24.7012},{46.7016,24.70115}});
        sample(a,"Ditch line",0x4c9d81,new double[][]{{46.6980,24.69935},{46.6987,24.69965},{46.7001,24.69925},{46.70195,24.6996}});
        ElementLabelChoices.save(a.store.prefs,ElementLabelMode.PROJECT,ElementLabelChoices.Group.LINES,ElementLabelMode.NAME);
        a.refreshAll();settle(root,w,h);a.map.getController().setZoom(17.35);a.map.getController().setCenter(CENTER);settle(root,w,h);
    }
    private static void sample(MainActivity a,String name,int rgb,double[][] coords){Store.SLine l=new Store.SLine();l.crs=Crs.geo().key;l.layer="";l.colorRgb=rgb;l.sourceName=name;for(double[]v:coords)l.pts.add(v);a.store.lines.add(l);}
    private static Rect bounds(View v){int[] p=new int[2];v.getLocationInWindow(p);return new Rect(p[0],p[1],p[0]+v.getWidth(),p[1]+v.getHeight());}
    private static void settle(View root,int w,int h){for(int i=0;i<5;i++){
        root.forceLayout();root.measure(View.MeasureSpec.makeMeasureSpec(w*3,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h*3,View.MeasureSpec.EXACTLY));
        root.layout(0,0,w*3,h*3);root.getViewTreeObserver().dispatchOnPreDraw();Shadows.shadowOf(Looper.getMainLooper()).idle();
    }}
    private static void shot(View root,String name)throws Exception{
        Bitmap b=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888);root.draw(new Canvas(b));
        String dir=System.getProperty("shots","");if(name!=null&&!dir.isEmpty())try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));}b.recycle();
    }
}
