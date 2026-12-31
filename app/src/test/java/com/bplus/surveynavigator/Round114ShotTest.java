package com.bplus.surveynavigator;

// Survey Navigator - GPLv3-or-later. See LICENSE.
import android.app.AlertDialog;
import android.graphics.*;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.*;
import java.util.ArrayList;
import java.util.List;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;

/** Dec 31: the shape card with its three white header values, and the layer picker the layer value opens. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round114ShotTest {
    private MainActivity a;
    private ActivityController<MainActivity> controller;

    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("lang","ar").putString("theme","dark").putString("map","nomap").commit();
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
    private void shot(View v, String name) throws Exception {
        v.getViewTreeObserver().dispatchOnPreDraw();
        Bitmap b=Bitmap.createBitmap(Math.max(1,v.getWidth()),Math.max(1,v.getHeight()),Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        File dir=new File(System.getProperty("shots","/tmp/shots")); dir.mkdirs();
        try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))) { b.compress(Bitmap.CompressFormat.PNG,100,out); }
        b.recycle();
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

    @Test public void theCardAndItsLayerPicker() throws Exception {
        Store.SLine l=new Store.SLine(); l.crs="UTM:38"; l.layer="SVY_Default"; l.closed=false;
        double r=14, cx=553000, cy=2734000; int n=87;
        for (int i=0;i<n;i++) { double t=2*Math.PI*i/n; l.pts.add(new double[]{cx+r*Math.cos(t), cy+r*Math.sin(t)}); }
        l.pts.set(n-1, new double[]{cx+r*Math.cos(-0.27/r), cy+r*Math.sin(-0.27/r)});
        a.store.lines.add(l); a.afterEdit();
        a.store.layers.add(new Store.SLayer("PARCEL")); a.store.layers.add(new Store.SLayer("BUILDING"));
        a.cad.selKind=1; a.cad.selIdx=0; a.cad.refreshCard(); layout();
        shot(a.getWindow().getDecorView(), "round114-card-white-values");
        TextView layer=value("SVY_Default"); assertNotNull(layer);
        View field=layer; while (field != null && !field.hasOnClickListeners()) field=(View)field.getParent();
        assertNotNull(field); field.performClick(); layout();
        AlertDialog d=ShadowAlertDialog.getLatestAlertDialog(); assertNotNull(d);
        View dv=d.getWindow().getDecorView();
        dv.measure(View.MeasureSpec.makeMeasureSpec(a.ui.dp(340),View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(a.ui.dp(420),View.MeasureSpec.EXACTLY));
        dv.layout(0,0,dv.getMeasuredWidth(),dv.getMeasuredHeight());
        shot(dv, "round114-layer-picker");
    }
}
