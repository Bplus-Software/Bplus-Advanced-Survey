package com.bplus.surveynavigator;

// Survey Navigator - GPLv3-or-later. See LICENSE.
import static org.junit.Assert.*;
import android.app.Dialog;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

/** Jan 1: a file saved into a new project must open that project when the import finishes. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
public class Round134Test {
    private MainActivity a; private ActivityController<MainActivity> controller;
    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("lang","en").putString("theme","dark").putString("map","sat").commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get();
        a.store.points.clear(); a.store.lines.clear(); a.store.texts.clear(); layout();
    }
    @After public void tearDown() { if(controller!=null) controller.pause().stop().destroy(); }
    private void layout() {
        View v=a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.EXACTLY));
        v.layout(0,0,1080,2280); ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        Dialog d=ShadowDialog.getLatestDialog();
        if (d!=null && d.isShowing() && d.getWindow()!=null && d.getWindow().getDecorView()!=null) {
            View dv=d.getWindow().getDecorView(); dv.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.AT_MOST));
            dv.layout(0,0,1080,dv.getMeasuredHeight());
        }
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private static void collect(View v, List<View> out) { out.add(v); if (v instanceof ViewGroup) { ViewGroup g=(ViewGroup)v; for(int i=0;i<g.getChildCount();i++) collect(g.getChildAt(i), out); } }
    private View find(String label) {
        List<View> all=new ArrayList<>(); collect(a.getWindow().getDecorView(), all);
        Dialog d=ShadowDialog.getLatestDialog();
        if (d!=null && d.isShowing() && d.getWindow()!=null && d.getWindow().getDecorView()!=null) collect(d.getWindow().getDecorView(), all);
        for (View v : all) {
            boolean m=(v instanceof TextView && label.contentEquals(((TextView)v).getText())) || label.contentEquals(String.valueOf(v.getContentDescription()));
            if (!m) continue;
            View c=v; while (c!=null && !c.hasOnClickListeners()) { if (!(c.getParent() instanceof View)) { c=null; break; } c=(View)c.getParent(); }
            if (c!=null) return c;
        }
        return null;
    }
    private void press(String label) { View v=find(label); assertNotNull(label+" on screen", v); v.performClick(); layout(); }
    private void typeInto(String hintOrEmpty, String text) {
        List<View> all=new ArrayList<>(); Dialog d=ShadowDialog.getLatestDialog();
        if (d!=null && d.getWindow()!=null && d.getWindow().getDecorView()!=null) collect(d.getWindow().getDecorView(), all);
        for (View v : all) if (v instanceof android.widget.EditText) { ((android.widget.EditText) v).setText(text); return; }
        fail("no name field");
    }
    /** A small drawing of our own: a closed four-point wall, a line and a text. */
    private Importer.Result sampleDxf() throws Exception {
        File f=new File(System.getProperty("dxf","/tmp/private/case.dxf"));
        if (f.isFile()) return Importer.parseDxf(IncomingCad.removeBom(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)));
        String dxf = "0\nSECTION\n2\nENTITIES\n"
            + "0\nLWPOLYLINE\n8\nWALL\n90\n4\n70\n1\n10\n0.0\n20\n0.0\n10\n10.0\n20\n0.0\n10\n10.0\n20\n10.0\n10\n0.0\n20\n10.0\n"
            + "0\nLINE\n8\nWALL\n10\n0.0\n20\n0.0\n11\n10.0\n21\n10.0\n"
            + "0\nENDSEC\n0\nEOF\n";
        return Importer.parseDxf(dxf);
    }

    /** A points file saved into a new project opens that project too. */
    @Test public void savingAPointsFileIntoANewProjectOpensIt() throws Exception {
        String before=a.store.currentId();
        java.lang.reflect.Method m=MainActivity.class.getDeclaredMethod("pointsDialog", String.class, String.class);
        m.setAccessible(true);
        m.invoke(a, "1,529000.000,2364900.000,10.5\n2,529010.000,2364910.000,11.2\n3,529020.000,2364920.000,12.0\n", "pts.csv");
        layout();
        press("Import 3 points");                        // the column mapping confirms first
        layout();
        assertNotNull("the destination sheet opened", find("Save to a new project"));
        press("Save to a new project");
        typeInto("", "Points project");
        press("Save project");
        layout();
        for (int i = 0; i < 60 && before.equals(a.store.currentId()); i++) { try { Thread.sleep(50); } catch (InterruptedException ignored) { } layout(); }
        assertNotEquals("a new project was created from the points file", before, a.store.currentId());
        assertEquals("with its three points", 3, a.store.points.size());
    }

    /** A drawing handed over from another app (Open with) saved into a new project opens that project. */
    @Test public void aFileOpenedFromAnotherAppOpensItsNewProject() throws Exception {
        String before=a.store.currentId();
        String dxf="0\nSECTION\n2\nENTITIES\n0\nLINE\n8\nWALL\n10\n0.0\n20\n0.0\n11\n10.0\n21\n10.0\n0\nENDSEC\n0\nEOF\n";
        // the exact function the file-manager handoff calls once it has the file's bytes
        java.lang.reflect.Method m=MainActivity.class.getDeclaredMethod("openedFromOutside", byte[].class, String.class, String.class);
        m.setAccessible(true); m.invoke(a, dxf.getBytes(StandardCharsets.UTF_8), "incoming.dxf", before);
        layout();
        assertNotNull("the file's destination sheet opened", find("Save to a new project"));
        press("Save to a new project");
        press("Next");
        layout();
        if (find("Import") != null) press("Import"); else if (find("Next") != null) press("Next");
        layout();
        press("Save project");
        layout();
        for (int i = 0; i < 60 && before.equals(a.store.currentId()); i++) { try { Thread.sleep(50); } catch (InterruptedException ignored) { } layout(); }
        assertNotEquals("the file opened its own new project", before, a.store.currentId());
        assertTrue("with the file's geometry", a.store.lines.size() > 0);
    }

    /** A KMZ saved into a new project opens that project. */
    @Test public void aKmzSavedIntoANewProjectOpensIt() throws Exception {
        String before=a.store.currentId();
        Importer.Result geo=new Importer.Result(); geo.geographic=true;
        Importer.Pt p1=new Importer.Pt("1", 39.1925, 21.4858, 0); p1.layer="POINTS";
        Importer.Pt p2=new Importer.Pt("2", 39.2025, 21.4958, 0); p2.layer="POINTS";
        geo.points.add(p1); geo.points.add(p2);
        java.lang.reflect.Method m=MainActivity.class.getDeclaredMethod("geographicOpenSheet", String.class, Importer.Result.class, String.class, boolean.class);
        m.setAccessible(true); m.invoke(a, "sample.kmz", geo, before, true);
        layout();
        assertNotNull("the KMZ sheet opened", find("Save to a new project"));
        press("Save to a new project");
        typeInto("", "KMZ project");
        press("Save project");
        layout();
        for (int i = 0; i < 60 && before.equals(a.store.currentId()); i++) { try { Thread.sleep(50); } catch (InterruptedException ignored) { } layout(); }
        assertNotEquals("the KMZ opened its own new project", before, a.store.currentId());
        assertEquals("with its two points", 2, a.store.points.size());
    }

    @Test public void savingADrawingIntoANewProjectOpensIt() throws Exception {
        Importer.Result r=sampleDxf();
        String before=a.store.currentId();
        java.lang.reflect.Method m=MainActivity.class.getDeclaredMethod("dxfDestinationSheet", Importer.Result.class, String.class, String.class, String.class);
        m.setAccessible(true); m.invoke(a, r, "sample.dxf", "9 KB", before); layout();
        press("Save to a new project");
        press("Next");                                  // drawing settings
        layout();
        // layer picker: take every layer
        if (find("Import") != null) press("Import"); else if (find("Next") != null) press("Next");
        layout();
        if (find("Save project") == null) { layout(); }
        press("Save project");
        layout();
        // the save runs on a worker thread and then opens the project on the UI thread
        for (int i = 0; i < 60 && before.equals(a.store.currentId()); i++) { try { Thread.sleep(50); } catch (InterruptedException ignored) { } layout(); }
        assertNotEquals("a new project was created", before, a.store.currentId());
        assertTrue("the new project has the drawing", a.store.lines.size() > 0);
        assertTrue("the map is the screen in front", a.map.isShown());
    }
}
