package com.bplus.surveynavigator;
import java.util.*;
import java.util.function.DoubleBinaryOperator;
import org.junit.Test;
import static org.junit.Assert.*;

public class EarthworkTest {
    static List<Earthwork.Point> box(double x,double y,double w,double h,DoubleBinaryOperator z){
        List<Earthwork.Point> p=new ArrayList<>();for(double i:new double[]{x,x+w})for(double j:new double[]{y,y+h})p.add(new Earthwork.Point(i,j,z.applyAsDouble(i,j)));return p;
    }
    private static void failCode(String code,Runnable run){try{run.run();fail(code);}catch(Earthwork.Problem e){assertEquals(e.getMessage(),code,e.code);}}
    @Test public void cadCorePublishedFixturesAndSignSwap(){
        // Mirrors flat and sloping fixtures in B+ CAD Tools SurveyTests.cs; mobile feeds the planes through TINs.
        Earthwork.Result a=Earthwork.compute(box(0,0,20,10,(x,y)->12),box(0,0,20,10,(x,y)->10),1);
        assertEquals(400,a.cut,1e-7);assertEquals(0,a.fill,0);assertEquals(200,a.cutArea(),0);assertEquals(2,a.cut/a.cutArea(),1e-7);
        Earthwork.Result b=Earthwork.compute(box(0,0,10,10,(x,y)->x),box(0,0,10,10,(x,y)->5),.5);
        assertEquals(125,b.cut,1e-7);assertEquals(125,b.fill,1e-7);assertEquals(100,b.area(),0);
        List<Earthwork.Point> existing=box(524180,2373650,40,30,(x,y)->(x-524196)*.1);
        List<Earthwork.Point> proposed=box(524180,2373650,40,30,(x,y)->0);
        Earthwork.Result c=Earthwork.compute(existing,proposed,1),d=Earthwork.compute(proposed,existing,1);
        assertEquals(864,c.cut,1e-7);assertEquals(384,c.fill,1e-7);assertEquals(480,c.cut-c.fill,1e-7);assertEquals(1200,c.area(),0);
        assertEquals(c.cut,d.fill,1e-9);assertEquals(c.fill,d.cut,1e-9);for(int i=0;i<c.diff.length;i++)assertEquals(-c.diff[i],d.diff[i],1e-6);
    }
    @Test public void fixedElevationUsesTinCoverageAndSignedHeights(){
        List<Earthwork.Point> sloped=box(524180,2373650,40,30,(x,y)->8.4+(x-524180)*.1);
        Earthwork.Result a=Earthwork.compute(sloped,null,List.of(),10d,1), b=Earthwork.compute(List.of(),10d,sloped,null,1);
        assertEquals(864,a.cut,1e-7);assertEquals(384,a.fill,1e-7);assertEquals(1200,a.area(),0);
        assertEquals(a.cut,b.fill,1e-9);assertEquals(a.fill,b.cut,1e-9);
        List<Earthwork.Point> tri=List.of(new Earthwork.Point(0,0,-2),new Earthwork.Point(10,0,-2),new Earthwork.Point(0,10,-2));
        Earthwork.Result eq=Earthwork.compute(tri,null,List.of(),-2d,1);
        assertEquals(55,eq.area(),0);assertEquals(0,eq.cut,0);assertEquals(0,eq.fill,0);assertTrue(Float.isNaN(eq.diff[99]));
        assertEquals(110,Earthwork.compute(tri,null,List.of(),0d,1).fill,1e-7);
        failCode("footprint",()->Earthwork.compute(List.of(),10d,List.of(),10d,1));
        failCode("footprint",()->Earthwork.compute(List.of(),10d,List.of(),11d,1));
        failCode("level",()->Earthwork.compute(sloped,null,List.of(),Double.NaN,1));
        assertEquals(0,EarthworkInputs.level("٠").level,0);
        assertEquals(-12.5,EarthworkInputs.level("−١٢٫٥").level,0);
        assertEquals(.5,EarthworkInputs.level(".5").level,0);
        for(String bad:new String[]{"","-","NaN","∞","3.1.2","1٬200","1,200"}) failCode("level",()->EarthworkInputs.level(bad));
    }

    @Test public void zeroMissingBadPointsAndCoverage(){
        List<Earthwork.Point> a=box(0,0,10,10,(x,y)->0);a.add(new Earthwork.Point(12,20,Double.NaN));
        assertEquals(100,Earthwork.compute(a,a,1).used);assertEquals(0,Earthwork.compute(a,a,1).cut,0);assertEquals(0,Earthwork.compute(a,a,1).fill,0);
        assertEquals(50,Earthwork.compute(a,box(5,0,10,10,(x,y)->1),1).fill,0);
        failCode("overlap",()->Earthwork.compute(a,box(10,0,10,10,(x,y)->1),1));
        List<Earthwork.Point> b=List.of(new Earthwork.Point(0,0,1),new Earthwork.Point(10,0,1),new Earthwork.Point(0,10,1));
        Earthwork.Result r=Earthwork.compute(b,a,1);assertEquals(55,r.used);assertTrue(Float.isNaN(r.diff[99]));
        failCode("coverage",()->Earthwork.compute(b,List.of(new Earthwork.Point(10,10,0),new Earthwork.Point(10,1,0),new Earthwork.Point(1,10,0)),1));
        failCode("points",()->Earthwork.compute(List.of(new Earthwork.Point(0,0,1),new Earthwork.Point(1,0,1),new Earthwork.Point(2,0,1)),a,1));
        a.add(new Earthwork.Point(0,0,4));failCode("duplicate",()->Earthwork.compute(a,b,1));
    }
    @Test public void csvTxtMappingUnitsAndFileValidation(){
        PointsImport p=EarthworkInputs.parse("\uFEFFpoint,code,N,E,Z\n1,\"A,B\",0,0,0\n2,X,30,0,10\n3,Y,0,30,7\n4,,30,30,\n5,Z,30,4,NaN\n6,,bad,4,7\n",",");
        EarthworkInputs.Selection s=EarthworkInputs.file(p,true,false);
        assertEquals(6,s.total);assertEquals(3,s.points.size());assertEquals(2,s.missing);assertEquals(1,s.skipped);assertEquals(0,s.points.get(0).z,0);
        assertEquals(9.144,s.points.get(1).y,1e-10);assertEquals(10,s.points.get(1).z,1e-10);
        EarthworkInputs.Selection v=EarthworkInputs.file(p,false,true);assertEquals(30,v.points.get(1).y,0);assertEquals(3.048,v.points.get(1).z,1e-10);
        PointsImport txt=EarthworkInputs.parse("0 0 3\n20 0 7\n0 20 9"," ");assertEquals(3,EarthworkInputs.file(txt,false,false).points.size());
        p.roles[1]=PointsImport.HEIGHT;failCode("mapping",()->EarthworkInputs.file(p,false,false));
        failCode("file",()->EarthworkInputs.parse("12,\"bad,12",","));
    }
    @Test public void projectRangeIsInclusiveAndExactCode(){
        Store.SPoint p=new Store.SPoint();p.crs="UTM:38";p.name="١٠٠٠";p.hasZ=true;p.z=0;p.code="CUT";
        assertTrue(EarthworkInputs.range("١", "١٠٠٠").has(p));assertTrue(EarthworkInputs.range("1000","2000").has(p));assertFalse(EarthworkInputs.range("1","999").has(p));
        assertFalse(EarthworkInputs.code("CU").has(p));assertTrue(EarthworkInputs.code("CUT").has(p));
        assertEquals(1,EarthworkInputs.project(List.of(p),EarthworkInputs.code("CUT"),"UTM:38").points.size());
        assertTrue(EarthworkInputs.project(List.of(p),EarthworkInputs.code("CUT"),"UTM:37").crsConflict);
        p.hasZ=false;assertEquals(1,EarthworkInputs.project(List.of(p),EarthworkInputs.code("CUT"),"UTM:38").missing);
        failCode("range",()->EarthworkInputs.range("2000","1000"));
        failCode("range",()->EarthworkInputs.range("9223372036854775808","9223372036854775808"));
        EarthworkInputs.Selection a=new EarthworkInputs.Selection(),b=new EarthworkInputs.Selection();a.refs.add("A");b.refs.add("B");failCode("reference",()->EarthworkInputs.sameReference(a,b));
    }
    @Test(timeout=12000) public void thousandsOfPointsAndCellCap(){
        List<Earthwork.Point> a=new ArrayList<>(),b=new ArrayList<>();
        for(int i=0;i<100;i++)for(int j=0;j<80;j++){double x=i*8.2,y=j*8.5;a.add(new Earthwork.Point(x,y,10+x*.01));b.add(new Earthwork.Point(x,y,9+x*.01));}
        long t=System.nanoTime();Earthwork.Result r=Earthwork.compute(a,b,.4);
        assertTrue(r.nx*r.ny<=Earthwork.MAX_CELLS);assertTrue(r.cell>.4);
        assertEquals(r.area(),r.cut,1e-4);assertEquals(0,r.fill,0);assertTrue(r.used>100000);
        System.out.printf(Locale.ROOT,"Earthwork desktop JVM: 8000 + 8000 points, %,d samples, %.3fs%n",r.used,(System.nanoTime()-t)*1e-9);
    }
}
