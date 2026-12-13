package com.bplus.surveynavigator;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class MockRouteTest {
    private static MockRoute.Point p(double a,double b){return new MockRoute.Point(a,b);}
    @Test public void fixedNeverMovesAndTimesOut(){
        MockRoute r=MockRoute.fixed(p(24.5,46.2));assertEquals(r.first(),r.at(0).point());assertEquals(r.first(),r.at(600_000).point());
        assertEquals(900_000,r.stopMs);assertFalse(r.completes(r.stopMs));
    }
    @Test public void movingUsesOrderedSegmentsAndSpeed(){
        MockRoute.Point a=p(0,0),b=p(0,.001),c=p(.001,.001);
        MockRoute r=MockRoute.moving(Arrays.asList(a,b,c),36);
        assertEquals(a,r.at(0).point());assertEquals(1,r.at(8_000).segment());assertEquals(80,r.at(8_000).metres(),1e-8);
        assertEquals(0,r.at(8_000).point().lat(),1e-7); assertEquals(2,r.at(12_000).segment());
        assertEquals(.001,r.at(12_000).point().lon(),1e-7); assertTrue(r.at(12_000).point().lat()>0);
        assertEquals(c,r.at(r.tripMs).point());assertEquals(c,r.at(r.tripMs+1000).point());
        assertFalse(r.completes(r.tripMs-1));assertTrue(r.completes(r.tripMs));
    }
    @Test public void timeoutWinsOverLongRoute(){
        MockRoute r=MockRoute.moving(Arrays.asList(p(0,0),p(0,1)),1);
        assertEquals(900_000,r.stopMs); assertFalse(r.completes(r.stopMs));assertEquals(250,r.at(r.stopMs).metres(),1e-9);
    }
    @Test public void pointListIsSnapshotted(){
        List<MockRoute.Point> v=new ArrayList<>(Arrays.asList(p(0,0),p(0,1)));MockRoute r=MockRoute.moving(v,60);v.clear();assertEquals(1,r.segments());
    }
    @Test public void datelineUsesShortArc(){
        MockRoute r=MockRoute.moving(Arrays.asList(p(0,179.999),p(0,-179.999)),36);
        assertEquals(222.4,r.metres,1);assertEquals(180,Math.abs(r.at(r.tripMs/2).point().lon()),1e-5);
    }
    @Test public void invalidInputsFailClosed(){
        List<MockRoute.Point> good=Arrays.asList(p(0,0),p(0,1));
        assertThrows(IllegalArgumentException.class,()->MockRoute.moving(good,Double.NaN));
        assertThrows(IllegalArgumentException.class,()->MockRoute.moving(good,0));
        assertThrows(IllegalArgumentException.class,()->MockRoute.moving(good,301));
        assertThrows(IllegalArgumentException.class,()->MockRoute.moving(Arrays.asList(p(0,0),p(0,0)),1));
        assertThrows(IllegalArgumentException.class,()->p(Double.NaN,1));
        assertThrows(IllegalArgumentException.class,()->p(0,181));
    }
}
