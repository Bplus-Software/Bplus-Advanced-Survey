package com.bplus.surveynavigator;

// Survey Navigator - GPLv3-or-later. See LICENSE.
import static org.junit.Assert.*;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowLooper;

/** Dec 31: the shape card's row is Properties, Zoom, Delete; colour, linetype and lineweight live inside Properties
    and each of them still works from there; the layer button is gone (the header value changes the layer). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round115Test {
    private MainActivity a;
    private ActivityController<MainActivity> controller;

    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("lang","en").putString("theme","dark").putString("map","nomap").commit();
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
    private static void collect(View v, List<TextView> out) {
        if (v instanceof TextView) out.add((TextView)v);
        if (v instanceof ViewGroup) { ViewGroup g=(ViewGroup)v; for(int i=0;i<g.getChildCount();i++) collect(g.getChildAt(i), out); }
    }
    private TextView text(String exact) {
        List<TextView> ts=new ArrayList<>(); collect(a.cad.card, ts);
        for (TextView t : ts) if (t.getText() != null && t.getText().toString().trim().equals(exact)) return t;
        return null;
    }
    private int count(String exact) {
        List<TextView> ts=new ArrayList<>(); collect(a.cad.card, ts);
        int n=0; for (TextView t : ts) if (t.getText() != null && t.getText().toString().trim().equals(exact)) n++;
        return n;
    }
    private Store.SLine ring() {
        Store.SLine l=new Store.SLine(); l.crs="UTM:38"; l.layer="DRAW"; l.closed=false;
        double r=14, cx=553000, cy=2734000; int n=20;
        for (int i=0;i<n;i++) { double t=2*Math.PI*i/n; l.pts.add(new double[]{cx+r*Math.cos(t), cy+r*Math.sin(t)}); }
        a.store.lines.add(l); a.afterEdit(); return l;
    }
    private void showCard() { a.cad.selKind=1; a.cad.selIdx=0; a.cad.refreshCard(); layout(); }
    private void click(String label) {
        TextView t=text(label); assertNotNull(label + " is on the card", t);
        View v=t; while (v != null && !v.hasOnClickListeners()) v=(View)v.getParent();
        assertNotNull(label + " is tappable", v); v.performClick(); layout();
    }

    @Test public void theRowIsPropertiesZoomDelete() {
        ring(); showCard();
        assertNotNull("Properties", text("Properties"));
        assertNotNull("Zoom", text("Zoom"));
        assertNotNull("Delete", text("Delete"));
        assertEquals("only the header's Layer label is left, no Layer button", 1, count("Layer"));
        assertEquals("colour left the main card", 0, count("Color"));
        assertEquals("linetype left the main card", 0, count("Linetype"));
        assertEquals("lineweight left the main card", 0, count("Lineweight"));
    }

    @Test public void colourLinetypeAndLineweightStillWorkInsideProperties() {
        Store.SLine l=ring(); showCard();
        click("Properties");
        assertNotNull("colour is in Properties", text("Color"));
        assertNotNull("linetype is in Properties", text("Linetype"));
        assertNotNull("lineweight is in Properties", text("Lineweight"));
        // colour: pick a swatch
        int before=l.color;
        List<View> swatches=new ArrayList<>(); findSwatches(a.cad.card, swatches);
        assertTrue("the swatches are there", swatches.size() >= 4);
        swatches.get(2).performClick(); layout();
        assertNotEquals("the colour changed", before, a.store.lines.get(0).color);
        // the panel closes after a pick, so open it again for the next property
        click("Properties");
        // linetype: pick a chip in the linetype grid that is not the current one
        String lt0=a.store.lines.get(0).ltype;
        List<View> lt=new ArrayList<>(); chipsIn(a.cad.card, "inlineLtype", lt);
        assertTrue("the linetype chips are there: " + lt.size(), lt.size() >= 3);
        lt.get(lt.size()-1).performClick(); layout();
        assertNotEquals("the linetype changed", lt0, a.store.lines.get(0).ltype);
        // lineweight: pick a chip in the weight grid
        int w0=a.store.lines.get(0).weight;
        click("Properties");
        List<View> wt=new ArrayList<>(); chipsIn(a.cad.card, "inlineWeight", wt);
        assertTrue("the weight chips are there", wt.size() >= 3);
        wt.get(2).performClick(); layout();
        assertNotEquals("the lineweight changed", w0, a.store.lines.get(0).weight);
    }
    /** the swatch tiles inside the colour grid */
    private static void findSwatches(View v, List<View> out) {
        if (v instanceof ViewGroup) {
            ViewGroup g=(ViewGroup)v;
            if ("inlineColor".equals(String.valueOf(v.getContentDescription()))) { collectClickable(g, out); return; }
            for (int i=0;i<g.getChildCount();i++) findSwatches(g.getChildAt(i), out);
        }
    }
    private static void chipsIn(View v, String tag, List<View> out) {
        if (v instanceof ViewGroup) {
            ViewGroup g=(ViewGroup)v;
            if (tag.equals(String.valueOf(v.getContentDescription()))) { collectClickable(g, out); return; }
            for (int i=0;i<g.getChildCount();i++) chipsIn(g.getChildAt(i), tag, out);
        }
    }
    private static void collectClickable(ViewGroup g, List<View> out) {
        for (int i=0;i<g.getChildCount();i++) {
            View c=g.getChildAt(i);
            if (c.hasOnClickListeners()) out.add(c); else if (c instanceof ViewGroup) collectClickable((ViewGroup)c, out);
        }
    }
}
