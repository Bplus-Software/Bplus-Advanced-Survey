// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.location.Location;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PointDirectionsFlowTest {
    public static class CaptureActivity extends MainActivity {
        final List<Intent> opened=new ArrayList<>(); boolean noMaps, noBrowser;
        @Override public void startActivity(Intent intent){
            if(!Intent.ACTION_VIEW.equals(intent.getAction())){super.startActivity(intent);return;}
            opened.add(intent);
            if(intent.getPackage()!=null&&noMaps||intent.getPackage()==null&&noBrowser)throw new ActivityNotFoundException();
        }
    }
    @Test public void directionsOnBothGuidanceScreensUseTheCurrentPointAndNeverMarkDone()throws Exception{
        verify("en","light",360,760,true);
    }
    @Test @Config(sdk=33,qualifiers="w320dp-h580dp-xxhdpi") public void arabicDarkLargeFontButtonDoesNotTouchPrimary()throws Exception{
        RuntimeEnvironment.setFontScale(1.25f);verify("ar","dark",320,580,false);
    }
    private void verify(String lang,String theme,int w,int h,boolean withLocation)throws Exception{
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang",lang).putString("map","nomap").putString("theme",theme).commit();
        try(var ctl=Robolectric.buildActivity(CaptureActivity.class).setup()){
            var a=ctl.get();View root=a.getWindow().getDecorView();
            Store.SPoint p1=point("P1",46.7001,24.69994),p2=point("P2",46.7005,24.70037);
            a.store.points.add(p1);a.store.points.add(p2);a.refreshAll();call(a,"select",int.class,0);
            if(withLocation){var l=new Location("gps");l.setLatitude(24.7-0.00027);l.setLongitude(46.7-0.00023);l.setAccuracy(3.8f);l.setElapsedRealtimeNanos(android.os.SystemClock.elapsedRealtimeNanos());a.onLocationChanged(l);}
            call(a,"setGuiding",boolean.class,true);settle(root,w,h);
            View button=root.findViewWithTag("guide-compass-google-maps"), mapButton=root.findViewWithTag("guide-map-google-maps");
            View done=find(root,lang.equals("en")?"Point done":"تمت النقطة");
            assertTrue(button.isShown());assertFalse(mapButton.isShown());assertNotNull(done);layout(button,done,a);
            TextView acc=(TextView)field(a,"stakeAcc"); assertTrue(acc.length()>0); assertTrue("GPS status remains fully visible",bounds(acc).bottom<=bounds(button).top);
            String before=a.store.csv();shot(root,lang,w,h,"compass");
            assertTrue(button.performClick());assertEquals(1,a.opened.size());assertEquals("com.google.android.apps.maps",a.opened.get(0).getPackage());assertDestination(a.opened.get(0),p1);
            assertFalse(p1.reached);assertEquals(before,a.store.csv());assertEquals(0,a.selected);
            View map=find(root,lang.equals("en")?"Map":"خريطة");assertNotNull(map);assertTrue(map.performClick());settle(root,w,h);
            assertTrue(mapButton.isShown());assertFalse(button.isShown());layout(mapButton,find(root,lang.equals("en")?"Done":"تمت"),a);
            a.map.getController().setZoom(18);a.map.getController().setCenter(new GeoPoint(24.7,46.7));settle(root,w,h);shot(root,lang,w,h,"map");
            call(a,"step",int.class,1);a.opened.clear();a.noMaps=true;
            assertTrue(mapButton.performClick());assertEquals(2,a.opened.size());assertNull(a.opened.get(1).getPackage());assertDestination(a.opened.get(1),p2);
            assertEquals(1,a.selected);assertFalse(p2.reached);assertEquals(before,a.store.csv());
            call(a,"select",int.class,-1);settle(root,w,h);assertFalse(mapButton.isShown());
        }
    }
    @Test public void projectedCoordinatesAreConvertedAndInvalidDestinationRejected(){
        Crs crs=Crs.fromKey("UTM:38");double[] en=crs.fromLatLon(24.7,46.7);
        Store.SPoint p=point("Projected",en[0],en[1]);p.crs=crs.key;
        var uri=PointDirections.destination(p);assertNotNull(uri);
        String[] d=uri.getQueryParameter("destination").split(",");assertEquals(24.7,Double.parseDouble(d[0]),.000001);assertEquals(46.7,Double.parseDouble(d[1]),.000001);
        p.e=Double.NaN;assertNull(PointDirections.destination(p));p.crs="GEO";p.e=181;p.n=2;assertNull(PointDirections.destination(p));
        p.e=46.7;p.n=24.7;
        for(String invalid:new String[]{null,"unknown","UTM:61","TM:","TM:45.0:0.0:0.0:0.0"}){p.crs=invalid;assertNull(invalid,PointDirections.destination(p));}
    }
    private static void assertDestination(Intent i,Store.SPoint p){
        assertEquals(Intent.ACTION_VIEW,i.getAction());assertEquals("https",i.getData().getScheme());assertEquals("www.google.com",i.getData().getHost());assertEquals("/maps/dir/",i.getData().getPath());
        assertEquals(new java.util.HashSet<>(java.util.Arrays.asList("api","destination")),i.getData().getQueryParameterNames());assertEquals("1",i.getData().getQueryParameter("api"));
        double[] ll=p.latLon();assertEquals(ll[0]+","+ll[1],i.getData().getQueryParameter("destination"));assertNull(i.getExtras());
    }
    private static Store.SPoint point(String name,double lon,double lat){Store.SPoint p=new Store.SPoint();p.name=name;p.crs="GEO";p.e=lon;p.n=lat;p.hasZ=true;p.z=73;return p;}
    private static Object field(MainActivity a,String name)throws Exception{var f=MainActivity.class.getDeclaredField(name);f.setAccessible(true);return f.get(a);}
    private static void call(MainActivity a,String method,Class<?> arg,Object v)throws Exception{var m=MainActivity.class.getDeclaredMethod(method,arg);m.setAccessible(true);m.invoke(a,v);}
    private static Rect bounds(View v){int[] p=new int[2];v.getLocationInWindow(p);return new Rect(p[0],p[1],p[0]+v.getWidth(),p[1]+v.getHeight());}
    private static void layout(View b,View primary,MainActivity a){assertNotNull(primary);Rect little=bounds(b),big=bounds(primary);assertTrue(little.toString(),little.width()>=a.ui.dp(44)&&little.height()>=a.ui.dp(44));assertTrue(little.width()<big.width());assertTrue(little.bottom<=big.top);}
    private static View find(View v,String text){if(!v.isShown())return null;if(v instanceof TextView&&((TextView)v).getText().toString().equals(text))return v;if(v instanceof ViewGroup)for(int j=0;j<((ViewGroup)v).getChildCount();j++){View m=find(((ViewGroup)v).getChildAt(j),text);if(m!=null)return m;}return null;}
    private static void settle(View root,int w,int h){for(int i=0;i<5;i++){Shadows.shadowOf(Looper.getMainLooper()).idle();root.forceLayout();root.measure(View.MeasureSpec.makeMeasureSpec(w*3,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h*3,View.MeasureSpec.EXACTLY));root.layout(0,0,w*3,h*3);root.getViewTreeObserver().dispatchOnPreDraw();}}
    private static void shot(View root,String lang,int w,int h,String mode)throws Exception{String dir=System.getProperty("shots","");if(dir.isEmpty())return;Bitmap b=Bitmap.createBitmap(w*3,h*3,Bitmap.Config.ARGB_8888);root.draw(new Canvas(b));try(FileOutputStream o=new FileOutputStream(new File(dir,"077-directions-"+lang+"-"+mode+".png"))){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,o));}b.recycle();}
}
