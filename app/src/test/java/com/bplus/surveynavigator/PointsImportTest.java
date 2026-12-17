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
    @Test public void arabicNamedColumnsPreserveNamesAndCodesAsText() {
        String file = "\uFEFFرَقْمُ النُّقطة,شرقي,شمالي,منسوب,كود\r\n101,535640.123,2370620.456,0,007\r\n204,535650.321,2370630.654,,ردم\r\n301,535655.213,2370640.765,11.42,\r\n";
        PointsImport p = PointsImport.parse(file, PointsImport.detectDelimiter(file));
        assertTrue(p.header); assertArrayEquals(new int[]{1,2,3,4,5},p.roles);
        PointsImport.Result r = p.build(1);
        assertEquals(3, r.points.size()); assertEquals(0,r.skipped);
        assertEquals("101",r.points.get(0).name); assertEquals("007",r.points.get(0).code);
        assertEquals("204",r.points.get(1).name); assertEquals("ردم",r.points.get(1).code);
        assertEquals("",r.points.get(2).code);
        assertTrue(r.points.get(0).hz); assertFalse(r.points.get(1).hz);
    }
    @Test public void mixedHeadersKeepUnknownColumnsIgnoredAndRespectOrder() {
        PointsImport p = PointsImport.parse("Point No.;N;شرقي;quality;Z;كود\n130;2370500;535700;5;2;FG\n", ";");
        assertArrayEquals(new int[]{1,3,2,0,4,5},p.roles);
        Importer.Pt pt=p.build(1).points.get(0);
        assertEquals("130",pt.name); assertEquals(535700,pt.e,0); assertEquals(2370500,pt.n,0); assertEquals("FG",pt.code);
    }
    @Test public void englishPointNumberAndCodeHeadersPreserveLiteralCodes() {
        String data = "\n102,535640.123,2370620.456,98.233,007\n104,535650.321,2370630.654,97.720,\"BM,2\"\n";
        for (String name : new String[]{"Name", "Point", "Point Number", "Point No.", "Point #", "Point_Name", "Point ID", "Pt No.", "Number", "P"}) {
            for (String code : new String[]{"Code", "Point Code"}) {
                String file = name + ",E,N,Height," + code + data;
                PointsImport p = PointsImport.parse(file, PointsImport.detectDelimiter(file));
                assertTrue(file,p.header);
                assertArrayEquals(file,new int[]{1,2,3,4,5},p.roles);
                PointsImport.Result r=p.build(1);
                assertEquals(2,r.points.size());assertEquals(0,r.skipped);
                assertEquals("102",r.points.get(0).name);assertEquals("007",r.points.get(0).code);
                assertEquals("104",r.points.get(1).name);assertEquals("BM,2",r.points.get(1).code);
            }
        }
    }

    @Test public void quotedAndEmptyCellsDoNotShiftColumns() {
        String file = "رقم\tE\tN\tHeight\tكود\n101\t535620\t2370600\t98.2\t\"BM,2; east\"\n205\t535625\t2370610\t\t\"Wall \"\"A\"\"\"\n306\t535640\t2370642\t97.6\t";
        assertEquals("\t", PointsImport.detectDelimiter(file));
        PointsImport p=PointsImport.parse(file,"\t"); PointsImport.Result r=p.build(1);
        assertEquals(5,p.cols); assertEquals(5,p.rows.get(3).length);
        assertEquals("BM,2; east",r.points.get(0).code); assertEquals("Wall \"A\"",r.points.get(1).code);
        assertFalse(r.points.get(1).hz); assertEquals("",r.points.get(2).code);
        assertEquals("FG,2",PointsImport.parse("رقم,E,N,Height,كود\n41,535620,2370600,94,\"FG,2\"\n",",").build(1).points.get(0).code);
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
