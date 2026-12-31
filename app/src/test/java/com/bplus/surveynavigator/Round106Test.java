package com.bplus.surveynavigator;

import android.app.Dialog;
import android.graphics.*;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import org.junit.*;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;

/** Dec 31: with the Location card open, tapping Layers must open the layers panel and close the card. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round106Test {
    static final double E=553000,N=2734000;
    static final Crs CRS=Crs.fromKey("UTM:38");
    private MainActivity a;
    private ActivityController<MainActivity> controller;

    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("lang","en").putString("theme","dark").putString("map","nomap").commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get();
        a.store.lines.clear(); a.store.points.clear(); layout();
    }
    @After public void tearDown() { if(controller!=null) controller.pause().stop().destroy(); }
    private void layout() {
        View v=a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.EXACTLY));
        v.layout(0,0,1080,2280);
    }
    private void map(double zoom,double e,double n) {
        double[] ll=CRS.toLatLon(e,n); a.map.setMaxZoomLevel(22.0);
        a.map.getController().setZoom(zoom); a.map.getController().setCenter(new GeoPoint(ll[0],ll[1])); layout();
    }
    private void fingerTap(View v) {
        assertNotNull(v);
        assertTrue("target laid out", v.getWidth()>0 && v.getHeight()>0);
        long t=SystemClock.uptimeMillis();
        float x=v.getWidth()/2f, y=v.getHeight()/2f;
        MotionEvent d=MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,x,y,0);
        MotionEvent u=MotionEvent.obtain(t,t+60,MotionEvent.ACTION_UP,x,y,0);
        v.dispatchTouchEvent(d); v.dispatchTouchEvent(u);
        d.recycle(); u.recycle();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }

    @Test public void layersOpensOverTheLocationCard() throws Exception {
        map(19, E, N);
        Store.SPoint p=new Store.SPoint(); p.name="A1"; p.crs=CRS.key; p.e=E; p.n=N; a.store.points.add(p); a.afterEdit();
        // long press on the map: the Location card
        long t=SystemClock.uptimeMillis();
        MotionEvent d=MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,540,900,0);
        a.map.dispatchTouchEvent(d);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        MotionEvent u=MotionEvent.obtain(t,t+800,MotionEvent.ACTION_UP,540,900,0);
        a.map.dispatchTouchEvent(u);
        d.recycle(); u.recycle();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        layout();
        System.out.println("spotCard open: cardShown="+a.cad.card.isShown()+" spotLat="+a.cad.spotLat);
        // tap Layers
        fingerTap(a.cad.layersBtn);
        layout();
        Dialog latest=ShadowDialog.getLatestDialog();
        boolean sheet=latest!=null && latest.isShowing();
        System.out.println("after Layers: dialogShowing="+sheet+" layerSheetOpen="+a.layerSheetOpen()+" cardShown="+a.cad.card.isShown()
            +" layersBtnSelected="+(a.cad.layersBtn!=null && a.cad.layersBtn.isSelected()));
        assertTrue("the layers panel opened", sheet || a.layerSheetOpen());
        assertFalse("and the card closed behind it", a.cad.card.isShown());
    }
}
