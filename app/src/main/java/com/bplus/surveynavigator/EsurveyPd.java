// B+ GeoCAD Studio - eSurvey SurPad .PD/.DB support. GPLv3-or-later.
// Android adapter: reads/writes the SQLite project file with the platform
// SQLite (no extra dependency), maps to Store.SPoint / Store.SLine.
// Safety rule: edits UPDATE only the rows/columns the user changed, inside
// one transaction; every other table/column (GPSCoordinate, GPSBackup,
// Covariance, ...) is left byte-for-byte as SurPad wrote it.
package com.bplus.surveynavigator;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

public final class EsurveyPd {
    private EsurveyPd() {}

    public static final class Project {
        public List<EsurveyPdCore.PdPoint> points = new ArrayList<>();
        public List<EsurveyPdCore.PdLine> lines = new ArrayList<>();
        public List<EsurveyPdCore.PdLayer> layers = new ArrayList<>();
    }

    public static boolean looksLikePd(File f) {
        String n = f.getName().toLowerCase();
        return n.endsWith(".pd") || n.endsWith(".db");
    }

    public static Project read(File f) {
        SQLiteDatabase db = SQLiteDatabase.openDatabase(f.getPath(), null, SQLiteDatabase.OPEN_READONLY);
        try {
            Project p = new Project();
            try (Cursor c = db.rawQuery(
                    "SELECT ID,NAME,CODE,Latitude,Longitude,Altitude,North,East,Height,DeleteSign FROM Point ORDER BY ID", null)) {
                while (c.moveToNext()) {
                    EsurveyPdCore.PdPoint pt = new EsurveyPdCore.PdPoint();
                    pt.id = c.getLong(0); pt.name = nz(c.getString(1)); pt.code = nz(c.getString(2));
                    pt.lat = c.getDouble(3); pt.lon = c.getDouble(4); pt.alt = c.getDouble(5);
                    pt.north = c.getDouble(6); pt.east = c.getDouble(7); pt.height = c.getDouble(8);
                    pt.deleted = c.getInt(9) != 0;
                    p.points.add(pt);
                }
            }
            try (Cursor c = db.rawQuery(
                    "SELECT ID,LayerID,EntityType,EntityColor,ValueDetails,CodeName,CodeId FROM CadEntityTable ORDER BY ID", null)) {
                while (c.moveToNext()) {
                    EsurveyPdCore.PdLine l = new EsurveyPdCore.PdLine();
                    l.id = c.getLong(0); l.layerId = c.getLong(1); l.entityType = c.getInt(2);
                    l.color = c.getInt(3);
                    byte[] blob = c.getBlob(4);
                    // only polylines carry the documented vertex BLOB; anything else (circle, arc, hatch, a type
                    // we have never seen) is kept byte for byte and never rewritten (review, Jan 2)
                    if (l.entityType == 2 && blob != null) {
                        try { l.verts = EsurveyPdCore.decodeVerts(blob); l.trailer = EsurveyPdCore.trailerOf(blob); }
                        catch (IllegalArgumentException unknown) { l.raw = blob; }
                    } else { l.raw = blob; }
                    l.codeName = nz(c.getString(5)); l.codeId = nz(c.getString(6));
                    p.lines.add(l);
                }
            }
            try (Cursor c = db.rawQuery(
                    "SELECT ID,LayerName,LayerColor,Visible,Selectable,LineStyle FROM CadLayerTable ORDER BY ID", null)) {
                while (c.moveToNext()) {
                    EsurveyPdCore.PdLayer ly = new EsurveyPdCore.PdLayer();
                    ly.id = c.getLong(0); ly.name = nz(c.getString(1)); ly.color = c.getInt(2);
                    ly.visible = c.getInt(3) != 0; ly.selectable = c.getInt(4) != 0; ly.lineStyle = c.getInt(5);
                    p.layers.add(ly);
                }
            }
            return p;
        } finally { db.close(); }
    }

    /** Apply point edits in place. Caller must pass a COPY of the user's file
        (keep the original as backup). Only Point rows named here are touched;
        GPSCoordinate/GPSBackup raw observations are intentionally untouched,
        so an edited point no longer matches its raw fix - that is the point
        of an office edit, and SurPad displays the Point table. */
    public static void updatePoints(File copy, List<EsurveyPdCore.PdPoint> edited) {
        SQLiteDatabase db = SQLiteDatabase.openDatabase(copy.getPath(), null, SQLiteDatabase.OPEN_READWRITE);
        try {
            db.beginTransaction();
            for (EsurveyPdCore.PdPoint p : edited) {
                ContentValues v = new ContentValues();
                v.put("NAME", p.name); v.put("CODE", p.code);
                v.put("Latitude", p.lat); v.put("Longitude", p.lon); v.put("Altitude", p.alt);
                v.put("North", p.north); v.put("East", p.east); v.put("Height", p.height);
                v.put("DeleteSign", p.deleted ? 1 : 0);
                int n = db.update("Point", v, "ID=?", new String[]{Long.toString(p.id)});
                if (n != 1) throw new IllegalStateException("Point ID " + p.id + " updated " + n + " rows");
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); db.close(); }
    }

    /** Replace the vertices/code of existing CAD entities (same safety rule). */
    public static void updateLines(File copy, List<EsurveyPdCore.PdLine> edited) {
        SQLiteDatabase db = SQLiteDatabase.openDatabase(copy.getPath(), null, SQLiteDatabase.OPEN_READWRITE);
        try {
            db.beginTransaction();
            for (EsurveyPdCore.PdLine l : edited) {
                if (!l.convertible()) continue;                 // a shape we never decoded is never written back
                ContentValues v = new ContentValues();
                v.put("ValueDetails", EsurveyPdCore.encodeVerts(l.verts, l.trailer));
                v.put("CodeName", l.codeName); v.put("EntityColor", l.color);
                int n = db.update("CadEntityTable", v, "ID=?", new String[]{Long.toString(l.id)});
                if (n != 1) throw new IllegalStateException("Entity ID " + l.id + " updated " + n + " rows");
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); db.close(); }
    }

    /** Build a brand-new .PD project from CAD data already converted to
        lat/lon (points: PdPoint with lat/lon/alt + east/north/height;
        lines: PdLine with lat/lon verts). Schema is the sample's exact DDL.
        Observation tables stay empty - SurPad has never seen these points
        measured, and inventing fixes would be wrong. MUST be field-tested
        in SurPad before relying on it (see README). */
    public static void createProject(File out, List<EsurveyPdCore.PdPoint> pts,
                                     List<EsurveyPdCore.PdLine> lines) {
        if (out.exists()) out.delete();
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(out, null);
        try {
            db.beginTransaction();
            for (String ddl : EsurveyPdCore.SCHEMA) {
                // Android's own SQLite creates android_metadata with the database, so its DDL from the sample would
                // fail here; the locale row is set below instead (verified on Android SQLite, Jan 2)
                if (ddl.startsWith("CREATE TABLE android_metadata")) continue;
                db.execSQL(ddl);
            }
            try { db.execSQL("DELETE FROM android_metadata"); } catch (Exception ignored) { }
            ContentValues meta = new ContentValues(); meta.put("locale", "en_US");
            db.insert("android_metadata", null, meta);
            ContentValues layer = new ContentValues();
            layer.put("ID", 1); layer.put("LayerName", "0"); layer.put("LayerColor", -16777216);
            layer.put("Visible", 1); layer.put("Selectable", 1); layer.put("LineStyle", 1);
            db.insert("CadLayerTable", null, layer);
            long id = 1;
            for (EsurveyPdCore.PdPoint p : pts) {
                ContentValues v = new ContentValues();
                v.put("ID", id); v.put("NAME", p.name.isEmpty() ? "P" + id : p.name);
                v.put("CODE", p.code);
                v.put("Latitude", p.lat); v.put("Longitude", p.lon); v.put("Altitude", p.alt);
                v.put("North", p.north); v.put("East", p.east); v.put("Height", p.height);
                v.put("CoordinateType", 1); v.put("PointType", 1); v.put("DeleteSign", 0);
                v.put("GPSID", ""); v.put("EntityID", 0); v.put("NetConvertType", 0);
                v.put("HostIMEI", ""); v.put("ElevMask", 5);
                v.put("StartTime", ""); v.put("EndTime", ""); v.put("EpochCount", 1);
                v.put("TargetPointGPSID", ""); v.put("StakeoutSurveyPoint", 0);
                v.put("Azimuth", 0.0); v.put("Pitch", 0.0); v.put("MeasureTimes", 1);
                v.put("RTKID", ""); v.put("MountPoint", ""); v.put("UniCoordinate", 2);
                v.put("RtkQualityLevel", "NORMAL");
                db.insertOrThrow("Point", null, v);
                id++;
            }
            for (EsurveyPdCore.PdLine l : lines) {
                ContentValues v = new ContentValues();
                v.put("LayerID", 1); v.put("EntityType", 2); v.put("EntityColor", l.color);
                v.put("ValueDetails", EsurveyPdCore.encodeVerts(l.verts, (byte) 1));
                v.put("CodeName", l.codeName); v.put("CodeId", "");
                v.put("AutoToLineFinish", 0); v.put("SaveByCoorsysChange", 1);
                db.insertOrThrow("CadEntityTable", null, v);
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); db.close(); }
    }

    // ---- Mapping to GeoCAD Studio model ------------------------------------
    public static List<Store.SPoint> toSPoints(Project p, String crsKey) {
        List<Store.SPoint> out = new ArrayList<>();
        for (EsurveyPdCore.PdPoint pt : p.points) {
            if (pt.deleted) continue;
            Store.SPoint s = new Store.SPoint();
            s.name = pt.name; s.e = pt.east; s.n = pt.north; s.z = pt.height; s.hasZ = true;
            s.crs = crsKey; s.code = pt.code; s.layer = pt.code; s.pdId = pt.id;
            out.add(s);
        }
        return out;
    }

    /** Lines to SLine in the project CRS (lat/lon verts projected with Crs). */
    public static List<Store.SLine> toSLines(Project p, String crsKey) {
        Crs crs = Crs.fromKey(crsKey);
        List<Store.SLine> out = new ArrayList<>();
        for (EsurveyPdCore.PdLine l : p.lines) {
            if (!l.convertible() || l.verts.size() < 2) continue;
            Store.SLine s = new Store.SLine();
            s.crs = crsKey; s.layer = l.codeName; s.closed = l.closed(); s.pdId = l.id;
            List<double[]> v = l.verts;
            int end = s.closed ? v.size() - 1 : v.size(); // GeoCAD closes by flag, SurPad repeats vertex
            for (int i = 0; i < end; i++) {
                double[] en = crs.fromLatLon(v.get(i)[0], v.get(i)[1]);
                s.pts.add(new double[]{en[0], en[1], v.get(i)[2]});
            }
            out.add(s);
        }
        return out;
    }

    /** The whole project as the app's own import result, so every existing destination path (view, import to the
        current project, save to a new one) works on a SurPad file unchanged. Coordinates are the project grid, in
        the CRS the app has selected - the PD file does not store one. */
    public static Importer.Result toResult(Project p, String crsKey) {
        Crs crs = Crs.fromKey(crsKey);
        Importer.Result r = new Importer.Result();
        r.geographic = crs.geographic;
        for (EsurveyPdCore.PdPoint pt : p.points) {
            if (pt.deleted) continue;
            Importer.Pt q = new Importer.Pt(pt.name, pt.east, pt.north, pt.height);
            q.pdId = pt.id; q.hz = true; q.layer = pt.code == null ? "" : pt.code; q.code = pt.code == null ? "" : pt.code;
            r.points.add(q);
        }
        for (EsurveyPdCore.PdLine l : p.lines) {
            if (!l.convertible() || l.verts.size() < 2) continue;
            Importer.Line line = new Importer.Line();
            line.pdId = l.id;
            line.layer = l.codeName == null ? "" : l.codeName;
            line.closed = l.closed();
            int end = line.closed ? l.verts.size() - 1 : l.verts.size();
            for (int i = 0; i < end; i++) {
                double[] en = crs.fromLatLon(l.verts.get(i)[0], l.verts.get(i)[1]);
                line.pts.add(new double[]{en[0], en[1], l.verts.get(i)[2]});
            }
            if (line.pts.size() >= 2) r.lines.add(line);
        }
        return r;
    }

    /** DXF text for a PD project in the given CRS (grid coordinates). */
    public static String toDxf(Project p, String crsKey) {
        Crs crs = Crs.fromKey(crsKey);
        List<List<double[]>> en = new ArrayList<>();
        for (EsurveyPdCore.PdLine l : p.lines) {
            List<double[]> v = new ArrayList<>();
            for (double[] ll : l.verts) {
                double[] e = crs.fromLatLon(ll[0], ll[1]);
                v.add(new double[]{e[0], e[1], ll[2]});
            }
            en.add(v);
        }
        return EsurveyPdCore.toDxf(p.points, p.lines, en);
    }

    /** CAD (Importer.Result, grid coords) -> new PD project file. */
    public static void fromCad(File out, Importer.Result cad, String crsKey) {
        Crs crs = Crs.fromKey(crsKey);
        List<EsurveyPdCore.PdPoint> pts = new ArrayList<>();
        for (Importer.Pt q : cad.points) {
            EsurveyPdCore.PdPoint p = new EsurveyPdCore.PdPoint();
            p.name = q.name == null ? "" : q.name; p.code = q.code == null || q.code.isEmpty() ? q.layer : q.code;
            p.east = q.e; p.north = q.n; p.height = q.z; p.alt = q.z;
            double[] ll = crs.toLatLon(q.e, q.n); p.lat = ll[0]; p.lon = ll[1];
            pts.add(p);
        }
        List<EsurveyPdCore.PdLine> lines = new ArrayList<>();
        for (Importer.Line q : cad.lines) {
            if (q.kind != null && !q.kind.isEmpty()) continue; // circles/arcs/hatch: no PD equivalent known
            EsurveyPdCore.PdLine l = new EsurveyPdCore.PdLine();
            l.codeName = q.layer == null ? "" : q.layer;
            for (double[] en : q.pts) {
                double[] ll = crs.toLatLon(en[0], en[1]);
                l.verts.add(new double[]{ll[0], ll[1], en.length > 2 ? en[2] : 0});
            }
            if (q.closed && l.verts.size() > 1) l.verts.add(l.verts.get(0).clone());
            if (l.verts.size() >= 2) lines.add(l);
        }
        createProject(out, pts, lines);
    }

    /** Push the app's edits back into a COPY of the SurPad file: only the rows whose values actually changed are
        written, and only for entities that came from that file (pdId > 0). Raw observation tables stay untouched.
        Returns how many rows were written. */
    public static int writeBack(File copy, List<Store.SPoint> pts, List<Store.SLine> lines, String crsKey) {
        Crs crs = Crs.fromKey(crsKey);
        Project current = read(copy);
        java.util.Map<Long, EsurveyPdCore.PdPoint> byPoint = new java.util.HashMap<>();
        for (EsurveyPdCore.PdPoint p : current.points) byPoint.put(p.id, p);
        java.util.Map<Long, EsurveyPdCore.PdLine> byLine = new java.util.HashMap<>();
        for (EsurveyPdCore.PdLine l : current.lines) byLine.put(l.id, l);
        List<EsurveyPdCore.PdPoint> changedPoints = new ArrayList<>();
        for (Store.SPoint p : pts) {
            if (p.pdId <= 0) continue;
            EsurveyPdCore.PdPoint e = byPoint.get(p.pdId);
            if (e == null) continue;
            double[] ll = crs.toLatLon(p.e, p.n);
            boolean changed = !eq(e.name, p.name) || !eq(e.code, p.code == null ? "" : p.code)
                    || Math.abs(e.east - p.e) > 1e-6 || Math.abs(e.north - p.n) > 1e-6 || Math.abs(e.height - p.z) > 1e-6
                    || Math.abs(e.lat - ll[0]) > 1e-9 || Math.abs(e.lon - ll[1]) > 1e-9;
            if (!changed) continue;
            e.name = p.name == null ? "" : p.name; e.code = p.code == null ? "" : p.code;
            e.east = p.e; e.north = p.n; e.height = p.z;
            e.lat = ll[0]; e.lon = ll[1]; e.alt = p.z;
            changedPoints.add(e);
        }
        List<EsurveyPdCore.PdLine> changedLines = new ArrayList<>();
        for (Store.SLine l : lines) {
            if (l.pdId <= 0 || !l.isPlain() || l.pts.size() < 2) continue;
            EsurveyPdCore.PdLine e = byLine.get(l.pdId);
            if (e == null || !e.convertible()) continue;
            List<double[]> verts = new ArrayList<>();
            for (double[] q : l.pts) { double[] ll = crs.toLatLon(q[0], q[1]); verts.add(new double[]{ll[0], ll[1], q.length > 2 ? q[2] : 0}); }
            if (l.closed && verts.size() > 1) verts.add(verts.get(0).clone());
            boolean same = verts.size() == e.verts.size();
            if (same) for (int i = 0; i < verts.size() && same; i++) {
                double[] a = verts.get(i), b = e.verts.get(i);
                if (Math.abs(a[0] - b[0]) > 1e-9 || Math.abs(a[1] - b[1]) > 1e-9 || Math.abs(a[2] - b[2]) > 1e-6) same = false;
            }
            if (same && eq(e.codeName, l.layer == null ? "" : l.layer)) continue;
            e.verts = verts; e.codeName = l.layer == null ? "" : l.layer;
            changedLines.add(e);
        }
        if (!changedPoints.isEmpty()) updatePoints(copy, changedPoints);
        if (!changedLines.isEmpty()) updateLines(copy, changedLines);
        return changedPoints.size() + changedLines.size();
    }
    private static boolean eq(String a, String b) { return (a == null ? "" : a).equals(b == null ? "" : b); }

    private static String nz(String s) { return s == null ? "" : s; }
}
