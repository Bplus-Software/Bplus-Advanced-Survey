package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import java.io.*;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.concurrent.*;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class DwgExportFileTest {
    @Rule public TemporaryFolder cache = new TemporaryFolder();

    @Test public void overlappingBuildsGetUniqueScratchFilesAndReturnOnlyTheirOwnBytes() throws Exception {
        File dir = cache.getRoot();
        byte[] first = new byte[16391], second = new byte[8201];
        Arrays.fill(first, (byte) 41); Arrays.fill(second, (byte) 89);
        CyclicBarrier simultaneous = new CyclicBarrier(2);
        ConcurrentLinkedQueue<String> paths = new ConcurrentLinkedQueue<>();
        DwgExportFile.Writer writer = (path, spec, version, mode, size) -> {
            paths.add(path);
            assertEquals(spec == first ? 0 : 2, version);
            assertEquals(spec == first ? 34 : 35, mode);
            assertEquals(spec == first ? 2.0 : 3.25, size, 0.0);
            try {
                simultaneous.await(4, TimeUnit.SECONDS);
                Files.write(new File(path).toPath(), spec);
                simultaneous.await(4, TimeUnit.SECONDS);
                return 0;
            } catch (Exception x) { throw new AssertionError(x); }
        };
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<byte[]> a = pool.submit(() -> DwgExportFile.build(dir, first, 0, 34, 2.0, writer));
            Future<byte[]> b = pool.submit(() -> DwgExportFile.build(dir, second, 2, 35, 3.25, writer));
            assertArrayEquals(first, a.get(7, TimeUnit.SECONDS));
            assertArrayEquals(second, b.get(7, TimeUnit.SECONDS));
            assertEquals(2, paths.size()); assertNotEquals(paths.poll(), paths.poll());
            assertArrayEquals(new String[0], dir.list());
        } finally { pool.shutdownNow(); }
    }

    @Test public void scratchIsRemovedOnErrorOrInvalidOutput() throws Exception {
        File dir = cache.getRoot();
        for (int code : new int[]{81, 0}) {
            assertThrows(IOException.class, () -> DwgExportFile.build(dir, new byte[0], 0, 0, 0, (path, bytes, ver, mode, size) -> code));
            assertArrayEquals(new String[0], dir.list());
        }
        assertThrows(IllegalStateException.class, () -> DwgExportFile.build(dir, new byte[0], 0, 0, 0,
                (path, bytes, ver, mode, size) -> { throw new IllegalStateException(); }));
        assertArrayEquals(new String[0], dir.list());
    }

    @Test public void jniReadsAndBothWritersUseTheSameClassMonitor() throws Exception {
        assertTrue(Modifier.isSynchronized(DwgNative.class.getDeclaredMethod("read", String.class).getModifiers()));
        for (String name : new String[]{"write", "writeDxf"})
            assertTrue(Modifier.isSynchronized(DwgNative.class.getDeclaredMethod(name, String.class, byte[].class, int.class, int.class, double.class).getModifiers()));
    }
}
