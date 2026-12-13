// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.regex.Pattern;

/** Decides which GitHub release the app may offer. Only plain version tags with the exact APK name are eligible. */
public final class UpdateRules {
    public static final String TAG_PREFIX = "advanced-v";
    private static final String RELEASE_BASE = "https://github.com/Bplus-Software/Bplus-Advanced-Survey/releases/download/";
    public static final String APK_PREFIX = "bplus-advanced-survey-";
    private static final Pattern TAG = Pattern.compile("^advanced-v\\d+(\\.\\d+){1,3}$");

    private static final String TEST_SUFFIX="-manual-test";
    static boolean testTag(String tag){return tag!=null&&tag.endsWith(TEST_SUFFIX)&&plainTag(tag.substring(0,tag.length()-TEST_SUFFIX.length()));}
    static String versionOf(String tag){return strip(testTag(tag)?tag.substring(0,tag.length()-TEST_SUFFIX.length()):tag);}
    static String apkName(String version,boolean test){return APK_PREFIX+version+(test?TEST_SUFFIX:"")+".apk";}
    static String sumsName(String version,boolean test){return "SHA256SUMS-"+(test?"manual-test-":"")+version+".txt";}
    public static final class Offer {
        public final String version, apkUrl, sumsUrl, notes;
        public final boolean test;
        Offer(String v,String a,String s,String n){this(v,a,s,n,false);}
        Offer(String v,String a,String s,String n,boolean test){version=v;apkUrl=a;sumsUrl=s;notes=n;this.test=test;}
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
    public static Offer pick(String releasesJson,String current){return pick(releasesJson,current,false);}
    public static Offer pick(String releasesJson, String current,boolean includeTests) {
        try {
            JSONArray arr = new JSONArray(releasesJson);
            Offer best = null;
            for (int i = 0; i < Math.min(arr.length(), 20); i++) {
                JSONObject r = arr.optJSONObject(i);
                if (r == null || r.optBoolean("draft")) continue;
                String tag = r.optString("tag_name", "");
                boolean test=testTag(tag);
                if(!plainTag(tag)&&!(includeTests&&test&&r.optBoolean("prerelease")))continue;
                String ver=versionOf(tag);
                String want=apkName(ver,test),wantSums=sumsName(ver,test);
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
                String base = RELEASE_BASE + tag + "/";
                if (!(base + want).equals(apk) || !(base + wantSums).equals(sums)) continue;
                if (compare(ver, current) <= 0) continue;
                if(best==null||compare(ver,best.version)>0||(compare(ver,best.version)==0&&best.test&&!test))
                    best=new Offer(ver,apk,sums,r.optString("body",""),test);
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
