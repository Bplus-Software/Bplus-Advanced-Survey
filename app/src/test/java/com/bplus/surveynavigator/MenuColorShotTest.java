// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;

/** Menu colour (Basem, Dec 28): the accent of the icons, buttons, sliders and switches inside the menus; the panel background stays the theme's. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MenuColorShotTest {
    private File dir;

    @Test public void accentReachesTheMenusButNeverThePanel() {
        for (String k : Ui.ACCENT_KEYS) {
            for (String th : new String[]{"light", "dark"}) {
                MainActivity a = open(k, th);
                int[] ac = Ui.accent(k);
                assertEquals("accent of " + k, ac[0], a.ui.primary);
                assertEquals("ink on the accent of " + k, ac[1], a.ui.onPrimary);
                assertEquals("accent as ink of " + k + " on the " + th + " theme", "dark".equals(th) ? ac[3] : ac[2], a.ui.primaryInk);
                int alpha = a.ui.card >>> 24;
                assertEquals("the panel background stays the theme's own", ("dark".equals(th) ? 0x1B232B : 0xFFFFFF) | (alpha << 24), a.ui.card);
            }
        }
    }

    @Test public void shots() throws Exception {
        dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        settings("yellow", "light"); settings("blue", "light"); settings("purple", "light");
        settings("blue", "dark"); menu("blue", "light"); menu("yellow", "light"); accentList("blue", "light");
    }

    private MainActivity open(String key, String theme) {
        android.content.Context c = RuntimeEnvironment.getApplication();
        File[] old = new File(c.getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        c.getSharedPreferences("sn", 0).edit().clear()
                .putString("lang", "ar").putString("theme", theme).putString("menuAccent", key).putString("map", "street").commit();
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    private void settings(String key, String theme) throws Exception {
        MainActivity a = open(key, theme);
        Method m = MainActivity.class.getDeclaredMethod("showTab", int.class); m.setAccessible(true); m.invoke(a, 3);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        View v = a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, 1080, 2280);
        Bitmap b = Bitmap.createBitmap(1080, 2280, Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        save(b, "menu-accent-settings-" + key + "-" + theme);
    }

    /** An open menu (the Layers card) on the app background, so the accent inside the panel is what the shot shows. */
    private void menu(String key, String theme) throws Exception {
        MainActivity a = open(key, theme);
        a.cad.layersSheet();
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        Dialog d = ShadowDialog.getLatestDialog();
        assertNotNull("the Layers menu opened", d);
        View dv = d.getWindow().getDecorView();
        dv.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.AT_MOST));
        int w = Math.max(dv.getMeasuredWidth(), 200), h = Math.max(dv.getMeasuredHeight(), 200);
        dv.layout(0, 0, w, h);
        int pad = 40;
        Bitmap b = Bitmap.createBitmap(w + pad * 2, h + pad * 2, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b); c.drawColor(a.ui.bg); c.translate(pad, pad);
        dv.draw(c);
        save(b, "menu-accent-menu-" + key + "-" + theme);
    }

    /** The «لون القوائم» dropdown open. */
    private void accentList(String key, String theme) throws Exception {
        MainActivity a = open(key, theme);
        Method tab = MainActivity.class.getDeclaredMethod("showTab", int.class); tab.setAccessible(true); tab.invoke(a, 3);
        Method m = MainActivity.class.getDeclaredMethod("menuAccentSheet"); m.setAccessible(true); m.invoke(a);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        Dialog d = ShadowDialog.getLatestDialog();
        assertNotNull("the colour list opened", d);
        View dv = d.getWindow().getDecorView();
        dv.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.AT_MOST));
        int h = Math.max(dv.getMeasuredHeight(), 200);
        dv.layout(0, 0, 1080, h);
        Bitmap b = Bitmap.createBitmap(1080, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b); c.drawColor(a.ui.bg); dv.draw(c);
        save(b, "menu-accent-list-" + key + "-" + theme);
    }

    private void save(Bitmap b, String name) throws Exception {
        try (FileOutputStream o = new FileOutputStream(new File(dir, name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}
