// B+ GeoCAD Studio - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.MotionEvent;
import java.util.List;
import android.view.View;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

/** Dec 29 round: arc by two points + a radius, and a deeper zoom cap. Renders the new tool entry,
    the radius prompt and the arc it produces. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round89Test {
    private MainActivity a; private Store s;

    private void setup() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        File[] old = new File(c.getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "ar").putString("theme", "light").putString("map", "street").commit();
        a = Robolectric.buildActivity(MainActivity.class).setup().get(); s = a.store;
        s.lines.clear(); s.points.clear(); s.texts.clear(); s.inserts.clear(); s.blocks.clear();
        View v = a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1080, 2280);
        double[] ll = Crs.fromKey(s.crsKey()).toLatLon(553030, 2734035); a.map.getController().setCenter(new GeoPoint(ll[0], ll[1])); a.map.getController().setZoom(18.0);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private void shot(View v, String name, int w, int h) throws Exception {
        File dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); v.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File(dir, name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    /** The dialog as it really is on screen: its own height, not a fixed frame with empty space under it. */
    private void shotNatural(View v, String name, int w) throws Exception {
        File dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.AT_MOST));
        int h = v.getMeasuredHeight();
        v.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File(dir, name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
        System.out.println(name + " natural height " + h + " px");
    }

    @Test public void arcMidFromChordSitsOnTheCircle() {
        double[] m = DrawGeo.arcMidFromChord(0, 0, 10, 0, 6.25, false);
        assertNotNull(m);
        assertEquals(5.0, m[0], 1e-6);
        assertEquals("the minor arc dips r - h = 2.5 below the chord", -2.5, m[1], 1e-6);
        assertEquals("it is on the circle", 6.25, Math.hypot(m[0] - 5, m[1] - 3.75), 1e-6);
        double[] big = DrawGeo.arcMidFromChord(0, 0, 10, 0, 6.25, true);
        assertNotNull(big);
        assertEquals(5.0, big[0], 1e-6);
        assertEquals("the large arc's mid sits 10 above the chord", 10.0, big[1], 1e-6);
        assertNull("a radius shorter than half the chord has no arc", DrawGeo.arcMidFromChord(0, 0, 10, 0, 4.0, false));
        double[] semi = DrawGeo.arcMidFromChord(0, 0, 10, 0, 5.0, false);
        assertNotNull(semi); assertEquals(5.0, semi[0], 1e-6); assertEquals(5.0, Math.abs(semi[1]), 1e-6);
        double[] g = DrawGeo.arc3(0, 0, m[0], m[1], 10, 0);
        assertNotNull(g); assertEquals(6.25, g[2], 1e-6);
    }

    @Test public void twoPointsAndARadiusBuildAnArc() throws Exception {
        setup();
        a.cad.setMode(CadUi.ARC);
        a.cad.arcRadius = true;
        Crs c = Crs.fromKey(s.crsKey());
        double[] A = c.toLatLon(553000, 2734000), B = c.toLatLon(553040, 2734000);
        a.cad.draft.add(new double[]{A[0], A[1]});
        a.cad.draft.add(new double[]{B[0], B[1]});
        a.cad.finishArcRadius(30.0, false);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals("one arc added", 1, s.lines.size());
        Store.SLine l = s.lines.get(0);
        assertEquals("stored as an arc", "A", l.kind);
        assertEquals(3, l.pts.size());
        double[] g = DrawGeo.arc3(l.pts.get(0)[0], l.pts.get(0)[1], l.pts.get(1)[0], l.pts.get(1)[1], l.pts.get(2)[0], l.pts.get(2)[1]);
        assertNotNull("a real arc, not a straight line", g);
        assertEquals("the radius that was typed", 30.0, g[2], 0.01);   // the ends travel through lat/lon, so a centimetre of slack
        assertEquals("the new arc is selected", 1, a.cad.selKind);
        assertTrue("the draft is cleared", a.cad.draft.isEmpty());
        assertFalse("the radius mode ends with the arc", a.cad.arcRadius);
    }

    @Test public void aTooSmallRadiusSavesNothing() throws Exception {
        setup();
        a.cad.setMode(CadUi.ARC); a.cad.arcRadius = true;
        Crs c = Crs.fromKey(s.crsKey());
        double[] A = c.toLatLon(553000, 2734000), B = c.toLatLon(553040, 2734000);
        a.cad.draft.add(new double[]{A[0], A[1]}); a.cad.draft.add(new double[]{B[0], B[1]});
        a.cad.finishArcRadius(5.0, false);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals("nothing saved", 0, s.lines.size());
        assertTrue(a.cad.draft.isEmpty());
    }

    @Test public void theMapZoomsDeeperThan22() throws Exception {
        setup();
        a.map.getController().setZoom(24.0);
        assertEquals("zoom 24 is reachable", 24.0, a.map.getZoomLevelDouble(), 1e-6);
        assertTrue("the cap is above 22", a.map.getMaxZoomLevel() >= 24.0);
    }

    @Test public void aLineCanBeDrawnCurved() throws Exception {
        setup();
        a.cad.setMode(CadUi.LINE);
        a.cad.curveDraw = true;
        Crs c = Crs.fromKey(s.crsKey());
        double[][] en = {{553000, 2734000}, {553020, 2734040}, {553060, 2734050}};
        for (double[] q : en) { double[] ll = c.toLatLon(q[0], q[1]); a.cad.draft.add(new double[]{ll[0], ll[1]}); }
        a.cad.finishDraft(false);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(1, s.lines.size());
        Store.SLine l = s.lines.get(0);
        assertTrue("a curved line is stored as a smooth path, not three corners", l.pts.size() > 20);
        assertEquals("it starts where he started", 553000, l.pts.get(0)[0], 0.5);
        assertEquals("and ends where he ended", 553060, l.pts.get(l.pts.size() - 1)[0], 0.5);
        for (double[] p : l.pts) { assertTrue(p[0] > 552990 && p[0] < 553070); assertTrue(p[1] > 2733990 && p[1] < 2734060); }
    }

    @Test public void tappingAnotherShapeAddsItToTheSelection() throws Exception {
        setup();
        for (int i = 0; i < 3; i++) {
            Store.SLine l = new Store.SLine(); l.crs = s.crsKey(); l.layer = "DRAW"; l.kind = "";
            l.pts.add(new double[]{553000 + i * 30, 2734000}); l.pts.add(new double[]{553020 + i * 30, 2734000});
            s.lines.add(l);
        }
        a.cad.setMode(CadUi.SELECT);
        a.cad.selKind = 1; a.cad.selIdx = 0; a.cad.selSet.add(0); a.cad.selSet.add(1);
        a.cad.refreshCard();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(2, a.cad.selTotal());
        Crs c = Crs.fromKey(s.crsKey());
        double[] mid = c.toLatLon(553070, 2734000);
        android.graphics.Point pm = new android.graphics.Point(); a.map.getProjection().toPixels(new GeoPoint(mid[0], mid[1]), pm);
        long t = android.os.SystemClock.uptimeMillis();
        a.cad.pick(MotionEvent.obtain(t, t, MotionEvent.ACTION_UP, pm.x, pm.y, 0));
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals("the tap added the third line", 3, a.cad.selTotal());
        assertTrue(a.cad.selSet.contains(2));
    }

    @Test public void aLineLengthCanBeSetAndExtended() throws Exception {
        setup();
        Crs c = Crs.fromKey(s.crsKey());
        Store.SLine l = new Store.SLine(); l.crs = s.crsKey(); l.layer = "DRAW"; l.kind = "";
        double[] A = c.toLatLon(553000, 2734000), B = c.toLatLon(553020, 2734000);
        l.pts.add(c.fromLatLon(A[0], A[1])); l.pts.add(c.fromLatLon(B[0], B[1]));
        s.lines.add(l);
        assertEquals(20.0, len(l), 0.01);

        assertTrue("the total length can be set", a.cad.applyLength(l, 0, 2, 50.0));
        assertEquals(50.0, len(l), 0.05);
        double y0 = l.pts.get(0)[1], y1 = l.pts.get(1)[1];
        assertEquals("the line keeps its direction", y0, y1, 1e-6);

        assertTrue("the end can be extended", a.cad.applyLength(l, 1, 1, 1.0));
        assertEquals(51.0, len(l), 0.05);
        assertTrue("the start can be extended", a.cad.applyLength(l, 1, 0, 1.0));
        assertEquals(52.0, len(l), 0.05);
        assertTrue("both ends at once", a.cad.applyLength(l, 1, 2, 2.0));
        assertEquals(56.0, len(l), 0.05);
        assertFalse("a zero or negative total is refused", a.cad.applyLength(l, 0, 2, 0));
        assertEquals("and nothing changed", 56.0, len(l), 0.05);
    }

    @Test public void theSideChoicePutsTheArcOnTheOtherSide() throws Exception {
        setup();
        Crs c = Crs.fromKey(s.crsKey());
        double[] A = {553000, 2734000}, B = {553040, 2734000};   // metres, exactly how the app calls the geometry
        double[] right = DrawGeo.arcMidFromChord(A[0], A[1], B[0], B[1], 30.0, false, 1);
        double[] left = DrawGeo.arcMidFromChord(A[0], A[1], B[0], B[1], 30.0, false, -1);
        assertNotNull(right); assertNotNull(left);
        double cross1 = (B[0] - A[0]) * (right[1] - A[1]) - (B[1] - A[1]) * (right[0] - A[0]);
        double cross2 = (B[0] - A[0]) * (left[1] - A[1]) - (B[1] - A[1]) * (left[0] - A[0]);
        assertTrue("the two sides are opposite sides of the chord", cross1 * cross2 < 0);
        assertEquals("both are 30 m from the chord's centre line", Math.abs(cross1), Math.abs(cross2), 0.5);
        double[] gR = DrawGeo.arc3(A[0], A[1], right[0], right[1], B[0], B[1]);
        double[] gL = DrawGeo.arc3(A[0], A[1], left[0], left[1], B[0], B[1]);
        assertNotNull(gR); assertNotNull(gL);
        assertEquals("the right-side arc keeps the radius", 30.0, gR[2], 0.01);
        assertEquals("the left-side arc keeps the radius", 30.0, gL[2], 0.01);
        double sweepL = Math.abs(((gL[4] - gL[3]) % 360 + 360) % 360); if (sweepL < 1e-9) sweepL = 360;
        assertTrue("a 40 m chord on a 30 m radius cannot sweep most of a circle (" + sweepL + " deg)", sweepL < 180);

        a.cad.setMode(CadUi.ARC); a.cad.arcRadius = true;
        double[] Al = c.toLatLon(553000, 2734000), Bl = c.toLatLon(553040, 2734000);
        a.cad.draft.add(new double[]{Al[0], Al[1]}); a.cad.draft.add(new double[]{Bl[0], Bl[1]});
        a.cad.finishArcRadius(30.0, false, -1);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        Store.SLine l = s.lines.get(0);
        assertEquals("the saved arc is on the left side", -1, CadUi.arcSide(l));
        assertEquals(30.0, CadUi.arcRadius(l), 0.01);
        assertTrue("and the editor can flip it back", a.cad.applyArcRadius(l, 30.0, false, 1));
        assertEquals("now it is on the right side", 1, CadUi.arcSide(l));
    }

    /** A real finger tap on the map: down then up, then let osmdroid's gesture detector fire. */
    private void tap(float x, float y) {
        long t = android.os.SystemClock.uptimeMillis();
        MotionEvent d = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0);
        a.map.dispatchTouchEvent(d); d.recycle();
        MotionEvent u = MotionEvent.obtain(t, t + 40, MotionEvent.ACTION_UP, x, y, 0);
        a.map.dispatchTouchEvent(u); u.recycle();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    @Test public void addPointPicksTheSideInsteadOfAddingAThirdPoint() {
        setup();
        a.cad.setMode(CadUi.ARC); a.cad.arcRadius = true;
        Crs c = Crs.fromKey(s.crsKey());
        double[] A = c.toLatLon(553000, 2734000), B = c.toLatLon(553001.999, 2734000);
        a.cad.draft.add(new double[]{A[0], A[1]}); a.cad.draft.add(new double[]{B[0], B[1]});
        a.cad.arcSidePick = 1; a.cad.arcPickR = 1.0; a.cad.arcPickLarge = false;
        a.cad.addVertex();   // the Add point button
        assertEquals("the arc is built, no third point", 1, s.lines.size());
        assertTrue(a.cad.draft.isEmpty());
        assertEquals(0, a.cad.arcSidePick);
        Store.SLine l = s.lines.get(0);
        assertEquals("radius kept", 1.0, CadUi.arcRadius(l), 0.02);
        assertEquals("starts on the first picked point", 553000, l.pts.get(0)[0], 0.01);
        assertEquals("ends on the second", 553001.999, l.pts.get(2)[0], 0.01);
    }
    @Test public void theMapAndTheHighlightDrawTheSameArcAtTheSmallestRadius() {
        double ax = 0, ay = 0, bx = 1.999, by = 0;
        double[] m = DrawGeo.arcMidFromChord(ax, ay, bx, by, 1.0, false, 1);
        assertNotNull(m);
        double[] g = DrawGeo.arc3(ax, ay, m[0], m[1], bx, by);
        double span = ((g[4] - g[3]) % 360 + 360) % 360;
        assertEquals("his arc is the small one, 176 degrees", 176.34, span, 0.6);
        double[] sa = DrawGeo.screenArc(ax, -ay, m[0], -m[1], bx, -by);
        assertEquals("the map draws the same radius", g[2], sa[2], 1e-6);
        assertEquals("the map draws the same sweep, not the complement", span, Math.abs(sa[4]), 0.6);
        java.util.List<double[]> path = DrawGeo.arcTessellate(ax, ay, m[0], m[1], bx, by);
        double[] last = path.get(path.size() - 1);
        assertEquals("the drawn path ends on the second picked point", bx, last[0], 1e-6);
        assertEquals(by, last[1], 1e-6);
        double[] lm = DrawGeo.arcMidFromChord(ax, ay, bx, by, 1.0, true, 1);
        double[] lg = DrawGeo.arc3(ax, ay, lm[0], lm[1], bx, by);
        double lspan = ((lg[4] - lg[3]) % 360 + 360) % 360;
        assertEquals("the large arc keeps its 184 degrees", 183.66, lspan, 0.6);
        double[] lsa = DrawGeo.screenArc(ax, -ay, lm[0], -lm[1], bx, -by);
        assertEquals("and the map agrees", lspan, Math.abs(lsa[4]), 0.6);
    }
    @Test public void theDrawCardStopsBelowTheCrosshair() throws Exception {
        setup();
        a.cad.setMode(CadUi.LINE);
        Crs c = Crs.fromKey(s.crsKey());
        double[] A = c.toLatLon(553000, 2734000);
        a.cad.draft.add(new double[]{A[0], A[1]});
        a.cad.refreshCard();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        View v = a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, 1080, 2280);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        int cardTop = a.cad.cardWrap.getTop();
        float crossY = a.cad.crossY();
        assertTrue("the crosshair sits above the open card (crosshair " + crossY + ", card " + cardTop + ")", crossY < cardTop);
        assertTrue("and the card is still usable", a.cad.cardWrap.getHeight() > a.ui.dp(120));
        shot(v, "draw-card-above-crosshair", 1080, 2280);
    }
    @Test public void aPendingSidePickNeverFreezesTheToolbar() {
        setup();
        a.cad.setMode(CadUi.ARC); a.cad.arcRadius = true;
        Crs c = Crs.fromKey(s.crsKey());
        double[] A = c.toLatLon(553000, 2734000), B = c.toLatLon(553001.999, 2734000);
        a.cad.draft.add(new double[]{A[0], A[1]}); a.cad.draft.add(new double[]{B[0], B[1]});
        a.cad.arcSidePick = 1; a.cad.arcPickR = 1.0; a.cad.arcPickLarge = false;
        assertFalse("a pending side pick does not own the whole map", a.cad.ownsMapTaps());
        a.cad.drawSheet();
        assertNotNull("the Draw sheet still opens while a side pick is pending", a.cad.drawRow);
        a.cad.arcSidePick = 1;
        a.onBackPressed();
        assertEquals("back cancels the pending side pick", 0, a.cad.arcSidePick);
        assertFalse("and nothing was drawn", s.lines.size() > 0);
    }
    @Test public void tappingTheMapPicksTheArcSide() throws Exception {
        setup();
        Crs c = Crs.fromKey(s.crsKey());
        a.cad.setMode(CadUi.ARC); a.cad.arcRadius = true;
        double[] A = c.toLatLon(553000, 2734000), B = c.toLatLon(553001.999, 2734000);
        a.cad.draft.add(new double[]{A[0], A[1]}); a.cad.draft.add(new double[]{B[0], B[1]});
        a.cad.arcSidePick = 1; a.cad.arcPickR = 1.0; a.cad.arcPickLarge = false;
        a.cad.refreshCard();
        android.graphics.Point pa = new android.graphics.Point(), pb = new android.graphics.Point();
        org.osmdroid.views.Projection pr = a.map.getProjection();
        pr.toPixels(new GeoPoint(A[0], A[1]), pa); pr.toPixels(new GeoPoint(B[0], B[1]), pb);
        float tx = (pa.x + pb.x) / 2f, ty = Math.min(pa.y, pb.y) - 140;
        tap(tx, ty);
        assertEquals("one arc is created", 1, s.lines.size());
        assertEquals("the side pick ends", 0, a.cad.arcSidePick);
        assertTrue("the draft is cleared, no third point", a.cad.draft.isEmpty());
        Store.SLine l = s.lines.get(0);
        assertEquals("the typed radius is kept", 1.0, CadUi.arcRadius(l), 0.02);
        assertTrue("the arc bulges to the side that was tapped (above the chord)", l.pts.get(1)[1] > 2734000);
        assertEquals("and still starts on the first point", 553000, l.pts.get(0)[0], 0.01);
        assertEquals("and ends on the second", 553001.999, l.pts.get(2)[0], 0.01);
        double[] mid = Crs.fromKey(s.crsKey()).toLatLon(553001, 2734000 - 3.0);
        a.map.getController().setZoom(20.0); a.map.getController().setCenter(new GeoPoint(mid[0], mid[1]));
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        shot(a.getWindow().getDecorView(), "arc-tap-side-93", 1080, 2280);
    }
    @Test public void theSmallestRadiusKeepsItsSideAndSize() {
        setup();
        Crs c = Crs.fromKey(s.crsKey());
        for (int side : new int[]{1, -1}) for (boolean large : new boolean[]{false, true}) {
            s.lines.clear();
            a.cad.setMode(CadUi.ARC); a.cad.arcRadius = true; a.cad.draft.clear();
            double[] A = c.toLatLon(553000, 2734000), B = c.toLatLon(553001.999, 2734000);
            a.cad.draft.add(new double[]{A[0], A[1]}); a.cad.draft.add(new double[]{B[0], B[1]});
            a.cad.finishArcRadius(1.0, large, side);
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
            assertEquals("one arc for side " + side + " large " + large, 1, s.lines.size());
            Store.SLine l = s.lines.get(0);
            assertEquals("radius kept", 1.0, CadUi.arcRadius(l), 0.01);
            assertEquals("side kept", side, CadUi.arcSide(l));
            assertEquals("size kept", large, CadUi.arcIsLarge(l));
            assertEquals("the arc starts on the first picked point", 553000, l.pts.get(0)[0], 0.01);
            assertEquals("and ends on the second", 553001.999, l.pts.get(2)[0], 0.01);
        }
    }
    @Test public void theRadiusOnTheCardCanBeEdited() throws Exception {
        setup();
        a.cad.setMode(CadUi.ARC); a.cad.arcRadius = true;
        Crs c = Crs.fromKey(s.crsKey());
        double[] A = c.toLatLon(553000, 2734000), B = c.toLatLon(553040, 2734000);
        a.cad.draft.add(new double[]{A[0], A[1]}); a.cad.draft.add(new double[]{B[0], B[1]});
        a.cad.finishArcRadius(30.0, false);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        Store.SLine l = s.lines.get(0);
        double[] e0 = l.pts.get(0).clone(), e2 = l.pts.get(2).clone();
        assertEquals(30.0, CadUi.arcRadius(l), 0.01);
        assertFalse(CadUi.arcIsLarge(l));

        assertTrue("a bigger radius is accepted", a.cad.applyArcRadius(l, 50.0, false));
        assertEquals("the card's radius changes", 50.0, CadUi.arcRadius(l), 0.01);
        assertEquals("the start stays put", e0[0], l.pts.get(0)[0], 1e-9);
        assertEquals("the end stays put", e2[1], l.pts.get(2)[1], 1e-9);
        assertTrue("it is still a real arc", DrawGeo.arc3(l.pts.get(0)[0], l.pts.get(0)[1], l.pts.get(1)[0], l.pts.get(1)[1], l.pts.get(2)[0], l.pts.get(2)[1]) != null);

        assertFalse("a radius under half the chord is refused", a.cad.applyArcRadius(l, 5.0, false));
        assertEquals("the refused value changes nothing", 50.0, CadUi.arcRadius(l), 0.01);
    }

    @Test public void theRadiusFieldOnTheCardIsTappable() throws Exception {
        setup();
        a.cad.setMode(CadUi.ARC); a.cad.arcRadius = true;
        Crs c = Crs.fromKey(s.crsKey());
        double[] A = c.toLatLon(553000, 2734000), B = c.toLatLon(553040, 2734000);
        a.cad.draft.add(new double[]{A[0], A[1]}); a.cad.draft.add(new double[]{B[0], B[1]});
        a.cad.finishArcRadius(30.0, false);
        a.cad.refreshCard();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        View radField = findLabeled(a.cad.card, "نصف القطر");
        assertNotNull("the card shows a radius field", radField);
        View holder = (View) radField.getParent();
        assertTrue("the radius field reacts to a tap", holder.performClick());
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertNotNull("tapping the radius opens the radius editor", org.robolectric.shadows.ShadowDialog.getLatestDialog());
    }
    /** The line's length in the project's own units, straight from its stored points. */
    private double len(Store.SLine l) {
        double s = 0;
        for (int i = 1; i < l.pts.size(); i++) s += Math.hypot(l.pts.get(i)[0] - l.pts.get(i - 1)[0], l.pts.get(i)[1] - l.pts.get(i - 1)[1]);
        return s;
    }
    private View findLabeled(View v, String text) {
        if (v instanceof android.widget.TextView && text.contentEquals(((android.widget.TextView) v).getText())) return v;
        if (v instanceof android.view.ViewGroup) { android.view.ViewGroup g = (android.view.ViewGroup) v; for (int i = 0; i < g.getChildCount(); i++) { View r = findLabeled(g.getChildAt(i), text); if (r != null) return r; } }
        return null;
    }

    @Test public void theShapeCardIsCompact() throws Exception {
        setup();
        a.cad.setMode(CadUi.ARC); a.cad.arcRadius = true;
        Crs c = Crs.fromKey(s.crsKey());
        double[] A = c.toLatLon(553000, 2734000), B = c.toLatLon(553040, 2734000);
        a.cad.draft.add(new double[]{A[0], A[1]}); a.cad.draft.add(new double[]{B[0], B[1]});
        a.cad.finishArcRadius(30.0, false);
        a.cad.refreshCard();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        View v = a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, 1080, 2280);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        View cardView = a.cad.card;
        cardView.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.AT_MOST));
        int h = cardView.getMeasuredHeight();
        System.out.println("shape card height: " + h + " px of 2280");
        assertTrue("the card is visible", h > 0);
        assertTrue("the properties card is back to its original height (" + h + " px)", h > 830);   // the shrink was reverted (Basem, Dec 29)
    }

    /** A plain diagram of the fixed geometry: same two points, same 30 m radius, one arc on each side. */
    @Test public void sideDiagram() throws Exception {
        double ax = 0, ay = 0, bx = 40, by = 0, r = 30;
        File dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        int W = 1000, H = 760;
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b); cv.drawColor(0xFFF7F5EC);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        float sx = 18f, ox = W / 2f - 20 * sx, oy = H / 2f;
        android.graphics.Path chord = new android.graphics.Path();
        chord.moveTo(ox + (float) ax * sx, oy); chord.lineTo(ox + (float) bx * sx, oy);
        p.setStyle(android.graphics.Paint.Style.STROKE); p.setStrokeWidth(5); p.setColor(0xFF9AA5AD); cv.drawPath(chord, p);
        int[] cols = {0xFF4C88C8, 0xFF2FA84F};
        for (int i = 0; i < 2; i++) {
            double[] seg = DrawGeo.arcMidFromChord(ax, ay, bx, by, r, false, i == 0 ? 1 : -1);
            List<double[]> pts = DrawGeo.arcTessellate(ax, ay, seg[0], seg[1], bx, by);
            android.graphics.Path path = new android.graphics.Path();
            for (int k = 0; k < pts.size(); k++) {
                float x = ox + (float) pts.get(k)[0] * sx, y = oy - (float) pts.get(k)[1] * sx;
                if (k == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            p.setStyle(android.graphics.Paint.Style.STROKE); p.setStrokeWidth(7); p.setColor(cols[i]); cv.drawPath(path, p);
            p.setStyle(android.graphics.Paint.Style.FILL); cv.drawCircle(ox + (float) seg[0] * sx, oy - (float) seg[1] * sx, 9, p);
        }
        p.setColor(0xFF1B2733); p.setStyle(android.graphics.Paint.Style.FILL); p.setTextSize(30);
        cv.drawCircle(ox, oy, 8, p); cv.drawCircle(ox + (float) bx * sx, oy, 8, p);
        cv.drawText("A", ox - 30, oy + 40, p); cv.drawText("B", ox + (float) bx * sx + 12, oy + 40, p);
        cv.drawText("radius 30 m, chord 40 m - each side gives an 83.6 deg arc", 40, H - 60, p);
        p.setTextSize(34); p.setColor(0xFF4C88C8); cv.drawText("right / يمين", 40, 60, p);
        p.setColor(0xFF2FA84F); cv.drawText("left / يسار", 40, 110, p);
        try (FileOutputStream o = new FileOutputStream(new File(dir, "arc89-9-sides.png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    @Test public void pictures() throws Exception {
        setup();
        a.cad.drawSheet();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        shot(a.getWindow().getDecorView(), "arc89-1-tools", 1080, 2280);
        if (a.cad.drawRow != null) shotNatural(a.cad.drawRow, "arc89-5-tools-grid", 1000);   // the tool grid itself, with every icon
        a.cad.hideDrawRow();
        a.cad.setMode(CadUi.ARC); a.cad.arcRadius = true;
        Crs c = Crs.fromKey(s.crsKey());
        double[] A = c.toLatLon(553000, 2734000), B = c.toLatLon(553040, 2734000);
        a.cad.draft.add(new double[]{A[0], A[1]}); a.cad.draft.add(new double[]{B[0], B[1]});
        a.cad.arcRadiusPrompt();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        View dlg = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        shotNatural(dlg, "arc89-2-radius", 1080);
        a.cad.finishArcRadius(30.0, false);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        shot(a.getWindow().getDecorView(), "arc89-3-arc", 1080, 2280);
        a.cad.editArcRadius(s.lines.get(0));
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        View radDlg = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        shotNatural(radDlg, "arc89-4-editradius", 1080);
        Store.SLine ln = new Store.SLine(); ln.crs = s.crsKey(); ln.layer = "DRAW"; ln.kind = "";
        double[] A2 = c.toLatLon(553000, 2734000), B2 = c.toLatLon(553020, 2734000);
        ln.pts.add(c.fromLatLon(A2[0], A2[1])); ln.pts.add(c.fromLatLon(B2[0], B2[1])); s.lines.add(ln);
        a.cad.lengthDialog(ln);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        View lenDlg = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        shotNatural(lenDlg, "arc89-6-length", 1080);
        if (org.robolectric.shadows.ShadowDialog.getLatestDialog() != null) org.robolectric.shadows.ShadowDialog.getLatestDialog().dismiss();
        a.cad.setMode(CadUi.LINE); a.cad.curveDraw = true; a.cad.refreshCard();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        shot(a.getWindow().getDecorView(), "arc89-8-curved", 1080, 2280);
        a.cad.setMode(CadUi.SELECT);
        a.cad.selKind = 1; a.cad.selIdx = 0; a.cad.selSet.add(0); a.cad.selSet.add(1); a.cad.selSet.add(2);
        a.cad.refreshCard();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        shot(a.getWindow().getDecorView(), "arc89-7-multi", 1080, 2280);
    }
}
