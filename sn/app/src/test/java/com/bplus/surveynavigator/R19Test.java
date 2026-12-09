// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** 1.0.19: blank map styles (white / black, no tiles) approved Dec 9. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class R19Test {
    private MainActivity app(String lang, String theme) {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", lang).putString("theme", theme).putString("map", "street").commit();
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    @Test public void blankStylesDisableTilesAndCapAt21() {
        MainActivity a = app("en", "light");
        assertTrue(a.map.getOverlayManager().getTilesOverlay().isEnabled());   // street default
        assertEquals(19.0, a.map.getMaxZoomLevel(), 0.01);   // tiled cap from the 1.0.17 fix
        a.store.prefs.edit().putString("map", "white").apply(); a.applyStyle();
        assertFalse(a.map.getOverlayManager().getTilesOverlay().isEnabled());
        assertEquals(21.0, a.map.getMaxZoomLevel(), 0.01);
        assertEquals(0xFFFFFFFF, a.mapBg);
        a.store.prefs.edit().putString("map", "black").apply(); a.applyStyle();
        assertFalse(a.map.getOverlayManager().getTilesOverlay().isEnabled());
        assertEquals(0xFF101418, a.mapBg);
        a.store.prefs.edit().putString("map", "street").apply(); a.applyStyle();   // back to tiles
        assertTrue(a.map.getOverlayManager().getTilesOverlay().isEnabled());
        assertEquals(19.0, a.map.getMaxZoomLevel(), 0.01);
        a.store.prefs.edit().putString("map", "sat").apply(); a.applyStyle();
        assertTrue(a.map.getOverlayManager().getTilesOverlay().isEnabled());
        assertEquals(19.0, a.map.getMaxZoomLevel(), 0.01);   // Esri imagery max 19, same cap as before
    }

    @Test public void darkMapFollowsBlankStyleNotTheme() {
        MainActivity light = app("en", "light");
        assertFalse(light.darkMap());
        light.store.prefs.edit().putString("map", "black").apply();
        assertTrue(light.darkMap());    // black canvas renders light text even in light theme
        light.store.prefs.edit().putString("map", "white").apply();
        assertFalse(light.darkMap());
        MainActivity dark = app("en", "dark");
        assertTrue(dark.darkMap());
        dark.store.prefs.edit().putString("map", "white").apply();
        assertFalse(dark.darkMap());    // white canvas renders dark text even in dark theme
        dark.store.prefs.edit().putString("map", "hybrid").apply();
        assertTrue(dark.darkMap());
    }
}
