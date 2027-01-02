package com.bplus.surveynavigator;

// Survey Navigator - GPLv3-or-later. See LICENSE.
import static org.junit.Assert.*;
import android.app.Dialog;
import android.content.ContentValues;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.*;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

/** Jan 2: what a SurPad .PD project looks like when it is opened in GeoCAD Studio. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round136ShotTest {
    private MainActivity a; private ActivityController<MainActivity> controller; private File pd;
    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("lang","en").putString("theme","dark").putString("map","sat").putString("crs","UTM:38").commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get();
        layout();
        pd=new File(RuntimeEnvironment.getApplication().getCacheDir(),"shot.pd");
        if(pd.exists())pd.delete();
        SQLiteDatabase db=SQLiteDatabase.openOrCreateDatabase(pd,null);
        db.execSQL("CREATE TABLE Point (ID INTEGER PRIMARY KEY,NAME CHAR,CODE CHAR,Latitude DOUBLE,Longitude DOUBLE,Altitude DOUBLE,North DOUBLE,East DOUBLE,Height DOUBLE,CoordinateType INT,PointType INT,DeleteSign INT,GPSID CHAR)");
        db.execSQL("CREATE TABLE [CadEntityTable] ([ID] INTEGER PRIMARY KEY AUTOINCREMENT, [LayerID] int, [EntityType] int, [EntityColor] int, [ValueDetails] BLOB, [CodeName] CHAR, [CodeId] CHAR, [CodeStyle] BLOB, [AutoToLineFinish] int,[SaveByCoorsysChange] int DEFAULT 1)");
        db.execSQL("CREATE TABLE [CadLayerTable] ([ID] INTEGER PRIMARY KEY AUTOINCREMENT, [LayerName] CHAR, [LayerColor] int, [Visible] BOOL, [Selectable] BOOL, [LineStyle] int)");
        Crs crs=Crs.fromKey("UTM:38");
        double[][] g={{529000,2364900,10},{529030,2364900,10},{529030,2364930,10},{529000,2364930,10},{529010,2364915,11},{529020,2364905,12}};
        for(int i=0;i<g.length;i++){
            double[] ll=crs.toLatLon(g[i][0],g[i][1]);
            ContentValues v=new ContentValues();
            v.put("ID",i+1); v.put("NAME",String.valueOf(i+1)); v.put("CODE",i<4?"BLD":"MH");
            v.put("Latitude",ll[0]); v.put("Longitude",ll[1]); v.put("Altitude",g[i][2]);
            v.put("North",g[i][1]); v.put("East",g[i][0]); v.put("Height",g[i][2]);
            v.put("CoordinateType",1); v.put("PointType",1); v.put("DeleteSign",0); v.put("GPSID","g"+i);
            db.insertOrThrow("Point",null,v);
        }
        db.execSQL("INSERT INTO CadLayerTable (ID,LayerName,LayerColor,Visible,Selectable,LineStyle) VALUES (1,'0',-16777216,1,1,1)");
        List<double[]> ring=new ArrayList<>();
        for(double[] c:new double[][]{{529000,2364900},{529030,2364900},{529030,2364930},{529000,2364930},{529000,2364900}}){double[] ll=crs.toLatLon(c[0],c[1]);ring.add(new double[]{ll[0],ll[1],10});}
        ContentValues e=new ContentValues();
        e.put("LayerID",1); e.put("EntityType",2); e.put("EntityColor",-16777216);
        e.put("ValueDetails",EsurveyPdCore.encodeVerts(ring,(byte)1)); e.put("CodeName","BLD"); e.put("CodeId","");
        e.put("AutoToLineFinish",0); e.put("SaveByCoorsysChange",1);
        db.insertOrThrow("CadEntityTable",null,e);
        db.close();
    }
    @After public void tearDown() { if(controller!=null) controller.pause().stop().destroy(); }
    private void layout() {
        View v=a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.EXACTLY));
        v.layout(0,0,1080,2280); ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        Dialog d=ShadowDialog.getLatestDialog();
        if (d!=null && d.isShowing() && d.getWindow()!=null && d.getWindow().getDecorView()!=null) {
            View dv=d.getWindow().getDecorView();
            dv.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.AT_MOST));
            dv.layout(0,0,1080,dv.getMeasuredHeight());
        }
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private static void collect(View v, List<View> out) { out.add(v); if (v instanceof ViewGroup) { ViewGroup g=(ViewGroup)v; for(int i=0;i<g.getChildCount();i++) collect(g.getChildAt(i), out); } }
    private View inLatest(String label) {
        Dialog d=ShadowDialog.getLatestDialog(); if (d==null||d.getWindow()==null) return null;
        List<View> all=new ArrayList<>(); collect(d.getWindow().getDecorView(), all);
        for (View v : all) {
            boolean m=(v instanceof TextView && label.contentEquals(((TextView)v).getText())) || label.contentEquals(String.valueOf(v.getContentDescription()));
            if (!m) continue;
            View c=v; while (c!=null && !c.hasOnClickListeners()) { if (!(c.getParent() instanceof View)) { c=null; break; } c=(View)c.getParent(); }
            if (c!=null) return c;
        }
        return null;
    }
    private String sheetText() {
        Dialog d=ShadowDialog.getLatestDialog(); if (d==null||d.getWindow()==null) return "none";
        StringBuilder sb=new StringBuilder(); List<View> all=new ArrayList<>(); collect(d.getWindow().getDecorView(), all);
        for (View v : all) if (v instanceof TextView) sb.append(((TextView)v).getText()).append(" | ");
        return sb.toString();
    }

    private void shot(String name) throws Exception { shotView(a.getWindow().getDecorView(), name); }
    private void shotView(View v, String name) throws Exception {
        layout();
        if (v.getWidth()<=0 || v.getHeight()<=0) { v.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED)); v.layout(0,0,v.getMeasuredWidth(),v.getMeasuredHeight()); }
        Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        File dir=new File(System.getProperty("shots","/tmp/shots")); dir.mkdirs();
        try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))) { b.compress(Bitmap.CompressFormat.PNG,100,out); }
        b.recycle();
    }

    @Test public void aProjectThatCameFromSurPadCanBeWrittenBack() throws Exception {
        byte[] bytes=java.nio.file.Files.readAllBytes(pd.toPath());
        java.lang.reflect.Method m=MainActivity.class.getDeclaredMethod("openPdFile", byte[].class, String.class, String.class);
        m.setAccessible(true); m.invoke(a, bytes, "site.pd", a.store.currentId());
        for (int i=0;i<40 && ShadowDialog.getLatestDialog()==null;i++){ try{Thread.sleep(50);}catch(Exception ignored){} layout(); }
        View next=inLatest("Import to current project"); assertNotNull("destination choice", next); next.performClick(); layout();
        View n1=inLatest("Next"); assertNotNull("settings", n1); n1.performClick(); layout();
        View n2=inLatest("Next"); if(n2!=null){n2.performClick(); layout();}
        for (int i=0;i<40 && a.store.points.isEmpty();i++){ try{Thread.sleep(50);}catch(Exception ignored){} layout(); }
        assertFalse("points imported", a.store.points.isEmpty());
        java.lang.reflect.Method ex=MainActivity.class.getDeclaredMethod("cadExportChoice");
        ex.setAccessible(true); ex.invoke(a); layout();
        shotView(ShadowDialog.getLatestDialog().getWindow().getDecorView(), "round136-export-update-surpad");
    }

    @Test public void viewOnlyShowsASurPadProject() throws Exception {
        byte[] bytes=java.nio.file.Files.readAllBytes(pd.toPath());
        java.lang.reflect.Method m=MainActivity.class.getDeclaredMethod("openPdFile", byte[].class, String.class, String.class);
        m.setAccessible(true); m.invoke(a, bytes, "site.pd", a.store.currentId());
        for (int i=0;i<40 && ShadowDialog.getLatestDialog()==null;i++){ try{Thread.sleep(50);}catch(Exception ignored){} layout(); }
        View v=inLatest("View only"); assertNotNull("view only choice", v); v.performClick(); layout();
        View n1=inLatest("Next"); if(n1!=null){n1.performClick(); layout();}
        View n2=inLatest("Next"); if(n2!=null){n2.performClick(); layout();}
        for (int i=0;i<40;i++){ try{Thread.sleep(50);}catch(Exception ignored){} layout(); }
        shotView(ShadowDialog.getLatestDialog().getWindow().getDecorView(), "round136-pd-view-only");
    }

    /** His phone runs the Arabic UI: the same two screens in Arabic, with an Arabic file name. */
    @Test public void theSurPadScreensInArabic() throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().putString("lang","ar").apply();
        controller.pause().stop().destroy();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get(); layout();
        byte[] bytes=java.nio.file.Files.readAllBytes(pd.toPath());
        java.lang.reflect.Method m=MainActivity.class.getDeclaredMethod("openPdFile", byte[].class, String.class, String.class);
        m.setAccessible(true); m.invoke(a, bytes, "السنابل.pd", a.store.currentId());
        for (int i=0;i<40 && ShadowDialog.getLatestDialog()==null;i++){ try{Thread.sleep(50);}catch(Exception ignored){} layout(); }
        assertNotNull("the Arabic sheet opened", ShadowDialog.getLatestDialog());
        shotView(ShadowDialog.getLatestDialog().getWindow().getDecorView(), "round136-pd-destination-ar");
        View next=inLatest("استيراد إلى المشروع الحالي"); assertNotNull("destination choice ar", next); next.performClick(); layout();
        View n1=inLatest("التالي"); assertNotNull("settings ar", n1); n1.performClick(); layout();
        View n2=inLatest("التالي"); if(n2!=null){n2.performClick(); layout();}
        for (int i=0;i<40 && a.store.points.isEmpty();i++){ try{Thread.sleep(50);}catch(Exception ignored){} layout(); }
        assertFalse("points imported", a.store.points.isEmpty());
        java.lang.reflect.Method ex=MainActivity.class.getDeclaredMethod("cadExportChoice");
        ex.setAccessible(true); ex.invoke(a); layout();
        shotView(ShadowDialog.getLatestDialog().getWindow().getDecorView(), "round136-export-update-surpad-ar");
    }

    @Test public void theExportSheetOffersASurPadProject() throws Exception {
        Store.SPoint p = new Store.SPoint(); p.name = "1"; p.e = 529000; p.n = 2364900; p.z = 10; p.hasZ = true; p.crs = "UTM:38";
        a.store.points.add(p);
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.layer = "WALL"; l.closed = true;
        for (double[] c : new double[][]{{529000, 2364900}, {529030, 2364900}, {529030, 2364930}}) l.pts.add(new double[]{c[0], c[1], 10});
        a.store.lines.add(l);
        a.afterEdit();
        java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod("cadExportChoice");
        m.setAccessible(true); m.invoke(a); layout();
        View chip = inLatest("SurPad PD"); assertNotNull("the SurPad choice is in the export sheet", chip);
        shotView(ShadowDialog.getLatestDialog().getWindow().getDecorView(), "round136-export-formats");
        chip.performClick(); layout();
        shotView(ShadowDialog.getLatestDialog().getWindow().getDecorView(), "round136-export-pd");
    }

    @Test public void aSurPadProjectOpensInTheApp() throws Exception {
        byte[] bytes=java.nio.file.Files.readAllBytes(pd.toPath());
        java.lang.reflect.Method m=MainActivity.class.getDeclaredMethod("openPdFile", byte[].class, String.class, String.class);
        m.setAccessible(true);
        m.invoke(a, bytes, "السنابل.pd", a.store.currentId());
        for (int i=0;i<40 && ShadowDialog.getLatestDialog()==null;i++){ try{Thread.sleep(50);}catch(Exception ignored){} layout(); }
        Dialog d=ShadowDialog.getLatestDialog(); assertNotNull("the destination sheet opened", d);
        shotView(d.getWindow().getDecorView(), "round136-pd-destination");
        View next=inLatest("Import to current project"); assertNotNull("destination choice", next); next.performClick(); layout();
        View n1=inLatest("Next"); assertNotNull("settings sheet: " + sheetText(), n1); n1.performClick(); layout();
        View n2=inLatest("Next"); if(n2!=null){n2.performClick(); layout();}
        for (int i=0;i<40 && a.store.points.isEmpty();i++){ try{Thread.sleep(50);}catch(Exception ignored){} layout(); }
        assertEquals("the points are in the project", 6, a.store.points.size());
        shot("round136-pd-on-the-map");
    }
}
