// B+ GeoCAD Studio - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.ArrayList;
import java.util.List;

/** Coordinate system on the WGS84 ellipsoid: geographic or transverse Mercator (UTM or custom). */
public final class Crs {
    public static final double A = 6378137.0;
    public static final double F = 1 / 298.257223563;
    private static final double N_ = F / (2 - F);
    private static final double AA = A / (1 + N_) * (1 + N_ * N_ / 4 + Math.pow(N_, 4) / 64);

    public final String key;      // "GEO", "UTM:38", "TM:lon0:k0:fe:fn"
    public final String label;
    public final boolean geographic;
    public final double lon0, k0, fe, fn;
    private final double ea, ef, en, eAA;   // ellipsoid of this system
    private final double[] shift;            // geocentric translation local -> WGS84 (metres), null = WGS84

    private Crs(String key, String label, boolean geo, double lon0, double k0, double fe, double fn) {
        this(key, label, geo, lon0, k0, fe, fn, A, F, null);
    }

    private Crs(String key, String label, boolean geo, double lon0, double k0, double fe, double fn, double ea, double ef, double[] shift) {
        this.key = key; this.label = label; this.geographic = geo;
        this.lon0 = lon0; this.k0 = k0; this.fe = fe; this.fn = fn;
        this.ea = ea; this.ef = ef; this.shift = shift;
        this.en = ef / (2 - ef);
        this.eAA = ea / (1 + en) * (1 + en * en / 4 + Math.pow(en, 4) / 64);
    }

    /** Ain el Abd 1970 (International 1924) UTM zone 37N to 39N, EPSG:20437 to 20439.
     *  Datum shift to WGS84: EPSG:1111 (DMA, Saudi Arabia onshore), dX -143, dY -236, dZ 7 m, stated accuracy 18 m. */
    public static Crs ainElAbd(int zone) {
        return new Crs("AEA:" + zone, "Ain el Abd / UTM " + zone + "N (EPSG:204" + zone + ", about 10 to 18 m)", false, zone * 6 - 183, 0.9996, 500000, 0,
                6378388.0, 1 / 297.0, new double[]{-143, -236, 7});
    }

    // geodetic (rad) <-> geocentric on a given ellipsoid
    private static double[] toEcef(double lat, double lon, double a, double f) {
        double e2 = f * (2 - f), s = Math.sin(lat), nu = a / Math.sqrt(1 - e2 * s * s);
        return new double[]{nu * Math.cos(lat) * Math.cos(lon), nu * Math.cos(lat) * Math.sin(lon), nu * (1 - e2) * s};
    }
    private static double[] fromEcef(double x, double y, double z, double a, double f) {
        double e2 = f * (2 - f), p = Math.hypot(x, y), lat = Math.atan2(z, p * (1 - e2));
        for (int i = 0; i < 10; i++) { double s = Math.sin(lat), nu = a / Math.sqrt(1 - e2 * s * s); lat = Math.atan2(z + e2 * nu * s, p); }
        return new double[]{lat, Math.atan2(y, x)};
    }
    /** {lat, lon} degrees on this system's datum to WGS84, or the reverse when sign is -1. */
    private double[] datum(double lat, double lon, int sign) {
        if (shift == null) return new double[]{lat, lon};
        double[] src = sign > 0 ? new double[]{ea, ef} : new double[]{A, F}, dst = sign > 0 ? new double[]{A, F} : new double[]{ea, ef};
        double[] x = toEcef(Math.toRadians(lat), Math.toRadians(lon), src[0], src[1]);
        double[] g = fromEcef(x[0] + sign * shift[0], x[1] + sign * shift[1], x[2] + sign * shift[2], dst[0], dst[1]);
        return new double[]{Math.toDegrees(g[0]), Math.toDegrees(g[1])};
    }

    public static Crs geo() { return new Crs("GEO", "WGS84 lat/lon", true, 0, 1, 0, 0); }

    public static Crs utm(int zone, boolean north, String label) {
        double lon0 = zone * 6 - 183;
        return new Crs("UTM:" + zone + (north ? "" : "S"), label, false, lon0, 0.9996, 500000, north ? 0 : 10000000);
    }

    public static Crs custom(double lon0, double k0, double fe, double fn) {
        return new Crs("TM:" + lon0 + ":" + k0 + ":" + fe + ":" + fn, "Custom TM (" + lon0 + ")", false, lon0, k0, fe, fn);
    }

    /** Ready-made list for the picker. */
    public static List<Crs> presets() {
        List<Crs> l = new ArrayList<>();
        l.add(utm(38, true, "UTM 38N - WGS84 (EPSG:32638)"));
        l.add(utm(37, true, "UTM 37N - WGS84 (EPSG:32637)"));
        l.add(utm(39, true, "UTM 39N - WGS84 (EPSG:32639)"));
        l.add(utm(36, true, "UTM 36N - WGS84 (EPSG:32636)"));
        l.add(utm(40, true, "UTM 40N - WGS84 (EPSG:32640)"));
        l.add(utm(37, true, "KSA-GRF17 / NGN zone 37 (UTM, treated as WGS84)").renamed("UTM:37"));
        l.add(geo());
        return l;
    }

    private Crs renamed(String k) { return this; }

    public static Crs fromKey(String key) {
        if (key == null || key.equals("GEO")) return geo();
        if (key.startsWith("UTM:")) {
            String z = key.substring(4);
            boolean north = !z.endsWith("S");
            int zone = Integer.parseInt(north ? z : z.substring(0, z.length() - 1));
            return utm(zone, north, "UTM " + zone + (north ? "N" : "S") + " - WGS84");
        }
        if (key.startsWith("AEA:")) return ainElAbd(Integer.parseInt(key.substring(4)));
        if (key.startsWith("TM:")) {
            String[] p = key.split(":");
            return custom(Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]), Double.parseDouble(p[4]));
        }
        return geo();
    }

    /** True when this key names a system the app really interprets. Unknown keys are read as geographic
     *  coordinates, so a caller must not treat their output as a known destination. */
    public static boolean supported(String key) {
        if (key == null) return false;
        if (key.equals("GEO")) return true;
        try {
            if (key.startsWith("UTM:")) {
                String z = key.substring(4);
                if (z.isEmpty()) return false;
                if (z.endsWith("S")) z = z.substring(0, z.length() - 1);
                int zone = Integer.parseInt(z);
                return zone >= 1 && zone <= 60;
            }
            if (key.startsWith("AEA:")) { int zone = Integer.parseInt(key.substring(4)); return zone >= 1 && zone <= 60; }
            if (key.startsWith("TM:")) {
                String[] p = key.split(":");
                if (p.length != 5) return false;
                double lon0 = Double.parseDouble(p[1]), k0 = Double.parseDouble(p[2]), fe = Double.parseDouble(p[3]), fn = Double.parseDouble(p[4]);
                return Double.isFinite(lon0) && Double.isFinite(k0) && k0 > 0 && Double.isFinite(fe) && Double.isFinite(fn);
            }
        } catch (NumberFormatException ex) { return false; }
        return false;
    }

    private static double sinh(double x) { return Math.sinh(x); }

    /** Projected (e,n) or (lon,lat) to WGS84 {lat, lon}. */
    public double[] toLatLon(double e, double n) {
        if (geographic) return new double[]{n, e};
        double nn = en;
        double[] beta = {nn / 2 - 2 * nn * nn / 3 + 37 * Math.pow(nn, 3) / 96 - Math.pow(nn, 4) / 360,
                nn * nn / 48 + Math.pow(nn, 3) / 15 - 437 * Math.pow(nn, 4) / 1440,
                17 * Math.pow(nn, 3) / 480 - 37 * Math.pow(nn, 4) / 840,
                4397 * Math.pow(nn, 4) / 161280};
        double[] delta = {2 * nn - 2 * nn * nn / 3 - 2 * Math.pow(nn, 3) + 116 * Math.pow(nn, 4) / 45,
                7 * nn * nn / 3 - 8 * Math.pow(nn, 3) / 5 - 227 * Math.pow(nn, 4) / 45,
                56 * Math.pow(nn, 3) / 15 - 136 * Math.pow(nn, 4) / 35,
                4279 * Math.pow(nn, 4) / 630};
        double xi = (n - fn) / (k0 * eAA), eta = (e - fe) / (k0 * eAA);
        double xi2 = xi, eta2 = eta;
        for (int j = 1; j <= 4; j++) {
            xi2 -= beta[j - 1] * Math.sin(2 * j * xi) * Math.cosh(2 * j * eta);
            eta2 -= beta[j - 1] * Math.cos(2 * j * xi) * sinh(2 * j * eta);
        }
        double chi = Math.asin(Math.sin(xi2) / Math.cosh(eta2));
        double phi = chi;
        for (int j = 1; j <= 4; j++) phi += delta[j - 1] * Math.sin(2 * j * chi);
        double lam = Math.atan2(sinh(eta2), Math.cos(xi2));
        return datum(Math.toDegrees(phi), lon0 + Math.toDegrees(lam), 1);
    }

    /** WGS84 lat/lon to projected {e, n} (or {lon, lat}). */
    public double[] fromLatLon(double lat, double lon) {
        if (geographic) return new double[]{lon, lat};
        double nn = en;
        double[] alpha = {nn / 2 - 2 * nn * nn / 3 + 5 * Math.pow(nn, 3) / 16 + 41 * Math.pow(nn, 4) / 180,
                13 * nn * nn / 48 - 3 * Math.pow(nn, 3) / 5 + 557 * Math.pow(nn, 4) / 1440,
                61 * Math.pow(nn, 3) / 240 - 103 * Math.pow(nn, 4) / 140,
                49561 * Math.pow(nn, 4) / 161280};
        double[] ll = datum(lat, lon, -1); double phi = Math.toRadians(ll[0]), lam = Math.toRadians(ll[1] - lon0);
        double c = 2 * Math.sqrt(nn) / (1 + nn);
        double t = sinh(atanh(Math.sin(phi)) - c * atanh(c * Math.sin(phi)));
        double xi1 = Math.atan2(t, Math.cos(lam));
        double eta1 = atanh(Math.sin(lam) / Math.sqrt(1 + t * t));
        double xi = xi1, eta = eta1;
        for (int j = 1; j <= 4; j++) {
            xi += alpha[j - 1] * Math.sin(2 * j * xi1) * Math.cosh(2 * j * eta1);
            eta += alpha[j - 1] * Math.cos(2 * j * xi1) * sinh(2 * j * eta1);
        }
        return new double[]{fe + k0 * eAA * eta, fn + k0 * eAA * xi};
    }

    private static double atanh(double x) { return 0.5 * Math.log((1 + x) / (1 - x)); }

    /** Local offsets in metres from point 1 to point 2 (east, north). Accurate for short distances. */
    public static double[] offsetMeters(double lat1, double lon1, double lat2, double lon2) {
        double phi = Math.toRadians((lat1 + lat2) / 2);
        double s2 = Math.sin(phi) * Math.sin(phi);
        double e2 = F * (2 - F);
        double w = Math.sqrt(1 - e2 * s2);
        double m = A * (1 - e2) / (w * w * w);
        double nrad = A / w;
        double dn = Math.toRadians(lat2 - lat1) * m;
        double de = Math.toRadians(lon2 - lon1) * nrad * Math.cos(phi);
        return new double[]{de, dn};
    }

    public static double distance(double de, double dn) { return Math.hypot(de, dn); }

    /** Bearing from north, degrees 0..360. */
    public static double bearing(double de, double dn) {
        double b = Math.toDegrees(Math.atan2(de, dn));
        return (b + 360) % 360;
    }
}
