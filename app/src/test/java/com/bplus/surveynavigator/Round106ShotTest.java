package com.bplus.surveynavigator;

import android.graphics.*;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import java.io.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowLooper;

/** Dec 31: a picture of the Location card with its new Share button, taken from the real app. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round106ShotTest {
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

    @Test public void theLocationCardWithShare() throws Exception {
        double[] ll=CRS.toLatLon(E,N); a.map.setMaxZoomLevel(22.0);
        a.map.getController().setZoom(19.0); a.map.getController().setCenter(new GeoPoint(ll[0],ll[1])); layout();
        long t=SystemClock.uptimeMillis();
        MotionEvent d=MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,540,900,0);
        a.map.dispatchTouchEvent(d);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        MotionEvent u=MotionEvent.obtain(t,t+800,MotionEvent.ACTION_UP,540,900,0);
        a.map.dispatchTouchEvent(u);
        d.recycle(); u.recycle();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        layout();
        shot("round106-location-card");
    }
}
