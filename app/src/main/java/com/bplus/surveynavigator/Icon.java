// B+ GeoCAD Studio - GPLv3-or-later. See LICENSE.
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
        P.put("directions", "M5 19V9H19 M14 4 L19 9 L14 14");
        P.put("directions-rtl", "M19 19V9H5 M10 4 L5 9 L10 14");
        P.put("nav", "M12 2 L19 21 L12 17 L5 21 Z");
        P.put("set", "M4 6H13 M17 6H20 M4 12H7 M11 12H20 M4 18H15 M19 18H20 " + c(15, 6, 2) + c(9, 12, 2) + c(17, 18, 2));
        P.put("draw", "M12 19 L19 12 L22 15 L15 22 L12 19 Z M18 13 L16.5 5.5 L2 2 L5.5 16.5 L13 18 L18 13 Z M2 2 L9.586 9.586 " + c(11, 11, 2));   // pen nib: the Draw tool shows a pen, not a wrench (approved mockup drawsheet28, Dec 10)
        P.put("tools", "M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.77-3.77a6 6 0 0 1-7.94 7.94l-6.91 6.91a2.12 2.12 0 0 1-3-3l6.91-6.91a6 6 0 0 1 7.94-7.94l-3.76 3.76z");
        P.put("swap", "M7 7H19 M16 4 L19 7 L16 10 M17 17H5 M8 14 L5 17 L8 20");
        P.put("grade", "M4 19 H20 M4 19 L20 6 M20 6 V19 M7 16 L9 18 M11 13 L13 15 M15 10 L17 12");
        P.put("trav", "M4 18 L9 8 L14 15 L20 4 "+c(4,18,1.6)+c(9,8,1.6)+c(14,15,1.6)+c(20,4,1.6));
        P.put("layers", "M12 3 L2 8 L12 13 L22 8 Z M2 13 L12 18 L22 13");
        P.put("loc", c(12, 12, 3) + c(12, 12, 8) + "M12 1V4 M12 20V23 M1 12H4 M20 12H23");
        P.put("loc-locked", "M12 1V4 M1 12H4 M12 20V23 M11.5 20A8 8 0 1 1 19.2 8.5 M11 14.8A3 3 0 1 1 14.5 10.3 M15 17h7a1 1 0 0 1 1 1v4a1 1 0 0 1-1 1h-7a1 1 0 0 1-1-1v-4a1 1 0 0 1 1-1Z M16 17v-1.8a2.5 2.5 0 0 1 5 0V17");
        P.put("plus", "M12 5V19 M5 12H19");
        P.put("imp", "M14 3H6 a2 2 0 0 0 -2 2 V19 a2 2 0 0 0 2 2 H18 a2 2 0 0 0 2 -2 V9 Z M14 3 V9 H20 M12 12 V18 M9 15 L12 18 L15 15");
        P.put("save", "M12 16V4 M7 9 L12 4 L17 9 M4 16V20H20V16");
        P.put("chev", "M6 9 L12 15 L18 9");
        P.put("up", "M6 15 L12 9 L18 15");
        P.put("prev", "M15 6 L9 12 L15 18");
        P.put("next", "M9 6 L15 12 L9 18");
        P.put("search", c(11, 11, 7) + "M21 21 L17 17");
        P.put("zoomin", c(11, 11, 7) + "M21 21 L17 17 M8 11 L14 11 M11 8 L11 14");   // magnifier with + : the map zoom buttons (Basem, Dec 10)
        P.put("zoomout", c(11, 11, 7) + "M21 21 L17 17 M8 11 L14 11");
        P.put("fit", "M4 9 V4 H9 M15 4 H20 V9 M20 15 V20 H15 M9 20 H4 V15");
        P.put("fit-framed", "M3 8V3H8 M16 3H21V8 M21 16V21H16 M8 21H3V16 M8 9H16V15H8Z");
        P.put("pin", "M12 21 C12 21 19 15 19 9 A7 7 0 0 0 5 9 C5 15 12 21 12 21 Z " + c(12, 9, 2.5));
        P.put("globe", c(12, 12, 9) + "M3 12H21 M12 3 C15 6 15 18 12 21 M12 3 C9 6 9 18 12 21");
        P.put("lang", "M4 5H13 M8.5 3V5 M6 5 C7 9 10 12 13 13 M11 5 C10 9 7 12 3 14 M14 21 L18 12 L22 21 M15.5 18H20.5");
        P.put("moon", "M20 14 A8 8 0 1 1 10 4 A6.5 6.5 0 0 0 20 14 Z");
                P.put("join", "M3 18 L10 11 M14 11 L21 18 " + c(12, 11, 2));
        P.put("explode", "M9 9 H15 V15 H9 Z M12 2 V5 M12 19 V22 M2 12 H5 M19 12 H22 M4.9 4.9 L7 7 M17 17 L19.1 19.1 M19.1 4.9 L17 7 M7 17 L4.9 19.1");
        P.put("chamf", "M4 4 V11 L11 18 H18");
        P.put("fillet", "M4 4 V11 Q4 18 11 18 H20");
        P.put("angle", "M4 20 H20 M4 20 L17 5 M9.2 20 Q7.6 17.4 6.9 16");
        P.put("ruler", "M3 17 L17 3 L21 7 L7 21 Z M7 13 L9 15 M10 10 L12 12 M13 7 L15 9");
        P.put("measure-length", "M4 12H20 M4 7V17 M20 7V17 M7.5 12 L10.5 9.5 M7.5 12 L10.5 14.5 M16.5 12 L13.5 9.5 M16.5 12 L13.5 14.5");
        P.put("measure-area", "M4 5 H20 V19 H4 Z M6.2 17 L10 13.2 M6.2 12.4 L10 8.6 M12.4 17 L16.2 13.2 M12.4 12.4 L16.2 8.6");
        P.put("grid", "M3 3 H21 V21 H3 Z M3 9 H21 M3 15 H21 M9 3 V21 M15 3 V21");
        P.put("info", c(12, 12, 9) + "M12 11V17 M12 7H12.01");
        P.put("upd", "M21 12 A9 9 0 1 1 18 5.3 L21 8 M21 3V8H16");
        P.put("check", "M5 12 L10 17 L19 7");
        P.put("x", "M6 6 L18 18 M18 6 L6 18");
        P.put("element-labels", "M5 4h14a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2h-7l-5 4 1-4H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2Z M7 9h10m-10 4h6");
        P.put("preview-panel", "M4 4.5h16a1.5 1.5 0 0 1 1.5 1.5v12a1.5 1.5 0 0 1-1.5 1.5H4A1.5 1.5 0 0 1 2.5 18V6A1.5 1.5 0 0 1 4 4.5Z M10 4.5v15m3.6-9.8h4.5m-4.5 4.6h4.5");
        P.put("folder", "M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z");
        P.put("more", "M12 4.2a1.4 1.4 0 1 0 0.01 0 M12 10.6a1.4 1.4 0 1 0 0.01 0 M12 17a1.4 1.4 0 1 0 0.01 0");
        P.put("sel", "M5 3 L19 11 L13 13 L17 20 L14 21 L10 14 L5 18 Z");
        P.put("box", "M4 6 H9 M11 6 H16 M4 6 V10 M4 14 V18 M20 6 V10 M20 14 V18 M4 18 H9 M11 18 H16 M20 6 H20.01 M20 18 H20.01 " + c(4, 6, 1.8) + c(20, 18, 1.8));
        P.put("drop", "M12 3 C12 3 5 12 5 16 A7 7 0 0 0 19 16 C19 12 12 3 12 3 Z");
        P.put("dash", "M3 12 H7 M10 12 H14 M17 12 H21");
        P.put("wt", "M3 6 H21 M3 12 H21 M3 18 H21");
        P.put("properties", "M3 6 H8 M12 6 H21 M3 12 H14 M18 12 H21 M3 18 H6 M10 18 H21 M8 4 H12 V8 H8 Z M14 10 H18 V14 H14 Z M6 16 H10 V20 H6 Z");
        P.put("eye", "M2 12 C6 5 18 5 22 12 C18 19 6 19 2 12 Z " + c(12, 12, 3));
        P.put("line", "M4 18 L9 8 L15 15 L20 5 " + c(4, 18, 1.6) + c(9, 8, 1.6) + c(15, 15, 1.6) + c(20, 5, 1.6));
        P.put("poly", "M5 8 L15 4 L20 13 L12 20 L5 15 Z " + c(5, 8, 1.6) + c(15, 4, 1.6) + c(20, 13, 1.6) + c(12, 20, 1.6) + c(5, 15, 1.6));
        P.put("undo", "M9 14 L4 9 L9 4 M4 9 H14 A6 6 0 0 1 14 21 H9");
        P.put("redo", "M15 14 L20 9 L15 4 M20 9 H10 A6 6 0 0 0 10 21 H15");
        P.put("magnet", "M6 3V12 A6 6 0 0 0 18 12 V3 H14 V12 A2 2 0 0 1 10 12 V3 Z M6 7 H10 M14 7 H18");
        P.put("text", "M5 6 V4 H19 V6 M12 4 V20 M9 20 H15");
        P.put("edit", "M4 20 H8 L19 9 L15 5 L4 16 Z M13 7 L17 11");
        P.put("copy", "M9 9 H20 V20 H9 Z M5 15 V4 H16");
        P.put("sims", "M4 4 H12 V12 H4 Z M9 9 H17 V17 H9 Z M14 14 H22 V22 H14 Z");   // select similar: cascading identical shapes (approved Dec 10)
        P.put("earth-volumes", "M2 14 L8 8 L12 11 L16 4 L22 14 M2 18 H22 M4 21 H20");
        P.put("earth-back", "M11 5 L4 12 L11 19 M4 12 H20");
        P.put("earth-forward", "M7 5 L14 12 L7 19 M3 12 H19");
        P.put("earth-expand", "M9 4 H4 V9 M15 4 H20 V9 M4 15 V20 H9 M15 20 H20 V15");
        P.put("profile", "M3 19 H21 M4 19 L8 8 L13 14 L17 6 L20 6");   // cross-section: baseline with the elevation profile over it (approved Dec 10)
        P.put("v2pts", "M4 19 L10 7 L16 13 L21 4 " + c(4, 19, 1.4) + c(10, 7, 1.4) + c(16, 13, 1.4) + c(21, 4, 1.4));   // polyline with a dot at every vertex (approved Dec 10)
        P.put("offset", "M4 20 V10 A6 6 0 0 1 10 4 H20 M10 20 V14 A2 2 0 0 1 12 12 H20");
        P.put("rect", "M4 6 H20 V18 H4 Z");
        P.put("leader", "M4 20 L11 11 H20 M4 20 L5 15 M4 20 L9 19");
        P.put("rot", "M20 12 A8 8 0 1 1 17.7 6.3 M20 4 V9 H15");
        P.put("scale", "M4 20 L20 4 M4 14 V20 H10 M14 4 H20 V10");
        P.put("cad", "M3 4 H21 V9 H3 Z M3 11 H21 V16 H3 Z M3 18 H14 V21 H3 Z");
        P.put("eye", "M2 12 C5 6 9 5 12 5 C15 5 19 6 22 12 C19 18 15 19 12 19 C9 19 5 18 2 12 Z " + c(12, 12, 3));
        P.put("eyeoff", "M2 12 C5 6 9 5 12 5 C15 5 19 6 22 12 C19 18 15 19 12 19 C9 19 5 18 2 12 Z M4 4 L20 20");
        P.put("vert", c(12, 12, 3) + "M12 2 V6 M12 18 V22 M2 12 H6 M18 12 H22");
        P.put("image", "M4 4H20 a1 1 0 0 1 1 1 V19 a1 1 0 0 1 -1 1 H4 a1 1 0 0 1 -1 -1 V5 a1 1 0 0 1 1 -1 Z M3 16 L9 10 L14 15 M12 13 L16 9 L21 14 " + c(16, 8.5, 1.5));
        P.put("trash", "M4 7H20 M9 7V4H15V7 M6 7 L7 20H17L18 7");
        P.put("trim", "M12 3V21 M3 12H12 M15 9 L21 15 M21 9 L15 15");   // cutting edge, line up to it, the cut-off part crossed out
        P.put("extend", "M21 4V20 M3 12H14 M10 8 L18 12 L10 16");   // line extended with an arrow up to the target edge
        P.put("array", "M4 4H7V7H4Z M10.5 4H13.5V7H10.5Z M17 4H20V7H17Z M4 10.5H7V13.5H4Z M10.5 10.5H13.5V13.5H10.5Z M17 10.5H20V13.5H17Z M4 17H7V20H4Z M10.5 17H13.5V20H10.5Z M17 17H20V20H17Z");   // 3x3 array
        P.put("move", "M12 3V21 M3 12H21 M12 3 L9.5 5.5 M12 3 L14.5 5.5 M12 21 L9.5 18.5 M12 21 L14.5 18.5 M3 12 L5.5 9.5 M3 12 L5.5 14.5 M21 12 L18.5 9.5 M21 12 L18.5 14.5");   // 4-way move arrows
        P.put("break", "M3 12 H9 M15 12 H21 M12 4 L10 9.5 L14 14.5 L12 20");   // split at the cut point: gapped line with a break crack (Basem picked option 2, Dec 10)
        P.put("block", "M4 4H20V20H4Z M12 8.5V15.5 M8.5 12H15.5");   // block: square with its insert mark
        P.put("print", "M6 9V3H18V9 M6 18H4 a2 2 0 0 1 -2 -2 V11 a2 2 0 0 1 2 -2 H20 a2 2 0 0 1 2 2 V16 a2 2 0 0 1 -2 2 H18 M6 14 H18 V21 H6 Z");
        P.put("circle", c(12, 12, 8) + c(12, 12, 1.2));
        P.put("arc", "M4 18 A9 9 0 0 1 20 18 " + c(4, 18, 1.4) + c(12, 13.12, 1.4) + c(20, 18, 1.4));   // middle dot ON the arc top: chord (4,18)-(20,18), r 9, centre (12, 18+sqrt(17)) -> top y = 13.12 (standing instruction Dec 9)
        P.put("arcr", "M5 18 A7 7 0 0 1 19 18 " + c(5, 18, 1.4) + c(19, 18, 1.4) + "M12 18 L12 11 " + c(12, 18, 1.1));   // two end points + the radius line: the arc that is drawn from them (Basem, Dec 29)
        P.put("cloud", "M7 18 a4 4 0 1 1 0.6 -7.96 A5.5 5.5 0 0 1 18 8.5 a4.2 4.2 0 0 1 -1 9.5 Z");
        P.put("pd_dot", c(12, 12, 1.7));
        P.put("pd_xc", c(12, 12, 7) + "M7.05 7.05 L16.95 16.95 M16.95 7.05 L7.05 16.95");
        P.put("pd_pc", c(12, 12, 7) + "M5 12H19 M12 5V19");
        P.put("pd_cdot", c(12, 12, 7) + c(12, 12, 1.4));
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
    int color() { return p.getColor(); }
    static String pathData(String name) { return P.get(name); }   // tests: geometry checks (dots on strokes)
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
