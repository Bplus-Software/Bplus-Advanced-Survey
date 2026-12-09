// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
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
import org.robolectric.shadows.ShadowDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class R12ShotTest {
    private File dir;
    private void layout(MainActivity a) { View v = a.getWindow().getDecorView(); v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1080, 2280); }
    private void save(Bitmap b, String name) throws Exception { try (FileOutputStream o = new FileOutputStream(new File(dir, name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); } }
    private void shot(MainActivity a, String name) throws Exception {
        a.refreshAll(); layout(a); Bitmap b = Bitmap.createBitmap(1080, 2280, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); a.getWindow().getDecorView().draw(c);
        int[] loc = new int[2]; a.map.getLocationInWindow(loc); c.save(); c.translate(loc[0], loc[1]);   // map tiles need the network, so only the drawn overlays are added on top of the plain background
        for (org.osmdroid.views.overlay.Overlay o : a.map.getOverlays()) o.draw(c, a.map, false);
        c.restore(); save(b, name);
        StringBuilder sb = new StringBuilder("map " + a.map.getWidth() + "x" + a.map.getHeight() + " loc " + loc[0] + "," + loc[1] + " overlays:");
        for (org.osmdroid.views.overlay.Overlay o : a.map.getOverlays()) sb.append(" ").append(o.getClass().getSimpleName()).append(o.isEnabled());
        System.out.println("R12DBG " + sb);
    }
    private void shotDialog(MainActivity a, String name) throws Exception {
        layout(a); Bitmap b = Bitmap.createBitmap(1080, 2280, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); a.getWindow().getDecorView().draw(c); c.drawColor(Color.argb(150, 0, 0, 0));
        Dialog d = ShadowDialog.getLatestDialog(); assertNotNull(d); View dv = d.getWindow().getDecorView();
        dv.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.AT_MOST));
        dv.layout(0, 0, 1080, dv.getMeasuredHeight()); c.save(); c.translate(0, 2280 - dv.getMeasuredHeight()); dv.draw(c); c.restore(); save(b, name);
    }
    private MainActivity start(String lang, String theme) {
        dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        android.content.Context c = RuntimeEnvironment.getApplication();
        File[] old = new File(c.getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", lang).putString("theme", theme).putString("map", "street").commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); layout(a);
        double[] ll = Crs.fromKey(a.store.crsKey()).toLatLon(553030, 2734035); a.map.getController().setCenter(new GeoPoint(ll[0], ll[1])); a.map.getController().setZoom(18.0); layout(a);
        Store.SPoint p0 = new Store.SPoint(); p0.name = "A1"; p0.e = 553005; p0.n = 2734010; p0.crs = a.store.crsKey(); a.store.points.add(p0); a.refreshAll(); layout(a);
        return a;
    }
    private static Store.SLine square() {
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.layer = "BOUNDARY"; l.closed = true;
        l.pts.add(new double[]{553010, 2734015}); l.pts.add(new double[]{553050, 2734015}); l.pts.add(new double[]{553050, 2734055}); l.pts.add(new double[]{553010, 2734055}); return l;
    }

    @Test public void cloudOptionsSheetAndCreate() throws Exception {
        for (String lang : new String[]{"ar", "en"}) {
            MainActivity a = start(lang, lang.equals("ar") ? "light" : "dark"); a.store.crsKey();
            Store.SLine src = square(); src.crs = a.store.crsKey(); a.store.lines.add(src);
            java.lang.reflect.Method m = a.cad.getClass().getDeclaredMethod("cloudOptions", Store.SLine.class); m.setAccessible(true);
            m.invoke(a.cad, src); shotDialog(a, "r12-cloud-options-" + lang);
            a.cad.cloudFrom(src, 0, true, 0, "REV", false);
            assertEquals(1, a.store.lines.size()); Store.SLine c = a.store.lines.get(0);
            assertTrue(c.isCloud()); assertEquals("REV", c.layer); assertTrue(c.pts.size() > 4);
            assertTrue(a.store.canUndo()); assertTrue(a.store.undo()); assertEquals(1, a.store.lines.size()); assertFalse(a.store.lines.get(0).isCloud());
            a.cad.cloudFrom(src, 2, false, 3, null, true); assertEquals(2, a.store.lines.size());
            shot(a, "r12-cloud-map-" + lang);
        }
    }
    @Test public void handlesRender() throws Exception {
        MainActivity a = start("ar", "light"); Store s = a.store;
        Store.SText x = new Store.SText(); x.crs = s.crsKey(); x.e = 553030; x.n = 2734035; x.text = "نص"; x.layer = "TEXT"; s.texts.add(x);
        Store.SLine c = new Store.SLine(); c.crs = s.crsKey(); c.layer = "DRAW"; c.closed = true; c.kind = "C"; c.pts.add(new double[]{553030, 2734035}); c.param = 20; s.lines.add(c);
        Store.SLine r = new Store.SLine(); r.crs = s.crsKey(); r.layer = "DRAW"; r.kind = "A"; r.pts.add(new double[]{553010, 2734015}); r.pts.add(new double[]{553030, 2734040}); r.pts.add(new double[]{553050, 2734015}); s.lines.add(r);
        a.cad.selKind = 2; a.cad.selIdx = 0; a.map.invalidate(); shot(a, "r12-text-select");
        a.cad.selKind = 1; a.cad.selIdx = 0; a.map.invalidate(); shot(a, "r12-circle-select");
        a.cad.selKind = 1; a.cad.selIdx = 1; a.map.invalidate(); shot(a, "r12-arc-select");
        a.cad.selKind = 1; a.cad.selIdx = 0; a.cad.editAction("rad", c); shotDialog(a, "r12-radius-dialog");
    }
}
