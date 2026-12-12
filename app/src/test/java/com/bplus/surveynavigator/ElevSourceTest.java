// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/** Profile provenance + terrain fallback (approved Dec 11): source labels, geoid line rule, opt-in empty state, dashed terrain chart. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ElevSourceTest {
    private MainActivity app() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "dark").commit();
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }
    private Store.SLine path(MainActivity a) {
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.kind = "";
        l.pts.add(new double[]{553000, 2734000}); l.pts.add(new double[]{553295.51, 2734000});
        return l;
    }
    private void zpts(MainActivity a, String zs, String zg) {
        for (int i = 0; i < 8; i++) {
            Store.SPoint p = new Store.SPoint(); p.name = "P" + i; p.crs = "UTM:38"; p.layer = "";
            p.e = 553000 + i * 40.0; p.n = 2734001; p.hasZ = true; p.z = 70.9 + i * 0.3; p.zs = zs; p.zg = zg;
            a.store.points.add(p);
        }
    }
    private static List<String> texts(View v) {
        List<String> out = new ArrayList<>();
        if (v instanceof TextView) out.add(((TextView) v).getText().toString());
        if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) out.addAll(texts(((android.view.ViewGroup) v).getChildAt(i)));
        return out;
    }
    private static boolean has(List<String> ts, String sub) { for (String t : ts) if (t.contains(sub)) return true; return false; }
    private static void shot(View v, String n) throws Exception {
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.AT_MOST));
        int w = v.getMeasuredWidth(), h = v.getMeasuredHeight(); v.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File(n + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    @Test public void sourceLabels() {
        MainActivity a = app();
        assertEquals(1, CadUi.zsrcCode("file")); assertEquals(2, CadUi.zsrcCode("manual"));
        assertEquals(3, CadUi.zsrcCode("vertices")); assertEquals(4, CadUi.zsrcCode("converted")); assertEquals(0, CadUi.zsrcCode(""));
        List<double[]> one = new ArrayList<>(); one.add(new double[]{0, 71, 1}); one.add(new double[]{50, 72, 1});
        assertEquals("imported file (Z as in file)", a.cad.zsrcSummary(one));
        List<double[]> mix = new ArrayList<>(one); mix.add(new double[]{90, 71.5, 2});
        assertTrue(a.cad.zsrcSummary(mix).startsWith("mixed: "));
        List<double[]> old = new ArrayList<>(); old.add(new double[]{0, 71, 0});
        assertEquals("not recorded (existing points)", a.cad.zsrcSummary(old));
    }

    @Test public void geoidLineOnlyWithUniformRecordedProvenance() {
        MainActivity a = app();
        List<double[]> conv = new ArrayList<>();
        a.cad.profZg.clear(); a.cad.profZg.add("KSA-GEOID21");
        conv.add(new double[]{0, 71, 4, 1}); conv.add(new double[]{50, 72, 4, 1});
        assertEquals("KSA-GEOID21", a.cad.zgSummary(conv));
        List<double[]> mixed = new ArrayList<>(conv); mixed.add(new double[]{90, 71.5, 1, 0});
        assertEquals("", a.cad.zgSummary(mixed));
        List<double[]> none = new ArrayList<>(); none.add(new double[]{0, 71, 1, 0});
        assertEquals("", a.cad.zgSummary(none));
    }

    /** On-device SRTM (route approved Dec 11): tile naming, bilinear sampling, cached/offline and failure behavior. */
    @Test public void srtmLocal() throws Exception {
        assertEquals("N24E046", Srtm.tileName(24.7136, 46.6753));
        assertEquals("S06W074", Srtm.tileName(-5.2, -73.4));
        assertEquals("N00W001", Srtm.tileName(0.5, -0.4));
        // synthetic 1-arc-second tile (3601x3601, the only accepted grid): z = row index -> bilinear must return exact fractions
        int n = 3601; short[] t = new short[n * n];
        for (int r = 0; r < n; r++) for (int c = 0; c < n; c++) t[r * n + c] = (short) r;
        assertEquals(1800.0, Srtm.sample(t, 24.5, 46.5), 0.5);
        assertEquals(3.6, Srtm.sample(t, 24.999, 46.0), 0.3);   // (25 - 24.999) deg * 3600 rows
        // download once (fake network), then work fully offline from cache; fail honestly with no cache and no network
        android.content.Context c = RuntimeEnvironment.getApplication();
        java.io.File dir = new java.io.File(c.getFilesDir(), "srtm");
        for (java.io.File f : dir.exists() ? dir.listFiles() : new java.io.File[0]) f.delete();
        byte[] raw = new byte[2 * n * n];
        for (int i = 0; i < n * n; i++) { short v = (short) (i / n); raw[2 * i] = (byte) (v >> 8); raw[2 * i + 1] = (byte) v; }
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        java.util.zip.GZIPOutputStream gz = new java.util.zip.GZIPOutputStream(bos); gz.write(raw); gz.close();
        final byte[] gzBytes = bos.toByteArray();
        Srtm.fetcher = new Srtm.Fetcher() { @Override public byte[] get(String url) {
            return url.equals("https://s3.amazonaws.com/elevation-tiles-prod/skadi/N24/N24E046.hgt.gz") ? gzBytes : null;
        }};
        List<double[]> smp = new ArrayList<>();
        smp.add(new double[]{0, 24.72, 46.68}); smp.add(new double[]{25, 24.7202, 46.6803});
        assertFalse(Srtm.cached(c, smp));
        List<double[]> got = Srtm.estimate(c, smp);
        assertNotNull(got); assertEquals(2, got.size());
        assertEquals(Math.round((25 - 24.72) * 3600), Math.round(got.get(0)[1]));
        assertTrue(Srtm.cached(c, smp));
        Srtm.fetcher = new Srtm.Fetcher() { @Override public byte[] get(String url) { return null; } };   // offline
        assertNotNull(Srtm.estimate(c, smp));   // cached tiles work with no network
        for (java.io.File f : dir.listFiles()) f.delete();
        assertNull(Srtm.estimate(c, smp));      // no cache + no network -> honest failure
        java.util.concurrent.atomic.AtomicInteger attempts = new java.util.concurrent.atomic.AtomicInteger();
        Srtm.fetcher = url -> { attempts.incrementAndGet(); return gzBytes; };
        assertNull(Srtm.estimate(c, smp, false)); // offline-only route cannot fetch after cache eviction
        assertEquals(0, attempts.get());
        List<double[]> across = java.util.Arrays.asList(new double[]{0,24.7,46.999}, new double[]{20,24.7,47.001}, new double[]{40,24.7,46.999});
        List<double[]> ordered = Srtm.estimate(c, across, true);
        assertNotNull(ordered); assertEquals(3,ordered.size());
        for (int i=0;i<3;i++) assertEquals(i*20,ordered.get(i)[0],0);
        for (java.io.File f : dir.listFiles()) f.delete();
        List<double[]> wide = new ArrayList<>();   // beyond the 6-tile bound -> refuse, never a giant download
        for (int i = 0; i < 7; i++) wide.add(new double[]{i, 24.0 + i * 1.2, 46.5});
        assertNull(Srtm.estimate(c, wide));
        assertEquals(7, Srtm.tilesNeeded(wide));
        assertEquals(1, Srtm.tilesNeeded(smp));
        assertEquals(1, Srtm.uncachedTiles(c, smp));   // cache was cleared above
        // oversize gzip is rejected, never inflated unbounded
        Srtm.fetcher = new Srtm.Fetcher() { @Override public byte[] get(String url) { return new byte[41 * 1024 * 1024]; } };
        assertNull(Srtm.estimate(c, smp));
    }

    /** Download prompt shows real tile count/size only when uncached; cached paths compute directly; over-limit paths get their own message. */
    @Test public void terrainDownloadPrompt() throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        java.io.File dir = new java.io.File(c.getFilesDir(), "srtm");
        for (java.io.File f : dir.exists() ? dir.listFiles() : new java.io.File[0]) f.delete();
        final boolean[] called = {false};
        Srtm.fetcher = new Srtm.Fetcher() { @Override public byte[] get(String url) { called[0] = true; return null; } };
        MainActivity a = app();
        Store.SLine l = path(a);
        a.cad.terrainFlow(l);
        View v = ShadowDialog.getLatestDialog().getWindow().getDecorView();
        List<String> ts = texts(v);
        assertTrue(has(ts, "1 terrain tile (typically 10-15 MB, at most 40 MB"));   // Riyadh path = one tile, real number + cap shown
        assertTrue(has(ts, "Download"));
        assertFalse(called[0]);                                        // nothing downloaded before he confirms
        shot(v, "render-elev-download-prompt");
        // fully cached -> straight to the dashed sheet, no prompt, no network
        int n = 3601; byte[] raw = new byte[2 * n * n];
        for (int i = 0; i < n * n; i++) { short zv = (short) (600 + (i / n) % 50); raw[2 * i] = (byte) (zv >> 8); raw[2 * i + 1] = (byte) zv; }
        java.io.FileOutputStream fo = new java.io.FileOutputStream(new java.io.File(dir, "N24E045.hgt")); fo.write(raw); fo.close();   // path(a) is ~45.6E
        a.cad.terrainFlow(l);
        boolean shown = false;   // the estimate runs on a real background thread: poll for the dashed sheet
        for (long deadline = System.currentTimeMillis() + 8000; System.currentTimeMillis() < deadline && !shown; ) {
            org.robolectric.Shadows.shadowOf(a.getMainLooper()).idle();
            android.app.Dialog d = ShadowDialog.getLatestDialog();
            if (d != null && d.isShowing()) shown = has(texts(d.getWindow().getDecorView()), "terrain estimate (Mapzen Terrain Tiles");
            if (!shown) Thread.sleep(100);
        }
        assertTrue(shown);
        assertFalse(called[0]);
        // multi-tile prompt: cumulative numbers for a path crossing a tile boundary (Dec 11)
        Store.SLine two = new Store.SLine(); two.crs = "UTM:38"; two.kind = "";
        two.pts.add(new double[]{590000, 2734000}); two.pts.add(new double[]{610000, 2734000});   // ~lon 45.9 -> 46.1
        assertEquals(2, Srtm.tilesNeeded(java.util.Arrays.asList(new double[]{0, 24.72, 45.95}, new double[]{20, 24.72, 46.05})));
        for (java.io.File f : dir.listFiles()) f.delete();   // both tiles uncached -> prompt shows the full count
        a.cad.terrainFlow(two);
        v = ShadowDialog.getLatestDialog().getWindow().getDecorView();
        ts = texts(v);
        assertTrue(has(ts, "2 terrain tiles"));
        assertTrue(has(ts, "at most 40 MB each"));
        shot(v, "render-elev-download-prompt-2tiles");

        // over-limit path: its own message, not a network failure
        Store.SLine wide = new Store.SLine(); wide.crs = "UTM:38"; wide.kind = "";
        wide.pts.add(new double[]{553000, 2734000}); wide.pts.add(new double[]{553000, 3534000});   // ~800 km N
        a.cad.terrainFlow(wide);
        assertEquals("Path too long for a terrain estimate", org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
    }

    @Test public void rendersSourceEmptyAndTerrain() throws Exception {
        MainActivity a = app();
        Store.SLine l = path(a);

        // 1) known source: imported file
        zpts(a, "file", "");
        a.cad.elevSheet(l);
        View v = ShadowDialog.getLatestDialog().getWindow().getDecorView();
        assertTrue(has(texts(v), "Source: imported file (Z as in file)"));
        shot(v, "render-elev-source-file");

        // 2) not recorded
        a.store.points.clear(); zpts(a, "", "");
        a.cad.elevSheet(l);
        v = ShadowDialog.getLatestDialog().getWindow().getDecorView();
        assertTrue(has(texts(v), "Source: not recorded (existing points)"));
        shot(v, "render-elev-source-unknown");

        // 3) geoid line: uniform converted
        a.store.points.clear(); zpts(a, "converted", "KSA-GEOID21");
        a.cad.elevSheet(l);
        v = ShadowDialog.getLatestDialog().getWindow().getDecorView();
        List<String> ts = texts(v);
        assertTrue(has(ts, "Source: converted coordinates"));
        assertTrue(has(ts, "Heights: geoid KSA-GEOID21"));
        shot(v, "render-elev-source-geoid");

        // 4) empty state: opt-in button + disclosure
        a.store.points.clear();
        a.cad.elevSheet(l);
        v = ShadowDialog.getLatestDialog().getWindow().getDecorView();
        ts = texts(v);
        assertTrue(has(ts, "No elevations on or near this path yet."));
        assertTrue(has(ts, "Use map terrain estimate"));
        assertTrue(has(ts, "never leaves the device"));
        assertTrue(has(ts, "1°×1° tile"));
        shot(v, "render-elev-empty-optin");

        // 5) dashed terrain sheet
        List<double[]> smp = new ArrayList<>();
        for (int i = 0; i <= 12; i++) smp.add(new double[]{i * 25.0, 618 + 14 * (0.5 - 0.5 * Math.cos(Math.PI * i / 12.0))});
        a.cad.terrainSheet(smp);
        v = ShadowDialog.getLatestDialog().getWindow().getDecorView();
        ts = texts(v);
        assertTrue(has(ts, "terrain estimate (Mapzen Terrain Tiles)"));
        assertTrue(has(ts, "USGS"));
        assertTrue(has(ts, "Mapzen"));
        shot(v, "render-elev-terrain");
    }

    @Test public void rendersArabicRtl() throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "ar").putString("theme", "dark").commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        Store.SLine l = path(a);
        zpts(a, "file", "");
        a.cad.elevSheet(l);
        View v = ShadowDialog.getLatestDialog().getWindow().getDecorView();
        assertTrue(has(texts(v), "المصدر: "));
        shot(v, "render-elev-source-ar");

        a.store.points.clear();
        a.cad.elevSheet(l);
        v = ShadowDialog.getLatestDialog().getWindow().getDecorView();
        assertTrue(has(texts(v), "لا توجد مناسيب"));
        assertTrue(has(texts(v), "لا يغادر الجهاز أبدًا"));
        shot(v, "render-elev-empty-ar");

        List<double[]> smp = new ArrayList<>();
        for (int i = 0; i <= 12; i++) smp.add(new double[]{i * 25.0, 618 + 14 * (0.5 - 0.5 * Math.cos(Math.PI * i / 12.0))});
        a.cad.terrainSheet(smp);
        v = ShadowDialog.getLatestDialog().getWindow().getDecorView();
        assertTrue(has(texts(v), "ليست مناسيب رفع"));
        shot(v, "render-elev-terrain-ar");

        // Arabic download prompt with the real tile count (Dec 11)
        Srtm.fetcher = new Srtm.Fetcher() { @Override public byte[] get(String url) { return null; } };
        for (java.io.File f : new java.io.File(c.getFilesDir(), "srtm").exists() ? new java.io.File(c.getFilesDir(), "srtm").listFiles() : new java.io.File[0]) f.delete();
        Store.SLine two = new Store.SLine(); two.crs = "UTM:38"; two.kind = "";
        two.pts.add(new double[]{590000, 2734000}); two.pts.add(new double[]{610000, 2734000});
        a.cad.terrainFlow(two);
        v = ShadowDialog.getLatestDialog().getWindow().getDecorView();
        assertTrue(has(texts(v), "تنزيل"));
        assertTrue(has(texts(v), "بلاطات تضاريس"));
        assertTrue(has(texts(v), "بحد أقصى ٤٠ ميجا"));
        shot(v, "render-elev-download-prompt-ar");
    }
}