// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import org.json.JSONArray;
import org.json.JSONObject;
import org.osmdroid.util.BoundingBox;
import java.util.ArrayList;
import java.util.List;

/** Places search client (approved Dec 11): submit-only queries to the B+ relay
    (Cloudflare Worker + Durable-Object limiter in front of Geoapify). No autocomplete. */
public final class Places {
    /** Live relay on Basem's Cloudflare Free (deployed Dec 11): Worker + Durable-Object limiter in front of Geoapify. */
    public static String ENDPOINT = "https://bplus-search.basem-sadoun.workers.dev/search";
    public static boolean configured() { return !ENDPOINT.contains("PENDING"); }

    public static final class R { public String name = "", context = ""; public double lat, lon; public BoundingBox bbox; }

    public static String url(String base, String q, String lang) { return url(base, q, lang, null, null); }

    /** lat/lon = optional map center; the relay turns it into a proximity bias (verified to fix district ranking Dec 11). */
    public static String url(String base, String q, String lang, Double lat, Double lon) {
        String u = base + "?q=" + java.net.URLEncoder.encode(q) + "&lang=" + lang;
        if (lat != null && lon != null) u += "&lat=" + lat + "&lon=" + lon;
        return u;
    }

    /** One GET with the app identity; null on any failure (caller falls back, never retries in a storm). */
    public static String httpGet(String url) { Resp r = httpGet2(url); return r == null ? null : r.body; }

    /** Body + HTTP status: 429 (relay busy) must be distinguishable from a genuine empty result set (Dec 12). */
    public static final class Resp { public final int code; public final String body; Resp(int c, String b) { code = c; body = b; } }

    public static Resp httpGet2(String url) {
        try {
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
            c.setRequestProperty("User-Agent", "BplusAdvancedSurvey/1.0 (Android)");
            c.setConnectTimeout(12000); c.setReadTimeout(15000);
            int code = c.getResponseCode();
            java.io.InputStream in = code >= 400 && c.getErrorStream() != null ? c.getErrorStream() : c.getInputStream();
            java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(in));
            StringBuilder b = new StringBuilder(); String line; while ((line = r.readLine()) != null) b.append(line); r.close();
            return new Resp(code, b.toString());
        } catch (Exception ex) { return null; }
    }

    /** Why a search failed: "busy" on HTTP 429 (relay rate-limit / queue full), else the relay's error marker, else null. */
    public static String errorOf(int code, String body) {
        if (code == 429) return "busy";
        return errorOf(body);
    }

    /** The relay's error marker ("daily_cap", "upstream", "unconfigured"), or null when the body carries results. */
    public static String errorOf(String body) {
        if (body == null) return null;
        try { String e = new JSONObject(body).optString("error"); return e.isEmpty() ? null : e; } catch (Exception ex) { return null; }
    }

    /** Relay response -> results; null when unusable or when the relay signalled an error. bbox arrives [south,west,north,east]. */
    public static List<R> parse(String body) {
        if (body == null) return null;
        try {
            if (errorOf(body) != null) return null;
            JSONArray a = new JSONObject(body).getJSONArray("results");
            List<R> out = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                R r = new R();
                r.name = o.optString("name"); r.context = o.optString("context");
                r.lat = o.getDouble("lat"); r.lon = o.getDouble("lon");
                if (o.has("bbox")) {
                    JSONArray bb = o.getJSONArray("bbox");
                    r.bbox = new BoundingBox(bb.getDouble(2), bb.getDouble(3), bb.getDouble(0), bb.getDouble(1));
                }
                out.add(r);
            }
            return out;
        } catch (Exception ex) { return null; }
    }
}
