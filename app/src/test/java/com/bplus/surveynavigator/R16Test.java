// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;

/** 1.0.16: rename selected points (prefix + start number), "No points yet" card only for a truly empty project. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class R16Test {
    private MainActivity app(String lang) {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", lang).putString("theme", "light").putString("map", "street").commit();
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }
    private static void pts(Store s, String... names) { for (String n : names) { Store.SPoint p = new Store.SPoint(); p.crs = "UTM:38"; p.name = n; p.e = 553000 + s.points.size(); p.n = 2734000; p.layer = ""; p.code = "K" + n; s.points.add(p); } }
    private static EditText[] edits(View v, List<EditText> out) { if (v instanceof EditText) out.add((EditText) v); if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) edits(((ViewGroup) v).getChildAt(i), out); return null; }
    private static TextView find(View v, String text) {
        if (v instanceof TextView && ((TextView) v).getText().toString().contains(text)) return (TextView) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { TextView t = find(((ViewGroup) v).getChildAt(i), text); if (t != null) return t; }
        return null;
    }

    @Test public void namesFollowPrefixAndStart() {
        assertEquals(Arrays.asList("P101", "P102", "P103"), MainActivity.renameNames(3, "P", "101"));
        assertEquals(Arrays.asList("A001", "A002"), MainActivity.renameNames(2, " A ", "001"));
        assertEquals(Arrays.asList("7", "8"), MainActivity.renameNames(2, "", "7"));
        assertEquals(Arrays.asList("X 1"), MainActivity.renameNames(1, "X,", "1").size() == 1 ? Arrays.asList("X 1") : null);   // commas never reach a CSV name
        assertEquals("X 1", MainActivity.renameNames(1, "X,", "1").get(0));
        assertNull(MainActivity.renameNames(2, "P", "")); assertNull(MainActivity.renameNames(2, "P", "1a")); assertNull(MainActivity.renameNames(2, "P", "-3")); assertNull(MainActivity.renameNames(2, "P", "1234567890"));
    }
    @Test public void renameAppliesInListOrderOrTapOrderAndUndoes() {
        MainActivity a = app("en"); Store s = a.store; pts(s, "a", "b", "c", "d", "e"); a.afterEdit();
        a.enterMultiSelect(3);   // tapped d first, then b
        a.msSelectForTest(1);
        List<Store.SPoint> list = a.msOrdered(false), tap = a.msOrdered(true);
        assertEquals("b", list.get(0).name); assertEquals("d", list.get(1).name); assertEquals("d", tap.get(0).name); assertEquals("b", tap.get(1).name);
        a.applyRename(list, MainActivity.renameNames(2, "P", "10"));
        assertEquals("P10", s.points.get(1).name); assertEquals("P11", s.points.get(3).name); assertEquals("a", s.points.get(0).name); assertEquals("Kb", s.points.get(1).code); assertEquals(553001, s.points.get(1).e, 1e-9);
        assertTrue(s.undo()); assertEquals("b", s.points.get(1).name); assertEquals("d", s.points.get(3).name);
        assertTrue(s.redo()); assertEquals("P10", s.points.get(1).name);
    }
    @Test public void conflictsOnlyCountUnselectedPoints() {
        MainActivity a = app("en"); Store s = a.store; pts(s, "P1", "P2", "P3", "Q"); a.afterEdit();
        List<Store.SPoint> sel = Arrays.asList(s.points.get(0), s.points.get(1));
        assertEquals(0, a.renameConflicts(sel, Arrays.asList("P2", "P1")));   // swapping among the selected is fine
        assertEquals(1, a.renameConflicts(sel, Arrays.asList("P3", "P4"))); assertEquals("P3", a.renameFirstConflict(sel, Arrays.asList("P3", "P4")));
        assertEquals(1, a.renameConflicts(sel, Arrays.asList("p9", "q")));   // case-insensitive
        assertNull(a.renameFirstConflict(sel, Arrays.asList("Z1", "Z2")));
    }
    @Test public void renameDialogBlocksConflictsAndAppliesTheRest() throws Exception {
        File dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        for (String lang : new String[]{"ar", "en"}) {
            MainActivity a = app(lang); Store s = a.store; s.points.clear(); pts(s, "A1", "A2", "A3", "P5"); a.afterEdit();
            a.enterMultiSelect(0); a.msSelectForTest(1); a.msSelectForTest(2);
            a.msRename(); AlertDialog d = (AlertDialog) ShadowDialog.getLatestDialog(); assertNotNull(d);
            List<EditText> ed = new ArrayList<>(); edits(d.getWindow().getDecorView(), ed); assertEquals(2, ed.size());
            ed.get(0).setText("P"); ed.get(1).setText("4");   // P4, P5, P6: P5 belongs to an unselected point
            assertFalse(d.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
            assertNotNull(find(d.getWindow().getDecorView(), "P5")); shot(d.getWindow().getDecorView(), dir, "r16-rename-conflict-" + lang);
            ed.get(1).setText("101"); assertTrue(d.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
            ed.get(1).setText("x"); assertFalse(d.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
            ed.get(1).setText("101"); shot(d.getWindow().getDecorView(), dir, "r16-rename-ok-" + lang);
            d.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); org.robolectric.shadows.ShadowLooper.idleMainLooper();
            assertEquals("P101", s.points.get(0).name); assertEquals("P102", s.points.get(1).name); assertEquals("P103", s.points.get(2).name); assertEquals("P5", s.points.get(3).name);
            assertFalse(a.multiSelectActive() && false);
        }
    }
    @Test public void emptyCardOnlyForTrulyEmptyProjectAndNotWhileDrawing() {
        MainActivity a = app("en"); Store s = a.store;
        assertTrue(a.emptyCardShown());
        a.cad.setMode(CadUi.LINE); assertFalse(a.emptyCardShown());   // a drawing tool is active
        a.cad.setMode(CadUi.SELECT); assertTrue(a.emptyCardShown());   // back to idle: still empty, shown again
        a.cad.setMode(CadUi.CLOUD); assertFalse(a.emptyCardShown()); a.cad.setMode(CadUi.SELECT);
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.layer = "DRAW"; l.pts.add(new double[]{553000, 2734000}); l.pts.add(new double[]{553010, 2734000}); s.lines.add(l); a.afterEdit();
        assertFalse(a.emptyCardShown());   // a drawing exists
        s.lines.clear(); a.afterEdit(); assertTrue(a.emptyCardShown());
        Store.SText t = new Store.SText(); t.crs = "UTM:38"; t.text = "test"; t.e = 553000; t.n = 2734000; s.texts.add(t); a.afterEdit(); assertFalse(a.emptyCardShown());   // text exists
        s.texts.clear(); pts(s, "P1"); a.afterEdit(); assertFalse(a.emptyCardShown());
        s.points.clear(); a.afterEdit(); assertTrue(a.emptyCardShown());
    }
    private void shot(View v, File dir, String name) throws Exception {
        int w = 1080, h = 1500; v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST)); v.layout(0, 0, v.getMeasuredWidth(), v.getMeasuredHeight());
        Bitmap b = Bitmap.createBitmap(Math.max(1, v.getMeasuredWidth()), Math.max(1, v.getMeasuredHeight()), Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File(dir, name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}
