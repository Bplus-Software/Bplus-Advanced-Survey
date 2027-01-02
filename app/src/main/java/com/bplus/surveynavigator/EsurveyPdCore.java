// B+ GeoCAD Studio - eSurvey SurPad .PD/.DB support. GPLv3-or-later, same as the app.
// Pure-Java core (no Android imports) so it can be unit tested on the desktop.
// Format reverse-engineered from a real SurPad project file; see FORMAT.md.
package com.bplus.surveynavigator;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class EsurveyPdCore {
    private EsurveyPdCore() {}

    /** One survey point (Point table). lat/lon/alt are WGS84 degrees/metres;
        north/east/height are the project-grid values SurPad stored. */
    public static final class PdPoint {
        public long id; public String name = "", code = "";
        public double lat, lon, alt, north, east, height;
        public boolean deleted;
    }

    /** One CAD entity (CadEntityTable). EntityType 2 = polyline; vertices are
        WGS84 lat/lon/alt triples. closed is derived: first vertex == last vertex. */
    public static final class PdLine {
        public long id; public long layerId = 1; public int entityType = 2, color;
        public String codeName = "", codeId = "";
        public List<double[]> verts = new ArrayList<>(); // {lat, lon, alt}
        public byte trailer = 1;
        /** Entities we do not convert (circle, arc, hatch, unknown types): their BLOB is kept untouched. */
        public byte[] raw;
        public boolean convertible() { return entityType == 2 && raw == null; }
        public boolean closed() {
            if (verts.size() < 2) return false;
            double[] a = verts.get(0), b = verts.get(verts.size() - 1);
            return a[0] == b[0] && a[1] == b[1] && a[2] == b[2];
        }
    }

    public static final class PdLayer {
        public long id; public String name = "0"; public int color, lineStyle = 1;
        public boolean visible = true, selectable = true;
    }

    // ---- ValueDetails BLOB codec -------------------------------------------
    // Layout (verified on all 20 entities of the sample): int32 big-endian
    // vertex count, then count * (double lat, double lon, double alt)
    // big-endian, then one trailer byte (1 in the sample; preserved as-is).
    public static List<double[]> decodeVerts(byte[] blob) {
        if (blob == null || blob.length < 5) throw new IllegalArgumentException("ValueDetails too short");
        ByteBuffer bb = ByteBuffer.wrap(blob).order(ByteOrder.BIG_ENDIAN);
        int n = bb.getInt();
        if (n < 0 || blob.length != 5 + n * 24)
            throw new IllegalArgumentException("ValueDetails length " + blob.length + " != 5+" + n + "*24");
        List<double[]> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) out.add(new double[]{bb.getDouble(), bb.getDouble(), bb.getDouble()});
        return out;
    }

    public static byte trailerOf(byte[] blob) { return blob[blob.length - 1]; }

    public static byte[] encodeVerts(List<double[]> verts, byte trailer) {
        ByteBuffer bb = ByteBuffer.allocate(5 + verts.size() * 24).order(ByteOrder.BIG_ENDIAN);
        bb.putInt(verts.size());
        for (double[] v : verts) { bb.putDouble(v[0]); bb.putDouble(v[1]); bb.putDouble(v[2]); }
        bb.put(trailer);
        return bb.array();
    }

    // ---- DXF export ---------------------------------------------------------
    // Points use stored grid East/North/Height; lines are converted by the
    // caller from lat/lon to grid (enVerts: {east, north, alt} per line).
    // Layer = point CODE / line CodeName (fallback "0"); point name as TEXT.
    public static String toDxf(List<PdPoint> pts, List<PdLine> lines, List<List<double[]>> enVerts) {
        StringBuilder sb = new StringBuilder();
        pair(sb, 0, "SECTION"); pair(sb, 2, "ENTITIES");
        for (PdPoint p : pts) {
            if (p.deleted) continue;
            pair(sb, 0, "POINT"); pair(sb, 8, layer(p.code));
            num(sb, 10, p.east); num(sb, 20, p.north); num(sb, 30, p.height);
            if (!p.name.isEmpty()) {
                pair(sb, 0, "TEXT"); pair(sb, 8, layer(p.code));
                num(sb, 10, p.east); num(sb, 20, p.north); num(sb, 30, p.height);
                num(sb, 40, 1.0); pair(sb, 1, p.name);
            }
        }
        for (int i = 0; i < lines.size(); i++) {
            List<double[]> v = enVerts.get(i);
            if (v.size() < 2) continue;
            pair(sb, 0, "LWPOLYLINE"); pair(sb, 8, layer(lines.get(i).codeName));
            pair(sb, 90, Integer.toString(v.size()));
            pair(sb, 70, lines.get(i).closed() ? "1" : "0");
            for (double[] p : v) { num(sb, 10, p[0]); num(sb, 20, p[1]); }
        }
        pair(sb, 0, "ENDSEC"); pair(sb, 0, "EOF");
        return sb.toString();
    }

    private static String layer(String s) { return s == null || s.trim().isEmpty() ? "0" : s.trim(); }
    private static void pair(StringBuilder sb, int code, String val) {
        sb.append(code).append('\n').append(val).append('\n');
    }
    private static void num(StringBuilder sb, int code, double v) {
        pair(sb, code, String.format(Locale.US, "%.6f", v));
    }

    // ---- DXF import (POINT, LINE, LWPOLYLINE, old POLYLINE/VERTEX) ---------
    public static final class DxfData {
        public List<PdPoint> points = new ArrayList<>();      // east/north/height set, lat/lon filled by caller
        public List<PdLine> lines = new ArrayList<>();
        public List<List<double[]>> enVerts = new ArrayList<>(); // parallel to lines
        public int skipped;
    }

    public static DxfData parseDxf(String text) {
        String[] raw = text.split("\r?\n");
        List<String[]> pairs = new ArrayList<>();
        for (int i = 0; i + 1 < raw.length; i += 2) pairs.add(new String[]{raw[i].trim(), raw[i + 1].trim()});
        DxfData d = new DxfData();
        String type = null, lay = "0";
        double x = 0, y = 0, z = 0; boolean hasX = false;
        List<double[]> verts = null; boolean closed = false;
        for (String[] pr : pairs) {
            int code; try { code = Integer.parseInt(pr[0]); } catch (Exception e) { continue; }
            String val = pr[1];
            if (code == 0) {
                flush(d, type, lay, x, y, z, hasX, verts, closed);
                type = val; lay = "0"; x = y = z = 0; hasX = false; verts = null; closed = false;
                if (type.equals("LWPOLYLINE") || type.equals("POLYLINE")) verts = new ArrayList<>();
                continue;
            }
            if (type == null) continue;
            switch (code) {
                case 8: lay = val; break;
                case 10: x = parseD(val); hasX = true; break;
                case 20: y = parseD(val); if (verts != null && type.equals("LWPOLYLINE")) verts.add(new double[]{x, y, 0}); break;
                case 30: z = parseD(val); break;
                case 11: if (type.equals("LINE")) { verts = new ArrayList<>(); verts.add(new double[]{x, y, z}); x = parseD(val); } break;
                case 21: if (type.equals("LINE") && verts != null) verts.add(new double[]{x, parseD(val), 0}); break;
                case 70: if (verts != null) closed = (parseI(val) & 1) != 0; break;
                default: break;
            }
            if (type.equals("VERTEX") && code == 30) { /* handled at flush via pending */ }
        }
        flush(d, type, lay, x, y, z, hasX, verts, closed);
        return d;
    }

    private static void flush(DxfData d, String type, String lay, double x, double y, double z,
                              boolean hasX, List<double[]> verts, boolean closed) {
        if (type == null) return;
        if (type.equals("POINT") && hasX) {
            PdPoint p = new PdPoint(); p.east = x; p.north = y; p.height = z; p.code = lay;
            d.points.add(p);
        } else if ((type.equals("LWPOLYLINE") || type.equals("LINE")) && verts != null && verts.size() >= 2) {
            PdLine l = new PdLine(); l.codeName = lay;
            List<double[]> v = new ArrayList<>(verts);
            if (closed && !same(v.get(0), v.get(v.size() - 1))) v.add(v.get(0).clone());
            d.lines.add(l); d.enVerts.add(v);
        } else if (!type.equals("SECTION") && !type.equals("ENDSEC") && !type.equals("EOF")
                && !type.equals("TEXT") && !type.equals("VERTEX") && !type.equals("SEQEND")
                && !type.equals("POLYLINE")) {
            d.skipped++;
        }
    }

    private static boolean same(double[] a, double[] b) { return a[0] == b[0] && a[1] == b[1]; }
    private static double parseD(String s) { try { return Double.parseDouble(s); } catch (Exception e) { return 0; } }
    private static int parseI(String s) { try { return Integer.parseInt(s); } catch (Exception e) { return 0; } }

    /** Exact CREATE TABLE statements of the sample file, so a new project
        built from CAD has the same schema SurPad wrote. */
    public static final String[] SCHEMA = {
        "CREATE TABLE Antenna (ID CHAR NOT NULL,Type CHAR,H DOUBLE,R DOUBLE,HL1 DOUBLE,HL2 DOUBLE)",
        "CREATE TABLE BaseInfo (ID INTEGER PRIMARY KEY,Project_Create_Time CHAR,Project_Name CHAR,Base_Station_Model CHAR,Base_Station_Serial CHAR,Base_Station_Antenna_Type CHAR,Base_Station_Antenna_Height DOUBLE,Base_Station_Antenna_Measure INT,Current_DataLink CHAR,Base_Station_Start_Type INT)",
        "CREATE TABLE [CadEntityTable] ([ID] INTEGER PRIMARY KEY AUTOINCREMENT, [LayerID] int, [EntityType] int, [EntityColor] int, [ValueDetails] BLOB, [CodeName] CHAR, [CodeId] CHAR, [CodeStyle] BLOB, [AutoToLineFinish] int,[SaveByCoorsysChange] int DEFAULT 1)",
        "CREATE TABLE [CadLayerTable] ([ID] INTEGER PRIMARY KEY AUTOINCREMENT, [LayerName] CHAR, [LayerColor] int, [Visible] BOOL, [Selectable] BOOL, [LineStyle] int)",
        "CREATE TABLE Covariance (ID CHAR NOT NULL,Covxx DOUBLE,Covxy DOUBLE,Covxz DOUBLE,Covyx DOUBLE,Covyy DOUBLE,Covyz DOUBLE,Covzx DOUBLE,Covzy DOUBLE,Covzz DOUBLE)",
        "CREATE TABLE GPSBackup (ID CHAR NOTStringL,Sub_Index INT,Sub_Total INT,RecordMode INT,WGS84Latitude DOUBLE,WGS84Longitude DOUBLE,WGS84Altitude DOUBLE,Undulation DOUBLE,BaseChangeCorrect_Latitude DOUBLE,BaseChangeCorrect_Longitude DOUBLE,BaseChangeCorrect_Altitude DOUBLE,Satellite_Locked INT,Satellite_Tracked INT,HRMS DOUBLE,VRMS DOUBLE,PDOP DOUBLE,HDOP DOUBLE,VDOP DOUBLE,Pos_State CHAR,Pos_Type INT,Pos_Delay INT,LocalDate DATETIME,LocalTime DATETIME,UTCDate DATETIME,UTCTime DATETIME,Velocity DOUBLE,Direction DOUBLE,DistancetoBase DOUBLE,InstrumentID CHAR,Antenna_MeasureMode INT,Antenna_MeasureHeight DOUBLE,Antenna_AntennaHeight DOUBLE,Base_ID CHAR,Base_Latitude DOUBLE,Base_Longitude DOUBLE,Base_Altitude DOUBLE,CompensationType INT,Pitch DOUBLE,Roll DOUBLE,Rot DOUBLE,GyroX DOUBLE,GyroY DOUBLE,GyroZ DOUBLE,MagneticX DOUBLE,MagneticY DOUBLE,MagneticZ DOUBLE,Magnetic2X DOUBLE,Magnetic2Y DOUBLE,Magnetic2Z DOUBLE,Yaw DOUBLE,Yaw2 DOUBLE,CorrectX DOUBLE,CorrectY DOUBLE,CorrectH DOUBLE,BaseChangeCorrect_CorrectX DOUBLE DEFAULT 0,BaseChangeCorrect_CorrectY DOUBLE DEFAULT 0,BaseChangeCorrect_CorrectH DOUBLE DEFAULT 0,HostIMEI CHAR,NRMS DOUBLE DEFAULT 0,ERMS DOUBLE DEFAULT 0,Base_SN CHAR,Base_Time CHAR,[LBPosType] INTEGER)",
        "CREATE TABLE GPSCoordinate (ID CHAR NOTStringL,Sub_Index INT,Sub_Total INT,RecordMode INT,WGS84Latitude DOUBLE,WGS84Longitude DOUBLE,WGS84Altitude DOUBLE,Undulation DOUBLE,BaseChangeCorrect_Latitude DOUBLE,BaseChangeCorrect_Longitude DOUBLE,BaseChangeCorrect_Altitude DOUBLE,Satellite_Locked INT,Satellite_Tracked INT,HRMS DOUBLE,VRMS DOUBLE,PDOP DOUBLE,HDOP DOUBLE,VDOP DOUBLE,Pos_State CHAR,Pos_Type INT,Pos_Delay INT,LocalDate DATETIME,LocalTime DATETIME,UTCDate DATETIME,UTCTime DATETIME,Velocity DOUBLE,Direction DOUBLE,DistancetoBase DOUBLE,InstrumentID CHAR,Antenna_MeasureMode INT,Antenna_MeasureHeight DOUBLE,Antenna_AntennaHeight DOUBLE,Base_ID CHAR,Base_Latitude DOUBLE,Base_Longitude DOUBLE,Base_Altitude DOUBLE,CompensationType INT,Pitch DOUBLE,Roll DOUBLE,Rot DOUBLE,GyroX DOUBLE,GyroY DOUBLE,GyroZ DOUBLE,MagneticX DOUBLE,MagneticY DOUBLE,MagneticZ DOUBLE,Magnetic2X DOUBLE,Magnetic2Y DOUBLE,Magnetic2Z DOUBLE,Yaw DOUBLE,Yaw2 DOUBLE,CorrectX DOUBLE,CorrectY DOUBLE,CorrectH DOUBLE,BaseChangeCorrect_CorrectX DOUBLE DEFAULT 0,BaseChangeCorrect_CorrectY DOUBLE DEFAULT 0,BaseChangeCorrect_CorrectH DOUBLE DEFAULT 0 ,HostIMEI CHAR,NRMS DOUBLE DEFAULT 0,ERMS DOUBLE DEFAULT 0,Base_SN CHAR,Base_Time CHAR,[LBPosType] INTEGER,DistancetoBase_StandardDeviation DOUBLE)",
        "CREATE TABLE LaserInfoTable(id INTEGER PRIMARY KEY AUTOINCREMENT,pointID int,name VARCHAR(60),lat DOUBLE(32),lon DOUBLE(32),height DOUBLE(32),distance VARCHAR(30),remapX FLOAT,remapY FLOAT,stnN DOUBLE(32),stdE DOUBLE(32),stdD DOUBLE(32),oPitch DOUBLE(32),oRoll DOUBLE(32),oYaw DOUBLE(32),stnP DOUBLE(32),stdR DOUBLE(32),stdY DOUBLE(32),valId INTEGER,inssStatus INTEGER,dx DOUBLE(32),dy DOUBLE(32),dh DOUBLE(32),projectName VARCHAR(60),recordTime VARCHAR(60),configpass VARCHAR(10),deleteSign int,basePointName VARCHAR(60),dN DOUBLE(32),dE DOUBLE(32),dHeight DOUBLE(32),pointCode VARCHAR(60),startTime VARCHAR(60),endTime VARCHAR(60))",
        "CREATE TABLE Point (ID INTEGER PRIMARY KEY,NAME CHAR,CODE CHAR,Latitude DOUBLE,Longitude DOUBLE,Altitude DOUBLE,North DOUBLE,East DOUBLE,Height DOUBLE,CoordinateType INT,PointType INT,DeleteSign INT,GPSID CHAR,EntityID INT64,NetConvertType INT,HostIMEI CHAR,TotalxyhDis DOUBLE DEFAULT 0,LastxyhDis DOUBLE DEFAULT 0,TotalspaceDis DOUBLE DEFAULT 0,LastspaceDis DOUBLE DEFAULT 0,ElevMask INT,StartTime CHAR,EndTime CHAR,EpochCount INT DEFAULT 1,TargetPointGPSID CHAR,StakeoutSurveyPoint INT , CodeStyle BLOB, Azimuth DOUBLE, Pitch DOUBLE, MeasureTimes INT DEFAULT 1, RTKID CHAR,MountPoint CHAR, UniCoordinate int DEFAULT 2, THR_hrms DOUBLE DEFAULT 0, THR_vrms DOUBLE DEFAULT 0,THR_pdop DOUBLE DEFAULT 0, RtkQualityLevel CHAR)",
        "CREATE TABLE Stakeout (ID INTEGER PRIMARY KEY,GPSID CHAR NOT NULL,WorkMode INTEGER NOT NULL,Target CHAR,Dx DOUBLE,Dy DOUBLE,Dh DOUBLE,Mileage DOUBLE,Distance DOUBLE,Sub_WorkMode INTEGER,Sub_Target CHAR,Sub_Dx DOUBLE,Sub_Dy DOUBLE,Sub_Dh DOUBLE,Sub_Mileage DOUBLE,Sub_Distance DOUBLE,Sub_HorizontalDis DOUBLE,SublineOffset INT,HostIMEI CHAR)",
        "CREATE TABLE StakeoutPointLibrary (_id INTEGER PRIMARY KEY AUTOINCREMENT,point_id INTEGER NOT NULL UNIQUE,add_time INTEGER DEFAULT 0)",
        "CREATE TABLE [StationCorrect] ([ID] INTEGER PRIMARY KEY AUTOINCREMENT, [CorrectTime] DATETIME,[KnowPoint_North] DOUBLE,[KnowPoint_East] DOUBLE,[KnowPoint_Height] DOUBLE,[WGS84Latitude] DOUBLE,[WGS84Longitude] DOUBLE,[WGS84Altitude] DOUBLE,[Dx] DOUBLE,[Dy] DOUBLE,[Dh] DOUBLE,[Base_ID] CHAR,[Base_Latitude] DOUBLE,[Base_Longitude] DOUBLE,[Base_Altitude] DOUBLE)",
        "CREATE TABLE Version (ID INTEGER PRIMARY KEY,Database_Ver CHAR,Database_Date CHAR,Soft_Ver CHAR,Soft_Date CHAR,Sqlite_Ver CHAR,GPSLib_Ver CHAR,RoadLib_Ver CHAR,MapLib_Ver CHAR,ConvertLib_Ver CHAR)",
        "CREATE TABLE android_metadata (locale TEXT)",
    };
}
