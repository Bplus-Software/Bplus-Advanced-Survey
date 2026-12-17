package com.bplus.surveynavigator;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class GradeStationsTest {
    private GradeStations grade(String a, String b, String len, String step) { return GradeStations.calculate(new String[]{a,b,len,step}); }
    @Test public void approvedSampleUsesExactEnd() {
        GradeStations g = grade("100.000", "98.740", "105", "25");
        assertEquals(6,g.size); assertEquals("−1.20%",g.grade(false)); assertEquals("Falling",g.direction(false));
        assertEquals(new BigDecimal("-1.260"),g.difference); assertEquals(new BigDecimal("5"),g.lastInterval);
        List<String> z = List.of("100.000","99.700","99.400","99.100","98.800","98.740");
        List<String> s = List.of("0+000","0+025","0+050","0+075","0+100","0+105");
        for (int i = 0; i < z.size(); i++) {
            assertEquals(z.get(i),GradeStations.metres(g.elevation(i),true,false,false)); assertEquals(s.get(i),g.chainage(i,false));
        }
        assertEquals("٠+١٠٥",g.chainage(5,true));
    }
    @Test public void evenAndOverlongSpacingNeverDuplicateTheEnd() {
        GradeStations even = grade("0", "20", "100", "25");
        assertEquals(5,even.size); assertEquals("0+100",even.chainage(4,false)); assertEquals("+20.00%",even.grade(false));
        assertEquals("Rising",even.direction(false)); assertEquals(even.interval,even.lastInterval);
        GradeStations over = grade("-8", "-8", "0.004", "3");
        assertEquals(2,over.size); assertEquals("0+000.004",over.chainage(1,false)); assertEquals("0.00%",over.grade(false));
        assertEquals("Level",over.direction(false)); assertEquals(over.length,over.lastInterval); assertEquals(new BigDecimal("-8"),over.elevation(1));
    }
    @Test public void localizedSignedNumbersAndDecimalChainage() {
        GradeStations g = grade("−١٫٢٥٠", "۰٫۰۰۰", "١٠٠٠٫٧٥", "٥٠٠٫٢٥");
        assertEquals(4,g.size); assertEquals("0+500.25",g.chainage(1,false)); assertEquals("1+000.5",g.chainage(2,false));
        assertEquals("1+000.75",g.chainage(3,false)); assertEquals("+٠٫١٢٪",g.grade(true));
        assertEquals("0+002.745",grade("0","0","2.745","3").chainage(1,false));
        assertEquals("+0.0000000001%",grade("0",".001","999999999","999999999").grade(false));
    }
    @Test public void localizedCsvIsUnicodeAndKeepsNumericCellsPortable() {
        GradeStations g=grade("-2","0","50.5","25");
        String csv = new String(g.csv(true),StandardCharsets.UTF_8);
        assertEquals("\ufeffالمحطة,المنسوب (م)\r\n0+000,-2.000\r\n0+025,-1.010\r\n0+050,-0.020\r\n0+050.5,0.000\r\n",csv);
    }
    @Test public void rejectMalformedDistancesAndTooManyRowsWithoutSilentTruncation() {
        for (String s : new String[]{"", "-", "NaN", "3.14.15", "1,000", "1٬000", "1e4", "0.0001", "1000000000"})
            reject(GradeStations.START,GradeStations.INVALID,()->grade(s,"0","10","1"));
        for(String s : new String[]{"0","-4","−٠٫٠٠٠"}) {
            reject(GradeStations.LENGTH,GradeStations.NON_POSITIVE,()->grade("0","0",s,"3"));
            reject(GradeStations.INTERVAL,GradeStations.NON_POSITIVE,()->grade("0","0","10",s));
        }
        assertEquals(1001,grade("0","0","1000","1").size);
        reject(GradeStations.INTERVAL,GradeStations.TOO_MANY,()->grade("0","0","1000.001","1"));
    }
    private void reject(int field,int reason,Runnable test) {
        try { test.run(); fail(); } catch (GradeStations.InputError e) { assertEquals(field,e.field);assertEquals(reason,e.reason); }
    }
}
