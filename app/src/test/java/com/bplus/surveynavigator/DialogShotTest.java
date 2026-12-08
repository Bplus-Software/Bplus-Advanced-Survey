// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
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

/** Emulator renders: redesigned import summary (one fact per row) and the padded plain-message body. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class DialogShotTest {
    @Test public void shots() throws Exception { run("en"); run("ar"); }

    private void run(String lang) throws Exception {
        File dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        File[] old = new File(org.robolectric.RuntimeEnvironment.getApplication().getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", lang).putString("theme", "light").commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        java.lang.reflect.Field uf = MainActivity.class.getDeclaredField("ui"); uf.setAccessible(true);
        Ui ui = (Ui) uf.get(a);
        java.lang.reflect.Field sf = MainActivity.class.getDeclaredField("store"); sf.setAccessible(true);
        Store s = (Store) sf.get(a);
        Store.SPoint p = new Store.SPoint(); p.name = "1"; p.e = 553000; p.n = 2734000; p.crs = "UTM:38"; s.points.add(p);
        Method m = MainActivity.class.getDeclaredMethod("importSummaryView", String.class, int.class, int.class, int.class, int.class, int.class, int.class, int.class);
        m.setAccessible(true);
        View v = (View) m.invoke(a, "survey.csv", 50, 3, 0, 157, 36, 2, 5);
        if (lang.equals("ar")) v.setLayoutDirection(View.LAYOUT_DIRECTION_RTL); // what a real RTL device does
        ui.dlg(a).setTitle(ui.t("Import complete", "تم الاستيراد")).setView(v).setPositiveButton(ui.t("OK", "حسنًا"), null).show();
        shot(ShadowDialog.getLatestDialog().getWindow().getDecorView(), dir, lang + "-summary2");
        ui.dlg(a).setView(ui.msg(ui.t("Delete all points and lines in this project?", "حذف كل النقاط والخطوط في هذا المشروع؟")))
            .setPositiveButton(ui.t("Delete", "حذف"), null).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show();
        shot(ShadowDialog.getLatestDialog().getWindow().getDecorView(), dir, lang + "-msg-padded");
    }
    private static void shot(View v, File dir, String n) throws Exception {
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.AT_MOST));
        int w = Math.max(v.getMeasuredWidth(), 200), h = Math.max(v.getMeasuredHeight(), 200);
        v.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File(dir, n + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}
