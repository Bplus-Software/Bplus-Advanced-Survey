// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

/** Final-page signature. Product name and URL are LTR and retain their physical edges in RTL. */
final class SurveyReportFooter {
    private static final String APP = "B+ Advanced Survey";
    static final String SITE = "github.com/Bplus-Software/Bplus-Advanced-Survey";
    private static final int BASELINE = 826;
    private static final float LINK_SIZE = 9.5f;
    private SurveyReportFooter() { }

    private static Paint linkPaint() {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        p.setTextSize(LINK_SIZE); p.setColor(0xff285e91); p.setTextAlign(Paint.Align.RIGHT);
        return p;
    }
    static void draw(Canvas page, int width, int margin) {
        Paint name = new Paint(Paint.ANTI_ALIAS_FLAG);
        name.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        name.setTextSize(10); name.setColor(0xff182a3a);
        page.drawText(APP, margin, BASELINE, name);
        page.drawText(SITE, width - margin, BASELINE, linkPaint());
    }
    /** PDF coordinates start at the bottom left. The hit area covers only the printed URL. */
    static String annotation(int width, int height, int margin) {
        int right = width - margin;
        int left = (int)Math.floor(right - linkPaint().measureText(SITE)) - 2;
        int bottom = height - BASELINE - 4, top = height - BASELINE + 12;
        return "<< /Type /Annot /Subtype /Link /Rect [" + left + " " + bottom + " " + (right + 2) + " " + top
                + "] /Border [0 0 0] /A << /S /URI /URI (https://" + SITE + ") >> >>\nendobj\n";
    }
}
