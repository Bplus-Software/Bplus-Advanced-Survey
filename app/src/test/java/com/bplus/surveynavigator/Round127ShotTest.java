package com.bplus.surveynavigator;

// Survey Navigator - GPLv3-or-later. See LICENSE.
import android.graphics.*;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;

/** Dec 31: Settings with the new chevron icons, Advanced open, and the point card's one button row. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round127ShotTest {
    private MainActivity a;
    private ActivityController<MainActivity> controller;

    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("lang","en").putString("theme","dark").putString("map","sat").commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get();
        layout();
    }
    @After public void tearDown() { if(controller!=null) controller.pause().stop().destroy(); }
    private void layout() {
        View v=a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.EXACTLY));
        v.layout(0,0,1080,2280);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private static void collect(View v, List<View> out) {
        out.add(v);
        if (v instanceof ViewGroup) { ViewGroup g=(ViewGroup)v; for(int i=0;i<g.getChildCount();i++) collect(g.getChildAt(i), out); }
    }
    private void click(String label) {
        List<View> all=new ArrayList<>(); collect(a.getWindow().getDecorView(), all);
        for (View v : all) {
            boolean match = (v instanceof TextView && label.contentEquals(((TextView)v).getText()))
                    || label.contentEquals(String.valueOf(v.getContentDescription()));
            if (!match || !v.isShown()) continue;
            View c=v; while (c != null && !c.hasOnClickListeners()) { if (!(c.getParent() instanceof View)) { c=null; break; } c=(View)c.getParent(); }
            if (c != null) { c.performClick(); layout(); return; }
        }
        fail(label + " not found");
    }
    private void scrollToEnd() {
        List<View> all=new ArrayList<>(); collect(a.getWindow().getDecorView(), all);
        for (View v : all) if (v instanceof android.widget.ScrollView && v.isShown()) {
            android.widget.ScrollView sv=(android.widget.ScrollView)v;
            View c=sv.getChildAt(0); sv.scrollTo(0, Math.max(0, c.getHeight()-sv.getHeight())); layout(); return;
        }
    }

    private void shot(String name) throws Exception {
        layout();
        View v=a.getWindow().getDecorView();
        Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        File dir=new File(System.getProperty("shots","/tmp/shots")); dir.mkdirs();
        try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))) { b.compress(Bitmap.CompressFormat.PNG,100,out); }
        b.recycle();
    }

    @Test public void settingsChevronsAndAdvanced() throws Exception {
        click("Settings");
        shot("round127-settings");
        click("Advanced");
        scrollToEnd();
        shot("round127-advanced-open");
    }

    @Test public void settingsSectionChildren() throws Exception {
        click("Settings");
        click("App");
        shot("round127-settings-app-open");
        click("App");
        click("Map and surveying");
        shot("round127-settings-map-open");
    }

    @Test public void everySectionOpen() throws Exception {
        click("Settings");
        for (String s : new String[]{"App", "Map and surveying", "Editing", "Number display"}) {
            click(s);
            shot("round127-sec-" + s.toLowerCase().replace(' ', '-'));
            click(s);
        }
    }

    @Test public void settingsBottomWithUpdatesAndAbout() throws Exception {
        click("Settings");
        scrollToEnd();
        shot("round127-settings-bottom");
    }

    @Test public void arabicSettingsSections() throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().putString("lang","ar").apply();
        controller.pause().stop().destroy();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get(); layout();
        click("الإعدادات");
        shot("round127-settings-ar");
        click("متقدم");
        scrollToEnd();
        shot("round127-advanced-open-ar");
    }

    @Test public void thePointCardButtonRow() throws Exception {
        Store.SPoint p=new Store.SPoint(); p.name="56"; p.e=529057.486; p.n=2364905.999; p.z=50.833; p.hasZ=true; p.crs="UTM:38";
        // a location fix so the card shows its distance and bearing, as on his phone
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().putBoolean("follow", true).apply();
        android.location.Location loc=new android.location.Location("gps");
        double[] ll=Crs.fromKey("UTM:38").toLatLon(529057.486, 2364905.999-20030);
        loc.setLatitude(ll[0]); loc.setLongitude(ll[1]); loc.setTime(System.currentTimeMillis());
        org.robolectric.Shadows.shadowOf((android.location.LocationManager)RuntimeEnvironment.getApplication().getSystemService(android.content.Context.LOCATION_SERVICE)).setLastKnownLocation("gps", loc);
        // a live fix in the activity itself, so the card's distance and bearing line is on the picture
        try { java.lang.reflect.Field lf = MainActivity.class.getDeclaredField("loc"); lf.setAccessible(true); lf.set(a, loc); } catch (Exception e) { fail("loc field: " + e); }
        a.store.points.add(p); a.afterEdit(); a.selected=0; a.updateSelCard(); layout();
        assertNotNull("the point card is up", a.selCard);
        shot("round127-point-card");
    }
}
