// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.TextView;
import java.io.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;

/** The point card may only open Google Maps towards a position the app really knows.
 *  A drawing whose coordinate system it does not recognise is read as geographic numbers, so that
 *  position would be a guess. No live Maps request is made: the intent is captured and inspected. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PointDirectionsCrsTest {
    /* UTM 38N (EPSG:32638, WGS84) for 24.7006 N, 46.7016 E, computed from the standard Transverse Mercator
       series independently of Crs.java: E = 672138.3010 m, N = 2732864.6328 m. The same series puts 45 E on
       the zone's central meridian at E = 500000.000, so the reference values are anchored. */
    private static final double LAT=24.7006, LON=46.7016, UTM_E=672138.3010, UTM_N=2732864.6328;

    @Test public void projectedPointDirectionsCarryItsOwnWgs84Position()throws Exception{
        prefs("en","light");
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();
            KmzPreviewMap map=open(a,drawing(a,"UTM:38",UTM_E,UTM_N,Crs.utm(38,true,"UTM 38N")),LAT,LON);
            tapAt(map,LAT,LON);
            KmzPropertiesCard card=(KmzPropertiesCard)root().findViewWithTag("kmz-properties-card");
            assertTrue(card.isShown());
            View directions=root().findViewWithTag("kmz-point-directions");
            assertNotNull(directions);assertTrue(directions.isShown());
            settle(root());
            android.widget.ScrollView sv=(android.widget.ScrollView)((ViewGroup)card).getChildAt(1);
            sv.scrollTo(0,sv.getChildAt(0).getHeight());
            shot(root(),"directions-crs-verified");
            assertNoExternalActivity(a);
            assertTrue(directions.performClick());
            String[] destination=destination(a).split(",");
            assertEquals("latitude",LAT,Double.parseDouble(destination[0]),1e-6);
            assertEquals("longitude",LON,Double.parseDouble(destination[1]),1e-6);
        }
    }

    @Test public void unknownCoordinateSystemNeverOpensADirectionsDestination()throws Exception{
        // Small local coordinates such as 24.7 m east and 46.7 m north survive the lat/lon range check,
        // so an unknown key would otherwise send the user to 46.7016 N, 24.7006 E - central Romania.
        assertNoDirectionsOffered("SITE",24.7006,46.7016);
        assertNoDirectionsOffered("LOCAL",24.7006,46.7016);
        assertNoDirectionsOffered(null,24.7006,46.7016);
    }

    @Test public void geographicPointKeepsItsDirectionsAction()throws Exception{
        prefs("en","light");
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();
            KmzPreviewMap map=open(a,drawing(a,"GEO",LON,LAT,Crs.geo()),LAT,LON);
            tapAt(map,LAT,LON);
            View directions=root().findViewWithTag("kmz-point-directions");
            assertNotNull("geographic coordinates stay usable",directions);
            assertTrue(directions.performClick());
            assertEquals("24.700600,46.701600",destination(a));
        }
    }

    @Test public void onlyRecognisedCoordinateSystemsCount(){
        for(String ok:new String[]{"GEO","UTM:38","UTM:38S","UTM:1","UTM:60","AEA:38","TM:45.0:0.9996:500000.0:0.0"})
            assertTrue(ok,Crs.supported(ok));
        for(String bad:new String[]{null,"","local","LOCAL","SITE","site","EPSG:32638","UTM:0","UTM:61","UTM:","UTM:X","AEA:","TM:45:0.9996:500000","TM:45:0:500000:0","TM:a:b:c:d","geo","WGS84"})
            assertFalse(String.valueOf(bad),Crs.supported(bad));
    }

    private void assertNoDirectionsOffered(String crsKey,double easting,double northing)throws Exception{
        prefs("en","light");
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();
            Store m=unsupportedDrawing(a,crsKey);
            Store.SPoint p=point(crsKey,easting,northing);m.points.add(p);
            double[] shown=p.latLon();
            KmzPreviewMap map=open(a,new CadPreviewData(m,"Sample.dxf","dxf-preview-map",false),shown[0],shown[1]);
            tapAt(map,shown[0],shown[1]);
            KmzPropertiesCard card=(KmzPropertiesCard)root().findViewWithTag("kmz-properties-card");
            assertTrue("point card for "+crsKey,card.isShown());
            assertNull("no directions action for "+crsKey,root().findViewWithTag("kmz-point-directions"));
            assertFalse("no WGS 84 claim for "+crsKey,hasText(card,"Map coordinates · WGS 84"));
            assertFalse("no latitude claim for "+crsKey,hasText(card,"Latitude"));
            assertFalse("no longitude claim for "+crsKey,hasText(card,"Longitude"));
            assertTrue("the card names the unverified state",hasText(card,"Original coordinates · not verified"));
            assertTrue("the card shows the file's own numbers",hasText(card,"Easting")&&hasText(card,"Northing"));
            assertTrue("the card shows the stored system",hasText(card,crsKey==null||crsKey.trim().isEmpty()?"Not specified":crsKey));
            assertTrue("the card says why",hasText(card,"The numbers stored in the file, as the file records them. The app cannot verify their coordinate system, so this card shows no map coordinates and offers no directions."));
            assertNoExternalActivity(a);
            if("SITE".equals(crsKey))shot(root(),"directions-no-crs");
        }
    }

    /** A drawing whose project stores a coordinate system key the app does not interpret. */
    private static Store unsupportedDrawing(MainActivity a,String key)throws Exception{
        Store m=a.store.detachedDrawing("Synthetic",Crs.geo());
        java.lang.reflect.Field cur=Store.class.getDeclaredField("cur");cur.setAccessible(true);
        Object project=cur.get(m);
        java.lang.reflect.Field crs=project.getClass().getDeclaredField("crs");crs.setAccessible(true);crs.set(project,key);
        return m;
    }

    private static CadPreviewData drawing(MainActivity a,String crsKey,double easting,double northing,Crs drawingCrs){
        Store m=a.store.detachedDrawing("Synthetic",drawingCrs);
        m.points.add(point(crsKey,easting,northing));
        return new CadPreviewData(m,"Sample parcel.dxf","dxf-preview-map",false);
    }
    private static Store.SPoint point(String crsKey,double easting,double northing){
        Store.SPoint p=new Store.SPoint();p.crs=crsKey;p.name="Test ID";p.e=easting;p.n=northing;p.z=45;p.hasZ=true;return p;
    }
    private static KmzPreviewMap open(MainActivity a,CadPreviewData data,double lat,double lon)throws Exception{
        ownViewer(a).openDrawing(data);
        KmzPreviewMap map=root().findViewWithTag("dxf-preview-map");
        View root=root();settle(root);map.getController().setZoom(17.4);map.getController().setCenter(new GeoPoint(lat,lon));settle(root);
        return map;
    }
    private static String destination(MainActivity a){
        Intent started=null,pending;
        while((pending=Shadows.shadowOf(a).getNextStartedActivity())!=null)if(Intent.ACTION_VIEW.equals(pending.getAction()))started=pending;
        assertNotNull("a Maps action was started",started);
        Uri uri=started.getData();assertNotNull(uri);
        assertEquals("https",uri.getScheme());assertEquals("www.google.com",uri.getHost());
        assertEquals("/maps/dir/",uri.getPath());assertEquals("1",uri.getQueryParameter("api"));
        String destination=uri.getQueryParameter("destination");assertNotNull(destination);
        return destination;
    }
    private static void assertNoExternalActivity(MainActivity a){
        Intent pending;
        while((pending=Shadows.shadowOf(a).getNextStartedActivity())!=null)
            assertNotEquals("nothing external may start from selecting a point",Intent.ACTION_VIEW,pending.getAction());
    }
    private static boolean hasText(View v,String text){
        if(v instanceof TextView)return text.contentEquals(((TextView)v).getText());
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)if(hasText(((ViewGroup)v).getChildAt(i),text))return true;
        return false;
    }
    private static void shot(View root,String name){
        String dir=System.getProperty("shots","");if(dir.isEmpty())return;
        settle(root);Bitmap b=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);root.draw(c);
        try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}catch(IOException ignored){}
        b.recycle();
    }
    private static void prefs(String lang,String theme){RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang",lang).putString("theme",theme).putString("map","nomap").putBoolean("grid",false).commit();}
    private static KmzViewerUi ownViewer(MainActivity a)throws Exception{var f=MainActivity.class.getDeclaredField("kmzViewer");f.setAccessible(true);return (KmzViewerUi)f.get(a);}
    private static void tapAt(KmzPreviewMap v,double y,double x){
        var pr=v.getProjection();Point p=pr.toPixels(new GeoPoint(y,x),null),r=new Point();pr.rotateAndScalePoint(p.x,p.y,r);
        long now=SystemClock.uptimeMillis();for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
            MotionEvent e=MotionEvent.obtain(now,now+5,action,r.x,r.y,0);v.dispatchTouchEvent(e);e.recycle();
        }
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(340));
    }
    private static View root(){Dialog d=ShadowDialog.getLatestDialog();assertNotNull(d);return d.getWindow().getDecorView();}
    private static void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
    private static void settle(View root){
        int[] dim=root.getTag() instanceof int[]?(int[])root.getTag():new int[]{1080,2280};int w=dim[0],h=dim[1];
        for(int i=0;i<5;i++){idle();root.forceLayout();root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);root.getViewTreeObserver().dispatchOnPreDraw();}
    }
}
