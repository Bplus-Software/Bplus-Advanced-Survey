// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** How survey points are drawn on the map (approved mockup Dec 10): circle (today's look, default) or the
    transparent survey strokes plus / x / circle+plus / circle+x. Stroke markers draw with a faint dark shadow
    under a bright high-contrast stroke - no white edge, no fill, the map shows through (his choice Dec 10). */
public final class PtMarker {
    private PtMarker() {}
    public static final String[] SHAPES = {"circle", "plus", "x", "circleplus", "circlex"};
    public static final int NORMAL_GREEN = 0xFF2ECC71;   // brighter high-contrast marker green (approved Dec 10)

    public static String shape(SharedPreferences p) { return p.getString("ptShape", "circle"); }
    public static int size(SharedPreferences p) { return p.getInt("ptSize", 1); }   // 0 small, 1 normal (current look), 2 large
    public static boolean autoColor(SharedPreferences p) { return p.getBoolean("ptColorAuto", true); }
    public static int color(SharedPreferences p) { return p.getInt("ptColor", NORMAL_GREEN); }
    /** Auto = white on a dark drawing background, black on a light one - contrast with the canvas
        (Basem, Dec 10: "Auto افتراضي ابيض اسود حسب اللوحه"; supersedes the greens Auto in the first mockup). */
    public static int resolve(SharedPreferences p, boolean darkBg) { return autoColor(p) ? (darkBg ? 0xFFFFFFFF : 0xFF000000) : color(p); }
    public static float radius(int size) { return size == 0 ? 10 : size == 2 ? 16 : 13; }

    /** One marker. fill/stroke/shadow are reused paints owned by the caller (no per-frame allocation). */
    public static void draw(Canvas c, Paint fill, Paint stroke, Paint shadow, String shape, int size, float x, float y, int color, boolean big) {
        float r = radius(size);
        if ("circle".equals(shape)) {   // today's look: white ring + filled centre (unchanged default)
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(0xFFFFFFFF); c.drawCircle(x, y, big ? r + 4 : r, fill);
            fill.setColor(color); c.drawCircle(x, y, (big ? r * 0.69f + 3 : r * 0.69f), fill);
            return;
        }
        float w = size == 0 ? 3 : size == 2 ? 5 : 4;
        if (big) r += 2;
        shadow.setStyle(Paint.Style.STROKE); shadow.setStrokeWidth(w + 3); shadow.setColor(0x59000000);   // ~35% black
        stroke.setStyle(Paint.Style.STROKE); stroke.setStrokeWidth(w); stroke.setColor(color);
        strokes(c, shadow, shape, x, y, r);
        strokes(c, stroke, shape, x, y, r);
    }

    private static void strokes(Canvas c, Paint p, String shape, float x, float y, float r) {
        // Only the paired markers change: longer arms through a smaller, unfilled ring.
        boolean paired = "circleplus".equals(shape) || "circlex".equals(shape);
        float arm = paired ? 1.24f * r : r;
        if (shape.contains("plus")) { c.drawLine(x - arm, y, x + arm, y, p); c.drawLine(x, y - arm, x, y + arm, p); }
        if (shape.contains("x")) { float s = arm * 0.72f; c.drawLine(x - s, y - s, x + s, y + s, p); c.drawLine(x - s, y + s, x + s, y - s, p); }
        if (shape.startsWith("circle")) c.drawCircle(x, y, paired ? 0.58f * r : r, p);
    }

    /** Settings glyph/preview tile: draws one marker centred in itself. */
    public static class Glyph extends View {
        private final String shape; private final int size;
        private final Paint f = new Paint(Paint.ANTI_ALIAS_FLAG), s = new Paint(Paint.ANTI_ALIAS_FLAG), sh = new Paint(Paint.ANTI_ALIAS_FLAG);
        public Glyph(Context c, String shape, int size) { super(c); this.shape = shape; this.size = size; }
        static float glyphScale(int viewHpx, int size) { return viewHpx == 0 ? 1f : (viewHpx * 0.31f) / radius(size); }
        @Override protected void onDraw(Canvas cv) {
            int color = "circle".equals(shape) ? 0xFF14532D : NORMAL_GREEN;
            float k = glyphScale(getHeight(), size);   // fill the chip: map markers use raw px, a preview glyph must scale with its view (device feedback Dec 10: glyphs tiny and unclear)
            cv.save(); cv.scale(k, k, getWidth() / 2f, getHeight() / 2f);
            PtMarker.draw(cv, f, s, sh, shape, size, getWidth() / 2f, getHeight() / 2f, color, false);
            cv.restore();
        }
    }
}
