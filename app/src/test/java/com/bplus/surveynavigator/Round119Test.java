package com.bplus.surveynavigator;

// Survey Navigator - GPLv3-or-later. See LICENSE.
import static org.junit.Assert.*;
import android.app.AlertDialog;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.File;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;

/** Dec 31: his report - the layer value does not open the picker on the phone, and a properties list opened once
    then another does not open. Tested with real touch dispatch, as his finger does it. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round119Test {
    private MainActivity a;
    private ActivityController<MainActivity> controller;

    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("lang","en").putString("theme","light").putString("map","sat").commit();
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
    private TextView textIn(View root, String contains) {
        List<TextView> ts=new ArrayList<>(); collect(root, ts);
        for (TextView t : ts) if (t.getText() != null && t.getText().toString().contains(contains)) return t;
        return null;
    }
    /** a real finger: down and up at the centre of the view, dispatched from the window root */
    private void touch(View target) {
        // bring the row into view inside the card's scroll, as his finger would find it
        View p=target;
        while (p != null && !(p.getParent() instanceof android.widget.ScrollView)) p=(View)p.getParent();
        if (p != null && p.getParent() instanceof android.widget.ScrollView) {
            android.widget.ScrollView sv=(android.widget.ScrollView)p.getParent();
            int top=0; View q=target; while (q != null && q != sv) { top += q.getTop(); q=(View)q.getParent(); }
            int h=sv.getHeight(); if (h > 0 && (top < sv.getScrollY() || top + target.getHeight() > sv.getScrollY() + h)) sv.scrollTo(0, Math.max(0, top - h/3));
            layout();
        }
        int[] loc=new int[2]; target.getLocationInWindow(loc);
        int[] cardLoc=new int[2]; a.cad.card.getLocationInWindow(cardLoc);
        float x=loc[0]+target.getWidth()/2f, y=loc[1]+target.getHeight()/2f;
        View root=a.getWindow().getDecorView();
        // inside the card the finger is dispatched from the card itself, as the ScrollView hands it over
        if (isInside(target, a.cad.card)) { root = a.cad.card; x -= cardLoc[0]; y -= cardLoc[1]; }
        long t=SystemClock.uptimeMillis();
        MotionEvent d=MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,x,y,0);
        root.dispatchTouchEvent(d);
        MotionEvent u=MotionEvent.obtain(t,t+60,MotionEvent.ACTION_UP,x,y,0);
        root.dispatchTouchEvent(u);
        d.recycle(); u.recycle();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks(); layout();
    }
    private static boolean isInside(View v, View ancestor) { View p=v; while (p != null) { if (p == ancestor) return true; if (!(p.getParent() instanceof View)) return false; p=(View)p.getParent(); } return false; }

    private Store.SLine hisLine() throws Exception {
        File f=new File(System.getProperty("dxf","/tmp/private/case.dxf"));
        Assume.assumeTrue("his DXF is not on this machine", f.isFile());
        String text=IncomingCad.removeBom(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        Importer.Result r=Importer.parseDxf(text);
        Method m=MainActivity.class.getDeclaredMethod("finishImport", Importer.Result.class, String.class, java.util.Set.class, Crs.class);
        m.setAccessible(true); m.invoke(a, r, "his.dxf", null, Crs.fromKey("UTM:38"));
        layout();
        for (Store.SLine s : a.store.lines) if (s.pts.size() >= 80) return s;
        fail("his polyline imported"); return null;
    }
    private void selectHisLine(Store.SLine l) {
        a.cad.selKind=1; a.cad.selIdx=a.store.lines.indexOf(l); a.cad.refreshCard(); layout();
    }

    @Test public void tappingTheLayerValueWithAFingerOpensThePicker() throws Exception {
        Store.SLine l=hisLine();
        a.store.layers.add(new Store.SLayer("PARCEL"));
        selectHisLine(l);
        TextView layer=textIn(a.cad.card, "SVY_Default");
        assertNotNull("the layer value is on the card", layer);
        touch(layer);
        AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull("a picker opened on a real touch", d);
        assertTrue(d.isShowing());
    }

    @Test public void thePropertiesListsSwitchFromOneToTheOther() throws Exception {
        Store.SLine l=hisLine();
        selectHisLine(l);
        touch(textIn(a.cad.card, "Properties"));
        assertTrue("the properties card opened", a.cad.propsCard);
        touch(textIn(a.cad.card, "Color"));
        assertEquals("the colour list is open", 1, a.cad.propsExpand);
        touch(textIn(a.cad.card, "Linetype"));
        assertEquals("switching to linetype works", 2, a.cad.propsExpand);
        touch(textIn(a.cad.card, "Lineweight"));
        assertEquals("and to lineweight", 3, a.cad.propsExpand);
    }

    @Test public void aCardRefreshOnHisFileIsQuick() throws Exception {
        Store.SLine l=hisLine();
        selectHisLine(l);
        long t0=System.nanoTime();
        for (int i=0;i<5;i++) { a.cad.refreshCard(); }
        long ms=(System.nanoTime()-t0)/1_000_000L;
        assertTrue("five card refreshes on his 87-vertex file took " + ms + " ms", ms < 800);
    }
}
