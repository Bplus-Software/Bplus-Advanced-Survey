// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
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
import org.robolectric.shadows.ShadowDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class CadUiTest {
    private File dir;
    private Bitmap draw(View v) { Bitmap b = Bitmap.createBitmap(1080, 2280, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b)); return b; }
    private void layout(MainActivity a) { View v = a.getWindow().getDecorView(); v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1080, 2280); }
    private void save(Bitmap b, String name) throws Exception { try (FileOutputStream o = new FileOutputStream(new File(dir, name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); } }
    private void shot(MainActivity a, String name) throws Exception { layout(a); save(draw(a.getWindow().getDecorView()), name); }
    private static void dialogDelete() { android.app.AlertDialog d = (android.app.AlertDialog) ShadowDialog.getLatestDialog(); d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick(); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); }   // dialog buttons dispatch through the main Handler
    private void shotDialog(MainActivity a, String name, boolean bottom) throws Exception {
        layout(a); Bitmap b = draw(a.getWindow().getDecorView()); Canvas c = new Canvas(b); c.drawColor(Color.argb(150, 0, 0, 0));
        Dialog d = ShadowDialog.getLatestDialog(); assertNotNull(d); View dv = d.getWindow().getDecorView();
        int w = bottom ? 1080 : (int) (1080 * 0.9f);
        dv.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.AT_MOST));
        dv.layout(0, 0, w, dv.getMeasuredHeight()); c.save(); c.translate((1080 - w) / 2f, bottom ? 2280 - dv.getMeasuredHeight() : (2280 - dv.getMeasuredHeight()) / 2f); dv.draw(c); c.restore();
        save(b, name);
    }
    private TextView find(View v, String text) {
        if (v instanceof TextView && v.isShown() && ((TextView) v).getText().toString().equals(text)) return (TextView) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { TextView t = find(((ViewGroup) v).getChildAt(i), text); if (t != null) return t; }
        return null;
    }
    private void at(MainActivity a, Store s, double e, double n) { double[] ll = Crs.fromKey("UTM:38").toLatLon(e, n); a.map.getController().setCenter(new GeoPoint(ll[0], ll[1])); layout(a); a.cad.moved(); }

    @Test public void shots() throws Exception { run("en", "dark", "en-dark-"); run("ar", "light", "ar-light-"); }

    private void run(String lang, String theme, String pre) throws Exception {
        dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        android.content.Context c = RuntimeEnvironment.getApplication();
        File[] old = new File(c.getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", lang).putString("theme", theme).putString("map", "street").commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); Store s = a.store;
        String[][] d = {{"A1", "553000", "2734000"}, {"A2", "553060", "2734010"}, {"A3", "553070", "2734070"}, {"A4", "553005", "2734060"}};
        for (String[] r : d) { Store.SPoint p = new Store.SPoint(); p.name = r[0]; p.e = Double.parseDouble(r[1]); p.n = Double.parseDouble(r[2]); p.crs = "UTM:38"; s.points.add(p); }
        Store.SLine bd = new Store.SLine(); bd.crs = "UTM:38"; bd.layer = "BOUNDARY"; bd.closed = true; for (String[] r : d) bd.pts.add(new double[]{Double.parseDouble(r[1]), Double.parseDouble(r[2])}); s.lines.add(bd);
        Store.SText tx = new Store.SText(); tx.crs = "UTM:38"; tx.e = 553030; tx.n = 2734035; tx.text = "Plot 7"; tx.layer = "TEXT"; s.texts.add(tx);
        s.save(); a.afterEdit(); a.map.getController().setZoom(19.0); at(a, s, 553035, 2734035);
        assertFalse(s.dirty);
        shot(a, pre + "1toolbar");
        // LINE
        a.cad.setMode(CadUi.LINE); assertTrue(a.cad.drawing());
        double[][] v = {{553010, 2734020}, {553045, 2734025}, {553055, 2734050}};
        for (double[] q : v) { at(a, s, q[0], q[1]); a.cad.addVertex(); }
        at(a, s, 553060, 2734010); // snaps to A2
        shot(a, pre + "2draw_line");
        a.cad.done(); assertEquals(2, s.lines.size()); assertTrue(s.dirty); assertEquals(1, a.cad.selKind);
        assertEquals("DRAW", s.lines.get(1).layer);
        shot(a, pre + "3shape_card");
        a.cad.editSheet(); shotDialog(a, pre + "4edit_sheet", true); ShadowDialog.getLatestDialog().dismiss();
        // vertex edit (approved Dec 8 flow): numbered handles, hit test, insert midpoint, delete guard, done
        at(a, s, 553040, 2734035);
        a.cad.selKind = 1; a.cad.selIdx = 1; a.cad.editAction("vert", s.lines.get(1));
        assertEquals(CadUi.VERTEX, a.cad.mode);
        shot(a, pre + "12vertex");
        Store.SLine vl = s.lines.get(1);
        double[] v0 = Crs.fromKey("UTM:38").toLatLon(vl.pts.get(0)[0], vl.pts.get(0)[1]);
        android.graphics.Point px = new android.graphics.Point(); a.map.getProjection().toPixels(new GeoPoint(v0[0], v0[1]), px);
        assertEquals(0, a.cad.hitVertex(vl, px.x, px.y));
        assertEquals(-1, a.cad.hitVertex(vl, px.x + 800, px.y + 800));
        TextView ins = find(a.getWindow().getDecorView(), lang.equals("ar") ? "إدراج بعده" : "Insert after"); assertNotNull(ins);
        ins.performClick(); assertEquals(4, vl.pts.size());
        TextView delV = find(a.getWindow().getDecorView(), lang.equals("ar") ? "حذف" : "Delete"); assertNotNull(delV);
        delV.performClick(); dialogDelete(); delV.performClick(); dialogDelete(); assertEquals(2, vl.pts.size()); delV.performClick(); assertEquals(2, vl.pts.size());   // third delete is blocked by the min-vertices guard
        TextView doneV = find(a.getWindow().getDecorView(), lang.equals("ar") ? "تم" : "Done"); assertNotNull(doneV);
        doneV.performClick(); assertEquals(CadUi.SELECT, a.cad.mode);
        // AREA
        a.cad.setMode(CadUi.AREA);
        double[][] w = {{553010, 2734020}, {553055, 2734020}, {553055, 2734058}, {553012, 2734055}};
        for (double[] q : w) { at(a, s, q[0], q[1]); a.cad.addVertex(); }
        at(a, s, 553030, 2734040); shot(a, pre + "5draw_area");
        a.cad.done(); assertTrue(s.lines.get(2).closed); assertEquals(3, s.lines.size());
        // MEASURE
        a.cad.setMode(CadUi.MEASURE);
        for (double[] q : w) { at(a, s, q[0], q[1]); a.cad.addVertex(); }
        a.cad.done(); shot(a, pre + "6measure");
        int n = s.lines.size(); a.cad.setMode(CadUi.SELECT); assertEquals(n, s.lines.size());   // measuring alone saves nothing
        // layers
        a.cad.layersSheet(); shotDialog(a, pre + "7layers", true); ShadowDialog.getLatestDialog().dismiss();
        s.hidden.add("BOUNDARY"); s.saveView(); assertTrue(s.dirty);
        // exit prompt
        assertTrue(s.dirty); a.onBackPressed(); shotDialog(a, pre + "8exit_prompt", false);
        TextView dont = find(ShadowDialog.getLatestDialog().getWindow().getDecorView(), lang.equals("ar") ? "عدم الحفظ" : "Don't save"); assertNotNull(dont);
        dont.performClick(); assertFalse(s.dirty); assertEquals(1, s.lines.size()); assertTrue(s.hidden.isEmpty());   // back to last saved
        // draw again then Save
        a.cad.setMode(CadUi.LINE); at(a, s, 553010, 2734020); a.cad.addVertex(); at(a, s, 553040, 2734030); a.cad.addVertex(); a.cad.done(); assertTrue(s.dirty);
        a.cad.clearSel(); a.onBackPressed();
        TextView save = find(ShadowDialog.getLatestDialog().getWindow().getDecorView(), lang.equals("ar") ? "حفظ" : "Save"); assertNotNull(save);
        save.performClick(); assertFalse(s.dirty); assertEquals(2, new Store(c).lines.size());
        // export choices
        s.srcUri = "content://example/doc/survey_malqa.dxf"; s.srcName = "survey_malqa.dxf";
        a.exportSheet(); shotDialog(a, pre + "9export_sheet", true); ShadowDialog.getLatestDialog().dismiss();
        a.confirmReplace(); shotDialog(a, pre + "10replace_confirm", false); ShadowDialog.getLatestDialog().dismiss();
        // tap selection of the boundary
        a.cad.setMode(CadUi.SELECT); a.cad.clearSel(); at(a, s, 553035, 2734035); shot(a, pre + "11final");
    }
}
