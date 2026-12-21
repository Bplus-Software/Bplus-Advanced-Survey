package com.bplus.surveynavigator;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.util.Locale;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class CadExportCoordinateSheetTest {
    @Test public void dxfNameVersionAndCoordinateChoiceSurviveAndReachTheWriter() throws Exception { verify(false); }
    @Test public void dwgVersionSurvivesCountryAndCoordinatePickersAndBack() throws Exception { verify(true); }

    private static void verify(boolean dwg) throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang","en")
                .putString("map","nomap").putString("theme","dark").putString("country","SA").commit();
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity a=ctl.get(); a.store.setCrs("GEO");
            Store.SLine line=new Store.SLine(); line.crs="GEO"; line.pts.add(new double[]{45,24}); line.pts.add(new double[]{45.01,24.02}); a.store.lines.add(line);
            View app=a.getWindow().getDecorView(); click(app,"Tools"); click(app,"Export CAD drawing");
            Dialog export=a.openSheet; assertNotNull(export); View form=root(export);
            if(dwg) click(form,"DWG");
            String version=dwg?"2010":"R12"; click(form,version);
            click(form,"File name"); AlertDialog name=(AlertDialog)ShadowDialog.getLatestDialog();
            findEdit(root(name)).setText("Layout review"); name.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); idle();
            assertNotNull(label(form,"Layout_review."+(dwg?"dwg":"dxf"),true));
            click(form,"Coordinate system"); Dialog coordinates=a.openSheet; assertNotSame(export,coordinates);
            assertTrue("export must stay open under its picker",export.isShowing());
            if(dwg) {
                click(root(coordinates),"Country"); Dialog country=a.openSheet;
                assertNotSame(coordinates,country); assertTrue(coordinates.isShowing());
                click(root(country),"Egypt"); coordinates=a.openSheet;
                assertNotSame(export,coordinates);assertTrue(coordinates.isShowing());
                assertNotNull(label(root(coordinates),"Egypt",false));
            }
            String zone=dwg?"36":"38";
            findEdit(root(coordinates)).setText("EPSG:326"+zone);
            click(root(coordinates),"UTM zone "+zone+"N");
            assertSame(export,a.openSheet);assertTrue(export.isShowing());assertFalse(coordinates.isShowing());
            assertEquals("GEO",a.store.crsKey());
            assertNotNull(label(form,Crs.fromKey("UTM:"+zone).label,false));
            assertEquals(a.ui.onPrimary,label(form,version,false).getCurrentTextColor());
            assertEquals(a.ui.onPrimary,label(form,dwg?"DWG":"DXF",false).getCurrentTextColor());
            assertNotNull(label(form,"Layout_review."+(dwg?"dwg":"dxf"),true));
            click(form,"Coordinate system"); a.openSheet.onBackPressed(); idle();
            assertSame(export,a.openSheet);assertNotNull(label(form,Crs.fromKey("UTM:"+zone).label,false));
            shot(form,dwg?"cad-export-dwg-after-crs":"cad-export-dxf-after-crs");
            if(dwg) {
                click(form,"Coordinate system"); Dialog second=a.openSheet; a.dismissSheet();idle();
                assertFalse(second.isShowing());assertFalse(export.isShowing());assertNull(a.openSheet);
            } else {
                click(form,"Export");
                var save=Shadows.shadowOf(a).getNextStartedActivityForResult(); assertNotNull(save);
                assertEquals(Intent.ACTION_CREATE_DOCUMENT,save.intent.getAction());
                assertEquals("Layout_review.dxf",save.intent.getStringExtra(Intent.EXTRA_TITLE));
                Field f=MainActivity.class.getDeclaredField("pendingExport"); f.setAccessible(true);
                String dxf=(String)f.get(a);
                assertTrue(dxf.contains("AC1009"));
                double[] xy=Crs.fromKey("UTM:38").fromLatLon(24,45);
                assertTrue(dxf.contains(String.format(Locale.US,"%.3f",xy[1])));
            }
        }
    }

    private static View root(Dialog d) { return d.getWindow().getDecorView(); }
    private static void idle() { Shadows.shadowOf(Looper.getMainLooper()).idle(); }
    private static void click(View v,String text) { View t=target(v,text,false);if(t==null)t=target(v,text,true);assertNotNull(text,t);assertTrue(text,t.performClick());idle(); }
    private static View target(View v,String text,boolean starts) {
        if(v.getVisibility()!=View.VISIBLE)return null;
        if(v instanceof TextView t && (starts?t.getText().toString().startsWith(text):text.contentEquals(t.getText()))) {
            View x=v;while(x!=null && !x.isClickable())x=x.getParent() instanceof View?(View)x.getParent():null;
            if(x!=null)return x;
        }
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View x=target(g.getChildAt(i),text,starts);if(x!=null)return x;}
        return null;
    }
    private static TextView label(View v,String text,boolean starts) { if(v instanceof TextView t && (starts?t.getText().toString().startsWith(text):text.contentEquals(t.getText())))return t; if(v instanceof ViewGroup g) for(int i=0;i<g.getChildCount();i++) { TextView x=label(g.getChildAt(i),text,starts);if(x!=null)return x; } return null; }
    private static EditText findEdit(View v) { if(v instanceof EditText e)return e;if(v instanceof ViewGroup g) for(int i=0;i<g.getChildCount();i++){EditText e=findEdit(g.getChildAt(i));if(e!=null)return e;}return null; }
    private static void shot(View v,String n)throws Exception {
        String dir=System.getenv("BPLUS_ADD_MENU_PROOF_DIR");if(dir==null)return;
        v.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1940,View.MeasureSpec.AT_MOST));
        int h=v.getMeasuredHeight();v.layout(0,0,1080,h);Bitmap b=Bitmap.createBitmap(1080,h,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);c.drawColor(0xff12171c);v.draw(c);
        try(FileOutputStream out=new FileOutputStream(new File(dir,n+".png"))){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));}b.recycle();
    }
}
