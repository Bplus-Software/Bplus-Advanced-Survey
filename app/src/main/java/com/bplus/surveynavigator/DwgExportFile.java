// B+ Advanced Survey - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;

/** One private scratch file per export, removed whether writing or reading succeeds. */
final class DwgExportFile {
    interface Writer {
        int write(String path, byte[] spec, int version, int pointMode, double pointSize);
    }

    private DwgExportFile() {}

    static byte[] build(File cache, byte[] spec, int version, int pointMode, double pointSize, Writer writer) throws IOException {
        File scratch = File.createTempFile("dwg-export-", ".dwg", cache);
        try {
            int code = writer.write(scratch.getAbsolutePath(), spec, version, pointMode, pointSize);
            if (code != 0 || scratch.length() < 100) throw new IOException("DWG (" + code + ")");
            try (FileInputStream in = new FileInputStream(scratch); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                return out.toByteArray();
            }
        } finally { scratch.delete(); }
    }
}
