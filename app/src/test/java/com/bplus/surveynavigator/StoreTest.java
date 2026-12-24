// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.content.Context;
import java.io.*;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class StoreTest {
    private static final String OLD = "{\"points\":[{\"name\":\"A\",\"e\":553000,\"n\":2734000,\"z\":5,\"crs\":\"UTM:39\",\"reached\":true},{\"name\":\"B\",\"e\":553100,\"n\":2734100,\"z\":6,\"crs\":\"UTM:39\"}],\"lines\":[{\"crs\":\"UTM:39\",\"layer\":\"L\",\"closed\":false,\"p\":[[553000,2734000],[553100,2734100]]}]}";

    private void writeOld(Context c) throws Exception {
        try (FileOutputStream o = new FileOutputStream(new File(c.getFilesDir(), "project.json"))) { o.write(OLD.getBytes("UTF-8")); }
        c.getSharedPreferences("sn", 0).edit().putString("crs", "UTM:39").putString("lang", "en").commit();
    }

    @Test public void unreadableProjectIsKeptAsBad() throws Exception {
        Context c = RuntimeEnvironment.getApplication(); writeOld(c);
        new Store(c);
        File pd = new File(c.getFilesDir(), "projects");
        File[] js = pd.listFiles((d, n) -> n.endsWith(".json"));
        assertEquals(1, js.length);
        try (FileOutputStream o = new FileOutputStream(js[0])) { o.write("{broken".getBytes("UTF-8")); }
        Store s = new Store(c);
        assertTrue(s.badProject);
        assertEquals(1, pd.listFiles((d, n) -> n.contains(".bad-")).length);
    }

    @Test @Config(sdk = {24, 25, 33}) public void corruptedProjectIsCopiedByteForByteAndDraftCanBeSaved() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        Store start = new Store(c);
        String id = start.currentId();
        Store.SPoint p = new Store.SPoint(); p.name = "Draft point"; p.e = 500000; p.n = 2700000; p.crs = "UTM:38";
        start.points.add(p); start.edited();
        File dir = new File(c.getFilesDir(), "projects");
        File saved = new File(dir, id + ".json");
        byte[] damaged = new byte[22000]; new java.util.Random(42).nextBytes(damaged); damaged[0]='?';
        java.nio.file.Files.write(saved.toPath(), damaged);
        Store recovery = new Store(c);
        assertTrue(recovery.badProject); assertTrue(recovery.dirty); assertEquals(id, recovery.currentId());
        assertEquals("Draft point", recovery.points.get(0).name);
        File[] backups = dir.listFiles((d,n) -> n.startsWith(id + ".json.bad-") && n.endsWith(".bak"));
        assertNotNull(backups); assertEquals(1, backups.length);
        assertArrayEquals(damaged, java.nio.file.Files.readAllBytes(backups[0].toPath()));
        assertArrayEquals(damaged, java.nio.file.Files.readAllBytes(saved.toPath()));
        assertTrue(recovery.save());
        assertArrayEquals(damaged, java.nio.file.Files.readAllBytes(backups[0].toPath()));
        assertEquals("Draft point", new Store(c).points.get(0).name);
    }

    @Test public void upgradeFrom103KeepsPointsAndCrs() throws Exception {
        Context c = RuntimeEnvironment.getApplication(); writeOld(c);
        Store s = new Store(c);
        assertEquals(2, s.points.size()); assertEquals(1, s.lines.size());
        assertTrue(s.points.get(0).reached);
        assertEquals("UTM:39", s.crsKey()); assertEquals("Project 1", s.projectName());
        assertEquals(1, s.projects().size());
        assertEquals("", s.points.get(0).code);   // files without a code load with an empty one
        assertTrue(new File(c.getFilesDir(), "project.json.migrated").exists());
        assertFalse(new File(c.getFilesDir(), "project.json").exists());
        // second start does not duplicate
        Store s2 = new Store(c); assertEquals(1, s2.projects().size()); assertEquals(2, s2.points.size());
    }

    @Test public void upgradeThenOpenActivity() throws Exception {
        Context c = RuntimeEnvironment.getApplication(); writeOld(c);
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        java.lang.reflect.Field f = MainActivity.class.getDeclaredField("store"); f.setAccessible(true);
        assertEquals(2, ((Store) f.get(a)).points.size());
    }

    @Test public void pointCodeSurvivesSaveAndReload() {
        Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().putString("lang", "en").commit();
        Store s = new Store(c);
        Store.SPoint p = new Store.SPoint(); p.name = "P1"; p.e = 553000; p.n = 2734000; p.crs = "UTM:38"; p.code = "FEN";
        s.points.add(p); s.save();
        Store s2 = new Store(c);
        assertEquals(1, s2.points.size()); assertEquals("FEN", s2.points.get(0).code);
    }

    @Test public void freshInstallHasOneEmptyProject() {
        Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().putString("lang", "ar").commit();
        Store s = new Store(c);
        assertEquals(1, s.projects().size()); assertEquals("مشروع 1", s.projectName()); assertEquals(0, s.points.size());
    }

    @Test public void createSwitchRenameDuplicateDelete() {
        Context c = RuntimeEnvironment.getApplication();
        Store s = new Store(c);
        Store.SPoint p = new Store.SPoint(); p.name = "X"; p.e = 1; p.n = 2; p.crs = "UTM:38"; s.points.add(p); s.save();
        String first = s.currentId();
        String second = s.create("Jeddah", "UTM:37");
        assertEquals(0, s.points.size()); assertEquals("UTM:37", s.crsKey()); assertEquals("Jeddah", s.projectName());
        assertEquals(2, s.projects().size());
        s.switchTo(first); assertEquals(1, s.points.size()); assertEquals("UTM:38", s.crsKey());
        s.rename(second, "Jeddah 2"); s.rename(first, "Riyadh");
        String dup = s.duplicate(first, "Riyadh (copy)");
        assertNotNull(dup); assertEquals(3, s.projects().size());
        // persisted across a new Store
        Store r = new Store(c); assertEquals(first, r.currentId()); assertEquals("Riyadh", r.projectName()); assertEquals(1, r.points.size());
        r.switchTo(dup); assertEquals(1, r.points.size()); assertEquals("X", r.points.get(0).name);
        // CRS is per project
        r.setCrs("UTM:39"); r.switchTo(first); assertEquals("UTM:38", r.crsKey()); r.switchTo(dup); assertEquals("UTM:39", r.crsKey());
        // delete the open one: another opens
        r.delete(dup); assertEquals(2, r.projects().size()); assertNotEquals(dup, r.currentId());
        // delete all: a fresh empty one appears
        for (Store.Proj q : r.projects()) r.delete(q.id);
        assertEquals(1, r.projects().size()); assertEquals(0, r.points.size());
        // edits in one project do not leak into another
        r.create("A", "UTM:38"); Store.SPoint q = new Store.SPoint(); q.name = "Q"; q.crs = "UTM:38"; r.points.add(q); r.save();
        String a = r.currentId(); r.create("B", "UTM:38"); assertEquals(0, r.points.size()); r.switchTo(a); assertEquals(1, r.points.size());
    }
    @Test public void failedReplacementKeepsDraftAndBlocksLeavingProject() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        Store s = new Store(c);
        String first = s.currentId(), second = s.create("Second", "UTM:38");
        assertTrue(s.switchTo(first));
        Store.SPoint p = new Store.SPoint(); p.name = "Unsaved"; p.crs = "UTM:38";
        s.points.add(p); s.edited();
        File dir = new File(c.getFilesDir(), "projects");
        File saved = new File(dir, first + ".json"), backup = new File(dir, first + ".held");
        assertTrue(saved.renameTo(backup));
        assertTrue(saved.mkdir()); // local fault: the OS cannot replace a directory with a file
        byte[] original = java.nio.file.Files.readAllBytes(backup.toPath());
        java.util.List<String> notices = new java.util.ArrayList<>(); s.onProblem = notices::add;
        assertFalse(s.save()); assertTrue(s.dirty);
        assertTrue(saved.isDirectory());
        assertArrayEquals(original, java.nio.file.Files.readAllBytes(backup.toPath()));
        assertTrue(new File(dir, first + ".draft").isFile());
        assertFalse(s.switchTo(second)); assertNull(s.create("Third", "UTM:38")); assertNull(s.duplicate(first, "Copy"));
        assertEquals(first, s.currentId()); assertEquals("Unsaved", s.points.get(0).name);
        assertEquals(4, notices.size());
        assertTrue(saved.delete()); assertTrue(backup.renameTo(saved));
        assertTrue(s.save()); assertFalse(s.dirty);
        assertEquals("Unsaved", new Store(c).points.get(0).name);
    }
}
