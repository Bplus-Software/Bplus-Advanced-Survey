// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.View;

/** The button remains fixed; only its red geographic-north needle and gray tail turn. */
final class NorthControl extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path north = new Path(), south = new Path();
    private final int ink, rim;
    private final String n;
    private float orientation;

    NorthControl(Context c, Ui ui) {
        super(c);
        ink=ui.text; rim=ui.dark?0xff536474:0xffd6e2ed; n=ui.t("N","ش");
        setBackground(ui.round(ui.card,23)); setElevation(ui.dp(3)); setFocusable(true);
        setContentDescription(ui.t("Reset map to north up", "إعادة الخريطة إلى اتجاه الشمال"));
        setTag("map-north-reset");
        p.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));
        north.moveTo(0,-11);north.lineTo(5.5f,0);north.lineTo(0,2);north.lineTo(-5.5f,0);north.close();
        south.moveTo(0,11);south.lineTo(5.5f,0);south.lineTo(0,2);south.lineTo(-5.5f,0);south.close();
    }
    void orientation(float angle) { orientation=angle; invalidate(); }
    float orientation() { return orientation; }
    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float diameter=Math.min(getWidth(),getHeight());
        c.save();c.translate(getWidth()/2f,getHeight()/2f);c.scale(diameter/46f,diameter/46f);
        p.setStyle(Paint.Style.STROKE);p.setColor(rim);p.setStrokeWidth(1);c.drawCircle(0,0,22.3f,p);
        p.setStyle(Paint.Style.FILL);p.setColor(ink);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(9);
        c.drawText(n,0,-9,p);
        c.translate(0,4);c.rotate(orientation);
        p.setColor(0xffd1424b);c.drawPath(north,p);p.setColor(0xff7d92a7);c.drawPath(south,p);
        c.restore();
    }
}
