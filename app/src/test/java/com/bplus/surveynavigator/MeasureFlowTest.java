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

/** View-only measurement control and the Google Maps action on a point card. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MeasureFlowTest {
    private static final GeoPoint CENTER=new GeoPoint(24.7,46.7);

    @Test public void measureButtonSitsAboveTheRailAndOpensAVerticalColumnBesideIt()throws Exception{
        prefs("en","light");
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();ElementLabelChoices.save(a.store.prefs,ElementLabelMode.PREVIEW,ElementLabelChoices.Group.LINES,ElementLabelMode.NAME);
            KmzViewerUi viewer=ownViewer(a);viewer.openDrawing(sample(a,"dxf"));
            View root=root();KmzPreviewMap map=root.findViewWithTag("dxf-preview-map");show(map,root);
            View measure=root.findViewWithTag("kmz-measure"),locate=root.findViewWithTag("kmz-locate-follow");
            assertNotNull(measure);assertNotNull(locate);assertTrue(measure.isShown());
            assertTrue("measure is above the other buttons",bounds(measure).top<bounds(locate).top);
            View menu=root.findViewWithTag("kmz-measure-menu");assertNotNull(menu);assertEquals(View.GONE,menu.getVisibility());
            assertTrue(measure.performClick());settle(root);
            assertEquals(View.VISIBLE,menu.getVisibility());
            View length=root.findViewWithTag("kmz-measure-length"),area=root.findViewWithTag("kmz-measure-area");
            assertNotNull(length);assertNotNull(area);assertTrue(length.isShown());assertTrue(area.isShown());
            assertTrue("column is beside the rail",bounds(length).left>bounds(measure).right);
            assertTrue("column stacks vertically",bounds(area).top>bounds(length).bottom);
            shot(root,"measure-impl-1-open").recycle();
            assertTrue(measure.performClick());settle(root);
            assertEquals(View.GONE,menu.getVisibility());
        }
    }

    @Test public void lengthAndAreaMeasurementsStayOnTheMapAndClearOnSecondPress()throws Exception{
        prefs("en","light");
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();ElementLabelChoices.save(a.store.prefs,ElementLabelMode.PREVIEW,ElementLabelChoices.Group.LINES,ElementLabelMode.NAME);
            KmzViewerUi viewer=ownViewer(a);viewer.openDrawing(sample(a,"dxf"));
            View root=root();KmzPreviewMap map=root.findViewWithTag("dxf-preview-map");show(map,root);
            shot(root,"measure-impl-2-closed").recycle();
            root.findViewWithTag("kmz-measure").performClick();settle(root);
            root.findViewWithTag("kmz-measure-length").performClick();settle(root);
            assertEquals(KmzPreviewMap.Measure.LENGTH,map.measureMode());
            tapAt(map,24.7012,46.6999);
            KmzPropertiesCard card=(KmzPropertiesCard)root.findViewWithTag("kmz-properties-card");
            assertTrue(card.isShown());
            assertEquals(1,map.displayedMeasurements().size());
            assertTrue(map.displayedMeasurements().get(0).endsWith(" m"));
            shot(root,"measure-impl-3-length").recycle();
            card.show(null);settle(root);
            assertFalse(card.isShown());
            assertEquals("value stays after the card closes",1,map.displayedMeasurements().size());
            root.findViewWithTag("kmz-measure-area").performClick();settle(root);
            assertEquals(KmzPreviewMap.Measure.AREA,map.measureMode());
            tapAt(map,24.69825,46.7007);
            assertTrue(card.isShown());
            assertEquals(2,map.displayedMeasurements().size());
            assertTrue(map.displayedMeasurements().get(1).endsWith("m²"));
            shot(root,"measure-impl-4-area").recycle();
            card.show(null);settle(root);
            shot(root,"measure-impl-5-stays").recycle();
            root.findViewWithTag("kmz-measure-area").performClick();settle(root);
            assertEquals(KmzPreviewMap.Measure.OFF,map.measureMode());
            assertTrue(map.displayedMeasurements().isEmpty());
        }
    }

    @Test public void pointCardOpensGoogleMapsDirectionsOnlyWhenPressed()throws Exception{
        prefs("en","light");
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();ElementLabelChoices.save(a.store.prefs,ElementLabelMode.PREVIEW,ElementLabelChoices.Group.LINES,ElementLabelMode.NAME);
            KmzViewerUi viewer=ownViewer(a);viewer.openDrawing(sample(a,"dxf"));
            View root=root();KmzPreviewMap map=root.findViewWithTag("dxf-preview-map");show(map,root);
            tapAt(map,24.7006,46.7016);
            KmzPropertiesCard card=(KmzPropertiesCard)root.findViewWithTag("kmz-properties-card");
            assertTrue(card.isShown());
            View directions=root.findViewWithTag("kmz-point-directions");
            assertNotNull(directions);assertTrue(directions.isShown());
            Intent pending=Shadows.shadowOf(a).getNextStartedActivity();
            while(pending!=null&&!Intent.ACTION_VIEW.equals(pending.getAction()))pending=Shadows.shadowOf(a).getNextStartedActivity();
            assertNull("selecting a point opens nothing external",pending);
            shot(root,"measure-impl-6-point").recycle();
            assertTrue(directions.performClick());
            Intent started=Shadows.shadowOf(a).getNextStartedActivity();
            assertNotNull(started);assertEquals(Intent.ACTION_VIEW,started.getAction());
            Uri uri=started.getData();assertNotNull(uri);
            assertEquals("https",uri.getScheme());assertEquals("www.google.com",uri.getHost());
            assertEquals("/maps/dir/",uri.getPath());
            assertEquals("1",uri.getQueryParameter("api"));
            assertEquals("24.700600,46.701600",uri.getQueryParameter("destination"));
        }
    }

    private static CadPreviewData sample(MainActivity a,String ext){
        Store m=a.store.detachedDrawing("Synthetic",Crs.geo());m.points.add(point("Test ID",46.7016,24.7006));
        Store.SLine road=line("Access road",0x428ecd,false,new double[][]{{46.6979,24.7010},{46.6999,24.7012},{46.7019,24.7010}});m.lines.add(road);
        m.lines.add(line("Parcel 12",0x619d82,true,new double[][]{{46.6998,24.6988},{46.7018,24.6989},{46.7016,24.6977},{46.6996,24.6976}}));
        return new CadPreviewData(m,"Sample parcel."+ext,ext+"-preview-map",false);
    }
    private static Store.SLine line(String n,int rgb,boolean closed,double[][] xy){Store.SLine l=new Store.SLine();l.crs="GEO";l.layer="ROAD";l.sourceName=n;l.closed=closed;l.colorRgb=rgb;l.pts.addAll(Arrays.asList(xy));return l;}
    private static Store.SPoint point(String n,double x,double y){Store.SPoint p=new Store.SPoint();p.crs="GEO";p.name=n;p.e=x;p.n=y;p.z=45;p.hasZ=true;return p;}
    private static void prefs(String lang,String theme){RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang",lang).putString("theme",theme).putString("map","nomap").putBoolean("grid",false).commit();}
    private static KmzViewerUi ownViewer(MainActivity a)throws Exception{var f=MainActivity.class.getDeclaredField("kmzViewer");f.setAccessible(true);return (KmzViewerUi)f.get(a);}
    private static void show(KmzPreviewMap map,View root){settle(root);map.getController().setZoom(17.4);map.getController().setCenter(CENTER);settle(root);}
    private static void tapAt(KmzPreviewMap v,double y,double x){
        var pr=v.getProjection();Point p=pr.toPixels(new GeoPoint(y,x),null),r=new Point();pr.rotateAndScalePoint(p.x,p.y,r);
        long now=SystemClock.uptimeMillis();for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
            MotionEvent e=MotionEvent.obtain(now,now+5,action,r.x,r.y,0);v.dispatchTouchEvent(e);e.recycle();
        }
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(340));
    }
    private static Rect bounds(View v){int[] a=new int[2];v.getLocationInWindow(a);return new Rect(a[0],a[1],a[0]+v.getWidth(),a[1]+v.getHeight());}
    private static View root(){Dialog d=ShadowDialog.getLatestDialog();assertNotNull(d);return d.getWindow().getDecorView();}
    private static void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
    private static void settle(View root){
        int[] dim=root.getTag() instanceof int[]?(int[])root.getTag():new int[]{1080,2280};int w=dim[0],h=dim[1];
        for(int i=0;i<5;i++){idle();root.forceLayout();root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);root.getViewTreeObserver().dispatchOnPreDraw();}
    }
    private static Bitmap shot(View root,String name)throws IOException{
        settle(root);Bitmap b=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);root.draw(c);
        String dir=System.getProperty("shots","");if(name!=null&&!dir.isEmpty())try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));}return b;
    }
}
