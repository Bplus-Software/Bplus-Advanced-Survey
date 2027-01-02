// B+ GeoCAD Studio - GPLv3-or-later. See LICENSE.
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
        public String name; public double e, n, z; public boolean hasZ; public String crs; public boolean reached; public String layer = ""; public String code = ""; public String zs = ""; public String zg = "";
        /** Row id in the SurPad .PD file this point came from, 0 when it did not come from one (Jan 2). */
        public long pdId;   /* zs: Z source ("" unknown, file, manual, vertices, converted); zg: geoid label when the app applied one (approved Dec 11) */
        // Temporary CAD view provenance; never written to a project.
        boolean cadNameFromDrawingText;
        public double[] latLon() { return Crs.fromKey(crs).toLatLon(e, n); }
    }
    public static final class SLine {
        public String crs, layer; public boolean closed; public List<double[]> pts = new ArrayList<>();
        public String sourceName = "";
        public int sourceBoundary;
        /** Row id in the SurPad .PD file this shape came from, 0 when it did not come from one (Jan 2). */
        public long pdId;
        public int color;    // ACI 1-255, 0 = Auto (areas red / lines green)
        public int colorRgb; // 0xRRGGBB true color, 0 = none
        /** "" plain polyline; "C" circle (pts[0] center, param radius); "A" arc (3 points: start, on-arc, end); "R" revision cloud (boundary vertices, param bulge). */
        public String kind = "";
        public double param;
        /** Leader text ("L" kind only). */
        public String text = "";
        /** DXF linetype name; "" = ByLayer (approved Dec 9). */
        public String ltype = "";
        /** Lineweight mm*100; 0 = ByLayer (approved Dec 9). */
        public int weight;
        public boolean isCircle() { return "C".equals(kind); }
        public boolean isArc() { return "A".equals(kind); }
        public boolean isCloud() { return "R".equals(kind); }
        /** "L" leader: pts = arrow point, bend, text end; the arrowhead and text travel with it as one shape. */
        public boolean isLeader() { return "L".equals(kind); }
        public boolean isPlain() { return kind == null || kind.isEmpty(); }
        /** "H" hatch (approved Dec 9). */
        public boolean isHatch() { return "H".equals(kind); }
        /** Hatch: pts = closed outer ring; islands = hole rings; defs rows {angleDeg, baseX, baseY, offX, offY, ndash, dash...} pre-scale file units. */
        public boolean hatchSolid; public String hatchPattern = ""; public double hatchAngle, hatchScale = 1;
        public List<List<double[]>> islands = new ArrayList<>();
        public List<double[]> hatchDefs = new ArrayList<>();
        /** Render cache for clipped pattern segments; keyed by Hatch.key (rebuilt after boundary edits). */
        public transient List<double[]> hatchSegs; public transient long hatchKey = Long.MIN_VALUE;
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

    /** An imported block definition (approved Dec 9): member shapes relative to the block base point, in the project CRS units. */
    public static final class SBlk {
        public String name;
        public List<SLine> members = new ArrayList<>();
        public List<SIns> inserts = new ArrayList<>();   // nested inserts, coordinates relative to the base point (approved Dec 9)
        public SBlk(String n) { name = n; }
    }
    /** A placed block instance (approved Dec 9): insert point + scale + CCW rotation degrees. Read/render/place only, no editing. */
    public static final class SIns {
        public String name, crs;
        public double e, n, sx = 1, sy = 1, rot;
        /** The insert's own layer ("" = none). A hidden layer hides the whole block (Basem, Dec 29). */
        public String layer = "";
        /** Settings that apply to every member of this placement: 0 / "" means the member keeps its own (Basem, Dec 29). */
        public int color, colorRgb;
        public String ltype = "";
        public int weight;
    }
    public final List<SBlk> blocks = new ArrayList<>();
    public final List<SIns> inserts = new ArrayList<>();
    public SBlk blockDef(String name) { for (SBlk b : blocks) if (b.name.equals(name)) return b; return null; }

    /** A named layer definition (approved Dec 9): default colour, linetype and lineweight for entities that leave them ByLayer.
        Linetypes follow DXF names; "" or "CONTINUOUS" is solid. Weight is mm*100 (DXF group 370), 0 = default. */
    public static final class SLayer {
        public String name;
        public int color;    // ACI 1-255, 0 = Auto
        public int colorRgb; // 0xRRGGBB true color, 0 = none
        public String ltype = "";
        public int weight;   // mm*100, 0 = default
        public SLayer(String n) { name = n; }
    }
    /** DXF linetype names offered in the UI; "" means ByLayer on an entity. */
    public static final String[] LTYPES = {"", "CONTINUOUS", "DASHED", "DOTTED", "DASHDOT", "CENTER"};
    /** Lineweights (mm*100) offered in the UI; 0 means ByLayer on an entity / default on a layer. */
    public static final int[] LWEIGHTS = {0, 13, 25, 35, 50, 70, 100, 140, 200, 211};   // the CAD set, up to 2.11 mm (Basem, Dec 31)

    public final List<SLayer> layers = new ArrayList<>();
    public SLayer layerDef(String name) {
        if (name == null) name = "";
        for (SLayer d : layers) if (d.name.equals(name)) return d;
        return null;
    }
    /** Find or create the definition for a layer name. */
    public SLayer layerDefOrAdd(String name) {
        if (name == null) name = "";
        SLayer d = layerDef(name); if (d != null) return d;
        d = new SLayer(name); layers.add(d); return d;
    }
    /** Dash pattern for a linetype name, or null for continuous. Lengths in px, scaled by the stroke width. */
    public static android.graphics.DashPathEffect dashFor(String ltype, float w) {
        if (ltype == null) return null;
        switch (ltype) {
            case "DASHED": return new android.graphics.DashPathEffect(new float[]{6 * w, 3 * w}, 0);
            case "DOTTED": return new android.graphics.DashPathEffect(new float[]{w, 3 * w}, 0);
            case "DASHDOT": return new android.graphics.DashPathEffect(new float[]{6 * w, 2 * w, w, 2 * w}, 0);
            case "CENTER": return new android.graphics.DashPathEffect(new float[]{8 * w, 2 * w, 2 * w, 2 * w}, 0);
            default: return null;
        }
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
    SLine transientLine; // provisional copy is visible on the map but never saved or snapshotted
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
            if (curId == null) { // Filesystem unavailable at startup: keep a usable in-memory project and permit Save to retry.
                curId = "p" + System.currentTimeMillis();
                cur = new Proj(); cur.id = curId; cur.name = defaultName(1); cur.crs = prefs.getString("crs", "UTM:38");
                dirty = true;
                return;
            }
            prefs.edit().putString("cur", curId).apply();
        }
        load();
    }

    /** Separate in-memory drawing. Constructing it never loads, writes or changes the active project. */
    private Store(Store active, String name, Crs crs) {
        dir = active.dir; legacy = active.legacy; prefs = active.prefs; arabic = active.arabic;
        cur = new Proj(); cur.name = name; cur.crs = crs.key; cur.modified = System.currentTimeMillis();
    }
    Store detachedDrawing(String name, Crs crs) { return new Store(this, name, crs); }
    String saveDetachedDrawing() throws Exception {
        if (curId != null || cur.name.trim().isEmpty() || (points.isEmpty() && lines.isEmpty() && texts.isEmpty() && inserts.isEmpty()))
            throw new IOException("Invalid new drawing project");
        String id; do { id = "p" + java.util.UUID.randomUUID(); } while (file(id).exists());
        write(file(id), toJson().toString());
        return id;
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
        File tmp = File.createTempFile(f.getName() + ".", ".tmp", f.getParentFile());
        try {
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(text.getBytes(StandardCharsets.UTF_8));
                out.getFD().sync();
            }
            // Same-directory rename replaces atomically on Android. Never delete the last saved copy.
            if (!tmp.renameTo(f)) throw new IOException("Could not replace " + f.getName());
        } finally { tmp.delete(); }
    }

    private String createFile(String name, String crs) {
        String id = "p" + System.currentTimeMillis();
        while (file(id).exists()) id += "x";
        try { write(file(id), new JSONObject().put("name", name).put("crs", crs).put("modified", System.currentTimeMillis()).put("points", new JSONArray()).put("lines", new JSONArray()).toString()); }
        catch (Exception ex) { problem("save"); return null; }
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
    private boolean unreadableOriginal;
    private void backUpUnreadableOriginal() throws IOException {
        File original = file(curId);
        if (!original.exists()) return;
        File recovery = File.createTempFile(original.getName() + ".bad-", ".bak", dir);
        // java.nio.file was added to Android at API 26, but recovery must work on API 24 and 25 too.
        try (FileInputStream in = new FileInputStream(original); FileOutputStream out = new FileOutputStream(recovery)) {
            byte[] buffer = new byte[8192];
            for (int count; (count = in.read(buffer)) != -1;) out.write(buffer, 0, count);
            out.getFD().sync();
        } catch (IOException ex) { recovery.delete(); throw ex; }
    }
    private void problem(String kind) { java.util.function.Consumer<String> c = onProblem; if (c != null) try { c.accept(kind); } catch (RuntimeException ignored) { } }

    private void load() {
        cur = new Proj(); cur.id = curId; cur.name = curId; cur.crs = prefs.getString("crs", "UTM:38");
        undo.clear(); redo.clear(); dirty = false; unreadableOriginal = false;
        try { JSONObject o = new JSONObject(read(file(curId))); cur.name = o.optString("name", curId); cur.crs = o.optString("crs", cur.crs); cur.modified = o.optLong("modified"); apply(o); }
        catch (Exception ex) {
            File bad = file(curId);
            if (bad.exists()) {   // unreadable file: keep a copy so the next save cannot destroy it
                unreadableOriginal = true;
                try { backUpUnreadableOriginal(); unreadableOriginal = false; } catch (IOException ignored) { }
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
        points.clear(); lines.clear(); transientLine=null; texts.clear(); layouts.clear(); layers.clear(); blocks.clear(); inserts.clear(); hidden.clear(); srcUri = o.optString("srcUri", ""); srcName = o.optString("srcName", "");
        try {
            JSONArray ya = o.optJSONArray("layouts");
            for (int i = 0; ya != null && i < ya.length(); i++) { JSONObject j = ya.getJSONObject(i); SLayout lo = new SLayout();
                lo.name = j.optString("n"); lo.paperW = j.optDouble("w", 0); lo.paperH = j.optDouble("h", 0); lo.paperName = j.optString("p", ""); layouts.add(lo); }
        } catch (Exception ignored) { }
        try {
            JSONArray pa = o.optJSONArray("points");
            for (int i = 0; pa != null && i < pa.length(); i++) {
                JSONObject j = pa.getJSONObject(i); SPoint p = new SPoint();
                p.name = j.getString("name"); p.e = j.getDouble("e"); p.n = j.getDouble("n"); p.z = j.optDouble("z", 0); p.hasZ = j.optBoolean("hz"); p.zs = j.optString("zs", ""); p.zg = j.optString("zg", "");
                p.crs = j.optString("crs", "GEO"); p.reached = j.optBoolean("reached"); p.layer = j.optString("layer", ""); p.code = j.optString("code", "");
                p.pdId = j.optLong("pdId", 0);
                points.add(p);
            }
            JSONArray la = o.optJSONArray("lines");
            for (int i = 0; la != null && i < la.length(); i++) {
                JSONObject j = la.getJSONObject(i); SLine l = new SLine();
                l.crs = j.optString("crs", "GEO"); l.layer = j.optString("layer"); l.closed = j.optBoolean("closed"); l.pdId = j.optLong("pdId", 0);
                l.sourceName=j.optString("sourceName", "");l.sourceBoundary=j.optInt("sourceBoundary",0);
                l.color = j.optInt("c", 0); l.colorRgb = j.optInt("crgb", 0);
                l.ltype = j.optString("lt", ""); l.weight = j.optInt("w", 0);
                l.kind = j.optString("k", ""); l.param = j.optDouble("pr", 0); l.text = j.optString("tx", "");
                JSONArray q = j.getJSONArray("p");
                for (int k = 0; k < q.length(); k++) { JSONArray xy = q.getJSONArray(k); l.pts.add(xy.length() > 2 ? new double[]{xy.getDouble(0), xy.getDouble(1), xy.getDouble(2)} : new double[]{xy.getDouble(0), xy.getDouble(1)}); }
                readHatch(l, j);
                lines.add(l);
            }
            JSONArray ta = o.optJSONArray("texts");
            for (int i = 0; ta != null && i < ta.length(); i++) {
                JSONObject j = ta.getJSONObject(i); SText t = new SText();
                t.crs = j.optString("crs", "GEO"); t.layer = j.optString("layer", ""); t.text = j.optString("text"); t.e = j.getDouble("e"); t.n = j.getDouble("n"); t.h = j.optDouble("h", 0);
                t.color = j.optInt("c", 0); t.colorRgb = j.optInt("crgb", 0);
                texts.add(t);
            }
            JSONArray ya2 = o.optJSONArray("layers");
            for (int i = 0; ya2 != null && i < ya2.length(); i++) { JSONObject j = ya2.getJSONObject(i);
                SLayer d = new SLayer(j.optString("name", "")); d.color = j.optInt("c", 0); d.colorRgb = j.optInt("crgb", 0); d.ltype = j.optString("lt", ""); d.weight = j.optInt("w", 0); layers.add(d); }
            JSONArray ba = o.optJSONArray("blocks");
            for (int i = 0; ba != null && i < ba.length(); i++) { JSONObject j = ba.getJSONObject(i);
                SBlk bk = new SBlk(j.optString("name", "")); JSONArray ma = j.optJSONArray("m");
                for (int k = 0; ma != null && k < ma.length(); k++) { JSONObject mj = ma.getJSONObject(k);
                    SLine ml = new SLine(); ml.crs = mj.optString("crs", "GEO"); ml.layer = mj.optString("layer"); ml.closed = mj.optBoolean("closed");
                    ml.color = mj.optInt("c", 0); ml.colorRgb = mj.optInt("crgb", 0); ml.kind = mj.optString("kind", ""); ml.param = mj.optDouble("param", 0);
                    ml.ltype = mj.optString("lt", ""); ml.weight = mj.optInt("w", 0);
                    JSONArray mp = mj.optJSONArray("p");
                    for (int q = 0; mp != null && q < mp.length(); q++) { JSONArray v = mp.getJSONArray(q); double[] d = new double[v.length()]; for (int u = 0; u < v.length(); u++) d[u] = v.getDouble(u); ml.pts.add(d); }
                    readHatch(ml, mj);
                    bk.members.add(ml); }
                JSONArray bi = j.optJSONArray("ins");
                for (int k = 0; bi != null && k < bi.length(); k++) { JSONObject ij = bi.getJSONObject(k);
                    SIns ins = new SIns(); ins.name = ij.optString("name", ""); ins.crs = "";
                    ins.e = ij.optDouble("e", 0); ins.n = ij.optDouble("n", 0); ins.sx = ij.optDouble("sx", 1); ins.sy = ij.optDouble("sy", 1); ins.rot = ij.optDouble("rot", 0);
                    bk.inserts.add(ins); }
                blocks.add(bk); }
            JSONArray ia = o.optJSONArray("inserts");
            for (int i = 0; ia != null && i < ia.length(); i++) { JSONObject j = ia.getJSONObject(i);
                SIns ins = new SIns(); ins.name = j.optString("name", ""); ins.crs = j.optString("crs", "GEO");
                ins.e = j.optDouble("e", 0); ins.n = j.optDouble("n", 0); ins.sx = j.optDouble("sx", 1); ins.sy = j.optDouble("sy", 1); ins.rot = j.optDouble("rot", 0);
                ins.layer = j.optString("layer", ""); ins.color = j.optInt("c", 0); ins.colorRgb = j.optInt("crgb", 0);
                ins.ltype = j.optString("lt", ""); ins.weight = j.optInt("w", 0);
                inserts.add(ins); }
            JSONArray ha = o.optJSONArray("hidden");
            for (int i = 0; ha != null && i < ha.length(); i++) hidden.add(ha.getString(i));
        } catch (Exception ignored) { }
    }

    /** Hatch fields of a line into its JSON object (only for kind "H"). */
    private static void writeHatch(SLine l, JSONObject j) throws Exception {
        if (!l.isHatch()) return;
        j.put("hs", l.hatchSolid ? 1 : 0); j.put("hp", l.hatchPattern == null ? "" : l.hatchPattern).put("ha", l.hatchAngle).put("hsc", l.hatchScale);
        JSONArray ia = new JSONArray();
        for (List<double[]> ring : l.islands) { JSONArray ra = new JSONArray(); for (double[] v : ring) ra.put(new JSONArray().put(v[0]).put(v[1])); ia.put(ra); }
        if (ia.length() > 0) j.put("hi", ia);
        JSONArray da = new JSONArray();
        for (double[] row : l.hatchDefs) { JSONArray rr = new JSONArray(); for (double v : row) rr.put(v); da.put(rr); }
        if (da.length() > 0) j.put("hd", da);
    }
    private static void readHatch(SLine l, JSONObject j) {
        if (!l.isHatch() || j == null) return;
        l.hatchSolid = j.optInt("hs", 0) == 1; l.hatchPattern = j.optString("hp", ""); l.hatchAngle = j.optDouble("ha", 0); l.hatchScale = j.optDouble("hsc", 1);
        JSONArray ia = j.optJSONArray("hi");
        for (int q = 0; ia != null && q < ia.length(); q++) { JSONArray ra = ia.optJSONArray(q); if (ra == null) continue;
            List<double[]> ring = new ArrayList<>();
            for (int u = 0; u < ra.length(); u++) { JSONArray v = ra.optJSONArray(u); if (v != null && v.length() >= 2) ring.add(new double[]{v.optDouble(0), v.optDouble(1)}); }
            if (ring.size() >= 3) l.islands.add(ring); }
        JSONArray da = j.optJSONArray("hd");
        for (int q = 0; da != null && q < da.length(); q++) { JSONArray rr = da.optJSONArray(q); if (rr == null) continue;
            double[] row = new double[rr.length()]; for (int u = 0; u < rr.length(); u++) row[u] = rr.optDouble(u); l.hatchDefs.add(row); }
    }

    private JSONObject toJson() throws Exception {
        JSONObject o = new JSONObject();
        JSONArray pa = new JSONArray();
        for (SPoint p : points) {
            JSONObject j = new JSONObject();
            j.put("name", p.name).put("e", p.e).put("n", p.n).put("z", p.z).put("hz", p.hasZ).put("crs", p.crs).put("reached", p.reached).put("zs", p.zs).put("zg", p.zg).put("layer", p.layer == null ? "" : p.layer).put("code", p.code == null ? "" : p.code);
            if (p.pdId != 0) j.put("pdId", p.pdId);
            pa.put(j);
        }
        JSONArray la = new JSONArray();
        for (SLine l : lines) {
            if (l == transientLine) continue;
            JSONObject j = new JSONObject(); JSONArray q = new JSONArray();
            for (double[] d : l.pts) q.put(d.length > 2 ? new JSONArray().put(d[0]).put(d[1]).put(d[2]) : new JSONArray().put(d[0]).put(d[1]));
            j.put("crs", l.crs).put("layer", l.layer).put("closed", l.closed).put("p", q);
            if (l.pdId != 0) j.put("pdId", l.pdId);
            writeSourceLine(j,l.sourceName,l.sourceBoundary);
            if (l.color != 0) j.put("c", l.color); if (l.colorRgb != 0) j.put("crgb", l.colorRgb);
            if (l.ltype != null && !l.ltype.isEmpty()) j.put("lt", l.ltype); if (l.weight != 0) j.put("w", l.weight);
            if (!l.isPlain()) { j.put("k", l.kind); if (l.param != 0) j.put("pr", l.param); if (l.text != null && !l.text.isEmpty()) j.put("tx", l.text); }
            writeHatch(l, j);
            la.put(j);
        }
        JSONArray ta = new JSONArray();
        for (SText t : texts) { JSONObject j = new JSONObject().put("crs", t.crs).put("layer", t.layer == null ? "" : t.layer).put("text", t.text).put("e", t.e).put("n", t.n).put("h", t.h);
            if (t.color != 0) j.put("c", t.color); if (t.colorRgb != 0) j.put("crgb", t.colorRgb); ta.put(j); }
        JSONArray ya = new JSONArray();
        for (SLayout lo : layouts) { try { ya.put(new JSONObject().put("n", lo.name).put("w", lo.paperW).put("h", lo.paperH).put("p", lo.paperName == null ? "" : lo.paperName)); } catch (Exception ignored) { } }
        JSONArray ha = new JSONArray(); for (String h : hidden) ha.put(h);
        JSONArray yl = new JSONArray();
        for (SLayer d : layers) yl.put(new JSONObject().put("name", d.name).put("c", d.color).put("crgb", d.colorRgb).put("lt", d.ltype == null ? "" : d.ltype).put("w", d.weight));
        JSONArray yb = new JSONArray();
        for (SBlk bk : blocks) { JSONObject bj = new JSONObject().put("name", bk.name); JSONArray ma = new JSONArray();
            for (SLine ml : bk.members) { JSONObject mj = new JSONObject().put("crs", ml.crs).put("layer", ml.layer == null ? "" : ml.layer).put("closed", ml.closed).put("kind", ml.kind == null ? "" : ml.kind).put("param", ml.param);
                if (ml.color != 0) mj.put("c", ml.color); if (ml.colorRgb != 0) mj.put("crgb", ml.colorRgb);
                if (ml.ltype != null && !ml.ltype.isEmpty()) mj.put("lt", ml.ltype); if (ml.weight != 0) mj.put("w", ml.weight);
                writeHatch(ml, mj);
                JSONArray mp = new JSONArray(); for (double[] d : ml.pts) mp.put(new JSONArray(d)); mj.put("p", mp); ma.put(mj); }
            JSONArray bi = new JSONArray();
            for (SIns ins : bk.inserts) bi.put(new JSONObject().put("name", ins.name).put("e", ins.e).put("n", ins.n).put("sx", ins.sx).put("sy", ins.sy).put("rot", ins.rot));
            if (bi.length() > 0) bj.put("ins", bi);
            bj.put("m", ma); yb.put(bj); }
        JSONArray yi = new JSONArray();
        for (SIns ins : inserts) { JSONObject ij = new JSONObject().put("name", ins.name).put("crs", ins.crs).put("e", ins.e).put("n", ins.n).put("sx", ins.sx).put("sy", ins.sy).put("rot", ins.rot);
            if (ins.layer != null && !ins.layer.isEmpty()) ij.put("layer", ins.layer);
            if (ins.color != 0) ij.put("c", ins.color); if (ins.colorRgb != 0) ij.put("crgb", ins.colorRgb);
            if (ins.ltype != null && !ins.ltype.isEmpty()) ij.put("lt", ins.ltype); if (ins.weight != 0) ij.put("w", ins.weight);
            yi.put(ij); }
        o.put("name", cur.name).put("crs", cur.crs).put("modified", cur.modified).put("points", pa).put("lines", la).put("texts", ta).put("hidden", ha).put("srcUri", srcUri).put("srcName", srcName).put("layouts", ya).put("layers", yl).put("blocks", yb).put("inserts", yi);
        return o;
    }

    /** Writes the project for good and clears the unsaved-edits draft. */
    public synchronized boolean save() {
        try {
            if (unreadableOriginal) { backUpUnreadableOriginal(); unreadableOriginal = false; }
            cur.modified = System.currentTimeMillis();
            write(file(curId), toJson().toString());
            File pending = draft(curId);
            if (pending.exists() && !pending.delete()) throw new IOException("Could not remove saved draft");
            prefs.edit().putString("cur", curId).apply();
            dirty = false;
            return true;
        } catch (Exception ex) { problem("save"); return false; }
    }

    /** Records an edit: it is kept in a draft file (survives a crash) until save() or discard(). */
    public synchronized void edited() {
        dirty = true;
        try { write(draft(curId), toJson().toString()); } catch (Exception ex) { problem("save"); }
    }

    /** For view-only changes such as layer visibility: saves normally unless edits are waiting. */
    public void saveView() { if (dirty) edited(); else save(); }

    /** Drops the unsaved edits and reloads the last saved state. */
    public synchronized boolean discard() {
        File pending = draft(curId);
        if (pending.exists() && !pending.delete()) { problem("save"); return false; }
        load(); return true;
    }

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
    public boolean switchTo(String id) {
        if (!file(id).isFile() || (dirty && !save())) return false;
        curId = id; prefs.edit().putString("cur", id).apply(); load(); return true;
    }
    public String create(String name, String crs) {
        if (dirty && !save()) return null;
        String id = createFile(name.trim().isEmpty() ? defaultName(projects().size() + 1) : name.trim(), crs);
        if (id == null) return null;
        curId = id; prefs.edit().putString("cur", id).apply(); load(); return id;
    }
    private static JSONObject writeSourceLine(JSONObject j,String sourceName,int boundary) throws Exception {
        if(sourceName!=null&&!sourceName.trim().isEmpty())j.put("sourceName",sourceName);
        if(boundary!=0)j.put("sourceBoundary",boundary);
        return j;
    }
    /** Saves imported geographic geometry as a separate project without loading or touching the active one. */
    synchronized String saveNewGeographicProject(String name, Importer.Result result) throws Exception {
        if (!result.geographic || name.trim().isEmpty()) throw new IOException("Invalid geographic project");
        String crs = Crs.geo().key;
        JSONArray pts = new JSONArray(), lines = new JSONArray();
        for (Importer.Pt p : result.points) {
            if (!KmzViewLibrary.valid(p.e, p.n) || (p.hz && !Double.isFinite(p.z))) throw new IOException("Invalid point coordinates");
            pts.put(new JSONObject().put("name", p.name).put("e", p.e).put("n", p.n).put("z", p.hz ? p.z : 0)
                    .put("hz", p.hz).put("crs", crs).put("zs", "file").put("layer", p.layer == null ? "" : p.layer)
                    .put("code", p.code == null ? "" : p.code));
        }
        for (Importer.Line l : result.lines) {
            if (l.pts.size() < 2) throw new IOException("Invalid line");
            JSONArray vertices = new JSONArray();
            for (double[] p : l.pts) {
                if (p.length < 2 || !KmzViewLibrary.valid(p[0], p[1]) || (p.length > 2 && !Double.isFinite(p[2]))) throw new IOException("Invalid line coordinates");
                JSONArray q = new JSONArray().put(p[0]).put(p[1]); if (p.length > 2) q.put(p[2]); vertices.put(q);
            }
            lines.put(writeSourceLine(new JSONObject().put("crs", crs).put("layer", l.layer == null ? "KML" : l.layer).put("closed", l.closed).put("p", vertices),l.sourceName,l.sourceBoundary));
        }
        if (pts.length() + lines.length() == 0) throw new IOException("No supported project geometry");
        String id; do { id = "p" + java.util.UUID.randomUUID(); } while (file(id).exists());
        write(file(id), new JSONObject().put("name", name.trim()).put("crs", crs).put("modified", System.currentTimeMillis())
                .put("points", pts).put("lines", lines).toString());
        return id;
    }

    public void rename(String id, String name) {
        if (name.trim().isEmpty()) return;
        if (id.equals(curId)) { cur.name = name.trim(); save(); return; }
        try { JSONObject o = new JSONObject(read(file(id))); o.put("name", name.trim()); write(file(id), o.toString()); } catch (Exception ex) { problem("save"); }
    }
    public String duplicate(String id, String name) {
        if (id.equals(curId) && dirty && !save()) return null;
        String nid = "p" + System.currentTimeMillis(); while (file(nid).exists()) nid += "x";
        try { JSONObject o = new JSONObject(read(file(id))); o.put("name", name).put("modified", System.currentTimeMillis()); write(file(nid), o.toString()); return nid; } catch (Exception e) { problem("save"); return null; }
    }
    /** Deletes a project. If it was the open one, opens another, or a fresh empty one when none is left. */
    public boolean delete(String id) {
        File saved = file(id);
        if (!saved.isFile()) return false;
        String next = null;
        if (id.equals(curId)) {
            for (Proj p : projects()) if (!p.id.equals(id)) { next = p.id; break; }
            // Do not remove the only project unless we can open a replacement.
            if (next == null) {
                next = createFile(defaultName(1), prefs.getString("crs", "UTM:38"));
                if (next == null) return false;
            }
        }
        if (!saved.delete()) { problem("save"); return false; }
        draft(id).delete();
        if (next != null) { curId = next; prefs.edit().putString("cur", curId).apply(); load(); }
        return true;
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
