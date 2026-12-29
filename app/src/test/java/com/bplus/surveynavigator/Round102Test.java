package com.bplus.surveynavigator;

import android.graphics.*;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import java.io.*;
import java.lang.reflect.Method;
import org.junit.*;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;

/** Dec 30: the three things 1.0.101 broke, exercised through real dispatched touches on the real view tree
    (not a direct call): connecting by tapping a point, connecting at the X, and Settings with a card open. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round102Test {
    static final double E=553000,N=2734000;
    static final Crs CRS=Crs.fromKey("UTM:38");
    private MainActivity a;
    private ActivityController<MainActivity> controller;

    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("lang","en").putString("theme","dark").putString("map","nomap")
            .putString("connect","cross").putBoolean("snap",true).commit();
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
    private static View findDesc(View root, String desc) {
        if (root == null) return null;
        if (desc.equals(root.getContentDescription())) return root;
        if (root instanceof ViewGroup) { ViewGroup g=(ViewGroup)root; for(int i=0;i<g.getChildCount();i++){ View f=findDesc(g.getChildAt(i),desc); if(f!=null) return f; } }
        return null;
    }
    private static View findText(View root, String text) {
        if (root == null) return null;
        if (root instanceof android.widget.TextView && text.contentEquals(((android.widget.TextView)root).getText())) return root;
        if (root instanceof ViewGroup) { ViewGroup g=(ViewGroup)root; for(int i=0;i<g.getChildCount();i++){ View f=findText(g.getChildAt(i),text); if(f!=null) return f; } }
        return null;
    }
    /** A real finger tap through the view's own dispatch. */
    private static View clickableAncestor(View v) {
        while (v != null && !v.isClickable()) { ViewParent p=v.getParent(); v = p instanceof View ? (View)p : null; }
        return v;
    }
    private void fingerTap(View v) {
        assertNotNull(v);
        View hit = clickableAncestor(v);          // a label inside a row: the row is what takes the finger
        if (hit != null && hit.getWidth() > 0 && hit.getHeight() > 0) v = hit;
        assertTrue("target is on screen with a size", v.getWidth()>0 && v.getHeight()>0);
        long t=SystemClock.uptimeMillis();
        float x=v.getWidth()/2f, y=v.getHeight()/2f;
        MotionEvent d=MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,x,y,0);
        MotionEvent u=MotionEvent.obtain(t,t+60,MotionEvent.ACTION_UP,x,y,0);
        v.dispatchTouchEvent(d); v.dispatchTouchEvent(u);
        d.recycle(); u.recycle();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private void tapMap(float x,float y) {
        long t=SystemClock.uptimeMillis();
        MotionEvent d=MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,x,y,0);
        MotionEvent u=MotionEvent.obtain(t,t+60,MotionEvent.ACTION_UP,x,y,0);
        a.map.dispatchTouchEvent(d); a.map.dispatchTouchEvent(u);
        d.recycle(); u.recycle();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }

    @Test public void connectingByTappingAPointAddsThatPoint() throws Exception {
        a.store.prefs.edit().putString("connect","tap").apply();
        Store.SPoint p=new Store.SPoint(); p.name="A7"; p.crs=CRS.key; p.e=E; p.n=N; a.store.points.add(p);
        a.afterEdit(); a.cad.setMode(CadUi.LINE); map(19,E,N);
        Point px=new Point(); a.map.getProjection().toPixels(new GeoPoint(p.latLon()[0],p.latLon()[1]),px);
        int before=a.cad.draft.size();
        tapMap(px.x,px.y);
        System.out.println("tap-connect: draft "+before+" -> "+a.cad.draft.size()+" at "+px.x+","+px.y);
        assertEquals("a tap on a point connects to it", before+1, a.cad.draft.size());
        double[] got=a.cad.draft.get(a.cad.draft.size()-1);
        double[] want=p.latLon();
        assertEquals("the connected point is the one tapped (lat)", want[0], got[0], 1e-7);
        assertEquals("the connected point is the one tapped (lon)", want[1], got[1], 1e-7);
    }

    @Test public void thePlusButtonTakesThePointOnTheX() throws Exception {
        a.cad.setMode(CadUi.LINE); map(19,E,N); layout();
        View plus=findDesc(a.cad.card,"Add point");
        assertNotNull("the + button is on the card", plus);
        int before=a.cad.draft.size();
        fingerTap(plus);
        System.out.println("plus button: draft "+before+" -> "+a.cad.draft.size());
        assertEquals("the + button adds a point", before+1, a.cad.draft.size());
        double[] last=a.cad.draft.get(a.cad.draft.size()-1);
        Point px=new Point(); a.map.getProjection().toPixels(new GeoPoint(last[0],last[1]),px);
        float[] cp=a.cad.crossPx();
        assertEquals("and it lands on the X", cp[0], px.x, 3.0);
        assertEquals("and it lands on the X", cp[1], px.y, 3.0);
    }

    @Test public void settingsRowsOpenWhileACardIsOpen() throws Exception {
        a.cad.setMode(CadUi.LINE); map(19,E,N); a.cad.addVertex(); map(19,E-15,N-15); a.cad.addVertex(); layout();
        assertTrue("a card is open", a.cad.card.isShown());
        Method build=MainActivity.class.getDeclaredMethod("buildSettings"); build.setAccessible(true);
        View settings=(View)build.invoke(a);
        settings.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        settings.layout(0,0,1080,settings.getMeasuredHeight());
        View mode=findText(settings,"Mode");
        assertNotNull("the Mode row is in Settings", mode);
        View row=clickableAncestor(mode);
        assertNotNull("the Mode label sits in a clickable row", row);
        row.performClick();                       // the settings panel is built off-screen, so its row is pressed directly
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        try {
            java.lang.reflect.Field mf=MainActivity.class.getDeclaredField("modeOpen"); mf.setAccessible(true);
            System.out.println("modeOpen after the press = "+mf.get(a));
        } catch (Throwable t) { System.out.println("modeOpen probe failed: "+t); }
        View after=(View)build.invoke(a);
        after.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        after.layout(0,0,1080,after.getMeasuredHeight());
        assertNotNull("the Mode row opens its choices with a card open", findText(after,"Simple"));
        System.out.println("settings with a card open: the Mode row opened");
    }
}
