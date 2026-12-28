// B+ GeoCAD Studio - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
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

/** The app's new name, on the About card and under the launcher icon (Basem, Dec 29). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class RenameShotTest {
    private static void layout(MainActivity a) {
        View v = a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, 1080, 2280);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    }
    private static TextView find(View v, String text) {
        if (v instanceof TextView && text.equals(((TextView) v).getText().toString())) return (TextView) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { TextView t = find(((ViewGroup) v).getChildAt(i), text); if (t != null) return t; }
        return null;
    }

    @Test public void theNewNameIsOnTheAboutCardAndFitsUnderTheIcon() throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "ar").putString("theme", "light").commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); layout(a);
        Method m = MainActivity.class.getDeclaredMethod("aboutDialog"); m.setAccessible(true); m.invoke(a);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        Dialog d = ShadowDialog.getLatestDialog(); assertNotNull("about opened", d);
        View dv = d.getWindow().getDecorView();
        dv.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.AT_MOST));
        int h = Math.max(dv.getMeasuredHeight(), 200);
        dv.layout(0, 0, 1080, h);
        assertNotNull("the About card carries the new name", find(dv, "B+ GeoCAD Studio  " + BuildConfig.VERSION_NAME));

        int cell = 360, icon = (int) (48 * 3f);
        Bitmap sheet = Bitmap.createBitmap(cell * 3, cell + 40, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(sheet); canvas.drawColor(0xFF20303C);
        android.graphics.drawable.Drawable launcher = c.getDrawable(c.getApplicationInfo().icon);
        if (launcher == null) launcher = c.getDrawable(R.drawable.ic_launcher_background);   // Robolectric may not resolve the manifest icon here; the label is the check
        for (int i = 1; i <= 3; i++) {
            int cx = i * cell + cell / 2;
            if (launcher != null) { launcher.setBounds(cx - icon / 2, 20, cx + icon / 2, 20 + icon); launcher.draw(canvas); }
            String label = i == 1 ? "B+ Adv Survey" : i == 2 ? "B+ GeoCAD" : i == 3 ? "B+ GeoCAD Studio" : "App " + i;
            TextPaint tp = new TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            tp.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL)); tp.setTextSize(13 * 3f); tp.setColor(Color.WHITE); tp.setTextAlign(android.graphics.Paint.Align.CENTER);
            float w = tp.measureText(label);
            canvas.drawText(label, cx, 20 + icon + 34, tp);
            float room = cell - 24;
            System.out.println("label width: " + label + " = " + Math.round(w) + " px (cell room " + Math.round(room) + ")");
            if (i == 2) {   // the new launcher label must be no wider than the one that ships today, or it would be cut where that one is not
                float shipped = tp.measureText("B+ Adv Survey");
                assertTrue("the new launcher label is no wider than the shipped one: " + Math.round(w) + " <= " + Math.round(shipped), w <= shipped);
            }
        }
        String dir = System.getProperty("shots", "/tmp/shots"); new File(dir).mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(dir, "rename-about.png"))) { Bitmap b = Bitmap.createBitmap(1080, h, Bitmap.Config.ARGB_8888); Canvas cb = new Canvas(b); cb.drawColor(a.ui.bg); dv.draw(cb); b.compress(Bitmap.CompressFormat.PNG, 100, o); }
        try (FileOutputStream o = new FileOutputStream(new File(dir, "rename-launcher.png"))) { sheet.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}
