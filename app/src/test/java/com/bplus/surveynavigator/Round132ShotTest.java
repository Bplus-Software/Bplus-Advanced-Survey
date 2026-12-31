package com.bplus.surveynavigator;

// Survey Navigator - GPLv3-or-later. See LICENSE.
import static org.junit.Assert.*;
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
import org.robolectric.shadows.ShadowLooper;

/** Dec 31: what the Edit button opens, and the properties card rows. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round132ShotTest {
    private MainActivity a; private ActivityController<MainActivity> controller;
    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("lang","en").putString("theme","dark").putString("map","sat").commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get(); layout();
    }
    @After public void tearDown() { if(controller!=null) controller.pause().stop().destroy(); }
    private void layout() {
        View v=a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.EXACTLY));
        v.layout(0,0,1080,2280); ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private static void collect(View v, List<View> out) { out.add(v); if (v instanceof ViewGroup) { ViewGroup g=(ViewGroup)v; for(int i=0;i<g.getChildCount();i++) collect(g.getChildAt(i), out); } }
    private View find(String label) {
        List<View> all=new ArrayList<>(); collect(a.getWindow().getDecorView(), all);
        try { java.lang.reflect.Field f=CadUi.class.getDeclaredField("toolPopup"); f.setAccessible(true);
            Object pw=f.get(a.cad); if (pw instanceof android.widget.PopupWindow && ((android.widget.PopupWindow)pw).getContentView()!=null) collect(((android.widget.PopupWindow)pw).getContentView(), all);
        } catch (Exception ignore) { }
        for (View v : all) { boolean m=(v instanceof TextView && label.contentEquals(((TextView)v).getText())) || label.contentEquals(String.valueOf(v.getContentDescription()));
            if (!m || !v.isShown()) continue;
            View c=v; while (c!=null && !c.hasOnClickListeners()) { if (!(c.getParent() instanceof View)) { c=null; break; } c=(View)c.getParent(); }
            if (c!=null) return c; }
        return null;
    }
    private void press(String label) { View v=find(label); assertNotNull(label+" on screen", v); v.performClick(); layout(); }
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
    private void shape() {
        Store.SLine l=new Store.SLine(); l.crs="UTM:38"; l.layer="0"; l.color=3;
        double[] c0={529000,2364900};
        for (int k=0;k<10;k++){ double an=2*Math.PI*k/10; l.pts.add(new double[]{c0[0]+30*Math.cos(an), c0[1]+30*Math.sin(an)}); }
        l.closed=true; a.store.lines.add(l); a.afterEdit();
        a.cad.selKind=1; a.cad.selIdx=0; a.cad.selSet.clear(); a.cad.refreshCard(); layout();
    }

    @Test public void theEditButtonAndWhatItOpens() throws Exception {
        shape();
        shot("round132-card-with-edit");
        press("Edit");
        shot("round132-edit-screen");
        try { java.lang.reflect.Field f=CadUi.class.getDeclaredField("toolPopup"); f.setAccessible(true);
            Object pw=f.get(a.cad);
            if (pw instanceof android.widget.PopupWindow) shotView(((android.widget.PopupWindow)pw).getContentView(), "round132-edit-popup");
        } catch (Exception e) { fail("popup: "+e); }
    }

    /** His own case: the area outline exploded into 86 pieces, selected, then Join - and the shape comes back. */
    @Test public void hisShapeBackAfterExplodeAndJoin() throws Exception {
        java.io.File f=new java.io.File(System.getProperty("dxf","/tmp/private/case.dxf"));
        Assume.assumeTrue("his DXF is not on this machine", f.isFile());
        String text=IncomingCad.removeBom(new String(java.nio.file.Files.readAllBytes(f.toPath()), java.nio.charset.StandardCharsets.UTF_8));
        Importer.Result r=Importer.parseDxf(text);
        java.lang.reflect.Method m=MainActivity.class.getDeclaredMethod("finishImport", Importer.Result.class, String.class, java.util.Set.class, Crs.class);
        m.setAccessible(true); m.invoke(a, r, "his.dxf", null, Crs.fromKey("UTM:38"));
        a.store.lines.clear(); a.store.points.clear(); a.store.texts.clear();
        Store.SLine s=new Store.SLine(); s.crs="UTM:38"; s.layer="0"; s.color=3;
        for (int k=0;k<87;k++) { double an=2*Math.PI*k/87; s.pts.add(new double[]{529000+30*Math.cos(an), 2364900+30*Math.sin(an)}); }
        a.store.lines.add(s); a.afterEdit();
        a.cad.selKind=1; a.cad.selIdx=0; a.cad.selSet.clear(); a.cad.refreshCard(); layout();
        a.cad.explodeSelected(); layout();
        shot("round132-exploded");
        a.cad.selSet.clear(); for (int i=0;i<a.store.lines.size();i++) a.cad.selSet.add(i); a.cad.selKind=0; a.cad.selIdx=-1;
        a.cad.joinSelected(); layout();
        shot("round132-join-review");
        if (a.cad.joinPreviewOpen()) a.cad.confirmJoin();
        layout();
        assertEquals("one shape back", 1, a.store.lines.size());
        System.out.println("JOINED pieces-joined pts=" + a.store.lines.get(0).pts.size() + " first=" + java.util.Arrays.toString(a.store.lines.get(0).pts.get(0)) + " last=" + java.util.Arrays.toString(a.store.lines.get(0).pts.get(a.store.lines.get(0).pts.size()-1)));
        assertEquals("with all its vertices", 87, a.store.lines.get(0).pts.size());
        shot("round132-joined");
    }

    @Test public void thePropertiesColourRow() throws Exception {
        shape();
        press("Properties");
        press("Color");
        shot("round132-properties");
    }
}
