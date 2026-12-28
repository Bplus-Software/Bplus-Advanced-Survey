// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.app.Dialog;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

/** Device feedback Dec 9 (panel/mode overhaul): Box opens NO panel; a selection in Box shows the action bar at once;
    switching modes closes the previous tool's panel; tool panels never stack; tapping Measure while measuring exits;
    the bar highlight always matches the real mode; the layer color row is real swatches, never text chips. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
public class ModePanelTest {
    private MainActivity a; private Store s;
    private void setup() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        File[] old = new File(c.getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").putString("map", "street").commit();
        a = Robolectric.buildActivity(MainActivity.class).setup().get(); s = a.store;
        s.lines.clear(); s.points.clear(); s.texts.clear(); s.inserts.clear(); s.blocks.clear();
        View v = a.getWindow().getDecorView(); v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1080, 2280);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private void twoLines() {
        Store.SLine l1 = new Store.SLine(); l1.crs = s.crsKey(); l1.layer = "DRAW"; l1.kind = ""; l1.pts.add(new double[]{553000, 2734000}); l1.pts.add(new double[]{553020, 2734020}); s.lines.add(l1);
        Store.SLine l2 = new Store.SLine(); l2.crs = s.crsKey(); l2.layer = "DRAW"; l2.kind = ""; l2.pts.add(new double[]{553040, 2734040}); l2.pts.add(new double[]{553060, 2734060}); s.lines.add(l2);
    }
    private boolean cellOn(int idx) { View cell = a.cad.bar.getChildAt(idx); return ((Icon) ((ViewGroup) cell).getChildAt(0)).color() == a.ui.onPrimary; }
    private TextView findText(View root, String txt) {
        if (root instanceof TextView && ((TextView) root).getText().toString().contains(txt)) return (TextView) root;
        if (root instanceof ViewGroup) { ViewGroup g = (ViewGroup) root; for (int i = 0; i < g.getChildCount(); i++) { TextView f = findText(g.getChildAt(i), txt); if (f != null) return f; } }
        return null;
    }
    private View findCell(View root, String caption) {
        if (caption.equals(root.getContentDescription())) return root;
        if (root instanceof ViewGroup) { ViewGroup g = (ViewGroup) root; for (int i = 0; i < g.getChildCount(); i++) { View f = findCell(g.getChildAt(i), caption); if (f != null) return f; } }
        return null;
    }

    @Test public void barHasFiveCellsAndNoBox() {
        setup();
        assertEquals("bar cells: Select, Draw, Edit, Measure, Layers - Box merged into Select (approved Dec 10)", 5, a.cad.bar.getChildCount());
        assertNotNull(findText(a.cad.bar, "Select"));
        assertNull("no Box cell anywhere in the bar", findText(a.cad.bar, "Box"));
        assertEquals("Select opens NO card", View.GONE, a.cad.card.getVisibility());
        assertFalse("no tool dropdown either", a.cad.hasFloatRow());
    }

    @Test public void selectionShowsActionBarImmediately() {
        setup(); twoLines();
        a.cad.setMode(CadUi.SELECT);
        a.cad.selSet.add(0); a.cad.selSet.add(1); a.cad.refreshCard();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(CadUi.SELECT, a.cad.mode);
        assertEquals("selection shows its action bar at once", View.VISIBLE, a.cad.card.getVisibility());
        assertNotNull(findText(a.cad.card, "selected"));
        assertNull("never the stray Total length panel", findText(a.cad.card, "Total length"));
    }

    @Test public void switchingFromMeasureToSelectClosesThePanel() {
        setup();
        a.cad.setMeasureKind(0);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(View.VISIBLE, a.cad.card.getVisibility());   // the measure card
        a.cad.setMode(CadUi.SELECT);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals("no stale panel after leaving Measure", View.GONE, a.cad.card.getVisibility());
    }

    @Test public void measureTapWhileMeasuringExits() {
        setup();
        a.cad.setMeasureKind(1);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(CadUi.MEASURE, a.cad.mode);
        a.cad.measureRowToggle();   // a second tap on Measure: exit, never a second selector over the card
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(CadUi.SELECT, a.cad.mode);
        assertFalse(a.cad.hasFloatRow());
        assertEquals(View.GONE, a.cad.card.getVisibility());
    }

    @Test public void toolPanelNeverStacksOverMeasureCard() {
        setup();
        a.cad.setMeasureKind(0);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        a.cad.drawSheet();   // opening Draw leaves Measure first: one panel only
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(CadUi.SELECT, a.cad.mode);
        assertNotNull(a.cad.drawRow);
        assertEquals("the measure card is closed", View.GONE, a.cad.card.getVisibility());
    }

    @Test public void highlightMatchesTheRealMode() {
        setup();   // bar cells: 0 Select, 1 Draw, 2 Edit, 3 Measure, 4 Layers (Box merged, approved Dec 10)
        a.cad.setMode(CadUi.SELECT);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertTrue(cellOn(0)); assertFalse(cellOn(1)); assertFalse(cellOn(3));
        a.cad.setMeasureKind(0);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertTrue("Measure lit while measuring", cellOn(3));
        assertFalse("Select is NOT lit while measuring (device feedback Dec 9)", cellOn(0));
        a.cad.setMode(CadUi.SELECT); a.cad.drawSheet();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertTrue("Draw lit while its grid is open", cellOn(1));
        a.cad.hideDrawRow(); a.cad.editRowToggle();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertTrue("Edit lit while its grid is open", cellOn(2));
    }

    @Test public void measureIsActiveForShapeSelectionsAndListsEachShape() {
        setup(); twoLines();
        a.cad.setMode(CadUi.SELECT);
        a.cad.selSet.add(0); a.cad.selSet.add(1); a.cad.refreshCard();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        View m = findCell(a.cad.card, "Measure");
        assertNotNull(m); assertEquals("Measure active when shapes are selected", 1f, m.getAlpha(), 0.001);
        m.performClick();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        Dialog d = ShadowDialog.getLatestDialog();
        assertNotNull(d);
        assertNotNull("one row per shape, in selection order", findText(d.getWindow().getDecorView(), "Shape 1"));
        assertNotNull(findText(d.getWindow().getDecorView(), "Shape 2"));
        assertNotNull(findText(d.getWindow().getDecorView(), "Total"));
    }

    @Test public void measureStaysOffForPointOnlySelections() {
        setup();
        Store.SPoint p = new Store.SPoint(); p.name = "P1"; p.crs = s.crsKey(); p.e = 553100; p.n = 2734100; s.points.add(p);
        a.cad.setMode(CadUi.SELECT);
        a.cad.selPts.add(0); a.cad.refreshCard();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        View m = findCell(a.cad.card, "Measure");
        assertNotNull(m); assertEquals("Measure greyed for points only (confirmed by the user Dec 9)", 0.45f, m.getAlpha(), 0.001);
    }

    @Test public void layerColorRowIsRealSwatchesNotText() {
        setup();
        View wrap = a.cad.layerColorRow("DRAW", "DRAW", new Dialog[1]);
        LinearLayout grid = (LinearLayout) wrap;
        assertNull("no ACI text chips anywhere", findText(grid, "ACI"));
        int frames = 0; boolean auto = false;
        for (int r = 0; r < grid.getChildCount(); r++) {
            LinearLayout row = (LinearLayout) grid.getChildAt(r);
            for (int i = 0; i < row.getChildCount(); i++) {
                View ch = row.getChildAt(i);
                if (ch instanceof android.widget.FrameLayout) frames++;
                if ("Auto".equals(ch.getContentDescription())) auto = true;
            }
        }
        assertTrue("the Auto tile leads", auto);
        assertEquals("one oval swatch per palette color", CadUi.SWATCH_COUNT, frames);
    }
}
