// B+ GeoCAD Studio - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.regex.Pattern;

/** Decides which GitHub release the app may offer. Only plain version tags with the exact APK name are eligible. */
public final class UpdateRules {
    public static final String TAG_PREFIX = "advanced-v";
    /** Release download roots this app accepts: the new repo name and the old one (the repo was renamed in 1.0.88). */
    private static final String[] RELEASE_BASES = {
            "https://github.com/Bplus-Software/Bplus-GeoCAD-Studio/releases/download/",
            "https://github.com/Bplus-Software/Bplus-Advanced-Survey/releases/download/" };
    public static final String APK_PREFIX = "bplus-advanced-survey-";
    private static final Pattern TAG = Pattern.compile("^advanced-v\\d+(\\.\\d+){1,3}$");

    public static final class Offer {
        public final String version, apkUrl, sumsUrl, notes;
        Offer(String v, String a, String s, String n) { version = v; apkUrl = a; sumsUrl = s; notes = n; }
    }

    public static boolean plainTag(String tag) { return tag != null && TAG.matcher(tag).matches(); }

    public static String strip(String tag) { return tag.startsWith(TAG_PREFIX) ? tag.substring(TAG_PREFIX.length()) : tag; }

    public static int compare(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            String p = i < x.length ? x[i].replaceFirst("^0+(?!$)", "") : "0";
            String q = i < y.length ? y[i].replaceFirst("^0+(?!$)", "") : "0";
            if (p.length() != q.length()) return Integer.compare(p.length(), q.length());
            int order = p.compareTo(q); if (order != 0) return Integer.signum(order);
        }
        return 0;
    }

    /** Best eligible release newer than current, or null. Looks at up to 20 releases. */
    public static Offer pick(String releasesJson, String current) {
        try {
            JSONArray arr = new JSONArray(releasesJson);
            Offer best = null;
            for (int i = 0; i < Math.min(arr.length(), 20); i++) {
                JSONObject r = arr.optJSONObject(i);
                if (r == null || r.optBoolean("draft")) continue;
                String tag = r.optString("tag_name", "");
                if (!plainTag(tag)) continue;
                String ver = strip(tag);
                String want = APK_PREFIX + ver + ".apk", wantSums = "SHA256SUMS-" + ver + ".txt";
                String apk = null, sums = null;
                JSONArray assets = r.optJSONArray("assets");
                if (assets == null) continue;
                for (int j = 0; j < assets.length(); j++) {
                    JSONObject a = assets.optJSONObject(j);
                    if (a == null) continue;
                    String n = a.optString("name", "");
                    if (n.equals(want)) apk = a.optString("browser_download_url", null);
                    if (n.equals(wantSums)) sums = a.optString("browser_download_url", null);
                }
                boolean okApk = false, okSums = false;
                for (String root : RELEASE_BASES) {
                    String base = root + tag + "/";
                    if ((base + want).equals(apk)) okApk = true;
                    if ((base + wantSums).equals(sums)) okSums = true;
                }
                if (!okApk || !okSums) continue;
                if (compare(ver, current) <= 0) continue;
                if (best == null || compare(ver, best.version) > 0) best = new Offer(ver, apk, sums, r.optString("body", ""));
            }
            return best;
        } catch (Exception e) { return null; }
    }

    /** Finds the hash for fileName in a "hash  name" listing. */
    public static String hashFor(String sums, String fileName) {
        for (String line : sums.split("\\r?\\n")) {
            String[] p = line.trim().split("\\s+");
            if (p.length >= 2 && p[p.length - 1].replace("*", "").equals(fileName) && p[0].matches("[0-9a-fA-F]{64}")) return p[0].toLowerCase();
        }
        return null;
    }
}
