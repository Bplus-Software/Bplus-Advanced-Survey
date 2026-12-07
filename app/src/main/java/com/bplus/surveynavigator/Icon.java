package com.bplus.surveynavigator;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import androidx.core.graphics.PathParser;
import java.util.HashMap;
import java.util.Map;

/** Flat line icons (24x24 grid) drawn from path data, so each icon shows its function and follows the theme color. */
public final class Icon extends View {
    private static final Map<String, String> P = new HashMap<>();
    private static String c(double x, double y, double r) { return "M" + (x - r) + " " + y + " a" + r + " " + r + " 0 1 0 " + (2 * r) + " 0 a" + r + " " + r + " 0 1 0 " + (-2 * r) + " 0 "; }
    static {
        P.put("map", "M9 4 L3 6 L3 20 L9 18 L15 20 L21 18 L21 4 L15 6 Z M9 4 L9 18 M15 6 L15 20");
        P.put("list", "M8 6H21 M8 12H21 M8 18H21 M3 6H3.01 M3 12H3.01 M3 18H3.01");
        P.put("nav", "M12 2 L19 21 L12 17 L5 21 Z");
        P.put("set", "M4 6H13 M17 6H20 M4 12H7 M11 12H20 M4 18H15 M19 18H20 " + c(15, 6, 2) + c(9, 12, 2) + c(17, 18, 2));
        P.put("layers", "M12 3 L2 8 L12 13 L22 8 Z M2 13 L12 18 L22 13");
        P.put("loc", c(12, 12, 3) + c(12, 12, 8) + "M12 1V4 M12 20V23 M1 12H4 M20 12H23");
        P.put("plus", "M12 5V19 M5 12H19");
        P.put("imp", "M14 3H6 a2 2 0 0 0 -2 2 V19 a2 2 0 0 0 2 2 H18 a2 2 0 0 0 2 -2 V9 Z M14 3 V9 H20 M12 12 V18 M9 15 L12 18 L15 15");
        P.put("save", "M12 16V4 M7 9 L12 4 L17 9 M4 16V20H20V16");
        P.put("chev", "M6 9 L12 15 L18 9");
        P.put("up", "M6 15 L12 9 L18 15");
        P.put("prev", "M15 6 L9 12 L15 18");
        P.put("next", "M9 6 L15 12 L9 18");
        P.put("search", c(11, 11, 7) + "M21 21 L17 17");
        P.put("pin", "M12 21 C12 21 19 15 19 9 A7 7 0 0 0 5 9 C5 15 12 21 12 21 Z " + c(12, 9, 2.5));
        P.put("globe", c(12, 12, 9) + "M3 12H21 M12 3 C15 6 15 18 12 21 M12 3 C9 6 9 18 12 21");
        P.put("lang", "M4 5H13 M8.5 3V5 M6 5 C7 9 10 12 13 13 M11 5 C10 9 7 12 3 14 M14 21 L18 12 L22 21 M15.5 18H20.5");
        P.put("moon", "M20 14 A8 8 0 1 1 10 4 A6.5 6.5 0 0 0 20 14 Z");
        P.put("ruler", "M3 17 L17 3 L21 7 L7 21 Z M7 13 L9 15 M10 10 L12 12 M13 7 L15 9");
        P.put("info", c(12, 12, 9) + "M12 11V17 M12 7H12.01");
        P.put("upd", "M21 12 A9 9 0 1 1 18 5.3 L21 8 M21 3V8H16");
        P.put("check", "M5 12 L10 17 L19 7");
        P.put("x", "M6 6 L18 18 M18 6 L6 18");
        P.put("trash", "M4 7H20 M9 7V4H15V7 M6 7 L7 20H17L18 7");
    }
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Path path;
    public Icon(Context ctx, String name, int color) {
        super(ctx);
        p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(color);
        set(name);
    }
    public void set(String name) { path = PathParser.createPathFromPathData(P.get(name)); invalidate(); }
    public void setColor(int c) { p.setColor(c); invalidate(); }
    @Override protected void onDraw(Canvas cv) {
        if (path == null) return;
        float s = Math.min(getWidth(), getHeight()) / 24f;
        p.setStrokeWidth(2f * s);
        cv.save(); cv.translate((getWidth() - 24 * s) / 2, (getHeight() - 24 * s) / 2); cv.scale(s, s);
        // scale() also scales stroke width; compensate
        p.setStrokeWidth(2f);
        cv.drawPath(path, p); cv.restore();
    }
}
