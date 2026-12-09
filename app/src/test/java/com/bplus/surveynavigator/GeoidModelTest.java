// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.content.Context;
import org.robolectric.RuntimeEnvironment;
import java.io.File;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

/** 1.0.25: the geoid model choice - bundled EGM-KSA 2.5 is the default/preferred Saudi model (approved Dec 10). */
@RunWith(RobolectricTestRunner.class)
public class GeoidModelTest {
    Context c;
    @Before public void reset() {
        c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", Context.MODE_PRIVATE).edit().clear().commit();
        new File(c.getFilesDir(), Geoid.CUSTOM_FILE).delete();
        Geoid.restoreDefault(c);
        c.getSharedPreferences("sn", Context.MODE_PRIVATE).edit().clear().commit();   // clean slate incl. restoreDefault's writes
        Geoid.setModel(c, "egmksa");   // resets the cache; same as the default
    }

    @Test public void defaultIsBundledEgmKsa() {
        c.getSharedPreferences("sn", Context.MODE_PRIVATE).edit().clear().commit();
        Geoid.setModel(c, "egmksa"); c.getSharedPreferences("sn", Context.MODE_PRIVATE).edit().remove("geoidModel").commit();
        Geoid.setModel(c, "egmksa"); c.getSharedPreferences("sn", Context.MODE_PRIVATE).edit().remove("geoidModel").commit(); Geoid.active(c);
        assertEquals("egmksa", Geoid.model(c));   // fresh install defaults to the preferred Saudi model
        Geoid g = Geoid.active(c);
        assertEquals("EGM-KSA-2.5", g.label(null));
    }

    @Test public void bundledEgmKsaLockedSamples() {
        Geoid g = Geoid.active(c);   // bundled asset: values locked from the receiver file (Dec 10)
        assertEquals(-10.346, g.undulation(24.71, 46.68), 0.02);   // Riyadh
        assertEquals(12.644, g.undulation(21.49, 39.19), 0.02);    // Jeddah
        assertEquals(11.568, g.undulation(21.42, 39.83), 0.02);    // Makkah
        assertEquals(8.258, g.undulation(24.47, 39.61), 0.02);     // Madinah
        assertTrue(g.accuracy(new Ui(c, new Store(c))).contains("not stated"));
    }

    @Test public void switchingToEgm2008Works() {
        Geoid.setModel(c, "egm2008");
        Geoid g = Geoid.active(c);
        assertEquals("EGM2008", g.label(null));
        assertEquals(-7.41, g.undulation(24.71, 46.68), 0.05);   // known EGM2008 Riyadh value
        assertTrue(g.accuracy(new Ui(c, new Store(c))).contains("0.3"));
    }

    @Test public void legacyCustomPrefMigrates() {
        c.getSharedPreferences("sn", Context.MODE_PRIVATE).edit().clear().commit();
        c.getSharedPreferences("sn", Context.MODE_PRIVATE).edit().putBoolean("geoidCustom", true).commit();
        assertEquals("custom", Geoid.model(c));   // old installs that imported a file keep it selected
    }

    @Test public void missingCustomFileFallsBackToEgmKsa() {
        Geoid.setModel(c, "custom");   // no imported file on disk
        Geoid g = Geoid.active(c);
        assertEquals("egmksa", Geoid.model(c));   // honest fallback, pref corrected
        assertEquals("EGM-KSA-2.5", g.label(null));
    }

    @Test public void importedGraBecomesActiveCustom() throws Exception {
        String gra = "16.0 33.0 34.0 56.0\n1.0 1.0\n" + repeat("-10.0 ", 18 * 23).trim() + "\n";
        String err = Geoid.importGra(c, gra.getBytes("UTF-8"));
        assertNull(err);
        assertEquals("custom", Geoid.model(c));
        Geoid g = Geoid.active(c);
        assertEquals("KSA-GEOID21", g.label(null));
        assertTrue(g.accuracy(new Ui(c, new Store(c))).contains("2 cm"));
        Geoid.restoreDefault(c);
        assertEquals("egmksa", Geoid.model(c));
        assertEquals("EGM-KSA-2.5", Geoid.active(c).label(null));
    }

    private static String repeat(String s, int n) { StringBuilder b = new StringBuilder(); for (int i = 0; i < n; i++) b.append(s); return b.toString(); }
}
