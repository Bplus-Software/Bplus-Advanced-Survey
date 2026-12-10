// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** (i) last in the style bar (approved Dec 9): opens the credit card, never changes the style, hidden in No Map. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class AttrInfoTest {
    private MainActivity app(String style) {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").putString("map", style).commit();
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    @Test public void infoButtonInStyleBar() {
        MainActivity a = app("street");
        View b = a.styleSeg.findViewWithTag("attrSeg");
        assertNotNull("(i) merged into the map-types strip as its last segment (Basem, Dec 10)", b);
        android.widget.LinearLayout strip = (android.widget.LinearLayout) a.styleSeg.getChildAt(a.styleSeg.getChildCount() - 1);
        assertEquals("(i) is the last segment inside the strip", strip.getChildCount() - 1, strip.indexOfChild(b));
        assertEquals(View.VISIBLE, b.getVisibility());
    }

    @Test public void visibleInNoMap() {
        MainActivity a = app("nomap");
        View b = a.styleSeg.findViewWithTag("attrSeg");
        assertNotNull(b);
        assertEquals("one (i) only, always visible - the credit lives in About when No Map (approved Dec 9)", View.VISIBLE, b.getVisibility());
    }

    @Test public void neverChangesStyle() {
        MainActivity a = app("hybrid");
        View b = a.styleSeg.findViewWithTag("attrSeg");
        b.performClick();
        assertEquals("hybrid", a.store.mapStyle());
        assertNotNull("credit card opened", a.attrPopup);
        a.attrPopup.dismiss();
    }
}
