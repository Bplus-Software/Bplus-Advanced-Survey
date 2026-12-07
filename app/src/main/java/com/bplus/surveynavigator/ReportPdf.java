// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Minimal one-page PDF writer for the traverse report (English only - no Arabic shaping in the
 * built-in writer; approved v1 decision). A4 portrait, Helvetica, vector drawing.
 */
final class ReportPdf {
    private ReportPdf() { }

    static byte[] traverse(List<Traverse.Obs> obs, Traverse.Result r, boolean closed, int method, String crsKey) {
        StringBuilder c = new StringBuilder();
        String mn = method == Traverse.COMPASS ? "Compass (Bowditch)" : method == Traverse.TRANSIT ? "Transit" : "Angles only";
        String date = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date());

        // ---- header
        text(c, 40, 802, 15, true, "B+ Advanced Survey - Traverse adjustment report");
        text(c, 40, 784, 9, false, "Type: " + (closed ? "Closed loop" : "Linked (two known points)")
                + "   Method: " + mn + "   Units: metres   Angles: d m s");
        text(c, 40, 772, 9, false, "CRS: " + crsKey + "   Date: " + date);
        line(c, 40, 764, 555, 764, 0.7f, 0.298f, 0.533f, 0.784f, false);

        // ---- summary
        boolean angOk = Math.abs(r.angMisSec) <= r.angAllowSec;
        text(c, 40, 748, 10, true, "Angular misclosure: " + Traverse.fmtDms(r.angMisSec, true)
                + "   (allowed " + (int) Math.round(r.angAllowSec) + "\") " + (angOk ? "OK" : "OVER"));
        text(c, 40, 734, 10, true, String.format(Locale.US, "Linear misclosure: %.3f m   dE %+.3f  dN %+.3f  @ %.1f deg", r.linMis, r.eE, r.eN, r.linMisBrg));
        text(c, 40, 720, 10, true, "Precision: " + (r.precision == Long.MAX_VALUE ? "1 : inf" : "1 : " + r.precision)
                + String.format(Locale.US, "   Perimeter: %.3f m", r.sumLen));

        // ---- drawing (adjusted solid blue over unadjusted dashed pink)
        float dx0 = 40, dy0 = 470, dw = 515, dh = 230;
        double minE = Double.MAX_VALUE, maxE = -Double.MAX_VALUE, minN = Double.MAX_VALUE, maxN = -Double.MAX_VALUE;
        List<double[]> all = new ArrayList<>();
        for (Traverse.AdjPoint p : r.points) all.add(new double[]{p.e, p.n});
        all.addAll(r.raw);
        for (double[] p : all) { minE = Math.min(minE, p[0]); maxE = Math.max(maxE, p[0]); minN = Math.min(minN, p[1]); maxN = Math.max(maxN, p[1]); }
        double spanE = Math.max(maxE - minE, 1e-6), spanN = Math.max(maxN - minN, 1e-6);
        double sc = Math.min((dw - 30) / spanE, (dh - 30) / spanN);
        double ox = dx0 + (dw - spanE * sc) / 2, oy = dy0 + (dh - spanN * sc) / 2;
        rect(c, dx0, dy0, dw, dh, 0.5f, 0.75f, 0.78f, 0.82f);
        // unadjusted (dashed pink), deviation exaggerated so it is visible (approved mockup: x500 vector)
        double maxDev = 0;
        for (int i = 0; i < r.raw.size() && i < r.points.size(); i++)
            maxDev = Math.max(maxDev, Math.hypot(r.raw.get(i)[0] - r.points.get(i).e, r.raw.get(i)[1] - r.points.get(i).n));
        double k = maxDev > 1e-9 ? Math.min(500.0, 0.10 * Math.max(spanE, spanN) / maxDev) : 0;
        List<double[]> rawX = new ArrayList<>();
        for (int i = 0; i < r.raw.size(); i++) {
            double[] rp = r.raw.get(i);
            if (i < r.points.size() && k > 0) {
                Traverse.AdjPoint ap = r.points.get(i);
                rawX.add(new double[]{ap.e + (rp[0] - ap.e) * k, ap.n + (rp[1] - ap.n) * k});
            } else rawX.add(rp);
        }
        drawPath(c, rawX, closed, ox, oy, sc, minE, minN, 0.9f, 0.85f, 0.42f, 0.52f, true);
        // adjusted (solid blue)
        drawPath(c, adjustedArray(r), closed, ox, oy, sc, minE, minN, 1.3f, 0.298f, 0.533f, 0.784f, false);
        // labels at adjusted points
        for (Traverse.AdjPoint p : r.points) {
            float x = (float) (ox + (p.e - minE) * sc), y = (float) (oy + (p.n - minN) * sc);
            dot(c, x, y, 1.8f, 0.298f, 0.533f, 0.784f);
            text(c, x + 4, y + 3, 7, false, p.name);
        }
        // north arrow
        line(c, dx0 + 14, dy0 + dh - 40, dx0 + 14, dy0 + dh - 12, 1f, 0.75f, 0.2f, 0.2f, false);
        line(c, dx0 + 14, dy0 + dh - 12, dx0 + 10.5f, dy0 + dh - 22, 1f, 0.75f, 0.2f, 0.2f, false);
        line(c, dx0 + 14, dy0 + dh - 12, dx0 + 17.5f, dy0 + dh - 22, 1f, 0.75f, 0.2f, 0.2f, false);
        text(c, dx0 + 10, dy0 + dh - 54, 8, true, "N");
        text(c, dx0 + 8, dy0 + 8, 7, false, k > 0 ? "solid blue: adjusted   dashed pink: unadjusted (deviation x" + (int) Math.round(k) + ")" : "solid blue: adjusted   dashed pink: unadjusted");

        // ---- station table (observed / adjusted angle and distance)
        float y = 448;
        text(c, 40, y, 10, true, "Stations"); y -= 14;
        String[] h1 = {"Stn", "Observed angle", "Adjusted angle", "Observed dist (m)", "Adjusted dist (m)"};
        float[] x1 = {40, 90, 210, 330, 440};
        for (int i = 0; i < h1.length; i++) text(c, x1[i], y, 8, true, h1[i]);
        y -= 4; line(c, 40, y, 555, y, 0.4f, 0.75f, 0.78f, 0.82f, false); y -= 10;
        for (int i = 0; i < obs.size(); i++) {
            Traverse.Obs o = obs.get(i);
            boolean startUnused = !closed && i == 0, endNoDist = !closed && i == obs.size() - 1;
            text(c, x1[0], y, 8, false, o.name);
            text(c, x1[1], y, 8, false, startUnused ? "-" : Traverse.fmtDms(o.angleSec, false));
            text(c, x1[2], y, 8, false, startUnused ? "-" : Traverse.fmtDms(r.adjAngleSec[i], false));
            text(c, x1[3], y, 8, false, endNoDist ? "-" : String.format(Locale.US, "%.3f", o.dist));
            text(c, x1[4], y, 8, false, (endNoDist || i >= r.adjDist.length) ? "-" : String.format(Locale.US, "%.3f", r.adjDist[i]));
            y -= 11;
        }

        // ---- adjusted coordinates table
        y -= 8;
        text(c, 40, y, 10, true, "Adjusted coordinates"); y -= 14;
        String[] h2 = {"Pt", "E (m)", "N (m)", "Correction (m)"};
        float[] x2 = {40, 90, 220, 350};
        for (int i = 0; i < h2.length; i++) text(c, x2[i], y, 8, true, h2[i]);
        y -= 4; line(c, 40, y, 555, y, 0.4f, 0.75f, 0.78f, 0.82f, false); y -= 10;
        for (Traverse.AdjPoint p : r.points) {
            text(c, x2[0], y, 8, false, p.name);
            text(c, x2[1], y, 8, false, String.format(Locale.US, "%.3f", p.e));
            text(c, x2[2], y, 8, false, String.format(Locale.US, "%.3f", p.n));
            text(c, x2[3], y, 8, false, p.corr == 0 ? "fixed" : String.format(Locale.US, "%.3f", p.corr));
            y -= 11;
        }

        // ---- footer
        line(c, 40, 60, 555, 60, 0.4f, 0.75f, 0.78f, 0.82f, false);
        text(c, 40, 48, 8, false, mn + " rule. Not a least-squares adjustment; no standard errors.");
        text(c, 40, 38, 8, false, "Generated by B+ Advanced Survey.");

        return pdf(c.toString());
    }

    // ------------------------------------------------------------ drawing helpers
    private static List<double[]> adjustedArray(Traverse.Result r) {
        List<double[]> a = new ArrayList<>();
        for (Traverse.AdjPoint p : r.points) a.add(new double[]{p.e, p.n});
        return a;
    }
    private static void drawPath(StringBuilder c, List<double[]> pts, boolean closed, double ox, double oy, double sc, double minE, double minN, float w, float rr, float g, float b, boolean dash) {
        if (pts.size() < 2) return;
        if (dash) c.append("[3 3] 0 d ");
        c.append(w).append(" w ").append(rr).append(' ').append(g).append(' ').append(b).append(" RG ");
        for (int i = 0; i < pts.size(); i++) {
            float x = (float) (ox + (pts.get(i)[0] - minE) * sc), yy = (float) (oy + (pts.get(i)[1] - minN) * sc);
            c.append(String.format(Locale.US, "%.1f %.1f %s ", x, yy, i == 0 ? "m" : "l"));
        }
        if (closed) c.append("h ");
        c.append("S ");
        if (dash) c.append("[] 0 d ");
    }
    private static void text(StringBuilder c, float x, float y, int size, boolean bold, String s) {
        c.append("BT /").append(bold ? "F2" : "F1").append(' ').append(size).append(" Tf 0.13 0.16 0.21 rg ")
         .append(String.format(Locale.US, "%.1f %.1f", x, y)).append(" Td (").append(esc(s)).append(") Tj ET\n");
    }
    private static void line(StringBuilder c, float x1, float y1, float x2, float y2, float w, float r, float g, float b, boolean dash) {
        if (dash) c.append("[3 3] 0 d ");
        c.append(w).append(" w ").append(r).append(' ').append(g).append(' ').append(b).append(" RG ")
         .append(String.format(Locale.US, "%.1f %.1f m %.1f %.1f l S ", x1, y1, x2, y2));
        if (dash) c.append("[] 0 d ");
        c.append('\n');
    }
    private static void rect(StringBuilder c, float x, float y, float w, float h, float lw, float r, float g, float b) {
        c.append(lw).append(" w ").append(r).append(' ').append(g).append(' ').append(b).append(" RG ")
         .append(String.format(Locale.US, "%.1f %.1f %.1f %.1f re S\n", x, y, w, h));
    }
    private static void dot(StringBuilder c, float x, float y, float rad, float r, float g, float b) {
        c.append(r).append(' ').append(g).append(' ').append(b).append(" rg ");
        c.append(String.format(Locale.US, "%.1f %.1f %.1f %.1f re f\n", x - rad, y - rad, rad * 2, rad * 2));
    }
    private static String esc(String s) { return s.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)"); }

    /** Assemble the PDF file around a content stream (A4, Helvetica + Helvetica-Bold). */
    private static byte[] pdf(String content) {
        StringBuilder out = new StringBuilder("%PDF-1.4\n");
        List<Integer> off = new ArrayList<>();
        byte[] cb = content.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
        off.add(out.length()); out.append("1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n");
        off.add(out.length()); out.append("2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj\n");
        off.add(out.length()); out.append("3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 595 842]/Resources<</Font<</F1 4 0 R/F2 5 0 R>>>>/Contents 6 0 R>>endobj\n");
        off.add(out.length()); out.append("4 0 obj<</Type/Font/Subtype/Type1/BaseFont/Helvetica/Encoding/WinAnsiEncoding>>endobj\n");
        off.add(out.length()); out.append("5 0 obj<</Type/Font/Subtype/Type1/BaseFont/Helvetica-Bold/Encoding/WinAnsiEncoding>>endobj\n");
        off.add(out.length()); out.append("6 0 obj<</Length ").append(cb.length).append(">>stream\n");
        int headLen = out.length();
        out.append(content);
        out.append("\nendstream endobj\n");
        int xref = out.length();
        out.append("xref\n0 7\n0000000000 65535 f \n");
        for (int i = 0; i < 6; i++) out.append(String.format(Locale.US, "%010d 00000 n \n", off.get(i)));
        out.append("trailer<</Size 7/Root 1 0 R>>\nstartxref\n").append(xref).append("\n%%EOF");
        return out.toString().getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
    }
}
