// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.content.Context;
import java.io.*;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** 1.0.33 upgrade review: a 1.0.32 project file (no zs/zg provenance keys) loads clean; open+save preserves
    coordinates, Z (including a valid Z=0) and UNKNOWN provenance; a cached terrain estimate writes nothing
    into project data or the survey CSV export (estimate stays display-only, approved Dec 11). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class Upgrade1032Test {
    /** A 1.0.32-format project: imported point with Z, a manual valid Z=0, a point with no elevation, one line. No "zs"/"zg" keys. */
    private static final String OLD32 = "{\"name\":\"Riyadh Site\",\"crs\":\"UTM:38\",\"modified\":1700000000000,"
        + "\"points\":["
        + "{\"name\":\"P1\",\"e\":553000.5,\"n\":2734000.25,\"z\":612.5,\"hz\":true,\"crs\":\"UTM:38\",\"reached\":false,\"layer\":\"\",\"code\":\"BM\"},"
        + "{\"name\":\"P2\",\"e\":553100.75,\"n\":2734100.5,\"z\":0,\"hz\":true,\"crs\":\"UTM:38\",\"reached\":false,\"layer\":\"\",\"code\":\"\"},"
        + "{\"name\":\"P3\",\"e\":553200.0,\"n\":2734200.0,\"z\":0,\"hz\":false,\"crs\":\"UTM:38\",\"reached\":false,\"layer\":\"\",\"code\":\"\"}],"
        + "\"lines\":[{\"crs\":\"UTM:38\",\"layer\":\"DRAW\",\"closed\":false,\"p\":[[553000,2734000],[553100,2734100]]}],"
        + "\"texts\":[],\"layouts\":[],\"layers\":[{\"name\":\"DRAW\",\"c\":2,\"crgb\":0,\"lt\":\"\",\"w\":0}],\"hidden\":[]}";

    private Context oldInstall() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        File pd = new File(c.getFilesDir(), "projects"); pd.mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(pd, "old32.json"))) { o.write(OLD32.getBytes("UTF-8")); }
        c.getSharedPreferences("sn", 0).edit().clear().putString("cur", "old32").putString("crs", "UTM:38").commit();
        File sd = new File(c.getFilesDir(), "srtm");
        for (File f : sd.exists() ? sd.listFiles() : new File[0]) f.delete();
        return c;
    }

    @Test public void upgradeFrom1032PreservesZAndUnknownProvenance() throws Exception {
        Context c = oldInstall();
        Store s = new Store(c);
        assertFalse(s.badProject);
        assertEquals("Riyadh Site", s.projectName());
        assertEquals(3, s.points.size());
        Store.SPoint p1 = s.points.get(0);
        assertEquals(553000.5, p1.e, 1e-9); assertEquals(2734000.25, p1.n, 1e-9);
        assertTrue(p1.hasZ); assertEquals(612.5, p1.z, 1e-9); assertEquals("BM", p1.code);
        Store.SPoint p2 = s.points.get(1);   // valid surveyed Z=0 must survive as an elevation, not vanish
        assertTrue(p2.hasZ); assertEquals(0.0, p2.z, 1e-9);
        Store.SPoint p3 = s.points.get(2);
        assertFalse(p3.hasZ);
        for (Store.SPoint p : s.points) { assertEquals("", p.zs); assertEquals("", p.zg); }   // unknown legacy provenance

        s.save();   // open + save from 1.0.33 must not lose data or invent provenance
        String saved = new String(java.nio.file.Files.readAllBytes(new File(c.getFilesDir(), "projects/old32.json").toPath()), "UTF-8");
        JSONArray pa = new JSONObject(saved).getJSONArray("points");
        assertEquals(3, pa.length());
        JSONObject j1 = pa.getJSONObject(0);
        assertEquals(553000.5, j1.getDouble("e"), 1e-9); assertEquals(2734000.25, j1.getDouble("n"), 1e-9);
        assertEquals(612.5, j1.getDouble("z"), 1e-9); assertTrue(j1.getBoolean("hz"));
        assertEquals("", j1.optString("zs", "")); assertEquals("", j1.optString("zg", ""));   // still unknown, never stamped file/manual
        JSONObject j2 = pa.getJSONObject(1);
        assertEquals(0.0, j2.getDouble("z"), 1e-9); assertTrue(j2.getBoolean("hz"));   // Z=0 intact
        assertFalse(pa.getJSONObject(2).getBoolean("hz"));
        Store r = new Store(c);
        assertEquals(3, r.points.size()); assertTrue(r.points.get(1).hasZ); assertEquals("", r.points.get(0).zs);
    }

    @Test public void terrainEstimateLeavesProjectAndExportUntouched() throws Exception {
        Context c = oldInstall();
        Store s = new Store(c);
        assertFalse(s.badProject);

        // cache a synthetic 1-arc-second tile (row index = height), then run the estimate the sheet uses
        int n = 3601; byte[] raw = new byte[2 * n * n];
        for (int i = 0; i < n * n; i++) { short v = (short) (i / n); raw[2 * i] = (byte) (v >> 8); raw[2 * i + 1] = (byte) v; }
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        java.util.zip.GZIPOutputStream gz = new java.util.zip.GZIPOutputStream(bos); gz.write(raw); gz.close();
        final byte[] gzBytes = bos.toByteArray();
        Srtm.fetcher = new Srtm.Fetcher() { @Override public byte[] get(String url) {
            return url.endsWith("N24E046.hgt.gz") ? gzBytes : null;
        }};
        List<double[]> smp = new ArrayList<>();
        smp.add(new double[]{0, 24.72, 46.68}); smp.add(new double[]{25, 24.7202, 46.6803});
        List<double[]> est = Srtm.estimate(c, smp);   // same call terrainFlow makes after the download prompt
        assertNotNull(est);
        double estimated = est.get(0)[1];   // synthetic height ~1008, far from any surveyed Z

        // project data: estimate wrote nothing - no save triggered, no Z mutated, no provenance added
        s.save();
        String saved = new String(java.nio.file.Files.readAllBytes(new File(c.getFilesDir(), "projects/old32.json").toPath()), "UTF-8");
        JSONArray pa = new JSONObject(saved).getJSONArray("points");
        assertEquals(612.5, pa.getJSONObject(0).getDouble("z"), 1e-9);
        assertEquals(0.0, pa.getJSONObject(1).getDouble("z"), 1e-9);
        for (int i = 0; i < pa.length(); i++) {
            assertEquals("", pa.getJSONObject(i).optString("zs", "")); assertEquals("", pa.getJSONObject(i).optString("zg", ""));
        }
        for (Store.SPoint p : s.points) { assertEquals("", p.zs); assertEquals("", p.zg); }

        // survey CSV export: original surveyed values only - no estimated height, no provenance columns
        String csv = s.csv();
        assertTrue(csv.startsWith("name,easting,northing,elevation,crs"));
        assertTrue(csv.contains(",612.5,")); assertTrue(csv.contains(",0.0,"));
        assertFalse(csv.contains(String.valueOf(Math.round(estimated))));
        assertFalse(csv.contains("zs")); assertFalse(csv.contains("geoid"));
        File sd = new File(c.getFilesDir(), "srtm");
        for (File f : sd.listFiles()) f.delete();
    }
}
