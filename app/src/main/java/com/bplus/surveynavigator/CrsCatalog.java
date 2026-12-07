// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Coordinate systems shown in the picker, with plain names. Only systems the app can compute correctly. */
public final class CrsCatalog {
    public static final class Item {
        public final String key, nameEn, nameAr, subEn, subAr, country; // country "" = all
        Item(String key, String nameEn, String nameAr, String subEn, String subAr, String country) {
            this.key = key; this.nameEn = nameEn; this.nameAr = nameAr; this.subEn = subEn; this.subAr = subAr; this.country = country;
        }
        public String name(boolean ar) { return ar ? nameAr : nameEn; }
        public String sub(boolean ar) { return ar ? subAr : subEn; }
        boolean matches(String q) {
            String all = (nameEn + " " + nameAr + " " + subEn + " " + subAr + " " + key).toLowerCase(Locale.ROOT);
            for (String t : q.toLowerCase(Locale.ROOT).trim().split("\\s+")) if (!t.isEmpty() && !all.contains(t)) return false;
            return true;
        }
    }

    public static final String[] COUNTRY_CODES = {"SA", "AE", "BH", "DZ", "KM", "DJ", "EG", "IQ", "JO", "KW", "LB", "LY", "MR", "MA", "OM", "PS", "QA", "SO", "SD", "SY", "TN", "YE", "ANY"};
    public static final String[] COUNTRY_EN = {"Saudi Arabia", "United Arab Emirates", "Bahrain", "Algeria", "Comoros", "Djibouti", "Egypt", "Iraq", "Jordan", "Kuwait", "Lebanon", "Libya", "Mauritania", "Morocco", "Oman", "Palestine", "Qatar", "Somalia", "Sudan", "Syria", "Tunisia", "Yemen", "Global (all UTM zones)"};
    public static final String[] COUNTRY_AR = {"السعودية", "الإمارات", "البحرين", "الجزائر", "جزر القمر", "جيبوتي", "مصر", "العراق", "الأردن", "الكويت", "لبنان", "ليبيا", "موريتانيا", "المغرب", "عُمان", "فلسطين", "قطر", "الصومال", "السودان", "سوريا", "تونس", "اليمن", "عالمي (كل مناطق UTM)"};
    private static final java.util.Map<String, String[]> ZONES = new java.util.HashMap<>();
    static {
        ZONES.put("SA", "38 37 39 36 40".split(" "));
        ZONES.put("AE", "40 39".split(" "));
        ZONES.put("BH", "39".split(" "));
        ZONES.put("DZ", "31 30 32 29".split(" "));
        ZONES.put("KM", "38S".split(" "));
        ZONES.put("DJ", "38".split(" "));
        ZONES.put("EG", "36 35".split(" "));
        ZONES.put("IQ", "38 37 39".split(" "));
        ZONES.put("JO", "36 37".split(" "));
        ZONES.put("KW", "38 39".split(" "));
        ZONES.put("LB", "36".split(" "));
        ZONES.put("LY", "33 32 34 35".split(" "));
        ZONES.put("MR", "28 29 30".split(" "));
        ZONES.put("MA", "29 30 28".split(" "));
        ZONES.put("OM", "40 39".split(" "));
        ZONES.put("PS", "36".split(" "));
        ZONES.put("QA", "39".split(" "));
        ZONES.put("SO", "38 39 37 38S".split(" "));
        ZONES.put("SD", "36 35 34 37".split(" "));
        ZONES.put("SY", "37 36".split(" "));
        ZONES.put("TN", "32".split(" "));
        ZONES.put("YE", "38 39 40".split(" "));
    }

    private static final String[] CITY_EN = {}, CITY_AR = {};

    private static final java.util.Map<String, String[]> ZONE_NOTE = new java.util.HashMap<>();
    static {
        ZONE_NOTE.put("37", new String[]{"Jeddah, Makkah, Madinah", "جدة، مكة، المدينة"});
        ZONE_NOTE.put("38", new String[]{"Riyadh and Eastern region", "الرياض والمنطقة الوسطى"});
        ZONE_NOTE.put("39", new String[]{"far east, Dammam, Al-Ahsa", "أقصى الشرق، الدمام، الأحساء"});
    }

    private static String[] zonesFor(String c) { String[] z = ZONES.get(c); return z == null ? new String[0] : z; }

    public static List<Item> forCountry(String country) {
        List<Item> l = new ArrayList<>();
        l.add(new Item("GEO", "WGS84 latitude / longitude (as in Google Maps)", "خطوط الطول والعرض WGS84 (زي خرائط جوجل)",
                "WGS84 · EPSG:4326 · degrees", "‏WGS84 · EPSG:4326 · درجات", country));
        for (String zs : zonesFor(country)) {
            boolean south = zs.endsWith("S");
            int z = Integer.parseInt(south ? zs.substring(0, zs.length() - 1) : zs);
            String hem = south ? "S" : "N";
            String[] n = "SA".equals(country) && !south && ZONE_NOTE.containsKey("" + z) ? ZONE_NOTE.get("" + z) : null;
            String en = "UTM zone " + z + hem + (n != null ? ", " + n[0] : "") + (z == 38 && "SA".equals(country) ? " (GPS standard)" : "");
            String ar = "UTM zone " + z + hem;
            String epsg = "EPSG:" + ((south ? 32700 : 32600) + z);
            l.add(new Item("UTM:" + zs, en, en, "WGS84 / UTM " + z + hem + " · " + epsg, "WGS84 / UTM " + z + hem + " · " + epsg, country));
        }
        if ("SA".equals(country)) {
            l.add(new Item("UTM:37", "KSA-GRF17 (new Saudi national system), zone 37", "KSA-GRF17 (النظام الوطني السعودي الجديد) منطقة 37",
                    "Same as WGS84 UTM 37N for GPS use · EPSG:9333", "زي WGS84 UTM 37 لاستخدام الـGPS · EPSG:9333", country));
            for (int z = 37; z <= 39; z++)
                l.add(new Item("AEA:" + z, "Old Saudi network NGN / Ain el Abd 1970, UTM " + z + "N", "الشبكة السعودية القديمة NGN / عين العبد 1970، UTM " + z,
                        "EPSG:204" + z + " · accuracy 10 to 20 m, reference only, not for staking",
                        "‏EPSG:204" + z + " · دقة 10 إلى 20 م، للاطلاع فقط وليس للتوقيع", country));
        }
        if ("KW".equals(country) || "IQ".equals(country) || "EG".equals(country) || "AE".equals(country) || "QA".equals(country) || "OM".equals(country) || "JO".equals(country)) {
            // local datums need datum shifts we cannot verify: intentionally not listed
        }
        return l;
    }

    /** Every WGS84 UTM zone, north and south. */
    public static List<Item> allUtm() {
        List<Item> l = new ArrayList<>();
        for (int z = 1; z <= 60; z++) l.add(new Item("UTM:" + z, "UTM zone " + z + "N", "منطقة UTM " + z + " شمال",
                "WGS84 / UTM " + z + "N · EPSG:" + (32600 + z), "‏WGS84 / UTM " + z + "N · EPSG:" + (32600 + z), ""));
        for (int z = 1; z <= 60; z++) l.add(new Item("UTM:" + z + "S", "UTM zone " + z + "S", "منطقة UTM " + z + " جنوب",
                "WGS84 / UTM " + z + "S · EPSG:" + (32700 + z), "‏WGS84 / UTM " + z + "S · EPSG:" + (32700 + z), ""));
        return l;
    }

    /** What the sheet lists: the country's systems first, then all UTM zones (not repeating key duplicates). Filtered by query. */
    public static List<Item> list(String country, String query) {
        List<Item> out = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Item i : forCountry(country)) if (matches(i, query)) { out.add(i); seen.add(i.key); }
        for (Item i : allUtm()) if (!"SA".equals(country) || true) { if (matches(i, query) && !seen.contains(i.key)) out.add(i); }
        return out;
    }

    private static boolean matches(Item i, String q) { return q == null || q.trim().isEmpty() || i.matches(q); }

    // Approximate bounding boxes {south, north, west, east} in COUNTRY_CODES order (without ANY). Offline, no network.
    private static final double[][] BOX = {
        {16.3, 32.2, 34.5, 55.7}, {22.6, 26.1, 51.5, 56.4}, {25.5, 26.3, 50.3, 50.8}, {19.0, 37.1, -8.7, 12.0}, {-12.4, -11.3, 43.2, 44.6},
        {10.9, 12.7, 41.7, 43.4}, {22.0, 31.7, 24.7, 36.9}, {29.0, 37.4, 38.8, 48.6}, {29.2, 33.4, 34.9, 39.3}, {28.5, 30.1, 46.5, 48.4},
        {33.05, 34.7, 35.1, 36.6}, {19.5, 33.2, 9.3, 25.2}, {14.7, 27.3, -17.1, -4.8}, {27.6, 35.9, -13.2, -1.0}, {16.6, 26.4, 51.9, 59.9},
        {31.2, 32.6, 34.2, 35.6}, {24.4, 26.2, 50.7, 51.7}, {-1.7, 12.0, 41.0, 51.4}, {8.7, 22.2, 21.8, 38.6}, {32.3, 37.3, 35.7, 42.4},
        {30.2, 37.6, 7.5, 11.6}, {12.1, 19.0, 42.5, 53.1}};

    /** Country code for a position, or null if it is outside every Arab country box. Boxes overlap near borders:
     *  the smallest box wins, so the answer can be wrong within tens of km of a border. */
    public static String detect(double lat, double lon) {
        String best = null; double bestArea = Double.MAX_VALUE;
        for (int i = 0; i < BOX.length; i++) {
            double[] b = BOX[i];
            if (lat >= b[0] && lat <= b[1] && lon >= b[2] && lon <= b[3]) {
                double area = (b[1] - b[0]) * (b[3] - b[2]);
                if (area < bestArea) { bestArea = area; best = COUNTRY_CODES[i]; }
            }
        }
        return best;
    }
}
