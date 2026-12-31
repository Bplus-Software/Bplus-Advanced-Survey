package com.bplus.surveynavigator;

import android.graphics.*;
import android.view.View;
import java.io.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowLooper;

/** Dec 31: a picture of a nearly-closed line whose card now reads out its area without joining it. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round107ShotTest {
    static final double E=553000,N=2734000;
    static final Crs CRS=Crs.fromKey("UTM:38");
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
    }
    private void shot(String name) throws Exception {
        layout();
        a.getWindow().getDecorView().getViewTreeObserver().dispatchOnPreDraw();
        layout();
        View v=a.getWindow().getDecorView();
        Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        File dir=new File(System.getProperty("shots","/tmp/shots")); dir.mkdirs();
        try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))) { b.compress(Bitmap.CompressFormat.PNG,100,out); }
        b.recycle();
    }

    @Test public void aNearlyClosedLineShowsItsArea() throws Exception {
        a.store.prefs.edit().putFloat("joinTol", 0.5f).commit();
        Store.SLine l=new Store.SLine(); l.crs=CRS.key; l.layer="DRAW"; l.color=3; l.closed=false;
        double r=14, cx=E, cy=N; int n=84;
        for (int i=0;i<n;i++) { double t=2*Math.PI*i/n; l.pts.add(new double[]{cx+r*Math.cos(t), cy+r*Math.sin(t)}); }
        double t=-0.30/r;                       // the ring stops 30 cm short of its first vertex
        l.pts.set(n-1, new double[]{cx+r*Math.cos(t), cy+r*Math.sin(t)});
        a.store.lines.add(l); a.afterEdit();
        double[] ll=CRS.toLatLon(E,N); a.map.setMaxZoomLevel(22.0);
        a.map.getController().setZoom(19.0); a.map.getController().setCenter(new GeoPoint(ll[0],ll[1])); layout();
        a.cad.selKind=1; a.cad.selIdx=0; a.cad.refreshCard();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks(); layout();
        shot("round107-area-card");
        // and the same line after Join closes it
        a.cad.joinSelected(); ShadowLooper.runUiThreadTasksIncludingDelayedTasks(); layout();
        shot("round107-after-join");
    }
}
