// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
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

/** A points file offers the same three choices as a drawing, and a new project opens with its points (Basem, Dec 28). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PointsImportChoicesTest {
    private static void layout(MainActivity a) {
        View v = a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, 1080, 2280);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    }
    private static TextView find(View v, String text) {
        if (v instanceof TextView && v.isShown() && text.equals(((TextView) v).getText().toString())) return (TextView) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { TextView t = find(((ViewGroup) v).getChildAt(i), text); if (t != null) return t; }
        return null;
    }
    private static Importer.Result points() {
        Importer.Result r = new Importer.Result();
        double[][] p = {{553000, 2734000}, {553060, 2734010}, {553070, 2734070}};
        for (int i = 0; i < p.length; i++) r.points.add(new Importer.Pt("P" + (i + 1), p[i][0], p[i][1], 12.5).hasZ(true));
        return r;
    }

    @Test public void theChoicesSheetOffersViewCurrentAndNewProject() throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "ar").putString("theme", "light").commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); layout(a);
        Crs crs = Crs.fromKey("UTM:38");
        Method m = MainActivity.class.getDeclaredMethod("pointsDestinationSheet", Importer.Result.class, String.class, Crs.class);
        m.setAccessible(true); m.invoke(a, points(), "نقاط-المشروع.csv", crs);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        Dialog d = ShadowDialog.getLatestDialog();
        assertNotNull("the choices sheet opened", d);
        View dv = d.getWindow().getDecorView();
        dv.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.AT_MOST));
        int h = Math.max(dv.getMeasuredHeight(), 200);
        dv.layout(0, 0, 1080, h);
        assertNotNull("view only", find(dv, "عرض فقط"));
        assertNotNull("current project", find(dv, "استيراد إلى المشروع الحالي"));
        assertNotNull("new project", find(dv, "حفظ في مشروع جديد"));
        String dir = System.getProperty("shots", "/tmp/shots"); new File(dir).mkdirs();
        Bitmap b = Bitmap.createBitmap(1080, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(b); canvas.drawColor(a.ui.bg); dv.draw(canvas);
        try (FileOutputStream o = new FileOutputStream(new File(dir, "points-import-choices.png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    @Test public void aNewPointsProjectOpensWithItsPoints() throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); layout(a);
        Crs crs = Crs.fromKey("UTM:38");
        String before = a.store.currentId();
        Method add = MainActivity.class.getDeclaredMethod("addPointsTo", Store.class, Importer.Result.class, Crs.class);
        add.setAccessible(true);
        Store detached = a.store.detachedDrawing("points.csv", crs);
        add.invoke(null, detached, points(), crs);
        String id = detached.saveDetachedDrawing();
        Method open = MainActivity.class.getDeclaredMethod("openImportedProject", String.class, String.class);
        open.setAccessible(true); open.invoke(a, id, "points.csv");
        layout(a);
        assertEquals("the imported points project is open", id, a.store.currentId());
        assertNotEquals(before, a.store.currentId());
        assertEquals("its three points are there", 3, a.store.points.size());
        assertTrue("the map is in front", a.map.isShown());
        assertTrue("fitted on the file, not the country: " + a.map.getZoomLevelDouble(), a.map.getZoomLevelDouble() >= 10.0);
    }
}
