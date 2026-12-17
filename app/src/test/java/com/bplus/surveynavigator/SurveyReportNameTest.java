package com.bplus.surveynavigator;

import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.TimeZone;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class SurveyReportNameTest {
    @Test public void exactNameInRiyadhAndLocalDateRollover() throws Exception {
        SimpleDateFormat parser = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US);
        long example=parser.parse("2026-12-17 13:25:12 +0000").getTime();
        TimeZone local = TimeZone.getTimeZone("Asia/Riyadh");
        assertEquals("bplus-stations-2026-12-17-16-25.pdf", SurveyReportName.at(SurveyReportName.Format.STATIONS_PDF,example,local));
        assertEquals("bplus-stations-2026-12-17-16-25.csv", SurveyReportName.at(SurveyReportName.Format.STATIONS_CSV,example,local));
        long rollover=parser.parse("2026-12-17 21:04:12 +0000").getTime();
        assertEquals("bplus-cut-fill-2026-12-18-00-04.pdf", SurveyReportName.at(SurveyReportName.Format.CUT_FILL_PDF,rollover,local));
        assertEquals("bplus-cut-fill-2026-12-17-21-04.pdf", SurveyReportName.at(SurveyReportName.Format.CUT_FILL_PDF,rollover,TimeZone.getTimeZone("UTC")));
    }
    @Test public void exactNameIsAsciiEvenWhenThePhoneLocaleIsArabic() {
        Locale original=Locale.getDefault();
        try { Locale.setDefault(new Locale("ar","SA"));
            assertEquals("bplus-cut-fill-1970-01-01-03-00.pdf",SurveyReportName.at(SurveyReportName.Format.CUT_FILL_PDF,0,TimeZone.getTimeZone("Asia/Riyadh")));
        } finally { Locale.setDefault(original); }
    }
    static void assertActualTitle(String title,SurveyReportName.Format format,long clicked,long opened) {
        assertTrue("Unexpected suggested filename: "+title,title!=null&&title.matches(format.prefix+"-[0-9]{4}(?:-[0-9]{2}){4}\\."+format.extension));
        TimeZone zone=TimeZone.getDefault();boolean found=false;
        for(long m=clicked/60000;m<=opened/60000;m++) if(title.equals(SurveyReportName.at(format,m*60000,zone)))found=true;
        assertTrue("Suggested filename does not match the device-local minute at export: "+title,found);
    }
}
