// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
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

/** 1.0.28 round (device screenshots Dec 10): point card stacked so buttons never squeeze the readouts,
    guide bar stacked the same way, Select similar keeps the tapped element marked,
    an empty tap dismisses panels only - the selection stays until Clear/X. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
public class R28Test {
    private MainActivity a; private Store s;
    private void setup() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        File[] old = new File(c.getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").putString("map", "street").commit();
        a = Robolectric.buildActivity(MainActivity.class).setup().get(); s = a.store;
        s.lines.clear(); s.points.clear(); s.texts.clear(); s.inserts.clear(); s.blocks.clear();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private static Store.SPoint point(Store s, String nm) {
        Store.SPoint p = new Store.SPoint(); p.name = nm; p.layer = "PTS"; p.crs = s.crsKey(); p.e = 553100; p.n = 2734100; s.points.add(p); return p;
    }
    private static Store.SLine line(Store s, String layer, double... en) {
        Store.SLine l = new Store.SLine(); l.crs = s.crsKey(); l.layer = layer; l.color = 3; l.kind = "";
        for (int i = 0; i < en.length; i += 2) l.pts.add(new double[]{en[i], en[i + 1]});
        s.lines.add(l); return l;
    }
    private static Store.SText text(Store s, String tx, String layer) {
        Store.SText t = new Store.SText(); t.text = tx; t.layer = layer; t.crs = s.crsKey(); t.e = 553110; t.n = 2734110; t.h = 2; s.texts.add(t); return t;
    }
    private static MotionEvent ev(int action, long t, float x, float y) { return MotionEvent.obtain(t, t, action, x, y, 0); }
    private void selectPoint(int i) throws Exception {
        Method m = MainActivity.class.getDeclaredMethod("select", int.class); m.setAccessible(true); m.invoke(a, i);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private void selectSimilar() throws Exception {
        Method m = CadUi.class.getDeclaredMethod("selectSimilar"); m.setAccessible(true); m.invoke(a.cad);
    }

    // ------------------------------------------------ point card: stacked layout, buttons never squeeze the readouts (device screenshot Dec 10)
    @Test public void pointCardStackedButtonsOwnRow() throws Exception {
        setup();
        Store.SPoint p = point(s, "268"); p.hasZ = true; p.z = 76.68;
        selectPoint(0);
        LinearLayout card = (LinearLayout) a.selCard;
        assertEquals("title row, readouts, buttons row", 3, card.getChildCount());
        assertSame("readouts sit directly on the card, not in a squeezed side column", a.selSub, card.getChildAt(1));
        assertEquals("readouts span the full card width", -1, ((LinearLayout.LayoutParams) a.selSub.getLayoutParams()).width);
        View brow = card.getChildAt(2);
        assertTrue(brow instanceof LinearLayout);
        assertEquals("Delete and Guide share one buttons row", 2, ((ViewGroup) brow).getChildCount());
        assertEquals(-1, ((LinearLayout.LayoutParams) brow.getLayoutParams()).width);
    }

    // ------------------------------------------------ guide bar: same squeeze class as the point card
    @Test public void guideBarStackedFullWidthInfo() throws Exception {
        setup();
        java.lang.reflect.Field f = MainActivity.class.getDeclaredField("mapGuideInfo"); f.setAccessible(true);
        android.widget.TextView info = (android.widget.TextView) f.get(a);
        ViewGroup gb = (ViewGroup) info.getParent();
        assertEquals("guide bar stacks info over the buttons", LinearLayout.VERTICAL, ((LinearLayout) gb).getOrientation());
        assertEquals("guide readout spans the full width", -1, ((LinearLayout.LayoutParams) info.getLayoutParams()).width);
        assertEquals("info line + target coords line + buttons row", 3, gb.getChildCount());
        assertEquals("target coordinate line spans the full width", -1, ((LinearLayout.LayoutParams) ((View) a.mapGuideTarget).getLayoutParams()).width);
    }

    // ------------------------------------------------ guide bar: target E/N/Z shown + Stake button jumps to the stakeout screen (Basem, Dec 10: اوقع النقطه ازاى + بيظهر الاحداثي والمنسوب)
    @Test public void guideBarShowsTargetCoordsAndStakeEntry() throws Exception {
        setup();
        Store.SPoint p = point(s, "268"); p.hasZ = true; p.z = 612.40;
        selectPoint(0);
        Method g = MainActivity.class.getDeclaredMethod("setGuiding", boolean.class); g.setAccessible(true); g.invoke(a, true);
        java.lang.reflect.Field gm = MainActivity.class.getDeclaredField("guideMap"); gm.setAccessible(true); gm.setBoolean(a, true);
        Method ug = MainActivity.class.getDeclaredMethod("updateGuide"); ug.setAccessible(true); ug.invoke(a);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        String tg = a.mapGuideTarget.getText().toString();
        assertTrue("map guide bar shows the target coordinate: " + tg, tg.contains("E:") && tg.contains("N:"));
        assertTrue("and the elevation: " + tg, tg.contains("Z:612.40"));
        ViewGroup gb = (ViewGroup) a.mapGuideTarget.getParent();
        ViewGroup grow = (ViewGroup) gb.getChildAt(2);
        View stake = grow.getChildAt(0);
        stake.performClick();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertFalse("Stake jumps to the compass stakeout screen", gm.getBoolean(a));
        // with a GPS fix the compass stake screen shows the target coordinate + elevation on their own line
        java.lang.reflect.Field lf = MainActivity.class.getDeclaredField("loc"); lf.setAccessible(true);
        double[] ll = Crs.fromKey(s.crsKey()).toLatLon(553100, 2734100);
        android.location.Location fix = new android.location.Location("gps"); fix.setLatitude(ll[0]); fix.setLongitude(ll[1]); fix.setAccuracy(3f);
        lf.set(a, fix);
        ug.invoke(a);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        String st = a.stakeTarget.getText().toString();
        assertTrue("compass stake screen also shows the target coordinate + elevation: " + st, st.contains("E:") && st.contains("Z:612.40"));
    }

    // ------------------------------------------------ label density guard + label string cache (approved Dec 10: لو الزوم بعيد اوى اخفى اسامى النقط)
    @Test public void labelDensityGuardDecision() {
        assertTrue("3400 packed points: names hidden", MainActivity.MapOverlay.labelsSuppressed(3400, 1080, 1920, 30f));
        assertFalse("50 spread points: names shown", MainActivity.MapOverlay.labelsSuppressed(50, 1080, 1920, 30f));
        assertFalse("nothing on screen: nothing to hide", MainActivity.MapOverlay.labelsSuppressed(0, 1080, 1920, 30f));
    }

    @Test public void labelStringCacheReusesAndInvalidates() throws Exception {
        setup();
        Store.SPoint p = point(s, "268");
        java.lang.reflect.Field of = MainActivity.class.getDeclaredField("mapOverlay"); of.setAccessible(true);
        MainActivity.MapOverlay ov = (MainActivity.MapOverlay) of.get(a);
        android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(400, 400, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas cv = new android.graphics.Canvas(bmp);
        ov.labelCache.clear();
        ov.pointLabel(cv, 0, 100, 100, new java.util.ArrayList<>(), false);
        Object first = ov.labelCache.get(0)[6];
        assertNotNull("label built once", first);
        ov.pointLabel(cv, 0, 200, 100, new java.util.ArrayList<>(), false);
        assertSame("same strings reused on the next frame - no rebuild", first, ov.labelCache.get(0)[6]);
        p.name = "269";   // data changed: the cache must not serve the stale label
        ov.pointLabel(cv, 0, 300, 100, new java.util.ArrayList<>(), false);
        Object after = ov.labelCache.get(0)[6];
        assertNotSame("rename invalidates", first, after);
        assertEquals("269", after);
    }

    // ------------------------------------------------ tool grid: no blank filler cells, visible 1dp hairlines, capped cell width (Basem, Dec 10: شيل الزيادات + الشبكه مش ظاهره)
    @Test public void toolGridNoBlankCellsVisibleHairlines() {
        setup();
        RuntimeEnvironment.getApplication().getSharedPreferences("sn", 0).edit().putString("theme", "dark").commit();
        a = Robolectric.buildActivity(MainActivity.class).setup().get();   // rebuild so ui.dark picks up the dark theme
        String[][] items = {{"line","Line"},{"poly","Polygon"},{"text","Text"},{"pin","Point"},{"circle","Circle"},{"arc","Arc"},{"rect","Rectangle"},{"cloud","Cloud"}};
        LinearLayout g = a.cad.toolGrid(items, op -> { });
        int rows = g.getChildCount();
        assertEquals("2 grid rows + 1 horizontal hairline", 3, rows);
        View hd = g.getChildAt(1);
        assertEquals("hairline is a real 1dp", a.ui.dp(1), hd.getLayoutParams().height);
        assertEquals("hairline visible in dark mode", 0x59FFFFFF, ((android.graphics.drawable.ColorDrawable) hd.getBackground()).getColor());
        ViewGroup row1 = (ViewGroup) g.getChildAt(0), row2 = (ViewGroup) g.getChildAt(2);
        assertEquals("5 cells + 4 vertical hairlines", 9, row1.getChildCount());
        assertEquals("3 cells + 2 vertical hairlines - NO blank padding cells", 5, row2.getChildCount());
        View cell = row1.getChildAt(0);
        int cellW = cell.getLayoutParams().width;
        assertTrue("cell width never exceeds 56dp, got " + cellW, cellW <= a.ui.dp(56));
        int gridW = ((Integer) g.getTag());
        assertEquals("grid width = cells + hairlines + padding", 5 * cellW + 4 * a.ui.dp(1) + a.ui.dp(4), gridW);
        assertTrue("the whole grid stops before the rail's default edge, got " + gridW,
                gridW <= a.getResources().getDisplayMetrics().widthPixels - a.ui.dp(66) - a.ui.dp(12));   // 58dp rail + 8dp gap + 12dp left margin
    }

    // ------------------------------------------------ Select similar keeps the tapped element marked (device feedback Dec 10)
    @Test public void selectSimilarKeepsTappedShapeMarked() throws Exception {
        setup();
        line(s, "A", 553000, 2734000, 553020, 2734020); line(s, "A", 553030, 2734000, 553040, 2734020); line(s, "B", 553050, 2734000, 553060, 2734020);
        a.cad.selKind = 1; a.cad.selIdx = 0;
        selectSimilar();
        assertEquals(2, a.cad.selSet.size());
        assertTrue("the tapped shape stays in the selection", a.cad.selSet.contains(0));
        assertTrue(a.cad.selSet.contains(1));
        assertTrue("the marked single is a member of the selection", a.cad.selSet.contains(a.cad.selIdx));
    }
    @Test public void selectSimilarKeepsTappedTextMarked() throws Exception {
        setup();
        text(s, "one", "TXT"); text(s, "two", "TXT"); text(s, "three", "X");
        a.cad.selKind = 2; a.cad.selIdx = 0;
        selectSimilar();
        assertEquals(2, a.cad.selTxts.size());
        assertTrue(a.cad.selTxts.contains(0)); assertTrue(a.cad.selTxts.contains(1));
    }

    // ------------------------------------------------ empty tap dismisses the panel only; selection stays until Clear/X (device feedback Dec 10)
    @Test public void emptyTapDismissesPanelKeepsSelection() {
        setup();
        line(s, "DRAW", 553000, 2734000, 553020, 2734020); line(s, "DRAW", 553030, 2734000, 553040, 2734020);
        double[] ll = Crs.fromKey(s.crsKey()).toLatLon(553020, 2734010);
        a.map.getController().setCenter(new GeoPoint(ll[0], ll[1])); a.map.getController().setZoom(18.0);
        a.cad.selKind = 1; a.cad.selIdx = 0; a.cad.selSet.add(0); a.cad.selSet.add(1);
        a.cad.refreshCard();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(View.VISIBLE, a.cad.card.getVisibility());
        long t = SystemClock.uptimeMillis();
        a.cad.pick(ev(MotionEvent.ACTION_UP, t, 30, 30));   // far from every element
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals("the selection stays", 2, a.cad.selTotal());
        assertEquals(1, a.cad.selKind);
        assertEquals(View.GONE, a.cad.card.getVisibility());
        assertEquals(View.GONE, a.cad.cardX.getVisibility());
    }
    @Test public void retapSelectedShapeReopensPanel() {
        setup();
        line(s, "DRAW", 553000, 2734000, 553020, 2734020); line(s, "DRAW", 553030, 2734000, 553040, 2734020);
        double[] ll = Crs.fromKey(s.crsKey()).toLatLon(553020, 2734010);
        a.map.getController().setCenter(new GeoPoint(ll[0], ll[1])); a.map.getController().setZoom(18.0);
        a.cad.selKind = 1; a.cad.selIdx = 0; a.cad.selSet.add(0); a.cad.selSet.add(1);
        a.cad.refreshCard();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        long t = SystemClock.uptimeMillis();
        a.cad.pick(ev(MotionEvent.ACTION_UP, t, 30, 30));
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(View.GONE, a.cad.card.getVisibility());
        double[] llm = Crs.fromKey(s.crsKey()).toLatLon(553010, 2734010);
        android.graphics.Point pm = new android.graphics.Point(); a.map.getProjection().toPixels(new GeoPoint(llm[0], llm[1]), pm);
        a.cad.pick(ev(MotionEvent.ACTION_UP, t + 100, pm.x, pm.y));   // re-tap a selected shape
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals("re-tapping a selected element reopens the panel", View.VISIBLE, a.cad.card.getVisibility());
        assertEquals("the selection is unchanged", 2, a.cad.selTotal());
        assertTrue(a.cad.selSet.contains(1));
    }
    // ------------------------------------------------ Text background toggle: live apply, no activity restart (device crash report Dec 10)
    private static android.widget.Switch findSwitchNear(View v, String title) {
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            boolean hit = false;
            for (int i = 0; i < g.getChildCount(); i++) {
                View q = g.getChildAt(i);
                if (q instanceof ViewGroup) { ViewGroup qg = (ViewGroup) q; for (int j = 0; j < qg.getChildCount(); j++) { View w = qg.getChildAt(j); if (w instanceof android.widget.TextView && title.contentEquals(((android.widget.TextView) w).getText())) hit = true; } }
            }
            for (int i = 0; i < g.getChildCount(); i++) {
                View q = g.getChildAt(i);
                if (hit && q instanceof android.widget.Switch) return (android.widget.Switch) q;
                android.widget.Switch r2 = findSwitchNear(q, title); if (r2 != null) return r2;
            }
        }
        return null;
    }
    @Test public void textBackgroundToggleAppliesLive() {
        setup();
        android.widget.Switch sw = findSwitchNear(a.findViewById(android.R.id.content), "Text background");
        assertNotNull("the Text background switch exists", sw);
        sw.performClick();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertFalse("the pref flipped", RuntimeEnvironment.getApplication().getSharedPreferences("sn", 0).getBoolean("labelBg", true));
        assertFalse("no activity restart on the toggle", a.isFinishing() || a.isDestroyed());
        assertFalse("the switch shows the new state", sw.isChecked());
    }
    @Test public void drawWithTextBackgroundOff() throws Exception {
        setup();
        RuntimeEnvironment.getApplication().getSharedPreferences("sn", 0).edit().putBoolean("labelBg", false).commit();
        Store.SPoint p = point(s, "268"); p.hasZ = true; p.z = 76.68; p.code = "FH";
        Store.SLine l = line(s, "DRAW", 553000, 2734000, 553020, 2734020); l.text = "BOUNDARY";
        text(s, "BOUNDARY LINE 12", "TEXT");
        double[] ll = Crs.fromKey(s.crsKey()).toLatLon(553100, 2734100);
        a.map.getController().setCenter(new GeoPoint(ll[0], ll[1])); a.map.getController().setZoom(18.0);
        java.lang.reflect.Field of = MainActivity.class.getDeclaredField("mapOverlay"); of.setAccessible(true);
        org.osmdroid.views.overlay.Overlay ov = (org.osmdroid.views.overlay.Overlay) of.get(a);
        android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(1080, 1920, android.graphics.Bitmap.Config.ARGB_8888);
        ov.draw(new android.graphics.Canvas(bmp), a.map, false);   // a full frame with labelBg=false
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    // ------------------------------------------------ app-styled zoom controls on the left, above the tools bar (Basem Dec 10: left side, magnifier icons)
    @Test public void zoomControlsClearToolsBar() throws Exception {
        setup();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        java.lang.reflect.Field vf = org.osmdroid.views.CustomZoomButtonsController.class.getDeclaredField("mVisibility"); vf.setAccessible(true);
        assertEquals("the library's white zoom squares are gone", org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER, vf.get(a.map.getZoomController()));
        assertNotNull("the app zoom column exists", a.mapZoomCol);
        assertEquals("zoom in + zoom out", 2, a.mapZoomCol.getChildCount());
        android.widget.FrameLayout.LayoutParams p = (android.widget.FrameLayout.LayoutParams) a.mapZoomCol.getLayoutParams();
        assertTrue("the zoom column sits above the tools bar, got " + p.bottomMargin, p.bottomMargin >= a.cad.zoomBaseMargin - 1);
        assertTrue("left side by default", (p.gravity & android.view.Gravity.START) != 0);
    }
    @Test public void zoomControlsLiftAboveOpenCard() throws Exception {
        setup();
        line(s, "DRAW", 553000, 2734000, 553020, 2734020);
        a.cad.selKind = 1; a.cad.selIdx = 0; a.cad.selSet.add(0);
        a.cad.refreshCard();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(View.VISIBLE, a.cad.card.getVisibility());
        a.cad.card.measure(View.MeasureSpec.makeMeasureSpec(a.getResources().getDisplayMetrics().widthPixels, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
        int cardH = Math.max(a.cad.card.getHeight(), a.cad.card.getMeasuredHeight());
        assertTrue("card has height in the test harness, got " + cardH, cardH > 0);
        a.cad.updateZoomMargin();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        android.widget.FrameLayout.LayoutParams p = (android.widget.FrameLayout.LayoutParams) a.mapZoomCol.getLayoutParams();
        int want = a.ui.dp(78) + cardH + a.ui.dp(8);
        assertTrue("with a card open the +/- clear the card (" + want + "), got " + p.bottomMargin, p.bottomMargin >= want - 1);
        a.cad.card.setVisibility(View.GONE);
        a.cad.updateZoomMargin();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        p = (android.widget.FrameLayout.LayoutParams) a.mapZoomCol.getLayoutParams();
        assertTrue("card closed: back to just clearing the bar, got " + p.bottomMargin, p.bottomMargin >= a.ui.dp(70) && p.bottomMargin < want);
    }
    // ------------------------------------------------ Break step 2: the loupe shows while the cut marker is dragged (device feedback Dec 10)
    @Test public void breakDragShowsLoupe() throws Exception {
        setup();
        line(s, "DRAW", 553000, 2734000, 553020, 2734020);
        double[] ll = Crs.fromKey(s.crsKey()).toLatLon(553010, 2734010);
        a.map.getController().setCenter(new GeoPoint(ll[0], ll[1])); a.map.getController().setZoom(18.0);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        a.cad.selKind = 1; a.cad.selIdx = 0;
        a.cad.breakOp = true; a.cad.breakStage = 1; a.cad.breakSeg = 0; a.cad.breakEN = new double[]{553010, 2734010};
        android.graphics.Point pm = new android.graphics.Point();
        a.map.getProjection().toPixels(new GeoPoint(ll[0], ll[1]), pm);
        long t = SystemClock.uptimeMillis();
        assertTrue("the marker takes the drag", a.cad.breakDrag(ev(MotionEvent.ACTION_DOWN, t, pm.x, pm.y), a.map));
        a.cad.breakDrag(ev(MotionEvent.ACTION_MOVE, t + 32, pm.x + 12, pm.y - 8), a.map);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        java.lang.reflect.Field lf = CadUi.class.getDeclaredField("loupe"); lf.setAccessible(true);
        View lv = (View) lf.get(a.cad);
        assertEquals("the loupe shows while the cut marker is dragged", View.VISIBLE, lv.getVisibility());
        android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(1080, 1920, android.graphics.Bitmap.Config.ARGB_8888);
        lv.draw(new android.graphics.Canvas(bmp));   // draws the magnified content, not an empty bubble
        a.cad.breakDrag(ev(MotionEvent.ACTION_UP, t + 64, pm.x + 12, pm.y - 8), a.map);
        assertEquals("the loupe hides when the drag ends", View.GONE, lv.getVisibility());
    }
    @Test public void clearStillClearsSelection() {
        setup();
        line(s, "DRAW", 553000, 2734000, 553020, 2734020);
        a.cad.selKind = 1; a.cad.selIdx = 0;
        a.cad.refreshCard();
        a.cad.closeCard();   // the X is the Clear
        assertEquals(0, a.cad.selKind);
        assertEquals(0, a.cad.selTotal());
    }
}
