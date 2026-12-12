package com.bplus.surveynavigator;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SurveyGuard40Test {
    ActivityController<MainActivity> controller;
    MainActivity a;
    @Before public void setup() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang","en").putString("theme","light").putString("map","nomap").commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get();
    }
    @After public void close() { if(controller!=null) controller.pause().stop().destroy(); }
    private Field field(Class<?> cls, String name) throws Exception { Field f=cls.getDeclaredField(name); f.setAccessible(true); return f; }
    private void shot(String name) throws Exception {
        View v=ShadowDialog.getLatestDialog().getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.AT_MOST));
        v.layout(0,0,1080,v.getMeasuredHeight());
        Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        File dir=new File("/tmp/join40-shots"); dir.mkdirs(); try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))) { b.compress(Bitmap.CompressFormat.PNG,100,out); } b.recycle();
    }
    private <T extends View> void find(View v, Class<T> type, List<T> into) {
        if (type.isInstance(v)) into.add(type.cast(v));
        if (v instanceof ViewGroup) for(int i=0;i<((ViewGroup)v).getChildCount();i++) find(((ViewGroup)v).getChildAt(i),type,into);
    }
    @Test public void conversionRejectsNonFiniteRowsAndClearsStalePreviewWhenCrsChanges() throws Exception {
        ConvertUi cv=new ConvertUi(a); field(ConvertUi.class,"mode").setInt(cv,1); cv.open();
        cv.parseList("A,24.713600,46.675300\nB,NaN,47\nC,24,47,Infinity\n");
        List<?> rows=(List<?>) field(ConvertUi.class,"listRows").get(cv);
        assertEquals(1, rows.size()); assertEquals(2, field(ConvertUi.class,"listSkipped").getInt(cv));
        shot("conversion-valid-list"); cv.setSystem(false,"GEO"); assertTrue(rows.isEmpty()); shot("conversion-reset-list");
    }
    @Test public void pointNameOnlyChangeDoesNotRoundCoordinatesOrRelabelElevations() throws Exception {
        Store.SPoint p=new Store.SPoint(); p.name="Original"; p.crs="GEO"; p.e=46.67534123; p.n=24.71367891;
        p.z=614.123456; p.hasZ=true; p.zs="converted"; p.zg="verified geoid";
        a.store.points.add(p); a.pointSheet(a.store.points.indexOf(p)); shot("point-precision-editor");
        Dialog d=ShadowDialog.getLatestDialog(); List<EditText> fields=new ArrayList<>(); List<Button> buttons=new ArrayList<>();
        find(d.getWindow().getDecorView(),EditText.class,fields); find(d.getWindow().getDecorView(),Button.class,buttons);
        fields.get(0).setText("Renamed"); buttons.stream().filter(b->"Save".contentEquals(b.getText())).findFirst().get().performClick();
        assertEquals("Renamed",p.name); assertEquals(46.67534123,p.e,0); assertEquals(24.71367891,p.n,0); assertEquals(614.123456,p.z,0);
        assertEquals("converted",p.zs); assertEquals("verified geoid",p.zg);
    }
    @Test public void textOnlyCadCanExportAndShowsActualDxfVersion() throws Exception {
        a.store.points.clear(); a.store.lines.clear(); a.store.texts.clear();
        Store.SText note=new Store.SText(); note.text="Survey note"; note.crs="UTM:38"; note.e=553000; note.n=2734000;
        a.store.texts.add(note);
        Method m=MainActivity.class.getDeclaredMethod("cadExportChoice"); m.setAccessible(true); m.invoke(a);
        List<android.widget.TextView> labels=new ArrayList<>();
        find(ShadowDialog.getLatestDialog().getWindow().getDecorView(),android.widget.TextView.class,labels);
        assertTrue(labels.stream().anyMatch(v->v.getText().toString().contains("2004 (AC1018)")));
        assertTrue(Exporter.dxf2000(a.store.points,a.store.lines,a.store.texts,Crs.fromKey("UTM:38"),false,true,0,1,a.store.layers).contains("Survey note"));
        shot("dxf-actual-version");
    }
    @Test public void invalidTraverseDistanceCannotPartiallyWriteTheStation() throws Exception {
        TraverseUi t=new TraverseUi(a); Field obs=field(TraverseUi.class,"obs");
        @SuppressWarnings("unchecked") List<Traverse.Obs> list=(List<Traverse.Obs>)obs.get(t);
        Traverse.Obs original=new Traverse.Obs("A",90*3600,100); list.add(original);
        Method edit=TraverseUi.class.getDeclaredMethod("editObs",int.class,Runnable.class); edit.setAccessible(true); edit.invoke(t,0,(Runnable)()->{});
        Dialog d=ShadowDialog.getLatestDialog(); List<EditText> fields=new ArrayList<>(); List<Button> buttons=new ArrayList<>();
        find(d.getWindow().getDecorView(),EditText.class,fields); find(d.getWindow().getDecorView(),Button.class,buttons);
        fields.get(0).setText("Changed"); fields.get(1).setText("95"); fields.get(4).setText("-1");
        buttons.stream().filter(b->"OK".equalsIgnoreCase(b.getText().toString())).findFirst().get().performClick();
        assertEquals("A",original.name); assertEquals(90*3600,original.angleSec,0); assertEquals(100,original.dist,0);
    }
}
