package com.bplus.surveynavigator;

import android.content.SharedPreferences;
import android.graphics.*;
import android.view.View;
import android.view.ViewGroup;
import java.io.*;
import java.lang.reflect.Field;
import java.util.List;
import org.junit.*;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import static org.junit.Assert.*;

/** Dec 30: a point can show its code alone, and the old «hide labels» is now «Point only» (marker stays, no text). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round105Test {
    private MainActivity a;
    private ActivityController<MainActivity> controller;

    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("lang","en").putString("theme","dark").putString("map","nomap").commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get();
        layout();
    }
    @After public void tearDown() { if(controller!=null) controller.pause().stop().destroy(); }
    private void layout() {
        View v=a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.EXACTLY));
        v.layout(0,0,1080,2280);
    }
    private Store.SPoint point() {
        Store.SPoint p=new Store.SPoint(); p.name="A12"; p.code="P-7"; p.crs="UTM:38"; p.e=553000; p.n=2734000; return p;
    }

    @Test public void codeOnlyShowsTheCodeAlone() {
        Store.SPoint p=point();
        assertEquals("only the code", java.util.Collections.singletonList("P-7"), ElementLabelChoices.Point.CODE.parts(p, a.store.prefs));
        assertEquals("the name only", java.util.Collections.singletonList("A12"), ElementLabelChoices.Point.NAME.parts(p, a.store.prefs));
    }

    @Test public void pointOnlyKeepsTheMarkerAndDropsTheText() {
        assertTrue("«Point only» still draws the point", ElementLabelChoices.Point.HIDE.pointsVisible());
        assertFalse("but no text", ElementLabelChoices.Point.HIDE.labelsVisible());
        assertTrue("«Point only» has no label parts", ElementLabelChoices.Point.HIDE.parts(point(), a.store.prefs).isEmpty());
        assertFalse("«Hide points completely» removes the marker too", ElementLabelChoices.Point.HIDE_POINTS.pointsVisible());
        assertEquals("the two choices say what they do", "Point only", ElementLabelChoices.Point.HIDE.title(a.ui));
        assertEquals("Hide points completely", ElementLabelChoices.Point.HIDE_POINTS.title(a.ui));
        assertEquals("Code only", ElementLabelChoices.Point.CODE.title(a.ui));
    }

    /** The points menu really lists the new choice, and the picture of it. */
    @Test public void thePointsMenuListsCodeOnly() throws Exception {
        java.lang.reflect.Method opts=ElementLabelMenu.class.getDeclaredMethod("options", ElementLabelChoices.Group.class); opts.setAccessible(true);
        java.lang.reflect.Method title=ElementLabelMenu.class.getDeclaredMethod("optionTitle", ElementLabelChoices.Group.class, Enum.class); title.setAccessible(true);
        Enum<?>[] list=(Enum<?>[])opts.invoke(a.elementLabelMenu, ElementLabelChoices.Group.POINTS);
        StringBuilder titles=new StringBuilder();
        for (Enum<?> o : list) titles.append(title.invoke(a.elementLabelMenu, ElementLabelChoices.Group.POINTS, o)).append(" | ");
        System.out.println("POINT OPTIONS: "+titles);
        assertTrue("the menu offers Code only", titles.toString().contains("Code only"));
        assertTrue("the menu offers Point only", titles.toString().contains("Point only"));
        assertTrue("and still the full hide", titles.toString().contains("Hide points completely"));
        // the picture: open the menu, then its Points list
        a.elementLabelMenu.open(a.map, a.cad.bar);
        View points=(View)a.getWindow().getDecorView().findViewWithTag("element-group-POINTS");
        if (points != null) { points.performClick(); layout(); }
        Field f=ElementLabelMenu.class.getDeclaredField("popup"); f.setAccessible(true);
        Object popup=f.get(a.elementLabelMenu);
        assertNotNull("the labels menu opened", popup);
        View content=(View)popup.getClass().getMethod("getContentView").invoke(popup);
        assertNotNull(content);
        StringBuilder all=new StringBuilder();
        collect(content, all);
        System.out.println("LABELS MENU: "+all);
        // the Points list itself, which is where the new choice lives
        Field sf=ElementLabelMenu.class.getDeclaredField("submenu"); sf.setAccessible(true);
        Object sub=sf.get(a.elementLabelMenu);
        if (sub != null) {
            View subContent=(View)sub.getClass().getMethod("getContentView").invoke(sub);
            View plist=subContent.findViewWithTag("element-submenu-POINTS");
            if (plist == null) plist = subContent;
            StringBuilder sb=new StringBuilder(); collect(plist, sb);
            System.out.println("POINTS LIST: "+sb);
            plist.measure(View.MeasureSpec.makeMeasureSpec(720,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
            plist.layout(0,0,plist.getMeasuredWidth(),plist.getMeasuredHeight());
            Bitmap lb=Bitmap.createBitmap(Math.max(1,plist.getMeasuredWidth()), Math.max(1,plist.getMeasuredHeight()), Bitmap.Config.ARGB_8888);
            lb.eraseColor(0xFF182530);
            plist.draw(new Canvas(lb));
            File ld=new File(System.getProperty("shots","/tmp/shots")); ld.mkdirs();
            try(FileOutputStream out=new FileOutputStream(new File(ld,"round105-points-list.png"))) { lb.compress(Bitmap.CompressFormat.PNG,100,out); }
            lb.recycle();
            content = plist;
        }
        content.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        content.layout(0,0,content.getMeasuredWidth(),content.getMeasuredHeight());
        Bitmap b=Bitmap.createBitmap(Math.max(1,content.getMeasuredWidth()), Math.max(1,content.getMeasuredHeight()), Bitmap.Config.ARGB_8888);
        b.eraseColor(0xFF12171C);
        content.draw(new Canvas(b));
        File dir=new File(System.getProperty("shots","/tmp/shots")); dir.mkdirs();
        try(FileOutputStream out=new FileOutputStream(new File(dir,"round105-labels-menu.png"))) { b.compress(Bitmap.CompressFormat.PNG,100,out); }
        b.recycle();
    }
    private static void collect(View v, StringBuilder sb) {
        if (v instanceof android.widget.TextView) sb.append(((android.widget.TextView)v).getText()).append(" | ");
        if (v instanceof ViewGroup) for (int i=0;i<((ViewGroup)v).getChildCount();i++) collect(((ViewGroup)v).getChildAt(i), sb);
    }
}
