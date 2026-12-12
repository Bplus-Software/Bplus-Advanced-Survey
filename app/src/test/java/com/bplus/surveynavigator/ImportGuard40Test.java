// GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;
import org.junit.Test;
import static org.junit.Assert.*;

public class ImportGuard40Test {
    @Test public void nonfiniteCsvValuesCannotEnterStore() {
        Importer.Result a=Importer.parseCsv("name,e,n,z\nG,553000,2734000,0\nBAD,NaN,2734001,2\nG2,553002,2734002,Infinity\n");
        assertEquals(2,a.points.size()); assertTrue(a.points.get(0).hz); assertEquals(0,a.points.get(0).z,0); assertFalse(a.points.get(1).hz);
    }
    @Test public void incompleteDxfVertexIsSkipped() {
        Importer.Result a=Importer.parseDxf("0\nSECTION\n2\nENTITIES\n0\nPOLYLINE\n8\nSURVEY\n70\n0\n0\nVERTEX\n10\n0\n20\n0\n0\nVERTEX\n10\n1\n0\nVERTEX\n10\n2\n20\n3\n0\nSEQEND\n0\nENDSEC\n0\nEOF\n");
        assertEquals(1,a.lines.size()); assertEquals(2,a.lines.get(0).pts.size()); assertArrayEquals(new double[]{2,3},a.lines.get(0).pts.get(1),0);
    }
}
