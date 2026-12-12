// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.content.Context;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.GZIPInputStream;

/** On-device SRTM terrain (route approved by Basem Dec 11): 1x1-degree SRTM tiles from the public
    AWS Open Data bucket (elevation-tiles-prod/skadi, Mapzen terrain tiles), cached on device and
    sampled locally. Only the coarse 1-degree tile id ever reaches the host - the profile path never
    leaves the device. Heights are EGM96 orthometric (USGS SRTM v3); attribution: SRTM terrain data
    courtesy of the U.S. Geological Survey + Mapzen. Tiles are int16 big-endian, 3601x3601 (1") or
    1201x1201 (3"); SRTM v3 has no voids on land, water reads 0 (mean sea level). */
public final class Srtm {
    private static final String HOST = "https://s3.amazonaws.com/elevation-tiles-prod/skadi/";
    static final int MAX_TILES_PER_ESTIMATE = 6;      // ~155 MB stored worst case; longer paths refuse gracefully
    private static final long MAX_GZ_BYTES = 40L * 1024 * 1024;      // malformed/hostile streams abort, never inflate unbounded
    private static final long MAX_RAW_BYTES = 2L * 3601 * 3601 + 1024;
    private static final long MAX_CACHE_BYTES = 300L * 1024 * 1024;
    private static final short VOID = -32768;

    /** Network layer, package-visible so tests can stub connectivity. Returns raw gz bytes or null. */
    interface Fetcher { byte[] get(String url); }
    static Fetcher fetcher = new Fetcher() {
        @Override public byte[] get(String url) {
            java.net.HttpURLConnection c = null;
            try {
                c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                c.setRequestProperty("User-Agent", "BplusAdvancedSurvey/1.0 (Android)");
                c.setConnectTimeout(15000); c.setReadTimeout(60000);
                return readAll(c.getInputStream(), MAX_GZ_BYTES);
            } catch (Exception ex) { return null; }
            finally { if (c != null) c.disconnect(); }
        }
    };

    /** Tile file name for a lat/lon, e.g. N24E046 / S05W073. */
    static String tileName(double lat, double lon) {
        int la = (int) Math.floor(lat), lo = (int) Math.floor(lon);
        return (la >= 0 ? "N" + String.format(java.util.Locale.US, "%02d", la) : "S" + String.format(java.util.Locale.US, "%02d", -la))
                + (lo >= 0 ? "E" + String.format(java.util.Locale.US, "%03d", lo) : "W" + String.format(java.util.Locale.US, "%03d", -lo));
    }

    private static File dir(Context c) { File d = new File(c.getFilesDir(), "srtm"); d.mkdirs(); return d; }
    private static File tileFile(Context c, String name) { return new File(dir(c), name + ".hgt"); }

    /** Distinct tiles these points touch. */
    static int tilesNeeded(List<double[]> smp) {
        Set<String> names = new LinkedHashSet<>();
        for (double[] p : smp) names.add(tileName(p[1], p[2]));
        return names.size();
    }

    /** How many of the needed tiles are NOT yet cached (drives the pre-download prompt's numbers). */
    static int uncachedTiles(Context c, List<double[]> smp) {
        Set<String> names = new LinkedHashSet<>();
        for (double[] p : smp) names.add(tileName(p[1], p[2]));
        int m = 0;
        for (String n : names) if (!tileFile(c, n).exists()) m++;
        return m;
    }

    /** Estimate (chainage, Z) for sampled path points {chainage, lat, lon}; null when tiles are missing and cannot be fetched.
        One tile in memory at a time: points are grouped per tile, so a multi-tile path never holds more than ~26 MB. */
    public static List<double[]> estimate(Context c, List<double[]> smp) { return estimate(c, smp, true); }

    static List<double[]> estimate(Context c, List<double[]> smp, boolean allowDownload) {
        Set<String> names = new LinkedHashSet<>();
        for (double[] p : smp) names.add(tileName(p[1], p[2]));
        if (names.size() > MAX_TILES_PER_ESTIMATE) return null;
        java.util.Map<String, List<double[]>> byTile = new java.util.LinkedHashMap<>();
        for (String n : names) {
            if (!tileFile(c, n).exists() && (!allowDownload || !download(c, n))) return null;   // any missing tile: whole estimate fails, no partial charts
            byTile.put(n, new ArrayList<double[]>());
        }
        for (double[] p : smp) byTile.get(tileName(p[1], p[2])).add(p);
        List<double[]> out = new ArrayList<>();
        for (java.util.Map.Entry<String, List<double[]>> e : byTile.entrySet()) {
            short[] t = load(c, e.getKey());
            if (t == null) return null;
            for (double[] p : e.getValue()) {
                double z = sample(t, p[1], p[2]);
                if (!Double.isNaN(z)) out.add(new double[]{p[0], z});
            }
        }
        out.sort(java.util.Comparator.comparingDouble(p -> p[0]));
        return out.size() >= 2 ? out : null;
    }

    /** True when every tile these points need is already cached (offline-capable check for tests/UI). */
    static boolean cached(Context c, List<double[]> smp) {
        for (double[] p : smp) if (!tileFile(c, tileName(p[1], p[2])).exists()) return false;
        return true;
    }

    private static short[] load(Context c, String name) {
        File f = tileFile(c, name);
        if (!f.exists()) return null;
        try {
            byte[] raw = readAll(new FileInputStream(f), MAX_RAW_BYTES);
            int n = raw.length / 2;
            if (n != 3601 * 3601) return null;   // see provenance constraint in download()
            short[] t = new short[n];
            for (int i = 0; i < n; i++) t[i] = (short) ((raw[2 * i] << 8) | (raw[2 * i + 1] & 0xFF));
            f.setLastModified(System.currentTimeMillis());
            return t;
        } catch (Exception ex) { return null; }
    }

    private static boolean download(Context c, String name) {
        byte[] gz = fetcher.get(HOST + name.substring(0, name.indexOf('E') > 0 ? name.indexOf('E') : name.indexOf('W')) + "/" + name + ".hgt.gz");
        if (gz == null || gz.length > MAX_GZ_BYTES) return false;
        try {
            byte[] raw = readAll(new GZIPInputStream(new java.io.ByteArrayInputStream(gz)), MAX_RAW_BYTES);
            /* Provenance constraint (Dec 11): only 3601x3601 tiles (SRTMGL1 v003, 30 m, EGM96) are accepted,
               so the "SRTM 30 m, EGM96" label is always true; 1201-grid (90 m) tiles are rejected. */
            if (raw.length != 2 * 3601 * 3601) return false;
            FileOutputStream o = new FileOutputStream(tileFile(c, name)); o.write(raw); o.close();
            trim(c);
            return true;
        } catch (Exception ex) { return false; }
    }

    /** Bilinear height at lat/lon from a loaded tile; NaN on void or outside the tile. */
    static double sample(short[] t, double lat, double lon) {
        if (t == null) return Double.NaN;
        int n = t.length == 1201 * 1201 ? 1201 : 3601;
        int la = (int) Math.floor(lat), lo = (int) Math.floor(lon);
        double y = (la + 1 - lat) * (n - 1), x = (lon - lo) * (n - 1);
        if (y < 0 || y > n - 1 || x < 0 || x > n - 1) return Double.NaN;
        int r = (int) Math.min(n - 2, Math.floor(y)), col = (int) Math.min(n - 2, Math.floor(x));
        double fy = y - r, fx = x - col;
        short z00 = t[r * n + col], z01 = t[r * n + col + 1], z10 = t[(r + 1) * n + col], z11 = t[(r + 1) * n + col + 1];
        if (z00 == VOID || z01 == VOID || z10 == VOID || z11 == VOID) {   // defensive: v3 land tiles have none
            int rr = (int) Math.round(y), cc = (int) Math.round(x);
            short v = t[rr * n + cc];
            return v == VOID ? Double.NaN : v;
        }
        return z00 * (1 - fx) * (1 - fy) + z01 * fx * (1 - fy) + z10 * (1 - fx) * fy + z11 * fx * fy;
    }

    /** LRU trim of the on-device tile cache. */
    private static void trim(Context c) {
        File[] fs = dir(c).listFiles(); if (fs == null) return;
        long total = 0; for (File f : fs) total += f.length();
        java.util.Arrays.sort(fs, (x, y) -> Long.compare(x.lastModified(), y.lastModified()));
        for (File f : fs) { if (total <= MAX_CACHE_BYTES) break; total -= f.length(); f.delete(); }
    }

    private static byte[] readAll(java.io.InputStream in, long max) throws java.io.IOException {
        try (java.io.InputStream src = in) {
            java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[65536]; int r;
            while ((r = src.read(buf)) != -1) {
                if (r > max - b.size()) throw new java.io.IOException("oversize stream");
                b.write(buf, 0, r);
            }
            return b.toByteArray();
        }
    }
}
