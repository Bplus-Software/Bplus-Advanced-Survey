package com.bplus.surveynavigator;

// Survey Navigator - GPLv3-or-later. See LICENSE.
import static org.junit.Assert.*;
import android.app.Dialog;
import android.content.ContentValues;
import android.database.sqlite.SQLiteDatabase;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.File;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowDialog;

/** Jan 2: a SurPad project opens in the app, its edits go back into the file, and view-only shows it without importing. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
public class Round137Test {
    private MainActivity a; private ActivityController<MainActivity> controller; private File pd;

    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("lang","en").putString("theme","dark").putString("crs","UTM:38").commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get();
        a.store.points.clear(); a.store.lines.clear(); a.store.texts.clear();
        pd=new File(RuntimeEnvironment.getApplication().getCacheDir(),"round137.pd");
        if(pd.exists())pd.delete();
        SQLiteDatabase db=SQLiteDatabase.openOrCreateDatabase(pd,null);
        db.execSQL("CREATE TABLE Point (ID INTEGER PRIMARY KEY,NAME CHAR,CODE CHAR,Latitude DOUBLE,Longitude DOUBLE,Altitude DOUBLE,North DOUBLE,East DOUBLE,Height DOUBLE,CoordinateType INT,PointType INT,DeleteSign INT,GPSID CHAR)");
        db.execSQL("CREATE TABLE [CadEntityTable] ([ID] INTEGER PRIMARY KEY AUTOINCREMENT, [LayerID] int, [EntityType] int, [EntityColor] int, [ValueDetails] BLOB, [CodeName] CHAR, [CodeId] CHAR, [CodeStyle] BLOB, [AutoToLineFinish] int,[SaveByCoorsysChange] int DEFAULT 1)");
        db.execSQL("CREATE TABLE [CadLayerTable] ([ID] INTEGER PRIMARY KEY AUTOINCREMENT, [LayerName] CHAR, [LayerColor] int, [Visible] BOOL, [Selectable] BOOL, [LineStyle] int)");
        Crs crs=Crs.fromKey("UTM:38");
        for(int i=0;i<3;i++){
            double[] ll=crs.toLatLon(529000+i*10,2364900+i*10);
            ContentValues v=new ContentValues();
            v.put("ID",i+1); v.put("NAME","P"+(i+1)); v.put("CODE","MH");
            v.put("Latitude",ll[0]); v.put("Longitude",ll[1]); v.put("Altitude",10.0+i);
            v.put("North",2364900.0+i*10); v.put("East",529000.0+i*10); v.put("Height",10.0+i);
            v.put("CoordinateType",1); v.put("PointType",1); v.put("DeleteSign",0); v.put("GPSID","g"+i);
            db.insertOrThrow("Point",null,v);
        }
        db.execSQL("INSERT INTO CadLayerTable (ID,LayerName,LayerColor,Visible,Selectable,LineStyle) VALUES (1,'0',-16777216,1,1,1)");
        List<double[]> ring=new ArrayList<>();
        for(double[] c:new double[][]{{529000,2364900},{529030,2364900},{529030,2364930},{529000,2364930},{529000,2364900}}){double[] ll=crs.toLatLon(c[0],c[1]);ring.add(new double[]{ll[0],ll[1],10});}
        ContentValues e=new ContentValues();
        e.put("LayerID",1); e.put("EntityType",2); e.put("EntityColor",-16777216);
        e.put("ValueDetails",EsurveyPdCore.encodeVerts(ring,(byte)1)); e.put("CodeName","WALL"); e.put("CodeId","");
        e.put("AutoToLineFinish",0); e.put("SaveByCoorsysChange",1);
        db.insertOrThrow("CadEntityTable",null,e);
        db.close();
    }
    @After public void tearDown() { if(controller!=null) controller.pause().stop().destroy(); }
    private void layout() {
        View v=a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.EXACTLY));
        v.layout(0,0,1080,2280);
        Dialog d=ShadowDialog.getLatestDialog();
        if (d!=null && d.isShowing() && d.getWindow()!=null && d.getWindow().getDecorView()!=null) {
            View dv=d.getWindow().getDecorView();
            dv.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.AT_MOST));
            dv.layout(0,0,1080,dv.getMeasuredHeight());
        }
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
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
    private void press(String label) { View v=inLatest(label); assertNotNull(label+" in the sheet", v); v.performClick(); layout(); }
    private String sheetText() {
        Dialog d=ShadowDialog.getLatestDialog(); if (d==null||d.getWindow()==null) return "none";
        StringBuilder sb=new StringBuilder(); List<View> all=new ArrayList<>(); collect(d.getWindow().getDecorView(), all);
        for (View v : all) if (v instanceof TextView) sb.append(((TextView)v).getText()).append(" | ");
        return sb.toString();
    }
    private void openPd() throws Exception {
        byte[] bytes=java.nio.file.Files.readAllBytes(pd.toPath());
        java.lang.reflect.Method m=MainActivity.class.getDeclaredMethod("openPdFile", byte[].class, String.class, String.class);
        m.setAccessible(true); m.invoke(a, bytes, "site.pd", a.store.currentId());
        for (int i=0;i<40 && ShadowDialog.getLatestDialog()==null;i++){ try{Thread.sleep(50);}catch(Exception ignored){} layout(); }
        assertNotNull("the destination sheet opened: " + sheetText(), ShadowDialog.getLatestDialog());
    }
    private void importToCurrent() {
        press("Import to current project");
        press("Next");
        if (inLatest("Next") != null) press("Next");
        for (int i=0;i<40 && a.store.points.isEmpty();i++){ try{Thread.sleep(50);}catch(Exception ignored){} layout(); }
    }

    @Test public void editsGoBackIntoTheSurPadFile() throws Exception {
        openPd();
        importToCurrent();
        assertEquals("the points came in", 3, a.store.points.size());
        assertEquals("and the drawing", 1, a.store.lines.size());
        Store.SPoint p = a.store.points.get(0);
        assertTrue("the point remembers its SurPad row", p.pdId > 0);
        // he moves a point and renames it
        p.e += 5.0; p.n -= 3.0; p.name = "MOVED";
        java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod("updateSurPadFile");
        m.setAccessible(true); m.invoke(a);
        java.lang.reflect.Field pb = MainActivity.class.getDeclaredField("pendingBytes"); pb.setAccessible(true);
        byte[] data = null;
        for (int i=0;i<60 && data==null;i++){ try{Thread.sleep(50);}catch(Exception ignored){} layout(); data = (byte[]) pb.get(a); }
        assertNotNull("the updated file was produced", data);
        File out = new File(RuntimeEnvironment.getApplication().getCacheDir(), "written.pd");
        java.nio.file.Files.write(out.toPath(), data);
        EsurveyPd.Project back = EsurveyPd.read(out);
        assertEquals("the same three rows, nothing added", 3, back.points.size());
        assertEquals("the moved point kept its row id", p.pdId, back.points.get(0).id);
        assertEquals("with the new name", "MOVED", back.points.get(0).name);
        assertEquals("and the new grid east", 529005.0, back.points.get(0).east, 0.01);
        assertEquals("the other rows are untouched", "P2", back.points.get(1).name);
        assertEquals(529010.0, back.points.get(1).east, 0.01);
        assertEquals("the drawing is still there", 1, back.lines.size());
    }

    @Test public void viewOnlyShowsTheProjectWithoutImportingIt() throws Exception {
        openPd();
        press("View only");
        press("Next");                      // drawing settings for the preview
        if (inLatest("Next") != null) press("Next");
        for (int i=0;i<40 && !sheetText().contains("Close view");i++){ try{Thread.sleep(50);}catch(Exception ignored){} layout(); }
        String text = sheetText();
        assertTrue("the view-only sheet opened: " + text, text.contains("View only") || text.contains("Close view"));
        assertEquals("nothing was imported", 0, a.store.points.size());
        assertEquals("no lines either", 0, a.store.lines.size());
    }
}
