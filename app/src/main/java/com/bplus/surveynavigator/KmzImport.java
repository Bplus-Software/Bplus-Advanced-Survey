// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;
import java.util.Locale;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Read the main document without extracting archive paths, assets or links. */
final class KmzImport {
    private KmzImport() {}
    static final String MIME = "application/vnd.google-earth.kmz";
    static final int MAX_ARCHIVE = 40_000_000, MAX_DOCUMENT = 4_000_000, MAX_ENTRIES = 1024;
    enum Reason { LIMIT, NO_KML, MULTIPLE, INVALID }
    static final class Failure extends IOException {
        final Reason reason;
        Failure(Reason reason) { super(reason.name()); this.reason = reason; }
    }

    static boolean matches(String name, String mime) {
        return MIME.equalsIgnoreCase(mime) || (name != null && name.toLowerCase(Locale.ROOT).endsWith(".kmz"));
    }

    static final String KML_MIME = "application/vnd.google-earth.kml+xml";
    static boolean matchesPlainKml(String name, String mime) {
        return KML_MIME.equalsIgnoreCase(mime) || (name != null && name.toLowerCase(Locale.ROOT).endsWith(".kml"));
    }
    static String readPlainKml(InputStream in) throws IOException {
        if (in == null) throw new Failure(Reason.INVALID);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // Keep the standalone picker/open byte limit; KMZ entries retain the smaller archive-member cap.
        copyBounded(in, out, MAX_ARCHIVE);
        return text(out.toByteArray());
    }

    static Importer.Result read(InputStream in, File cache) throws IOException {
        File temp = File.createTempFile("survey-kmz-", ".tmp", cache);
        try {
            try (OutputStream out = new FileOutputStream(temp)) {
                copyBounded(in, out, MAX_ARCHIVE);
            }
            try (ZipFile zip = new ZipFile(temp)) {
                if (zip.size() > MAX_ENTRIES) throw new Failure(Reason.LIMIT);
                ZipEntry primary = null, sole = null;
                int docs = 0;
                for (Enumeration<? extends ZipEntry> entries = zip.entries(); entries.hasMoreElements();) {
                    ZipEntry e = entries.nextElement();
                    String name = e.getName().toLowerCase(Locale.ROOT);
                    if (e.isDirectory() || !name.endsWith(".kml")) continue;
                    docs++;
                    sole = e;
                    if (name.equals("doc.kml")) {
                        if (primary != null) throw new Failure(Reason.MULTIPLE);
                        primary = e;
                    }
                }
                if (docs == 0) throw new Failure(Reason.NO_KML);
                if (primary == null && docs != 1) throw new Failure(Reason.MULTIPLE);
                ZipEntry chosen = primary == null ? sole : primary;
                if (chosen.getSize() > MAX_DOCUMENT) throw new Failure(Reason.LIMIT);
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                try (InputStream document = zip.getInputStream(chosen)) {
                    if (document == null) throw new Failure(Reason.INVALID);
                    copyBounded(document, out, MAX_DOCUMENT);
                }
                byte[] bytes = out.toByteArray();
                CRC32 crc = new CRC32(); crc.update(bytes);
                if (bytes.length != chosen.getSize() || crc.getValue() != chosen.getCrc()) throw new Failure(Reason.INVALID);
                return KmzGeometry.read(text(bytes));
            } catch (Failure e) { throw e; }
            catch (IOException | IllegalArgumentException e) { throw new Failure(Reason.INVALID); }
        } finally { temp.delete(); }
    }

    private static String text(byte[] bytes) throws IOException {
        Charset charset = StandardCharsets.UTF_8;
        int start = 0;
        if (bytes.length >= 2 && ((bytes[0] == (byte)0xfe && bytes[1] == (byte)0xff)
                || (bytes[0] == (byte)0xff && bytes[1] == (byte)0xfe))) charset = StandardCharsets.UTF_16;
        else if (bytes.length >= 3 && bytes[0] == (byte)0xef && bytes[1] == (byte)0xbb && bytes[2] == (byte)0xbf) start = 3;
        return charset.newDecoder().decode(ByteBuffer.wrap(bytes, start, bytes.length-start)).toString();
    }

    private static void copyBounded(InputStream in, OutputStream out, int limit) throws IOException {
        byte[] buf = new byte[32768];
        int total = 0;
        for (int n; (n = in.read(buf)) != -1;) {
            if (n > limit - total) throw new Failure(Reason.LIMIT);
            out.write(buf, 0, n);
            total += n;
        }
    }
}
