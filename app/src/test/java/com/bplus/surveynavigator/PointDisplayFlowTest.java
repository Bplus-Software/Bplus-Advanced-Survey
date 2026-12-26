// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.MotionEvent;
import android.os.Looper;
import android.view.View;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PointDisplayFlowTest {
    @Test public void markersAndLabelsRespectSeparateHideModes() throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang","en").putString("theme","dark").putString("map","nomap").commit();
        assertEquals(5,PtMarker.radius(0),0);assertEquals(9,PtMarker.radius(1),0);assertEquals(14,PtMarker.radius(2),0);
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();assertTrue(a.store.save());
            File project=new File(a.getFilesDir(),"projects/"+a.store.currentId()+".json");byte[] saved=Files.readAllBytes(project.toPath());
            String raw="0\nSECTION\n2\nENTITIES\n"+
                "0\nPOINT\n8\nSurvey points\n10\n46.69960\n20\n24.70034\n"+
                "0\nTEXT\n8\nSurvey points\n10\n46.69961\n20\n24.70035\n40\n0.000002\n1\nBM-07\n"+
                "0\nPOINT\n8\nSurvey points\n10\n46.70048\n20\n24.70075\n"+
                "0\nMTEXT\n8\nSurvey points\n10\n46.70049\n20\n24.70076\n40\n0.000002\n1\n27\n"+
                "0\nPOINT\n8\nSurvey points\n10\n46.69975\n20\n24.69965\n"+
                "0\nLINE\n8\nEdge layer\n62\n6\n10\n46.69902\n20\n24.70019\n11\n46.70093\n21\n24.70099\n"+
                "0\nLWPOLYLINE\n8\nBoundary layer\n62\n4\n70\n1\n10\n46.70025\n20\n24.69951\n10\n46.70084\n20\n24.69954\n10\n46.70076\n20\n24.69993\n10\n46.70024\n20\n24.69989\n"+
                "0\nTEXT\n8\nNotes\n10\n46.69919\n20\n24.69983\n40\n0.000005\n1\nExisting pavement\n0\nENDSEC\n0\nEOF\n";
            Importer.Result parsed=Importer.parseDxf(raw);
            assertEquals(List.of("BM-07","27","3"),parsed.points.stream().map(p->p.name).toList());
            assertEquals(1,parsed.texts.size());assertEquals("Existing pavement",parsed.texts.get(0).text);
            assertTrue(parsed.lines.stream().allMatch(l->l.sourceName.isEmpty()));
            var selected=CadImportData.dwgSelection(parsed,null,1);
            Store drawing=a.store.detachedDrawing("Synthetic",Crs.geo());
            CadImportData.populate(drawing,selected,"Synthetic.dxf",null,Crs.geo(),false);
            CadPreviewData scene=new CadPreviewData(drawing,"Synthetic.dxf","dxf-preview-map",false);
            for(ElementLabelChoices.Group group:ElementLabelChoices.Group.values()) {
                ElementLabelChoices.save(a.store.prefs,ElementLabelMode.PREVIEW,group,group==ElementLabelChoices.Group.POINTS?ElementLabelChoices.Point.NAME:ElementLabelMode.NAME);
            }
            a.store.points.addAll(drawing.points);a.store.lines.addAll(drawing.lines);a.refreshAll();
            ElementLabelChoices.save(a.store.prefs,ElementLabelMode.PROJECT,ElementLabelChoices.Group.POINTS,ElementLabelChoices.Point.NAME);
            View projectRoot=a.getWindow().getDecorView();settle(projectRoot);
            a.map.getController().setZoom(18.45);a.map.getController().setCenter(new GeoPoint(24.70022,46.7));capture(projectRoot,"project");
            a.store.prefs.edit().putInt("ptSize",0).commit();capture(projectRoot,"project-small");
            a.store.prefs.edit().putInt("ptSize",1).commit();
            KmzViewerUi viewer=new KmzViewerUi(a);viewer.openDrawing(scene);
            Dialog dialog=ShadowDialog.getLatestDialog();assertNotNull(dialog);View root=dialog.getWindow().getDecorView();settle(root);
            KmzPreviewMap map=root.findViewWithTag("dxf-preview-map");assertNotNull(map);
            map.getController().setZoom(18.45);map.getController().setCenter(new GeoPoint(24.70022,46.7));
            capture(root,"view");
            assertTrue(map.displayedLabels().toString(),map.displayedLabels().contains("BM-07"));
            assertTrue(map.displayedLabels().contains("27"));assertFalse(map.displayedLabels().contains("3"));
            assertTrue(map.displayedLabels().toString(),map.displayedLabels().contains("Existing pavement"));
            assertFalse(map.displayedLabels().contains("Edge layer"));assertFalse(map.displayedLabels().contains("Boundary layer"));
            KmzPropertiesCard card=root.findViewWithTag("kmz-properties-card");
            var center=map.getProjection().toPixels(new GeoPoint(24.69965,46.69975),null);
            int before=sample(root,map,center.x,center.y);assertTrue(Color.red(before)>200);
            ElementLabelChoices.save(a.store.prefs,ElementLabelMode.PREVIEW,ElementLabelChoices.Group.POINTS,ElementLabelChoices.Point.HIDE);
            map.labelChoices(ElementLabelChoices.read(a.store.prefs,ElementLabelMode.PREVIEW));
            assertEquals(before,sample(root,map,center.x,center.y));
            assertEquals(List.of("Existing pavement"),map.displayedLabels());
            tap(map,24.69965,46.69975);assertTrue(card.isShown());
            ElementLabelChoices.save(a.store.prefs,ElementLabelMode.PREVIEW,ElementLabelChoices.Group.POINTS,ElementLabelChoices.Point.HIDE_POINTS);
            map.labelChoices(ElementLabelChoices.read(a.store.prefs,ElementLabelMode.PREVIEW));assertFalse(card.isShown());
            map.getController().setCenter(new GeoPoint(24.70022,46.7));
            capture(root,"hidden");assertNotEquals(before,sample(root,map,center.x,center.y));
            assertEquals(List.of("Existing pavement"),map.displayedLabels());
            tap(map,24.69965,46.69975);assertFalse(card.isShown());
            ElementLabelChoices.save(a.store.prefs,ElementLabelMode.PREVIEW,ElementLabelChoices.Group.POINTS,ElementLabelChoices.Point.NAME);
            map.labelChoices(ElementLabelChoices.read(a.store.prefs,ElementLabelMode.PREVIEW));capture(root,"restored");
            assertTrue(map.displayedLabels().contains("BM-07"));
            View label=root.findViewWithTag("kmz-element-labels");assertTrue(label.performClick());settle(root);
            View pointGroup=viewer.previewLabels.popup.getContentView().findViewWithTag("element-group-POINTS");assertTrue(pointGroup.performClick());settle(root);
            captureMenu(root,viewer.previewLabels);
            var field=ElementLabelMenu.class.getDeclaredField("submenu");field.setAccessible(true);
            var sub=(android.widget.PopupWindow)field.get(viewer.previewLabels);
            assertTrue(sub.getContentView().findViewWithTag("element-option-POINTS-HIDE_POINTS").performClick());
            assertEquals(ElementLabelChoices.Point.HIDE_POINTS,ElementLabelChoices.read(a.store.prefs,ElementLabelMode.PREVIEW).points);
            viewer.previewLabels.close();capture(root,"hidden-by-menu");assertEquals(List.of("Existing pavement"),map.displayedLabels());
            assertTrue(a.projectPointsVisible());
            viewer.close();assertArrayEquals(saved,Files.readAllBytes(project.toPath()));
        }
    }
    private static void captureMenu(View root,ElementLabelMenu menu)throws Exception {
        var sp=ElementLabelMenu.class.getDeclaredField("submenu");sp.setAccessible(true);var pop=(android.widget.PopupWindow)sp.get(menu);
        assertNotNull(pop);View v=pop.getContentView();int w=pop.getWidth(),h=pop.getHeight();
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);
        assertNotNull(v.findViewWithTag("element-option-POINTS-HIDE_POINTS"));
        Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));
        try { String dir=System.getProperty("pointDisplayShots");if(dir!=null)try(FileOutputStream out=new FileOutputStream(new File(dir,"menu.png"))){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));} } finally {b.recycle();}
    }
    private static void tap(KmzPreviewMap map,double lat,double lon){
        var point=map.getProjection().toPixels(new GeoPoint(lat,lon),null);
        long t=android.os.SystemClock.uptimeMillis();
        for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){var e=MotionEvent.obtain(t,t+5,action,point.x,point.y,0);map.dispatchTouchEvent(e);e.recycle();}
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(350));
    }
    private static int sample(View root,View map,int x,int y){
        Bitmap b=Bitmap.createBitmap(1080,2280,Bitmap.Config.ARGB_8888);root.draw(new Canvas(b));int[] o=new int[2];map.getLocationInWindow(o);
        int p=b.getPixel(o[0]+x,o[1]+y);b.recycle();return p;
    }
    private static void settle(View root){
        for(int i=0;i<5;i++){
            Shadows.shadowOf(Looper.getMainLooper()).idle();root.forceLayout();
            root.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.EXACTLY));
            root.layout(0,0,1080,2280);root.getViewTreeObserver().dispatchOnPreDraw();
        }
    }
    private static void capture(View root,String name)throws Exception{
        settle(root);Bitmap b=Bitmap.createBitmap(1080,2280,Bitmap.Config.ARGB_8888);root.draw(new Canvas(b));
        String output=System.getProperty("pointDisplayShots");
        try {
            if(output!=null)try(FileOutputStream out=new FileOutputStream(new File(output,name+".png"))){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));}
        } finally { b.recycle(); }
    }
}
