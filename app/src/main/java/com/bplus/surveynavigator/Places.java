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

    public static String url(String base, String q, String lang) {
        try { return base + "?q=" + java.net.URLEncoder.encode(q, "UTF-8") + "&lang=" + ("ar".equals(lang) ? "ar" : "en"); }
        catch (java.io.UnsupportedEncodingException impossible) { throw new AssertionError(impossible); }
    }

    public static final class Resp { public final int code; public final String body; Resp(int c, String b) { code = c; body = b; } }

    /** One user-submitted request. Cancel disconnects any in-flight connection and blocks queued work. */
    static final class Request {
        private volatile boolean cancelled;
        private java.net.HttpURLConnection connection;
        synchronized void cancel() { cancelled = true; if (connection != null) connection.disconnect(); }
        Resp get(String url) {
            java.net.HttpURLConnection c = null;
            try {
                synchronized(this) {
                    if(cancelled)return null;
                    c=(java.net.HttpURLConnection)new java.net.URL(url).openConnection();
                    c.setInstanceFollowRedirects(false);
                    c.setRequestProperty("User-Agent", "BplusAdvancedSurvey/1.0 (Android)");
                    c.setConnectTimeout(12000); c.setReadTimeout(15000); connection=c;
                }
                if(cancelled)return null;
                int code=c.getResponseCode();
                java.io.InputStream in=code>=400 ? c.getErrorStream() : c.getInputStream();
                if(in==null)return new Resp(code,"");
                try(java.io.Reader r=new java.io.InputStreamReader(in,java.nio.charset.StandardCharsets.UTF_8)) {
                    char[] buf=new char[1024]; StringBuilder b=new StringBuilder();
                    for(int n;!cancelled && (n=r.read(buf))!=-1;) { if(b.length()+n>256000)return null; b.append(buf,0,n); }
                    return cancelled?null:new Resp(code,b.toString());
                }
            } catch(Exception ex) { return null; }
            finally { synchronized(this) { if(c!=null)c.disconnect(); connection=null; } }
        }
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
