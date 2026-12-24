// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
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
public class DxfPointNamesViewTest {
    @Test public void importedDxfKeepsTextBackedNamesSeparateFromIdsAndDrawingText() throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang","en").putString("theme","dark").putString("map","nomap").commit();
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
            KmzViewerUi viewer=new KmzViewerUi(a);viewer.openDrawing(scene);
            Dialog dialog=ShadowDialog.getLatestDialog();assertNotNull(dialog);View root=dialog.getWindow().getDecorView();settle(root);
            KmzPreviewMap map=root.findViewWithTag("dxf-preview-map");assertNotNull(map);
            map.getController().setZoom(18.45);map.getController().setCenter(new GeoPoint(24.70022,46.7));
            capture(root,"078-dxf-point-names");
            assertTrue(map.displayedLabels().toString(),map.displayedLabels().contains("BM-07"));
            assertTrue(map.displayedLabels().contains("27"));assertFalse(map.displayedLabels().contains("3"));
            assertTrue(map.displayedLabels().toString(),map.displayedLabels().contains("Existing pavement"));
            assertFalse(map.displayedLabels().contains("Edge layer"));assertFalse(map.displayedLabels().contains("Boundary layer"));
            KmzPropertiesCard card=root.findViewWithTag("kmz-properties-card");card.show(scene.scene.features.get(0));
            capture(root,"properties");assertEquals("BM-07",scene.scene.features.get(0).source.name);card.show(null);
            ElementLabelChoices.save(a.store.prefs,ElementLabelMode.PREVIEW,ElementLabelChoices.Group.POINTS,ElementLabelChoices.Point.HIDE);
            map.labelChoices(ElementLabelChoices.read(a.store.prefs,ElementLabelMode.PREVIEW));capture(root,"hide-points");
            assertEquals(List.of("Existing pavement"),map.displayedLabels());
            viewer.close();assertArrayEquals(saved,Files.readAllBytes(project.toPath()));
        }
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
        String output=System.getProperty("dxfNameShots");
        try {
            if(output!=null)try(FileOutputStream out=new FileOutputStream(new File(output,name+".png"))){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));}
        } finally { b.recycle(); }
    }
}
