// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.lang.reflect.Method;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/** Post-1.0.28 device round (Dec 10, his screenshots/video/markup): the tool dropdown hugs its grid and stops
    before the rail, bottom cards clear the rail, the break loupe follows the cut marker, folded-line drags
    never teleport, sheets float above the bars and come one at a time, the layer card reads at full size,
    and the label-hide setting defaults to today's density. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
public class R29Test {
    private MainActivity a; private Store s;
    private void setup() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        File[] old = new File(c.getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").putString("map", "street").commit();
        a = Robolectric.buildActivity(MainActivity.class).setup().get(); s = a.store;
        s.lines.clear(); s.points.clear(); s.texts.clear(); s.inserts.clear(); s.blocks.clear();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private static Store.SLine line(Store s, String layer, double... en) {
        Store.SLine l = new Store.SLine(); l.crs = s.crsKey(); l.layer = layer; l.color = 3; l.kind = "";
        for (int i = 0; i < en.length; i += 2) l.pts.add(new double[]{en[i], en[i + 1]});
        s.lines.add(l); return l;
    }
    private void flush() { ShadowLooper.runUiThreadTasksIncludingDelayedTasks(); }
    private static TextView findText(View v, String want) {
        if (v instanceof TextView && want.contentEquals(((TextView) v).getText())) return (TextView) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { TextView r = findText(((ViewGroup) v).getChildAt(i), want); if (r != null) return r; }
        return null;
    }

    // A: the current centered palette leaves side margins and scrolls vertically if space is tight.
    @Test public void toolDropdownCentersAndFitsViewport() {
        setup();
        View v=a.getWindow().getDecorView();int w=a.ui.dp(360), h=a.ui.dp(760);
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);
        a.cad.drawSheet();flush();
        assertNotNull("the Draw dropdown is open", a.cad.toolPopup);
        LinearLayout wrap = (LinearLayout) a.cad.toolPopup.getContentView();
        assertTrue(wrap.getChildAt(0) instanceof android.widget.ScrollView);
        assertEquals(a.cad.primaryMenuWidth(),a.cad.toolPopup.getWidth());
        assertTrue("real side margins",a.cad.toolPopup.getWidth() <= w-a.ui.dp(24));
        assertTrue("positive bounded height",a.cad.toolPopup.getHeight()>0 && a.cad.toolPopup.getHeight()<h);
        assertEquals("pointer is part of the popup itself", 1, wrap.getChildCount());
        assertTrue("pointer has space inside the popup", wrap.getPaddingBottom() >= a.ui.dp(12));
        a.cad.toolPopup.dismiss();flush();
    }

    // ------------------------------------------------ A/C: the bottom card stops before the rail's live edge
    @Test public void cardCenteredFixedWidth() {
        setup();
        ViewGroup f = (ViewGroup) a.cad.cardWrap.getParent();
        f.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY));
        f.layout(0, 0, 1080, 1920);
        flush();
        android.widget.FrameLayout.LayoutParams cp = (android.widget.FrameLayout.LayoutParams) a.cad.cardWrap.getLayoutParams();
        assertEquals("centered card width min(sw-76dp, 360dp) (approved Dec 10)", Math.min(1080 - a.ui.dp(76), a.ui.dp(360)), cp.width);
        assertEquals("the wrap has no side margins: the card is centered by gravity", 0, cp.rightMargin);
        assertEquals("bottom|center_horizontal", android.view.Gravity.BOTTOM | android.view.Gravity.CENTER_HORIZONTAL, cp.gravity);
    }

    // ------------------------------------------------ B: the break loupe samples the cut marker, not the finger
    @Test public void breakLoupeSamplesMarker() throws Exception {
        setup();
        line(s, "DRAW", 553000, 2734000, 553020, 2734020);
        double[] ll = Crs.fromKey(s.crsKey()).toLatLon(553010, 2734010);
        a.map.getController().setCenter(new GeoPoint(ll[0], ll[1])); a.map.getController().setZoom(18.0);
        flush();
        a.cad.selKind = 1; a.cad.selIdx = 0;
        a.cad.breakOp = true; a.cad.breakStage = 1; a.cad.breakSeg = 0; a.cad.breakEN = new double[]{553010, 2734010};
        a.cad.breakDragOn = true;
        java.lang.reflect.Field fx = CadUi.class.getDeclaredField("dragX"), fy = CadUi.class.getDeclaredField("dragY");
        fx.setAccessible(true); fy.setAccessible(true); fx.setFloat(a.cad, 40f); fy.setFloat(a.cad, 40f);   // the finger sits far from the marker
        float[] smp = a.cad.loupeSamplePx();
        android.graphics.Point pm = new android.graphics.Point();
        a.map.getProjection().toPixels(new GeoPoint(ll[0], ll[1]), pm);
        assertEquals("the loupe samples the marker's x", pm.x, smp[0], 1.0f);
        assertEquals("the loupe samples the marker's y", pm.y, smp[1], 1.0f);
        assertTrue("not the finger spot", Math.abs(smp[0] - 40f) + Math.abs(smp[1] - 40f) > 100f);
        a.cad.breakDragOn = false;
        float[] smp2 = a.cad.loupeSamplePx();
        assertEquals("vertex drag still samples the finger", 40f, smp2[0], 0.01f);
    }

    // ------------------------------------------------ B: no distance teleport on a folded (out-and-back) line
    @Test public void breakSlideNoTeleportOnFoldedLine() {
        setup();
        line(s, "DRAW", 553000, 2734000, 553100, 2734000, 553000, 2734006);   // 100 m out east, 100 m back 6 m north
        double[] ll = Crs.fromKey(s.crsKey()).toLatLon(553050, 2734003);
        a.map.getController().setCenter(new GeoPoint(ll[0], ll[1])); a.map.getController().setZoom(20.0);
        flush();
        a.cad.selKind = 1; a.cad.selIdx = 0;
        android.graphics.Point mid0 = new android.graphics.Point();
        double[] g0 = Crs.fromKey(s.crsKey()).toLatLon(553050, 2734000);
        a.map.getProjection().toPixels(new GeoPoint(g0[0], g0[1]), mid0);   // a point ON the outbound strand
        a.cad.breakSlideTo(mid0.x, mid0.y, a.map);
        assertEquals("the marker starts on the outbound strand", 0, a.cad.breakSeg);
        double d0 = a.cad.breakDistFromStart(s.lines.get(0));
        assertEquals("about 50 m along", 50.0, d0, 2.0);
        a.cad.breakSlideTo(mid0.x, mid0.y - 12, a.map);   // a small jog between the two strands: must NOT flip
        assertEquals("a small jog keeps the strand (no teleport)", 0, a.cad.breakSeg);
        double d1 = a.cad.breakDistFromStart(s.lines.get(0));
        assertEquals("the readout does not jump", d0, d1, 6.0);
        a.cad.breakSlideTo(mid0.x, mid0.y - 21, a.map);   // a deliberate move onto the return strand: switches
        assertEquals("a decisive move reaches the return strand", 1, a.cad.breakSeg);
        double d2 = a.cad.breakDistFromStart(s.lines.get(0));
        assertTrue("now genuinely past the fold (~150 m), got " + d2, d2 > 140.0);
    }

    // ------------------------------------------------ D: sheets float above the bars; one panel at a time, both directions
    @Test public void sheetFloatsAboveBarsAndReplacesCard() {
        setup();
        line(s, "DRAW", 553000, 2734000, 553020, 2734020);
        a.cad.selKind = 1; a.cad.selIdx = 0; a.cad.selSet.add(0);
        a.cad.refreshCard();
        flush();
        assertEquals(View.VISIBLE, a.cad.card.getVisibility());
        a.sheet("Test sheet", null, a.ui.vbox(), null, null, true);
        flush();
        assertEquals("opening a sheet closes the card", View.GONE, a.cad.card.getVisibility());
        assertNotNull("the sheet is tracked", a.openSheet);
        assertTrue(a.openSheet.isShowing());
        android.view.WindowManager.LayoutParams lp = a.openSheet.getWindow().getAttributes();
        assertEquals("the sheet floats above the nav bar AND the tools bar (Dec 10: sheets were clipped into the bar)", a.cad.zoomBaseMargin + a.ui.dp(62), lp.y);
        android.app.Dialog open = a.openSheet;
        a.cad.selKind = 1; a.cad.selIdx = 0; a.cad.selSet.add(0);
        a.cad.refreshCard();
        flush();
        assertEquals(View.VISIBLE, a.cad.card.getVisibility());
        assertFalse("an opening card dismisses the sheet", open.isShowing());
    }

    // ------------------------------------------------ D: the layer card splits into two full-size rows
    @Test public void layerCardTwoRowsFullSizeCaptions() throws Exception {
        setup();
        line(s, "DRAW", 553000, 2734000, 553020, 2734020);
        Method m = CadUi.class.getDeclaredMethod("layerOpsSheet", String.class, String.class, int.class);
        m.setAccessible(true); m.invoke(a.cad, "DRAW", "DRAW", 0);
        flush();
        assertNotNull(a.openSheet);
        View root = a.openSheet.getWindow().getDecorView();
        TextView lw = findText(root, "Lineweight"), rn = findText(root, "Rename"), hd = findText(root, "Hide");
        assertNotNull(lw); assertNotNull(rn); assertNotNull(hd);
        View row1 = (View) lw.getParent().getParent(), row2 = (View) rn.getParent().getParent();
        assertNotSame("Lineweight and Rename are on different rows now", row1, row2);
        assertEquals("row 1: Hide / Color / Linetype / Lineweight", 4, ((ViewGroup) row1).getChildCount());
        assertEquals("row 2: Zoom / Rename / Delete", 3, ((ViewGroup) row2).getChildCount());
        float floor = 10 * a.getResources().getDisplayMetrics().scaledDensity;
        assertTrue("Lineweight at a readable size, got " + lw.getTextSize(), lw.getTextSize() >= floor - 0.01f);
        assertTrue("Rename at a readable size, got " + rn.getTextSize(), rn.getTextSize() >= floor - 0.01f);
        assertSame("Hide shares row 1", row1, (View) hd.getParent().getParent());
    }

    // ------------------------------------------------ E: the label-hide setting defaults to today's density guard
    @Test public void labelHideSettingDefaultsToCurrent() throws Exception {
        // the x1.0 overload is bit-identical to the 1.0.28 guard
        for (int n : new int[]{0, 50, 200, 340, 341, 3400})
            assertEquals(MainActivity.MapOverlay.labelsSuppressed(n, 1080, 1920, 30f), MainActivity.MapOverlay.labelsSuppressed(n, 1080, 1920, 30f, 1.0));
        assertFalse("Always show never hides", MainActivity.MapOverlay.labelsSuppressed(99999, 1080, 1920, 30f, 0));
        assertTrue("Hide earlier: half capacity (338 -> 169)", MainActivity.MapOverlay.labelsSuppressed(200, 1080, 1920, 30f, 0.5));
        assertFalse(MainActivity.MapOverlay.labelsSuppressed(150, 1080, 1920, 30f, 0.5));
        assertFalse("Hide later: double capacity", MainActivity.MapOverlay.labelsSuppressed(500, 1080, 1920, 30f, 2.0));
        setup();
        java.lang.reflect.Field of = MainActivity.class.getDeclaredField("mapOverlay"); of.setAccessible(true);
        Object ov = of.get(a);
        Method lm = ov.getClass().getDeclaredMethod("labelHideMult"); lm.setAccessible(true);
        assertEquals("default pref is the current density", 1.0, (Double) lm.invoke(ov), 0.001);
        a.store.prefs.edit().putString("labelHide", "never").commit();
        assertEquals(0.0, (Double) lm.invoke(ov), 0.001);
        a.store.prefs.edit().putString("labelHide", "early").commit();
        assertEquals(0.5, (Double) lm.invoke(ov), 0.001);
        a.store.prefs.edit().putString("labelHide", "late").commit();
        assertEquals(2.0, (Double) lm.invoke(ov), 0.001);
    }
    @Test public void labelHideSettingRowExists() {
        setup();
        View decor = a.getWindow().getDecorView();
        TextView row = findText(decor, "Hide names when crowded");
        assertNotNull("the Map labels card carries the new setting", row);
        assertNotNull("the current value shows next to it", findText(decor, "Auto - current"));
    }
}
