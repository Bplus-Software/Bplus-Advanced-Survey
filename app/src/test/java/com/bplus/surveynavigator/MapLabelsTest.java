// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class MapLabelsTest {
    private static Store.SPoint pt(String n, boolean hz, double z, String code) {
        Store.SPoint p = new Store.SPoint(); p.name = n; p.hasZ = hz; p.z = z; p.code = code; return p;
    }
    private static SharedPreferences prefs(boolean num, boolean z, boolean code, boolean vert) {
        SharedPreferences p = RuntimeEnvironment.getApplication().getSharedPreferences("t", Context.MODE_PRIVATE);
        p.edit().clear().putBoolean("labNum", num).putBoolean("labZ", z).putBoolean("labCode", code).putBoolean("labVertical", vert).commit();
        return p;
    }

    @Test public void defaultIsNumberOnlyHorizontal() {
        SharedPreferences p = RuntimeEnvironment.getApplication().getSharedPreferences("d", Context.MODE_PRIVATE); p.edit().clear().commit();
        assertEquals("12", MapLabels.horizontal(pt("12", true, 613.05, "TREE"), p));
        assertFalse(MapLabels.vertical(p));
    }
    @Test public void numberAndElevationJoinedWithDot() {
        assertEquals("12 \u00b7 613.05", MapLabels.horizontal(pt("12", true, 613.05, "TREE"), prefs(true, true, false, false)));
    }
    @Test public void allThreeKeepOrder() {
        List<String> l = MapLabels.parts(pt("12", true, 613.05, "TREE"), prefs(true, true, true, true));
        assertEquals(3, l.size()); assertEquals("12", l.get(0)); assertEquals("613.05", l.get(1)); assertEquals("TREE", l.get(2));
    }
    @Test public void missingPartsAreOmittedNeverZero() {
        String s = MapLabels.horizontal(pt("7", false, 0, ""), prefs(true, true, true, false));
        assertEquals("7", s); assertFalse(s.contains("0.00"));
        assertEquals("7 \u00b7 BM", MapLabels.horizontal(pt("7", false, 0, "BM"), prefs(true, true, true, false)));
    }
    @Test public void nothingApplicableFallsBackToNumber() {
        assertEquals("7", MapLabels.horizontal(pt("7", false, 0, ""), prefs(false, true, true, false)));
    }
    @Test public void everyFieldOffHidesLabelsEntirely() {
        SharedPreferences p = prefs(false, false, false, false);
        assertTrue("vertical layout: no parts at all (device feedback Dec 10)", MapLabels.parts(pt("12", true, 613.05, "TREE"), p).isEmpty());
        assertEquals("horizontal layout: empty label", "", MapLabels.horizontal(pt("12", true, 613.05, "TREE"), p));
        assertEquals("", MapLabels.horizontal(pt("7", false, 0, ""), p));
    }
    @Test public void fallbackOnlyWhenAFieldIsOn() {
        assertEquals("a point lacking the chosen fields still shows its number", "7", MapLabels.horizontal(pt("7", false, 0, ""), prefs(false, true, true, false)));
    }
    @Test public void elevationWithoutNumber() {
        assertEquals("613.05 \u00b7 TREE", MapLabels.horizontal(pt("12", true, 613.05, "TREE"), prefs(false, true, true, false)));
    }
}
