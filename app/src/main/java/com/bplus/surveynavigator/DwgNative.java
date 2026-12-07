// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

/** Native DWG reader and writer (GNU LibreDWG, arm64 only). read() returns the entities as text, see DwgReader. write() makes a new R2000 DWG from the text spec built by Exporter.dwgSpec; returns 0 on success. */
public final class DwgNative {
    private static boolean ok;
    static { try { System.loadLibrary("dwgjni"); ok = true; } catch (Throwable t) { ok = false; } }
    public static boolean available() { return ok; }
    static native byte[] read(String path);
    static native int write(String path, byte[] spec);
}
