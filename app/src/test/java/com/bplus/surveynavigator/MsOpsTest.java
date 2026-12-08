// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Set;

/** Multi-select bulk operations: code edit applies to every selected point, bulk delete removes them with one undo step. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class MsOpsTest {

    private static EditText findEdit(View v) {
        if (v instanceof EditText) return (EditText) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { EditText r = findEdit(((ViewGroup) v).getChildAt(i)); if (r != null) return r; }
        return null;
    }

    @SuppressWarnings("unchecked")
    @Test public void bulkCodeThenBulkDelete() throws Exception {
        File[] old = new File(org.robolectric.RuntimeEnvironment.getApplication().getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        Field sf = MainActivity.class.getDeclaredField("store"); sf.setAccessible(true);
        Store s = (Store) sf.get(a);
        for (int i = 1; i <= 3; i++) { Store.SPoint p = new Store.SPoint(); p.name = "P" + i; p.e = 553000 + i * 10; p.n = 2734000 + i * 10; p.crs = "UTM:38"; s.points.add(p); }
        Field mf = MainActivity.class.getDeclaredField("msSel"); mf.setAccessible(true);
        Set<Integer> sel = (Set<Integer>) mf.get(a);
        sel.add(0); sel.add(2);

        // Bulk code: applies to selected points only.
        Method mc = MainActivity.class.getDeclaredMethod("msCode"); mc.setAccessible(true); mc.invoke(a);
        AlertDialog d1 = (AlertDialog) ShadowDialog.getLatestDialog();
        EditText et = findEdit(d1.getWindow().getDecorView()); assertNotNull(et);
        et.setText("CTRL");
        d1.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();   // AlertDialog dispatches clicks through a Handler
        assertEquals("CTRL", s.points.get(0).code);
        assertEquals("", s.points.get(1).code == null ? "" : s.points.get(1).code);
        assertEquals("CTRL", s.points.get(2).code);

        // Bulk delete: confirm dialog removes exactly the selected points; selection mode ends.
        Method md = MainActivity.class.getDeclaredMethod("msDelete"); md.setAccessible(true); md.invoke(a);
        AlertDialog d2 = (AlertDialog) ShadowDialog.getLatestDialog();
        d2.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(1, s.points.size());
        assertEquals("P2", s.points.get(0).name);
        Field mm = MainActivity.class.getDeclaredField("msMode"); mm.setAccessible(true);
        assertFalse(mm.getBoolean(a));
        assertTrue(sel.isEmpty());
    }
}
