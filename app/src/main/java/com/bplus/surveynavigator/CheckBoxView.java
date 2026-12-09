package com.bplus.surveynavigator;
import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Checkbox drawn on a canvas so the tick is geometrically centred in the box (a text glyph sits off-centre because of font ascent/padding). */
public class CheckBoxView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path tick = new Path();
    private boolean on; private final int fill, stroke, mark; private final float radius, strokePx;
    public CheckBoxView(Context c, int fill, int stroke, int mark, float radiusPx, float strokePx) {
        super(c); this.fill = fill; this.stroke = stroke; this.mark = mark; this.radius = radiusPx; this.strokePx = strokePx;
    }
    public void setChecked(boolean v) { if (on != v) { on = v; invalidate(); } }
    public boolean isChecked() { return on; }
    /** Tick points as fractions of the box; their bounding box is centred on (0.5, 0.5). */
    static final float[] TICK = {0.24f, 0.52f, 0.43f, 0.70f, 0.76f, 0.32f};
    @Override protected void onDraw(Canvas cv) {
        float w = getWidth(), h = getHeight(), s = strokePx / 2f;
        RectF r = new RectF(s, s, w - s, h - s);
        if (on && fill != 0) { p.setStyle(Paint.Style.FILL); p.setColor(fill); cv.drawRoundRect(new RectF(0, 0, w, h), radius, radius, p); }
        else if (!on && stroke != 0) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(strokePx); p.setColor(stroke); cv.drawRoundRect(r, radius, radius, p); }
        if (!on) return;
        float minX = Math.min(TICK[0], Math.min(TICK[2], TICK[4])), maxX = Math.max(TICK[0], Math.max(TICK[2], TICK[4]));
        float minY = Math.min(TICK[1], Math.min(TICK[3], TICK[5])), maxY = Math.max(TICK[1], Math.max(TICK[3], TICK[5]));
        float dx = (0.5f - (minX + maxX) / 2f) * w, dy = (0.5f - (minY + maxY) / 2f) * h;
        tick.reset(); tick.moveTo(TICK[0] * w + dx, TICK[1] * h + dy); tick.lineTo(TICK[2] * w + dx, TICK[3] * h + dy); tick.lineTo(TICK[4] * w + dx, TICK[5] * h + dy);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(2f, w * 0.12f)); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(mark);
        cv.drawPath(tick, p);
    }
}
