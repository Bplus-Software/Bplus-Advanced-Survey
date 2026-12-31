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

/** Dec 31: a colour outside the presets is named in words, never "ACI 112", and the swatch grid has no orphan tile. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round124Test {
    private MainActivity a;
    private ActivityController<MainActivity> controller;

    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("lang","en").putString("theme","dark").putString("map","sat").commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get();
        a.store.lines.clear(); a.store.points.clear(); layout();
    }
    @After public void tearDown() { if(controller!=null) controller.pause().stop().destroy(); }
    private void layout() {
        View v=a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.EXACTLY));
        v.layout(0,0,1080,2280);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private static void collect(View v, List<TextView> out) {
        if (v instanceof TextView) out.add((TextView)v);
        if (v instanceof ViewGroup) { ViewGroup g=(ViewGroup)v; for(int i=0;i<g.getChildCount();i++) collect(g.getChildAt(i), out); }
    }
    private TextView text(String contains) {
        List<TextView> ts=new ArrayList<>(); collect(a.cad.card, ts);
        for (TextView t : ts) if (t.getText() != null && t.getText().toString().contains(contains)) return t;
        return null;
    }
    private void click(String label) {
        List<TextView> ts=new ArrayList<>(); collect(a.cad.card, ts);
        for (TextView t : ts) if (t.getText() != null && t.getText().toString().startsWith(label)) {
            View v=t; while (v != null && !v.hasOnClickListeners()) { if (!(v.getParent() instanceof View)) { v=null; break; } v=(View)v.getParent(); }
            assertNotNull(v); v.performClick(); layout(); return;
        }
        fail(label + " not on the card");
    }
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

    @Test public void aColourOutsideThePresetsIsNamedInWords() {
        assertEquals("his line's own colour reads as a name", "Green", a.cad.colorName(112));
        assertFalse("never the raw index", a.cad.colorName(112).contains("ACI"));
        assertFalse(a.cad.colorName(140).contains("ACI"));
        assertFalse(a.cad.colorName(33).contains("ACI"));
    }

    @Test public void theSwatchGridHasNoOrphanTile() throws Exception {
        Store.SLine l=hisLine();
        a.cad.selKind=1; a.cad.selIdx=a.store.lines.indexOf(l); a.cad.refreshCard(); layout();
        click("Properties");
        assertNotNull("the colour row names the colour", text("Green"));
        click("Color");
        List<View> tiles=new ArrayList<>(); grid(a.cad.card, tiles);
        assertEquals("Auto plus the nine presets, nothing appended", 10, tiles.size());
    }
    private static void grid(View v, List<View> out) {
        if (v instanceof ViewGroup) {
            ViewGroup g=(ViewGroup)v;
            if ("inlineColor".equals(String.valueOf(v.getContentDescription()))) { out.addAll(children(g)); return; }
            for (int i=0;i<g.getChildCount();i++) grid(g.getChildAt(i), out);
        }
    }
    private static List<View> children(ViewGroup g) {
        List<View> out=new ArrayList<>();
        for (int i=0;i<g.getChildCount();i++) {
            View c=g.getChildAt(i);
            if (c.hasOnClickListeners()) out.add(c); else if (c instanceof ViewGroup) out.addAll(children((ViewGroup)c));
        }
        return out;
    }

    @Test public void largerLineweightsAreOffered() {
        boolean big=false; for (int w : Store.LWEIGHTS) if (w >= 140) big=true;
        assertTrue("weights above 1.00 mm are in the list", big);
    }
}
