// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Default name offered to Android's create-document picker. The user can still rename it. */
final class SurveyReportName {
    enum Format {
        STATIONS_PDF("bplus-stations", "pdf"), STATIONS_CSV("bplus-stations", "csv"), CUT_FILL_PDF("bplus-cut-fill", "pdf");
        final String prefix, extension;
        Format(String prefix, String extension) { this.prefix = prefix; this.extension = extension; }
    }
    private SurveyReportName() { }

    static String now(Format f) { return at(f, System.currentTimeMillis(), TimeZone.getDefault()); }

    static String at(Format f, long time, TimeZone zone) {
        SimpleDateFormat stamp = new SimpleDateFormat("yyyy-MM-dd-HH-mm", Locale.US);
        stamp.setTimeZone(zone);
        return f.prefix + "-" + stamp.format(new Date(time)) + "." + f.extension;
    }
}
