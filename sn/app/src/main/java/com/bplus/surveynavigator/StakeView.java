// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Compass ring with an arrow pointing to the target relative to where the phone points. */
public class StakeView extends View {
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG), arrow = new Paint(Paint.ANTI_ALIAS_FLAG), txt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float heading = 0, bearing = 0; private boolean hasTarget = false, arrived = false;
    private int ringColor = 0xFF14532D;

    public StakeView(Context c) {
        super(c);
        ring.setStyle(Paint.Style.STROKE); ring.setStrokeWidth(8);
        txt.setTextAlign(Paint.Align.CENTER); txt.setTextSize(34); txt.setFakeBoldText(true);
    }

    public void setColors(int ringColor, int textColor) { this.ringColor = ringColor; txt.setColor(textColor); invalidate(); }
    public void set(float heading, float bearing, boolean hasTarget, boolean arrived) {
        this.heading = heading; this.bearing = bearing; this.hasTarget = hasTarget; this.arrived = arrived; invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), cx = w / 2, cy = h / 2, r = Math.min(w, h) / 2 - 16;
        ring.setColor(arrived ? 0xFF2F9E44 : ringColor);
        c.drawCircle(cx, cy, r, ring);
        c.save(); c.rotate(-heading, cx, cy);
        c.drawText("N", cx, cy - r + 44, txt);
        c.restore();
        if (!hasTarget) return;
        c.save(); c.rotate(bearing - heading, cx, cy);
        arrow.setColor(arrived ? 0xFF2F9E44 : 0xFFD9480F);
        Path p = new Path();
        float a = r * 0.62f;
        p.moveTo(cx, cy - a); p.lineTo(cx + a * 0.42f, cy + a * 0.55f); p.lineTo(cx, cy + a * 0.28f); p.lineTo(cx - a * 0.42f, cy + a * 0.55f); p.close();
        c.drawPath(p, arrow);
        c.restore();
    }
}
