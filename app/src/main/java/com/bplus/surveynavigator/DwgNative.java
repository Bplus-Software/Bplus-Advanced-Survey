// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

/** Native DWG/DXF reader and writer (GNU LibreDWG, arm64 only). read() returns the entities as text, see DwgReader.
    write() makes a new DWG and writeDxf() a versioned DXF from the text spec built by Exporter.dwgSpec; both return 0 on success.
    ver: 0 = AutoCAD 2000 (AC1015), 1 = 2010 (AC1024), 2 = 2018 (AC1032). pdmode/pdsize set the point style (-1/0 keeps the default). */
public final class DwgNative {
    private static boolean ok;
    static { try { System.loadLibrary("dwgjni"); ok = true; } catch (Throwable t) { ok = false; } }
    public static boolean available() { return ok; }
    // Serialise entry to LibreDWG. The JNI writers set process-wide options during a write.
    static synchronized native byte[] read(String path);
    static synchronized native int write(String path, byte[] spec, int ver, int pdmode, double pdsize);
    static synchronized native int writeDxf(String path, byte[] spec, int ver, int pdmode, double pdsize);
}
