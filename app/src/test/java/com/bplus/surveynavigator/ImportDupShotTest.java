// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.RadioGroup;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.util.HashSet;

/** Emulator renders of the duplicate-number import dialog and its summary (approved mockup, Dec 8). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ImportDupShotTest {
    @Test public void shots() throws Exception { run("en"); run("ar"); }

    private static RadioGroup findRg(View v) {
        if (v instanceof RadioGroup) return (RadioGroup) v;
        if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) { RadioGroup r = findRg(((android.view.ViewGroup) v).getChildAt(i)); if (r != null) return r; }
        return null;
    }
    private void run(String lang) throws Exception {
        File dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        File[] old = new File(org.robolectric.RuntimeEnvironment.getApplication().getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", lang).putString("theme", "light").commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        java.lang.reflect.Field f = MainActivity.class.getDeclaredField("store"); f.setAccessible(true);
        Store s = (Store) f.get(a);
        for (int i = 1; i <= 156; i++) { Store.SPoint p = new Store.SPoint(); p.name = String.valueOf(i); p.e = 553000 + i; p.n = 2734000 + i; p.crs = "UTM:38"; s.points.add(p); }
        Importer.Result r = new Importer.Result();
        for (String n : new String[]{"5", "12", "27", "BM"}) { Importer.Pt p = new Importer.Pt(n, 553300, 2734300, 0); p.layer = "0"; r.points.add(p); }
        Method m = MainActivity.class.getDeclaredMethod("finishImportChecked", Importer.Result.class, String.class, java.util.Set.class, Crs.class);
        m.setAccessible(true); m.invoke(a, r, "survey.csv", new HashSet<String>() {{ add("0"); }}, Crs.fromKey("UTM:38"));
        View dv = ShadowDialog.getLatestDialog().getWindow().getDecorView();
        shot(dv, dir, lang + "-dup-dialog");
        RadioGroup rg = findRg(dv);
        if (rg != null && rg.getChildCount() > 1) { rg.check(rg.getChildAt(1).getId()); dv.post(() -> {}); }
        shot(dv, dir, lang + "-dup-dialog-from");
        // choose default (continue) and import: summary dialog
        if (rg != null) rg.check(rg.getChildAt(0).getId());
        ((android.app.AlertDialog) ShadowDialog.getLatestDialog()).getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        View sv = ShadowDialog.getLatestDialog().getWindow().getDecorView();
        shot(sv, dir, lang + "-dup-summary");
    }
    private static void shot(View v, File dir, String n) throws Exception {
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.AT_MOST));
        int w = Math.max(v.getMeasuredWidth(), 200), h = Math.max(v.getMeasuredHeight(), 200);
        v.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File(dir, n + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}
