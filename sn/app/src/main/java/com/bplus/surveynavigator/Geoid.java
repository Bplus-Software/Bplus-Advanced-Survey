// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.content.Context;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Geoid undulation grid (N, metres): h (ellipsoidal) = H (above sea level) + N.
 *  Bundled model: EGM2008, Saudi subset (16-33N, 34-56E, 10' nodes sampled from the official NGA 5' grid), approx +-0.3 m.
 *  The user can import the official KSA-GEOID21 grid (Gravsoft .gra from GEOSA) for about 2 cm. */
public class Geoid {
    public final String name;
    public final boolean custom;
    final double latMin, latMax, lonMin, lonMax, step;
    final int rows, cols;          // row 0 = north edge, col 0 = west edge
    final int[] mm;                // undulation in millimetres, row-major N->S, W->E

    private Geoid(String name, boolean custom, double latMin, double latMax, double lonMin, double lonMax, double step, int rows, int cols, int[] mm) {
        this.name = name; this.custom = custom;
        this.latMin = latMin; this.latMax = latMax; this.lonMin = lonMin; this.lonMax = lonMax; this.step = step;
        this.rows = rows; this.cols = cols; this.mm = mm;
    }

    /** Undulation N at lat/lon (bilinear, edges clamped). h = H + N. */
    public double undulation(double lat, double lon) {
        double r = (latMax - lat) / step, c = (lon - lonMin) / step;
        if (r < 0) r = 0; if (c < 0) c = 0;
        if (r > rows - 1) r = rows - 1; if (c > cols - 1) c = cols - 1;
        int r0 = (int) r, c0 = (int) c; int r1 = Math.min(r0 + 1, rows - 1), c1 = Math.min(c0 + 1, cols - 1);
        double fr = r - r0, fc = c - c0;
        double v00 = mm[r0 * cols + c0], v10 = mm[r1 * cols + c0], v01 = mm[r0 * cols + c1], v11 = mm[r1 * cols + c1];
        return (v00 * (1 - fr) * (1 - fc) + v10 * fr * (1 - fc) + v01 * (1 - fr) * fc + v11 * fr * fc) / 1000.0;
    }

    /** Bundled EGM2008 Saudi subset, written by tools (see assets). */
    static Geoid loadDefault(Context c) {
        try (InputStream in = c.getAssets().open("geoid_egm2008_ksa.bin")) { return parseBin(readAll(in)); }
        catch (Exception e) { throw new IllegalStateException("geoid asset unreadable", e); }
    }

    /** The bundled binary grid: "BPG1" + little-endian latMin, latMax, lonMin, lonMax, step + rows/cols + int millimetres N->S, W->E. */
    static Geoid parseBin(byte[] b) {
        ByteBuffer bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
        if (bb.getInt() != 0x31475042) throw new IllegalStateException("bad geoid asset");   // "BPG1"
        double lat0 = bb.getDouble(), lat1 = bb.getDouble(), lon0 = bb.getDouble(), lon1 = bb.getDouble(), step = bb.getDouble();
        int rows = bb.getInt(), cols = bb.getInt();
        int[] mm = new int[rows * cols];
        for (int i = 0; i < mm.length; i++) mm[i] = bb.getInt();
        return new Geoid("EGM2008", false, lat0, lat1, lon0, lon1, step, rows, cols, mm);
    }

    /** Gravsoft .gra text grid: optional label line, then "latMin latMax lonMin lonMax", "dlat dlon", values row-wise from the NW corner. */
    static Geoid parseGra(byte[] data, String name) {
        String text;
        try { text = new String(data, "US-ASCII"); } catch (Exception e) { throw new IllegalArgumentException("not a text grid"); }
        List<Double> nums = new ArrayList<>();
        for (String line : text.split("\r?\n")) {
            String t = line.trim();
            if (t.isEmpty()) continue;
            boolean numeric = true;
            for (String tok : t.split("\\s+")) {
                try { Double.parseDouble(tok); } catch (Exception ex) { numeric = false; break; }
            }
            if (!numeric) {
                if (nums.isEmpty()) continue;        // label line before the header
                break;                               // trailing comment after data
            }
            for (String tok : t.split("\\s+")) nums.add(Double.parseDouble(tok));
        }
        if (nums.size() < 10) throw new IllegalArgumentException("too few numbers: " + nums.size());
        double lat0 = nums.get(0), lat1 = nums.get(1), lon0 = nums.get(2), lon1 = nums.get(3), dlat = nums.get(4), dlon = nums.get(5);
        if (!(lat1 > lat0) || !(lon1 > lon0) || dlat <= 0 || dlon <= 0) throw new IllegalArgumentException("bad header");
        int rows = (int) Math.round((lat1 - lat0) / dlat) + 1, cols = (int) Math.round((lon1 - lon0) / dlon) + 1;
        if (rows < 2 || cols < 2 || (long) rows * cols > 20_000_000) throw new IllegalArgumentException("bad size " + rows + "x" + cols);
        if (nums.size() < 6 + rows * cols) throw new IllegalArgumentException("expected " + (rows * cols) + " values, found " + (nums.size() - 6));
        int[] mm = new int[rows * cols];
        for (int i = 0; i < mm.length; i++) mm[i] = (int) Math.round(nums.get(6 + i) * 1000.0);
        double step = Math.min(dlat, dlon);
        // values run N->S with spacing dlat and W->E with dlon; keep the smaller step for the bilinear cell math
        if (Math.abs(dlat - dlon) > 1e-12) return new Aniso(name, lat0, lat1, lon0, lon1, dlat, dlon, rows, cols, mm);
        return new Geoid(name, true, lat0, lat1, lon0, lon1, step, rows, cols, mm);
    }

    /** Grid with different latitude and longitude spacings (KSA-GEOID21 is 0.02 deg x 0.025 deg). */
    private static final class Aniso extends Geoid {
        private final double dlat, dlon;
        Aniso(String name, double lat0, double lat1, double lon0, double lon1, double dlat, double dlon, int rows, int cols, int[] mm) {
            super(name, true, lat0, lat1, lon0, lon1, Math.min(dlat, dlon), rows, cols, mm);
            this.dlat = dlat; this.dlon = dlon;
        }
        @Override public double undulation(double lat, double lon) {
            double r = (latMax - lat) / dlat, c = (lon - lonMin) / dlon;
            if (r < 0) r = 0; if (c < 0) c = 0;
            if (r > rows - 1) r = rows - 1; if (c > cols - 1) c = cols - 1;
            int r0 = (int) r, c0 = (int) c; int r1 = Math.min(r0 + 1, rows - 1), c1 = Math.min(c0 + 1, cols - 1);
            double fr = r - r0, fc = c - c0;
            double v00 = mm[r0 * cols + c0], v10 = mm[r1 * cols + c0], v01 = mm[r0 * cols + c1], v11 = mm[r1 * cols + c1];
            return (v00 * (1 - fr) * (1 - fc) + v10 * fr * (1 - fc) + v01 * (1 - fr) * fc + v11 * fr * fc) / 1000.0;
        }
    }

    private static byte[] readAll(InputStream in) throws java.io.IOException {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        byte[] b = new byte[16384]; int n;
        while ((n = in.read(b)) > 0) o.write(b, 0, n);
        return o.toByteArray();
    }

    // ------------------------------------------------------------ active model
    private static Geoid cached;
    static final String CUSTOM_FILE = "geoid_custom.gra";

    /** The model the user works with: imported KSA-GEOID21 when present, else the bundled EGM2008 subset. */
    public static synchronized Geoid active(Context c) {
        android.content.SharedPreferences p = c.getSharedPreferences("sn", Context.MODE_PRIVATE);
        boolean wantCustom = p.getBoolean("geoidCustom", false);
        if (cached != null && cached.custom == wantCustom) return cached;
        if (wantCustom) {
            File f = new File(c.getFilesDir(), CUSTOM_FILE);
            if (f.exists()) {
                try (InputStream in = new FileInputStream(f)) {
                    cached = parseGra(readAll(in), "KSA-GEOID21");
                    return cached;
                } catch (Exception ignored) { }
            }
            p.edit().putBoolean("geoidCustom", false).apply();   // file missing or unreadable: fall back
        }
        cached = loadDefault(c);
        return cached;
    }

    /** Import a .gra the user picked: validates, stores, activates. Returns null on success, error message otherwise. */
    public static synchronized String importGra(Context c, byte[] data) {
        Geoid g;
        try { g = parseGra(data, "KSA-GEOID21"); }
        catch (Exception e) { return "parse: " + e.getMessage(); }
        try {
            java.io.FileOutputStream o = new java.io.FileOutputStream(new File(c.getFilesDir(), CUSTOM_FILE));
            o.write(data); o.close();
        } catch (Exception e) { return "write: " + e.getMessage(); }
        c.getSharedPreferences("sn", Context.MODE_PRIVATE).edit().putBoolean("geoidCustom", true).apply();
        cached = g;
        return null;
    }

    /** Back to the bundled EGM2008 subset. */
    public static synchronized void restoreDefault(Context c) {
        new File(c.getFilesDir(), CUSTOM_FILE).delete();
        c.getSharedPreferences("sn", Context.MODE_PRIVATE).edit().putBoolean("geoidCustom", false).apply();
        cached = null;
    }

    /** Accuracy wording for notes and labels (verified sources only: GEOSA FAQ for KSA-GEOID21, COSPAR/EGU for EGM2008 in KSA). */
    public String accuracy(Ui ui) {
        return custom ? ui.t("approx ±2 cm", "تقريبي ±2 سم") : ui.t("approx ±0.3 m", "تقريبي ±0.3 م");
    }
    public String label(Ui ui) {
        return custom ? "KSA-GEOID21" : "EGM2008";
    }
    static String fmt2(double v) { return String.format(Locale.US, "%.2f", v); }
}
