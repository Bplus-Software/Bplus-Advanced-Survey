package com.bplus.surveynavigator;

// Survey Navigator - GPLv3-or-later. See LICENSE.
import static org.junit.Assert.*;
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
import org.robolectric.shadows.ShadowLooper;

/** Dec 31: Settings regrouped - no «General», no top-level Updates or About, every section a closed heading with a
    chevron, and «Advanced» and «Number display» open like any other section. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
public class Round129Test {
    private MainActivity a;
    private ActivityController<MainActivity> controller;

    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("lang","en").putString("theme","dark").putString("map","sat").commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get();
        layout(); press("Settings");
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
    private static void tag(View v, String t, List<View> out) {
        if (t.equals(String.valueOf(v.getTag()))) out.add(v);
        if (v instanceof ViewGroup) { ViewGroup g=(ViewGroup)v; for(int i=0;i<g.getChildCount();i++) tag(g.getChildAt(i), t, out); }
    }
    private List<View> heads() { List<View> o=new ArrayList<>(); tag(a.getWindow().getDecorView(),"sec-head",o); return o; }
    private List<View> bodies() { List<View> o=new ArrayList<>(); tag(a.getWindow().getDecorView(),"sec-body",o); return o; }
    private View head(String title) {
        for (View h : heads()) if (title.equals(String.valueOf(h.getContentDescription()))) return h;
        return null;
    }
    private void press(String label) {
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
    private boolean shown(String text) {
        List<View> all=new ArrayList<>(); collect(a.getWindow().getDecorView(), all);
        for (View v : all) if (v instanceof TextView && text.contentEquals(((TextView)v).getText())) return v.isShown();
        return false;
    }
    private boolean insideBody(View target) {
        for (View b : bodies()) { List<View> in=new ArrayList<>(); collect(b, in); if (in.contains(target)) return true; }
        return false;
    }

    @Test public void theSectionsAndTheirNames() {
        List<String> names=new ArrayList<>();
        for (View h : heads()) names.add(String.valueOf(h.getContentDescription()));
        assertTrue("App: " + names, names.contains("App"));
        assertTrue("map: " + names, names.contains("Map and surveying"));
        assertTrue("editing: " + names, names.contains("Editing"));
        assertTrue("numbers: " + names, names.contains("Number display"));
        assertTrue("marker: " + names, names.contains("Point marker"));
        assertTrue("labels: " + names, names.contains("Map labels"));
        assertTrue("geoid: " + names, names.contains("Elevation and geoid"));
        assertTrue("advanced: " + names, names.contains("Advanced"));
        assertFalse("no General section any more: " + names, names.contains("General"));
        assertFalse("Updates is a plain top-level row, not a section: " + names, names.contains("Check for updates"));
        assertFalse("About is a plain top-level row, not a section: " + names, names.contains("About"));
    }

    @Test public void everySectionStartsClosedWithAChevron() {
        List<View> hs=heads(), bs=bodies();
        assertEquals("one body per heading", hs.size(), bs.size());
        for (int i = 0; i < hs.size(); i++) {
            String n=String.valueOf(hs.get(i).getContentDescription());
            assertEquals(n+" starts closed", View.GONE, bs.get(i).getVisibility());
            View chev=((ViewGroup)hs.get(i)).getChildAt(((ViewGroup)hs.get(i)).getChildCount()-1);
            assertEquals(n+" points sideways while closed", 0f, chev.getRotation(), 0.01f);
        }
    }

    @Test public void advancedOpensItsRows() {
        assertFalse(shown("Custom system (Transverse Mercator)"));
        press("Advanced");
        assertTrue("Advanced shows its rows", shown("Custom system (Transverse Mercator)"));
        assertTrue(shown("Clear this project"));
        View chev=((ViewGroup)head("Advanced")).getChildAt(((ViewGroup)head("Advanced")).getChildCount()-1);
        assertTrue("the chevron turned down", Math.abs(chev.getRotation()-90f) < 0.01f || chev.getRotation() > 45f);
        press("Advanced");
        assertFalse("and closes again", shown("Custom system (Transverse Mercator)"));
    }

    @Test public void numberDisplayOpensAndCloses() {
        assertFalse(shown("Coordinate decimal places"));
        press("Number display");
        assertTrue(shown("Coordinate decimal places"));
        assertTrue(shown("Elevation decimal places"));
        press("Number display");
        assertFalse(shown("Coordinate decimal places"));
    }

    @Test public void updatesAndAboutAreMainTopLevelItems() {
        assertTrue("Check for updates is on the screen without opening anything", shown("Check for updates"));
        assertTrue("About is on the screen without opening anything", shown("About"));
        List<View> all=new ArrayList<>(); collect(a.getWindow().getDecorView(), all);
        View about=null; for (View v : all) if (v instanceof TextView && "About".contentEquals(((TextView)v).getText())) about=v;
        assertNotNull(about);
        assertFalse("About is not tucked inside a section", insideBody(about));
    }

    @Test public void arabicKeepsTheSameSections() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().putString("lang","ar").apply();
        controller.pause().stop().destroy();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get();
        layout(); press("الإعدادات");
        List<String> names=new ArrayList<>();
        for (View h : heads()) names.add(String.valueOf(h.getContentDescription()));
        assertTrue("arabic headings: " + names, names.contains("التطبيق"));
        assertTrue("arabic map: " + names, names.contains("الخريطة والمساحة"));
        assertTrue("arabic advanced: " + names, names.contains("متقدم"));
        assertFalse("no عام: " + names, names.contains("عام"));
    }
}
