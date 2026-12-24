// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.app.Dialog;
import android.graphics.*;
import android.hardware.*;
import android.location.Location;
import android.os.*;
import android.view.*;
import android.widget.TextView;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class UnifiedViewOnlyFlowTest {
    private static final GeoPoint CENTER=new GeoPoint(24.7,46.7);
    private static final String[] TOOLS={"kmz-locate-follow","kmz-fit-file","kmz-zoom-in","kmz-zoom-out","kmz-element-labels","view-heading-mode","view-heading-reset"};
    private static final String GEO="<kml><Document><Placemark><name>Access road</name><LineString><coordinates>46.6978,24.7008 46.6999,24.70095 46.7018,24.7008</coordinates></LineString></Placemark><Placemark><name>BM</name><Point><coordinates>46.7015,24.69915,45</coordinates></Point></Placemark></Document></kml>";
    @Test public void cadAndGeographicShareOneViewerWithoutTouchingProjectOrStoredFiles()throws Exception{
        prefs("en","light");
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();a.store.points.add(point("Project point",46.6,24.8));assertTrue(a.store.save());
            String active=a.store.currentId();File f=new File(a.getFilesDir(),"projects/"+active+".json");byte[] initial=Files.readAllBytes(f.toPath());
            int projects=a.store.projects().size();boolean undo=a.store.canUndo();
            KmzViewLibrary library=new KmzViewLibrary(a.getNoBackupFilesDir());
            KmzViewLibrary.Scene kmz=library.save("Sample track.kmz",KmzGeometry.read(GEO)),kml=library.save("Sample track.kml",KmzGeometry.read(GEO));
            File viewFile=new File(a.getNoBackupFilesDir(),"kmz-views-v1/"+kmz.info.key+".view");byte[] cached=Files.readAllBytes(viewFile.toPath());
            KmzViewerUi viewer=new KmzViewerUi(a);grantModes(a);
            for(String ext:new String[]{"dxf","dwg","kmz","kml"}){
                boolean cad=ext.equals("dxf")||ext.equals("dwg");
                if(cad)viewer.openDrawing(sample(a,ext));else open(viewer,ext.equals("kmz")?kmz:kml);
                View root=root();KmzPreviewMap map=root.findViewWithTag(cad?ext+"-preview-map":"kmz-survey-map");
                assertNotNull(ext,map);assertTrue(map.getKeepScreenOn());
                show(map,root);Bitmap overview=shot(root,null,"077-unified-"+ext+"-overview");
                for(String tag:TOOLS){View button=root.findViewWithTag(tag);assertNotNull(ext+" "+tag,button);assertTrue(ext+" "+tag,button.isShown());}
                layout(root,map,viewer);
                double normalZoom=map.getZoomLevelDouble();
                assertTrue(root.findViewWithTag("kmz-zoom-in").performClick());assertTrue(map.getZoomLevelDouble()>normalZoom);
                assertTrue(root.findViewWithTag("kmz-zoom-out").performClick());assertEquals(normalZoom,map.getZoomLevelDouble(),.01);
                assertTrue(ext+" "+map.displayedLabels(),map.displayedLabels().contains("Access road"));
                Point near=map.getProjection().toPixels(new GeoPoint(24.70095,46.6999),null);int[] o=new int[2];map.getLocationInWindow(o);
                assertTrue("geometry is drawn",inkCount(overview,o[0]+near.x,o[1]+near.y,130)>45);overview.recycle();
                if(cad)assertTrue(map.displayedLabels().toString(),map.displayedLabels().contains("Existing pavement"));
                View label=root.findViewWithTag("kmz-element-labels");assertTrue(label.performClick());idle();assertNotNull(viewer.previewLabels.popup);
                View menu=viewer.previewLabels.popup.getContentView();
                assertNotNull(menu.findViewWithTag("element-group-POINTS"));assertNotNull(menu.findViewWithTag("element-group-LINES"));assertNotNull(menu.findViewWithTag("element-group-POLYGONS"));
                View hide=menu.findViewWithTag("view-drawing-text-hide"),auto=menu.findViewWithTag("view-drawing-text-auto");
                assertEquals(cad,hide.isEnabled());assertEquals(cad,auto.isEnabled());
                if(cad){
                    if(ext.equals("dxf"))shot(root,viewer.previewLabels,"077-unified-dxf-menu").recycle();
                    assertTrue(hide.performClick());viewer.previewLabels.close();shot(root,null,null).recycle();assertFalse(map.displayedLabels().contains("Existing pavement"));
                    assertTrue(label.performClick());idle();auto=viewer.previewLabels.popup.getContentView().findViewWithTag("view-drawing-text-auto");
                    assertTrue(auto.performClick());viewer.previewLabels.close();shot(root,null,null).recycle();assertTrue(map.displayedLabels().contains("Existing pavement"));
                }
                viewer.previewLabels.close();idle();
                double zoom=map.getZoomLevelDouble();map.getController().setZoom(15.25);map.getController().setCenter(CENTER);Bitmap far=shot(root,null,ext.equals("dxf")?"077-unified-dxf-far":null);
                assertFalse(map.displayedLabels().contains("Access road"));assertFalse(map.displayedLabels().contains("Existing pavement"));
                Point atFar=map.getProjection().toPixels(new GeoPoint(24.70095,46.6999),null);assertTrue("far suppresses text, not drawing",inkCount(far,o[0]+atFar.x,o[1]+atFar.y,28)>8);far.recycle();
                map.getController().setZoom(zoom);map.getController().setCenter(CENTER);settle(root);tapAt(map,24.70095,46.6999);
                View props=root.findViewWithTag("kmz-properties-card");assertTrue(ext,props.isShown());assertTrue(text(props,"Access road"));assertTrue(text(props,"Horizontal length"));
                if(ext.equals("dxf"))shot(root,null,"077-unified-dxf-properties").recycle();
                viewer.close();idle();
                assertArrayEquals(initial,Files.readAllBytes(f.toPath()));assertArrayEquals(cached,Files.readAllBytes(viewFile.toPath()));
                assertEquals(projects,a.store.projects().size());assertEquals(active,a.store.currentId());assertEquals(undo,a.store.canUndo());assertEquals(2,library.list().size());
            }
        }
    }
    @Test @Config(sdk=33,qualifiers="w320dp-h580dp-xxhdpi") public void compassModesAndPropertiesWorkInRotatedArabicCompactViewer()throws Exception{
        prefs("ar","dark");RuntimeEnvironment.setFontScale(1.25f);
        var app=RuntimeEnvironment.getApplication();Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION);
        Shadows.shadowOf(app.getSystemService(SensorManager.class)).addSensor(ShadowSensor.newInstance(Sensor.TYPE_ROTATION_VECTOR));
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();grantModes(a);KmzViewerUi viewer=ownViewer(a);viewer.openDrawing(sample(a,"dxf"));View root=root();root.setTag(new int[]{960,1740});KmzPreviewMap map=root.findViewWithTag("dxf-preview-map");
            show(map,root);layout(root,map,viewer);
            View labels=root.findViewWithTag("kmz-element-labels");assertTrue(labels.performClick());idle();
            assertNotNull(viewer.previewLabels.popup);shot(root,viewer.previewLabels,"077-unified-ar-menu").recycle();
            View hide=viewer.previewLabels.popup.getContentView().findViewWithTag("view-drawing-text-hide");
            assertTrue(hide.isEnabled());assertTrue(hide.getWidth()>0);assertTrue(hide.getHeight()>0);viewer.previewLabels.close();idle();
            NorthControl dial=root.findViewWithTag("view-heading-mode");View reset=root.findViewWithTag("view-heading-reset");
            MapTwistFlowTest.twist(map,27,1);assertEquals(27,map.getMapOrientation(),1);
            dial.performClick();assertEquals(MapHeading.Mode.LOCK_NORTH,dial.mode());assertEquals(0,map.getMapOrientation(),0);
            MapTwistFlowTest.twist(map,31,1);assertEquals(0,map.getMapOrientation(),0);
            dial.performClick();assertEquals(MapHeading.Mode.FOLLOW_PHONE,dial.mode());
            Location loc=new Location("gps");loc.setLatitude(24.7);loc.setLongitude(46.7);loc.setAccuracy(3);loc.setTime(System.currentTimeMillis());loc.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());a.onLocationChanged(loc);
            double half=Math.toRadians(35)/2;SensorEvent event=ShadowSensorManager.createSensorEvent(4,Sensor.TYPE_ROTATION_VECTOR);event.accuracy=SensorManager.SENSOR_STATUS_ACCURACY_HIGH;event.values[2]=(float)Math.sin(half);event.values[3]=(float)Math.cos(half);
            double zoom=map.getZoomLevelDouble();var center=map.getMapCenter();a.onSensorChanged(event);
            assertTrue(map.getMapOrientation()>20&&map.getMapOrientation()<45);assertEquals(0,a.map.getMapOrientation(),0);assertFalse(a.following());
            shot(root,null,"077-unified-ar-phone").recycle();
            tapAt(map,24.70095,46.6999);View props=root.findViewWithTag("kmz-properties-card");assertTrue(props.isShown());assertTrue(text(props,"Access road"));
            zoom=map.getZoomLevelDouble();center=map.getMapCenter();reset.performClick();assertEquals(MapHeading.Mode.FREE,dial.mode());assertEquals(0,map.getMapOrientation(),0);
            assertEquals(zoom,map.getZoomLevelDouble(),0);assertEquals(center.getLatitude(),map.getMapCenter().getLatitude(),1e-7);assertEquals(center.getLongitude(),map.getMapCenter().getLongitude(),1e-7);
            MapTwistFlowTest.twist(map,21,1);assertEquals(21,map.getMapOrientation(),1);
            // Fit works after a rotated camera and leaves manual orientation alone.
            KmzPropertiesCard card=root.findViewWithTag("kmz-properties-card");card.show(null);settle(root);
            View fit=root.findViewWithTag("kmz-fit-file");assertTrue(fit.isShown());assertTrue(fit.performClick());settle(root);
            assertEquals(21,map.getMapOrientation(),1);
            for(GeoPoint p:List.of(new GeoPoint(24.7008,46.6978),new GeoPoint(24.7008,46.7018),new GeoPoint(24.6993,46.6981))){
                var pr=map.getProjection();Point mapped=pr.toPixels(p,null);pr.rotateAndScalePoint(mapped.x,mapped.y,mapped);
                assertTrue(mapped.toString(),new Rect(0,0,map.getWidth(),map.getHeight()).contains(mapped.x,mapped.y));
            }
        }
    }
    @Test public void cadKeepsBlockAndHatchGeometryAndSeparatesSourceCoordinatesAndApproximateCurves()throws Exception{
        prefs("en","light");
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity activity=ctl.get();Crs crs=Crs.fromKey("UTM:38");double[] en=crs.fromLatLon(24.7,46.7);
            Store drawing=activity.store.detachedDrawing("Sample",crs);
            Store.SPoint p=point("App-only id",en[0],en[1]);p.crs=crs.key;p.code="BM";drawing.points.add(p);
            Store.SLine circle=line("Curve",0x4c88c8,true,new double[][]{{en[0]+70,en[1]+70}});circle.crs=crs.key;circle.kind="C";circle.param=20;drawing.lines.add(circle);
            Store.SLine hatch=line("Bounded area",0x659d80,true,new double[][]{{en[0]-85,en[1]-85},{en[0]+85,en[1]-85},{en[0]+85,en[1]-10},{en[0]-85,en[1]-10}});
            hatch.crs=crs.key;hatch.kind="H";hatch.islands.add(List.of(new double[]{en[0]-20,en[1]-65},new double[]{en[0]+20,en[1]-65},new double[]{en[0]+20,en[1]-25},new double[]{en[0]-20,en[1]-25}));drawing.lines.add(hatch);
            Store.SBlk definition=new Store.SBlk("Sample block");definition.members.add(line("",0,false,new double[][]{{0,0},{40,0},{40,60}}));drawing.blocks.add(definition);
            Store.SIns placement=new Store.SIns();placement.name=definition.name;placement.e=en[0]+100;placement.n=en[1];placement.crs=crs.key;placement.rot=45;drawing.inserts.add(placement);
            CadPreviewData data=new CadPreviewData(drawing,"Survey fixture.dwg","dwg-preview-map",true);
            assertEquals(4,data.scene.features.size());assertEquals(2,data.scene.info.lines);
            KmzFeature point=data.scene.features.get(0);assertNull(point.source.name);assertEquals("BM",point.source.code());assertEquals(45,point.altitude,0);
            assertEquals(24.7,data.scene.points.get(0).n,.000001);assertEquals(46.7,data.scene.points.get(0).e,.000001);
            KmzFeature curved=data.scene.features.get(1),area=data.scene.features.get(2),block=data.scene.features.get(3);
            assertTrue(data.sampled.contains(curved));assertEquals(125.66,curved.length,2);assertEquals(2,area.count);assertTrue(area.area>9000&&area.area<12000);
            assertTrue(data.blocks.contains(block));assertFalse(Double.isFinite(block.length));assertFalse(Double.isFinite(block.area));
            Importer.Line transformed=data.scene.lines.get(block.start);double[] last=transformed.pts.get(2);
            double[] xy=crs.fromLatLon(last[1],last[0]);assertEquals(placement.e-20/Math.sqrt(2),xy[0],.01);assertEquals(placement.n+100/Math.sqrt(2),xy[1],.01);
            KmzPropertiesCard card=new KmzPropertiesCard(activity,data.scene,data,()->{});
            card.show(point);assertTrue(text(card,"Elevation converted to metres"));assertTrue(text(card,"Drawing coordinates · metres"));assertTrue(text(card,"Map coordinates · WGS 84"));assertFalse(text(card,"App-only id"));
            card.show(curved);assertTrue(text(card,"Curve measurements are estimates from sampled vertices."));
            card.show(block);assertTrue(text(card,"Block properties"));assertFalse(text(card,"Horizontal length"));
            assertEquals(2,drawing.lines.size());assertEquals(1,drawing.inserts.size());assertEquals(-85,hatch.pts.get(0)[0]-en[0],.0001);
        }
    }
    private static void layout(View root,KmzPreviewMap map,KmzViewerUi viewer){
        Rect dial=bounds(root.findViewWithTag("view-heading-mode")),r=bounds(root.findViewWithTag("view-heading-reset"));
        assertEquals(dial.left,r.left);assertEquals(dial.right,r.right);assertTrue(r.top>dial.bottom);
        for(int i=0;i<5;i++){Rect b=bounds(root.findViewWithTag(TOOLS[i]));assertFalse(Rect.intersects(dial,b));assertFalse(Rect.intersects(r,b));}
        assertTrue(bounds(map).contains(dial));assertTrue(bounds(map).contains(r));
    }
    private static CadPreviewData sample(MainActivity a,String ext){
        Store m=a.store.detachedDrawing("Synthetic",Crs.geo());m.points.add(point("Test ID",46.70125,24.6992));
        Store.SLine road=line("Access road",0x428ecd,false,new double[][]{{46.6978,24.7008},{46.6999,24.70095},{46.7018,24.7008}});m.lines.add(road);
        m.lines.add(line("Area",0x619d82,true,new double[][]{{46.6979,24.7002},{46.699,24.70036},{46.69935,24.69923},{46.6981,24.6993}}));
        for(int i=0;i<14;i++){Store.SText t=new Store.SText();t.crs="GEO";t.layer="ANNO";t.text=i==0?"Existing pavement":"Overlap "+i;t.e=46.70015+i*.000008;t.n=24.70005+i*.000008;m.texts.add(t);}
        return new CadPreviewData(m,"Sample parcel."+ext,ext+"-preview-map",false);
    }
    private static Store.SLine line(String n,int rgb,boolean closed,double[][] xy){Store.SLine l=new Store.SLine();l.crs="GEO";l.layer="ROAD";l.sourceName=n;l.closed=closed;l.colorRgb=rgb;l.pts.addAll(Arrays.asList(xy));return l;}
    private static Store.SPoint point(String n,double x,double y){Store.SPoint p=new Store.SPoint();p.crs="GEO";p.name=n;p.e=x;p.n=y;p.z=45;p.hasZ=true;return p;}
    private static void prefs(String lang,String theme){RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang",lang).putString("theme",theme).putString("map","nomap").putBoolean("grid",false).commit();}
    private static void grantModes(MainActivity a){ElementLabelChoices.save(a.store.prefs,ElementLabelMode.PREVIEW,ElementLabelChoices.Group.LINES,ElementLabelMode.NAME);}
    private static void open(KmzViewerUi v,KmzViewLibrary.Scene s)throws Exception{var m=KmzViewerUi.class.getDeclaredMethod("open",KmzViewLibrary.Scene.class);m.setAccessible(true);m.invoke(v,s);}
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
    private static int inkCount(Bitmap b,int x,int y,int r){int total=0;for(int j=Math.max(0,y-r);j<Math.min(b.getHeight(),y+r);j++)for(int i=Math.max(0,x-r);i<Math.min(b.getWidth(),x+r);i++){int rgb=b.getPixel(i,j);if(Color.blue(rgb)-Color.red(rgb)>45&&Color.green(rgb)-Color.red(rgb)>25)total++;}return total;}
    private static boolean text(View v,String expected){if(v instanceof TextView&&((TextView)v).getText().toString().equals(expected))return true;if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)if(text(((ViewGroup)v).getChildAt(i),expected))return true;return false;}
    private static View root(){Dialog d=ShadowDialog.getLatestDialog();assertNotNull(d);return d.getWindow().getDecorView();}
    private static void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
    private static void settle(View root){
        int[] dim=root.getTag() instanceof int[]?(int[])root.getTag():new int[]{1080,2280};int w=dim[0],h=dim[1];
        for(int i=0;i<5;i++){idle();root.forceLayout();root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);root.getViewTreeObserver().dispatchOnPreDraw();}
    }
    private static Bitmap shot(View root,ElementLabelMenu labels,String name)throws IOException{
        settle(root);Bitmap b=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);root.draw(c);
        if(labels!=null&&labels.popup!=null){View v=labels.popup.getContentView();int w=labels.popup.getWidth(),h=labels.popup.getHeight();v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);View surf=((View)root.findViewWithTag("kmz-element-labels").getParent());int[] o=new int[2];surf.getLocationInWindow(o);c.save();c.translate(o[0]+labels.mainBounds.left,o[1]+labels.mainBounds.top);v.draw(c);c.restore();}
        String dir=System.getProperty("shots","");if(name!=null&&!dir.isEmpty())try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));}return b;
    }
}
