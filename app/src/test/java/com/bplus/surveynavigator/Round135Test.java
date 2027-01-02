package com.bplus.surveynavigator;

// Survey Navigator - GPLv3-or-later. See LICENSE.
import static org.junit.Assert.*;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.view.View;
import java.io.File;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

/** Jan 2: the eSurvey SurPad .PD/.DB support runs for real on Android SQLite - read, convert, write back. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
public class Round135Test {
    private File pd;

    /** A small project file with the tables SurPad writes: 4 points (one deleted), one closed polygon, one open
        line, and one entity of a type we do not convert (its BLOB must survive untouched). */
    @Before public void buildSample() {
        pd = new File(RuntimeEnvironment.getApplication().getCacheDir(), "sample.pd");
        if (pd.exists()) pd.delete();
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(pd, null);
        db.execSQL("CREATE TABLE Point (ID INTEGER PRIMARY KEY,NAME CHAR,CODE CHAR,Latitude DOUBLE,Longitude DOUBLE,Altitude DOUBLE,North DOUBLE,East DOUBLE,Height DOUBLE,CoordinateType INT,PointType INT,DeleteSign INT,GPSID CHAR)");
        db.execSQL("CREATE TABLE [CadEntityTable] ([ID] INTEGER PRIMARY KEY AUTOINCREMENT, [LayerID] int, [EntityType] int, [EntityColor] int, [ValueDetails] BLOB, [CodeName] CHAR, [CodeId] CHAR, [CodeStyle] BLOB, [AutoToLineFinish] int,[SaveByCoorsysChange] int DEFAULT 1)");
        db.execSQL("CREATE TABLE [CadLayerTable] ([ID] INTEGER PRIMARY KEY AUTOINCREMENT, [LayerName] CHAR, [LayerColor] int, [Visible] BOOL, [Selectable] BOOL, [LineStyle] int)");
        db.execSQL("CREATE TABLE GPSCoordinate (ID CHAR NOT NULL, WGS84Latitude DOUBLE)");
        Crs crs = Crs.fromKey("UTM:38");
        double[][] grid = {{529000, 2364900, 10}, {529010, 2364910, 11}, {529020, 2364920, 12}, {529030, 2364930, 13}};
        String[] names = {"1", "2", "3", "4"};
        for (int i = 0; i < grid.length; i++) {
            double[] ll = crs.toLatLon(grid[i][0], grid[i][1]);
            ContentValues v = new ContentValues();
            v.put("ID", i + 1); v.put("NAME", names[i]); v.put("CODE", i == 0 ? "MH" : "GL");
            v.put("Latitude", ll[0]); v.put("Longitude", ll[1]); v.put("Altitude", grid[i][2]);
            v.put("North", grid[i][1]); v.put("East", grid[i][0]); v.put("Height", grid[i][2]);
            v.put("CoordinateType", 1); v.put("PointType", 1); v.put("DeleteSign", i == 3 ? 1 : 0); v.put("GPSID", "g" + i);
            db.insertOrThrow("Point", null, v);
        }
        db.execSQL("INSERT INTO CadLayerTable (ID,LayerName,LayerColor,Visible,Selectable,LineStyle) VALUES (1,'0',-16777216,1,1,1)");
        // a closed polygon: four corners with the first repeated
        List<double[]> ring = new ArrayList<>();
        double[][] corners = {{529000, 2364900}, {529030, 2364900}, {529030, 2364930}, {529000, 2364930}, {529000, 2364900}};
        for (double[] c : corners) { double[] ll = crs.toLatLon(c[0], c[1]); ring.add(new double[]{ll[0], ll[1], 10}); }
        insertEntity(db, 2, "WALL", EsurveyPdCore.encodeVerts(ring, (byte) 1));
        // an open two-point line
        List<double[]> open = new ArrayList<>();
        for (double[] c : new double[][]{{529000, 2364900}, {529040, 2364940}}) { double[] ll = crs.toLatLon(c[0], c[1]); open.add(new double[]{ll[0], ll[1], 10}); }
        insertEntity(db, 2, "ROAD", EsurveyPdCore.encodeVerts(open, (byte) 1));
        // a circle: a different BLOB layout, must be preserved and never decoded
        byte[] circle = {0, 0, 0, 9, 1, 2, 3};
        insertEntity(db, 1, "TREE", circle);
        db.close();
    }
    private void insertEntity(SQLiteDatabase db, int type, String code, byte[] blob) {
        ContentValues v = new ContentValues();
        v.put("LayerID", 1); v.put("EntityType", type); v.put("EntityColor", -16777216);
        v.put("ValueDetails", blob); v.put("CodeName", code); v.put("CodeId", "");
        v.put("AutoToLineFinish", 0); v.put("SaveByCoorsysChange", 1);
        db.insertOrThrow("CadEntityTable", null, v);
    }

    @Test public void readingTheProjectFile() {
        EsurveyPd.Project p = EsurveyPd.read(pd);
        assertEquals("all four point rows are read, the deleted one included", 4, p.points.size());
        assertEquals("three layers/entities read", 3, p.lines.size());
        assertEquals("one layer", 1, p.layers.size());
        assertEquals("the polygon is closed by its repeated vertex", true, p.lines.get(0).closed());
        assertEquals("the line is open", false, p.lines.get(1).closed());
        assertTrue("the circle is kept as raw bytes", p.lines.get(2).raw != null && !p.lines.get(2).convertible());
        assertEquals("a code comes through", "MH", p.points.get(0).code);
    }

    @Test public void convertingToTheAppModelUsesTheProjectCrs() {
        EsurveyPd.Project p = EsurveyPd.read(pd);
        List<Store.SPoint> pts = EsurveyPd.toSPoints(p, "UTM:38");
        assertEquals("the deleted point is left out", 3, pts.size());
        assertEquals("grid east comes from the file", 529000.0, pts.get(0).e, 0.001);
        assertEquals("grid north comes from the file", 2364900.0, pts.get(0).n, 0.001);
        assertEquals("with its code", "MH", pts.get(0).code);
        List<Store.SLine> lines = EsurveyPd.toSLines(p, "UTM:38");
        assertEquals("the circle is not turned into a line", 2, lines.size());
        assertTrue("the polygon stays closed", lines.get(0).closed);
        assertEquals("GeoCAD closes by flag, so the repeated vertex is dropped", 4, lines.get(0).pts.size());
        assertEquals("first corner east", 529000.0, lines.get(0).pts.get(0)[0], 0.01);
        assertEquals("first corner north", 2364900.0, lines.get(0).pts.get(0)[1], 0.01);
    }

    @Test public void dxfFromAProjectReadsBackWithTheAppImporter() {
        EsurveyPd.Project p = EsurveyPd.read(pd);
        String dxf = EsurveyPd.toDxf(p, "UTM:38");
        Importer.Result r = Importer.parseDxf(dxf);
        assertEquals("three visible points", 3, r.points.size());
        assertEquals("two lines", 2, r.lines.size());
        boolean closed = false; for (Importer.Line l : r.lines) if (l.closed) closed = true;
        assertTrue("the polygon comes back closed", closed);
        assertEquals("the point keeps its layer", "MH", r.points.get(0).layer);
    }

    @Test public void aNewProjectFromCadReadsBack() {
        Importer.Result cad = new Importer.Result();
        Crs crs = Crs.fromKey("UTM:38");
        for (int i = 0; i < 3; i++) {
            Importer.Pt pt = new Importer.Pt("P" + (i + 1), 529000 + i * 10, 2364900 + i * 10, 10 + i);
            pt.layer = "0"; pt.code = "MH";
            cad.points.add(pt);
        }
        Importer.Line line = new Importer.Line();
        line.layer = "WALL";
        for (double[] c : new double[][]{{529000, 2364900}, {529030, 2364900}, {529030, 2364930}}) line.pts.add(new double[]{c[0], c[1], 10});
        line.closed = true;
        cad.lines.add(line);
        File out = new File(RuntimeEnvironment.getApplication().getCacheDir(), "made.pd");
        EsurveyPd.fromCad(out, cad, "UTM:38");
        assertTrue("the file was written", out.isFile() && out.length() > 0);
        EsurveyPd.Project back = EsurveyPd.read(out);
        assertEquals("three points written", 3, back.points.size());
        assertEquals("one entity written", 1, back.lines.size());
        assertTrue("the closed line is stored closed", back.lines.get(0).closed());
        List<Store.SPoint> pts = EsurveyPd.toSPoints(back, "UTM:38");
        assertEquals("and the grid values survive the round trip", 529010.0, pts.get(1).e, 0.01);
        List<Store.SLine> lines = EsurveyPd.toSLines(back, "UTM:38");
        assertEquals("with the same corner", 529000.0, lines.get(0).pts.get(0)[0], 0.01);
    }

    /** The real in-app route: the picked file's bytes go through openPdFile and land in the destination sheet, and
        choosing the current project puts the points and the closed polygon into it. */
    @Test public void openingAPdFileInTheAppPutsItOnTheMap() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        a.store.points.clear(); a.store.lines.clear(); a.store.texts.clear();
        java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod("openPdFile", byte[].class, String.class, String.class);
        m.setAccessible(true);
        byte[] bytes = java.nio.file.Files.readAllBytes(pd.toPath());
        m.invoke(a, bytes, "sample.pd", a.store.currentId());
        android.app.Dialog d = null;
        for (int i = 0; i < 40 && d == null; i++) { try { Thread.sleep(50); } catch (InterruptedException ignored) { } org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); d = org.robolectric.shadows.ShadowDialog.getLatestDialog(); }
        assertNotNull("the SurPad destination sheet opened", d);
        assertTrue("it offers the three destinations", textOf(d).contains("Save to a new project"));
        // pick "Import to current project"
        View target = null;
        List<View> all = new ArrayList<>(); collect(d.getWindow().getDecorView(), all);
        for (View v : all) if (v instanceof android.widget.TextView && "Import to current project".contentEquals(((android.widget.TextView) v).getText())) target = v;
        assertNotNull(target);
        View c = target; while (c != null && !c.hasOnClickListeners()) { if (!(c.getParent() instanceof View)) { c = null; break; } c = (View) c.getParent(); }
        assertNotNull(c); c.performClick(); idle();
        // the drawing settings sheet, then the layer picker, then the import itself
        pressInLatest("Next"); idle();                 // drawing settings
        if (findInLatest("Next") != null) { pressInLatest("Next"); idle(); }   // layer picker
        if (findInLatest("Import") != null) { pressInLatest("Import"); idle(); }
        idle();
        for (int i = 0; i < 40 && a.store.points.isEmpty(); i++) { try { Thread.sleep(50); } catch (InterruptedException ignored) { } org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); }
        if (a.store.points.isEmpty()) {
            android.app.Dialog dd = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            System.out.println("SHEET: " + (dd == null ? "none" : textOf(dd)));
        }
        assertEquals("three visible points landed in the project", 3, a.store.points.size());
        assertTrue("and the drawing too: " + a.store.lines.size(), a.store.lines.size() >= 2);
        assertEquals("the code is kept", "MH", a.store.points.get(0).code);
    }
    private static void idle() { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); }
    private static View findInLatest(String label) {
        android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        if (d == null || d.getWindow() == null) return null;
        List<View> all = new ArrayList<>(); collect(d.getWindow().getDecorView(), all);
        for (View v : all) {
            boolean m = (v instanceof android.widget.TextView && label.contentEquals(((android.widget.TextView) v).getText()))
                    || label.contentEquals(String.valueOf(v.getContentDescription()));
            if (!m) continue;
            View c = v; while (c != null && !c.hasOnClickListeners()) { if (!(c.getParent() instanceof View)) { c = null; break; } c = (View) c.getParent(); }
            if (c != null) return c;
        }
        return null;
    }
    private static void pressInLatest(String label) { View v = findInLatest(label); assertNotNull(label + " in the sheet", v); v.performClick(); }

    private static void collect(View v, List<View> out) { out.add(v); if (v instanceof android.view.ViewGroup) { android.view.ViewGroup g = (android.view.ViewGroup) v; for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), out); } }
    private static String textOf(android.app.Dialog d) {
        StringBuilder sb = new StringBuilder(); List<View> all = new ArrayList<>();
        if (d.getWindow() != null && d.getWindow().getDecorView() != null) collect(d.getWindow().getDecorView(), all);
        for (View v : all) if (v instanceof android.widget.TextView) sb.append(((android.widget.TextView) v).getText()).append(" | ");
        return sb.toString();
    }

    /** Export the open project as a SurPad .PD file through the real export code, then read it back. */
    @Test public void theProjectExportsAsASurPadFile() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        a.store.points.clear(); a.store.lines.clear(); a.store.texts.clear();
        for (int i = 0; i < 2; i++) {
            Store.SPoint p = new Store.SPoint(); p.name = "P" + (i + 1); p.e = 529000 + i * 10; p.n = 2364900 + i * 10;
            p.z = 10 + i; p.hasZ = true; p.crs = "UTM:38"; p.code = "MH"; p.layer = "0";
            a.store.points.add(p);
        }
        Store.SLine l = new Store.SLine(); l.crs = "UTM:38"; l.layer = "WALL"; l.closed = true;
        for (double[] c : new double[][]{{529000, 2364900}, {529030, 2364900}, {529030, 2364930}}) l.pts.add(new double[]{c[0], c[1], 10});
        a.store.lines.add(l);

        Class<?> cfg = Class.forName("com.bplus.surveynavigator.MainActivity$ExportCfg");
        java.lang.reflect.Constructor<?> ctor = cfg.getDeclaredConstructors()[0]; ctor.setAccessible(true);
        Object c = ctor.newInstance();
        java.lang.reflect.Field f;
        f = cfg.getDeclaredField("format"); f.setAccessible(true); f.set(c, "pd");
        f = cfg.getDeclaredField("crs"); f.setAccessible(true); f.set(c, Crs.fromKey("UTM:38"));
        f = cfg.getDeclaredField("withPoints"); f.setAccessible(true); f.set(c, true);
        f = cfg.getDeclaredField("withLines"); f.setAccessible(true); f.set(c, true);
        f = cfg.getDeclaredField("name"); f.setAccessible(true); f.set(c, "export-test");
        java.lang.reflect.Method doExport = MainActivity.class.getDeclaredMethod("doExport", cfg);
        doExport.setAccessible(true); doExport.invoke(a, c);

        java.lang.reflect.Field pb = MainActivity.class.getDeclaredField("pendingBytes"); pb.setAccessible(true);
        byte[] data = (byte[]) pb.get(a);
        assertNotNull("the export produced the file's bytes", data);
        File out = new File(RuntimeEnvironment.getApplication().getCacheDir(), "exported.pd");
        java.nio.file.Files.write(out.toPath(), data);
        EsurveyPd.Project back = EsurveyPd.read(out);
        assertEquals("two points written", 2, back.points.size());
        assertEquals("one entity written", 1, back.lines.size());
        assertTrue("the polygon stayed closed", back.lines.get(0).closed());
        List<Store.SPoint> pts = EsurveyPd.toSPoints(back, "UTM:38");
        assertEquals("grid east survives the export", 529010.0, pts.get(1).e, 0.01);
        assertEquals("and the code", "MH", pts.get(0).code);
    }

    @Test public void editsGoBackIntoTheCopyOnlyForChangedRows() {
        File copy = new File(RuntimeEnvironment.getApplication().getCacheDir(), "copy.pd");
        try { java.nio.file.Files.copy(pd.toPath(), copy.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING); } catch (Exception e) { fail(e.toString()); }
        EsurveyPd.Project p = EsurveyPd.read(copy);
        EsurveyPdCore.PdPoint first = p.points.get(0);
        first.name = "EDITED"; first.east = 529111.5; first.north = 2364999.5;
        EsurveyPd.updatePoints(copy, Collections.singletonList(first));
        EsurveyPd.Project back = EsurveyPd.read(copy);
        assertEquals("the edited row changed", "EDITED", back.points.get(0).name);
        assertEquals(529111.5, back.points.get(0).east, 0.001);
        assertEquals("the other rows did not", "2", back.points.get(1).name);
        assertEquals(529010.0, back.points.get(1).east, 0.001);
        // and the raw observation table is untouched
        SQLiteDatabase db = SQLiteDatabase.openDatabase(copy.getPath(), null, SQLiteDatabase.OPEN_READONLY);
        try (Cursor c = db.rawQuery("SELECT count(*) FROM GPSCoordinate", null)) { c.moveToFirst(); assertEquals("observations stay as they were", 0, c.getInt(0)); }
        db.close();
    }
}
