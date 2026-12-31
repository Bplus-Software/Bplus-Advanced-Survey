package com.bplus.surveynavigator;

// Survey Navigator - GPLv3-or-later. See LICENSE.
import static org.junit.Assert.*;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.File;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowLooper;

/** Dec 31: his flow - a shape selected, its Properties card open, then Edit, then Join or Explode. The tools must act
    on that shape, not answer «Select one shape on the map first». */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round128Test {
    private MainActivity a;
    private ActivityController<MainActivity> controller;

    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("lang","en").putString("theme","dark").putString("map","sat").commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get();
        a.store.lines.clear(); a.store.points.clear(); a.store.texts.clear(); layout();
    }
    @After public void tearDown() { if(controller!=null) controller.pause().stop().destroy(); }
    private void layout() {
        View v=a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.EXACTLY));
        v.layout(0,0,1080,2280);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private static void collect(View v, List<View> out) {
        out.add(v);
        if (v instanceof ViewGroup) { ViewGroup g=(ViewGroup)v; for(int i=0;i<g.getChildCount();i++) collect(g.getChildAt(i), out); }
    }
    private View button(String label) {
        List<View> all=new ArrayList<>(); collect(a.getWindow().getDecorView(), all);
        try {
            java.lang.reflect.Field f = CadUi.class.getDeclaredField("toolPopup"); f.setAccessible(true);
            Object pw = f.get(a.cad);
            if (pw instanceof android.widget.PopupWindow) { View cv=((android.widget.PopupWindow)pw).getContentView(); if (cv!=null) collect(cv, all); }
        } catch (Exception ignore) { }
        for (View v : all) {
            boolean match = (v instanceof TextView && label.contentEquals(((TextView)v).getText()))
                    || label.contentEquals(String.valueOf(v.getContentDescription()));
            if (!match || !v.isShown()) continue;
            View c=v; while (c != null && !c.hasOnClickListeners()) { if (!(c.getParent() instanceof View)) { c=null; break; } c=(View)c.getParent(); }
            if (c != null) return c;
        }
        return null;
    }
    private void press(String label) { View b=button(label); assertNotNull(label+" on screen", b); b.performClick(); layout(); }
    private Store.SLine hisLine() throws Exception {
        File f=new File(System.getProperty("dxf","/tmp/private/case.dxf"));
        Assume.assumeTrue("his DXF is not on this machine", f.isFile());
        String text=IncomingCad.removeBom(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        Importer.Result r=Importer.parseDxf(text);
        Method m=MainActivity.class.getDeclaredMethod("finishImport", Importer.Result.class, String.class, java.util.Set.class, Crs.class);
        m.setAccessible(true); m.invoke(a, r, "his.dxf", null, Crs.fromKey("UTM:38"));
        layout();
        for (Store.SLine s : a.store.lines) if (s.pts.size() >= 80) return s;
        fail("his polyline imported"); return null;
    }

    @Test public void joinAfterThePropertiesCardStillActsOnTheShape() throws Exception {
        Store.SLine l=hisLine();
        a.cad.selKind=1; a.cad.selIdx=a.store.lines.indexOf(l); a.cad.refreshCard(); layout();
        press("Properties");                     // his state: the Properties card is open
        press("Edit");                           // then the Edit panel
        press("Join");
        assertTrue("Join acted on the shape", a.store.lines.get(0).closed);
    }

    @Test public void explodeAfterThePropertiesCardStillActsOnTheShape() throws Exception {
        Store.SLine l=hisLine();
        a.cad.selKind=1; a.cad.selIdx=a.store.lines.indexOf(l); a.cad.refreshCard(); layout();
        press("Properties");
        press("Edit");
        press("Explode");
        assertTrue("Explode made segments: " + a.store.lines.size(), a.store.lines.size() > 1);
    }

    @Test public void anEditToolStillFindsTheShapeAfterTheSelectionIsDropped() throws Exception {
        Store.SLine l=hisLine();
        a.cad.selKind=1; a.cad.selIdx=a.store.lines.indexOf(l); a.cad.refreshCard(); layout();
        a.cad.clearSel(); layout();              // the selection is dropped on the way, as it does on his phone
        press("Edit");
        press("Join");
        assertTrue("Join still found the shape he had selected", a.store.lines.get(0).closed);
    }
}
