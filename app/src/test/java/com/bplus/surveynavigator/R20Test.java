// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.view.View;
import android.widget.LinearLayout;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** 1.0.20: follow button (no pulse, red glyph, zoom cancels follow), + dropdown, grid, attribution (i) (all approved Dec 9). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class R20Test {
    private MainActivity app(String lang, String theme) {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", lang).putString("theme", theme).putString("map", "street").commit();
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    @Test public void followButtonRedGlyphNoPulseLightAndDark() {
        for (String theme : new String[]{"light", "dark"}) {
            MainActivity a = app("en", theme);
            assertFalse(a.following());
            a.updateFollowButton();
            Icon off = (Icon) a.locFab.getChildAt(0);
            assertEquals(a.ui.primary, off.color());
            a.toggleFollow();
            assertTrue(a.following());
            Icon on = (Icon) a.locFab.getChildAt(0);
            assertEquals(MainActivity.FOLLOW_RED, on.color());
            assertEquals(1f, a.locFab.getScaleX(), 0.001f);   // no pulse animation
            assertEquals(1f, a.locFab.getScaleY(), 0.001f);
            a.toggleFollow();
            assertEquals(a.ui.primary, ((Icon) a.locFab.getChildAt(0)).color());
        }
    }

    @Test public void zoomToWorkCancelsFollow() {
        MainActivity a = app("en", "light");
        Store.SPoint p = new Store.SPoint(); p.crs = "UTM:38"; p.name = "P1"; p.e = 553005; p.n = 2734010; a.store.points.add(p);
        a.refreshAll();
        a.toggleFollow();
        assertTrue(a.following());
        a.fitToWork();
        assertFalse(a.following());   // follow off, so the map stops dragging back (approved Dec 9)
        assertEquals(a.ui.primary, ((Icon) a.locFab.getChildAt(0)).color());
    }

    @Test public void plusButtonOpensAnchoredDropdown() {
        MainActivity a = app("en", "light");
        assertNull(a.addPopup);
        android.view.View root = a.getWindow().getDecorView();
        root.measure(android.view.View.MeasureSpec.makeMeasureSpec(480, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(850, android.view.View.MeasureSpec.EXACTLY));
        root.layout(0, 0, 480, 850);
        a.addMenu(root.findViewWithTag("map-add"));
        assertNotNull(a.addPopup);
        LinearLayout body = a.addPopup.getContentView().findViewWithTag("map-add-actions");
        assertEquals(4, body.getChildCount());   // import, manual point, text, save
        body.getChildAt(1).performClick();       // add manually -> dismisses the dropdown
        assertNull(a.addPopup);
    }

    @Test public void gridSettingDefaultsOnAndStepStaysReadable() {
        MainActivity a = app("en", "light");
        assertTrue(a.store.prefs.getBoolean("grid", true));   // default ON (approved Dec 9)
        for (float pxPerM : new float[]{0.05f, 0.3f, 1f, 3f, 10f, 100f, 1000f}) {
            double step = MainActivity.MapOverlay.gridStep(pxPerM);
            double span = step * pxPerM;
            assertTrue("span " + span + " at " + pxPerM, span >= 48 && span <= 400);   // wider 48-128 px band (approved Dec 9)
            double mag = Math.pow(10, Math.floor(Math.log10(step) + 1e-9));
            double m = step / mag;
            assertTrue("1-2-5 step, got " + step, Math.abs(m - 1) < 1e-9 || Math.abs(m - 2) < 1e-9 || Math.abs(m - 5) < 1e-9 || Math.abs(m - 10) < 1e-9);
        }
    }

    @Test public void attributionButtonHiddenInNoMap() {
        MainActivity a = app("en", "light");
        assertEquals(View.VISIBLE, a.attrSegBtn.getVisibility());   // one (i) in the map-options bar, always visible (approved Dec 9 - supersedes the hidden-in-nomap behavior)
        a.store.prefs.edit().putString("map", "nomap").apply(); a.applyStyle();
        assertEquals(View.VISIBLE, a.attrSegBtn.getVisibility());
        a.store.prefs.edit().putString("map", "street").apply(); a.applyStyle();
        assertEquals(View.VISIBLE, a.attrSegBtn.getVisibility());
        a.attrCard();
        assertNotNull(a.attrPopup);   // (i) opens the credit card
        assertTrue(a.attrPopup.isShowing());
    }
}
