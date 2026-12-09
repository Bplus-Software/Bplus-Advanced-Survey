// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** Display formats: distance decimals and geographic DMS/decimal setting (approved Dec 9). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class FormatTest {
    private MainActivity app(int prec, int crdFmt) {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").putInt("prec", prec).putInt("crdFmt", crdFmt).commit();
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    @Test public void distanceDecimalsFollowSetting() {
        assertEquals("12.3 m", app(1, 0).fmtDist(12.34567));
        assertEquals("12.35 m", app(2, 0).fmtDist(12.34567));
        assertEquals("12 m", app(0, 0).fmtDist(12.34567));
        assertEquals("1.23 km", app(3, 0).fmtDist(1234.5));   // km keeps 2 decimals
    }

    @Test public void dmsFormatting() {
        assertEquals("24°38'24.0\"N", MainActivity.dms(24.64, 'N', 'S'));
        assertEquals("0°00'00.4\"W", MainActivity.dms(-0.0001, 'E', 'W'));
        assertEquals("46°42'43.2\"E", MainActivity.dms(46.712, 'E', 'W'));
        assertEquals("1°00'00.0\"N", MainActivity.dms(0.9999999, 'N', 'S'));   // seconds rollover carries cleanly
    }

    @Test public void pointCoordinatesFollowSettings() {
        MainActivity a = app(1, 1);
        Store.SPoint p = new Store.SPoint(); p.crs = "GEO"; p.name = "G1"; p.e = 46.712; p.n = 24.64;
        java.lang.reflect.Method m;
        try {
            m = MainActivity.class.getDeclaredMethod("fmtCoord", Store.SPoint.class); m.setAccessible(true);
            String s = (String) m.invoke(a, p);
            assertTrue(s, s.contains("°") && s.contains("N") && s.contains("E"));   // DMS when chosen
            MainActivity b = app(1, 0);
            String s2 = (String) m.invoke(b, p);
            assertTrue(s2, s2.contains("lat 24.6400000"));
        } catch (Exception e) { fail(e.toString()); }
    }
}
