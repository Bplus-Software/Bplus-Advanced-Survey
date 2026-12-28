// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

/** The map keeps the user's place through a recreate (Basem, Dec 28: الزوم بيرجع لبعيد بعد أي إعداد). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
public class ZoomKeepTest {
    private static void layout(MainActivity a) {
        View v = a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, 1080, 2280);
    }

    @Test public void aSettingThatRebuildsTheActivityKeepsTheCamera() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").commit();
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = controller.get(); layout(a);
        a.map.getController().setZoom(18.0);
        a.map.getController().setCenter(new GeoPoint(21.4858, 39.1925));   // Jeddah, not the country default
        layout(a);
        controller.recreate();
        a = controller.get(); layout(a);
        assertEquals("zoom kept through the recreate", 18.0, a.map.getZoomLevelDouble(), 0.01);
        assertEquals("centre kept through the recreate", 21.4858, a.map.getMapCenter().getLatitude(), 0.001);
        assertEquals(39.1925, a.map.getMapCenter().getLongitude(), 0.001);
    }
}
