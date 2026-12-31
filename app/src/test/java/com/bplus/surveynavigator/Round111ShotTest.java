package com.bplus.surveynavigator;

// Survey Navigator - GPLv3-or-later. See LICENSE.
import android.graphics.*;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.*;
import org.junit.*;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertNotNull;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowLooper;

/** Dec 31: a picture of the new Closing gap setting (no limit by default) and of a polyline's card. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round111ShotTest {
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
    private static View find(View v, String text) {
        if (v.getVisibility() != View.VISIBLE) return null;
        if (v instanceof TextView && text.contentEquals(((TextView) v).getText())) return v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            View hit = find(((ViewGroup) v).getChildAt(i), text); if (hit != null) return hit;
        }
        return null;
    }
    private static <T extends View> T findKind(View v, Class<T> type) {
        if (v.getVisibility() != View.VISIBLE) return null;
        if (type.isInstance(v)) return type.cast(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            T hit = findKind(((ViewGroup) v).getChildAt(i), type); if (hit != null) return hit;
        }
        return null;
    }
    private static View clickable(View v) { while (!v.hasOnClickListeners() && v.getParent() instanceof View) v = (View) v.getParent(); return v; }
    private void click(View v) { assertTrue(clickable(v).performClick()); layout(); }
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

    @Test public void theClosingGapSetting() throws Exception {
        click(find(a.getWindow().getDecorView(), "الإعدادات"));
        ScrollView sv=findKind(a.getWindow().getDecorView(), ScrollView.class);
        assertNotNull("the settings list is open", sv);
        ViewGroup content=(ViewGroup)sv.getChildAt(0);
        sv.scrollTo(0, content.getChildAt(1).getTop()); layout();
        assertNotNull("the Closing gap row is there", find(a.getWindow().getDecorView(), "فتحة القفل"));
        assertNotNull("and it defaults to no limit", find(a.getWindow().getDecorView(), "بدون حدود"));
        shot("round111-closing-gap-setting");
    }

    @Test public void aPolylineCardWithItsArea() throws Exception {
        Store.SLine l=new Store.SLine(); l.crs="UTM:38"; l.layer="SVY_Default"; l.closed=false;
        double r=14, cx=553000, cy=2734000; int n=87;
        for (int i=0;i<n;i++) { double t=2*Math.PI*i/n; l.pts.add(new double[]{cx+r*Math.cos(t), cy+r*Math.sin(t)}); }
        l.pts.set(n-1, new double[]{cx+r*Math.cos(-0.27/r), cy+r*Math.sin(-0.27/r)});   // a 27 cm gap
        a.store.lines.add(l); a.afterEdit();
        a.cad.selKind=1; a.cad.selIdx=0; a.cad.refreshCard(); layout();
        shot("round111-polyline-card");
    }
}
