package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import org.junit.Test;

public class PointsImportTest {
    @Test public void commaWithHeaderAndMapping() {
        String t = "Name,N,E,Code\nP1,2734102.4,672310.8,MH\nP2,2734110.9,672318.2,CB\nbad,x,y,z\n";
        assertEquals(",", PointsImport.detectDelimiter(t));
        PointsImport p = PointsImport.parse(t, ",");
        assertTrue(p.header);
        assertEquals(4, p.cols);
        assertEquals(PointsImport.NORTH, p.roles[1]);
        assertEquals(PointsImport.EAST, p.roles[2]);
        assertEquals(PointsImport.CODE, p.roles[3]);
        PointsImport.Result r = p.build(1);
        assertEquals(2, r.points.size());
        assertEquals(1, r.skipped);
        assertEquals(672310.8, r.points.get(0).e, 1e-9);
        assertEquals(2734102.4, r.points.get(0).n, 1e-9);
        assertEquals("P2", r.points.get(1).name);
        assertEquals("MH", r.points.get(0).code); assertEquals("CB", r.points.get(1).code);
    }
    @Test public void noHeaderTrailingTextColumnDefaultsToCode() {
        PointsImport p = PointsImport.parse("P1,2734102.4,672310.8,95.1,FEN\nP2,2734110.9,672318.2,96.0,CB\n", ",");
        assertFalse(p.header);
        assertEquals(PointsImport.CODE, p.roles[4]);
        PointsImport.Result r = p.build(1);
        assertEquals("FEN", r.points.get(0).code); assertEquals("CB", r.points.get(1).code);
        // a trailing NUMERIC column is not a code (could be another measurement)
        PointsImport q = PointsImport.parse("P1,2734102.4,672310.8,95.1,7\nP2,2734110.9,672318.2,96.0,8\n", ",");
        assertEquals(PointsImport.IGNORE, q.roles[4]);
        // four columns stay exactly as before: no code guessed
        PointsImport f = PointsImport.parse("P1,2734102.4,672310.8,95.1\n", ",");
        assertEquals(4, f.roles.length); for (int role : f.roles) assertTrue(role != PointsImport.CODE);
    }
    @Test public void spacesTabsSemicolons() {
        assertEquals("\t", PointsImport.detectDelimiter("a\t1\t2\nb\t3\t4"));
        assertEquals(";", PointsImport.detectDelimiter("a;1;2\nb;3;4"));
        assertEquals(" ", PointsImport.detectDelimiter("a 1 2\nb 3 4"));
        PointsImport p = PointsImport.parse("A 10 20 5\nB 11 21 6", " ");
        assertFalse(p.header);
        assertEquals(PointsImport.NAME, p.roles[0]);
        PointsImport.Result r = p.build(1);
        assertEquals(2, r.points.size());
        assertEquals(10, r.points.get(0).e, 0); assertEquals(20, r.points.get(0).n, 0); assertEquals(5, r.points.get(0).z, 0);
    }
    @Test public void feetAreConvertedOnlyWhenAsked() {
        PointsImport p = PointsImport.parse("1,100,200", ",");
        assertEquals(100, p.build(1).points.get(0).e, 0);
        assertEquals(30.48, p.build(PointsImport.FOOT).points.get(0).e, 1e-9);
    }
    @Test public void changeColumns() {
        PointsImport p = PointsImport.parse("P1,5,6", ",");
        p.roles = new int[]{PointsImport.NAME, PointsImport.NORTH, PointsImport.EAST};
        PointsImport.Result r = p.build(1);
        assertEquals(6, r.points.get(0).e, 0); assertEquals(5, r.points.get(0).n, 0);
        p.roles = new int[]{PointsImport.NAME, PointsImport.IGNORE, PointsImport.EAST};
        assertEquals(0, p.build(1).points.size());
    }
}
