// Survey Navigator - GPLv3-or-later. See LICENSE.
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
        public String name; public double e, n, z; public boolean hasZ; public String crs; public boolean reached; public String layer = ""; public String code = "";
        public double[] latLon() { return Crs.fromKey(crs).toLatLon(e, n); }
    }
    public static final class SLine {
        public String crs, layer; public boolean closed; public List<double[]> pts = new ArrayList<>();
        public int color;    // ACI 1-255, 0 = Auto (areas red / lines green)
        public int colorRgb; // 0xRRGGBB true color, 0 = none
        /** "" plain polyline; "C" circle (pts[0] center, param radius); "A" arc (3 points: start, on-arc, end); "R" revision cloud (boundary vertices, param bulge). */
        public String kind = "";
        public double param;
        /** Leader text ("L" kind only). */
        public String text = "";
        public boolean isCircle() { return "C".equals(kind); }
        public boolean isArc() { return "A".equals(kind); }
        public boolean isCloud() { return "R".equals(kind); }
        /** "L" leader: pts = arrow point, bend, text end; the arrowhead and text travel with it as one shape. */
        public boolean isLeader() { return "L".equals(kind); }
        public boolean isPlain() { return kind == null || kind.isEmpty(); }
    }

    /** The text of a leader as a normal text at the end of its landing line (used by PDF print). */
    public static SText leaderText(SLine l) {
        SText t = new SText(); t.crs = l.crs; t.layer = l.layer; t.text = l.text == null ? "" : l.text; t.color = l.color; t.colorRgb = l.colorRgb;
        double[] p = l.pts.get(l.pts.size() - 1); t.e = p[0]; t.n = p[1]; return t;
    }

    public static final class SText {
        public String crs, layer, text; public double e, n, h;
        public int color;    // ACI 1-255, 0 = Auto
        public int colorRgb; // 0xRRGGBB true color, 0 = none
        public double[] latLon() { return Crs.fromKey(crs).toLatLon(e, n); }
    }

    /** Paper-space layout remembered from the imported CAD file (paper size in mm). */
    public static final class SLayout {
        public String name; public double paperW, paperH; public String paperName = "";
    }

    /** Project summary shown in the projects list. */
    public static final class Proj {
        public String id, name, crs; public long modified; public int count;
    }

    public final List<SPoint> points = new ArrayList<>();
    public final List<SLine> lines = new ArrayList<>();
    public final List<SText> texts = new ArrayList<>();
    /** Layouts of the CAD file this project was imported from (view/print info only). */
    public final List<SLayout> layouts = new ArrayList<>();
    /** Layers the user switched off (kept per project). */
    public final java.util.Set<String> hidden = new java.util.HashSet<>();
    /** Imported DXF this project came from, if the system lets us write back to it. */
    public String srcUri = "", srcName = "";
    public boolean dirty;
    private final List<String> undo = new ArrayList<>(), redo = new ArrayList<>();
    private final File dir, legacy;
    public final SharedPreferences prefs;
    private final boolean arabic;
    private String curId; private Proj cur;

    public Store(Context c) {
        dir = new File(c.getFilesDir(), "projects"); dir.mkdirs();
        legacy = new File(c.getFilesDir(), "project.json");
        prefs = c.getSharedPreferences("sn", Context.MODE_PRIVATE);
        String l = prefs.getString("lang", "system");
        arabic = l.equals("ar") || (l.equals("system") && java.util.Locale.getDefault().getLanguage().equals("ar"));
        migrate();
        curId = prefs.getString("cur", "");
        if (curId.isEmpty() || !file(curId).exists()) {
            List<Proj> all = projects();
            if (all.isEmpty()) curId = createFile(defaultName(1), prefs.getString("crs", "UTM:38"));
            else curId = all.get(0).id;
            prefs.edit().putString("cur", curId).apply();
        }
        load();
    }

    private String defaultName(int n) { return (arabic ? "مشروع " : "Project ") + n; }
    private File file(String id) { return new File(dir, id + ".json"); }
    private File draft(String id) { return new File(dir, id + ".draft"); }

    /** Version 1.0.3 and older kept one project.json. It becomes the first project; the old file is kept. */
    private void migrate() {
        if (!legacy.exists()) return;
        File[] have = dir.listFiles((d, n) -> n.endsWith(".json"));
        if (have == null || have.length == 0) {
            try {
                JSONObject o = new JSONObject(read(legacy));
                o.put("name", defaultName(1)).put("crs", prefs.getString("crs", "UTM:38")).put("modified", legacy.lastModified());
                write(file("p" + legacy.lastModified()), o.toString());
                prefs.edit().putString("cur", "p" + legacy.lastModified()).apply();
            } catch (Exception ignored) { return; }
        }
        legacy.renameTo(new File(legacy.getPath() + ".migrated"));
    }

    private static String read(File f) throws IOException {
        byte[] b = new byte[(int) f.length()];
        try (FileInputStream in = new FileInputStream(f)) { int off = 0; while (off < b.length) { int k = in.read(b, off, b.length - off); if (k < 0) break; off += k; } }
        return new String(b, StandardCharsets.UTF_8);
    }
    private static void write(File f, String text) throws IOException {
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) { out.write(text.getBytes(StandardCharsets.UTF_8)); }
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f); }
    }

    private String createFile(String name, String crs) {
        String id = "p" + System.currentTimeMillis();
        while (file(id).exists()) id += "x";
        try { write(file(id), new JSONObject().put("name", name).put("crs", crs).put("modified", System.currentTimeMillis()).put("points", new JSONArray()).put("lines", new JSONArray()).toString()); } catch (Exception ignored) { }
        return id;
    }

    public List<Proj> projects() {
        List<Proj> out = new ArrayList<>();
        File[] fs = dir.listFiles((d, n) -> n.endsWith(".json"));
        if (fs == null) return out;
        for (File f : fs) {
            try {
                JSONObject o = new JSONObject(read(f)); Proj p = new Proj();
                p.id = f.getName().substring(0, f.getName().length() - 5); p.name = o.optString("name", p.id); p.crs = o.optString("crs", "UTM:38");
                p.modified = o.optLong("modified", f.lastModified()); JSONArray pa = o.optJSONArray("points"); p.count = pa == null ? 0 : pa.length();
                out.add(p);
            } catch (Exception ignored) { }
        }
        java.util.Collections.sort(out, (x, y) -> Long.compare(y.modified, x.modified));
        return out;
    }

    public String currentId() { return curId; }
    public String projectName() { return cur == null ? "" : cur.name; }

    /** Called with "bad" (a project file could not be read; a copy was kept) or "save" (writing failed). May be called from any thread. */
    public volatile java.util.function.Consumer<String> onProblem;
    public volatile boolean badProject;
    private void problem(String kind) { java.util.function.Consumer<String> c = onProblem; if (c != null) try { c.accept(kind); } catch (RuntimeException ignored) { } }

    private void load() {
        cur = new Proj(); cur.id = curId; cur.name = curId; cur.crs = prefs.getString("crs", "UTM:38");
        undo.clear(); redo.clear(); dirty = false;
        try { JSONObject o = new JSONObject(read(file(curId))); cur.name = o.optString("name", curId); cur.crs = o.optString("crs", cur.crs); cur.modified = o.optLong("modified"); apply(o); }
        catch (Exception ex) {
            File bad = file(curId);
            if (bad.exists()) {   // unreadable file: keep a copy so the next save cannot destroy it
                try { File keep = new File(bad.getPath() + ".bad-" + System.currentTimeMillis()); java.nio.file.Files.copy(bad.toPath(), keep.toPath()); } catch (Exception ignored) { }
                badProject = true; problem("bad");
            }
            apply(new JSONObject());
        }
        restoreDraft();
    }

    private void restoreDraft() {
        File d = draft(curId);
        if (!d.exists()) return;
        try { JSONObject o = new JSONObject(read(d)); apply(o); dirty = true; } catch (Exception ignored) { d.delete(); }
    }

    /** Fills the in-memory project from JSON. */
    private void apply(JSONObject o) {
        points.clear(); lines.clear(); texts.clear(); layouts.clear(); hidden.clear(); srcUri = o.optString("srcUri", ""); srcName = o.optString("srcName", "");
        try {
            JSONArray ya = o.optJSONArray("layouts");
            for (int i = 0; ya != null && i < ya.length(); i++) { JSONObject j = ya.getJSONObject(i); SLayout lo = new SLayout();
                lo.name = j.optString("n"); lo.paperW = j.optDouble("w", 0); lo.paperH = j.optDouble("h", 0); lo.paperName = j.optString("p", ""); layouts.add(lo); }
        } catch (Exception ignored) { }
        try {
            JSONArray pa = o.optJSONArray("points");
            for (int i = 0; pa != null && i < pa.length(); i++) {
                JSONObject j = pa.getJSONObject(i); SPoint p = new SPoint();
                p.name = j.getString("name"); p.e = j.getDouble("e"); p.n = j.getDouble("n"); p.z = j.optDouble("z", 0); p.hasZ = j.optBoolean("hz");
                p.crs = j.optString("crs", "GEO"); p.reached = j.optBoolean("reached"); p.layer = j.optString("layer", ""); p.code = j.optString("code", "");
                points.add(p);
            }
            JSONArray la = o.optJSONArray("lines");
            for (int i = 0; la != null && i < la.length(); i++) {
                JSONObject j = la.getJSONObject(i); SLine l = new SLine();
                l.crs = j.optString("crs", "GEO"); l.layer = j.optString("layer"); l.closed = j.optBoolean("closed");
                l.color = j.optInt("c", 0); l.colorRgb = j.optInt("crgb", 0);
                l.kind = j.optString("k", ""); l.param = j.optDouble("pr", 0); l.text = j.optString("tx", "");
                JSONArray q = j.getJSONArray("p");
                for (int k = 0; k < q.length(); k++) { JSONArray xy = q.getJSONArray(k); l.pts.add(xy.length() > 2 ? new double[]{xy.getDouble(0), xy.getDouble(1), xy.getDouble(2)} : new double[]{xy.getDouble(0), xy.getDouble(1)}); }
                lines.add(l);
            }
            JSONArray ta = o.optJSONArray("texts");
            for (int i = 0; ta != null && i < ta.length(); i++) {
                JSONObject j = ta.getJSONObject(i); SText t = new SText();
                t.crs = j.optString("crs", "GEO"); t.layer = j.optString("layer", ""); t.text = j.optString("text"); t.e = j.getDouble("e"); t.n = j.getDouble("n"); t.h = j.optDouble("h", 0);
                t.color = j.optInt("c", 0); t.colorRgb = j.optInt("crgb", 0);
                texts.add(t);
            }
            JSONArray ha = o.optJSONArray("hidden");
            for (int i = 0; ha != null && i < ha.length(); i++) hidden.add(ha.getString(i));
        } catch (Exception ignored) { }
    }

    private JSONObject toJson() throws Exception {
        JSONObject o = new JSONObject();
        JSONArray pa = new JSONArray();
        for (SPoint p : points) {
            JSONObject j = new JSONObject();
            j.put("name", p.name).put("e", p.e).put("n", p.n).put("z", p.z).put("hz", p.hasZ).put("crs", p.crs).put("reached", p.reached).put("layer", p.layer == null ? "" : p.layer).put("code", p.code == null ? "" : p.code);
            pa.put(j);
        }
        JSONArray la = new JSONArray();
        for (SLine l : lines) {
            JSONObject j = new JSONObject(); JSONArray q = new JSONArray();
            for (double[] d : l.pts) q.put(d.length > 2 ? new JSONArray().put(d[0]).put(d[1]).put(d[2]) : new JSONArray().put(d[0]).put(d[1]));
            j.put("crs", l.crs).put("layer", l.layer).put("closed", l.closed).put("p", q);
            if (l.color != 0) j.put("c", l.color); if (l.colorRgb != 0) j.put("crgb", l.colorRgb);
            if (!l.isPlain()) { j.put("k", l.kind); if (l.param != 0) j.put("pr", l.param); if (l.text != null && !l.text.isEmpty()) j.put("tx", l.text); }
            la.put(j);
        }
        JSONArray ta = new JSONArray();
        for (SText t : texts) { JSONObject j = new JSONObject().put("crs", t.crs).put("layer", t.layer == null ? "" : t.layer).put("text", t.text).put("e", t.e).put("n", t.n).put("h", t.h);
            if (t.color != 0) j.put("c", t.color); if (t.colorRgb != 0) j.put("crgb", t.colorRgb); ta.put(j); }
        JSONArray ya = new JSONArray();
        for (SLayout lo : layouts) { try { ya.put(new JSONObject().put("n", lo.name).put("w", lo.paperW).put("h", lo.paperH).put("p", lo.paperName == null ? "" : lo.paperName)); } catch (Exception ignored) { } }
        JSONArray ha = new JSONArray(); for (String h : hidden) ha.put(h);
        o.put("name", cur.name).put("crs", cur.crs).put("modified", cur.modified).put("points", pa).put("lines", la).put("texts", ta).put("hidden", ha).put("srcUri", srcUri).put("srcName", srcName).put("layouts", ya);
        return o;
    }

    /** Writes the project for good and clears the unsaved-edits draft. */
    public synchronized void save() {
        try { cur.modified = System.currentTimeMillis(); write(file(curId), toJson().toString()); draft(curId).delete(); dirty = false; } catch (Exception ex) { problem("save"); }
    }

    /** Records an edit: it is kept in a draft file (survives a crash) until save() or discard(). */
    public synchronized void edited() {
        dirty = true;
        try { write(draft(curId), toJson().toString()); } catch (Exception ex) { problem("save"); }
    }

    /** For view-only changes such as layer visibility: saves normally unless edits are waiting. */
    public void saveView() { if (dirty) edited(); else save(); }

    /** Drops the unsaved edits and reloads the last saved state. */
    public synchronized void discard() { draft(curId).delete(); load(); }

    // undo / redo of edits
    public synchronized void pushUndo() {
        try { undo.add(toJson().toString()); } catch (Exception ignored) { }
        if (undo.size() > 60) undo.remove(0);
        redo.clear();
    }
    public boolean canUndo() { return !undo.isEmpty(); }
    public boolean canRedo() { return !redo.isEmpty(); }
    public synchronized boolean undo() { return step(undo, redo); }
    public synchronized boolean redo() { return step(redo, undo); }
    private boolean step(List<String> from, List<String> to) {
        if (from.isEmpty()) return false;
        try {
            String now = toJson().toString(); String s = from.remove(from.size() - 1);
            apply(new JSONObject(s)); to.add(now); edited(); return true;
        } catch (Exception e) { return false; }
    }

    // projects
    public void switchTo(String id) {
        if (!file(id).exists()) return;
        save(); curId = id; prefs.edit().putString("cur", id).apply(); load();
    }
    public String create(String name, String crs) {
        save(); String id = createFile(name.trim().isEmpty() ? defaultName(projects().size() + 1) : name.trim(), crs);
        curId = id; prefs.edit().putString("cur", id).apply(); load(); return id;
    }
    public void rename(String id, String name) {
        if (name.trim().isEmpty()) return;
        if (id.equals(curId)) { cur.name = name.trim(); save(); return; }
        try { JSONObject o = new JSONObject(read(file(id))); o.put("name", name.trim()); write(file(id), o.toString()); } catch (Exception ex) { problem("save"); }
    }
    public String duplicate(String id, String name) {
        if (id.equals(curId)) save();
        String nid = "p" + System.currentTimeMillis(); while (file(nid).exists()) nid += "x";
        try { JSONObject o = new JSONObject(read(file(id))); o.put("name", name).put("modified", System.currentTimeMillis()); write(file(nid), o.toString()); return nid; } catch (Exception e) { return null; }
    }
    /** Deletes a project. If it was the open one, opens another, or a fresh empty one when none is left. */
    public void delete(String id) {
        file(id).delete(); draft(id).delete();
        if (!id.equals(curId)) return;
        List<Proj> all = projects();
        curId = all.isEmpty() ? createFile(defaultName(1), prefs.getString("crs", "UTM:38")) : all.get(0).id;
        prefs.edit().putString("cur", curId).apply(); load();
    }
    public void setCrs(String key) { cur.crs = key; prefs.edit().putString("crs", key).apply(); save(); }

    public String csv() {
        StringBuilder sb = new StringBuilder("name,easting,northing,elevation,crs\n");
        for (SPoint p : points) sb.append(p.name.replace(',', ' ')).append(',').append(p.e).append(',').append(p.n).append(',').append(p.z).append(',').append(p.crs).append('\n');
        return sb.toString();
    }

    // settings
    public String lang() { return prefs.getString("lang", "system"); }
    public String theme() { return prefs.getString("theme", "system"); }
    public String mapStyle() { String s = prefs.getString("map", "street"); if (s.equals("white") || s.equals("black")) { s = "nomap"; prefs.edit().putString("map", s).apply(); } return s; }   // 1.0.20: White/Black merged into No Map (approved Dec 9)
    public float tolerance() { return prefs.getFloat("tol", 0.5f); }
    public String crsKey() { return cur != null ? cur.crs : prefs.getString("crs", "UTM:38"); }
}
