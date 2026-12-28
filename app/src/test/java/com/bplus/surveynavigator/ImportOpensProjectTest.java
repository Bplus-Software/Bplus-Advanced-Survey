// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.view.View;
import java.lang.reflect.Method;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** A file imported into a new project opens that project on the map, fitted to its content (Basem, Dec 28). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ImportOpensProjectTest {
    private static void layout(MainActivity a) {
        View v = a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, 1080, 2280);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    }

    @Test public void importingIntoANewProjectOpensItFitted() throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); layout(a);
        String before = a.store.currentId();

        Importer.Result geo = new Importer.Result(); geo.geographic = true;
        double[][] pts = {{39.1925, 21.4858}, {39.2025, 21.4958}};   // geographic: e is longitude, n is latitude
        for (int i = 0; i < pts.length; i++) {
            Importer.Pt p = new Importer.Pt(String.valueOf(i + 1), pts[i][0], pts[i][1], 0);
            p.layer = "POINTS";
            geo.points.add(p);
        }
        String id = a.store.saveNewGeographicProject("Imported", geo);
        assertNotNull(id);
        assertNotEquals("the app was on another project before", before, id);

        Method m = MainActivity.class.getDeclaredMethod("openImportedProject", String.class, String.class);
        m.setAccessible(true); m.invoke(a, id, "Imported");
        layout(a);

        assertEquals("the imported project is now open", id, a.store.currentId());
        assertTrue("the map is the screen in front", a.map.isShown());
        assertEquals("fitted to the imported content, not left at the country default",
                21.4908, a.map.getMapCenter().getLatitude(), 0.05);
        assertEquals(39.1975, a.map.getMapCenter().getLongitude(), 0.05);
        assertTrue("zoomed in on the file: " + a.map.getZoomLevelDouble(), a.map.getZoomLevelDouble() >= 10.0);
    }
}
