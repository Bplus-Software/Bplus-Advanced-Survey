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

/** Dec 31: Settings is sections - a heading opens its own rows, and they start closed. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round120Test {
    private MainActivity a;
    private ActivityController<MainActivity> controller;

    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("lang","en").putString("theme","dark").putString("map","nomap").commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get();
        layout(); click("Settings");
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
    private TextView visible(String contains) {
        List<TextView> ts=new ArrayList<>(); collect(a.getWindow().getDecorView(), ts);
        for (TextView t : ts) if (t.getText() != null && t.getText().toString().contains(contains) && t.isShown() && t.getHeight() > 0) return t;
        return null;
    }
    private void click(String label) {
        List<TextView> ts=new ArrayList<>(); collect(a.getWindow().getDecorView(), ts);
        for (TextView t : ts) if (t.getText().toString().startsWith(label) && t.isShown()) {
            View v=t; while (v != null && !v.hasOnClickListeners()) { if (!(v.getParent() instanceof View)) { v=null; break; } v=(View)v.getParent(); }
            assertNotNull(v); v.performClick(); layout(); return;
        }
        fail(label + " not found");
    }

    @Test public void theSectionsStartClosedAndAHeadingOpensItsRows() {
        assertNotNull("the Editing heading is there", visible("Editing"));
        assertNull("its rows are closed to begin with", visible("Join tolerance"));
        click("Editing");
        assertNotNull("opening the heading shows its rows", visible("Join tolerance"));
        assertNotNull("and the closing gap row", visible("Closing gap"));
        click("Editing");
        assertNull("tapping again closes them", visible("Join tolerance"));
    }
}
