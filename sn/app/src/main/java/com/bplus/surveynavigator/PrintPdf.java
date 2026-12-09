// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** One-page vector PDF of the drawing (points + lines + texts) at a paper size and scale.
    Core Helvetica only: names and texts outside WinAnsi (e.g. Arabic) are skipped, not mangled. */
public final class PrintPdf {
    private PrintPdf() {}

    /** ISO paper sizes in mm, landscape orientation applied by the caller. */
    public static final double[][] PAPERS = {{297, 210}, {420, 297}, {210, 297}, {594, 420}};   // A4L, A3L, A4, A2L
    public static final String[] PAPER_NAMES = {"A4", "A3", "A4 portrait", "A2"};

    private static String enc(String s) {   // WinAnsi-safe subset; null when a character does not map
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '(' || c == ')' || c == '\\') sb.append('\\').append(c);
            else if (c >= 32 && c < 127) sb.append(c);
            else if (c == 0x2013 || c == 0x2014) sb.append('-');
            else if (c >= 0x0600) return null;   // Arabic: skip honestly
            else sb.append('?');
        }
        return sb.toString();
    }

    /** Builds the PDF. scaleDen: metres per ... 1:scaleDen (0 = fit to page with margin). */
    public static byte[] build(List<Store.SPoint> pts, List<Store.SLine> lines, List<Store.SText> texts, Crs target,
                               double paperWmm, double paperHmm, double scaleDen, String title) {
        // drawing extent in target units (metres assumed)
        double minx = Double.MAX_VALUE, miny = Double.MAX_VALUE, maxx = -Double.MAX_VALUE, maxy = -Double.MAX_VALUE;
        List<double[]> pc = new ArrayList<>();
        for (Store.SPoint p : pts) { double[] ll = p.latLon(); double[] en = target.fromLatLon(ll[0], ll[1]); pc.add(en);
            minx = Math.min(minx, en[0]); maxx = Math.max(maxx, en[0]); miny = Math.min(miny, en[1]); maxy = Math.max(maxy, en[1]); }
        texts = new ArrayList<>(texts); for (Store.SLine l0 : lines) if (l0.isLeader() && l0.pts.size() >= 3 && l0.text != null && !l0.text.isEmpty()) texts.add(Store.leaderText(l0));
        List<List<double[]>> lc = new ArrayList<>(); List<int[]> lcol = new ArrayList<>(); List<Boolean> lclosed = new ArrayList<>();
        for (Store.SLine l : lines) {
            Crs c = Crs.fromKey(l.crs); List<double[]> xy = new ArrayList<>();
            if (l.isCircle() && !l.pts.isEmpty()) {
                double[] ll = c.toLatLon(l.pts.get(0)[0], l.pts.get(0)[1]); double[] en = target.fromLatLon(ll[0], ll[1]);
                for (int k = 0; k < 48; k++) { double a = 2 * Math.PI * k / 48; xy.add(new double[]{en[0] + l.param * Math.cos(a), en[1] + l.param * Math.sin(a)}); }
            } else if (l.isArc() && l.pts.size() >= 3) {
                double[] e1 = target.fromLatLon(c.toLatLon(l.pts.get(0)[0], l.pts.get(0)[1])[0], c.toLatLon(l.pts.get(0)[0], l.pts.get(0)[1])[1]);
                double[] em2 = c.toLatLon(l.pts.get(1)[0], l.pts.get(1)[1]); double[] em = target.fromLatLon(em2[0], em2[1]);
                double[] eb2 = c.toLatLon(l.pts.get(2)[0], l.pts.get(2)[1]); double[] eb = target.fromLatLon(eb2[0], eb2[1]);
                xy.addAll(DrawGeo.arcTessellate(e1[0], e1[1], em[0], em[1], eb[0], eb[1]));
            } else if (l.isCloud()) {
                List<double[]> txy = new ArrayList<>();
                for (double[] d : l.pts) { double[] ll = c.toLatLon(d[0], d[1]); txy.add(target.fromLatLon(ll[0], ll[1])); }
                xy.addAll(DrawGeo.cloudTessellate(txy, l.param != 0 ? l.param : DrawGeo.CLOUD_BULGE));
            } else for (double[] d : l.pts) { double[] ll = c.toLatLon(d[0], d[1]); xy.add(target.fromLatLon(ll[0], ll[1])); }
            if (xy.size() < 2) continue;
            lc.add(xy); lclosed.add(l.closed || l.isCircle() || l.isCloud());
            int argb = l.color != 0 ? Aci.rgb(l.color, false) : (l.colorRgb != 0 ? 0xFF000000 | l.colorRgb : (l.closed ? 0xFFE03131 : 0xFF2F9E44));
            if ((argb & 0xFFFFFF) == 0xFFFFFF) argb = 0xFF000000;   // white ink on white paper -> black
            lcol.add(new int[]{(argb >> 16) & 255, (argb >> 8) & 255, argb & 255});
            for (double[] en : xy) { minx = Math.min(minx, en[0]); maxx = Math.max(maxx, en[0]); miny = Math.min(miny, en[1]); maxy = Math.max(maxy, en[1]); }
        }
        List<double[]> tc = new ArrayList<>(); List<String> tt = new ArrayList<>(); List<double[]> th = new ArrayList<>();
        for (Store.SText t : texts) { String e = enc(t.text); if (e == null) continue; double[] ll = t.latLon(); double[] en = target.fromLatLon(ll[0], ll[1]);
            tc.add(en); tt.add(e); th.add(new double[]{t.h > 0 ? t.h : 1});
            minx = Math.min(minx, en[0]); maxx = Math.max(maxx, en[0]); miny = Math.min(miny, en[1]); maxy = Math.max(maxy, en[1]); }
        if (minx > maxx) { minx = 0; maxx = 1; miny = 0; maxy = 1; }
        double w = Math.max(maxx - minx, 1e-6), h = Math.max(maxy - miny, 1e-6);
        double margin = 15;   // mm
        double mmPerUnit = scaleDen > 0 ? 1000.0 / scaleDen : Math.min((paperWmm - 2 * margin) / w, (paperHmm - 2 * margin) / h);
        double ox = (paperWmm - w * mmPerUnit) / 2 - minx * mmPerUnit, oy = (paperHmm - h * mmPerUnit) / 2 - miny * mmPerUnit;

        double pt = 72.0 / 25.4;   // mm -> pt
        StringBuilder c = new StringBuilder();
        c.append("0.9 w 1 J 1 j\n");
        for (int i = 0; i < lc.size(); i++) {
            int[] col = lcol.get(i);
            c.append(String.format(Locale.US, "%.3f %.3f %.3f RG\n", col[0] / 255.0, col[1] / 255.0, col[2] / 255.0));
            List<double[]> xy = lc.get(i);
            for (int k = 0; k < xy.size(); k++) c.append(String.format(Locale.US, "%.2f %.2f %s\n", (ox + xy.get(k)[0] * mmPerUnit) * pt, (oy + xy.get(k)[1] * mmPerUnit) * pt, k == 0 ? "m" : "l"));
            c.append(lclosed.get(i) ? "h S\n" : "S\n");
        }
        c.append("0 0 0 RG 0 0 0 rg\n");
        for (int i = 0; i < pc.size(); i++) {
            double x = (ox + pc.get(i)[0] * mmPerUnit) * pt, y = (oy + pc.get(i)[1] * mmPerUnit) * pt;
            c.append(String.format(Locale.US, "%.2f %.2f 3.2 3.2 re f\n", x - 1.6, y - 1.6));   // small square marker
            String nm = enc(pts.get(i).name);
            if (nm != null) c.append(String.format(Locale.US, "BT /F1 %.1f Tf %.2f %.2f Td (%s) Tj ET\n", 8.0, x + 3, y + 3, nm));
        }
        for (int i = 0; i < tc.size(); i++) {
            double x = (ox + tc.get(i)[0] * mmPerUnit) * pt, y = (oy + tc.get(i)[1] * mmPerUnit) * pt;
            double fs = Math.max(4, th.get(i)[0] * mmPerUnit * pt);
            c.append(String.format(Locale.US, "BT /F1 %.1f Tf %.2f %.2f Td (%s) Tj ET\n", Math.min(fs, 200), x, y, tt.get(i)));
        }
        String ttl = enc(title == null ? "" : title);
        if (ttl != null && !ttl.isEmpty()) c.append(String.format(Locale.US, "BT /F1 9 Tf %.2f %.2f Td (%s) Tj ET\n", margin * pt, (paperHmm - 9) * pt, ttl));
        if (scaleDen > 0) c.append(String.format(Locale.US, "BT /F1 9 Tf %.2f %.2f Td (1:%s) Tj ET\n", margin * pt, 8 * pt, String.valueOf((int) scaleDen)));

        String content = c.toString();
        StringBuilder pdf = new StringBuilder("%PDF-1.4\n");
        List<Integer> offs = new ArrayList<>();
        double pw = paperWmm * pt, ph = paperHmm * pt;
        String[] objs = {
            "<< /Type /Catalog /Pages 2 0 R >>",
            "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
            String.format(Locale.US, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 %.2f %.2f] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>", pw, ph),
            "<< /Length " + content.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1).length + " >>\nstream\n" + content + "endstream",
            "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>"
        };
        for (int i = 0; i < objs.length; i++) { offs.add(pdf.length()); pdf.append(i + 1).append(" 0 obj\n").append(objs[i]).append("\nendobj\n"); }
        int xref = pdf.length();
        pdf.append("xref\n0 ").append(objs.length + 1).append("\n0000000000 65535 f \n");
        for (int o : offs) pdf.append(String.format(Locale.US, "%010d 00000 n \n", o));
        pdf.append("trailer\n<< /Size ").append(objs.length + 1).append(" /Root 1 0 R >>\nstartxref\n").append(xref).append("\n%%EOF\n");
        return pdf.toString().getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
    }
}
