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

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w393dp-h851dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class AuditTest {
    @Test public void dialogs() throws Exception {
        String[][] combos = {{"en", "dark"}, {"en", "light"}, {"ar", "dark"}, {"ar", "light"}};
        for (String[] cb : combos) {
            android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
            c.getSharedPreferences("sn", 0).edit().putString("lang", cb[0]).putString("theme", cb[1]).putString("map", "street").commit();
            MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
            String[] names = {"aboutDialog", "styleDialog", "newFileDialog", "projectsSheet", "addManual", "newProjectSheet", "customCrs", "crsSheet", "optionSheet", "layersSheet", "exportSheet"};
            for (String n : names) {
                try {
                if (n.equals("newProjectSheet")) { Method m = MainActivity.class.getDeclaredMethod(n, String.class, String.class); m.setAccessible(true); m.invoke(a, "Site 1", "UTM:37"); }
                else if (n.equals("customCrs")) { for (Method m : MainActivity.class.getDeclaredMethods()) if (m.getName().equals(n)) { m.setAccessible(true); m.invoke(a, new Object[]{null}); } }
                else if (n.equals("crsSheet")) { for (Method m : MainActivity.class.getDeclaredMethods()) if (m.getName().equals(n)) { m.setAccessible(true); m.invoke(a, cb[0].equals("ar") ? "نظام الإحداثيات" : "Coordinate system", "UTM:37", null); } }
                else if (n.equals("optionSheet")) { for (Method m : MainActivity.class.getDeclaredMethods()) if (m.getName().equals(n)) { m.setAccessible(true); m.invoke(a, cb[0].equals("ar") ? "الدولة" : "Country", CrsCatalog.COUNTRY_CODES, cb[0].equals("ar") ? CrsCatalog.COUNTRY_AR : CrsCatalog.COUNTRY_EN, "SA", null); } }
                else if (n.equals("layersSheet")) { a.cad.layersSheet(); }
                else if (n.equals("findDlg")) { Method m = MainActivity.class.getDeclaredMethod("showFind"); m.setAccessible(true); m.invoke(a); }
                else { Method m = MainActivity.class.getDeclaredMethod(n); m.setAccessible(true); m.invoke(a); }
                } catch (Exception ex) { System.out.println("SKIP " + n + " " + ex); continue; }
                android.app.Dialog d = ShadowDialog.getLatestDialog();
                View v = d.getWindow().getDecorView();
                File dir = new File(System.getProperty("shots", "/tmp/audit")); dir.mkdirs();
                v.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2200, View.MeasureSpec.AT_MOST));
                int hh = Math.max(v.getMeasuredHeight(), 100); v.layout(0, 0, 1000, hh); v.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(hh + 40, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1000, hh + 40); hh += 40;
                Bitmap b = Bitmap.createBitmap(1000, hh, Bitmap.Config.ARGB_8888);
                Canvas cv = new Canvas(b); cv.drawColor(cb[1].equals("dark") ? 0xFF000000 : 0xFF888888); v.draw(cv);
                try (FileOutputStream o = new FileOutputStream(new File(dir, cb[0] + "-" + cb[1] + "-" + n + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
                d.dismiss();
            }
        }
    }
}
