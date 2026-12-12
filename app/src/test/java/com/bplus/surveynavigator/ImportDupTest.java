// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class ImportDupTest {
    private static Store storeWith(String... names) {
        Store s = new Store(org.robolectric.RuntimeEnvironment.getApplication());
        for (String n : names) { Store.SPoint p = new Store.SPoint(); p.name = n; p.e = 553000; p.n = 2734000; p.crs = "UTM:38"; s.points.add(p); }
        return s;
    }
    private static Importer.Pt pt(String n) { Importer.Pt p = new Importer.Pt(n, 553000, 2734000, 0); p.layer = "0"; return p; }

    @Test public void detectsNumericOnly() {
        assertTrue(ImportDup.isNum("12")); assertTrue(ImportDup.isNum("007"));
        assertFalse(ImportDup.isNum("P1")); assertFalse(ImportDup.isNum("")); assertFalse(ImportDup.isNum(null)); assertFalse(ImportDup.isNum("1.5"));
    }
    @Test public void collisionCountsOnlyMatchingNumeric() {
        Store s = storeWith("1", "2", "BM", "10");
        Importer.Result r = new Importer.Result(); r.points.add(pt("2")); r.points.add(pt("BM")); r.points.add(pt("99"));
        assertEquals(1, ImportDup.collisionCount(r, ImportDup.existingNums(s.points)));
        assertEquals(10, ImportDup.maxNum(s.points));
    }
    @Test public void renumberAllNumericInOrderKeepsNonNumeric() {
        java.util.List<Importer.Pt> pts = new ArrayList<>(Arrays.asList(pt("5"), pt("BM"), pt("12"), pt("5")));
        assertEquals(3, ImportDup.renumber(pts, 157));
        assertEquals("157", pts.get(0).name); assertEquals("BM", pts.get(1).name);
        assertEquals("158", pts.get(2).name); assertEquals("159", pts.get(3).name);
    }
    @Test public void rangeCheckCatchesOverlap() {
        Set<Integer> ex = new HashSet<>(Arrays.asList(1, 2, 3, 200));
        assertTrue(ImportDup.rangeCollides(198, 3, ex));
        assertFalse(ImportDup.rangeCollides(50, 3, ex));
    }
    @Test public void finishImportReplaceRemovesOnlyMatchingNumeric() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        java.lang.reflect.Field f = MainActivity.class.getDeclaredField("store"); f.setAccessible(true);
        Store s = (Store) f.get(a);
        for (String n : new String[]{"5", "12", "BM", "P9"}) { Store.SPoint p = new Store.SPoint(); p.name = n; p.e = 553000; p.n = 2734000; p.crs = "UTM:38"; s.points.add(p); }
        Importer.Result r = new Importer.Result(); r.points.add(pt("5")); r.points.add(pt("12"));
        Method m = MainActivity.class.getDeclaredMethod("finishImport", Importer.Result.class, String.class, java.util.Set.class, Crs.class, boolean.class, int.class, int.class, int.class);
        m.setAccessible(true); m.invoke(a, r, "t.csv", new HashSet<String>() {{ add("0"); }}, Crs.fromKey("UTM:38"), true, 0, 0, 0);
        assertEquals(4, s.points.size());
        Set<String> names = new HashSet<>(); for (Store.SPoint p : s.points) names.add(p.name);
        assertTrue(names.contains("BM")); assertTrue(names.contains("P9")); assertTrue(names.contains("5")); assertTrue(names.contains("12"));
        // the surviving 5 and 12 are the imported ones (old ones deleted): the imported have z flag false and empty code; ensure only 2 of each name... exactly one each:
        int c5 = 0, c12 = 0; for (Store.SPoint p : s.points) { if (p.name.equals("5")) c5++; if (p.name.equals("12")) c12++; }
        assertEquals(1, c5); assertEquals(1, c12);
    }
    @Test public void longSurveyIdsAreKeptAndRangesDoNotOverflow() {
        Store s = storeWith("2147483647", "1234567890123");
        assertEquals(Integer.MAX_VALUE, ImportDup.maxNum(s.points));
        assertEquals(1, ImportDup.existingNums(s.points).size());
        assertFalse(ImportDup.validRange(Integer.MAX_VALUE, 2));
        assertTrue(ImportDup.rangeCollides(Integer.MAX_VALUE, 1, ImportDup.existingNums(s.points)));
        java.util.List<Importer.Pt> points = new ArrayList<>(Arrays.asList(pt("5"), pt("1234567890123")));
        assertEquals(1, ImportDup.renumber(points, Integer.MAX_VALUE));
        assertEquals("1234567890123", points.get(1).name);
    }
    @Test public void excludedOrInvalidPointsCannotDeleteExistingSurveyPoints() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        java.lang.reflect.Field f = MainActivity.class.getDeclaredField("store"); f.setAccessible(true);
        Store s = (Store) f.get(a);
        for (String n : new String[]{"5", "12"}) { Store.SPoint p = new Store.SPoint(); p.name = n; p.e = 1; p.n = 2; p.crs = "GEO"; s.points.add(p); }
        Importer.Result r = new Importer.Result();
        Importer.Pt excluded = pt("5"); excluded.layer = "Excluded";
        Importer.Pt invalid = pt("12"); invalid.n = 91;
        r.points.add(excluded); r.points.add(invalid);
        Method m = MainActivity.class.getDeclaredMethod("finishImport", Importer.Result.class, String.class, java.util.Set.class, Crs.class, boolean.class, int.class, int.class, int.class);
        m.setAccessible(true); m.invoke(a, r, "t.csv", java.util.Collections.singleton("0"), Crs.geo(), true, 0, 0, 0);
        assertEquals(2, s.points.size());
        assertEquals("5", s.points.get(0).name); assertEquals("12", s.points.get(1).name);
    }
    @Test public void onlyTheAcceptedDrawingBindsItsOriginalFile() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        java.lang.reflect.Field f = MainActivity.class.getDeclaredField("store"); f.setAccessible(true);
        Store s = (Store) f.get(a);
        Method m = MainActivity.class.getDeclaredMethod("finishImport", Importer.Result.class, String.class, java.util.Set.class, Crs.class);
        m.setAccessible(true);
        Importer.Result dxf = new Importer.Result(); dxf.originalUri = "content://test.invalid/drawing-a"; dxf.points.add(pt("7"));
        m.invoke(a, dxf, "a.dxf", java.util.Collections.singleton("different"), Crs.fromKey("UTM:38"));
        assertEquals("", s.srcUri);
        m.invoke(a, dxf, "a.dxf", null, Crs.fromKey("UTM:38"));
        assertEquals("content://test.invalid/drawing-a", s.srcUri); assertEquals("a.dxf", s.srcName);
        Importer.Result csv = new Importer.Result(); csv.points.add(pt("8"));
        m.invoke(a, csv, "points.csv", null, Crs.fromKey("UTM:38"));
        assertEquals("content://test.invalid/drawing-a", s.srcUri); assertEquals("a.dxf", s.srcName);
    }
}
