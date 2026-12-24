package com.bplus.surveynavigator;

import android.app.Dialog;
import android.graphics.*;
import android.os.Looper;
import android.view.*;
import java.io.*;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class LineNameZoomFlowTest {
    @Test public void smallZoomChangesDoNotToggleLineNamesInEitherMap()throws Exception{
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang","ar").putString("theme","light").putString("map","nomap").putBoolean("grid",true).commit();
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get(); Store.SLine line=new Store.SLine();line.crs="GEO";line.layer="";line.colorRgb=0x468fc0;line.sourceName="طريق الخدمة";
            line.pts.addAll(List.of(new double[]{46.693,24.7001},new double[]{46.7001,24.7010},new double[]{46.707,24.7006}));a.store.lines.add(line);a.refreshAll();
            for(String key:new String[]{ElementLabelMode.PROJECT,ElementLabelMode.PREVIEW}){
                ElementLabelChoices.save(a.store.prefs,key,ElementLabelChoices.Group.LINES,ElementLabelMode.NAME);
                ElementLabelChoices.save(a.store.prefs,key,ElementLabelChoices.Group.POINTS,ElementLabelChoices.Point.HIDE);
            }
            View root=a.getWindow().getDecorView();settle(root);
            boolean[] expected={true,true,true,true,true,false,false,true};int step=0;
            for(double z:new double[]{16.12,15.97,16.03,15.97,16.03,15.6,16.03,16.12}){
                Bitmap b=render(root,a.map,z,"project",step);assertEquals("project at "+z,expected[step++],a.displayedElementLabels().contains(line.sourceName));assertTrue(ink(b,a.map)>90);b.recycle();
            }
            String doc="<kml><Placemark><name>طريق الخدمة</name><LineString><coordinates>46.693,24.7001 46.7001,24.7010 46.707,24.7006</coordinates></LineString></Placemark></kml>";
            var scene=KmzViewLibrary.transientScene("Sample road.kml",KmzGeometry.read(doc).points,KmzGeometry.read(doc).lines,KmzGeometry.read(doc).kmzFeatures,0,1);
            var ui=new KmzViewerUi(a);var open=KmzViewerUi.class.getDeclaredMethod("open",KmzViewLibrary.Scene.class);open.setAccessible(true);open.invoke(ui,scene);
            Dialog dialog=ShadowDialog.getLatestDialog();View rv=dialog.getWindow().getDecorView();KmzPreviewMap map=rv.findViewWithTag("kmz-survey-map");settle(rv);step=0;
            for(double z:new double[]{16.12,15.97,16.03,15.97,16.03,15.6,16.03,16.12}){
                Bitmap b=render(rv,map,z,"preview",step);assertEquals("preview at "+z,expected[step++],map.displayedLabels().contains(line.sourceName));assertTrue(ink(b,map)>90);b.recycle();
            }
            ui.close();
        }
    }
    @Test public void camerasHaveIndependentStateAndRespectBothThresholds(){
        LineNameZoom project=new LineNameZoom(), viewer=new LineNameZoom();
        assertTrue(project.update(16.0));assertFalse(viewer.update(15.97));
        assertTrue(project.update(15.97));assertFalse(viewer.update(15.97));
        assertTrue(project.update(15.90));assertFalse(project.update(15.89));
        assertFalse(viewer.update(16.09));assertTrue(viewer.update(16.10));
        assertFalse(project.update(16.03));assertTrue(viewer.update(16.03));
    }
    @Test public void noCollisionFreeSlotCanSuppressLabelAtSameZoom(){
        var app=RuntimeEnvironment.getApplication();Ui ui=new Ui(app,new Store(app));KmzPointLabels labels=new KmzPointLabels(ui);
        Bitmap b=Bitmap.createBitmap(800,750,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);
        var geometry=new ElementLabelGeometry(new GeoPoint(0.,0.),Double.NaN,100,false);
        labels.start(800,750,List.of());labels.drawFeature(c,"Road",400,370,geometry,null,0xff468fc0);assertEquals(1,labels.names().size());
        labels.start(800,750,List.of(new Rect(120,180,680,300),new Rect(120,398,680,530),new Rect(0,300,380,398),new Rect(420,300,800,398)));
        labels.drawFeature(c,"Road",400,370,geometry,null,0xff468fc0);assertTrue(labels.names().isEmpty());b.recycle();
    }
    private static void settle(View v){for(int i=0;i<4;i++){v.forceLayout();v.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.EXACTLY));v.layout(0,0,1080,2280);v.getViewTreeObserver().dispatchOnPreDraw();Shadows.shadowOf(Looper.getMainLooper()).idle();}}
    private static Bitmap render(View root,MapView map,double zoom,String mode,int step)throws Exception{
        map.getController().setZoom(zoom);map.getController().setCenter(new GeoPoint(24.70065,46.7));settle(root);
        Bitmap b=Bitmap.createBitmap(1080,2280,Bitmap.Config.ARGB_8888);root.draw(new Canvas(b));
        String output=System.getProperty("lineNameZoomShots");
        if(output!=null)try(FileOutputStream os=new FileOutputStream(new File(output,mode+"-"+step+"-"+zoom+".png"))){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,os));}
        return b;
    }
    private static int ink(Bitmap b,MapView v){int[] o=new int[2];v.getLocationInWindow(o);int count=0;int y0=o[1]+v.getHeight()/2;for(int y=y0-140;y<y0+140;y++)for(int x=120;x<960;x++){
        int p=b.getPixel(x,y);if(Color.blue(p)>Color.red(p)+38&&Color.green(p)>Color.red(p)+23)count++;
    }return count;}
}
