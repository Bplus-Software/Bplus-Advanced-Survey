// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Content checks for the narrowly advertised generic binary Open with fallback. */
final class IncomingCad {
    static final int HEADER_LIMIT = 8192;
    private static final String GENERIC = "application/octet-stream";
    enum Kind { NONE, DWG, ASCII_DXF, BINARY_DXF }
    private IncomingCad() {}

    static boolean generic(String intentType, String providerType) {
        return GENERIC.equalsIgnoreCase(intentType == null ? providerType : intentType);
    }

    /** Existing path-based TXT/CSV and KML/KMZ routes are unrelated to this fallback. */
    static boolean existingNonCadPath(String path) {
        if (path == null) return false;
        for (String suffix : new String[]{".txt", ".TXT", ".csv", ".CSV", ".kml", ".KML", ".kmz", ".KMZ"})
            if (path.endsWith(suffix)) return true;
        return false;
    }

    static Kind sniff(InputStream in) throws IOException {
        byte[] head = new byte[HEADER_LIMIT];
        int len = 0;
        while (len < head.length) {
            int count = in.read(head, len, head.length - len);
            if (count < 0) break;
            if (count == 0) break;
            len += count;
        }
        return sniff(Arrays.copyOf(head, len));
    }

    static Kind sniff(byte[] head) {
        if (head.length >= 7 && head[0] == 'A' && head[1] == 'C' && head[2] == '1' && head[3] == '0') {
            boolean digits = true;
            for (int i = 4; i < 6; i++) digits &= head[i] >= '0' && head[i] <= '9';
            if (digits && head[6] == 0) return Kind.DWG;
        }
        if (Importer.looksBinaryDxf(head)) return Kind.BINARY_DXF;
        String text = removeBom(new String(head, 0, Math.min(head.length, HEADER_LIMIT), StandardCharsets.UTF_8));
        // Group/value pairs: optional 999 comments before the first named SECTION.
        String[] lines = text.split("\\r\\n|\\n|\\r", -1);
        int i = 0;
        while (i < lines.length && lines[i].trim().isEmpty()) i++;
        while (i + 1 < lines.length && "999".equals(lines[i].trim())) i += 2;
        return i + 3 < lines.length && "0".equals(lines[i].trim()) && "SECTION".equals(lines[i + 1].trim())
                && "2".equals(lines[i + 2].trim()) && !lines[i + 3].trim().isEmpty()
                ? Kind.ASCII_DXF : Kind.NONE;
    }

    static String removeBom(String text) { return text.startsWith("\uFEFF") ? text.substring(1) : text; }
}
