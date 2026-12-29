// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;

/** 1.0.38 layout pass (Basem, Dec 12): the Draw Add point action sits full-width under its icon row, the corner
    review prompt spans the card above Confirm/Cancel, and no button in the touched panels clips or ellipsizes its
    label in English or Arabic at normal or large text. renders() emits the actual panels; fit() asserts. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Fit38Test {
    private File dir;
    private void layout(MainActivity a) { View v = a.getWindow().getDecorView(); v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1080, 2280); }
    private Bitmap draw(View v) { Bitmap b = Bitmap.createBitmap(1080, 2280, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b)); return b; }
    private void save(Bitmap b, String name) throws Exception { try (FileOutputStream o = new FileOutputStream(new File(dir, name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); } }
    private void shot(MainActivity a, String name) throws Exception { layout(a); save(draw(a.getWindow().getDecorView()), name); }
    private void shotDialog(MainActivity a, String name) throws Exception {
        layout(a); Bitmap b = draw(a.getWindow().getDecorView()); Canvas c = new Canvas(b); c.drawColor(Color.argb(150, 0, 0, 0));
        Dialog d = ShadowDialog.getLatestDialog(); assertNotNull(d); View dv = d.getWindow().getDecorView();
        int w = 1080; dv.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.AT_MOST));
        dv.layout(0, 0, w, dv.getMeasuredHeight()); c.save(); c.translate(0, 2280 - dv.getMeasuredHeight()); dv.draw(c); c.restore();
        save(b, name);
    }
    private void at(MainActivity a, double e, double n) { double[] ll = Crs.fromKey("UTM:38").toLatLon(e, n); a.map.getController().setCenter(new GeoPoint(ll[0], ll[1])); layout(a); a.cad.moved(); }
    private TextView find(View v, String text) {
        if (v instanceof TextView && v.isShown() && ((TextView) v).getText().toString().equals(text)) return (TextView) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { TextView t = find(((ViewGroup) v).getChildAt(i), text); if (t != null) return t; }
        return null;
    }
    private static void buttons(View v, List<Button> out) {
        if (v instanceof Button && v.isShown()) out.add((Button) v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) buttons(((ViewGroup) v).getChildAt(i), out);
    }
    private static View byDesc(View root, String desc) {
        if (root == null) return null;
        if (desc.equals(root.getContentDescription())) return root;
        if (root instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) root).getChildCount(); i++) { View f = byDesc(((ViewGroup) root).getChildAt(i), desc); if (f != null) return f; }
        return null;
    }
    /** The Dec 12 guard: every visible button shows its whole label - no ellipsis, no vertical clipping. */
    private static void assertNoClip(View root, String where) {
        List<Button> bs = new ArrayList<>(); buttons(root, bs);
        assertFalse(where + ": no buttons found", bs.isEmpty());
        for (Button b : bs) {
            Layout l = b.getLayout(); assertNotNull(where + ": " + b.getText() + " not laid out", l);
            for (int i = 0; i < l.getLineCount(); i++) assertEquals(where + ": " + b.getText() + " ellipsized on line " + i, 0, l.getEllipsisCount(i));
            assertTrue(where + ": " + b.getText() + " clipped vertically (" + b.getHeight() + "px for " + (l.getHeight() + b.getTotalPaddingTop() + b.getTotalPaddingBottom()) + "px of text)",
                b.getHeight() + 1 >= l.getHeight() + b.getTotalPaddingTop() + b.getTotalPaddingBottom());
        }
    }

    @Test public void renderEnglish() throws Exception { run("en", 1f, true, false); }
    @Test public void renderArabic() throws Exception { run("ar", 1f, true, false); }
    @Test public void fitEnglish() throws Exception { run("en", 1f, false, true); }
    @Test public void fitArabic() throws Exception { run("ar", 1f, false, true); }
    @Test public void fitLargeEnglish() throws Exception { run("en", 1.3f, true, true); }
    @Test public void fitLargeArabic() throws Exception { run("ar", 1.3f, true, true); }

    private void run(String lang, float fontScale, boolean shots, boolean asserts) throws Exception {
        dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        android.content.Context c = RuntimeEnvironment.getApplication();
        File[] old = new File(c.getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", lang).putString("theme", "dark").putString("map", "street").commit();
        if (fontScale != 1f) RuntimeEnvironment.setFontScale(fontScale);
        org.robolectric.android.controller.ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = controller.get(); Store s = a.store;
        try {
        String pre = "fit-" + lang + (fontScale > 1 ? "-big" : "") + "-";
        String[][] d = {{"A1", "553000", "2734000"}, {"A2", "553060", "2734010"}, {"A3", "553070", "2734070"}, {"A4", "553005", "2734060"}};
        for (String[] r : d) { Store.SPoint p = new Store.SPoint(); p.name = r[0]; p.e = Double.parseDouble(r[1]); p.n = Double.parseDouble(r[2]); p.crs = "UTM:38"; s.points.add(p); }
        s.save(); a.afterEdit(); a.map.getController().setZoom(19.0);
        // 1. Draw line: Add point full-width under the undo/magnet/done icon row
        a.cad.setMode(CadUi.LINE);
        at(a, 553010, 2734020); a.cad.addVertex(); at(a, 553045, 2734025); a.cad.addVertex(); at(a, 553055, 2734050);
        layout(a);
        if (asserts) {
            View add = byDesc(a.cad.card, lang.equals("ar") ? "إضافة نقطة" : "Add point");
            assertNotNull("the + button is on the card", add);
            assertSame("the + button lives in the action row", a.cad.card.getChildAt(a.cad.card.getChildCount() - 1), add.getParent());
            List<Button> cardBtns = new ArrayList<>(); buttons(a.cad.card, cardBtns);
            if (!cardBtns.isEmpty()) assertNoClip(a.cad.card, pre + "draw");   // the line card is icons only now (Basem, Dec 30)
        }
        if (shots) shot(a, pre + "1draw_add_point");
        a.cad.done(); assertEquals(1, s.lines.size());
        // 2. Rectangle after the first corner: typed width/length rows + full-width label action
        a.cad.setMode(CadUi.RECT); at(a, 553020, 2734030); a.cad.addVertex(); at(a, 553050, 2734050);
        layout(a); if (asserts) assertNoClip(a.cad.card, pre + "rect");
        if (shots) shot(a, pre + "2rect_typed");
        a.cad.setMode(CadUi.SELECT);
        // 3. Circle after the centre: typed radius field above its action
        a.cad.setMode(CadUi.CIRCLE); at(a, 553035, 2734035); a.cad.addVertex(); at(a, 553050, 2734050);
        layout(a); if (asserts) assertNoClip(a.cad.card, pre + "circle");
        if (shots) shot(a, pre + "3circle_typed");
        a.cad.setMode(CadUi.SELECT);
        // 4. Measure entry, then the measured result row
        a.cad.setMode(CadUi.MEASURE);
        at(a, 553010, 2734020); a.cad.addVertex(); at(a, 553055, 2734020); a.cad.addVertex();
        layout(a); if (asserts) assertNoClip(a.cad.card, pre + "measure-entry");
        at(a, 553055, 2734058); a.cad.addVertex(); a.cad.done();
        layout(a); if (asserts) assertNoClip(a.cad.card, pre + "measure-result");
        if (shots) shot(a, pre + "4measure_result");
        a.cad.setMode(CadUi.SELECT);
        // 5. Vertex edit: Done / Insert after / Delete
        a.cad.selKind = 1; a.cad.selIdx = 0; a.cad.editAction("vert", s.lines.get(0));
        layout(a); if (asserts) assertNoClip(a.cad.card, pre + "vertex");
        if (shots) shot(a, pre + "5vertex");
        a.cad.setMode(CadUi.SELECT);
        // 6. Second line, then the corner review card: prompt full width over Confirm/Cancel
        a.cad.setMode(CadUi.LINE); at(a, 553045, 2734045); a.cad.addVertex(); at(a, 553045, 2734030); a.cad.addVertex(); a.cad.done();   // 5 m gap to the first line's last vertex, same geometry as Corner2Test
        assertEquals(2, s.lines.size());
        a.cad.startCornerOp(2, 2); a.cad.cornerPick(1, true); a.cad.cornerPick(0, true);
        assertEquals(2, a.cad.cornerStage);
        a.cad.refreshCard(); layout(a);
        if (asserts) {
            TextView msg = find(a.cad.card, lang.equals("ar") ? "راجع المعاينة ثم أكد" : "Review the preview, then confirm"); assertNotNull(msg);
            assertSame("review prompt must span the card above the buttons", a.cad.card, msg.getParent());
            TextView confirm = find(a.cad.card, lang.equals("ar") ? "تأكيد" : "Confirm"); assertNotNull(confirm);
            assertTrue(confirm.getParent() instanceof LinearLayout);
            assertEquals(LinearLayout.HORIZONTAL, ((LinearLayout) confirm.getParent()).getOrientation());
            assertNoClip(a.cad.card, pre + "corner");
        }
        if (shots) shot(a, pre + "6corner_review");
        a.cad.cornerReset(); a.cad.setMode(CadUi.SELECT);
        // 7. Batch properties sheet footer
        a.cad.selKind = 1; a.cad.selIdx = 0;
        Method bp = CadUi.class.getDeclaredMethod("linePropertiesSheet"); bp.setAccessible(true); bp.invoke(a.cad);
        Dialog dlg = ShadowDialog.getLatestDialog(); assertNotNull(dlg);
        View dv = dlg.getWindow().getDecorView();
        dv.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.AT_MOST));
        dv.layout(0, 0, 1080, dv.getMeasuredHeight());
        if (asserts) assertNoClip(dv, pre + "batch");
        if (shots) shotDialog(a, pre + "7batch_properties");
        dlg.dismiss();
        } finally {
            controller.pause().stop().destroy();
        }
    }
}
