package com.bplus.surveynavigator;

// Survey Navigator - GPLv3-or-later. See LICENSE.
import static org.junit.Assert.*;
import android.app.AlertDialog;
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
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;

/** Dec 31: the three header values of the shape card read the same white, and tapping the layer value opens the
    layer picker that changes that object's layer. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round113Test {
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
    private TextView value(String contains) {
        List<TextView> ts=new ArrayList<>(); collect(a.cad.card, ts);
        for (TextView t : ts) if (t.getText() != null && t.getText().toString().contains(contains)) return t;
        return null;
    }
    private Store.SLine ring() {
        Store.SLine l=new Store.SLine(); l.crs="UTM:38"; l.layer="DRAW"; l.closed=false;
        double r=14, cx=553000, cy=2734000; int n=40;
        for (int i=0;i<n;i++) { double t=2*Math.PI*i/n; l.pts.add(new double[]{cx+r*Math.cos(t), cy+r*Math.sin(t)}); }
        l.pts.set(n-1, new double[]{cx+r*Math.cos(-0.2/r), cy+r*Math.sin(-0.2/r)});
        a.store.lines.add(l); a.afterEdit(); return l;
    }
    private void showCard() { a.cad.selKind=1; a.cad.selIdx=0; a.cad.refreshCard(); layout(); }

    @Test public void theThreeHeaderValuesReadTheSameWhite() {
        ring(); showCard();
        TextView per=value("m |") != null ? value("m |") : null;
        TextView perimeter=null, area=null, layer=null;
        List<TextView> ts=new ArrayList<>(); collect(a.cad.card, ts);
        for (TextView t : ts) {
            String s=t.getText().toString();
            if (perimeter==null && s.matches(".*\\d m")) perimeter=t;
            if (s.contains("m²")) area=t;
            if (s.contains("DRAW") && layer==null) layer=t;
        }
        assertNotNull("perimeter value", perimeter); assertNotNull("area value", area); assertNotNull("layer value", layer);
        assertEquals("perimeter and area are the same colour", perimeter.getCurrentTextColor(), area.getCurrentTextColor());
        assertEquals("area and layer are the same colour", area.getCurrentTextColor(), layer.getCurrentTextColor());
        assertEquals("and that colour is the card's own text white", a.ui.text, area.getCurrentTextColor());
    }

    @Test public void tappingTheLayerValueOpensTheLayerPicker() {
        Store.SLine l=ring(); showCard();
        a.store.layers.add(new Store.SLayer("PARCEL")); a.store.layers.add(new Store.SLayer("DRAW"));
        TextView layer=value("DRAW"); assertNotNull("the layer value is on the card", layer);
        View field=layer; while (field != null && !field.hasOnClickListeners()) field=(View)field.getParent();
        assertNotNull("the layer value is tappable", field);
        field.performClick(); layout();
        AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull("a picker opened", d);
        assertTrue("it is the layer picker", d.isShowing());
        ShadowAlertDialog sad=org.robolectric.Shadows.shadowOf(d);
        assertNotNull("it lists the drawing's layers", sad.getItems());
        int idx=-1; CharSequence[] items=sad.getItems(); for (int i=0;i<items.length;i++) if ("PARCEL".contentEquals(items[i])) idx=i;
        assertTrue("PARCEL is offered", idx>=0);
        sad.clickOnItem(idx); layout();
        assertEquals("the shape moved to PARCEL", "PARCEL", a.store.lines.get(0).layer);
    }
}
