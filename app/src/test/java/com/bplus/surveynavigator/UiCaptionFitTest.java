// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowLooper;

/** 1.0.26 regression: the layer-options strip is built BEFORE its sheet dialog is attached, so the caption-fit
    pass posted by uniformCaptions saw width 0 and silently skipped - on device "Lineweight" wrapped and "Delete" clipped.
    This test builds the same 7-cell row unattached, arms the fit, then attaches and lays out at the phone width. */
@RunWith(RobolectricTestRunner.class)
public class UiCaptionFitTest {
    @Test public void captionsFitAfterLateAttach() throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        File[] old = new File(c.getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").putString("map", "street").commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        java.lang.reflect.Method ic = CadUi.class.getDeclaredMethod("iconCell", String.class, View.class, String.class, int.class, boolean.class, View.OnClickListener.class);
        ic.setAccessible(true);
        String[] caps = {"Hide", "Color", "Linetype", "Lineweight", "Zoom", "Rename", "Delete"};
        String[] icons = {"eye", "drop", "dash", "wt", "fit", "edit", "trash"};
        LinearLayout row = a.ui.hbox();
        for (int i = 0; i < 7; i++) {
            View cell = (View) ic.invoke(a.cad, icons[i], null, caps[i], 0xFF4C88C8, true, null);
            row.addView(cell, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        a.cad.uniformCaptions(row);   // armed while unattached - exactly what layerOpsSheet does
        ViewGroup content = a.getWindow().getDecorView().findViewById(android.R.id.content);
        content.addView(row, new LinearLayout.LayoutParams(1080, -2));
        View v = a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, 1080, 2280);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        int cellW = row.getWidth() / 7;
        assertTrue("row laid out", cellW > 100);
        float first = -1;
        for (int i = 0; i < 7; i++) {
            ViewGroup cell = (ViewGroup) row.getChildAt(i);
            TextView tv = null;
            for (int j = cell.getChildCount() - 1; j >= 0; j--) if (cell.getChildAt(j) instanceof TextView) tv = (TextView) cell.getChildAt(j);
            assertNotNull(tv);
            float w = tv.getPaint().measureText(tv.getText().toString());
            assertTrue(caps[i] + " caption " + w + "px wider than cell " + cellW + "px (fit pass did not run)", w <= cellW - a.ui.dp(4) + 0.5f);
            if (first < 0) first = tv.getTextSize();
            else assertEquals("one caption size for the whole row", first, tv.getTextSize(), 0.01f);
        }
        assertTrue("Lineweight forced a shrink below 11sp", first < 11 * c.getResources().getDisplayMetrics().scaledDensity + 0.01f);
    }
}
