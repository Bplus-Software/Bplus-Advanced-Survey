package com.bplus.surveynavigator;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class Store {
    public static final class SPoint {
        public String name; public double e, n, z; public String crs; public boolean reached;
        public double[] latLon() { return Crs.fromKey(crs).toLatLon(e, n); }
    }
    public static final class SLine {
        public String crs, layer; public boolean closed; public List<double[]> pts = new ArrayList<>();
    }

    public final List<SPoint> points = new ArrayList<>();
    public final List<SLine> lines = new ArrayList<>();
    private final File file;
    public final SharedPreferences prefs;

    public Store(Context c) {
        file = new File(c.getFilesDir(), "project.json");
        prefs = c.getSharedPreferences("sn", Context.MODE_PRIVATE);
        load();
    }

    private void load() {
        try {
            if (!file.exists()) return;
            byte[] b = new byte[(int) file.length()];
            try (FileInputStream in = new FileInputStream(file)) { int off = 0; while (off < b.length) { int k = in.read(b, off, b.length - off); if (k < 0) break; off += k; } }
            JSONObject o = new JSONObject(new String(b, StandardCharsets.UTF_8));
            JSONArray pa = o.optJSONArray("points");
            for (int i = 0; pa != null && i < pa.length(); i++) {
                JSONObject j = pa.getJSONObject(i); SPoint p = new SPoint();
                p.name = j.getString("name"); p.e = j.getDouble("e"); p.n = j.getDouble("n"); p.z = j.optDouble("z", 0);
                p.crs = j.optString("crs", "GEO"); p.reached = j.optBoolean("reached");
                points.add(p);
            }
            JSONArray la = o.optJSONArray("lines");
            for (int i = 0; la != null && i < la.length(); i++) {
                JSONObject j = la.getJSONObject(i); SLine l = new SLine();
                l.crs = j.optString("crs", "GEO"); l.layer = j.optString("layer"); l.closed = j.optBoolean("closed");
                JSONArray q = j.getJSONArray("p");
                for (int k = 0; k < q.length(); k++) { JSONArray xy = q.getJSONArray(k); l.pts.add(new double[]{xy.getDouble(0), xy.getDouble(1)}); }
                lines.add(l);
            }
        } catch (Exception ignored) { }
    }

    public synchronized void save() {
        try {
            JSONObject o = new JSONObject();
            JSONArray pa = new JSONArray();
            for (SPoint p : points) {
                JSONObject j = new JSONObject();
                j.put("name", p.name).put("e", p.e).put("n", p.n).put("z", p.z).put("crs", p.crs).put("reached", p.reached);
                pa.put(j);
            }
            JSONArray la = new JSONArray();
            for (SLine l : lines) {
                JSONObject j = new JSONObject(); JSONArray q = new JSONArray();
                for (double[] d : l.pts) q.put(new JSONArray().put(d[0]).put(d[1]));
                j.put("crs", l.crs).put("layer", l.layer).put("closed", l.closed).put("p", q);
                la.put(j);
            }
            o.put("points", pa).put("lines", la);
            File tmp = new File(file.getPath() + ".tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) { out.write(o.toString().getBytes(StandardCharsets.UTF_8)); }
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file); }
        } catch (Exception ignored) { }
    }

    public String csv() {
        StringBuilder sb = new StringBuilder("name,easting,northing,elevation,crs\n");
        for (SPoint p : points) sb.append(p.name.replace(',', ' ')).append(',').append(p.e).append(',').append(p.n).append(',').append(p.z).append(',').append(p.crs).append('\n');
        return sb.toString();
    }

    // settings
    public String lang() { return prefs.getString("lang", "system"); }
    public String theme() { return prefs.getString("theme", "system"); }
    public String mapStyle() { return prefs.getString("map", "street"); }
    public float tolerance() { return prefs.getFloat("tol", 0.5f); }
    public String crsKey() { return prefs.getString("crs", "UTM:38"); }
}
