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

/** Dec 31: خصائص opens a second card holding the three properties, each opening its list under it, and Back returns
    to the shape card. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round117Test {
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
    private void click(String label) {
        TextView t=text(label); assertNotNull(label + " is on the card", t);
        View v=t; while (v != null && !v.hasOnClickListeners()) { if (!(v.getParent() instanceof View)) { v=null; break; } v=(View)v.getParent(); }
        assertNotNull(label + " is tappable", v); v.performClick(); layout();
    }
    private Store.SLine ring() {
        Store.SLine l=new Store.SLine(); l.crs="UTM:38"; l.layer="DRAW"; l.closed=false;
        double r=14, cx=553000, cy=2734000; int n=20;
        for (int i=0;i<n;i++) { double t=2*Math.PI*i/n; l.pts.add(new double[]{cx+r*Math.cos(t), cy+r*Math.sin(t)}); }
        a.store.lines.add(l); a.afterEdit(); return l;
    }
    private void showCard() { a.cad.selKind=1; a.cad.selIdx=0; a.cad.refreshCard(); layout(); }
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

    @Test public void propertiesOpensASecondCardWithOnlyTheThree() {
        ring(); showCard();
        click("Properties");
        assertTrue("the properties card is up", a.cad.propsCard);
        assertNotNull("it is titled Properties", text("Properties"));
        assertNotNull("colour row", text("Color"));
        assertNotNull("linetype row", text("Linetype"));
        assertNotNull("lineweight row", text("Lineweight"));
        assertEquals("the shape card's own buttons are gone with it", 0, count("Zoom"));
        assertEquals("and Delete too", 0, count("Delete"));
    }

    @Test public void tappingARowOpensItsListUnderItAndBackReturns() {
        Store.SLine l=ring(); showCard();
        click("Properties");
        List<View> sw=new ArrayList<>(); chipsIn(a.cad.card, "inlineColor", sw);
        assertEquals("no list is open yet", 0, sw.size());
        click("Color");
        sw.clear(); chipsIn(a.cad.card, "inlineColor", sw);
        assertTrue("the colour list opened under its row", sw.size() >= 4);
        int before=l.color;
        sw.get(sw.size()-1).performClick(); layout();
        assertNotEquals("and it still sets the colour", before, a.store.lines.get(0).color);
        // another row opens its own list in the same card
        click("Linetype");
        List<View> lt=new ArrayList<>(); chipsIn(a.cad.card, "inlineLtype", lt);
        assertTrue("the linetype list opened under its row", lt.size() >= 3);
        // back control returns to the shape card
        TextView back=text("\u2190"); assertNotNull("the back control is there", back);
        View bv=back; while (bv != null && !bv.hasOnClickListeners()) bv=(View)bv.getParent();
        assertNotNull(bv); bv.performClick(); layout();
        assertFalse("the properties card closed", a.cad.propsCard);
        assertNotNull("the shape card is back", text("Zoom"));
        // and the phone's back does the same
        click("Properties");
        assertTrue(a.cad.propsCard);
        a.onBackPressed(); layout();
        assertFalse("phone back also leaves the properties card", a.cad.propsCard);
        assertNotNull("back on the shape card", text("Zoom"));
    }
}
