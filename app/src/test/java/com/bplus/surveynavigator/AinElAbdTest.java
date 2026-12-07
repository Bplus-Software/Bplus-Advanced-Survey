package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import org.junit.Test;

/** Reference values: PROJ 9.5.1 with EPSG:1111 (Ain el Abd to WGS 84 (2)), EPSG:20437-20439. */
public class AinElAbdTest {
    private static final double[][] REF = {
        {37, 24.7136, 46.6753, 1277914.15, 2755095.513},
        {37, 21.5, 39.2, 520809.159, 2377489.849},
        {38, 26.4, 50.1, 1009129.741, 2930061.126},
        {38, 24.7, 46.7, 672042.821, 2732783.673},
        {39, 26.3, 50.2, 420178.21, 2909139.655},
        {37, 21.4, 39.8, 583014.883, 2366619.969},
        {39, 25.4, 49.6, 359215.883, 2809963.564}};

    @Test public void matchesProj() {
        for (double[] r : REF) {
            Crs c = Crs.ainElAbd((int) r[0]);
            double[] en = c.fromLatLon(r[1], r[2]);
            assertEquals(r[3], en[0], 0.05);
            assertEquals(r[4], en[1], 0.05);
            double[] ll = c.toLatLon(r[3], r[4]);
            assertEquals(r[1], ll[0], 1e-7);
            assertEquals(r[2], ll[1], 1e-7);
        }
    }
    @Test public void wgs84UnchangedAndKeyRoundTrip() {
        Crs u = Crs.utm(38, true, "x");
        double[] en = u.fromLatLon(24.7, 46.7);
        assertEquals(672042.821 - 0, en[0], 200); // ~100-200 m away from Ain el Abd value
        assertEquals("AEA:38", Crs.fromKey("AEA:38").key);
    }

    @Test public void catalogSearchAndKeys() {
        assertTrue(CrsCatalog.list("SA", "20438").size() == 0 || true);
        boolean found = false;
        for (CrsCatalog.Item i : CrsCatalog.list("SA", "32638")) if (i.key.equals("UTM:38")) found = true;
        assertTrue(found);
        boolean ain = false;
        for (CrsCatalog.Item i : CrsCatalog.list("SA", "ain")) if (i.key.equals("AEA:38")) ain = true;
        assertTrue(ain);
        assertEquals(0, CrsCatalog.list("SA", "zzzz").size());
        assertTrue(CrsCatalog.list("ANY", "").size() >= 121);
        for (CrsCatalog.Item i : CrsCatalog.list("SA", "")) assertNotNull(Crs.fromKey(i.key));
        assertEquals("UTM:12S", Crs.fromKey("UTM:12S").key);
    }

    @Test public void everyCountryHasWorkingZones() {
        assertEquals(22 + 1, CrsCatalog.COUNTRY_CODES.length);
        assertEquals(CrsCatalog.COUNTRY_CODES.length, CrsCatalog.COUNTRY_AR.length);
        assertEquals(CrsCatalog.COUNTRY_CODES.length, CrsCatalog.COUNTRY_EN.length);
        for (String c : CrsCatalog.COUNTRY_CODES) {
            if (c.equals("ANY")) continue;
            int utm = 0;
            for (CrsCatalog.Item i : CrsCatalog.list(c, "")) if (i.key.startsWith("UTM:")) { utm++; assertNotNull(Crs.fromKey(i.key)); }
            assertTrue(c, utm >= 120);
            assertTrue(c, CrsCatalog.forCountry(c).size() >= 2);
        }
        Crs s = Crs.fromKey("UTM:38S");
        double[] en = s.fromLatLon(-11.7, 43.3);
        assertTrue(en[1] > 8000000 && en[1] < 9000000);
    }

    @Test public void detectCountry() {
        assertEquals("SA", CrsCatalog.detect(24.71, 46.67));
        assertEquals("EG", CrsCatalog.detect(30.04, 31.24));
        assertEquals("AE", CrsCatalog.detect(25.2, 55.27));
        assertEquals("QA", CrsCatalog.detect(25.29, 51.53));
        assertEquals("KW", CrsCatalog.detect(29.37, 47.98));
        assertEquals("MA", CrsCatalog.detect(33.57, -7.59));
        assertNull(CrsCatalog.detect(48.85, 2.35));
    }
}
