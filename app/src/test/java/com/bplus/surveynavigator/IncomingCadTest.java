package com.bplus.surveynavigator;

import java.io.*;
import java.nio.charset.StandardCharsets;
import org.junit.Test;
import static org.junit.Assert.*;

public class IncomingCadTest {
    static final String ASCII="  0\r\nSECTION\r\n  2\r\nENTITIES\r\n  0\r\nLINE\r\n  8\r\nLINEWORK\r\n 10\r\n500000\r\n 20\r\n2700000\r\n 11\r\n500020\r\n 21\r\n2700020\r\n  0\r\nENDSEC\r\n  0\r\nEOF\r\n";
    static byte[] bytes(String text) { return text.getBytes(StandardCharsets.UTF_8); }
    static byte[] sampleDwg() throws IOException {
        try (InputStream in=IncomingCadTest.class.getResourceAsStream("/fixtures/incoming-cad-curves.dwg")) {
            if (in == null) throw new FileNotFoundException("Missing synthetic DWG fixture");
            return in.readAllBytes();
        }
    }
    @Test public void acceptsCadByContentWithNoFilename() throws Exception {
        assertEquals(IncomingCad.Kind.DWG, IncomingCad.sniff(sampleDwg()));
        assertEquals(IncomingCad.Kind.ASCII_DXF, IncomingCad.sniff(bytes("\uFEFF999\r\nComment\r\n"+ASCII)));
        assertEquals(IncomingCad.Kind.BINARY_DXF, IncomingCad.sniff(bytes("AutoCAD Binary DXF\r\n\u001a\u0000")));
        assertFalse(PointsImport.nothingToImport(Importer.parseDxf(IncomingCad.removeBom("\uFEFF"+ASCII))));
    }
    @Test public void unrelatedGenericContentCannotBecomeADrawing() throws Exception {
        for (String x:new String[]{"", "1,2,3", "%PDF-1.5", "AC10xy\u0000", "AC1015 text", "0\nSECTION", "PK\u0003\u0004"})
            assertEquals(x,IncomingCad.Kind.NONE,IncomingCad.sniff(bytes(x)));
        ByteArrayInputStream longFile=new ByteArrayInputStream(new byte[100_000]);
        assertEquals(IncomingCad.Kind.NONE,IncomingCad.sniff(longFile));
        assertEquals(100_000-8192,longFile.available());
    }
    @Test public void existingExplicitTypesAndNamedNonCadRoutesStaySeparate() {
        assertTrue(IncomingCad.generic(null,"application/octet-stream"));
        assertFalse(IncomingCad.generic("image/vnd.dwg","application/octet-stream"));
        assertFalse(IncomingCad.generic("application/zip",null));
        for(String path:new String[]{"/document/survey.CSV","/a.kmz","/b.TXT","/c.KML"}) assertTrue(IncomingCad.existingNonCadPath(path));
        for(String path:new String[]{"/document/42","/a.dxf","/b.Dwg","/fake.txt.bak"}) assertFalse(IncomingCad.existingNonCadPath(path));
    }
}
