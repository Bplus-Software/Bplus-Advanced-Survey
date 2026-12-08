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
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Set;

/** Emulator renders for the 1.0.9 points features: point edit sheet, multi-select mode + bar, bulk code dialog, scoped export sheet. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PointEditShotTest {
    @Test public void shots() throws Exception { run("ar", "dark", "ar-dark-"); run("en", "light", "en-light-"); }

    @SuppressWarnings("unchecked")
    private void run(String lang, String theme, String pre) throws Exception {
        File dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        File[] old = new File(org.robolectric.RuntimeEnvironment.getApplication().getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", lang).putString("theme", theme).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        Field sf = MainActivity.class.getDeclaredField("store"); sf.setAccessible(true);
        Store s = (Store) sf.get(a);
        String[] codes = {"FEN", "TREE", "", ""};
        for (int i = 1; i <= 4; i++) { Store.SPoint p = new Store.SPoint(); p.name = "P" + i; p.e = 553000 + i * 31; p.n = 2734000 + i * 17; p.z = 600; p.hasZ = true; p.crs = "UTM:38"; p.code = codes[i - 1]; s.points.add(p); }
        Method ra = MainActivity.class.getDeclaredMethod("refreshAll"); ra.setAccessible(true); ra.invoke(a);
        Method st = MainActivity.class.getDeclaredMethod("showTab", int.class); st.setAccessible(true); st.invoke(a, 1);
        if (lang.equals("ar")) a.getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL); // what a real RTL device does

        // 1. point edit sheet (via the row pencil)
        Method ps = MainActivity.class.getDeclaredMethod("pointSheet", int.class); ps.setAccessible(true); ps.invoke(a, 1);
        shotDlg(dir, pre + "point_sheet");

        // 2. multi-select mode: check circles + bottom action bar
        Field mm = MainActivity.class.getDeclaredField("msMode"); mm.setAccessible(true); mm.setBoolean(a, true);
        Field msf = MainActivity.class.getDeclaredField("msSel"); msf.setAccessible(true);
        Set<Integer> sel = (Set<Integer>) msf.get(a); sel.add(0); sel.add(2);
        Method rp = MainActivity.class.getDeclaredMethod("refreshPoints"); rp.setAccessible(true); rp.invoke(a);
        shot(a.getWindow().getDecorView(), dir, pre + "ms_list");

        // 3. bulk code dialog
        Method mc = MainActivity.class.getDeclaredMethod("msCode"); mc.setAccessible(true); mc.invoke(a);
        shotDlg(dir, pre + "ms_code");

        // 4. export sheet scoped to the selected points
        Method me = MainActivity.class.getDeclaredMethod("msExport"); me.setAccessible(true); me.invoke(a);
        shotDlg(dir, pre + "ms_export");
    }

    private static void shotDlg(File dir, String n) throws Exception {
        android.app.Dialog d = ShadowDialog.getLatestDialog();
        if (d == null) throw new IllegalStateException("no dialog for " + n);
        shot(d.getWindow().getDecorView(), dir, n);
    }

    private static void shot(View v, File dir, String n) throws Exception {
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.AT_MOST));
        int hh = Math.max(v.getMeasuredHeight(), 100); v.layout(0, 0, 1080, hh);
        Bitmap b = Bitmap.createBitmap(1080, hh, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File(dir, n + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}
