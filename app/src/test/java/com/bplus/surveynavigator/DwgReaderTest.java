package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import org.junit.Test;

public class DwgReaderTest {
    @Test public void parsesNativeText() {
        String t = "V\t40\nP\tPTS\t256\t0\t535710.500000\t2369896.250000\t95.100000\nL\tA\t5\t0\t1.0\t2.0\t3.0\t4.0\nW\tB\t1\t0\t1\t3\t0\t0\t10\t0\t10\t10\nW\tB\t0\t0\t0\t1\t5\t5\nbad\tx\n";
        DwgReader.Out o = DwgReader.parse(t);
        assertEquals(40, o.version);
        assertEquals(1, o.pointCount); assertEquals(535710.5, o.r.points.get(0).e, 1e-9); assertEquals(95.1, o.r.points.get(0).z, 1e-9);
        assertEquals(2, o.lineCount); assertTrue(o.r.lines.get(1).closed); assertEquals(3, o.r.lines.get(1).pts.size());
        assertEquals(5, o.r.lines.get(0).color); assertEquals(1, o.r.lines.get(1).color);
        assertEquals(1, o.r.skipped);
    }
    @Test public void skippedObjectsLine() { assertEquals(7, DwgReader.parse("V\t40\nS\t7\n").skippedObjects); }
    @Test public void errorLine() { assertEquals(2048, DwgReader.parse("E\t2048\n").error); }

    @Test public void textNamesPoints() {
        String t = "V\t25\nP\tPTS\t256\t0\t100.0\t200.0\t5\nP\tPTS\t256\t0\t110.0\t200.0\t6\nP\tPTS\t256\t0\t500.0\t500.0\t7\nT\tNAMES\t0\t0\t100.3\t200.2\t0.5\tA1\nT\tOTHER\t0\t0\t110.1\t200.0\t0.5\tB2\nT\tPTS\t0\t0\t110.2\t200.0\t0.5\tfar-second\nT\tNAMES\t0\t0\t300\t300\t0.5\tlonely\n";
        DwgReader.Out o = DwgReader.parse(t);
        assertEquals("A1", o.r.points.get(0).name);
        assertEquals("far-second", o.r.points.get(1).name);   // same layer text wins over a nearer text on another layer
        assertEquals("3", o.r.points.get(2).name);            // nothing within radius -> numeric fallback, no invented prefix (approved Dec 10)
        assertEquals(2, o.namedCount);
        assertEquals(2, o.r.texts.size());                    // B2 and lonely stay as drawing texts
    }
    @Test public void oneTextNamesOnlyOnePoint() {
        DwgReader.Out o = DwgReader.parse("P\tL\t256\t0\t1000\t0\t0\nP\tL\t256\t0\t1000.5\t0\t0\nT\tL\t0\t0\t1000.4\t0\t0.5\tX\n");
        assertEquals("1", o.r.points.get(0).name); assertEquals("X", o.r.points.get(1).name);   // projected coords: small ones trip the lon/lat radius heuristic
    }
    @Test public void curvedVerticesMaintainZAndCloseWithTheLastBulge() {
        var lines = DwgReader.parse("WB\tCURVE\t1\t0\t1\t4\t28.5\t0\t0\t-1\t20\t0\t0\t20\t10\t0\t0\t10\t1\n").r.lines;
        assertEquals(1,lines.size());var l=lines.get(0);
        assertTrue(l.closed);assertEquals("CURVE",l.layer);assertEquals(1,l.color);
        assertArrayEquals(new double[]{0,0,28.5},l.pts.get(0),0);
        assertTrue(l.pts.stream().allMatch(a->a.length==3&&a[2]==28.5));
        assertEquals(10,l.pts.stream().filter(a->a[0]>5).mapToDouble(a->a[1]).max().orElseThrow(),.01);
        assertEquals(-5,l.pts.stream().mapToDouble(a->a[0]).min().orElseThrow(),.01);
        assertEquals(1,l.pts.stream().filter(a->a[0]==0&&a[1]==0).count());
    }

    @Test public void ignoresOpenLastBulgeAndKeepsPositiveAndNegativeSweeps() {
        DwgReader.Out out=DwgReader.parse("WB\tLEFT\t7\t0\t0\t2\t0\t0\t0\t1.01\t20\t0\t1\n"
                +"WB\tRIGHT\t7\t0\t0\t2\t0\t0\t0\t-1\t20\t0\t1\n");
        assertEquals(2,out.lineCount);
        for(var l:out.r.lines){assertFalse(l.closed);assertArrayEquals(new double[]{0,0},l.pts.get(0),0);assertArrayEquals(new double[]{20,0},l.pts.get(l.pts.size()-1),0);}
        assertEquals(-10.1,out.r.lines.get(0).pts.stream().mapToDouble(a->a[1]).min().orElseThrow(),.01);
        assertEquals(10,out.r.lines.get(1).pts.stream().mapToDouble(a->a[1]).max().orElseThrow(),.01);
        assertEquals(1,DwgReader.parse("WB\tBAD\t7\t0\t0\t2\t0\t0\t0\tNaN\t20\t0\t0\n").r.skipped);
    }
}
