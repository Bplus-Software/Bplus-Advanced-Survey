// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import java.io.File;
import java.io.FileOutputStream;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
public class R30Test {
    private MainActivity a;
    private Store.SLine line;

    @Before public void setup() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        File[] files = new File(c.getFilesDir(), "projects").listFiles();
        if (files != null) for (File f : files) f.delete();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "dark").putString("map", "street").commit();
        a = Robolectric.buildActivity(MainActivity.class).setup().get();
        a.store.lines.clear(); a.store.points.clear(); a.store.texts.clear(); a.store.inserts.clear();
        line = new Store.SLine(); line.layer = "DRAW"; line.crs = a.store.crsKey();
        line.pts.add(new double[]{553000, 2734000}); line.pts.add(new double[]{553020, 2734020});
        a.store.lines.add(line);
        layoutMap();
    }
    private void idle() { ShadowLooper.runUiThreadTasksIncludingDelayedTasks(); }
    private void layoutMap() {
        for (int k = 0; k < 2; k++) { layout(a.getWindow().getDecorView(), a.ui.dp(360), a.ui.dp(760)); idle(); }
    }
    private static void layout(View v, int w, int h) {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, h > 0 ? View.MeasureSpec.EXACTLY : View.MeasureSpec.UNSPECIFIED));
        v.layout(0, 0, v.getMeasuredWidth(), v.getMeasuredHeight());
    }
    private static View find(View v, String by) {
        if (by.contentEquals(v.getContentDescription() == null ? "" : v.getContentDescription()) ||
                (v instanceof TextView && by.contentEquals(((TextView) v).getText()))) return v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            View hit = find(((ViewGroup) v).getChildAt(i), by); if (hit != null) return hit;
        }
        return null;
    }
    private void selectWithSelection() {
        a.cad.setMode(CadUi.SELECT);   // Box merged into Select (approved Dec 10): this is the selection state a toolbar menu can meet
        a.cad.selSet.add(0);
        a.cad.refreshCard();
    }
    private void assertCardHiddenSelectionKept() {
        assertEquals(CadUi.SELECT, a.cad.mode);
        assertEquals(java.util.Collections.singletonList(0), a.cad.selSet);
        assertEquals(View.GONE, a.cad.card.getVisibility());
        assertNull("Select is not lit while another panel is open", a.cad.bar.getChildAt(0).getBackground());
    }
    @Test public void toolbarMenusHideSelectionCardUntilDismissed() {
        for (View button : new View[]{a.cad.drawBtn, a.cad.editBtn, a.cad.measBtn}) {
            selectWithSelection(); button.performClick(); idle();
            assertCardHiddenSelectionKept(); assertNotNull(a.cad.toolPopup);
            assertNotNull(button.getBackground());
            a.cad.toolPopup.dismiss(); idle();
            assertEquals(View.VISIBLE, a.cad.card.getVisibility());
            a.cad.clearSel();
        }
    }
    @Test public void toolbarLayersKeepsSelectionThroughLayerDetails() {
        selectWithSelection(); a.cad.bar.getChildAt(4).performClick(); idle();   // Layers is cell 4 in the 5-cell bar (Box merged, Dec 10)
        assertCardHiddenSelectionKept();
        View heading = find(a.openSheet.getWindow().getDecorView(), "DRAW"); assertNotNull(heading);
        ((View) heading.getParent()).performClick(); idle();
        assertCardHiddenSelectionKept();
        a.openSheet.dismiss(); idle();
        assertEquals(View.VISIBLE, a.cad.card.getVisibility());
        a.cad.closeCard(); assertTrue(a.cad.selSet.isEmpty());
    }
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test public void caretDrawsInsideEachPopupAndPointsAtOpeningButton() throws Exception {
        a.cad.drawBtn.performClick(); idle();
        assertNull("a project without blocks has no Block button", find(a.cad.toolPopup.getContentView(), "Block"));
        a.cad.toolPopup.dismiss(); idle();
        Store.SBlk block = new Store.SBlk("Test block");
        Store.SLine member = new Store.SLine(); member.crs = a.store.crsKey(); member.layer = "0";
        member.pts.add(new double[]{0, 0}); member.pts.add(new double[]{1, 0});
        block.members.add(member); a.store.blocks.add(block);
        for (View button : new View[]{a.cad.drawBtn, a.cad.editBtn, a.cad.measBtn}) {
            button.performClick(); idle();
            LinearLayout panel = (LinearLayout) a.cad.toolPopup.getContentView();
            assertEquals(-2, a.cad.toolPopup.getHeight());
            int w = a.cad.toolPopup.getWidth(); layout(panel, w, 0);
            int[] aXY = new int[2], pXY = new int[2]; button.getLocationOnScreen(aXY); panel.getLocationOnScreen(pXY);
            int cx = aXY[0] + button.getWidth() / 2 - pXY[0], h = panel.getHeight();
            assertTrue(cx > 0 && cx < w);
            Bitmap shot = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            panel.draw(new Canvas(shot));
            int pixel = shot.getPixel(cx, h - a.ui.dp(4));
            assertEquals("caret alpha at the button center near its tip", a.ui.card >>> 24, pixel >>> 24);
            for (int shift : new int[]{0, 8, 16}) {
                assertEquals("caret color channel (alpha premultiplication can round by 1)",
                        (a.ui.card >>> shift) & 255, (pixel >>> shift) & 255, 1);
            }
            assertEquals("space beside the triangle remains transparent", 0, shot.getPixel(0, h - a.ui.dp(4)));
            if (button == a.cad.drawBtn) {
                View blockCell = find(panel, "Block"); assertNotNull("Block is offered with an imported definition", blockCell);
                save(shot, "survey-r30-draw-palette.png");
                blockCell.performClick(); idle();
                android.app.AlertDialog chooser = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
                assertEquals("Test block", chooser.getListView().getAdapter().getItem(0));
                chooser.getListView().performItemClick(chooser.getListView().getChildAt(0), 0, 0); idle();
                assertEquals("Test block", a.store.inserts.get(0).name);
            } else { a.cad.toolPopup.dismiss(); idle(); }
        }
    }
    @Test public void zoomSitsAtMidLeftAndFlipsAwayFromMovedRail() {
        FrameLayout root = (FrameLayout) a.mapZoomCol.getParent();
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) a.mapZoomCol.getLayoutParams();
        assertTrue(root.getHeight() > 0);
        assertEquals(Gravity.LEFT, p.gravity & Gravity.HORIZONTAL_GRAVITY_MASK);
        assertEquals("midpoint on the map's vertical centre (Basem, Dec 10: عدسات الزوم فالنص)", root.getHeight() / 2, p.topMargin + a.mapZoomCol.getHeight() / 2, 1);
        a.store.prefs.edit().putFloat("railX", 0f).apply();
        root.layout(0, 0, root.getWidth(), root.getHeight() - 1); idle(); layoutMap();
        assertEquals(Gravity.RIGHT, ((FrameLayout.LayoutParams) a.mapZoomCol.getLayoutParams()).gravity & Gravity.HORIZONTAL_GRAVITY_MASK);
    }
    private Dialog layerDetails() {
        a.cad.layersSheet(); idle();
        View name = find(a.openSheet.getWindow().getDecorView(), "DRAW"); assertNotNull(name);
        ((View) name.getParent()).performClick(); idle();
        return a.openSheet;
    }
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test public void layerTitleAndLinetypesHaveSpaceAndStayClickable() throws Exception {
        Dialog detail = layerDetails();
        TextView title = (TextView) find(detail.getWindow().getDecorView(), "DRAW"); assertNotNull(title);
        assertTrue(((View) title.getParent()).getPaddingTop() >= a.ui.dp(22));
        find(detail.getWindow().getDecorView(), "Linetype").performClick(); idle();
        View decor = a.openSheet.getWindow().getDecorView();
        View grid = find(decor, "inlineLtype"); assertNotNull(grid);
        layout(grid, a.ui.dp(300), 0);
        verifyLinetypes(grid);
        Bitmap shot = Bitmap.createBitmap(grid.getWidth(), grid.getHeight(), Bitmap.Config.ARGB_8888);
        grid.draw(new Canvas(shot)); save(shot, "survey-r30-linetype-grid.png");
        find(grid, "Dashed").performClick(); idle();
        assertEquals("DASHED", a.store.layerDef("DRAW").ltype);
        assertNull(find(a.openSheet.getWindow().getDecorView(), "inlineLtype"));
    }
    private void verifyLinetypes(View grid) {
        LinearLayout wrap = (LinearLayout) grid;
        assertEquals(2, wrap.getChildCount());
        for (int i = 0; i < 2; i++) {
            LinearLayout row = (LinearLayout) wrap.getChildAt(i);
            assertEquals(3, row.getChildCount());
            for (int j = 0; j < 3; j++) {
                TextView chip = (TextView) row.getChildAt(j);
                assertNotNull(chip.getCompoundDrawablesRelative()[0]);
                assertTrue(chip.getWidth() > chip.getCompoundPaddingLeft() + chip.getCompoundPaddingRight());
                assertTrue(chip.getPaddingStart() >= a.ui.dp(6));
                assertTrue(chip.getPaddingEnd() >= a.ui.dp(6));
                assertTrue(chip.getCompoundDrawablesRelative()[0].getBounds().width() >= a.ui.dp(11));
                assertTrue(chip.getLayout().getLineCount() == 1);
                assertTrue(chip.getPaint().measureText(chip.getText().toString()) <= chip.getWidth() - chip.getCompoundPaddingLeft() - chip.getCompoundPaddingRight());
            }
        }
    }
    @Test public void siblingSettingsAndShapeLinetypesDoNotRequireHorizontalScrolling() {
        Dialog detail = layerDetails();
        find(detail.getWindow().getDecorView(), "Lineweight").performClick(); idle();
        LinearLayout weights = (LinearLayout) find(a.openSheet.getWindow().getDecorView(), "inlineWeight");
        assertNotNull(weights); assertEquals(2, weights.getChildCount());
        assertEquals(4, ((ViewGroup) weights.getChildAt(0)).getChildCount());
        assertEquals(3, ((ViewGroup) weights.getChildAt(1)).getChildCount());
        find(weights, "1.00 mm").performClick(); idle(); assertEquals(100, a.store.layerDef("DRAW").weight);
        a.store.layerDef("DRAW").color = 123;
        find(a.openSheet.getWindow().getDecorView(), "Color").performClick(); idle();
        View colors = find(a.openSheet.getWindow().getDecorView(), "inlineColor");
        assertNotNull(colors); assertNotNull(find(colors, "ACI 30")); assertNotNull(find(colors, "ACI 123"));
        a.openSheet.dismiss(); idle();
        a.cad.selKind = 1; a.cad.selIdx = 0; a.cad.cardExpand = 2; a.cad.refreshCard();
        View shape = find(a.cad.card, "inlineLtype"); assertNotNull(shape); layout(shape, a.ui.dp(252), 0);
        verifyLinetypes(shape);
        find(shape, "Center").performClick(); idle(); assertEquals("CENTER", line.ltype);
    }
    private void save(Bitmap b, String filename) throws Exception {
        File dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, filename))) { b.compress(Bitmap.CompressFormat.PNG, 100, out); }
    }
}
