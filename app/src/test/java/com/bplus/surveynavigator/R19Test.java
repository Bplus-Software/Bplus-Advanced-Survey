// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** 1.0.20: White/Black merged into one "No Map" style; background follows the app theme (approved Dec 9). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class R19Test {
    private MainActivity app(String lang, String theme) {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", lang).putString("theme", theme).commit();
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    @Test public void nomapDisablesTilesAndCapsAt21() {
        MainActivity a = app("en", "light");
        assertTrue(a.map.getOverlayManager().getTilesOverlay().isEnabled());   // street default
        assertEquals(21.0, a.map.getMaxZoomLevel(), 0.01);   // 21 on every style: over-zoom approximates tiles (device feedback Dec 9)
        a.store.prefs.edit().putString("map", "nomap").apply(); a.applyStyle();
        assertFalse(a.map.getOverlayManager().getTilesOverlay().isEnabled());
        assertEquals(21.0, a.map.getMaxZoomLevel(), 0.01);
        assertEquals(0xFFFFFFFF, a.mapBg);
        a.store.prefs.edit().putString("map", "street").apply(); a.applyStyle();   // back to tiles
        assertTrue(a.map.getOverlayManager().getTilesOverlay().isEnabled());
        assertEquals(21.0, a.map.getMaxZoomLevel(), 0.01);   // 21 on every style: over-zoom approximates tiles (device feedback Dec 9)
        a.store.prefs.edit().putString("map", "sat").apply(); a.applyStyle();
        assertTrue(a.map.getOverlayManager().getTilesOverlay().isEnabled());
        assertEquals(21.0, a.map.getMaxZoomLevel(), 0.01);   // 21 on every style: over-zoom approximates tiles (device feedback Dec 9)
    }

    @Test public void whiteAndBlackMigrateToNomap() {
        MainActivity a = app("en", "light");
        a.store.prefs.edit().putString("map", "white").apply();
        assertEquals("nomap", a.store.mapStyle());
        assertEquals("nomap", a.store.prefs.getString("map", ""));   // written back
        a.store.prefs.edit().putString("map", "black").apply();
        assertEquals("nomap", a.store.mapStyle());
        a.store.prefs.edit().putString("map", "street").apply();
        assertEquals("street", a.store.mapStyle());
    }

    @Test public void defaultStyleStaysStreet() {
        MainActivity a = app("en", "light");   // no "map" pref at all
        assertEquals("street", a.store.mapStyle());
        assertTrue(a.map.getOverlayManager().getTilesOverlay().isEnabled());
        a.store.prefs.edit().putString("map", "nonsense").apply();   // unknown key must not fall to index 0 (nomap)
        a.rebuildStyleSeg(); a.styleDialog();
        assertEquals("nonsense", a.store.prefs.getString("map", ""));   // never silently rewritten by opening the pickers
    }

    @Test public void nomapBackgroundFollowsTheme() {
        MainActivity light = app("en", "light");
        light.store.prefs.edit().putString("map", "nomap").apply(); light.applyStyle();
        assertEquals(0xFFFFFFFF, light.mapBg);
        assertFalse(light.darkMap());
        MainActivity dark = app("en", "dark");
        dark.store.prefs.edit().putString("map", "nomap").apply(); dark.applyStyle();
        assertEquals(0xFF23272D, dark.mapBg);
        assertTrue(dark.darkMap());
    }
}
