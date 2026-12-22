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

/** 1.0.20 renders: + dropdown, attribution (i) card, style sheet with No Map first, follow button red glyph, settings grid row. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class R20ShotTest {
    @Test public void shots() throws Exception { run("ar", "light"); run("ar", "dark"); run("en", "light"); }

    private void run(String lang, String theme) throws Exception {
        File dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", lang).putString("theme", theme).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        String p = lang + "-" + theme + "-";
        View root = a.getWindow().getDecorView();
        root.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); root.layout(0, 0, 1080, 2280);
        a.addMenu(root.findViewWithTag("map-add"));
        shot(a.addPopup.getContentView(), dir, p + "dropdown");
        a.attrCard();
        shot(a.attrPopup.getContentView(), dir, p + "attr");
        a.styleDialog();
        shot(ShadowDialog.getLatestDialog().getWindow().getDecorView(), dir, p + "styles");
        a.locFab.performClick();
        shot(a.locFab, dir, p + "follow-on");
        a.locFab.performLongClick();
        shot(a.locFab, dir, p + "follow-locked");
        a.locFab.performClick();
        shot(a.locFab, dir, p + "follow-off");
        java.lang.reflect.Method bs = MainActivity.class.getDeclaredMethod("buildSettings"); bs.setAccessible(true);
        shot((View) bs.invoke(a), dir, p + "settings");
    }
    private static void shot(View v, File dir, String n) throws Exception {
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.AT_MOST));
        int w = Math.max(v.getMeasuredWidth(), 200), h = Math.max(v.getMeasuredHeight(), 200);
        v.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File(dir, n + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}
