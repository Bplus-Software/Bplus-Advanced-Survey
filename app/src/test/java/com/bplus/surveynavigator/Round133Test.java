package com.bplus.surveynavigator;

// Survey Navigator - GPLv3-or-later. See LICENSE.
import static org.junit.Assert.*;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowLooper;

/** Jan 1: inside a Settings section every row is a child - same title weight, dividers between rows only. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
public class Round133Test {
    private MainActivity a; private ActivityController<MainActivity> controller;
    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("lang","en").putString("theme","dark").putString("map","sat").commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get();
        layout(); press("Settings");
    }
    @After public void tearDown() { if(controller!=null) controller.pause().stop().destroy(); }
    private void layout() {
        View v=a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.EXACTLY));
        v.layout(0,0,1080,2280); ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private static void collect(View v, List<View> out) { out.add(v); if (v instanceof ViewGroup) { ViewGroup g=(ViewGroup)v; for(int i=0;i<g.getChildCount();i++) collect(g.getChildAt(i), out); } }
    private List<View> tagged(String t) { List<View> o=new ArrayList<>(); List<View> all=new ArrayList<>(); collect(a.getWindow().getDecorView(), all); for (View v : all) if (t.equals(String.valueOf(v.getTag()))) o.add(v); return o; }
    private void press(String label) {
        List<View> all=new ArrayList<>(); collect(a.getWindow().getDecorView(), all);
        for (View v : all) { boolean m=(v instanceof TextView && label.contentEquals(((TextView)v).getText())) || label.contentEquals(String.valueOf(v.getContentDescription()));
            if (!m || !v.isShown()) continue;
            View c=v; while (c!=null && !c.hasOnClickListeners()) { if (!(c.getParent() instanceof View)) { c=null; break; } c=(View)c.getParent(); }
            if (c!=null) { c.performClick(); layout(); return; } }
        fail(label+" not found");
    }
    private boolean divider(View v) { if (v instanceof ViewGroup) return false; ViewGroup.LayoutParams lp=v.getLayoutParams(); return lp!=null && lp.height>0 && lp.height<=a.ui.dp(3); }

    @Test public void everySectionBodyIsMadeOfChildRowsOnly() {
        List<View> heads=tagged("sec-head"), bodies=tagged("sec-body");
        assertEquals(heads.size(), bodies.size());
        assertTrue("sections found: " + heads.size(), heads.size() >= 8);
        List<String> bad=new ArrayList<>();
        for (View b : bodies) {
            ViewGroup body=(ViewGroup) b;
            if (body.getChildCount()==0) continue;
            if (divider(body.getChildAt(0))) bad.add("starts with a divider");
            if (divider(body.getChildAt(body.getChildCount()-1))) bad.add("ends with a divider");
            List<View> in=new ArrayList<>(); collect(b, in);
            for (View v : in) if (v instanceof TextView) {
                TextView tv=(TextView) v;
                if (tv.getTypeface()!=null && tv.getTypeface().isBold() && tv.getCurrentTextColor()==a.ui.text && tv.getTextSize() > 40f)
                    bad.add("bold title: " + tv.getText());
            }
        }
        assertTrue("child rows: " + bad, bad.isEmpty());
    }

}
