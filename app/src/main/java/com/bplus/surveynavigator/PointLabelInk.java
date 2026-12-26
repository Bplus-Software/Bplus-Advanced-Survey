// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;
import android.graphics.*;
final class PointLabelInk {
    static void paints(Paint text,Paint halo){
        text.setTextSize(30);text.setColor(Color.BLACK);text.setFakeBoldText(true);
        halo.setStyle(Paint.Style.STROKE);halo.setStrokeWidth(7);halo.setColor(Color.WHITE);halo.setTextSize(30);halo.setFakeBoldText(true);
    }
    static void pill(Canvas c,RectF r,Paint fill,Paint border){
        fill.setColor(Color.WHITE);c.drawRoundRect(r,14,14,fill);
        border.setStyle(Paint.Style.STROKE);border.setStrokeWidth(2);border.setColor(0xFF9AA4AE);c.drawRoundRect(r,14,14,border);
    }
}
