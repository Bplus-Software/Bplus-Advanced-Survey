package com.bplus.surveynavigator;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.Set;
import java.util.function.BooleanSupplier;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class DwgImportFlowTest {
    static Importer.Result fixture() {
        return DwgReader.parse("P\tSURVEY\t256\t0\t500010\t2700010\t32.5\n"
            +"WB\tROAD\t0\t20993\t1\t4\t28.5\t500000\t2700000\t-1\t500040\t2700000\t0\t500040\t2699910\t-1\t500000\t2699910\t0\n").r;
    }
    @Test public void threeDestinationsLeaveCurrentAloneUntilExplicitImport() throws Exception {
        var ctx=RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences("sn",0).edit().putString("lang","en").putString("theme","light").putString("map","nomap").putString("crs","UTM:38").commit();
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()) {
            var a=ctl.get();
            // Use a disposable local project with a real saved point.
            assertEquals(0,a.store.points.size());
            Store.SPoint old=new Store.SPoint();old.name="Old point";old.crs="UTM:38";old.e=500050;old.n=2700000;old.hasZ=true;old.z=33;
            a.store.points.add(old);assertTrue(a.store.save());
            String active=a.store.currentId(); var keeper=a.store.projects().stream().filter(p->p.id.equals(active)).findFirst().orElseThrow();
            var dir=new File(a.getFilesDir(),"projects");
            File original=new File(dir,active+".json"); assertTrue(original.isFile());byte[] before=Files.readAllBytes(original.toPath());
            assertEquals(1,keeper.count);
            int initial=a.store.projects().size();
            var open=MainActivity.class.getDeclaredMethod("dwgDestinationSheet",Importer.Result.class,String.class,String.class,int.class,String.class);
            open.setAccessible(true);
            open.invoke(a,fixture(),"Synthetic route.dwg","15 KB",0,active);
            Dialog chooser=latest(); shot(chooser,"074-dwg-destinations-en",false);
            assertNotNull(text(chooser.getWindow().getDecorView(),"Save to a new project"));
            click("View only"); click("Next"); click("Next");
            await(()->latest().getWindow().getDecorView().findViewWithTag("dwg-preview-map")!=null);
            Dialog preview=latest();shot(preview,"074-dwg-view-only",true);
            assertEquals(initial,a.store.projects().size());assertEquals(active,a.store.currentId());assertEquals(0,a.store.lines.size());
            assertArrayEquals(before,Files.readAllBytes(original.toPath()));
            click("Close view");

            open.invoke(a,fixture(),"Synthetic route.dwg","15 KB",0,active);
            click("Save to a new project");click("Next");click("Next");click("Save project");
            await(()->a.store.projects().size()==initial+1);
            assertEquals(active,a.store.currentId());assertEquals(0,a.store.lines.size());
            assertArrayEquals(before,Files.readAllBytes(original.toPath()));
            var created=a.store.projects().stream().filter(p->p.name.equals("Synthetic route")).findFirst().orElseThrow();
            assertTrue(a.store.switchTo(created.id));assertEquals(1,a.store.lines.size());
            assertTrue(a.store.lines.get(0).pts.size()>4);assertEquals(1,a.store.points.size());
            assertEquals(28.5,a.store.lines.get(0).pts.get(5)[2],.001);assertTrue(a.store.switchTo(active));

            open.invoke(a,fixture(),"Synthetic route.dwg","15 KB",0,active);
            click("Import to current project");click("Next");click("Next");
            assertEquals(active,a.store.currentId());assertEquals(2,a.store.points.size());assertEquals(1,a.store.lines.size());
            assertTrue(a.store.lines.get(0).pts.size()>4);assertArrayEquals(before,Files.readAllBytes(original.toPath()));
            var reloaded=new Store(ctx);assertEquals(active,reloaded.currentId());assertEquals(1,reloaded.lines.size());
            assertEquals(a.store.lines.get(0).pts.size(),reloaded.lines.get(0).pts.size());
        }
    }

    @Test public void pointsAndLayerSelectionsDoNotModifyOrDoubleScaleSource() {
        var r=fixture(); int amount=r.lines.get(0).pts.size();
        double east=r.lines.get(0).pts.get(1)[0];
        var onlyRoad=CadImportData.dwgSelection(r,Set.of("ROAD"),PointsImport.FOOT);
        assertEquals(0,onlyRoad.points.size());assertEquals(1,onlyRoad.lines.size());
        assertEquals(amount,onlyRoad.lines.get(0).pts.size());
        assertEquals(east*PointsImport.FOOT,onlyRoad.lines.get(0).pts.get(1)[0],.00001);
        assertEquals(28.5*PointsImport.FOOT,onlyRoad.lines.get(0).pts.get(1)[2],.00001);
        assertEquals(east,r.lines.get(0).pts.get(1)[0],0);
        var onlyPoints=CadImportData.dwgSelection(PointsImport.pointsOnly(r),Set.of("SURVEY"),1);
        assertEquals(0,onlyPoints.lines.size());assertEquals(1,onlyPoints.points.size());
        onlyPoints.points.get(0).name="Changed";
        assertNotEquals("Changed",r.points.get(0).name);
    }

    private static Dialog latest(){return ShadowDialog.getLatestDialog();}
    private static void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
    private static void await(BooleanSupplier done) throws InterruptedException {
        for(int j=0;j<100;j++){idle(); if(done.getAsBoolean()){idle();return;}Thread.sleep(30);} fail("UI action did not finish");
    }
    private static View text(View v,String name){
        if(v instanceof TextView && ((TextView)v).getText().toString().equals(name)) return v;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){var m=text(g.getChildAt(i),name);if(m!=null)return m;}}
        return null;
    }
    private static void click(String label){
        idle(); View node=text(latest().getWindow().getDecorView(),label);
        assertNotNull(label,node);
        while(!node.isClickable() && node.getParent() instanceof View)node=(View)node.getParent();
        assertTrue(label,node.performClick());idle();
    }
    private static void shot(Dialog d,String name,boolean full) throws Exception {
        String out=System.getProperty("shots","");if(out.isEmpty())return;
        View root=d.getWindow().getDecorView();
        root.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(full?2090:1900,full?View.MeasureSpec.EXACTLY:View.MeasureSpec.AT_MOST));
        root.layout(0,0,1080,root.getMeasuredHeight());idle();
        Bitmap b=Bitmap.createBitmap(1080,root.getMeasuredHeight(),Bitmap.Config.ARGB_8888);root.draw(new Canvas(b));
        File dir=new File(out);dir.mkdirs();try(FileOutputStream o=new FileOutputStream(new File(dir,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,o);}b.recycle();
    }
}
