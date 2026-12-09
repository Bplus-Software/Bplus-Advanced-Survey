// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import org.junit.Test;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.zip.Deflater;

/** PDF -> vector (approved Dec 9): path operators from plain and FlateDecode streams, mm units, CTM applied. */
public class PdfImportTest {

    @Test public void plainStreamPaths() {
        String cs = "100 200 m 300 200 l 300 400 l h S\n50 50 10 20 re S\n";
        List<Importer.Line> ls = PdfImport.paths(cs);
        assertEquals(2, ls.size());
        Importer.Line tri = ls.get(0);
        assertTrue(tri.closed);
        assertEquals(4, tri.pts.size());                 // h closes back to the start
        assertEquals(100 * PdfImport.PT2MM, tri.pts.get(0)[0], 1e-9);
        assertEquals(200 * PdfImport.PT2MM, tri.pts.get(0)[1], 1e-9);
        Importer.Line rect = ls.get(1);
        assertTrue(rect.closed);
        assertEquals(5, rect.pts.size());
        assertEquals(60 * PdfImport.PT2MM, rect.pts.get(1)[0], 1e-9);   // x + w
    }

    @Test public void cmTransformApplied() {
        String cs = "q 2 0 0 2 10 20 cm 0 0 m 10 0 l S Q\n";
        List<Importer.Line> ls = PdfImport.paths(cs);
        assertEquals(1, ls.size());
        assertEquals(10 * PdfImport.PT2MM, ls.get(0).pts.get(0)[0], 1e-9);
        assertEquals((2 * 10 + 10) * PdfImport.PT2MM, ls.get(0).pts.get(1)[0], 1e-9);
    }

    @Test public void curveTessellated() {
        String cs = "0 0 m 10 20 30 20 40 0 c S\n";
        List<Importer.Line> ls = PdfImport.paths(cs);
        assertEquals(1, ls.size());
        assertEquals(7, ls.get(0).pts.size());           // start + 6 tessellation points
        assertEquals(40 * PdfImport.PT2MM, ls.get(0).pts.get(6)[0], 1e-9);
    }

    @Test public void flateStreamDecoded() throws Exception {
        String cs = "0 0 m 72 0 l 72 72 l h S\n";
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] raw = cs.getBytes("ISO-8859-1");
        Deflater def = new Deflater(); def.setInput(raw); def.finish();
        byte[] comp = new byte[1024]; int n = def.deflate(comp); def.end();
        ByteArrayOutputStream pdf = new ByteArrayOutputStream();
        pdf.write("%PDF-1.4\n1 0 obj\n<< /Length 999 /Filter /FlateDecode >>\nstream\n".getBytes("ISO-8859-1"));
        pdf.write(comp, 0, n);
        pdf.write("\nendstream\nendobj\n%%EOF".getBytes("ISO-8859-1"));
        List<Importer.Line> ls = PdfImport.parse(pdf.toByteArray());
        assertEquals(1, ls.size());
        assertTrue(ls.get(0).closed);
        assertEquals("PDF", ls.get(0).layer);
        assertEquals(4, ls.get(0).pts.size());
    }

    @Test public void emptyOnGarbage() {
        assertTrue(PdfImport.parse("not a pdf".getBytes()).isEmpty());
        assertTrue(PdfImport.paths("BT /F1 12 Tf (hello) Tj ET").isEmpty());
    }
}
